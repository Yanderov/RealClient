package realclient.module.impl.misc;

import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Yarn port of Dimasik KastNerushimayaKletkaTracker: FunTime unbreakable-cage
 * item catalog (potions/talismans/spheres/weapons) with attribute/enchantment/
 * description/potion matching. Mojang->Yarn API adaptation only.
 */
public final class KastNerushimayaKletkaTracker {
    private static RegistryKey<Enchantment> enchantKey(String path) {
        return RegistryKey.of(RegistryKeys.ENCHANTMENT, Identifier.ofVanilla(path));
    }

    public static final List<SlotEntry> SLOT_ENTRY_LIST = List.of(
        findSlotEntry(
            "[★] Хлопушка",
            Items.SPLASH_POTION,
            computeTimingEntry(StatusEffects.SLOWNESS, 10, 200),
            computeTimingEntry(StatusEffects.SPEED, 5, 300),
            computeTimingEntry(StatusEffects.BLINDNESS, 10, 100),
            computeTimingEntry(StatusEffects.GLOWING, 1, 3600)
        ),
        findSlotEntry(
            "[★] Святая вода",
            Items.SPLASH_POTION,
            computeTimingEntry(StatusEffects.REGENERATION, 2, 900),
            computeTimingEntry(StatusEffects.INVISIBILITY, 2, 12000),
            computeTimingEntry(StatusEffects.INSTANT_HEALTH, 2, 0)
        ),
        findSlotEntry("[★] Зелье Гнева", Items.SPLASH_POTION, computeTimingEntry(StatusEffects.STRENGTH, 5, 600), computeTimingEntry(StatusEffects.SLOWNESS, 4, 600)),
        findSlotEntry(
            "[★] Зелье Палладина",
            Items.SPLASH_POTION,
            computeTimingEntry(StatusEffects.RESISTANCE, 1, 12000),
            computeTimingEntry(StatusEffects.FIRE_RESISTANCE, 1, 12000),
            computeTimingEntry(StatusEffects.HEALTH_BOOST, 3, 1200),
            computeTimingEntry(StatusEffects.INVISIBILITY, 1, 18000)
        ),
        findSlotEntry(
            "[★] Зелье Ассасина",
            Items.SPLASH_POTION,
            computeTimingEntry(StatusEffects.STRENGTH, 4, 1200),
            computeTimingEntry(StatusEffects.SPEED, 3, 6000),
            computeTimingEntry(StatusEffects.HASTE, 1, 1200),
            computeTimingEntry(StatusEffects.INSTANT_DAMAGE, 2, 0)
        ),
        findSlotEntry(
            "[★] Зелье Радиации",
            Items.SPLASH_POTION,
            computeTimingEntry(StatusEffects.POISON, 2, 300),
            computeTimingEntry(StatusEffects.WITHER, 2, 300),
            computeTimingEntry(StatusEffects.SLOWNESS, 3, 300),
            computeTimingEntry(StatusEffects.HUNGER, 5, 300),
            computeTimingEntry(StatusEffects.GLOWING, 1, 300)
        ),
        findSlotEntry(
            "[★] Снотворное",
            Items.SPLASH_POTION,
            computeTimingEntry(StatusEffects.WEAKNESS, 2, 1800),
            computeTimingEntry(StatusEffects.MINING_FATIGUE, 2, 200),
            computeTimingEntry(StatusEffects.WITHER, 3, 1800),
            computeTimingEntry(StatusEffects.BLINDNESS, 1, 200)
        ),
        formatSlotEntry(
            "[★] Талисман Крушителя",
            Items.TOTEM_OF_UNDYING,
            computeAttributeEntry(EntityAttributes.MAX_HEALTH, 4.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.ATTACK_DAMAGE, 3.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.ARMOR_TOUGHNESS, 2.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.ARMOR, 2.0, EntityAttributeModifier.Operation.ADD_VALUE)
        ),
        formatSlotEntry(
            "[★] Талисман Раздора",
            Items.TOTEM_OF_UNDYING,
            computeAttributeEntry(EntityAttributes.ATTACK_DAMAGE, 4.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.MAX_HEALTH, 2.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.MOVEMENT_SPEED, 0.10000001817743467, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE),
            computeAttributeEntry(EntityAttributes.ATTACK_SPEED, 0.10000001817743467, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE),
            computeAttributeEntry(EntityAttributes.ARMOR, -3.0, EntityAttributeModifier.Operation.ADD_VALUE)
        ),
        formatSlotEntry(
            "[★] Талисман Тирана",
            Items.TOTEM_OF_UNDYING,
            computeAttributeEntry(EntityAttributes.ATTACK_DAMAGE, 2.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.ARMOR, 2.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.MAX_HEALTH, -4.0, EntityAttributeModifier.Operation.ADD_VALUE)
        ),
        formatSlotEntry(
            "[★] Талисман Ярости",
            Items.TOTEM_OF_UNDYING,
            computeAttributeEntry(EntityAttributes.ATTACK_DAMAGE, 5.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.MAX_HEALTH, -4.0, EntityAttributeModifier.Operation.ADD_VALUE)
        ),
        formatSlotEntry(
            "[★] Талисман Вихря",
            Items.TOTEM_OF_UNDYING,
            computeAttributeEntry(EntityAttributes.MAX_HEALTH, 2.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.MOVEMENT_SPEED, 0.1500000347540806, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE),
            computeAttributeEntry(EntityAttributes.ATTACK_SPEED, 0.1500000347540806, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE)
        ),
        formatSlotEntry(
            "[★] Талисман Мрака",
            Items.TOTEM_OF_UNDYING,
            computeAttributeEntry(EntityAttributes.ARMOR, 1.5, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.MAX_HEALTH, 1.5, EntityAttributeModifier.Operation.ADD_VALUE)
        ),
        formatSlotEntry(
            "[★] Талисман Демона",
            Items.TOTEM_OF_UNDYING,
            computeAttributeEntry(EntityAttributes.ATTACK_DAMAGE, 2.5, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.ATTACK_SPEED, 0.10000001817743467, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE)
        ),
        formatSlotEntry(
            "[★] Талисман Карателя xxx",
            Items.TOTEM_OF_UNDYING,
            computeAttributeEntry(EntityAttributes.ATTACK_DAMAGE, 7.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.MAX_HEALTH, -4.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.MOVEMENT_SPEED, 0.10000001817743467, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE)
        ),
        formatSlotEntry(
            "[★] Сфера Хаоса",
            Items.PLAYER_HEAD,
            computeAttributeEntry(EntityAttributes.MAX_HEALTH, -4.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.ARMOR, 1.5, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.ATTACK_DAMAGE, 2.5, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.MOVEMENT_SPEED, 0.07000004566537438, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE),
            computeAttributeEntry(EntityAttributes.ATTACK_SPEED, 0.13000000024761527, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE),
            computeAttributeEntry(EntityAttributes.GRAVITY, 0.09000001839414021, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE)
        ),
        formatSlotEntry(
            "[★] Сфера Сатира",
            Items.PLAYER_HEAD,
            computeAttributeEntry(EntityAttributes.ATTACK_DAMAGE, 2.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.JUMP_STRENGTH, -0.10000000768432185, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE),
            computeAttributeEntry(EntityAttributes.ATTACK_SPEED, 0.1500000347540806, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE)
        ),
        formatSlotEntry(
            "[★] Сфера Бестии",
            Items.PLAYER_HEAD,
            computeAttributeEntry(EntityAttributes.ARMOR, 1.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.MAX_HEALTH, 4.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.MOVEMENT_SPEED, 0.10000001817743467, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE),
            computeAttributeEntry(EntityAttributes.ATTACK_SPEED, 0.10000001817743467, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE)
        ),
        formatSlotEntry(
            "[★] Сфера Ареса",
            Items.PLAYER_HEAD,
            computeAttributeEntry(EntityAttributes.ATTACK_DAMAGE, 6.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.ARMOR, -2.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.MAX_HEALTH, -2.0, EntityAttributeModifier.Operation.ADD_VALUE)
        ),
        formatSlotEntry(
            "[★] Сфера Гидры",
            Items.PLAYER_HEAD,
            computeAttributeEntry(EntityAttributes.MAX_HEALTH, 4.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.ARMOR, 2.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.SUBMERGED_MINING_SPEED, 0.5, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE),
            computeAttributeEntry(EntityAttributes.OXYGEN_BONUS, 0.5, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE)
        ),
        formatSlotEntry(
            "[★] Сфера Икара",
            Items.PLAYER_HEAD,
            computeAttributeEntry(EntityAttributes.ATTACK_DAMAGE, 2.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.MAX_HEALTH, 2.0, EntityAttributeModifier.Operation.ADD_VALUE)
        ),
        formatSlotEntry(
            "[★] Сфера Эрида",
            Items.PLAYER_HEAD,
            computeAttributeEntry(EntityAttributes.LUCK, 1.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.MAX_HEALTH, 2.0, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.BLOCK_INTERACTION_RANGE, 1.0, EntityAttributeModifier.Operation.ADD_VALUE)
        ),
        formatSlotEntry(
            "[★] Сфера Титана",
            Items.PLAYER_HEAD,
            computeAttributeEntry(EntityAttributes.ARMOR, 2.5, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.ARMOR_TOUGHNESS, 2.5, EntityAttributeModifier.Operation.ADD_VALUE),
            computeAttributeEntry(EntityAttributes.MOVEMENT_SPEED, -0.15000007945819008, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE)
        ),
        resolveSlotEntry("[★] Трапка", Items.NETHERITE_SCRAP, resolveDescriptionEntry("Каст: Нерушимая клетка")),
        resolveSlotEntry("[★] Явная пыль", Items.SUGAR, resolveDescriptionEntry("Каст: Световая вспышка")),
        resolveSlotEntry("[★] Снежок заморозка", Items.SNOWBALL, resolveDescriptionEntry("Каст: Ледяная сфера")),
        resolveSlotEntry("[★] Божья аура", Items.PHANTOM_MEMBRANE, resolveDescriptionEntry("Каст: Божественная аура")),
        resolveSlotEntry("[★] Дезориентация", Items.ENDER_EYE, resolveDescriptionEntry("Каст: Звуковая волна")),
        resolveSlotEntry("[★] Пласт", Items.DRIED_KELP, resolveDescriptionEntry("Каст: Нерушимая стена")),
        buildSlotEntry(
            "xxx Меч Крушителя xxx",
            Items.NETHERITE_SWORD,
            List.of(),
            List.of(computeEnchantmentEntry(enchantKey("k_n_o_c_k_b_a_c_k"), 0)),
            List.of(
                resolveDescriptionEntry("[★] Оригинальный предмет"),
                computeDescriptionEntry("Опытный", 3),
                computeDescriptionEntry("Вампиризм", 2),
                computeDescriptionEntry("Окисление", 2),
                computeDescriptionEntry("Яд", 3),
                computeDescriptionEntry("Детекция", 3)
            ),
            List.of(),
            List.of()
        ),
        resolveSlotEntry(
            "xxx Булава Крушителя xxx",
            Items.MACE,
            resolveDescriptionEntry("[★] Оригинальный предмет"),
            computeDescriptionEntry("Опытный", 3),
            computeDescriptionEntry("Вампиризм", 2),
            computeDescriptionEntry("Окисление", 2),
            computeDescriptionEntry("Яд", 3),
            computeDescriptionEntry("Детекция", 3)
        ),
        resolveSlotEntry(
            "xxx Трезубец Крушителя xxx",
            Items.TRIDENT,
            resolveDescriptionEntry("[★] Оригинальный предмет"),
            computeDescriptionEntry("Скаут", 3),
            computeDescriptionEntry("Ступор", 3),
            computeDescriptionEntry("Притяжение", 2),
            resolveDescriptionEntry("Возвращение"),
            resolveDescriptionEntry("Подрывник")
        ),
        resolveSlotEntry(
            "xxx Кирка Крушителя xxx",
            Items.NETHERITE_PICKAXE,
            resolveDescriptionEntry("[★] Оригинальный предмет"),
            computeDescriptionEntry("Бульдозер", 2),
            computeDescriptionEntry("Опытный", 3),
            resolveDescriptionEntry("Магнит"),
            resolveDescriptionEntry("Авто-Плавка"),
            resolveDescriptionEntry("Паутина"),
            resolveDescriptionEntry("Пингер")
        ),
        resolveSlotEntry("xxx Арбалет Крушителя xxx", Items.CROSSBOW, resolveDescriptionEntry("[★] Оригинальный предмет")),
        createSlotEntry(
            "xxx Шлем Крушителя xxx",
            Items.NETHERITE_HELMET,
            resolveEnchantmentEntry(enchantKey("p_r_o_t_e_c_t_i_o_n"), 5),
            resolveEnchantmentEntry(enchantKey("f_i_r_e__p_r_o_t_e_c_t_i_o_n"), 5),
            resolveEnchantmentEntry(enchantKey("b_l_a_s_t__p_r_o_t_e_c_t_i_o_n"), 5),
            resolveEnchantmentEntry(enchantKey("p_r_o_j_e_c_t_i_l_e__p_r_o_t_e_c_t_i_o_n"), 5),
            resolveEnchantmentEntry(enchantKey("u_n_b_r_e_a_k_i_n_g"), 5),
            resolveEnchantmentEntry(enchantKey("m_e_n_d_i_n_g"), 1),
            resolveEnchantmentEntry(enchantKey("a_q_u_a__a_f_f_i_n_i_t_y"), 1),
            resolveEnchantmentEntry(enchantKey("r_e_s_p_i_r_a_t_i_o_n"), 3),
            computeEnchantmentEntry(enchantKey("t_h_o_r_n_s"), 0)
        ),
        createSlotEntry(
            "xxx Нагрудник Крушителя xxx",
            Items.NETHERITE_CHESTPLATE,
            resolveEnchantmentEntry(enchantKey("p_r_o_t_e_c_t_i_o_n"), 5),
            resolveEnchantmentEntry(enchantKey("f_i_r_e__p_r_o_t_e_c_t_i_o_n"), 5),
            resolveEnchantmentEntry(enchantKey("b_l_a_s_t__p_r_o_t_e_c_t_i_o_n"), 5),
            resolveEnchantmentEntry(enchantKey("p_r_o_j_e_c_t_i_l_e__p_r_o_t_e_c_t_i_o_n"), 5),
            resolveEnchantmentEntry(enchantKey("u_n_b_r_e_a_k_i_n_g"), 5),
            resolveEnchantmentEntry(enchantKey("m_e_n_d_i_n_g"), 1),
            computeEnchantmentEntry(enchantKey("t_h_o_r_n_s"), 0)
        ),
        createSlotEntry(
            "xxx Поножи Крушителя xxx",
            Items.NETHERITE_LEGGINGS,
            resolveEnchantmentEntry(enchantKey("p_r_o_t_e_c_t_i_o_n"), 5),
            resolveEnchantmentEntry(enchantKey("f_i_r_e__p_r_o_t_e_c_t_i_o_n"), 5),
            resolveEnchantmentEntry(enchantKey("b_l_a_s_t__p_r_o_t_e_c_t_i_o_n"), 5),
            resolveEnchantmentEntry(enchantKey("p_r_o_j_e_c_t_i_l_e__p_r_o_t_e_c_t_i_o_n"), 5),
            resolveEnchantmentEntry(enchantKey("u_n_b_r_e_a_k_i_n_g"), 5),
            resolveEnchantmentEntry(enchantKey("m_e_n_d_i_n_g"), 1),
            computeEnchantmentEntry(enchantKey("t_h_o_r_n_s"), 0)
        ),
        createSlotEntry(
            "xxx Ботинки Крушителя xxx",
            Items.NETHERITE_BOOTS,
            resolveEnchantmentEntry(enchantKey("p_r_o_t_e_c_t_i_o_n"), 5),
            resolveEnchantmentEntry(enchantKey("f_i_r_e__p_r_o_t_e_c_t_i_o_n"), 5),
            resolveEnchantmentEntry(enchantKey("b_l_a_s_t__p_r_o_t_e_c_t_i_o_n"), 5),
            resolveEnchantmentEntry(enchantKey("p_r_o_j_e_c_t_i_l_e__p_r_o_t_e_c_t_i_o_n"), 5),
            resolveEnchantmentEntry(enchantKey("u_n_b_r_e_a_k_i_n_g"), 5),
            resolveEnchantmentEntry(enchantKey("m_e_n_d_i_n_g"), 1),
            resolveEnchantmentEntry(enchantKey("f_e_a_t_h_e_r__f_a_l_l_i_n_g"), 4),
            resolveEnchantmentEntry(enchantKey("s_o_u_l__s_p_e_e_d"), 3),
            resolveEnchantmentEntry(enchantKey("d_e_p_t_h__s_t_r_i_d_e_r"), 3),
            computeEnchantmentEntry(enchantKey("t_h_o_r_n_s"), 0)
        ),
        resolveSlotEntry("[★] Отмычка к Сферам", Items.TRIPWIRE_HOOK, resolveDescriptionEntry("С Сферами")),
        resolveSlotEntry("[★] Божье касание", Items.GOLDEN_PICKAXE, resolveDescriptionEntry("Может добыть спавнер")),
        resolveSlotEntry("[★] Мощный удар", Items.GOLDEN_PICKAXE, resolveDescriptionEntry("Может разрушить бедрок")),
        resolveSlotEntry("Обычный мист", Items.CAMPFIRE, resolveDescriptionEntry("Уровень лута: Обычный")),
        resolveSlotEntry("Богатый мист", Items.CAMPFIRE, resolveDescriptionEntry("Уровень лута: Богатый")),
        resolveSlotEntry("Легендарный мист", Items.SOUL_CAMPFIRE, resolveDescriptionEntry("Уровень лута: Легендарный")),
        resolveSlotEntry("[★] Неизбежный скин", Items.PAPER, resolveDescriptionEntry("получаете Неизбежный скин")),
        resolveSlotEntry("[★] Драконий скин", Items.PAPER, resolveDescriptionEntry("получаете Драконий скин")),
        resolveSlotEntry("[★] Прогрузчик чанков [1x1]", Items.STRUCTURE_BLOCK, resolveDescriptionEntry("прогружаемой области (1x1)")),
        resolveSlotEntry("[★] Прогрузчик чанков [3x3]", Items.STRUCTURE_BLOCK, resolveDescriptionEntry("прогружаемой области (3x3)")),
        resolveSlotEntry("[★] Прогрузчик чанков [5x5]", Items.STRUCTURE_BLOCK, resolveDescriptionEntry("прогружаемой области (5x5)")),
        resolveSlotEntry("[★] Регион 25x25", Items.CHAIN_COMMAND_BLOCK, resolveDescriptionEntry("Размер: 25x25 блоков")),
        resolveSlotEntry("[★] Аирдроп", Items.REDSTONE_TORCH, resolveDescriptionEntry("призыва Аирдропа")),
        resolveSlotEntry("[★] Блок дамагер", Items.JIGSAW, resolveDescriptionEntry("Каст: Нанесение урона")),
        resolveSlotEntry("[⚡] Модификатор полёта", Items.FEATHER, resolveDescriptionEntry("Доступ к /fly")),
        resolveSlotEntry("[⚡] Модификатор починки", Items.AMETHYST_SHARD, resolveDescriptionEntry("Доступ к /fix")),
        resolveSlotEntry("[★] Ключ от кейса с Привилегиями", Items.TRIAL_KEY, resolveDescriptionEntry("Открывает: Кейс с Привилегиями")),
        resolveSlotEntry("[★] Ключ от кейса с Токенами", Items.TRIAL_KEY, resolveDescriptionEntry("Открывает: Кейс с Токенами")),
        resolveSlotEntry("[★] Вайт", Items.TNT, resolveDescriptionEntry("в 10 раз сильнее обычного"), computeDescriptionEntry("способен взорвать обсидиан")),
        resolveSlotEntry("[★] Блэк", Items.TNT, resolveDescriptionEntry("способен взорвать обсидиан")),
        findSlotEntry(
            "Кровавая стрела",
            Items.TIPPED_ARROW,
            computeTimingEntry(StatusEffects.WEAKNESS, 3, 60),
            computeTimingEntry(StatusEffects.BLINDNESS, 1, 40),
            computeTimingEntry(StatusEffects.MINING_FATIGUE, 1, 40),
            computeTimingEntry(StatusEffects.NAUSEA, 1, 100)
        ),
        findSlotEntry("Стрела обледенения", Items.TIPPED_ARROW, computeTimingEntry(StatusEffects.SLOWNESS, 10, 100), computeTimingEntry(StatusEffects.MINING_FATIGUE, 3, 40)),
        findSlotEntry(
            "Мучительная стрела", Items.TIPPED_ARROW, computeTimingEntry(StatusEffects.SLOWNESS, 3, 100), computeTimingEntry(StatusEffects.WITHER, 3, 100), computeTimingEntry(StatusEffects.POISON, 3, 100)
        ),
        parseSlotEntry("Золотое яблоко", Items.GOLDEN_APPLE),
        parseSlotEntry("Чарка", Items.ENCHANTED_GOLDEN_APPLE),
        parseSlotEntry("Спавнер", Items.SPAWNER),
        parseSlotEntry("Изумрудная руда", Items.EMERALD_ORE),
        parseSlotEntry("Голова дракона", Items.DRAGON_HEAD),
        parseSlotEntry("Яйцо дракона", Items.DRAGON_EGG),
        parseSlotEntry("Элитры", Items.ELYTRA),
        parseSlotEntry("Маяк", Items.BEACON),
        parseSlotEntry("Яйцо призыва крестьянина", Items.VILLAGER_SPAWN_EGG),
        parseSlotEntry("Яйцо призыва эндермена", Items.ENDERMAN_SPAWN_EGG),
        parseSlotEntry("Отделка незеритовая", Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE),
        parseSlotEntry("Алмаз", Items.DIAMOND),
        parseSlotEntry("Звезда Незера", Items.NETHER_STAR),
        parseSlotEntry("Древние обломки", Items.ANCIENT_DEBRIS),
        parseSlotEntry("Незеритовый слиток", Items.NETHERITE_INGOT)
    );


