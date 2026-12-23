package realclient.renderengine.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.OptionalInt;

@Environment(EnvType.CLIENT)
public final class SkyShaderRenderer {

    public static final String[] SHADER_NAMES = {
            "sky_cosmos", "sky_summer", "sky_clouds", "sky_sunset", "sky_aurora",
            "sky_galaxy", "sky_dawn", "sky_storm", "sky_nebula", "sky_neon",
            "sky_meteor", "sky_inferno", "sky_psychedelic", "sky_rainbow", "sky_moon",
            "sky_eclipse", "sky_twilight", "sky_crystal", "sky_ocean", "sky_volcano",
            "sky_winter", "sky_lava", "sky_prism", "sky_matrix", "sky_starfall",
            "sky_pastel", "sky_glacier", "sky_plasma", "sky_sakura", "sky_void",
            "sky_spectrum", "sky_bloodmoon", "sky_emerald",
            "sky_fog_storm", "sky_fog_nebula", "sky_fog_plasma", "sky_fog_bloom", "sky_berserk"
    };

    public static final String[] MODE_NAMES = {
            "Космос", "Лето", "Облака", "Закат", "Сияние",
            "Галактика", "Рассвет", "Гроза", "Туманность", "Неон",
            "Метеоры", "Инферно", "Психоделика", "Радуга", "Луна",
            "Затмение", "Сумерки", "Кристалл", "Океан", "Вулкан",
            "Зима", "Лава", "Призма", "Матрица", "Звездопад",
            "Пастель", "Ледник", "Плазма", "Сакура", "Бездна",
            "Спектр", "Кровавая луна", "Изумруд",
            "Разряд", "Туманность 2", "Плазма 2", "Свечение", "Берсерк"
    };

    private static final Identifier SKY_VSH = Identifier.of("realclient", "core/sky/sky_fullscreen");

    private static final BlendFunction REPLACE_BLEND =
            new BlendFunction(SourceFactor.ONE, DestFactor.ZERO, SourceFactor.ONE, DestFactor.ZERO);

    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f(0, 0, 0);
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();
    private static final int SKY_UBO_SIZE = 48;

    private final Map<String, RenderPipeline> skyPipelines = new HashMap<>();
    private GpuBuffer skyUbo;
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer skyData;
    private boolean initialized = false;
    private final long startTime = System.currentTimeMillis();

    private static SkyShaderRenderer instance;

    public static SkyShaderRenderer getInstance() {
        if (instance == null) instance = new SkyShaderRenderer();
        return instance;
    }

