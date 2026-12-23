package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.Icons;
import net.minecraft.client.util.MacWindowUtil;
import net.minecraft.client.util.Window;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.resource.ResourcePack;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.RealClient;
import realclient.event.EventManager;
import realclient.event.impl.EventChangeWorld;
import realclient.event.lifecycle.ClientTickEvent;
import realclient.ui.MainScreen;
import realclient.ui.MainScreenHelper;
import realclient.module.impl.visuals.Hud;
import realclient.renderengine.MainFramebufferBridge;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.text.FontRegistry;
import realclient.utils.other.WindowIconUtil;

import java.io.IOException;
import java.io.InputStream;

@Environment(EnvType.CLIENT)
@Mixin({ MinecraftClient.class })
public abstract class MinecraftClientMixin {

   @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
   private void realclient$clickUse(CallbackInfo ci) {
      if (EventManager.call(new realclient.event.player.ClickUseEvent()).isCancelled()) {
         ci.cancel();
      }
   }

   @Inject(method = "getWindowTitle", at = @At("HEAD"), cancellable = true)
   private void realclient$windowTitle(CallbackInfoReturnable<String> cir) {
      cir.setReturnValue("RealClient");
   }

   @Redirect(
         method = "<init>",
         at = @At(
               value = "INVOKE",
               target = "Lnet/minecraft/client/util/Window;setIcon(Lnet/minecraft/resource/ResourcePack;Lnet/minecraft/client/util/Icons;)V"
         )
   )
   private void realclient$windowIcon(Window window, ResourcePack resourcePack, Icons icons) throws IOException {
      realclient.utils.other.WindowTitleBar.applyBlack(window);
      if (GLFW.glfwGetPlatform() == GLFW.GLFW_PLATFORM_COCOA) {
         MacWindowUtil.setApplicationIconImage(icons.getMacIcon(resourcePack));
         return;
      }

      try (InputStream icon = RealClient.class.getResourceAsStream("/vecence_3.png")) {
         WindowIconUtil.setWindowIcon(window, icon);
      } catch (Exception error) {
         System.err.println("[RealClient] Custom window icon error: " + error.getMessage());
         window.setIcon(resourcePack, icons);
      }
   }

   @Inject(
         method = "render",
         at = @At(
               value = "INVOKE",
               target = "Lnet/minecraft/client/gl/Framebuffer;blitToScreen()V",
               shift = At.Shift.BEFORE
         ),
         require = 1
   )
   private void realclient$renderBeforeFrameBlit(boolean tick, CallbackInfo ci) {
      RealClient.onRender();
   }

   @Inject(
         method = "render",
         at = @At(
               value = "INVOKE",
               target = "Lnet/minecraft/client/gl/Framebuffer;blitToScreen()V",
               shift = At.Shift.AFTER
         )
   )
   private void realclient$renderMusicAfterFrameBlit(boolean tick, CallbackInfo ci) {
      if (!RealClient.isModInitialized()) return;
      if (!Hud.isMusicOverlayEnabled()) return;
      MinecraftClient client = (MinecraftClient) (Object) this;
      if (client.getWindow() == null) return;
      // Only inside a world: not on the main menu, loading or other full-screen UIs.
      if (client.world == null || client.player == null) return;

      int width = client.getWindow().getFramebufferWidth();
      int height = client.getWindow().getFramebufferHeight();
      if (width <= 0 || height <= 0) return;

      GlState.Snapshot snapshot = GlState.push();
      try {
         GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
         GL11.glDrawBuffer(GL11.GL_BACK);
         GL11.glViewport(0, 0, width, height);

         RealClient.ensureRendererInitialized();
         Renderer2D renderer = RealClient.getRenderer();
         if (renderer == null) return;

         renderer.begin(width, height);
         try {
            Hud.renderMusicOverlay(renderer, FontRegistry.SF_MEDIUM, width, height, null);
         } finally {
            renderer.end();
         }
      } catch (Exception error) {
         System.err.println("[RealClient] Window Music overlay render error: " + error.getMessage());
      } finally {
         GlState.pop(snapshot);
      }
   }

   @Inject(method = { "tick" }, at = { @At("TAIL") })
   private void publishClientTick(CallbackInfo ci) {
      realclient.utils.debug.FreezeWatchdog.beat("tick");
      MinecraftClient client = (MinecraftClient) (Object) this;
      realclient.renderengine.FrameEntityRenderStateCache.releaseIfWorldChanged(client.world);
      if (RealClient.isModInitialized()) {
         if (!client.isPaused()) {
            ClientPlayerEntity player = client.player;
            ClientWorld world = client.world;
            if (player != null && world != null) {
               EventManager.call(new ClientTickEvent(client));
            }
         }
      }
   }

