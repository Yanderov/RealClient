package realclient.module.impl.misc.autosell;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import realclient.utils.config.RealClientPaths;

/**
 * The price of one item for every item AutoSell may sell. Items with their own name are separate entries, so a
 * special server item is never sold at the price of the plain one.
 */
public final class SellPrices {
    private static Map<String, Long> prices;

    private SellPrices() {
    }

    public static Map<String, Long> all() {
        if (prices == null) load();
        return prices;
    }

    public static String key(ItemStack stack) {
        String id = Registries.ITEM.getId(stack.getItem()).toString();
        return stack.getCustomName() == null ? id : id + "|" + stack.getCustomName().getString();
    }

    /** An icon for a saved entry. */
    public static ItemStack icon(String key) {
        int split = key.indexOf('|');
        Identifier id = Identifier.tryParse(split < 0 ? key : key.substring(0, split));
        return id == null ? ItemStack.EMPTY : new ItemStack(Registries.ITEM.containsId(id) ? Registries.ITEM.get(id) : Items.AIR);
    }

    public static String name(String key) {
        int split = key.indexOf('|');
        return split < 0 ? icon(key).getName().getString() : key.substring(split + 1);
    }

    /** Price of one piece of this stack, or 0 when it is not to be sold. */
    public static long of(ItemStack stack) {
        if (stack.isEmpty()) return 0L;
        Long price = all().get(key(stack));
        return price == null ? 0L : price;
    }

    private static File file() {
        return new File(RealClientPaths.dataDirectory(), "autosell_prices.json");
    }

    public static void save() {
        JsonObject json = new JsonObject();
        all().forEach(json::addProperty);
        try {
            File file = file();
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            Files.writeString(file.toPath(), json.toString(), StandardCharsets.UTF_8);
        } catch (Exception error) {
            System.err.println("[AutoSell] failed to save prices: " + error);
        }
    }

    private static void load() {
        prices = new LinkedHashMap<>();
        try {
            File file = file();
            if (!file.isFile()) return;
            JsonObject json = JsonParser.parseString(Files.readString(file.toPath(), StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
                prices.put(entry.getKey(), Math.max(0L, entry.getValue().getAsLong()));
            }
        } catch (Exception error) {
            System.err.println("[AutoSell] failed to load prices: " + error);
        }
    }
}
