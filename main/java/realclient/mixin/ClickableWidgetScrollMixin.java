package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.ScrollableWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.misc.BetterMinecraft;

@Environment(EnvType.CLIENT)
@Mixin(ClickableWidget.class)
public abstract class ClickableWidgetScrollMixin {

   @Inject(method = "render", at = @At("HEAD"), require = 0, expect = 0)
   private void realclient$tickSmoothScroll(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
      if ((Object) this instanceof ScrollableWidget scrollable && BetterMinecraft.smoothScrollEnabled()) {
         BetterMinecraft.tickSmoothScroll(scrollable);
      }
   }
}
