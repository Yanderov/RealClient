package realclient.renderengine.shaders;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.GlTexture;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import java.util.HashMap;
import java.util.Map;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.providers.ResourceUtils;
import realclient.renderengine.providers.ShaderProgram;

@Environment(EnvType.CLIENT)
public final class ShaderEspPipeline {

    private static final int[] singleColorPalette = new int[1];
    private static final int[] dualColorPalette = new int[2];
    private static final float[] QUAD_VERTICES = {
            0.0f, 0.0f, 0.0f, 0.0f, 1.0f,
            0.0f, 1.0f, 0.0f, 0.0f, 0.0f,
            1.0f, 1.0f, 0.0f, 1.0f, 0.0f,
            1.0f, 0.0f, 0.0f, 1.0f, 1.0f
    };

    private static ShaderProgram gradientProgram;
    private static ShaderProgram outlineProgram;
    private static ShaderProgram kawaseDownProgram;
    private static ShaderProgram kawaseUpProgram;
    private static ShaderProgram proximityDissolveProgram;
    private static ShaderProgram proximityDissolveMaskProgram;
    private static ShaderProgram outlineSeedProgram;
    private static ShaderProgram outlineJumpProgram;
    private static ShaderProgram outlineCompositeProgram;
    private static final Map<String, ShaderProgram> silentrotChamsPrograms = new HashMap<>();

    private static int vao;
    private static int vbo;
    private static int ibo;
    private static boolean initialized;

    private static final RenderTarget[] bloomTargets = new RenderTarget[8];
    private static RenderTarget proximityDissolveMaskTarget;
    private static RenderTarget outlineSeedTargetA;
    private static RenderTarget outlineSeedTargetB;
    private static RenderTarget chamsSceneTarget;
    private static int activeDissolveMaskTexture;
    private static int preparedDissolveSource;
    private static int preparedDissolveOpacityBits;
    private static int preparedDissolveTimeBits;
    private static int bloomIterations = -1;

    private static int frameFramebufferWidth;
    private static int frameFramebufferHeight;

    private static boolean frameRegionActive;
    private static int frameRegionMinX;
    private static int frameRegionMinY;
    private static int frameRegionMaxX;
    private static int frameRegionMaxY;
    private static int configuredPositionLocation = -2;
    private static int configuredUvLocation = -2;
    private static int activeProgramId;

    private ShaderEspPipeline() {
    }

    public static void reset() {
        deleteProgram(gradientProgram);
        deleteProgram(outlineProgram);
        deleteProgram(kawaseDownProgram);
        deleteProgram(kawaseUpProgram);
        deleteProgram(proximityDissolveProgram);
        deleteProgram(proximityDissolveMaskProgram);
        deleteProgram(outlineSeedProgram);
        deleteProgram(outlineJumpProgram);
        deleteProgram(outlineCompositeProgram);
        for (ShaderProgram program : silentrotChamsPrograms.values()) {
            deleteProgram(program);
        }
        silentrotChamsPrograms.clear();
        gradientProgram = null;
        outlineProgram = null;
        kawaseDownProgram = null;
        kawaseUpProgram = null;
        proximityDissolveProgram = null;
        proximityDissolveMaskProgram = null;
        outlineSeedProgram = null;
        outlineJumpProgram = null;
        outlineCompositeProgram = null;

        for (int i = 0; i < bloomTargets.length; i++) {
            if (bloomTargets[i] != null) {
                bloomTargets[i].delete();
                bloomTargets[i] = null;
            }
        }
        if (proximityDissolveMaskTarget != null) {
            proximityDissolveMaskTarget.delete();
            proximityDissolveMaskTarget = null;
        }
        if (outlineSeedTargetA != null) {
            outlineSeedTargetA.delete();
            outlineSeedTargetA = null;
        }
        if (outlineSeedTargetB != null) {
            outlineSeedTargetB.delete();
            outlineSeedTargetB = null;
        }
        if (chamsSceneTarget != null) {
            chamsSceneTarget.delete();
            chamsSceneTarget = null;
        }
        activeDissolveMaskTexture = 0;
        preparedDissolveSource = 0;
        bloomIterations = -1;
        frameFramebufferWidth = 0;
        frameFramebufferHeight = 0;
        frameRegionActive = false;
        configuredPositionLocation = configuredUvLocation = -2;
        activeProgramId = 0;
        if (vao != 0) {
            try { GL30.glDeleteVertexArrays(vao); } catch (Exception ignored) {}
            vao = 0;
        }
        if (vbo != 0) {
            try { GL15.glDeleteBuffers(vbo); } catch (Exception ignored) {}
            vbo = 0;
        }
        if (ibo != 0) {
            try { GL15.glDeleteBuffers(ibo); } catch (Exception ignored) {}
            ibo = 0;
        }
        initialized = false;
    }

    private static void deleteProgram(ShaderProgram program) {
        if (program != null) {
            try { program.delete(); } catch (Exception ignored) {}
        }
    }

    private static ShaderProgram loadProgram(String fragment) {
        try {
            return ShaderProgram.fromResources(
                    "assets/realclient/shaders/core/esp.vsh",
                    "assets/realclient/shaders/core/" + fragment);
        } catch (RuntimeException e) {
            System.err.println("[RealClient][ShaderESP] Failed to load shader " + fragment + ": " + e.getMessage());
            return null;
        }
    }

