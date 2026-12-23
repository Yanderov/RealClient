package realclient.renderengine.itemfill;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.Window;
import net.minecraft.util.Identifier;
import org.lwjgl.system.MemoryUtil;

public final class ItemFillPipeline {
    private static final int UNIFORM_BUFFER_SIZE = 64;
    private static final Map<RenderPipeline, Map<Identifier, RenderLayer>> TEXTURED_LAYERS = new IdentityHashMap<>();
    private static final Map<RenderPipeline, RenderLayer> UNTEXTURED_LAYERS = new IdentityHashMap<>();

    private static GpuBuffer uniformBuffer;
    private static ByteBuffer uniformData;
    private static long startMillis = -1L;

    private static final RenderPipeline WATER_TRANSLUCENT = createPipeline(
            "water_depth_trans", "models_water", BlendFunction.TRANSLUCENT
    );
    private static final RenderPipeline WATER_LIGHTNING = createPipeline(
            "water_depth_add", "models_water", BlendFunction.LIGHTNING
    );
    private static final RenderPipeline CAUSTIC_TRANSLUCENT = createPipeline(
            "caustic_depth_trans", "models_caustic", BlendFunction.TRANSLUCENT
    );
    private static final RenderPipeline CAUSTIC_LIGHTNING = createPipeline(
            "caustic_depth_add", "models_caustic", BlendFunction.LIGHTNING
    );
    private static final RenderPipeline NEBULA_TRANSLUCENT = createPipeline(
            "nebula_depth_trans", "models_nebula", BlendFunction.TRANSLUCENT
    );
    private static final RenderPipeline NEBULA_LIGHTNING = createPipeline(
            "nebula_depth_add", "models_nebula", BlendFunction.LIGHTNING
    );
    private static final RenderPipeline GLASS_TRANSLUCENT = createPipeline(
            "glass_depth_trans", "glass", BlendFunction.TRANSLUCENT
    );
    private static final RenderPipeline GLASS_LIGHTNING = createPipeline(
            "glass_depth_add", "glass", BlendFunction.LIGHTNING
    );
    private static final RenderPipeline PLASMA_TRANSLUCENT = createPipeline(
            "plasma_depth_trans", "models_plasma", BlendFunction.TRANSLUCENT
    );
    private static final RenderPipeline PLASMA_LIGHTNING = createPipeline(
            "plasma_depth_add", "models_plasma", BlendFunction.LIGHTNING
    );
    private static final RenderPipeline BLOOM_TRANSLUCENT = createPipeline(
            "bloom_depth_trans", "models_bloom", BlendFunction.TRANSLUCENT
    );
    private static final RenderPipeline BLOOM_LIGHTNING = createPipeline(
            "bloom_depth_add", "models_bloom", BlendFunction.LIGHTNING
    );

    private ItemFillPipeline() {
    }

    public static void initialize() {
    }

    private static RenderPipeline createPipeline(String name, String shaderFile, BlendFunction blend) {
        return RenderPipelines.register(
                RenderPipeline.builder(
                                RenderPipelines.TRANSFORMS_PROJECTION_FOG_SNIPPET,
                                RenderPipelines.GLOBALS_SNIPPET
                        )
                        .withLocation("pipeline/realclient_item_fill_" + name)
                        .withVertexShader("core/entity")
                        .withFragmentShader(Identifier.of("realclient", "core/" + shaderFile))
                        .withSampler("Sampler0")
                        .withUniform("ShaderFogData", UniformType.UNIFORM_BUFFER)
                        .withBlend(blend)
                        .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                        .withDepthWrite(false)
                        .withCull(true)
                        .withVertexFormat(
                                VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
                                VertexFormat.DrawMode.QUADS
                        )
                        .build()
        );
    }

    public static GpuBuffer getOrCreateUniformBuffer() {
        if (uniformBuffer == null) {
            uniformData = MemoryUtil.memAlloc(UNIFORM_BUFFER_SIZE);
            uniformBuffer = RenderSystem.getDevice().createBuffer(
                    () -> "realclient:item_fill_uniform",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    UNIFORM_BUFFER_SIZE
            );
        }
        return uniformBuffer;
    }

