package vesence.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.ChatHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.module.impl.misc.BetterMinecraft;
import vesence.utils.render.ChatTextScrollState;

@Environment(EnvType.CLIENT)
@Mixin(ChatHud.class)
public abstract class ChatHudMixin {

   @Shadow
   private int scrolledLines;

   @Shadow
   protected abstract int getLineHeight();

   @Shadow
   protected abstract double getChatScale();

   @Unique
   private double vesence$displayed;

   @Unique
   private int vesence$lastScrolled = Integer.MIN_VALUE;

   @Unique
   private boolean vesence$userScrolled;

   @Unique
   private long vesence$lastTime;

   @Unique
   private boolean vesence$opacityClamped;
   @Unique
   private double vesence$savedChatOpacity;

   @Inject(method = "scroll(I)V", at = @At("RETURN"), require = 0, expect = 0)
   private void vesence$onUserScroll(int amount, CallbackInfo ci) {
      vesence$userScrolled = true;
   }

   @Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/font/TextRenderer;IIIZZ)V", at = @At("HEAD"), require = 0, expect = 0)
   private void vesence$pushSmoothScroll(DrawContext context, TextRenderer textRenderer, int currentTick, int mouseX, int mouseY, boolean focused, boolean flag, CallbackInfo ci) {
      vesence.module.impl.visuals.CustomChat.beginCapture();

      vesence$clampChatOpacity();
      int target = scrolledLines;

      if (!BetterMinecraft.smoothScrollEnabled()) {
         vesence$displayed = target;
         vesence$lastScrolled = target;
         vesence$lastTime = 0L;
         ChatTextScrollState.setOffset(0f);
         return;
      }

      if (vesence$lastScrolled == Integer.MIN_VALUE) {
         vesence$lastScrolled = target;
         vesence$displayed = target;
      }
      int delta = target - vesence$lastScrolled;
      if (delta != 0 && !vesence$userScrolled) vesence$displayed += delta;
      vesence$lastScrolled = target;
      vesence$userScrolled = false;
      long now = System.currentTimeMillis();
      double dt = vesence$lastTime == 0L ? 0.0 : Math.min(0.1, (now - vesence$lastTime) / 1000.0);
      vesence$lastTime = now;
      vesence$displayed += (target - vesence$displayed) * (1.0 - Math.exp(-dt * 10.5));
      if (Math.abs(vesence$displayed - target) < 0.01) vesence$displayed = target;

      ChatTextScrollState.setOffset((float) ((vesence$displayed - target) * getLineHeight() * getChatScale()));
   }

   @Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/font/TextRenderer;IIIZZ)V", at = @At("RETURN"), require = 0, expect = 0)
   private void vesence$popSmoothScroll(DrawContext context, TextRenderer textRenderer, int currentTick, int mouseX, int mouseY, boolean focused, boolean flag, CallbackInfo ci) {
      vesence.module.impl.visuals.CustomChat.endCapture();

      vesence$restoreChatOpacity();
   }

   @Unique
   private void vesence$clampChatOpacity() {
      vesence$opacityClamped = false;
      try {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (mc == null || mc.options == null) return;
         double op = mc.options.getChatOpacity().getValue();
         if (op < 0.1) {
            vesence$savedChatOpacity = op;
            mc.options.getChatOpacity().setValue(1.0);
            vesence$opacityClamped = true;
         }
      } catch (Throwable ignored) {
      }
   }

   @Unique
   private void vesence$restoreChatOpacity() {
      if (!vesence$opacityClamped) return;
      vesence$opacityClamped = false;
      try {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (mc != null && mc.options != null) {
            mc.options.getChatOpacity().setValue(vesence$savedChatOpacity);
         }
      } catch (Throwable ignored) {
      }
   }
}
