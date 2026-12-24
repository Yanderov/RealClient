package realclient.module.impl.combat.aura;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.WorldTimeUpdateS2CPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.Pair;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.aura.event.annotation.SubscribeEvent;
import realclient.module.impl.combat.aura.event.impl.InputEvent;
import realclient.module.impl.combat.aura.event.impl.PacketEvent;
import realclient.module.impl.combat.aura.event.impl.RotationUpdateEvent;
import realclient.module.impl.combat.aura.event.impl.TickEvent;
import realclient.module.impl.combat.aura.event.types.EventPhase;
import realclient.module.impl.combat.aura.event.types.EventPriority;
import realclient.module.impl.combat.aura.AuraModule;
import realclient.module.api.Category;
import realclient.module.impl.combat.aura.Angle;
import realclient.module.impl.combat.aura.AngleConfig;
import realclient.module.impl.combat.aura.AngleConnection;
import realclient.module.impl.combat.aura.MathAngle;
import realclient.module.impl.combat.aura.attack.StrikeManager;
import realclient.module.impl.combat.aura.attack.StrikerConstructor;
import realclient.module.impl.combat.ElytraTarget;
import realclient.module.impl.movement.AirStuck;
import realclient.module.impl.combat.aura.crit.AuraUtil;
import realclient.module.impl.combat.aura.crit.CritEngine;
import realclient.module.impl.combat.aura.crit.MaceUtil;
import realclient.module.impl.combat.aura.context.AutoRegressionContext;
import realclient.module.impl.combat.aura.impl.LinearConstructor;
import realclient.module.impl.combat.aura.impl.RotateConstructor;
import realclient.module.impl.combat.aura.rotations.GrimAngle;
import realclient.module.impl.combat.aura.rotations.NeuroAngle;
import realclient.module.impl.combat.aura.rotations.NoiseAngle;
import realclient.module.impl.combat.aura.target.MultiPoint;
import realclient.module.impl.combat.aura.target.TargetFinder;
import realclient.module.impl.combat.aura.util.TaskPriority;
import realclient.module.impl.combat.aura.setting.BooleanSetting;
import realclient.module.impl.combat.aura.setting.ModeSetting;
import realclient.module.impl.combat.aura.setting.MultiModeSetting;
import realclient.module.impl.combat.aura.setting.NumberSetting;
import realclient.module.impl.combat.aura.BaritoneMovementHelper;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import ru.zov.implement.features.modules.combat.killaura.util.EquipmentUtil;

import java.util.LinkedHashSet;
import java.util.Set;

public class AttackAura extends AuraModule {
    private static AttackAura instance;
    public static LivingEntity target;

    private final TargetFinder targetSelector = new TargetFinder();
    private final MultiPoint pointFinder = new MultiPoint();
    private final StrikerConstructor attackPerpetrator = new StrikerConstructor();
    private final AutoMaceController autoMaceController = new AutoMaceController(this, pointFinder);
    private final CritEngine critEngine = new CritEngine(this);

    // Cached rotation instances: Neuro/Snap keep per-mode state between ticks.
    private final RotateConstructor cachedGrimAngle = new GrimAngle();
    private final RotateConstructor cachedNoiseAngle = new NoiseAngle();
    private final RotateConstructor cachedSmoothAngle =
            new realclient.module.impl.combat.aura.rotations.SmoothAngle();
    private final RotateConstructor cachedRwNeuroAngle =
            new realclient.module.impl.combat.aura.rotations.RwNeuroAngle();
    private final NeuroAngle cachedNeuroAngle = new NeuroAngle(this);
    private final RotateConstructor cachedRw2Angle =
            new realclient.module.impl.combat.aura.rotations.ReallyWorldAngle();
    private final RotateConstructor cachedSnapAngle =
            new realclient.module.impl.combat.aura.rotations.SnapAngle(() -> this.snapSpeed.getValue());

