package realclient.module.impl.visuals.attributes;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexConsumerProvider.Immediate;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import realclient.event.render.EventRender3D;
import realclient.module.impl.visuals.Attributes;

import java.util.ArrayList;
import java.util.List;

public final class AttributesTail {

    static final Identifier BLOOM = Identifier.of("realclient", "textures/targetesp/bloom.png");

    static final RenderPipeline BLOOM_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(new Snippet[]{RenderPipelines.POSITION_TEX_COLOR_SNIPPET})
                    .withLocation(Identifier.of("realclient", "pipeline/world/attributes_bloom"))
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, DrawMode.QUADS)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.LIGHTNING)
                    .build());

    static final RenderLayer BLOOM_LAYER = RenderLayer.of(
            "realclient_attributes_bloom",
            RenderSetup.builder(BLOOM_PIPELINE)
                    .expectedBufferSize(262144)
                    .translucent()
                    .texture("Sampler0", BLOOM)
                    .build());

    private static final RenderPipeline TAIL_BODY_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
                    .withLocation(Identifier.of("realclient", "pipeline/world/attributes_tail_body"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.QUADS)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(true)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build());
    private static final RenderPipeline TAIL_HIGHLIGHT_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
                    .withLocation(Identifier.of("realclient", "pipeline/world/attributes_tail_highlight"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.QUADS)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.ADDITIVE)
                    .build());
    private static final RenderLayer TAIL_BODY_LAYER = RenderLayer.of(
            "realclient_attributes_tail_body",
            RenderSetup.builder(TAIL_BODY_PIPELINE).expectedBufferSize(16384).translucent().build());
    private static final RenderLayer TAIL_HIGHLIGHT_LAYER = RenderLayer.of(
            "realclient_attributes_tail_highlight",
            RenderSetup.builder(TAIL_HIGHLIGHT_PIPELINE).expectedBufferSize(4096).translucent().build());

    private static final int CURVE_POINTS = 18;
    private static final float TAIL_LENGTH = 0.84f;

    private static final float SIZE_BASE = 0.30f;

    private static final float SIZE_MID = 0.46f;

    private static final float SIZE_TIP = 0.92f;
    private static final int BASE_ALPHA = 32;

    private static final float WAVE_SPEED = 2.4f;
    private static final float WAVE_AMPL = 0.045f;
    private static final float MOTION_LERP = 0.10f;
    private static final Matrix4f BILLBOARD_MATRIX = new Matrix4f();

    private final Attributes parent;
    private final MinecraftClient mc = MinecraftClient.getInstance();

    private final java.util.Map<java.util.UUID, Float> motionState = new java.util.WeakHashMap<>();

    private final java.util.Map<java.util.UUID, TailMotion> tailMotionState = new java.util.WeakHashMap<>();
    private final Matrix4f tailTransform = new Matrix4f();
    private final Vector4f transformedPoint = new Vector4f();
    private Immediate immediate;

    public AttributesTail(Attributes parent) {
        this.parent = parent;
    }

    public void deactivate() {
        this.motionState.clear();
        this.tailMotionState.clear();
        this.immediate = null;
    }

    public void onRender3D(EventRender3D event) {
        if (mc.player == null || mc.world == null) return;
        float tickDelta = event.getTickDelta();
        Vec3d cameraPos = event.getCameraPos();
        MatrixStack matrices = event.getMatrixStack();

        if (this.immediate == null) this.immediate = VertexConsumerProvider.immediate(this.parent.allocator());
        Immediate immediate = this.immediate;
        VertexConsumer buffer = immediate.getBuffer(BLOOM_LAYER);

        PlayerEntity player = mc.player;
        if (!mc.options.getPerspective().isFirstPerson()) {
            renderTail(player, tickDelta, matrices, cameraPos, buffer);
            immediate.draw();
        }
    }

    private void renderTail(PlayerEntity player, float tickDelta, MatrixStack matrices, Vec3d cameraPos,
                            VertexConsumer buffer) {
        if (!player.isAlive() || player.isInvisible()) return;
        EntityPose pose = player.getPose();
        if (pose == EntityPose.SWIMMING || player.isInSwimmingPose() || player.isGliding()) return;

        Vec3d lerpPos = player.getLerpedPos(tickDelta);
        double playerX = lerpPos.x;
        double playerY = lerpPos.y;
        double playerZ = lerpPos.z;
        float bodyYaw = MathHelper.lerpAngleDegrees(tickDelta, player.lastBodyYaw, player.bodyYaw);

        int theme = parent.resolveThemeColor();
        int rT = (theme >> 16) & 0xFF;
        int gT = (theme >>  8) & 0xFF;
        int bT =  theme        & 0xFF;
        int rW = Math.min(255, rT + 45);
        int gW = Math.min(255, gT + 45);
        int bW = Math.min(255, bT + 45);

        float baseY = player.isSneaking() ? 0.58f : 0.82f;

        float baseZ = 0.24f;
        float poseScale = player.isSneaking() ? 0.85f : 1.0f;

        java.util.UUID uuid = player.getUuid();
        double dx = player.getX() - player.lastRenderX;
        double dz = player.getZ() - player.lastRenderZ;
        double horizontalSpeed = Math.sqrt(dx * dx + dz * dz);
        float motionTarget = (float) Math.min(1.0, horizontalSpeed / 0.18);
        float motion = motionState.getOrDefault(uuid, 0.0f);
        motion = MathHelper.lerp(MOTION_LERP, motion, motionTarget);
        motionState.put(uuid, motion);

        float t = (System.currentTimeMillis() % 100000L) / 1000.0f;
        TailMotion tailMotion = tailMotionState.computeIfAbsent(uuid, ignored -> new TailMotion());

        float targetSway = MathHelper.sin(t * 2.6f) * (0.025f + 0.060f * motion);
        tailMotion.velocity += (targetSway - tailMotion.offset) * 0.16f;
        tailMotion.velocity *= 0.78f;
        tailMotion.offset += tailMotion.velocity;

        float baseDownPitch = 16.0f - 2.0f * motion;
        Matrix4f m = this.tailTransform.identity();
        m.translate((float) playerX, (float) playerY, (float) playerZ);
        m.rotateY((float) Math.toRadians(180.0f - bodyYaw));
        m.translate(0.0f, baseY, baseZ);

        m.rotateX((float) Math.toRadians(baseDownPitch));

        float camYaw = mc.gameRenderer.getCamera().getYaw();
        float camPitch = mc.gameRenderer.getCamera().getPitch();
        Vector4f localPoint = this.transformedPoint;

        for (int i = 0; i < CURVE_POINTS; i++) {
            float p = i / (float)(CURVE_POINTS - 1);

            float segZ = p * TAIL_LENGTH * poseScale;
            float wavePhase = t * 5.2f - p * 3.6f;
            float springCurl = tailMotion.offset * p * p;
            float walkingSway = MathHelper.sin(wavePhase) * (0.050f + 0.145f * motion) * (0.35f + p);
            float idleSway = MathHelper.sin(t * 1.45f + p * 4.7f) * 0.018f * p;
            float segX = springCurl + walkingSway + idleSway;
            float segY = -0.12f * p * p
                    + MathHelper.sin(wavePhase * 0.62f + p) * (0.012f + 0.024f * motion) * p;

            localPoint.set(segX, segY, segZ, 1.0f);
            localPoint.mul(m);
            double worldX = localPoint.x;
            double worldY = localPoint.y;
            double worldZ = localPoint.z;

            float whiteMix = MathHelper.clamp((p - 0.75f) * 4.0f, 0.0f, 1.0f);
            int r = MathHelper.lerp(whiteMix, rT, rW);
            int g = MathHelper.lerp(whiteMix, gT, gW);
            int b = MathHelper.lerp(whiteMix, bT, bW);

            float size;
            if (p < 0.6f) {
                size = MathHelper.lerp(p / 0.6f, SIZE_BASE, SIZE_MID);
            } else {
                float tipT = (p - 0.6f) / 0.4f;
                tipT = 1.0f - (1.0f - tipT) * (1.0f - tipT);
                size = MathHelper.lerp(tipT, SIZE_MID, SIZE_TIP);
            }
            size *= poseScale;
            int alpha = (int) (BASE_ALPHA * (0.92f + 0.08f * p));
            drawBloomBillboard(buffer, matrices, cameraPos, worldX, worldY, worldZ,
                    size * 1.15f, camYaw, camPitch, r, g, b, alpha);
            drawBloomBillboard(buffer, matrices, cameraPos, worldX, worldY, worldZ,
                    size * 0.72f, camYaw, camPitch, r, g, b, alpha);
        }
    }

    private static void renderTailTube(VertexConsumer body, VertexConsumer highlight, Matrix4f renderMatrix,
                                       Matrix4f localToWorld, Vec3d cameraPos, List<TailPoint> points) {
        final int sides = 7;
        for (int segment = 0; segment < points.size() - 1; segment++) {
            TailPoint from = points.get(segment);
            TailPoint to = points.get(segment + 1);
            for (int side = 0; side < sides; side++) {
                float a0 = (float) (Math.PI * 2.0 * side / sides);
                float a1 = (float) (Math.PI * 2.0 * (side + 1) / sides);
                tailQuad(body, renderMatrix, localToWorld, cameraPos,
                        ringPoint(from, a0), ringPoint(from, a1), ringPoint(to, a1), ringPoint(to, a0),
                        from, to, 225);
            }

            tailQuad(highlight, renderMatrix, localToWorld, cameraPos,
                    ringPoint(from, -0.22f), ringPoint(from, 0.22f),
                    ringPoint(to, 0.22f), ringPoint(to, -0.22f), from, to, 36);
        }
    }

    private static Vector4f ringPoint(TailPoint point, float angle) {
        return new Vector4f(point.x + MathHelper.cos(angle) * point.radius,
                point.y + MathHelper.sin(angle) * point.radius, point.z, 1.0f);
    }

    private static void tailQuad(VertexConsumer buffer, Matrix4f renderMatrix, Matrix4f localToWorld,
                                 Vec3d cameraPos, Vector4f a, Vector4f b, Vector4f c, Vector4f d,
                                 TailPoint from, TailPoint to, int alpha) {
        tailVertex(buffer, renderMatrix, localToWorld, cameraPos, a, from.r, from.g, from.b, alpha);
        tailVertex(buffer, renderMatrix, localToWorld, cameraPos, b, from.r, from.g, from.b, alpha);
        tailVertex(buffer, renderMatrix, localToWorld, cameraPos, c, to.r, to.g, to.b, alpha);
        tailVertex(buffer, renderMatrix, localToWorld, cameraPos, d, to.r, to.g, to.b, alpha);
    }

    private static void tailVertex(VertexConsumer buffer, Matrix4f renderMatrix, Matrix4f localToWorld,
                                   Vec3d cameraPos, Vector4f point, int r, int g, int b, int alpha) {
        point.mul(localToWorld);
        buffer.vertex(renderMatrix, point.x - (float) cameraPos.x, point.y - (float) cameraPos.y,
                        point.z - (float) cameraPos.z)
                .color(r, g, b, alpha);
    }

    public static void drawBloomBillboard(VertexConsumer buffer, MatrixStack matrices, Vec3d cameraPos,
                                          double worldX, double worldY, double worldZ,
                                          float size, float camYaw, float camPitch,
                                          int r, int g, int b, int a) {
        if (a <= 0 || size <= 0f) return;
        float half = size * 0.5f;
        Matrix4f mat = BILLBOARD_MATRIX.set(matrices.peek().getPositionMatrix())
                .translate((float) (worldX - cameraPos.x), (float) (worldY - cameraPos.y),
                        (float) (worldZ - cameraPos.z))
                .rotateY((float) Math.toRadians(-camYaw))
                .rotateX((float) Math.toRadians(camPitch));
        texVertex(buffer, mat, -half, -half, 0f, 1f, r, g, b, a);
        texVertex(buffer, mat, -half,  half, 0f, 0f, r, g, b, a);
        texVertex(buffer, mat,  half,  half, 1f, 0f, r, g, b, a);
        texVertex(buffer, mat,  half, -half, 1f, 1f, r, g, b, a);
    }

    private static void texVertex(VertexConsumer buffer, Matrix4f matrix, float x, float y,
                                  float u, float v, int r, int g, int b, int a) {
        buffer.vertex(matrix, x, y, 0f)
                .texture(u, v)
                .color(r, g, b, a)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(15728880)
                .normal(0f, 0f, 1f);
    }

    private static final class TailPoint {
        private final float x;
        private final float y;
        private final float z;
        private final float radius;
        private final int r;
        private final int g;
        private final int b;

        private TailPoint(float x, float y, float z, float radius, int r, int g, int b) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = radius;
            this.r = r;
            this.g = g;
            this.b = b;
        }
    }

    private static final class TailMotion {
        private float offset;
        private float velocity;
    }
}
