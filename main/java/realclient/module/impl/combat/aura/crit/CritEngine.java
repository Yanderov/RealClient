package realclient.module.impl.combat.aura.crit;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.mob.AmbientEntity;
import net.minecraft.entity.mob.GhastEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.SlimeEntity;
import net.minecraft.entity.mob.PhantomEntity;
import net.minecraft.entity.passive.AllayEntity;
import net.minecraft.entity.passive.GolemEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.scoreboard.ReadableScoreboardScore;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.mixin.BossBarHudAccessor;
import realclient.mixin.ItemCooldownManagerAccessor;
import realclient.mixin.ItemCooldownManagerEntryAccessor;
import realclient.mixin.PlayerListHudAccessor;
import realclient.mixin.aura.ClientPlayerEntityAccessor;
import realclient.mixin.aura.MinecraftClientInvoker;
import realclient.module.impl.combat.aura.AttackAura;
import realclient.module.impl.combat.ElytraTarget;
import realclient.module.impl.combat.aura.attack.ShieldBreaker;
import realclient.module.impl.combat.aura.Angle;
import realclient.module.impl.combat.aura.AngleConnection;
import realclient.module.impl.extra.assistant.InventoryHandler;
import realclient.module.impl.extra.assistant.StopHandler;
import realclient.module.impl.extra.assistant.UseableHandler;

import realclient.event.player.EventInput;
import realclient.utils.chat.ClientChat;
import realclient.utils.friends.FriendStorage;
import realclient.utils.rotation.impl.FreeLookUtil;

import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * Isolated execution port of Delta Aura's target/critical/attack path.
 * The only RealClient-owned input is the already-computed FunTime packet rotation.
 */
public final class CritEngine {
    private static final MinecraftClient MC = MinecraftClient.getInstance();
    private static final ThreadLocal<Integer> ATTACK_DISPATCH_DEPTH = ThreadLocal.withInitial(() -> 0);

    private final AttackAura aura;
    private final CritMaceState mace = new CritMaceState();
    private final ShieldBreaker shieldBreaker = new ShieldBreaker();
    private LivingEntity target;
    private int ticksSinceAttack;
    private boolean willLand;
    private boolean rotationPreparation;
    private int movementStopTicks;
    private int attackCount = -1;
    private boolean manualCrosshairGate;
    private long lastAttackTimeMs;

    public CritEngine(AttackAura aura) {
        this.aura = aura;
    }

    public static boolean isDispatchingAttack() {
        return ATTACK_DISPATCH_DEPTH.get() > 0;
    }

    public void enable() {
        target = null;
        willLand = false;
        rotationPreparation = false;
        movementStopTicks = 0;
        lastAttackTimeMs = 0L;
        mace.reset(null, false);
    }

    public void disable() {
        mace.reset(MC.player, true);
        target = null;
        willLand = false;
        rotationPreparation = false;
        movementStopTicks = 0;
    }

    public void globalTick() {
        if (MC.player != null) {
            ticksSinceAttack++;
        }
    }

    public LivingEntity updateTarget() {
        if (MC.player == null || MC.world == null) {
            target = null;
            return null;
        }
        if (target == null || !isValidTarget(target)
                || (MaceUtil.isHoldingMace() && !willLand
                && !MC.player.getItemCooldownManager().isCoolingDown(Items.MACE.getDefaultStack()))) {
            LivingEntity previous = target;
            boolean fresh = previous == null || !isValidTarget(previous);
            target = fresh && aura.critBlockBehindWalls.getValue() && !aura.wallsIgnored()
                    ? search(false).or(() -> search(true)).orElse(null)
                    : search(true).orElse(null);
        }
        return target;
    }

    /** Delta's first u() call, before its w() aim sampling and rotation update. */
    public void beforeRotation() {
        if (target == null) {
            rotationPreparation = false;
            return;
        }
        tryAttack();
    }

