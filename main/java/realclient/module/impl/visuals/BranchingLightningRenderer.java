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

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

final class BranchingLightningRenderer {
    private static final int POINTS = 31;
    private static final int PLANES = 4;
    private static final int CHANNELS = 3;
    private static final Identifier SHADER = Identifier.of("realclient", "core/targetesp_lightning_3d");
    private static final RenderPipeline DEPTH = pipeline("lightning_3d", DepthTestFunction.LEQUAL_DEPTH_TEST);
    private static final RenderPipeline OVERLAY = pipeline("lightning_3d_overlay", DepthTestFunction.NO_DEPTH_TEST);
    private static final RenderLayer DEPTH_LAYER = RenderLayer.of("realclient_targetesp_lightning_3d",
            RenderSetup.builder(DEPTH).expectedBufferSize(131072).translucent().build());
    private static final RenderLayer OVERLAY_LAYER = RenderLayer.of("realclient_targetesp_lightning_3d_overlay",
            RenderSetup.builder(OVERLAY).expectedBufferSize(131072).translucent().build());

    private final Random random = new Random();
    private final List<Segment> segments = new ArrayList<>(192);
    private final long[] channelStartAt = new long[CHANNELS];
    private final long[] channelEndAt = new long[CHANNELS];
    private final int[] channelShaderSeed = new int[CHANNELS];
    private int targetId = Integer.MIN_VALUE;
    private int seed;

