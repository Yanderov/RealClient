package vesence.ui.clickgui.component.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import vesence.renderengine.providers.GlState;
import vesence.renderengine.providers.ShaderProgram;
import vesence.renderengine.render.Renderer2D;

import java.nio.ByteBuffer;

@Environment(EnvType.CLIENT)
public final class GuiMotionBlur {
    private static final String VERTEX_SHADER = "assets/vesence/shaders/core/gui_motion_blur.vsh";
    private static final String ACCUM_SHADER = "assets/vesence/shaders/core/gui_motion_blur_accum.fsh";
    private static final String COMPOSITE_SHADER = "assets/vesence/shaders/core/gui_motion_blur_composite.fsh";

    private static ShaderProgram accumulationProgram;
    private static ShaderProgram compositeProgram;
    private static int vao;
    private static int currentTexture;
    private static final int[] historyTextures = new int[2];
    private static final int[] historyFramebuffers = new int[2];
    private static int historyIndex;
    private static int bufferWidth;
    private static int bufferHeight;
    private static boolean srgbBuffers;
    private static boolean historyValid;
    private static boolean initFailed;
    private static int lastLeft = Integer.MIN_VALUE;
    private static int lastTop = Integer.MIN_VALUE;
    private static long lastFrameNanos;

    private GuiMotionBlur() {
    }

    public static void apply(Renderer2D renderer, float x, float y, float width, float height,
                             float strength, float trailFrames, float trailSoftness) {
        if (renderer == null || width <= 1.0f || height <= 1.0f || strength <= 0.001f) {
            resetHistory();
            return;
        }

        renderer.flush();

        int framebufferWidth = getFramebufferWidth();
        int framebufferHeight = getFramebufferHeight();
        if (framebufferWidth <= 0 || framebufferHeight <= 0) {
            resetHistory();
            return;
        }

        int left = clamp((int) Math.floor(x), 0, framebufferWidth);
        int top = clamp((int) Math.floor(y), 0, framebufferHeight);
        int right = clamp((int) Math.ceil(x + width), 0, framebufferWidth);
        int bottom = clamp((int) Math.ceil(y + height), 0, framebufferHeight);
        int captureWidth = right - left;
        int captureHeight = bottom - top;
        if (captureWidth <= 1 || captureHeight <= 1) {
            resetHistory();
            return;
        }

        GlState.Snapshot state = GlState.push();
        try {
            if (!ensurePrograms()) {
                return;
            }

            boolean useSrgb = state.framebufferSrgbEnabled;
            ensureTargets(captureWidth, captureHeight, useSrgb);
            if (currentTexture == 0 || historyFramebuffers[0] == 0 || historyFramebuffers[1] == 0) {
                return;
            }

            boolean moved = left != lastLeft || top != lastTop;
            if (moved) {
                historyValid = false;
                lastLeft = left;
                lastTop = top;
            }

            captureCurrentFrame(state, left, top, captureWidth, captureHeight, framebufferHeight);

            configureCommonState(useSrgb);
            if (!historyValid) {
                drawAccumulation(historyFramebuffers[0], currentTexture, currentTexture, 0.0f,
                        captureWidth, captureHeight);
                drawAccumulation(historyFramebuffers[1], currentTexture, currentTexture, 0.0f,
                        captureWidth, captureHeight);
                historyIndex = 0;
                historyValid = true;
                lastFrameNanos = System.nanoTime();
                return;
            }

            long now = System.nanoTime();
            float deltaSeconds = lastFrameNanos == 0L
                    ? 1.0f / 60.0f
                    : clamp((now - lastFrameNanos) / 1_000_000_000.0f, 1.0f / 240.0f, 0.1f);
            lastFrameNanos = now;

            float frames = clamp(trailFrames, 1.0f, 10.0f);
            float retentionAt60Fps = (float) Math.exp(-1.0f / frames);
            float persistence = (float) Math.pow(retentionAt60Fps, deltaSeconds * 60.0f);

            int nextHistory = 1 - historyIndex;
            drawAccumulation(historyFramebuffers[nextHistory], currentTexture, historyTextures[historyIndex],
                    persistence, captureWidth, captureHeight);
            drawComposite(state, currentTexture, historyTextures[nextHistory],
                    clamp(strength, 0.0f, 1.0f), clamp(trailSoftness, 1.0f, 10.0f),
                    left, top, captureWidth, captureHeight,
                    framebufferWidth, framebufferHeight);
            historyIndex = nextHistory;
        } catch (Throwable error) {
            System.err.println("[GuiMotionBlur] Render failed: " + error.getMessage());
            historyValid = false;
        } finally {
            GlState.pop(state);
        }
    }

