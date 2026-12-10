package vesence.remote;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import org.lwjgl.glfw.GLFW;
import vesence.Vesence;
import vesence.module.api.Category;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BindSettings;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.HueSetting;
import vesence.module.api.setting.impl.ListSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.MultiBooleanSetting;
import vesence.module.api.setting.impl.RangeSliderSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.module.api.setting.impl.StringSetting;
import vesence.module.api.setting.impl.ThemeSetting;
import vesence.module.impl.misc.ClickGui;
import vesence.module.impl.visuals.ThemeModule;
import vesence.renderengine.render.Renderer2D;
import vesence.ui.clickgui.GuiClient;
import vesence.ui.clickgui.compact.CompactGuiScreen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Environment(EnvType.CLIENT)
public final class ClickGuiPresenceService {
    private static final ClickGuiPresenceService INSTANCE = new ClickGuiPresenceService();
    private static final long HEARTBEAT_MS = 1_750L;
    private static final long MIN_UPDATE_INTERVAL_MS = 50L;

    private static final long STALE_MS = 20_000L;
    private static final long CLOSE_ANIMATION_MS = 260L;
    private static final int MAX_MODULE_ROWS = 64;
    private static final int MAX_SETTING_ROWS = 64;
    private static final int MAX_APPEARANCE_ROWS = 128;

    private final Map<UUID, GuiSnapshot> remote = new ConcurrentHashMap<>();
    private volatile GuiSnapshot local;
    private SnapshotFingerprint lastFingerprint;
    private long lastSentAt;
    private long revision;
    private long pointerPulse;
    private boolean previousPointerDown;
    private float lastPointerX = 0.5F;
    private float lastPointerY = 0.5F;
    private boolean announcedOpen;
    private final Map<UUID, Boolean> nameFallbackLogged = new ConcurrentHashMap<>();

    private ClickGuiPresenceService() {
    }

    public static ClickGuiPresenceService getInstance() {
        return INSTANCE;
    }

