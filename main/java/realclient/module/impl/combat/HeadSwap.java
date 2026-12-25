package realclient.module.impl.combat;

import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.utils.chat.ClientChat;
import realclient.utils.combat.ServerActionCoordinator;
import realclient.utils.rotation.impl.MoveComponent;

/**
 * Swaps between the two selected helmet/cosmetic types.
 * The swap itself reuses SphereHelper's AutoSwap legit flow: take the server-action
 * lock, stop movement with MoveComponent, wait a tick for the stop to apply, then
 * swap the helmet slot — so it lands while running instead of being rejected.
 * (The old instant "Normal"/"Bypass" clicks while moving never landed on Grim.)
 */
@IModule(name = "HeadSwap", description = "Быстро меняет выбранные предметы на голове", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class HeadSwap extends Module {
    private enum Phase { IDLE, LOCKED, VERIFY }

    private static final String LOCK_OWNER = "HeadSwap";
    private static final long LOCK_TIMEOUT_MS = 300L;
    private static final int MAX_ATTEMPTS = 3;

    private final BindSettings swapKey = new BindSettings("Клавиша свапа", -1);
    private final ModeSetting firstHelmet = new ModeSetting("Первый предмет", "Sphere", "Sphere", "Helmet", "Голова Джека", "Супермен", "Голова");
    private final ModeSetting secondHelmet = new ModeSetting("Второй предмет", "Helmet", "Sphere", "Helmet", "Голова Джека", "Супермен", "Голова");
    private final BooleanSetting notifications = new BooleanSetting("Уведомление", true);
    private boolean wasDown;

    private Phase phase = Phase.IDLE;
    private String wantedType;
    private int sourceSlot = -1;
    private int attempts;
    private long phaseAt;
    private boolean lockHeld;
    private boolean lockApplied;
    private long lockStartTime;

    public HeadSwap() {
        addSettings(new Setting[]{swapKey, firstHelmet, secondHelmet, notifications});
    }

    @Override
    public void onDisable() {
        clearLock();
        this.phase = Phase.IDLE;
        this.sourceSlot = -1;
        this.wasDown = false;
        super.onDisable();
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.interactionManager == null) {
            clearLock();
            this.phase = Phase.IDLE;
            this.wasDown = false;
            return;
        }
        boolean down = swapKey.isPressed();
        boolean edge = down && !wasDown;
        this.wasDown = down;

        long now = System.currentTimeMillis();
        switch (this.phase) {
            case IDLE -> {
                if (edge && mc.currentScreen == null) start();
            }
            case LOCKED -> {
                if (tickLockedSwap(now)) {
                    this.phase = Phase.VERIFY;
                    this.phaseAt = now + 200L;
                }
            }
            case VERIFY -> {
                if (now >= this.phaseAt) {
                    ItemStack equipped = mc.player.playerScreenHandler.slots.get(5).getStack();
                    if (matches(equipped, this.wantedType)) {
                        if (notifications.get()) ClientChat.info("HeadSwap", "Head item replaced");
                        this.phase = Phase.IDLE;
                        this.sourceSlot = -1;
                    } else if (this.attempts < MAX_ATTEMPTS) {
                        this.attempts++;
                        this.phase = Phase.LOCKED;
                    } else {
                        if (notifications.get()) ClientChat.info("HeadSwap", "Head swap keeps failing, giving up");
                        this.phase = Phase.IDLE;
                        this.sourceSlot = -1;
                    }
                }
            }
        }
    }

    private void start() {
        if (ServerActionCoordinator.isCombatBlocked()
                || AutoTotem.INSTANCE != null && AutoTotem.INSTANCE.shouldPrioritizeInventorySwap()) {
            return;
        }
        var player = mc.player;
        var handler = player.playerScreenHandler;
        if (!handler.getCursorStack().isEmpty()) return;

        ItemStack equipped = handler.slots.get(5).getStack();
        String wanted = matches(equipped, firstHelmet.get()) ? secondHelmet.get() : firstHelmet.get();
        int source = find(wanted);
        if (source < 0 && !equipped.isEmpty()) {
            source = find(matches(equipped, firstHelmet.get()) ? firstHelmet.get() : secondHelmet.get());
            if (source >= 0) wanted = matches(equipped, firstHelmet.get()) ? firstHelmet.get() : secondHelmet.get();
        }
        if (source < 0) {
            if (notifications.get()) ClientChat.info("HeadSwap", "Selected head item not found");
            return;
        }
        this.wantedType = wanted;
        this.sourceSlot = source;
        this.attempts = 1;
        this.phase = Phase.LOCKED;
    }

    /**
     * One tick of SphereHelper's AutoSwap legit flow: acquire the server lock, stop
     * movement, wait a tick for the stop to apply, then swap. True on the swap tick.
     */
    private boolean tickLockedSwap(long now) {
        if (this.lockHeld && !ServerActionCoordinator.isOwnedBy(LOCK_OWNER)) {
            clearLock();
            return false;
        }
        if (ServerActionCoordinator.isCombatBlocked() && !ServerActionCoordinator.isOwnedBy(LOCK_OWNER)) {
            return false;
        }
        if (!this.lockHeld) {
            if (!acquireOrRefreshAction(5)) return false;
            MoveComponent.acquireStop(LOCK_OWNER);
            this.lockHeld = true;
            this.lockApplied = false;
            this.lockStartTime = now;
            return false;
        }
        if (!acquireOrRefreshAction(5)) {
            clearLock();
            return false;
        }
        if (!this.lockApplied) {
            this.lockApplied = true;
            return false;
        }
        if (mc.currentScreen != null) {
            if (now - this.lockStartTime > LOCK_TIMEOUT_MS) clearLock();
            return false;
        }
        performSwap(this.sourceSlot);
        clearLock();
        return true;
    }

    /** Helmet (screen slot 5) swap: single SWAP click from the hotbar, PICKUP triple otherwise. */
    private void performSwap(int source) {
        var player = mc.player;
        var handler = player.playerScreenHandler;
        if (source >= 36 && source <= 44) {
            mc.interactionManager.clickSlot(handler.syncId, 5, source - 36, SlotActionType.SWAP, player);
        } else {
            mc.interactionManager.clickSlot(handler.syncId, source, 0, SlotActionType.PICKUP, player);
            mc.interactionManager.clickSlot(handler.syncId, 5, 0, SlotActionType.PICKUP, player);
            mc.interactionManager.clickSlot(handler.syncId, source, 0, SlotActionType.PICKUP, player);
        }
    }

    private void clearLock() {
        if (this.lockHeld) {
            MoveComponent.releaseStop(LOCK_OWNER);
            this.lockHeld = false;
            this.lockApplied = false;
        }
        if (ServerActionCoordinator.isOwnedBy(LOCK_OWNER)) {
            ServerActionCoordinator.release(LOCK_OWNER, 2);
        }
    }

    private boolean acquireOrRefreshAction(int leaseTicks) {
        if (ServerActionCoordinator.isOwnedBy(LOCK_OWNER)) {
            return ServerActionCoordinator.refresh(LOCK_OWNER, leaseTicks);
        }
        return ServerActionCoordinator.tryAcquire(LOCK_OWNER, leaseTicks);
    }

    private int find(String type) {
        var slots = mc.player.playerScreenHandler.slots;
        for (int slot = 9; slot <= 44; slot++) {
            ItemStack stack = slots.get(slot).getStack();
            if (matches(stack, type)) return slot;
        }
        return -1;
    }

    private static boolean matches(ItemStack stack, String type) {
        if (stack == null || stack.isEmpty()) return false;
        return switch (type) {
            case "Helmet" -> isStandardHelmet(stack);
            case "Голова Джека" -> isJackHead(stack);
            case "Супермен" -> nameContains(stack, "superman", "супер", "сила супермена");
            case "Голова" -> stack.isOf(Items.PLAYER_HEAD);
            case "Sphere" -> stack.isOf(Items.PLAYER_HEAD) && !isJackHead(stack)
                    && !nameContains(stack, "superman", "супер", "сила супермена");
            default -> false;
        };
    }

    private static boolean isStandardHelmet(ItemStack stack) {
        return stack.isOf(Items.NETHERITE_HELMET) || stack.isOf(Items.DIAMOND_HELMET)
                || stack.isOf(Items.IRON_HELMET) || stack.isOf(Items.CHAINMAIL_HELMET)
                || stack.isOf(Items.GOLDEN_HELMET) || stack.isOf(Items.LEATHER_HELMET)
                || stack.isOf(Items.TURTLE_HELMET);
    }

    private static boolean isJackHead(ItemStack stack) {
        if (!stack.isOf(Items.PLAYER_HEAD) && !stack.isOf(Items.CARVED_PUMPKIN) && !stack.isOf(Items.JACK_O_LANTERN)) return false;
        return nameContains(stack, "jack", "джек", "голова джека");
    }

    private static boolean nameContains(ItemStack stack, String... needles) {
        String name = stack.getName().getString().toLowerCase(Locale.ROOT);
        for (String needle : needles) if (name.contains(needle)) return true;
        return false;
    }
}
