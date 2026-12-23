package realclient.module.impl.delta.assistant;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.entry.RegistryEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Exact item definitions used by Delta 3.0.14 Potion Thrower. */
@Environment(EnvType.CLIENT)
public enum DeltaPotion {
    POPPER_POTION("[★] Хлопушка", 0xFF0000,
            req(StatusEffects.SLOWNESS, 10, 200), req(StatusEffects.SPEED, 5, 300),
            req(StatusEffects.BLINDNESS, 10, 100), req(StatusEffects.GLOWING, 1, 3600)),
    HOLY_WATER("[★] Святая вода", 0xFFFFFF,
            req(StatusEffects.REGENERATION, 2, 900), req(StatusEffects.INVISIBILITY, 2, 12000),
            req(StatusEffects.INSTANT_HEALTH, 2, 0)),
    RAGE_POTION("[★] Зелье Гнева", 0x993333,
            req(StatusEffects.STRENGTH, 5, 600), req(StatusEffects.SLOWNESS, 4, 600)),
    PALLADIN_POTION("[★] Зелье Палладина", 0x00FFFF,
            req(StatusEffects.RESISTANCE, 1, 12000), req(StatusEffects.FIRE_RESISTANCE, 1, 12000),
            req(StatusEffects.HEALTH_BOOST, 3, 1200), req(StatusEffects.INVISIBILITY, 1, 18000)),
    ASSASSIN_POTION("[★] Зелье Ассасина", 0x333333,
            req(StatusEffects.STRENGTH, 4, 1200), req(StatusEffects.SPEED, 3, 6000),
            req(StatusEffects.HASTE, 1, 1200), req(StatusEffects.INSTANT_DAMAGE, 2, 0)),
    RADIATION_POTION("[★] Зелье Радиации", 0x32CD32,
            req(StatusEffects.POISON, 2, 300), req(StatusEffects.WITHER, 2, 300),
            req(StatusEffects.SLOWNESS, 3, 300), req(StatusEffects.HUNGER, 5, 300),
            req(StatusEffects.GLOWING, 1, 300)),
    SLEEPING_PILL("[★] Снотворное", 0x484848,
            req(StatusEffects.WEAKNESS, 2, 1800), req(StatusEffects.MINING_FATIGUE, 2, 200),
            req(StatusEffects.WITHER, 3, 1800), req(StatusEffects.BLINDNESS, 1, 200));

    private final String displayName;
    private final int color;
    private final List<EffectRequirement> requirements;

    DeltaPotion(String displayName, int color, EffectRequirement... requirements) {
        this.displayName = displayName;
        this.color = color;
        this.requirements = List.of(requirements);
    }

    public String displayName() { return displayName; }
    public int color() { return color; }
    public List<EffectRequirement> requirements() { return requirements; }

    public boolean matches(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.isOf(Items.SPLASH_POTION)) return false;
        PotionContentsComponent contents = stack.get(DataComponentTypes.POTION_CONTENTS);
        if (contents == null) return false;
        List<StatusEffectInstance> effects = new ArrayList<>();
        contents.getEffects().forEach(effects::add);
        for (EffectRequirement requirement : requirements) {
            boolean found = effects.stream().anyMatch(effect ->
                    effect.getEffectType().equals(requirement.effect())
                            && effect.getAmplifier() + 1 == requirement.level()
                            && effect.getDuration() >= requirement.minDuration());
            if (!found) return false;
        }
        return true;
    }

    public ItemStack previewStack() {
        ItemStack stack = new ItemStack(Items.SPLASH_POTION);
        List<StatusEffectInstance> effects = requirements.stream()
                .map(r -> new StatusEffectInstance(r.effect(), r.minDuration(), r.level() - 1))
                .toList();
        stack.set(DataComponentTypes.POTION_CONTENTS,
                new PotionContentsComponent(Optional.empty(), Optional.of(color), effects, Optional.empty()));
        return stack;
    }

    private static EffectRequirement req(RegistryEntry<StatusEffect> effect, int level, int duration) {
        return new EffectRequirement(effect, level, duration);
    }

    public record EffectRequirement(RegistryEntry<StatusEffect> effect, int level, int minDuration) {}
}