    /** Delta Aura.w() state work after aim sampling and before rotation dispatch. */
    public void prepareRotation() {
        if (target == null) {
            rotationPreparation = false;
            return;
        }
        tryManualCrosshairAttack();
        boolean blocked = blocksForUseOrScreen();
        rotationPreparation = canAttackNow() || AuraUtil.canPrepare(ticksSinceAttack, target, blocked);
        if (rotationPreparation && aura.critSmartSprint.getValue()
                && !MC.player.isTouchingWater() && !MC.player.isOnGround()) {
            movementStopTicks = 1;
        }
    }

    /** Delta's second u() call, after its w() rotation update. */
    public void afterRotation() {
        if (target != null) {
            tryAttack();
        }
        rotationPreparation = false;
    }

    public void playerTick() {
        if (MC.player == null || MC.world == null) return;
        mace.tick(target, ticksSinceAttack);
    }

    public boolean canAttackNow() {
        if (MC.player == null || target == null) {
            return false;
        }
        if (CritTimingPolicy.itemUseBlocked(
                aura.critBlockUsingItem.getValue(), MC.player.isUsingItem(),
                MC.player.getItemUseTimeLeft(), ticksSinceAttack)) {
            ticksSinceAttack = 8;
            return false;
        }
        if (blocksForScreen() || !AuraUtil.raycastClosestPoint(target, aura.attackDistance())) {
            return false;
        }
        if (!CritTimingPolicy.cooldownReady(
                mace.prepared,
                MC.player.fallDistance,
                MaceUtil.isHoldingMace(),
                MC.player.getItemCooldownManager().isCoolingDown(MC.player.getMainHandStack()),
                MC.player.getAttackCooldownProgress(0.5F),
                ticksSinceAttack)) {
            return false;
        }
        // No crits exist in water on the server: at the surface (eyes above water) the
        // critical-state check never passes, so attack normally instead of waiting forever.
        if (MC.player.isTouchingWater() || MC.player.isSwimming() || MC.player.isSubmergedInWater()) {
            return true;
        }
        return CritTimingPolicy.criticalPermission(
                AuraUtil.isCriticalState(),
                aura.critAdaptiveHits.getValue(),
                MC.player.isOnGround(),
                MC.player.input.playerInput.jump(),
                AuraUtil.canCriticalHit());
    }

    public boolean isRotationReady() {
        return rotationPreparation || canAttackNow();
    }

    private boolean consumeAuraMovementStop() {
        if (movementStopTicks > 0 && target != null
                && AuraUtil.raycastClosestPoint(target, aura.attackDistance())) {
            if (movementStopTicks > 0) movementStopTicks--;
            return true;
        }
        return false;
    }

    public void applyInput(EventInput event, boolean focusedCorrection) {
        if (event == null || MC.player == null) return;
        if (target != null) {
            float intentYaw = focusedCorrection
                    ? (float) MathHelper.wrapDegrees(Math.toDegrees(Math.atan2(
                    target.getZ() - MC.player.getZ(), target.getX() - MC.player.getX())) - 90.0D)
                    : FreeLookUtil.active ? FreeLookUtil.freeYaw : MC.player.getYaw();
            float silentYaw = AngleConnection.INSTANCE.getRotation().getYaw();
            MovementPolicy.Direction corrected = MovementPolicy.correct(
                    event.getForward(), event.getStrafe(), intentYaw, silentYaw);
            event.setForward(corrected.forward());
            event.setStrafe(corrected.strafe());
        }
        // Delta Aura and the global StopHandler are separate InputEvent listeners.
        // Aura's one-tick stop is consumed even while the global handler also owns input.
        boolean auraMovementStop = consumeAuraMovementStop();
        if (StopHandler.INSTANCE.active()) {
            event.setForward(0.0F);
            event.setStrafe(0.0F);
            event.setJump(false);
        } else if (auraMovementStop) {
            event.setForward(0.0F);
            event.setStrafe(0.0F);
        }
    }

    public int getAttackCount() {
        return attackCount;
    }

