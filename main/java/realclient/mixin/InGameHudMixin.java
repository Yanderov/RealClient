package realclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.gui.screen.SplashOverlay;
import net.minecraft.client.gui.hud.bar.Bar;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.RealClient;
import realclient.event.EventManager;
import realclient.event.render.EventScreen;
import realclient.event.render.EventScreenPre;
import realclient.module.impl.misc.BetterMinecraft;
import realclient.module.impl.visuals.NoRender;
import realclient.renderengine.MainFramebufferBridge;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.text.FontRegistry;

@Environment(EnvType.CLIENT)
@Mixin(InGameHud.class)
public abstract class InGameHudMixin {

   @org.spongepowered.asm.mixin.Unique
   private static final float REALCLIENT_VANILLA_VALUES_Y_OFFSET = -10f;

   @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
   private void onRenderCrosshair(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
      if (realclient.module.impl.delta.DeltaCrosshair.renderIfActive(context, tickCounter.getTickProgress(false))) {
         ci.cancel();
         return;
      }
      if (RealClient.isModInitialized() && RealClient.get.manager.get(realclient.module.impl.visuals.Crosshair.class).enable) {
         ci.cancel();
      }
   }

   @Inject(method = "renderScoreboardSidebar", at = @At("HEAD"), cancellable = true)
   private void onRenderScoreboard(CallbackInfo ci) {
      if (RealClient.get.manager.get(NoRender.class).enable && NoRender.elements.get("Таблица")) {
         ci.cancel();
         return;
      }

      if (realclient.module.impl.visuals.elements.simple.SimpleScoreboardElement.shouldSuppressVanilla()) {
         ci.cancel();
      }
   }

   @Inject(method = "renderTitleAndSubtitle", at = @At("HEAD"), cancellable = true)
   private void onRenderTitle(CallbackInfo ci) {
      if (RealClient.get.manager.get(NoRender.class).enable && NoRender.elements.get("Тайтлы")) {
         ci.cancel();
      }
   }

   @Inject(method = "renderMainHud", at = @At("HEAD"), cancellable = true)
   private void realclient$renderCustomHotBar(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
      MinecraftClient client = MinecraftClient.getInstance();
      if (!BetterMinecraft.shouldReplaceMainHud(client)) {
         return;
      }
      if (BetterMinecraft.renderCustomHotBar(context, tickCounter)) {
         ci.cancel();
      }
   }

   @Inject(method = "renderHotbar", at = @At("HEAD"), cancellable = true)
   private void realclient$renderCustomHotBarOnly(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
      MinecraftClient client = MinecraftClient.getInstance();
      if (!BetterMinecraft.shouldReplaceHotbarOnly(client)) {
         return;
      }
      if (BetterMinecraft.renderCustomHotBar(context, tickCounter, false)) {
         ci.cancel();
      }
   }

   @Inject(method = "renderHotbar", at = @At("RETURN"))
   private void realclient$renderItemHelperHotbarHighlights(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
   }

   @Inject(method = "renderStatusBars", at = @At("HEAD"))
   private void realclient$pushVanillaValuesOffset(DrawContext context, CallbackInfo ci) {
      if (BetterMinecraft.shouldReplaceHotbarOnly(MinecraftClient.getInstance())) {
         context.getMatrices().pushMatrix();
         context.getMatrices().translate(0f, REALCLIENT_VANILLA_VALUES_Y_OFFSET);
      }
   }

   @Inject(method = "renderStatusBars", at = @At("RETURN"))
   private void realclient$popVanillaValuesOffset(DrawContext context, CallbackInfo ci) {
      if (BetterMinecraft.shouldReplaceHotbarOnly(MinecraftClient.getInstance())) {
         context.getMatrices().popMatrix();
         BetterMinecraft.renderVanillaSaturationRow(context);
      }
   }

