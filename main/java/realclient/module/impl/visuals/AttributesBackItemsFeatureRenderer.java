package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.item.ItemModelManager;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.AxolotlEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PigEntityModel;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.AxolotlEntityRenderState;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.passive.AxolotlEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import realclient.RealClient;

@Environment(EnvType.CLIENT)
public final class AttributesBackItemsFeatureRenderer extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
    private static final String TRIDENT = "Трезубец";
    private static final String KATANA = "Катана";
    private static final String PIG = "Свинья";
    private static final String AXOLOTL = "Аксолотль";

    private static final Identifier PIG_TEXTURE = Identifier.ofVanilla("textures/entity/pig/temperate_pig.png");

    private static final ItemStack TRIDENT_STACK = new ItemStack(Items.TRIDENT);
    private final ItemModelManager itemModelManager;
    private final ItemRenderState tridentState = new ItemRenderState();
    private final PigEntityModel pigModel;
    private final LivingEntityRenderState pigState = new LivingEntityRenderState();
    private final AxolotlEntityModel axolotlModel;
    private final AxolotlEntityRenderState axolotlState = new AxolotlEntityRenderState();
    private final Quaternionf partRotation = new Quaternionf();

    public AttributesBackItemsFeatureRenderer(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context,
                                              EntityRendererFactory.Context rendererContext) {
        super(context);
        this.itemModelManager = rendererContext.getItemModelManager();
        this.pigModel = new PigEntityModel(rendererContext.getPart(EntityModelLayers.PIG));
        this.axolotlModel = new AxolotlEntityModel(rendererContext.getPart(EntityModelLayers.AXOLOTL));
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                       PlayerEntityRenderState state, float limbAngle, float limbDistance) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null || RealClient.get == null || RealClient.get.manager == null) return;
        if (state.id != client.player.getId()) return;
        Attributes attributes = RealClient.get.manager.get(Attributes.class);
        if (attributes == null || !attributes.enable || !attributes.hasBackAttributeEnabled()) return;
        PlayerEntity player = client.player;

        if (attributes.isBackAttributeEnabled(TRIDENT)) renderVanillaTrident(matrices, queue, light, player, attributes);
        if (attributes.isBackAttributeEnabled(PIG)) renderPig(matrices, queue, light, state, attributes);
        if (attributes.isBackAttributeEnabled(AXOLOTL)) renderAxolotl(matrices, queue, light, state, attributes);
        if (attributes.isBackAttributeEnabled(KATANA)) renderKatana(matrices, queue, light, attributes);
    }

    private void renderVanillaTrident(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                                      PlayerEntity player, Attributes attributes) {
        matrices.push();
        applyPartTransform(matrices, getContextModel().body);
        matrices.translate(0.0F, 0.20F, 0.18F);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-25.0F));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(180.0F));
        float scale = attributes.backAttributeScale.get().floatValue();
        matrices.scale(scale, scale, scale);

        itemModelManager.clearAndUpdate(tridentState, TRIDENT_STACK, ItemDisplayContext.FIXED,
                player.getEntityWorld(), player, player.getId() + ItemDisplayContext.FIXED.ordinal());
        tridentState.render(matrices, queue, light, OverlayTexture.DEFAULT_UV, 0);
        matrices.pop();
    }

    private void renderKatana(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, Attributes attributes) {
        matrices.push();
        applyPartTransform(matrices, getContextModel().body);
        matrices.translate(0.0F, 0.30F, 0.23F);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-45.0F));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(15.0F));
        float scale = attributes.backAttributeScale.get().floatValue();
        matrices.scale(scale, scale, scale);

        int accent = shaderAccent(attributes.resolveThemeColor(), 1.0F);
        Matrix4f matrix = new Matrix4f(matrices.peek().getPositionMatrix());
        queue.submitCustom(matrices, AttributesBackItemsRenderLayers.BODY, (entry, vertices) -> {
            renderScabbard(vertices, matrix, accent, light);
            renderHilt(vertices, matrix, 0.475F, 0.49F, 0.26F, 0.52F, 0.045F, 5, 0.74F, accent, light);
        });
        queue.submitCustom(matrices, AttributesBackItemsRenderLayers.GLOW, (entry, vertices) -> {
            int glow = withAlpha(shaderAccent(attributes.resolveThemeColor(), 1.45F), 82);
            for (int i = 0; i < 5; i++) {
                box(vertices, matrix, -0.026F, 0.495F + i * 0.045F, -0.022F, 0.052F, 0.022F, 0.044F, glow, light);
            }
        });
        matrices.pop();
    }

    private void renderPig(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                           PlayerEntityRenderState playerState, Attributes attributes) {

        float scale = 0.40F * 1.5F;
        float speed = attributes.pigRunSpeed.get().floatValue();
        matrices.push();
        applyPartTransform(matrices, getContextModel().getRootPart());
        applyPartTransform(matrices, getContextModel().body);
        matrices.translate(0.0F, 0.45F + MathHelper.sin(playerState.age * 0.08F) * 0.010F, 0.125F + scale * 0.10F);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90.0F));
        matrices.scale(scale, scale, scale);

        pigState.age = playerState.age * (0.35F + speed * 0.55F);
        pigState.limbSwingAnimationProgress = pigState.age;
        pigState.limbSwingAmplitude = 0.25F + speed * 0.65F;
        pigState.baseScale = 1.0F;
        pigState.ageScale = 1.0F;
        pigState.baby = false;
        pigState.invisible = false;
        pigModel.setAngles(pigState);

        queue.submitModelPart(pigModel.getRootPart(), matrices, RenderLayers.entityCutoutNoCull(PIG_TEXTURE),
                light, OverlayTexture.DEFAULT_UV, null);
        matrices.pop();
    }

    private void renderAxolotl(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                               PlayerEntityRenderState playerState, Attributes attributes) {

        float scale = 0.45F * 1.5F;
        float speed = attributes.axolotlSwimSpeed.get().floatValue();
        matrices.push();
        applyPartTransform(matrices, getContextModel().getRootPart());
        applyPartTransform(matrices, getContextModel().body);
        matrices.translate(0.0F, 0.45F + MathHelper.sin(playerState.age * 0.10F) * 0.010F, 0.35F + scale * 0.30F);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90.0F));
        matrices.scale(scale, scale, scale);

        axolotlState.age = playerState.age * (0.40F + speed * 0.55F);
        axolotlState.limbSwingAnimationProgress = axolotlState.age;
        axolotlState.limbSwingAmplitude = 0.30F + speed * 0.70F;
        axolotlState.baseScale = 1.0F;
        axolotlState.ageScale = 1.0F;
        axolotlState.touchingWater = true;
        axolotlState.inWaterValue = 1.0F;
        axolotlState.isMovingValue = 1.0F;
        axolotlState.variant = axolotlVariant(attributes.axolotlVariant.get());
        axolotlState.invisible = false;
        axolotlModel.setAngles(axolotlState);
        Identifier texture = Identifier.ofVanilla("textures/entity/axolotl/axolotl_" + axolotlState.variant.getId() + ".png");
        queue.submitModelPart(axolotlModel.getRootPart(), matrices, RenderLayers.entityCutoutNoCull(texture),
                light, OverlayTexture.DEFAULT_UV, null);
        matrices.pop();
    }

    private static AxolotlEntity.Variant axolotlVariant(String value) {
        return switch (value) {
            case "Дикий" -> AxolotlEntity.Variant.WILD;
            case "Золотой" -> AxolotlEntity.Variant.GOLD;
            case "Голубой" -> AxolotlEntity.Variant.BLUE;
            case "Бирюзовый" -> AxolotlEntity.Variant.CYAN;
            default -> AxolotlEntity.Variant.LUCY;
        };
    }

    private static void renderScabbard(net.minecraft.client.render.VertexConsumer v, Matrix4f m, int accent, int light) {
        cylinder(v, m, 0, -0.475F, 0, 0.020F, 0.013F, 0.95F, 12, 0xFF1C1C1C, light);
        cylinder(v, m, 0, -0.490F, 0, 0.021F, 0.014F, 0.035F, 12, 0xFFD4AF37, light);
        cylinder(v, m, 0, 0.12F, 0, 0.023F, 0.016F, 0.018F, 12, accent, light);
        cylinder(v, m, 0, 0.20F, 0, 0.023F, 0.016F, 0.018F, 12, accent, light);
        cylinder(v, m, 0, 0.26F, 0, 0.022F, 0.015F, 0.014F, 12, accent, light);
        cylinder(v, m, 0, 0.32F, 0, 0.022F, 0.015F, 0.014F, 12, accent, light);
    }

    private static void renderHilt(net.minecraft.client.render.VertexConsumer v, Matrix4f m,
                                   float guardY, float handleY, float handleH, float wrapStart, float wrapStep,
                                   int wrapCount, float pommelY, int accent, int light) {
        cylinder(v, m, 0, guardY, 0, 0.048F, 0.038F, 0.014F, 16, 0xFFD4AF37, light);
        cylinder(v, m, 0, guardY + 0.001F, 0, 0.042F, 0.032F, 0.012F, 16, 0xFF1C1C1C, light);
        cylinder(v, m, 0, handleY, 0, 0.015F, 0.011F, handleH, 10, 0xFF1C1C1C, light);
        for (int i = 0; i < wrapCount; i++) {
            cylinder(v, m, 0, wrapStart + wrapStep * i, 0, 0.019F, 0.015F, 0.016F, 8, accent, light);
        }
        cylinder(v, m, 0, pommelY, 0, 0.017F, 0.013F, 0.018F, 10, 0xFFD4AF37, light);
    }

    private static void cylinder(net.minecraft.client.render.VertexConsumer v, Matrix4f m,
                                 float cx, float cy, float cz, float rx, float rz, float height,
                                 int segments, int color, int light) {
        for (int i = 0; i < segments; i++) {
            float a0 = (float) (Math.PI * 2.0 * i / segments);
            float a1 = (float) (Math.PI * 2.0 * (i + 1) / segments);
            float x0 = cx + MathHelper.cos(a0) * rx;
            float z0 = cz + MathHelper.sin(a0) * rz;
            float x1 = cx + MathHelper.cos(a1) * rx;
            float z1 = cz + MathHelper.sin(a1) * rz;
            quad(v, m, x0, cy, z0, x1, cy, z1, x1, cy + height, z1, x0, cy + height, z0,
                    color, light, MathHelper.cos((a0 + a1) * 0.5F), 0, MathHelper.sin((a0 + a1) * 0.5F));
        }
    }

    private static void blade(net.minecraft.client.render.VertexConsumer v, Matrix4f m,
                              float cx, float cy, float cz, float halfW, float height, float spineD, float edgeD,
                              int metal, int accent, int light) {
        final int segments = 10;
        for (int i = 0; i < segments; i++) {
            float t0 = (float) i / segments;
            float t1 = (float) (i + 1) / segments;
            float f0 = taper(t0), f1 = taper(t1);
            float y0 = cy + height * t0, y1 = cy + height * t1;
            float w0 = halfW * f0, w1 = halfW * f1, s0 = spineD * f0, s1 = spineD * f1, e0 = edgeD * f0, e1 = edgeD * f1;
            quad(v, m, cx, y0, cz - s0, cx - w0, y0, cz, cx - w1, y1, cz, cx, y1, cz - s1, metal, light, -1, 0, -1);
            quad(v, m, cx - w0, y0, cz, cx, y0, cz + e0, cx, y1, cz + e1, cx - w1, y1, cz, accent, light, -1, 0, 1);
            quad(v, m, cx, y0, cz + e0, cx + w0, y0, cz, cx + w1, y1, cz, cx, y1, cz + e1, metal, light, 1, 0, 1);
            quad(v, m, cx + w0, y0, cz, cx, y0, cz - s0, cx, y1, cz - s1, cx + w1, y1, cz, accent, light, 1, 0, -1);
        }
    }

    private static float taper(float t) {
        if (t <= 0.82F) return 1.0F;
        float f = (t - 0.82F) / 0.18F;
        return 1.0F - f * f;
    }

    private static void box(net.minecraft.client.render.VertexConsumer v, Matrix4f m,
                            float x, float y, float z, float w, float h, float d, int color, int light) {
        float x2 = x + w, y2 = y + h, z2 = z + d;
        quad(v, m, x, y, z, x2, y, z, x2, y2, z, x, y2, z, color, light, 0, 0, -1);
        quad(v, m, x2, y, z2, x, y, z2, x, y2, z2, x2, y2, z2, color, light, 0, 0, 1);
        quad(v, m, x, y, z2, x, y, z, x, y2, z, x, y2, z2, color, light, -1, 0, 0);
        quad(v, m, x2, y, z, x2, y, z2, x2, y2, z2, x2, y2, z, color, light, 1, 0, 0);
        quad(v, m, x, y2, z, x2, y2, z, x2, y2, z2, x, y2, z2, color, light, 0, 1, 0);
        quad(v, m, x, y, z2, x2, y, z2, x2, y, z, x, y, z, color, light, 0, -1, 0);
    }

    private static void quad(net.minecraft.client.render.VertexConsumer v, Matrix4f m,
                             float x1, float y1, float z1, float x2, float y2, float z2,
                             float x3, float y3, float z3, float x4, float y4, float z4,
                             int color, int light, float nx, float ny, float nz) {
        vertex(v, m, x1, y1, z1, color, light, nx, ny, nz);
        vertex(v, m, x2, y2, z2, color, light, nx, ny, nz);
        vertex(v, m, x3, y3, z3, color, light, nx, ny, nz);
        vertex(v, m, x4, y4, z4, color, light, nx, ny, nz);
    }

    private static void vertex(net.minecraft.client.render.VertexConsumer v, Matrix4f m,
                               float x, float y, float z, int color, int light, float nx, float ny, float nz) {

        v.vertex(m, x, y, z).color((color >> 16) & 0xFF, (color >> 8) & 0xFF, color & 0xFF, (color >>> 24) & 0xFF);
    }

    private static int shaderAccent(int base, float intensity) {
        float time = (System.currentTimeMillis() % 120000L) / 1000.0F;
        float pulse = 0.78F + MathHelper.sin(time * 2.2F) * 0.22F;
        int r = Math.min(255, Math.round(((base >> 16) & 0xFF) * pulse * intensity));
        int g = Math.min(255, Math.round(((base >> 8) & 0xFF) * pulse * intensity));
        int b = Math.min(255, Math.round((base & 0xFF) * pulse * intensity));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0xFFFFFF);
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
}
