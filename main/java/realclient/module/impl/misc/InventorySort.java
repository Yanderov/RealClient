package realclient.module.impl.misc;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.potion.Potion;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Identifier;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.ButtonSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.misc.inventorysort.InventorySortScreen;
import realclient.utils.chat.ClientChat;
import realclient.utils.config.RealClientPaths;
import realclient.utils.swap.InventoryUtils;

/**
 * Sorts the inventory into a user template (ported from Dimasik's InventorySort):
 * 41 layout slots (hotbar, main, armor, offhand) each can hold a template entry;
 * sorting moves matching stacks into their slots via a temp hotbar slot, paced by the
 * delay setting. Templates are edited in the panel screen and persisted as JSON.
 */
@IModule(name = "InventorySort", description = "Сортирует инвентарь по выбранному шаблону", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class InventorySort extends Module {

    public enum SortCategory { NORMAL, BALL, PUMPKIN, POTION, FUNTIME }

    public record SortEntry(ItemStack stack, String name, int count, SortCategory kind) {
        public String label() {
            return kind == SortCategory.FUNTIME ? stripSymbols(name) : name;
        }
    }

    // Dimasik InventorySortModule constants (verbatim).
    public static final int COUNT = 41;
    public static final int COUNT_VALUE = 39;
    public static final int COUNT_STATE = 38;
    public static final int COUNT_DATA = 37;
    public static final int COUNT_REF = 36;
    public static final int COUNT_CACHE = 40;
    public static final String TEXT = "Шар";
    public static final String TEXT_VALUE = "Тыква";
    public static final String TEXT_STATE = "Голова Джека";
    public static final String TEXT_DATA = "Healing";
    public static final String TEXT_REF = "Speed";
    public static final String TEXT_CACHE = "Fire Resistance";

    /** Layout slots: 0-8 hotbar, 9-35 main, 36 feet, 37 legs, 38 chest, 39 head, 40 offhand. */
    public static final int SLOT_COUNT = 41;
    private static final int[] SORT_ORDER = getSortOrder();

    private final SliderSetting delay = new SliderSetting("Delay", 50.0, 0.0, 250.0, 10.0);
    private final ButtonSetting openPanel = new ButtonSetting("Открыть панель", () -> {
        if (mc.player != null) mc.setScreen(new InventorySortScreen(this));
    });
    private final ButtonSetting sortNow = new ButtonSetting("Сортировать сейчас", this::startSort);

    private final SortEntry[] entries = new SortEntry[SLOT_COUNT];
    private boolean sorting;
    private long lastStepAt;
    private int[] pendingSwap;
    private int pendingStep;

    // Watchdog: if the server keeps rejecting clicks (or nothing changes), abort instead of hanging forever.
    private static final long STUCK_MS = 10_000L;
    private static final int MAX_STEPS = 1000;
    private long lastProgressAt;
    private String lastSignature = "";
    private int stepsIssued;

    public InventorySort() {
        addSettings(new Setting[]{delay, openPanel, sortNow});
        loadEntries();
    }

    @Override
    public void onDisable() {
        this.sorting = false;
        this.pendingSwap = null;
        storeCarried();
        super.onDisable();
    }

    // ---- template entries ----

    public SortEntry[] getEntries() {
        return entries;
    }

    public static int[] layoutOrder() {
        return SORT_ORDER.clone();
    }

    public void setEntry(int slot, SortEntry entry) {
        if (slot < 0 || slot >= SLOT_COUNT) return;
        entries[slot] = entry;
        saveEntries();
    }

    public void clearEntry(int slot) {
        if (slot < 0 || slot >= SLOT_COUNT) return;
        entries[slot] = null;
        saveEntries();
    }

    public void loadDefaultPreset() {
        java.util.Arrays.fill(entries, null);
        List<SortEntry> preset = defaultPreset();
        for (int i = 0; i < preset.size() && i < SORT_ORDER.length; i++) {
            entries[SORT_ORDER[i]] = preset.get(i);
        }
        saveEntries();
    }

    /** Captures the current inventory layout (all 41 slots) as the template preset and saves it. */
    public void snapshotCurrentInventory() {
        if (mc.player == null) return;
        java.util.Arrays.fill(entries, null);
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            ItemStack stack = getStackBySlot(slot);
            if (stack != null && !stack.isEmpty()) {
                entries[slot] = entryForStack(stack.copyWithCount(1));
            }
        }
        saveEntries();
        ClientChat.info("InventorySort", "Current inventory saved as preset");
    }

    public static List<SortEntry> defaultPreset() {
        List<SortEntry> list = new ArrayList<>();
        add(list, "Тыква", null, new ItemStack(Items.PLAYER_HEAD), SortCategory.PUMPKIN);
        add(list, "Шар", null, new ItemStack(Items.PLAYER_HEAD), SortCategory.BALL);
        add(list, "Хорус", null, new ItemStack(Items.CHORUS_FRUIT), SortCategory.NORMAL);
        add(list, "Healing", null, createSplashPotion(net.minecraft.potion.Potions.STRENGTH), SortCategory.POTION);
        add(list, "Speed", null, createSplashPotion(net.minecraft.potion.Potions.SWIFTNESS), SortCategory.POTION);
        add(list, "Fire Resistance", null, createSplashPotion(net.minecraft.potion.Potions.FIRE_RESISTANCE), SortCategory.POTION);
        add(list, "Enchanted Apple", null, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE), SortCategory.NORMAL);
        add(list, "Golden Apple", null, new ItemStack(Items.GOLDEN_APPLE), SortCategory.NORMAL);
        add(list, "Обсидиан", null, new ItemStack(Items.OBSIDIAN), SortCategory.NORMAL);
        add(list, "Кристалл Края", null, new ItemStack(Items.END_CRYSTAL), SortCategory.NORMAL);
        add(list, "Эндер-жемчуг", null, new ItemStack(Items.ENDER_PEARL), SortCategory.NORMAL);
        add(list, "Фейерверк", null, new ItemStack(Items.FIREWORK_ROCKET), SortCategory.NORMAL);
        add(list, "Totem", null, new ItemStack(Items.TOTEM_OF_UNDYING), SortCategory.NORMAL);
        add(list, "Shield", null, new ItemStack(Items.SHIELD), SortCategory.NORMAL);
        add(list, "Elytra", null, new ItemStack(Items.ELYTRA), SortCategory.NORMAL);
        add(list, "Helmet", null, new ItemStack(Items.NETHERITE_HELMET), SortCategory.NORMAL);
        add(list, "Chestplate", null, new ItemStack(Items.NETHERITE_CHESTPLATE), SortCategory.NORMAL);
        add(list, "Leggings", null, new ItemStack(Items.NETHERITE_LEGGINGS), SortCategory.NORMAL);
        add(list, "Boots", null, new ItemStack(Items.NETHERITE_BOOTS), SortCategory.NORMAL);
        add(list, "Меч", null, new ItemStack(Items.NETHERITE_SWORD), SortCategory.NORMAL);
        add(list, "Кирка", null, new ItemStack(Items.NETHERITE_PICKAXE), SortCategory.NORMAL);
        add(list, "Топор", null, new ItemStack(Items.NETHERITE_AXE), SortCategory.NORMAL);
        add(list, "Лопата", null, new ItemStack(Items.NETHERITE_SHOVEL), SortCategory.NORMAL);
        return list;
    }

    private static void add(List<SortEntry> list, String name, String subtitle, ItemStack stack, SortCategory kind) {
        if (stack != null && !stack.isEmpty()) {
            list.add(new SortEntry(stack.copyWithCount(1), subtitle != null && !subtitle.isEmpty() ? subtitle : name, 1, kind));
        }
    }

    public static ItemStack createSplashPotion(RegistryEntry<Potion> potion) {
        return PotionContentsComponent.createStack(net.minecraft.item.Items.SPLASH_POTION, potion);
    }

    public SortCategory categoryOf(ItemStack stack) {
        if (isJackHead(stack)) return SortCategory.PUMPKIN;
        if (stack.isOf(Items.PLAYER_HEAD)) return SortCategory.BALL;
        return getPotionType(stack) != null ? SortCategory.POTION : SortCategory.NORMAL;
    }

    public SortEntry entryForStack(ItemStack stack) {
        SortCategory kind = categoryOf(stack);
        String name = displayName(kind, stack.getName().getString(), stack);
        return new SortEntry(buildSortStack(kind, name, stack), name, stack.getCount(), kind);
    }

    private ItemStack buildSortStack(SortCategory kind, String name, ItemStack stack) {
        return switch (kind) {
            case NORMAL -> stack.copyWithCount(1);
            case BALL -> firstHead(false).isEmpty() ? new ItemStack(Items.PLAYER_HEAD) : firstHead(false).copyWithCount(1);
            case PUMPKIN -> {
                ItemStack head = firstHead(true);
                yield head.isEmpty() ? new ItemStack(Items.PLAYER_HEAD) : head.copyWithCount(1);
            }
            case POTION -> potionStackFor(name, stack);
            case FUNTIME -> stack.copyWithCount(1);
        };
    }

    private ItemStack potionStackFor(String name, ItemStack fallback) {
        RegistryEntry<Potion> potion = switch (name) {
            case "Healing" -> net.minecraft.potion.Potions.STRENGTH;
            case "Speed" -> net.minecraft.potion.Potions.SWIFTNESS;
            case "Fire Resistance" -> net.minecraft.potion.Potions.FIRE_RESISTANCE;
            default -> null;
        };
        return potion == null ? fallback.copyWithCount(1) : createSplashPotion(potion);
    }

    private ItemStack firstHead(boolean jack) {
        if (mc.player == null) return ItemStack.EMPTY;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.isOf(Items.PLAYER_HEAD) && isJackHead(stack) == jack) return stack;
        }
        return ItemStack.EMPTY;
    }

    private String displayName(SortCategory kind, String name, ItemStack stack) {
        return switch (kind) {
            case BALL -> "Шар";
            case PUMPKIN -> "Тыква";
            case POTION -> {
                String type = getPotionType(stack);
                yield type != null ? type : name;
            }
            default -> name;
        };
    }

    private String getPotionType(ItemStack stack) {
        if (hasPotionEffect(stack, StatusEffects.STRENGTH)) return "Healing";
        if (hasPotionEffect(stack, StatusEffects.SPEED)) return "Speed";
        return hasPotionEffect(stack, StatusEffects.FIRE_RESISTANCE) ? "Fire Resistance" : null;
    }

    private boolean hasPotionEffect(ItemStack stack, RegistryEntry<StatusEffect> effect) {
        if (stack == null || stack.isEmpty() || effect == null) return false;
        if (!stack.isOf(Items.POTION) && !stack.isOf(Items.SPLASH_POTION) && !stack.isOf(Items.LINGERING_POTION)) {
            return false;
        }
        PotionContentsComponent contents = stack.get(DataComponentTypes.POTION_CONTENTS);
        if (contents == null) return false;
        for (StatusEffectInstance instance : contents.getEffects()) {
            if (instance.getEffectType().equals(effect)) return true;
        }
        return false;
    }

    public static boolean isJackHead(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.isOf(Items.PLAYER_HEAD)) return false;
        String name = normalizeName(stack.getName().getString());
        return name.contains("голова джека") || name.contains("джека");
    }

    private static String normalizeName(String text) {
        return text == null ? "" : text.replaceAll("§.", "").toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    static String stripSymbols(String text) {
        return text == null ? "" : text.replace("[★]", "").replace("[⚡]", "").replace("xxx", "").trim();
    }

    // ---- execution ----

    public void startSort() {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
        if (!hasItems()) {
            ClientChat.info("InventorySort", "Place items in the template first");
            return;
        }
        storeCarried();
        this.pendingSwap = null;
        this.sorting = true;
        this.lastStepAt = 0L;
        this.stepsIssued = 0;
        this.lastProgressAt = System.currentTimeMillis();
        this.lastSignature = currentSignature();
    }

    private void abortSort(String message) {
        this.sorting = false;
        this.pendingSwap = null;
        if (mc.player != null && mc.player.currentScreenHandler == mc.player.playerScreenHandler) {
            storeCarried();
        }
        if (message != null) ClientChat.info("InventorySort", message);
    }

    private String currentSignature() {
        StringBuilder sb = new StringBuilder(256);
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            ItemStack stack = getStackBySlot(slot);
            if (stack != null && !stack.isEmpty()) {
                sb.append(slot).append(':')
                        .append(Registries.ITEM.getId(stack.getItem())).append(':')
                        .append(stack.getCount()).append(':')
                        .append(stack.getName().getString().hashCode()).append(';');
            }
        }
        return sb.toString();
    }

    private boolean hasItems() {
        for (SortEntry entry : entries) {
            if (entry != null && !entry.stack().isEmpty()) return true;
        }
        return false;
    }

    @EventInit
    public void onPlayerTick(EventUpdate event) {
        if (!this.sorting) return;
        if (mc.player == null || mc.world == null || mc.interactionManager == null
                || mc.player.currentScreenHandler != mc.player.playerScreenHandler) {
            abortSort(null);
            return;
        }
        long now = System.currentTimeMillis();
        if (now - this.lastStepAt < delay.get().longValue()) return;
        this.lastStepAt = now;

        if (!mc.player.currentScreenHandler.getCursorStack().isEmpty()) {
            // An item on the cursor invalidates any in-flight rotation; store it and recompute.
            this.pendingSwap = null;
            if (!storeCarried()) {
                abortSort("Inventory full, item left on cursor - sorting stopped");
            }
            return;
        }

        String signature = currentSignature();
        if (!signature.equals(this.lastSignature)) {
            this.lastSignature = signature;
            this.lastProgressAt = now;
        } else if (now - this.lastProgressAt > STUCK_MS || this.stepsIssued > MAX_STEPS) {
            abortSort("No progress (server rejects the clicks?) - sorting stopped");
            return;
        }
        if (this.pendingSwap != null) {
            int step = this.pendingSwap[2]++;
            int destLayout = this.pendingSwap[0];
            int srcLayout = this.pendingSwap[1];
            int temp = this.pendingSwap[3]; // hotbar index 0-8, used as the SWAP button
            int syncId = mc.player.currentScreenHandler.syncId;
            boolean destWasEmpty = this.pendingSwap[4] == 1;
            if (destWasEmpty) {
                if (step == 0) {
                    swapButton(syncId, toMenuSlot(srcLayout), temp);
                } else {
                    swapButton(syncId, toMenuSlot(destLayout), temp);
                    this.pendingSwap = null;
                }
            } else {
                if (step == 0) {
                    swapButton(syncId, toMenuSlot(destLayout), temp);
                } else if (step == 1) {
                    swapButton(syncId, toMenuSlot(srcLayout), temp);
                } else {
                    swapButton(syncId, toMenuSlot(destLayout), temp);
                    this.pendingSwap = null;
                }
            }
            return;
        }
        if (!sortStep()) {
            this.sorting = false;
            this.pendingSwap = null;
            storeCarried();
            ClientChat.info("InventorySort", "Inventory sorted");
        }
    }

    private boolean sortStep() {
        if (equipBestArmorStep()) return true;
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            SortEntry entry = entries[slot];
            if (entry == null) continue;
            ItemStack current = getStackBySlot(slot);
            if (matchesEntry(entry, current, slot)) continue;
            int source = -1;
            if (equipmentSlotOf(slot) != null) {
                // Armor slot: pick the best piece (tier + protection + enchantments),
                // identified by its equippable component, never by its display name.
                double bestScore = Double.NEGATIVE_INFINITY;
                for (int i = 0; i < SLOT_COUNT; i++) {
                    if (i == slot) continue;
                    ItemStack candidate = getStackBySlot(i);
                    if (entries[i] != null && matchesEntry(entries[i], candidate, i)) continue;
                    if (!matchesEntry(entry, candidate, slot) || !canSortSlot(slot, candidate) || !canSortSlot(i, current)) continue;
                    double score = armorScore(candidate);
                    if (score > bestScore) {
                        bestScore = score;
                        source = i;
                    }
                }
            } else {
                for (int i = 0; i < SLOT_COUNT; i++) {
                    if (i == slot) continue;
                    ItemStack candidate = getStackBySlot(i);
                    // Never steal an item that already lies in its own template slot:
                    // otherwise two slots wanting the same item ping-pong it forever.
                    if (entries[i] != null && matchesEntry(entries[i], candidate, i)) continue;
                    if (matchesEntry(entry, candidate, slot) && canSortSlot(slot, candidate) && canSortSlot(i, current)) {
                        source = i;
                        break;
                    }
                }
            }
            if (source < 0) continue;
            int syncId = mc.player.currentScreenHandler.syncId;
            if (slot < 9) {
                swapButton(syncId, toMenuSlot(source), slot);
                return true;
            }
            if (source < 9) {
                swapButton(syncId, toMenuSlot(slot), source);
                return true;
            }
            if (slot == 40 || source == 40) {
                swapButton(syncId, toMenuSlot(slot == 40 ? source : slot), 40);
                return true;
            }
            int temp = findEmptySlot(slot, source);
            if (temp < 0) continue;
            this.pendingSwap = new int[]{slot, source, 0, temp, current.isEmpty() ? 1 : 0};
            return true;
        }
        return false;
    }

    private boolean matchesEntry(SortEntry entry, ItemStack stack) {
        return matchesEntry(entry, stack, -1);
    }

    private boolean matchesEntry(SortEntry entry, ItemStack stack, int slot) {
        if (entry == null || stack == null || stack.isEmpty()) return false;
        EquipmentSlot equipment = equipmentSlotOf(slot);
        if (equipment != null) {
            // Armor slots match by the item's actual equippable slot, so renamed or
            // differently-tiered pieces (diamond vs netherite) are never confused.
            return isArmorForSlot(stack, equipment);
        }
        return switch (entry.kind()) {
            case NORMAL -> stack.isOf(entry.stack().getItem());
            case BALL -> stack.isOf(Items.PLAYER_HEAD) && !isJackHead(stack);
            case PUMPKIN -> isJackHead(stack);
            case POTION -> hasPotionEffect(stack, effectForName(entry.name()));
            case FUNTIME -> ItemStack.areItemsAndComponentsEqual(stack, entry.stack());
        };
    }

    /** True when the stack can actually be worn in the given equipment slot. */
    static boolean isArmorForSlot(ItemStack stack, EquipmentSlot equipment) {
        if (stack == null || stack.isEmpty()) return false;
        if (equipment == EquipmentSlot.HEAD && stack.isOf(Items.PLAYER_HEAD)) return true;
        EquippableComponent equippable = stack.get(DataComponentTypes.EQUIPPABLE);
        return equippable != null && equippable.slot() == equipment;
    }

    /**
     * How good an armor piece is, from its real properties only: material tier from the
     * item id, plus the armor attribute value and total enchantment levels. Custom
     * display names are deliberately ignored.
     */
    static double armorScore(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return -1.0;
        String path = Registries.ITEM.getId(stack.getItem()).getPath();
        double score;
        if (path.contains("netherite")) score = 40.0;
        else if (path.contains("diamond")) score = 30.0;
        else if (path.contains("iron")) score = 20.0;
        else if (path.contains("turtle")) score = 18.0;
        else if (path.contains("chainmail")) score = 15.0;
        else if (path.contains("copper")) score = 12.0;
        else if (path.contains("golden")) score = 10.0;
        else if (path.contains("elytra")) score = 25.0;
        else if (path.contains("leather")) score = 5.0;
        else score = 8.0;
        AttributeModifiersComponent modifiers = stack.getOrDefault(
                DataComponentTypes.ATTRIBUTE_MODIFIERS, AttributeModifiersComponent.DEFAULT);
        for (var modifier : modifiers.modifiers()) {
            String id = modifier.modifier().id().toString();
            if (id.contains("armor") && !id.contains("toughness")) {
                score += modifier.modifier().value() * 2.0;
            } else if (id.contains("toughness")) {
                score += modifier.modifier().value() * 3.0;
            }
        }
        ItemEnchantmentsComponent enchantments = stack.getOrDefault(
                DataComponentTypes.ENCHANTMENTS, ItemEnchantmentsComponent.DEFAULT);
        int levels = 0;
        for (var e : enchantments.getEnchantments()) {
            levels += enchantments.getLevel(e);
        }
        return score + levels * 1.5;
    }

    /**
     * Equips the best available piece into every armor slot whose current piece is
     * worse (or empty), regardless of whether the template has an entry there.
     * Returns true when a swap was issued.
     */
    private boolean equipBestArmorStep() {
        int[] armorSlots = {39, 38, 37, 36};
        for (int slot : armorSlots) {
            EquipmentSlot equipment = equipmentSlotOf(slot);
            ItemStack current = getStackBySlot(slot);
            double currentScore = isArmorForSlot(current, equipment) ? armorScore(current) : -1.0;
            int bestSource = -1;
            double bestScore = currentScore;
            for (int i = 0; i < SLOT_COUNT; i++) {
                if (i == slot || equipmentSlotOf(i) != null) continue;
                ItemStack candidate = getStackBySlot(i);
                if (!isArmorForSlot(candidate, equipment)) continue;
                // Never steal a piece that already lies in its own template armor slot.
                if (entries[i] != null && matchesEntry(entries[i], candidate, i)) continue;
                double score = armorScore(candidate);
                if (score > bestScore + 0.001) {
                    bestScore = score;
                    bestSource = i;
                }
            }
            if (bestSource < 0) continue;
            int syncId = mc.player.currentScreenHandler.syncId;
            if (bestSource < 9) {
                swapButton(syncId, toMenuSlot(slot), bestSource);
                return true;
            }
            if (bestSource == 40) {
                swapButton(syncId, toMenuSlot(slot), 40);
                return true;
            }
            int temp = findEmptySlot(slot, bestSource);
            if (temp < 0) continue;
            this.pendingSwap = new int[]{slot, bestSource, 0, temp, current.isEmpty() ? 1 : 0};
            return true;
        }
        return false;
    }

    private RegistryEntry<StatusEffect> effectForName(String name) {
        // Short type names are canonical; long legacy names from older presets are accepted too.
        return switch (name) {
            case "Healing", "Зелье силы" -> StatusEffects.STRENGTH;
            case "Speed", "Зелье скорости" -> StatusEffects.SPEED;
            case "Fire Resistance", "Огнестойкость" -> StatusEffects.FIRE_RESISTANCE;
            default -> null;
        };
    }

    /** Canonical short potion type name for any known legacy/long form. */
    private static String normalizePotionName(String name, SortCategory kind) {
        if (kind != SortCategory.POTION || name == null) return name;
        return switch (name) {
            case "Зелье силы" -> "Healing";
            case "Зелье скорости" -> "Speed";
            case "Огнестойкость" -> "Fire Resistance";
            default -> name;
        };
    }

    private int findEmptySlot(int excludeA, int excludeB) {
        for (int slot = 8; slot >= 0; slot--) {
            if (slot == excludeA || slot == excludeB) continue;
            if (entries[slot] == null && getStackBySlot(slot).isEmpty()) return slot;
        }
        for (int slot = 8; slot >= 0; slot--) {
            if (slot != excludeA && slot != excludeB) return slot;
        }
        return 8;
    }

    /** @return true when the cursor is empty afterwards (nothing carried or just placed). */
    private boolean storeCarried() {
        if (mc.player == null || mc.interactionManager == null) return true;
        if (mc.player.currentScreenHandler.getCursorStack().isEmpty()) return true;
        for (int slot = 9; slot < 36; slot++) {
            if (getStackBySlot(slot).isEmpty()) {
                mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId,
                        toMenuSlot(slot), 0, SlotActionType.PICKUP, mc.player);
                return true;
            }
        }
        for (int slot = 0; slot < 9; slot++) {
            if (getStackBySlot(slot).isEmpty()) {
                mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId,
                        toMenuSlot(slot), 0, SlotActionType.PICKUP, mc.player);
                return true;
            }
        }
        return false;
    }

    /** Single SWAP-action click (button = hotbar index 0-8, or 40 for offhand), like Dimasik's swapSlot. */
    private void swapButton(int syncId, int screenSlot, int button) {
        this.stepsIssued++;
        mc.interactionManager.clickSlot(syncId, screenSlot, button, SlotActionType.SWAP, mc.player);
    }

    public boolean canSortSlot(int slot, ItemStack stack) {
        if (slot < 0 || slot >= SLOT_COUNT || stack == null || stack.isEmpty()) return false;
        EquipmentSlot equipment = equipmentSlotOf(slot);
        if (equipment == null) return true;
        if (equipment == EquipmentSlot.HEAD && stack.isOf(Items.PLAYER_HEAD)) return true;
        EquippableComponent equippable = stack.get(DataComponentTypes.EQUIPPABLE);
        return equippable != null && equippable.slot() == equipment;
    }

    private static EquipmentSlot equipmentSlotOf(int slot) {
        return switch (slot) {
            case 36 -> EquipmentSlot.FEET;
            case 37 -> EquipmentSlot.LEGS;
            case 38 -> EquipmentSlot.CHEST;
            case 39 -> EquipmentSlot.HEAD;
            default -> null;
        };
    }

    public ItemStack getStackBySlot(int slot) {
        if (mc.player == null) return ItemStack.EMPTY;
        if (slot >= 0 && slot < 36) return mc.player.getInventory().getStack(slot);
        return switch (slot) {
            case 36 -> mc.player.getEquippedStack(EquipmentSlot.FEET);
            case 37 -> mc.player.getEquippedStack(EquipmentSlot.LEGS);
            case 38 -> mc.player.getEquippedStack(EquipmentSlot.CHEST);
            case 39 -> mc.player.getEquippedStack(EquipmentSlot.HEAD);
            case 40 -> mc.player.getOffHandStack();
            default -> ItemStack.EMPTY;
        };
    }

    static int toMenuSlot(int slot) {
        if (slot >= 0 && slot < 9) return 36 + slot;
        if (slot >= 9 && slot < 36) return slot;
        return switch (slot) {
            case 36 -> 8;
            case 37 -> 7;
            case 38 -> 6;
            case 39 -> 5;
            case 40 -> 45;
            default -> -1;
        };
    }

    private static int[] getSortOrder() {
        int[] order = new int[41];
        int i = 0;
        order[i++] = 39;
        order[i++] = 38;
        order[i++] = 37;
        order[i++] = 36;
        order[i++] = 40;
        for (int slot = 0; slot < 36; slot++) order[i++] = slot;
        return order;
    }

    // ---- persistence ----

    private void saveEntries() {
        JsonObject root = new JsonObject();
        JsonArray array = new JsonArray();
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            SortEntry entry = entries[slot];
            if (entry == null) continue;
            JsonObject object = new JsonObject();
            object.addProperty("slot", slot);
            object.addProperty("item", Registries.ITEM.getId(entry.stack().getItem()).toString());
            object.addProperty("name", entry.name());
            object.addProperty("count", entry.count());
            object.addProperty("kind", entry.kind().name());
            array.add(object);
        }
        root.add("entries", array);
        try {
            File file = file();
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            Files.writeString(file.toPath(), root.toString(), StandardCharsets.UTF_8);
        } catch (Exception error) {
            System.err.println("[InventorySort] failed to save: " + error);
        }
    }

    private void loadEntries() {
        java.util.Arrays.fill(entries, null);
        try {
            File file = file();
            if (!file.isFile()) {
                loadDefaultPreset();
                return;
            }
            JsonObject root = JsonParser.parseString(Files.readString(file.toPath(), StandardCharsets.UTF_8)).getAsJsonObject();
            if (root.get("entries") instanceof JsonArray array) {
                for (JsonElement element : array) {
                    JsonObject object = element.getAsJsonObject();
                    int slot = object.get("slot").getAsInt();
                    if (slot < 0 || slot >= SLOT_COUNT) continue;
                    Identifier id = Identifier.tryParse(object.get("item").getAsString());
                    if (id == null || !Registries.ITEM.containsId(id)) continue;
                    String name = object.has("name") ? object.get("name").getAsString() : "";
                    int count = object.has("count") ? object.get("count").getAsInt() : 1;
                    SortCategory kind = SortCategory.NORMAL;
                    try {
                        if (object.has("kind")) kind = SortCategory.valueOf(object.get("kind").getAsString());
                    } catch (IllegalArgumentException ignored) {
                    }
                    name = normalizePotionName(name, kind);
                    entries[slot] = new SortEntry(new ItemStack(Registries.ITEM.get(id)), name, count, kind);
                }
            }
        } catch (Exception error) {
            System.err.println("[InventorySort] failed to load: " + error);
            loadDefaultPreset();
        }
    }

    private static File file() {
        return new File(RealClientPaths.dataDirectory(), "inventorysort.json");
    }
}
