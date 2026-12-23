package realclient.utils.proxy;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import realclient.utils.config.RealClientPaths;

public final class ProxyConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final File FILE = RealClientPaths.proxyConfigFile();
    private static final Map<String, ProxyProfile> ACCOUNTS = new HashMap<>();
    private static boolean enabled;
    private static boolean loaded;
    private static volatile ProxyProfile lastApplied;
    private static volatile String lastFailure;

    private ProxyConfig() {
    }

    public static synchronized void load() {
        if (loaded) return;
        loaded = true;
        ACCOUNTS.clear();
        enabled = false;
        try {
            File parent = FILE.getParentFile();
            if (parent != null) parent.mkdirs();
            if (!FILE.exists()) return;
            try (FileReader reader = new FileReader(FILE)) {
                JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                if (root.has("proxy-enabled")) enabled = root.get("proxy-enabled").getAsBoolean();
                if (root.has("accounts") && root.get("accounts").isJsonObject()) {
                    Map<String, ProxyProfile> saved = GSON.fromJson(root.get("accounts"),
                            new com.google.gson.reflect.TypeToken<HashMap<String, ProxyProfile>>() {}.getType());
                    if (saved != null) {
                        saved.forEach((name, profile) -> {
                            if (profile != null) ACCOUNTS.put(name == null ? "" : name, profile);
                        });
                    }
                }
            }
        } catch (Exception error) {
            System.err.println("[RealClient] Proxy config was ignored: " + error.getMessage());
            ACCOUNTS.clear();
            enabled = false;
        }
    }

    public static synchronized ProxyProfile currentProfile() {
        load();
        ProxyProfile profile = ACCOUNTS.get(currentAccount());
        if (profile == null) profile = ACCOUNTS.get("");
        return profile == null ? new ProxyProfile() : copy(profile);
    }

    public static synchronized boolean isEnabled() {
        load();
        return enabled;
    }

    public static synchronized ProxyProfile activeProfile() {
        load();
        if (!enabled) return null;
        ProxyProfile profile = currentProfile();
        return profile.isValid() ? profile : null;
    }

    public static synchronized void saveForCurrentAccount(boolean newEnabled, ProxyProfile profile) {
        load();
        ProxyProfile saved = copy(profile);
        String account = currentAccount();
        if (!account.isEmpty()) ACCOUNTS.put(account, saved);
        ACCOUNTS.put("", copy(saved));
        enabled = newEnabled;
        lastApplied = null;
        lastFailure = null;
        save();
    }

    public static synchronized void save() {
        load();
        try {
            File parent = FILE.getParentFile();
            if (parent != null) parent.mkdirs();
            JsonObject root = new JsonObject();
            root.addProperty("proxy-enabled", enabled);
            root.add("accounts", GSON.toJsonTree(ACCOUNTS));
            try (FileWriter writer = new FileWriter(FILE)) {
                GSON.toJson(root, writer);
            }
        } catch (Exception error) {
            System.err.println("[RealClient] Could not save proxy config: " + error.getMessage());
        }
    }

    public static void markApplied(ProxyProfile profile) {
        lastApplied = profile == null ? null : copy(profile);
        lastFailure = null;
    }

    public static ProxyProfile lastApplied() {
        return lastApplied == null ? null : copy(lastApplied);
    }

    public static void markFailure(Throwable error) {
        String message = error == null ? null : error.getMessage();
        lastFailure = message == null || message.isBlank()
                ? (error == null ? "Unknown proxy error" : error.getClass().getSimpleName())
                : message;
    }

    public static String lastFailure() {
        return lastFailure;
    }

    private static String currentAccount() {
        try {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client != null && client.getSession() != null) return client.getSession().getUsername();
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static ProxyProfile copy(ProxyProfile profile) {
        return new ProxyProfile(profile.endpoint, profile.type, profile.username, profile.password);
    }
}