    public static void updateUniforms(float alpha, float speed, float scale, float intensity, int color) {
        long now = System.currentTimeMillis();
        if (startMillis < 0L) startMillis = now;

        GpuBuffer buffer = getOrCreateUniformBuffer();
        MinecraftClient client = MinecraftClient.getInstance();
        Window window = client.getWindow();
        if (window == null) return;

        float yaw = 0.0F;
        float pitch = 0.0F;
        float fov = 70.0F;
        Camera camera = client.gameRenderer != null ? client.gameRenderer.getCamera() : null;
        if (camera != null) {
            yaw = (float) Math.toRadians(-camera.getYaw());
            pitch = (float) Math.toRadians(camera.getPitch());
        }
        if (client.options != null && client.options.getFov() != null) {
            fov = client.options.getFov().getValue().floatValue();
        }

        uniformData.clear();
        uniformData.putFloat(window.getFramebufferWidth());
        uniformData.putFloat(window.getFramebufferHeight());
        uniformData.putFloat(yaw);
        uniformData.putFloat(pitch);
        uniformData.putFloat(((color >>> 16) & 0xFF) / 255.0F);
        uniformData.putFloat(((color >>> 8) & 0xFF) / 255.0F);
        uniformData.putFloat((color & 0xFF) / 255.0F);
        uniformData.putFloat((now - startMillis) / 1000.0F);
        uniformData.putFloat(alpha);
        uniformData.putFloat(speed);
        uniformData.putFloat(scale);
        uniformData.putFloat(intensity);
        uniformData.putFloat(fov);
        uniformData.putFloat(0.0F);
        uniformData.putFloat(0.0F);
        uniformData.putFloat(0.0F);
        uniformData.flip();

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.writeToBuffer(buffer.slice(), uniformData);
    }

    public static RenderLayer getLayer(String shaderMode, String blendMode, Identifier texture) {
        boolean lightning = "Свечение".equalsIgnoreCase(blendMode)
                || "Lightning".equalsIgnoreCase(blendMode);
        String normalizedMode = shaderMode == null ? "Туманность" : shaderMode;
        RenderPipeline pipeline;
        String layerName;

        if ("Стекло".equalsIgnoreCase(normalizedMode) || "Glass".equalsIgnoreCase(normalizedMode)) {
            pipeline = lightning ? GLASS_LIGHTNING : GLASS_TRANSLUCENT;
            layerName = "glass";
        } else if ("Плазма".equalsIgnoreCase(normalizedMode) || "Plasma".equalsIgnoreCase(normalizedMode)) {
            pipeline = lightning ? PLASMA_LIGHTNING : PLASMA_TRANSLUCENT;
            layerName = "plasma";
        } else if ("Цветение".equalsIgnoreCase(normalizedMode) || "Bloom".equalsIgnoreCase(normalizedMode)) {
            pipeline = lightning ? BLOOM_LIGHTNING : BLOOM_TRANSLUCENT;
            layerName = "bloom";
        } else if ("Caustic".equalsIgnoreCase(normalizedMode)) {
            pipeline = lightning ? CAUSTIC_LIGHTNING : CAUSTIC_TRANSLUCENT;
            layerName = "caustic";
        } else if ("Туманность".equalsIgnoreCase(normalizedMode) || "Nebula".equalsIgnoreCase(normalizedMode)) {
            pipeline = lightning ? NEBULA_LIGHTNING : NEBULA_TRANSLUCENT;
            layerName = "nebula";
        } else if ("Glass".equalsIgnoreCase(normalizedMode)) {
            pipeline = lightning ? GLASS_LIGHTNING : GLASS_TRANSLUCENT;
            layerName = "glass";
        } else if ("Water".equalsIgnoreCase(normalizedMode) || "Вода".equalsIgnoreCase(normalizedMode)) {
            pipeline = lightning ? WATER_LIGHTNING : WATER_TRANSLUCENT;
            layerName = "water";
        } else {
            pipeline = lightning ? NEBULA_LIGHTNING : NEBULA_TRANSLUCENT;
            layerName = "nebula";
        }

        if (texture == null) {
            RenderLayer cached = UNTEXTURED_LAYERS.get(pipeline);
            if (cached != null) return cached;
            RenderLayer created = createLayer(pipeline, layerName, null);
            UNTEXTURED_LAYERS.put(pipeline, created);
            return created;
        }
        Map<Identifier, RenderLayer> layers = TEXTURED_LAYERS.computeIfAbsent(pipeline, ignored -> new HashMap<>());
        RenderLayer cached = layers.get(texture);
        if (cached != null) return cached;
        RenderLayer created = createLayer(pipeline, layerName, texture);
        layers.put(texture, created);
        return created;
    }

    private static RenderLayer createLayer(RenderPipeline pipeline, String layerName, Identifier texture) {
        RenderSetup.Builder setup = RenderSetup.builder(pipeline).expectedBufferSize(4096);
        if (texture != null) setup.texture("Sampler0", texture);
        return RenderLayer.of("realclient_item_fill_" + layerName, setup.build());
    }

    public static void closeUniformBuffer() {
        if (uniformBuffer != null) {
            uniformBuffer.close();
            uniformBuffer = null;
        }
        if (uniformData != null) {
            MemoryUtil.memFree(uniformData);
            uniformData = null;
        }
        startMillis = -1L;
    }
}
