package vesence.module.impl.player;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.Item;
import net.minecraft.item.Items;

/** Варимое зелье и список ингредиентов (после адского нароста) для AutoBrew. */
@Environment(EnvType.CLIENT)
public enum BrewTarget {
    FIRE_RESISTANCE("Огнестойкость", Items.MAGMA_CREAM, Items.REDSTONE),
    INVISIBILITY("Невидимость", Items.GOLDEN_CARROT, Items.FERMENTED_SPIDER_EYE, Items.REDSTONE),
    STRENGTH("Сила", Items.BLAZE_POWDER, Items.GLOWSTONE_DUST),
    SPEED("Скорость", Items.SUGAR, Items.GLOWSTONE_DUST),
    JUMP_BOOST("Прыгучесть", Items.RABBIT_FOOT, Items.REDSTONE);

    public final String text;
    private final List<Item> items;

    BrewTarget(String text, Item... items) {
        this.text = text;
        this.items = List.of(items);
    }

    public List<Item> getAll() {
        List<Item> list = new ArrayList<>(this.items.size() + 1);
        list.add(Items.NETHER_WART);
        list.addAll(this.items);
        return list;
    }

    public static BrewTarget computeBrewTarget(String text) {
        for (BrewTarget value : values()) {
            if (value.text.equals(text)) {
                return value;
            }
        }
        return FIRE_RESISTANCE;
    }
}
