package realclient.cosmetics;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import realclient.RealClient;
import realclient.module.impl.visuals.CosmeticsModule;
import realclient.utils.config.RealClientPaths;

/** The catalog of cosmetics and what is worn: one item per slot. */
public final class Cosmetics {
    /** Slots in menu order with their titles. */
    public static final Map<String, String> SLOTS = new LinkedHashMap<>();

    static {
        String[][] slots = {{"head", "Headwear"}, {"face", "Masks"}, {"ears", "Ears"}, {"back", "Back"},
                {"wings", "Wings"}, {"body", "Outfit"}, {"tail", "Tails"}, {"arm", "Arms"}, {"paws", "Paws"},
                {"legs", "Legs"}, {"neck", "Necklaces"}, {"watch", "Watches"}, {"aura", "Aura"}, {"cape", "Capes"},
                {"pet", "Pets"}, {"character", "Characters"}, {"sword", "Swords"}, {"axe", "Axes"}, {"mace", "Maces"},
                {"spear", "Spears"}, {"bow", "Bows"}, {"crossbow", "Crossbows"}, {"totem", "Totems"},
                {"gapple", "Golden Apples"}, {"egapple", "Enchanted Apples"}, {"crystal", "Crystals"}, {"anchor", "Anchors"},
                {"attributes", "Attributes"}};
        for (String[] slot : slots) SLOTS.put(slot[0], slot[1]);
    }

    public static final float MIN_SCALE = 0.25F;
    public static final float MAX_SCALE = 2.0F;
    public static final float SCALE_STEP = 0.05F;

    private static Map<String, List<CosmeticItem>> catalog;
    private static final Map<String, CosmeticItem> byId = new LinkedHashMap<>();
    private static final Map<String, String> worn = new LinkedHashMap<>();
    private static boolean wornLoaded;
    /** Per-model size multiplier, keyed by catalog id (meshes are shared between items). */
    private static final Map<String, Float> scales = new LinkedHashMap<>();
    private static boolean scalesLoaded;

    private Cosmetics() {
    }

    public static synchronized List<CosmeticItem> items(String slot) {
        if (catalog == null) load();
        return catalog.getOrDefault(slot, List.of());
    }

    private static void load() {
        catalog = new LinkedHashMap<>();
        try (InputStream stream = Cosmetics.class.getClassLoader()
                .getResourceAsStream("assets/realclient/cosmetics/pack/catalog.json")) {
            if (stream == null) return;
            for (JsonElement element : JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonArray()) {
                CosmeticItem item = new CosmeticItem(element.getAsJsonObject());
                catalog.computeIfAbsent(item.slot, key -> new ArrayList<>()).add(item);
                byId.put(item.id, item);
            }
        } catch (Exception error) {
            System.err.println("[Cosmetics] catalog failed: " + error);
        }
    }

    /** What is worn in the slot, or null. */
    public static synchronized CosmeticItem worn(String slot) {
        if (!wornLoaded) loadWorn();
        String id = worn.get(slot);
        if (id == null) return null;
        if (catalog == null) load();
        return byId.get(id);
    }

    public static synchronized List<CosmeticItem> allWorn() {
        List<CosmeticItem> out = new ArrayList<>();
        for (String slot : SLOTS.keySet()) {
            CosmeticItem item = worn(slot);
            if (item != null) out.add(item);
        }
        return out;
    }

    /** Puts the item on, or takes it off when it is already worn. */
    public static synchronized void toggle(CosmeticItem item) {
        if (!wornLoaded) loadWorn();
        if (item.id.equals(worn.get(item.slot))) worn.remove(item.slot);
        else worn.put(item.slot, item.id);
        save();
    }

    public static synchronized void clear(String slot) {
        if (!wornLoaded) loadWorn();
        if (worn.remove(slot) != null) save();
    }

    public static synchronized void clearAll() {
        worn.clear();
        wornLoaded = true;
        save();
    }

    /** Cosmetics are drawn when the module is on, and always in the menu's preview. */
    public static boolean visible() {
        if (!RealClient.isModInitialized() || RealClient.get == null || RealClient.get.manager == null) return false;
        CosmeticsModule module = RealClient.get.manager.get(CosmeticsModule.class);
        if (module != null && module.enable) return true;
        return MinecraftClient.getInstance().currentScreen instanceof realclient.cosmetics.ui.CosmeticsScreen;
    }

    /** The worn item of a slot when it is to be drawn now. */
    public static CosmeticItem active(String slot) {
        CosmeticItem item = worn(slot);
        return item != null && visible() ? item : null;
    }

