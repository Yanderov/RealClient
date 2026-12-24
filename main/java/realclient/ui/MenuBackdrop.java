package realclient.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.AddServerScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.multiplayer.DirectConnectScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.GameOptionsScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.DisconnectedScreen;
import net.minecraft.util.Identifier;
import realclient.RealClient;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.MainFramebufferBridge;
import realclient.renderengine.render.Renderer2D;
import realclient.renderengine.render.pipeline.FrameBlurCache;
import realclient.utils.render.ColorUtil;

/** The main-menu background (video, dimmed) drawn behind vanilla menu screens: settings, connecting, disconnected. */
public final class MenuBackdrop {
    private static final String VIDEO_RESOURCE = "assets/realclient/videos/menu";
    private static final Identifier FALLBACK = Identifier.of("realclient", "images/main_menu/background.png");

    private MenuBackdrop() {
    }

    public static boolean applies(MinecraftClient client, Screen screen) {
        if (client == null || !RealClient.isModInitialized()) return false;
        // Pause (ESC) menu: glass backdrop only, and only in glass mode (vanilla blur otherwise).
        if (screen instanceof GameMenuScreen) {
            return realclient.module.impl.visuals.Beautify.menuGlass();
        }
        // Settings from the main menu always get the backdrop; in-world (from pause) only in glass mode,
        // otherwise vanilla blur over the world stays.
        if (screen instanceof OptionsScreen || screen instanceof GameOptionsScreen) {
            return client.world == null || realclient.module.impl.visuals.Beautify.menuGlass();
        }
        if (client.world != null) return false;
        return screen instanceof ConnectScreen
                || screen instanceof DisconnectedScreen
                || screen instanceof MultiplayerScreen
                || screen instanceof AddServerScreen
                || screen instanceof DirectConnectScreen;
    }

    public static void draw(MinecraftClient client) {
        if (client.getWindow() == null) return;
        int width = client.getWindow().getFramebufferWidth();
        int height = client.getWindow().getFramebufferHeight();
        if (width <= 0 || height <= 0) return;

        GlState.Snapshot snapshot = GlState.push();
        try {
            MainFramebufferBridge.bind(client);
            RealClient.ensureRendererInitialized();
            Renderer2D renderer = RealClient.getRenderer();
            if (renderer == null) return;
            renderer.begin(width, height);
            try {
                FrameBlurCache.invalidateSourceSnapshot();
                renderer.rect(0, 0, width, height, ColorUtil.getColor(0, 0, 0, 255));
                boolean pause = client.currentScreen instanceof GameMenuScreen || client.world != null;
                if (!pause) {
                    Identifier frame = null;
                    VideoBackground video = VideoBackground.of(VIDEO_RESOURCE);
                    try {
                        if (video != null && video.getWidth() > 0 && video.getHeight() > 0) frame = video.currentFrameId();
                    } catch (Throwable ignored) {
                        frame = null;
                    }
                    if (frame != null) renderer.drawImage(frame, 0, 0, width, height, -1, false, 0f);
                    else renderer.drawImage(FALLBACK, 0, 0, width, height);
                    renderer.gradient(0, 0, width, height, 0,
                            ColorUtil.getColor(0, 0, 0, 60), ColorUtil.getColor(0, 0, 0, 60),
                            ColorUtil.getColor(0, 0, 0, 170), ColorUtil.getColor(0, 0, 0, 170));
                }
                if (realclient.module.impl.visuals.Beautify.menuGlass()) {
                    renderer.glass(0, 0, width, height, 0, ColorUtil.glassTint(), 1.0F,
                            realclient.module.impl.misc.ClickGui.silaBlurs.get().floatValue(), 2f, 1.0f, 0.2f, 35f, true);
                    renderer.rect(0, 0, width, height, 0,
                            ColorUtil.multDark(ColorUtil.theme(60), 0.30f));
                }
            } finally {
                renderer.end();
            }
        } catch (Exception error) {
            System.err.println("[RealClient] Menu backdrop error: " + error.getMessage());
        } finally {
            GlState.pop(snapshot);
        }
    }
}
