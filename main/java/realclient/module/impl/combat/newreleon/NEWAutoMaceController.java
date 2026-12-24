package realclient.module.impl.combat.newreleon;

import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.item.MaceItem;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import ru.zov.implement.features.modules.combat.killaura.AuraRuntime;
import ru.zov.implement.features.modules.combat.killaura.math.Rotation;
import ru.zov.implement.features.modules.combat.killaura.math.RotationMath;
import ru.zov.implement.features.modules.combat.killaura.math.SimulatedPlayer;
import ru.zov.implement.features.modules.combat.killaura.model.ScopedSlot;
import ru.zov.implement.features.modules.combat.killaura.model.SlotSearchResult2;
import ru.zov.implement.features.modules.combat.killaura.type.InventoryScope;
import ru.zov.implement.features.modules.combat.killaura.type.MovementInputState;
import ru.zov.implement.features.modules.combat.killaura.util.AuraAttackRecoveryPolicy;
import ru.zov.implement.features.modules.combat.killaura.util.GrimDelayHandler;
import ru.zov.implement.features.modules.combat.killaura.util.HitPointResolver;
import ru.zov.implement.features.modules.combat.killaura.util.PlayerActionUtil;
import realclient.module.impl.combat.newreleon.aura.NEWAngle;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConnection;
import realclient.module.impl.combat.newreleon.aura.target.NEWMultiPoint;

final class NEWAutoMaceController {
    private static final float MIN_MACE_FALL_DISTANCE = 1.5F;
    private static final int MACE_HOLD_TIMEOUT_TICKS = 40;
    private static final int MACE_RESTORE_DELAY_TICKS = 2;
    private static final long MACE_SWAP_COOLDOWN_MS = 300L;
    private static final float MACE_AIM_DISTANCE_MARGIN = 2.0F;
    private static final int MACE_PITCH_PREDICTION_TICKS = 20;
    private static final double MACE_PITCH_REACH_TOLERANCE = 0.15D;

    private final NEWAttackAura aura;
    private final NEWMultiPoint pointFinder;
    private final HitPointResolver hitPointResolver = new HitPointResolver();

    private SlotSearchResult2 preparedMace;
    private int maceRestoreSelectedSlot;
    private int maceInventorySourceSlot;
    private int maceInventoryTargetSlot;
    private int macePreparedTicks;
    private int maceRestoreAtAge;
    private long maceSwapCooldownUntil;
    private boolean maceSwapScheduled;
    private boolean maceRestoreScheduled;
    private boolean maceInternalSlotChange;
    private boolean maceAttackedThisFall;

    NEWAutoMaceController(NEWAttackAura aura, NEWMultiPoint pointFinder) {
        this.aura = aura;
        this.pointFinder = pointFinder;
        resetState();
    }

    void resetState() {
        preparedMace = null;
        maceRestoreSelectedSlot = -1;
        maceInventorySourceSlot = -1;
        maceInventoryTargetSlot = -1;
        macePreparedTicks = 0;
        maceRestoreAtAge = Integer.MIN_VALUE;
        maceSwapCooldownUntil = 0L;
        maceSwapScheduled = false;
        maceRestoreScheduled = false;
        maceInternalSlotChange = false;
        maceAttackedThisFall = false;
    }

    void tick(ClientPlayerEntity player) {
        recoverOrphanedActions(player);
        if (player != null
                && maceRestoreAtAge != Integer.MIN_VALUE
                && player.age >= maceRestoreAtAge) {
            queueMaceRestore(player);
        }
        GrimDelayHandler.tick();
    }

    void updateFallState(ClientPlayerEntity player) {
        if (player == null) {
            return;
        }
        if (!aura.autoMace.getValue()) {
            maceAttackedThisFall = false;
            requestRestore(player, 0);
            return;
        }
        if (player.isOnGround()) {
            maceAttackedThisFall = false;
        }
        if (player.isGliding()) {
            requestRestore(player, 0);
            return;
        }
        if (preparedMace != null) {
            macePreparedTicks++;
            if (maceAttackedThisFall
                    || macePreparedTicks > MACE_HOLD_TIMEOUT_TICKS
                    || !player.getMainHandStack().isOf(Items.MACE)) {
                requestRestore(player, MACE_RESTORE_DELAY_TICKS);
            }
        }
    }

    boolean canStartDiveTargeting(ClientPlayerEntity player, Iterable<Entity> entities,
                                  Predicate<LivingEntity> filter) {
        if (!aura.autoMace.getValue()
                || player == null
                || player.isGliding()
                || player.isTouchingWater()
                || player.isInLava()) {
            return false;
        }
        if (preparedMace == null
                && !maceSwapScheduled
                && !player.getMainHandStack().isOf(Items.MACE)
                && (System.currentTimeMillis() < maceSwapCooldownUntil
                || findMace(player).isEmpty())) {
            return false;
        }
        for (Entity entity : entities) {
            if (entity instanceof LivingEntity living
                    && filter.test(living)
                    && isValidDiveTarget(living, player)) {
                return true;
            }
        }
        return false;
    }

