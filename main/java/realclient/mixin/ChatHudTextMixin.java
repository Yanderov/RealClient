package realclient.mixin;

import net.minecraft.client.font.DrawnTextConsumer;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.text.OrderedText;
import org.joml.Matrix3x2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import realclient.utils.render.ChatTextScrollState;

@Mixin(targets = "net.minecraft.client.gui.hud.ChatHud$Hud")
public abstract class ChatHudTextMixin {
   @ModifyArg(method = "text", at = @At(value = "INVOKE",
           target = "Lnet/minecraft/client/font/DrawnTextConsumer;text(Lnet/minecraft/client/font/Alignment;IILnet/minecraft/client/font/DrawnTextConsumer$Transformation;Lnet/minecraft/text/OrderedText;)V"), index = 3)
   private DrawnTextConsumer.Transformation realclient$moveGlyphsOnly(DrawnTextConsumer.Transformation original) {
      float offset = ChatTextScrollState.getOffset();
      if (offset == 0f) return original;
      Matrix3x2f pose = new Matrix3x2f(original.pose());
      pose.translate(0f, offset);
      return original.withPose(pose);
   }
}