    private static TimingEntry computeTimingEntry(RegistryEntry<StatusEffect> holder, int count, int index) {
        return new TimingEntry(holder, count, index);
    }

    private static DescriptionEntry resolveDescriptionEntry(String text) {
        return new DescriptionEntry(text, 0, false);
    }

    private static AttributeEntry computeAttributeEntry(RegistryEntry<EntityAttribute> holder, double value, EntityAttributeModifier.Operation original) {
        return new AttributeEntry(holder, value, original);
    }

    private static SlotEntry resolveSlotEntry(String text, Item item, DescriptionEntry... descriptionEntrys) {
        return buildSlotEntry(text, item, List.of(), List.of(), List.of(descriptionEntrys), List.of(), List.of());
    }

    private static int parseCount(String text) {
        if (text != null && !text.isBlank()) {
            String otherText = resolveText(text);
            String[] texts = new String[]{"i", "ii", "iii", "iv", "v", "vi", "vii", "viii", "ix", "x"};
            for (int i = texts.length - 1; i >= 0; i--) {
                if (otherText.contains(texts[i])) {
                    return i + 1;
                }
            }
            String nextText = otherText.replaceAll("[^0-9]", "");
            if (!nextText.isEmpty()) {
                int count = Integer.parseInt(nextText);
                if (count >= 1 && count <= 10) {
                    return count;
                }
            }
            return 0;
        } else {
            return 0;
        }
    }