    private void ensureInitialized() {
        if (initialized) return;
        this.skyData = MemoryUtil.memAlloc(SKY_UBO_SIZE);
        ByteBuffer dummy = MemoryUtil.memAlloc(4);
        dummy.putInt(0);
        dummy.flip();
        this.dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
                () -> "realclient:sky_dummy_vertex", GpuBuffer.USAGE_VERTEX, dummy);
        MemoryUtil.memFree(dummy);
        this.skyUbo = RenderSystem.getDevice().createBuffer(
                () -> "realclient:sky_ubo", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, SKY_UBO_SIZE);
        initialized = true;
    }

    private RenderPipeline getSkyPipeline(String shaderName) {
        RenderPipeline p = skyPipelines.get(shaderName);
        if (p != null) return p;
        try {
            Identifier fsh = Identifier.of("realclient", "core/sky/" + shaderName);
            p = RenderPipelines.register(
                    RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                            .withLocation(Identifier.of("realclient", "pipeline/" + shaderName))
                            .withVertexShader(SKY_VSH)
                            .withFragmentShader(fsh)
                            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                            .withUniform("SkyData", UniformType.UNIFORM_BUFFER)
                            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                            .withDepthWrite(false)
                            .withBlend(REPLACE_BLEND)
                            .withCull(false)
                            .build()
            );
            skyPipelines.put(shaderName, p);
            return p;
        } catch (Exception e) {
            System.err.println("[RealClient] Sky pipeline register failed (" + shaderName + "): " + e.getMessage());
            skyPipelines.put(shaderName, null);
            return null;
        }
    }

    public String modeToShaderName(String mode) {
        for (int i = 0; i < MODE_NAMES.length; i++) {
            if (MODE_NAMES[i].equals(mode)) return SHADER_NAMES[i];
        }
        return SHADER_NAMES[0];
    }

    public Vector3f resolveDominantLightDirection(String mode, float speed, Vector3f worldFallback) {
        return resolveDominantLightDirection(mode, speed, worldFallback, new Vector3f());
    }

    public Vector3f resolveDominantLightDirection(
            String mode, float speed, Vector3f worldFallback, Vector3f destination) {
        Vector3f fallback = worldFallback == null
                ? destination.set(0.0F, 1.0F, 0.0F)
                : destination.set(worldFallback).normalize();
        float time = (float) (System.currentTimeMillis() - startTime) / 1000.0F * speed;
        String shader = modeToShaderName(mode);
        Vector3f direction = switch (shader) {
            case "sky_sunset" -> orbitDirection(time * 0.05F, 0.06F, destination);
            case "sky_dawn" -> orbitDirection(time * 0.04F, 0.10F, destination);
            case "sky_eclipse" -> orbitDirection(time * 0.03F, 0.30F, destination);
            case "sky_moon" -> orbitDirection(time * 0.02F, 0.45F, destination);
            case "sky_bloodmoon" -> orbitDirection(time * 0.02F, 0.40F, destination);
            default -> fallback;
        };
        return direction.normalize();
    }

    private static Vector3f orbitDirection(float angle, float elevation, Vector3f destination) {
        return destination.set((float) Math.sin(angle), elevation, (float) Math.cos(angle));
    }

    public void render(String mode, Camera camera, float speed, float intensity,
                       boolean fogEnabled, int fogColorRgb, float fogBlend) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null || camera == null) return;
        Framebuffer mainFb = mc.getFramebuffer();
        if (mainFb == null || mainFb.getColorAttachment() == null) return;

        int w = mainFb.textureWidth;
        int h = mainFb.textureHeight;
        if (w <= 0 || h <= 0) return;

        ensureInitialized();
        RenderPipeline skyPipeline = getSkyPipeline(modeToShaderName(mode));
        if (skyPipeline == null) return;

        float time = (float) (System.currentTimeMillis() - startTime) / 1000.0F * speed;
        float camYaw = camera.getYaw();
        float camPitch = camera.getPitch();
        float fov = mc.options.getFov().getValue().floatValue();

        float fr = ((fogColorRgb >> 16) & 0xFF) / 255.0f;
        float fg = ((fogColorRgb >> 8) & 0xFF) / 255.0f;
        float fb = (fogColorRgb & 0xFF) / 255.0f;

        skyData.clear();
        skyData.putFloat(w).putFloat(h).putFloat(time).putFloat(intensity);
        skyData.putFloat(camYaw).putFloat(camPitch).putFloat(fov).putFloat(0f);
        skyData.putFloat(fr).putFloat(fg).putFloat(fb).putFloat(fogEnabled ? fogBlend : 0f);
        skyData.flip();

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.writeToBuffer(skyUbo.slice(), skyData);

        GpuBufferSlice dyn = RenderSystem.getDynamicUniforms().write(
                RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);

        try (RenderPass pass = encoder.createRenderPass(() -> "realclient:sky_render",
                mainFb.getColorAttachmentView(), OptionalInt.empty())) {
            pass.setPipeline(skyPipeline);
            pass.setVertexBuffer(0, dummyVertexBuffer);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", dyn);
            pass.setUniform("SkyData", skyUbo);
            pass.draw(0, 6);
        }
    }

    public void close() {
        if (skyUbo != null) { skyUbo.close(); skyUbo = null; }
        if (dummyVertexBuffer != null) { dummyVertexBuffer.close(); dummyVertexBuffer = null; }
        if (skyData != null) { MemoryUtil.memFree(skyData); skyData = null; }
        skyPipelines.clear();
        initialized = false;
    }
}
