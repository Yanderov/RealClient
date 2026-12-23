package realclient.module.impl.delta.assistant;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.ItemTags;

import java.util.Locale;

/** Exact armor, sword and pickaxe predicates configured by Delta Server Assistant. */
@Environment(EnvType.CLIENT)
public final class DeltaAuctionFilter {
    public interface Options {
        boolean armorProtection(); boolean armorNoThorns(); boolean armorMending(); boolean armorDepthStrider();
        boolean swordSharpness(); boolean swordDetection(); boolean swordVampirism(); boolean swordOxidation(); boolean swordPoison();
        boolean pickEfficiency(); boolean pickFortune(); boolean pickMagnet(); boolean pickMending();
    }

    private final Options options;
    public DeltaAuctionFilter(Options options) { this.options = options; }

    public boolean test(ItemStack stack) {
        if (isArmor(stack)) return armor(stack);
        if (stack.isIn(ItemTags.SWORDS)) return sword(stack);
        if (stack.isIn(ItemTags.PICKAXES)) return pickaxe(stack);
        return true;
    }

    private static boolean isArmor(ItemStack stack) {
        return stack.isIn(ItemTags.HEAD_ARMOR) || stack.isIn(ItemTags.CHEST_ARMOR)
                || stack.isIn(ItemTags.LEG_ARMOR) || stack.isIn(ItemTags.FOOT_ARMOR);
    }

    private boolean armor(ItemStack stack) {
        if (options.armorProtection()
                && (enchant(stack, Enchantments.UNBREAKING) < 4 || enchant(stack, Enchantments.PROTECTION) < 5)) return false;
        if (options.armorNoThorns() && enchant(stack, Enchantments.THORNS) >= 1) return false;
        if (options.armorMending() && enchant(stack, Enchantments.MENDING) < 1) return false;
        EquippableComponent equippable = stack.get(DataComponentTypes.EQUIPPABLE);
        return !options.armorDepthStrider() || equippable == null || equippable.slot() != EquipmentSlot.FEET
                || enchant(stack, Enchantments.DEPTH_STRIDER) >= 1;
    }

    private boolean sword(ItemStack stack) {
        if (enchant(stack, Enchantments.KNOCKBACK) >= 1) return false;
        if (options.swordSharpness() && enchant(stack, Enchantments.SHARPNESS) < 6) return false;
        String tooltip = tooltip(stack);
        if (tooltip.contains(normalize("Нестабильность ")) || tooltip.contains(normalize("Нестабильный "))) return false;
        return (!options.swordDetection() || descriptionLevel(tooltip, "Детекция") >= 2)
                && (!options.swordVampirism() || descriptionLevel(tooltip, "Вампиризм") >= 2)
                && (!options.swordOxidation() || descriptionLevel(tooltip, "Окисление") >= 2)
                && (!options.swordPoison() || descriptionLevel(tooltip, "Яд") >= 3);
    }

    private boolean pickaxe(ItemStack stack) {
        if (options.pickMending() && enchant(stack, Enchantments.MENDING) < 1) return false;
        String tooltip = tooltip(stack);
        return (!options.pickFortune() || descriptionLevel(tooltip, "Удача") >= 5)
                && (!options.pickEfficiency() || descriptionLevel(tooltip, "Эффективность") >= 4)
                && (!options.pickMagnet() || tooltip.contains(normalize("Магнит")));
    }

    private static int enchant(ItemStack stack, RegistryKey<Enchantment> key) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return 0;
        var registry = mc.world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT);
        if (!registry.contains(key)) return 0;
        return stack.getEnchantments().getLevel(registry.getOrThrow(key));
    }

    private static String tooltip(ItemStack stack) {
        MinecraftClient mc = MinecraftClient.getInstance();
        StringBuilder result = new StringBuilder();
        stack.getTooltip(Item.TooltipContext.DEFAULT, mc.player, TooltipType.BASIC).stream().skip(1)
                .forEach(line -> result.append(' ').append(normalize(line.getString())));
        return result.toString();
    }

    private static int descriptionLevel(String tooltip, String description) {
        String needle = normalize(description);
        int at = tooltip.indexOf(needle);
        if (at < 0) return 0;
        String after = tooltip.substring(at + needle.length()).trim();
        if (after.isEmpty()) return 1;
        String token = after.split("\\s+", 2)[0].replaceAll("[^0-9ivxlcdm]", "");
        if (token.isEmpty()) return 1;
        try { return Integer.parseInt(token); } catch (NumberFormatException ignored) { return roman(token); }
    }

    private static int roman(String value) {
        int total = 0, previous = 0;
        for (int i = value.length() - 1; i >= 0; i--) {
            int current = switch (value.charAt(i)) {
                case 'i' -> 1; case 'v' -> 5; case 'x' -> 10; case 'l' -> 50;
                case 'c' -> 100; case 'd' -> 500; case 'm' -> 1000; default -> 0;
            };
            total += current < previous ? -current : current;
            previous = Math.max(previous, current);
        }
        return total;
    }

    private static String normalize(String text) {
        return text.replaceAll("§.", "").toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }
}
