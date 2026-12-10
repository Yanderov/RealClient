package vesence.utils.font;

import net.minecraft.client.MinecraftClient;

/**
 * The RealClient Font pack (Onest TTF) is rasterized at exactly the GUI scale: one glyph texel per screen
 * pixel. Minecraft samples its glyph atlas with NEAREST, so with the fixed oversample (6) on a GUI scale of
 * 3-4 every pixel skipped texels and the strokes looked torn. When the GUI scale changes the font is baked
 * again for the new scale.
 */
public final class GameFontScale {
    public static final String PACK_ID = "vesence:realclient_font";
    private static volatile int baked;

    private GameFontScale() {
    }

    /**
     * Oversample for our TTF provider: twice the GUI scale, averaged down by linear sampling of the atlas
     * (GlyphAtlasSmoothMixin). Remembers the scale it was baked for.
     */
    public static float oversample() {
        int scale = current();
        baked = scale;
        return scale * 2;
    }

    public static boolean packEnabled() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client != null && client.getResourcePackManager() != null
                && client.getResourcePackManager().getEnabledIds().contains(PACK_ID);
    }

    /**
     * Switches the RealClient font pack on or off. Off means the client uses the standard
     * Minecraft font everywhere the pack would have replaced it.
     */
    public static void applyPackEnabled(boolean enabled) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getResourcePackManager() == null) return;
        // Never reload mid-load (server pack downloading / resource reload in progress):
        // that restarts the reload and looks like the pack being fetched twice.
        if (client.getOverlay() != null) return;
        if (packEnabled() == enabled) return;
        boolean changed = enabled
                ? client.getResourcePackManager().enable(PACK_ID)
                : client.getResourcePackManager().disable(PACK_ID);
        if (changed) {
            baked = 0;
            // Persist the pack list now, so the enable+reload happens once ever instead
            // of on every launch (options are only saved on clean exit otherwise).
            try {
                client.options.write();
            } catch (Throwable ignored) {
            }
            client.reloadResources();
        }
    }

    private static int current() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) return 2;
        return Math.max(1, Math.min(8, client.getWindow().getScaleFactor()));
    }

    /** Called after the window scale changed: re-bake the font when it was baked for another scale. */
    public static void onResolutionChanged(MinecraftClient client) {
        int was = baked;
        if (was == 0 || client == null || client.getWindow() == null || client.getOverlay() != null) return;
        int now = current();
        if (now == was) return;
        if (client.getResourcePackManager() == null
                || !client.getResourcePackManager().getEnabledIds().contains(PACK_ID)) return;
        baked = now;
        client.reloadResources();
    }
}