    private static RenderPipeline pipeline(String name, DepthTestFunction depth) {
        return RenderPipelines.register(RenderPipeline.builder(
                        RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET, RenderPipelines.GLOBALS_SNIPPET)
                .withLocation(Identifier.of("realclient", "pipeline/targetesp/" + name))
                .withVertexShader(Identifier.of("minecraft", "core/position_tex_color"))
                .withFragmentShader(SHADER)
                .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, DrawMode.QUADS)
                .withCull(false).withDepthTestFunction(depth).withDepthWrite(false)
                .withBlend(BlendFunction.LIGHTNING).build());
    }

    void reset() {
        segments.clear();
        for (int channel = 0; channel < CHANNELS; channel++) {
            channelStartAt[channel] = 0L;
            channelEndAt[channel] = 0L;
        }
        targetId = Integer.MIN_VALUE;
    }

    void render(MatrixStack matrices, Immediate immediate, LivingEntity target, float tickDelta,
                float moduleAlpha, int color, boolean throughWalls) {
        if (target == null || moduleAlpha <= 0.001F) return;
        long now = System.currentTimeMillis();
        if (targetId != target.getId() || segments.isEmpty()) {
            segments.clear();
            targetId = target.getId();
            seed = Math.floorMod(target.getId() * 97 + target.age * 13 + random.nextInt(101), 4096);
            rebuildChannel(target, 0, now + random.nextInt(36));
            rebuildChannel(target, 1, now + 70L + random.nextInt(111));
            rebuildChannel(target, 2, now + 145L + random.nextInt(141));
        }
        for (int channel = 0; channel < CHANNELS; channel++) {
            if (now >= channelEndAt[channel]) {
                boolean otherVisible = false;
                for (int other = 0; other < CHANNELS; other++) {
                    otherVisible |= other != channel
                            && now >= channelStartAt[other] && now < channelEndAt[other];
                }
                long pause = otherVisible ? 18L + random.nextInt(123) : 0L;
                rebuildChannel(target, channel, now + pause);
            }
        }

        MinecraftClient client = MinecraftClient.getInstance();
        Vec3d camera = client.gameRenderer.getCamera().getCameraPos();
        double x = MathHelper.lerp(tickDelta, target.lastRenderX, target.getX());
        double y = MathHelper.lerp(tickDelta, target.lastRenderY, target.getY());
        double z = MathHelper.lerp(tickDelta, target.lastRenderZ, target.getZ());
        VertexConsumer buffer = immediate.getBuffer(throughWalls ? OVERLAY_LAYER : DEPTH_LAYER);
        matrices.push();
        matrices.translate(x - camera.x, y - camera.y, z - camera.z);
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        float appear = MathHelper.clamp(moduleAlpha, 0.0F, 1.0F);
        appear = appear * appear * (3.0F - 2.0F * appear);

        for (Segment segment : segments) {
            float phase = channelPhase(now, segment.channel);
            float shaderPhase = phase(segment, phase);
            if (shaderPhase < 0.0F) continue;
            float intensity = appear * channelEnvelope(now, segment.channel)
                    * (segment.main ? 1.0F : 0.82F);
            int rgb = scaleRgb(color, intensity);
            int packed = (MathHelper.clamp((int) (shaderPhase * 255.0F), 0, 255) << 24) | rgb;
            append3D(buffer, matrix, segment, packed);
        }
        matrices.pop();
    }

    private void rebuildChannel(LivingEntity target, int channel, long startAt) {
        segments.removeIf(segment -> segment.channel == channel);
        channelStartAt[channel] = startAt;
        channelEndAt[channel] = startAt + switch (channel) {
            case 0 -> 760L + random.nextInt(321);
            case 1 -> 690L + random.nextInt(331);
            default -> 810L + random.nextInt(351);
        };
        channelShaderSeed[channel] = random.nextInt(4096);
        float height = Math.max(1.0F, target.getHeight());

        float radius = Math.max(0.42F, target.getWidth() * 0.5F + 0.19F);
        Vec3d[] source = path(radius, height, channel);
        addMain(source, channel);

        int microCount = 11 + random.nextInt(7);
        for (int i = 0; i < microCount; i++) {
            int root = 2 + random.nextInt(POINTS - 4);
            Vec3d start = source[root];
            Vec3d radial = new Vec3d(start.x, 0.0, start.z).normalize();
            Vec3d tangent = new Vec3d(-radial.z, 0.0, radial.x);
            double radialDirection = random.nextFloat() < 0.46F ? -0.72 : 0.88;
            Vec3d direction = radial.multiply(radialDirection).add(tangent.multiply(gaussian(0.48)))
                    .add(0.0, gaussian(0.56), 0.0).normalize();
            float reveal = 0.05F + root / (float) (POINTS - 1) * 0.23F + random.nextFloat() * 0.22F;
            addBranch(start, direction, reveal, channel);
        }
    }

    private void addBranch(Vec3d start, Vec3d direction, float reveal, int channel) {
        int links = 2 + random.nextInt(3);
        Vec3d current = start;
        Vec3d heading = direction;
        float baseWidth = 0.20F + random.nextFloat() * 0.065F;
        for (int link = 0; link < links; link++) {
            double length = (0.068 + random.nextDouble() * 0.068) * (1.0 - link * 0.13);
            heading = heading.add(gaussian(0.24), gaussian(0.20), gaussian(0.24)).normalize();
            Vec3d end = current.add(heading.multiply(length));
            segments.add(segment(current, end, reveal + link * (0.025F + random.nextFloat() * 0.018F),
                    0.16F + random.nextFloat() * 0.09F, baseWidth * (1.0F - link * 0.21F), false, channel));
            current = end;
        }
    }

    private Vec3d[] path(float radius, float height, int style) {
        Vec3d[] result = new Vec3d[POINTS];
        double base = random.nextDouble() * Math.PI * 2.0;
        double direction = random.nextBoolean() ? 1.0 : -1.0;
        double turns = style == 0 ? 0.18 + random.nextDouble() * 0.68 : 0.62 + random.nextDouble() * 1.08;
        double angularDrift = gaussian(style == 0 ? 0.095 : 0.14);
        double radiusDrift = gaussian(0.055);
        double contactA = 0.18 + random.nextDouble() * 0.28;
        double contactB = 0.58 + random.nextDouble() * 0.26;
        double contactWidthA = 0.065 + random.nextDouble() * 0.055;
        double contactWidthB = 0.075 + random.nextDouble() * 0.06;
        for (int i = 0; i < POINTS; i++) {
            float p = i / (float) (POINTS - 1);
            angularDrift = angularDrift * 0.72 + gaussian(style == 0 ? 0.072 : 0.105);
            radiusDrift = radiusDrift * 0.64 + gaussian(style == 0 ? 0.065 : 0.09);
            double angle = base + direction * p * Math.PI * 2.0 * turns + angularDrift
                    + Math.sin(p * Math.PI * (3.0 + style * 2.0) + base) * (0.028 + random.nextDouble() * 0.022);
            double cone = MathHelper.lerp(p, style == 0 ? 1.13 : 1.18, style == 0 ? 0.96 : 1.0);
            double pullA = Math.exp(-Math.pow((p - contactA) / contactWidthA, 2.0));
            double pullB = Math.exp(-Math.pow((p - contactB) / contactWidthB, 2.0));
            double surfaceCrawl = 1.0 - 0.27 * pullA - 0.23 * pullB;
            double r = radius * cone * surfaceCrawl
                    * MathHelper.clamp(1.0 + radiusDrift, 0.86, 1.18);
            double py = 0.035 + p * (height + 0.035)
                    + (i == 0 || i == POINTS - 1 ? 0.0 : gaussian(height * 0.022));
            result[i] = new Vec3d(Math.cos(angle) * r, py, Math.sin(angle) * r);
        }
        return result;
    }

    private void addMain(Vec3d[] points, int channel) {
        float widthDrift = 0.0F;
        for (int i = 0; i + 1 < points.length; i++) {
            float p = i / (float) (POINTS - 1);
            widthDrift = widthDrift * 0.58F + (random.nextFloat() - 0.5F) * 0.22F;
            float width = MathHelper.lerp(p, channel == 0 ? 0.44F : 0.40F,
                    channel == 2 ? 0.23F : 0.25F) * MathHelper.clamp(1.0F + widthDrift, 0.84F, 1.17F);
            float revealJitter = random.nextFloat() * 0.024F;
            Segment main = segment(points[i], points[i + 1],
                    0.006F + p * (channel == 0 ? 0.19F : 0.23F) + revealJitter,
                    channel == 0 ? 0.085F : 0.095F, width, true, channel);

            main.seed = channelShaderSeed[channel];
            segments.add(main);
        }
    }

    private Segment segment(Vec3d start, Vec3d end, float reveal, float grow,
                            float width, boolean main, int channel) {
        Segment s = new Segment();
        s.start = start; s.end = end; s.reveal = reveal; s.grow = grow;
        s.width = width; s.main = main; s.channel = channel;
        s.seed = Math.floorMod(seed++ * 73 + random.nextInt(53), 4096);
        return s;
    }

    private float channelPhase(long now, int channel) {
        long age = now - channelStartAt[channel];
        long duration = channelEndAt[channel] - channelStartAt[channel];
        if (age < 0L || age >= duration) return -1.0F;
        return age / (float) duration;
    }

    private float channelEnvelope(long now, int channel) {
        long age = now - channelStartAt[channel];
        long remaining = channelEndAt[channel] - now;
        if (age < 0L || remaining <= 0L) return 0.0F;
        float fadeIn = MathHelper.clamp(age / 105.0F, 0.0F, 1.0F);
        float fadeOut = MathHelper.clamp(remaining / 155.0F, 0.0F, 1.0F);
        fadeIn = fadeIn * fadeIn * (3.0F - 2.0F * fadeIn);
        fadeOut = fadeOut * fadeOut * (3.0F - 2.0F * fadeOut);
        return fadeIn * fadeOut;
    }

    private static float phase(Segment s, float phase) {
        if (phase < s.reveal) return -1.0F;
        if (!s.main) {
            float p = (phase - s.reveal) / s.grow;
            return p >= 1.0F ? -1.0F : p;
        }
        if (phase < s.reveal + s.grow) {
            float leader = MathHelper.clamp((phase - s.reveal) / s.grow, 0.0F, 1.0F);
            leader = leader * leader * (3.0F - 2.0F * leader);
            return 0.055F + leader * 0.345F;
        }
        float reverse = MathHelper.clamp((phase - 0.32F) / 0.13F, 0.0F, 1.0F);
        reverse = 1.0F - Math.abs(reverse * 2.0F - 1.0F);
        float echo = 0.5F + 0.5F * (float) Math.sin(phase * 19.0F + s.seed * 0.047F
                + Math.sin(phase * 41.0F + s.seed * 0.09F) * 0.28F);
        if (phase < 0.73F) return 0.43F + reverse * 0.14F + echo * 0.055F;
        return 0.68F + MathHelper.clamp((phase - 0.73F) / 0.27F, 0.0F, 1.0F) * 0.319F;
    }

    private static void append3D(VertexConsumer buffer, Matrix4f matrix, Segment s, int color) {
        double dx = s.end.x - s.start.x;
        double dy = s.end.y - s.start.y;
        double dz = s.end.z - s.start.z;
        double inverseLength = 1.0 / Math.sqrt(dx * dx + dy * dy + dz * dz);
        dx *= inverseLength; dy *= inverseLength; dz *= inverseLength;

        double ax;
        double ay;
        double az;
        if (Math.abs(dy) < 0.82) {
            ax = -dz; ay = 0.0; az = dx;
        } else {
            ax = 0.0; ay = dz; az = -dy;
        }
        double inverseA = 1.0 / Math.sqrt(ax * ax + ay * ay + az * az);
        ax *= inverseA; ay *= inverseA; az *= inverseA;
        double bx = dy * az - dz * ay;
        double by = dz * ax - dx * az;
        double bz = dx * ay - dy * ax;

        for (int plane = 0; plane < PLANES; plane++) {
            double angle = Math.PI * plane / PLANES;
            double cos = Math.cos(angle) * s.width * 0.5;
            double sin = Math.sin(angle) * s.width * 0.5;
            double sx = ax * cos + bx * sin;
            double sy = ay * cos + by * sin;
            double sz = az * cos + bz * sin;
            float light = switch (plane) {
                case 0 -> 1.0F;
                case 1 -> 0.72F;
                case 2 -> 0.54F;
                default -> 0.40F;
            };
            append(buffer, matrix, s, sx, sy, sz, dim(color, light));
        }
    }

    private static void append(VertexConsumer b, Matrix4f m, Segment s,
                               double sx, double sy, double sz, int color) {
        float seed = s.seed * 2.0F;
        vertex(b, m, s.start.x - sx, s.start.y - sy, s.start.z - sz, seed, 0, color);
        vertex(b, m, s.end.x - sx, s.end.y - sy, s.end.z - sz, seed + 1, 0, color);
        vertex(b, m, s.end.x + sx, s.end.y + sy, s.end.z + sz, seed + 1, 1, color);
        vertex(b, m, s.start.x + sx, s.start.y + sy, s.start.z + sz, seed, 1, color);
    }

    private static void vertex(VertexConsumer b, Matrix4f m, double x, double y, double z,
                               float u, float v, int color) {
        b.vertex(m, (float) x, (float) y, (float) z).texture(u, v).color(color);
    }

    private static int scaleRgb(int color, float scale) {
        return MathHelper.clamp((int) ((color >> 16 & 255) * scale), 0, 255) << 16
                | MathHelper.clamp((int) ((color >> 8 & 255) * scale), 0, 255) << 8
                | MathHelper.clamp((int) ((color & 255) * scale), 0, 255);
    }

    private static int dim(int color, float scale) {
        return color & 0xFF000000 | scaleRgb(color, scale);
    }

    private double gaussian(double amount) { return random.nextGaussian() * amount; }

    private static final class Segment {
        Vec3d start, end;
        float reveal, grow, width;
        int seed, channel;
        boolean main;
    }
}
