package realclient.module.impl.misc;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.block.BlockState;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.component.type.ProfileComponent;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Yarn port of Dimasik AuctionWidget (verbatim parsing/tables):
 * price parsing (млн/тыс, $/Цена), seller lore extraction, item-spec matching
 * (enchantments/attributes), FunTime sphere/head texture table.
 * Source enchantment ResourceKeys are resolved by registry path at runtime.
 */
public final class AuctionWidget {
    private static final Pattern PRODAVETS_S = Pattern.compile("Продавец:\\s*(.+)");
    private static final Pattern I_AFK = Pattern.compile("(?i)§[0-9A-FK-OR]");
    private static final Pattern IUPODOZHDITE_SD = Pattern.compile("(?iu)подождите\\s+(\\d+)\\s*сек");
    private static final Map<String, String> MAP = new HashMap<>();
    private static final Map<String, ItemStack> MAP_VALUE = new HashMap<>();
    private static final Map<String, Item> MAP_STATE = new HashMap<>();
    private static final Map<String, SlotEntry> MAP_DATA = new HashMap<>();
    private static final Map<String, ItemSpec> MAP_REF = new HashMap<>();

    private static RegistryKey<net.minecraft.enchantment.Enchantment> enchantKey(String path) {
        return RegistryKey.of(RegistryKeys.ENCHANTMENT, Identifier.ofVanilla(path));
    }

    public static long parse(String text) {
        if (text == null) {
            return 0L;
        }
        String otherText = text.replace('\u00a0', ' ').toLowerCase(Locale.ROOT).trim();
        long time = 1L;
        if (otherText.contains("млн") || otherText.endsWith("m") || otherText.endsWith("м")) {
            time = 1000000L;
        } else if (otherText.contains("тыс") || otherText.endsWith("k") || otherText.endsWith("к")) {
            time = 1000L;
        }
        String nextText = otherText.replaceAll("[^0-9]", "");
        if (nextText.isEmpty()) {
            return 0L;
        }
        try {
            return Math.multiplyExact(Long.parseLong(nextText), time);
        } catch (ArithmeticException | NumberFormatException ex) {
            return 0L;
        }
    }

