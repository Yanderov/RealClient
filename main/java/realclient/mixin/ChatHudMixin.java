package realclient.mixin;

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
import realclient.module.impl.misc.BetterMinecraft;
import realclient.utils.render.ChatTextScrollState;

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
   private double realclient$displayed;

   @Unique
   private int realclient$lastScrolled = Integer.MIN_VALUE;

   @Unique
   private boolean realclient$userScrolled;

   @Unique
   private long realclient$lastTime;

   @Unique
   private boolean realclient$opacityClamped;
   @Unique
   private double realclient$savedChatOpacity;

   @Inject(method = "scroll(I)V", at = @At("RETURN"), require = 0, expect = 0)
   private void realclient$onUserScroll(int amount, CallbackInfo ci) {
      realclient$userScrolled = true;
   }

   @Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/font/TextRenderer;IIIZZ)V", at = @At("HEAD"), require = 0, expect = 0)
   private void realclient$pushSmoothScroll(DrawContext context, TextRenderer textRenderer, int currentTick, int mouseX, int mouseY, boolean focused, boolean flag, CallbackInfo ci) {
      realclient.module.impl.visuals.CustomChat.beginCapture();

      realclient$clampChatOpacity();
      int target = scrolledLines;

      if (!BetterMinecraft.smoothScrollEnabled()) {
         realclient$displayed = target;
         realclient$lastScrolled = target;
         realclient$lastTime = 0L;
         ChatTextScrollState.setOffset(0f);
         return;
      }

      if (realclient$lastScrolled == Integer.MIN_VALUE) {
         realclient$lastScrolled = target;
         realclient$displayed = target;
      }
      int delta = target - realclient$lastScrolled;
      if (delta != 0 && !realclient$userScrolled) realclient$displayed += delta;
      realclient$lastScrolled = target;
      realclient$userScrolled = false;
      long now = System.currentTimeMillis();
      double dt = realclient$lastTime == 0L ? 0.0 : Math.min(0.1, (now - realclient$lastTime) / 1000.0);
      realclient$lastTime = now;
      realclient$displayed += (target - realclient$displayed) * (1.0 - Math.exp(-dt * 10.5));
      if (Math.abs(realclient$displayed - target) < 0.01) realclient$displayed = target;

      ChatTextScrollState.setOffset((float) ((realclient$displayed - target) * getLineHeight() * getChatScale()));
   }

   @Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/font/TextRenderer;IIIZZ)V", at = @At("RETURN"), require = 0, expect = 0)
   private void realclient$popSmoothScroll(DrawContext context, TextRenderer textRenderer, int currentTick, int mouseX, int mouseY, boolean focused, boolean flag, CallbackInfo ci) {
      realclient.module.impl.visuals.CustomChat.endCapture();

      realclient$restoreChatOpacity();
   }

   @Unique
   private void realclient$clampChatOpacity() {
      realclient$opacityClamped = false;
      try {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (mc == null || mc.options == null) return;
         double op = mc.options.getChatOpacity().getValue();
         if (op < 0.1) {
            realclient$savedChatOpacity = op;
            mc.options.getChatOpacity().setValue(1.0);
            realclient$opacityClamped = true;
         }
      } catch (Throwable ignored) {
      }
   }

   @Unique
   private void realclient$restoreChatOpacity() {
      if (!realclient$opacityClamped) return;
      realclient$opacityClamped = false;
      try {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (mc != null && mc.options != null) {
            mc.options.getChatOpacity().setValue(realclient$savedChatOpacity);
         }
      } catch (Throwable ignored) {
      }
   }
}
