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
import realclient.module.impl.combat.aura.rotations.ReallyWorldAngle;
import realclient.module.impl.combat.aura.rotations.RwNeuroAngle;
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
 * "Плавная", "Снапы", "Нейро" (source names). All other source modes
 * (Фантайм, AresMine, SpookyTime, Fov, FuntimeNew, Shard) are dropped.
 */
public class AttackAura extends AuraModule {
    private static AttackAura instance;
    public static LivingEntity target;

    // ---- Dimasik settings (mapped 1:1 to RealClient aura wrappers) ----
    public final ModeSetting mode = register(new ModeSetting(
            "Режим", "Режим ротации ауры.", "Matrix",
            "Matrix", "Matrix", "ReallyWorld", "Neuro", "RW Neuro", "Smooth", "Плавная", "Снапы", "Нейро"));
    public final ModeSetting neiroStyle = register(new ModeSetting(
            "Нейро: стиль", "Стиль нейро-ротации.", "Баланс",
            "Легит", "Баланс", "Жёсткий"));
    public final BooleanSetting neiroRandomUdara = register(new BooleanSetting(
            "Нейро: рандом удара", "Случайная задержка удара в нейро-режиме.", true));
    public final BooleanSetting cherezWallsBeypes = register(new BooleanSetting(
            "Через стены бэйпэс", "Бить сквозь стены: дистанция 5 внутри блоков.", false));
    public final NumberSetting distance = register(new NumberSetting(
            "Дистанция", "Максимальная дистанция удара.", 3.0, 1.0, 5.0, 0.1));
    public final NumberSetting distancePeredAttakoi = register(new NumberSetting(
            "Дистанция перед аттакой", "Дополнительная дистанция поиска цели перед ударом.", 1.5, 0.0, 5.0, 0.1));
    public final NumberSetting tikiSnapov = register(new NumberSetting(
            "Тики снапов", "Сколько тиков держать снап-ротацию.", 1.0, 1.0, 20.0, 1.0));
    public final BooleanSetting rasshirennyeCrits = register(new BooleanSetting(
            "Расширенные криты", "Расширенные криты при усталости копания.", true));
    // Jar (NEWAttackAura) Snap/Legit/AimAssist settings, verbatim defaults.
    public final NumberSetting timeOnTick = register(new NumberSetting(
            "Удержание Snap", "Время удержания цели после удара.", 50.0, 1.0, 300.0, 1.0));
    public final NumberSetting speedValue = register(new NumberSetting(
            "Скорость Snap", "Скорость входа и возврата Snap.", 50.0, 15.0, 180.0, 1.0));
    public final NumberSetting legitSpeed = register(new NumberSetting(
            "Скорость Legit", "Скорость легитного наведения.", 15.0, 5.0, 100.0, 5.0));
    public final NumberSetting aimAssistSpeed = register(new NumberSetting(
            "Скорость AimAssist", "Скорость ротации AimAssist.", 14.0, 0.5, 20.0, 0.1));
    public final NumberSetting aimAssistSmoothness = register(new NumberSetting(
            "Плавность AimAssist", "Сглаживание ротации AimAssist.", 6.0, 1.0, 10.0, 0.1));

    private final MultiModeSetting settings = register(new MultiModeSetting(
            "Настройки", "Проверки перед ударом.",
            new String[]{"Только криты", "Только с пробелом", "Проверка на наводку", "Не бить через стены", "Не бить когда ешь", "Отжимать щит", "Синхронизация с тпс"},
            "Только криты", "Проверка на наводку", "Не бить через стены", "Не бить когда ешь", "Отжимать щит", "Синхронизация с тпс"));
    public final ModeSetting correction = register(new ModeSetting(
            "Коррекция", "Коррекция движения.", "Фокус",
            "Фокус", "Полная", "Сфокусированная", "Свободная"));
    public final ModeSetting typeSortirovki = register(new ModeSetting(
            "Тип сортировки", "Порядок выбора цели.", "Дистанция",
            "Дистанция", "Здоровье", "Броня"));
    public final MultiModeSetting targety = register(new MultiModeSetting(
            "Таргеты", "Типы целей.",
            new String[]{"Игроки", "Голые", "Друзья", "Мобы"},
            "Игроки", "Голые", "Мобы"));
    public final BooleanSetting rotationOtKlienta = register(new BooleanSetting(
            "Ротация от клиента", "Серверная ротация только в dev-окружении.", false));

