package realclient.renderengine.render;

import java.awt.Color;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayDeque;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryStack;

import realclient.RealClient;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.providers.ResourceUtils;
import realclient.renderengine.providers.ShaderProgram;
import realclient.renderengine.providers.UiWarpContext;

/**
 * LunaWare's cached backdrop blur and liquid-glass renderer, adapted to the
 * RealClient Renderer2D frame lifecycle.
 *
 * The expensive separable Gaussian pass is performed once per RealClient frame
 * into two private textures. Every following blur/glass call only composites
 * one quad and therefore cannot sample the framebuffer currently being drawn.
 */
public final class LunaBackdropRenderer {
    private static final int ITERATIONS = 3;
    private static final int STRENGTH_CACHE_SIZE = 4;
    private static final float SPREAD = 3.0F;
    // The blurred backdrop is intentionally half-resolution. Its UV space and
    // Gaussian radius remain in full-screen pixels, so the resulting blur
    // strength stays visually stable while the eight blur passes shade 75% fewer pixels.
    private static final float BACKDROP_SCALE = 0.5F;
    private static final float[] FULLSCREEN_VERTICES = {
            -1.0F, -1.0F, 0.0F, 0.0F,
             1.0F, -1.0F, 1.0F, 0.0F,
             1.0F,  1.0F, 1.0F, 1.0F,
            -1.0F, -1.0F, 0.0F, 0.0F,
             1.0F,  1.0F, 1.0F, 1.0F,
            -1.0F,  1.0F, 0.0F, 1.0F
    };
    private static final float[] QUAD_VERTICES = new float[24];
    private static final ThreadLocal<ArrayDeque<CompositeState>> COMPOSITE_STATE_POOL =
            ThreadLocal.withInitial(ArrayDeque::new);
    private static final ThreadLocal<ArrayDeque<BackdropState>> BACKDROP_STATE_POOL =
            ThreadLocal.withInitial(ArrayDeque::new);
    private static final boolean SCOPED_BACKDROP_STATE =
            Boolean.parseBoolean(System.getProperty("realclient.render.scopedLunaState", "true"));

    private static ShaderProgram gaussianProgram;
    private static ShaderProgram compositeProgram;
    private static ShaderProgram liquidGlassProgram;
    private static int quadVao;
    private static int quadVbo;
    private static int linearSampler = -1;
    private static boolean failed;
    private static int gaussianSamplerUniform;
    private static int gaussianDirectionUniform;
    private static int compositeSamplerUniform;
    private static int compositeScreenSizeUniform;
    private static int compositeRectSizeUniform;
    private static int compositeRadiusUniform;
    private static int compositeOpacityUniform;
    private static int glassSamplerUniform;
    private static int glassRectSizeUniform;
    private static int glassScreenSizeUniform;
    private static int glassRadiusUniform;
    private static int glassOpacityUniform;
    private static int glassDistortionUniform;
    private static int glassInnerDistortionUniform;
    private static int glassInnerBlurUniform;
    private static int glassEdgeLightUniform;
    private static int glassShineUniform;
    private static int glassTintColorUniform;

    private static final BackdropSlot[] BACKDROP_SLOTS = new BackdropSlot[STRENGTH_CACHE_SIZE];
    private static int preparedTexture = -1;
    private static boolean ready;

    private LunaBackdropRenderer() {
    }

    public static void drawBlur(float x, float y, float width, float height, float radius,
                                float opacity, float blurStrength, float[] transform,
                                int viewWidth, int viewHeight) {
        // Below 1% opacity nothing is visible, so the expensive backdrop preparation is skipped.
        if (width <= 0.0F || height <= 0.0F || opacity < 0.01F) return;
        long measurement = realclient.utils.debug.FreezeWatchdog.measureEnter();
        try {
            prepareIfNeeded(blurStrength, viewWidth, viewHeight);
            if (!ready) return;

            CompositeState state = takeCompositeState();
            try {
                bindCompositeState();
                compositeProgram.use();
                setVec2(compositeScreenSizeUniform, viewWidth, viewHeight);
                setVec2(compositeRectSizeUniform, Math.abs(width), Math.abs(height));
                setFloat(compositeRadiusUniform, clamp(radius, 0.0F, Math.min(Math.abs(width), Math.abs(height)) * 0.5F));
                setFloat(compositeOpacityUniform, clamp(opacity, 0.0F, 1.0F));
                setInt(compositeSamplerUniform, 0);
                drawQuad(x, y, width, height, transform, preparedTexture);
            } finally {
                restoreCompositeState(state);
            }
        } finally {
            realclient.utils.debug.FreezeWatchdog.measureExit("luna.blur.total", measurement);
        }
    }