    boolean isValidDiveTarget(LivingEntity living, ClientPlayerEntity player) {
        if (living == null || player == null) {
            return false;
        }
        boolean maceAlreadyPrepared = preparedMace != null
                || maceSwapScheduled
                || player.getMainHandStack().isOf(Items.MACE);
        if ((!maceAlreadyPrepared && !heightAllowsDive(player, living))
                || living.getBoundingBox().maxY >= player.getEyeY()) {
            return false;
        }
        double maximumHorizontalDistance = aura.attackDistance()
                + aura.getLookRange().getFloat() + 1.5D;
        Vec3d playerHorizontal = new Vec3d(player.getX(), 0.0D, player.getZ());
        Vec3d targetHorizontal = new Vec3d(living.getX(), 0.0D, living.getZ());
        if (playerHorizontal.squaredDistanceTo(targetHorizontal)
                > maximumHorizontalDistance * maximumHorizontalDistance) {
            return false;
        }
        return pointFinder.hasValidPoint(living, getAimDistance(player, living), aura.wallsIgnored());
    }

    boolean isDiveAimActive(ClientPlayerEntity player, LivingEntity living) {
        var world = net.minecraft.client.MinecraftClient.getInstance().world;
        if (player == null || living == null || world == null) {
            return false;
        }
        return canStartDiveTargeting(
                player,
                world.getEntities(),
                entity -> entity == living)
                && isValidDiveTarget(living, player);
    }

    float getAimDistance(ClientPlayerEntity player, LivingEntity living) {
        return (float) Math.max(
                aura.attackDistance() + aura.getLookRange().getFloat(),
                player.getEyePos().distanceTo(living.getBoundingBox().getCenter())
                        + MACE_AIM_DISTANCE_MARGIN);
    }

    Optional<Float> predictImpactPitch(ClientPlayerEntity player, LivingEntity living) {
        if (!isDiveAimActive(player, living)) {
            return Optional.empty();
        }
        double attackDistance = player.isCreative()
                ? Math.max(aura.attackDistance(), player.getEntityInteractionRange())
                : aura.attackDistance();
        SimulatedPlayer predictedPlayer = SimulatedPlayer.simulateLocalPlayer(0);
        SimulatedPlayer predictedTarget = living instanceof PlayerEntity targetPlayer
                ? SimulatedPlayer.fromOtherPlayer(targetPlayer, MovementInputState.guessInput(targetPlayer))
                : null;
        Vec3d targetVelocity = living.getVelocity();

        for (int tick = 0; tick <= MACE_PITCH_PREDICTION_TICKS; tick++) {
            if (tick > 0) {
                predictedPlayer.tick();
                if (predictedTarget != null) {
                    predictedTarget.tick();
                }
            }
            if (predictedPlayer.onGround) {
                break;
            }
            Box predictedTargetBox = predictedTarget != null
                    ? predictedTarget.boundingBox
                    : living.getBoundingBox().offset(targetVelocity.multiply(tick));
            Vec3d predictedEyePosition = predictedPlayer.getEyePos();
            Vec3d closestPoint = hitPointResolver.getClosestVec(predictedEyePosition, predictedTargetBox);
            if (predictedEyePosition.distanceTo(closestPoint)
                    > attackDistance + MACE_PITCH_REACH_TOLERANCE) {
                continue;
            }
            Vec3d predictedAimPoint = predictedTargetBox.getCenter();
            Rotation predictedRotation = RotationMath.INSTANCE.fromVec3d(
                    predictedAimPoint.subtract(predictedEyePosition));
            if (Float.isFinite(predictedRotation.getPitch())) {
                // Only a pitch for right now is usable: applying a future-tick pitch
                // makes this tick's smash raycast aim past the target, so the smash
                // never connects. Future impact ticks keep the normal dive aim.
                return tick == 0 ? Optional.of(predictedRotation.getPitch()) : Optional.empty();
            }
            break;
        }
        return Optional.empty();
    }

