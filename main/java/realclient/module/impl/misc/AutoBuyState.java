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
        net.minecraft.util.Identifier id = enchantment == null ? null : net.minecraft.util.Identifier.tryParse(enchantment);
        if (id == null) return;
        String key = id.toString();
        if (level <= 0) this.table.remove(key);
        else this.table.put(key, Math.min(255, level));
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
        if (otherMap == null) return false;
        return this.table.entrySet().stream().allMatch(entry -> otherMap.getOrDefault(entry.getKey(), 0) >= entry.getValue());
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
        if (this.table.isEmpty()) {
            return true;
        }
        java.util.Map<String, Integer> otherMap = new java.util.LinkedHashMap<>();
        handleItemEnchantments(stack.getOrDefault(net.minecraft.component.DataComponentTypes.ENCHANTMENTS, net.minecraft.component.type.ItemEnchantmentsComponent.DEFAULT), otherMap);
        handleItemEnchantments(stack.getOrDefault(net.minecraft.component.DataComponentTypes.STORED_ENCHANTMENTS, net.minecraft.component.type.ItemEnchantmentsComponent.DEFAULT), otherMap);
        return this.isMapValid(otherMap);
    }

    private static void handleItemEnchantments(net.minecraft.component.type.ItemEnchantmentsComponent itemEnchantments, java.util.Map<String, Integer> otherMap) {
        for (it.unimi.dsi.fastutil.objects.Object2IntMap.Entry<net.minecraft.registry.entry.RegistryEntry<net.minecraft.enchantment.Enchantment>> entry : itemEnchantments.getEnchantmentEntries()) {
            entry.getKey().getKey().ifPresent(resourceKey -> otherMap.merge(resourceKey.getValue().toString(), entry.getIntValue(), Math::max));
        }
    }
}