   @WrapOperation(
           method = "renderMainHud",
           at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/hud/bar/Bar;renderBar(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/render/RenderTickCounter;)V")
   )
   private void realclient$offsetVanillaBar(Bar instance, DrawContext context, RenderTickCounter tickCounter, Operation<Void> original) {
      if (!BetterMinecraft.shouldReplaceHotbarOnly(MinecraftClient.getInstance())) {
         original.call(instance, context, tickCounter);
         return;
      }
      context.getMatrices().pushMatrix();
      context.getMatrices().translate(0f, REALCLIENT_VANILLA_VALUES_Y_OFFSET);
      try {
         original.call(instance, context, tickCounter);
      } finally {
         context.getMatrices().popMatrix();
      }
   }

   @WrapOperation(
           method = "renderMainHud",
           at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/hud/bar/Bar;renderAddons(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/render/RenderTickCounter;)V")
   )
   private void realclient$offsetVanillaBarAddons(Bar instance, DrawContext context, RenderTickCounter tickCounter, Operation<Void> original) {
      if (!BetterMinecraft.shouldReplaceHotbarOnly(MinecraftClient.getInstance())) {
         original.call(instance, context, tickCounter);
         return;
      }
      context.getMatrices().pushMatrix();
      context.getMatrices().translate(0f, REALCLIENT_VANILLA_VALUES_Y_OFFSET);
      try {
         original.call(instance, context, tickCounter);
      } finally {
         context.getMatrices().popMatrix();
      }
   }

   @WrapOperation(
           method = "renderMainHud",
           at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/hud/bar/Bar;drawExperienceLevel(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/font/TextRenderer;I)V")
   )
   private void realclient$offsetVanillaExperienceLevel(DrawContext context, TextRenderer textRenderer, int level, Operation<Void> original) {
      if (!BetterMinecraft.shouldReplaceHotbarOnly(MinecraftClient.getInstance())) {
         original.call(context, textRenderer, level);
         return;
      }
      context.getMatrices().pushMatrix();
      context.getMatrices().translate(0f, REALCLIENT_VANILLA_VALUES_Y_OFFSET);
      try {
         original.call(context, textRenderer, level);
      } finally {
         context.getMatrices().popMatrix();
      }
   }

   @Inject(method = "renderMainHud", at = @At("RETURN"))
   private void realclient$renderHeldItemNameOverlay(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
      MinecraftClient client = MinecraftClient.getInstance();
      if (BetterMinecraft.shouldRenderCustomHeldItemName(client) && !BetterMinecraft.shouldReplaceMainHud(client)) {
         BetterMinecraft.renderHeldItemNameOverlay(context);
      }
   }

   @Inject(method = "renderHeldItemTooltip", at = @At("HEAD"), cancellable = true)
   private void realclient$cancelVanillaHeldItemTooltip(DrawContext context, CallbackInfo ci) {
      if (BetterMinecraft.shouldRenderCustomHeldItemName(MinecraftClient.getInstance())) {
         ci.cancel();
      }
   }

   @Inject(method = "renderVignetteOverlay", at = @At("HEAD"), cancellable = true)
   private void realclient$onRenderVignette(CallbackInfo ci) {
      NoRender nr = RealClient.get.manager.get(NoRender.class);
      if (nr != null && nr.enable && NoRender.elements.get("Виньетка")) {
         ci.cancel();
      }
   }

   @Inject(method = "renderStatusEffectOverlay", at = @At("HEAD"), cancellable = true)
   private void realclient$onRenderStatusEffectOverlay(CallbackInfo ci) {
      NoRender nr = RealClient.get.manager.get(NoRender.class);
      if (nr != null && nr.enable && NoRender.elements.get("Иконки эффектов")) {
         ci.cancel();
      }
   }

