package realclient.wui.api.utils.scissor;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.Window;
import realclient.renderengine.render.Renderer2D;
import realclient.wui.api.utils.render.WRender;

/** Same API as the wonderful scissor helper, backed by the Renderer2D clip stack. */
public class ScissorUtils {
    private static final List<Integer> stateStack = new ArrayList<>();
    private static int clipsAtLevel = 0;

    public static void push() {
        stateStack.add(clipsAtLevel);
        clipsAtLevel = 0;
    }

    public static void pop() {
        popClips();
        if (!stateStack.isEmpty()) {
            clipsAtLevel = stateStack.remove(stateStack.size() - 1);
        }
    }

    public static void unset() {
        popClips();
    }

    private static void popClips() {
        Renderer2D r = WRender.r();
        while (clipsAtLevel > 0) {
            if (r != null) r.popClipRect();
            clipsAtLevel--;
        }
    }

    public static void resetAll() {
        Renderer2D r = WRender.r();
        int total = clipsAtLevel;
        for (Integer level : stateStack) total += level;
        if (r != null) {
            for (int i = 0; i < total; i++) r.popClipRect();
        }
        stateStack.clear();
        clipsAtLevel = 0;
    }

    private static Window getWindow() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client == null ? null : client.getWindow();
    }

    public static void setFromComponentCoordinates(int x, int y, int width, int height) {
        setFromComponentCoordinates((double) x, (double) y, (double) width, (double) height);
    }

    public static void setFromComponentCoordinates(double x, double y, double width, double height) {
        float s = WRender.scale();
        set((int) (x * s), (int) (y * s), (int) (width * s), (int) (height * s));
    }

    public static void setFromComponentCoordinates(double x, double y, double width, double height, float scale) {
        Window window = getWindow();
        if (window == null) {
            return;
        }
        float halfRest = (1 - scale) / 2f;
        double testX = x + (width * halfRest);
        double testY = y + (height * halfRest);
        double testW = width * scale;
        double testH = height * scale;
        testX = testX * scale + ((window.getScaledWidth() - testW) * halfRest);
        setFromComponentCoordinates(testX, testY, testW, testH);
    }

    /** Framebuffer pixels, top-left origin. */
    public static void set(int x, int y, int width, int height) {
        Renderer2D r = WRender.identity();
        if (r == null) return;
        r.pushClipRect(x, y, Math.max(0, width), Math.max(0, height));
        clipsAtLevel++;
    }
}
