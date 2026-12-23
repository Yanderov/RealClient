package realclient.module.impl.misc;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ButtonSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.misc.autosell.MarketPrices;
import realclient.module.impl.misc.autosell.SellPriceScreen;
import realclient.module.impl.misc.autosell.SellPrices;
import realclient.utils.chat.ClientChat;
import realclient.utils.player.MoveUtil;
import realclient.utils.swap.InventoryUtils;

/**
 * Sells the selected items stack by stack. The price in "/market sell <price>" is per item;
 * the server multiplies it by the stack size itself. With the market price source the price
 * for the held item is parsed from /market search first (per item, never a global one).
 */
@IModule(name = "AutoSell", description = "Sell items via /market sell", category = Category.PVE, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoSell extends Module {
    private enum Phase { IDLE, WAIT_HAND, SEARCH, RESULT, COOLDOWN }

    private static final long PAUSE_MS = 60_000L;
    private static final long SEARCH_COOLDOWN_MS = 20_000L;
    private static final int HAND_TIMEOUT = 40;
    private static final int SEARCH_TIMEOUT = 120;

    private final ButtonSetting prices = new ButtonSetting("Open menu", () -> mc.setScreen(new SellPriceScreen()));
    private final ButtonSetting startStop = new ButtonSetting("Start", () -> setState(!enable));
    private final ModeSetting priceSource = new ModeSetting("Price source", "Custom", "Custom", "Market");
    private final ModeSetting marketStrategy = (ModeSetting) new ModeSetting("Strategy", "Cheapest", "Cheapest", "Average", "Undercut")
            .hidden(() -> !priceSource.is("Market"));
    private final SliderSetting delay = new SliderSetting("Delay (s)", 1.0, 0.1, 15.0, 0.1);
    private final BooleanSetting keepEnchanted = new BooleanSetting("Skip enchanted", true);

    private final Map<String, Long> paused = new HashMap<>();
    private final Map<String, Long> searchedAt = new HashMap<>();
    private final Map<String, Integer> failures = new HashMap<>();
    private Phase phase = Phase.IDLE;
    private int wait;
    private int ticks;
    private String targetKey;
    private String targetName;
    private String targetRuName;
    private String targetIdPath;
    private String targetId;
    private int targetCount;
    private int handSlot = -1;
    private int returnSlot = -1;
    private int countBefore;
    private boolean confirmClicked;
    private int confirmWait;
    private boolean handRetried;

    /**
     * Live phase state belongs to stateOwner; other sessions park theirs in savedStates.
     * Foreground and background bots tick this module alternately: one shared phase made
     * the other session overwrite target/hand state every tick, so nothing ever sold.
     */
    private Object stateOwner;
    private final Map<Object, SellSnapshot> savedStates = new IdentityHashMap<>();

    private record SellSnapshot(Phase phase, int waitTicks, int ticks, String targetKey, String targetName,
                                String targetRuName, String targetIdPath, String targetId, int targetCount,
                                int handSlot, int returnSlot, int countBefore,
                                boolean confirmClicked, int confirmWait, boolean handRetried) {
    }

    private SellSnapshot snapshot() {
        return new SellSnapshot(this.phase, this.wait, this.ticks, this.targetKey, this.targetName,
                this.targetRuName, this.targetIdPath, this.targetId, this.targetCount,
                this.handSlot, this.returnSlot, this.countBefore, this.confirmClicked, this.confirmWait,
                this.handRetried);
    }

    private void applySnapshot(SellSnapshot s) {
        this.phase = s != null ? s.phase() : Phase.IDLE;
        this.wait = s != null ? s.waitTicks() : 20;
        this.ticks = s != null ? s.ticks() : 0;
        this.targetKey = s != null ? s.targetKey() : null;
        this.targetName = s != null ? s.targetName() : null;
        this.targetRuName = s != null ? s.targetRuName() : null;
        this.targetIdPath = s != null ? s.targetIdPath() : null;
        this.targetId = s != null ? s.targetId() : null;
        this.targetCount = s != null ? s.targetCount() : 0;
        this.handSlot = s != null ? s.handSlot() : -1;
        this.returnSlot = s != null ? s.returnSlot() : -1;
        this.countBefore = s != null ? s.countBefore() : 0;
        this.confirmClicked = s != null && s.confirmClicked();
        this.confirmWait = s != null ? s.confirmWait() : 0;
        this.handRetried = s != null && s.handRetried();
    }

    private void swapSessionState() {
        Object player = mc.player;
        if (player == null || player == stateOwner) return;
        if (stateOwner != null) savedStates.put(stateOwner, snapshot());
        applySnapshot(savedStates.get(player));
        stateOwner = player;
    }

    public AutoSell() {
        addSettings(new Setting[]{prices, startStop, priceSource, marketStrategy, delay, keepEnchanted});
        MarketPrices.ensureListening();
    }

    @Override
    public void onEnable() {
        swapSessionState();
        startStop.name = "Stop";
        super.onEnable();
        reset();
        this.paused.clear();
        this.failures.clear();
        if (SellPrices.all().isEmpty()) {
            ClientChat.info("AutoSell", "No items selected yet: open 'Open menu' and click items to sell");
        }
    }

    @Override
    public void onDisable() {
        swapSessionState();
        startStop.name = "Start";
        restoreSlot();
        reset();
        super.onDisable();
    }

    private void reset() {
        this.phase = Phase.IDLE;
        this.wait = 20;
        this.ticks = 0;
        this.targetKey = null;
        this.handSlot = -1;
        if (this.stateOwner != null) savedStates.put(this.stateOwner, snapshot());
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.getNetworkHandler() == null || mc.interactionManager == null) return;
        swapSessionState();

        switch (this.phase) {
            case IDLE -> {
                // While walking, do not touch the inventory at all (same as AutoTotem):
                // picking the next item out of the inventory pauses until the player stops.
                if (mc.currentScreen != null || MoveUtil.isMoving()) return;
                if (this.wait > 0) {
                    this.wait--;
                    return;
                }
                prepare();
            }
            case WAIT_HAND -> {
                if (mc.currentScreen != null || MoveUtil.isMoving()) return;
                this.ticks++;
                waitHand();
            }
            case SEARCH -> pollSearch();
            case RESULT -> {
                this.ticks++;
                pollResult();
            }
            case COOLDOWN -> {
                if (this.wait > 0) this.wait--;
                else this.phase = Phase.IDLE;
            }
        }
    }

    /** Picks the next selected stack and gets it into the hand (selecting or swapping it in). */
    private void prepare() {
        int slot = nextSlot();
        if (slot < 0) {
            restoreSlot();
            this.wait = 20;
            return;
        }
        ItemStack stack = mc.player.getInventory().getStack(slot);
        this.targetKey = SellPrices.key(stack);
        this.targetName = stack.getName().getString();
        this.targetRuName = MarketPrices.russianName(stack);
        var id = net.minecraft.registry.Registries.ITEM.getId(stack.getItem());
        this.targetIdPath = id.getPath();
        this.targetId = id.toString();
        this.targetCount = stack.getCount();
        this.handRetried = false;

        if (needsSearch(stack)) {
            this.searchedAt.put(this.targetKey, System.currentTimeMillis());
            MarketPrices.requestSearch(MarketPrices.queryFor(stack));
            this.phase = Phase.SEARCH;
            this.ticks = 0;
            return;
        }

        int selected = mc.player.getInventory().getSelectedSlot();
        if (this.returnSlot < 0) this.returnSlot = selected;
        if (slot < 9) {
            select(slot);
            this.handSlot = slot;
        } else {
            // RW antikits cancel inventory clicks while moving/sprinting: zero the input first.
            InventoryUtils.standStill();
            mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, slot, selected, SlotActionType.SWAP, mc.player);
            this.handSlot = selected;
        }
        this.phase = Phase.WAIT_HAND;
        this.ticks = 0;
    }

    /** The swap/select packet may need a moment to sync: poll the hand instead of trusting it once. */
    private void waitHand() {
        ItemStack hand = mc.player.getMainHandStack();
        if (!hand.isEmpty() && SellPrices.key(hand).equals(this.targetKey)) {
            doSell();
            return;
        }
        if (this.ticks > HAND_TIMEOUT) {
            if (!this.handRetried) {
                // One rejected swap (antikits/Grim) should not pause the item for 15s:
                // retry the hand-off once, pause only if it fails again.
                this.handRetried = true;
                this.phase = Phase.IDLE;
                this.wait = 5;
                this.targetKey = null;
                return;
            }
            this.paused.put(this.targetKey, System.currentTimeMillis() + 15_000L);
            this.phase = Phase.IDLE;
            this.wait = 10;
            this.targetKey = null;
        }
    }

    private void doSell() {
        ItemStack hand = mc.player.getMainHandStack();
        long price = effectivePrice(hand);
        if (price <= 0 || !SellPrices.key(hand).equals(this.targetKey)) {
            this.phase = Phase.IDLE;
            this.wait = 10;
            this.targetKey = null;
            return;
        }
        this.countBefore = hand.getCount();
        // Per-item price: the server itself computes the total for the whole stack.
        mc.getNetworkHandler().sendChatCommand("market sell " + price);
        this.phase = Phase.RESULT;
        this.ticks = 0;
        this.confirmClicked = false;
        this.confirmWait = 0;
    }

    /** Polls the result: confirms the server menu when one appears, then watches the hand stack. */
    private void pollResult() {
        if (mc.currentScreen instanceof HandledScreen<?> screen && !(screen instanceof InventoryScreen)) {
            // A confirm button wins over the title check: a sell-confirmation GUI may itself
            // be titled "market", and closing it would cancel the sale.
            Slot confirm = confirmButton(screen);
            if (confirm != null) {
                if (!this.confirmClicked) {
                    mc.interactionManager.clickSlot(screen.getScreenHandler().syncId, confirm.id, 0, SlotActionType.PICKUP, mc.player);
                    this.confirmClicked = true;
                }
            } else if (isMarketScreen(screen)) {
                // A leftover search GUI, not a confirmation: close it and keep polling the hand.
                mc.player.closeHandledScreen();
            } else if (++this.confirmWait > 30) {
                mc.player.closeHandledScreen();
                finishFail();
                return;
            }
        }

        ItemStack hand = this.handSlot >= 0
                ? mc.player.getInventory().getStack(this.handSlot)
                : mc.player.getMainHandStack();
        boolean sold = hand.isEmpty() || hand.getCount() < this.countBefore
                || !SellPrices.key(hand).equals(this.targetKey);
        if (sold) {
            finishSuccess();
            return;
        }
        if (this.ticks > Math.max(80, delayTicks() + 60)) {
            finishFail();
        }
    }

    /** Waits for a parsed price for the target item, then goes back to the idle loop to sell it. */
    private void pollSearch() {
        this.ticks++;
        if (mc.currentScreen != null && !(mc.currentScreen instanceof HandledScreen<?>)) {
            // The user opened a menu of ours in the meantime: stop searching, do not fight it.
            this.phase = Phase.IDLE;
            this.wait = 10;
            return;
        }
        MarketPrices.Strategy strategy = strategy();
        if (MarketPrices.priceForItem(this.targetName, this.targetRuName, this.targetIdPath, this.targetId, strategy) > 0) {
            // Close our search GUI whatever its title is: the item stats page may be titled
            // with the item name, and leaving it open would stall the IDLE loop forever.
            if (mc.currentScreen instanceof HandledScreen<?> screen && !(screen instanceof InventoryScreen)) {
                mc.player.closeHandledScreen();
            }
            this.phase = Phase.IDLE;
            this.wait = 5;
            return;
        }
        if (this.ticks > SEARCH_TIMEOUT) {
            if (mc.currentScreen instanceof HandledScreen<?> screen && !(screen instanceof InventoryScreen)) {
                mc.player.closeHandledScreen();
            }
            if (SellPrices.all().getOrDefault(this.targetKey, 0L) <= 0) {
                this.paused.put(this.targetKey, System.currentTimeMillis() + SEARCH_COOLDOWN_MS);
                ClientChat.info("AutoSell", "No market price parsed for '" + cleanText(this.targetName) + "', skipping for now");
            }
            this.phase = Phase.IDLE;
            this.wait = 10;
        }
    }

    private void finishSuccess() {
        this.failures.remove(this.targetKey);
        this.targetKey = null;
        this.phase = Phase.COOLDOWN;
        this.wait = delayTicks();
    }

    private void finishFail() {
        String key = this.targetKey;
        if (key != null && this.failures.merge(key, 1, Integer::sum) >= 3) {
            this.failures.remove(key);
            this.paused.put(key, System.currentTimeMillis() + PAUSE_MS);
            ClientChat.info("AutoSell", "Server rejected '" + SellPrices.name(key)
                    + "' (lot limit or price?), will retry in a minute");
        }
        this.targetKey = null;
        this.phase = Phase.COOLDOWN;
        this.wait = 20;
    }

    private int delayTicks() {
        return (int) Math.round(this.delay.get().doubleValue() * 20.0);
    }

    /** True while at least one selected stack still wants selling (bridge API, e.g. CropFarmer InvSell). */
    public boolean hasSellableItems() {
        return mc.player != null && nextSlot() >= 0;
    }

    /** True while a sell/search/cooldown cycle is running (bridge API, e.g. CropFarmer InvSell). */
    public boolean isBusy() {
        if (mc.player != null && mc.player == this.stateOwner) {
            return this.phase != Phase.IDLE;
        }
        SellSnapshot saved = mc.player != null ? this.savedStates.get(mc.player) : null;
        return saved != null && saved.phase() != Phase.IDLE;
    }

    private MarketPrices.Strategy strategy() {
        return this.marketStrategy.is("Average") ? MarketPrices.Strategy.AVG
                : this.marketStrategy.is("Undercut") ? MarketPrices.Strategy.UNDER
                : MarketPrices.Strategy.CHEAPEST;
    }

    /** Effective per-item price: market price for this item, or the custom one from the menu. */
    private long effectivePrice(ItemStack stack) {
        if (stack.isEmpty()) return 0L;
        if (priceSource.is("Market")) {
            long market = MarketPrices.priceForItem(stack, strategy());
            if (market > 0) return market;
        }
        return SellPrices.of(stack);
    }

    private boolean needsSearch(ItemStack stack) {
        if (!priceSource.is("Market")) return false;
        if (!SellPrices.all().containsKey(SellPrices.key(stack))) return false;
        // Market mode must fetch even when a custom price exists: the custom price is only
        // the fallback when parsing comes up empty.
        if (MarketPrices.priceForItem(stack, strategy()) > 0) return false;
        long last = this.searchedAt.getOrDefault(SellPrices.key(stack), 0L);
        return System.currentTimeMillis() - last > SEARCH_COOLDOWN_MS;
    }

    private int nextSlot() {
        long now = System.currentTimeMillis();
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = mc.player.getInventory().getStack(slot);
            if (stack.isEmpty()) continue;
            String key = SellPrices.key(stack);
            if (!SellPrices.all().containsKey(key)) continue;
            if (this.keepEnchanted.get() && stack.hasEnchantments()) continue;
            if (this.paused.getOrDefault(key, 0L) > now) continue;
            if (effectivePrice(stack) <= 0 && !needsSearch(stack)) continue;
            return slot;
        }
        return -1;
    }

    private static boolean isMarketScreen(HandledScreen<?> screen) {
        return MarketPrices.isMarketTitle(screen.getTitle() == null ? "" : screen.getTitle().getString());
    }

    private Slot confirmButton(HandledScreen<?> screen) {
        Slot fallback = null;
        for (Slot slot : screen.getScreenHandler().slots) {
            if (slot.inventory == mc.player.getInventory() || slot.getStack().isEmpty()) continue;
            String name = slot.getStack().getName().getString().replaceAll("§.", "").trim().toLowerCase(Locale.ROOT);
            if (name.contains("подтверд") || name.contains("confirm") || name.contains("продать")
                    || name.contains("sell") || name.contains("выставить")
                    || name.equals("ok") || name.equals("да") || name.equals("yes")
                    || name.equals("✓") || name.equals("✔")) {
                return slot;
            }
            if (name.contains("✓") || name.contains("✔")) fallback = slot;
        }
        return fallback;
    }

    private void select(int slot) {
        mc.player.getInventory().setSelectedSlot(slot);
        mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(slot));
    }

    private void restoreSlot() {
        if (this.returnSlot >= 0 && this.returnSlot <= 8 && mc.player != null && mc.getNetworkHandler() != null) {
            select(this.returnSlot);
        }
        this.returnSlot = -1;
    }

    private static String cleanName(ItemStack stack) {
        return cleanText(stack.getName().getString());
    }

    private static String cleanText(String text) {
        return text == null ? "" : text.replaceAll("§.", "").trim();
    }
}
