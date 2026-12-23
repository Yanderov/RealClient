package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.Dilation;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.equipment.EquipmentModel;
import net.minecraft.client.render.entity.equipment.EquipmentRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EquipmentModelData;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;

import java.util.Map;

@Environment(EnvType.CLIENT)
final class SillyCatArmorRenderer {
    private static final Dilation OUTER_ARMOR_DILATION = new Dilation(1F);
    private static final Dilation INNER_ARMOR_DILATION = new Dilation(0.5F);

    private final EquipmentRenderer equipmentRenderer;
    private final EquipmentModelData<CatArmorModel> models;

    SillyCatArmorRenderer(EntityRendererFactory.Context context) {
        this.equipmentRenderer = context.getEquipmentRenderer();
        this.models = new EquipmentModelData<>(
                createModel(EquipmentSlot.HEAD),
                createModel(EquipmentSlot.CHEST),
                createModel(EquipmentSlot.LEGS),
                createModel(EquipmentSlot.FEET));
    }

    void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, PlayerEntityRenderState state) {
        renderSlot(matrices, queue, light, state, state.equippedChestStack, EquipmentSlot.CHEST);
        renderSlot(matrices, queue, light, state, state.equippedLegsStack, EquipmentSlot.LEGS);
        renderSlot(matrices, queue, light, state, state.equippedFeetStack, EquipmentSlot.FEET);
        renderSlot(matrices, queue, light, state, state.equippedHeadStack, EquipmentSlot.HEAD);
    }

    private void renderSlot(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                            PlayerEntityRenderState state, ItemStack stack, EquipmentSlot slot) {
        if (stack == null || stack.isEmpty() || CustomModels.hidesArmor(slot)) return;
        EquippableComponent equippable = stack.get(DataComponentTypes.EQUIPPABLE);
        if (equippable == null || equippable.slot() != slot || equippable.assetId().isEmpty()) return;
        EquipmentModel.LayerType layer = slot == EquipmentSlot.LEGS
                ? EquipmentModel.LayerType.HUMANOID_LEGGINGS
                : EquipmentModel.LayerType.HUMANOID;
        equipmentRenderer.render(layer, equippable.assetId().orElseThrow(), models.getModelData(slot), state,
                stack, matrices, queue, light, state.outlineColor);
    }

    private static CatArmorModel createModel(EquipmentSlot slot) {
        ModelData data = new ModelData();
        ModelPartData root = data.getRoot();

        ModelPartData head = root.addChild("head", ModelPartBuilder.create(), ModelTransform.NONE);
        head.addChild("hat", ModelPartBuilder.create(), ModelTransform.NONE);
        ModelPartData body = root.addChild("body", ModelPartBuilder.create(), ModelTransform.NONE);
        root.addChild("right_arm", ModelPartBuilder.create(), ModelTransform.NONE);
        root.addChild("left_arm", ModelPartBuilder.create(), ModelTransform.NONE);
        root.addChild("right_leg", ModelPartBuilder.create(), ModelTransform.NONE);
        root.addChild("left_leg", ModelPartBuilder.create(), ModelTransform.NONE);

        SillyCatModel.addArmorHierarchy(body, name -> createPivotGeometry(slot, name));
        ModelPart model = TexturedModelData.of(data, 64, 32).createModel();
        return new CatArmorModel(model);
    }

    private static ModelPartBuilder createPivotGeometry(EquipmentSlot slot, String name) {
        ModelPartBuilder part = ModelPartBuilder.create();
        if (slot == EquipmentSlot.HEAD && "HelmetPivot".equals(name)) {
            return part.uv(0, 0).cuboid(-4F, -8F, -4F, 8F, 8F, 8F, OUTER_ARMOR_DILATION);
        }
        if (slot == EquipmentSlot.CHEST) {
            if ("ChestplatePivot".equals(name)) {
                return part.uv(16, 16).cuboid(-4F, 0F, -2F, 8F, 12F, 4F, OUTER_ARMOR_DILATION);
            }
            if ("RightShoulderPivot".equals(name)) {
                return part.uv(40, 16).cuboid(-2F, 0F, -2F, 4F, 12F, 4F, OUTER_ARMOR_DILATION);
            }
            if ("LeftShoulderPivot".equals(name)) {
                return part.uv(40, 16).mirrored()
                        .cuboid(-2F, 0F, -2F, 4F, 12F, 4F, OUTER_ARMOR_DILATION);
            }
        }
        if (slot == EquipmentSlot.LEGS) {

            if (name.startsWith("LeggingsPivot")) {
                return part.uv(16, 16).cuboid(-4F, -12F, -2F, 8F, 12F, 4F, INNER_ARMOR_DILATION);
            }
            if (isRightLeggingPivot(name)) {
                return part.uv(0, 16).cuboid(-2F, 0F, -2F, 4F, 12F, 4F, INNER_ARMOR_DILATION);
            }
            if (isLeftLeggingPivot(name)) {
                return part.uv(0, 16).mirrored()
                        .cuboid(-2F, 0F, -2F, 4F, 12F, 4F, INNER_ARMOR_DILATION);
            }
        }
        if (slot == EquipmentSlot.FEET) {
            if (name.startsWith("RightBootPivot")) {
                return part.uv(0, 16).cuboid(-2F, -12F, -2F, 4F, 12F, 4F, OUTER_ARMOR_DILATION);
            }
            if (name.startsWith("LeftBootPivot")) {
                return part.uv(0, 16).mirrored()
                        .cuboid(-2F, -12F, -2F, 4F, 12F, 4F, OUTER_ARMOR_DILATION);
            }
        }
        return part;
    }

    private static boolean isRightLeggingPivot(String name) {
        return name.startsWith("RightLeggingPivot");
    }

    private static boolean isLeftLeggingPivot(String name) {
        return name.startsWith("LeftLeggingPivot");
    }

    private static final class CatArmorModel extends BipedEntityModel<PlayerEntityRenderState> {
        private final Map<String, ModelPart> avatarParts;

        CatArmorModel(ModelPart root) {
            super(root);
            this.avatarParts = SillyCatModel.bindArmorHierarchy(body);
        }

        @Override
        public void setAngles(PlayerEntityRenderState state) {

            SillyCatModel.poseArmorHierarchy(state, avatarParts);
        }
    }
}