    // ---- compat fields referenced by StrikeManager/CritEngine/AutoMaceController ----
    @Deprecated public final BooleanSetting noHitInGuis = new BooleanSetting("Не бить в гуишках", "Пропущено.", false);
    @Deprecated public final BooleanSetting onlyWeapon = new BooleanSetting("Только с оружием", "Пропущено.", false);
    @Deprecated public final ModeSetting sprintReset = new ModeSetting("Сброс спринта", "Пропущено.", "Легитный", "Легитный", "Пакетный", "Нет");
    @Deprecated public final BooleanSetting autoMace = new BooleanSetting("AutoMace", "Пропущено.", false);
    @Deprecated public final NumberSetting autoMaceHeight = new NumberSetting("Высота AutoMace", "Пропущено.", 1.0, 0.5, 6.0, 0.1);
    @Deprecated public final BooleanSetting critBlockBehindWalls = new BooleanSetting("Не бить за стеной", "Пропущено.", true);
    @Deprecated public final BooleanSetting critBlockUsingItem = new BooleanSetting("Не бить при использовании предмета", "Пропущено.", true);
    @Deprecated public final BooleanSetting critBlockContainers = new BooleanSetting("Не бить в контейнерах", "Пропущено.", true);
    @Deprecated public final BooleanSetting critBreakShield = new BooleanSetting("Пробитие щита", "Пропущено.", true);
    @Deprecated public final BooleanSetting critMaceHelper = new BooleanSetting("Mace Helper", "Пропущено.", false);
    @Deprecated public final BooleanSetting critAutoMace = new BooleanSetting("AutoMace", "Пропущено.", false);
    @Deprecated public final BooleanSetting critMaceDamageBoost = new BooleanSetting("Усиление булавы", "Пропущено.", true);
    @Deprecated public final BooleanSetting critAdaptiveHits = new BooleanSetting("Адаптивные удары", "Пропущено.", true);
    @Deprecated public final BooleanSetting critSmartSprint = new BooleanSetting("Умный спринт", "Пропущено.", false);
    @Deprecated public final BooleanSetting critOnlyCriticals = new BooleanSetting("Только критические удары", "Пропущено.", true);
    @Deprecated public final NumberSetting critAttackRange = new NumberSetting("Дистанция атаки", "Пропущено.", 3.0, 0.1, 6.0, 0.1);
    @Deprecated public final NumberSetting critExtraRange = new NumberSetting("Дополнительная дистанция", "Пропущено.", 0.5, 0.1, 3.0, 0.1);
    @Deprecated public final ModeSetting critTargetPriority = new ModeSetting("Приоритет", "Пропущено.", "Aim", "Aim", "Distance", "Health");
    @Deprecated public final MultiModeSetting critTargetType = new MultiModeSetting("Цели", "Пропущено.", new String[]{"Players", "Friends", "Mobs", "Animals", "Naked Players"}, "Players", "Naked Players");

