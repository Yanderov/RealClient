package realclient.module.impl.misc;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.item.ItemStack;

/** Enchantment price-filter state for an AutoBuy catalog entry (ported from Dimasik AutoBuyState). */
public final class AutoBuyState {
    private final Map<String, Integer> table = new LinkedHashMap<>();

    public AutoBuyState() {
    }

    public AutoBuyState(Map<String, Integer> initial) {
        if (initial != null) this.table.putAll(initial);
    }

    public void handleText(String enchantment, int level) {
        if (enchantment == null || enchantment.isBlank()) return;
        if (level <= 0) this.table.remove(enchantment);
        else this.table.put(enchantment, level);
    }

    public void clearJson(JsonObject json) {
        if (json == null) return;
        this.table.clear();
        for (Map.Entry<String, com.google.gson.JsonElement> entry : json.entrySet()) {
            try {
                this.table.put(entry.getKey(), entry.getValue().getAsInt());
            } catch (RuntimeException ignored) {
            }
        }
    }

    public boolean isMapValid(Map<String, Integer> otherMap) {
        if (otherMap == null || otherMap.isEmpty()) return true;
        return this.table.entrySet().stream().allMatch(entry -> ObjectsLevel(entry, otherMap));
    }

    private static boolean ObjectsLevel(Map.Entry<String, Integer> entry, Map<String, Integer> other) {
        Integer required = other.get(entry.getKey());
        return required == null || entry.getValue() >= required;
    }

    public int calculateText(String enchantment) {
        return this.table.getOrDefault(enchantment, 0);
    }

    public JsonObject computeJson() {
        JsonObject json = new JsonObject();
        this.table.forEach(json::addProperty);
        return json;
    }

    public Map<String, Integer> resolveTable() {
        return new HashMap<>(this.table);
    }

    public boolean isStackValid(ItemStack stack) {
        return true;
    }
}