    public void tickOpenGui() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || client.world == null
                || !(client.currentScreen instanceof GuiClient)) {
            announceClosed();
            return;
        }

        long now = System.currentTimeMillis();
        GuiSnapshot snapshot = capture(client, now);
        SnapshotFingerprint fingerprint = SnapshotFingerprint.of(snapshot);
        boolean changed = !fingerprint.equals(lastFingerprint);
        if (!announcedOpen || (changed && now - lastSentAt >= MIN_UPDATE_INTERVAL_MS)
                || now - lastSentAt >= HEARTBEAT_MS) {
            announcedOpen = true;
            lastFingerprint = fingerprint;
            lastSentAt = now;
            if (changed || revision == 0L) {
                snapshot = snapshot.withRevision(++revision);
            }
        }
        local = snapshot;
        prune(now);
    }

    public void notePointerPressed(double rawX, double rawY) {
        if (!(MinecraftClient.getInstance().currentScreen instanceof GuiClient)) return;
        MinecraftClient client = MinecraftClient.getInstance();
        float guiX = CompactGuiScreen.toGuiX(rawX, rawY);
        float guiY = CompactGuiScreen.toGuiY(rawY);
        lastPointerX = clamp01((guiX - CompactGuiScreen.x)
                / Math.max(1.0F, CompactGuiScreen.GUI_W));
        lastPointerY = clamp01((guiY - CompactGuiScreen.y)
                / Math.max(1.0F, CompactGuiScreen.GUI_H));
        pointerPulse = System.currentTimeMillis();

        lastSentAt = 0L;
    }

    public void announceClosed() {
        if (!announcedOpen) return;
        announcedOpen = false;
        lastFingerprint = null;
        lastSentAt = 0L;
        long now = System.currentTimeMillis();
        GuiSnapshot previous = local;
        if (previous != null) local = previous.closed(now);
    }

    public void acceptRemoteState(JsonObject packet) {
        JsonObject source = packet != null && packet.has("state")
                && packet.get("state").isJsonObject()
                ? packet.getAsJsonObject("state") : packet;
        if (source == null) return;
        try {
            UUID uuid = UUID.fromString(string(source, "playerUuid", ""));
            MinecraftClient client = MinecraftClient.getInstance();
            if (client != null && client.player != null && uuid.equals(client.player.getUuid())) return;
            String server = clean(string(source, "server", ""), 160);
            if (!sameServer(server, currentServer(client))) return;

            long now = System.currentTimeMillis();
            GuiSnapshot previous = remote.get(uuid);
            long transitionAt = previous != null && previous.open() ? previous.transitionAt() : now;
            List<ModuleRow> modules = parseModules(source.get("modules"));
            List<SettingRow> settings = parseSettings(source.get("settings"));
            List<AppearanceRow> appearance = parseAppearance(source.get("appearance"));
            GuiSnapshot snapshot = new GuiSnapshot(
                    uuid,
                    clean(string(source, "playerName", "Player"), 24),
                    server,
                    clean(string(source, "view", "category"), 24),
                    clean(string(source, "category", "COMBAT"), 24),
                    clean(string(source, "selectedModule", ""), 40),
                    clean(string(source, "searchText", ""), 64),
                    number(source, "pointerX", 0.5F),
                    number(source, "pointerY", 0.5F),
                    bool(source, "pointerDown"),
                    longNumber(source, "pointerPulse", 0L),
                    source.has("accent") ? source.get("accent").getAsInt() : 0xFFB77AFA,
                    modules,
                    settings,
                    appearance,
                    number(source, "guiScale", 1.0F),
                    number(source, "moduleScroll", 0.0F),
                    number(source, "settingsScroll", 0.0F),
                    true,
                    transitionAt,
                    now,
                    source.has("revision") ? source.get("revision").getAsLong() : 0L);
            boolean first = !remote.containsKey(uuid);
            remote.put(uuid, snapshot);
            if (first) {
                System.out.println("[ClickGuiPresence] received open state for "
                        + snapshot.playerName() + " (" + snapshot.playerUuid() + ")");
            }
            prune(now);
        } catch (RuntimeException ignored) {

        }
    }

    public void acceptRemoteClosed(JsonObject packet) {
        if (packet == null) return;
        try {
            UUID uuid = UUID.fromString(string(packet, "playerUuid", ""));
            GuiSnapshot previous = remote.get(uuid);
            if (previous != null) remote.put(uuid, previous.closed(System.currentTimeMillis()));
        } catch (RuntimeException ignored) {
        }
    }

    public GuiSnapshot snapshotFor(PlayerEntity player) {
        if (player == null) return null;
        long now = System.currentTimeMillis();
        GuiSnapshot value;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.player != null
                && player.getUuid().equals(client.player.getUuid())) {
            value = local;
        } else {
            value = remote.get(player.getUuid());
            if (value == null) {
                String renderedName = player.getGameProfile().name();
                value = remote.values().stream()
                        .filter(snapshot -> snapshot.playerName().equalsIgnoreCase(renderedName))
                        .findFirst().orElse(null);
                if (value != null && nameFallbackLogged.putIfAbsent(player.getUuid(), Boolean.TRUE) == null) {
                    System.out.println("[ClickGuiPresence] matched " + renderedName
                            + " by name because the server-side UUID differs");
                }
            }
        }
        if (value == null || value.visibility(now) <= 0.001F) return null;
        return value;
    }

    private GuiSnapshot capture(MinecraftClient client, long now) {
        Category category = CompactGuiScreen.getPersistentCategory() == null
                ? Category.COMBAT : CompactGuiScreen.getPersistentCategory();
        Module selected = CompactGuiScreen.getPersistentModule();
        String view = CompactGuiScreen.getPersistentView();
        List<ModuleRow> modules = new ArrayList<>();
        if (Vesence.get != null && Vesence.get.manager != null && "category".equals(view)) {
            for (Module module : Vesence.get.manager.getTypeView(category)) {
                modules.add(new ModuleRow(clean(module.name, 40), module.enable,
                        selected == module));
                if (modules.size() >= MAX_MODULE_ROWS) break;
            }

            if (selected != null && selected.category == category
                    && modules.stream().noneMatch(ModuleRow::selected)) {
                if (modules.size() >= MAX_MODULE_ROWS) modules.remove(modules.size() - 1);
                modules.add(new ModuleRow(clean(selected.name, 40), selected.enable, true));
            }
        }

        List<SettingRow> settings = new ArrayList<>();
        if (selected != null) {
            for (Setting<?> setting : selected.getSettingsForGUI()) {
                settings.add(new SettingRow(clean(setting.name, 40), settingValue(setting),
                        settingExpanded(setting)));
                if (settings.size() >= MAX_SETTING_ROWS) break;
            }
        }

        List<AppearanceRow> appearance = new ArrayList<>();
        if (Vesence.get != null && Vesence.get.manager != null) {
            for (Module module : Vesence.get.manager.getModules()) {
                if (!(module instanceof ClickGui) && !(module instanceof ThemeModule)) continue;
                for (Setting<?> setting : module.getSettings()) {
                    if (setting instanceof StringSetting) continue;
                    String value = settingValue(setting);
                    if (value.isEmpty()) continue;
                    appearance.add(new AppearanceRow(clean(module.name, 40),
                            clean(setting.name, 40), value));
                    if (appearance.size() >= MAX_APPEARANCE_ROWS) break;
                }
                if (appearance.size() >= MAX_APPEARANCE_ROWS) break;
            }
        }

        int accent;
        try {
            accent = 0xFF000000 | (Renderer2D.ColorUtil.getClientColor() & 0xFFFFFF);
        } catch (Throwable ignored) {
            accent = 0xFFB77AFA;
        }
        GuiSnapshot previous = local;
        long transitionAt = previous != null && previous.open() ? previous.transitionAt() : now;
        float pointerX = clamp01((CompactGuiScreen.currentMouseX - CompactGuiScreen.x)
                / Math.max(1.0F, CompactGuiScreen.GUI_W));
        float pointerY = clamp01((CompactGuiScreen.currentMouseY - CompactGuiScreen.y)
                / Math.max(1.0F, CompactGuiScreen.GUI_H));
        boolean pointerDown = false;
        try {
            pointerDown = GLFW.glfwGetMouseButton(client.getWindow().getHandle(),
                    GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        } catch (Throwable ignored) {
        }
        if (pointerDown && !previousPointerDown) pointerPulse = now;
        previousPointerDown = pointerDown;

        lastPointerX = pointerX;
        lastPointerY = pointerY;
        float viewScroll = "client".equals(view)
                ? CompactGuiScreen.clientScroll.getScroll()
                : CompactGuiScreen.moduleScroll.getScroll();
        return new GuiSnapshot(client.player.getUuid(),
                clean(client.player.getGameProfile().name(), 24), currentServer(client),
                clean(view, 24), category.name(), selected == null ? "" : clean(selected.name, 40),
                clean(CompactGuiScreen.searchText, 64),
                pointerX, pointerY, pointerDown, pointerPulse,
                accent, List.copyOf(modules), List.copyOf(settings), List.copyOf(appearance),
                (float) CompactGuiScreen.guiScale,
                viewScroll,
                CompactGuiScreen.getPersistentSettingsScroll(),
                true, transitionAt, now, revision);
    }

    private static List<ModuleRow> parseModules(JsonElement element) {
        if (element == null || !element.isJsonArray()) return List.of();
        List<ModuleRow> rows = new ArrayList<>();
        for (JsonElement item : element.getAsJsonArray()) {
            if (!item.isJsonObject() || rows.size() >= MAX_MODULE_ROWS) break;
            JsonObject object = item.getAsJsonObject();
            rows.add(new ModuleRow(clean(string(object, "name", "Module"), 40),
                    bool(object, "enabled"), bool(object, "selected")));
        }
        return List.copyOf(rows);
    }

    private static List<SettingRow> parseSettings(JsonElement element) {
        if (element == null || !element.isJsonArray()) return List.of();
        List<SettingRow> rows = new ArrayList<>();
        for (JsonElement item : element.getAsJsonArray()) {
            if (!item.isJsonObject() || rows.size() >= MAX_SETTING_ROWS) break;
            JsonObject object = item.getAsJsonObject();
            rows.add(new SettingRow(clean(string(object, "name", "Setting"), 40),
                    clean(string(object, "value", ""), 48), bool(object, "expanded")));
        }
        return List.copyOf(rows);
    }

    private static List<AppearanceRow> parseAppearance(JsonElement element) {
        if (element == null || !element.isJsonArray()) return List.of();
        List<AppearanceRow> rows = new ArrayList<>();
        for (JsonElement item : element.getAsJsonArray()) {
            if (!item.isJsonObject() || rows.size() >= MAX_APPEARANCE_ROWS) break;
            JsonObject object = item.getAsJsonObject();
            rows.add(new AppearanceRow(clean(string(object, "module", ""), 40),
                    clean(string(object, "name", ""), 40),
                    clean(string(object, "value", ""), 48)));
        }
        return List.copyOf(rows);
    }

    private static String settingValue(Setting<?> setting) {
        if (setting instanceof BooleanSetting value) return value.get() ? "ON" : "OFF";
        if (setting instanceof ModeSetting value) return clean(value.get(), 48);
        if (setting instanceof SliderSetting value) return number(value.get());
        if (setting instanceof RangeSliderSetting value) return number(value.getFrom()) + " - " + number(value.getTo());
        if (setting instanceof ListSetting value) return clean(String.join(", ", value.selected), 48);
        if (setting instanceof MultiBooleanSetting value) {
            return clean(value.settings.stream().filter(BooleanSetting::get)
                    .map(item -> item.name).reduce((a, b) -> a + ", " + b).orElse("OFF"), 48);
        }
        if (setting instanceof HueSetting value) return String.format(Locale.ROOT, "#%06X", value.getRGB() & 0xFFFFFF);
        if (setting instanceof ThemeSetting value) return clean(String.valueOf(value.get()), 48);
        if (setting instanceof BindSettings value) return clean(value.label(), 48);

        if (setting instanceof StringSetting value) return value.get().isBlank() ? "empty" : "entered";
        return "";
    }

    private static boolean settingExpanded(Setting<?> setting) {
        if (setting instanceof ModeSetting value) return value.opened;
        if (setting instanceof MultiBooleanSetting value) return value.opened;
        if (setting instanceof HueSetting value) return value.opened;
        if (setting instanceof ListSetting value) return value.opened;
        return false;
    }

    private static String number(double value) {
        if (Math.rint(value) == value) return Long.toString(Math.round(value));
        return String.format(Locale.ROOT, "%.2f", value).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private void prune(long now) {

        remote.entrySet().removeIf(entry -> entry.getValue().expired(now));
        GuiSnapshot current = local;
        if (current != null && current.expired(now)) local = null;
    }

    private static String currentServer(MinecraftClient client) {
        if (client == null || client.world == null) return "";
        if (client.isInSingleplayer()) return "singleplayer";
        if (client.getCurrentServerEntry() == null || client.getCurrentServerEntry().address == null) return "";
        return client.getCurrentServerEntry().address.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean sameServer(String a, String b) {
        return !a.isBlank() && a.equalsIgnoreCase(b);
    }

    private static String clean(String value, int max) {
        if (value == null) return "";
        String cleaned = value.replaceAll("[\\p{Cntrl}]", " ").trim();
        return cleaned.length() <= max ? cleaned : cleaned.substring(0, max);
    }

    private static String string(JsonObject object, String key, String fallback) {
        try {
            return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : fallback;
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private static boolean bool(JsonObject object, String key) {
        try {
            return object.has(key) && object.get(key).getAsBoolean();
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static float number(JsonObject object, String key, float fallback) {
        try {
            return object.has(key) ? object.get(key).getAsFloat() : fallback;
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private static long longNumber(JsonObject object, String key, long fallback) {
        try {
            return object.has(key) ? object.get(key).getAsLong() : fallback;
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private static float clamp01(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    public List<GuiSnapshot> remoteSnapshots() {
        long now = System.currentTimeMillis();
        return remote.values().stream()
                .filter(snapshot -> snapshot.visibility(now) > 0.001F)
                .sorted(java.util.Comparator.comparingLong(GuiSnapshot::receivedAt).reversed())
                .toList();
    }

    public List<GuiSnapshot> worldSnapshots() {
        long now = System.currentTimeMillis();
        List<GuiSnapshot> snapshots = new ArrayList<>(remote.values());
        return snapshots.stream()
                .filter(snapshot -> snapshot.visibility(now) > 0.001F)
                .sorted(java.util.Comparator.comparingLong(GuiSnapshot::receivedAt).reversed())
                .toList();
    }

    public record ModuleRow(String name, boolean enabled, boolean selected) {
    }

    public record SettingRow(String name, String value, boolean expanded) {
    }

    public record AppearanceRow(String module, String name, String value) {
    }

    private record SnapshotFingerprint(UUID playerUuid, String playerName, String server, String view,
                                       String category, String selectedModule, String searchText,
                                       float pointerX, float pointerY, boolean pointerDown, long pointerPulse,
                                       int accent, List<ModuleRow> modules, List<SettingRow> settings,
                                       List<AppearanceRow> appearance, float guiScale,
                                       float moduleScroll, float settingsScroll, boolean open) {
        private static SnapshotFingerprint of(GuiSnapshot snapshot) {
            return new SnapshotFingerprint(snapshot.playerUuid(), snapshot.playerName(), snapshot.server(),
                    snapshot.view(), snapshot.category(), snapshot.selectedModule(), snapshot.searchText(),
                    snapshot.pointerX(), snapshot.pointerY(), snapshot.pointerDown(), snapshot.pointerPulse(),
                    snapshot.accent(), snapshot.modules(), snapshot.settings(), snapshot.appearance(),
                    snapshot.guiScale(), snapshot.moduleScroll(), snapshot.settingsScroll(), snapshot.open());
        }
    }

    public record GuiSnapshot(UUID playerUuid, String playerName, String server, String view,
                              String category, String selectedModule, String searchText,
                              float pointerX, float pointerY, boolean pointerDown, long pointerPulse,
                              int accent,
                              List<ModuleRow> modules, List<SettingRow> settings,
                              List<AppearanceRow> appearance,
                              float guiScale, float moduleScroll, float settingsScroll,
                              boolean open, long transitionAt, long receivedAt, long revision) {
        GuiSnapshot closed(long now) {
            return new GuiSnapshot(playerUuid, playerName, server, view, category, selectedModule, searchText,
                    pointerX, pointerY, pointerDown,
                    pointerPulse,
                    accent, modules, settings, appearance, guiScale, moduleScroll, settingsScroll,
                    false, now, receivedAt, revision);
        }

        public float visibility(long now) {
            if (open && now - receivedAt <= STALE_MS) {
                return clamp((now - transitionAt) / 220.0F);
            }
            long closeStart = open ? receivedAt + STALE_MS : transitionAt;
            return 1.0F - clamp((now - closeStart) / (float) CLOSE_ANIMATION_MS);
        }

        public boolean expired(long now) {
            if (open) return now - receivedAt > STALE_MS + CLOSE_ANIMATION_MS;
            return now - transitionAt > CLOSE_ANIMATION_MS;
        }

        private GuiSnapshot withRevision(long value) {
            return new GuiSnapshot(playerUuid, playerName, server, view, category, selectedModule, searchText,
                    pointerX, pointerY, pointerDown, pointerPulse, accent, modules, settings, appearance,
                    guiScale, moduleScroll, settingsScroll, open, transitionAt, receivedAt, value);
        }

        private static float clamp(float value) {
            return Math.max(0.0F, Math.min(1.0F, value));
        }
    }
}
