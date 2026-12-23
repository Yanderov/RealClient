package realclient.module.impl.player.chestcleaner;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.item.ItemStack;
import realclient.module.impl.misc.autosell.SellPrices;
import realclient.utils.config.RealClientPaths;

/**
 * Items ChestCleaner throws away, in SellPrices key format (registry id, plus the custom
 * name for named stacks). Seeded once with a starter junk list; the user edits it in the
 * ChestCleaner menu ("Open menu") by clicking items.
 */
public final class TrashItems {
    private static final String[] DEFAULTS = {
            "minecraft:dirt", "minecraft:coarse_dirt", "minecraft:rooted_dirt",
            "minecraft:cobblestone", "minecraft:stone", "minecraft:granite",
            "minecraft:diorite", "minecraft:andesite", "minecraft:gravel",
            "minecraft:flint", "minecraft:netherrack", "minecraft:soul_sand",
            "minecraft:soul_soil", "minecraft:rotten_flesh", "minecraft:wheat_seeds",
            "minecraft:melon_seeds", "minecraft:pumpkin_seeds", "minecraft:beetroot_seeds",
            "minecraft:clay", "minecraft:moss_block"
    };

    private static Set<String> keys;

    private TrashItems() {
    }

    public static Set<String> all() {
        if (keys == null) load();
        return keys;
    }

    public static boolean containsKey(ItemStack stack) {
        return stack != null && !stack.isEmpty() && all().contains(SellPrices.key(stack));
    }

    public static boolean contains(String key) {
        return all().contains(key);
    }

    public static void toggle(String key) {
        Set<String> all = all();
        if (!all.remove(key)) all.add(key);
        save();
    }

    public static void add(String key) {
        if (all().add(key)) save();
    }

    public static void remove(String key) {
        if (all().remove(key)) save();
    }

    private static File file() {
        return new File(RealClientPaths.dataDirectory(), "chestcleaner_trash.json");
    }

    public static void save() {
        JsonArray array = new JsonArray();
        all().forEach(array::add);
        try {
            File file = file();
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            Files.writeString(file.toPath(), array.toString(), StandardCharsets.UTF_8);
        } catch (Exception error) {
            System.err.println("[ChestCleaner] failed to save trash list: " + error);
        }
    }

    private static void load() {
        keys = new LinkedHashSet<>();
        try {
            File file = file();
            if (!file.isFile()) {
                // First run: seed the starter list and persist it, so clearing it stays cleared.
                keys.addAll(java.util.List.of(DEFAULTS));
                save();
                return;
            }
            JsonElement parsed = JsonParser.parseString(Files.readString(file.toPath(), StandardCharsets.UTF_8));
            if (parsed.isJsonArray()) {
                for (JsonElement element : parsed.getAsJsonArray()) {
                    if (element.isJsonPrimitive()) keys.add(element.getAsString());
                }
            }
        } catch (Exception error) {
            System.err.println("[ChestCleaner] failed to load trash list: " + error);
        }
    }
}
