package vesence.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import vesence.module.impl.misc.ItemHelper;

@Environment(EnvType.CLIENT)
@Mixin(ItemCooldownManager.class)
public abstract class ItemCooldownManagerMixin {
    @ModifyVariable(method = "set", at = @At("HEAD"), argsOnly = true)
    private int vesence$reduceItemHelperFoodCooldown(int ticks, ItemStack stack) {
        try {
            return ItemHelper.adjustFoodCooldown(stack, ticks);
        } catch (Throwable ignored) {
            // A class briefly unavailable mid-recompile must not crash on a cooldown packet.
            return ticks;
        }
    }
}
