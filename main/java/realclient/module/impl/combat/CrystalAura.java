package realclient.module.impl.combat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.Util;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.player.EventInput;
import realclient.event.player.EventPostMotion;
import realclient.event.player.EventPreMotion;
import realclient.event.render.EventRender3D;
import realclient.event.render.EventScreen;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.combat.aura.TargetFollow;
import realclient.utils.chat.ClientChat;
import realclient.utils.friends.FriendStorage;
import realclient.utils.player.InventoryActionUtil;
import realclient.utils.swap.InventoryUtils;
import realclient.zenith.ZWorldRender;

/**
 * CrystalAura ported from RealClient (decompiled): global-best crystal placement
 * around players in aggro range with 2-tick gravity prediction, 27-sample
 * exposure damage and armor/resistance scaling; city-block mining, auto
 * obsidian placement, packet/normal slot swaps and break modes, offhand
 * crystal management gated by AutoTotem HP, region-block detection, spawn
 * instant-break with CPS tracking. Rotation is a direct silent set.
 */
@IModule(name = "CrystalAura", description = "Blasts crystals at everyone around", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class CrystalAura extends Module {

    private final MultiBooleanSetting options = new MultiBooleanSetting("Settings",
            new BooleanSetting("Never Damage Self", true),
            new BooleanSetting("Movement Correction", true),
            new BooleanSetting("Adjust Aim", false),
            new BooleanSetting("Block Highlight", false));
    private final ModeSetting rangeMode = new ModeSetting("Range", "Grim", "Custom", "Grim");
    private final SliderSetting customRange = new SliderSetting("Distance", 3.8, 1.5, 6.0, 0.1)
            .hidden(() -> !rangeMode.is("Custom"));
    private final SliderSetting attackDelay = new SliderSetting("Delay", 50.0, 0.0, 1000.0, 1.0);
    private final BooleanSetting useOffhandCrystals = new BooleanSetting("Use Offhand Crystals", false);
    private final BooleanSetting onlyWhileTargetAirborne = new BooleanSetting("Only While Target Airborne", true);
    private final BooleanSetting regionProtectionCheck = new BooleanSetting("Region Protection", true)
            .description("Grief-server mode");
    private final BooleanSetting placeObsidian = new BooleanSetting("Place Obsidian", false);
    private final BooleanSetting breakObstacles = new BooleanSetting("Break Blocks", false);
    private final BooleanSetting pauseWhileUsingItem = new BooleanSetting("Don't Use While Eating", true);
    private final SliderSetting blockActionDelay = new SliderSetting("Block Delay", 50.0, 0.0, 500.0, 1.0);
    private final ModeSetting swapMode = new ModeSetting("Swap", "Normal", "Normal", "Packet");
    private final ModeSetting breakMode = new ModeSetting("Breaking", "Packet", "Packet", "Normal");
    private final SliderSetting targetRange = new SliderSetting("Aggro Range", 10.0, 1.0, 30.0, 1.0);
    private final BooleanSetting showPlacementCps = new BooleanSetting("Show Block CPS", true)
            .hidden(() -> !options.get("Block Highlight"));

    private BlockPos targetCrystalBase;
    public EndCrystalEntity closestCrystal;
    private Vec3d rotationTarget;
    private BlockPos cityBlockToMine;

    private long attackTimerAt;
    private long placementTimerAt;
    private float rotateYaw;
    private float rotatePitch;
    private boolean rotationOwned;
    private boolean aimApplied;
    private float savedCamYaw;
    private float savedCamPitch;
    private boolean correctionActive;
    private int attackOriginalSlot = -1;
    private boolean attackSlotSwapped;
    private int placementOriginalSlot = -1;

    private boolean regionPlacementBlocked;
    private Vec3d regionBlockPosition;
    private static final double REGION_BLOCK_RADIUS = 12.0;

    private int trackedCrystalId = -1;
    private int trackedCrystalSinceTick;
    private int instantBreakCrystalId = -1;

    private BlockPos pendingObsidianPos;
    private BlockHitResult pendingObsidianHit;
    private Vec3d pendingObsidianHitVec;
    private int pendingObsidianSlot = -1;

    private BlockPos expectedCrystalPosition;
    private boolean awaitingCrystalSpawn;
    private final List<Long> recentCrystalPlacements = new ArrayList<>();
    private final Map<Integer, Float> verticalVelocity = new HashMap<>();

    private BlockPos miningTarget;
    private int miningToolSlot = -1;
    private boolean miningStarted;
    private long miningStartedAt;
    private long miningBreakTimeMs;
    private int miningOriginalSlot = -1;
    private long lastNoToolWarnAt;

    private record PlacementCandidate(BlockPos pos, double score) {
    }

    private record CityCandidate(BlockPos crystalBase, BlockPos blockToMine, double score) {
    }

    /** Legacy hook from ClientPlayerEntityMixin (pre-motion action point). */
    public static void onPreMotion() {
    }

    public CrystalAura() {
        realclient.module.impl.misc.CrystalOptimizer.crystalAuraActive = () -> enable;
        addSettings(rangeMode, options, customRange, attackDelay, blockActionDelay,
                useOffhandCrystals, onlyWhileTargetAirborne, regionProtectionCheck,
                placeObsidian, breakObstacles, pauseWhileUsingItem, breakMode, swapMode,
                targetRange, showPlacementCps);
    }

    private double getCrystalRange() {
        return rangeMode.is("Grim") ? 4.1 : customRange.get().doubleValue();
    }

    public boolean check() {
        return shouldCorrectMovement();
    }

    public boolean shouldCorrectMovement() {
        return options.get("Movement Correction") && enable && rotationOwned;
    }

    public boolean hasRotationTarget() {
        return targetCrystalBase != null || closestCrystal != null;
    }

    @Override
    public void onEnable() {
        super.onEnable();
        releaseRotation();
        restoreAttackSlot();
        clearTracked();
        clearPendingObsidian();
        clearPendingCrystal();
        placementOriginalSlot = -1;
        verticalVelocity.clear();
        recentCrystalPlacements.clear();
        awaitingCrystalSpawn = false;
    }

    @Override
    public void onDisable() {
        resetState();
        super.onDisable();
    }

    public void resetState() {
        releaseRotation();
        restoreAttackSlot();
        restorePlacementSlot();
        targetCrystalBase = null;
        closestCrystal = null;
        rotationTarget = null;
        clearTracked();
        clearPendingObsidian();
        clearPendingCrystal();
        resetMiningState();
        placementTimerAt = System.currentTimeMillis();
        regionPlacementBlocked = false;
        regionBlockPosition = null;
        verticalVelocity.clear();
        recentCrystalPlacements.clear();
    }

    // ------------------------------------------------------------------ events

    @EventInit
    public void onPacket(EventPacket event) {
        if (!event.isReceive() || mc.player == null || mc.world == null) return;
        var packet = event.getPacket();
        if (regionProtectionCheck.get() && packet instanceof GameMessageS2CPacket msg) {
            if (msg.content().getString().contains("can't place that block here")) {
                regionPlacementBlocked = true;
                regionBlockPosition = mc.player.getEntityPos();
            }
            return;
        }
        if (packet instanceof EntitySpawnS2CPacket spawn
                && spawn.getEntityType() == net.minecraft.entity.EntityType.END_CRYSTAL) {
            BlockPos crystalPos = BlockPos.ofFloored(spawn.getX(), spawn.getY(), spawn.getZ());
            if (awaitingCrystalSpawn && expectedCrystalPosition != null
                    && crystalPos.equals(expectedCrystalPosition)) {
                awaitingCrystalSpawn = false;
                recentCrystalPlacements.add(System.currentTimeMillis());
            }
            Vec3d origin = new Vec3d(spawn.getX(), spawn.getY(), spawn.getZ());
            double range = getCrystalRange();
            if (mc.player.getEntityPos().squaredDistanceTo(origin) <= range * range
                    && !isUnsafeCrystalPos(crystalPos.down())
                    && hasTargetInRange()) {
                instantBreakCrystalId = spawn.getEntityId();
            }
        }
    }

    @EventInit
    public void onPreMotion(EventPreMotion event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
        applySilentAim();
        manageOffhand();
        if (pauseWhileUsingItem.get() && mc.player.isUsingItem()
                && !mc.player.getMainHandStack().isOf(Items.SHIELD)) {
            releaseRotation();
            correctionActive = false;
            restoreAttackSlot();
            clearTracked();
            clearPendingObsidian();
            restorePlacementSlot();
            return;
        }
        if (isPlayerInStillFluid()) {
            releaseRotation();
            restoreAttackSlot();
            clearTracked();
            clearPendingObsidian();
            restorePlacementSlot();
            return;
        }
        processInstantBreak();
        updateAura();
        correctionActive = shouldCorrectMovement();
        if (trackedCrystalId != -1 && mc.player.age >= trackedCrystalSinceTick) {
            attackTrackedCrystal();
        }
    }

    @EventInit
    public void onInput(EventInput event) {
        if (!correctionActive || mc.player == null) return;
        float forward = event.getForward();
        float strafe = event.getStrafe();
        if (forward == 0.0F && strafe == 0.0F) return;
        float heading = mc.player.getYaw() - (float) Math.toDegrees(Math.atan2(strafe, forward));
        boolean[] keys = TargetFollow.keys(heading, rotateYaw);
        event.setForward((keys[0] ? 1.0F : 0.0F) - (keys[1] ? 1.0F : 0.0F));
        event.setStrafe((keys[2] ? 1.0F : 0.0F) - (keys[3] ? 1.0F : 0.0F));
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        if (options.get("Block Highlight") && rotationTarget != null) {
            ZWorldRender.queue(new Box(BlockPos.ofFloored(rotationTarget)), 0xFFFFFFFF);
        }
        if (miningTarget != null) {
            ZWorldRender.queue(miningProgressBox(), 0xFF00FF50);
        }
        ZWorldRender.flush(event);
    }

    @EventInit
    public void onRender2D(EventScreen event) {
        if (!showPlacementCps.get() || !options.get("Block Highlight") || rotationTarget == null) return;
        long now = System.currentTimeMillis();
        recentCrystalPlacements.removeIf(t -> now - t > 1000L);
        if (recentCrystalPlacements.isEmpty()) return;
        float[] xy = project(rotationTarget.add(0, 1.2, 0), event.viewportWidth(), event.viewportHeight());
        if (xy == null) return;
        var renderer = event.renderer();
        String text = recentCrystalPlacements.size() + " CPS";
        float size = 16.0F;
        float w = renderer.measureText(event.defaultFont(), text, size).width;
        renderer.text(event.defaultFont(), xy[0] - w / 2.0F, xy[1], size, text, 0xFFFFFFFF);
    }

    private float[] project(Vec3d worldPos, int screenW, int screenH) {
        if (mc.gameRenderer == null || mc.options == null || screenW <= 0 || screenH <= 0) return null;
        var camera = mc.gameRenderer.getCamera();
        Vec3d camPos = camera.getCameraPos();
        org.joml.Quaternionf invRot = camera.getRotation().conjugate(new org.joml.Quaternionf());
        org.joml.Matrix4f view = new org.joml.Matrix4f().rotation(invRot)
                .translate((float) -camPos.x, (float) -camPos.y, (float) -camPos.z);
        float fov = (float) Math.toRadians(mc.options.getFov().getValue());
        org.joml.Matrix4f proj = new org.joml.Matrix4f().perspective(fov,
                (float) screenW / (float) screenH, 0.05F, 1000.0F);
        org.joml.Vector4f clip = new org.joml.Vector4f(
                (float) worldPos.x, (float) worldPos.y, (float) worldPos.z, 1.0F)
                .mul(proj).mul(view);
        if (clip.w <= 0.0F) return null;
        float ndcX = clip.x / clip.w;
        float ndcY = clip.y / clip.w;
        if (ndcX < -1.2F || ndcX > 1.2F || ndcY < -1.2F || ndcY > 1.2F) return null;
        return new float[]{(ndcX * 0.5F + 0.5F) * screenW, (0.5F - ndcY * 0.5F) * screenH};
    }

    // ------------------------------------------------------------------ offhand

    private void manageOffhand() {
        if (!useOffhandCrystals.get()) return;
        boolean shouldUse = shouldUseOffhandCrystal();
        if (shouldUse && !mc.player.getOffHandStack().isOf(Items.END_CRYSTAL)) {
            moveCrystalToOffhand();
        }
    }

    private boolean shouldUseOffhandCrystal() {
        if (!useOffhandCrystals.get()) return false;
        AutoTotem totem = AutoTotem.INSTANCE;
        if (totem != null && totem.enable && mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)
                && mc.player.getHealth() < totem.effectiveThreshold()) {
            return false;
        }
        return true;
    }

    private void moveCrystalToOffhand() {
        for (int i = 0; i < 36; i++) {
            if (!mc.player.getInventory().getStack(i).isOf(Items.END_CRYSTAL)) continue;
            InventoryActionUtil.swapWithOffhand(i);
            return;
        }
    }

    // ------------------------------------------------------------------ main flow

    private boolean updateAura() {
        double range = getCrystalRange();
        int crystalSlot = findCrystalSlot();
        boolean useOffhand = shouldUseOffhandCrystal();

        if (!hasTargetInRange()) {
            releaseRotation();
            restoreAttackSlot();
            restorePlacementSlot();
            clearTracked();
            clearPendingObsidian();
            targetCrystalBase = null;
            rotationTarget = null;
            return false;
        }

        boolean hasOffhandCrystal = useOffhand && mc.player.getOffHandStack().isOf(Items.END_CRYSTAL);

        if (maintainTrackedCrystal()) {
            selectCrystalSlot(crystalSlot, useOffhand);
            return true;
        }
        if (pendingObsidianHit != null) {
            return executePendingObsidianPlacement();
        }
        if (pendingCrystalHit != null) {
            return executePendingCrystalPlacement(crystalSlot, useOffhand);
        }

        closestCrystal = findClosestCrystal(range);
        if (closestCrystal != null && !isUnsafeCrystal(closestCrystal)
                && canDamageAnyTarget(closestCrystal.getBlockPos().down())) {
            selectCrystalSlot(crystalSlot, useOffhand);
            scheduleCrystalAttack(closestCrystal);
            return true;
        }

        if (regionPlacementBlocked && regionBlockPosition != null) {
            if (mc.player.getEntityPos().distanceTo(regionBlockPosition) < REGION_BLOCK_RADIUS) {
                releaseRotation();
                restoreAttackSlot();
                clearPendingObsidian();
                return false;
            }
            regionPlacementBlocked = false;
            regionBlockPosition = null;
        }

        if (crystalSlot == -1 && !hasOffhandCrystal) {
            releaseRotation();
            restoreAttackSlot();
            restorePlacementSlot();
            return false;
        }

        double bestScore = 0.0;
        targetCrystalBase = null;
        cityBlockToMine = null;
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player || !player.isAlive() || isFriend(player)) continue;
            CityCandidate city = findBestCityOpportunity(player, range);
            if (city != null && city.score() > bestScore) {
                bestScore = city.score();
                targetCrystalBase = city.crystalBase();
                cityBlockToMine = city.blockToMine();
            }
            PlacementCandidate placement = findBestPlacement(player, range);
            if (placement != null) {
                double selfDamage = calculateExplosionDamage(placement.pos(), mc.player, 0.0);
                if (options.get("Never Damage Self") && selfDamage > 6.0) continue;
                if (placement.score() > bestScore) {
                    bestScore = placement.score();
                    targetCrystalBase = placement.pos();
                    cityBlockToMine = null;
                }
            }
        }

        if (targetCrystalBase != null) {
            rotationTarget = Vec3d.ofCenter(targetCrystalBase);
            rotateTo(rotationTarget);
        } else if (placeObsidian.get()) {
            if (isPlayerInStillFluid()) return false;
            BlockPos obsidianBase = findBestObsidianPlacement(range);
            if (obsidianBase != null && hasElapsedPlacement()) {
                if (breakObstacles.get()) {
                    BlockPos obstacle = findBreakableObstacle(obsidianBase);
                    if (obstacle != null) {
                        mineObstacle(obstacle);
                        return false;
                    }
                }
                targetCrystalBase = obsidianBase;
                rotationTarget = Vec3d.ofCenter(obsidianBase);
                return prepareObsidianPlacement(obsidianBase);
            }
        }

        if (targetCrystalBase == null) {
            releaseRotation();
            restoreAttackSlot();
            restorePlacementSlot();
            return false;
        }

        if (hasElapsedPlacement()) {
            if (breakObstacles.get() && !isPlayerInStillFluid()) {
                BlockPos obstacle = cityBlockToMine;
                if (obstacle != null && mc.world.getBlockState(obstacle).isAir()) obstacle = null;
                if (obstacle == null) obstacle = findObstacleAboveBases(List.of(targetCrystalBase));
                if (obstacle != null) {
                    mineObstacle(obstacle);
                    return false;
                }
            }
            selectCrystalSlot(crystalSlot, useOffhand);
            placeCrystal(targetCrystalBase);
            placementTimerAt = System.currentTimeMillis();
        }
        return false;
    }

    // ------------------------------------------------------------------ search

    private PlacementCandidate findBestPlacement(LivingEntity target, double range) {
        float prevVy = rememberVerticalVelocity(target);
        BlockPos targetPos = target.getBlockPos();
        LinkedHashSet<BlockPos> candidates = new LinkedHashSet<>();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dy = -4; dy <= 4; dy++) {
                for (int dz = -4; dz <= 4; dz++) {
                    candidates.add(targetPos.add(dx, dy, dz));
                }
            }
        }
        candidates.addAll(collectExtraCandidatePositions(target));

        // Max enemy damage first: self damage is only a tiny tie-breaker now,
        // the placement bonus/multiplier no longer distort the choice.
        double multiplier = 1.0;
        double minDamage = getMinimumTargetDamage(target);
        PlacementCandidate best = null;
        double bestTotal = 0.0;
        BlockPos playerDown = mc.player.getBlockPos().down();
        for (BlockPos candidate : candidates) {
            if (candidate.equals(playerDown)) continue;
            if (onlyWhileTargetAirborne.get() && target.getY() < candidate.getY() + 0.2) continue;
            if (!isValidCrystalBase(candidate, range) || placementIntersectsTarget(candidate, target)) continue;
            double targetDamage = calculateExplosionDamage(candidate, target, 2.0);
            if (targetDamage < minDamage) continue;
            double selfDamage = calculateExplosionDamage(candidate, mc.player, 0.0);
            if (options.get("Never Damage Self") && isLethalToPlayer(selfDamage)) continue;
            if (getMaximumFriendDamage(candidate) > 1.0) continue;
            double total = targetDamage - selfDamage * 0.01;
            if (total <= bestTotal) continue;
            bestTotal = total;
            best = new PlacementCandidate(candidate, total);
        }
        return best;
    }

    private CityCandidate findBestCityOpportunity(LivingEntity target, double range) {
        BlockPos targetPos = target.getBlockPos();
        double multiplier = calculateTargetMultiplier(target, verticalVelocity.getOrDefault(target.getId(), 0.0F));
        double minDamage = getMinimumTargetDamage(target);
        CityCandidate best = null;
        double bestScore = 0.0;
        for (Direction dir : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            BlockPos cityBlock = targetPos.offset(dir);
            BlockPos crystalBase = cityBlock.down();
            if (!isMineableCityBlock(cityBlock)) continue;
            if (!isCrystalResistantBlock(crystalBase)) continue;
            if (mc.player.getEyePos().distanceTo(Vec3d.ofCenter(crystalBase)) > range) continue;
            if (placementIntersectsTarget(crystalBase, target)) continue;
            if (!mc.world.getBlockState(crystalBase.up(2)).isAir()) continue;
            double targetDamage = calculateExplosionDamage(crystalBase, target, 2.0);
            if (targetDamage < minDamage) continue;
            double selfDamage = calculateExplosionDamage(crystalBase, mc.player, 0.0);
            if (options.get("Never Damage Self") && (selfDamage > 6.0 || isLethalToPlayer(selfDamage))) continue;
            if (getMaximumFriendDamage(crystalBase) > 1.0) continue;
            double score = targetDamage - selfDamage * 0.01;
            int toolSlot = bestToolSlot(cityBlock);
            if (toolSlot != -1) {
                score -= Math.min(2.0, estimateBreakTimeMs(cityBlock, toolSlot) / 250.0);
            }
            if (score > bestScore) {
                bestScore = score;
                best = new CityCandidate(crystalBase, cityBlock, score);
            }
        }
        return best;
    }

    private BlockPos findBestObsidianPlacement(double range) {
        if (findHotbarSlot(Items.OBSIDIAN) == -1) return null;
        BlockPos best = null;
        double bestScore = 0.0;
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player || !player.isAlive() || isFriend(player)) continue;
            LinkedHashSet<BlockPos> candidates = new LinkedHashSet<>();
            BlockPos currentBase = player.getBlockPos().down();
            candidates.add(currentBase);
            for (Direction dir : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
                candidates.add(currentBase.offset(dir));
            }
            candidates.add(currentBase.north().east());
            candidates.add(currentBase.north().west());
            candidates.add(currentBase.south().east());
            candidates.add(currentBase.south().west());
            BlockPos predictedBase = predictBlockPos(player, 2.0);
            if (!predictedBase.equals(currentBase)) {
                candidates.add(predictedBase);
                for (Direction dir : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
                    candidates.add(predictedBase.offset(dir));
                }
            }
            if (player.getY() > mc.player.getY() + 0.5) {
                for (int depth = 1; depth <= 3; depth++) {
                    BlockPos below = currentBase.down(depth);
                    candidates.add(below);
                    for (Direction dir : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
                        candidates.add(below.offset(dir));
                    }
                }
            }
            double minDamage = getMinimumTargetDamage(player);
            for (BlockPos candidate : candidates) {
                if (!isValidObsidianPlacement(candidate, range)) continue;
                if (placementIntersectsTarget(candidate, player)) continue;
                double targetDamage = calculateExplosionDamage(candidate, player, 2.0);
                if (targetDamage < minDamage) continue;
                double selfDamage = calculateExplosionDamage(candidate, mc.player, 0.0);
                if (options.get("Never Damage Self") && isLethalToPlayer(selfDamage)) continue;
                if (getMaximumFriendDamage(candidate) > 1.0) continue;
                double score = targetDamage - selfDamage * 0.01;
                if (score > bestScore) {
                    bestScore = score;
                    best = candidate;
                }
            }
        }
        return best;
    }

    private List<BlockPos> collectExtraCandidatePositions(LivingEntity target) {
        List<BlockPos> result = new ArrayList<>();
        BlockPos base = target.getBlockPos();
        Direction[] horizontals = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
        boolean surrounded = true;
        for (Direction dir : horizontals) {
            if (!isObsidianOrBedrock(base.offset(dir))) surrounded = false;
        }
        if (surrounded) {
            for (Direction dir : horizontals) result.add(base.offset(dir));
            result.add(base.north().east());
            result.add(base.north().west());
            result.add(base.south().east());
            result.add(base.south().west());
        }
        BlockPos baseBelow = base.down();
        if (isObsidianOrBedrock(baseBelow)) {
            if (!target.isOnGround()) result.add(baseBelow);
            for (Direction dir : horizontals) {
                BlockPos n = baseBelow.offset(dir);
                if (isObsidianOrBedrock(n)) result.add(n);
            }
        }
        if (!target.isOnGround()) {
            BlockPos predicted = predictBlockPos(target, 4.0);
            for (int yOff : new int[]{-1, 0}) {
                BlockPos p = predicted.up(yOff);
                result.add(p);
                for (Direction dir : horizontals) {
                    BlockPos n = p.offset(dir);
                    if (isObsidianOrBedrock(n)) result.add(n);
                }
            }
        }
        return result;
    }

    // ------------------------------------------------------------------ validity & damage

    private boolean isValidCrystalBase(BlockPos base, double range) {
        if (options.get("Never Damage Self") && nearExplosionReject(base)) return false;
        Block block = mc.world.getBlockState(base).getBlock();
        if (block != Blocks.OBSIDIAN && block != Blocks.BEDROCK) return false;
        BlockPos up = base.up();
        var upState = mc.world.getBlockState(up);
        if (!upState.isAir() && !(breakObstacles.get() && isBreakableBlock(up))) return false;
        if (mc.player.getEyePos().distanceTo(Vec3d.ofCenter(base)) > range) return false;
        if (options.get("Adjust Aim") && raycastBlock(base) == null) return false;
        Box box = new Box(up);
        for (Entity e : mc.world.getOtherEntities(null, box)) {
            if (!e.isAlive() || e.isSpectator()) continue;
            if (e instanceof EndCrystalEntity || e instanceof LivingEntity) return false;
        }
        return true;
    }

    private boolean isValidObsidianPlacement(BlockPos pos, double range) {
        var state = mc.world.getBlockState(pos);
        boolean currentAir = state.isAir();
        boolean currentOk = currentAir || (breakObstacles.get() && isBreakableBlock(pos));
        if (!currentOk) return false;
        var aboveState = mc.world.getBlockState(pos.up());
        boolean aboveAir = aboveState.isAir();
        if (!aboveAir && !(breakObstacles.get() && isBreakableBlock(pos.up()))) return false;
        if (mc.player.getEyePos().distanceTo(Vec3d.ofCenter(pos)) > range) return false;
        if (findPlacementHit(pos) == null && currentAir && aboveAir) return false;
        for (Entity e : mc.world.getOtherEntities(null, new Box(pos))) {
            if (e.isAlive() && !e.isSpectator() && e instanceof LivingEntity) return false;
        }
        return true;
    }

    /** Best visible support face for placing into {@code pos} (Skycore BestVisibleObsidianFaceSelector approach). */
    private BlockHitResult findPlacementHit(BlockPos pos) {
        Vec3d eye = mc.player.getEyePos();
        BlockPos[] supports = {pos.down(), pos.north(), pos.south(), pos.east(), pos.west()};
        Direction[] faces = {Direction.UP, Direction.SOUTH, Direction.NORTH, Direction.WEST, Direction.EAST};
        BlockHitResult best = null;
        double bestDist = Double.MAX_VALUE;
        for (int s = 0; s < supports.length; s++) {
            BlockPos support = supports[s];
            if (mc.world.getBlockState(support).isAir()) continue;
            for (double[] uv : FACE_INSETS) {
                Vec3d point = facePoint(support, faces[s], uv[0], uv[1]);
                var hit = mc.world.raycast(new RaycastContext(eye, point,
                        RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
                if (hit.getType() == HitResult.Type.BLOCK && hit instanceof BlockHitResult bhr
                        && bhr.getBlockPos().equals(support)) {
                    double dist = eye.squaredDistanceTo(point);
                    if (dist < bestDist) {
                        bestDist = dist;
                        best = new BlockHitResult(point, faces[s], support, false);
                    }
                }
            }
        }
        return best;
    }

    private static final double[][] FACE_INSETS = {{0.5, 0.5}, {0.3, 0.3}, {0.7, 0.3}, {0.3, 0.7}, {0.7, 0.7}};

    private static Vec3d facePoint(BlockPos base, Direction dir, double u, double v) {
        double x = base.getX(), y = base.getY(), z = base.getZ();
        return switch (dir) {
            case UP -> new Vec3d(x + u, y + 1.0, z + v);
            case DOWN -> new Vec3d(x + u, y, z + v);
            case NORTH -> new Vec3d(x + u, y + v, z);
            case SOUTH -> new Vec3d(x + u, y + v, z + 1.0);
            case WEST -> new Vec3d(x, y + v, z + u);
            case EAST -> new Vec3d(x + 1.0, y + v, z + u);
        };
    }

    /** Strict visible face hit on a crystal base block (Skycore StrictCrystalAimPicker approach). */
    private BlockHitResult strictFaceHit(BlockPos base) {
        Vec3d eye = mc.player.getEyePos();
        BlockHitResult best = null;
        double bestDist = Double.MAX_VALUE;
        for (Direction dir : Direction.values()) {
            for (double[] uv : FACE_INSETS) {
                Vec3d point = facePoint(base, dir, uv[0], uv[1]);
                var hit = mc.world.raycast(new RaycastContext(eye, point,
                        RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
                if (hit.getType() == HitResult.Type.BLOCK && hit instanceof BlockHitResult bhr
                        && bhr.getBlockPos().equals(base)) {
                    double dist = eye.squaredDistanceTo(point);
                    if (dist < bestDist) {
                        bestDist = dist;
                        best = new BlockHitResult(point, dir, base, false);
                    }
                }
            }
        }
        return best;
    }

    private boolean placementIntersectsTarget(BlockPos base, LivingEntity target) {
        BlockPos targetPos = target.getBlockPos();
        if (base.equals(targetPos) || base.equals(targetPos.down())) return true;
        BlockPos predicted = predictBlockPos(target, 2.0);
        if (base.equals(predicted) || base.equals(predicted.down())) return true;
        Box top = new Box(base.getX(), base.getY() + 1, base.getZ(),
                base.getX() + 1, base.getY() + 2, base.getZ() + 1);
        return target.getBoundingBox().intersects(top);
    }

    private BlockHitResult raycastBlock(BlockPos targetBlock) {
        Vec3d eye = mc.player.getEyePos();
        for (Direction dir : Direction.values()) {
            Vec3d faceCenter = Vec3d.ofCenter(targetBlock).add(Vec3d.of(dir.getVector()).multiply(0.5));
            var hit = mc.world.raycast(new RaycastContext(eye, faceCenter,
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
            if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(targetBlock)) {
                return (BlockHitResult) hit;
            }
        }
        if (!options.get("Adjust Aim")) {
            return new BlockHitResult(Vec3d.ofCenter(targetBlock).add(0, 0.5, 0), Direction.UP, targetBlock, false);
        }
        return null;
    }

    private double calculateExplosionDamage(BlockPos crystalBase, Entity target, double predictionTicks) {
        if (target == null || mc.world == null) return 0.0;
        Vec3d center = new Vec3d(crystalBase.getX() + 0.5, crystalBase.getY() + 1.0, crystalBase.getZ() + 0.5);
        Box predictedBox = predictBoundingBox(target, predictionTicks);
        double distance = center.distanceTo(predictedBox.getCenter());
        if (distance > 12.0) return 0.0;
        double exposure = calculateExposure(center, predictedBox);
        double impact = (1.0 - distance / 12.0) * exposure;
        if (impact <= 0.0) return 0.0;
        double damage = (impact * impact + impact) / 2.0 * 7.0 * 6.0 + 1.0;
        if (target instanceof LivingEntity living) {
            damage = applyArmorAndResistance(living, damage);
        }
        return Math.max(0.0, damage);
    }

    private double calculateExposure(Vec3d center, Box box) {
        int visible = 0;
        int total = 0;
        double[] fractions = {0.0, 0.5, 1.0};
        for (double fx : fractions) {
            for (double fy : fractions) {
                for (double fz : fractions) {
                    Vec3d sample = new Vec3d(
                            MathHelper.lerp(fx, box.minX, box.maxX),
                            MathHelper.lerp(fy, box.minY, box.maxY),
                            MathHelper.lerp(fz, box.minZ, box.maxZ));
                    total++;
                    var hit = mc.world.raycast(new RaycastContext(center, sample,
                            RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
                    double hitDistSq = hit == null ? Double.MAX_VALUE : center.squaredDistanceTo(hit.getPos());
                    if (hit == null || hit.getType() == HitResult.Type.MISS
                            || hitDistSq + 1e-6 >= center.squaredDistanceTo(sample)) {
                        visible++;
                    }
                }
            }
        }
        return total == 0 ? 0.0 : (double) visible / total;
    }

    private double applyArmorAndResistance(LivingEntity living, double damage) {
        double toughness = living.getAttributeValue(EntityAttributes.ARMOR_TOUGHNESS);
        double armorPoints = living.getAttributeValue(EntityAttributes.ARMOR);
        double toughnessScale = 2.0 + toughness / 4.0;
        double effArmor = MathHelper.clamp(armorPoints - damage / toughnessScale, armorPoints * 0.2, 20.0);
        double reduced = damage * (1.0 - effArmor / 25.0);
        var resistance = living.getStatusEffect(StatusEffects.RESISTANCE);
        if (resistance != null) {
            reduced *= Math.max(0.0, 1.0 - 0.2 * (resistance.getAmplifier() + 1));
        }
        return reduced;
    }

    private Vec3d predictPosition(Entity entity, double ticks) {
        Vec3d vel = entity.getVelocity();
        double vx = vel.x, vy = vel.y, vz = vel.z;
        Vec3d pos = entity.getEntityPos();
        double x = pos.x, y = pos.y, z = pos.z;
        int whole = (int) Math.floor(ticks);
        for (int i = 0; i < whole; i++) {
            vy = (vy - 0.08) * 0.98;
            vx *= 0.91;
            vz *= 0.91;
            x += vx;
            y += vy;
            z += vz;
        }
        double frac = ticks - whole;
        if (frac > 0.0) {
            double vyp = (vy - 0.08 * frac) * Math.pow(0.98, frac);
            x += vx * 0.91 * frac;
            y += vyp;
            z += vz * 0.91 * frac;
        }
        return new Vec3d(x, y, z);
    }

    private Box predictBoundingBox(Entity entity, double ticks) {
        Vec3d predicted = predictPosition(entity, ticks);
        Vec3d offset = predicted.subtract(entity.getEntityPos());
        return entity.getBoundingBox().offset(offset.x, offset.y, offset.z);
    }

    private BlockPos predictBlockPos(LivingEntity target, double ticks) {
        return BlockPos.ofFloored(predictPosition(target, ticks));
    }

    private float rememberVerticalVelocity(LivingEntity target) {
        float current = (float) target.getVelocity().y;
        Float prev = verticalVelocity.put(target.getId(), current);
        return prev != null ? prev : current;
    }

    private double calculateTargetMultiplier(LivingEntity target, float prevVy) {
        double multiplier = 1.0;
        double currVy = target.getVelocity().y;
        boolean startedFalling = prevVy > 0.05 && currVy <= 0.05;
        if (startedFalling) {
            multiplier = Math.max(multiplier, 2.0);
        } else if (!target.isOnGround()) {
            multiplier = Math.max(multiplier, currVy < -0.05 ? 1.4 : 1.5);
        }
        if (target.isUsingItem()) multiplier *= 1.3;
        int armorPieces = 0;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (!target.getEquippedStack(slot).isEmpty()) armorPieces++;
        }
        if (armorPieces < 4) multiplier *= 1.3;
        return multiplier;
    }

    private double getMinimumTargetDamage(LivingEntity target) {
        boolean vulnerable = target.getHealth() + target.getAbsorptionAmount() <= 8.0;
        if (!vulnerable) {
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                    EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                var stack = target.getEquippedStack(slot);
                if (stack.isEmpty()) {
                    vulnerable = true;
                    break;
                }
                int max = stack.getMaxDamage();
                if (max > 0 && (double) (max - stack.getDamage()) / max * 100.0 <= 12.0) {
                    vulnerable = true;
                    break;
                }
            }
        }
        return vulnerable ? 1.5 : 2.0;
    }

    private double calculatePlacementBonus(BlockPos candidate, LivingEntity target) {
        double bonus = 0.0;
        BlockPos predicted = predictBlockPos(target, 2.0);
        if (candidate.equals(predicted.down()) && !target.isOnGround()) bonus += 3.0;
        for (Direction dir : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            if (!mc.world.getBlockState(predicted.offset(dir)).isAir()) bonus += 0.5;
        }
        if (!mc.world.getBlockState(predicted.up(2)).isAir()) bonus += 1.5;
        Vec3d toCandidate = Vec3d.ofCenter(candidate).subtract(target.getEntityPos());
        double len = Math.hypot(toCandidate.x, toCandidate.z);
        if (len > 1e-4) {
            Vec3d vel = target.getVelocity();
            double alignment = (vel.x * toCandidate.x + vel.z * toCandidate.z) / len;
            if (alignment > 0.1) bonus += alignment * 2.0;
        }
        return bonus;
    }

    private boolean isObsidianOrBedrock(BlockPos pos) {
        Block block = mc.world.getBlockState(pos).getBlock();
        return block == Blocks.OBSIDIAN || block == Blocks.BEDROCK;
    }

    private boolean isMineableCityBlock(BlockPos pos) {
        var state = mc.world.getBlockState(pos);
        Block block = state.getBlock();
        if (state.isAir()) return false;
        if (block != Blocks.OBSIDIAN && block != Blocks.CRYING_OBSIDIAN) return false;
        return state.getHardness(mc.world, pos) >= 0.0F;
    }

    private boolean isCrystalResistantBlock(BlockPos pos) {
        Block block = mc.world.getBlockState(pos).getBlock();
        return block == Blocks.OBSIDIAN || block == Blocks.BEDROCK || block == Blocks.CRYING_OBSIDIAN;
    }

    private boolean isBreakableBlock(BlockPos pos) {
        var state = mc.world.getBlockState(pos);
        return !state.isAir() && state.getHardness(mc.world, pos) >= 0.0F;
    }

    // ------------------------------------------------------------------ self protection

    private boolean nearExplosionReject(BlockPos base) {
        Vec3d center = new Vec3d(base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5);
        return Math.abs(mc.player.getY() - (base.getY() + 1.0)) <= 3.0
                && isPlayerNearExplosion(center) && !isExplosionOccluded(center);
    }

    private boolean isPlayerNearExplosion(Vec3d center) {
        Vec3d playerPos = mc.player.getEntityPos();
        double horiz = Math.hypot(center.x - playerPos.x, center.z - playerPos.z);
        double vert = Math.abs(center.y - playerPos.y);
        return horiz <= 4.0 && vert <= 3.0 && vert <= 0.8;
    }

    private boolean isExplosionOccluded(Vec3d center) {
        Vec3d target = mc.player.getBoundingBox().getCenter();
        var hit = mc.world.raycast(new RaycastContext(center, target,
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
        return hit != null && hit.getType() != HitResult.Type.MISS;
    }

    private boolean isLethalToPlayer(double selfDamage) {
        if (mc.player == null) return true;
        return selfDamage >= mc.player.getHealth() + mc.player.getAbsorptionAmount() - 1.0;
    }

    private double getMaximumFriendDamage(BlockPos base) {
        double max = 0.0;
        for (Entity e : mc.world.getEntities()) {
            if (e instanceof LivingEntity living && living.isAlive() && isFriend(living)) {
                max = Math.max(max, calculateExplosionDamage(base, living, 0.0));
            }
        }
        return max;
    }

    private boolean hasFavorableDamage(double targetDamage, double selfDamage) {
        return targetDamage > 0.0 && (selfDamage <= 0.0
                || targetDamage >= selfDamage + 4.0 || targetDamage / selfDamage >= 1.8);
    }

    private boolean isUnsafeCrystalPos(BlockPos base) {
        if (!options.get("Never Damage Self")) return false;
        if (nearExplosionReject(base)) return true;
        double selfDamage = calculateExplosionDamage(base, mc.player, 0.0);
        if (selfDamage > 6.0) return true;
        return isLethalToPlayer(selfDamage) || getMaximumFriendDamage(base) > 1.0;
    }

    private boolean isUnsafeCrystal(EndCrystalEntity crystal) {
        return isUnsafeCrystalPos(crystal.getBlockPos().down());
    }

    private boolean isAttackSafeAndUseful(EndCrystalEntity crystal) {
        BlockPos base = crystal.getBlockPos().down();
        if (nearExplosionReject(base)) return false;
        double selfDamage = calculateExplosionDamage(base, mc.player, 0.0);
        if (options.get("Never Damage Self") && selfDamage > 6.0) return false;
        double best = 0.0;
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player || !player.isAlive() || isFriend(player)) continue;
            best = Math.max(best, calculateExplosionDamage(base, player, 2.0));
        }
        boolean option = options.get("Never Damage Self");
        return best >= 0.1 && (!option || hasFavorableDamage(best, selfDamage));
    }

    private boolean canDamageAnyTarget(BlockPos base) {
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player || !player.isAlive() || isFriend(player)) continue;
            if (calculateExplosionDamage(base, player, 2.0) > 0.1) return true;
        }
        return false;
    }

    private boolean isFriend(Entity entity) {
        return FriendStorage.isFriend(entity.getName().getString());
    }

    private boolean hasTargetInRange() {
        double rangeSq = targetRange.get().doubleValue();
        rangeSq *= rangeSq;
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player || !player.isAlive() || isFriend(player)) continue;
            if (mc.player.squaredDistanceTo(player) <= rangeSq) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ placement & attack

    private BlockPos pendingCrystalBase;
    private BlockHitResult pendingCrystalHit;

    private void placeCrystal(BlockPos base) {
        BlockHitResult hit = strictFaceHit(base);
        if (hit == null) {
            hit = options.get("Adjust Aim") ? null : raycastBlock(base);
            if (hit == null) return;
        }
        // Two-phase like Skycore: rotate this tick so the movement packet carrying
        // the aim goes out first; the interact packet follows next tick with the
        // server rotation already matching the placement point (no aim flags).
        pendingCrystalBase = base.toImmutable();
        pendingCrystalHit = hit;
        rotateTo(hit.getPos());
    }

    private boolean executePendingCrystalPlacement(int crystalSlot, boolean useOffhand) {
        BlockPos base = pendingCrystalBase;
        BlockHitResult hit = pendingCrystalHit;
        clearPendingCrystal();
        if (base == null || hit == null) return false;
        if (!hasTargetInRange()) return false;
        var baseState = mc.world.getBlockState(base);
        if (!baseState.isOf(Blocks.OBSIDIAN) && !baseState.isOf(Blocks.BEDROCK)) return false;
        if (!mc.world.getBlockState(base.up()).isAir()) return false;
        rotateTo(hit.getPos());
        selectCrystalSlot(crystalSlot, useOffhand);
        Hand hand = useOffhand ? Hand.OFF_HAND : Hand.MAIN_HAND;
        mc.interactionManager.interactBlock(mc.player, hand, hit);
        mc.player.swingHand(hand);
        awaitingCrystalSpawn = true;
        expectedCrystalPosition = hit.getBlockPos().up();
        placementTimerAt = System.currentTimeMillis();
        return true;
    }

    private void clearPendingCrystal() {
        pendingCrystalBase = null;
        pendingCrystalHit = null;
    }

    private void scheduleCrystalAttack(EndCrystalEntity crystal) {
        rotateTo(crystal.getBoundingBox().getCenter());
        trackedCrystalId = crystal.getId();
        trackedCrystalSinceTick = mc.player.age;
        rotateTo(crystal.getBoundingBox().getCenter());
    }

    private boolean maintainTrackedCrystal() {
        if (trackedCrystalId == -1) return false;
        Entity e = mc.world.getEntityById(trackedCrystalId);
        if (e instanceof EndCrystalEntity crystal && crystal.isAlive() && !isUnsafeCrystal(crystal)) {
            rotateTo(crystal.getBoundingBox().getCenter());
            return true;
        }
        clearTracked();
        return false;
    }

    private void attackTrackedCrystal() {
        Entity e = mc.world.getEntityById(trackedCrystalId);
        if (e instanceof EndCrystalEntity crystal && crystal.isAlive() && !isUnsafeCrystal(crystal)) {
            if (canAttackEntity(crystal)) {
                mc.interactionManager.attackEntity(mc.player, crystal);
                mc.player.swingHand(Hand.MAIN_HAND);
                attackTimerAt = System.currentTimeMillis();
            }
        }
        clearTracked();
    }

    private boolean canAttackEntity(EndCrystalEntity crystal) {
        if (System.currentTimeMillis() - attackTimerAt <= attackDelay.get().longValue()) return false;
        if (!options.get("Adjust Aim")) return true;
        double range = getCrystalRange() + 1.0;
        Vec3d eye = mc.player.getEyePos();
        Vec3d dir = Vec3d.fromPolar(rotatePitch, rotateYaw);
        Vec3d end = eye.add(dir.multiply(range));
        var hit = net.minecraft.entity.projectile.ProjectileUtil.getEntityCollision(
                mc.world, mc.player, eye, end, new Box(eye, end).expand(1.0),
                e -> e == crystal && e.isAlive(), 0.3F);
        if (hit != null && hit.getEntity() == crystal) return true;
        return isAttackSafeAndUseful(crystal);
    }

    private void processInstantBreak() {
        if (instantBreakCrystalId == -1) return;
        int id = instantBreakCrystalId;
        instantBreakCrystalId = -1;
        Entity e = mc.world.getEntityById(id);
        if (!(e instanceof EndCrystalEntity crystal) || !crystal.isAlive()) return;
        double range = getCrystalRange();
        if (mc.player.squaredDistanceTo(crystal) > range * range) return;
        if (isUnsafeCrystal(crystal)) return;
        if (!hasTargetInRange()) return;
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player || !player.isAlive() || isFriend(player)) continue;
            if (calculateExplosionDamage(crystal.getBlockPos().down(), player, 2.0) > 0.1) {
                scheduleCrystalAttack(crystal);
                break;
            }
        }
    }

    private EndCrystalEntity findClosestCrystal(double range) {
        EndCrystalEntity closest = null;
        double minDist = Double.MAX_VALUE;
        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof EndCrystalEntity crystal) || !crystal.isAlive()) continue;
            double dist = mc.player.squaredDistanceTo(crystal);
            if (dist <= range * range && dist < minDist) {
                closest = crystal;
                minDist = dist;
            }
        }
        return closest;
    }

    // ------------------------------------------------------------------ obsidian pending

    private boolean prepareObsidianPlacement(BlockPos pos) {
        int slot = findHotbarSlot(Items.OBSIDIAN);
        if (slot == -1) return false;
        BlockHitResult hit = findPlacementHit(pos);
        if (hit == null) return false;
        pendingObsidianPos = pos.toImmutable();
        pendingObsidianHit = hit;
        pendingObsidianHitVec = hit.getPos();
        pendingObsidianSlot = slot;
        rotateTo(hit.getPos());
        return true;
    }

    private boolean executePendingObsidianPlacement() {
        if (pendingObsidianPos == null || pendingObsidianHit == null || pendingObsidianHitVec == null
                || pendingObsidianSlot < 0) {
            clearPendingObsidian();
            return true;
        }
        rotateTo(pendingObsidianHitVec);
        if (!rotationOwned) return true;
        selectPlacementSlot(pendingObsidianSlot, false);
        var result = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, pendingObsidianHit);
        if (result.isAccepted()) {
            mc.player.swingHand(Hand.MAIN_HAND);
            placementTimerAt = System.currentTimeMillis();
            rotationTarget = Vec3d.ofCenter(pendingObsidianPos);
        }
        restoreServerPlacementSlot(false);
        restorePlacementSlot();
        clearPendingObsidian();
        return true;
    }

    private void clearPendingObsidian() {
        pendingObsidianPos = null;
        pendingObsidianHit = null;
        pendingObsidianHitVec = null;
        pendingObsidianSlot = -1;
    }

    // ------------------------------------------------------------------ mining

    private BlockPos findBreakableObstacle(BlockPos base) {
        BlockPos up = base.up();
        return isBreakableBlock(up) ? up : null;
    }

    private BlockPos findObstacleAboveBases(List<BlockPos> bases) {
        for (BlockPos base : bases) {
            BlockPos up = base.up();
            if (isBreakableBlock(up)) return up;
        }
        return null;
    }

    private void mineObstacle(BlockPos pos) {
        int toolSlot = bestToolSlot(pos);
        if (toolSlot == -1) {
            long now = System.currentTimeMillis();
            if (now - lastNoToolWarnAt > 1200L) {
                lastNoToolWarnAt = now;
                ClientChat.error("CrystalAura", "No suitable tool (pickaxe/shovel/axe)");
            }
            resetMiningState();
            return;
        }
        if (miningTarget == null || !miningTarget.equals(pos) || miningToolSlot != toolSlot) {
            if (miningTarget != null && miningStarted && mc.getNetworkHandler() != null) {
                mc.getNetworkHandler().sendPacket(new PlayerActionC2SPacket(
                        PlayerActionC2SPacket.Action.ABORT_DESTROY_BLOCK, miningTarget, Direction.UP));
            }
            resetMiningState();
            miningTarget = pos.toImmutable();
            miningToolSlot = toolSlot;
        }
        selectMiningSlot(toolSlot);
        rotateTo(Vec3d.ofCenter(pos));
        boolean packetMining = !breakMode.is("Normal");
        long now = System.currentTimeMillis();
        if (!miningStarted) {
            if (packetMining) {
                sendDestroyPackets(pos);
            } else {
                mc.interactionManager.attackBlock(pos, Direction.UP);
                mc.interactionManager.updateBlockBreakingProgress(pos, Direction.UP);
            }
            mc.player.swingHand(Hand.MAIN_HAND);
            miningStarted = true;
            miningStartedAt = now;
            miningBreakTimeMs = estimateBreakTimeMs(pos, toolSlot);
            if (miningBreakTimeMs == 0L) {
                finishMiningTick(pos, packetMining);
                resetMiningState();
            }
            return;
        }
        if (packetMining) {
            if (miningBreakTimeMs == 0L) {
                sendDestroyPacket(PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, pos);
                resetMiningState();
                return;
            }
            sendDestroyPackets(pos);
        } else {
            mc.interactionManager.updateBlockBreakingProgress(pos, Direction.UP);
            if (mc.world.getBlockState(pos).isAir()) {
                resetMiningState();
                return;
            }
        }
        mc.player.swingHand(Hand.MAIN_HAND);
        if (now - miningStartedAt >= miningBreakTimeMs) {
            finishMiningTick(pos, packetMining);
            if (packetMining || mc.world.getBlockState(pos).isAir()) {
                resetMiningState();
            }
        }
    }

    private void finishMiningTick(BlockPos pos, boolean packetMining) {
        if (packetMining) {
            sendDestroyPacket(PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, pos);
            sendDestroyPacket(PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, pos);
        } else {
            mc.interactionManager.updateBlockBreakingProgress(pos, Direction.UP);
        }
        mc.player.swingHand(Hand.MAIN_HAND);
    }

    private void sendDestroyPackets(BlockPos pos) {
        sendDestroyPacket(PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, pos);
        sendDestroyPacket(PlayerActionC2SPacket.Action.ABORT_DESTROY_BLOCK, pos);
        sendDestroyPacket(PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, pos);
    }

    private void sendDestroyPacket(PlayerActionC2SPacket.Action action, BlockPos pos) {
        if (mc.getNetworkHandler() != null) {
            mc.getNetworkHandler().sendPacket(new PlayerActionC2SPacket(action, pos, Direction.UP));
        }
    }

    private void selectMiningSlot(int slot) {
        if (miningOriginalSlot == -1) {
            miningOriginalSlot = mc.player.getInventory().getSelectedSlot();
        }
        mc.player.getInventory().setSelectedSlot(slot);
        if (mc.getNetworkHandler() != null) {
            mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(slot));
        }
    }

    private void resetMiningState() {
        if (miningOriginalSlot != -1 && mc.player != null && mc.getNetworkHandler() != null) {
            mc.player.getInventory().setSelectedSlot(miningOriginalSlot);
            mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(miningOriginalSlot));
            miningOriginalSlot = -1;
        }
        miningTarget = null;
        miningToolSlot = -1;
        miningStarted = false;
        miningBreakTimeMs = 0L;
    }

    private Box miningProgressBox() {
        if (miningTarget == null) return new Box(BlockPos.ORIGIN);
        double progress = 0.0;
        if (miningStarted && miningBreakTimeMs > 0L) {
            progress = MathHelper.clamp(
                    (double) (System.currentTimeMillis() - miningStartedAt) / (double) Math.max(1L, miningBreakTimeMs),
                    0.0, 1.0);
        }
        double inset = 0.48 * progress;
        return new Box(miningTarget).contract(inset);
    }

    private long estimateBreakTimeMs(BlockPos pos, int toolSlot) {
        if (mc.world == null || mc.player == null) return 250L;
        var state = mc.world.getBlockState(pos);
        if (state.isAir()) return 0L;
        int prev = mc.player.getInventory().getSelectedSlot();
        mc.player.getInventory().setSelectedSlot(toolSlot);
        float delta = state.calcBlockBreakingDelta(mc.player, mc.world, pos);
        mc.player.getInventory().setSelectedSlot(prev);
        if (delta >= 0.3F) return 0L;
        if (delta <= 0.0F) return 10000L;
        return Math.max(20L, (long) Math.ceil(1.0 / delta) * 50L);
    }

    private int bestToolSlot(BlockPos pos) {
        var state = mc.world.getBlockState(pos);
        int best = -1;
        float bestSpeed = 0.0F;
        for (int i = 0; i < 36; i++) {
            var stack = mc.player.getInventory().getStack(i);
            if (stack.isEmpty() || !stack.isSuitableFor(state)) continue;
            float speed = stack.getMiningSpeedMultiplier(state);
            if (speed > bestSpeed) {
                bestSpeed = speed;
                best = i;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ slots & rotation

    private boolean isPacketSwap() {
        return swapMode.is("Packet");
    }

    private void selectCrystalSlot(int slot, boolean useOffhand) {
        if (useOffhand || slot < 0 || slot > 8) return;
        if (!attackSlotSwapped) {
            attackOriginalSlot = mc.player.getInventory().getSelectedSlot();
            attackSlotSwapped = true;
        }
        if (isPacketSwap()) {
            InventoryUtils.selectSlotSilent(slot);
        } else {
            InventoryUtils.selectSlot(slot);
        }
    }

    private void restoreAttackSlot() {
        if (!attackSlotSwapped) return;
        if (attackOriginalSlot >= 0 && attackOriginalSlot <= 8) {
            if (isPacketSwap()) {
                InventoryUtils.selectSlotSilent(attackOriginalSlot);
            } else {
                InventoryUtils.selectSlot(attackOriginalSlot);
            }
        }
        attackSlotSwapped = false;
    }

    private void selectPlacementSlot(int slot, boolean useOffhand) {
        if (useOffhand || slot < 0 || slot > 8) return;
        if (placementOriginalSlot == -1) {
            placementOriginalSlot = mc.player.getInventory().getSelectedSlot();
        }
        if (isPacketSwap()) {
            InventoryUtils.selectSlotSilent(slot);
        } else {
            InventoryUtils.selectSlot(slot);
        }
    }

    private void restorePlacementSlot() {
        if (placementOriginalSlot != -1 && !isPacketSwap()) {
            InventoryUtils.selectSlot(placementOriginalSlot);
        }
        placementOriginalSlot = -1;
    }

    private void restoreServerPlacementSlot(boolean useOffhand) {
        if (isPacketSwap() && !useOffhand && placementOriginalSlot >= 0 && placementOriginalSlot <= 8) {
            InventoryUtils.selectSlotSilent(placementOriginalSlot);
        }
    }

    /**
     * Silent aim like ExoWare's EventMotion rotation: the aim yaw/pitch is put on
     * the player only for the outgoing movement packet (this runs at packet HEAD),
     * and the real camera angles are restored right after the packet (PostMotion).
     * The camera never turns.
     */
    private void rotateTo(Vec3d vec) {
        // Silent aim only: record the server yaw/pitch. It is written onto the
        // player right before the movement packet in onPreMotion and restored
        // in onPostMotion — the physical camera never turns, and interact /
        // attack packets in the same tick already carry matching rotation.
        float[] rot = rotations(vec);
        rotateYaw = rot[0];
        rotatePitch = rot[1];
        rotationOwned = true;
    }

    /** Apply the silent aim to the outgoing movement packet (called at pre-motion HEAD). */
    private void applySilentAim() {
        if (!rotationOwned || mc.player == null) return;
        if (!aimApplied) {
            savedCamYaw = mc.player.getYaw();
            savedCamPitch = mc.player.getPitch();
            aimApplied = true;
        }
        mc.player.setYaw(rotateYaw);
        mc.player.setPitch(rotatePitch);
    }

    @EventInit
    public void onPostMotion(EventPostMotion event) {
        if (aimApplied && mc.player != null) {
            mc.player.setYaw(savedCamYaw);
            mc.player.setPitch(savedCamPitch);
        }
        aimApplied = false;
    }

    private void releaseRotation() {
        if (!rotationOwned) return;
        rotationOwned = false;
        correctionActive = false;
        if (aimApplied && mc.player != null) {
            mc.player.setYaw(savedCamYaw);
            mc.player.setPitch(savedCamPitch);
        }
        aimApplied = false;
    }

    private void clearTracked() {
        trackedCrystalId = -1;
    }

    private boolean hasElapsedPlacement() {
        return System.currentTimeMillis() - placementTimerAt > blockActionDelay.get().longValue();
    }

    private boolean isPlayerInStillFluid() {
        BlockPos pos = mc.player.getBlockPos();
        var state = mc.world.getBlockState(pos);
        return !state.isAir() && state.getFluidState().isStill();
    }

    private int findCrystalSlot() {
        return findHotbarSlot(Items.END_CRYSTAL);
    }

    private int findHotbarSlot(net.minecraft.item.Item item) {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getStack(i).isOf(item)) return i;
        }
        return -1;
    }

    public float[] rotations(Vec3d vec) {
        double dx = vec.x - mc.player.getX();
        double dy = vec.y - (mc.player.getY() + mc.player.getEyeHeight(mc.player.getPose()));
        double dz = vec.z - mc.player.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, dist));
        return new float[]{yaw, pitch};
    }
}
