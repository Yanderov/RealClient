package realclient.utils.debug;

import java.io.File;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.NarratorMode;

/**
 * With the Windows narrator on, every opened screen calls the speech engine on the render thread and the game
 * stalls for 300 ms or more (233 of 243 freezes in the watchdog logs). It is usually switched on by accident
 * with the Ctrl+B hotkey, so it is switched off once, together with the hotkey. A later manual choice stays.
 */
public final class NarratorFreezeFix {
    private NarratorFreezeFix() {
    }

    public static void apply(MinecraftClient client) {
        File marker = new File(realclient.utils.config.RealClientPaths.dataDirectory(), "narrator_fix_done");
        if (client == null || client.options == null || marker.exists()) return;
        client.options.getNarratorHotkey().setValue(false);
        if (client.options.getNarrator().getValue() != NarratorMode.OFF) {
            client.options.getNarrator().setValue(NarratorMode.OFF);
            System.out.println("[RealClient] Narrator was on and froze the game on every screen; switched off");
        }
        client.options.write();
        try {
            if (marker.getParentFile() != null) marker.getParentFile().mkdirs();
            marker.createNewFile();
        } catch (java.io.IOException ignored) {
        }
    }
}
