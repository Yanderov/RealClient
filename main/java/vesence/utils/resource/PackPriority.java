package vesence.utils.resource;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.resource.ResourcePackProfile;
import net.minecraft.resource.ResourcePackSource;

/**
 * Keeps the vesence resource packs above server packs in the priority order (end of the enabled
 * list wins), so downloaded server packs still apply but the client's custom sword/item models
 * from the vesence pack stay on top. Checked about once a second from the per-tick font hook;
 * reorders and reloads resources only when a server pack actually ended up above ours.
 */
public final class PackPriority {
    private static final String MAIN_PACK = "vesence";
    private static final String FONT_PACK = "vesence:realclient_font";

    private static int counter;
    private static String lastAttemptedOrder;

    private PackPriority() {
    }

    public static void tick() {
        if (++counter % 20 != 0) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getResourcePackManager() == null) return;
        // While a server pack is downloading/applying (loading overlay), reordering would
        // restart the resource reload — the pack then visibly loads twice. Defer one second.
        if (client.getOverlay() != null) return;

        List<ResourcePackProfile> enabled = new ArrayList<>(client.getResourcePackManager().getEnabledProfiles());
        if (enabled.isEmpty()) return;

        int lastServerIndex = -1;
        List<String> ids = new ArrayList<>(enabled.size());
        for (int i = 0; i < enabled.size(); i++) {
            ResourcePackProfile profile = enabled.get(i);
            ids.add(profile.getId());
            if (profile.getSource() == ResourcePackSource.SERVER) {
                lastServerIndex = i;
            }
        }
        if (lastServerIndex < 0) return;

        List<String> ours = new ArrayList<>(2);
        int maxOurIndex = -1;
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            if (id.equals(MAIN_PACK) || id.equals(FONT_PACK)) {
                ours.add(id);
                maxOurIndex = i;
            }
        }
        if (ours.isEmpty() || maxOurIndex > lastServerIndex) return;

        // Font pack below the main pack, both above every server pack.
        ours.sort((a, b) -> a.equals(MAIN_PACK) ? 1 : b.equals(MAIN_PACK) ? -1 : 0);
        List<String> desired = new ArrayList<>(ids.size());
        for (String id : ids) {
            if (!id.equals(MAIN_PACK) && !id.equals(FONT_PACK)) desired.add(id);
        }
        desired.addAll(ours);

        String signature = String.join(",", desired);
        if (signature.equals(lastAttemptedOrder)) return; // manager reverted it; don't reload-loop
        lastAttemptedOrder = signature;

        client.getResourcePackManager().setEnabledProfiles(desired);
        try {
            client.options.write();
        } catch (Throwable ignored) {
        }
        // Reload so the new order actually applies: our sword/item models live in the
        // minecraft namespace, and a server pack on top overrides them (custom swords
        // and their previews vanish). The overlay guard above + lastAttemptedOrder
        // keep this to one reload per server-pack application, no loop.
        client.reloadResources();
    }
}
