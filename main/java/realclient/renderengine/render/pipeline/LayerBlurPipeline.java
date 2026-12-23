package realclient.renderengine.render.pipeline;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.providers.ShaderProgram;
import realclient.renderengine.render.Renderer2D;

@Environment(EnvType.CLIENT)
public final class LayerBlurPipeline {
    private ShaderProgram shader;
    private int vao;
    private int framebuffer;
    private int texture;
    private int textureWidth;
    private int textureHeight;
    private boolean initializationAttempted;
    private boolean unavailable;

    private int viewportLoc;
    private int drawBoundsLoc;
    private int boundsLoc;
    private int clipBoundsLoc;
    private int textureLoc;
    private int textureSizeLoc;
    private int blurRadiusLoc;
    private int opacityLoc;
    private final float[] transformScratch = new float[9];
    private final int[] clipScratch = new int[4];

    private void ensureInitialized() {
        if (initializationAttempted) return;
        initializationAttempted = true;
        try {
            shader = ShaderProgram.fromResources(
                    "assets/realclient/shaders/core/layer_blur.vsh",
                    "assets/realclient/shaders/core/layer_blur.fsh");
            vao = GL30.glGenVertexArrays();
            framebuffer = GL30.glGenFramebuffers();
            viewportLoc = shader.getUniformLocation("uViewport");
            drawBoundsLoc = shader.getUniformLocation("uDrawBounds");
            boundsLoc = shader.getUniformLocation("uBounds");
            clipBoundsLoc = shader.getUniformLocation("uClipBounds");
            textureLoc = shader.getUniformLocation("uTexture");
            textureSizeLoc = shader.getUniformLocation("uTextureSize");
            blurRadiusLoc = shader.getUniformLocation("uBlurRadius");
            opacityLoc = shader.getUniformLocation("uOpacity");
        } catch (RuntimeException exception) {
            unavailable = true;
            System.err.println("[RealClient] Layer blur shader unavailable: " + exception.getMessage());
        }
    }

    public void draw(Renderer2D renderer, float x, float y, float width, float height,
                     float blurRadius, float opacity, Runnable layerContent) {
        if (layerContent == null || width <= 0.0f || height <= 0.0f || opacity <= 0.002f) return;
        ensureInitialized();
        if (unavailable || shader == null || framebuffer == 0 || blurRadius < 0.5f) {
            renderer.pushAlpha(opacity);
            try {
                layerContent.run();
            } finally {
                renderer.popAlpha();
            }
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        int viewportWidth = client.getWindow().getFramebufferWidth();
        int viewportHeight = client.getWindow().getFramebufferHeight();
        if (viewportWidth <= 0 || viewportHeight <= 0) return;

        float[] transform = transformScratch;
        renderer.copyCurrentTransformMatrix(transform);
        float left = transform[0] * x + transform[1] * y + transform[2];
        float top = transform[3] * x + transform[4] * y + transform[5];
        float right = transform[0] * (x + width) + transform[1] * (y + height) + transform[2];
        float bottom = transform[3] * (x + width) + transform[4] * (y + height) + transform[5];
        if (right < left) { float swap = left; left = right; right = swap; }
        if (bottom < top) { float swap = top; top = bottom; bottom = swap; }
        if (right <= left || bottom <= top) return;

        renderer.flush();
        GlState.Snapshot state = GlState.push();
        try {
            ensureTarget(viewportWidth, viewportHeight);
            if (texture == 0) return;
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
            GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
            GL11.glViewport(0, 0, viewportWidth, viewportHeight);
            GL11.glColorMask(true, true, true, true);
            float capturePadding = Math.max(2.0f, blurRadius + 2.0f);
            int captureLeft = Math.max(0, (int) Math.floor(left - capturePadding));
            int captureTop = Math.max(0, (int) Math.floor(top - capturePadding));
            int captureRight = Math.min(viewportWidth, (int) Math.ceil(right + capturePadding));
            int captureBottom = Math.min(viewportHeight, (int) Math.ceil(bottom + capturePadding));
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(captureLeft, viewportHeight - captureBottom,
                    Math.max(0, captureRight - captureLeft),
                    Math.max(0, captureBottom - captureTop));
            GL11.glClearColor(0.0f, 0.0f, 0.0f, 0.0f);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);

            layerContent.run();
            renderer.flush();
        } finally {
            GlState.pop(state);
        }

        GL11.glEnable(GL11.GL_BLEND);
        GL14.glBlendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA,
                GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        // Rasterize only the layer rect instead of the whole fullscreen triangle:
        // with a dozen HUD panels this was the single biggest GUI frame cost.
        boolean scissorWasEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor((int) Math.floor(left), viewportHeight - (int) Math.ceil(bottom),
                Math.max(1, (int) Math.ceil(right) - (int) Math.floor(left)),
                Math.max(1, (int) Math.ceil(bottom) - (int) Math.floor(top)));

        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        shader.use();
        GL20.glUniform2f(viewportLoc, viewportWidth, viewportHeight);
        GL20.glUniform4f(drawBoundsLoc, left, top, right - left, bottom - top);
        GL20.glUniform4f(boundsLoc, left, top, right - left, bottom - top);
        if (!renderer.copyCurrentClipRect(clipScratch)) {
            GL20.glUniform4f(clipBoundsLoc, 0.0f, 0.0f, viewportWidth, viewportHeight);
        } else {
            GL20.glUniform4f(clipBoundsLoc,
                    clipScratch[0], clipScratch[1], clipScratch[2], clipScratch[3]);
        }
        GL20.glUniform1i(textureLoc, 0);
        GL20.glUniform2f(textureSizeLoc, textureWidth, textureHeight);
        GL20.glUniform1f(blurRadiusLoc, Math.max(0.0f, blurRadius));
        GL20.glUniform1f(opacityLoc, Math.max(0.0f, Math.min(1.0f, opacity)));

        GL30.glBindVertexArray(vao);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        GL30.glBindVertexArray(0);
        if (!scissorWasEnabled) {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
    }

    private void ensureTarget(int width, int height) {
        if (texture != 0 && textureWidth == width && textureHeight == height) return;
        deleteTarget();

        texture = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8,
                width, height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, 0L);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, 33071);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, 33071);

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                GL11.GL_TEXTURE_2D, texture, 0);
        if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
            deleteTarget();
            unavailable = true;
            System.err.println("[RealClient] Layer blur framebuffer is incomplete");
            return;
        }
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        textureWidth = width;
        textureHeight = height;
    }

    private void deleteTarget() {
        if (texture != 0) {
            GlState.forgetTexture2D(texture);
            GL11.glDeleteTextures(texture);
        }
        texture = 0;
        textureWidth = 0;
        textureHeight = 0;
    }

    public void close() {
        deleteTarget();
        if (framebuffer != 0) GL30.glDeleteFramebuffers(framebuffer);
        if (shader != null) shader.delete();
        if (vao != 0) GL30.glDeleteVertexArrays(vao);
        framebuffer = 0;
        shader = null;
        vao = 0;
        unavailable = false;
        initializationAttempted = false;
    }
}
