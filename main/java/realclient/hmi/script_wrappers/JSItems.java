package realclient.hmi.script_wrappers;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.registry.Registries;

public class JSItems {
    // Скрипты вызывают Items:get(...) каждый кадр; разбор Identifier и поиск в реестре кэшируются по строке.
    private final java.util.HashMap<String, Item> cache = new java.util.HashMap<>();

    public Item get(String name) {
        Item cached = this.cache.get(name);
        if (cached == null) {
            cached = (Item)Registries.ITEM.get(Identifier.of((String)name));
            this.cache.put(name, cached);
        }
        return cached;
    }

    public String checkItemName(ItemStack item) {
        return item.getCustomName().toString();
    }
}
