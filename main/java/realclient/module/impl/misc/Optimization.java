package realclient.module.impl.misc;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.utils.notifications.Notifications;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Skycore Optimization port: enables Prefer Vulkan in options.txt and closes
 * the game so the new backend applies on restart. 1.21.11 has no
 * PreferredGraphicsBackend option yet, so the key is patched into options.txt
 * directly (the same file a newer client reads). Already-applied state is
 * detected from that key before enabling.
 */
@IModule(name = "Optimization", description = "Включает Prefer Vulkan и закрывает Майнкрафт после подтверждения", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public class Optimization extends Module {

    private static final String KEY = "preferredGraphicsBackend:";
    private static final String VULKAN_VALUE = "vulkan";

    private boolean confirmed;

    public Optimization() {
    }

    @Override
    public boolean supportsBinds() {
        return false;
    }

    @Override
    public void onEnable() {
        super.onEnable();
        try {
            confirmed = applied();
            if (confirmed) {
                message("Prefer Vulkan уже включён", false);
                disableSilently();
                return;
            }
            applyAndClose();
            confirmed = true;
        } catch (Throwable error) {
            message("Не удалось включить Vulkan: " + error.getMessage(), true);
            disableSilently();
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
    }

    /** Skycore: canDisable() returns the confirmed flag. Kept for parity; RealClient toggles unconditionally. */
    protected boolean canDisable() {
        return confirmed;
    }

    private void synchronizePreference() {
        confirmed = applied();
        boolean applied = confirmed;
        runSilently(() -> {
            if (enable != applied) {
                setState(applied);
            }
        });
    }

    private void disableSilently() {
        runSilently(() -> setState(false));
    }

    private void runSilently(Runnable runnable) {
        boolean previous = PROFILE_SWAP_MODE;
        PROFILE_SWAP_MODE = true;
        try {
            runnable.run();
        } catch (Throwable ignored) {
        } finally {
            PROFILE_SWAP_MODE = previous;
        }
    }

    private Path optionsPath() {
        return mc.runDirectory.toPath().resolve("options.txt");
    }

    public boolean applied() {
        try {
            Path options = optionsPath();
            if (!Files.exists(options)) return false;
            for (String line : Files.readAllLines(options, StandardCharsets.UTF_8)) {
                String trimmed = line.trim().toLowerCase(Locale.ROOT);
                if (trimmed.startsWith(KEY)) {
                    return trimmed.substring(KEY.length()).trim().equals(VULKAN_VALUE);
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public void applyAndClose() throws IOException {
        // Flush the current options first, then patch the backend key into the file.
        mc.options.write();
        Path options = optionsPath();
        List<String> lines = Files.exists(options)
                ? new ArrayList<>(Files.readAllLines(options, StandardCharsets.UTF_8))
                : new ArrayList<>();
        boolean found = false;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).trim().toLowerCase(Locale.ROOT).startsWith(KEY)) {
                lines.set(i, KEY + VULKAN_VALUE);
                found = true;
            }
        }
        if (!found) {
            lines.add(KEY + VULKAN_VALUE);
        }
        Files.write(options, lines, StandardCharsets.UTF_8);
        message("Prefer Vulkan включён. Майнкрафт закроется для перезапуска.", false);
        mc.scheduleStop();
    }

    public void message(String text, boolean error) {
        try {
            Notifications.add(text, !error);
        } catch (Throwable ignored) {
        }
    }
}
