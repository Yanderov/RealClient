package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.item.ItemModelManager;
import net.minecraft.client.render.entity.ArmorStandEntityRenderer;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Environment(EnvType.CLIENT)
@Mixin(ArmorStandEntityRenderer.class)
public abstract class ArmorStandLabelStateMixin {
    @Redirect(
            method = "updateRenderState(Lnet/minecraft/entity/decoration/ArmorStandEntity;" +
                    "Lnet/minecraft/client/render/entity/state/ArmorStandEntityRenderState;F)V",
            at = @At(value = "INVOKE", target =
                    "Lnet/minecraft/client/render/entity/BipedEntityRenderer;updateBipedRenderState(" +
                    "Lnet/minecraft/entity/LivingEntity;" +
                    "Lnet/minecraft/client/render/entity/state/BipedEntityRenderState;F" +
                    "Lnet/minecraft/client/item/ItemModelManager;)V"))
    private void realclient$skipEmptyLabelOnlyBipedState(LivingEntity entity,
                                                       BipedEntityRenderState state,
                                                       float tickDelta,
                                                       ItemModelManager itemModelManager) {
        if (entity instanceof ArmorStandEntity stand && isEmptyLabelOnlyMarker(stand)) return;
        BipedEntityRenderer.updateBipedRenderState(entity, state, tickDelta, itemModelManager);
    }

    private static boolean isEmptyLabelOnlyMarker(ArmorStandEntity stand) {
        return stand.isMarker() && stand.isInvisible() && stand.isCustomNameVisible()
                && stand.getEquippedStack(EquipmentSlot.MAINHAND).isEmpty()
                && stand.getEquippedStack(EquipmentSlot.OFFHAND).isEmpty()
                && stand.getEquippedStack(EquipmentSlot.HEAD).isEmpty()
                && stand.getEquippedStack(EquipmentSlot.CHEST).isEmpty()
                && stand.getEquippedStack(EquipmentSlot.LEGS).isEmpty()
                && stand.getEquippedStack(EquipmentSlot.FEET).isEmpty();
    }
}
