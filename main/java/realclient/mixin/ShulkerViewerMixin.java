package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.visuals.ShulkerViewer;

@Environment(EnvType.CLIENT)
@Mixin(HandledScreen.class)
public abstract class ShulkerViewerMixin {
    @Shadow
    protected Slot focusedSlot;

    @Inject(method = "drawMouseoverTooltip", at = @At("HEAD"), cancellable = true)
    private void realclient$renderShulkerContents(DrawContext context, int mouseX, int mouseY, CallbackInfo ci) {
        if (focusedSlot == null) {
            return;
        }
        ItemStack stack = focusedSlot.getStack();
        if (ShulkerViewer.renderInventoryPreview(context, stack, mouseX, mouseY)) {
            ci.cancel();
        }
    }
}
