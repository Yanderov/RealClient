package realclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.OrderedText;
import org.joml.Matrix3x2fStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.misc.BetterMinecraft;

import java.util.HashMap;
import java.util.Map;

@Mixin(TextFieldWidget.class)
public abstract class ChatLetterAnimationTextFieldMixin {

   @Shadow
   public abstract String getText();

   @Shadow
   private int firstCharacterIndex;

   @Unique
   private String realclient$previousText = "";

   @Unique
   private final Map<Integer, Long> realclient$characterTimestamps = new HashMap<>();

   @Inject(method = "renderWidget", at = @At("HEAD"))
   private void realclient$rememberTypedCharacters(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
      if (!BetterMinecraft.isChatLetterAnimationEnabled()) {
         return;
      }

      String currentText = getText();
      if (currentText.equals(realclient$previousText)) {
         return;
      }

      long now = System.currentTimeMillis();
      for (int index = 0; index < currentText.length(); index++) {
         if (index >= realclient$previousText.length() || currentText.charAt(index) != realclient$previousText.charAt(index)) {
            realclient$characterTimestamps.put(firstCharacterIndex + index, now);
         }
      }
      realclient$previousText = currentText;
   }

   @WrapOperation(
           method = "renderWidget",
           at = @At(
                   value = "INVOKE",
                   target = "Lnet/minecraft/client/gui/DrawContext;drawText(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/OrderedText;IIIZ)V"
           )
   )
   private void realclient$drawAnimatedLetters(DrawContext context, TextRenderer textRenderer, OrderedText orderedText,
                                            int x, int y, int color, boolean shadow, Operation<Void> original) {
      if (!BetterMinecraft.isChatLetterAnimationEnabled()) {
         original.call(context, textRenderer, orderedText, x, y, color, shadow);
         return;
      }

      long now = System.currentTimeMillis();
      float duration = Math.max(1.0F, BetterMinecraft.getChatLetterAnimationSpeed());
      int fontHeight = textRenderer.fontHeight;
      int[] currentX = {x};

      orderedText.accept((index, style, codePoint) -> {
         String value = new String(Character.toChars(codePoint));
         int width = textRenderer.getWidth(value);
         int globalIndex = firstCharacterIndex + index;
         Long createdAt = realclient$characterTimestamps.get(globalIndex);
         float progress = createdAt == null ? 1.0F : Math.min(1.0F, (now - createdAt) / duration);
         OrderedText singleCharacter = OrderedText.styledBackwardsVisitedString(value, style);

         if (progress < 1.0F) {
            float scale = realclient$easeOutBack(progress);
            float centerX = currentX[0] + width / 2.0F;
            float centerY = y + fontHeight / 2.0F;
            Matrix3x2fStack matrices = context.getMatrices();
            matrices.pushMatrix();
            matrices.translate(centerX, centerY);
            matrices.scale(scale, scale);
            matrices.translate(-centerX, -centerY);
            original.call(context, textRenderer, singleCharacter, currentX[0], y, color, shadow);
            matrices.popMatrix();
         } else {
            original.call(context, textRenderer, singleCharacter, currentX[0], y, color, shadow);
         }

         currentX[0] += width;
         return true;
      });
   }

   @Unique
   private static float realclient$easeOutBack(float progress) {
      float c1 = 1.70158F;
      float c3 = c1 + 1.0F;
      return 1.0F + c3 * (float) Math.pow(progress - 1.0F, 3) + c1 * (float) Math.pow(progress - 1.0F, 2);
   }
}
