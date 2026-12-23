package realclient.utils.commands.suggestions;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import realclient.RealClient;
import realclient.renderengine.MainFramebufferBridge;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.render.Renderer2D;

import java.util.List;

@Environment(EnvType.CLIENT)
public final class CommandSuggestionPostGuiRenderer {
   private static Pending pending;
   private static boolean errorLogged;

   private CommandSuggestionPostGuiRenderer() {
   }

   public static void queue(
      Screen owner,
      CommandSuggestionState state,
      TextFieldWidget chatField,
      int screenWidth,
      List<CommandSuggestions.SuggestionEntry> entries,
      int mouseX,
      int mouseY
   ) {
      pending = new Pending(owner, state, chatField, screenWidth, entries, mouseX, mouseY);
   }

   public static void cancel(Screen owner) {
      if (pending != null && pending.owner() == owner) {
         pending = null;
      }
   }

   public static void renderQueued() {
      Pending request = pending;
      pending = null;
      if (request == null || !RealClient.isModInitialized()) {
         return;
      }

      MinecraftClient client = MinecraftClient.getInstance();
      if (client == null || client.getWindow() == null || client.currentScreen != request.owner()) {
         return;
      }

      int framebufferWidth = client.getWindow().getFramebufferWidth();
      int framebufferHeight = client.getWindow().getFramebufferHeight();
      if (framebufferWidth <= 0 || framebufferHeight <= 0) {
         return;
      }

      CommandSuggestionOverlay.Layout layout = null;
      GlState.Snapshot snapshot = GlState.push();
      try {
         MainFramebufferBridge.bind(client);
         RealClient.ensureRendererInitialized();
         Renderer2D renderer = RealClient.getRenderer();
         if (renderer != null) {
            renderer.begin(framebufferWidth, framebufferHeight);
            try {
               float scaleX = framebufferWidth / (float)Math.max(1, client.getWindow().getScaledWidth());
               float scaleY = framebufferHeight / (float)Math.max(1, client.getWindow().getScaledHeight());
               renderer.pushScale(scaleX, scaleY, 0.0f, 0.0f);
               layout = CommandSuggestionOverlay.render(
                  renderer,
                  request.chatField(),
                  request.screenWidth(),
                  request.entries(),
                  request.state().getSelectionIndex(),
                  request.state().getScrollOffset(),
                  CommandSuggestionState.MAX_VISIBLE,
                  request.mouseX(),
                  request.mouseY(),
                  request.state().getRevealProgress(),
                  request.state().getAnimatedSelection(),
                  request.state().getContentAgeMillis()
               );
               renderer.popScale();
            } finally {
               renderer.end();
            }
         }
         errorLogged = false;
      } catch (Throwable throwable) {
         if (!errorLogged) {
            errorLogged = true;
            System.err.println("[RealClient] Post-GUI command suggestions render failed: " + throwable.getMessage());
            throwable.printStackTrace();
         }
      } finally {
         GlState.pop(snapshot);
      }
      request.state().setLayout(layout);
   }

   private record Pending(
      Screen owner,
      CommandSuggestionState state,
      TextFieldWidget chatField,
      int screenWidth,
      List<CommandSuggestions.SuggestionEntry> entries,
      int mouseX,
      int mouseY
   ) {
   }
}
