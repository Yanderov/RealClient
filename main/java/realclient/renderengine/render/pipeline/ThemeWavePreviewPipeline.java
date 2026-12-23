package realclient.renderengine.render.pipeline;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import realclient.module.impl.misc.ClickGui;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.providers.ShaderProgram;
import realclient.renderengine.providers.UiWarpContext;
import realclient.renderengine.render.Renderer2D;

@Environment(EnvType.CLIENT)
public final class ThemeWavePreviewPipeline {
    private ShaderProgram shader;
    private int vao;
    private boolean initializationAttempted;
    private boolean unavailable;

    private int viewportLoc;
    private int drawBoundsLoc;
    private int boundsLoc;
    private int colorALoc;
    private int colorBLoc;
    private int colorCLoc;
    private int colorCountLoc;
    private int singleColorLoc;
    private int timeLoc;
    private int phaseLoc;
    private int opacityLoc;
    private int radiusLoc;
    private int squircleLoc;
    private int squirtLoc;
    private int clipBoundsLoc;
    private int waveModeLoc;
    private int warpActiveLoc;
    private int warpBoundsLoc;
    private int warpParamsLoc;
    private final float[] transformScratch = new float[9];
    private final int[] clipScratch = new int[4];
    private float frameTime;

    private void ensureInitialized() {
        if (initializationAttempted) return;
        initializationAttempted = true;
        try {
            shader = ShaderProgram.fromResources(
                    "assets/realclient/shaders/core/theme_wave_preview.vsh",
                    "assets/realclient/shaders/core/theme_wave_preview.fsh");
            vao = GL30.glGenVertexArrays();
            viewportLoc = shader.getUniformLocation("uViewport");
            drawBoundsLoc = shader.getUniformLocation("uDrawBounds");
            boundsLoc = shader.getUniformLocation("uBounds");
            colorALoc = shader.getUniformLocation("uColorA");
            colorBLoc = shader.getUniformLocation("uColorB");
            colorCLoc = shader.getUniformLocation("uColorC");
            colorCountLoc = shader.getUniformLocation("uColorCount");
            singleColorLoc = shader.getUniformLocation("uSingleColor");
            timeLoc = shader.getUniformLocation("uTime");
            phaseLoc = shader.getUniformLocation("uPhase");
            opacityLoc = shader.getUniformLocation("uOpacity");
            radiusLoc = shader.getUniformLocation("uRadius");
            squircleLoc = shader.getUniformLocation("uSquircle");
            squirtLoc = shader.getUniformLocation("uSquirt");
            clipBoundsLoc = shader.getUniformLocation("uClipBounds");
            waveModeLoc = shader.getUniformLocation("uWaveMode");
            warpActiveLoc = shader.getUniformLocation("uWarpActive");
            warpBoundsLoc = shader.getUniformLocation("uWarpBounds");
            warpParamsLoc = shader.getUniformLocation("uWarpParams");
        } catch (RuntimeException exception) {
            unavailable = true;
            System.err.println("[RealClient] Theme preview shader unavailable: " + exception.getMessage());
        }
    }

    public void draw(Renderer2D renderer, float x, float y, float width, float height,
                     int[] palette, boolean singleColor, float opacity, int themeIndex) {
        drawInternal(renderer, x, y, width, height, palette, singleColor,
                opacity, themeIndex, 5f, true);
    }

    public void drawCircleWave(Renderer2D renderer, float x, float y, float size,
                               int[] palette, boolean singleColor, float opacity,
                               int themeIndex) {
        drawInternal(renderer, x, y, size, size, palette, singleColor,
                opacity, themeIndex, size * 0.5f, true);
    }

    public void drawSurface(Renderer2D renderer, float x, float y, float width, float height,
                            int[] palette, boolean singleColor, float opacity,
                            float radius, int themeIndex) {
        drawInternal(renderer, x, y, width, height, palette, singleColor,
                opacity, themeIndex, radius, false);
    }

    public void drawCircleSurface(Renderer2D renderer, float x, float y, float size,
                                  int[] palette, boolean singleColor, float opacity,
                                  int themeIndex) {
        drawInternal(renderer, x, y, size, size, palette, singleColor,
                opacity, themeIndex, size * 0.5f, false, true);
    }

    private void drawInternal(Renderer2D renderer, float x, float y, float width, float height,
                              int[] palette, boolean singleColor, float opacity,
                              int themeIndex, float radius, boolean waveMode) {
        drawInternal(renderer, x, y, width, height, palette, singleColor, opacity,
                themeIndex, radius, waveMode, false);
    }

    private void drawInternal(Renderer2D renderer, float x, float y, float width, float height,
                              int[] palette, boolean singleColor, float opacity,
                              int themeIndex, float radius, boolean waveMode,
                              boolean forceRound) {
        if (width <= 0f || height <= 0f || opacity <= 0f) return;
        if (palette == null || palette.length == 0) return;
        ensureInitialized();
        if (unavailable || shader == null) return;

        int viewportWidth = renderer.getFrameWidth();
        int viewportHeight = renderer.getFrameHeight();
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
            int colorA = palette[0];
            int colorB = palette[Math.min(1, palette.length - 1)];
            int colorC = palette[Math.min(2, palette.length - 1)];
            setColor(colorALoc, colorA);
            setColor(colorBLoc, colorB);
            setColor(colorCLoc, colorC);
            GL20.glUniform1i(colorCountLoc, Math.min(3, palette.length));
            GL20.glUniform1i(singleColorLoc, singleColor ? 1 : 0);

            frameTime = (System.nanoTime() % 1_000_000_000_000L) / 240_000_000f;
            GL20.glUniform1f(timeLoc, frameTime);
            GL20.glUniform1f(phaseLoc, themeIndex * 0.72f);
            GL20.glUniform1f(opacityLoc, Math.min(1f, opacity * renderer.getCurrentAlphaMultiplier()));
            GL20.glUniform1f(radiusLoc, radius * Math.min(Math.abs(transform[0]), Math.abs(transform[4])));
            boolean squircle = !forceRound && !waveMode && ClickGui.isGuiSquircle();
            GL20.glUniform1i(squircleLoc, squircle ? 1 : 0);
            GL20.glUniform1f(squirtLoc, squircle ? ClickGui.getGuiSquirt() : 2.0f);
            GL20.glUniform1i(waveModeLoc, waveMode ? 1 : 0);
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
            if (!renderer.copyCurrentClipRect(clipScratch)) {
                GL20.glUniform4f(clipBoundsLoc, 0f, 0f, viewportWidth, viewportHeight);
            } else {
                GL20.glUniform4f(clipBoundsLoc,
                        clipScratch[0], clipScratch[1], clipScratch[2], clipScratch[3]);
            }

            GL30.glBindVertexArray(vao);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
            GL30.glBindVertexArray(0);
        } finally {
            GlState.pop(state);
        }
    }

    private static void setColor(int location, int color) {
        GL20.glUniform3f(location,
                ((color >> 16) & 0xFF) / 255f,
                ((color >> 8) & 0xFF) / 255f,
                (color & 0xFF) / 255f);
    }
}