    public static String slotOf(ItemStack stack) {
        if (stack.isEmpty()) return null;
        if (stack.isIn(ItemTags.SWORDS)) return "sword";
        if (stack.isIn(ItemTags.AXES)) return "axe";
        if (stack.isOf(Items.TRIDENT)) return "spear"; // trident is not in the spears tag
        if (stack.isIn(ItemTags.SPEARS)) return "spear";
        if (stack.isOf(Items.MACE)) return "mace";
        if (stack.isOf(Items.BOW)) return "bow";
        if (stack.isOf(Items.CROSSBOW)) return "crossbow";
        if (stack.isOf(Items.TOTEM_OF_UNDYING)) return "totem";
        if (stack.isOf(Items.GOLDEN_APPLE)) return "gapple";
        if (stack.isOf(Items.ENCHANTED_GOLDEN_APPLE)) return "egapple";
        if (stack.isOf(Items.END_CRYSTAL)) return "crystal";
        if (stack.isOf(Items.RESPAWN_ANCHOR)) return "anchor";
        return null;
    }

    /** A vanilla item standing for a held slot, used by the preview. */
    public static ItemStack sampleStack(String slot) {
        return switch (slot) {
            case "sword" -> new ItemStack(Items.DIAMOND_SWORD);
            case "axe" -> new ItemStack(Items.DIAMOND_AXE);
            case "spear" -> new ItemStack(Items.DIAMOND_SPEAR);
            case "mace" -> new ItemStack(Items.MACE);
            case "bow" -> new ItemStack(Items.BOW);
            case "crossbow" -> new ItemStack(Items.CROSSBOW);
            case "totem" -> new ItemStack(Items.TOTEM_OF_UNDYING);
            case "gapple" -> new ItemStack(Items.GOLDEN_APPLE);
            case "egapple" -> new ItemStack(Items.ENCHANTED_GOLDEN_APPLE);
            case "crystal" -> new ItemStack(Items.END_CRYSTAL);
            case "anchor" -> new ItemStack(Items.RESPAWN_ANCHOR);
            default -> ItemStack.EMPTY;
        };
    }

    /** Size of one model; 1 when untouched. */
    public static synchronized float scaleOf(CosmeticItem item) {
        if (item == null) return 1.0F;
        if (!scalesLoaded) loadScales();
        return scales.getOrDefault(item.id, 1.0F);
    }

    public static synchronized void setScale(String id, float value) {
        if (id == null) return;
        if (!scalesLoaded) loadScales();
        float snapped = Math.round(value / SCALE_STEP) * SCALE_STEP;
        snapped = Math.max(MIN_SCALE, Math.min(MAX_SCALE, snapped));
        if (Math.abs(snapped - 1.0F) < 1.0E-4F) scales.remove(id);
        else scales.put(id, snapped);
    }

    public static synchronized void resetScale(String id) {
        if (!scalesLoaded) loadScales();
        if (id != null) scales.remove(id);
    }

    private static File file() {
        return new File(RealClientPaths.dataDirectory(), "cosmetics.json");
    }

    private static File settingsFile() {
        return new File(RealClientPaths.dataDirectory(), "cosmetics_settings.json");
    }

    private static void loadScales() {
        scalesLoaded = true;
        try {
            File file = settingsFile();
            if (!file.isFile()) return;
            JsonObject root = JsonParser.parseString(Files.readString(file.toPath(), StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject models = root.has("models") && root.get("models").isJsonObject()
                    ? root.getAsJsonObject("models") : root;
            for (Map.Entry<String, JsonElement> entry : models.entrySet()) {
                try {
                    JsonElement value = entry.getValue();
                    float scale = value.isJsonObject()
                            ? value.getAsJsonObject().get("scale").getAsFloat()
                            : value.getAsFloat();
                    if (Float.isFinite(scale)) {
                        scales.put(entry.getKey(), Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale)));
                    }
                } catch (RuntimeException ignored) {
                }
            }
        } catch (Exception error) {
            System.err.println("[Cosmetics] failed to load model sizes: " + error);
        }
    }

    /** Writes the size map; called when the slider is released, not on every mouse move. */
    public static synchronized void saveScales() {
        JsonObject models = new JsonObject();
        scales.forEach((id, value) -> {
            JsonObject entry = new JsonObject();
            entry.addProperty("scale", Math.round(value * 100.0F) / 100.0F);
            models.add(id, entry);
        });
        JsonObject root = new JsonObject();
        root.addProperty("version", 1);
        root.add("models", models);
        try {
            File file = settingsFile();
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            Files.writeString(file.toPath(), root.toString(), StandardCharsets.UTF_8);
        } catch (Exception error) {
            System.err.println("[Cosmetics] failed to save model sizes: " + error);
        }
    }

    private static void loadWorn() {
        wornLoaded = true;
        try {
            File file = file();
            if (!file.isFile()) return;
            JsonObject json = JsonParser.parseString(Files.readString(file.toPath(), StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : json.entrySet()) worn.put(entry.getKey(), entry.getValue().getAsString());
        } catch (Exception error) {
            System.err.println("[Cosmetics] failed to load the selection: " + error);
        }
    }

    private static void save() {
        JsonObject json = new JsonObject();
        worn.forEach(json::addProperty);
        try {
            File file = file();
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            Files.writeString(file.toPath(), json.toString(), StandardCharsets.UTF_8);
        } catch (Exception error) {
            System.err.println("[Cosmetics] failed to save the selection: " + error);
        }
    }
}