    public static void drawGlass(float x, float y, float width, float height, float radius,
                                 Color tint, float opacity, float distortion, float edgeLight,
                                 float shine, float blurStrength, float innerDistortion,
                                 boolean innerBlur, float[] transform, int viewWidth, int viewHeight) {
        if (width <= 0.0F || height <= 0.0F || tint == null || opacity < 0.01F) return;
        long measurement = realclient.utils.debug.FreezeWatchdog.measureEnter();
        try {
            prepareIfNeeded(blurStrength, viewWidth, viewHeight);
            if (!ready) return;

            CompositeState state = takeCompositeState();
            try {
                bindCompositeState();
                liquidGlassProgram.use();
                setVec2(glassRectSizeUniform, Math.abs(width), Math.abs(height));
                setVec2(glassScreenSizeUniform, viewWidth, viewHeight);
                setFloat(glassRadiusUniform, clamp(radius, 0.0F, Math.min(Math.abs(width), Math.abs(height)) * 0.5F));
                setFloat(glassOpacityUniform, clamp(opacity, 0.0F, 1.0F));
                setFloat(glassDistortionUniform, Math.max(0.0F, distortion));
                setFloat(glassInnerDistortionUniform, Math.max(0.0F, innerDistortion));
                setFloat(glassInnerBlurUniform, innerBlur ? 1.0F : 0.0F);
                setFloat(glassEdgeLightUniform, Math.max(0.0F, edgeLight));
                setFloat(glassShineUniform, Math.max(0.0F, shine));
                setColor(glassTintColorUniform, tint);
                setInt(glassSamplerUniform, 0);
                drawQuad(x, y, width, height, transform, preparedTexture);
            } finally {
                restoreCompositeState(state);
            }
        } finally {
            realclient.utils.debug.FreezeWatchdog.measureExit("luna.glass.total", measurement);
        }
    }

    public static void refresh(float blurStrength, int viewWidth, int viewHeight) {
        invalidatePreparedSlots();
        ready = false;
        prepareIfNeeded(blurStrength, viewWidth, viewHeight);
    }

    public static void reset() {
        for (int i = 0; i < BACKDROP_SLOTS.length; i++) {
            deleteTargets(BACKDROP_SLOTS[i]);
            BACKDROP_SLOTS[i] = null;
        }
        deleteProgram(gaussianProgram);
        deleteProgram(compositeProgram);
        deleteProgram(liquidGlassProgram);
        gaussianProgram = null;
        compositeProgram = null;
        liquidGlassProgram = null;
        gaussianSamplerUniform = gaussianDirectionUniform = 0;
        compositeSamplerUniform = compositeScreenSizeUniform = compositeRectSizeUniform = 0;
        compositeRadiusUniform = compositeOpacityUniform = 0;
        glassSamplerUniform = glassRectSizeUniform = glassScreenSizeUniform = glassRadiusUniform = 0;
        glassOpacityUniform = glassDistortionUniform = glassInnerDistortionUniform = glassInnerBlurUniform = 0;
        glassEdgeLightUniform = glassShineUniform = glassTintColorUniform = 0;
        if (linearSampler != -1) GL33.glDeleteSamplers(linearSampler);
        linearSampler = -1;
        if (quadVao != 0) GL30.glDeleteVertexArrays(quadVao);
        if (quadVbo != 0) GL15.glDeleteBuffers(quadVbo);
        quadVao = quadVbo = 0;
        preparedTexture = -1;
        ready = false;
        failed = false;
    }

