package vesence.module.impl.misc;

import java.util.Comparator;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.math.BlockPos;
import vesence.event.EventInit;
import vesence.event.EventManager;
import vesence.event.impl.BlockBreakingEvent;
import vesence.event.impl.EventChangeWorld;
import vesence.event.input.MouseScrollEvent;
import vesence.event.lifecycle.ClientTickEvent;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.utils.combat.ServerActionCoordinator;
import vesence.utils.swap.InventoryUtils;

/**
 * AutoTool ported from Zenith (org.zenith.client.modules.impl.misc.AutoTool): while a block is
 * being broken, the fastest tool in any player-screen slot is swapped into the selected hotbar
 * slot by a deferred inventory task, and the originally held item is swapped back once the
 * attack key has been released for 400 ms. Hotbar scrolling is cancelled while a swap is active.
 * Zenith's module has no settings, so neither does this port.
 */
@IModule(name = "AutoTool", description = "Берёт лучший инструмент при копании блока", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoTool extends Module {
    public static AutoTool INSTANCE;

    private enum Pending { NONE, SWAP_IN, SWAP_BACK }

    /** Zenith's swap session: a slot plus the stack expected to be found in it. */
    private record SwapSession(Slot slot, ItemStack expected) {}

    private SwapSession session;
    private int originalSlot = -1;
    private long lastAttackAt;
    private boolean paused;

    private Pending pending = Pending.NONE;
    private SwapSession pendingSession;
    private int pendingTargetSlot = -1;
    private ClientPlayerEntity pendingOwner;
    private PendingExecutor pendingExecutor;

    public AutoTool() {
        INSTANCE = this;
        this.lastAttackAt = System.currentTimeMillis();
    }

    /** Zenith pauses AutoTool while another feature (AutoFarmRW there) drives breaking itself. */
    public void pauseAutoTool() {
        this.paused = true;
        restore();
    }

    public void resumeAutoTool() {
        this.paused = false;
    }

    /** Zenith: updateBlockBreakingProgress event — runs every tick while a block is being broken. */
    @EventInit
    public void onBlockBreaking(BlockBreakingEvent event) {
        if (this.paused) return;
        this.lastAttackAt = System.currentTimeMillis();
        if (mc.player == null || mc.world == null || mc.player.isCreative()) return;
        Slot best = findBestToolSlot(event.getBlockPos());
        if (best == null || best == currentSelectedSlot()) return;
        if (this.session == null) {
            this.session = new SwapSession(best, mc.player.getMainHandStack().copy());
        }
        if (this.pending == Pending.NONE) {
            this.pending = Pending.SWAP_IN;
            this.pendingSession = new SwapSession(best, best.getStack().copy());
            this.pendingOwner = mc.player;
        }
    }

    /** Zenith: cancels the hotbar-scroll event while a swap session is active. */
    @EventInit
    public void onHotBarScroll(MouseScrollEvent event) {
        if (this.session != null && mc.currentScreen == null) {
            event.cancel();
        }
    }

    /** Zenith: restores the swap 400 ms after the last attack, once the attack key is released. */
    @EventInit
    public void onTick(ClientTickEvent event) {
        if (this.pending != Pending.NONE) {
            processPending();
        } else if (this.session != null && mc.player != null && elapsed400()
                && !mc.options.attackKey.isPressed()) {
            restore();
        }
    }

    private boolean elapsed400() {
        return System.currentTimeMillis() - 400L >= this.lastAttackAt;
    }

    /** Zenith's deferred inventory task: runs only with no screen open and an empty cursor. */
    private void processPending() {
        if (mc.player == null || mc.player != this.pendingOwner) {
            clearPending();
            this.session = null;
            this.originalSlot = -1;
            return;
        }
        if (mc.player.currentScreenHandler != mc.player.playerScreenHandler) {
            mc.player.closeHandledScreen();
            return; // retry next tick, with the player screen back
        }
        if (mc.currentScreen != null || !mc.player.currentScreenHandler.getCursorStack().isEmpty()) {
            return;
        }
        if (!ServerActionCoordinator.tryAcquire(ServerActionCoordinator.AUTO_TOOL, 3)) {
            return; // another inventory module is clicking; retry next tick
        }
        try {
            if (this.pending == Pending.SWAP_IN) {
                int selected = mc.player.getInventory().getSelectedSlot();
                if (executeSwap(this.pendingSession, selected) && this.originalSlot == -1) {
                    this.originalSlot = selected;
                }
            } else if (this.pending == Pending.SWAP_BACK) {
                int target = this.pendingTargetSlot != -1
                        ? this.pendingTargetSlot
                        : mc.player.getInventory().getSelectedSlot();
                executeSwap(this.pendingSession, target);
            }
        } finally {
            ServerActionCoordinator.release(ServerActionCoordinator.AUTO_TOOL, 0);
            clearPending();
        }
    }

    private void restore() {
        if (this.session != null && mc.player != null) {
            this.pending = Pending.SWAP_BACK;
            this.pendingSession = this.session;
            this.pendingTargetSlot = this.originalSlot;
            this.pendingOwner = mc.player;
        }
        this.session = null;
        this.originalSlot = -1;
    }

    private void clearPending() {
        this.pending = Pending.NONE;
        this.pendingSession = null;
        this.pendingTargetSlot = -1;
        this.pendingOwner = null;
    }

    /** Zenith's best-slot search over every player-screen slot (speed != 1.0, current slot wins ties). */
    private Slot findBestToolSlot(BlockPos pos) {
        BlockState state = mc.world.getBlockState(pos);
        Slot current = currentSelectedSlot();
        if (state.isAir() || state.isOf(Blocks.CAVE_AIR) || state.isOf(Blocks.VOID_AIR)) {
            return current;
        }
        return mc.player.playerScreenHandler.slots.stream()
                .filter(slot -> slot.getStack().getMiningSpeedMultiplier(state) != 1.0F)
                .max(Comparator.<Slot>comparingDouble(slot -> slot.getStack().getMiningSpeedMultiplier(state))
                        .thenComparing(slot -> slot == current))
                .orElse(null);
    }

    private Slot currentSelectedSlot() {
        var slots = mc.player.playerScreenHandler.slots;
        int count = slots.size();
        int index = count - (count == 46 ? 10 : 9) + mc.player.getInventory().getSelectedSlot();
        return slots.get(index);
    }

    /** Relocates a stored slot (Zenith matches by inventory + index when the handler was rebuilt). */
    private Slot relocate(Slot stored) {
        if (stored == null || mc.player == null) return null;
        var slots = mc.player.playerScreenHandler.slots;
        if (stored.id >= 0 && stored.id < slots.size() && slots.get(stored.id) == stored) {
            return stored;
        }
        for (Slot slot : slots) {
            if (slot.inventory == stored.inventory && slot.getIndex() == stored.getIndex()) {
                return slot;
            }
        }
        return null;
    }

    /** Zenith's stack match: same item, and for non-damageable stacks also equal components. */
    private static boolean matches(ItemStack stack, ItemStack expected) {
        if (!stack.isEmpty() && !expected.isEmpty()) {
            return stack.isOf(expected.getItem())
                    && (stack.isDamageable() || ItemStack.areItemsAndComponentsEqual(stack, expected));
        }
        return stack.isEmpty() && expected.isEmpty();
    }

    /** Swaps the session slot with a hotbar slot when the expected stack is still there. */
    private boolean executeSwap(SwapSession session, int hotbarIndex) {
        Slot slot = relocate(session.slot());
        if (slot == null || !matches(slot.getStack(), session.expected())) {
            return false;
        }
        InventoryUtils.click(slot.id, hotbarIndex, SlotActionType.SWAP);
        return true;
    }

    private void ensureExecutor() {
        if (this.pendingExecutor == null) {
            this.pendingExecutor = new PendingExecutor();
            EventManager.register(this.pendingExecutor);
        }
    }

    private void stopExecutor() {
        if (this.pendingExecutor != null) {
            EventManager.unregister(this.pendingExecutor);
            this.pendingExecutor = null;
        }
    }

    /** Finishes a pending swap after the module was switched off mid-action. */
    private final class PendingExecutor {
        @EventInit
        public void onTick(ClientTickEvent event) {
            if (AutoTool.this.pendingExecutor != this) {
                EventManager.unregister(this);
                return;
            }
            if (AutoTool.this.pending == Pending.NONE) {
                stopExecutor();
                return;
            }
            AutoTool.this.processPending();
            if (AutoTool.this.pending == Pending.NONE) {
                stopExecutor();
            }
        }
    }

    @EventInit
    public void onWorldChange(EventChangeWorld event) {
        stopExecutor();
        clearPending();
        this.session = null;
        this.originalSlot = -1;
    }

    @Override
    public void onDisable() {
        restore();
        if (this.pending != Pending.NONE) {
            processPending();
            if (this.pending != Pending.NONE) {
                ensureExecutor();
            }
        }
        super.onDisable();
    }
}
