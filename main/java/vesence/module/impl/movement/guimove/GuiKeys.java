package vesence.module.impl.movement.guimove;

import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.AbstractCommandBlockScreen;
import net.minecraft.client.gui.screen.ingame.AbstractSignEditScreen;
import net.minecraft.client.gui.screen.ingame.AnvilScreen;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.StructureBlockScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.screen.PlayerScreenHandler;
import vesence.bots.ui.BotsScreen;
import vesence.ui.clickgui.GuiClient;
import vesence.ui.clickgui.compact.CompactGuiScreen;

/** Keyboard helpers for GuiMove (the bits of zenith's KeyboardUtil that it needs). */
public final class GuiKeys {
   private static final MinecraftClient mc = MinecraftClient.getInstance();

   private GuiKeys() {
   }

   private static List<KeyBinding> moveKeys() {
      return List.of(mc.options.forwardKey, mc.options.backKey, mc.options.leftKey, mc.options.rightKey, mc.options.jumpKey);
   }

   /** Physical state of a key binding (what the player is really holding, ignoring the open screen). */
   public static boolean isHeld(KeyBinding key) {
      if (!mc.isWindowFocused()) return false;
      InputUtil.Key bound = InputUtil.fromTranslationKey(key.getBoundKeyTranslationKey());
      if (bound.getCategory() == InputUtil.Type.KEYSYM) {
         return InputUtil.isKeyPressed(mc.getWindow(), bound.getCode());
      }
      if (bound.getCategory() == InputUtil.Type.MOUSE) {
         return org.lwjgl.glfw.GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), bound.getCode()) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
      }
      return false;
   }

   /** Releases the movement keys. */
   public static void releaseMovement() {
      moveKeys().forEach(key -> key.setPressed(false));
   }

   /** Presses the movement keys again according to what is physically held. */
   public static void restoreMovement() {
      moveKeys().forEach(key -> key.setPressed(isHeld(key)));
   }

   /** True when the open screen is one where walking is allowed (player inventory, creative inventory, client menu). */
   public static boolean walkAllowed() {
      Screen screen = mc.currentScreen;
      if (screen == null || mc.player == null) return false;
      if (screen instanceof BotsScreen || screen instanceof vesence.ui.PanelScreen) return false;
      if (screen.getFocused() instanceof TextFieldWidget field && field.isFocused() && field.visible && field.active) return false;
      if (screen instanceof ChatScreen || screen instanceof AbstractSignEditScreen || screen instanceof AnvilScreen
            || screen instanceof AbstractCommandBlockScreen || screen instanceof StructureBlockScreen) {
         return false;
      }
      if (screen instanceof GuiClient) return !CompactGuiScreen.searchActive;
      return mc.player.currentScreenHandler instanceof PlayerScreenHandler || screen instanceof CreativeInventoryScreen;
   }

   /** Broader check used for holding inventory packets: any screen except text-entry ones. */
   public static boolean screenOpenForHolding() {
      Screen screen = mc.currentScreen;
      return screen != null && !(screen instanceof BotsScreen) && !(screen instanceof vesence.ui.PanelScreen) && !(screen instanceof ChatScreen) && !(screen instanceof AbstractSignEditScreen)
            && !(screen instanceof AnvilScreen) && !(screen instanceof AbstractCommandBlockScreen)
            && !(screen instanceof StructureBlockScreen)
            && !(screen.getFocused() instanceof TextFieldWidget field && field.isFocused());
   }
}