    private static EnchantmentEntry computeEnchantmentEntry(RegistryKey<Enchantment> resourceKey, int count) {
        return new EnchantmentEntry(resourceKey, count, true);
    }

    private static DescriptionEntry computeDescriptionEntry(String text) {
        return new DescriptionEntry(text, 0, true);
    }

    private KastNerushimayaKletkaTracker() {
    }

    private static String findText(String text) {
        return text.replaceAll("\\[\\d+x\\d+]", "")
            .replace("⚡", "")
            .replace("xxx", "")
            .replace("[", "")
            .replace("]", "")
            .replace("★", "")
            .replaceAll("§.", "")
            .toLowerCase(Locale.ROOT)
            .replaceAll("\\s+", "")
            .trim();
    }

    private static SlotEntry createSlotEntry(String text, Item item, EnchantmentEntry... enchantmentEntrys) {
        return buildSlotEntry(text, item, List.of(), List.of(enchantmentEntrys), List.of(), List.of(), List.of());
    }

    private static SlotEntry parseSlotEntry(String text, Item item) {
        return buildSlotEntry(text, item, List.of(), List.of(), List.of(), List.of(), List.of());
    }

    private static SlotEntry buildSlotEntry(
        String text,
        Item item,
        List<AttributeEntry> attributeEntryList,
        List<EnchantmentEntry> list,
        List<DescriptionEntry> otherList,
        List<ValueEntry> valueEntryList,
        List<TimingEntry> timingEntryList
    ) {
        return new SlotEntry(text, item, attributeEntryList, list, otherList, valueEntryList, timingEntryList);
    }

