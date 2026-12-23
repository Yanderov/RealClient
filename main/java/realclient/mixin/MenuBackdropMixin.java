package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.ui.MenuBackdrop;

/** Settings, connecting and disconnected screens get the same background as the main menu. */
@Environment(EnvType.CLIENT)
@Mixin(Screen.class)
public abstract class MenuBackdropMixin {
   @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
   private void realclient$menuBackdrop(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
      MinecraftClient client = MinecraftClient.getInstance();
      if (MenuBackdrop.applies(client, (Screen) (Object) this)) {
         MenuBackdrop.draw(client);
         ci.cancel();
      }
   }
}
