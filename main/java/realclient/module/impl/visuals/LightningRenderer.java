package realclient.module.impl.visuals;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider.Immediate;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

final class LightningRenderer {
    private static final int CHARGE_COUNT = 3;
    private static final float TAU = (float) (Math.PI * 2.0);
    private static final Identifier SHADER = Identifier.of("realclient", "core/targetesp_lightning");

    private static final RenderPipeline PIPELINE = makePipeline("lightning_charges", DepthTestFunction.LEQUAL_DEPTH_TEST);
    private static final RenderPipeline NO_DEPTH_PIPELINE = makePipeline("lightning_charges_no_depth", DepthTestFunction.NO_DEPTH_TEST);
    private static final RenderLayer LAYER = RenderLayer.of("realclient_targetesp_lightning_charges",
            RenderSetup.builder(PIPELINE).expectedBufferSize(4096).translucent().build());
    private static final RenderLayer NO_DEPTH_LAYER = RenderLayer.of("realclient_targetesp_lightning_charges_no_depth",
            RenderSetup.builder(NO_DEPTH_PIPELINE).expectedBufferSize(4096).translucent().build());

    private long animationStartedAt;
    private int targetId = Integer.MIN_VALUE;

    private static RenderPipeline makePipeline(String name, DepthTestFunction depthTest) {
        return RenderPipelines.register(RenderPipeline.builder(
                        RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET,
                        RenderPipelines.GLOBALS_SNIPPET)
                .withLocation(Identifier.of("realclient", "pipeline/targetesp/" + name))
                .withVertexShader(Identifier.of("minecraft", "core/position_tex_color"))
                .withFragmentShader(SHADER)
                .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, DrawMode.QUADS)
                .withCull(false)
                .withDepthTestFunction(depthTest)
                .withDepthWrite(false)
                .withBlend(BlendFunction.LIGHTNING)
                .build());
    }

    void reset() {
        animationStartedAt = 0L;
        targetId = Integer.MIN_VALUE;
    }

    void render(MatrixStack matrices, Immediate immediate, LivingEntity target, float tickDelta,
                float moduleAlpha, int color, boolean throughWalls) {
        if (target == null || moduleAlpha <= 0.001F) return;

        long now = System.currentTimeMillis();
        if (targetId != target.getId() || animationStartedAt == 0L) {
            targetId = target.getId();
            animationStartedAt = now;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        Vec3d camera = client.gameRenderer.getCamera().getCameraPos();
        double targetX = MathHelper.lerp(tickDelta, target.lastRenderX, target.getX());
        double targetY = MathHelper.lerp(tickDelta, target.lastRenderY, target.getY());
        double targetZ = MathHelper.lerp(tickDelta, target.lastRenderZ, target.getZ());

        float seconds = (now - animationStartedAt) * 0.001F;
        float orbitAngle = seconds * 1.35F;
        float targetHeight = Math.max(1.0F, target.getHeight());
        float orbitRadius = Math.max(0.72F, target.getWidth() * 0.82F + 0.34F);
        float centerY = targetHeight * 0.52F;
        float verticalRange = targetHeight * 0.23F;

        float halfSize = MathHelper.clamp(targetHeight * 0.34F, 0.48F, 0.68F) * 1.5F;
        int alpha = MathHelper.clamp((int) (moduleAlpha * 255.0F), 0, 255);
        int red = color >> 16 & 0xFF;
        int green = color >> 8 & 0xFF;
        int blue = color & 0xFF;

        VertexConsumer buffer = immediate.getBuffer(throughWalls ? NO_DEPTH_LAYER : LAYER);
        for (int charge = 0; charge < CHARGE_COUNT; charge++) {
            float phase = orbitAngle + charge * TAU / CHARGE_COUNT;
            double x = targetX + Math.cos(phase) * orbitRadius;
            double y = targetY + centerY + Math.sin(phase * 1.5F + charge * 0.71F) * verticalRange;
            double z = targetZ + Math.sin(phase) * orbitRadius;

            matrices.push();
            matrices.translate(x - camera.x, y - camera.y, z - camera.z);

            matrices.multiply(client.gameRenderer.getCamera().getRotation());
            appendCharge(buffer, matrices.peek().getPositionMatrix(), halfSize, charge,
                    red, green, blue, alpha);
            matrices.pop();
        }
    }

    private static void appendCharge(VertexConsumer buffer, Matrix4f matrix, float halfSize,
                                     int chargeIndex, int red, int green, int blue, int alpha) {
        float encodedU = chargeIndex * 2.0F;
        vertex(buffer, matrix, -halfSize, -halfSize, encodedU, 1.0F, red, green, blue, alpha);
        vertex(buffer, matrix, halfSize, -halfSize, encodedU + 1.0F, 1.0F, red, green, blue, alpha);
        vertex(buffer, matrix, halfSize, halfSize, encodedU + 1.0F, 0.0F, red, green, blue, alpha);
        vertex(buffer, matrix, -halfSize, halfSize, encodedU, 0.0F, red, green, blue, alpha);
    }

    private static void vertex(VertexConsumer buffer, Matrix4f matrix, float x, float y,
                               float u, float v, int red, int green, int blue, int alpha) {
        buffer.vertex(matrix, x, y, 0.0F).texture(u, v).color(red, green, blue, alpha);
    }
}
