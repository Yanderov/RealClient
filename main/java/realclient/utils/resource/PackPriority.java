package realclient.utils.resource;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.resource.ResourcePackProfile;
import net.minecraft.resource.ResourcePackSource;

/**
 * Keeps the realclient resource packs above server packs in the priority order (end of the enabled
 * list wins), so downloaded server packs still apply but the client's custom sword/item models
 * from the realclient pack stay on top. Checked about once a second from the per-tick font hook;
 * reorders and reloads resources only when a server pack actually ended up above ours.
 * Reloads are debounced (sustained violation + cooldown) so rapid bot foreground
 * switches don't reload the packs on every switch, and skipped mid-switch / while
 * the Bots screen is open.
 */
public final class PackPriority {
    private static final String MAIN_PACK = "realclient";
    private static final String FONT_PACK = "realclient:realclient_font";
    private static final long RELOAD_COOLDOWN_MS = 20000L;

    private static int counter;
    private static String lastAttemptedOrder;
    private static int attemptedCount;
    private static long lastReloadAt;
    private static long violationSince;

    private PackPriority() {
    }

    public static void tick() {
        if (++counter % 20 != 0) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getResourcePackManager() == null) return;
        // While a server pack is downloading/applying (loading overlay), reordering would
        // restart the resource reload — the pack then visibly loads twice. Defer one second.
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

        // Our packs must be enabled and on top of every other pack (server-downloaded or
        // manually added): main-pack sword/item models live in the minecraft namespace and
        // lose to any pack placed above them. The main pack can also go missing from the
        // enabled list entirely (dropped on some path), which silently kills custom swords.
        java.util.Set<String> available = new java.util.HashSet<>();
        for (ResourcePackProfile profile : client.getResourcePackManager().getProfiles()) {
            available.add(profile.getId());
        }
        List<String> ours = new ArrayList<>(2);
        if (available.contains(MAIN_PACK)) ours.add(MAIN_PACK);
        if (available.contains(FONT_PACK)) ours.add(FONT_PACK);
        if (ours.isEmpty()) {
            violationSince = 0L;
            return;
        }
        boolean missing = false;
        int maxOurIndex = -1;
        int lastOtherIndex = -1;
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            if (ours.contains(id)) {
                maxOurIndex = i;
            } else if (!id.equals("vanilla")) {
                lastOtherIndex = i;
            }
        }
        for (String our : ours) {
            if (!ids.contains(our)) missing = true;
        }
        if (!missing && (maxOurIndex < 0 || maxOurIndex > lastOtherIndex)) {
            violationSince = 0L;
            return;
        }

        // Font pack below the main pack, both above every server pack.
        ours.sort((a, b) -> a.equals(MAIN_PACK) ? 1 : b.equals(MAIN_PACK) ? -1 : 0);
        List<String> desired = new ArrayList<>(ids.size());
        for (String id : ids) {
            if (!id.equals(MAIN_PACK) && !id.equals(FONT_PACK)) desired.add(id);
        }
        desired.addAll(ours);

        long now = System.currentTimeMillis();
        // Require the violation to be sustained (~1s) and respect the reload cooldown,
        // so FG bot switches don't retrigger a pack reload on every flip.
        if (violationSince == 0L) {
            violationSince = now;
            return;
        }
        if (now - violationSince < 2000L || now - lastReloadAt < RELOAD_COOLDOWN_MS) return;

        // Budget per pack SET (order/world independent): if vanilla keeps reverting the
        // order, stop after 2 reloads until the enabled pack set itself changes.
        // (Keying by order+world let bot foreground switches reset the budget forever,
        // which presented as a constant "Changing resource packs" loop every ~6s.)
        List<String> setKey = new ArrayList<>(ids);
        java.util.Collections.sort(setKey);
        String signature = String.join(",", setKey);
        if (signature.equals(lastAttemptedOrder) && attemptedCount >= 2) return;
        if (!signature.equals(lastAttemptedOrder)) {
            lastAttemptedOrder = signature;
            attemptedCount = 0;
        }
        attemptedCount++;
        lastReloadAt = now;
        violationSince = 0L;

        client.getResourcePackManager().setEnabledProfiles(desired);
        try {
            client.options.write();
        } catch (Throwable ignored) {
        }
        // Reload so the new order actually applies: our sword/item models live in the
        // minecraft namespace, and a server pack on top overrides them (custom swords
        // and their previews vanish).
        client.reloadResources();
    }
}