    private final StrikerConstructor attackPerpetrator = new StrikerConstructor();
    private final MultiPoint pointFinder = new MultiPoint();
    private final CritEngine critEngine = new CritEngine(this);
    private final RotateConstructor smoothAngle = new SmoothAngle();
    private final RotateConstructor snapAngle = new SnapAngle();
    private final RotateConstructor matrixAngle = new MatrixAngle();
    private final RotateConstructor reallyWorldAngle = new ReallyWorldAngle();
    private final RotateConstructor rwNeuroAngle = new RwNeuroAngle();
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
        super("Aura", "Автоматически атакует ближайшие цели.", Category.COMBAT);
        this.displayName = "Aura";
        neiroStyle.visibleWhen(() -> mode.is("Нейро"));
        neiroRandomUdara.visibleWhen(() -> mode.is("Нейро"));
        tikiSnapov.visibleWhen(() -> mode.is("Снапы"));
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
        if (cur != null && ("Matrix".equals(cur) || "RW Neuro".equals(cur) || "Smooth".equals(cur)
                || "Легит".equals(cur) || "AimAssist".equals(cur) || "FunTime".equals(cur)
                || "SpookyTime".equals(cur) || "SPAngle".equals(cur) || "RW bypass".equals(cur)
                || "Фантайм".equals(cur) || "AresMine".equals(cur) || "Fov".equals(cur))) {
            setMode(mode, "Плавная");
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
        MovementFixState.reset();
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
            MovementFixState.reset();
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
        if (settings.isSelected("Отжимать щит")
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
        if (!settings.isSelected("Синхронизация с тпс") || !event.isReceive()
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
        if ("Фокус".equals(fix) || "Сфокусированная".equals(fix)) {
            float viewYaw = AngleConnection.INSTANCE.getRotation().getYaw();
            float targetYaw = MovementFixState.calculateLiving(target, viewYaw);
            int targetId = target.getId();
            MovementFixState.apply(event, client.player.getYaw(), targetYaw, targetId);
        } else if ("Полная".equals(fix)) {
            MovementFixState.applyFull(event, target);
        }
        // Свободная: input axes untouched.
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
            if (mode.is("Нейро")) {
                NeuroAngle.tickModel();
            }
            LivingEntity previous = target;
            target = updateTarget();
            if (target != previous) {
                ready = false;
                ticks = 0;
            }
            boolean snapActive = false;
            if (mode.is("Снапы")) {
                if (target != null && isEntityValidForAttack(target)) {
                    limit = tikiSnapov.getInt();
                }
                if (limit > 0) {
                    snapActive = true;
                    limit--;
                }
            }
            if (target != null) {
                if (!mode.is("Снапы") || snapActive) {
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
        return !settings.isSelected("Не бить через стены");
    }

    public StrikerConstructor.NEWAttackPerpetratorConfigurable getConfig() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (target == null || client.player == null) {
            Box fallbackBox = client.player != null ? client.player.getBoundingBox() : new Box(0, 0, 0, 0, 0, 0);
            return new StrikerConstructor.NEWAttackPerpetratorConfigurable(
                    client.player, MathAngle.cameraAngle(), attackDistance(), attackOptions(), mode, fallbackBox,
                    settings.isSelected("Только криты"), settings.isSelected("Синхронизация с тпс"), false, false);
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
                settings.isSelected("Только криты"), settings.isSelected("Синхронизация с тпс"), false, false);
    }

    public AngleConfig getRotationConfig() {
        boolean moveCorrection = !"Свободная".equals(correction.getValue());
        boolean freeCorrection = "Свободная".equals(correction.getValue());
        if ("Полная".equals(correction.getValue())) {
            moveCorrection = true;
            freeCorrection = false;
        }
        return new AngleConfig(getSmoothMode(), moveCorrection, freeCorrection);
    }

    public RotateConstructor getSmoothMode() {
        MinecraftClient client = MinecraftClient.getInstance();
        ElytraTarget elytraTarget = ElytraTarget.getInstance();
        if (client.player != null && client.player.isGliding()
                && elytraTarget != null && elytraTarget.enable
                && !mode.is("Нейро") && !mode.is("Снапы")) {
            return new realclient.module.impl.combat.aura.impl.LinearConstructor();
        }
        if (mode.is("Matrix")) {
            return matrixAngle;
        }
        if (mode.is("ReallyWorld")) {
            return reallyWorldAngle;
        }
        if (mode.is("Neuro") || mode.is("Нейро")) {
            return neuroAngle;
        }
        if (mode.is("RW Neuro")) {
            return rwNeuroAngle;
        }
        if (mode.is("Снапы")) {
            return snapAngle;
        }
        // "Smooth" / "Плавная"
        return smoothAngle;
    }

    private LivingEntity resolveLivingEntity() {
        return target;
    }

    private NeuroAngle.Post.ColorSpec resolveColorSpec() {
        if (neiroStyle.is("Легит")) {
            return NeuroAngle.Post.COLOR_SPEC;
        }
        return neiroStyle.is("Жёсткий")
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
                return targety.isSelected("Друзья");
            }
            boolean naked = player.getArmor() == 0;
            if (naked) {
                return targety.isSelected("Голые");
            }
            return targety.isSelected("Игроки");
        }
        if (entity instanceof MobEntity) {
            return targety.isSelected("Мобы");
        }
        return false;
    }

    private double sortKey(LivingEntity entity) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return 0.0;
        String sort = typeSortirovki.getValue();
        if ("Здоровье".equals(sort)) {
            return entity.getHealth() + entity.getAbsorptionAmount();
        }
        if ("Броня".equals(sort)) {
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
        if (settings.isSelected("Проверка на наводку")) {
            rayOk = RaycastAngle.rayTrace(createValue(), entity.getBoundingBox());
        }
        boolean wallOk = true;
        if (settings.isSelected("Не бить через стены") && !cherezWallsBeypes.getValue()) {
            wallOk = hasLineOfSight(client, entity);
        }
        boolean eatOk = !settings.isSelected("Не бить когда ешь") || !client.player.isUsingItem()
                || (settings.isSelected("Отжимать щит") && client.player.getActiveHand() == Hand.OFF_HAND
                && client.player.getOffHandStack().isOf(Items.SHIELD));
        boolean critOk = couldCrit(client, entity);
        int jumpDelay = 0;
        if (settings.isSelected("Только криты") && rasshirennyeCrits.getValue()) {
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
        if (!settings.isSelected("Только криты")) {
            return true;
        }
        var player = client.player;
        boolean falling = !player.isOnGround() && player.fallDistance > 0.0;
        boolean spaceCrit = false;
        if (settings.isSelected("Только с пробелом")) {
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
        if (settings.isSelected("Отжимать щит")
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
        if (mode.is("Нейро") && neiroRandomUdara.getValue()) {
            if (timing.ready()) {
                if (!ready) {
                    double v = ThreadLocalRandom.current().nextDouble();
                    ticks = v < 0.35 ? 0 : (v < 0.78 ? 1 : (v < 0.95 ? 2 : 3));
                    ready = true;
                }
                boolean critHard = settings.isSelected("Только криты")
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
        if (settings.isSelected("Отжимать щит")) selected.add("Release Shield");
        if (settings.isSelected("Не бить когда ешь")) selected.add("Pause While Using");
        if (wallsIgnored()) selected.add("Ignore Walls");
        return selected;
    }

    private void rotateToTarget(StrikerConstructor.NEWAttackPerpetratorConfigurable config) {
        AngleConnection controller = AngleConnection.INSTANCE;
        Angle.NEWVecRotation rotation = new Angle.NEWVecRotation(config.getAngle(), config.getAngle().toVector());
        controller.rotateTo(rotation, target, 1, getRotationConfig(), TaskPriority.HIGH_IMPORTANCE_1, this);
    }

    static final class MovementFixState {
        private static final float[] FLOATS = {1.0F, 1.0F, 0.0F, -1.0F, -1.0F, -1.0F, 0.0F, 1.0F};
        private static final float[] FLOATS_VALUE = {0.0F, -1.0F, -1.0F, -1.0F, 0.0F, 1.0F, 1.0F, 1.0F};
        private static Object obj;
        private static int count = Integer.MIN_VALUE;
        private static int total = Integer.MIN_VALUE;
        private static float value;
        private static float progress;
        private static int limit = -1;
        private static int ticks;
        private static int delay;

        static void reset() {
            obj = null;
            count = Integer.MIN_VALUE;
            total = Integer.MIN_VALUE;
            value = 0.0F;
            progress = 0.0F;
            limit = -1;
            ticks = 0;
            delay = 0;
        }

        static float calculateLiving(LivingEntity entity, float delta) {
            MinecraftClient client = MinecraftClient.getInstance();
            var player = client.player;
            if (player != null && entity != null && !player.isGliding()) {
                Vec3d center = entity.getBoundingBox().getCenter();
                double dx = center.x - player.getX();
                double dz = center.z - player.getZ();
                return dx * dx + dz * dz < 0.04000000000000001 ? Float.NaN
                        : (float) MathHelper.wrapDegrees(Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
            }
            return delta;
        }

        static void apply(InputEvent event, float viewYaw, float targetYaw, int targetId) {
            MinecraftClient client = MinecraftClient.getInstance();
            var player = client.player;
            if (player == null) {
                reset();
                return;
            }
            PlayerInput input = event.getInput();
            float scale = input.forward() ? 1.0F : input.backward() ? -1.0F : 0.0F;
            float offset = input.left() ? 1.0F : input.right() ? -1.0F : 0.0F;
            if (scale == 0.0F && offset == 0.0F) {
                reset();
                return;
            }
            int playerTick = player.age;
            boolean same = obj == player && count == targetId && playerTick == total + 1 && limit >= 0;
            if (!same) {
                delay = 0;
            } else if (delay > 0) {
                delay--;
            }
            boolean nanTarget = Float.isNaN(targetYaw);
            boolean changed = !same || scale != value || offset != progress;
            int width;
            if (!changed && nanTarget) {
                width = limit;
                ticks++;
            } else {
                float factor = !player.isGliding() && !nanTarget ? targetYaw : viewYaw;
                double ratio = MathHelper.wrapDegrees(Math.toDegrees(calculate(factor, scale, offset)));
                int best = 0;
                double bestDist = Double.MAX_VALUE;
                for (int i = 0; i < 8; i++) {
                    double d = measure(ratio, viewYaw, i);
                    if (d < bestDist) {
                        bestDist = d;
                        best = i;
                    }
                }
                if (changed) {
                    width = same ? resolve(limit, best, value, progress, scale, offset) : best;
                    ticks = 0;
                } else {
                    double cur = measure(ratio, viewYaw, limit);
                    int need = evaluate(limit, best) <= 1 ? 1 : 0;
                    if (!(cur - bestDist < 8.0) && ticks >= need) {
                        int slot = estimate(limit, best, 2);
                        if (isCountValid(limit, slot)) {
                            slot = estimate(limit, best, 1);
                        }
                        if (scale > 0.0F && FLOATS[limit] <= 0.0F && FLOATS[slot] > 0.0F && delay > 0) {
                            slot = limit;
                        }
                        width = slot;
                        ticks = width == limit ? ticks + 1 : 0;
                    } else {
                        width = limit;
                        ticks++;
                    }
                }
            }
            if (same && scale > 0.0F && FLOATS[limit] > 0.0F && FLOATS[width] <= 0.0F) {
                delay = 3;
            }
            obj = player;
            count = targetId;
            total = playerTick;
            value = scale;
            progress = offset;
            limit = width;
            float w = FLOATS[width];
            float x = FLOATS_VALUE[width];
            event.setDirectionalLow(w > 0.0F, w < 0.0F, x > 0.0F, x < 0.0F);
        }

        static void applyFull(InputEvent event, LivingEntity target) {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player == null || target == null) return;
            Vec3d eye = client.player.getEyePos();
            Vec3d center = target.getEntityPos().add(0.0, target.getHeight() / 2.0, 0.0);
            Vec3d dir = center.subtract(eye);
            double len = dir.length();
            if (len < 1.0E-6) return;
            dir = dir.multiply(1.0 / len);
            float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
            // Полная: AngleConnection move-correction handles axes; keep physical keys.
        }

        private static double measure(double delta, float alpha, int index) {
            double scale = MathHelper.wrapDegrees(Math.toDegrees(calculate(alpha, FLOATS[index], FLOATS_VALUE[index])));
            return Math.abs(MathHelper.wrapDegrees(delta - scale));
        }

        private static int estimate(int index, int size, int width) {
            if (index == size) return size;
            int height = size - index + 8 & 7;
            int color = index - size + 8 & 7;
            int slot = Math.min(width, Math.min(height, color));
            return height <= color ? index + slot & 7 : index + 8 - slot & 7;
        }

        private static boolean isCountValid(int index, int size) {
            return FLOATS[index] * FLOATS[size] < 0.0F || FLOATS_VALUE[index] * FLOATS_VALUE[size] < 0.0F;
        }

        private static int evaluate(int index, int size) {
            int width = Math.abs(size - index);
            return Math.min(width, 8 - width);
        }

        private static int resolve(int index, int size, float delta, float alpha, float scale, float offset) {
            boolean flag = delta * scale < 0.0F;
            boolean active = alpha * offset < 0.0F;
            boolean enabled = FLOATS[index] * FLOATS[size] < 0.0F;
            boolean valid = FLOATS_VALUE[index] * FLOATS_VALUE[size] < 0.0F;
            return (!enabled || flag) && (!valid || active) ? size : estimate(index, size, 1);
        }

        private static double calculate(float delta, float forward, float sideways) {
            if (forward < 0.0F) {
                delta += 180.0F;
            }
            float offset = 1.0F;
            if (forward < 0.0F) {
                offset = -0.5F;
            }
            if (forward > 0.0F) {
                offset = 0.5F;
            }
            if (sideways > 0.0F) {
                delta -= 90.0F * offset;
            }
            if (sideways < 0.0F) {
                delta += 90.0F * offset;
            }
            return Math.toRadians(delta);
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
        return new BooleanSetting("Только криты", "compat", settings.isSelected("Только криты"));
    }

    public BooleanSetting getOnlyCriticals() {
        return getOnlyCrits();
    }

    public BooleanSetting getSmartCriticals() {
        return new BooleanSetting("Умные криты", "compat", false);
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
        return settings.isSelected("Синхронизация с тпс");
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
