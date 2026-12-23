package realclient.module.impl.combat.newreleon;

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
import realclient.module.impl.combat.newreleon.event.annotation.NEWSubscribeEvent;
import realclient.module.impl.combat.newreleon.event.impl.NEWInputEvent;
import realclient.module.impl.combat.newreleon.event.impl.NEWPacketEvent;
import realclient.module.impl.combat.newreleon.event.impl.NEWRotationUpdateEvent;
import realclient.module.impl.combat.newreleon.event.impl.NEWTickEvent;
import realclient.module.impl.combat.newreleon.event.types.NEWEventPhase;
import realclient.module.impl.combat.newreleon.event.types.NEWEventPriority;
import realclient.module.impl.combat.newreleon.NEWModule;
import realclient.module.api.Category;
import realclient.module.impl.combat.newreleon.aura.NEWAngle;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConfig;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConnection;
import realclient.module.impl.combat.newreleon.aura.NEWMathAngle;
import realclient.module.impl.combat.newreleon.aura.attack.NEWStrikeManager;
import realclient.module.impl.combat.newreleon.aura.attack.NEWStrikerConstructor;
import realclient.module.impl.combat.newreleon.aura.deltacrit.DeltaAuraUtil;
import realclient.module.impl.combat.newreleon.aura.deltacrit.DeltaCritEngine;
import realclient.module.impl.combat.newreleon.aura.deltacrit.DeltaMaceUtil;
import realclient.module.impl.combat.newreleon.aura.context.NEWAutoRegressionContext;
import realclient.module.impl.combat.newreleon.aura.impl.NEWLinearConstructor;
import realclient.module.impl.combat.newreleon.aura.impl.NEWRotateConstructor;
import realclient.module.impl.combat.newreleon.aura.rotations.NEWGrimAngle;
import realclient.module.impl.combat.newreleon.aura.rotations.NEWNeuroAngle;
import realclient.module.impl.combat.newreleon.aura.rotations.NEWNoiseAngle;
import realclient.module.impl.combat.newreleon.aura.target.NEWMultiPoint;
import realclient.module.impl.combat.newreleon.aura.target.NEWTargetFinder;
import realclient.module.impl.combat.newreleon.aura.util.NEWTaskPriority;
import realclient.module.impl.combat.ElytraTarget;
import realclient.module.impl.combat.newreleon.setting.NEWBooleanSetting;
import realclient.module.impl.combat.newreleon.setting.NEWModeSetting;
import realclient.module.impl.combat.newreleon.setting.NEWMultiModeSetting;
import realclient.module.impl.combat.newreleon.setting.NEWNumberSetting;
import realclient.module.impl.combat.newreleon.NEWBaritoneMovementHelper;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import ru.zov.implement.features.modules.combat.killaura.util.EquipmentUtil;

import java.util.LinkedHashSet;
import java.util.Set;

public class NEWAttackAura extends NEWModule {
    private static NEWAttackAura instance;
    public static LivingEntity target;

    private final NEWTargetFinder targetSelector = new NEWTargetFinder();
    private final NEWMultiPoint pointFinder = new NEWMultiPoint();
    private final NEWStrikerConstructor attackPerpetrator = new NEWStrikerConstructor();
    private final NEWAutoMaceController autoMaceController = new NEWAutoMaceController(this, pointFinder);
    private final DeltaCritEngine deltaCritEngine = new DeltaCritEngine(this);

    // Cached rotation instances: Neuro/Snap keep per-mode state between ticks.
    private final NEWRotateConstructor cachedGrimAngle = new NEWGrimAngle();
    private final NEWRotateConstructor cachedNoiseAngle = new NEWNoiseAngle();
    private final NEWRotateConstructor cachedSmoothAngle =
            new realclient.module.impl.combat.newreleon.aura.rotations.NEWSmoothAngle();
    private final NEWRotateConstructor cachedRwNeuroAngle =
            new realclient.module.impl.combat.newreleon.aura.rotations.NEWRwNeuroAngle();
    private final NEWNeuroAngle cachedNeuroAngle = new NEWNeuroAngle(this);
    private final NEWRotateConstructor cachedRw2Angle =
            new realclient.module.impl.combat.newreleon.aura.rotations.NEWReallyWorldAngle();
    private final NEWRotateConstructor cachedSnapAngle =
            new realclient.module.impl.combat.newreleon.aura.rotations.NEWSnapAngle(() -> this.snapSpeed.getValue());

    // Angle ElytraTarget2 drove this tick; the aura's attack config must use it
    // (ExoWare: the shared ROTATION state is the single source for raycast + packet).
    private NEWAngle elytraHandledAngle;
    private LivingEntity elytraHandledTarget;

