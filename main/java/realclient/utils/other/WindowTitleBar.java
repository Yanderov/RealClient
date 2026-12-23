package realclient.utils.other;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;
import net.minecraft.client.util.Window;
import org.lwjgl.glfw.GLFWNativeWin32;

/** Paints the Windows title bar (the strip with the name and minimize / close buttons) black. */
public final class WindowTitleBar {
    private static final int DWMWA_USE_IMMERSIVE_DARK_MODE = 20;
    private static final int DWMWA_BORDER_COLOR = 34;
    private static final int DWMWA_CAPTION_COLOR = 35;
    private static final int DWMWA_TEXT_COLOR = 36;

    private interface Dwmapi extends StdCallLibrary {
        Dwmapi INSTANCE = Native.load("dwmapi", Dwmapi.class);

        int DwmSetWindowAttribute(Pointer hwnd, int attribute, IntByReference value, int size);
    }

    private WindowTitleBar() {
    }

    public static void applyBlack(Window window) {
        if (window == null || !System.getProperty("os.name", "").toLowerCase().contains("win")) return;
        try {
            long handle = GLFWNativeWin32.glfwGetWin32Window(window.getHandle());
            if (handle == 0L) return;
            Pointer hwnd = new Pointer(handle);
            // Windows 10 and 11: dark title bar and dark buttons
            set(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE, 1);
            // Windows 11: exact colors, COLORREF is 0x00BBGGRR
            set(hwnd, DWMWA_CAPTION_COLOR, 0x000000);
            set(hwnd, DWMWA_BORDER_COLOR, 0x000000);
            set(hwnd, DWMWA_TEXT_COLOR, 0xFFFFFF);
        } catch (Throwable error) {
            System.err.println("[RealClient] Black title bar failed: " + error.getMessage());
        }
    }

    private static void set(Pointer hwnd, int attribute, int value) {
        Dwmapi.INSTANCE.DwmSetWindowAttribute(hwnd, attribute, new IntByReference(value), 4);
    }
}
