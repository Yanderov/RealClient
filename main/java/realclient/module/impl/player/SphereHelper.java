package realclient.module.impl.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.utils.chat.ClientChat;
import realclient.utils.combat.ServerActionCoordinator;
import realclient.utils.player.InventoryActionUtil;
import realclient.utils.rotation.impl.MoveComponent;

/**
 * Uses the selected sphere (Ice/Blood): swaps it into the offhand, sneaks for the configured
 * delay so the server registers the sneak with the sphere held, then swaps it back.
 * Swaps reuse AutoSwap's legit flow: take the AUTO_SWAP server lock, stop movement with
 * MoveComponent, swap via InventoryActionUtil, release — so they land while running too.
 */
@IModule(name = "SphereHelper", description = "Uses the Ice/Blood sphere from the offhand", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class SphereHelper extends Module {
    private enum Phase { IDLE, TO_LOCKED, SNEAK, BACK_LOCKED, VERIFY_BACK }

    private static final String LOCK_OWNER = "SphereHelper";
    private static final long LOCK_TIMEOUT_MS = 300L;
    private static final int MAX_ATTEMPTS = 3;

    private final ModeSetting sphere = new ModeSetting("Sphere", "Ice", "Ice", "Blood");
    private final BindSettings useKey = new BindSettings("Use key", -1);
    private final SliderSetting delay = new SliderSetting("Delay (ms)", 250.0, 0.0, 1000.0, 10.0);
    private final BooleanSetting notifications = new BooleanSetting("Notifications", true);

    private Phase phase = Phase.IDLE;
    private long phaseAt;
    private long restoreReadyAt;
    private int sneakTicks;
    private int toAttempts;
    private int backAttempts;
    private int sourceInvSlot = -1;
    private boolean wasDown;
    private boolean lockHeld;
    private boolean lockApplied;
    private long lockStartTime;

    public SphereHelper() {
        addSettings(new Setting[]{sphere, useKey, delay, notifications});
    }

    @Override
    public void onDisable() {
        releaseSneak();
        clearLock();
        // Best effort: put a sphere we took into the offhand straight back.
        if (this.phase != Phase.IDLE && this.sourceInvSlot >= 0 && mc.currentScreen == null) {
            performSwap(this.sourceInvSlot);
        }
        this.phase = Phase.IDLE;
        this.sourceInvSlot = -1;
        this.wasDown = false;
        super.onDisable();
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.interactionManager == null) {
            releaseSneak();
            clearLock();
            this.phase = Phase.IDLE;
            this.wasDown = false;
            return;
        }
        boolean down = useKey.isPressed();
        boolean edge = down && !wasDown;
        this.wasDown = down;

        long now = System.currentTimeMillis();
        long delayMs = this.delay.get().longValue();
        switch (this.phase) {
            case IDLE -> {
                if (edge && mc.currentScreen == null) start(now);
            }
            case TO_LOCKED -> {
                if (tickLockedSwap(now)) beginSneak(now);
            }
            case SNEAK -> {
                this.sneakTicks++;
                // Two ticks in, verify the sphere really is in the offhand (not rolled back).
                // If it is gone, redo the swap instead of sneaking with nothing.
                if (this.sneakTicks == 2 && this.sourceInvSlot >= 0 && !isWantedSphere(mc.player.getOffHandStack())) {
                    releaseSneak();
                    if (this.toAttempts < MAX_ATTEMPTS) {
                        this.toAttempts++;
                        this.phase = Phase.TO_LOCKED;
                    } else {
                        if (notifications.get()) ClientChat.info("SphereHelper", "Offhand swap keeps failing, giving up");
                        this.sourceInvSlot = -1;
                        this.phase = Phase.IDLE;
                    }
                    return;
                }
                // At least three ticks of sneak so the server sees the sneak edge with the
                // sphere already synced into the offhand, even at zero configured delay.
                if (this.sneakTicks >= 3 && now - this.phaseAt >= delayMs) {
                    releaseSneak();
                    if (this.sourceInvSlot >= 0) {
                        this.restoreReadyAt = now + 50L;
                        this.phase = Phase.BACK_LOCKED;
                    } else {
                        this.phase = Phase.IDLE;
                    }
                }
            }
            case BACK_LOCKED -> {
                if (now >= this.restoreReadyAt && tickLockedSwap(now)) {
                    this.phase = Phase.VERIFY_BACK;
                    this.phaseAt = now + 200L;
                }
            }
            case VERIFY_BACK -> {
                if (now >= this.phaseAt) {
                    // Trust but verify: if the sphere is still in the offhand, swap it back again.
                    if (isWantedSphere(mc.player.getOffHandStack()) && this.backAttempts < MAX_ATTEMPTS) {
                        this.backAttempts++;
                        this.phase = Phase.BACK_LOCKED;
                        this.restoreReadyAt = now;
                    } else {
                        this.sourceInvSlot = -1;
                        this.phase = Phase.IDLE;
                    }
                }
            }
        }
    }

    private void start(long now) {
        if (ServerActionCoordinator.isCombatBlocked()) return;
        if (isWantedSphere(mc.player.getOffHandStack())) {
            this.sourceInvSlot = -1;
            beginSneak(now);
            return;
        }
        // AutoSwap-style: a press made while a screen is open is not remembered (handled by
        // the caller checking currentScreen), and we only swap with an empty cursor stack.
        if (!mc.player.playerScreenHandler.getCursorStack().isEmpty()) {
            if (notifications.get()) ClientChat.info("SphereHelper", "Cursor is not empty, cannot swap sphere");
            return;
        }
        int source = -1;
        for (int i = 0; i < 36; i++) {
            if (isWantedSphere(mc.player.getInventory().getStack(i))) {
                source = i;
                break;
            }
        }
        if (source < 0) {
            if (notifications.get()) ClientChat.info("SphereHelper", sphere.get() + " sphere not found");
            return;
        }
        this.sourceInvSlot = source;
        this.toAttempts = 1;
        this.backAttempts = 0;
        this.phase = Phase.TO_LOCKED;
    }

    private void beginSneak(long now) {
        this.phase = Phase.SNEAK;
        this.phaseAt = now;
        this.sneakTicks = 0;
        mc.options.sneakKey.setPressed(true);
    }

    /**
     * One tick of the AutoSwap legit flow: acquire the server lock, stop movement, wait a
     * tick for the stop to apply, then swap. Returns true on the tick the swap happened.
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
        performSwap(this.sourceInvSlot);
        clearLock();
        return true;
    }

    /** AutoSwap's performSwap: packet swap for hotbar slots, InventoryActionUtil otherwise. */
    private void performSwap(int invSlot) {
        if (invSlot < 0 || invSlot > 35) return;
        if (invSlot < 9) {
            InventoryActionUtil.swapHotbarWithOffhandPacket(invSlot);
        } else {
            InventoryActionUtil.swapWithOffhand(invSlot);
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

    private void releaseSneak() {
        if (mc.options == null || mc.options.sneakKey == null) return;
        // Re-sync with the physical key (same pattern as ElytraSwap.restoreSprint):
        // forcing the key off while the player still holds it would otherwise leave
        // sneak dead until the next physical press.
        try {
            if (mc.getWindow() != null) {
                int code = net.minecraft.client.util.InputUtil
                        .fromTranslationKey(mc.options.sneakKey.getBoundKeyTranslationKey()).getCode();
                mc.options.sneakKey.setPressed(net.minecraft.client.util.InputUtil.isKeyPressed(mc.getWindow(), code));
                return;
            }
        } catch (Throwable ignored) {
        }
        mc.options.sneakKey.setPressed(false);
    }

    private boolean isWantedSphere(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        String name = stack.getName().getString();
        String donor = "";
        NbtComponent component = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (component != null) {
            donor = component.copyNbt().getString("don-item", "");
        }
        String lore = "";
        var loreComponent = stack.get(DataComponentTypes.LORE);
        if (loreComponent != null) {
            StringBuilder joined = new StringBuilder();
            loreComponent.lines().forEach(line -> joined.append(line.getString()).append(' '));
            lore = joined.toString();
        }
        return matchesSphere(name, donor, lore, stack.isOf(Items.PLAYER_HEAD), sphere.is("Ice"));
    }

    /**
     * Sphere identity from the visible item: name ("Шар Льда" / "Шар Крови"), don-item NBT
     * (sphere-ice / sphere-blood), or the lore effect line as a fallback. Letters only, so
     * color codes and spacing in the server name cannot break the match.
     */
    static boolean matchesSphere(String name, String donor, String lore, boolean isHead, boolean ice) {
        String letters = lettersOnly(name) + lettersOnly(donor);
        String loreLetters = lettersOnly(lore);
        boolean sphereLike = letters.contains("sphere") || letters.contains("сфер")
                || letters.contains("шар") || loreLetters.contains("заморозк")
                || loreLetters.contains("моментальныйурон")
                || (!donor.isBlank() && isHead);
        if (!sphereLike) return false;
        if (ice) {
            return letters.contains("ice") || letters.contains("лёд") || letters.contains("лед")
                    || letters.contains("льд") || loreLetters.contains("заморозк");
        }
        return letters.contains("blood") || letters.contains("кров")
                || loreLetters.contains("моментальныйурон") || loreLetters.contains("игнорируетброню");
    }

    private static String lettersOnly(String text) {
        if (text == null) return "";
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isLetter(c)) out.append(Character.toLowerCase(c));
        }
        return out.toString();
    }
}
