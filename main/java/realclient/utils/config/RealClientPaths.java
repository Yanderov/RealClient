package realclient.utils.config;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.RealClient;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

@Environment(EnvType.CLIENT)
public final class RealClientPaths {
    private static final boolean WINDOWS =
            System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");

    private RealClientPaths() {
    }

    public static File rootDirectory() {
        String override = System.getProperty("realclient.root", "").trim();
        if (!override.isEmpty()) {
            return new File(override);
        }
        String legacy = System.getProperty("realclient.root", "").trim();
        if (!legacy.isEmpty()) {
            return new File(legacy);
        }
        if (WINDOWS) {
            return RealClient.get != null ? RealClient.get.root : new File("C:\\", "RealClient");
        }
        return new File(System.getProperty("user.home", "."), ".realclient");
    }

    public static File cheatConfigsDirectory() {
        return new File(rootDirectory(), "configs");
    }

    public static File dataDirectory() {
        return new File(rootDirectory(), "data");
    }

    public static File guiStateFile() {
        return new File(new File(dataDirectory(), "gui"), "gui.cfg");
    }

    public static File accountsFile() {
        return new File(new File(dataDirectory(), "accounts"), "accounts.json");
    }

    public static File menuSettingsFile() {
        return new File(new File(dataDirectory(), "menu"), "menu_settings.json");
    }

    public static File proxyConfigFile() {
        return new File(new File(dataDirectory(), "network"), "proxyconfig.json");
    }

    public static File macrosFile() {
        return new File(new File(dataDirectory(), "macros"), "macros.json");
    }

    public static synchronized void migrateLegacyLayout() {
        File root = rootDirectory();
        // One-time rename of the data folder: realclient -> realclient (contents move over).
        try {
            File parent = root.getParentFile();
            if (parent != null) {
                for (String legacyName : new String[]{"realclient", "RealClient", ".realclient"}) {
                    File legacy = new File(parent, legacyName);
                    if (legacy.isDirectory() && !legacy.getCanonicalFile().equals(root.getCanonicalFile())) {
                        migrateDirectory(legacy, root);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        File configs = cheatConfigsDirectory();
        File legacyCheatConfigs = new File(configs, "cfg");
        File data = dataDirectory();

        configs.mkdirs();
        data.mkdirs();

        migrateFile(new File(configs, "gui.cfg"), guiStateFile());
        migrateFile(new File(configs, "macros.json"), macrosFile());
        migrateFile(new File(legacyCheatConfigs, "accounts.json"), accountsFile());
        migrateFile(new File(legacyCheatConfigs, "menu_settings.json"), menuSettingsFile());
        migrateFile(new File(legacyCheatConfigs, "proxyconfig.json"), proxyConfigFile());

        File[] legacyEntries = legacyCheatConfigs.listFiles();
        if (legacyEntries != null) {
            for (File entry : legacyEntries) {
                if (entry.isFile() && entry.getName().toLowerCase(Locale.ROOT).endsWith(".json")) {
                    migrateFile(entry, new File(configs, entry.getName()));
                } else {
                    migratePath(entry, new File(
                            new File(data, "config-artifacts"), entry.getName()));
                }
            }
        }

        deleteIfEmpty(legacyCheatConfigs);
        deleteIfEmpty(new File(configs, "cfg"));
    }

    private static void migrateDirectory(File source, File destination) {
        if (!source.isDirectory()) return;
        destination.mkdirs();
        File[] children = source.listFiles();
        if (children != null) {
            for (File child : children) {
                File target = new File(destination, child.getName());
                if (child.isDirectory()) {
                    migrateDirectory(child, target);
                } else {
                    migrateFile(child, target);
                }
            }
        }
        deleteIfEmpty(source);
    }

    private static void migratePath(File source, File destination) {
        if (!source.exists()) return;
        if (source.isDirectory()) {
            migrateDirectory(source, destination);
        } else {
            migrateFile(source, destination);
        }
    }

    private static void migrateFile(File source, File destination) {
        if (!source.isFile()) return;
        try {
            File parent = destination.getParentFile();
            if (parent != null) parent.mkdirs();
            Path target = destination.toPath();
            if (Files.exists(target)) {
                target = conflictBackupPath(source.getName());
                Files.createDirectories(target.getParent());
            }
            try {
                Files.move(source.toPath(), target, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicMoveFailure) {
                Files.copy(source.toPath(), target, StandardCopyOption.COPY_ATTRIBUTES);
                Files.delete(source.toPath());
            }
        } catch (IOException error) {
            System.err.println("[RealClient] Could not migrate "
                    + source + ": " + error.getMessage());
        }
    }

    private static Path conflictBackupPath(String fileName) {
        File conflicts = new File(dataDirectory(), "migration-conflicts");
        String safeName = System.currentTimeMillis() + "-" + fileName;
        Path candidate = new File(conflicts, safeName).toPath();
        int suffix = 1;
        while (Files.exists(candidate)) {
            candidate = new File(conflicts, safeName + "-" + suffix++).toPath();
        }
        return candidate;
    }

    private static void deleteIfEmpty(File directory) {
        if (!directory.isDirectory()) return;
        String[] contents = directory.list();
        if (contents == null || contents.length != 0) return;
        try {
            Files.deleteIfExists(directory.toPath());
        } catch (IOException ignored) {
        }
    }
}
