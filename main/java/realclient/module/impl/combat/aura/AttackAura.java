package realclient.module.impl.combat.aura;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.WorldTimeUpdateS2CPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.module.api.Category;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.impl.combat.aura.attack.StrikeManager;
import realclient.module.impl.combat.aura.attack.StrikerConstructor;
import realclient.module.impl.combat.aura.crit.CritEngine;
import realclient.module.impl.combat.aura.event.annotation.SubscribeEvent;
import realclient.module.impl.combat.aura.event.impl.InputEvent;
import realclient.module.impl.combat.aura.event.impl.PacketEvent;
import realclient.module.impl.combat.aura.event.impl.RotationUpdateEvent;
import realclient.module.impl.combat.aura.event.impl.TickEvent;
import realclient.module.impl.combat.aura.event.types.EventPhase;
import realclient.module.impl.combat.aura.event.types.EventPriority;
import realclient.module.impl.combat.aura.impl.RotateConstructor;
import realclient.module.impl.combat.aura.rotations.MatrixAngle;
import realclient.module.impl.combat.aura.rotations.NeuroAngle;
import realclient.module.impl.combat.aura.rotations.SnapAngle;
import realclient.module.impl.combat.aura.rotations.SmoothAngle;
import realclient.module.impl.combat.aura.setting.BooleanSetting;
import realclient.module.impl.combat.aura.setting.ModeSetting;
import realclient.module.impl.combat.aura.setting.MultiModeSetting;
import realclient.module.impl.combat.aura.setting.NumberSetting;
import realclient.module.impl.combat.aura.target.MultiPoint;
import realclient.module.impl.combat.aura.target.RaycastAngle;
import realclient.module.impl.combat.aura.util.TaskPriority;
import realclient.module.impl.combat.ElytraTarget;

/**
 * Dimasik AttackAura ported to RealClient (Yarn). Only three rotation modes are kept:
 * "Smooth", "Snap", "Neuro" (source names). All other source modes
 * (Фантайм, AresMine, SpookyTime, Fov, FuntimeNew, Shard) are dropped.
 */
public class AttackAura extends AuraModule {
    private static AttackAura instance;
    public static LivingEntity target;

    // ---- Dimasik settings (mapped 1:1 to RealClient aura wrappers) ----
    public final ModeSetting mode = register(new ModeSetting(
            "Mode", "Aura rotation mode.", "Matrix",
            "Matrix", "Matrix", "Smooth", "Snap", "Neuro"));
    public final ModeSetting neiroStyle = register(new ModeSetting(
            "Neuro: Style", "Neuro rotation style.", "Balanced",
            "Legit", "Balanced", "Hard"));
    public final BooleanSetting neiroRandomUdara = register(new BooleanSetting(
            "Neuro: Hit Random", "Random hit delay in neuro mode.", true));
    public final BooleanSetting cherezWallsBeypes = register(new BooleanSetting(
            "Wall Bypass", "Hit through walls: range 5 inside blocks.", false));
    public final NumberSetting distance = register(new NumberSetting(
            "Distance", "Maximum hit distance.", 3.0, 1.0, 5.0, 0.1));
    public final NumberSetting distancePeredAttakoi = register(new NumberSetting(
            "Pre-attack Distance", "Extra search range before attacking.", 1.5, 0.0, 5.0, 0.1));
    public final NumberSetting tikiSnapov = register(new NumberSetting(
            "Snap Ticks", "How long to hold snap rotation.", 1.0, 1.0, 20.0, 1.0));
    public final BooleanSetting rasshirennyeCrits = register(new BooleanSetting(
            "Extended Crits", "Extended crits while mining fatigue.", true));
    private final MultiModeSetting settings = register(new MultiModeSetting(
            "Settings", "Pre-hit checks.",
            new String[]{"Only Crits", "Only With Jump", "Aim Check", "No Hit Through Walls", "No Hit While Eating", "Unpress Shield", "TPS Sync"},
            "Only Crits", "Aim Check", "No Hit Through Walls", "No Hit While Eating", "Unpress Shield", "TPS Sync"));
    public final BooleanSetting smartCrit = register(new BooleanSetting(
            "Smart Crit", "Smart ground hits while waiting for a crit (jump intent).", false));
    public final ModeSetting correction = register(new ModeSetting(
            "Correction", "Movement correction (Nursultan).", "Lite",
            "Lite", "Strong", "Target Follow"));
    public final ModeSetting typeSortirovki = register(new ModeSetting(
            "Sort Type", "Target selection order.", "Distance",
            "Distance", "Health", "Armor"));
    public final MultiModeSetting targety = register(new MultiModeSetting(
            "Targets", "Target types.",
            new String[]{"Players", "Naked", "Friends", "Mobs"},
            "Players", "Naked", "Mobs"));
    public final BooleanSetting rotationOtKlienta = register(new BooleanSetting(
            "Client Rotation", "Server rotation only in dev environment.", false));