    public boolean attackedWithin(long milliseconds) {
        return lastAttackTimeMs > 0L && System.currentTimeMillis() - lastAttackTimeMs < milliseconds;
    }

    public void setWillLand(boolean value) {
        willLand = value && MC.player != null && !MC.player.isOnGround();
    }

    private void tryAttack() {
        if (MC.player == null || MC.interactionManager == null || target == null) {
            return;
        }
        Angle rotation = AngleConnection.INSTANCE.getRotation();
        if (!AuraUtil.raycast(rotation.getYaw(), rotation.getPitch(), aura.attackDistance(),
                target, !aura.critBlockBehindWalls.getValue() || aura.wallsIgnored())) {
            return;
        }
        if (!canAttackNow()) {
            return;
        }
        if (aura.critBreakShield.getValue()
                && target instanceof PlayerEntity shieldTarget
                && shieldBreaker.tryBreakShield(shieldTarget, () -> dispatchAttack(target))) {
            ticksSinceAttack = 0;
            attackCount++;
            lastAttackTimeMs = System.currentTimeMillis();
            return;
        }

        boolean skipSprintReset = false;
        if ((mace.prepared || (MC.player.fallDistance > 2.0F && aura.critAutoMace.getValue()))
                && findItem(Items.MACE) != -1) {
            if (MC.player.fallDistance < 1.5F) {
                return;
            }
            double landingDistance = MaceUtil.predictLanding(MC.player, MC.world)
                    .map(position -> position.distanceTo(target.getEntityPos()))
                    .orElse(33.0D);
            boolean hitNow = landingDistance > 2.0D;
            if ((!willLand && !MaceUtil.predictsHazardWithinTwoTicks()
                    && aura.critMaceDamageBoost.getValue() && !hitNow)
                    || !MaceUtil.isHoldingMace()
                    || MC.player.isGliding()) {
                return;
            }
            skipSprintReset = true;
        }

        ClientPlayerEntityAccessor sprint = (ClientPlayerEntityAccessor) MC.player;
        boolean stopSprint = false;
        if (sprint.crit$getLastSprinting()
                && !MC.player.isTouchingWater()
                && !MC.player.isInLava()
                && !MC.player.isSwimming()
                && !MC.player.isOnGround()
                && !skipSprintReset) {
            movementStopTicks = 1;
            if (!aura.critSmartSprint.getValue()) {
                stopSprint = true;
            } else if (sprint.crit$getLastSprinting()) {
                return;
            }
        }

        AttackSequence.execute(
                stopSprint,
                () -> sprint.crit$setLastSprinting(false),
                () -> MC.player.setSprinting(false),
                () -> MC.player.networkHandler.sendPacket(new ClientCommandC2SPacket(
                        MC.player, ClientCommandC2SPacket.Mode.STOP_SPRINTING)),
                () -> dispatchAttack(target),
                () -> MC.player.swingHand(Hand.MAIN_HAND));
        ticksSinceAttack = 0;
        attackCount++;
        lastAttackTimeMs = System.currentTimeMillis();
    }

    /** Delta Aura.w() manual-crosshair attack branch, before critical preparation. */
    private void tryManualCrosshairAttack() {
        if (MC.player == null || target == null || ticksSinceAttack < 2) {
            return;
        }
        Angle silentRotation = AngleConnection.INSTANCE.getRotation();
        if (!((donorScoreboardHealth(target) > 6.0F || attackCount > 43)
                && attackCount >= 33
                && (ticksSinceAttack == 4 || Math.random() > 0.5D)
                && (!manualCrosshairGate || !AuraUtil.raycast(
                silentRotation.getYaw(), silentRotation.getPitch(), 3.0D, target, false)))) {
            return;
        }
        int depth = ATTACK_DISPATCH_DEPTH.get();
        ATTACK_DISPATCH_DEPTH.set(depth + 1);
        try {
            ((MinecraftClientInvoker) MC).crit$invokeDoAttack();
        } finally {
            if (depth == 0) {
                ATTACK_DISPATCH_DEPTH.remove();
            } else {
                ATTACK_DISPATCH_DEPTH.set(depth);
            }
        }
        ClientChat.info("Delta 1.21.4", Boolean.toString(manualCrosshairGate));
        if (Math.random() > 0.5D) {
            manualCrosshairGate = !manualCrosshairGate;
        }
        attackCount = (int) random(-10.0F, 10.0F);
    }