    public final ModeSetting mode = register(new ModeSetting(
            "Режим",
            "Режим ротации ауры.",
            "Grim",
            "Grim", "RW Neuro", "Smooth", "Noise", "Neuro", "RW2", "Snap"
    ));
    public final BooleanSetting wallBypass = register(new BooleanSetting("Бить сквозь стены (RW)",
            "Цели за блоками и двойной удар. Лучше всего с режимом RW Neuro.", false));
    public final NumberSetting timeOnTick = register(new NumberSetting("Удержание Snap", "Время удержания цели после удара.", 50.0, 1.0, 300.0, 1.0));
    public final NumberSetting speedValue = register(new NumberSetting("Скорость Snap", "Скорость входа и возврата Snap.", 50.0, 15.0, 180.0, 1.0));
    public final NumberSetting legitSpeed = register(new NumberSetting("Скорость Legit", "Скорость легитного наведения.", 15.0, 5.0, 100.0, 5.0));
    public final NumberSetting aimAssistSpeed = register(new NumberSetting("Скорость AimAssist", "Скорость ротации AimAssist.", 14.0, 0.5, 20.0, 0.1));
    public final NumberSetting aimAssistSmoothness = register(new NumberSetting("Плавность AimAssist", "Сглаживание ротации AimAssist.", 6.0, 1.0, 10.0, 0.1));
    public final NumberSetting snapSpeed = register(new NumberSetting("Скорость снапов", "Окно снапа в миллисекундах.", 150.0, 50.0, 300.0, 50.0));
    public final NumberSetting neuroPoints = register(new NumberSetting("Кол-во точек", "Точки паттерна наведения Neuro.", 100.0, 10.0, 1000.0, 10.0));
    public final ModeSetting neuroPattern = register(new ModeSetting("Фигура наведения", "Форма паттерна наведения Neuro.", "Облако", "Облако", "Круг", "Овал", "Ромб", "Восьмёрка", "Спираль"));
    public final NumberSetting neuroAimTicks = register(new NumberSetting("Тиков на наведение", "Период обновления точки Neuro в тиках.", 1.0, 1.0, 10.0, 1.0));
    public final NumberSetting neuroPatrolMin = register(new NumberSetting("Время точки мин (мс)", "Минимальное время между точками Neuro.", 300.0, 50.0, 2000.0, 10.0));
    public final NumberSetting neuroPatrolMax = register(new NumberSetting("Время точки макс (мс)", "Максимальное время между точками Neuro.", 800.0, 50.0, 2000.0, 10.0));
    public final NumberSetting neuroYawJitterSpeed = register(new NumberSetting("Джитер yaw скорость", "Скорость джитера yaw в Neuro.", 1.0, 0.0, 3.0, 0.05));
    public final NumberSetting neuroYawJitterAmount = register(new NumberSetting("Джитер yaw сила", "Сила джитера yaw в Neuro.", 1.0, 0.0, 3.0, 0.05));
    public final NumberSetting neuroPitchJitterSpeed = register(new NumberSetting("Джитер pitch скорость", "Скорость джитера pitch в Neuro.", 1.0, 0.0, 3.0, 0.05));
    public final NumberSetting neuroPitchJitterAmount = register(new NumberSetting("Джитер pitch сила", "Сила джитера pitch в Neuro.", 1.0, 0.0, 3.0, 0.05));
    public final NumberSetting neuroSeqLength = register(new NumberSetting("Длина движения", "Длина последовательности движения Neuro.", 24.0, 1.0, 96.0, 1.0));
    public final BooleanSetting neuroDeterministic = register(new BooleanSetting("Повтор движений", "Детерминированные движения Neuro.", false));
    public final NumberSetting attackRange = register(new NumberSetting("Дистанция удара", "Максимальная дистанция удара.", 3.0, 2.5, 6.0, 0.1));
    public final NumberSetting lookRange = register(new NumberSetting("Дистанция поиска", "Дополнительная дистанция поиска цели.", 1.5, 0.5, 10.0, 0.1));
    public final MultiModeSetting targetType = register(new MultiModeSetting("Цели", "Фильтр типов целей.", new String[]{"Players", "Friends", "Mobs", "Animals", "Invisible", "Armor Stands"}, "Players"));
    public final ModeSetting targetPriority = register(new ModeSetting("Приоритет", "Приоритет сортировки целей.", "Distance", "Distance", "Health", "Armor", "FOV", "Combined"));
    public final ModeSetting moveFix = register(new ModeSetting("Коррекция движения", "Lite: без коррекции, Strong: сильная, Target follow: W — к цели, S — от цели, A/D — вокруг цели.", "Lite", "Lite", "Strong", "Target follow"));
    public final ModeSetting critMoveFix = register(new ModeSetting(
            "Коррекция движения", "Режим коррекции движения для FunTime.", "Lite", "Lite", "Strong"));
    public final BooleanSetting autoMace = register(new BooleanSetting("AutoMace", "Подготавливает булаву над целью и возвращает предыдущий слот.", true));
    public final NumberSetting autoMaceHeight = register(new NumberSetting("Высота AutoMace", "Минимальная высота для подготовки булавы.", 1.0, 0.5, 6.0, 0.1));
    public final BooleanSetting onlyWeapon = new BooleanSetting("Только с оружием", "Атаковать только с мечом или топором.", false);
    public final BooleanSetting noHitEatingOffhand = new BooleanSetting("Не бить если ешь", "Не атаковать во время использования еды или другого предмета.", true);
    public final BooleanSetting noHitInGuis = new BooleanSetting("Не бить в гуишках", "Не атаковать в серверных контейнерах.", false);
    public final BooleanSetting breakShield = new BooleanSetting("Пробивать щит", "Пробивать активный щит топором.", false);
    public final BooleanSetting unpressShield = new BooleanSetting("Отжимать щит", "Отпускать свой щит перед ударом.", false);
    public final MultiBooleanSetting attackChecks = register(new MultiBooleanSetting(
            "Проверки до удара",
            onlyWeapon, noHitEatingOffhand,
            noHitInGuis, breakShield, unpressShield));
    public final BooleanSetting onlyCriticals = new BooleanSetting("Только критами", "Атаковать только критическими ударами.", true);
    public final BooleanSetting smartCriticals = new BooleanSetting("Умные криты", "Форсировать умные криты только во время прыжка.", false);
    public final BooleanSetting elytraNoCrits = new BooleanSetting("Без критов на элитрах", "На элитрах не ждать крит-окно и бить сразу по кулдауну.", true);
    public final BooleanSetting keepSprint = new BooleanSetting("Сохранять спринт когда возможно", "Не сбрасывать спринт, когда удар допускает это.", false);
    /** How sprint is dropped before a hit: quick-style legit (key release a tick early), dimasik-style packet, or never. */
    public final ModeSetting sprintReset = register(new ModeSetting(
            "Сброс спринта", "Как сбрасывать спринт перед ударом.",
            "Легитный", "Легитный", "Пакетный", "Нет"));
    public final BooleanSetting ignoreNaked = new BooleanSetting("Игнорировать голых", "Не выбирать игроков без брони.", false);
    public final BooleanSetting tpsSync = new BooleanSetting("Синхронизация с TPS", "Синхронизировать задержку атаки с TPS сервера.", false);
    public final MultiBooleanSetting advanced = register(new MultiBooleanSetting(
            "Дополнительно",
            onlyCriticals, smartCriticals, elytraNoCrits, keepSprint,
            ignoreNaked, tpsSync));
    public final BooleanSetting legitPitchCorrecting = register(new BooleanSetting("Вертикаль Legit", "Наводиться по вертикали в режиме Legit.", false));
    public final NumberSetting critExtraRange = register(new NumberSetting(
            "Дополнительная дистанция", "Дополнительная дистанция поиска.",
            0.5, 0.1, 3.0, 0.1));
    public final MultiModeSetting critTargetType = register(new MultiModeSetting(
            "Цели", "Типы сущностей для атаки.",
            new String[]{"Players", "Friends", "Mobs", "Animals", "Naked Players"},
            "Players", "Naked Players"));
    public final BooleanSetting critOnlyCriticals = register(new BooleanSetting(
            "Только критические удары", "Показывает настройку адаптивных ударов.", true));
    public final BooleanSetting critBlockUsingItem = register(new BooleanSetting(
            "Не бить при использовании предмета", "Блокировка удара во время использования предмета.", true));
    public final BooleanSetting critBlockBehindWalls = register(new BooleanSetting(
            "Не бить за стеной", "Запрещает удар, если между игроком и целью есть стена.", true));
    public final NumberSetting critAttackRange = register(new NumberSetting(
            "Дистанция атаки", "Максимальная дистанция атаки.",
            3.0, 0.1, 6.0, 0.1));
    public final ModeSetting critTargetPriority = register(new ModeSetting(
            "Приоритет", "Порядок выбора цели.",
            "Aim", "Aim", "Distance", "Health"));
    public final BooleanSetting critAdaptiveHits = register(new BooleanSetting(
            "Адаптивные удары", "Наземный fallback для критического удара.", true));
    public final BooleanSetting critSmartSprint = register(new BooleanSetting(
            "Умный спринт", "Управление спринтом перед ударом.", false));
    public final BooleanSetting critBlockContainers = register(new BooleanSetting(
            "Не бить в контейнерах", "Блокировка атаки при открытом контейнере.", true));
    public final BooleanSetting critBreakShield = register(new BooleanSetting(
            "Пробитие щита", "Переключение на топор для пробития щита.", true));
    public final BooleanSetting critMaceHelper = register(new BooleanSetting(
            "Mace Helper", "Включает контур ударов булавой.", false));
    public final BooleanSetting critAutoMace = register(new BooleanSetting(
            "AutoMace", "Автоматическое переключение булавы.", false));
    public final BooleanSetting critMaceDamageBoost = register(new BooleanSetting(
            "Усиление булавы", "Ожидание усиленного удара булавой.", true));

