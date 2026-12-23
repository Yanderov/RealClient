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
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import realclient.event.render.EventRender3D;
import realclient.module.impl.visuals.Attributes;
import realclient.utils.friends.FriendStorage;
import realclient.utils.render.ColorUtil;

public final class AttributesChinaHat {
    private static final int HAT_SLICES = 90;
    private static final double[] HAT_SIN = new double[HAT_SLICES + 1];
    private static final double[] HAT_COS = new double[HAT_SLICES + 1];
    static {
        for (int i = 0; i <= HAT_SLICES; i++) {
            double angle = i * 2.0 * Math.PI / HAT_SLICES;
            HAT_SIN[i] = Math.sin(angle);
            HAT_COS[i] = Math.cos(angle);
        }
    }

    private static final RenderPipeline CONE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(new Snippet[]{RenderPipelines.POSITION_COLOR_SNIPPET})
                    .withLocation(Identifier.of("realclient", "pipeline/world/attributes_china_hat_cone"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.TRIANGLES)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(true)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build());

    private static final RenderPipeline CONE_LINE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(new Snippet[]{RenderPipelines.POSITION_COLOR_SNIPPET})
                    .withLocation(Identifier.of("realclient", "pipeline/world/attributes_china_hat_line"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.DEBUG_LINE_STRIP)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build());

    private static final RenderLayer CONE_LAYER = RenderLayer.of(
            "realclient_attributes_china_hat_cone",
            RenderSetup.builder(CONE_PIPELINE).expectedBufferSize(4096).translucent().build());

    private static final RenderLayer CONE_LINE_LAYER = RenderLayer.of(
            "realclient_attributes_china_hat_line",
            RenderSetup.builder(CONE_LINE_PIPELINE).expectedBufferSize(2048).translucent().build());

    private final Attributes parent;
    private final MinecraftClient mc = MinecraftClient.getInstance();

    private Immediate immediate;

    public AttributesChinaHat(Attributes parent) {
        this.parent = parent;
    }

    public void deactivate() {
        this.immediate = null;
    }

    public void onRender3D(EventRender3D event) {
        if (mc.player == null || mc.world == null) return;

        float tickDelta = event.getTickDelta();
        Vec3d cameraPos = event.getCameraPos();
        MatrixStack matrices = event.getMatrixStack();

        if (this.immediate == null) {
            this.immediate = VertexConsumerProvider.immediate(parent.allocator());
        }

        try {
            for (PlayerEntity player : parent.renderCandidates()) {
                if (player != mc.player && !FriendStorage.isFriend(player.getName().getString())) continue;
                if (player == mc.player && mc.options.getPerspective().isFirstPerson()) continue;
                if (!player.isAlive() || player.isInvisible()) continue;

                matrices.push();

                Vec3d lerpedPos = player.getLerpedPos(tickDelta);
                double x = lerpedPos.x - cameraPos.x;
                double y = lerpedPos.y - cameraPos.y + player.getHeight();
                double z = lerpedPos.z - cameraPos.z;

                boolean hasHelmet = !player.getEquippedStack(EquipmentSlot.HEAD).isEmpty();

                double neckY = y - (player.isSneaking() ? 0.35 : 0.37);
                matrices.translate(x, neckY, z);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-player.getHeadYaw()));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(player.getPitch()));

                double localOffset = hasHelmet ? 0.43 : 0.37;
                matrices.translate(0.0, localOffset, 0.0);

                drawConeHat(matrices.peek().getPositionMatrix(), player);

                matrices.pop();
            }
            this.immediate.draw();
        } catch (Exception e) {
            deactivate();
        }
    }

    private void drawConeHat(Matrix4f matrix, PlayerEntity player) {

        double radius = player.getBoundingBox().maxX - player.getBoundingBox().minX;
        float apexHeight = 0.3f;
        int black = ColorUtil.getColor(0, 0, 0, 255);

        VertexConsumer cone = this.immediate.getBuffer(CONE_LAYER);
        for (int i = 0; i < HAT_SLICES; i++) {
            int theme1 = ColorUtil.themeAt(i / (float) HAT_SLICES, 255);
            int theme2 = ColorUtil.themeAt((i + 1) / (float) HAT_SLICES, 255);
            int fade1 = waveFade(i * 8, black, theme1);
            int fade2 = waveFade((i + 1) * 8, black, theme2);

            int cone1 = ColorUtil.multAlpha(fade1, 0.85f);
            int cone2 = ColorUtil.multAlpha(fade2, 0.85f);

            vertexColor(cone, matrix, 0.0f, apexHeight, 0.0f, fade1);
            vertexColor(cone, matrix, (float) (HAT_SIN[i] * radius), 0.0f, (float) (HAT_COS[i] * radius), cone1);
            vertexColor(cone, matrix, (float) (HAT_SIN[i + 1] * radius), 0.0f, (float) (HAT_COS[i + 1] * radius), cone2);
        }

        VertexConsumer lineConsumer = this.immediate.getBuffer(CONE_LINE_LAYER);
        for (int i = 0; i <= HAT_SLICES; i++) {
            int theme = ColorUtil.themeAt(i / (float) HAT_SLICES, 255);
            int color = waveFade(i * 8, black, theme);
            vertexColor(lineConsumer, matrix, (float) (HAT_SIN[i] * radius), 0.0f, (float) (HAT_COS[i] * radius), color);
        }
    }

    private static int waveFade(int angle, int black, int theme) {
        int inner = ColorUtil.fade(3, angle, black, theme);
        return ColorUtil.fade(3, angle, black, inner);
    }

    private static void vertexColor(VertexConsumer buffer, Matrix4f matrix, float x, float y, float z, int color) {
        buffer.vertex(matrix, x, y, z)
                .color(ColorUtil.red(color), ColorUtil.green(color), ColorUtil.blue(color), ColorUtil.alpha(color));
    }
}