    private float donorScoreboardHealth(LivingEntity entity) {
        if (MC.world != null) {
            Scoreboard scoreboard = MC.world.getScoreboard();
            for (var objective : scoreboard.getObjectives()) {
                ReadableScoreboardScore score = scoreboard.getScore(entity, objective);
                if (score != null) {
                    return score.getScore();
                }
            }
        }
        return entity.getHealth() + entity.getAbsorptionAmount();
    }

    private static float random(float min, float max) {
        return (float) (Math.random() * (max - min) + min);
    }

    private boolean blocksForUseOrScreen() {
        boolean itemUse = MC.player != null && CritTimingPolicy.itemUseBlocked(
                aura.critBlockUsingItem.getValue(), MC.player.isUsingItem(),
                MC.player.getItemUseTimeLeft(), ticksSinceAttack);
        if (itemUse) ticksSinceAttack = 8;
        return itemUse || blocksForScreen();
    }

    private void dispatchAttack(LivingEntity attackTarget) {
        int depth = ATTACK_DISPATCH_DEPTH.get();
        ATTACK_DISPATCH_DEPTH.set(depth + 1);
        try {
            MC.interactionManager.attackEntity(MC.player, attackTarget);
            // RW wall bypass (newest WallBypass logic): the hit is sent twice.
            // The sequence swing after this dispatch covers the first hit.
            if (realclient.module.impl.combat.aura.target.WallBypass.applies(attackTarget)) {
                MC.interactionManager.attackEntity(MC.player, attackTarget);
                MC.player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
            }
        } finally {
            if (depth == 0) {
                ATTACK_DISPATCH_DEPTH.remove();
            } else {
                ATTACK_DISPATCH_DEPTH.set(depth);
            }
        }
    }

    private boolean blocksForScreen() {
        if (!aura.critBlockContainers.getValue() || MC.currentScreen == null) {
            return false;
        }
        return !(MC.currentScreen instanceof realclient.wui.client.ui.MenuPanel);
    }

    private Optional<LivingEntity> search(boolean allowBehindWalls) {
        if (MC.world == null || MC.player == null) {
            return Optional.empty();
        }
        Vec3d eye = MC.player.getEyePos();
        double reach = aura.attackDistance() + aura.critExtraRange.getValue();
        Comparator<LivingEntity> order;
        if (MaceUtil.isHoldingMace()) {
            Vec3d landing = MaceUtil.predictLanding(MC.player, MC.world).orElse(null);
            Vec3d landingEye = landing == null ? null
                    : landing.add(0.0D, MC.player.getStandingEyeHeight(), 0.0D);
            order = Comparator.comparing((LivingEntity entity) ->
                            !AuraUtil.hasVisibleSurfacePoint(eye, entity, reach)
                                    && (landingEye == null
                                    || !AuraUtil.hasVisibleSurfacePoint(landingEye, entity, reach)))
                    .thenComparing(entity -> MC.player.fallDistance > 1.0F && !hasArmor(entity))
                    .thenComparingDouble(AuraUtil::squaredDistanceToBox);
        } else {
            order = switch (aura.critTargetPriority.getValue()) {
                case "Distance" -> Comparator.comparingDouble(AuraUtil::squaredDistanceToBox);
                case "Health" -> Comparator.comparingDouble(LivingEntity::getHealth);
                default -> Comparator.comparingDouble(entity -> Math.acos(MathHelper.clamp(
                        Vec3d.fromPolar(MC.player.getPitch(), MC.player.getYaw()).dotProduct(
                                entity.getBoundingBox().getCenter().subtract(eye).normalize()),
                        -1.0D, 1.0D)));
            };
        }

        Stream<LivingEntity> candidates = StreamSupport.stream(MC.world.getEntities().spliterator(), false)
                .filter(LivingEntity.class::isInstance)
                .map(LivingEntity.class::cast)
                .filter(entity -> entity != MC.player && entity.isAlive())
                .filter(this::isInDynamicRange)
                .filter(this::isValidTarget);
        if (!allowBehindWalls) {
            candidates = candidates.filter(entity -> AuraUtil.hasVisibleSurfacePoint(eye, entity, reach));
        }
        return candidates.min(order);
    }

