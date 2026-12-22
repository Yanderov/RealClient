package vesence.mixin;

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
import vesence.Vesence;
import vesence.event.EventManager;
import vesence.event.impl.EventChangeWorld;
import vesence.event.lifecycle.ClientTickEvent;
import vesence.ui.MainScreen;
import vesence.ui.MainScreenHelper;
import vesence.module.impl.visuals.Hud;
import vesence.renderengine.MainFramebufferBridge;
import vesence.renderengine.providers.GlState;
import vesence.renderengine.render.Renderer2D;
import vesence.utils.render.text.FontRegistry;
import vesence.utils.other.WindowIconUtil;

import java.io.IOException;
import java.io.InputStream;

@Environment(EnvType.CLIENT)
@Mixin({ MinecraftClient.class })
public abstract class MinecraftClientMixin {

   @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
   private void vesence$clickUse(CallbackInfo ci) {
      if (EventManager.call(new vesence.event.player.ClickUseEvent()).isCancelled()) {
         ci.cancel();
      }
   }

   @Inject(method = "getWindowTitle", at = @At("HEAD"), cancellable = true)
   private void vesence$windowTitle(CallbackInfoReturnable<String> cir) {
      cir.setReturnValue("RealClient");
   }

   @Redirect(
         method = "<init>",
         at = @At(
               value = "INVOKE",
               target = "Lnet/minecraft/client/util/Window;setIcon(Lnet/minecraft/resource/ResourcePack;Lnet/minecraft/client/util/Icons;)V"
         )
   )
   private void vesence$windowIcon(Window window, ResourcePack resourcePack, Icons icons) throws IOException {
      vesence.utils.other.WindowTitleBar.applyBlack(window);
      if (GLFW.glfwGetPlatform() == GLFW.GLFW_PLATFORM_COCOA) {
         MacWindowUtil.setApplicationIconImage(icons.getMacIcon(resourcePack));
         return;
      }

      try (InputStream icon = Vesence.class.getResourceAsStream("/vecence_3.png")) {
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
   private void vesence$renderBeforeFrameBlit(boolean tick, CallbackInfo ci) {
      Vesence.onRender();
   }

   @Inject(
         method = "render",
         at = @At(
               value = "INVOKE",
               target = "Lnet/minecraft/client/gl/Framebuffer;blitToScreen()V",
               shift = At.Shift.AFTER
         )
   )
   private void vesence$renderMusicAfterFrameBlit(boolean tick, CallbackInfo ci) {
      if (!Vesence.isModInitialized()) return;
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

         Vesence.ensureRendererInitialized();
         Renderer2D renderer = Vesence.getRenderer();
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
      vesence.utils.debug.FreezeWatchdog.beat("tick");
      MinecraftClient client = (MinecraftClient) (Object) this;
      vesence.renderengine.FrameEntityRenderStateCache.releaseIfWorldChanged(client.world);
      if (Vesence.isModInitialized()) {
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
      vesence.module.impl.visuals.SillyCatModel.clearWorldCache();
      try {
         MainScreen.stopMenuMusic();
      } catch (Throwable ignored) {
      }
      EventManager.call(new EventChangeWorld());
   }

   @Inject(method = { "setScreen" }, at = { @At("HEAD") }, cancellable = true, require = 0, expect = 0)
    private void vesence$redirectTitleScreen(Screen screen, CallbackInfo ci) {

       // Leaving a world ends in ProgressScreen -> setScreen(null); vanilla then installs
       // a TitleScreen inside setScreen itself, bypassing the TitleScreen branch below.
       // Intercept that null here (only while out of world) so the custom menu always wins.
       if (screen == null) {
          MinecraftClient mc0 = (MinecraftClient) (Object) this;
          if (mc0.world == null && mc0.player == null && Vesence.isModInitialized()) {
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
               && !(screen instanceof vesence.ui.MultiplayerScreen)
               && !(screen instanceof TitleScreen)
               && !(screen instanceof MultiplayerScreen)) {
          MainScreen.stopMenuMusic();
       }
       if ((screen instanceof TitleScreen || screen instanceof MultiplayerScreen)
              && Vesence.get != null && Vesence.get.manager != null) {
         vesence.module.impl.misc.ChatHelper chatHelper = Vesence.get.manager.get(vesence.module.impl.misc.ChatHelper.class);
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

      if (screen instanceof MultiplayerScreen && !(screen instanceof vesence.ui.MultiplayerScreen)) {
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
            ru = new vesence.ui.SettingsWindow().getSelectedLangMode() == 0;
         } catch (Throwable ignored) {
         }
         mc.setScreen(new vesence.ui.MultiplayerScreen(new MainScreen()).setRussian(ru));
      }
   }

   @Inject(method = { "onResolutionChanged" }, at = { @At("TAIL") })
    private void vesence$onResolutionChanged(CallbackInfo ci) {
       if (Vesence.isModInitialized()) {
          try {

             vesence.renderengine.MainFramebufferBridge.reset();
             vesence.renderengine.render.pipeline.FrameBlurCache.close();
          } catch (Exception ignored) {
          }
       }
       vesence.utils.font.GameFontScale.onResolutionChanged((MinecraftClient) (Object) this);
   }

   @Inject(method = { "reloadResources()Ljava/util/concurrent/CompletableFuture;" }, at = { @At("HEAD") }, cancellable = true)
   private void vesence$onReloadResources(CallbackInfoReturnable<java.util.concurrent.CompletableFuture<Void>> cir) {
      // A reload started while the game is stopping loads TrueType glyphs on worker threads while FreeType is
      // being shut down -> native crash on exit (hs_err in FT_Load_Glyph). Nothing needs reloading at that point.
      if (!((MinecraftClient) (Object) this).isRunning()) {
         cir.setReturnValue(java.util.concurrent.CompletableFuture.completedFuture(null));
         return;
      }
      if (Vesence.isModInitialized()) {

         MainScreen.stopMenuMusic();
         try {
            vesence.renderengine.render.Renderer2D.clearImageTextureCache();
            vesence.renderengine.VanillaLabelGlyphCache.clear();
         } catch (Exception ignored) {
         }
      }
   }

}