    public static String buildText(String text) {
        return text == null
            ? ""
            : text.replaceAll("(?i)§.", "")
                .replaceAll("(?i)&.", "")
                .replaceAll("\\[[^\\]]*]", " ")
                .replaceAll("[★✦✧✪✫✬✭✮✯✰❄☃⚒☠❤❣♕♛♜♞♟]", " ")
                .replace("xxx", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    public static boolean isValidText(String text, ItemStack stack) {
        SlotEntry slotEntry = MAP_DATA.get(text);
        if (slotEntry == null) {
            return true;
        }
        if (stack != null && !stack.isEmpty() && stack.isOf(slotEntry.item())) {
            if (slotEntry.needGlint() && !stack.contains(DataComponentTypes.ENCHANTMENTS) && !Boolean.TRUE.equals(stack.get(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE))) {
                return false;
            }
            for (int i = 0; i < slotEntry.enchants().length; i++) {
                if (calculateItemStack(stack, slotEntry.enchants()[i]) < slotEntry.levels()[i]) {
                    return false;
                }
            }
            return true;
        } else {
            return false;
        }
    }

    public static long parseItemStack(ItemStack stack) {
        if (stack != null && !stack.isEmpty()) {
            LoreComponent itemLore = stack.get(DataComponentTypes.LORE);
            if (itemLore == null) {
                return 0L;
            }
            for (Text text : itemLore.lines()) {
                String otherText = text.getString();
                if (otherText.contains("$") || otherText.contains("Цена")) {
                    String nextText = otherText.replaceAll("[^0-9]", "");
                    if (!nextText.isEmpty()) {
                        try {
                            return Long.parseLong(nextText);
                        } catch (NumberFormatException ex) {
                            return 0L;
                        }
                    }
                }
            }
            return 0L;
        } else {
            return 0L;
        }
    }

    private static boolean isStackValid(ItemStack stack) {
        return stack.get(DataComponentTypes.LORE) != null || stack.get(DataComponentTypes.CUSTOM_DATA) != null;
    }

    public static boolean isTextValid(String text, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (MAP_DATA.containsKey(text)) {
            return isValidText(text, stack);
        }
        ItemSpec itemSpec = MAP_REF.get(text);
        return itemSpec != null ? isItemSpecValid(itemSpec, stack) : isStackValid(stack);
    }

    public static long computeTime(long time, int count) {
        double value = count / 100.0;
        long otherTime = (long) (time * value);
        return Math.max(1L, time - otherTime);
    }

    private static boolean isItemSpecValid(ItemSpec itemSpec, ItemStack stack) {
        if (!stack.isOf(itemSpec.item())) {
            return false;
        }
        AttributeModifiersComponent mods = stack.get(DataComponentTypes.ATTRIBUTE_MODIFIERS);
        if (mods == null) {
            return itemSpec.attributes().length == 0;
        }
        Map<RegistryEntry<EntityAttribute>, Double> map = new HashMap<>();
        int count = 0;
        for (AttributeModifiersComponent.Entry entry : mods.modifiers()) {
            count++;
            map.put(entry.attribute(), entry.modifier().value());
        }
        if (count == itemSpec.attributes().length && map.size() == itemSpec.attributes().length) {
            for (int i = 0; i < itemSpec.attributes().length; i++) {
                Double value = map.get(itemSpec.attributes()[i]);
                if (value == null || Math.abs(value - itemSpec.values()[i]) > 1.0E-4) {
                    return false;
                }
            }
            return true;
        } else {
            return false;
        }
    }

    public static boolean isTextValid(String text) {
        if (text == null) {
            return false;
        }
        String otherText = text.replaceAll("(?i)§.", "").replace('\u00a0', ' ').replace('：', ':').replaceAll("\\s*:\\s*", ":").trim().toLowerCase(Locale.ROOT);
        return otherText.contains("аукцион")
            || otherText.contains("auction")
            || otherText.contains("поиск:")
            || otherText.contains("search:")
            || otherText.contains("п:")
            || otherText.contains("漢:")
            || otherText.contains("ð\u009f")
            || otherText.contains("ð\u009f");
    }

    public static List<BlockTarget> resolveItems(PlaySoundS2CPacket packet) {
        ArrayList<BlockTarget> list = new ArrayList<>(2);
        if (packet == null) {
            return list;
        }
        String text = resolveText(packet);
        float value = packet.getVolume();
        float delta = packet.getPitch();
        net.minecraft.util.math.Vec3d vec = net.minecraft.util.math.Vec3d.ofCenter(net.minecraft.util.math.BlockPos.ofFloored(packet.getX(), packet.getY(), packet.getZ()).up());
        if (text.contains("minecraft:block.anvil.place") && (value == 0.5F || value == 0.7F) && (delta == 1.1F || delta == 0.5F)) {
            list.add(new BlockTarget(Items.DRIED_KELP, vec, 20000L));
        }
        if ((text.contains("minecraft:entity.wither.break_block") || text.contains("minecraft:block.anvil.place")) && value == 0.7F
            || value == 0.2F && delta == 1.0F) {
            list.add(new BlockTarget(Items.NETHERITE_SCRAP, vec, 15000L));
        }
        return list;
    }

    public static String createText(String text) {
        return MAP.get(text);
    }

    private AuctionWidget() {
    }

    public static String findText(ItemStack stack) {
        if (stack != null && !stack.isEmpty()) {
            LoreComponent itemLore = stack.get(DataComponentTypes.LORE);
            if (itemLore == null) {
                return null;
            }
            for (Text text : itemLore.lines()) {
                String otherText = I_AFK.matcher(text.getString()).replaceAll("");
                Matcher matcher = PRODAVETS_S.matcher(otherText);
                if (matcher.find()) {
                    return matcher.group(1).trim();
                }
            }
            return null;
        } else {
            return null;
        }
    }

    public static ItemStack resolveItemStack(String text) {
        ItemStack stack = createStack(text);
        if (stack != null) {
            return stack.copy();
        }
        Item item = MAP_STATE.get(text);
        return item == null ? null : new ItemStack(item);
    }

    private static String resolveText(PlaySoundS2CPacket packet) {
        Identifier id = packet.getSound().value().id();
        return id == null ? "" : id.toString();
    }

    private static int calculateItemStack(ItemStack stack, RegistryKey<net.minecraft.enchantment.Enchantment> resourceKey) {
        ItemEnchantmentsComponent itemEnchantments = stack.get(DataComponentTypes.ENCHANTMENTS);
        if (itemEnchantments == null) {
            return 0;
        }
        for (it.unimi.dsi.fastutil.objects.Object2IntMap.Entry<RegistryEntry<net.minecraft.enchantment.Enchantment>> entry : itemEnchantments.getEnchantmentEntries()) {
            if (entry.getKey().matchesKey(resourceKey)) {
                return entry.getIntValue();
            }
        }
        return 0;
    }

    private static void updateText(String text, Item item, Object... objs) {
        RegistryKey[] resourceKeys = new RegistryKey[objs.length / 2];
        int[] ints = new int[objs.length / 2];
        for (int i = 0; i < objs.length; i += 2) {
            resourceKeys[i / 2] = (RegistryKey) objs[i];
            ints[i / 2] = (Integer) objs[i + 1];
        }
        MAP_DATA.put(text, new SlotEntry(item, resourceKeys, ints, false));
    }

    public static ItemStack createStack(String text) {
        if (text == null) {
            return null;
        } else if (MAP_VALUE.containsKey(text)) {
            return MAP_VALUE.get(text);
        } else {
            String otherText = MAP.get(text);
            if (otherText == null) {
                MAP_VALUE.put(text, null);
                return null;
            } else {
                ItemStack stack = new ItemStack(Items.PLAYER_HEAD);
                com.google.common.collect.ArrayListMultimap<String, Property> arrayListMultimap = com.google.common.collect.ArrayListMultimap.create();
                arrayListMultimap.put("textures", new Property("textures", otherText));
                GameProfile gameProfile = new GameProfile(UUID.randomUUID(), "FunTimeHead", new PropertyMap(arrayListMultimap));
                stack.set(DataComponentTypes.PROFILE, ProfileComponent.ofStatic(gameProfile));
                MAP_VALUE.put(text, stack);
                return stack;
            }
        }
    }

    private static void processText(String text, Item item) {
        MAP_DATA.put(text, new SlotEntry(item, new RegistryKey[0], new int[0], true));
    }

    public static long parseTime(String text) {
        if (text == null) {
            return -1L;
        }
        String otherText = "Вы успешно купили ";
        String nextText = " за ";
        int count = text.indexOf(otherText);
        int index = text.indexOf(nextText);
        if (count != -1 && index != -1) {
            String prevText = text.substring(index + nextText.length()).replaceAll("[^\\d]", "").trim();
            if (prevText.isEmpty()) {
                return -1L;
            }
            try {
                return Long.parseLong(prevText);
            } catch (NumberFormatException ex) {
                return -1L;
            }
        } else {
            return -1L;
        }
    }

    public static long parseText(String text) {
        if (text == null) {
            return -1L;
        }
        Matcher matcher = IUPODOZHDITE_SD.matcher(I_AFK.matcher(text).replaceAll(""));
        if (!matcher.find()) {
            return -1L;
        }
        try {
            return Long.parseLong(matcher.group(1));
        } catch (NumberFormatException ex) {
            return -1L;
        }
    }

    private static void handleText(String text, Item item, Object... objs) {
        RegistryEntry[] holders = new RegistryEntry[objs.length / 2];
        double[] doubles = new double[objs.length / 2];
        for (int i = 0; i < objs.length; i += 2) {
            holders[i / 2] = (RegistryEntry) objs[i];
            doubles[i / 2] = ((Number) objs[i + 1]).doubleValue();
        }
        MAP_REF.put(text, new ItemSpec(item, holders, doubles));
    }

    static {
        MAP.put(
            "Сфера Хаоса",
            "ewogICJ0aW1lc3RhbXAiIDogMTc1MDI3ODY0MTkwMCwKICAicHJvZmlsZUlkIiA6ICIxNzRjZmRiNGEzY2I0M2I1YmZjZGU0MjRjM2JiMmM2ZSIsCiAgInByb2ZpbGVOYW1lIiA6ICJtYXJhZWwxOCIsCiAgInNpZ25hdHVyZVJlcXVpcmVkIiA6IHRydWUsCiAgInRleHR1cmVzIiA6IHsKICAgICJTS0lOIiA6IHsKICAgICAgInVybCIgOiAiaHR0cDovL3RleHR1cmVzLm1pbmVjcmFmdC5uZXQvdGV4dHVyZS9lN2E3YWU3Y2RjZjYxNmU4YjdhNDIyMWE2MjFiMjQzNTc1M2M2MGVkNmEyNThlYTA2MGRhZTMwMDJmZmU5ZTI4IiwKICAgICAgIm1ldGFkYXRhIiA6IHsKICAgICAgICAibW9kZWwiIDogInNsaW0iCiAgICAgIH0KICAgIH0KICB9Cn0="
        );
        MAP.put(
            "Сфера Титана",
            "ewogICJ0aW1lc3RhbXAiIDogMTc1MDM1NDQ1NTE5MiwKICAicHJvZmlsZUlkIiA6ICJkOTcwYzEzZTM4YWI0NzlhOTY1OGM1ZDQ1MjZkMTM0YiIsCiAgInByb2ZpbGVOYW1lIiA6ICJDcmltcHlMYWNlODUxMjciLAogICJzaWduYXR1cmVSZXF1aXJlZCIgOiB0cnVlLAogICJ0ZXh0dXJlcyIgOiB7CiAgICAiU0tJTiIgOiB7CiAgICAgICJ1cmwiIDogImh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvODFlOTY5ODQ1OGI3ODQxYzk2YWU0ZjI0ZWM4NGFlMDE3MjQxMDA2NDFjNTY0ZTJhN2IxODVmNDA2ZThlZDIzIiwKICAgICAgIm1ldGFkYXRhIiA6IHsKICAgICAgICAibW9kZWwiIDogInNsaW0iCiAgICAgIH0KICAgIH0KICB9Cn0="
        );
        MAP.put(
            "Сфера Ареса",
            "ewogICJ0aW1lc3RhbXAiIDogMTc1MDM0Mzc3NDI1NSwKICAicHJvZmlsZUlkIiA6ICJhZWNkODIxZTQyYzE0ZDJlOThmNTA1OTg1MWI5OWMzNyIsCiAgInByb2ZpbGVOYW1lIiA6ICJqdXNhbXUiLAogICJzaWduYXR1cmVSZXF1aXJlZCIgOiB0cnVlLAogICJ0ZXh0dXJlcyIgOiB7CiAgICAiU0tJTiIgOiB7CiAgICAgICJ1cmwiIDogImh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvYzE2YWRjNmJhZmNiNTdmZDcwN2RlZTdkZDZhNzM2ZmUxMjY3MTFkNTNhMWZkNmNlNzg5ZGE0MWIzYmUxM2YyYSIsCiAgICAgICJtZXRhZGF0YSIgOiB7CiAgICAgICAgIm1vZGVsIiA6ICJzbGltIgogICAgICB9CiAgICB9CiAgfQp9"
        );
        MAP.put(
            "Сфера Бестии",
            "ewogICJ0aW1lc3RhbXAiIDogMTc1MDM0MzgzNDkzMCwKICAicHJvZmlsZUlkIiA6ICI1MzUzNWIxN2M0ZDY0NWQ0YWUwY2U2ZjM4Zjk0NTFjYSIsCiAgInByb2ZpbGVOYW1lIiA6ICJVYml2aXMiLAogICJzaWduYXR1cmVSZXF1aXJlZCIgOiB0cnVlLAogICJ0ZXh0dXJlcyIgOiB7CiAgICAiU0tJTiIgOiB7CiAgICAgICJ1cmwiIDogImh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNTQxMWFjMTczODFiOWZjZTliYWIzYzcyYWZkYjdmMTk4NTcwZGFmNDczMmJkODExZDMxYzIyN2Q4MGZhMzliMSIsCiAgICAgICJtZXRhZGF0YSIgOiB7CiAgICAgICAgIm1vZGVsIiA6ICJzbGltIgogICAgICB9CiAgICB9CiAgfQp9"
        );
        MAP.put(
            "Сфера Гидры",
            "ewogICJ0aW1lc3RhbXAiIDogMTc1MDI3ODUzMjE4MywKICAicHJvZmlsZUlkIiA6ICI1OGZmZWI5NTMxNGQ0ODcwYTQwYjVjYjQyZDRlYTU5OCIsCiAgInByb2ZpbGVOYW1lIiA6ICJTa2luREJuZXQiLAogICJzaWduYXR1cmVSZXF1aXJlZCIgOiB0cnVlLAogICJ0ZXh0dXJlcyIgOiB7CiAgICAiU0tJTiIgOiB7CiAgICAgICJ1cmwiIDogImh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvM2UzYzExOGQ2OTZkOTEwZTU0ZGUwMmNhNGQ4MDc1NDNmOWIxOGMwMDhjOTgzOGQyZmY2OTM3NzYyMmZiMWQzMiIsCiAgICAgICJtZXRhZGF0YSIgOiB7CiAgICAgICAgIm1vZGVsIiA6ICJzbGltIgogICAgICB9CiAgICB9CiAgfQp9"
        );
        MAP.put(
            "Сфера Икара",
            "ewogICJ0aW1lc3RhbXAiIDogMTc1MDI3ODU4MjQ5MSwKICAicHJvZmlsZUlkIiA6ICJhZWNkODIxZTQyYzE0ZDJlOThmNTA1OTg1MWI5OWMzNyIsCiAgInByb2ZpbGVOYW1lIiA6ICJSb2RyaVgyMDc1IiwKICAic2lnbmF0dXJlUmVxdWlyZWQiIDogdHJ1ZSwKICAidGV4dHVyZXMiIDogewogICAgIlNLSU4iIDogewogICAgICAidXJsIiA6ICJodHRwOi8vdGV4dHVyZXMubWluZWNyYWZ0Lm5ldC90ZXh0dXJlL2M2ODAzZTZkNTY2N2EyZDYxMDYyOGJjM2IzMmY4NjNjZGE0OTVjNDY1NjE2ZGU2NTVjYjMyOTkzM2I2MWFmNzciLAogICAgICAibWV0YWRhdGEiIDogewogICAgICAgICJtb2RlbCIgOiAic2xpbSIKICAgICAgfQogICAgfQogIH0KfQ=="
        );
        MAP.put(
            "Сфера Эрида",
            "ewogICJ0aW1lc3RhbXAiIDogMTc1MDM0Mzg2MTE4NywKICAicHJvZmlsZUlkIiA6ICJlZGUyYzdhMGFjNjM0MTNiYjA5ZDNmMGJlZTllYzhlYyIsCiAgInByb2ZpbGVOYW1lIiA6ICJ0aGVEZXZKYWRlIiwKICAic2lnbmF0dXJlUmVxdWlyZWQiIDogdHJ1ZSwKICAidGV4dHVyZXMiIDogewogICAgIlNLSU4iIDogewogICAgICAidXJsIiA6ICJodHRwOi8vdGV4dHVyZXMubWluZWNyYWZ0Lm5ldC90ZXh0dXJlLzZlNGUyZjEwNDdmM2VjNmU5ZTQ1OTE4NDczOWUzM2I3YzFmYzYzYWQ4MjAyYmRhYjlmMDI0NTA4YWRkMjNlNWIiLAogICAgICAibWV0YWRhdGEiIDogewogICAgICAgICJtb2RlbCIgOiAic2xpbSIKICAgICAgfQogICAgfQogIH0KfQ=="
        );
        MAP.put(
            "Сфера Сатира",
            "ewogICJ0aW1lc3RhbXAiIDogMTc1MDI3ODYwODUyOCwKICAicHJvZmlsZUlkIiA6ICJkMTQ4NjFiM2UwZmM0Njk5OTFlMTcyNTllMzdiZjZhZCIsCiAgInByb2ZpbGVOYW1lIiA6ICJyYXhpdG9jbCIsCiAgInNpZ25hdHVyZVJlcXVpcmVkIiA6IHRydWUsCiAgInRleHR1cmVzIiA6IHsKICAgICJTS0lOIiA6IHsKICAgICAgInVybCIgOiAiaHR0cDovL3RleHR1cmVzLm1pbmVjcmFmdC5uZXQvdGV4dHVyZS83NzFhOWE0OThiNGZhNWVjNDkzNjJmOWJjODhlZGE0ZjUyYjA0ZGU0OWQ3NWFhM2NhMzMyYTFmZWExYWEwZTU3IiwKICAgICAgIm1ldGFkYXRhIiA6IHsKICAgICAgICAibW9kZWwiIDogInNsaW0iCiAgICAgIH0KICAgIH0KICB9Cn0="
        );
        MAP_STATE.put("Дезориентация", Items.ENDER_EYE);
        MAP_STATE.put("Явная Пыль", Items.SUGAR);
        MAP_STATE.put("Божья Аура", Items.PHANTOM_MEMBRANE);
        MAP_STATE.put("Трапка", Items.NETHERITE_SCRAP);
        MAP_STATE.put("Пласт", Items.DRIED_KELP);
        MAP_STATE.put("Снежок Заморозка", Items.SNOWBALL);
        MAP_STATE.put("Снотворное", Items.SPLASH_POTION);
        MAP_STATE.put("Святая Вода", Items.SPLASH_POTION);
        MAP_STATE.put("Хлопушка", Items.SPLASH_POTION);
        MAP_STATE.put("Зелье Ассасина", Items.SPLASH_POTION);
        MAP_STATE.put("Зелье Гнева", Items.SPLASH_POTION);
        MAP_STATE.put("Зелье Палладина", Items.SPLASH_POTION);
        MAP_STATE.put("Зелье Радиации", Items.SPLASH_POTION);
        MAP_STATE.put("Талисман Демона", Items.TOTEM_OF_UNDYING);
        MAP_STATE.put("Талисман Карателя", Items.TOTEM_OF_UNDYING);
        MAP_STATE.put("Талисман Крушителя", Items.TOTEM_OF_UNDYING);
        MAP_STATE.put("Талисман Мрака", Items.TOTEM_OF_UNDYING);
        MAP_STATE.put("Талисман Раздора", Items.TOTEM_OF_UNDYING);
        MAP_STATE.put("Талисман Сара", Items.TOTEM_OF_UNDYING);
        MAP_STATE.put("Талисман Сары", Items.TOTEM_OF_UNDYING);
        MAP_STATE.put("Талисман Тирана", Items.TOTEM_OF_UNDYING);
        MAP_STATE.put("Талисман Ярости", Items.TOTEM_OF_UNDYING);
        MAP_STATE.put("Божье Касание", Items.GOLDEN_PICKAXE);
        MAP_STATE.put("Блок дамагер", Items.JIGSAW);
        MAP_STATE.put("Мега Бульдозер", Items.NETHERITE_PICKAXE);
        MAP_STATE.put("Огненный Смерч", Items.FIRE_CHARGE);
        MAP_STATE.put("Проклятая Душа", Items.SOUL_LANTERN);
        MAP_STATE.put("Отмычка к Сферам", Items.TRIPWIRE_HOOK);
        MAP_STATE.put("Нерушимые Элитры", Items.ELYTRA);
        MAP_STATE.put("Маяк", Items.BEACON);
        MAP_STATE.put("Серебро", Items.IRON_NUGGET);
        MAP_STATE.put("Драконий Скин", Items.PAPER);
        MAP_STATE.put("Шлем Крушителя", Items.NETHERITE_HELMET);
        MAP_STATE.put("Нагрудник Крушителя", Items.NETHERITE_CHESTPLATE);
        MAP_STATE.put("Поножи Крушителя", Items.NETHERITE_LEGGINGS);
        MAP_STATE.put("Ботинки Крушителя", Items.NETHERITE_BOOTS);
        MAP_STATE.put("Меч Крушителя", Items.NETHERITE_SWORD);
        MAP_STATE.put("Кирка Крушителя", Items.NETHERITE_PICKAXE);
        MAP_STATE.put("Булава Крушителя", Items.MACE);
        MAP_STATE.put("Трезубец Крушителя", Items.TRIDENT);
        MAP_STATE.put("Лук Крушителя", Items.BOW);
        MAP_STATE.put("Арбалет Крушителя", Items.CROSSBOW);
        MAP_STATE.put("Удочка Крушителя", Items.FISHING_ROD);
        MAP_STATE.put("Элитры Крушителя", Items.ELYTRA);
        MAP_STATE.put("Опыт 15", Items.EXPERIENCE_BOTTLE);
        MAP_STATE.put("Опыт 30", Items.EXPERIENCE_BOTTLE);
        MAP_STATE.put("Опыт 45", Items.EXPERIENCE_BOTTLE);
        MAP_STATE.put("Опыт 50", Items.EXPERIENCE_BOTTLE);
        updateText(
            "Шлем Крушителя",
            Items.NETHERITE_HELMET,
            enchantKey("u_n_b_r_e_a_k_i_n_g"),
            5,
            enchantKey("m_e_n_d_i_n_g"),
            1,
            enchantKey("f_i_r_e__p_r_o_t_e_c_t_i_o_n"),
            5,
            enchantKey("p_r_o_j_e_c_t_i_l_e__p_r_o_t_e_c_t_i_o_n"),
            5,
            enchantKey("b_l_a_s_t__p_r_o_t_e_c_t_i_o_n"),
            5,
            enchantKey("a_q_u_a__a_f_f_i_n_i_t_y"),
            1,
            enchantKey("r_e_s_p_i_r_a_t_i_o_n"),
            3,
            enchantKey("p_r_o_t_e_c_t_i_o_n"),
            5
        );
        updateText(
            "Нагрудник Крушителя",
            Items.NETHERITE_CHESTPLATE,
            enchantKey("b_l_a_s_t__p_r_o_t_e_c_t_i_o_n"),
            5,
            enchantKey("m_e_n_d_i_n_g"),
            1,
            enchantKey("f_i_r_e__p_r_o_t_e_c_t_i_o_n"),
            5,
            enchantKey("p_r_o_j_e_c_t_i_l_e__p_r_o_t_e_c_t_i_o_n"),
            5,
            enchantKey("p_r_o_t_e_c_t_i_o_n"),
            5,
            enchantKey("u_n_b_r_e_a_k_i_n_g"),
            5
        );
        updateText(
            "Поножи Крушителя",
            Items.NETHERITE_LEGGINGS,
            enchantKey("b_l_a_s_t__p_r_o_t_e_c_t_i_o_n"),
            5,
            enchantKey("m_e_n_d_i_n_g"),
            1,
            enchantKey("f_i_r_e__p_r_o_t_e_c_t_i_o_n"),
            5,
            enchantKey("p_r_o_j_e_c_t_i_l_e__p_r_o_t_e_c_t_i_o_n"),
            5,
            enchantKey("p_r_o_t_e_c_t_i_o_n"),
            5,
            enchantKey("u_n_b_r_e_a_k_i_n_g"),
            5
        );
        updateText(
            "Ботинки Крушителя",
            Items.NETHERITE_BOOTS,
            enchantKey("m_e_n_d_i_n_g"),
            1,
            enchantKey("f_i_r_e__p_r_o_t_e_c_t_i_o_n"),
            5,
            enchantKey("d_e_p_t_h__s_t_r_i_d_e_r"),
            3,
            enchantKey("p_r_o_j_e_c_t_i_l_e__p_r_o_t_e_c_t_i_o_n"),
            5,
            enchantKey("f_e_a_t_h_e_r__f_a_l_l_i_n_g"),
            4,
            enchantKey("s_o_u_l__s_p_e_e_d"),
            3,
            enchantKey("b_l_a_s_t__p_r_o_t_e_c_t_i_o_n"),
            5,
            enchantKey("p_r_o_t_e_c_t_i_o_n"),
            5,
            enchantKey("u_n_b_r_e_a_k_i_n_g"),
            5
        );
        updateText(
            "Меч Крушителя",
            Items.NETHERITE_SWORD,
            enchantKey("u_n_b_r_e_a_k_i_n_g"),
            5,
            enchantKey("m_e_n_d_i_n_g"),
            1,
            enchantKey("s_m_i_t_e"),
            7,
            enchantKey("s_w_e_e_p_i_n_g__e_d_g_e"),
            3,
            enchantKey("f_i_r_e__a_s_p_e_c_t"),
            2,
            enchantKey("b_a_n_e__o_f__a_r_t_h_r_o_p_o_d_s"),
            7,
            enchantKey("s_h_a_r_p_n_e_s_s"),
            7,
            enchantKey("l_o_o_t_i_n_g"),
            5
        );
        updateText(
            "Кирка Крушителя",
            Items.NETHERITE_PICKAXE,
            enchantKey("u_n_b_r_e_a_k_i_n_g"),
            5,
            enchantKey("m_e_n_d_i_n_g"),
            1,
            enchantKey("e_f_f_i_c_i_e_n_c_y"),
            10,
            enchantKey("f_o_r_t_u_n_e"),
            5
        );
        updateText(
            "Булава Крушителя",
            Items.MACE,
            enchantKey("s_h_a_r_p_n_e_s_s"),
            7,
            enchantKey("s_m_i_t_e"),
            7,
            enchantKey("b_a_n_e__o_f__a_r_t_h_r_o_p_o_d_s"),
            7,
            enchantKey("d_e_n_s_i_t_y"),
            5,
            enchantKey("b_r_e_a_c_h"),
            3,
            enchantKey("s_w_e_e_p_i_n_g__e_d_g_e"),
            3,
            enchantKey("f_i_r_e__a_s_p_e_c_t"),
            2,
            enchantKey("l_o_o_t_i_n_g"),
            5,
            enchantKey("u_n_b_r_e_a_k_i_n_g"),
            5,
            enchantKey("m_e_n_d_i_n_g"),
            1
        );
        updateText(
            "Трезубец Крушителя",
            Items.TRIDENT,
            enchantKey("u_n_b_r_e_a_k_i_n_g"),
            5,
            enchantKey("m_e_n_d_i_n_g"),
            1,
            enchantKey("c_h_a_n_n_e_l_i_n_g"),
            1,
            enchantKey("f_i_r_e__a_s_p_e_c_t"),
            2,
            enchantKey("i_m_p_a_l_i_n_g"),
            5,
            enchantKey("s_h_a_r_p_n_e_s_s"),
            7,
            enchantKey("l_o_y_a_l_t_y"),
            3
        );
        updateText(
            "Арбалет Крушителя",
            Items.CROSSBOW,
            enchantKey("q_u_i_c_k__c_h_a_r_g_e"),
            3,
            enchantKey("m_e_n_d_i_n_g"),
            1,
            enchantKey("p_i_e_r_c_i_n_g"),
            5,
            enchantKey("u_n_b_r_e_a_k_i_n_g"),
            3,
            enchantKey("m_u_l_t_i_s_h_o_t"),
            1
        );
        processText("Лук Крушителя", Items.BOW);
        processText("Элитры Крушителя", Items.ELYTRA);
        processText("Удочка Крушителя", Items.FISHING_ROD);
        handleText(
            "Сфера Хаоса",
            Items.PLAYER_HEAD,
            EntityAttributes.ATTACK_DAMAGE,
            2.5,
            EntityAttributes.MOVEMENT_SPEED,
            0.07,
            EntityAttributes.ATTACK_SPEED,
            0.13,
            EntityAttributes.ARMOR,
            1.5,
            EntityAttributes.MAX_HEALTH,
            -4.0,
            EntityAttributes.GRAVITY,
            0.09
        );
        handleText("Сфера Титана", Items.PLAYER_HEAD, EntityAttributes.ARMOR, 2.5, EntityAttributes.ARMOR_TOUGHNESS, 2.5, EntityAttributes.MOVEMENT_SPEED, -0.15);
        handleText("Сфера Ареса", Items.PLAYER_HEAD, EntityAttributes.ATTACK_DAMAGE, 6.0, EntityAttributes.ARMOR, -2.0, EntityAttributes.MAX_HEALTH, -2.0);
        handleText(
            "Сфера Бестии", Items.PLAYER_HEAD, EntityAttributes.ARMOR, 1.0, EntityAttributes.MAX_HEALTH, 4.0, EntityAttributes.MOVEMENT_SPEED, 0.1, EntityAttributes.ATTACK_SPEED, 0.1
        );
        handleText(
            "Сфера Гидры",
            Items.PLAYER_HEAD,
            EntityAttributes.ARMOR,
            2.0,
            EntityAttributes.MAX_HEALTH,
            4.0,
            EntityAttributes.SUBMERGED_MINING_SPEED,
            0.5,
            EntityAttributes.OXYGEN_BONUS,
            0.5
        );
        handleText("Сфера Икара", Items.PLAYER_HEAD, EntityAttributes.ATTACK_DAMAGE, 2.0, EntityAttributes.MAX_HEALTH, 2.0);
        handleText("Сфера Эрида", Items.PLAYER_HEAD, EntityAttributes.LUCK, 1.0, EntityAttributes.MAX_HEALTH, 2.0, EntityAttributes.BLOCK_INTERACTION_RANGE, 1.0);
        handleText("Сфера Сатира", Items.PLAYER_HEAD, EntityAttributes.ATTACK_DAMAGE, 2.0, EntityAttributes.JUMP_STRENGTH, -0.1, EntityAttributes.ATTACK_SPEED, 0.15);
        handleText("Талисман Демона", Items.TOTEM_OF_UNDYING, EntityAttributes.ATTACK_DAMAGE, 2.5, EntityAttributes.ATTACK_SPEED, 0.1);
        handleText("Талисман Карателя", Items.TOTEM_OF_UNDYING, EntityAttributes.ATTACK_DAMAGE, 7.0, EntityAttributes.MAX_HEALTH, -4.0, EntityAttributes.MOVEMENT_SPEED, 0.1);
        handleText("Талисман Мрака", Items.TOTEM_OF_UNDYING, EntityAttributes.ARMOR, 1.5, EntityAttributes.MAX_HEALTH, 1.5);
        handleText("Талисман Ярости", Items.TOTEM_OF_UNDYING, EntityAttributes.ATTACK_DAMAGE, 5.0, EntityAttributes.MAX_HEALTH, -4.0);
        handleText("Талисман Тирана", Items.TOTEM_OF_UNDYING, EntityAttributes.ATTACK_DAMAGE, 2.0, EntityAttributes.ARMOR, 2.0, EntityAttributes.MAX_HEALTH, -4.0);
        handleText(
            "Талисман Крушителя",
            Items.TOTEM_OF_UNDYING,
            EntityAttributes.MAX_HEALTH,
            4.0,
            EntityAttributes.ATTACK_DAMAGE,
            3.0,
            EntityAttributes.ARMOR_TOUGHNESS,
            2.0,
            EntityAttributes.ARMOR,
            2.0
        );
        handleText(
            "Талисман Раздора",
            Items.TOTEM_OF_UNDYING,
            EntityAttributes.ATTACK_DAMAGE,
            4.0,
            EntityAttributes.MAX_HEALTH,
            2.0,
            EntityAttributes.MOVEMENT_SPEED,
            0.1,
            EntityAttributes.ATTACK_SPEED,
            0.1,
            EntityAttributes.ARMOR,
            -3.0
        );
        handleText("Талисман Сара", Items.TOTEM_OF_UNDYING, EntityAttributes.MAX_HEALTH, 2.0);
        handleText("Талисман Сары", Items.TOTEM_OF_UNDYING, EntityAttributes.MAX_HEALTH, 2.0);
    }


    public record BlockTarget(Item item, net.minecraft.util.math.Vec3d position, long durationMs) {
    }

    private record SlotEntry(Item item, RegistryKey<net.minecraft.enchantment.Enchantment>[] enchants, int[] levels, boolean needGlint) {
    }

    private record ItemSpec(Item item, RegistryEntry<EntityAttribute>[] attributes, double[] values) {
    }
}