    private static DescriptionEntry computeDescriptionEntry(String text, int count) {
        return new DescriptionEntry(text, count, false);
    }

    private static EnchantmentEntry resolveEnchantmentEntry(RegistryKey<Enchantment> resourceKey, int count) {
        return new EnchantmentEntry(resourceKey, count, false);
    }

    private static SlotEntry findSlotEntry(String text, Item item, TimingEntry... timingEntrys) {
        return buildSlotEntry(text, item, List.of(), List.of(), List.of(), List.of(), List.of(timingEntrys));
    }

    public static SlotEntry loadSlotEntry(ItemStack stack) {
        for (SlotEntry slotEntry : SLOT_ENTRY_LIST) {
            if (slotEntry.matches(stack)) {
                return slotEntry;
            }
        }
        if (!stack.contains(DataComponentTypes.CUSTOM_NAME)) {
            return null;
        }
        String text = findText(stack.getName().getString());
        for (SlotEntry otherSlotEntry : SLOT_ENTRY_LIST) {
            if (stack.isOf(otherSlotEntry.item()) && findText(otherSlotEntry.name()).equals(text)) {
                return otherSlotEntry;
            }
        }
        return null;
    }

    private static SlotEntry formatSlotEntry(String text, Item item, AttributeEntry... attributeEntrys) {
        return buildSlotEntry(text, item, List.of(attributeEntrys), List.of(), List.of(), List.of(), List.of());
    }