    private LivingEntity lastTarget;
    private long activationTimeMs;
    private float tps = 20.0F;
    private float adjustTicks;
    private long timestamp;
    private int reducedHitboxAttackCounter;
    private boolean wasForwardPressed;
    private boolean wasBackPressed;
    private boolean wasLeftPressed;
    private boolean wasRightPressed;
    private boolean wasJumpPressed;
    private boolean keysOverridden;
    private boolean inventoryOpened;
    private boolean packetsHeld;
    private String activeTransferredRotationMode = "";
    private boolean critPathWasActive;
    /** Player/world the combat state belongs to; a bot switch or respawn starts clean. */
    private Object sessionPlayer;
    private Object sessionWorld;

    public AttackAura() {
        super("Aura", "Автоматически атакует ближайшие цели.", Category.COMBAT);
        this.displayName = "Aura";
        timeOnTick.visibleWhen(() -> mode.is("Snap"));
        speedValue.visibleWhen(() -> mode.is("Snap"));
        legitSpeed.visibleWhen(() -> mode.is("Legit"));
        aimAssistSpeed.visibleWhen(() -> mode.is("AimAssist"));
        aimAssistSmoothness.visibleWhen(() -> mode.is("AimAssist"));
        legitPitchCorrecting.visibleWhen(() -> mode.is("Legit"));
        snapSpeed.visibleWhen(() -> mode.is("Snap"));
        neuroPoints.visibleWhen(() -> mode.is("Neuro"));
        neuroPattern.visibleWhen(() -> mode.is("Neuro"));
        neuroAimTicks.visibleWhen(() -> mode.is("Neuro"));
        neuroPatrolMin.visibleWhen(() -> mode.is("Neuro"));
        neuroPatrolMax.visibleWhen(() -> mode.is("Neuro"));
        neuroYawJitterSpeed.visibleWhen(() -> mode.is("Neuro"));
        neuroYawJitterAmount.visibleWhen(() -> mode.is("Neuro"));
        neuroPitchJitterSpeed.visibleWhen(() -> mode.is("Neuro"));
        neuroPitchJitterAmount.visibleWhen(() -> mode.is("Neuro"));
        neuroSeqLength.visibleWhen(() -> mode.is("Neuro"));
        neuroDeterministic.visibleWhen(() -> mode.is("Neuro"));
        autoMaceHeight.visibleWhen(autoMace::getValue);
        autoMace.visibleWhen(() -> !isCritPath());
        autoMaceHeight.visibleWhen(() -> !isCritPath() && autoMace.getValue());
        attackRange.visibleWhen(() -> !isCritPath());
        lookRange.visibleWhen(() -> !isCritPath());
        moveFix.visibleWhen(() -> !isCritPath());
        targetType.visibleWhen(() -> !isCritPath());
        targetPriority.visibleWhen(() -> !isCritPath());
        onlyWeapon.visibleWhen(() -> !isCritPath());
        noHitEatingOffhand.visibleWhen(() -> !isCritPath());
        noHitInGuis.visibleWhen(() -> !isCritPath());
        breakShield.visibleWhen(() -> !isCritPath());
        unpressShield.visibleWhen(() -> !isCritPath());
        onlyCriticals.visibleWhen(() -> !isCritPath());
        elytraNoCrits.visibleWhen(() -> !isCritPath());
        smartCriticals.visibleWhen(() -> !isCritPath());
        keepSprint.visibleWhen(() -> !isCritPath());
        sprintReset.visibleWhen(() -> !isCritPath());
        ignoreNaked.visibleWhen(() -> !isCritPath());
        tpsSync.visibleWhen(() -> !isCritPath());
        critMoveFix.visibleWhen(this::isCritPath);
        critAttackRange.visibleWhen(this::isCritPath);
        critExtraRange.visibleWhen(this::isCritPath);
        critTargetType.visibleWhen(this::isCritPath);
        critOnlyCriticals.visibleWhen(this::isCritPath);
        critBlockUsingItem.visibleWhen(this::isCritPath);
        critBlockBehindWalls.visibleWhen(this::isCritPath);
        critTargetPriority.visibleWhen(this::isCritPath);
        critAdaptiveHits.visibleWhen(() -> isCritPath() && critOnlyCriticals.getValue());
        critSmartSprint.visibleWhen(this::isCritPath);
        critBlockContainers.visibleWhen(this::isCritPath);
        critBreakShield.visibleWhen(this::isCritPath);
        critMaceHelper.visibleWhen(this::isCritPath);
        critAutoMace.visibleWhen(() -> isCritPath() && critMaceHelper.getValue());
        critMaceDamageBoost.visibleWhen(() -> isCritPath() && critMaceHelper.getValue());
        instance = this;
    }

