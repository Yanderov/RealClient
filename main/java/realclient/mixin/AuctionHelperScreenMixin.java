package realclient.mixin;

import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.module.impl.misc.AuctionHelper;

/** AuctionHelper: подсветка слотов и дополнение подсказок на экране аукциона (Silent ContainerActionsMixin). */
@Environment(EnvType.CLIENT)
@Mixin(HandledScreen.class)
public abstract class AuctionHelperScreenMixin {

    @Shadow
    protected Slot focusedSlot;

    @Inject(method = "drawSlot", at = @At("TAIL"))
    private void realclient$auctionRank(DrawContext context, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        if (slot != null && slot.hasStack()) {
            int color = AuctionHelper.slotOverlayColor((HandledScreen<?>) (Object) this, slot);
            if (color != 0) {
                context.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, color);
            }
        }
    }

    @Inject(method = "getTooltipFromItem", at = @At("RETURN"), cancellable = true)
    private void realclient$auctionTooltip(ItemStack stack, CallbackInfoReturnable<List<Text>> cir) {
        cir.setReturnValue(AuctionHelper.augmentTooltip((HandledScreen<?>) (Object) this, this.focusedSlot, stack, cir.getReturnValue()));
    }
}