    private static void prepareIfNeeded(float requestedStrength, int viewWidth, int viewHeight) {
        float strength = clamp(requestedStrength, 0.0F, 4.0F);
        long frame = Renderer2D.getBlurEpoch();
        ready = false;
        if (viewWidth <= 0 || viewHeight <= 0) return;

        int blurWidth = scaledDimension(viewWidth);
        int blurHeight = scaledDimension(viewHeight);
        BackdropSlot slot = acquireSlot(strength, frame);
        if (slot.preparedFrame == frame && slot.sourceWidth == viewWidth && slot.sourceHeight == viewHeight
                && slot.allocatedWidth == blurWidth && slot.allocatedHeight == blurHeight) {
            preparedTexture = slot.textureA;
            ready = true;
            return;
        }

        int sourceTexture = Renderer2D.getMcFramebufferTex();
        if (sourceTexture <= 0) return;

        long measurement = realclient.utils.debug.FreezeWatchdog.measureEnter();

        // Target allocation binds its own FBO.  The previous code saved GL state
        // only after that allocation and consequently restored FBO 0 instead of
        // Minecraft's active framebuffer.  That made later world rendering sample
        // the wrong target and produced the bright full-screen streaks.
        BackdropState scopedState = SCOPED_BACKDROP_STATE ? takeBackdropState() : null;
        GlState.Snapshot fullState = scopedState == null ? GlState.push() : null;
        try {
            ensurePrograms();
            if (failed) return;
            ensureTargets(slot, blurWidth, blurHeight);
            slot.sourceWidth = viewWidth;
            slot.sourceHeight = viewHeight;

            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glDisable(GL30.GL_FRAMEBUFFER_SRGB);
            GL11.glColorMask(true, true, true, true);
            GL11.glDepthMask(false);
            GL11.glViewport(0, 0, blurWidth, blurHeight);
            gaussianProgram.use();
            setInt(gaussianSamplerUniform, 0);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL33.glBindSampler(0, linearSampler);

            for (int i = 0; i < ITERATIONS; i++) {
                float spread = (SPREAD + i) * strength;
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, slot.fboB);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, i == 0 ? sourceTexture : slot.textureA);
                setVec2(gaussianDirectionUniform, spread / viewWidth, 0.0F);
                drawFullscreen();

                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, slot.fboA);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, slot.textureB);
                setVec2(gaussianDirectionUniform, 0.0F, spread / viewHeight);
                drawFullscreen();
            }
            slot.preparedFrame = frame;
            preparedTexture = slot.textureA;
            ready = true;
        } finally {
            if (scopedState != null) restoreBackdropState(scopedState);
            else GlState.pop(fullState);
            realclient.utils.debug.FreezeWatchdog.measureExit("luna.backdrop.prepare", measurement);
        }
    }

    private static void ensurePrograms() {
        if (gaussianProgram != null) return;
        try {
            String fullscreenVertex = ResourceUtils.readText("assets/realclient/shaders/lunaware/fullscreen.vsh");
            String gaussianFragment = ResourceUtils.readText("assets/realclient/shaders/lunaware/gaussian.fsh");
            String compositeVertex = ResourceUtils.readText("assets/realclient/shaders/lunaware/composite.vsh");
            String compositeFragment = ResourceUtils.readText("assets/realclient/shaders/lunaware/composite.fsh");
            String glassFragment = ResourceUtils.readText("assets/realclient/shaders/lunaware/liquid_glass.fsh");
            gaussianProgram = new ShaderProgram(fullscreenVertex, gaussianFragment);
            compositeProgram = new ShaderProgram(compositeVertex, compositeFragment);
            liquidGlassProgram = new ShaderProgram(compositeVertex, glassFragment);
            cacheUniformLocations();
            linearSampler = GL33.glGenSamplers();
            GL33.glSamplerParameteri(linearSampler, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL33.glSamplerParameteri(linearSampler, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL33.glSamplerParameteri(linearSampler, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL33.glSamplerParameteri(linearSampler, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            ensureQuad();
        } catch (Throwable error) {
            failed = true;
            System.err.println("[RealClient] Luna backdrop shader initialization failed: " + error.getMessage());
        }
    }

    private static void ensureQuad() {
        if (quadVao != 0) return;
        quadVao = GL30.glGenVertexArrays();
        quadVbo = GL15.glGenBuffers();
        GL30.glBindVertexArray(quadVao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, quadVbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, 6L * 4L * Float.BYTES, GL15.GL_DYNAMIC_DRAW);
        GL20.glEnableVertexAttribArray(0);
        GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 4 * Float.BYTES, 0L);
        GL20.glEnableVertexAttribArray(1);
        GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, 4 * Float.BYTES, 2L * Float.BYTES);
        GL30.glBindVertexArray(0);
    }

    private static void ensureTargets(BackdropSlot slot, int width, int height) {
        if (width == slot.allocatedWidth && height == slot.allocatedHeight && slot.textureA != -1) return;
        deleteTargets(slot);
        slot.textureA = createTexture(width, height);
        slot.textureB = createTexture(width, height);
        slot.fboA = createFbo(slot.textureA);
        slot.fboB = createFbo(slot.textureB);
        slot.allocatedWidth = width;
        slot.allocatedHeight = height;
    }

    private static int scaledDimension(int fullDimension) {
        return Math.max(1, Math.round(fullDimension * BACKDROP_SCALE));
    }

    private static int createTexture(int width, int height) {
        int texture = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, width, height, 0,
                GL11.GL_RGBA, GL30.GL_HALF_FLOAT, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        return texture;
    }

    private static int createFbo(int texture) {
        int fbo = GL30.glGenFramebuffers();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0);
        GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        return fbo;
    }

    private static BackdropSlot acquireSlot(float strength, long frame) {
        int strengthBits = Float.floatToIntBits(strength);
        BackdropSlot oldest = null;
        for (int i = 0; i < BACKDROP_SLOTS.length; i++) {
            BackdropSlot slot = BACKDROP_SLOTS[i];
            if (slot == null) {
                slot = new BackdropSlot(strengthBits);
                slot.lastUsedFrame = frame;
                BACKDROP_SLOTS[i] = slot;
                return slot;
            }
            if (slot.strengthBits == strengthBits) {
                slot.lastUsedFrame = frame;
                return slot;
            }
            if (oldest == null || slot.lastUsedFrame < oldest.lastUsedFrame) oldest = slot;
        }
        oldest.strengthBits = strengthBits;
        oldest.preparedFrame = Long.MIN_VALUE;
        oldest.lastUsedFrame = frame;
        return oldest;
    }

    private static void invalidatePreparedSlots() {
        for (BackdropSlot slot : BACKDROP_SLOTS) {
            if (slot != null) slot.preparedFrame = Long.MIN_VALUE;
        }
        preparedTexture = -1;
    }

    private static void deleteTargets(BackdropSlot slot) {
        if (slot == null) return;
        if (slot.textureA != -1) GL11.glDeleteTextures(slot.textureA);
        if (slot.textureB != -1) GL11.glDeleteTextures(slot.textureB);
        if (slot.fboA != -1) GL30.glDeleteFramebuffers(slot.fboA);
        if (slot.fboB != -1) GL30.glDeleteFramebuffers(slot.fboB);
        slot.textureA = slot.textureB = slot.fboA = slot.fboB = -1;
        slot.sourceWidth = slot.sourceHeight = slot.allocatedWidth = slot.allocatedHeight = 0;
        slot.preparedFrame = Long.MIN_VALUE;
    }

    private static void bindCompositeState() {
        GL11.glEnable(GL11.GL_BLEND);
        GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDepthMask(false);
    }

    private static void drawQuad(float x, float y, float width, float height, float[] transform, int texture) {
        putVertex(QUAD_VERTICES, 0, transform, x, y, 0.0F, 0.0F);
        putVertex(QUAD_VERTICES, 1, transform, x + width, y, 1.0F, 0.0F);
        putVertex(QUAD_VERTICES, 2, transform, x + width, y + height, 1.0F, 1.0F);
        putVertex(QUAD_VERTICES, 3, transform, x, y, 0.0F, 0.0F);
        putVertex(QUAD_VERTICES, 4, transform, x + width, y + height, 1.0F, 1.0F);
        putVertex(QUAD_VERTICES, 5, transform, x, y + height, 0.0F, 1.0F);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, quadVbo);
        GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, 0L, QUAD_VERTICES);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL33.glBindSampler(0, linearSampler);
        GL30.glBindVertexArray(quadVao);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        GL30.glBindVertexArray(0);
    }

    private static void drawFullscreen() {
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, quadVbo);
        GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, 0L, FULLSCREEN_VERTICES);
        GL30.glBindVertexArray(quadVao);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        GL30.glBindVertexArray(0);
    }

    private static void cacheUniformLocations() {
        gaussianSamplerUniform = gaussianProgram.getUniformLocation("Sampler0");
        gaussianDirectionUniform = gaussianProgram.getUniformLocation("direction");
        compositeSamplerUniform = compositeProgram.getUniformLocation("Sampler0");
        compositeScreenSizeUniform = compositeProgram.getUniformLocation("screenSize");
        compositeRectSizeUniform = compositeProgram.getUniformLocation("rectSize");
        compositeRadiusUniform = compositeProgram.getUniformLocation("radius");
        compositeOpacityUniform = compositeProgram.getUniformLocation("opacity");
        glassSamplerUniform = liquidGlassProgram.getUniformLocation("Sampler0");
        glassRectSizeUniform = liquidGlassProgram.getUniformLocation("rectSize");
        glassScreenSizeUniform = liquidGlassProgram.getUniformLocation("screenSize");
        glassRadiusUniform = liquidGlassProgram.getUniformLocation("radius");
        glassOpacityUniform = liquidGlassProgram.getUniformLocation("opacity");
        glassDistortionUniform = liquidGlassProgram.getUniformLocation("distortion");
        glassInnerDistortionUniform = liquidGlassProgram.getUniformLocation("innerDistortion");
        glassInnerBlurUniform = liquidGlassProgram.getUniformLocation("innerBlur");
        glassEdgeLightUniform = liquidGlassProgram.getUniformLocation("edgeLight");
        glassShineUniform = liquidGlassProgram.getUniformLocation("shine");
        glassTintColorUniform = liquidGlassProgram.getUniformLocation("tintColor");
    }

    private static CompositeState takeCompositeState() {
        ArrayDeque<CompositeState> pool = COMPOSITE_STATE_POOL.get();
        CompositeState state = pool.pollFirst();
        if (state == null) state = new CompositeState();
        state.capture();
        return state;
    }

    private static BackdropState takeBackdropState() {
        ArrayDeque<BackdropState> pool = BACKDROP_STATE_POOL.get();
        BackdropState state = pool.pollFirst();
        if (state == null) state = new BackdropState();
        state.capture();
        return state;
    }

    private static void restoreBackdropState(BackdropState state) {
        try {
            state.restore();
        } finally {
            BACKDROP_STATE_POOL.get().offerFirst(state);
        }
    }

    private static void restoreCompositeState(CompositeState state) {
        try {
            state.restore();
        } finally {
            COMPOSITE_STATE_POOL.get().offerFirst(state);
        }
    }

    private static void putVertex(float[] target, int index, float[] matrix, float x, float y, float u, float v) {
        int offset = index * 4;
        float worldX;
        float worldY;
        if (matrix != null && matrix.length >= 6) {
            worldX = matrix[0] * x + matrix[1] * y + matrix[2];
            worldY = matrix[3] * x + matrix[4] * y + matrix[5];
        } else {
            worldX = x;
            worldY = y;
        }
        target[offset] = UiWarpContext.warpX(worldX, worldY);
        target[offset + 1] = UiWarpContext.warpY(worldY);
        target[offset + 2] = u;
        target[offset + 3] = v;
    }

    private static void setFloat(int location, float value) {
        if (location != -1) GL20.glUniform1f(location, value);
    }

    private static void setInt(int location, int value) {
        if (location != -1) GL20.glUniform1i(location, value);
    }

    private static void setVec2(int location, float x, float y) {
        if (location != -1) GL20.glUniform2f(location, x, y);
    }

    private static void setColor(int location, Color color) {
        if (location != -1) GL20.glUniform4f(location, color.getRed() / 255.0F, color.getGreen() / 255.0F,
                color.getBlue() / 255.0F, color.getAlpha() / 255.0F);
    }

    /** A reusable blur target for one exact strength within the current frame. */
    private static final class BackdropSlot {
        private int strengthBits;
        private int textureA = -1;
        private int textureB = -1;
        private int fboA = -1;
        private int fboB = -1;
        private int sourceWidth;
        private int sourceHeight;
        private int allocatedWidth;
        private int allocatedHeight;
        private long preparedFrame = Long.MIN_VALUE;
        private long lastUsedFrame = Long.MIN_VALUE;

        private BackdropSlot(int strengthBits) {
            this.strengthBits = strengthBits;
        }
    }

    /** Saves only the state changed by a single blur/glass composite draw. */
    private static final class CompositeState {
        private int program;
        private int vao;
        private int arrayBuffer;
        private int activeTexture;
        private int texture0;
        private int sampler0;
        private int blendSrcRgb;
        private int blendDstRgb;
        private int blendSrcAlpha;
        private int blendDstAlpha;
        private boolean blend;
        private boolean depthTest;
        private boolean cullFace;
        private boolean depthMask;

        private void capture() {
            program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
            vao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
            arrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
            activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            texture0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            sampler0 = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
            GL13.glActiveTexture(activeTexture);
            blend = GL11.glIsEnabled(GL11.GL_BLEND);
            depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
            cullFace = GL11.glIsEnabled(GL11.GL_CULL_FACE);
            depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
            blendSrcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
            blendDstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
            blendSrcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
            blendDstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        }

        private void restore() {
            GL20.glUseProgram(program);
            GL30.glBindVertexArray(vao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, arrayBuffer);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture0);
            GL33.glBindSampler(0, sampler0);
            GL13.glActiveTexture(activeTexture);
            setEnabled(GL11.GL_BLEND, blend);
            GL14.glBlendFuncSeparate(blendSrcRgb, blendDstRgb, blendSrcAlpha, blendDstAlpha);
            setEnabled(GL11.GL_DEPTH_TEST, depthTest);
            setEnabled(GL11.GL_CULL_FACE, cullFace);
            GL11.glDepthMask(depthMask);
        }
    }

    /** Saves exactly the state changed by backdrop allocation and Gaussian passes. */
    private static final class BackdropState {
        private int drawFramebuffer;
        private int readFramebuffer;
        private final int[] viewport = new int[4];
        private int program;
        private int vao;
        private int arrayBuffer;
        private int activeTexture;
        private int texture0;
        private int sampler0;
        private boolean blend;
        private boolean depthTest;
        private boolean cullFace;
        private boolean scissorTest;
        private boolean framebufferSrgb;
        private boolean depthMask;
        private boolean colorMaskR;
        private boolean colorMaskG;
        private boolean colorMaskB;
        private boolean colorMaskA;

        private void capture() {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                IntBuffer viewportBuffer = stack.mallocInt(4);
                ByteBuffer colorMask = stack.malloc(4);

                drawFramebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
                readFramebuffer = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
                GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewportBuffer);
                viewport[0] = viewportBuffer.get(0);
                viewport[1] = viewportBuffer.get(1);
                viewport[2] = viewportBuffer.get(2);
                viewport[3] = viewportBuffer.get(3);
                program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
                vao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
                arrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
                activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
                GL13.glActiveTexture(GL13.GL_TEXTURE0);
                texture0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
                sampler0 = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
                GL13.glActiveTexture(activeTexture);
                blend = GL11.glIsEnabled(GL11.GL_BLEND);
                depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
                cullFace = GL11.glIsEnabled(GL11.GL_CULL_FACE);
                scissorTest = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
                framebufferSrgb = GL11.glIsEnabled(GL30.GL_FRAMEBUFFER_SRGB);
                depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
                GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, colorMask);
                colorMaskR = colorMask.get(0) != 0;
                colorMaskG = colorMask.get(1) != 0;
                colorMaskB = colorMask.get(2) != 0;
                colorMaskA = colorMask.get(3) != 0;
            }
        }

        private void restore() {
            GL20.glUseProgram(program);
            GL30.glBindVertexArray(vao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, arrayBuffer);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture0);
            GL33.glBindSampler(0, sampler0);
            GL13.glActiveTexture(activeTexture);
            setEnabled(GL11.GL_BLEND, blend);
            setEnabled(GL11.GL_DEPTH_TEST, depthTest);
            setEnabled(GL11.GL_CULL_FACE, cullFace);
            setEnabled(GL11.GL_SCISSOR_TEST, scissorTest);
            setEnabled(GL30.GL_FRAMEBUFFER_SRGB, framebufferSrgb);
            GL11.glDepthMask(depthMask);
            GL11.glColorMask(colorMaskR, colorMaskG, colorMaskB, colorMaskA);
            GL11.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFramebuffer);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFramebuffer);
        }
    }

    private static void setEnabled(int capability, boolean enabled) {
        if (enabled) GL11.glEnable(capability);
        else GL11.glDisable(capability);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static void deleteProgram(ShaderProgram program) {
        if (program != null) program.delete();
    }
}