    private boolean isInDynamicRange(LivingEntity entity) {
        ElytraTarget elytraTarget = ElytraTarget.getInstance();
        if (elytraTarget != null && elytraTarget.enable && MC.player.isGliding()) {
            return true;
        }
        int maceSlot = findItem(Items.MACE);
        double reach = aura.attackDistance()
                + aura.critExtraRange.getValue()
                + MC.player.getVelocity().length() * 3.0D
                + (maceSlot == -1 || MC.player.fallDistance <= 1.5F ? 0.0D : 1.5D)
                + (aura.critMaceHelper.getValue() && maceSlot != -1
                && MaceUtil.predictLanding(MC.player, MC.world)
                .map(position -> MC.player.getY() - position.y > 2.0D).orElse(false)
                ? 10.0D : 0.0D);
        return AuraUtil.inRange(entity, reach);
    }

    private boolean isValidTarget(LivingEntity entity) {
        if (entity == null || !entity.isAlive() || !isInDynamicRange(entity)) {
            return false;
        }
        if (entity instanceof PlayerEntity) {
            boolean friend = FriendStorage.isFriend(entity.getName().getString());
            boolean naked = !hasArmor(entity);
            if (!aura.critTargetType.isSelected("Players")) {
                return false;
            }
            if (friend) {
                return aura.critTargetType.isSelected("Friends");
            }
            return !naked || aura.critTargetType.isSelected("Naked Players");
        }
        if (entity instanceof HostileEntity || entity instanceof SlimeEntity
                || entity instanceof GhastEntity || entity instanceof PhantomEntity
                || entity instanceof EnderDragonEntity) {
            return aura.critTargetType.isSelected("Mobs");
        }
        if (entity instanceof PassiveEntity || entity instanceof GolemEntity
                || entity instanceof AllayEntity || entity instanceof AmbientEntity) {
            return aura.critTargetType.isSelected("Animals");
        }
        return false;
    }

