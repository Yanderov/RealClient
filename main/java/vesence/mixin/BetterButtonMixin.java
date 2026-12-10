package vesence.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.PressableWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.Vesence;
import vesence.module.impl.misc.BetterMinecraft;

@Environment(EnvType.CLIENT)
@Mixin(PressableWidget.class)
public abstract class BetterButtonMixin {

   @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true, require = 0, expect = 0)
   private void vesence$customButton(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
      MinecraftClient client = MinecraftClient.getInstance();
      if (client != null && client.currentScreen instanceof ChatScreen) {
         return;
      }
      // in inventories and containers the client draws the button at once (not in the late pass), so item text and
      // tooltips stay above it
      if (client != null && client.currentScreen instanceof HandledScreen<?>) {
         if (BetterMinecraft.customButtonsEnabled() && Vesence.isModInitialized()
               && BetterMinecraft.renderButtonNow((ClickableWidget) (Object) this)) {
            ci.cancel();
         }
         return;
      }
      if (!BetterMinecraft.customButtonsEnabled() || !Vesence.isModInitialized()) {
         return;
      }

      if (BetterMinecraft.tryReplaceButton((ClickableWidget) (Object) this, context)) {
         ci.cancel();
      }
   }
}
