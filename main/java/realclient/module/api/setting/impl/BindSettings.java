package realclient.module.api.setting.impl;

import java.util.function.Supplier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import realclient.module.api.setting.Setting;

@Environment(EnvType.CLIENT)
public class BindSettings extends Setting<Integer> {
   public int key;
   public String description;
   public boolean active;

   public BindSettings(String name, int key) {
      this.name = name;
      this.key = key;
   }

   @Override
   public Integer get() {
      return this.key;
   }

   public void set(int key) {
      this.key = key;
   }

   public BindSettings hidden(Supplier<Boolean> hidden) {
      this.hidden = hidden;
      return this;
   }

   public boolean isKeyDown(int keyCode) {
      return InputUtil.isKeyPressed(MinecraftClient.getInstance().getWindow(), keyCode);
   }

   public String label() {
      return realclient.utils.render.utils.KeyUtil.getKey(this.key);
   }

   public boolean isPressed() {
      if (this.key == -1) return false;
      if (isTyping()) return false;
      return isDown(this.key) || isDownRaw(this.key);
   }

   /** Raw GLFW state fallback (mouse buttons M3-M5 and keys) when the latch missed the tap. */
   private boolean isDownRaw(int k) {
      if (k == -1) return false;
      if (k <= -100) {
         int button = -k - 100;
         if (button < 0) return false;
         long handle = MinecraftClient.getInstance().getWindow().getHandle();
         if (GLFW.glfwGetMouseButton(handle, button) == GLFW.GLFW_PRESS) return true;
         return button < MOUSE_PRESSED_AT.length
               && System.nanoTime() - MOUSE_PRESSED_AT[button] < CLICK_LATCH_NANOS;
      }
      if (k >= 32 && k < 512 && InputUtil.isKeyPressed(MinecraftClient.getInstance().getWindow(), k)) return true;
      return k >= 0 && k < KEY_PRESSED_AT.length && KEY_PRESSED_AT[k] != 0L
            && System.nanoTime() - KEY_PRESSED_AT[k] < CLICK_LATCH_NANOS;
   }

   /** Set while a chat / text field has the keyboard, plus a short tail after it closes (the Enter that sends it). */
   private static long typingUntil;

   /**
    * Keys typed into the chat must never fire binds: a letter of the message or the Enter that sends it used to
    * trigger e.g. AutoSwap right after the chat closed.
    */
   public static boolean isTyping() {
      MinecraftClient mc = MinecraftClient.getInstance();
      boolean typing = mc != null && (mc.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen
            || mc.currentScreen != null && mc.currentScreen.getFocused() instanceof net.minecraft.client.gui.widget.TextFieldWidget);
      long now = System.currentTimeMillis();
      if (typing) {
         typingUntil = now + 250L;
         return true;
      }
      return now < typingUntil;
   }

   /** Last press time per mouse button, so a click shorter than one tick is not lost by polling. */
   private static final long[] MOUSE_PRESSED_AT = new long[16];
   private static final long CLICK_LATCH_NANOS = 120_000_000L;

   public static void noteMouse(int button, int action) {
      if (action == GLFW.GLFW_PRESS && button >= 0 && button < MOUSE_PRESSED_AT.length) {
         MOUSE_PRESSED_AT[button] = System.nanoTime();
      }
   }

   /** Same latch for keyboard keys: a tap shorter than a tick still counts as a press for polling binds. */
   private static final long[] KEY_PRESSED_AT = new long[512];

   public static void noteKey(int key, int action) {
      if (action == GLFW.GLFW_PRESS && key >= 0 && key < KEY_PRESSED_AT.length) {
         KEY_PRESSED_AT[key] = System.nanoTime();
      }
   }

   private boolean isDown(int k) {
      if (k == -1) return false;
      if (k <= -100) {
         int button = -k - 100;
         long handle = MinecraftClient.getInstance().getWindow().getHandle();
         if (GLFW.glfwGetMouseButton(handle, button) == GLFW.GLFW_PRESS) return true;
         return button >= 0 && button < MOUSE_PRESSED_AT.length
               && System.nanoTime() - MOUSE_PRESSED_AT[button] < CLICK_LATCH_NANOS;
      }
      if (InputUtil.isKeyPressed(MinecraftClient.getInstance().getWindow(), k)) return true;
      return k >= 0 && k < KEY_PRESSED_AT.length && KEY_PRESSED_AT[k] != 0L
            && System.nanoTime() - KEY_PRESSED_AT[k] < CLICK_LATCH_NANOS;
   }
}