    public static AttackAura getInstance() {
        return instance;
    }

    @Override
    public void load(JsonObject object) {
        super.load(object);
        if (mode.is("RW bypass")) {
            setMode(mode, "Grim");
        }
        if (object == null || !object.has("Settings")
                || !object.get("Settings").isJsonObject()) return;
        JsonObject settings = object.getAsJsonObject("Settings");
        boolean previousCritPort = settings.entrySet().stream()
                .anyMatch(entry -> entry.getKey().startsWith("Crit "));

        migrateNumber(settings, "Дополнительная дистанция", "Crit дополнительная дистанция", critExtraRange);
        migrateNumber(settings, "Дистанция атаки", "Crit дистанция атаки", critAttackRange);
        migrateMode(settings, "Приоритет#2", "Crit приоритет", critTargetPriority);
        migrateBoolean(settings, "Адаптивные удары", "Crit адаптивные удары", critAdaptiveHits);
        migrateBoolean(settings, "Умный спринт", "Crit умный спринт", critSmartSprint);
        migrateBoolean(settings, "Не бить в контейнерах", "Crit не бить в контейнерах", critBlockContainers);
        migrateBoolean(settings, "Пробитие щита", "Crit пробитие щита", critBreakShield);
        migrateBoolean(settings, "Mace Helper", "Crit Mace Helper", critMaceHelper);
        migrateBoolean(settings, "AutoMace#2", "Crit AutoMace", critAutoMace);
        migrateBoolean(settings, "Усиление булавы", "Crit усиление булавы", critMaceDamageBoost);

        if (previousCritPort) {
            if (!settings.has("Коррекция движения#2")) {
                setMode(critMoveFix, moveFix.is("Strong") ? "Strong" : "Lite");
            }
            if (!settings.has("Цели#2")) {
                for (String mode : new String[]{"Players", "Friends", "Mobs", "Animals"}) {
                    critTargetType.setSelected(mode, targetType.isSelected(mode));
                }
                critTargetType.setSelected("Naked Players", !ignoreNaked.getValue());
            }
            if (!settings.has("Только критические удары")) {
                critOnlyCriticals.set(onlyCriticals.getValue());
            }
            if (!settings.has("Не бить при использовании предмета")) {
                critBlockUsingItem.set(noHitEatingOffhand.getValue());
            }
            if (!settings.has("Не бить за стеной")) {
                critBlockBehindWalls.set(true);
            }
        }
    }

    private static void migrateNumber(JsonObject settings, String currentKey, String legacyKey,
                                      NumberSetting targetSetting) {
        if (!settings.has(currentKey) && settings.has(legacyKey)) {
            targetSetting.setValue(settings.get(legacyKey).getAsDouble());
        }
    }

    private static void migrateBoolean(JsonObject settings, String currentKey, String legacyKey,
                                       BooleanSetting targetSetting) {
        if (!settings.has(currentKey) && settings.has(legacyKey)) {
            targetSetting.set(settings.get(legacyKey).getAsBoolean());
        }
    }