    private static String resolveText(String text) {
        return text.replaceAll("§.", "").toLowerCase(Locale.ROOT).replaceAll("\\s+", "").trim();
    }

    private record EnchantmentEntry(RegistryKey<Enchantment> enchantment, int level, boolean denied) {
        boolean matches(ItemStack stack) {
            RegistryEntry<Enchantment> reference = MinecraftClient.getInstance().world.getRegistryManager()
                .getOrThrow(RegistryKeys.ENCHANTMENT).getOrThrow(this.enchantment);
            ItemEnchantmentsComponent itemEnchantments = stack.getOrDefault(DataComponentTypes.ENCHANTMENTS, ItemEnchantmentsComponent.DEFAULT);
            int count = itemEnchantments.getLevel(reference);
            int index = this.level == 0 ? 1 : this.level;
            return this.denied ? count < index : !itemEnchantments.isEmpty() && count >= index;
        }
    }

    public record SlotEntry(
        String name,
        Item item,
        List<AttributeEntry> attributes,
        List<EnchantmentEntry> enchantments,
        List<DescriptionEntry> descriptions,
        List<ValueEntry> nbt,
        List<TimingEntry> potions
    ) {
        public ItemStack stack() {
            ItemStack stack = new ItemStack(this.item);
            if (this.potions.isEmpty()) {
                return stack;
            }
            Optional<Integer> opt = switch (this.name) {
                case "[★] Хлопушка" -> Optional.of(16711680);
                case "[★] Святая вода" -> Optional.of(16777215);
                case "[★] Зелье Гнева" -> Optional.of(10040115);
                case "[★] Зелье Палладина" -> Optional.of(65535);
                case "[★] Зелье Ассасина" -> Optional.of(3355443);
                case "[★] Зелье Радиации" -> Optional.of(3329330);
                case "[★] Снотворное" -> Optional.of(4737096);
                default -> Optional.empty();
            };
            List<StatusEffectInstance> list = this.potions.stream().map(timingEntry -> new StatusEffectInstance(timingEntry.effect(), timingEntry.duration(), timingEntry.level() - 1)).toList();
            stack.set(DataComponentTypes.POTION_CONTENTS, new PotionContentsComponent(Optional.empty(), opt, list, Optional.empty()));
            return stack;
        }

        public boolean matches(ItemStack stack) {
            if (!stack.isOf(this.item)) {
                return false;
            }
            for (AttributeEntry attributeEntry : this.attributes) {
                if (!attributeEntry.matches(stack)) {
                    return false;
                }
            }
            for (EnchantmentEntry enchantmentEntry : this.enchantments) {
                if (!enchantmentEntry.matches(stack)) {
                    return false;
                }
            }
            for (DescriptionEntry descriptionEntry : this.descriptions) {
                if (!descriptionEntry.matches(stack)) {
                    return false;
                }
            }
            for (ValueEntry valueEntry : this.nbt) {
                if (!valueEntry.matches(stack)) {
                    return false;
                }
            }
            for (TimingEntry timingEntry : this.potions) {
                if (!timingEntry.matches(stack)) {
                    return false;
                }
            }
            return true;
        }
    }