    public final NEWModeSetting mode = register(new NEWModeSetting(
            "Режим",
            "Режим ротации ауры.",
            "Grim",
            "Grim", "RW Neuro", "Smooth", "Noise", "Neuro", "RW2", "Snap"
    ));
    public final NEWBooleanSetting wallBypass = register(new NEWBooleanSetting("Бить сквозь стены (RW)",
            "Цели за блоками и двойной удар. Лучше всего с режимом RW Neuro.", false));
    public final NEWNumberSetting timeOnTick = register(new NEWNumberSetting("Удержание Snap", "Время удержания цели после удара.", 50.0, 1.0, 300.0, 1.0));
    public final NEWNumberSetting speedValue = register(new NEWNumberSetting("Скорость Snap", "Скорость входа и возврата Snap.", 50.0, 15.0, 180.0, 1.0));
    public final NEWNumberSetting legitSpeed = register(new NEWNumberSetting("Скорость Legit", "Скорость легитного наведения.", 15.0, 5.0, 100.0, 5.0));
    public final NEWNumberSetting aimAssistSpeed = register(new NEWNumberSetting("Скорость AimAssist", "Скорость ротации AimAssist.", 14.0, 0.5, 20.0, 0.1));
    public final NEWNumberSetting aimAssistSmoothness = register(new NEWNumberSetting("Плавность AimAssist", "Сглаживание ротации AimAssist.", 6.0, 1.0, 10.0, 0.1));
    public final NEWNumberSetting snapSpeed = register(new NEWNumberSetting("Скорость снапов", "Окно снапа в миллисекундах.", 150.0, 50.0, 300.0, 50.0));
    public final NEWNumberSetting neuroPoints = register(new NEWNumberSetting("Кол-во точек", "Точки паттерна наведения Neuro.", 100.0, 10.0, 1000.0, 10.0));
    public final NEWModeSetting neuroPattern = register(new NEWModeSetting("Фигура наведения", "Форма паттерна наведения Neuro.", "Облако", "Облако", "Круг", "Овал", "Ромб", "Восьмёрка", "Спираль"));
    public final NEWNumberSetting neuroAimTicks = register(new NEWNumberSetting("Тиков на наведение", "Период обновления точки Neuro в тиках.", 1.0, 1.0, 10.0, 1.0));
    public final NEWNumberSetting neuroPatrolMin = register(new NEWNumberSetting("Время точки мин (мс)", "Минимальное время между точками Neuro.", 300.0, 50.0, 2000.0, 10.0));
    public final NEWNumberSetting neuroPatrolMax = register(new NEWNumberSetting("Время точки макс (мс)", "Максимальное время между точками Neuro.", 800.0, 50.0, 2000.0, 10.0));
    public final NEWNumberSetting neuroYawJitterSpeed = register(new NEWNumberSetting("Джитер yaw скорость", "Скорость джитера yaw в Neuro.", 1.0, 0.0, 3.0, 0.05));
    public final NEWNumberSetting neuroYawJitterAmount = register(new NEWNumberSetting("Джитер yaw сила", "Сила джитера yaw в Neuro.", 1.0, 0.0, 3.0, 0.05));
    public final NEWNumberSetting neuroPitchJitterSpeed = register(new NEWNumberSetting("Джитер pitch скорость", "Скорость джитера pitch в Neuro.", 1.0, 0.0, 3.0, 0.05));
    public final NEWNumberSetting neuroPitchJitterAmount = register(new NEWNumberSetting("Джитер pitch сила", "Сила джитера pitch в Neuro.", 1.0, 0.0, 3.0, 0.05));
    public final NEWNumberSetting neuroSeqLength = register(new NEWNumberSetting("Длина движения", "Длина последовательности движения Neuro.", 24.0, 1.0, 96.0, 1.0));
    public final NEWBooleanSetting neuroDeterministic = register(new NEWBooleanSetting("Повтор движений", "Детерминированные движения Neuro.", false));
    public final NEWNumberSetting attackRange = register(new NEWNumberSetting("Дистанция удара", "Максимальная дистанция удара.", 3.0, 2.5, 6.0, 0.1));
    public final NEWNumberSetting lookRange = register(new NEWNumberSetting("Дистанция поиска", "Дополнительная дистанция поиска цели.", 1.5, 0.5, 10.0, 0.1));
    public final NEWMultiModeSetting targetType = register(new NEWMultiModeSetting("Цели", "Фильтр типов целей.", new String[]{"Players", "Friends", "Mobs", "Animals", "Invisible", "Armor Stands"}, "Players"));
    public final NEWModeSetting targetPriority = register(new NEWModeSetting("Приоритет", "Приоритет сортировки целей.", "Distance", "Distance", "Health", "Armor", "FOV", "Combined"));
    public final NEWModeSetting moveFix = register(new NEWModeSetting("Коррекция движения", "Lite: без коррекции, Strong: сильная, Target follow: W — к цели, S — от цели, A/D — вокруг цели.", "Lite", "Lite", "Strong", "Target follow"));
    public final NEWModeSetting deltaMoveFix = register(new NEWModeSetting(
            "Коррекция движения", "Режим коррекции движения для FunTime.", "Lite", "Lite", "Strong"));
    public final NEWBooleanSetting autoMace = register(new NEWBooleanSetting("AutoMace", "Подготавливает булаву над целью и возвращает предыдущий слот.", true));
    public final NEWNumberSetting autoMaceHeight = register(new NEWNumberSetting("Высота AutoMace", "Минимальная высота для подготовки булавы.", 2.0, 0.5, 6.0, 0.1));
    public final NEWBooleanSetting onlyWeapon = new NEWBooleanSetting("Только с оружием", "Атаковать только с мечом или топором.", false);
    public final NEWBooleanSetting noHitEatingOffhand = new NEWBooleanSetting("Не бить если ешь", "Не атаковать во время использования еды или другого предмета.", true);
    public final NEWBooleanSetting noHitInGuis = new NEWBooleanSetting("Не бить в гуишках", "Не атаковать в серверных контейнерах.", false);
    public final NEWBooleanSetting breakShield = new NEWBooleanSetting("Пробивать щит", "Пробивать активный щит топором.", false);
    public final NEWBooleanSetting unpressShield = new NEWBooleanSetting("Отжимать щит", "Отпускать свой щит перед ударом.", false);
    public final MultiBooleanSetting attackChecks = register(new MultiBooleanSetting(
            "Проверки до удара",
            onlyWeapon, noHitEatingOffhand,
            noHitInGuis, breakShield, unpressShield));
    public final NEWBooleanSetting onlyCriticals = new NEWBooleanSetting("Только критами", "Атаковать только критическими ударами.", true);
    public final NEWBooleanSetting smartCriticals = new NEWBooleanSetting("Умные криты", "Форсировать умные криты только во время прыжка.", false);
    public final NEWBooleanSetting elytraNoCrits = new NEWBooleanSetting("Без критов на элитрах", "На элитрах не ждать крит-окно и бить сразу по кулдауну.", true);
    public final NEWBooleanSetting keepSprint = new NEWBooleanSetting("Сохранять спринт когда возможно", "Не сбрасывать спринт, когда удар допускает это.", false);
    /** How sprint is dropped before a hit: quick-style legit (key release a tick early), dimasik-style packet, or never. */
    public final NEWModeSetting sprintReset = register(new NEWModeSetting(
            "Сброс спринта", "Как сбрасывать спринт перед ударом.",
            "Легитный", "Легитный", "Пакетный", "Нет"));
    public final NEWBooleanSetting ignoreNaked = new NEWBooleanSetting("Игнорировать голых", "Не выбирать игроков без брони.", false);
    public final NEWBooleanSetting tpsSync = new NEWBooleanSetting("Синхронизация с TPS", "Синхронизировать задержку атаки с TPS сервера.", false);
    public final MultiBooleanSetting advanced = register(new MultiBooleanSetting(
            "Дополнительно",
            onlyCriticals, smartCriticals, elytraNoCrits, keepSprint,
            ignoreNaked, tpsSync));
    public final NEWBooleanSetting legitPitchCorrecting = register(new NEWBooleanSetting("Вертикаль Legit", "Наводиться по вертикали в режиме Legit.", false));
    public final NEWNumberSetting deltaExtraRange = register(new NEWNumberSetting(
            "Дополнительная дистанция", "Дополнительная дистанция поиска.",
            0.5, 0.1, 3.0, 0.1));
    public final NEWMultiModeSetting deltaTargetType = register(new NEWMultiModeSetting(
            "Цели", "Типы сущностей для атаки.",
            new String[]{"Players", "Friends", "Mobs", "Animals", "Naked Players"},
            "Players", "Naked Players"));
    public final NEWBooleanSetting deltaOnlyCriticals = register(new NEWBooleanSetting(
            "Только критические удары", "Показывает настройку адаптивных ударов.", true));
    public final NEWBooleanSetting deltaBlockUsingItem = register(new NEWBooleanSetting(
            "Не бить при использовании предмета", "Блокировка удара во время использования предмета.", true));
    public final NEWBooleanSetting deltaBlockBehindWalls = register(new NEWBooleanSetting(
            "Не бить за стеной", "Запрещает удар, если между игроком и целью есть стена.", true));
    public final NEWNumberSetting deltaAttackRange = register(new NEWNumberSetting(
            "Дистанция атаки", "Максимальная дистанция атаки.",
            3.0, 0.1, 6.0, 0.1));
    public final NEWModeSetting deltaTargetPriority = register(new NEWModeSetting(
            "Приоритет", "Порядок выбора цели.",
            "Aim", "Aim", "Distance", "Health"));
    public final NEWBooleanSetting deltaAdaptiveHits = register(new NEWBooleanSetting(
            "Адаптивные удары", "Наземный fallback для критического удара.", true));
    public final NEWBooleanSetting deltaSmartSprint = register(new NEWBooleanSetting(
            "Умный спринт", "Управление спринтом перед ударом.", false));
    public final NEWBooleanSetting deltaBlockContainers = register(new NEWBooleanSetting(
            "Не бить в контейнерах", "Блокировка атаки при открытом контейнере.", true));
    public final NEWBooleanSetting deltaBreakShield = register(new NEWBooleanSetting(
            "Пробитие щита", "Переключение на топор для пробития щита.", true));
    public final NEWBooleanSetting deltaMaceHelper = register(new NEWBooleanSetting(
            "Mace Helper", "Включает контур ударов булавой.", false));
    public final NEWBooleanSetting deltaAutoMace = register(new NEWBooleanSetting(
            "AutoMace", "Автоматическое переключение булавы.", false));
    public final NEWBooleanSetting deltaMaceDamageBoost = register(new NEWBooleanSetting(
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
    private boolean deltaPathWasActive;
    /** Player/world the combat state belongs to; a bot switch or respawn starts clean. */
    private Object sessionPlayer;
    private Object sessionWorld;

    public NEWAttackAura() {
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
        autoMace.visibleWhen(() -> !isDeltaCritPath());
        autoMaceHeight.visibleWhen(() -> !isDeltaCritPath() && autoMace.getValue());
        attackRange.visibleWhen(() -> !isDeltaCritPath());
        lookRange.visibleWhen(() -> !isDeltaCritPath());
        moveFix.visibleWhen(() -> !isDeltaCritPath());
        targetType.visibleWhen(() -> !isDeltaCritPath());
        targetPriority.visibleWhen(() -> !isDeltaCritPath());
        onlyWeapon.visibleWhen(() -> !isDeltaCritPath());
        noHitEatingOffhand.visibleWhen(() -> !isDeltaCritPath());
        noHitInGuis.visibleWhen(() -> !isDeltaCritPath());
        breakShield.visibleWhen(() -> !isDeltaCritPath());
        unpressShield.visibleWhen(() -> !isDeltaCritPath());
        onlyCriticals.visibleWhen(() -> !isDeltaCritPath());
        elytraNoCrits.visibleWhen(() -> !isDeltaCritPath());
        smartCriticals.visibleWhen(() -> !isDeltaCritPath());
        keepSprint.visibleWhen(() -> !isDeltaCritPath());
        sprintReset.visibleWhen(() -> !isDeltaCritPath());
        ignoreNaked.visibleWhen(() -> !isDeltaCritPath());
        tpsSync.visibleWhen(() -> !isDeltaCritPath());
        deltaMoveFix.visibleWhen(this::isDeltaCritPath);
        deltaAttackRange.visibleWhen(this::isDeltaCritPath);
        deltaExtraRange.visibleWhen(this::isDeltaCritPath);
        deltaTargetType.visibleWhen(this::isDeltaCritPath);
        deltaOnlyCriticals.visibleWhen(this::isDeltaCritPath);
        deltaBlockUsingItem.visibleWhen(this::isDeltaCritPath);
        deltaBlockBehindWalls.visibleWhen(this::isDeltaCritPath);
        deltaTargetPriority.visibleWhen(this::isDeltaCritPath);
        deltaAdaptiveHits.visibleWhen(() -> isDeltaCritPath() && deltaOnlyCriticals.getValue());
        deltaSmartSprint.visibleWhen(this::isDeltaCritPath);
        deltaBlockContainers.visibleWhen(this::isDeltaCritPath);
        deltaBreakShield.visibleWhen(this::isDeltaCritPath);
        deltaMaceHelper.visibleWhen(this::isDeltaCritPath);
        deltaAutoMace.visibleWhen(() -> isDeltaCritPath() && deltaMaceHelper.getValue());
        deltaMaceDamageBoost.visibleWhen(() -> isDeltaCritPath() && deltaMaceHelper.getValue());
        instance = this;
    }

    public static NEWAttackAura getInstance() {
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
        boolean previousDeltaPort = settings.entrySet().stream()
                .anyMatch(entry -> entry.getKey().startsWith("Delta "));

        migrateNumber(settings, "Дополнительная дистанция", "Delta дополнительная дистанция", deltaExtraRange);
        migrateNumber(settings, "Дистанция атаки", "Delta дистанция атаки", deltaAttackRange);
        migrateMode(settings, "Приоритет#2", "Delta приоритет", deltaTargetPriority);
        migrateBoolean(settings, "Адаптивные удары", "Delta адаптивные удары", deltaAdaptiveHits);
        migrateBoolean(settings, "Умный спринт", "Delta умный спринт", deltaSmartSprint);
        migrateBoolean(settings, "Не бить в контейнерах", "Delta не бить в контейнерах", deltaBlockContainers);
        migrateBoolean(settings, "Пробитие щита", "Delta пробитие щита", deltaBreakShield);
        migrateBoolean(settings, "Mace Helper", "Delta Mace Helper", deltaMaceHelper);
        migrateBoolean(settings, "AutoMace#2", "Delta AutoMace", deltaAutoMace);
        migrateBoolean(settings, "Усиление булавы", "Delta усиление булавы", deltaMaceDamageBoost);

        if (previousDeltaPort) {
            if (!settings.has("Коррекция движения#2")) {
                setMode(deltaMoveFix, moveFix.is("Strong") ? "Strong" : "Lite");
            }
            if (!settings.has("Цели#2")) {
                for (String mode : new String[]{"Players", "Friends", "Mobs", "Animals"}) {
                    deltaTargetType.setSelected(mode, targetType.isSelected(mode));
                }
                deltaTargetType.setSelected("Naked Players", !ignoreNaked.getValue());
            }
            if (!settings.has("Только критические удары")) {
                deltaOnlyCriticals.set(onlyCriticals.getValue());
            }
            if (!settings.has("Не бить при использовании предмета")) {
                deltaBlockUsingItem.set(noHitEatingOffhand.getValue());
            }
            if (!settings.has("Не бить за стеной")) {
                deltaBlockBehindWalls.set(true);
            }
        }
    }

    private static void migrateNumber(JsonObject settings, String currentKey, String legacyKey,
                                      NEWNumberSetting targetSetting) {
        if (!settings.has(currentKey) && settings.has(legacyKey)) {
            targetSetting.setValue(settings.get(legacyKey).getAsDouble());
        }
    }

    private static void migrateBoolean(JsonObject settings, String currentKey, String legacyKey,
                                       NEWBooleanSetting targetSetting) {
        if (!settings.has(currentKey) && settings.has(legacyKey)) {
            targetSetting.set(settings.get(legacyKey).getAsBoolean());
        }
    }

    private static void migrateMode(JsonObject settings, String currentKey, String legacyKey,
                                    NEWModeSetting targetSetting) {
        if (!settings.has(currentKey) && settings.has(legacyKey)) {
            JsonElement element = settings.get(legacyKey);
            if (element != null && element.isJsonPrimitive()) setMode(targetSetting, element.getAsString());
        }
    }

    private static void setMode(NEWModeSetting setting, String value) {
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
        realclient.module.impl.combat.newreleon.aura.rotations.NEWRwNeuroAngle.resetState();
        activationTimeMs = System.currentTimeMillis();
        timestamp = System.nanoTime();
        tps = 20.0F;
        adjustTicks = 0.0F;
        reducedHitboxAttackCounter = 0;
        resetTransferredRotations();
        NEWAutoRegressionContext context = NEWAutoRegressionContext.getInstance();
        context.setCdMinecraft(1000L / 12L);
        context.hitContentClear();
        autoMaceController.resetState();
        deltaCritEngine.enable();
        deltaPathWasActive = isDeltaCritPath();
        if (deltaPathWasActive) {
            autoMaceController.disable(MinecraftClient.getInstance().player);
        }
        super.onEnable();
    }

    @Override
    public void onDisable() {
        realclient.module.impl.combat.newreleon.aura.rotations.NEWRwNeuroAngle.resetState();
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
        deltaCritEngine.disable();
        deltaPathWasActive = false;
        NEWAutoRegressionContext.getInstance().hitContentClear();
        lastTarget = null;
        finishRotationOnRelease(MinecraftClient.getInstance());
        super.onDisable();
    }

    @Override
    public void onTick(MinecraftClient client) {
        if (client == null || client.player == null || client.world == null) {
            if (isDeltaCritPath()) {
                deltaCritEngine.disable();
            } else {
                autoMaceController.disable(client == null ? null : client.player);
                targetSelector.releaseTarget();
            }
            target = null;
            NEWAngleConnection.INSTANCE.restoreVanillaLook();
        }
    }

    @NEWSubscribeEvent(priority = NEWEventPriority.HIGHEST)
    private void onPreTick(NEWTickEvent.NEWPre event) {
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
            NEWTriggerSprintCoordinator.INSTANCE.reset();
            NEWAngleConnection.INSTANCE.reset();
            timestamp = System.nanoTime();
            tps = 20.0F;
        }
        boolean deltaPath = isDeltaCritPath();
        if (deltaPath && !deltaPathWasActive) {
            attackPerpetrator.getAttackHandler().resetPendingState();
            autoMaceController.disable(client.player);
            targetSelector.releaseTarget();
            target = null;
            lastTarget = null;
            NEWAngleConnection.INSTANCE.restoreVanillaLook();
            deltaCritEngine.enable();
        } else if (!deltaPath && deltaPathWasActive) {
            deltaCritEngine.disable();
            autoMaceController.resetState();
            target = null;
            lastTarget = null;
            NEWAngleConnection.INSTANCE.restoreVanillaLook();
        }
        deltaPathWasActive = deltaPath;
        if (!deltaPath) {
            attackPerpetrator.tick();
            autoMaceController.tick(client.player);
        }
    }

    @NEWSubscribeEvent
    private void onPacket(NEWPacketEvent event) {
        if (!isDeltaCritPath()) {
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

    @NEWSubscribeEvent
    private void onInput(NEWInputEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!isEnabled() || client.player == null || client.world == null || event.getInput() == null) {
            return;
        }
        if (isDeltaCritPath()) {
            return;
        }
        if (NEWBaritoneMovementHelper.isBaritoneActive(client.player)) {
            return;
        }

        PlayerInput input = event.getInput();
        if (target == null || !target.isAlive()) {
            return;
        }

        boolean inWater = client.player.isTouchingWater() || client.player.isSubmergedInWater();
        if (!isDeltaCritPath()) {
            getAttackHandlerRaw().syncShieldState();
        }

        boolean targetFix = moveFix.is("Target follow");
        boolean focusedFixSelected = moveFix.is("Strong");

        NEWStrikerConstructor.NEWAttackPerpetratorConfigurable config = getConfig();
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
            followTargetHeading(event, client, target, NEWAngleConnection.INSTANCE.getRotation().getYaw());
        }
    }

    @NEWSubscribeEvent
    private void onRotationUpdate(NEWRotationUpdateEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!isEnabled() || client.player == null || client.world == null) {
            return;
        }
        if (!isDeltaCritPath() && NEWRealClientIntegration.isCombatActionBlocked()) {
            autoMaceController.requestRestore(client.player, 0);
            targetSelector.releaseTarget();
            target = null;
            lastTarget = null;
            NEWAngleConnection.INSTANCE.startReturning();
            return;
        }
        if (!isDeltaCritPath() && NEWBaritoneMovementHelper.isBaritoneActive(client.player)) {
            autoMaceController.requestRestore(client.player, 0);
            targetSelector.releaseTarget();
            target = null;
            lastTarget = null;
            return;
        }
        if (event.getPhase() == NEWEventPhase.PRE) {
            if (isDeltaCritPath()) {
                target = deltaCritEngine.updateTarget();
                if (target != null) {
                    deltaCritEngine.beforeRotation();
                    NEWStrikerConstructor.NEWAttackPerpetratorConfigurable deltaConfig = getConfig();
                    deltaCritEngine.prepareRotation();
                    if (!NEWAngleConnection.INSTANCE.isDeltaWindUseRotationLocked()) {
                        rotateToTarget(deltaConfig);
                    }
                    lastTarget = target;
                } else if (lastTarget != null) {
                    lastTarget = null;
                    NEWAngleConnection.INSTANCE.startReturning();
                }
                return;
            }
            syncTransferredRotationState();
            autoMaceController.updateFallState(client.player);
            target = updateTarget();
            if (target != null) {
                autoMaceController.prepareForDive(client.player, target);
                elytraHandledAngle = null;
                elytraHandledTarget = null;
                boolean handled = client.player.isGliding() && ElytraTarget.rotate(target, false);
                if (!handled && client.player.isGliding()
                        && realclient.module.impl.movement.ElytraTarget2.rotate(target)) {
                    handled = true;
                    var ely2 = realclient.module.impl.movement.ElytraTarget2.INSTANCE;
                    if (ely2 != null) {
                        elytraHandledTarget = target;
                        elytraHandledAngle = new NEWAngle(ely2.lastAimYaw, ely2.lastAimPitch);
                    }
                }
                if (!handled) {
                    rotateToTarget(getConfig());
                }
                lastTarget = target;
            } else {
                elytraHandledAngle = null;
                elytraHandledTarget = null;
                autoMaceController.requestRestore(client.player, 0);
                if (lastTarget != null) {
                    lastTarget = null;
                    NEWAngleConnection.INSTANCE.startReturning();
                }
            }
            return;
        }
        if (event.getPhase() == NEWEventPhase.POST) {
            if (isDeltaCritPath()) {
                deltaCritEngine.afterRotation();
            } else if (target != null) {
                performAuraAttack(getConfig());
            }
        }
    }