    private static void ensureInitialized() {
        if (initialized) {
            return;
        }
        gradientProgram = loadProgram("esp_gradient.fsh");
        outlineProgram = loadProgram("esp_outline.fsh");
        kawaseDownProgram = loadProgram("esp_kawase_down.fsh");
        kawaseUpProgram = loadProgram("esp_kawase_up.fsh");
        proximityDissolveProgram = loadProgram("esp_proximity_dissolve.fsh");
        proximityDissolveMaskProgram = loadProgram("esp_proximity_dissolve_mask.fsh");
        outlineSeedProgram = loadProgram("esp_outline_seed.fsh");
        outlineJumpProgram = loadProgram("esp_outline_jump.fsh");
        outlineCompositeProgram = loadProgram("esp_outline_composite.fsh");

        vao = GL30.glGenVertexArrays();
        vbo = GL15.glGenBuffers();
        ibo = GL15.glGenBuffers();
        GL30.glBindVertexArray(vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, QUAD_VERTICES, GL15.GL_STATIC_DRAW);
        GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, ibo);
        GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, new int[]{0, 1, 2, 0, 2, 3}, GL15.GL_STATIC_DRAW);
        GL30.glBindVertexArray(0);
        initialized = true;
    }

    public static boolean isReady() {
        ensureInitialized();
        return gradientProgram != null && outlineProgram != null
                && kawaseDownProgram != null && kawaseUpProgram != null
                && proximityDissolveProgram != null
                && proximityDissolveMaskProgram != null && outlineSeedProgram != null
                && outlineJumpProgram != null && outlineCompositeProgram != null;
    }

    public static void drawTinted(int textureId, int colorTop, int colorBottom,
                                  float w, float h, boolean animate, float yOffset, float gradStrength) {
        drawTinted(textureId, colorTop, colorBottom, w, h, animate, yOffset, gradStrength, false, false, 1.0f, 0.0f);
    }

    public static void drawBloomTinted(int textureId, int color, float w, float h) {
        drawTinted(textureId, color, color, w, h, false, 0.0f, 0.0f, true, false, 1.0f, 0.0f);
    }

    public static void drawDissolvingTinted(int textureId, int colorTop, int colorBottom,
                                             float w, float h, boolean animate, float yOffset, float gradStrength,
                                             float dissolveOpacity, float dissolveTime) {
        drawTinted(textureId, colorTop, colorBottom, w, h, animate, yOffset, gradStrength, false,
                true, dissolveOpacity, dissolveTime);
    }

    public static void drawDissolvingBloomTinted(int textureId, int color, float w, float h,
                                                  float dissolveOpacity, float dissolveTime) {
        drawTinted(textureId, color, color, w, h, false, 0.0f, 0.0f, true,
                true, dissolveOpacity, dissolveTime);
    }

    public static void drawPaletteTinted(int textureId, int[] palette, float w, float h,
                                         float yOffset, boolean dissolve,
                                         float dissolveOpacity, float dissolveTime) {
        drawPaletteTinted(textureId, palette, w, h, yOffset, false,
                dissolve, dissolveOpacity, dissolveTime);
    }

    public static void drawPaletteBloomTinted(int textureId, int[] palette, float w, float h,
                                              boolean dissolve, float dissolveOpacity, float dissolveTime) {
        drawPaletteTinted(textureId, palette, w, h, 0.0f, true,
                dissolve, dissolveOpacity, dissolveTime);
    }

    public static int captureChamsScene() {
        ensureInitialized();
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getFramebuffer() == null
                || !(client.getFramebuffer().getColorAttachment() instanceof GlTexture colorTexture)) return 0;
        int width = framebufferWidth();
        int height = framebufferHeight();
        chamsSceneTarget = ensureTarget(chamsSceneTarget, width, height);
        if (chamsSceneTarget == null || chamsSceneTarget.texture <= 0) return 0;

        int previousRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int previousDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int readFramebuffer = GL30.glGenFramebuffers();
        try {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFramebuffer);
            GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                    GL11.GL_TEXTURE_2D, colorTexture.getGlId(), 0);
            GL30.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, chamsSceneTarget.fbo);
            GL30.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
            GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height,
                    GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
            return chamsSceneTarget.texture;
        } finally {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previousRead);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previousDraw);
            GL30.glDeleteFramebuffers(readFramebuffer);
        }
    }

    public static void drawSilentChams(GlState.Snapshot snapshot, int maskTexture, int sceneTexture, int color, String shaderStyle,
                                       boolean originalTexture, boolean shaderFill, boolean solid, boolean glass, boolean outline,
                                       boolean glow, boolean internal, boolean mirror, boolean additiveGlow,
                                       float opacity, float time, float outlineThickness, float glowRadius,
                                       float glowStrength, float glassBlur, float w, float h) {
        ensureInitialized();
        if (maskTexture <= 0) return;
        int fillColor = withAlpha(color, opacity * (originalTexture ? 0.42F : 1.0F));
        int edgeColor = withAlpha(color, opacity);
        int blurredMask = 0;
        if (internal || glow) {
            int iterations = Math.max(1, Math.min(4, (int) Math.ceil(Math.max(1.0F, glowRadius * 2.0F) / 2.0F)));
            float blurOffset = Math.max(0.5F, Math.min(4.0F, glowRadius * 2.0F));
            blurredMask = renderBloom(maskTexture, iterations, blurOffset, 1.0F);
        }

        if (glass && sceneTexture > 0) {
            int glassScene = sceneTexture;
            if (glassBlur > 0.01F) {
                int iterations = Math.max(1, Math.min(3, (int) Math.ceil(glassBlur / 16.0F)));
                glassScene = renderShaderEspBlur(sceneTexture, iterations,
                        Math.max(0.5F, Math.min(4.0F, glassBlur / 8.0F)), 1.0F);
            }
            drawChamsStyle(snapshot, "glass", maskTexture, glassScene, fillColor, time, mirror,
                    outlineThickness, glowStrength, w, h, false);
        }
        if (solid) drawChamsStyle(snapshot, "solid", maskTexture, 0, fillColor, time, mirror,
                outlineThickness, glowStrength, w, h, false);
        if (shaderFill) {
            String style = switch (shaderStyle == null ? "" : shaderStyle.toLowerCase()) {
                case "nebula" -> "nebula";
                case "hologram" -> "hologram";
                case "magma" -> "magma";
                default -> "plasma";
            };
            drawChamsStyle(snapshot, style, maskTexture, 0, fillColor, time, mirror,
                    outlineThickness, glowStrength, w, h, false);
        }
        if (internal && blurredMask > 0) {
            drawChamsStyle(snapshot, "internal", maskTexture, blurredMask, edgeColor, time, mirror,
                    outlineThickness, glowStrength, w, h, false);
        }
        if (outline) drawChamsStyle(snapshot, "outline", maskTexture, 0, edgeColor, time, mirror,
                outlineThickness, glowStrength, w, h, false);
        if (glow && blurredMask > 0) drawChamsStyle(snapshot, "glow", maskTexture, blurredMask, edgeColor, time, mirror,
                outlineThickness, glowStrength, w, h, additiveGlow);
    }

    private static void drawChamsStyle(GlState.Snapshot snapshot, String style, int maskTexture,
                                       int auxiliaryTexture, int color,
                                       float time, boolean mirror, float outlineThickness, float glowStrength,
                                       float w, float h, boolean additive) {
        ShaderProgram program = loadSilentChamsProgram(style);
        if (program == null) return;
        bindMainTarget(snapshot, Math.max(1, Math.round(w)), Math.max(1, Math.round(h)));
        useProgram(program);
        int maskLocation = program.getUniformLocation("MaskSampler");
        if (maskLocation >= 0) GL20.glUniform1i(maskLocation, 0);
        int blurLocation = program.getUniformLocation("BlurredSampler");
        if (blurLocation >= 0) GL20.glUniform1i(blurLocation, 1);
        int sceneLocation = program.getUniformLocation("SceneSampler");
        if (sceneLocation >= 0) GL20.glUniform1i(sceneLocation, 1);
        setUniformRgba(program, "ChamsColor", color);
        GL20.glUniform4f(program.getUniformLocation("ChamsParams"), time, mirror ? 1.0F : 0.0F,
                outlineThickness, glowStrength);
        if (additive) {
            GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
        }
        bindTexture(GL13.GL_TEXTURE0, maskTexture);
        if (auxiliaryTexture > 0) bindTexture(GL13.GL_TEXTURE1, auxiliaryTexture);
        drawQuad(program, 0.0F, 0.0F, w, h);
        if (auxiliaryTexture > 0) bindTexture(GL13.GL_TEXTURE1, 0);
        bindTexture(GL13.GL_TEXTURE0, 0);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
    }

    private static ShaderProgram loadSilentChamsProgram(String style) {
        ShaderProgram existing = silentrotChamsPrograms.get(style);
        if (existing != null) return existing;
        try {
            String vertex = ResourceUtils.readText("assets/realclient/shaders/core/esp.vsh");
            String fragment = ResourceUtils.readText("assets/realclient/shaders/core/chams_" + style + ".fsh");
            if (fragment.contains("#include <silentrot:stable_noise.glsl>")) {
                fragment = fragment.replace("#include <silentrot:stable_noise.glsl>",
                        ResourceUtils.readText("assets/realclient/shaders/core/stable_noise.glsl"));
            }
            fragment = fragment.replace("layout(location = 0) in vec2 uv;", "in vec2 texCoord0;\n#define uv texCoord0")
                    .replace("layout(location=0) in vec2 uv;", "in vec2 texCoord0;\n#define uv texCoord0");
            fragment = fragment.replaceAll("(?s)layout\\s*\\(std140\\)\\s*uniform\\s+ChamsStyle\\s*\\{\\s*vec4\\s+ChamsColor\\s*;\\s*vec4\\s+ChamsParams\\s*;\\s*\\};",
                    "uniform vec4 ChamsColor;\nuniform vec4 ChamsParams;");
            ShaderProgram loaded = new ShaderProgram(vertex, fragment);
            silentrotChamsPrograms.put(style, loaded);
            return loaded;
        } catch (RuntimeException error) {
            System.err.println("[RealClient][ShaderESP] Failed to load Silent Chams shader " + style + ": " + error.getMessage());
            return null;
        }
    }

    private static int withAlpha(int color, float opacity) {
        int sourceAlpha = (color >>> 24) & 0xFF;
        if (sourceAlpha == 0) sourceAlpha = 255;
        int alpha = Math.max(0, Math.min(255, Math.round(sourceAlpha * opacity)));
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    public static boolean prepareProximityDissolveMask(int sourceTexture, float opacity, float time) {
        ensureInitialized();
        activeDissolveMaskTexture = 0;
        if (sourceTexture <= 0) return false;

        int width = framebufferWidth();
        int height = framebufferHeight();
        proximityDissolveMaskTarget = ensureTarget(proximityDissolveMaskTarget, width, height);
        if (proximityDissolveMaskTarget == null || proximityDissolveMaskTarget.texture <= 0) return false;
        int opacityBits = Float.floatToIntBits(opacity);
        int timeBits = Float.floatToIntBits(time);
        if (preparedDissolveSource == sourceTexture
                && preparedDissolveOpacityBits == opacityBits
                && preparedDissolveTimeBits == timeBits) {
            activeDissolveMaskTexture = proximityDissolveMaskTarget.texture;
            return true;
        }

        RenderTarget target = proximityDissolveMaskTarget;
        GlState.Snapshot state = GlState.pushShaderPass(5);
        try {
        setupTarget(target);

        useProgram(proximityDissolveMaskProgram);
        GL20.glUniform1i(proximityDissolveMaskProgram.getUniformLocation("Sampler0"), 0);
        GL20.glUniform1f(proximityDissolveMaskProgram.getUniformLocation("opacity"), opacity);
        GL20.glUniform1f(proximityDissolveMaskProgram.getUniformLocation("time"), time);
        bindTexture(GL13.GL_TEXTURE0, sourceTexture);
        drawQuad(proximityDissolveMaskProgram, 0.0f, 0.0f, target.width, target.height);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        activeDissolveMaskTexture = target.texture;
        preparedDissolveSource = sourceTexture;
        preparedDissolveOpacityBits = opacityBits;
        preparedDissolveTimeBits = timeBits;
        return true;
        } finally {
            GlState.pop(state);
            activeProgramId = 0;
        }
    }

    public static void drawProximityDissolve(int sourceTexture, int accentColor, float opacity, float time,
                                             float w, float h) {
        ensureInitialized();
        if (sourceTexture <= 0 || activeDissolveMaskTexture <= 0) return;

        ShaderProgram program = proximityDissolveProgram;
        useProgram(program);
        GL20.glUniform1i(program.getUniformLocation("Sampler0"), 0);
        GL20.glUniform1i(program.getUniformLocation("DissolveMask"), 2);
        setUniformRgb(program, "accentColor", accentColor);
        GL20.glUniform1f(program.getUniformLocation("opacity"), opacity);
        GL20.glUniform1f(program.getUniformLocation("time"), time);
        bindTexture(GL13.GL_TEXTURE0, sourceTexture);
        bindTexture(GL13.GL_TEXTURE2, activeDissolveMaskTexture);
        drawQuad(program, 0.0f, 0.0f, w, h);
        bindTexture(GL13.GL_TEXTURE2, 0);
        bindTexture(GL13.GL_TEXTURE0, 0);
    }

    private static void drawTinted(int textureId, int colorTop, int colorBottom,
                                   float w, float h, boolean animate, float yOffset, float gradStrength,
                                   boolean useTextureAlpha, boolean dissolve, float dissolveOpacity, float dissolveTime) {
        int[] palette;
        if (animate) {
            dualColorPalette[0] = colorTop;
            dualColorPalette[1] = colorBottom;
            palette = dualColorPalette;
        } else {
            singleColorPalette[0] = colorTop;
            palette = singleColorPalette;
        }
        drawPaletteTinted(textureId, palette, w, h, yOffset, useTextureAlpha,
                dissolve, dissolveOpacity, dissolveTime, animate, gradStrength);
    }

    private static void drawPaletteTinted(int textureId, int[] palette,
                                          float w, float h, float yOffset,
                                          boolean useTextureAlpha, boolean dissolve,
                                          float dissolveOpacity, float dissolveTime) {
        drawPaletteTinted(textureId, palette, w, h, yOffset, useTextureAlpha,
                dissolve, dissolveOpacity, dissolveTime, false, 0.0f);
    }

    private static void drawPaletteTinted(int textureId, int[] palette,
                                          float w, float h, float yOffset,
                                          boolean useTextureAlpha, boolean dissolve,
                                          float dissolveOpacity, float dissolveTime,
                                          boolean animate, float gradStrength) {
        ensureInitialized();
        if (textureId <= 0 || palette == null || palette.length == 0) return;

        ShaderProgram program = gradientProgram;
        useProgram(program);
        GL20.glUniform1i(program.getUniformLocation("Sampler0"), 0);
        GL20.glUniform2f(program.getUniformLocation("location"), 0.0f, 0.0f);
        GL20.glUniform2f(program.getUniformLocation("rectSize"), w, h);
        GL20.glUniform1f(program.getUniformLocation("yOffset"), yOffset);
        GL20.glUniform1f(program.getUniformLocation("gradStrength"), gradStrength);
        GL20.glUniform1i(program.getUniformLocation("animate"), animate ? 1 : 0);
        GL20.glUniform1i(program.getUniformLocation("maskSource"), useTextureAlpha ? 1 : 0);
        setDissolveUniforms(program, dissolve, dissolveOpacity, dissolveTime);
        setUniformRgba(program, "color1", palette[0]);
        setUniformRgba(program, "color2", palette[Math.min(1, palette.length - 1)]);
        setUniformRgba(program, "color3", palette[Math.min(2, palette.length - 1)]);
        GL20.glUniform1i(program.getUniformLocation("colorCount"), Math.min(3, palette.length));

        bindTexture(GL13.GL_TEXTURE0, textureId);
        drawQuad(program, 0.0f, 0.0f, w, h);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
    }

    public static void drawSharpOutline(int textureId, int color, float thickness, float w, float h) {
        drawSharpOutline(textureId, color, thickness, w, h, false, 1.0f, 0.0f);
    }

    public static void drawDissolvingSharpOutline(int textureId, int color, float thickness, float w, float h,
                                                   float dissolveOpacity, float dissolveTime) {
        drawSharpOutline(textureId, color, thickness, w, h, true, dissolveOpacity, dissolveTime);
    }

    public static void drawPaletteSharpOutline(int textureId, int[] palette, float thickness,
                                               float w, float h, boolean dissolve,
                                               float dissolveOpacity, float dissolveTime) {
        drawSharpOutline(textureId, palette, thickness, w, h,
                dissolve, dissolveOpacity, dissolveTime);
    }

    public static void beginShaderEspFrame() {
        activeDissolveMaskTexture = 0;
        preparedDissolveSource = 0;
        MinecraftClient mc = MinecraftClient.getInstance();
        int currentWidth = Math.max(1, mc.getWindow().getFramebufferWidth());
        int currentHeight = Math.max(1, mc.getWindow().getFramebufferHeight());
        if (frameFramebufferWidth > 0
                && (frameFramebufferWidth != currentWidth || frameFramebufferHeight != currentHeight)) {
            GlState.sanitizeTextureBindings();
        }
        frameFramebufferWidth = currentWidth;
        frameFramebufferHeight = currentHeight;
        frameRegionActive = false;
    }

    public static void setRenderRegion(int minX, int minY, int maxX, int maxY) {
        int width = framebufferWidth();
        int height = framebufferHeight();
        frameRegionMinX = Math.max(0, Math.min(width, minX));
        frameRegionMinY = Math.max(0, Math.min(height, minY));
        frameRegionMaxX = Math.max(frameRegionMinX, Math.min(width, maxX));
        frameRegionMaxY = Math.max(frameRegionMinY, Math.min(height, maxY));
        frameRegionActive = frameRegionMaxX > frameRegionMinX && frameRegionMaxY > frameRegionMinY
                && (frameRegionMinX > 0 || frameRegionMinY > 0
                || frameRegionMaxX < width || frameRegionMaxY < height);
    }

    public static void useFullRenderRegion() {
        frameRegionActive = false;
    }

    public static void drawDistanceFieldOutline(int sourceTexture, int color, float thickness, float w, float h,
                                                boolean dissolve, float dissolveOpacity, float dissolveTime,
                                                boolean captureSource) {
        ensureInitialized();
        if (sourceTexture <= 0) return;

        int width = Math.max(1, Math.round(w));
        int height = Math.max(1, Math.round(h));
        outlineSeedTargetA = ensureTarget(outlineSeedTargetA, width, height, GL30.GL_RGBA16F, true);
        outlineSeedTargetB = ensureTarget(outlineSeedTargetB, width, height, GL30.GL_RGBA16F, true);
        if (outlineSeedTargetA == null || outlineSeedTargetB == null) return;

        GlState.Snapshot state = GlState.pushShaderPass(5);
        try {
            renderOutlineSeed(sourceTexture, outlineSeedTargetA, captureSource);

            renderOutlineJump(outlineSeedTargetA.texture, outlineSeedTargetB, 4.0f);
            renderOutlineJump(outlineSeedTargetB.texture, outlineSeedTargetA, 2.0f);
            renderOutlineJump(outlineSeedTargetA.texture, outlineSeedTargetB, 1.0f);
        } finally {
            GlState.pop(state);
            activeProgramId = 0;
        }

        ShaderProgram program = outlineCompositeProgram;
        useProgram(program);
        GL20.glUniform1i(program.getUniformLocation("Sampler0"), 0);
        GL20.glUniform1i(program.getUniformLocation("SeedTexture"), 1);
        GL20.glUniform1i(program.getUniformLocation("captureSource"), captureSource ? 1 : 0);
        GL20.glUniform2f(program.getUniformLocation("resolution"), width, height);
        GL20.glUniform1f(program.getUniformLocation("radius"), Math.max(1.0f, thickness));
        setUniformRgba(program, "color", color);
        setDissolveUniforms(program, dissolve, dissolveOpacity, dissolveTime);
        bindTexture(GL13.GL_TEXTURE0, sourceTexture);
        bindTexture(GL13.GL_TEXTURE1, outlineSeedTargetB.texture);
        drawQuad(program, 0.0f, 0.0f, w, h);
        bindTexture(GL13.GL_TEXTURE1, 0);
        bindTexture(GL13.GL_TEXTURE0, 0);
    }

    private static void drawSharpOutline(int textureId, int color, float thickness, float w, float h,
                                         boolean dissolve, float dissolveOpacity, float dissolveTime) {
        singleColorPalette[0] = color;
        drawSharpOutline(textureId, singleColorPalette, thickness, w, h,
                dissolve, dissolveOpacity, dissolveTime);
    }

    private static void drawSharpOutline(int textureId, int[] palette, float thickness, float w, float h,
                                         boolean dissolve, float dissolveOpacity, float dissolveTime) {
        ensureInitialized();
        if (textureId <= 0 || palette == null || palette.length == 0) return;

        float fbW = framebufferWidth();
        float fbH = framebufferHeight();

        ShaderProgram program = outlineProgram;
        useProgram(program);
        GL20.glUniform1i(program.getUniformLocation("Sampler0"), 0);
        GL20.glUniform2f(program.getUniformLocation("texelSize"), 1.0f / fbW, 1.0f / fbH);
        GL20.glUniform1f(program.getUniformLocation("radius"), Math.max(1.0f, thickness));
        setDissolveUniforms(program, dissolve, dissolveOpacity, dissolveTime);
        setUniformRgba(program, "color", palette[0]);
        setUniformRgba(program, "color2", palette[Math.min(1, palette.length - 1)]);
        setUniformRgba(program, "color3", palette[Math.min(2, palette.length - 1)]);
        GL20.glUniform1i(program.getUniformLocation("colorCount"), Math.min(3, palette.length));

        bindTexture(GL13.GL_TEXTURE0, textureId);
        drawQuad(program, 0.0f, 0.0f, w, h);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
    }

    public static int renderBloom(int srcTexture, int iterations, float offset, float divider) {
        return renderBloom(srcTexture, iterations, offset, divider, false, false);
    }

    public static int renderShaderEspBloom(int srcTexture, int iterations, float offset, float divider) {
        return renderBloom(srcTexture, iterations, offset, divider, true, true);
    }

    public static int renderShaderEspBlur(int srcTexture, int iterations, float offset, float divider) {
        return renderBloom(srcTexture, iterations, offset, divider, false, false);
    }

    public static int renderShaderEspBlurFromMask(int maskTexture, int iterations, float offset, float divider) {
        return renderBloom(maskTexture, iterations, offset, divider, false, false);
    }

    private static int renderBloom(int srcTexture, int iterations, float offset, float divider,
                                   boolean removeOriginalMask, boolean captureSource) {
        ensureInitialized();
        if (srcTexture <= 0) return 0;

        int fbW = framebufferWidth();
        int fbH = framebufferHeight();
        int iters = Math.max(1, Math.min(bloomTargets.length - 2, iterations));

        ensureBloomTargets(iters, fbW, fbH);
        int maskTexture = srcTexture;
        renderPass(kawaseDownProgram, bloomTargets[1], srcTexture, offset, divider, 0, 0, captureSource);
        for (int i = 1; i < iters; i++) {
            renderPass(kawaseDownProgram, bloomTargets[i + 1], bloomTargets[i].texture, offset, divider, 0, 0);
        }
        for (int i = iters; i > 1; i--) {
            renderPass(kawaseUpProgram, bloomTargets[i - 1], bloomTargets[i].texture, offset, divider, 0, 0);
        }

        renderPass(kawaseUpProgram, bloomTargets[0], bloomTargets[1].texture, offset, divider,
                removeOriginalMask ? 1 : 0, maskTexture, false, captureSource && removeOriginalMask);

        return bloomTargets[0].texture;
    }

    private static void renderOutlineSeed(int sourceTexture, RenderTarget target, boolean captureSource) {
        setupTarget(target);
        useProgram(outlineSeedProgram);
        GL20.glUniform1i(outlineSeedProgram.getUniformLocation("Sampler0"), 0);
        GL20.glUniform1i(outlineSeedProgram.getUniformLocation("captureSource"), captureSource ? 1 : 0);
        bindTexture(GL13.GL_TEXTURE0, sourceTexture);
        drawQuad(outlineSeedProgram, 0.0f, 0.0f, target.width, target.height);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
    }

    private static void renderOutlineJump(int inputTexture, RenderTarget target, float step) {
        setupTarget(target);
        useProgram(outlineJumpProgram);
        GL20.glUniform1i(outlineJumpProgram.getUniformLocation("Sampler0"), 0);
        GL20.glUniform2f(outlineJumpProgram.getUniformLocation("texelSize"),
                1.0f / target.width, 1.0f / target.height);
        GL20.glUniform2f(outlineJumpProgram.getUniformLocation("resolution"), target.width, target.height);
        GL20.glUniform1f(outlineJumpProgram.getUniformLocation("stepSize"), step);
        bindTexture(GL13.GL_TEXTURE0, inputTexture);
        drawQuad(outlineJumpProgram, 0.0f, 0.0f, target.width, target.height);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
    }

    private static void setupTarget(RenderTarget target) {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, target.fbo);
        GL11.glViewport(0, 0, target.width, target.height);
        clearCurrentTarget();
        applyRenderRegion(target.width, target.height);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_BLEND);
    }

    private static void renderPass(ShaderProgram program, RenderTarget target, int inputTexture,
                                   float offset, float divider, int check, int checkTexture) {
        renderPass(program, target, inputTexture, offset, divider, check, checkTexture, false);
    }

    private static void renderPass(ShaderProgram program, RenderTarget target, int inputTexture,
                                   float offset, float divider, int check, int checkTexture, boolean captureSource) {
        renderPass(program, target, inputTexture, offset, divider, check, checkTexture, captureSource, false);
    }

    private static void renderPass(ShaderProgram program, RenderTarget target, int inputTexture,
                                   float offset, float divider, int check, int checkTexture, boolean captureSource,
                                   boolean captureCheckSource) {
        if (target == null || target.fbo == 0) return;

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, target.fbo);
        GL11.glViewport(0, 0, target.width, target.height);
        clearCurrentTarget();
        applyRenderRegion(target.width, target.height);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_BLEND);

        useProgram(program);
        GL20.glUniform1i(program.getUniformLocation("Sampler0"), 0);
        GL20.glUniform2f(program.getUniformLocation("offset"), offset, offset);
        GL20.glUniform2f(program.getUniformLocation("halfpixel"), 1.0f / target.width, 1.0f / target.height);
        GL20.glUniform2f(program.getUniformLocation("resolution"), target.width, target.height);

        int dividerLoc = program.getUniformLocation("divider");
        if (dividerLoc != -1) {
            GL20.glUniform1f(dividerLoc, divider);
        }
        int checkLoc = program.getUniformLocation("check");
        if (checkLoc != -1) {
            GL20.glUniform1i(checkLoc, check);
        }
        int sampler1Loc = program.getUniformLocation("Sampler1");
        if (sampler1Loc != -1) {
            GL20.glUniform1i(sampler1Loc, 1);
            bindTexture(GL13.GL_TEXTURE1, check == 1 ? checkTexture : 0);
        }
        int captureSourceLoc = program.getUniformLocation("captureSource");
        if (captureSourceLoc != -1) {
            GL20.glUniform1i(captureSourceLoc, captureSource ? 1 : 0);
        }
        int captureCheckSourceLoc = program.getUniformLocation("captureCheckSource");
        if (captureCheckSourceLoc != -1) {
            GL20.glUniform1i(captureCheckSourceLoc, captureCheckSource ? 1 : 0);
        }

        bindTexture(GL13.GL_TEXTURE0, inputTexture);
        drawQuad(program, 0.0f, 0.0f, target.width, target.height);

        if (sampler1Loc != -1) {
            bindTexture(GL13.GL_TEXTURE1, 0);
        }
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
    }

    private static void ensureBloomTargets(int iterations, int fbW, int fbH) {

        bloomIterations = Math.max(bloomIterations, iterations);

        bloomTargets[0] = ensureTarget(bloomTargets[0], fbW, fbH);
        for (int i = 1; i <= iterations + 1; i++) {
            int divisor = 1 << (i - 1);
            int w = Math.max(1, fbW / divisor);
            int h = Math.max(1, fbH / divisor);
            bloomTargets[i] = ensureTarget(bloomTargets[i], w, h);
        }
    }

    private static RenderTarget ensureTarget(RenderTarget target, int width, int height) {

        return ensureTarget(target, width, height, GL11.GL_RGBA8, true);
    }

    private static RenderTarget ensureTarget(RenderTarget target, int width, int height, int internalFormat, boolean clampToEdge) {
        if (target == null || !target.matches(internalFormat, clampToEdge)) {
            if (target != null) target.delete();
            target = new RenderTarget(internalFormat, clampToEdge);
        }
        if (target.width != width || target.height != height || target.fbo == 0) {
            target.ensure(width, height);
        }
        return target;
    }

    public static GlState.Snapshot beginRender() {
        ensureInitialized();
        activeProgramId = 0;
        GlState.Snapshot snapshot = GlState.pushShaderPass(5);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        return snapshot;
    }

    public static void endRender(GlState.Snapshot snapshot) {
        bindTexture(GL13.GL_TEXTURE4, 0);
        bindTexture(GL13.GL_TEXTURE3, 0);
        bindTexture(GL13.GL_TEXTURE2, 0);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GlState.pop(snapshot);
        activeProgramId = 0;
    }

    public static void bindMainTarget(GlState.Snapshot snapshot, int fbW, int fbH) {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, snapshot.drawFramebuffer);
        GL11.glViewport(0, 0, fbW, fbH);
        applyRenderRegion(fbW, fbH);
        GL11.glEnable(GL11.GL_BLEND);
        GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
    }

    private static void setDissolveUniforms(ShaderProgram program, boolean enabled, float opacity, float time) {
        boolean active = enabled && activeDissolveMaskTexture > 0;
        GL20.glUniform1i(program.getUniformLocation("dissolveEnabled"), active ? 1 : 0);
        GL20.glUniform1f(program.getUniformLocation("dissolveOpacity"), opacity);
        GL20.glUniform1f(program.getUniformLocation("dissolveTime"), time);
        if (active) {
            GL20.glUniform1i(program.getUniformLocation("DissolveMask"), 2);
            bindTexture(GL13.GL_TEXTURE2, activeDissolveMaskTexture);
        }
    }

    private static void setUniformRgb(ShaderProgram program, String name, int color) {
        GL20.glUniform3f(program.getUniformLocation(name),
                ((color >>> 16) & 0xFF) / 255.0f,
                ((color >>> 8) & 0xFF) / 255.0f,
                (color & 0xFF) / 255.0f);
    }

    private static void setUniformRgba(ShaderProgram program, String name, int color) {
        GL20.glUniform4f(program.getUniformLocation(name),
                ((color >>> 16) & 0xFF) / 255.0f,
                ((color >>> 8) & 0xFF) / 255.0f,
                (color & 0xFF) / 255.0f,
                ((color >>> 24) & 0xFF) / 255.0f);
    }

    private static int framebufferWidth() {
        if (frameFramebufferWidth > 0) {
            return frameFramebufferWidth;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        return Math.max(1, mc.getWindow().getFramebufferWidth());
    }

    private static int framebufferHeight() {
        if (frameFramebufferHeight > 0) {
            return frameFramebufferHeight;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        return Math.max(1, mc.getWindow().getFramebufferHeight());
    }

    private static void drawQuad(ShaderProgram program, float x, float y, float width, float height) {
        bindQuad();
        bindAttributes(program);
        GL11.glDrawElements(GL11.GL_TRIANGLES, 6, GL11.GL_UNSIGNED_INT, 0L);
    }

    private static void applyRenderRegion(int targetWidth, int targetHeight) {
        if (!frameRegionActive || frameFramebufferWidth <= 0 || frameFramebufferHeight <= 0) {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            return;
        }

        double scaleX = targetWidth / (double) frameFramebufferWidth;
        double scaleY = targetHeight / (double) frameFramebufferHeight;
        int x0 = Math.max(0, (int) Math.floor(frameRegionMinX * scaleX));
        int x1 = Math.min(targetWidth, (int) Math.ceil(frameRegionMaxX * scaleX));

        int y0 = Math.max(0, (int) Math.floor((frameFramebufferHeight - frameRegionMaxY) * scaleY));
        int y1 = Math.min(targetHeight, (int) Math.ceil((frameFramebufferHeight - frameRegionMinY) * scaleY));
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(x0, y0, Math.max(1, x1 - x0), Math.max(1, y1 - y0));
    }

    private static void clearCurrentTarget() {

        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glColorMask(true, true, true, true);
        GL11.glClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
    }

    private static void bindQuad() {
        GL30.glBindVertexArray(vao);
    }

    private static void useProgram(ShaderProgram program) {
        int programId = program.id();
        if (activeProgramId != programId) {
            program.use();
            activeProgramId = programId;
        }
    }

    private static void bindAttributes(ShaderProgram program) {
        int posLoc = program.getAttributeLocation("Position");
        int uvLoc = program.getAttributeLocation("UV0");
        if (posLoc != configuredPositionLocation || uvLoc != configuredUvLocation) {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
            if (configuredPositionLocation >= 0) {
                GL20.glDisableVertexAttribArray(configuredPositionLocation);
            }
            if (configuredUvLocation >= 0 && configuredUvLocation != configuredPositionLocation) {
                GL20.glDisableVertexAttribArray(configuredUvLocation);
            }
            if (posLoc != -1) {
                GL20.glEnableVertexAttribArray(posLoc);
                GL20.glVertexAttribPointer(posLoc, 3, GL11.GL_FLOAT, false, 20, 0L);
            }
            if (uvLoc != -1) {
                GL20.glEnableVertexAttribArray(uvLoc);
                GL20.glVertexAttribPointer(uvLoc, 2, GL11.GL_FLOAT, false, 20, 12L);
            }
            configuredPositionLocation = posLoc;
            configuredUvLocation = uvLoc;
        }
    }

    private static void bindTexture(int unit, int textureId) {
        GL13.glActiveTexture(unit);

        GL33.glBindSampler(unit - GL13.GL_TEXTURE0, 0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, textureId);
    }

    @Environment(EnvType.CLIENT)
    private static final class RenderTarget {
        private final int internalFormat;
        private final boolean clampToEdge;
        private int fbo;
        private int texture;
        private int width;
        private int height;

        private RenderTarget(int internalFormat, boolean clampToEdge) {
            this.internalFormat = internalFormat;
            this.clampToEdge = clampToEdge;
        }

        private boolean matches(int internalFormat, boolean clampToEdge) {
            return this.internalFormat == internalFormat && this.clampToEdge == clampToEdge;
        }

        private void ensure(int width, int height) {
            if (width <= 0 || height <= 0) {
                return;
            }
            if (fbo == 0) {
                fbo = GL30.glGenFramebuffers();
            }
            if (texture == 0) {
                texture = GL11.glGenTextures();
            }
            this.width = width;
            this.height = height;
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            int wrap = GL12.GL_CLAMP_TO_EDGE;
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, wrap);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, wrap);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internalFormat, width, height, 0, GL11.GL_RGBA,
                    internalFormat == GL30.GL_RGBA16F ? GL11.GL_FLOAT : GL11.GL_UNSIGNED_BYTE, 0L);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        }

        private void delete() {
            if (fbo != 0) {
                try { GL30.glDeleteFramebuffers(fbo); } catch (Exception ignored) {}
                fbo = 0;
            }
            if (texture != 0) {
                GlState.forgetTexture2D(texture);
                try { GL11.glDeleteTextures(texture); } catch (Exception ignored) {}
                texture = 0;
            }
            width = 0;
            height = 0;
        }
    }
}