    private record AttributeEntry(RegistryEntry<EntityAttribute> attribute, double amount, EntityAttributeModifier.Operation operation) {
        boolean matches(ItemStack stack) {
            AttributeModifiersComponent itemAttributeModifiers = stack.getOrDefault(DataComponentTypes.ATTRIBUTE_MODIFIERS, AttributeModifiersComponent.DEFAULT);
            for (AttributeModifiersComponent.Entry entry : itemAttributeModifiers.modifiers()) {
                if (entry.attribute().equals(this.attribute)
                    && Math.abs(entry.modifier().value() - this.amount) < 9.9999942618434E-4
                    && entry.modifier().operation() == this.operation) {
                    return true;
                }
            }
            return false;
        }
    }

    private record TimingEntry(RegistryEntry<StatusEffect> effect, int level, int duration) {
        boolean matches(ItemStack stack) {
            PotionContentsComponent potionContents = stack.get(DataComponentTypes.POTION_CONTENTS);
            return potionContents == null
                ? false
                : StreamSupport.stream(potionContents.getEffects().spliterator(), false)
                    .anyMatch(mobEffectInstance -> mobEffectInstance.getEffectType().equals(this.effect) && mobEffectInstance.getAmplifier() + 1 == this.level && mobEffectInstance.getDuration() >= this.duration);
        }
    }

