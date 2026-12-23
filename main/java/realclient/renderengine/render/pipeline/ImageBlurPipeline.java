package realclient.renderengine.render.pipeline;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import realclient.renderengine.providers.ShaderProgram;
import realclient.renderengine.render.Renderer2D;

@Environment(EnvType.CLIENT)
public final class ImageBlurPipeline {
    private ShaderProgram shader;
    private int vao;
    private boolean initializationAttempted;
    private boolean unavailable;

    private int viewportLoc;
    private int drawBoundsLoc;
    private int boundsLoc;
    private int clipBoundsLoc;
    private int textureLoc;
    private int textureSizeLoc;
    private int blurRadiusLoc;
    private int tintLoc;
    private final float[] transformScratch = new float[9];
    private final int[] clipScratch = new int[4];
    private int cachedTexture;
    private int cachedTextureWidth;
    private int cachedTextureHeight;

    private void ensureInitialized() {
        if (initializationAttempted) return;
        initializationAttempted = true;
        try {
            shader = ShaderProgram.fromResources(
                    "assets/realclient/shaders/core/image_blur.vsh",
                    "assets/realclient/shaders/core/image_blur.fsh");
            vao = GL30.glGenVertexArrays();
            viewportLoc = shader.getUniformLocation("uViewport");
            drawBoundsLoc = shader.getUniformLocation("uDrawBounds");
            boundsLoc = shader.getUniformLocation("uBounds");
            clipBoundsLoc = shader.getUniformLocation("uClipBounds");
            textureLoc = shader.getUniformLocation("uTexture");
            textureSizeLoc = shader.getUniformLocation("uTextureSize");
            blurRadiusLoc = shader.getUniformLocation("uBlurRadius");
            tintLoc = shader.getUniformLocation("uTint");
        } catch (RuntimeException exception) {
            unavailable = true;
            System.err.println("[RealClient] Image blur shader unavailable: " + exception.getMessage());
        }
    }

    public void draw(Renderer2D renderer, int texture, float x, float y, float width, float height,
                     float blurRadius, int tint) {
        if (texture <= 0 || width <= 0.0f || height <= 0.0f || blurRadius <= 0.0f) return;
        ensureInitialized();
        if (unavailable || shader == null) return;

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
        GL11.glEnable(GL11.GL_BLEND);
        GL14.glBlendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA,
                GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);

        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        if (cachedTexture != texture) {
            cachedTexture = texture;
            cachedTextureWidth = Math.max(1, GL11.glGetTexLevelParameteri(
                    GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH));
            cachedTextureHeight = Math.max(1, GL11.glGetTexLevelParameteri(
                    GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT));
        }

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
        GL20.glUniform2f(textureSizeLoc, cachedTextureWidth, cachedTextureHeight);
        GL20.glUniform1f(blurRadiusLoc, blurRadius);
        setColor(tintLoc, tint, renderer.getCurrentAlphaMultiplier());

        GL30.glBindVertexArray(vao);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        GL30.glBindVertexArray(0);
    }

    private static void setColor(int location, int color, float alphaMultiplier) {
        GL20.glUniform4f(location,
                ((color >> 16) & 0xFF) / 255.0f,
                ((color >> 8) & 0xFF) / 255.0f,
                (color & 0xFF) / 255.0f,
                ((color >>> 24) & 0xFF) / 255.0f * alphaMultiplier);
    }

    public void close() {
        if (shader != null) shader.delete();
        if (vao != 0) GL30.glDeleteVertexArrays(vao);
        shader = null;
        vao = 0;
        unavailable = false;
        initializationAttempted = false;
        cachedTexture = 0;
        cachedTextureWidth = cachedTextureHeight = 0;
    }
}
