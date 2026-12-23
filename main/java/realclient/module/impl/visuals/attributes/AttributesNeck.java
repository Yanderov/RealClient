package realclient.module.impl.visuals.attributes;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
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
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import realclient.event.render.EventRender3D;
import realclient.module.impl.visuals.Attributes;
import realclient.utils.render.ColorUtil;

public final class AttributesNeck {
    private static final Vec3d[] RIGHT_CONTOUR = computeGeckoFrillContour(1.0F, 1.0F);
    private static final Vec3d[] LEFT_CONTOUR = computeGeckoFrillContour(-1.0F, 1.0F);

    private static final RenderPipeline MEMBRANE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(new Snippet[]{RenderPipelines.POSITION_COLOR_SNIPPET})
                    .withLocation(Identifier.of("realclient", "pipeline/world/attributes_neck_membrane"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.TRIANGLES)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build());

    private static final RenderLayer MEMBRANE_LAYER = RenderLayer.of(
            "realclient_attributes_neck_membrane",
            RenderSetup.builder(MEMBRANE_PIPELINE).expectedBufferSize(16384).translucent().build());

    private static final RenderPipeline LINES_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(new Snippet[]{RenderPipelines.POSITION_COLOR_SNIPPET})
                    .withLocation(Identifier.of("realclient", "pipeline/world/attributes_neck_lines"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.DEBUG_LINES)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build());

    private static final RenderLayer LINES_LAYER = RenderLayer.of(
            "realclient_attributes_neck_lines",
            RenderSetup.builder(LINES_PIPELINE).expectedBufferSize(8192).translucent().build());

    private final Attributes parent;
    private final MinecraftClient mc = MinecraftClient.getInstance();

    private Immediate immediate;

    public AttributesNeck(Attributes parent) {
        this.parent = parent;
    }

    public void deactivate() {
        this.immediate = null;
    }