   @Inject(method = { "joinWorld" }, at = { @At("TAIL") })
   public void loadWorld(CallbackInfo ci) {
      realclient.module.impl.visuals.SillyCatModel.clearWorldCache();
      try {
         MainScreen.stopMenuMusic();
      } catch (Throwable ignored) {
      }
      EventManager.call(new EventChangeWorld());
   }

   @Inject(method = { "setScreen" }, at = { @At("HEAD") }, cancellable = true, require = 0, expect = 0)
    private void realclient$redirectTitleScreen(Screen screen, CallbackInfo ci) {

       // Leaving a world ends in ProgressScreen -> setScreen(null); vanilla then installs
       // a TitleScreen inside setScreen itself, bypassing the TitleScreen branch below.
       // Intercept that null here (only while out of world) so the custom menu always wins.
       if (screen == null) {
          MinecraftClient mc0 = (MinecraftClient) (Object) this;
          if (mc0.world == null && mc0.player == null && RealClient.isModInitialized()) {
             if (MainScreenHelper.allowVanillaTitleOnce) {
                MainScreenHelper.allowVanillaTitleOnce = false;
                MainScreenHelper.allowVanillaMultiplayerOnce = false;
                return;
             }
             if (MainScreenHelper.bypassOnce) {
                MainScreenHelper.bypassOnce = false;
                return;
             }
             ci.cancel();
             mc0.setScreen(new MainScreen());
          }
          return;
       }

       if (!(screen instanceof MainScreen)
               && !(screen instanceof realclient.ui.MultiplayerScreen)
               && !(screen instanceof TitleScreen)
               && !(screen instanceof MultiplayerScreen)) {
          MainScreen.stopMenuMusic();
       }
       if ((screen instanceof TitleScreen || screen instanceof MultiplayerScreen)
              && RealClient.get != null && RealClient.get.manager != null) {
         realclient.module.impl.misc.ChatHelper chatHelper = RealClient.get.manager.get(realclient.module.impl.misc.ChatHelper.class);
         if (chatHelper == null || !chatHelper.enable || !chatHelper.chatHistory.get()) {
            MinecraftClient mc = (MinecraftClient) (Object) this;
            if (mc.inGameHud != null) mc.inGameHud.getChatHud().clear(true);
         }
      }
      if (screen instanceof TitleScreen) {
         if (MainScreenHelper.bypassOnce) {
            MainScreenHelper.bypassOnce = false;
            return;
         }
         if (MainScreenHelper.allowVanillaTitleOnce) {
            MainScreenHelper.allowVanillaTitleOnce = false;
            MainScreenHelper.allowVanillaMultiplayerOnce = false;
            return;
         }
         MinecraftClient mc = (MinecraftClient) (Object) this;
         ci.cancel();
         mc.setScreen(new MainScreen());
         return;
      }

      if (screen instanceof MultiplayerScreen && !(screen instanceof realclient.ui.MultiplayerScreen)) {
         if (MainScreenHelper.bypassOnce) {
            MainScreenHelper.bypassOnce = false;
            return;
         }
         if (MainScreenHelper.allowVanillaMultiplayerOnce) {
            MainScreenHelper.allowVanillaMultiplayerOnce = false;
            return;
         }
         MinecraftClient mc = (MinecraftClient) (Object) this;
         ci.cancel();
         boolean ru = false;
         try {
            ru = new realclient.ui.SettingsWindow().getSelectedLangMode() == 0;
         } catch (Throwable ignored) {
         }
         mc.setScreen(new realclient.ui.MultiplayerScreen(new MainScreen()).setRussian(ru));
      }
   }

   @Inject(method = { "onResolutionChanged" }, at = { @At("TAIL") })
    private void realclient$onResolutionChanged(CallbackInfo ci) {
       if (RealClient.isModInitialized()) {
          try {

             realclient.renderengine.MainFramebufferBridge.reset();
             realclient.renderengine.render.pipeline.FrameBlurCache.close();
          } catch (Exception ignored) {
          }
       }
       realclient.utils.font.GameFontScale.onResolutionChanged((MinecraftClient) (Object) this);
   }

   @Inject(method = { "reloadResources()Ljava/util/concurrent/CompletableFuture;" }, at = { @At("HEAD") }, cancellable = true)
   private void realclient$onReloadResources(CallbackInfoReturnable<java.util.concurrent.CompletableFuture<Void>> cir) {
      // A reload started while the game is stopping loads TrueType glyphs on worker threads while FreeType is
      // being shut down -> native crash on exit (hs_err in FT_Load_Glyph). Nothing needs reloading at that point.
      if (!((MinecraftClient) (Object) this).isRunning()) {
         cir.setReturnValue(java.util.concurrent.CompletableFuture.completedFuture(null));
         return;
      }
      if (RealClient.isModInitialized()) {

         MainScreen.stopMenuMusic();
         try {
            realclient.renderengine.render.Renderer2D.clearImageTextureCache();
            realclient.renderengine.VanillaLabelGlyphCache.clear();
         } catch (Exception ignored) {
         }
      }
   }

}
