package realclient.module.impl.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.utils.combat.ServerActionCoordinator;
import realclient.utils.rotation.impl.MoveComponent;
import realclient.utils.swap.InventoryUtils;

/**
 * AutoTool with the ElytraSwap firework legit flow: when the player starts breaking a
 * block with a tool that is not the best one, take the server-action lock, stop
 * movement for a tick, equip the best tool (hotbar select or inventory swap), keep
 * it while breaking, then swap back and restore the previous slot under the same lock.
 */
@IModule(name = "AutoTool", description = "Автопереключение инструмента при ломании на legit-потоке", category = Category.PLAYER, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoTool extends Module {
    private enum Phase { IDLE, EQUIP, ACTIVE, RESTORE }

    private static final String LOCK_OWNER = "AutoTool";
    private static final long EQUIP_TIMEOUT_MS = 1500L;
    private static final long ACTIVE_TIMEOUT_MS = 30000L;

    private final BooleanSetting swapFromInventory = new BooleanSetting("Брать из инвентаря", false);
    private final BooleanSetting restoreSlot = new BooleanSetting("Возвращать слот", true);
    private final SliderSetting restoreDelay = new SliderSetting("Задержка возврата (мс)", 250.0, 0.0, 2000.0, 50.0);

    private Phase phase = Phase.IDLE;
    private long phaseAt;
    private long lockStartTime;
    private boolean lockHeld;
    private boolean lockApplied;
    private int prevSelected = -1;
    private int toolHotbarSlot = -1;
    private int toolInvSlot = -1;
    private BlockPos targetPos;
    private int idleTicks;

    public AutoTool() {
        addSettings(new Setting[]{swapFromInventory, restoreSlot, restoreDelay});
    }

    @Override
    public void onDisable() {
        abortFlow();
        super.onDisable();
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) {
            this.phase = Phase.IDLE;
            releaseLock();
            return;
        }
        long now = System.currentTimeMillis();
        switch (this.phase) {
            case IDLE -> tickIdle(now);
            case EQUIP -> tickEquip(now);
            case ACTIVE -> tickActive(now);
            case RESTORE -> tickRestore(now);
        }
    }

    private BlockPos currentTarget() {
        if (mc.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            BlockState state = mc.world.getBlockState(hit.getBlockPos());
            if (!state.isAir()) return hit.getBlockPos().toImmutable();
        }
        return null;
    }

    private void tickIdle(long now) {
        if (!mc.options.attackKey.isPressed()) return;
        BlockPos target = currentTarget();
        if (target == null) return;
        BlockState state = mc.world.getBlockState(target);

        int selected = mc.player.getInventory().getSelectedSlot();
        double selectedScore = bestScore(mc.player.getInventory().getStack(selected), state);
        int bestHotbar = -1;
        double bestHotbarScore = selectedScore;
        for (int slot = 0; slot < 9; slot++) {
            if (slot == selected) continue;
            double score = bestScore(mc.player.getInventory().getStack(slot), state);
            if (score > bestHotbarScore + 0.001) {
                bestHotbarScore = score;
                bestHotbar = slot;
            }
        }
        int bestInv = -1;
        if (bestHotbar < 0 && swapFromInventory.get()) {
            double bestInvScore = selectedScore;
            for (int slot = 9; slot < 36; slot++) {
                double score = bestScore(mc.player.getInventory().getStack(slot), state);
                if (score > bestInvScore + 0.001) {
                    bestInvScore = score;
                    bestInv = slot;
                }
            }
        }
        if (bestHotbar < 0 && bestInv < 0) return;

        this.prevSelected = selected;
        this.toolHotbarSlot = bestHotbar;
        this.toolInvSlot = bestInv;
        this.targetPos = target;
        this.idleTicks = 0;
        this.phase = Phase.EQUIP;
        this.phaseAt = now;
        this.lockStartTime = now;
    }

    private double bestScore(ItemStack stack, BlockState state) {
        if (stack == null || stack.isEmpty()) return 1.0;
        return stack.getMiningSpeedMultiplier(state);
    }

    private void tickEquip(long now) {
        if (now - this.phaseAt > EQUIP_TIMEOUT_MS) {
            abortFlow();
            return;
        }
        if (!acquireLockTick(now)) return;
        if (mc.currentScreen != null) {
            abortFlow();
            return;
        }
        if (this.toolHotbarSlot >= 0) {
            InventoryUtils.selectSlot(this.toolHotbarSlot);
        } else if (this.toolInvSlot >= 0 && this.prevSelected >= 0) {
            InventoryUtils.swapHotbar(this.toolInvSlot, this.prevSelected);
        }
        this.phase = Phase.ACTIVE;
        this.phaseAt = now;
        this.idleTicks = 0;
    }

    private void tickActive(long now) {
        if (now - this.phaseAt > ACTIVE_TIMEOUT_MS) {
            beginRestore(now);
            return;
        }
        ServerActionCoordinator.refresh(LOCK_OWNER, 5);
        boolean stillBreaking = mc.interactionManager.isBreakingBlock()
                || (mc.options.attackKey.isPressed() && this.targetPos != null
                        && this.targetPos.equals(currentTarget()));
        if (stillBreaking) {
            this.idleTicks = 0;
            this.phaseAt = now;
            return;
        }
        BlockPos target = currentTarget();
        if (target != null && this.targetPos != null && !target.equals(this.targetPos)
                && mc.options.attackKey.isPressed()) {
            // New block while attacking: restore first, the idle tick re-equips optimally.
            beginRestore(now);
            return;
        }
        this.idleTicks++;
        long delayTicks = Math.max(1L, this.restoreDelay.get().longValue() / 50L);
        if (this.idleTicks >= delayTicks) {
            beginRestore(now);
        }
    }

    private void beginRestore(long now) {
        this.phase = Phase.RESTORE;
        this.phaseAt = now;
    }

    private void tickRestore(long now) {
        if (now - this.phaseAt > EQUIP_TIMEOUT_MS) {
            abortFlow();
            return;
        }
        if (this.lockHeld && !ServerActionCoordinator.isOwnedBy(LOCK_OWNER)) {
            clearLockState();
        }
        restoreToolAndSlot();
        releaseLock();
        this.phase = Phase.IDLE;
        this.targetPos = null;
    }

    private void restoreToolAndSlot() {
        if (mc.player == null) return;
        try {
            if (this.toolInvSlot >= 0 && this.prevSelected >= 0) {
                ItemStack nowHeld = mc.player.getInventory().getStack(this.prevSelected);
                if (!nowHeld.isEmpty()) {
                    InventoryUtils.swapHotbar(this.toolInvSlot, this.prevSelected);
                }
            }
            if (restoreSlot.get() && this.prevSelected >= 0) {
                InventoryUtils.selectSlot(this.prevSelected);
            }
        } catch (Throwable ignored) {
        }
        this.toolInvSlot = -1;
        this.toolHotbarSlot = -1;
    }

    private void abortFlow() {
        restoreToolAndSlot();
        releaseLock();
        this.phase = Phase.IDLE;
        this.targetPos = null;
    }

    /** Legit lock flow (ElytraSwap firework / SphereHelper): acquire, stop, wait a tick. */
    private boolean acquireLockTick(long now) {
        if (this.lockHeld && !ServerActionCoordinator.isOwnedBy(LOCK_OWNER)) {
            clearLockState();
            return false;
        }
        if (!this.lockHeld) {
            if (!ServerActionCoordinator.tryAcquire(LOCK_OWNER, 5)) return false;
            MoveComponent.acquireStop(LOCK_OWNER);
            this.lockHeld = true;
            this.lockApplied = false;
            this.lockStartTime = now;
            return false;
        }
        if (!ServerActionCoordinator.refresh(LOCK_OWNER, 5)) {
            clearLockState();
            return false;
        }
        if (!this.lockApplied) {
            this.lockApplied = true;
            return false;
        }
        return true;
    }

    private void clearLockState() {
        this.lockHeld = false;
        this.lockApplied = false;
    }

    private void releaseLock() {
        if (this.lockHeld) {
            MoveComponent.releaseStop(LOCK_OWNER);
            this.lockHeld = false;
            this.lockApplied = false;
        }
        if (ServerActionCoordinator.isOwnedBy(LOCK_OWNER)) {
            ServerActionCoordinator.release(LOCK_OWNER, 2);
        }
    }
}