    public void onRender3D(EventRender3D event) {
        if (mc.player == null || mc.world == null) return;
        PlayerEntity player = mc.player;
        if (player == mc.player && mc.options.getPerspective().isFirstPerson()) return;
        if (!player.isAlive() || player.isInvisible()) return;
        EntityPose pose = player.getPose();
        if (pose == EntityPose.SWIMMING || player.isInSwimmingPose() || player.isGliding()) return;

        float tickDelta = event.getTickDelta();
        Vec3d cameraPos = event.getCameraPos();
        MatrixStack matrices = event.getMatrixStack();

        Vec3d pos = player.getLerpedPos(tickDelta);
        double px = pos.x - cameraPos.x;
        double py = pos.y - cameraPos.y;
        double pz = pos.z - cameraPos.z;

        float headYaw = MathHelper.lerpAngleDegrees(tickDelta, player.lastHeadYaw, player.headYaw);
        float pitch = player.getPitch(tickDelta);
        float headBaseY = player.isSneaking() ? 1.27F : 1.50F;
        float headBaseZ = 0.0F;
        float scale = 1.0F;

        int theme = ColorUtil.theme(255);
        int outlineColor = ColorUtil.replAlpha(ColorUtil.multDark(theme, 0.50F), 235);
        int boneColor = ColorUtil.replAlpha(ColorUtil.interpolate(theme, 0xFFFFFFFF, 0.20), 200);

        matrices.push();
        matrices.translate(px, py, pz);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F - headYaw));
        matrices.translate(0.0F, headBaseY, headBaseZ);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-pitch));
        matrices.scale(scale, scale, scale);

        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(35.0F));
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        matrices.pop();

        if (this.immediate == null) this.immediate = VertexConsumerProvider.immediate(this.parent.allocator());
        Immediate immediate = this.immediate;

        VertexConsumer membraneBuf = immediate.getBuffer(MEMBRANE_LAYER);
        drawFrillMembrane(membraneBuf, matrix, RIGHT_CONTOUR, theme);
        drawFrillMembrane(membraneBuf, matrix, LEFT_CONTOUR, theme);

        VertexConsumer lineBuf = immediate.getBuffer(LINES_LAYER);
        drawFrillSpines(lineBuf, matrix, RIGHT_CONTOUR, boneColor);
        drawFrillSpines(lineBuf, matrix, LEFT_CONTOUR, boneColor);
        drawFrillOutline(lineBuf, matrix, RIGHT_CONTOUR, outlineColor);
        drawFrillOutline(lineBuf, matrix, LEFT_CONTOUR, outlineColor);

        immediate.draw();
    }

    private static Vec3d[] computeGeckoFrillContour(float side, float fold) {
        Vec3d neckBase = new Vec3d(side * 0.10, 0.0, 0.0);
        Vec3d neckBottom = new Vec3d(side * 0.18, -0.08, 0.0);

        float[] rayAngles = {5.0F, 30.0F, 55.0F, 80.0F, 100.0F};
        float[] rayLengths = {0.50F, 0.85F, 1.05F, 0.90F, 0.55F};

        java.util.List<Vec3d> contour = new java.util.ArrayList<>();
        contour.add(neckBase);

        Vec3d[] tips = new Vec3d[rayAngles.length];
        for (int i = 0; i < rayAngles.length; i++) {
            float angle = rayAngles[i];
            double rad = Math.toRadians(angle);
            float lengthOpen = rayLengths[i];
            float length = lengthOpen * MathHelper.lerp(fold, 0.55F, 1.0F);
            double rx = side * (float) Math.sin(rad) * length;
            double ry = (float) Math.cos(rad) * length;
            tips[i] = new Vec3d(rx, ry, 0.0);
        }

        contour.add(tips[0]);
        for (int i = 0; i < tips.length - 1; i++) {
            appendBatArch(contour, tips[i], tips[i + 1], neckBase, 4, 0.18F * fold);
            contour.add(tips[i + 1]);
        }

        contour.add(neckBottom);
        return contour.toArray(new Vec3d[0]);
    }

    private void drawFrillMembrane(VertexConsumer buffer, Matrix4f matrix, Vec3d[] contour, int theme) {
        if (contour.length < 3) return;
        Vec3d origin = contour[0];

        double maxDist = 0.0;
        for (int i = 1; i < contour.length; i++) {
            double d = contour[i].distanceTo(origin);
            if (d > maxDist) maxDist = d;
        }
        if (maxDist < 1e-4) maxDist = 1.0;

        int aOrigin = 130;

        int n = contour.length;
        for (int i = 1; i < n - 1; i++) {
            Vec3d p1 = contour[i];
            Vec3d p2 = contour[i + 1];
            int a1 = (int) ((1.0 - p1.distanceTo(origin) / maxDist) * 90.0 + 30.0);
            int a2 = (int) ((1.0 - p2.distanceTo(origin) / maxDist) * 90.0 + 30.0);
            int originColor = ColorUtil.themeAt(0.0f, aOrigin);
            int color1 = ColorUtil.themeAt(i / (float) (n - 1), a1);
            int color2 = ColorUtil.themeAt((i + 1) / (float) (n - 1), a2);

            vertexColor(buffer, matrix, origin, originColor);
            vertexColor(buffer, matrix, p1, color1);
            vertexColor(buffer, matrix, p2, color2);

            vertexColor(buffer, matrix, origin, originColor);
            vertexColor(buffer, matrix, p2, color2);
            vertexColor(buffer, matrix, p1, color1);
        }
    }

    private void drawFrillSpines(VertexConsumer buffer, Matrix4f matrix, Vec3d[] contour, int color) {
        if (contour.length < 7) return;
        Vec3d origin = contour[0];
        int a = ColorUtil.alpha(color);
        int stride = 4;
        for (int f = 0; f < 5; f++) {
            int idx = 1 + f * stride;
            if (idx >= contour.length) break;
            Vec3d tip = contour[idx];
            vertexColor(buffer, matrix, origin, ColorUtil.themeAt(0.0f, a));
            vertexColor(buffer, matrix, tip,
                    ColorUtil.themeAt(idx / (float) contour.length, (int) (a * 0.55F)));
        }
    }

    private void drawFrillOutline(VertexConsumer buffer, Matrix4f matrix, Vec3d[] contour, int color) {
        if (contour.length < 2) return;
        int a = ColorUtil.alpha(color);

        for (int i = 0; i < contour.length; i++) {
            Vec3d cur = contour[i];
            Vec3d next = contour[(i + 1) % contour.length];
            vertexColor(buffer, matrix, cur,
                    ColorUtil.themeAt(i / (float) contour.length, a));
            vertexColor(buffer, matrix, next,
                    ColorUtil.themeAt((i + 1) / (float) contour.length, a));
        }
    }

    private static void vertexColor(VertexConsumer buffer, Matrix4f matrix, Vec3d point, int color) {
        buffer.vertex(matrix, (float) point.x, (float) point.y, (float) point.z)
                .color(ColorUtil.red(color), ColorUtil.green(color),
                        ColorUtil.blue(color), ColorUtil.alpha(color));
    }

    private static void appendBatArch(java.util.List<Vec3d> out, Vec3d a, Vec3d b, Vec3d origin, int segments, float depth) {
        double dx = b.x - a.x;
        double dy = b.y - a.y;
        double dz = b.z - a.z;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-4) return;
        double mx = (a.x + b.x) * 0.5;
        double my = (a.y + b.y) * 0.5;
        double mz = (a.z + b.z) * 0.5;
        double pullX = origin.x - mx;
        double pullY = origin.y - my;
        double pullZ = origin.z - mz;
        double pullLen = Math.sqrt(pullX * pullX + pullY * pullY + pullZ * pullZ);
        if (pullLen < 1e-4) return;
        double nx = pullX / pullLen;
        double ny = pullY / pullLen;
        double nz = pullZ / pullLen;

        double archDepth = len * depth;

        for (int i = 1; i < segments; i++) {
            double tParam = i / (double) segments;
            double lx = a.x + dx * tParam;
            double ly = a.y + dy * tParam;
            double lz = a.z + dz * tParam;
            double bow = Math.sin(tParam * Math.PI) * archDepth;
            out.add(new Vec3d(lx + nx * bow, ly + ny * bow, lz + nz * bow));
        }
    }
}
