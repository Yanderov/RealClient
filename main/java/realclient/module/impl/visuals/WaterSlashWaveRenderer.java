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

final class WaterSlashWaveRenderer {
    private static final int SEGMENTS = 112;
    private static final Identifier SHADER = Identifier.of("realclient", "core/targetesp_water_slash");
    private static final RenderPipeline PIPELINE = makePipeline("water_slash", DepthTestFunction.LEQUAL_DEPTH_TEST);
    private static final RenderPipeline NO_DEPTH_PIPELINE = makePipeline("water_slash_no_depth", DepthTestFunction.NO_DEPTH_TEST);
    private static final RenderLayer LAYER = RenderLayer.of("realclient_targetesp_water_slash",
            RenderSetup.builder(PIPELINE).expectedBufferSize(262144).translucent().build());
    private static final RenderLayer NO_DEPTH_LAYER = RenderLayer.of("realclient_targetesp_water_slash_no_depth",
            RenderSetup.builder(NO_DEPTH_PIPELINE).expectedBufferSize(262144).translucent().build());

    private long bornAt;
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
        bornAt = 0L;
        targetId = Integer.MIN_VALUE;
    }

    void render(MatrixStack matrices, Immediate immediate, LivingEntity target, float tickDelta,
                float alpha, float speed, float radiusScale, boolean splitStyle, boolean throughWalls) {
        if (target == null || alpha <= 0.002F) return;
        long now = System.currentTimeMillis();
        if (targetId != target.getId()) {
            targetId = target.getId();
            bornAt = now;
        }

        Vec3d camera = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
        double x = MathHelper.lerp(tickDelta, target.lastRenderX, target.getX());
        double y = MathHelper.lerp(tickDelta, target.lastRenderY, target.getY());
        double z = MathHelper.lerp(tickDelta, target.lastRenderZ, target.getZ());
        float time = (now - bornAt) * 0.001F * speed;
        float radius = Math.max(0.62F, target.getWidth() * 0.72F + 0.38F) * radiusScale;
        float height = Math.max(1.0F, target.getHeight());
        int color = (MathHelper.clamp((int) (alpha * 255.0F), 0, 255) << 24) | 0xFFFFFF;

        matrices.push();
        matrices.translate(x - camera.x, y - camera.y, z - camera.z);
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        VertexConsumer buffer = immediate.getBuffer(throughWalls ? NO_DEPTH_LAYER : LAYER);

        WaveMotion motion0 = splitStyle ? randomMotion(0, time, targetId) : WaveMotion.BASE;
        WaveMotion motion1 = splitStyle ? randomMotion(1, time + 1.37F, targetId) : WaveMotion.BASE;
        float size0 = splitStyle ? dynamicSize(time, motion0, 0) : 1.0F;
        float size1 = splitStyle ? dynamicSize(time, motion1, 1) : 1.0F;

        float safeRadius = target.getWidth() * 0.5F + 0.29F;
        float splitRadius0 = Math.max(safeRadius, radius * (0.91F + size0 * 0.075F));
        float splitRadius1 = Math.max(safeRadius, radius * (0.86F + size1 * 0.085F));
        appendWave(buffer, matrix, 0, splitStyle ? splitRadius0 : radius * 1.04F, height, time,
                splitStyle ? 0.090F + size0 * 0.038F : 0.235F,
                splitStyle ? 0.044F + size0 * 0.018F : 0.105F,
                splitStyle ? encodeSlashSize(color, 0.46F + size0 * 0.30F) : color,
                splitStyle, motion0, size0);
        appendWave(buffer, matrix, 1, splitStyle ? splitRadius1 : radius * 0.88F, height, time,
                splitStyle ? 0.078F + size1 * 0.032F : 0.175F,
                splitStyle ? 0.038F + size1 * 0.016F : 0.082F,
                splitStyle ? encodeSlashSize(color, 0.40F + size1 * 0.28F) : color,
                splitStyle, motion1, size1);
        matrices.pop();
    }

    private static void appendWave(VertexConsumer out, Matrix4f matrix, int wave, float radius,
                                   float height, float time, float halfWidth, float halfDepth, int color,
                                   boolean splitStyle, WaveMotion motion, float dynamicSize) {

        RingPoint[] points = new RingPoint[SEGMENTS + 1];
        for (int i = 0; i <= SEGMENTS; i++) {
            points[i] = point(wave, i / (float) SEGMENTS, radius, height, time,
                    splitStyle, motion, dynamicSize);
        }
        for (int i = 0; i < SEGMENTS; i++) {
            float u0 = i / (float) SEGMENTS;
            float u1 = (i + 1) / (float) SEGMENTS;
            RingPoint a = points[i];
            RingPoint b = points[i + 1];
            float tex0 = wave * 2.0F + u0;
            float tex1 = wave * 2.0F + u1;

            quad(out, matrix, a.outer(halfDepth, -halfWidth), b.outer(halfDepth, -halfWidth),
                    b.outer(halfDepth, halfWidth), a.outer(halfDepth, halfWidth), tex0, tex1, color);
            quad(out, matrix, a.outer(-halfDepth, halfWidth), b.outer(-halfDepth, halfWidth),
                    b.outer(-halfDepth, -halfWidth), a.outer(-halfDepth, -halfWidth), tex0, tex1, color);

            quad(out, matrix, a.outer(-halfDepth, halfWidth), b.outer(-halfDepth, halfWidth),
                    b.outer(halfDepth, halfWidth), a.outer(halfDepth, halfWidth), tex0, tex1, color);
            quad(out, matrix, a.outer(halfDepth, -halfWidth), b.outer(halfDepth, -halfWidth),
                    b.outer(-halfDepth, -halfWidth), a.outer(-halfDepth, -halfWidth), tex0, tex1, color);
        }
    }

    private static RingPoint point(int wave, float u, float radius, float height, float time,
                                   boolean splitStyle, WaveMotion motion, float dynamicSize) {
        float direction = wave == 0 ? 1.0F : -1.0F;
        float angle = u * MathHelper.TAU + direction * time * (wave == 0 ? 0.48F : 0.67F)
                + wave * 1.83F + (splitStyle ? motion.anglePhase : 0.0F);
        float uneven = wave == 0
                ? MathHelper.sin(angle * 3.0F - time * 1.4F + motion.noisePhase) * 0.050F
                  + MathHelper.sin(angle * 7.0F + time * 0.8F - motion.noisePhase) * 0.018F
                : MathHelper.sin(angle * 4.0F + time * 1.7F + motion.noisePhase) * 0.038F
                  + MathHelper.cos(angle * 9.0F - time - motion.noisePhase) * 0.014F;
        if (splitStyle) {
            uneven += MathHelper.sin(angle * motion.rippleFrequency + motion.noisePhase)
                    * motion.radialJitter;
        }
        float localRadius = radius * (1.0F + uneven);
        if (splitStyle) {
            localRadius = Math.max(localRadius, radius - 0.035F);
        }
        float y;
        if (splitStyle) {

            float braidPhase = angle * 2.0F
                    - time * (wave == 0 ? 1.18F : 1.42F)
                    + motion.verticalPhase + wave * MathHelper.PI;
            float spiralHeight = height * (0.205F + dynamicSize * 0.055F);
            float center = height * (wave == 0 ? 0.54F : 0.48F);
            float randomDrift = MathHelper.sin(angle * motion.rippleFrequency + motion.noisePhase)
                    * height * motion.edgeJitter * 0.42F;
            y = center + MathHelper.sin(braidPhase) * spiralHeight + randomDrift;
        } else {
            float baseY = wave == 0 ? height * 0.47F : height * 0.57F;
            y = baseY + MathHelper.sin(angle * (wave == 0 ? 2.0F : 3.0F)
                    - time * (wave == 0 ? 1.15F : 1.55F)) * height
                    * (wave == 0 ? 0.105F : 0.075F);
        }
        return new RingPoint(MathHelper.cos(angle), MathHelper.sin(angle), localRadius, y);
    }

    private static float dynamicSize(float time, WaveMotion motion, int wave) {
        float primary = 0.5F + 0.5F * MathHelper.sin(time * (1.55F + wave * 0.21F)
                + motion.noisePhase);
        float secondary = 0.5F + 0.5F * MathHelper.sin(time * 2.73F
                - motion.verticalPhase + wave * 2.1F);
        float mixed = primary * 0.68F + secondary * 0.32F;
        return mixed * mixed * (3.0F - 2.0F * mixed);
    }

    private static int encodeSlashSize(int color, float size) {
        int encoded = MathHelper.clamp((int) (size * 255.0F), 1, 255);
        return color & 0xFF00FFFF | encoded << 16;
    }

    private static float fract(float value) {
        return value - MathHelper.floor(value);
    }

    private static WaveMotion randomMotion(int wave, float time, int targetId) {
        float sequence = time * 0.31F;
        int step = MathHelper.floor(sequence);
        float blend = fract(sequence);
        blend = blend * blend * (3.0F - 2.0F * blend);
        return WaveMotion.mix(randomMotionAt(wave, step, targetId),
                randomMotionAt(wave, step + 1, targetId), blend);
    }

    private static WaveMotion randomMotionAt(int wave, int step, int targetId) {
        int seed = targetId * 0x632BE5AB ^ wave * 0x85157AF5 ^ step * 0x9E3779B9;
        return new WaveMotion(
                signedHash(seed, 0) * 0.72F,
                hash(seed, 1) * MathHelper.TAU,
                0.018F + hash(seed, 2) * 0.026F,
                4.0F + hash(seed, 3) * 5.0F,
                0.032F + hash(seed, 4) * 0.030F,
                hash(seed, 5) * MathHelper.TAU);
    }

    private static float signedHash(int seed, int channel) {
        return hash(seed, channel) * 2.0F - 1.0F;
    }

    private static float hash(int seed, int channel) {
        int value = seed + channel * 0x6D2B79F5;
        value ^= value >>> 16;
        value *= 0x7FEB352D;
        value ^= value >>> 15;
        value *= 0x846CA68B;
        value ^= value >>> 16;
        return (value & 0x00FFFFFF) / 16777215.0F;
    }

    private static void quad(VertexConsumer out, Matrix4f matrix, Vec3d p0, Vec3d p1, Vec3d p2, Vec3d p3,
                             float u0, float u1, int color) {
        vertex(out, matrix, p0, u0, 0.0F, color);
        vertex(out, matrix, p1, u1, 0.0F, color);
        vertex(out, matrix, p2, u1, 1.0F, color);
        vertex(out, matrix, p3, u0, 1.0F, color);
    }

    private static void vertex(VertexConsumer out, Matrix4f matrix, Vec3d p, float u, float v, int color) {
        out.vertex(matrix, (float) p.x, (float) p.y, (float) p.z).texture(u, v).color(color);
    }

    private record RingPoint(float cos, float sin, float radius, float y) {
        Vec3d outer(float radial, float vertical) {
            float r = radius + radial;
            return new Vec3d(cos * r, y + vertical, sin * r);
        }
    }

    private record WaveMotion(float anglePhase, float noisePhase, float radialJitter,
                              float rippleFrequency, float edgeJitter, float verticalPhase) {
        static final WaveMotion BASE = new WaveMotion(0.0F, 0.0F, 0.0F, 4.0F, 0.0F, 0.0F);

        static WaveMotion mix(WaveMotion a, WaveMotion b, float t) {
            return new WaveMotion(
                    lerp(a.anglePhase, b.anglePhase, t), lerpAngle(a.noisePhase, b.noisePhase, t),
                    lerp(a.radialJitter, b.radialJitter, t), lerp(a.rippleFrequency, b.rippleFrequency, t),
                    lerp(a.edgeJitter, b.edgeJitter, t), lerpAngle(a.verticalPhase, b.verticalPhase, t));
        }

        private static float lerp(float a, float b, float t) {
            return a + (b - a) * t;
        }

        private static float lerpAngle(float a, float b, float t) {
            float delta = MathHelper.wrapDegrees((b - a) * MathHelper.DEGREES_PER_RADIAN)
                    * MathHelper.RADIANS_PER_DEGREE;
            return a + delta * t;
        }
    }
}
