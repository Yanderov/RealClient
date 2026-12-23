package realclient.utils.render.ttf;

import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/** Prepares CPU-side AWT font metrics while resources are already reloading. */
public final class TtfStartupPreloader implements SimpleSynchronousResourceReloadListener {
    private static boolean registered;

    private TtfStartupPreloader() {
    }

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES)
                .registerReloadListener(new TtfStartupPreloader());
    }

    @Override
    public Identifier getFabricId() {
        return Identifier.of("realclient", "ttf_startup_preloader");
    }

    @Override
    public void reload(ResourceManager resourceManager) {
        // drawGlyphInRect always uses this raster size. Preparing its metrics
        // here avoids constructing the AWT scaler from inside a visible frame.
        TtfFonts.ESSENCE.prewarm(resourceManager, 48.0f);

        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) return;
        int width = client.getWindow().getFramebufferWidth();
        int height = client.getWindow().getFramebufferHeight();
        if (width <= 0 || height <= 0) return;

        // Keep this arithmetic identical to SplashOverlayMixin so the exact
        // float cache key used by getHighQualityHeight is prepared in advance.
        float loaderNaturalScale = Math.min(height / 854.0f, width / 1260.0f);
        float loaderScale = MathHelper.clamp(loaderNaturalScale, 0.68f, 1.8f);
        float percentSize = 18.0f * loaderScale;
        TtfFonts.UI_SEMIBOLD.prewarm(resourceManager, percentSize * 4.0f);
    }
}
