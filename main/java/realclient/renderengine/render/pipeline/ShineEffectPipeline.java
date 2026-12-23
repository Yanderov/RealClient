package realclient.renderengine.render.pipeline;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import realclient.RealClient;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.providers.ShaderProgram;
import realclient.renderengine.providers.UiWarpContext;
import realclient.renderengine.render.Renderer2D;

@Environment(EnvType.CLIENT)
public final class ShineEffectPipeline {
    private static final ShineEffectPipeline INSTANCE = new ShineEffectPipeline();

    private ShaderProgram shader;
    private int vao;
    private boolean initializationAttempted;
    private boolean unavailable;

    private int viewportLoc;
    private int drawBoundsLoc;
    private int boundsLoc;
    private int clipBoundsLoc;
    private int opacityLoc;
    private int radiusLoc;
    private int timeLoc;
    private int warpActiveLoc;
    private int warpBoundsLoc;
    private int warpParamsLoc;
    private final float[] transformScratch = new float[9];
    private final int[] clipScratch = new int[4];
    private long timeFrame = Long.MIN_VALUE;
    private float frameTime;

    private ShineEffectPipeline() {
    }

    public static ShineEffectPipeline getInstance() {
        return INSTANCE;
    }

    private void ensureInitialized() {
        if (initializationAttempted) return;
        initializationAttempted = true;
        try {
            shader = ShaderProgram.fromResources(
                    "assets/realclient/shaders/core/shine_effect.vsh",
                    "assets/realclient/shaders/core/shine_effect.fsh");
            vao = GL30.glGenVertexArrays();
            viewportLoc = shader.getUniformLocation("uViewport");
            drawBoundsLoc = shader.getUniformLocation("uDrawBounds");
            boundsLoc = shader.getUniformLocation("uBounds");
            clipBoundsLoc = shader.getUniformLocation("uClipBounds");
            opacityLoc = shader.getUniformLocation("uOpacity");
            radiusLoc = shader.getUniformLocation("uRadius");
            timeLoc = shader.getUniformLocation("uTime");
            warpActiveLoc = shader.getUniformLocation("uWarpActive");
            warpBoundsLoc = shader.getUniformLocation("uWarpBounds");
            warpParamsLoc = shader.getUniformLocation("uWarpParams");
        } catch (RuntimeException exception) {
            unavailable = true;
            System.err.println("[RealClient] Shine shader unavailable: " + exception.getMessage());
        }
    }

    public void draw(Renderer2D renderer, float x, float y, float width, float height,
                     float rounding, float opacity) {
        if (width <= 0f || height <= 0f || opacity <= 0f) return;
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
        float right = transform[0] * (x + width)
                + transform[1] * (y + height) + transform[2];
        float bottom = transform[3] * (x + width)
                + transform[4] * (y + height) + transform[5];
        if (right <= left || bottom <= top) return;

        renderer.flush();
        GlState.Snapshot state = GlState.push();
        try {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, state.drawFramebuffer);
            GL11.glViewport(0, 0, viewportWidth, viewportHeight);
            GL11.glEnable(GL11.GL_BLEND);
            GL14.glBlendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA,
                    GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);

            boolean warpActive = UiWarpContext.isActive();
            shader.use();
            GL20.glUniform2f(viewportLoc, viewportWidth, viewportHeight);
            if (warpActive) {
                GL20.glUniform4f(drawBoundsLoc, 0f, 0f, viewportWidth, viewportHeight);
            } else {
                GL20.glUniform4f(drawBoundsLoc, left, top, right - left, bottom - top);
            }
            GL20.glUniform4f(boundsLoc, left, top, right - left, bottom - top);
            if (!renderer.copyCurrentClipRect(clipScratch)) {
                GL20.glUniform4f(clipBoundsLoc, 0f, 0f, viewportWidth, viewportHeight);
            } else {
                GL20.glUniform4f(clipBoundsLoc,
                        clipScratch[0], clipScratch[1], clipScratch[2], clipScratch[3]);
            }
            GL20.glUniform1f(opacityLoc,
                    Math.min(1f, opacity * renderer.getCurrentAlphaMultiplier()));
            GL20.glUniform1f(radiusLoc,
                    rounding * Math.min(Math.abs(transform[0]), Math.abs(transform[4])));
            long frame = RealClient.getRenderFrameId();
            if (frame != timeFrame) {
                timeFrame = frame;
                frameTime = (System.nanoTime() % 40_000_000_000L) / 1_000_000_000f;
            }
            GL20.glUniform1f(timeLoc, frameTime);
            GL20.glUniform1i(warpActiveLoc, warpActive ? 1 : 0);
            if (warpActive) {
                GL20.glUniform4f(
                        warpBoundsLoc,
                        UiWarpContext.getLeft(), UiWarpContext.getTop(),
                        UiWarpContext.getWidth(), UiWarpContext.getHeight());
                GL20.glUniform4f(
                        warpParamsLoc,
                        UiWarpContext.getTopScale(), UiWarpContext.getBottomScale(),
                        UiWarpContext.getVerticalScale(), UiWarpContext.getOffsetY());
            }

            GL30.glBindVertexArray(vao);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        } finally {
            GlState.pop(state);
        }
    }
}