   @Inject(method = "renderNauseaOverlay", at = @At("HEAD"), cancellable = true)
   private void realclient$onRenderNausea(CallbackInfo ci) {
      NoRender nr = RealClient.get.manager.get(NoRender.class);
      if (nr != null && nr.enable
              && (NoRender.elements.get("Тошнота")
              || NoRender.shouldHideBadEffectVisuals())) {
         ci.cancel();
      }
   }

   @Inject(method = "renderPortalOverlay", at = @At("HEAD"), cancellable = true)
   private void realclient$onRenderPortal(CallbackInfo ci) {
      NoRender nr = RealClient.get.manager.get(NoRender.class);
      if (nr != null && nr.enable && NoRender.elements.get("Портал на экране")) {
         ci.cancel();
      }
   }

   @Inject(method = "render", at = @At("HEAD"), cancellable = true)
   private void onPreRenderHud(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
      realclient.renderengine.render.Renderer2D.nextBlurEpoch();
      MinecraftClient client = MinecraftClient.getInstance();
      // the bot menu is drawn directly, the HUD would end up on top of it
      if (client != null && client.currentScreen instanceof realclient.bots.ui.BotsScreen
              || client != null && client.currentScreen instanceof realclient.ui.PanelScreen) {
         ci.cancel();
         return;
      }
      if (client != null && client.getOverlay() instanceof SplashOverlay) {
         ci.cancel();
         return;
      }
      if (RealClient.isModInitialized()) {
         if (client != null && client.player != null && client.world != null && client.getWindow() != null) {
            int width = client.getWindow().getFramebufferWidth();
            int height = client.getWindow().getFramebufferHeight();
            if (width > 0 && height > 0) {
               GlState.Snapshot snapshot = GlState.push();
               MainFramebufferBridge.bind(client);

               long section = realclient.utils.debug.FreezeWatchdog.sectionEnter("hud.pre");
               try {
                   RealClient.ensureRendererInitialized();
                   Renderer2D renderer = RealClient.getRenderer();
                  if (renderer != null) {
                     renderer.begin(width, height);
                     try {
                        EventManager.call(new EventScreenPre(client, renderer, FontRegistry.SF_MEDIUM, width, height, context));
                     } finally {
                        renderer.end();
                     }
                  }
               } catch (Exception e) {
                  System.err.println("[RealClient] Pre-HUD render error: " + e.getMessage());
               } finally {
                  realclient.utils.debug.FreezeWatchdog.sectionExit("hud.pre", section);
                  GlState.pop(snapshot);
               }
            }
         }
      }
   }

   @Inject(method = "render", at = @At("RETURN"))
   private void onRenderHud(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
      MinecraftClient overlayClient = MinecraftClient.getInstance();
      if (overlayClient != null && overlayClient.getOverlay() instanceof SplashOverlay) {
         return;
      }
      if (RealClient.isModInitialized()) {
         MinecraftClient client = overlayClient;
         if (client != null && client.player != null && client.world != null && client.getWindow() != null) {
            int width = client.getWindow().getFramebufferWidth();
            int height = client.getWindow().getFramebufferHeight();
            if (width > 0 && height > 0) {
               GlState.Snapshot snapshot = GlState.push();
               MainFramebufferBridge.bind(client);

               long section = realclient.utils.debug.FreezeWatchdog.sectionEnter("hud.post");
               try {
                  RealClient.ensureRendererInitialized();
                  Renderer2D renderer = RealClient.getRenderer();
                  if (renderer != null) {
                     renderer.begin(width, height);
                     try {
                        try {
                           EventManager.call(new EventScreen(client, renderer, FontRegistry.SF_MEDIUM, width, height, context));
                        } finally {
                        }
                     } finally {
                        renderer.end();
                     }
                  }
               } catch (Exception e) {
                  System.err.println("[RealClient] HUD render error: " + e.getMessage());
               } finally {
                  realclient.utils.debug.FreezeWatchdog.sectionExit("hud.post", section);
                  GlState.pop(snapshot);
               }
            }
         }
      }
   }

}
