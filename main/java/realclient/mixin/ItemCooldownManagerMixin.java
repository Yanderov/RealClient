package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import realclient.utils.inventory.ItemCooldownTracker;

@Environment(EnvType.CLIENT)
@Mixin(ItemCooldownManager.class)
public abstract class ItemCooldownManagerMixin {
    @ModifyVariable(method = "set", at = @At("HEAD"), argsOnly = true)
    private int realclient$reduceItemHelperFoodCooldown(int ticks, ItemStack stack) {
        try {
            return ItemCooldownTracker.adjustFoodCooldown(stack, ticks);
        } catch (Throwable ignored) {
            // A class briefly unavailable mid-recompile must not crash on a cooldown packet.
            return ticks;
        }
    }
}
