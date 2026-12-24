package realclient.utils.resource;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.resource.ResourcePackProfile;

/**
 * Keeps the enabled realclient packs above other packs in the priority order
 * (end of the enabled list wins), so custom sword/item models from the
 * realclient pack win over server packs. Checked about once a second from the
 * per-tick font hook.
 *
 * <p>Reordering only: this class never calls reloadResources. While connected,
 * a manual reload makes the server re-send its pack, which reloads again with
 * the server pack back on top — that pairing flashed "Changing resource
 * packs" constantly. The stored order applies on the next natural reload
 * (startup, server join, pack screen). The font pack's enabled state is owned
 * solely by GameFontScale; the main pack is force-enabled at most once per
 * session and only reordered afterwards.
 */
public final class PackPriority {
    private static final String MAIN_PACK = "realclient";
    private static final String FONT_PACK = "realclient:realclient_font";
    private static final long REORDER_COOLDOWN_MS = 10000L;

    private static int counter;
    private static boolean mainForceTried;
    private static long lastReorderAt;
    private static long violationSince;

    private PackPriority() {
    }

    public static void tick() {
        if (++counter % 20 != 0) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getResourcePackManager() == null) return;
        // While a server pack is downloading/applying (loading overlay), reordering would
        // fight the apply; defer one second.
        if (client.getOverlay() != null) return;
        realclient.bots.BotManager bots = realclient.bots.BotManager.peek();
        if (bots != null && bots.isSwitching()) return;
        if (client.currentScreen instanceof realclient.bots.ui.BotsScreen) return;
        // While the pack screen is open the user is ordering packs by hand; enforce after it closes.
        if (client.currentScreen instanceof net.minecraft.client.gui.screen.pack.PackScreen) return;

        List<ResourcePackProfile> enabled = new ArrayList<>(client.getResourcePackManager().getEnabledProfiles());
        if (enabled.isEmpty()) return;

        List<String> ids = new ArrayList<>(enabled.size());
        for (ResourcePackProfile profile : enabled) {
            ids.add(profile.getId());
        }

        boolean mainAvailable = false;
        boolean fontAvailable = false;
        for (ResourcePackProfile profile : client.getResourcePackManager().getProfiles()) {
            if (MAIN_PACK.equals(profile.getId())) mainAvailable = true;
            if (FONT_PACK.equals(profile.getId())) fontAvailable = true;
        }

        // Ensure the main pack is enabled once per session (silent, no reload);
        // afterwards respect the enabled list and only reorder what is enabled.
        if (!mainForceTried) {
            mainForceTried = true;
            if (mainAvailable && !ids.contains(MAIN_PACK)) {
                if (client.getResourcePackManager().enable(MAIN_PACK)) {
                    try {
                        client.options.write();
                    } catch (Throwable ignored) {
                    }
                }
                return;
            }
        }

        int mainIndex = ids.indexOf(MAIN_PACK);
        int fontIndex = ids.indexOf(FONT_PACK);
        int lastOtherIndex = -1;
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            if (!id.equals(MAIN_PACK) && !id.equals(FONT_PACK) && !id.equals("vanilla")) {
                lastOtherIndex = i;
            }
        }
        boolean violation = mainIndex >= 0 && mainIndex < lastOtherIndex
                || fontIndex >= 0 && mainIndex >= 0 && fontIndex > mainIndex;
        if (!violation) {
            violationSince = 0L;
            return;
        }

        long now = System.currentTimeMillis();
        // Require the violation to be sustained (~2s) and respect the reorder
        // cooldown, so bot foreground switches don't churn options.txt.
        if (violationSince == 0L) {
            violationSince = now;
            return;
        }
        if (now - violationSince < 2000L || now - lastReorderAt < REORDER_COOLDOWN_MS) return;
        violationSince = 0L;
        lastReorderAt = now;

        // Desired order: everything else first, then font (if enabled), then main (if enabled).
        List<String> desired = new ArrayList<>(ids.size());
        for (String id : ids) {
            if (!id.equals(MAIN_PACK) && !id.equals(FONT_PACK)) desired.add(id);
        }
        if (ids.contains(FONT_PACK)) desired.add(FONT_PACK);
        if (ids.contains(MAIN_PACK)) desired.add(MAIN_PACK);
        if (desired.equals(ids)) return;

        client.getResourcePackManager().setEnabledProfiles(desired);
        try {
            client.options.write();
        } catch (Throwable ignored) {
        }
        // Intentionally no reloadResources(): applies on the next natural reload.
    }
}
