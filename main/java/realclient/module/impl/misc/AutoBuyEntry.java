package realclient.module.impl.misc;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.HandSwingC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;

/** Verbatim Yarn port of Dimasik AutoBuyEntry (ah sell/listings state machine). */
final class AutoBuyEntry {
    private static final Pattern AUKTSION_SKUPIL = Pattern.compile("^Аукцион » \\S+ купил у вас (.+) за ([0-9]{1,18})\\$$");
    static final String TEXT = "Аукцион » Этот предмет уже был продан";
    private final MinecraftClient mc = MinecraftClient.getInstance();
    private final List<Entry> entrys = new ArrayList<>();
    private final List<Entry> currentEntrys = new ArrayList<>();
    private final int[] ints = new int[36];
    private int total;
    private int limit;
    private ClientWorld level;
    private Stage stage = Stage.IDLE;
    private ItemStack stack = ItemStack.EMPTY;
    private Entry entry;
    private boolean enabled;
    private boolean running;
    private boolean visible;
    private long timestamp;
    private long elapsedMs;
    private long lastTickMs;
    private long startTimeMs;
    private long deadlineMs;
    private int ticks;

    private void handleCount(int count, int index) {
        mc.interactionManager.clickSlot(0, count < 9 ? count + 36 : count, index, SlotActionType.PICKUP, mc.player);
    }

    void clear() {
        this.level = null;
        this.entrys.clear();
        this.currentEntrys.clear();
        this.visible = false;
        this.startTimeMs = this.lastTickMs = this.deadlineMs = this.ticks = 0;
        this.update();
    }

    static long computeTime(long time, int count) {
        long otherTime = (100L + count) * 95L;
        return time > 0L && time <= Long.MAX_VALUE / otherTime ? Math.max(1L, time * otherTime / 10000L) : 0L;
    }

    private void applyTime(long time) {
        PlayerInventory inventory = mc.player.getInventory();
        if (mc.player.currentScreenHandler.getCursorStack().isEmpty()) {
            for (int i = 0; i < this.ints.length; i++) {
                ItemStack otherStack = inventory.getStack(i);
                if (this.ints[i] >= 0
                    && otherStack.isOf(this.stack.getItem())
                    && otherStack.getCount() - this.ints[i] == this.entry.count
                    && selectItemStack(otherStack).equals(this.entry.name)
                    && findText(otherStack).equals(this.entry.enchants)
                    && otherStack.getOrDefault(DataComponentTypes.ENCHANTMENTS, ItemEnchantmentsComponent.DEFAULT).equals(this.stack.getOrDefault(DataComponentTypes.ENCHANTMENTS, ItemEnchantmentsComponent.DEFAULT))) {
                    if (this.ints[i] > 0) {
                        this.limit = inventory.getEmptySlot();
                        if (this.limit < 0) {
                            return;
                        }
                    }
                    this.total = i;
                    if (this.enabled) {
                        this.entrys.remove(this.entry);
                    }
                    this.stack = otherStack.copy();
                    if (mc.currentScreen instanceof net.minecraft.client.gui.screen.ingame.HandledScreen) {
                        mc.player.closeHandledScreen();
                    }
                    this.stage = Stage.EQUIP;
                    this.elapsedMs = time + 4000L;
                    this.timestamp = time + 200L;
                    return;
                }
            }
        }
    }