    public static void resetHistory() {
        historyValid = false;
        lastFrameNanos = 0L;
        lastLeft = Integer.MIN_VALUE;
        lastTop = Integer.MIN_VALUE;
    }

    public static void close() {
        resetHistory();
        releaseTargets();
        try {
            if (accumulationProgram != null) accumulationProgram.delete();
            if (compositeProgram != null) compositeProgram.delete();
            if (vao != 0) GL30.glDeleteVertexArrays(vao);
        } catch (Throwable ignored) {
        }
        accumulationProgram = null;
        compositeProgram = null;
        vao = 0;
        initFailed = false;
    }

    private static boolean ensurePrograms() {
        if (accumulationProgram != null && compositeProgram != null && vao != 0) {
            try {
                if (GL20.glIsProgram(accumulationProgram.id())
                        && GL20.glIsProgram(compositeProgram.id())
                        && GL30.glIsVertexArray(vao)) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
            close();
        }
        if (initFailed) return false;

        try {
            accumulationProgram = ShaderProgram.fromResources(VERTEX_SHADER, ACCUM_SHADER);
            compositeProgram = ShaderProgram.fromResources(VERTEX_SHADER, COMPOSITE_SHADER);
            vao = GL30.glGenVertexArrays();
            return true;
        } catch (Throwable error) {
            initFailed = true;
            System.err.println("[GuiMotionBlur] Shader initialization failed: " + error.getMessage());
            close();
            initFailed = true;
            return false;
        }
    }

    private static void ensureTargets(int width, int height, boolean useSrgb) {
        if (width == bufferWidth && height == bufferHeight && useSrgb == srgbBuffers
                && currentTexture != 0 && historyTextures[0] != 0 && historyTextures[1] != 0) {
            return;
        }

        releaseTargets();
        bufferWidth = width;
        bufferHeight = height;
        srgbBuffers = useSrgb;
        int internalFormat = useSrgb ? GL21.GL_SRGB8_ALPHA8 : GL11.GL_RGBA8;

        currentTexture = createTexture(width, height, internalFormat);
        for (int i = 0; i < 2; i++) {
            historyTextures[i] = createTexture(width, height, internalFormat);
            historyFramebuffers[i] = GL30.glGenFramebuffers();
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, historyFramebuffers[i]);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                    GL11.GL_TEXTURE_2D, historyTextures[i], 0);
            GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
            if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
                throw new IllegalStateException("Incomplete Click GUI motion-blur framebuffer");
            }
        }
        historyValid = false;
    }

    private static int createTexture(int width, int height, int internalFormat) {
        int texture = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internalFormat, width, height, 0,
                GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        return texture;
    }

    private static void captureCurrentFrame(GlState.Snapshot state, int left, int top, int width, int height,
                                            int framebufferHeight) {
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, state.drawFramebuffer);
        if (state.drawBuffer != GL11.GL_NONE) {
            GL11.glReadBuffer(state.drawBuffer);
        }
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, currentTexture);
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0,
                left, framebufferHeight - top - height, width, height);
    }

    private static void configureCommonState(boolean useSrgb) {
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDisable(GL11.GL_STENCIL_TEST);
        GL11.glColorMask(true, true, true, true);
        GL11.glDepthMask(false);
        if (useSrgb) GL11.glEnable(GL30.GL_FRAMEBUFFER_SRGB);
        else GL11.glDisable(GL30.GL_FRAMEBUFFER_SRGB);
        GL30.glBindVertexArray(vao);
    }

    private static void drawAccumulation(int targetFramebuffer, int current, int history, float persistence,
                                         int width, int height) {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, targetFramebuffer);
        GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
        GL11.glViewport(0, 0, width, height);

        accumulationProgram.use();
        setRectUniforms(accumulationProgram, 0.0f, 0.0f, width, height, width, height);
        setTexture(accumulationProgram, "uCurrent", current, 0);
        setTexture(accumulationProgram, "uHistory", history, 1);
        int persistenceLocation = accumulationProgram.getUniformLocation("uPersistence");
        if (persistenceLocation != -1) GL20.glUniform1f(persistenceLocation, persistence);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
    }

    private static void drawComposite(GlState.Snapshot state, int current, int history, float strength,
                                      float trailSoftness,
                                      int left, int top, int width, int height,
                                      int framebufferWidth, int framebufferHeight) {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, state.drawFramebuffer);
        if (state.drawBuffer != GL11.GL_NONE) {
            GL11.glDrawBuffer(state.drawBuffer);
        }
        GL11.glViewport(0, 0, framebufferWidth, framebufferHeight);

        compositeProgram.use();
        setRectUniforms(compositeProgram, left, top, width, height, framebufferWidth, framebufferHeight);
        setTexture(compositeProgram, "uCurrent", current, 0);
        setTexture(compositeProgram, "uHistory", history, 1);
        int strengthLocation = compositeProgram.getUniformLocation("uStrength");
        if (strengthLocation != -1) GL20.glUniform1f(strengthLocation, strength);
        int texelLocation = compositeProgram.getUniformLocation("uTexel");
        if (texelLocation != -1) GL20.glUniform2f(texelLocation, 1.0f / width, 1.0f / height);
        int softnessLocation = compositeProgram.getUniformLocation("uTrailSoftness");
        if (softnessLocation != -1) GL20.glUniform1f(softnessLocation, trailSoftness);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
    }

    private static void setRectUniforms(ShaderProgram program, float x, float y, float width, float height,
                                        float viewportWidth, float viewportHeight) {
        int rectLocation = program.getUniformLocation("uRect");
        if (rectLocation != -1) GL20.glUniform4f(rectLocation, x, y, width, height);
        int viewportLocation = program.getUniformLocation("uViewport");
        if (viewportLocation != -1) GL20.glUniform2f(viewportLocation, viewportWidth, viewportHeight);
    }

    private static void setTexture(ShaderProgram program, String uniform, int texture, int unit) {
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        int location = program.getUniformLocation(uniform);
        if (location != -1) GL20.glUniform1i(location, unit);
    }

    private static void releaseTargets() {
        try {
            if (currentTexture != 0) {
                GlState.forgetTexture2D(currentTexture);
                GL11.glDeleteTextures(currentTexture);
            }
            for (int i = 0; i < 2; i++) {
                if (historyTextures[i] != 0) {
                    GlState.forgetTexture2D(historyTextures[i]);
                    GL11.glDeleteTextures(historyTextures[i]);
                }
                if (historyFramebuffers[i] != 0) {
                    GL30.glDeleteFramebuffers(historyFramebuffers[i]);
                }
                historyTextures[i] = 0;
                historyFramebuffers[i] = 0;
            }
        } catch (Throwable ignored) {
        }
        currentTexture = 0;
        bufferWidth = 0;
        bufferHeight = 0;
        historyIndex = 0;
        historyValid = false;
    }

    private static int getFramebufferWidth() {
        net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
        return client != null && client.getWindow() != null ? client.getWindow().getFramebufferWidth() : 0;
    }

    private static int getFramebufferHeight() {
        net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
        return client != null && client.getWindow() != null ? client.getWindow().getFramebufferHeight() : 0;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