    // ---- compat fields referenced by StrikeManager/CritEngine/AutoMaceController ----
    @Deprecated public final BooleanSetting noHitInGuis = new BooleanSetting("No Hit In GUIs", "Skipped.", false);
    @Deprecated public final BooleanSetting onlyWeapon = new BooleanSetting("Only With Weapon", "Skipped.", false);
    @Deprecated public final ModeSetting sprintReset = new ModeSetting("Sprint Reset", "Skipped.", "Legit", "Legit", "Packet", "None");
    @Deprecated public final BooleanSetting autoMace = new BooleanSetting("AutoMace", "Skipped.", false);
    @Deprecated public final NumberSetting autoMaceHeight = new NumberSetting("AutoMace Height", "Skipped.", 1.0, 0.5, 6.0, 0.1);
    @Deprecated public final BooleanSetting critBlockBehindWalls = new BooleanSetting("No Hit Behind Wall", "Skipped.", true);
    @Deprecated public final BooleanSetting critBlockUsingItem = new BooleanSetting("No Hit While Using Item", "Skipped.", true);
    @Deprecated public final BooleanSetting critBlockContainers = new BooleanSetting("No Hit In Containers", "Skipped.", true);
    @Deprecated public final BooleanSetting critBreakShield = new BooleanSetting("Shield Break", "Skipped.", true);
    @Deprecated public final BooleanSetting critMaceHelper = new BooleanSetting("Mace Helper", "Skipped.", false);
    @Deprecated public final BooleanSetting critAutoMace = new BooleanSetting("AutoMace", "Skipped.", false);
    @Deprecated public final BooleanSetting critMaceDamageBoost = new BooleanSetting("Mace Damage Boost", "Skipped.", true);
    @Deprecated public final BooleanSetting critAdaptiveHits = new BooleanSetting("Adaptive Hits", "Skipped.", true);
    @Deprecated public final BooleanSetting critSmartSprint = new BooleanSetting("Smart Sprint", "Skipped.", false);
    @Deprecated public final BooleanSetting critOnlyCriticals = new BooleanSetting("Only Criticals", "Skipped.", true);
    @Deprecated public final NumberSetting critAttackRange = new NumberSetting("Attack Distance", "Skipped.", 3.0, 0.1, 6.0, 0.1);
    @Deprecated public final NumberSetting critExtraRange = new NumberSetting("Extra Distance", "Skipped.", 0.5, 0.1, 3.0, 0.1);
    @Deprecated public final ModeSetting critTargetPriority = new ModeSetting("Priority", "Skipped.", "Aim", "Aim", "Distance", "Health");
    @Deprecated public final MultiModeSetting critTargetType = new MultiModeSetting("Targets", "Skipped.", new String[]{"Players", "Friends", "Mobs", "Animals", "Naked Players"}, "Players", "Naked Players");

    private final StrikerConstructor attackPerpetrator = new StrikerConstructor();
    private final MultiPoint pointFinder = new MultiPoint();
    private final CritEngine critEngine = new CritEngine(this);
    private final RotateConstructor smoothAngle = new SmoothAngle();
    private final RotateConstructor snapAngle = new SnapAngle();
    private final RotateConstructor matrixAngle = new MatrixAngle();
    private final NeuroAngle neuroAngle = new NeuroAngle(this::resolveLivingEntity, this::resolveColorSpec);

    private LivingEntity lastTarget;
    private boolean running;
    private int count;
    private int limit;
    private boolean ready;
    private int ticks;
    private long timestamp;
    private float tps = 20.0F;
    private float adjustTicks;
    private long activationTimeMs;
    private Object sessionPlayer;
    private Object sessionWorld;
    private boolean critPathWasActive;

    public AttackAura() {
        super("Aura", "Automatically attacks the nearest targets.", Category.COMBAT);
        this.displayName = "Aura";
        neiroStyle.visibleWhen(() -> mode.is("Neuro"));
        neiroRandomUdara.visibleWhen(() -> mode.is("Neuro"));
        tikiSnapov.visibleWhen(() -> mode.is("Snap"));
        smartCrit.visibleWhen(() -> settings.isSelected("Only Crits"));
        rotationOtKlienta.visibleWhen(() -> FabricLoader.getInstance().isDevelopmentEnvironment());
        instance = this;
    }

    public static AttackAura getInstance() {
        return instance;
    }

    public static float activeTps() {
        return instance == null ? 20.0F : instance.tps;
    }

