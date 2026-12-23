package realclient.module.impl.player;

import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.PlaySoundFromEntityS2CPacket;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import realclient.access.FishingBobberEntityAccessor;
import realclient.event.EventInit;
import realclient.event.impl.EventChangeWorld;
import realclient.event.impl.EventPacket;
import realclient.event.lifecycle.ClientTickEvent;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.impl.combat.AutoTotem;
import realclient.utils.combat.ServerActionCoordinator;

/** AutoFish ported from Silent, adapted to this client's events and inventory API. */
@IModule(name = "AutoFish", description = "Автоматически забрасывает удочку, вываживает и забрасывает снова", category = Category.PVE, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoFish extends Module {
    private static final int HOTBAR_SIZE = 9;
    private static final int INVENTORY_SIZE = 36;
    private static final int SAVE_DURABILITY = 10;
    private static final long HOOK_APPEAR_TIMEOUT_TICKS = 40L;
    private static final long RECAST_DELAY_TICKS = 8L;
    private static final long BITE_LATCH_TIMEOUT_TICKS = 40L;
    private static final long SPLASH_MAX_AGE_NANOS = 2_000_000_000L;
    private static final double SPLASH_DISTANCE_SQUARED = 9.0;

    private final BooleanSetting saveRod = new BooleanSetting("Save Rod", false);
    private final AtomicReference<SplashSignal> splashSignal = new AtomicReference<>();

    private FishingState state = FishingState.READY_TO_CAST;
    private long tick;
    private long stateSinceTick;
    private long biteLatchedAtTick;
    private int observedHookId = -1;
    private boolean wasBiting;
    private boolean biteLatched;
    private Hand activeHand;
    private int swapSettleTicks;
    private int managedHotbarSlot = -1;
    private int managedInventorySlot = -1;
    private int restoreSelectedSlot = -1;
    private ItemStack displacedStack = ItemStack.EMPTY;

    // A delayed cleanup must never apply slot indices to a newly joined player's inventory.
    private ClientPlayerEntity managedPlayer;
    private ClientWorld managedWorld;

    public AutoFish() {
        addSettings(new Setting[]{saveRod});
    }

    @Override
    public void onEnable() {
        resetRuntime();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        restoreManagedRod();
        resetRuntime();
        super.onDisable();
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (!event.isReceive()) return;

        if (event.getPacket() instanceof PlaySoundS2CPacket sound && isBobberSplash(sound.getSound().value())) {
            splashSignal.set(new SplashSignal(sound.getX(), sound.getY(), sound.getZ(), -1, System.nanoTime()));
        } else if (event.getPacket() instanceof PlaySoundFromEntityS2CPacket sound
                && isBobberSplash(sound.getSound().value())) {
            splashSignal.set(new SplashSignal(0.0, 0.0, 0.0, sound.getEntityId(), System.nanoTime()));
        }
    }

    @EventInit
    public void onTick(ClientTickEvent event) {
        tick++;

        if (mc.player == null || mc.world == null || mc.interactionManager == null) {
            if (mc.player != null && mc.world != null && hasManagedRod()) {
                restoreManagedRod();
            }
            resetForMissingWorld();
            return;
        }

        AutoTotem autoTotem = AutoTotem.INSTANCE;
        if (autoTotem != null && autoTotem.shouldPrioritizeInventorySwap()) {
            if (hasManagedRod()) {
                restoreManagedRod();
            } else if (swapSettleTicks > 0) {
                swapSettleTicks--;
            }
            return;
        }
        if (ServerActionCoordinator.isCombatBlocked()) return;
        if (mc.currentScreen != null) return;

        FishingBobberEntity hook = mc.player.fishHook;
        if (hook != null && hook.getPlayerOwner() == mc.player && !hook.isRemoved()) {
            handleHookPresent(hook);
        } else {
            handleHookAbsent();
        }
    }

    @EventInit
    public void onWorldChange(EventChangeWorld event) {
        restoreManagedRod();
        resetRuntime();
    }

    private void handleHookAbsent() {
        clearObservedHook();
        if (state == FishingState.REEL_SENT || state == FishingState.WAITING_FOR_BITE) {
            transition(FishingState.RECAST_COOLDOWN);
        } else if (state == FishingState.WAITING_FOR_HOOK) {
            if (ticksInState() >= HOOK_APPEAR_TIMEOUT_TICKS) transition(FishingState.READY_TO_CAST);
        } else if (state == FishingState.RECAST_COOLDOWN) {
            if (ticksInState() >= RECAST_DELAY_TICKS) transition(FishingState.READY_TO_CAST);
        } else {
            Hand hand = prepareRod();
            if (hand != null) {
                splashSignal.set(null);
                useRod(hand);
                activeHand = hand;
                transition(FishingState.WAITING_FOR_HOOK);
            }
        }
    }

    private void handleHookPresent(FishingBobberEntity hook) {
        if (hook.getId() != observedHookId) {
            observedHookId = hook.getId();
            wasBiting = false;
            biteLatched = false;
            transition(FishingState.WAITING_FOR_BITE);
        } else if (state != FishingState.REEL_SENT && state != FishingState.WAITING_FOR_BITE) {
            transition(FishingState.WAITING_FOR_BITE);
        }

        boolean biting = ((FishingBobberEntityAccessor) hook).realclient$isBiting();
        if (biting && !wasBiting) latchBite();
        if (consumeSplashNear(hook)) latchBite();
        wasBiting = biting;

        if (state == FishingState.REEL_SENT || !biteLatched) return;
        if (tick - biteLatchedAtTick > BITE_LATCH_TIMEOUT_TICKS) {
            biteLatched = false;
            return;
        }

        Hand hand = prepareRod();
        if (hand != null) {
            useRod(hand);
            activeHand = hand;
            biteLatched = false;
            transition(FishingState.REEL_SENT);
        }
    }

    private Hand prepareRod() {
        if (swapSettleTicks > 0) {
            swapSettleTicks--;
            return null;
        }

        Hand hand = findHeldRodHand();
        if (hand == null) return null;

        ItemStack held = mc.player.getStackInHand(hand);
        if (!saveRod.get() || remainingDurability(held) > SAVE_DURABILITY) return hand;

        if (hasManagedRod()) {
            if (restoreManagedRod()) swapSettleTicks = Math.max(swapSettleTicks, 1);
            return null;
        }

        RodCandidate best = findBestUsableRod();
        if (best == null) return null;
        if (best.offhand()) return Hand.OFF_HAND;
        return activateInventoryRod(best.inventoryIndex());
    }

    private Hand activateInventoryRod(int inventorySlot) {
        int selectedSlot = mc.player.getInventory().getSelectedSlot();
        if (inventorySlot == selectedSlot) return Hand.MAIN_HAND;
        if (!isUsableReplacement(mc.player.getInventory().getStack(inventorySlot))) return null;

        if (inventorySlot < HOTBAR_SIZE) {
            restoreSelectedSlot = selectedSlot;
            managedHotbarSlot = inventorySlot;
            rememberManagedSession();
            switchToHotbarSlot(inventorySlot);
            return Hand.MAIN_HAND;
        }

        if (mc.player.currentScreenHandler != mc.player.playerScreenHandler
                || !mc.player.playerScreenHandler.getCursorStack().isEmpty()) return null;

        displacedStack = mc.player.getInventory().getStack(selectedSlot).copy();
        mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, inventorySlot, selectedSlot,
                SlotActionType.SWAP, mc.player);
        managedInventorySlot = inventorySlot;
        managedHotbarSlot = selectedSlot;
        swapSettleTicks = 1;
        rememberManagedSession();
        return null;
    }

    private Hand findHeldRodHand() {
        if (managedHotbarSlot >= 0 && mc.player.getInventory().getSelectedSlot() == managedHotbarSlot
                && isRod(mc.player.getMainHandStack())) return Hand.MAIN_HAND;
        if (activeHand != null && isRod(mc.player.getStackInHand(activeHand))) return activeHand;
        if (isRod(mc.player.getMainHandStack())) return Hand.MAIN_HAND;
        return isRod(mc.player.getOffHandStack()) ? Hand.OFF_HAND : null;
    }

    private RodCandidate findBestUsableRod() {
        RodCandidate best = null;
        int selectedSlot = mc.player.getInventory().getSelectedSlot();

        for (int inventorySlot = 0; inventorySlot < INVENTORY_SIZE; inventorySlot++) {
            ItemStack stack = mc.player.getInventory().getStack(inventorySlot);
            if (!isUsableReplacement(stack)) continue;

            int accessibility = inventorySlot == selectedSlot ? 3 : (inventorySlot < HOTBAR_SIZE ? 2 : 1);
            RodCandidate candidate = new RodCandidate(inventorySlot, false, remainingDurability(stack),
                    unbreakingLevel(stack), accessibility);
            if (isBetter(candidate, best)) best = candidate;
        }

        ItemStack offhand = mc.player.getOffHandStack();
        if (isUsableReplacement(offhand)) {
            RodCandidate candidate = new RodCandidate(-1, true, remainingDurability(offhand),
                    unbreakingLevel(offhand), 3);
            if (isBetter(candidate, best)) best = candidate;
        }
        return best;
    }

    private boolean consumeSplashNear(FishingBobberEntity hook) {
        SplashSignal signal = splashSignal.getAndSet(null);
        if (signal == null || System.nanoTime() - signal.receivedAtNanos() > SPLASH_MAX_AGE_NANOS) return false;
        if (signal.entityId() >= 0) return signal.entityId() == hook.getId();

        Vec3d position = new Vec3d(hook.getX(), hook.getY(), hook.getZ());
        return position.squaredDistanceTo(signal.x(), signal.y(), signal.z()) <= SPLASH_DISTANCE_SQUARED;
    }

    private void latchBite() {
        biteLatched = true;
        biteLatchedAtTick = tick;
    }

    private void useRod(Hand hand) {
        if (!isRod(mc.player.getStackInHand(hand))) return;

        ActionResult result = mc.interactionManager.interactItem(mc.player, hand);
        if (result.isAccepted()) mc.player.swingHand(hand, false);
    }

    private boolean restoreManagedRod() {
        if (!hasManagedRod()) return true;

        if (managedPlayer != null && (mc.player != managedPlayer || mc.world != managedWorld)) {
            clearManagedRod();
            return true;
        }
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return false;

        if (managedInventorySlot >= 0) {
            if (mc.player.currentScreenHandler != mc.player.playerScreenHandler
                    || !mc.player.playerScreenHandler.getCursorStack().isEmpty()) return false;

            ItemStack inInventory = mc.player.getInventory().getStack(managedInventorySlot);
            ItemStack inHotbar = mc.player.getInventory().getStack(managedHotbarSlot);
            if (ItemStack.areEqual(inInventory, displacedStack) && isRod(inHotbar)) {
                mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, managedInventorySlot,
                        managedHotbarSlot, SlotActionType.SWAP, mc.player);
                swapSettleTicks = 1;
            }
        }

        if (restoreSelectedSlot >= 0 && mc.player.getInventory().getSelectedSlot() == managedHotbarSlot) {
            switchToHotbarSlot(restoreSelectedSlot);
        }
        clearManagedRod();
        return true;
    }

    /** Lets AutoTotem finish this module's pending inventory swap before its emergency swap. */
    public boolean prepareForEmergencyTotemSwap() {
        if (!enable) return true;
        if (hasManagedRod() && !restoreManagedRod()) return false;
        return swapSettleTicks <= 0;
    }

    private boolean hasManagedRod() {
        return managedHotbarSlot >= 0;
    }

    private void transition(FishingState next) {
        if (state != next) {
            state = next;
            stateSinceTick = tick;
        }
    }

    private long ticksInState() {
        return Math.max(0L, tick - stateSinceTick);
    }

    private void rememberManagedSession() {
        managedPlayer = mc.player;
        managedWorld = mc.world;
    }

    private void clearManagedRod() {
        managedHotbarSlot = -1;
        managedInventorySlot = -1;
        restoreSelectedSlot = -1;
        displacedStack = ItemStack.EMPTY;
        managedPlayer = null;
        managedWorld = null;
    }

    private void clearObservedHook() {
        observedHookId = -1;
        wasBiting = false;
        biteLatched = false;
    }

    private void resetRuntime() {
        tick = 0L;
        state = FishingState.READY_TO_CAST;
        stateSinceTick = 0L;
        activeHand = null;
        swapSettleTicks = 0;
        splashSignal.set(null);
        clearObservedHook();
        clearManagedRod();
    }

    private void resetForMissingWorld() {
        splashSignal.set(null);
        state = FishingState.READY_TO_CAST;
        stateSinceTick = tick;
        activeHand = null;
        swapSettleTicks = 0;
        clearObservedHook();
        clearManagedRod();
    }

    private void switchToHotbarSlot(int slot) {
        if (slot < 0 || slot >= HOTBAR_SIZE || mc.player == null || mc.interactionManager == null) return;
        if (mc.player.getInventory().getSelectedSlot() == slot) return;
        mc.player.getInventory().setSelectedSlot(slot);
        mc.interactionManager.syncSelectedSlot();
    }

    private static boolean isRod(ItemStack stack) {
        return !stack.isEmpty() && stack.isOf(Items.FISHING_ROD);
    }

    private static boolean isUsableReplacement(ItemStack stack) {
        return isRod(stack) && isUsableRodDurability(remainingDurability(stack));
    }

    private static int remainingDurability(ItemStack stack) {
        return Math.max(0, stack.getMaxDamage() - stack.getDamage());
    }

    private static int unbreakingLevel(ItemStack stack) {
        ItemEnchantmentsComponent enchantments = stack.getOrDefault(
                DataComponentTypes.ENCHANTMENTS, ItemEnchantmentsComponent.DEFAULT);
        for (RegistryEntry<Enchantment> enchantment : enchantments.getEnchantments()) {
            if (enchantment.matchesKey(Enchantments.UNBREAKING)) return enchantments.getLevel(enchantment);
        }
        return 0;
    }

    private static int compareRodQuality(int durabilityA, int unbreakingA, int durabilityB, int unbreakingB) {
        int durabilityComparison = Integer.compare(durabilityA, durabilityB);
        return durabilityComparison != 0 ? durabilityComparison : Integer.compare(unbreakingA, unbreakingB);
    }

    private static boolean isBetter(RodCandidate candidate, RodCandidate other) {
        if (other == null) return true;

        int qualityComparison = compareRodQuality(candidate.remainingDurability(), candidate.unbreakingLevel(),
                other.remainingDurability(), other.unbreakingLevel());
        if (qualityComparison != 0) return qualityComparison > 0;
        if (candidate.accessibility() != other.accessibility()) {
            return candidate.accessibility() > other.accessibility();
        }
        return candidate.inventoryIndex() < other.inventoryIndex();
    }

    private static boolean isBobberSplash(SoundEvent sound) {
        return sound == SoundEvents.ENTITY_FISHING_BOBBER_SPLASH;
    }

    private static boolean isUsableRodDurability(int remainingDurability) {
        return remainingDurability > SAVE_DURABILITY;
    }

    private enum FishingState {
        READY_TO_CAST,
        WAITING_FOR_HOOK,
        WAITING_FOR_BITE,
        REEL_SENT,
        RECAST_COOLDOWN
    }

    private record RodCandidate(int inventoryIndex, boolean offhand, int remainingDurability,
                                int unbreakingLevel, int accessibility) { }

    private record SplashSignal(double x, double y, double z, int entityId, long receivedAtNanos) { }
}
