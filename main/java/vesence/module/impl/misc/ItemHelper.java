package vesence.module.impl.misc;

import java.awt.Color;
import java.util.List;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.item.Item;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.ComponentChanges;
import net.minecraft.component.ComponentType;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtByte;
import net.minecraft.nbt.NbtByteArray;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtDouble;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtFloat;
import net.minecraft.nbt.NbtInt;
import net.minecraft.nbt.NbtIntArray;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtLong;
import net.minecraft.nbt.NbtLongArray;
import net.minecraft.nbt.NbtShort;
import net.minecraft.nbt.NbtString;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.registry.Registries;
import vesence.Vesence;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.HueSetting;
import vesence.module.api.setting.impl.TitleSetting;

@IModule(name = "ItemHelper", description = "Подсказки для особых предметов", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class ItemHelper extends Module {
    private static final Map<Item, Long> SERVER_COOLDOWN_UNTIL_AGE = new IdentityHashMap<>();
    private static Object cooldownPlayer;
    private final TitleSetting health = new TitleSetting("Здоровье");

    private final BooleanSetting showInstantHealth = new BooleanSetting("Подсвечивать зелье исцеления", false);
    private final HueSetting colorInstantHealth = color("Цвет подсветки зелья исцеления", "#FF2AB9").hidden(() -> !showInstantHealth.get());
    private final BooleanSetting showEnchantGoldenApple = new BooleanSetting("Подсвечивать чарки", false);
    private final HueSetting colorEnchantGoldenApple = color("Цвет подсветки чарки", "#FFAC93").hidden(() -> !showEnchantGoldenApple.get());
    private final BooleanSetting showGoldenApple = new BooleanSetting("Подсвечивать золотые яблоки", false);
    private final HueSetting colorGoldenApple = color("Цвет подсветки золотого яблока", "#E7EB56").hidden(() -> !showGoldenApple.get());

    private final TitleSetting items = new TitleSetting("Предметы");

    private final BooleanSetting showTotem = new BooleanSetting("Подсвечивать тотемы", false);
    private final HueSetting colorTotem = color("Цвет подсветки тотема", "#FFD700").hidden(() -> !showTotem.get());
    private final BooleanSetting showXpBottle = new BooleanSetting("Подсвечивать XP бутылки", false);
    private final HueSetting colorXpBottle = color("Цвет подсветки XP бутылки", "#7CFC00").hidden(() -> !showXpBottle.get());

    private final TitleSetting other = new TitleSetting("Остальное");

    private final BooleanSetting decreaseCooldown = new BooleanSetting("Уменьшать задержку на предметы", false);
    private final BooleanSetting showNbt = new BooleanSetting("Отображать nbt предметов", false);

    public ItemHelper() {
        addSettings(
                health,
                showInstantHealth, colorInstantHealth,
                showEnchantGoldenApple, colorEnchantGoldenApple,
                showGoldenApple, colorGoldenApple,
                items,
                showTotem, colorTotem,
                showXpBottle, colorXpBottle,
                other,
                decreaseCooldown,
                showNbt
        );
    }

    public static void renderContainerHighlight(DrawContext context, Slot slot, int screenX, int screenY) {
        ItemHelper helper = enabledInstance();
        MinecraftClient client = MinecraftClient.getInstance();
        if (helper == null || client.currentScreen instanceof CreativeInventoryScreen
                || !(client.currentScreen instanceof InventoryScreen)
                || client.player == null || !(client.player.currentScreenHandler instanceof PlayerScreenHandler)
                || slot == null || !slot.hasStack()) {
            return;
        }
        helper.renderItemHighlight(context, slot.getStack(), screenX + slot.x, screenY + slot.y);
    }

    public static void renderHotbarHighlights(DrawContext context) {
        ItemHelper helper = enabledInstance();
        MinecraftClient client = MinecraftClient.getInstance();
        if (helper == null || client.currentScreen instanceof CreativeInventoryScreen || client.player == null) {
            return;
        }

        int centerX = context.getScaledWindowWidth() / 2;
        int baseY = context.getScaledWindowHeight() - 16 - 3;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = client.player.getInventory().getStack(i);
            if (!stack.isEmpty()) {
                helper.renderItemHighlight(context, stack, centerX - 90 + i * 20 + 2, baseY);
            }
        }
    }

    public static int adjustFoodCooldown(ItemStack stack, int originalTicks) {
        ItemHelper helper = enabledInstance();
        MinecraftClient client = MinecraftClient.getInstance();
        if (helper == null || !helper.decreaseCooldown.get() || stack == null || stack.isEmpty()
                || !stack.contains(DataComponentTypes.FOOD)) {
            return originalTicks;
        }
        rememberServerCooldown(client, stack, originalTicks);

        int reduction = stack.getMaxUseTime(client.player) <= 16 ? 16 : 32;
        if (originalTicks > reduction && !stack.isOf(Items.DRIED_KELP)) {
            int adjustedTicks = originalTicks - reduction;
            MutableText message = Text.literal("Delay on ")
                    .append(stack.getName())
                    .append(Text.literal(" reduced by ~" + (reduction / 20.0) + " seconds"))
                    .formatted(Formatting.GRAY);
            vesence.utils.chat.ClientChat.info("ItemHelper", message);
            return adjustedTicks;
        }
        return originalTicks;
    }

    public static boolean isServerCooldownActive(ItemStack stack) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (stack == null || stack.isEmpty() || client.player == null) return false;
        synchronized (SERVER_COOLDOWN_UNTIL_AGE) {
            if (cooldownPlayer != client.player) {
                SERVER_COOLDOWN_UNTIL_AGE.clear();
                cooldownPlayer = client.player;
                return false;
            }
            Long until = SERVER_COOLDOWN_UNTIL_AGE.get(stack.getItem());
            if (until == null) return false;
            if (client.player.age > until) {
                SERVER_COOLDOWN_UNTIL_AGE.remove(stack.getItem());
                return false;
            }
            return true;
        }
    }

    private static void rememberServerCooldown(
            MinecraftClient client, ItemStack stack, int originalTicks) {
        if (client.player == null || originalTicks <= 0) return;
        synchronized (SERVER_COOLDOWN_UNTIL_AGE) {
            if (cooldownPlayer != client.player) {
                SERVER_COOLDOWN_UNTIL_AGE.clear();
                cooldownPlayer = client.player;
            }
            SERVER_COOLDOWN_UNTIL_AGE.merge(
                    stack.getItem(), (long) client.player.age + originalTicks, Math::max);
        }
    }

    public static void appendNbtTooltip(ItemStack stack, List<Text> tooltip) {
        ItemHelper helper = enabledInstance();
        MinecraftClient client = MinecraftClient.getInstance();
        if (helper == null || !helper.showNbt.get() || stack == null || stack.isEmpty()
                || client.currentScreen == null || tooltip == null) {
            return;
        }

        ComponentChanges changes = stack.getComponentChanges();
        if (changes.isEmpty()) {
            return;
        }

        tooltip.add(Text.empty());
        for (var entry : changes.entrySet()) {
            ComponentType<?> type = entry.getKey();
            if (type == DataComponentTypes.CUSTOM_DATA) {
                NbtComponent customData = stack.get(DataComponentTypes.CUSTOM_DATA);
                if (customData != null && !customData.copyNbt().isEmpty()) {
                    addTag(tooltip, customData.copyNbt(), 0);
                }
                continue;
            }
            tooltip.add(Text.literal("- component: " + Registries.DATA_COMPONENT_TYPE.getId(type))
                    .formatted(Formatting.DARK_GRAY));
        }
    }

    private void renderItemHighlight(DrawContext context, ItemStack stack, int x, int y) {
        int color = getItemHighlightColor(stack);
        if (color != 0) {

            context.fill(x, y, x + 16, y + 16, withAlpha(color, 125));
        }
    }

    private int getItemHighlightColor(ItemStack stack) {
        if (showEnchantGoldenApple.get() && stack.isOf(Items.ENCHANTED_GOLDEN_APPLE)) {
            return colorEnchantGoldenApple.getRGB();
        }
        if (showGoldenApple.get() && stack.isOf(Items.GOLDEN_APPLE)) {
            return colorGoldenApple.getRGB();
        }
        if (showInstantHealth.get() && hasInstantHealth(stack)) {
            return colorInstantHealth.getRGB();
        }
        if (showTotem.get() && stack.isOf(Items.TOTEM_OF_UNDYING)) {
            return colorTotem.getRGB();
        }
        if (showXpBottle.get() && stack.isOf(Items.EXPERIENCE_BOTTLE)) {
            return colorXpBottle.getRGB();
        }
        return 0;
    }

    private static boolean hasInstantHealth(ItemStack stack) {

        if (!stack.isOf(Items.POTION)) {
            return false;
        }
        PotionContentsComponent contents = stack.get(DataComponentTypes.POTION_CONTENTS);
        if (contents == null) {
            return false;
        }
        for (StatusEffectInstance effect : contents.getEffects()) {
            if (effect.getEffectType() == StatusEffects.INSTANT_HEALTH) {
                return true;
            }
        }
        return false;
    }

    private static void addTag(List<Text> tooltip, NbtCompound tag, int depth) {
        String indent = "  ".repeat(depth);
        for (String key : tag.getKeys()) {
            NbtElement value = tag.get(key);
            tooltip.add(Text.literal(indent + "- " + getNbtType(value) + ": " + key).formatted(Formatting.DARK_GRAY));
        }
    }

    private static String getNbtType(NbtElement nbt) {
        if (nbt instanceof NbtByte) return "byte";
        if (nbt instanceof NbtShort) return "short";
        if (nbt instanceof NbtInt) return "int";
        if (nbt instanceof NbtLong) return "long";
        if (nbt instanceof NbtFloat) return "float";
        if (nbt instanceof NbtDouble) return "double";
        if (nbt instanceof NbtString) return "string";
        if (nbt instanceof NbtByteArray) return "byte[]";
        if (nbt instanceof NbtIntArray) return "int[]";
        if (nbt instanceof NbtLongArray) return "long[]";
        if (nbt instanceof NbtList) return "list";
        if (nbt instanceof NbtCompound) return "compound";
        return "unknown";
    }

    private static ItemHelper enabledInstance() {
        if (Vesence.get == null || Vesence.get.manager == null) {
            return null;
        }
        ItemHelper helper = Vesence.get.manager.get(ItemHelper.class);
        return helper != null && helper.enable ? helper : null;
    }

    private static HueSetting color(String name, String hex) {
        HueSetting setting = new HueSetting(name, 0.0F);
        setting.setColor(Color.decode(hex));
        return setting;
    }

    private static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }
}