    private void sendTime(long time) {
        PlayerInventory inventory = mc.player.getInventory();
        if (ItemStack.areEqual(this.stack, inventory.getStack(this.total))) {
            if (this.limit < 0) {
                int count = this.total < 9 ? this.total : inventory.getSelectedSlot();
                if (this.total >= 9) {
                    mc.interactionManager.clickSlot(0, this.total, count, SlotActionType.SWAP, mc.player);
                }
                inventory.setSelectedSlot(count);
                mc.player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(count));
                this.stage = Stage.SELL;
                this.elapsedMs = time + 3000L;
                this.timestamp = time + 300L;
            } else if (inventory.getStack(this.limit).isEmpty()) {
                int index = this.stack.getCount() - this.entry.count;
                int size = index < this.entry.count ? this.total : this.limit;
                int width = size == this.total ? this.limit : this.total;
                this.handleCount(this.total, 0);
                for (int i = 0; i < Math.min(index, this.entry.count); i++) {
                    this.handleCount(size, 1);
                }
                this.handleCount(width, 0);
                this.stack.setCount(this.entry.count);
                this.total = this.limit;
                this.limit = -1;
                this.timestamp = time + 350L;
            }
        }
    }

    private static String findText(ItemStack otherStack) {
        LoreComponent itemLore = otherStack.get(DataComponentTypes.LORE);
        if (itemLore == null) {
            return "";
        }
        ArrayList<String> list = new ArrayList<>();
        for (Text text : itemLore.lines()) {
            String otherText = resolveText(text.getString());
            if (otherText.startsWith("цена:") || otherText.startsWith("продавец:")) {
                break;
            }
            String nextText = switch (otherText.split(" ", 2)[0]) {
                case "грабитель" -> "грабителем";
                case "мудрец" -> "мудрецом";
                case "лесник" -> "лесником";
                case "бур" -> "буром";
                case "светлячок" -> "светлячком";
                case "телепатия" -> "телепатией";
                default -> "";
            };
            if (!nextText.isEmpty() && !list.contains(nextText)) {
                list.add(nextText);
            }
        }
        return list.isEmpty() ? "" : " с " + String.join(" и ", list);
    }

    private void clearTime(long time) {
        ScreenHandler containerMenu = mc.player.currentScreenHandler;
        ArrayList<Entry> list = new ArrayList<>();
        int count = -1;
        for (int i = 0; i < 54; i++) {
            ItemStack otherStack = containerMenu.getSlot(i).getStack();
            LoreComponent itemLore = otherStack.get(DataComponentTypes.LORE);
            if (itemLore != null && !itemLore.lines().stream().noneMatch(text -> resolveText(text.getString()).equals("нажмите, чтобы снять с продажи"))) {
                long otherTime = AutoBuySortirovkaState.computeTime(otherStack);
                if (otherTime > 0L) {
                    Entry otherEntry = resolveEntry(otherStack, otherTime);
                    list.add(otherEntry);
                    if (count < 0 && (this.visible || this.currentEntrys.contains(otherEntry))) {
                        count = i;
                    }
                }
            }
        }
        this.entrys.clear();
        this.entrys.addAll(list);
        if (this.visible) {
            this.currentEntrys.addAll(list);
            this.visible = false;
        }
        this.deadlineMs = time + 120000L;
        if (count >= 0 && mc.player.getInventory().getEmptySlot() >= 0) {
            ItemStack nextStack = containerMenu.getSlot(count).getStack();
            this.select(nextStack, AutoBuySortirovkaState.computeTime(nextStack), true, time);
            this.currentEntrys.remove(this.entry);
            mc.interactionManager.clickSlot(containerMenu.syncId, count, 0, SlotActionType.PICKUP, mc.player);
        } else {
            this.currentEntrys.clear();
            mc.player.closeHandledScreen();
            this.update();
            this.timestamp = time + 450L;
        }
    }

    void select(ItemStack otherStack, long time, boolean flag, long otherTime) {
        if (time > 0L) {
            for (int i = 0; i < this.ints.length; i++) {
                ItemStack nextStack = mc.player.getInventory().getStack(i);
                this.ints[i] = nextStack.isEmpty() ? 0 : (nextStack.isOf(otherStack.getItem()) ? nextStack.getCount() : -1);
            }
            this.limit = -1;
            this.stack = otherStack.copy();
            this.entry = resolveEntry(otherStack, time);
            this.enabled = flag;
            this.running = false;
            this.stage = Stage.RECEIVE;
            this.elapsedMs = otherTime + 4000L;
        }
    }

    private void update() {
        this.stage = Stage.IDLE;
        this.stack = ItemStack.EMPTY;
        this.entry = null;
        this.enabled = false;
        this.running = false;
    }

    private static Entry resolveEntry(ItemStack otherStack, long time) {
        return new Entry(selectItemStack(otherStack), findText(otherStack), otherStack.getCount(), time);
    }

    boolean isTimeValid(long time, boolean flag, boolean active, boolean valid, boolean ready) {
        if (mc.world != this.level) {
            this.clear();
            this.level = mc.world;
        }
        if (!valid) {
            this.currentEntrys.clear();
            this.visible = false;
            this.lastTickMs = 0L;
        } else if (this.lastTickMs == 0L) {
            this.lastTickMs = time + 120000L;
        }
        if (!active) {
            this.startTimeMs = 0L;
        } else if (this.startTimeMs == 0L) {
            this.startTimeMs = time + 40000L;
        }
        if (this.entry != null && (this.enabled ? !valid : !flag)) {
            this.update();
        }
        ScreenHandler containerMenu = mc.player.currentScreenHandler;
        boolean found = mc.interactionManager != null;
        if (this.stage == Stage.RECEIVE
            && found
            && (mc.currentScreen == null || AutoBuySortirovkaState.isContainerMenuValid(containerMenu) || this.select() || ready && AutoBuySortirovkaState.select(containerMenu) >= 0)) {
            this.applyTime(time);
        }
        if (this.stage != Stage.IDLE && time >= this.elapsedMs) {
            String text = switch (this.stage) {
                case IDLE -> null;
                case OPEN, READ -> "Не удалось открыть список своих лотов (/ah my)";
                case RECEIVE -> this.enabled && !this.running ? "Снятый лот не поступил в инвентарь" : null;
                case EQUIP -> "Предмет получен, но не удалось взять его в руку";
                case SELL -> "Предмет в руке не подтверждён, команда продажи не отправлена";
                case CONFIRM -> "Нет ответа на /ah sell, проверьте /ah my";
            };
            if (text != null) {
                mc.inGameHud.getChatHud().addMessage(Text.literal("AutoBuy: " + text));
            }
            if (this.enabled && this.stage == Stage.RECEIVE) {
                this.entrys.remove(this.entry);
            }
            if (found
                && this.stage == Stage.RECEIVE
                && containerMenu.getCursorStack().isEmpty()
                && (this.enabled ? this.select() : this.running && AutoBuySortirovkaState.select(containerMenu) >= 0)) {
                mc.player.closeHandledScreen();
            }
            this.currentEntrys.clear();
            this.visible = false;
            this.update();
            this.deadlineMs = time + 120000L;
            return true;
        } else {
            if (!found) {
                return true;
            }
            if (this.stage == Stage.IDLE
                && active
                && time >= this.startTimeMs
                && time < this.deadlineMs
                && (mc.currentScreen == null || AutoBuySortirovkaState.isContainerMenuValid(mc.player.currentScreenHandler))) {
                this.send();
                this.startTimeMs = time + 40000L;
            }
            if (time < this.timestamp) {
                return true;
            }
            if (this.stage == Stage.RECEIVE) {
                return this.running || this.enabled || !ready;
            }
            if (this.stage == Stage.CONFIRM) {
                return true;
            }
            if (this.stage == Stage.READ) {
                if (mc.currentScreen instanceof net.minecraft.client.gui.screen.ingame.HandledScreen && this.select() && containerMenu.getCursorStack().isEmpty()) {
                    this.clearTime(time);
                }
                return true;
            } else if (this.stage == Stage.IDLE) {
                if (ready) {
                    return false;
                }
                if (mc.currentScreen != null && !AutoBuySortirovkaState.isContainerMenuValid(containerMenu)) {
                    return false;
                }
                if (valid && time >= this.lastTickMs) {
                    this.visible = true;
                    this.lastTickMs = time + 120000L;
                }
                if (this.visible || !this.currentEntrys.isEmpty() || active && time >= this.deadlineMs) {
                    if (!containerMenu.getCursorStack().isEmpty()) {
                        return true;
                    }
                    if (AutoBuySortirovkaState.isContainerMenuValid(containerMenu)) {
                        mc.player.closeHandledScreen();
                    }
                    this.stage = Stage.OPEN;
                    this.timestamp = time + 300L;
                    this.elapsedMs = time + 6500L;
                    return true;
                } else {
                    return false;
                }
            } else if (mc.currentScreen == null && containerMenu == mc.player.playerScreenHandler && containerMenu.getCursorStack().isEmpty()) {
                if (this.stage == Stage.OPEN) {
                    mc.player.networkHandler.sendChatCommand("ah my");
                    this.stage = Stage.READ;
                    this.timestamp = time + 600L;
                } else if (this.stage == Stage.EQUIP) {
                    this.sendTime(time);
                } else if (this.stage == Stage.SELL && ItemStack.areEqual(this.stack, mc.player.getMainHandStack())) {
                    this.stage = Stage.CONFIRM;
                    this.elapsedMs = time + 5000L;
                    mc.player.networkHandler.sendChatCommand("ah sell " + this.entry.price);
                }
                return true;
            } else {
                return true;
            }
        }
    }

    private void send() {
        if (!this.entrys.isEmpty()) {
            StringBuilder sb = new StringBuilder("!на ах ");
            for (int i = 0; i < this.entrys.size(); i++) {
                Entry otherEntry = this.entrys.get(this.ticks % this.entrys.size());
                String text = otherEntry.name + otherEntry.enchants + " за " + otherEntry.price;
                if (text.length() <= 249 && filterText(text).length() == text.length()) {
                    if (sb.length() + text.length() + 3 > 256 && sb.length() > 7) {
                        break;
                    }
                    if (sb.length() > 7) {
                        sb.append(" и ");
                    }
                    sb.append(text);
                    this.ticks = (this.ticks + 1) % this.entrys.size();
                } else {
                    this.ticks = (this.ticks + 1) % this.entrys.size();
                }
            }
            if (sb.length() > 7) {
                mc.player.networkHandler.sendChatMessage(sb.toString());
            }
        }
    }

    void parseText(String text) {
        if (this.level != null && mc.world == this.level) {
            if (text.equals("Аукцион » Этот предмет уже был продан") && this.stage == Stage.RECEIVE) {
                this.running = true;
            } else if (text.equals("Аукцион » Вы успешно выставили предмет на продажу") && this.stage == Stage.CONFIRM) {
                if (this.entrys.size() < 54) {
                    this.entrys.add(this.entry);
                }
                this.update();
                this.timestamp = System.currentTimeMillis() + 550L;
            } else {
                Matcher matcher = AUKTSION_SKUPIL.matcher(text);
                if (matcher.matches()) {
                    String otherText = resolveText(matcher.group(1));
                    long time = Long.parseLong(matcher.group(2));
                    for (Entry otherEntry : this.entrys) {
                        if (otherEntry.price == time && otherEntry.name.equals(otherText)) {
                            this.entrys.remove(otherEntry);
                            this.currentEntrys.remove(otherEntry);
                            return;
                        }
                    }
                    this.deadlineMs = 0L;
                } else if (text.startsWith("Аукцион » Недостаточно средств") && this.stage == Stage.RECEIVE && !this.enabled) {
                    this.update();
                }
            }
        }
    }

    private boolean select() {
        if (mc.player.currentScreenHandler instanceof GenericContainerScreenHandler chestMenu && chestMenu.getRows() == 6) {
            ItemStack otherStack = chestMenu.getSlot(49).getStack();
            return otherStack.isOf(Items.OAK_DOOR) && selectItemStack(otherStack).equals("главная");
        } else {
            return false;
        }
    }

    private static String stripColors(String s) {
        return s == null ? "" : s.replaceAll("§.", "");
    }

    private static String filterText(String s) {
        return s == null ? "" : s.chars().filter(ch -> ch == '§' || Character.isDigit(ch) || Character.isLetter(ch) || ch == ' ').count() == s.length() ? s : "§";
    }

    private static String resolveText(String text) {
        return stripColors(text).strip().toLowerCase(Locale.ROOT).replace('ё', 'е');
    }

    private static String selectItemStack(ItemStack otherStack) {
        return resolveText(otherStack.contains(DataComponentTypes.CUSTOM_NAME) ? otherStack.getName().getString() : AutoBuyPreviewService.createText(otherStack.getItem()));
    }

    boolean isValid() {
        return this.stage == Stage.RECEIVE && !this.enabled;
    }

    private enum Stage {
        IDLE,
        OPEN,
        READ,
        RECEIVE,
        EQUIP,
        SELL,
        CONFIRM;
    }

    private record Entry(String name, String enchants, int count, long price) {
    }
}
