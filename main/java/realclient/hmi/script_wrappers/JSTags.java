package realclient.hmi.script_wrappers;

import net.minecraft.item.Item;
import net.minecraft.util.Identifier;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.registry.RegistryKeys;

public class JSTags {
    // Теги запрашиваются скриптами каждый кадр — кэшируем по строке (TagKey.of интернирует через глобальную Guava-карту).
    private final java.util.HashMap<String, TagKey<Item>> vanilla = new java.util.HashMap<>();
    private final java.util.HashMap<String, TagKey<Item>> fabric = new java.util.HashMap<>();

    public TagKey<Item> getVanillaTag(String id) {
        TagKey<Item> tag = this.vanilla.get(id);
        if (tag == null) {
            tag = TagKey.of((RegistryKey) RegistryKeys.ITEM, Identifier.ofVanilla(id));
            this.vanilla.put(id, tag);
        }
        return tag;
    }

    public TagKey<Item> getFabricTag(String id) {
        TagKey<Item> tag = this.fabric.get(id);
        if (tag == null) {
            tag = TagKey.of((RegistryKey) RegistryKeys.ITEM, Identifier.of("c", id));
            this.fabric.put(id, tag);
        }
        return tag;
    }
}