    private record ValueEntry(String value) {
        boolean matches(ItemStack stack) {
            if (MinecraftClient.getInstance().world == null) {
                return false;
            }
            var tag = ItemStack.CODEC
                .encodeStart(MinecraftClient.getInstance().world.getRegistryManager().getOps(JsonOps.INSTANCE), stack)
                .result()
                .orElse(null);
            return tag != null && KastNerushimayaKletkaTracker.resolveText(tag.toString()).contains(KastNerushimayaKletkaTracker.resolveText(this.value));
        }
    }

    private record DescriptionEntry(String description, int level, boolean denied) {
        boolean matches(ItemStack stack) {
            String text = stack.getTooltip(net.minecraft.item.Item.TooltipContext.DEFAULT, MinecraftClient.getInstance().player, TooltipType.BASIC)
                .stream()
                .skip(1L)
                .map(otherText -> KastNerushimayaKletkaTracker.resolveText(otherText.getString()))
                .collect(Collectors.joining(""));
            String nextText = KastNerushimayaKletkaTracker.resolveText(this.description);
            if (this.denied) {
                return !text.contains(nextText);
            }
            if (!text.contains(nextText)) {
                return false;
            }
            if (this.level == 0) {
                return true;
            }
            String prevText = text.substring(text.indexOf(nextText) + nextText.length()).trim();
            int count = prevText.indexOf(32);
            int index = prevText.isEmpty() ? 0 : KastNerushimayaKletkaTracker.parseCount(count > 0 ? prevText.substring(0, count) : prevText);
            return Math.max(1, index) >= this.level;
        }
    }
}