    @Override
    public void load(JsonObject object) {
        super.load(object);
        String cur = mode.getValue();
        if (cur != null && ("Legit".equals(cur) || "AimAssist".equals(cur) || "FunTime".equals(cur)
                || "SpookyTime".equals(cur) || "SPAngle".equals(cur) || "RW bypass".equals(cur)
                || "FunTime".equals(cur) || "AresMine".equals(cur) || "Fov".equals(cur))) {
            setMode(mode, "Smooth");
        }
    }

    private static void setMode(ModeSetting setting, String value) {
        for (int i = 0; i < setting.modes.size(); i++) {
            if (setting.modes.get(i).equalsIgnoreCase(value)) {
                setting.index = i;
                setting.currentMode = setting.modes.get(i);
                return;
            }
        }
    }

    @Override
    public void onEnable() {
        activationTimeMs = System.currentTimeMillis();
        timestamp = System.nanoTime();
        tps = 20.0F;
        adjustTicks = 0.0F;
        count = 0;
        ready = false;
        ticks = 0;
        limit = 0;
        critEngine.enable();
        critPathWasActive = isCritPath();
        NeuroAngle.resetState();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        activationTimeMs = 0L;
        timestamp = 0L;
        tps = 20.0F;
        adjustTicks = 0.0F;
        running = false;
        count = 0;
        ready = false;
        ticks = 0;
        limit = 0;
        target = null;
        lastTarget = null;
        attackPerpetrator.getAttackHandler().resetPendingState();
        critEngine.disable();
        critPathWasActive = false;
        NeuroAngle.resetState();
        NursultanCorrection.reset();
        AngleConnection.INSTANCE.startReturning();
        super.onDisable();
    }

    @Override
    public void onTick(MinecraftClient client) {
        if (client == null || client.player == null || client.world == null) {
            if (isCritPath()) {
                critEngine.disable();
            }
            target = null;
            AngleConnection.INSTANCE.restoreVanillaLook();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    private void onPreTick(TickEvent.Pre event) {
        MinecraftClient client = event.getClient();
        if (client == null || client.player == null || client.world == null) {
            return;
        }
        if (sessionPlayer != client.player || sessionWorld != client.world) {
            sessionPlayer = client.player;
            sessionWorld = client.world;
            target = null;
            lastTarget = null;
            attackPerpetrator.getAttackHandler().resetPendingState();
            attackPerpetrator.getAttackHandler().resetTriggerTiming();
            AngleConnection.INSTANCE.reset();
            timestamp = System.nanoTime();
            tps = 20.0F;
            count = 0;
            ready = false;
            ticks = 0;
            limit = 0;
            NursultanCorrection.reset();
        }
        boolean critPath = isCritPath();
        if (critPath && !critPathWasActive) {
            attackPerpetrator.getAttackHandler().resetPendingState();
            target = null;
            lastTarget = null;
            AngleConnection.INSTANCE.restoreVanillaLook();
            critEngine.enable();
        } else if (!critPath && critPathWasActive) {
            critEngine.disable();
            target = null;
            lastTarget = null;
            AngleConnection.INSTANCE.restoreVanillaLook();
        }
        critPathWasActive = critPath;
        if (!critPath) {
            attackPerpetrator.tick();
        }
        if (count > 0 && client.player.isOnGround()) {
            count--;
        }
        if (rasshirennyeCrits.getValue() && !critPath) {
            readExtendedCrits(client);
        }
    }

    private void readExtendedCrits(MinecraftClient client) {
        if (target == null || client.player == null || client.world == null) return;
        if (!isEntityValidForAttack(target)) return;
        if (settings.isSelected("Unpress Shield")
                && client.player.getOffHandStack().isOf(Items.SHIELD)
                && client.player.getActiveHand() == Hand.OFF_HAND) {
            client.options.useKey.setPressed(false);
        }
        TimingEntry timing = computeTiming(target, client);
        if (timing.jumpDelay() > 0) {
            count = timing.jumpDelay();
        }
        if (timing.ready()) {
            armMiningFatigue(client);
        }
    }

    @SubscribeEvent
    private void onPacket(PacketEvent event) {
        if (!isCritPath()) {
            attackPerpetrator.onPacket(event);
        }
        if (!settings.isSelected("TPS Sync") || !event.isReceive()
                || !(event.getPacket() instanceof WorldTimeUpdateS2CPacket)) {
            return;
        }
        long currentTime = System.nanoTime();
        if (timestamp == 0L) {
            timestamp = currentTime;
            return;
        }
        long delay = currentTime - timestamp;
        if (delay <= 0L) {
            timestamp = currentTime;
            return;
        }
        float boundedTPS = MathHelper.clamp(20.0F * (1e9f / delay), 0.0F, 20.0F);
        tps = (float) Math.round(boundedTPS * 100.0) / 100.0F;
        adjustTicks = boundedTPS - 20.0F;
        timestamp = currentTime;
    }

    @SubscribeEvent
    private void onInput(InputEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!isEnabled() || client.player == null || client.world == null || event.getInput() == null) {
            return;
        }
        if (isCritPath()) {
            return;
        }
        if (BaritoneMovementHelper.isBaritoneActive(client.player)) {
            return;
        }
        if (target == null || !target.isAlive()) {
            return;
        }
        if (isReady()) {
            return;
        }
        String fix = correction.getValue();
        if ("Lite".equals(fix)) {
            if (!client.player.isGliding()) {
                float serverYaw = AngleConnection.INSTANCE.getRotation().getYaw();
                NursultanCorrection.applyLite(event, client.player.getYaw(), serverYaw);
            }
        } else if ("Target Follow".equals(fix)) {
            float targetYaw = NursultanCorrection.yawToTarget(target);
            NursultanCorrection.applyTargetFollow(event, client.player.getYaw(), targetYaw);
        }
        // Strong: input keys untouched (AngleConnection velocity fix applies it, as in Nursultan).
    }

    @SubscribeEvent
    private void onRotationUpdate(RotationUpdateEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!isEnabled() || client.player == null || client.world == null) {
            return;
        }
        if (!isCritPath() && RealClientIntegration.isCombatActionBlocked()) {
            target = null;
            lastTarget = null;
            AngleConnection.INSTANCE.startReturning();
            return;
        }
        if (!isCritPath() && BaritoneMovementHelper.isBaritoneActive(client.player)) {
            target = null;
            lastTarget = null;
            return;
        }
        if (event.getPhase() == EventPhase.PRE) {
            if (isCritPath()) {
                target = critEngine.updateTarget();
                if (target != null) {
                    critEngine.beforeRotation();
                    StrikerConstructor.NEWAttackPerpetratorConfigurable critConfig = getConfig();
                    critEngine.prepareRotation();
                    if (!AngleConnection.INSTANCE.isCritWindUseRotationLocked()) {
                        rotateToTarget(critConfig);
                    }
                    lastTarget = target;
                } else if (lastTarget != null) {
                    lastTarget = null;
                    AngleConnection.INSTANCE.startReturning();
                }
                return;
            }
            if (mode.is("Neuro")) {
                NeuroAngle.tickModel();
            }
            LivingEntity previous = target;
            target = updateTarget();
            if (target != previous) {
                ready = false;
                ticks = 0;
            }
            boolean snapActive = false;
            if (mode.is("Snap")) {
                if (target != null && isEntityValidForAttack(target)) {
                    limit = tikiSnapov.getInt();
                }
                if (limit > 0) {
                    snapActive = true;
                    limit--;
                }
            }
            if (target != null) {
                if (!mode.is("Snap") || snapActive) {
                    rotateToTarget(getConfig());
                }
                lastTarget = target;
            } else if (lastTarget != null) {
                lastTarget = null;
                AngleConnection.INSTANCE.startReturning();
            }
            return;
        }
        if (event.getPhase() == EventPhase.POST) {
            if (isCritPath()) {
                critEngine.afterRotation();
            } else if (target != null) {
                performAuraAttack(getConfig());
            }
        }
    }

