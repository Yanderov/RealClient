package realclient.utils.render.utils;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;
import ru.fruzz.xtzprotect.sdk.annotations.Exclude;
import ru.fruzz.xtzprotect.sdk.annotations.Native;

@Environment(EnvType.CLIENT)
@Native
public final class ClipboardUtil {

   public static final int MODE_PRINTABLE = 0;

   public static final int MODE_ALNUM_SPACE = 1;

   public static final int MODE_NUMERIC = 2;

   public static final int MODE_ASCII = 3;

   private ClipboardUtil() {
   }

   public static boolean isCtrl(int modifiers) {
      if ((modifiers & GLFW.GLFW_MOD_CONTROL) != 0 || (modifiers & GLFW.GLFW_MOD_SUPER) != 0) {
         return true;
      }
      try {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (mc == null || mc.getWindow() == null) {
            return false;
         }
         long window = mc.getWindow().getHandle();
         return GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
               || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS
               || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_SUPER) == GLFW.GLFW_PRESS
               || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_SUPER) == GLFW.GLFW_PRESS;
      } catch (Throwable ignored) {
         return false;
      }
   }

   public static String get() {
      try {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (mc != null && mc.keyboard != null) {
            String s = mc.keyboard.getClipboard();
            return s == null ? "" : s;
         }
      } catch (Throwable ignored) {
      }
      return "";
   }

   public static void set(String text) {
      try {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (mc != null && mc.keyboard != null) {
            mc.keyboard.setClipboard(text == null ? "" : text);
         }
      } catch (Throwable ignored) {
      }
   }

   @Exclude
   public static String appendFiltered(String base, String add, int maxLen, int mode) {
      StringBuilder sb = new StringBuilder(base == null ? "" : base);
      if (add == null || add.isEmpty()) {
         return sb.toString();
      }
      for (int i = 0; i < add.length() && sb.length() < maxLen; i++) {
         char c = add.charAt(i);
         if (isAllowed(c, mode)) {
            sb.append(c);
         }
      }
      return sb.toString();
   }

   @Exclude
   private static boolean isAllowed(char c, int mode) {
      if (c < 32 || c == 127) {
         return false;
      }
      switch (mode) {
         case MODE_ALNUM_SPACE:
            return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == ' ';
         case MODE_NUMERIC:
            return (c >= '0' && c <= '9') || c == '.' || c == ',' || c == '-';
         case MODE_ASCII:
            return c < 127;
         case MODE_PRINTABLE:
         default:
            return true;
      }
   }
}