    private boolean hasArmor(LivingEntity entity) {
        return Stream.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)
                .anyMatch(slot -> {
                    var stack = entity.getEquippedStack(slot);
                    return stack.isIn(ItemTags.HEAD_ARMOR)
                            || stack.isIn(ItemTags.CHEST_ARMOR)
                            || stack.isIn(ItemTags.LEG_ARMOR)
                            || stack.isIn(ItemTags.FOOT_ARMOR);
                });
    }

    private int findItem(net.minecraft.item.Item item) {
        if (MC.player == null) return -1;
        for (int slot = 0; slot < 36; slot++) {
            if (MC.player.getInventory().getStack(slot).isOf(item)) return slot;
        }
        return -1;
    }

    private boolean isFunTimeServer() {
        if (MC.player == null || MC.player.networkHandler == null) return false;
        String address = MC.getCurrentServerEntry() == null ? "" : MC.getCurrentServerEntry().address;
        String header = "";
        if (MC.inGameHud != null) {
            net.minecraft.text.Text text = ((PlayerListHudAccessor) MC.inGameHud.getPlayerListHud())
                    .realclient$getHeader();
            header = text == null ? "" : text.getString();
        }
        return address.toLowerCase(Locale.ROOT).contains("funtime")
                || header.toLowerCase(Locale.ROOT).contains("funtime");
    }

    private boolean hasPvpBossBar() {
        if (MC.inGameHud == null) return false;
        Map<java.util.UUID, BossBar> bars = ((BossBarHudAccessor) MC.inGameHud.getBossBarHud()).getBossBars();
        return bars.values().stream().anyMatch(bar -> {
            String name = bar.getName().getString().toLowerCase(Locale.ROOT);
            return name.contains("pvp") || name.contains("пвп") || name.contains("дуэль");
        });
    }

    private final class CritMaceState {
        private int windChargeTicks;
        private boolean prepared;
        private int restoreSlot = -1;
        private int sourceSlot = -1;

        private void tick(LivingEntity currentTarget, int auraTicks) {
            ClientPlayerEntity player = MC.player;
            if (player == null) return;
            if (!aura.critMaceHelper.getValue()) return;
            windChargeTicks--;
            java.util.List<UseableHandler.Task> useTasks = UseableHandler.INSTANCE.tasks();
            if ((windChargeTicks <= 198 && player.isOnGround())
                    || player.isTouchingWater() || player.age < 5) {
                if (prepared && useTasks.isEmpty()) restore(player);
                windChargeTicks = 0;
            }
            if (!useTasks.isEmpty() && useTasks.getFirst().requested().isOf(Items.WIND_CHARGE)) {
                windChargeTicks = 200;
            }
            int maceSlot = findItem(Items.MACE);
            if (!aura.critAutoMace.getValue() || maceSlot == -1) return;
            if (isFunTimeServer() && !hasPvpBossBar()) return;
            if (!maceCooldownEndsWithinTenTicks(player)) return;
            if (currentTarget == null || currentTarget.isBlocking() || player.isOnGround()
                    || MaceUtil.isHoldingMace() || prepared || player.fallDistance <= 0.0F
                    || !useTasks.isEmpty() || !InventoryHandler.INSTANCE.tasks().isEmpty()
                    || Math.hypot(currentTarget.getX() - player.getX(), currentTarget.getZ() - player.getZ()) > 6.0D) {
                return;
            }
            Vec3d landing = MaceUtil.predictLanding(player, MC.world).orElse(null);
            if (auraTicks <= 1 || landing == null
                    || player.getY() + player.getVelocity().y <= landing.y
                    || player.getY() - landing.y <= 3.5D) {
                return;
            }
            prepared = true;
            restoreSlot = player.getInventory().getSelectedSlot();
            sourceSlot = maceSlot;
            if (maceSlot <= 8) {
                player.getInventory().setSelectedSlot(maceSlot);
            } else {
                InventoryHandler.INSTANCE.move(maceSlot, restoreSlot, 1);
            }
        }

        private boolean maceCooldownEndsWithinTenTicks(ClientPlayerEntity player) {
            try {
                ItemCooldownManagerAccessor accessor = (ItemCooldownManagerAccessor) player.getItemCooldownManager();
                Object entry = accessor.getEntries().get(player.getItemCooldownManager()
                        .getGroup(Items.MACE.getDefaultStack()));
                return entry == null
                        || ((ItemCooldownManagerEntryAccessor) entry).invokeEndTick() - accessor.getTick() <= 10;
            } catch (Throwable ignored) {
                return true;
            }
        }

        private void restore(ClientPlayerEntity player) {
            if (sourceSlot > 8) {
                InventoryHandler.INSTANCE.move(
                        restoreSlot, sourceSlot, 1);
            } else if (restoreSlot >= 0) {
                player.getInventory().setSelectedSlot(restoreSlot);
            }
            prepared = false;
            restoreSlot = -1;
            sourceSlot = -1;
        }

        private void reset(ClientPlayerEntity player, boolean restore) {
            if (restore && prepared && player != null) restore(player);
            prepared = false;
            restoreSlot = -1;
            sourceSlot = -1;
            windChargeTicks = 0;
        }
    }

}