    public float finalDistance() {
        float airStuckDistance = realclient.module.impl.movement.AirStuck.auraDistance();
        if (airStuckDistance > 0.0F) {
            return airStuckDistance;
        }
        if (isDeltaCritPath()) {
            return deltaAttackRange.getFloat() + deltaExtraRange.getFloat();
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null
                && client.player.isGliding()
                && ElytraTarget.active() != null) {
            return (float) ElytraTarget.searchRange(attackRange.getFloat() + lookRange.getFloat(), null);
        }
        var ely2Search = realclient.module.impl.movement.ElytraTarget2.INSTANCE;
        if (client.player != null && client.player.isGliding() && ely2Search != null && ely2Search.enable) {
            return 40.0F; // ExoWare elytra target-acquisition range (Радиус на элитрах)
        }
        if (mode.is("Legit")) {
            return attackRange.getFloat() + 0.4F;
        }
        return attackRange.getFloat() + lookRange.getFloat();
    }

    public float attackDistance() {
        float airStuckDistance = realclient.module.impl.movement.AirStuck.auraDistance();
        if (airStuckDistance > 0.0F) {
            return airStuckDistance;
        }
        return isDeltaCritPath() ? deltaAttackRange.getFloat() : attackRange.getFloat();
    }

    public NEWStrikerConstructor.NEWAttackPerpetratorConfigurable getConfig() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (target == null || client.player == null) {
            Box fallbackBox = client.player != null ? client.player.getBoundingBox() : new Box(0, 0, 0, 0, 0, 0);
            return new NEWStrikerConstructor.NEWAttackPerpetratorConfigurable(
                    client.player,
                    NEWMathAngle.cameraAngle(),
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

        if (isDeltaCritPath()) {
            Vec3d aimVector = DeltaAuraUtil.findAimVector(
                    client.player.getEyePos(),
                    target,
                    attackDistance(),
                    true,
                    DeltaMaceUtil.isHoldingMace());
            NEWAngle angle = aimVector == Vec3d.ZERO
                    ? NEWMathAngle.cameraAngle()
                    : NEWMathAngle.fromVec3d(aimVector);
            return new NEWStrikerConstructor.NEWAttackPerpetratorConfigurable(
                    target,
                    angle,
                    attackDistance(),
                    attackOptions(),
                    mode,
                    target.getBoundingBox(),
                    deltaOnlyCriticals.getValue(),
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
                NEWAngleConnection.INSTANCE.getRotation(), getSmoothMode().randomValue(),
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
            Vec3d overtake = ElytraTarget.pursuitPoint(target, client.player.distanceTo(target), attackDistance());
            if (targetSpeed > 0.35D) {
                Vec3d predictedPos = overtake != null ? overtake : target.getEntityPos();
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

        NEWAngle angle = NEWMathAngle.fromVec3d(computedPoint.subtract(client.player.getEyePos()));
        if (!isDeltaCritPath()) {
            var predictedMacePitch = autoMaceController.predictImpactPitch(client.player, target);
            if (predictedMacePitch.isPresent()) {
                angle = new NEWAngle(angle.getYaw(), predictedMacePitch.get());
            }
        }
        // ElytraTarget2 drove the rotation this tick: its angles are the ones going
        // out in the packet, so the attack raycast must use the same angles.
        if (elytraHandledAngle != null && elytraHandledTarget == target) {
            angle = elytraHandledAngle;
        }

        boolean bothGliding = client.player.isGliding() && target.isGliding();
        float configuredRayRange = resolveSpookyAnkaRayRange(attackDistance(), spookyAnka, bothGliding);
        return new NEWStrikerConstructor.NEWAttackPerpetratorConfigurable(
                target, angle, configuredRayRange, attackOptions(), mode, box,
                onlyCriticals.getValue(), tpsSync.getValue(), false, keepSprint.getValue());
    }

    public NEWAngleConfig getRotationConfig() {
        if (mode.is("Legit")) {
            return new NEWAngleConfig(getSmoothMode(), true, false);
        }
        return new NEWAngleConfig(getSmoothMode(), true,
                isDeltaCritPath() ? false : moveFix.is("Lite"));
    }

    public NEWRotateConstructor getSmoothMode() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!mode.is("SpookyAnka")
                && client.player != null && client.player.isGliding() && ElytraTarget.active() != null) {
            return new NEWLinearConstructor();
        }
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

    /** Target follow: W walks to the target, S away from it, A/D circle around it (see NEWTargetFollow). */
    private void followTargetHeading(NEWInputEvent event, MinecraftClient client, LivingEntity followed, float moveYaw) {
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
        boolean[] keys = realclient.module.impl.combat.newreleon.aura.NEWTargetFollow.keys(
                realclient.module.impl.combat.newreleon.aura.NEWTargetFollow.heading(dx, dz, forwardAxis, leftAxis), moveYaw);
        event.setDirectionalLow(keys[0], keys[1], keys[2], keys[3]);
    }

    public boolean shouldCancelInteractItem(Hand hand) {
        if (shouldCancelUseInteractions()) {
            return true;
        }
        if (isDeltaCritPath()) return false;
        NEWStrikeManager attackHandler = getAttackHandler();
        return attackHandler != null && attackHandler.shouldCancelShieldUse(hand);
    }

    public boolean shouldSuppressAirUsePacket(Hand hand) {
        return shouldCancelInteractItem(hand);
    }

    public boolean shouldCancelInteractBlock() {
        if (shouldCancelUseInteractions()) {
            return true;
        }
        if (isDeltaCritPath()) return false;
        NEWStrikeManager attackHandler = getAttackHandler();
        return attackHandler != null && attackHandler.shouldCancelUseItemOn();
    }

    public boolean shouldSuppressBlockUsePacket() {
        return shouldCancelInteractBlock();
    }

    public boolean shouldCancelEntityInteraction() {
        if (shouldCancelUseInteractions()) {
            return true;
        }
        if (isDeltaCritPath()) return false;
        NEWStrikeManager attackHandler = getAttackHandler();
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
        return !isDeltaCritPath() && tpsSync.getValue();
    }

    public NEWStrikeManager getAttackHandler() {
        return isEnabled() ? attackPerpetrator.getAttackHandler() : null;
    }

    public NEWStrikeManager getAttackHandlerRaw() {
        return attackPerpetrator.getAttackHandler();
    }

    public boolean isDeltaCritPath() {
        return mode.is("FunTime");
    }

    public boolean isAttackReady(int ticks) {
        return isDeltaCritPath()
                ? deltaCritEngine.isRotationReady()
                : attackPerpetrator.getAttackHandler().canAttack(getConfig(), ticks);
    }

    public boolean wasAuraAttackWithin(long milliseconds) {
        return isDeltaCritPath()
                ? deltaCritEngine.attackedWithin(milliseconds)
                : !attackPerpetrator.getAttackHandler().getAttackTimer().finished(milliseconds);
    }

    public int getAuraAttackCount() {
        return isDeltaCritPath()
                ? deltaCritEngine.getAttackCount()
                : attackPerpetrator.getAttackHandler().getCount();
    }

    public void updateDeltaWillLand(boolean willLand) {
        if (isEnabled() && isDeltaCritPath()) {
            deltaCritEngine.setWillLand(willLand);
        }
    }

    public void tickDeltaPlayerHandlers() {
        if (isEnabled() && isDeltaCritPath()) {
            deltaCritEngine.playerTick();
        }
    }

    public void applyDeltaInput(realclient.event.player.EventInput event) {
        if (isEnabled() && isDeltaCritPath()) {
            deltaCritEngine.applyInput(event, deltaMoveFix.is("Strong"));
        }
    }

    public void tickDeltaGlobalCounter() {
        if (isEnabled() && isDeltaCritPath()) {
            deltaCritEngine.globalTick();
        }
    }

    public boolean hasQueuedAttack() {
        return false;
    }

    public void flushQueuedAttack() {

    }

    public NEWModeSetting getMode() {
        return mode;
    }

    public NEWNumberSetting getTimeOnTick() {
        return timeOnTick;
    }

    public NEWNumberSetting getSpeedValue() {
        return speedValue;
    }

    public NEWNumberSetting getLegitSpeed() {
        return legitSpeed;
    }

    public NEWNumberSetting getAimAssistSpeed() {
        return aimAssistSpeed;
    }

    public NEWNumberSetting getAimAssistSmoothness() {
        return aimAssistSmoothness;
    }

    public NEWNumberSetting getRange() {
        return attackRange;
    }

    public boolean wallsIgnored() {
        return wallBypass.getValue();
    }

    public NEWNumberSetting getLookRange() {
        return lookRange;
    }

    public NEWMultiModeSetting getTargets() {
        return targetType;
    }

    public NEWModeSetting getTargetPriority() {
        return targetPriority;
    }

    public MultiBooleanSetting getOptions() {
        return attackChecks;
    }

    public NEWModeSetting getMoveFix() {
        return moveFix;
    }

    public NEWBooleanSetting getOnlyCrits() {
        return onlyCriticals;
    }

    public NEWBooleanSetting getOnlyCriticals() {
        return onlyCriticals;
    }

    public NEWBooleanSetting getSmartCrits() {
        return smartCriticals;
    }

    public NEWBooleanSetting getSmartCriticals() {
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
        NEWTargetFinder.NEWEntityFilter filter = new NEWTargetFinder.NEWEntityFilter(targetType.getValue(), true);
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
        NEWAngleConnection controller = NEWAngleConnection.INSTANCE;

        controller.startReturning();
    }
    private void rotateToTarget(NEWStrikerConstructor.NEWAttackPerpetratorConfigurable config) {
        NEWAngleConnection controller = NEWAngleConnection.INSTANCE;
        NEWAngle.NEWVecRotation rotation = new NEWAngle.NEWVecRotation(config.getAngle(), config.getAngle().toVector());
        controller.rotateTo(rotation, target, 1, getRotationConfig(), NEWTaskPriority.HIGH_IMPORTANCE_1, this);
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

    private void performAuraAttack(NEWStrikerConstructor.NEWAttackPerpetratorConfigurable config) {
        NEWStrikeManager attackHandler = attackPerpetrator.getAttackHandler();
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