    private static void migrateMode(JsonObject settings, String currentKey, String legacyKey,
                                    ModeSetting targetSetting) {
        if (!settings.has(currentKey) && settings.has(legacyKey)) {
            JsonElement element = settings.get(legacyKey);
            if (element != null && element.isJsonPrimitive()) setMode(targetSetting, element.getAsString());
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

    public LivingEntity getTarget() {
        return isEnabled() && target != null && target.isAlive() ? target : null;
    }

    public static float activeTps() {
        return instance == null ? 20.0F : instance.tps;
    }

    @Override
    public void onEnable() {
        realclient.module.impl.combat.aura.rotations.RwNeuroAngle.resetState();
        activationTimeMs = System.currentTimeMillis();
        timestamp = System.nanoTime();
        tps = 20.0F;
        adjustTicks = 0.0F;
        reducedHitboxAttackCounter = 0;
        resetTransferredRotations();
        AutoRegressionContext context = AutoRegressionContext.getInstance();
        context.setCdMinecraft(1000L / 12L);
        context.hitContentClear();
        autoMaceController.resetState();
        critEngine.enable();
        critPathWasActive = isCritPath();
        if (critPathWasActive) {
            autoMaceController.disable(MinecraftClient.getInstance().player);
        }
        super.onEnable();
    }

    @Override
    public void onDisable() {
        realclient.module.impl.combat.aura.rotations.RwNeuroAngle.resetState();
        activationTimeMs = 0L;
        timestamp = 0L;
        tps = 20.0F;
        adjustTicks = 0.0F;
        reducedHitboxAttackCounter = 0;
        resetTransferredRotations();
        targetSelector.releaseTarget();
        target = null;
        lastTarget = null;
        attackPerpetrator.getAttackHandler().resetPendingState();
        autoMaceController.disable(MinecraftClient.getInstance().player);
        critEngine.disable();
        critPathWasActive = false;
        AutoRegressionContext.getInstance().hitContentClear();
        lastTarget = null;
        finishRotationOnRelease(MinecraftClient.getInstance());
        super.onDisable();
    }

    @Override
    public void onTick(MinecraftClient client) {
        if (client == null || client.player == null || client.world == null) {
            if (isCritPath()) {
                critEngine.disable();
            } else {
                autoMaceController.disable(client == null ? null : client.player);
                targetSelector.releaseTarget();
            }
            target = null;
            AngleConnection.INSTANCE.restoreVanillaLook();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    private void onPreTick(TickEvent.NEWPre event) {
        MinecraftClient client = event.getClient();
        if (client == null || client.player == null || client.world == null) {
            return;
        }
        if (sessionPlayer != client.player || sessionWorld != client.world) {
            sessionPlayer = client.player;
            sessionWorld = client.world;
            target = null;
            lastTarget = null;
            targetSelector.releaseTarget();
            attackPerpetrator.getAttackHandler().resetPendingState();
            attackPerpetrator.getAttackHandler().resetTriggerTiming();
            autoMaceController.resetState();
            TriggerSprintCoordinator.INSTANCE.reset();
            AngleConnection.INSTANCE.reset();
            timestamp = System.nanoTime();
            tps = 20.0F;
        }
        boolean critPath = isCritPath();
        if (critPath && !critPathWasActive) {
            attackPerpetrator.getAttackHandler().resetPendingState();
            autoMaceController.disable(client.player);
            targetSelector.releaseTarget();
            target = null;
            lastTarget = null;
            AngleConnection.INSTANCE.restoreVanillaLook();
            critEngine.enable();
        } else if (!critPath && critPathWasActive) {
            critEngine.disable();
            autoMaceController.resetState();
            target = null;
            lastTarget = null;
            AngleConnection.INSTANCE.restoreVanillaLook();
        }
        critPathWasActive = critPath;
        if (!critPath) {
            attackPerpetrator.tick();
            autoMaceController.tick(client.player);
        }
    }

    @SubscribeEvent
    private void onPacket(PacketEvent event) {
        if (!isCritPath()) {
            attackPerpetrator.onPacket(event);
        }
        if (!isSyncWithTpsEnabled() || !event.isReceive() || !(event.getPacket() instanceof WorldTimeUpdateS2CPacket)) {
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
        tps = (float) limitDecimals(boundedTPS, 2);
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

        PlayerInput input = event.getInput();
        if (target == null || !target.isAlive()) {
            return;
        }

        boolean inWater = client.player.isTouchingWater() || client.player.isSubmergedInWater();
        if (!isCritPath()) {
            getAttackHandlerRaw().syncShieldState();
        }

        boolean targetFix = moveFix.is("Target follow");
        boolean focusedFixSelected = moveFix.is("Strong");

        StrikerConstructor.NEWAttackPerpetratorConfigurable config = getConfig();
        float targetDistance = client.player.distanceTo(target);
        boolean shouldPrepareAttack = isAttackReady(1)
                && targetDistance <= attackDistance()
                && !inWater;

        if (focusedFixSelected && shouldPrepareAttack) {
            event.setDirectionalLow(false, false, false, false);
        }
        if (!focusedFixSelected && shouldPrepareAttack && sprintReset.is("Легитный")) {
            event.setSprinting(false);
            client.player.setSprinting(false);
        }
        if (target != null
                && isAttackReady(1)
                && client.player.distanceTo(target) <= attackDistance()
                && !client.player.isSwimming()) {
            event.setDirectionalLow(false, false, false, false);
        }
        if (!focusedFixSelected && !targetFix) {
            PlayerInput patchedInput = event.getInput();
            event.setInput(new PlayerInput(
                    input.forward(),
                    input.backward(),
                    input.left(),
                    input.right(),
                    input.jump(),
                    input.sneak(),
                    patchedInput.sprint()
            ));
        }
        if (focusedFixSelected && shouldPrepareAttack) {
            event.setDirectionalLow(false, false, false, false);
        }

        boolean w = client.options.forwardKey.isPressed();
        boolean s = client.options.backKey.isPressed();
        boolean a = client.options.leftKey.isPressed();
        boolean d = client.options.rightKey.isPressed();

        // Target-follow heading correction must work in water too (swim movement is steered
        // by the same input axes); returning early here left strafing relative to the camera
        // yaw while the aura aimed at the target, which felt completely broken while swimming.
        if (targetFix && (w || s || a || d)) {
            // Movement is turned by the silent aura yaw (move correction), so the keys are picked relative to it.
            followTargetHeading(event, client, target, AngleConnection.INSTANCE.getRotation().getYaw());
        }
    }

    @SubscribeEvent
    private void onRotationUpdate(RotationUpdateEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!isEnabled() || client.player == null || client.world == null) {
            return;
        }
        if (!isCritPath() && RealClientIntegration.isCombatActionBlocked()) {
            autoMaceController.requestRestore(client.player, 0);
            targetSelector.releaseTarget();
            target = null;
            lastTarget = null;
            AngleConnection.INSTANCE.startReturning();
            return;
        }
        if (!isCritPath() && BaritoneMovementHelper.isBaritoneActive(client.player)) {
            autoMaceController.requestRestore(client.player, 0);
            targetSelector.releaseTarget();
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
            syncTransferredRotationState();
            autoMaceController.updateFallState(client.player);
            target = updateTarget();
            if (target != null) {
                autoMaceController.prepareForDive(client.player, target);
                rotateToTarget(getConfig());
                lastTarget = target;
            } else {
                autoMaceController.requestRestore(client.player, 0);
                if (lastTarget != null) {
                    lastTarget = null;
                    AngleConnection.INSTANCE.startReturning();
                }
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

    public float finalDistance() {
        // Skycore getMaxAimRange: gliding with ElytraTarget searches the whole area.
        MinecraftClient client = MinecraftClient.getInstance();
        ElytraTarget elytraTarget = ElytraTarget.getInstance();
        if (client.player != null && client.player.isGliding() && elytraTarget != null && elytraTarget.enable) {
            return 106.0F;
        }
        if (isCritPath()) {
            return critAttackRange.getFloat() + critExtraRange.getFloat();
        }
        if (mode.is("Legit")) {
            return attackRange.getFloat() + 0.4F;
        }
        return attackRange.getFloat() + lookRange.getFloat();
    }

    public float attackDistance() {
        // Skycore by.attackDistance: AirStuck extra distance wins, then ElytraTarget range while gliding.
        AirStuck airStuck = AirStuck.getInstance();
        if (airStuck != null && airStuck.usesExtraAttackDistance()) {
            return (float) airStuck.extraAttackDistance();
        }
        MinecraftClient client = MinecraftClient.getInstance();
        ElytraTarget elytraTarget = ElytraTarget.getInstance();
        if (client.player != null && client.player.isGliding() && elytraTarget != null && elytraTarget.enable) {
            return elytraTarget.attackRange.get().floatValue();
        }
        return isCritPath() ? critAttackRange.getFloat() : attackRange.getFloat();
    }

    public StrikerConstructor.NEWAttackPerpetratorConfigurable getConfig() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (target == null || client.player == null) {
            Box fallbackBox = client.player != null ? client.player.getBoundingBox() : new Box(0, 0, 0, 0, 0, 0);
            return new StrikerConstructor.NEWAttackPerpetratorConfigurable(
                    client.player,
                    MathAngle.cameraAngle(),
                    attackDistance(),
                    attackOptions(),
                    mode,
                    fallbackBox,
                    onlyCriticals.getValue(),
                    tpsSync.getValue(),
                    false,
                    keepSprint.getValue()
            );
        }

        if (isCritPath()) {
            Vec3d aimVector = AuraUtil.findAimVector(
                    client.player.getEyePos(),
                    target,
                    attackDistance(),
                    true,
                    MaceUtil.isHoldingMace());
            Angle angle = aimVector == Vec3d.ZERO
                    ? MathAngle.cameraAngle()
                    : MathAngle.fromVec3d(aimVector);
            return new StrikerConstructor.NEWAttackPerpetratorConfigurable(
                    target,
                    angle,
                    attackDistance(),
                    attackOptions(),
                    mode,
                    target.getBoundingBox(),
                    critOnlyCriticals.getValue(),
                    false,
                    false,
                    false
            );
        }

        float aimDistance = autoMaceController.isDiveAimActive(client.player, target)
                ? autoMaceController.getAimDistance(client.player, target)
                : attackDistance();
        boolean spookyAnka = false;
        Pair<Vec3d, Box> point = pointFinder.computeVector(target, aimDistance,
                AngleConnection.INSTANCE.getRotation(), getSmoothMode().randomValue(),
                wallsIgnored());
        Vec3d computedPoint = point.getLeft();
        Box box = adjustAttackBox(point.getRight());
        if (computedPoint == null) {
            computedPoint = target.getEyePos();
        }
        if (box == null) {
            box = target.getBoundingBox();
        }

        if (!spookyAnka && client.player.isGliding() && target.isGliding()) {
            Vec3d targetVelocity = target.getVelocity();
            double targetSpeed = targetVelocity.horizontalLength();
            ElytraTarget elytraTarget = ElytraTarget.getInstance();
            boolean useElytraPredict = elytraTarget != null && elytraTarget.enable;
            if (targetSpeed > 0.35D || useElytraPredict) {
                Vec3d predictedPos = useElytraPredict
                        ? elytraTarget.predict(target, target.getEntityPos())
                        : target.getEntityPos();
                if (predictedPos == null) predictedPos = target.getEntityPos();
                computedPoint = predictedPos.add(0.0D, target.getHeight() / 2.0D, 0.0D);
                box = adjustAttackBox(new Box(
                        predictedPos.x - target.getWidth() / 2.0D,
                        predictedPos.y,
                        predictedPos.z - target.getWidth() / 2.0D,
                        predictedPos.x + target.getWidth() / 2.0D,
                        predictedPos.y + target.getHeight(),
                        predictedPos.z + target.getWidth() / 2.0D
                ));
            }
        }

        Angle angle = MathAngle.fromVec3d(computedPoint.subtract(client.player.getEyePos()));
        if (!isCritPath()) {
            var predictedMacePitch = autoMaceController.predictImpactPitch(client.player, target);
            if (predictedMacePitch.isPresent()) {
                angle = new Angle(angle.getYaw(), predictedMacePitch.get());
            }
        }
        boolean bothGliding = client.player.isGliding() && target.isGliding();
        float configuredRayRange = resolveSpookyAnkaRayRange(attackDistance(), spookyAnka, bothGliding);
        return new StrikerConstructor.NEWAttackPerpetratorConfigurable(
                target, angle, configuredRayRange, attackOptions(), mode, box,
                onlyCriticals.getValue(), tpsSync.getValue(), false, keepSprint.getValue());
    }

    public AngleConfig getRotationConfig() {
        if (mode.is("Legit")) {
            return new AngleConfig(getSmoothMode(), true, false);
        }
        return new AngleConfig(getSmoothMode(), true,
                isCritPath() ? false : moveFix.is("Lite"));
    }

    public RotateConstructor getSmoothMode() {
        return switch (mode.getValue()) {
            case "Grim" -> cachedGrimAngle;
            case "Noise" -> cachedNoiseAngle;
            case "Neuro" -> cachedNeuroAngle;
            case "RW2" -> cachedRw2Angle;
            case "RW Neuro" -> cachedRwNeuroAngle;
            case "Smooth" -> cachedSmoothAngle;
            case "Snap" -> cachedSnapAngle;
            default -> cachedGrimAngle; // a mode removed from the list (old config, e.g. Matrix)
        };
    }

    /** Target follow: W walks to the target, S away from it, A/D circle around it (see TargetFollow). */
    private void followTargetHeading(InputEvent event, MinecraftClient client, LivingEntity followed, float moveYaw) {
        var in = event.getInput();
        float forwardAxis = (in.forward() ? 1.0F : 0.0F) - (in.backward() ? 1.0F : 0.0F);
        float leftAxis = (in.left() ? 1.0F : 0.0F) - (in.right() ? 1.0F : 0.0F);
        if (forwardAxis == 0.0F && leftAxis == 0.0F) {
            return;
        }
        Vec3d self = client.player.getEntityPos();
        Vec3d center = followed.getBoundingBox().getCenter();
        double dx = center.x - self.x;
        double dz = center.z - self.z;
        if (dx * dx + dz * dz < 0.04) {
            return; // inside the target: the direction is undefined, keep the player's own keys
        }
        boolean[] keys = realclient.module.impl.combat.aura.TargetFollow.keys(
                realclient.module.impl.combat.aura.TargetFollow.heading(dx, dz, forwardAxis, leftAxis), moveYaw);
        event.setDirectionalLow(keys[0], keys[1], keys[2], keys[3]);
    }

    public boolean shouldCancelInteractItem(Hand hand) {
        if (shouldCancelUseInteractions()) {
            return true;
        }
        if (isCritPath()) return false;
        StrikeManager attackHandler = getAttackHandler();
        return attackHandler != null && attackHandler.shouldCancelShieldUse(hand);
    }

    public boolean shouldSuppressAirUsePacket(Hand hand) {
        return shouldCancelInteractItem(hand);
    }

    public boolean shouldCancelInteractBlock() {
        if (shouldCancelUseInteractions()) {
            return true;
        }
        if (isCritPath()) return false;
        StrikeManager attackHandler = getAttackHandler();
        return attackHandler != null && attackHandler.shouldCancelUseItemOn();
    }

    public boolean shouldSuppressBlockUsePacket() {
        return shouldCancelInteractBlock();
    }

    public boolean shouldCancelEntityInteraction() {
        if (shouldCancelUseInteractions()) {
            return true;
        }
        if (isCritPath()) return false;
        StrikeManager attackHandler = getAttackHandler();
        return attackHandler != null && attackHandler.shouldCancelEntityInteraction();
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
        return !isCritPath() && tpsSync.getValue();
    }

    public StrikeManager getAttackHandler() {
        return isEnabled() ? attackPerpetrator.getAttackHandler() : null;
    }

    public StrikeManager getAttackHandlerRaw() {
        return attackPerpetrator.getAttackHandler();
    }

    public boolean isCritPath() {
        return mode.is("FunTime");
    }

    public boolean isAttackReady(int ticks) {
        return isCritPath()
                ? critEngine.isRotationReady()
                : attackPerpetrator.getAttackHandler().canAttack(getConfig(), ticks);
    }

    public boolean wasAuraAttackWithin(long milliseconds) {
        return isCritPath()
                ? critEngine.attackedWithin(milliseconds)
                : !attackPerpetrator.getAttackHandler().getAttackTimer().finished(milliseconds);
    }

    public int getAuraAttackCount() {
        return isCritPath()
                ? critEngine.getAttackCount()
                : attackPerpetrator.getAttackHandler().getCount();
    }

    public void updateDeltaWillLand(boolean willLand) {
        if (isEnabled() && isCritPath()) {
            critEngine.setWillLand(willLand);
        }
    }

    public void tickCritPlayerHandlers() {
        if (isEnabled() && isCritPath()) {
            critEngine.playerTick();
        }
    }

    public void applyCritInput(realclient.event.player.EventInput event) {
        if (isEnabled() && isCritPath()) {
            critEngine.applyInput(event, critMoveFix.is("Strong"));
        }
    }

    public void tickCritGlobalCounter() {
        if (isEnabled() && isCritPath()) {
            critEngine.globalTick();
        }
    }

    public boolean hasQueuedAttack() {
        return false;
    }

    public void flushQueuedAttack() {

    }

    public ModeSetting getMode() {
        return mode;
    }

    public NumberSetting getTimeOnTick() {
        return timeOnTick;
    }

    public NumberSetting getSpeedValue() {
        return speedValue;
    }

    public NumberSetting getLegitSpeed() {
        return legitSpeed;
    }

    public NumberSetting getAimAssistSpeed() {
        return aimAssistSpeed;
    }

    public NumberSetting getAimAssistSmoothness() {
        return aimAssistSmoothness;
    }

    public NumberSetting getRange() {
        return attackRange;
    }

    public boolean wallsIgnored() {
        return wallBypass.getValue();
    }

    public NumberSetting getLookRange() {
        return lookRange;
    }

    public MultiModeSetting getTargets() {
        return targetType;
    }

    public ModeSetting getTargetPriority() {
        return targetPriority;
    }

    public MultiBooleanSetting getOptions() {
        return attackChecks;
    }

    public ModeSetting getMoveFix() {
        return moveFix;
    }

    public BooleanSetting getOnlyCrits() {
        return onlyCriticals;
    }

    public BooleanSetting getOnlyCriticals() {
        return onlyCriticals;
    }

    public BooleanSetting getSmartCrits() {
        return smartCriticals;
    }

    public BooleanSetting getSmartCriticals() {
        return smartCriticals;
    }

    public boolean isLegitMode() {
        return mode.is("Legit");
    }

    public boolean isLegitPitchCorrecting() {
        return legitPitchCorrecting.getValue();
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

    private LivingEntity updateTarget() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) {
            targetSelector.releaseTarget();
            return null;
        }
        ElytraTarget elytraTarget = ElytraTarget.getInstance();
        if (elytraTarget != null && elytraTarget.enable && client.player != null && client.player.isGliding()) {
            return findSkycoreTarget(client);
        }
        TargetFinder.NEWEntityFilter filter = new TargetFinder.NEWEntityFilter(targetType.getValue(), true);
        java.util.function.Predicate<LivingEntity> targetFilter = entity -> filter.isValid(entity) && !isIgnoredNaked(entity);
        if (autoMaceController.canStartDiveTargeting(client.player, client.world.getEntities(), targetFilter)) {
            targetSelector.searchTargetsDynamic(
                    client.world.getEntities(), 360.0F, wallsIgnored(),
                    targetFilter.and(entity -> autoMaceController.isValidDiveTarget(entity, client.player)),
                    entity -> autoMaceController.getAimDistance(client.player, entity));
        } else {
            targetSelector.searchTargets(client.world.getEntities(), finalDistance(), 360.0F, wallsIgnored(), targetFilter);
        }
        targetSelector.validateTarget(targetFilter);
        return targetSelector.getCurrentTarget();
    }

    /** Skycore by.findSkycoreTarget: target search used while gliding with ElytraTarget enabled (range 106). */
    private LivingEntity findSkycoreTarget(MinecraftClient client) {
        if (client.world == null || client.player == null) return null;
        TargetFinder.NEWEntityFilter filter = new TargetFinder.NEWEntityFilter(targetType.getValue(), true);
        java.util.List<LivingEntity> candidates = new java.util.ArrayList<>();
        for (net.minecraft.entity.Entity entity : client.world.getEntities()) {
            if (!(entity instanceof LivingEntity living) || living == client.player) continue;
            if (!living.isAlive()) continue;
            if (client.player.distanceTo(living) > 106.0F) continue;
            if (living instanceof PlayerEntity player) {
                if (AntiBot.shouldIgnore(player) || RealClientIntegration.isBot(player)) {
                    continue;
                }
                boolean friend = RealClientIntegration.isFriend(player);
                if (friend) {
                    if (!targetType.getValue().contains("Friends")) continue;
                } else if (living.getArmor() == 0) {
                    if (isIgnoredNaked(living)) continue;
                } else if (!targetType.getValue().contains("Players")) {
                    continue;
                }
            } else {
                if (!(living instanceof net.minecraft.entity.mob.MobEntity)) continue;
                if (!targetType.getValue().contains("Mobs") && !targetType.getValue().contains("Animals")) continue;
            }
            candidates.add(living);
        }
        if (candidates.isEmpty()) return null;
        for (LivingEntity candidate : candidates) {
            if (filter.isValid(candidate) && !isIgnoredNaked(candidate)) {
                return candidate;
            }
        }
        java.util.Comparator<LivingEntity> comparator =
                java.util.Comparator.comparing((LivingEntity e) -> e != target);
        String priority = targetPriority.getValue();
        if ("Distance".equals(priority)) {
            comparator = comparator.thenComparingDouble(e -> client.player.distanceTo(e));
        } else if ("Armor".equals(priority)) {
            comparator = comparator.thenComparingDouble(e -> e.getArmor());
        } else if ("Health".equals(priority)) {
            comparator = comparator.thenComparingDouble(e -> e.getHealth());
        } else {
            comparator = comparator.thenComparingDouble(e -> e.getArmor())
                    .thenComparingDouble(e -> e.getHealth())
                    .thenComparingDouble(e -> client.player.distanceTo(e));
        }
        comparator = comparator.thenComparingInt(e -> e.getId());
        return candidates.stream().min(comparator).orElse(null);
    }

    public boolean isAutoMaceActionPending() {
        return autoMaceController.isActionPending();
    }

    public boolean isAutoMaceDivePrepared(int predictionTicks) {
        return autoMaceController.isDivePrepared(MinecraftClient.getInstance().player, target, predictionTicks);
    }

    public boolean isAutoMaceSmashReady(int predictionTicks) {
        return autoMaceController.isSmashReady(MinecraftClient.getInstance().player, target, predictionTicks);
    }

    public void onAuraAttackIssued() {
        autoMaceController.onAttackIssued(MinecraftClient.getInstance().player, target);
    }

    private boolean isIgnoredNaked(LivingEntity entity) {
        return ignoreNaked.getValue()
                && entity instanceof PlayerEntity
                && EquipmentUtil.armor(entity).stream().allMatch(stack -> stack.isEmpty());
    }

    private Set<String> attackOptions() {
        Set<String> selected = new LinkedHashSet<>();
        if (breakShield.getValue()) selected.add("Break Shield");
        if (unpressShield.getValue()) selected.add("Release Shield");
        if (noHitEatingOffhand.getValue()) selected.add("Pause While Using");
        return selected;
    }
    private void finishRotationOnRelease(MinecraftClient client) {
        AngleConnection controller = AngleConnection.INSTANCE;

        controller.startReturning();
    }
    private void rotateToTarget(StrikerConstructor.NEWAttackPerpetratorConfigurable config) {
        AngleConnection controller = AngleConnection.INSTANCE;
        Angle.NEWVecRotation rotation = new Angle.NEWVecRotation(config.getAngle(), config.getAngle().toVector());
        controller.rotateTo(rotation, target, 1, getRotationConfig(), TaskPriority.HIGH_IMPORTANCE_1, this);
    }

    private void syncTransferredRotationState() {
        String selected = "";
        if (!selected.equals(activeTransferredRotationMode)) {
            resetTransferredRotations();
            activeTransferredRotationMode = selected;
        }
    }

    private void resetTransferredRotations() {
        activeTransferredRotationMode = "";
    }

    static float resolveSpookyAnkaRayRange(float attackRange, boolean spookyAnka, boolean bothGliding) {
        return spookyAnka && !bothGliding ? attackRange + 0.25F : attackRange;
    }

    private void performAuraAttack(StrikerConstructor.NEWAttackPerpetratorConfigurable config) {
        StrikeManager attackHandler = attackPerpetrator.getAttackHandler();
        MinecraftClient client = MinecraftClient.getInstance();
        int before = attackHandler.getCount();
        attackPerpetrator.performAttack(config);
        int performed = attackHandler.getCount() - before;
        if (performed > 0) {
            reducedHitboxAttackCounter += performed;
        }
    }

    private Box adjustAttackBox(Box box) {
        if (box == null || !shouldUseReducedHitbox()) {
            return box;
        }
        Vec3d center = box.getCenter();
        double halfX = Math.max(box.getLengthX() * 0.4, 0.01);
        double halfZ = Math.max(box.getLengthZ() * 0.4, 0.01);
        return new Box(center.x - halfX, box.minY, center.z - halfZ, center.x + halfX, box.maxY, center.z + halfZ);
    }

    private boolean shouldUseReducedHitbox() {
        return reducedHitboxAttackCounter % 4 < 2;
    }

    private double limitDecimals(double value, int decimalPlaces) {
        return Math.round(value * Math.pow(10, decimalPlaces)) / Math.pow(10, decimalPlaces);
    }
}
