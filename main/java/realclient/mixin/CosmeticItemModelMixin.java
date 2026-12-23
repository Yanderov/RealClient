package realclient.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.item.ItemModelManager;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.HeldItemContext;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.cosmetics.CosmeticHeld;
import realclient.cosmetics.CosmeticItem;
import realclient.cosmetics.Cosmetics;

/** Marks the items the local player holds that have a cosmetic skin. */
@Mixin(ItemModelManager.class)
public class CosmeticItemModelMixin {
    @Inject(method = "clearAndUpdate", at = @At("TAIL"))
    private void realclient$markCosmetic(ItemRenderState state, ItemStack stack, ItemDisplayContext context, World world,
                                      HeldItemContext holder, int seed, CallbackInfo ci) {
        CosmeticItem item = null;
        boolean hand = context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        if (hand && holder != null && holder.getEntity() != null && holder.getEntity() == MinecraftClient.getInstance().player) {
            String slot = Cosmetics.slotOf(stack);
            if (slot != null) item = Cosmetics.active(slot);
        }
        ((CosmeticHeld) state).realclient$setCosmetic(item);
    }
}
