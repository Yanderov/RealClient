package vesence.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.option.GameOptionsScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.DisconnectedScreen;
import net.minecraft.util.Identifier;
import vesence.Vesence;
import vesence.renderengine.providers.GlState;
import vesence.renderengine.MainFramebufferBridge;
import vesence.renderengine.render.Renderer2D;
import vesence.renderengine.render.pipeline.FrameBlurCache;
import vesence.utils.render.ColorUtil;

/** The main-menu background (video, dimmed) drawn behind vanilla menu screens: settings, connecting, disconnected. */
public final class MenuBackdrop {
    private static final String VIDEO_RESOURCE = "assets/vesence/videos/menu";
    private static final Identifier FALLBACK = Identifier.of("vesence", "images/main_menu/background.png");

    private MenuBackdrop() {
    }

    public static boolean applies(MinecraftClient client, Screen screen) {
        if (client == null || client.world != null || !Vesence.isModInitialized()) return false;
        return screen instanceof OptionsScreen
                || screen instanceof GameOptionsScreen
                || screen instanceof ConnectScreen
                || screen instanceof DisconnectedScreen;
    }

    public static void draw(MinecraftClient client) {
        if (client.getWindow() == null) return;
        int width = client.getWindow().getFramebufferWidth();
        int height = client.getWindow().getFramebufferHeight();
        if (width <= 0 || height <= 0) return;

        GlState.Snapshot snapshot = GlState.push();
        try {
            MainFramebufferBridge.bind(client);
            Vesence.ensureRendererInitialized();
            Renderer2D renderer = Vesence.getRenderer();
            if (renderer == null) return;
            renderer.begin(width, height);
            try {
                FrameBlurCache.invalidateSourceSnapshot();
                renderer.rect(0, 0, width, height, ColorUtil.getColor(0, 0, 0, 255));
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
