package realclient.module.impl.misc;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.InventoryS2CPacket;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.network.packet.s2c.play.ScreenHandlerSlotUpdateS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.api.setting.impl.StringSetting;
import realclient.utils.notifications.Notifications;

/**
 * Verbatim Yarn port of Dimasik AutoBuyModule:
 * FunTime catalog entries (KastNerushimayaKletkaTracker) + ReallyWorld builtin
 * catalog snapshots + all vanilla items as per-item price sliders (0..1E9, step 100),
 * parser walk over /ah pages, auto-buy matching, /ec deposit, Telegram/Discord notify.
 * Mojang->Yarn API adaptation only; per-item price sliders ARE registered (source behavior).
 */
@IModule(name = "AutoBuy", description = "AutoBuy", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public class AutoBuy extends Module {
    private boolean enabled;
    private final List<SlotEntry> slotEntrys = new ArrayList<>();
    private final List<SlotEntry> currentSlotEntrys = new ArrayList<>();
    private final List<SlotEntry> lastSlotEntrys = new ArrayList<>();
    private final List<SlotEntry> nextSlotEntrys = new ArrayList<>();
    private final ModeSetting server = new ModeSetting("Server", "FunTime", "FunTime", "ReallyWorld");
    private final BooleanSetting rwTsenaZa = new BooleanSetting("RW: Whole Lot Price", false);
    private final BooleanSetting rwEdinyyThreshold = new BooleanSetting("RW: Single Threshold", false);
    private final StringSetting rwDeshevleMonet = new StringSetting("RW: Cheaper By Coins", "10");
    private final AutoBuyEntry autoBuyEntry = new AutoBuyEntry();
    private final BooleanSetting rwAutoSell = new BooleanSetting("RW: Auto Sell", false);
    private final BooleanSetting rwAvtopiar = new BooleanSetting("RW: Auto Advertise", false);
    private final BooleanSetting rwAutoRenew = new BooleanSetting("RW: Auto Renew", false);
    private final SliderSetting rwSkidkaParsera = new SliderSetting("RW: Parser Discount", 10.0, 0.0, 99.0, 1.0);
    private final Map<SlotEntry, Long> map = new HashMap<>();
    private ClientWorld level;
    private long timestamp;
    private long elapsedMs;
    private String text;
    private int count;
    private int total;
    private int limit;
    private int ticks;
    private int delay;
    private final StringSetting rwTeamAuktsiona = new StringSetting("RW: Auction Command", "ah");
    private boolean running;
    private SlotEntry slotEntry;
    private ItemStack stack = ItemStack.EMPTY;
    private long lastTickMs;
    private long startTimeMs;
    private boolean visible;
    private volatile long deadlineMs;
    private volatile int interval = -1;
    private volatile long cooldownUntil;
    private int duration = -1;
    private final Map<String, Long> longByKey = new HashMap<>();
    private final BooleanSetting autoBay = new BooleanSetting("Auto-Buy", false);
    private boolean dirty;
    private long intervalMs;
    private long durationMs;
    private long nextRunMs;
    private long timestampCurrent;
    private volatile long timestampLast;
    private volatile long updatedAt;
    private volatile int elapsed = -1;
    private volatile int capacity = -1;
    private volatile int countCurrent = -1;
    private int countLast = -1;
    private double amount;
    private int stride;
    private int depth;
    private long createdAt;
    private volatile boolean locked;
    private int priority = -1;
    private String label;
    private final AutoBuyChatIdState autoBuyChatIdState = new AutoBuyChatIdState();
    private final AutoBuyChatIdState autoBuyChatIdStateValue = new AutoBuyChatIdState();
    private volatile String title;
    private long expiresAt;
    private final Map<String, Long> longTable = new HashMap<>();
    private boolean pending;
    private long lastSeenMs;
    private double factor;
    private double progress;

    public AutoBuy() {
        for (KastNerushimayaKletkaTracker.SlotEntry otherSlotEntry : KastNerushimayaKletkaTracker.SLOT_ENTRY_LIST) {
            this.handleSlotEntry(otherSlotEntry);
        }
        for (AutoBuyPreviewService.TargetSnapshot targetSnapshot : AutoBuyPreviewService.parseItems()) {
            SliderSetting otherSliderSetting = new SliderSetting("RW:builtin:" + targetSnapshot.name(), 0.0, 0.0, 1.0E9, 100.0);
            this.currentSlotEntrys.add(new SlotEntry(targetSnapshot.name(), otherSliderSetting, this.findText(targetSnapshot.name()), new String[0], null, targetSnapshot));
        }
        Registries.ITEM.stream()
            .filter(item -> item != Items.AIR)
            .sorted(Comparator.comparing(otherItem -> Registries.ITEM.getId(otherItem).toString()))
            .forEach(nextItem -> {
                String otherText = Registries.ITEM.getId(nextItem).toString();
                String nextText = AutoBuyPreviewService.createText(nextItem);
                SliderSetting nextSliderSetting = new SliderSetting("RW:vanilla:" + otherText, 0.0, 0.0, 1.0E9, 100.0);
                this.lastSlotEntrys.add(new SlotEntry(nextText, nextSliderSetting, this.findText(nextText), new String[0], null, null, nextItem));
            });
        this.nextSlotEntrys.addAll(this.currentSlotEntrys);
        this.nextSlotEntrys.addAll(this.lastSlotEntrys);
        this.rwAutoSell.hidden(() -> !this.hasTarget());
        this.rwAvtopiar.hidden(() -> !this.hasTarget());
        this.rwAutoRenew.hidden(() -> !this.hasTarget());
        this.rwEdinyyThreshold.hidden(() -> !this.hasTarget());
        this.rwDeshevleMonet.hidden(() -> !this.hasTarget());
        this.rwSkidkaParsera.hidden(() -> !this.hasTarget());
        this.rwTsenaZa.hidden(() -> !this.hasTarget());
        this.rwTeamAuktsiona.hidden(() -> !this.hasTarget());
        this.addSettings(server, autoBay, rwAutoSell, rwAvtopiar, rwAutoRenew, rwEdinyyThreshold,
            rwDeshevleMonet, rwSkidkaParsera, rwTsenaZa, rwTeamAuktsiona);
        // Source registers every catalog setting so prices persist in module config.
        for (SlotEntry e : this.slotEntrys) {
            this.addSettings(e.setting());
        }
        this.running = this.hasTarget();
    }

    public void updateText(String otherText) {
        String nextText = otherText == null ? "" : otherText.trim().replaceFirst("^/", "");
        this.rwTeamAuktsiona.set(nextText.isEmpty() ? "ah" : nextText);
    }

    public boolean supports() {
        return this.rwAutoRenew.get();
    }

    public void apply(boolean flag) {
        if (this.rwTsenaZa.get() != flag) {
            this.update(false);
            this.rwTsenaZa.set(flag);
        }
    }

    public int calculate() {
        return Math.clamp(Math.round(this.rwSkidkaParsera.get().floatValue()), 0, 99);
    }

    public boolean accepts() {
        if (this.hasTarget() && mc.player != null && mc.world != null && this.checkCondition()) {
            if (!this.enable) {
                this.compose();
            }
            this.update(false);
            for (SlotEntry otherSlotEntry : this.findItems()) {
                if (otherSlotEntry.enabled()) {
                    this.map.put(otherSlotEntry, Long.MAX_VALUE);
                }
            }
            if (this.map.isEmpty()) {
                return false;
            }
            this.level = mc.world;
            this.total = this.count = 0;
            this.text = null;
            mc.setScreen(null);
            mc.player.networkHandler.sendChatCommand("ah");
            this.applyTime(System.currentTimeMillis());
            return true;
        } else {
            return false;
        }
    }

    public void configure() {
        this.rwAutoRenew.set(!this.supports());
        this.autoBuyEntry.clear();
    }

    public boolean isVisible() {
        return this.rwEdinyyThreshold.get();
    }

    public void register() {
        this.rwAutoSell.set(!this.matches());
        this.autoBuyEntry.clear();
    }

    private void parse() {
        if (mc.interactionManager != null && mc.player.currentScreenHandler != null) {
            if (this.checkCondition()) {
                long time = System.currentTimeMillis();
                if (this.timestampLast != 0L && time - this.timestampLast >= 8000L || this.updatedAt != 0L && time - this.updatedAt >= 8000L) {
                    this.locked = true;
                }
                if (this.locked) {
                    this.handle(time);
                } else if (time >= this.createdAt) {
                    if (mc.currentScreen instanceof HandledScreen<?> containerScreen) {
                        ScreenHandler containerMenu = containerScreen.getScreenHandler();
                        if (this.isContainerScreenValid(containerScreen)) {
                            this.flush();
                            this.countCurrent = -1;
                            this.countLast = -1;
                            this.nextRunMs = 0L;
                            this.adjust();
                            if (time - this.timestampCurrent >= 100L) {
                                if (containerMenu.slots.size() > 1) {
                                    this.sendContainerMenu(containerMenu, 1, SlotActionType.QUICK_MOVE);
                                }
                                this.timestampCurrent = time;
                            }
                        } else if (this.canRun()) {
                            if (this.countLast != containerMenu.syncId) {
                                long otherTime = this.updatedAt;
                                if (otherTime != 0L) {
                                    this.updatedAt = 0L;
                                    this.handleText("screen:" + this.countLast + "->" + containerMenu.syncId, time - otherTime);
                                    if (this.locked) {
                                        this.handle(time);
                                        return;
                                    }
                                }
                                this.flush();
                                this.countLast = containerMenu.syncId;
                                this.countCurrent = containerMenu.syncId;
                            }
                            if (this.timestampLast != 0L && this.elapsed == containerMenu.syncId && this.capacity != containerMenu.getRevision()) {
                                this.processText("revision:" + this.capacity + "->" + containerMenu.getRevision(), time);
                            }
                            int index = this.parseAbstractContainerMenu(containerMenu);
                            if (index != -1) {
                                this.flush();
                                this.nextRunMs = 0L;
                                this.adjust();
                                if (time - this.durationMs >= 100L) {
                                    ItemStack otherStack = containerMenu.getSlot(index).getStack();
                                    this.handleText(this.label, otherStack.getCount(), AuctionWidget.parseItemStack(otherStack), time);
                                    this.sendContainerMenu(containerMenu, index, SlotActionType.QUICK_MOVE);
                                    this.durationMs = time;
                                }
                            } else {
                                if (containerMenu.slots.size() > 49 && this.countCurrent == containerMenu.syncId && time - this.nextRunMs >= 100L) {
                                    SlotActionType containerInput = ThreadLocalRandom.current().nextInt(100) < 25 ? SlotActionType.QUICK_MOVE : SlotActionType.PICKUP;
                                    this.sendContainerMenu(containerMenu, 49, containerInput);
                                    this.nextRunMs = time;
                                    this.countCurrent = -1;
                                    this.timestampLast = time;
                                    this.updatedAt = time;
                                    this.elapsed = containerMenu.syncId;
                                    this.capacity = containerMenu.getRevision();
                                }
                            }
                        } else {
                            this.flush();
                            this.countCurrent = -1;
                            this.countLast = -1;
                            this.nextRunMs = 0L;
                            this.adjust();
                            if (time - this.intervalMs >= 300L) {
                                mc.player.closeHandledScreen();
                                this.tick(time);
                            }
                        }
                    } else {
                        if (mc.currentScreen == null && time - this.intervalMs >= 300L) {
                            this.tick(time);
                        }
                    }
                }
            }
        }
    }

    private void flush() {
        this.timestampLast = 0L;
        this.updatedAt = 0L;
        this.elapsed = -1;
        this.capacity = -1;
    }

    public void invoke() {
        this.processText(this.hasTarget() ? "FunTime" : "ReallyWorld");
    }

    private void select() {
        if (mc.interactionManager != null) {
            long time = System.currentTimeMillis();
            this.longByKey.values().removeIf(otherTime -> otherTime <= time);
            if (!(mc.currentScreen instanceof HandledScreen<?> containerScreen)) {
                this.dispatch();
                if (mc.currentScreen == null && time - this.intervalMs >= 300L) {
                    this.sendTime(time);
                }
            } else {
                ScreenHandler containerMenu = containerScreen.getScreenHandler();
                boolean flag = AutoBuySortirovkaState.isContainerMenuValid(containerMenu);
                if (this.slotEntry != null) {
                    if (time - this.startTimeMs > 1350L) {
                        this.dispatch();
                        this.deadlineMs = 0L;
                        if (!flag) {
                            mc.player.closeHandledScreen();
                        }
                    } else if (flag) {
                        if (this.visible) {
                            this.dispatch();
                            this.applyContainerMenu(containerMenu, time);
                        }
                    } else {
                        if (!this.visible && time - this.startTimeMs >= 65L) {
                            int index = AutoBuySortirovkaState.select(containerMenu);
                            boolean active = false;
                            int size = containerMenu instanceof GenericContainerScreenHandler chestMenu ? chestMenu.getRows() * 9 : 0;
                            for (int i = 0; i < size; i++) {
                                ItemStack otherStack = containerMenu.getSlot(i).getStack();
                                long nextTime = AutoBuySortirovkaState.computeTime(otherStack);
                                if (this.slotEntry.matches(otherStack) && otherStack.getCount() == this.stack.getCount() && (nextTime == 0L || nextTime == this.lastTickMs)) {
                                    active = true;
                                }
                            }
                            if (index >= 0 && active && this.isSlotEntryValid(this.slotEntry, this.lastTickMs, this.stack.getCount())) {
                                this.handleContainerMenu(containerMenu, index);
                                this.timestampCurrent = time;
                                this.visible = true;
                            }
                        }
                    }
                } else if (flag) {
                    if (this.deadlineMs != 0L) {
                        if ((this.cooldownUntil == 0L || time < this.cooldownUntil) && containerMenu.syncId == this.interval && containerMenu.getRevision() == this.duration) {
                            if (time - this.deadlineMs < 10L) {
                                return;
                            }
                            this.deadlineMs = 0L;
                            this.cooldownUntil = 0L;
                        } else {
                            this.deadlineMs = 0L;
                            this.cooldownUntil = 0L;
                        }
                    }
                    if (time - this.durationMs >= 80L && time - this.nextRunMs >= 10L) {
                        int width = Math.min(54, this.calculateAbstractContainerMenu(containerMenu));
                        for (int j = 0; j < width; j++) {
                            ItemStack nextStack = containerMenu.getSlot(j).getStack();
                            if (AutoBuySortirovkaState.isStackValid(nextStack) && !mc.player.getName().getString().equalsIgnoreCase(AutoBuySortirovkaState.findText(nextStack))) {
                                long prevTime = AutoBuySortirovkaState.computeTime(nextStack);
                                for (SlotEntry otherSlotEntry : this.findItems()) {
                                    if (this.isSlotEntryValid(otherSlotEntry, prevTime, nextStack.getCount()) && !this.isTextValid(otherSlotEntry.name()) && otherSlotEntry.matches(nextStack)) {
                                        String otherText = AutoBuySortirovkaState.createText(nextStack, prevTime);
                                        if (!this.longByKey.containsKey(otherText)) {
                                            this.slotEntry = otherSlotEntry;
                                            this.stack = nextStack.copy();
                                            this.lastTickMs = prevTime;
                                            this.startTimeMs = time;
                                            this.visible = false;
                                            this.label = otherSlotEntry.name();
                                            this.longByKey.put(otherText, time + 8000L);
                                            if (this.matches()) {
                                                this.autoBuyEntry.select(nextStack, AutoBuyEntry.computeTime(prevTime, this.calculate()), false, time);
                                            }
                                            this.handleText(otherSlotEntry.name(), nextStack.getCount(), prevTime, time);
                                            this.handleContainerMenu(containerMenu, j);
                                            this.durationMs = time;
                                            return;
                                        }
                                        break;
                                    }
                                }
                            }
                        }
                        this.applyContainerMenu(containerMenu, time);
                    }
                }
            }
        }
    }

    private void applyContainerMenu(ScreenHandler containerMenu, long time) {
        int index = AutoBuySortirovkaState.calculateAbstractContainerMenu(containerMenu);
        if (index >= 0) {
            this.interval = containerMenu.syncId;
            this.duration = containerMenu.getRevision();
            this.cooldownUntil = 0L;
            this.deadlineMs = time;
            this.nextRunMs = time;
            this.handleContainerMenu(containerMenu, index);
        }
    }

    public boolean verifyState() {
        return this.autoBuyChatIdState.isValid();
    }

    private boolean isSlotEntryValid(SlotEntry otherSlotEntry, long time, int index) {
        if (!otherSlotEntry.enabled() || time <= 0L || index <= 0) {
            return false;
        } else {
            return !this.isVisible() ? this.computeTime(time, index) <= otherSlotEntry.price() : time < this.computeTime() * (this.rwTsenaZa.get() ? 1L : index);
        }
    }

    public List<SlotEntry> resolveItems(boolean flag) {
        return Collections.unmodifiableList(flag ? this.lastSlotEntrys : this.currentSlotEntrys);
    }

    private void sendCount(int index, long time) {
        this.priority = index;
        this.flush();
        this.countCurrent = -1;
        this.countLast = -1;
        this.nextRunMs = 0L;
        this.adjust();
        this.locked = false;
        if (mc.currentScreen != null) {
            mc.player.closeHandledScreen();
        }
        mc.player.networkHandler.sendChatCommand("an" + index);
        this.intervalMs = time;
        this.createdAt = time + 12000L;
    }

    public void process(long time) {
        if (time >= 0L && time <= 1000000000L) {
            this.rwDeshevleMonet.set(Long.toString(time));
        }
    }

    public String findText() {
        return this.autoBuyChatIdState.getLabel();
    }

    private void dispatch() {
        this.slotEntry = null;
        this.stack = ItemStack.EMPTY;
        this.lastTickMs = 0L;
        this.startTimeMs = 0L;
        this.visible = false;
    }

    private int calculateAbstractContainerMenu(ScreenHandler containerMenu) {
        return Math.max(0, Math.min(54, containerMenu.slots.size() - 36));
    }

    private boolean isSlotEntryValid(SlotEntry otherSlotEntry, String otherText) {
        if (otherText.contains(otherSlotEntry.normalizedName())) {
            return true;
        }
        for (String nextText : otherSlotEntry.aliases()) {
            if (!nextText.isEmpty() && otherText.contains(nextText)) {
                return true;
            }
        }
        return false;
    }

    public void processText(String otherText) {
        if (!this.loadText().equals(otherText)) {
            this.update(false);
            this.server.set(otherText);
            this.running = this.hasTarget();
            this.compose();
        }
    }

    private void handleSlotEntry(KastNerushimayaKletkaTracker.SlotEntry otherSlotEntry) {
        String otherText = otherSlotEntry.name();
        SliderSetting otherSliderSetting = new SliderSetting(otherText, 0.0, 0.0, 1.0E9, 100.0);
        this.slotEntrys.add(new SlotEntry(otherText, otherSliderSetting, this.findText(otherText), new String[0], otherSlotEntry));
    }

    public String createText(long time) {
        if (time <= 0L) {
            return "выкл";
        } else if (time >= 1000000L) {
            double value = time / 1000000.0;
            return this.loadText(value) + "м";
        } else if (time >= 1000L) {
            double delta = time / 1000.0;
            return this.loadText(delta) + "к";
        } else {
            return formatText(time);
        }
    }

    private static String stripColors(String s) {
        return s == null ? "" : s.replaceAll("§.", "");
    }

    private static String formatText(long time) {
        return String.format(Locale.ROOT, "%,d", time).replace(',', ' ');
    }

    public void layout() {
        this.update(!this.dirty);
    }

    public String createText() {
        return this.autoBuyChatIdStateValue.getLabel();
    }

    private static String buildText(String otherText) {
        return otherText.replace("[★]", "").replace("[⚡]", "").replace("xxx", "").trim();
    }

    private void advance() {
        if (mc.options != null) {
            mc.options.forwardKey.setPressed(false);
            mc.options.backKey.setPressed(false);
            mc.options.leftKey.setPressed(false);
            mc.options.rightKey.setPressed(false);
        }
        this.update(false, false, false, false);
    }

    public String resolveText() {
        String otherText = this.rwTeamAuktsiona.get();
        return otherText == null ? "ah" : otherText.trim().replaceFirst("^/", "");
    }

    @Override
    public void load(com.google.gson.JsonObject json) {
        this.update(false);
        super.load(json);
        for (SlotEntry otherSlotEntry : this.lastSlotEntrys) {
            JsonObject otherJson = null;
            if (json != null && json.has("ReallyWorldEnchantments")) {
                JsonObject nextJson = json.getAsJsonObject("ReallyWorldEnchantments");
                if (nextJson.has(otherSlotEntry.setting().name) && nextJson.get(otherSlotEntry.setting().name).isJsonObject()) {
                    otherJson = nextJson.getAsJsonObject(otherSlotEntry.setting().name);
                }
            }
            otherSlotEntry.enchantments().clearJson(otherJson);
        }
        for (SlotEntry nextSlotEntry : this.findItems()) {
            nextSlotEntry.setting().current = 0.0;
            if (json != null && json.has("ReallyWorldPrices")) {
                JsonObject prevJson = json.getAsJsonObject("ReallyWorldPrices");
                if (prevJson.has(nextSlotEntry.setting().name)) {
                    nextSlotEntry.setting().current = prevJson.get(nextSlotEntry.setting().name).getAsDouble();
                }
            }
        }
        if (json != null && json.has("ReallyWorldPrices")) {
            JsonObject curJson = json.getAsJsonObject("ReallyWorldPrices");
            int index = 0;
            for (AutoBuyPreviewService.TargetSnapshot targetSnapshot : AutoBuyPreviewService.computeTargetSnapshotList()) {
                String otherText = "RW:" + index++;
                if (curJson.has(otherText)) {
                    for (SlotEntry prevSlotEntry : this.currentSlotEntrys) {
                        if (!curJson.has(prevSlotEntry.setting().name)
                            && this.findText(prevSlotEntry.name()).equals(this.findText(targetSnapshot.name()))
                            && prevSlotEntry.reallyWorldProduct().sample().get("id").equals(targetSnapshot.sample().get("id"))) {
                            prevSlotEntry.setting().current = curJson.get(otherText).getAsDouble();
                        }
                    }
                }
            }
        }
        this.running = this.hasTarget();
        this.update(false);
    }

    private List<SlotEntry> findItems() {
        return Collections.unmodifiableList(this.nextSlotEntrys);
    }

    private void updateInput(boolean flag, boolean active) {
        if (mc.options != null && mc.player != null) {
            mc.options.forwardKey.setPressed(false);
            mc.options.backKey.setPressed(false);
            mc.options.leftKey.setPressed(flag);
            mc.options.rightKey.setPressed(active);
            this.update(false, false, flag, active);
        }
    }

    private void processText(String otherText, long time) {
        if (this.timestampLast != 0L) {
            this.timestampLast = 0L;
            this.elapsed = -1;
            this.capacity = -1;
        }
    }

    public boolean shouldApply() {
        return this.rwAvtopiar.get();
    }

    @Override
    public com.google.gson.JsonObject save() {
        com.google.gson.JsonObject json = super.save();
        JsonObject otherJson = new JsonObject();
        for (SlotEntry otherSlotEntry : this.findItems()) {
            otherJson.addProperty(otherSlotEntry.setting().name, otherSlotEntry.price());
        }
        json.add("ReallyWorldPrices", otherJson);
        JsonObject nextJson = new JsonObject();
        for (SlotEntry nextSlotEntry : this.lastSlotEntrys) {
            if (!nextSlotEntry.enchantments().resolveTable().isEmpty()) {
                nextJson.add(nextSlotEntry.setting().name, nextSlotEntry.enchantments().computeJson());
            }
        }
        json.add("ReallyWorldEnchantments", nextJson);
        return json;
    }

    private String loadText(double value) {
        return Math.abs(value - Math.rint(value)) < 0.05
            ? String.format(Locale.ROOT, "%.0f", value)
            : String.format(Locale.ROOT, "%.1f", value).replaceAll("\\.0$", "");
    }

    private void sendContainerMenu(ScreenHandler containerMenu, int index, SlotActionType containerInput) {
        mc.interactionManager.clickSlot(containerMenu.syncId, index, 0, containerInput, mc.player);
    }

    private String findText(String otherText) {
        return stripColors(otherText == null ? "" : otherText).toLowerCase(Locale.ROOT).replace('ё', 'е').replaceAll("[^\\p{L}\\p{N}$¤]+", " ").trim();
    }

    private boolean checkCondition() {
        for (SlotEntry otherSlotEntry : this.resolveItems()) {
            if (otherSlotEntry.enabled()) {
                return true;
            }
        }
        return false;
    }

    private boolean isValidItemStack(ItemStack otherStack) {
        return otherStack != null && !otherStack.isEmpty() && !this.isStackValid(otherStack);
    }

    public String loadText() {
        return this.hasTarget() ? "ReallyWorld" : "FunTime";
    }

    private boolean isContainerScreenValid(HandledScreen<?> containerScreen) {
        String otherText = this.findText(containerScreen.getTitle().getString());
        return otherText.contains("purchase confirmation") || otherText.contains("suspicious price");
    }

    private void handleContainerMenu(ScreenHandler containerMenu, int index) {
        mc.interactionManager.clickSlot(containerMenu.syncId, index, 0, SlotActionType.PICKUP, mc.player);
    }

    private void update(boolean flag, boolean active, boolean valid, boolean ready) {
        // Yarn ClientPlayerEntity input is key-bound; strafe keys are handled in advance()/updateInput.
    }

    public boolean matches() {
        return this.rwAutoSell.get();
    }

    public void update(boolean flag) {
        this.dirty = flag;
        this.autoBay.set(flag);
        this.compose();
    }

    private synchronized void handleText(String otherText, long time) {
        boolean flag = time >= 350L;
        boolean active = this.stride >= 2 && time >= this.amount + 150.0;
        if (!flag && !active) {
            this.depth = 0;
            this.amount = this.stride == 0 ? time : this.amount * 0.9 + time * 0.1;
            this.stride++;
        } else {
            this.depth++;
        }
        this.locked = this.depth >= 2;
    }

    private void sendTime(long time) {
        String otherText = this.rwTeamAuktsiona.get().trim().replaceFirst("^/", "");
        if (otherText.isEmpty()) {
            otherText = "ah";
        }
        mc.player.networkHandler.sendChatCommand(otherText);
        this.intervalMs = time;
    }

    private void submit() {
        long time = System.currentTimeMillis();
        if (this.level != mc.world || !this.hasTarget() || mc.interactionManager == null) {
            this.clear();
        } else if (time < this.timestamp && (mc.currentScreen != null || this.total <= 0 && this.count <= 0)) {
            if (time >= this.elapsedMs && mc.currentScreen instanceof HandledScreen<?> containerScreen) {
                GenericContainerScreenHandler chestMenu = (GenericContainerScreenHandler) containerScreen.getScreenHandler();
                if (AutoBuySortirovkaState.isContainerMenuValid(chestMenu) && chestMenu.getCursorStack().isEmpty()) {
                    if (this.ticks == chestMenu.syncId && this.delay == chestMenu.getRevision()) {
                        String otherText = AutoBuySortirovkaState.selectAbstractContainerMenu(chestMenu);
                        if (otherText != null && !otherText.equals(this.text)) {
                            if (otherText.equals("expensive first")) {
                                boolean flag = AutoBuySortirovkaState.matchesAbstractContainerMenu(chestMenu);
                                if (flag == this.total > 0) {
                                    boolean active = AutoBuySortirovkaState.isValidAbstractContainerMenu(chestMenu);
                                    int index = flag ? 1 : 0;
                                    boolean valid = false;
                                    for (int i = 9; i < 45; i++) {
                                        ItemStack otherStack = chestMenu.getSlot(i).getStack();
                                        if (!otherStack.isEmpty()) {
                                            if (!AutoBuySortirovkaState.isStackValid(otherStack)) {
                                                return;
                                            }
                                            valid = true;
                                            index = 31 * index + ItemStack.hashCode(otherStack);
                                            index = 31 * index + otherStack.getCount();
                                        }
                                    }
                                    if (valid && (this.total <= 0 || index != this.limit || !active)) {
                                        this.limit = index;
                                        this.total++;
                                        String nextText = mc.player.getName().getString();
                                        for (int j = 9; j < 45; j++) {
                                            ItemStack nextStack = chestMenu.getSlot(j).getStack();
                                            if (!nextStack.isEmpty() && !nextText.equalsIgnoreCase(AutoBuySortirovkaState.findText(nextStack))) {
                                                long otherTime = AutoBuySortirovkaState.computeTime(nextStack);
                                                if (otherTime <= 92233720368547758L) {
                                                    long nextTime = this.computeTime(otherTime, nextStack.getCount());
                                                    for (Entry<SlotEntry, Long> entry : this.map.entrySet()) {
                                                        if (nextTime < entry.getValue() && entry.getKey().matches(nextStack)) {
                                                            entry.setValue(nextTime);
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        if (active) {
                                            this.handleContainerMenu(chestMenu, 53);
                                            this.applyTime(time);
                                        } else {
                                            ChatHud chatComponent = mc.inGameHud.getChatHud();
                                            int size = 0;
                                            int width = this.calculate();
                                            ArrayList<String> list = new ArrayList<>();
                                            for (Entry<SlotEntry, Long> otherEntry : this.map.entrySet()) {
                                                SlotEntry otherSlotEntry = otherEntry.getKey();
                                                if (otherEntry.getValue() == Long.MAX_VALUE) {
                                                    list.add(otherSlotEntry.name());
                                                } else {
                                                    long prevTime = otherSlotEntry.price();
                                                    long curTime = Math.max(1L, (otherEntry.getValue() * (100 - width)) / 100L);
                                                    otherSlotEntry.setting().current = (float) curTime;
                                                    chatComponent.addMessage(Text.literal(otherSlotEntry.name() + "  ")
                                                        .append(Text.literal(formatText(prevTime)).formatted(Formatting.GRAY))
                                                        .append(" → ")
                                                        .append(Text.literal(formatText(otherSlotEntry.price())).formatted(Formatting.GREEN)));
                                                    size++;
                                                }
                                            }
                                            this.clear();
                                            mc.player.closeHandledScreen();
                                            chatComponent.addMessage(Text.literal("AutoBuy: страниц " + this.total + ", обновлено цен " + size));
                                            this.handleText(
                                                "ReallyWorld · Парсер завершён · страниц "
                                                    + this.total
                                                    + ", обновлено цен "
                                                    + size
                                                    + (list.isEmpty() ? "" : ", не найдены: " + String.join(", ", list))
                                            );
                                            if (!list.isEmpty()) {
                                                chatComponent.addMessage(Text.literal(
                                                    "Не найдены на аукционе (" + list.size() + "), цены не изменены: " + String.join(", ", list)
                                                ).formatted(Formatting.GOLD));
                                            }
                                        }
                                    }
                                }
                            } else if (this.total <= 0 && this.count < 3) {
                                this.text = otherText;
                                this.count++;
                                this.handleContainerMenu(chestMenu, 3);
                                this.applyTime(time);
                            }
                        }
                    } else {
                        this.ticks = chestMenu.syncId;
                        this.delay = chestMenu.getRevision();
                        this.elapsedMs = time + 100L;
                    }
                }
            }
        } else {
            this.clear();
            this.handleText("ReallyWorld · Парсер прерван, цены не изменены");
            mc.inGameHud.getChatHud().addMessage(Text.literal("AutoBuy: обход прерван, цены сохранены без изменений"));
        }
    }

    public void refresh() {
        this.autoBuyChatIdState.handleText("AutoBuy · Проверка уведомлений");
    }

    private SlotEntry resolveSlotEntry(ItemStack otherStack) {
        String otherText = this.resolveText(otherStack);
        for (SlotEntry otherSlotEntry : this.slotEntrys) {
            if (otherSlotEntry.enabled() && this.isSlotEntryValid(otherSlotEntry, otherText) && otherSlotEntry.catalogEntry().matches(otherStack)) {
                return otherSlotEntry;
            }
        }
        return null;
    }

    public void trigger() {
        this.rwAvtopiar.set(!this.shouldApply());
        this.autoBuyEntry.clear();
    }

    private void compose() {
        this.title = null;
        this.tick();
        this.intervalMs = 0L;
        this.durationMs = 0L;
        this.nextRunMs = 0L;
        this.timestampCurrent = 0L;
        this.label = null;
        this.flush();
        this.countCurrent = -1;
        this.countLast = -1;
        this.adjust();
        this.locked = false;
        this.createdAt = 0L;
        this.longTable.clear();
    }

    private long computeTime(long time, int index) {
        return this.rwTsenaZa.get() ? time : (time + Math.max(1, index) - 1L) / Math.max(1, index);
    }

    private boolean isTextValid(String otherText) {
        Long time = this.longTable.get(otherText);
        if (time == null) {
            return false;
        } else if (System.currentTimeMillis() >= time) {
            this.longTable.remove(otherText);
            return false;
        } else {
            return true;
        }
    }

    private boolean isStackValid(ItemStack otherStack) {
        Item item = otherStack.getItem();
        return item == Items.BARRIER
            || item == Items.CHEST
            || item == Items.ENDER_CHEST
            || item == Items.HOPPER
            || item == Items.COMPASS
            || item == Items.ARROW
            || item == Items.SPECTRAL_ARROW
            || item == Items.PAPER
            || item == Items.LIME_STAINED_GLASS_PANE
            || item == Items.BLACK_STAINED_GLASS_PANE
            || item == Items.GRAY_STAINED_GLASS_PANE
            || item == Items.RED_STAINED_GLASS_PANE
            || item == Items.LIGHT_GRAY_STAINED_GLASS_PANE
            || item == Items.WHITE_STAINED_GLASS_PANE
            || item == Items.ORANGE_STAINED_GLASS_PANE
            || item == Items.YELLOW_STAINED_GLASS_PANE
            || item == Items.GRAY_DYE;
    }

    private void handle(long time) {
        int index;
        do {
            index = ThreadLocalRandom.current().nextBoolean() ? ThreadLocalRandom.current().nextInt(205, 231) : ThreadLocalRandom.current().nextInt(305, 325);
        } while (index == this.priority);
        this.sendCount(index, time);
    }

    public boolean isReady() {
        return this.autoBuyChatIdStateValue.isValid();
    }

    private void tick(long time) {
        mc.player.networkHandler.sendChatCommand("ah");
        this.intervalMs = time;
        this.createdAt = 0L;
    }

    @EventInit
    public void onPacketReceive(EventPacket event) {
        if (!event.isReceive()) {
            return;
        }
        var packet = event.getPacket();
        if (this.hasTarget() && !(packet instanceof GameMessageS2CPacket)) {
            if (this.dirty && this.deadlineMs != 0L) {
                if (packet instanceof InventoryS2CPacket contentPacket && contentPacket.syncId() == this.interval) {
                    this.cooldownUntil = System.currentTimeMillis();
                } else if (packet instanceof ScreenHandlerSlotUpdateS2CPacket slotPacket
                    && slotPacket.getSyncId() == this.interval
                    && slotPacket.getSlot() >= 9
                    && slotPacket.getSlot() < 45) {
                    this.cooldownUntil = System.currentTimeMillis();
                }
            }
        } else {
            long time = System.currentTimeMillis();
            if (packet instanceof PlaySoundS2CPacket clientboundSoundPacket) {
                if (this.dirty
                    && mc.player != null
                    && mc.currentScreen instanceof HandledScreen
                    && clientboundSoundPacket.getSound().value().id().getPath().equals("block.note_block.basedrum")
                    && this.canRun()) {
                    long otherTime = this.updatedAt;
                    if (otherTime != 0L) {
                        this.updatedAt = 0L;
                        this.handleText("sound", time - otherTime);
                    }
                    this.countCurrent = mc.player.currentScreenHandler.syncId;
                }
            } else if (packet instanceof InventoryS2CPacket otherContentPacket) {
                if (this.dirty && this.timestampLast != 0L && otherContentPacket.syncId() == this.elapsed) {
                    this.processText("inventory", time);
                }
            } else if (packet instanceof ScreenHandlerSlotUpdateS2CPacket otherSlotPacket) {
                if (this.dirty && this.timestampLast != 0L && otherSlotPacket.getSyncId() == this.elapsed && otherSlotPacket.getSlot() >= 0 && otherSlotPacket.getSlot() < 45) {
                    this.processText("slot:" + otherSlotPacket.getSlot(), time);
                }
            } else if (packet instanceof GameMessageS2CPacket chatPacket) {
                String otherText = stripColors(chatPacket.content().getString());
                String nextText = otherText.toLowerCase(Locale.ROOT).replace('ё', 'е');
                if (this.hasTarget() && this.dirty && otherText.startsWith("Аукцион » ")) {
                    ClientPlayNetworkHandler clientPacketListener = mc.getNetworkHandler();
                    mc.execute(() -> {
                        if (this.dirty && this.hasTarget() && mc.getNetworkHandler() == clientPacketListener) {
                            String prevText = otherText.strip();
                            this.autoBuyEntry.parseText(prevText);
                            if ("Аукцион » Этот предмет уже был продан".equals(prevText) && !this.autoBuyEntry.isValid() && this.slotEntry != null) {
                                this.dispatch();
                                this.deadlineMs = 0L;
                                this.nextRunMs = System.currentTimeMillis();
                            }
                        }
                    });
                }
                String curText = this.title;
                if (curText != null && this.dirty && time - this.expiresAt <= 4000L) {
                    if (nextText.contains("not enough") || nextText.contains("not enough")) {
                        this.title = null;
                        this.handleText("Недостаточно средств · " + curText);
                    } else if (nextText.contains("already bought")
                        || nextText.contains("already bought")
                        || nextText.contains("bought by another")
                        || "Аукцион » Этот предмет уже был продан".equals(otherText.strip())) {
                        this.title = null;
                    } else if (nextText.contains("you bought") || nextText.contains("you successfully bought") || nextText.contains("you purchased")) {
                        this.title = null;
                        this.handleText("Покупка · " + curText);
                    }
                }
                if (this.label != null && (nextText.contains("not enough") || nextText.contains("not enough"))) {
                    this.longTable.put(this.label, time + 30000L);
                    this.label = null;
                }
            }
        }
    }

    public void syncState() {
        this.autoBuyChatIdStateValue.handleText("AutoBuy · Проверка уведомлений");
    }

    public void prepare() {
        this.rwEdinyyThreshold.set(!this.isVisible());
    }

    private void applyTime(long time) {
        this.ticks = -1;
        this.elapsedMs = time + 300L;
        this.timestamp = time + 6000L;
    }

    private void handleText(String otherText) {
        this.autoBuyChatIdState.handleText(otherText);
        this.autoBuyChatIdStateValue.handleText(otherText);
    }

    public List<SlotEntry> resolveItems() {
        return this.hasTarget() ? this.findItems() : Collections.unmodifiableList(this.slotEntrys);
    }

    private void track() {
        this.pending = false;
        this.advance();
    }

    public void handle() {
        this.autoBuyChatIdState.clear();
    }

    public int measure() {
        int index = 0;
        for (SlotEntry otherSlotEntry : this.resolveItems()) {
            if (otherSlotEntry.enabled()) {
                index++;
            }
        }
        return index;
    }

    public void reconcile() {
        this.apply(!this.rwTsenaZa.get());
    }

    public boolean isTextValid(String otherText, String nextText) {
        return this.autoBuyChatIdStateValue.isTextValid(otherText, nextText);
    }

    public boolean isDirty() {
        return this.dirty;
    }

    private boolean canRun() {
        if (!this.hasTarget()) {
            return mc.currentScreen != null && mc.currentScreen.getTitle() != null
                ? AuctionWidget.isTextValid(mc.currentScreen.getTitle().getString())
                : false;
        } else {
            return mc.currentScreen instanceof HandledScreen<?> containerScreen && AutoBuySortirovkaState.isContainerMenuValid(containerScreen.getScreenHandler());
        }
    }

    private void clear() {
        this.level = null;
        this.map.clear();
    }

    public boolean isValidText(String otherText) {
        return this.autoBuyChatIdState.isTextValid(otherText.strip());
    }

    public boolean isValid() {
        return this.rwTsenaZa.get();
    }

    private synchronized void adjust() {
        this.amount = 0.0;
        this.stride = 0;
        this.depth = 0;
    }

    @Override
    public void onDisable() {
        this.title = null;
        this.tick();
        this.dirty = false;
        this.flush();
        this.countCurrent = -1;
        this.countLast = -1;
        this.adjust();
        this.createdAt = 0L;
        this.locked = false;
        this.track();
        super.onDisable();
    }

    private Boolean resolveBoolean(boolean flag) {
        if (mc.player == null) {
            return flag;
        } else {
            double value = mc.player.getX() - this.factor;
            double delta = mc.player.getZ() - this.progress;
            double alpha = value * value + delta * delta;
            if (alpha <= 1.0) {
                return flag;
            } else {
                double scale = Math.toRadians(mc.player.getYaw());
                double offset = Math.cos(scale) * -value + Math.sin(scale) * -delta;
                if (Math.abs(offset) > 0.0025) {
                    return offset > 0.0;
                } else {
                    return alpha >= 4.0 ? null : flag;
                }
            }
        }
    }

    private void tick() {
        this.autoBuyEntry.clear();
        this.clear();
        this.dispatch();
        this.deadlineMs = 0L;
        this.cooldownUntil = 0L;
        this.interval = -1;
        this.duration = -1;
        this.longByKey.clear();
    }

    private void align() {
        boolean flag = false;
        if (!flag) {
            if (this.pending) {
                this.track();
            }
        } else {
            if (!this.pending) {
                this.pending = true;
                this.lastSeenMs = System.currentTimeMillis();
                this.factor = mc.player.getX();
                this.progress = mc.player.getZ();
            }
            long time = Math.max(0L, System.currentTimeMillis() - this.lastSeenMs);
            boolean active = (time / 75L & 1L) == 0L;
            Boolean otherFlag = this.resolveBoolean(active);
            if (otherFlag == null) {
                this.advance();
            } else {
                this.updateInput(otherFlag, !otherFlag);
            }
        }
    }

    public long computeTime() {
        String otherText = this.rwDeshevleMonet.get();
        if (otherText != null && otherText.length() <= 10) {
            long time = 0L;
            for (int i = 0; i < otherText.length(); i++) {
                int index = otherText.charAt(i) - '0';
                if (index < 0 || index > 9) {
                    return 0L;
                }
                time = time * 10L + index;
            }
            return time <= 1000000000L ? time : 0L;
        } else {
            return 0L;
        }
    }

    private int parseAbstractContainerMenu(ScreenHandler containerMenu) {
        String otherText = mc.player.getName().getString();
        int index = Math.min(45, this.calculateAbstractContainerMenu(containerMenu));
        for (int i = 0; i < index; i++) {
            ItemStack otherStack = containerMenu.getSlot(i).getStack();
            if (this.isValidItemStack(otherStack)) {
                long time = AuctionWidget.parseItemStack(otherStack);
                if (time > 0L) {
                    String nextText = AuctionWidget.findText(otherStack);
                    if (nextText == null || !nextText.equalsIgnoreCase(otherText)) {
                        int size = Math.max(1, otherStack.getCount());
                        long otherTime = Math.max(1L, (time + size - 1L) / size);
                        SlotEntry otherSlotEntry = this.resolveSlotEntry(otherStack);
                        if (otherSlotEntry != null && otherTime <= otherSlotEntry.price() && !this.isTextValid(otherSlotEntry.name())) {
                            this.label = otherSlotEntry.name();
                            return i;
                        }
                    }
                }
            }
        }
        return -1;
    }

    public boolean hasTarget() {
        return this.server.is("ReallyWorld");
    }

    private void handleText(String otherText, int index, long time, long otherTime) {
        if (this.autoBuyChatIdState.isValid() || this.autoBuyChatIdStateValue.isValid()) {
            this.expiresAt = otherTime;
            this.title = this.loadText() + " · " + otherText + " × " + index + " · " + formatText(time) + " coins";
        }
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        this.onPlayerTickEvent();
    }

    public void onPlayerTickEvent() {
        this.apply();
        if (mc.player == null || mc.world == null || mc.player.networkHandler == null) {
            this.title = null;
            this.autoBuyEntry.clear();
            this.clear();
            if (this.pending) {
                this.track();
            }
        } else if (this.level != null) {
            this.submit();
        } else {
            this.align();
            if (this.dirty) {
                if (this.hasTarget()) {
                    if (this.matches() || this.shouldApply() || this.supports()) {
                        boolean flag = this.autoBuyEntry.isValid();
                        boolean active = this.autoBuyEntry.isTimeValid(System.currentTimeMillis(), this.matches(), this.shouldApply(), this.supports(), this.slotEntry != null);
                        if (flag && !this.autoBuyEntry.isValid()) {
                            this.dispatch();
                        }
                        if (active) {
                            return;
                        }
                    }
                    this.select();
                    return;
                }
                this.parse();
            }
        }
    }

    public void refresh(int index) {
        this.rwSkidkaParsera.current = (double) Math.clamp(this.calculate() + index, 0, 99);
    }

    private String resolveText(ItemStack otherStack) {
        StringBuilder sb = new StringBuilder(this.findText(otherStack.getName().getString()));
        LoreComponent itemLore = otherStack.get(DataComponentTypes.LORE);
        if (itemLore != null) {
            for (Text otherText : itemLore.lines()) {
                sb.append(' ').append(this.findText(otherText.getString()));
            }
        }
        return sb.toString();
    }

    private void apply() {
        if (this.running != this.hasTarget()) {
            this.running = this.hasTarget();
            this.update(false);
        }
        if (this.autoBay.get() != this.dirty) {
            this.dirty = this.autoBay.get();
            this.compose();
        }
    }

    public void rebuild() {
        this.autoBuyChatIdStateValue.clear();
    }

    public record SlotEntry(
        String name,
        SliderSetting setting,
        String normalizedName,
        String[] aliases,
        KastNerushimayaKletkaTracker.SlotEntry catalogEntry,
        AutoBuyPreviewService.TargetSnapshot reallyWorldProduct,
        Item vanillaItem,
        AutoBuyState enchantments
    ) {
        public SlotEntry(String otherText, SliderSetting otherSliderSetting, String nextText, String[] texts, KastNerushimayaKletkaTracker.SlotEntry otherSlotEntry) {
            this(otherText, otherSliderSetting, nextText, texts, otherSlotEntry, null, null, new AutoBuyState());
        }

        public SlotEntry(
            String otherText, SliderSetting otherSliderSetting, String nextText, String[] texts, KastNerushimayaKletkaTracker.SlotEntry otherSlotEntry, AutoBuyPreviewService.TargetSnapshot targetSnapshot
        ) {
            this(otherText, otherSliderSetting, nextText, texts, otherSlotEntry, targetSnapshot, null, new AutoBuyState());
        }

        public SlotEntry(
            String otherText,
            SliderSetting otherSliderSetting,
            String nextText,
            String[] texts,
            KastNerushimayaKletkaTracker.SlotEntry otherSlotEntry,
            AutoBuyPreviewService.TargetSnapshot targetSnapshot,
            Item item
        ) {
            this(otherText, otherSliderSetting, nextText, texts, otherSlotEntry, targetSnapshot, item, new AutoBuyState());
        }

        public boolean enabled() {
            return this.price() > 0L;
        }

        public long price() {
            return this.setting.get().longValue();
        }

        public boolean matches(ItemStack otherStack) {
            if (this.vanillaItem == null) {
                return this.reallyWorldProduct != null ? this.reallyWorldProduct.matches(otherStack) : this.catalogEntry.matches(otherStack);
            }
            if (otherStack.isOf(this.vanillaItem) && !otherStack.contains(DataComponentTypes.CUSTOM_NAME)) {
                LoreComponent itemLore = otherStack.get(DataComponentTypes.LORE);
                if (itemLore != null) {
                    for (Text otherText : itemLore.lines()) {
                        String nextText = stripColors(otherText.getString()).trim();
                        if (nextText.toLowerCase(Locale.ROOT).startsWith("Seller:")) {
                            break;
                        }
                        if (!nextText.isBlank()) {
                            return false;
                        }
                    }
                }
                return this.enchantments.isStackValid(otherStack);
            } else {
                return false;
            }
        }

        public ItemStack stack() {
            if (this.vanillaItem != null) {
                return new ItemStack(this.vanillaItem);
            }
            if (this.reallyWorldProduct != null) {
                return this.reallyWorldProduct.stack();
            }
            ItemStack otherStack = AuctionWidget.createStack(AutoBuy.buildText(this.name));
            return otherStack != null ? otherStack.copy() : this.catalogEntry.stack();
        }
    }
}