    void prepareForDive(ClientPlayerEntity player, LivingEntity target) {
        if (!aura.autoMace.getValue()) {
            requestRestore(player, 0);
            return;
        }
        if (preparedMace != null
                || maceSwapScheduled
                || maceRestoreScheduled
                || maceAttackedThisFall
                || target == null
                || System.currentTimeMillis() < maceSwapCooldownUntil) {
            return;
        }
        if (!heightAllowsDive(player, target)) {
            return;
        }
        if (player.getMainHandStack().isOf(Items.MACE)) {
            return;
        }
        Optional<SlotSearchResult2> optionalMace = findMace(player);
        if (optionalMace.isEmpty() || !GrimDelayHandler.script.isFinished()) {
            return;
        }
        SlotSearchResult2 mace = optionalMace.get();
        ScopedSlot maceSlot = mace.slotReference();
        int selectedSlot = player.getInventory().getSelectedSlot();
        maceRestoreSelectedSlot = selectedSlot;
        if (maceSlot.scope() == InventoryScope.HOTBAR) {
            maceInventorySourceSlot = -1;
            maceInventoryTargetSlot = -1;
        } else {
            maceInventorySourceSlot = maceSlot.increasedSlot();
            maceInventoryTargetSlot = selectedSlot;
        }
        maceSwapScheduled = true;
        GrimDelayHandler.addTask(currentRotation(), () -> {
            if (!maceSwapScheduled) {
                return;
            }
            maceSwapScheduled = false;
            LivingEntity currentTarget = aura.getTarget();
            if (!aura.isEnabled()
                    || !aura.autoMace.getValue()
                    || net.minecraft.client.MinecraftClient.getInstance().player != player
                    || currentTarget == null
                    || !currentTarget.isAlive()) {
                resetMaceSwapState();
                return;
            }
            if (maceSlot.scope() == InventoryScope.HOTBAR) {
                int slot = maceSlot.slot();
                maceInternalSlotChange = true;
                try {
                    player.getInventory().setSelectedSlot(slot);
                    player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(slot));
                } finally {
                    maceInternalSlotChange = false;
                }
            } else {
                PlayerActionUtil.INSTANCE.windowClick(
                        SlotActionType.SWAP,
                        maceInventorySourceSlot,
                        maceInventoryTargetSlot,
                        true);
            }
            preparedMace = new SlotSearchResult2(
                    new ScopedSlot(selectedSlot, InventoryScope.HOTBAR),
                    player.getInventory().getStack(selectedSlot));
            macePreparedTicks = 0;
        });
    }

    boolean isDivePrepared(ClientPlayerEntity player, LivingEntity target, int predictionTicks) {
        return aura.autoMace.getValue()
                && player != null
                && target != null
                && player.getMainHandStack().isOf(Items.MACE)
                && !maceAttackedThisFall
                && isDivePhysics(player, target, predictionTicks, false);
    }

    boolean isSmashReady(ClientPlayerEntity player, LivingEntity target, int predictionTicks) {
        return isDivePrepared(player, target, predictionTicks)
                && isDivePhysics(player, target, predictionTicks, true);
    }

    boolean isActionPending() {
        return aura.autoMace.getValue() && (maceSwapScheduled || maceRestoreScheduled);
    }

    void onAttackIssued(ClientPlayerEntity player, LivingEntity target) {
        if (!isSmashReady(player, target, 0)) {
            return;
        }
        maceAttackedThisFall = true;
        if (preparedMace != null) {
            requestRestore(player, MACE_RESTORE_DELAY_TICKS);
        }
    }

    void requestRestore(ClientPlayerEntity player, int delayTicks) {
        if (preparedMace == null) {
            if (!maceSwapScheduled) {
                maceRestoreAtAge = Integer.MIN_VALUE;
            }
            return;
        }
        if (player == null) {
            clearMacePreparation(null, false);
            return;
        }
        int restoreAge = player.age + Math.max(0, delayTicks);
        if (maceRestoreAtAge == Integer.MIN_VALUE || restoreAge < maceRestoreAtAge) {
            maceRestoreAtAge = restoreAge;
        }
    }

    void disable(ClientPlayerEntity player) {
        boolean hadScheduledAction = maceSwapScheduled || maceRestoreScheduled;
        clearMacePreparation(player, true);
        maceAttackedThisFall = false;
        if (hadScheduledAction || !GrimDelayHandler.script.isFinished()) {
            GrimDelayHandler.onWorldChange();
        }
    }

    /** Height gate for starting a dive: current height above the target, or the predicted jump apex while rising. */
    private boolean heightAllowsDive(ClientPlayerEntity player, LivingEntity target) {
        double required = aura.autoMaceHeight.getValue();
        double above = player.getY() - target.getY();
        if (above >= required) {
            return true;
        }
        double vy = player.getVelocity().y;
        if (vy > 0.0D) {
            double apex = above + vy * vy / 0.16D;
            return apex >= required;
        }
        return false;
    }

    private boolean isDivePhysics(ClientPlayerEntity player, LivingEntity target,
                                  int predictionTicks, boolean requireSmashDistance) {
        if (!aura.autoMace.getValue() || player == null || target == null || player.isGliding()) {
            return false;
        }
        if (!requireSmashDistance) {
            return target.getBoundingBox().maxY < player.getEyeY()
                    && (preparedMace != null
                    || player.getMainHandStack().isOf(Items.MACE)
                    || heightAllowsDive(player, target));
        }
        if (predictionTicks <= 0) {
            return !player.isOnGround()
                    && player.getVelocity().y < 0.0D
                    && MaceItem.shouldDealAdditionalDamage(player);
        }
        SimulatedPlayer simulatedPlayer = SimulatedPlayer.simulateLocalPlayer(predictionTicks);
        return !simulatedPlayer.onGround
                && simulatedPlayer.velocity.y < 0.0D
                && simulatedPlayer.fallDistance > MIN_MACE_FALL_DISTANCE;
    }

    private Optional<SlotSearchResult2> findMace(ClientPlayerEntity player) {
        int selectedSlot = player.getInventory().getSelectedSlot();
        if (player.getInventory().getStack(selectedSlot).isOf(Items.MACE)) {
            return Optional.of(new SlotSearchResult2(
                    new ScopedSlot(selectedSlot, InventoryScope.HOTBAR),
                    player.getInventory().getStack(selectedSlot)));
        }
        return AuraRuntime.INSTANCE.inventoryService().searcher().findItem(
                stack -> stack.isOf(Items.MACE),
                InventoryScope.HOTBAR,
                InventoryScope.INVENTORY);
    }

    private void queueMaceRestore(ClientPlayerEntity player) {
        if (preparedMace == null) {
            maceRestoreAtAge = Integer.MIN_VALUE;
            return;
        }
        if (maceRestoreScheduled) {
            return;
        }
        if (!GrimDelayHandler.script.isFinished()) {
            maceRestoreAtAge = player.age + 1;
            return;
        }
        maceRestoreScheduled = true;
        maceRestoreAtAge = Integer.MIN_VALUE;
        GrimDelayHandler.addTask(currentRotation(), () -> {
            if (!maceRestoreScheduled) {
                return;
            }
            maceRestoreScheduled = false;
            clearPreparedHotbarSlot(player, true);
            preparedMace = null;
            macePreparedTicks = 0;
            maceSwapCooldownUntil = System.currentTimeMillis() + MACE_SWAP_COOLDOWN_MS;
        });
    }

    private void recoverOrphanedActions(ClientPlayerEntity player) {
        boolean schedulerFinished = GrimDelayHandler.script.isFinished();
        if (AuraAttackRecoveryPolicy.isOrphanedScheduledAction(maceSwapScheduled, schedulerFinished)) {
            maceSwapScheduled = false;
            resetMaceSwapState();
        }
        if (AuraAttackRecoveryPolicy.isOrphanedScheduledAction(maceRestoreScheduled, schedulerFinished)) {
            clearMacePreparation(player, true);
        }
    }

    private void clearPreparedHotbarSlot(ClientPlayerEntity player, boolean restoreSelectedSlot) {
        AuraRuntime.INSTANCE.inventoryService().hotbarSlotSwapper().cancel(this);
        if (restoreSelectedSlot && player != null) {
            if (maceInventorySourceSlot != -1 && maceInventoryTargetSlot != -1) {
                PlayerActionUtil.INSTANCE.windowClick(
                        SlotActionType.SWAP,
                        maceInventorySourceSlot,
                        maceInventoryTargetSlot,
                        true);
            }
            if (maceRestoreSelectedSlot != -1) {
                maceInternalSlotChange = true;
                try {
                    player.getInventory().setSelectedSlot(maceRestoreSelectedSlot);
                    player.networkHandler.sendPacket(
                            new UpdateSelectedSlotC2SPacket(maceRestoreSelectedSlot));
                } finally {
                    maceInternalSlotChange = false;
                }
            }
        }
        maceRestoreSelectedSlot = -1;
        maceInventorySourceSlot = -1;
        maceInventoryTargetSlot = -1;
    }

    private void resetMaceSwapState() {
        preparedMace = null;
        maceRestoreSelectedSlot = -1;
        maceInventorySourceSlot = -1;
        maceInventoryTargetSlot = -1;
        macePreparedTicks = 0;
        maceRestoreAtAge = Integer.MIN_VALUE;
    }

    private void clearMacePreparation(ClientPlayerEntity player, boolean restoreServerSlot) {
        maceSwapScheduled = false;
        maceRestoreScheduled = false;
        maceRestoreAtAge = Integer.MIN_VALUE;
        clearPreparedHotbarSlot(player, restoreServerSlot);
        resetMaceSwapState();
    }

    private Rotation currentRotation() {
        NEWAngle angle = NEWAngleConnection.INSTANCE.getRotation();
        return new Rotation(angle.getYaw(), angle.getPitch());
    }
}