    private float createValue() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (cherezWallsBeypes.getValue() && client.player != null && client.world != null) {
            Box box = client.player.getBoundingBox().contract(1.0E-7);
            boolean empty = true;
            for (var shape : client.world.getBlockCollisions(client.player, box)) {
                if (!shape.isEmpty()) {
                    empty = false;
                    break;
                }
            }
            if (empty) {
                return 5.0F;
            }
            return distance.getFloat();
        }
        return distance.getFloat();
    }

    /** Compat for tests/old callers: SpookyAnka ray range was attackRange + 0.25 outside both-gliding. */
    public static float resolveSpookyAnkaRayRange(float attackRange, boolean spookyAnka, boolean bothGliding) {
        return spookyAnka && !bothGliding ? attackRange + 0.25F : attackRange;
    }

    public float attackDistance() {
        float airStuckDistance = realclient.module.impl.movement.AirStuck.auraDistance();
        if (airStuckDistance > 0.0F) {
            return airStuckDistance;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        ElytraTarget elytraTarget = ElytraTarget.getInstance();
        if (client.player != null && client.player.isGliding()
                && elytraTarget != null && elytraTarget.enable) {
            return elytraTarget.attackRange.get().floatValue();
        }
        return createValue();
    }

    public float finalDistance() {
        float airStuckDistance = realclient.module.impl.movement.AirStuck.auraDistance();
        if (airStuckDistance > 0.0F) {
            return airStuckDistance;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        ElytraTarget elytraTarget = ElytraTarget.getInstance();
        if (client.player != null && client.player.isGliding()
                && elytraTarget != null && elytraTarget.enable) {
            return 106.0F;
        }
        return createValue() + distancePeredAttakoi.getFloat();
    }

    public boolean wallsIgnored() {
        if (cherezWallsBeypes.getValue()) {
            return true;
        }
        return !settings.isSelected("No Hit Through Walls");
    }

    public StrikerConstructor.NEWAttackPerpetratorConfigurable getConfig() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (target == null || client.player == null) {
            Box fallbackBox = client.player != null ? client.player.getBoundingBox() : new Box(0, 0, 0, 0, 0, 0);
            return new StrikerConstructor.NEWAttackPerpetratorConfigurable(
                    client.player, MathAngle.cameraAngle(), attackDistance(), attackOptions(), mode, fallbackBox,
                    settings.isSelected("Only Crits"), settings.isSelected("TPS Sync"), false, false);
        }
        float aimDistance = attackDistance();
        var point = pointFinder.computeVector(target, aimDistance, AngleConnection.INSTANCE.getRotation(),
                getSmoothMode().randomValue(), wallsIgnored());
        Vec3d computedPoint = point.getLeft();
        Box box = point.getRight();
        if (computedPoint == null) {
            computedPoint = target.getEyePos();
        }
        if (box == null) {
            box = target.getBoundingBox();
        }
        if (client.player.isGliding() && target.isGliding()) {
            double targetSpeed = target.getVelocity().horizontalLength();
            ElytraTarget elytraTarget = ElytraTarget.getInstance();
            Vec3d overtake = elytraTarget != null && elytraTarget.enable
                    ? elytraTarget.predict(target, target.getEntityPos()) : null;
            if (targetSpeed > 0.35D) {
                Vec3d predictedPos = overtake != null ? overtake : target.getEntityPos();
                computedPoint = predictedPos.add(0.0D, target.getHeight() / 2.0D, 0.0D);
                box = new Box(
                        predictedPos.x - target.getWidth() / 2.0D, predictedPos.y, predictedPos.z - target.getWidth() / 2.0D,
                        predictedPos.x + target.getWidth() / 2.0D, predictedPos.y + target.getHeight(), predictedPos.z + target.getWidth() / 2.0D);
            }
        }
        Angle angle = MathAngle.fromVec3d(computedPoint.subtract(client.player.getEyePos()));
        return new StrikerConstructor.NEWAttackPerpetratorConfigurable(
                target, angle, aimDistance, attackOptions(), mode, box,
                settings.isSelected("Only Crits"), settings.isSelected("TPS Sync"), false, false);
    }

    public AngleConfig getRotationConfig() {
        // Nursultan corrections all run under the rotation manager's velocity fix;
        // Lite additionally remaps input keys, Strong leaves keys untouched,
        // Target Follow forces movement toward the target (onInput).
        return new AngleConfig(getSmoothMode(), true, false);
    }

    public RotateConstructor getSmoothMode() {
        MinecraftClient client = MinecraftClient.getInstance();
        ElytraTarget elytraTarget = ElytraTarget.getInstance();
        if (client.player != null && client.player.isGliding()
                && elytraTarget != null && elytraTarget.enable
                && !mode.is("Neuro") && !mode.is("Snap")) {
            return new realclient.module.impl.combat.aura.impl.LinearConstructor();
        }
        if (mode.is("Matrix")) {
            return matrixAngle;
        }
        if (mode.is("Neuro")) {
            return neuroAngle;
        }
        if (mode.is("Snap")) {
            return snapAngle;
        }
        // "Smooth" / "Smooth"
        return smoothAngle;
    }

    private LivingEntity resolveLivingEntity() {
        return target;
    }

    private NeuroAngle.Post.ColorSpec resolveColorSpec() {
        if (neiroStyle.is("Legit")) {
            return NeuroAngle.Post.COLOR_SPEC;
        }
        return neiroStyle.is("Hard")
                ? NeuroAngle.Post.COLOR_SPEC_STATE
                : NeuroAngle.Post.COLOR_SPEC_VALUE;
    }

    private LivingEntity updateTarget() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null) {
            return null;
        }
        List<LivingEntity> candidates = new ArrayList<>();
        for (Entity entity : client.world.getEntities()) {
            if (!(entity instanceof LivingEntity living)) continue;
            if (entity == client.player) continue;
            if (!isCacheEntryValid(living, client)) continue;
            if (!isTypeAllowed(living)) continue;
            candidates.add(living);
        }
        Comparator<LivingEntity> comparator = Comparator
                .<LivingEntity, Boolean>comparing(e -> e != target)
                .thenComparingDouble(this::sortKey);
        return candidates.stream().min(comparator).orElse(null);
    }

    private boolean isCacheEntryValid(LivingEntity entity, MinecraftClient client) {
        float range = finalDistance();
        ElytraTarget elytraTarget = ElytraTarget.getInstance();
        if (elytraTarget != null && elytraTarget.enable && client.player.isGliding()) {
            range = Math.max(range, 106.0F);
        }
        boolean inRange = client.player.distanceTo(entity) <= range;
        boolean alive = entity.isAlive();
        boolean notBot = true;
        try {
            notBot = !AntiBot.isDetectedBot(entity);
        } catch (Throwable ignored) {
        }
        return alive && inRange && notBot && isEntityValidForAttack(entity);
    }

    private boolean isEntityValidForAttack(LivingEntity entity) {
        return true;
    }

    private boolean isTypeAllowed(LivingEntity entity) {
        if (entity instanceof PlayerEntity player) {
            if (FriendUtils.isFriend(player)) {
                return targety.isSelected("Friends");
            }
            boolean naked = player.getArmor() == 0;
            if (naked) {
                return targety.isSelected("Naked");
            }
            return targety.isSelected("Players");
        }
        if (entity instanceof MobEntity) {
            return targety.isSelected("Mobs");
        }
        return false;
    }

    private double sortKey(LivingEntity entity) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return 0.0;
        String sort = typeSortirovki.getValue();
        if ("Health".equals(sort)) {
            return entity.getHealth() + entity.getAbsorptionAmount();
        }
        if ("Armor".equals(sort)) {
            try {
                return entity.getArmor();
            } catch (Throwable ignored) {
                return 0.0;
            }
        }
        return client.player.squaredDistanceTo(entity);
    }

    private record TimingEntry(boolean ready, int jumpDelay) {
    }

    private TimingEntry computeTiming(LivingEntity entity, MinecraftClient client) {
        boolean rangeOk = client.player.distanceTo(entity) <= createValue();
        boolean cooldownOk = client.player.getAttackCooldownProgress(0.0F) > 0.92F;
        boolean rayOk = true;
        if (settings.isSelected("Aim Check")) {
            rayOk = RaycastAngle.rayTrace(createValue(), entity.getBoundingBox());
        }
        boolean wallOk = true;
        if (settings.isSelected("No Hit Through Walls") && !cherezWallsBeypes.getValue()) {
            wallOk = hasLineOfSight(client, entity);
        }
        boolean eatOk = !settings.isSelected("No Hit While Eating") || !client.player.isUsingItem()
                || (settings.isSelected("Unpress Shield") && client.player.getActiveHand() == Hand.OFF_HAND
                && client.player.getOffHandStack().isOf(Items.SHIELD));
        boolean critOk = couldCrit(client, entity);
        int jumpDelay = 0;
        if (settings.isSelected("Only Crits") && rasshirennyeCrits.getValue()) {
            double frac = Math.abs((int) client.player.getY() - client.player.getY());
            if (frac == 0.43152384527073195) {
                jumpDelay = 2;
            } else if (frac == 0.0548933470320776) {
                jumpDelay = 3;
            }
        }
        boolean ready = rangeOk && cooldownOk && rayOk && wallOk && eatOk && critOk;
        return new TimingEntry(ready, jumpDelay);
    }

    private boolean couldCrit(MinecraftClient client, LivingEntity entity) {
        if (!settings.isSelected("Only Crits")) {
            return true;
        }
        var player = client.player;
        boolean falling = !player.isOnGround() && player.fallDistance > 0.0;
        boolean spaceCrit = false;
        if (settings.isSelected("Only With Jump")) {
            spaceCrit = player.isOnGround() && !client.options.jumpKey.isPressed();
        }
        boolean waterOrClimbOrFly = player.isTouchingWater() || player.isSwimming()
                || player.isClimbing() || player.getAbilities().flying;
        if (waterOrClimbOrFly) {
            return true;
        }
        return falling || spaceCrit;
    }

    private boolean hasLineOfSight(MinecraftClient client, LivingEntity entity) {
        return client.player.canSee(entity);
    }

    private void armMiningFatigue(MinecraftClient client) {
        if (!rasshirennyeCrits.getValue()) return;
        var effect = client.player.getStatusEffect(net.minecraft.entity.effect.StatusEffects.MINING_FATIGUE);
        if (effect != null && effect.getAmplifier() < 3) {
            int amp = effect.getAmplifier() + 1;
            count = amp * 2 - amp / 2;
            if (client.player.getVelocity().y < -0.15233518685055708) {
                count++;
            }
        }
    }

    private void performAuraAttack(StrikerConstructor.NEWAttackPerpetratorConfigurable config) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null || target == null) {
            return;
        }
        if (!isEntityValidForAttack(target)) {
            return;
        }
        if (settings.isSelected("Unpress Shield")
                && client.player.getOffHandStack().isOf(Items.SHIELD)
                && client.player.getActiveHand() == Hand.OFF_HAND) {
            if (client.player.getAttackCooldownProgress(0.0F) > 0.92F) {
                client.options.useKey.setPressed(false);
            }
        }
        TimingEntry timing = computeTiming(target, client);
        if (timing.jumpDelay() > 0) {
            count = timing.jumpDelay();
        }
        if (mode.is("Neuro") && neiroRandomUdara.getValue()) {
            if (timing.ready()) {
                if (!ready) {
                    double v = ThreadLocalRandom.current().nextDouble();
                    ticks = v < 0.35 ? 0 : (v < 0.78 ? 1 : (v < 0.95 ? 2 : 3));
                    ready = true;
                }
                boolean critHard = settings.isSelected("Only Crits")
                        && !client.player.isOnGround()
                        && client.player.fallDistance > 0.0
                        && client.player.getVelocity().y < -0.3;
                boolean far = client.player.distanceTo(target) > createValue() - 0.18;
                if (ticks > 0 && !critHard && !far) {
                    ticks--;
                    return;
                }
            } else {
                ready = false;
                ticks = 0;
            }
        } else {
            ready = false;
            ticks = 0;
        }
        if (!timing.ready()) {
            running = false;
            return;
        }
        int before = attackPerpetrator.getAttackHandler().getCount();
        attackPerpetrator.performAttack(config);
        int performed = attackPerpetrator.getAttackHandler().getCount() - before;
        running = performed > 0;
        if (running) {
            ready = false;
            ticks = 0;
            armMiningFatigue(client);
        }
    }

    private Set<String> attackOptions() {
        Set<String> selected = new LinkedHashSet<>();
        if (settings.isSelected("Unpress Shield")) selected.add("Release Shield");
        if (settings.isSelected("No Hit While Eating")) selected.add("Pause While Using");
        if (wallsIgnored()) selected.add("Ignore Walls");
        return selected;
    }

    private void rotateToTarget(StrikerConstructor.NEWAttackPerpetratorConfigurable config) {
        AngleConnection controller = AngleConnection.INSTANCE;
        Angle.NEWVecRotation rotation = new Angle.NEWVecRotation(config.getAngle(), config.getAngle().toVector());
        controller.rotateTo(rotation, target, 1, getRotationConfig(), TaskPriority.HIGH_IMPORTANCE_1, this);
    }

    /**
     * Nursultan move-corrections (class11902/class11122 port):
     * Lite remaps WASD to the combo whose direction under the server yaw best
     * matches the intended direction under the client yaw; Strong leaves keys
     * untouched (rotation manager skips the remap, velocity fix applies);
     * Target Follow clears keys, forces forward and picks the combo whose
     * direction best matches the yaw to the target eye point.
     */
    static final class NursultanCorrection {
        static void reset() {
        }

        private static float axis(boolean positive, boolean negative) {
            return (positive ? 1.0F : 0.0F) - (negative ? 1.0F : 0.0F);
        }

        /** class11902.N(yaw, forward, strafe): yaw + degrees(atan2(-strafe, forward)). */
        private static float yawWith(float yaw, float forward, float strafe) {
            if (forward == 0.0F && strafe == 0.0F) {
                return yaw;
            }
            return yaw + (float) Math.toDegrees(Math.atan2(-(double) strafe, (double) forward));
        }

        /** class11902.N(input, desiredYaw): choose the WASD combo closest to desiredYaw from baseYaw. */
        private static void remap(InputEvent event, float baseYaw, float desiredYaw) {
            float bestF = 1.0F;
            float bestS = 0.0F;
            double bestDist = Double.MAX_VALUE;
            for (int f = -1; f <= 1; f++) {
                for (int s = -1; s <= 1; s++) {
                    if (f == 0 && s == 0) {
                        continue;
                    }
                    double dist = Math.abs(MathHelper.wrapDegrees(desiredYaw - yawWith(baseYaw, f, s)));
                    if (dist < bestDist) {
                        bestDist = dist;
                        bestF = f;
                        bestS = s;
                    }
                }
            }
            event.setDirectionalLow(bestF > 0.0F, bestF < 0.0F, bestS > 0.0F, bestS < 0.0F);
        }

        static void applyLite(InputEvent event, float clientYaw, float serverYaw) {
            PlayerInput input = event.getInput();
            float fwd = axis(input.forward(), input.backward());
            float str = axis(input.left(), input.right());
            if (fwd == 0.0F && str == 0.0F) {
                return;
            }
            float desired = yawWith(clientYaw, fwd, str);
            remap(event, serverYaw, desired);
        }

        static void applyTargetFollow(InputEvent event, float clientYaw, float targetYaw) {
            event.setDirectionalLow(true, false, false, false);
            remap(event, clientYaw, targetYaw);
        }

        /** class11505.N(delta).y(): yaw toward the target center (atan2(dz, dx) - 90). */
        static float yawToTarget(LivingEntity entity) {
            MinecraftClient client = MinecraftClient.getInstance();
            var player = client.player;
            if (player == null || entity == null) {
                return 0.0F;
            }
            Vec3d center = entity.getBoundingBox().getCenter();
            double dx = center.x - player.getX();
            double dz = center.z - player.getZ();
            if (dx * dx + dz * dz < 0.04000000000000001) {
                return player.getYaw();
            }
            return (float) MathHelper.wrapDegrees(Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        }
    }

    // ---- compat API ----
    public LivingEntity getTarget() {
        return isEnabled() && target != null && target.isAlive() ? target : null;
    }

    public boolean isCritPath() {
        return false;
    }

    public boolean isLegitMode() {
        return false;
    }

    public boolean isLegitPitchCorrecting() {
        return false;
    }

    public boolean isReady() {
        return rotationOtKlienta.getValue() && FabricLoader.getInstance().isDevelopmentEnvironment();
    }

    public ModeSetting getMode() {
        return mode;
    }

    public NumberSetting getRange() {
        return distance;
    }

    public NumberSetting getLookRange() {
        return distancePeredAttakoi;
    }

    public ModeSetting getTargetPriority() {
        return typeSortirovki;
    }

    public MultiModeSetting getTargets() {
        return targety;
    }

    public ModeSetting getMoveFix() {
        return correction;
    }

    public MultiBooleanSetting getOptions() {
        return null;
    }

    public BooleanSetting getOnlyCrits() {
        return new BooleanSetting("Only Crits", "compat", settings.isSelected("Only Crits"));
    }

    public BooleanSetting getOnlyCriticals() {
        return getOnlyCrits();
    }

    public BooleanSetting getSmartCriticals() {
        return smartCrit;
    }

    public BooleanSetting getSmartCrits() {
        return getSmartCriticals();
    }

    public long getActivationTimeMs() {
        return activationTimeMs;
    }

    public float getTps() {
        return tps;
    }

    public float getAdjustTicks() {
        return adjustTicks;
    }

    public StrikeManager getAttackHandler() {
        return isEnabled() ? attackPerpetrator.getAttackHandler() : null;
    }

    public StrikeManager getAttackHandlerRaw() {
        return attackPerpetrator.getAttackHandler();
    }

    public boolean isAttackReady(int ticks) {
        return attackPerpetrator.getAttackHandler().canAttack(getConfig(), ticks);
    }

    public boolean wasAuraAttackWithin(long milliseconds) {
        return !attackPerpetrator.getAttackHandler().getAttackTimer().finished(milliseconds);
    }

    public int getAuraAttackCount() {
        return attackPerpetrator.getAttackHandler().getCount();
    }

    public void updateDeltaWillLand(boolean willLand) {
    }

    public void tickDeltaPlayerHandlers() {
    }

    public void applyDeltaInput(realclient.event.player.EventInput event) {
    }

    public void tickCritGlobalCounter() {
        critEngine.globalTick();
    }

    public boolean hasQueuedAttack() {
        return false;
    }

    public void flushQueuedAttack() {
    }

    public boolean shouldCancelInteractItem(Hand hand) {
        if (shouldCancelUseInteractions()) return true;
        StrikeManager h = getAttackHandler();
        return h != null && h.shouldCancelShieldUse(hand);
    }

    public boolean shouldSuppressAirUsePacket(Hand hand) {
        return shouldCancelInteractItem(hand);
    }

    public boolean shouldCancelInteractBlock() {
        if (shouldCancelUseInteractions()) return true;
        StrikeManager h = getAttackHandler();
        return h != null && h.shouldCancelUseItemOn();
    }

    public boolean shouldSuppressBlockUsePacket() {
        return shouldCancelInteractBlock();
    }

    public boolean shouldCancelEntityInteraction() {
        if (shouldCancelUseInteractions()) return true;
        StrikeManager h = getAttackHandler();
        return h != null && h.shouldCancelEntityInteraction();
    }

    public boolean shouldSuppressEntityUsePacket() {
        return shouldCancelEntityInteraction();
    }

    public boolean shouldBlockUseInteractions() {
        return false;
    }

    public boolean shouldPauseForUse() {
        return false;
    }

    public boolean shouldCancelUseInteractions() {
        return false;
    }

    public boolean isSyncWithTpsEnabled() {
        return settings.isSelected("TPS Sync");
    }

    public boolean isAutoMaceActionPending() {
        return false;
    }

    public boolean isAutoMaceDivePrepared(int predictionTicks) {
        return false;
    }

    public boolean isAutoMaceSmashReady(int predictionTicks) {
        return false;
    }

    public void onAuraAttackIssued() {
    }

    public boolean isRunning() {
        return running;
    }
}
