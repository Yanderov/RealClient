package vesence.remote;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import vesence.remote.ClickGuiPresenceService.GuiSnapshot;
import vesence.remote.RemoteClickGuiWorldRenderer.WorldPanel;

@Environment(EnvType.CLIENT)
public final class ClickGuiPanelFeatureRenderer
        extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
    private static final float PANEL_WIDTH = 1.62F;
    private static final float MIN_HEIGHT = 1.02F;
    private static final float MAX_HEIGHT = 1.30F;

    private static final float HAND_Y = 0.60F;
    private static final float HAND_Z = -0.57F;

    private static final float HOLD_TILT_X = 0.16F;
    private final Quaternionf partRotation = new Quaternionf();

    public ClickGuiPanelFeatureRenderer(
            FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
        super(context);
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                       PlayerEntityRenderState state, float limbAngle, float limbDistance) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.world == null
                || !(client.world.getEntityById(state.id) instanceof PlayerEntity player)) return;
        GuiSnapshot snapshot = ClickGuiPresenceService.getInstance().snapshotFor(player);
        WorldPanel panel = RemoteClickGuiWorldRenderer.getInstance().panelFor(player);
        if (snapshot == null || panel == null) return;

        float visibility = smooth(snapshot.visibility(System.currentTimeMillis()));
        if (visibility <= 0.001F) return;
        float tickProgress = client.getRenderTickCounter().getTickProgress(false);
        float bob = MathHelper.sin((state.age + tickProgress) * 0.10F) * 0.010F;
        float height = MathHelper.clamp(PANEL_WIDTH / Math.max(0.2F, panel.aspectRatio()),
                MIN_HEIGHT, MAX_HEIGHT);
        float entrance = 0.84F + visibility * 0.16F;

        matrices.push();
        applyPartTransform(matrices, getContextModel().getRootPart());
        applyPartTransform(matrices, getContextModel().body);

        float tilt = HOLD_TILT_X;
        float handDepth = HAND_Z - (1.0F - visibility) * 0.06F;
        matrices.translate(
                0.0F,
                HAND_Y - MathHelper.cos(tilt) * height + bob,
                handDepth - MathHelper.sin(tilt) * height);

        matrices.multiply(partRotation.identity().rotateX(tilt));
        matrices.scale(entrance, entrance, entrance);

        Matrix4f matrix = new Matrix4f(matrices.peek().getPositionMatrix());

        RenderLayer layer = RenderLayers.itemEntityTranslucentCull(panel.texture());
        float left = -PANEL_WIDTH * 0.5F;
        float right = PANEL_WIDTH * 0.5F;
        float top = 0.0F;
        float bottom = height;
        queue.submitCustom(matrices, layer, (entry, out) -> {

            vertex(out, matrix, right, top, 0.010F,
                    panel.u0(), panel.vTop(), 1.0F, 1.0F, 1.0F, visibility, light, 1.0F);
            vertex(out, matrix, right, bottom, 0.010F,
                    panel.u0(), panel.vBottom(), 1.0F, 1.0F, 1.0F, visibility, light, 1.0F);
            vertex(out, matrix, left, bottom, 0.010F,
                    panel.u1(), panel.vBottom(), 1.0F, 1.0F, 1.0F, visibility, light, 1.0F);
            vertex(out, matrix, left, top, 0.010F,
                    panel.u1(), panel.vTop(), 1.0F, 1.0F, 1.0F, visibility, light, 1.0F);

            float back = visibility * 0.94F;
            vertex(out, matrix, left, top, -0.010F,
                    panel.u0(), panel.vTop(), 0.055F, 0.065F, 0.085F, back, light, -1.0F);
            vertex(out, matrix, left, bottom, -0.010F,
                    panel.u0(), panel.vBottom(), 0.055F, 0.065F, 0.085F, back, light, -1.0F);
            vertex(out, matrix, right, bottom, -0.010F,
                    panel.u1(), panel.vBottom(), 0.055F, 0.065F, 0.085F, back, light, -1.0F);
            vertex(out, matrix, right, top, -0.010F,
                    panel.u1(), panel.vTop(), 0.055F, 0.065F, 0.085F, back, light, -1.0F);
        });
        matrices.pop();
    }

    private static void vertex(VertexConsumer out, Matrix4f matrix, float x, float y, float z,
                               float u, float v, float red, float green, float blue,
                               float alpha, int light, float normalZ) {
        out.vertex(matrix, x, y, z)
                .color(red, green, blue, alpha)
                .texture(u, v)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(light)
                .normal(0.0F, 0.0F, normalZ);
    }

    private void applyPartTransform(MatrixStack matrices, ModelPart part) {
        final float unit = 1.0F / 16.0F;
        matrices.translate(part.originX * unit, part.originY * unit, part.originZ * unit);
        if (part.roll != 0.0F || part.yaw != 0.0F || part.pitch != 0.0F) {
            matrices.multiply(partRotation.identity().rotateZYX(part.roll, part.yaw, part.pitch));
        }
        if (part.xScale != 1.0F || part.yScale != 1.0F || part.zScale != 1.0F) {
            matrices.scale(part.xScale, part.yScale, part.zScale);
        }
    }

    private static float smooth(float value) {
        float clamped = Math.max(0.0F, Math.min(1.0F, value));
        return clamped * clamped * (3.0F - 2.0F * clamped);
    }
}
