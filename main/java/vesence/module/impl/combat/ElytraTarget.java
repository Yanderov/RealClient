package vesence.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.LivingEntity;
import vesence.event.EventInit;
import vesence.event.impl.EventChangeWorld;
import vesence.event.impl.EventUpdate;
import vesence.event.render.EventRender3D;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.setting.Setting;
import vesence.module.impl.combat.newreleon.NEWAttackAura;
import vesence.utils.phobia.PhobiaRotation;
import vesence.utils.phobia.combat.AuraAimOptions;
import vesence.utils.phobia.combat.CombatItemUse;
import vesence.utils.phobia.combat.TargetTimers;
import vesence.utils.phobia.elytra.ElytraPursuit;
import vesence.utils.phobia.elytra.PredictiveElytraTargeting;
import vesence.utils.phobia.elytra.SmartElytraTargeting;
import vesence.utils.phobia.module.PhobiaModule;
import vesence.utils.phobia.setting.BooleanSetting;
import vesence.utils.phobia.setting.ModeSetting;
import vesence.utils.phobia.setting.NumberSetting;
import vesence.utils.phobia.util.MillisecondTimer;

/**
 * ElytraTarget — порт ElytraTargetModule из Phobia целиком: режимы предикта ReallyWorld / RwNew / Bravo / TestRW,
 * преследование цели на элитрах, отрисовка предикта. Аура обращается к модулю через статические методы
 * {@code searchRange}, {@code rotate}, {@code attackOverride} (см. NEWAttackAura / NEWStrikeManager).
 */
@IModule(name = "ElytraTarget", description = "Преследование цели на элитрах", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public class ElytraTarget extends PhobiaModule {

    public static ElytraTarget INSTANCE;

    private final MillisecondTimer hurtTimer;

    public final BooleanSetting predictCube;
    public final BooleanSetting visualReverse;
    private boolean visualReverseWasActive;
    private final AuraAimOptions bravo;
    public final NumberSetting predictFillAlpha;
    public final NumberSetting bravoStrength;
    public final BooleanSetting autoFirework;
    public final NumberSetting fireworkTiming;
    private long lastFireworkAt;
    public boolean disableForward;

    public final ModeSetting predictMode = this.register(new ModeSetting(
        "Режим предикта", "RwNew", "ReallyWorld", "RwNew", "Bravo", "TestRW"));

    private final SmartElytraTargeting rwNew;
    private final PredictiveElytraTargeting testRw;
    public final NumberSetting distance;
    public final NumberSetting pursuitdistance;

    public ElytraTarget() {
        INSTANCE = this;
        this.predictCube = this.register(new BooleanSetting("Рисовать предикт", true));
        this.predictFillAlpha = this.register(new NumberSetting("Прозрачность", 40.0, 0.0, 255.0, 1.0).visibleWhen(this.predictCube::getValue));
        this.visualReverse = this.register(new BooleanSetting("Разворот на 180°", false));
        this.distance = this.register(new NumberSetting("Сила предикта", 2.7, 1.0, 5.0, 0.1).visibleWhen(() -> this.predictMode.is("ReallyWorld")));
        this.pursuitdistance = this.register(new NumberSetting("Дистанция преследования", 30.0, 10.0, 100.0, 5.0));
        this.bravoStrength = this.register(new NumberSetting("Сила предикта Bravo", 3.0, 0.0, 10.0, 0.5).visibleWhen(this::isBravo));
        this.autoFirework = this.register(new BooleanSetting("Авто-фейерверк", false));
        this.fireworkTiming = this.register(new NumberSetting("Тайминг фейерверка (мс)", 1000.0, 10.0, 3000.0, 10.0).visibleWhen(this.autoFirework::getValue));
        this.hurtTimer = new MillisecondTimer();
        this.rwNew = new SmartElytraTargeting(this);
        this.bravo = new AuraAimOptions(this);
        this.testRw = new PredictiveElytraTargeting(this);
        this.distance.visibleWhen(() -> !this.isRwNew() && !this.isBravo() && !this.isTestRw());
        this.pursuitdistance.visibleWhen(() -> !this.isRwNew() && !this.isBravo() && !this.isTestRw());
        this.visualReverse.visibleWhen(() -> !this.isRwNew() && !this.isBravo() && !this.isTestRw());
        this.predictCube.visibleWhen(() -> !this.isTestRw());
        this.predictMode.setChangeListener(() -> {
            this.rwNew.reset();
            this.bravo.reset();
            this.testRw.reset();
            ElytraPursuit.resetState();
        });
    }

    public static ElytraTarget active() {
        ElytraTarget module = INSTANCE;
        return module != null && module.enable ? module : null;
    }

    private static LivingEntity auraTarget() {
        NEWAttackAura aura = NEWAttackAura.getInstance();
        return aura != null && aura.isEnabled() ? aura.getTarget() : null;
    }

    // ------------------------------------------------------------------ состояние

    public boolean isRwNew() {
        return this.predictMode.is("RwNew");
    }

    public boolean isBravo() {
        return this.predictMode.is("Bravo");
    }

    public boolean isTestRw() {
        return this.predictMode.is("TestRW");
    }

    public boolean usesNewPredictor() {
        return this.isRwNew() || this.isBravo();
    }

    public boolean isOvertakeEnabled() {
        return this.isEnabled();
    }

    public SmartElytraTargeting rwNew() {
        return this.rwNew;
    }

    public AuraAimOptions bravo() {
        return this.bravo;
    }

    public PredictiveElytraTargeting testRw() {
        return this.testRw;
    }

    public float getPredictDistance() {
        return this.distance.getValue().floatValue();
    }

    public <S extends Setting<?>> S addBravo(S setting) {
        return this.register(setting);
    }

    public <S extends Setting<?>> S addTestRw(S setting) {
        return this.register(setting);
    }

    public <S extends Setting<?>> S addRwNew(S setting) {
        if (setting instanceof vesence.utils.phobia.setting.PhobiaSetting phobia) {
            phobia.visibleWhen(this::isRwNew);
        }
        return this.register(setting);
    }

    public <S extends Setting<?>> S addRwNew(String ignored, S setting) {
        return this.addRwNew(setting);
    }

    public void rwNewSettingChanged() {
    }

    public boolean shouldTarget(LivingEntity entity) {
        return this.isPursuing(entity) && (this.isRwNew() || !this.disableForward);
    }

    public boolean isPursuing(LivingEntity entity) {
        if (!this.isEnabled() || entity == null || mc.player == null || mc.world == null) {
            return false;
        } else if (this.isRwNew()) {
            return this.rwNew.flightActive() && mc.player.distanceTo(entity) <= this.rwNew.detectionRange(0.0);
        } else if (this.isBravo()) {
            return this.bravo.active() && entity.isAlive() && mc.player.distanceTo(entity) <= this.bravo.range.getValue();
        } else {
            return this.isTestRw() ? this.testRw.overtaking(entity) && mc.player.distanceTo(entity) <= this.testRw.range()
                : mc.player != null && mc.player.isGliding() && entity.isGliding()
                && mc.player.distanceTo(entity) <= this.pursuitdistance.getValue();
        }
    }

    public boolean isReverseActive() {
        if (!this.isRwNew() && !this.isBravo() && !this.isTestRw() && this.isEnabled() && this.visualReverse.getValue()
            && !this.disableForward && mc.player != null) {
            LivingEntity entity = auraTarget();
            if (entity != null && this.shouldTarget(entity)) {
                float distanceToTarget = mc.player.distanceTo(entity);
                float release = Math.max(2.5F, this.distance.getValue().floatValue()) + 3.0F;
                if (!this.visualReverseWasActive && distanceToTarget <= 2.5F) {
                    this.visualReverseWasActive = true;
                }
                if (this.visualReverseWasActive && distanceToTarget >= release) {
                    this.visualReverseWasActive = false;
                }
                return this.visualReverseWasActive;
            }
        }
        this.visualReverseWasActive = false;
        return false;
    }

    // ------------------------------------------------------------------ события

    @EventInit
    public void onPlayerTick(EventUpdate event) {
        this.pollSettingListeners();
        PhobiaRotation.use(this);
        this.tickAutoFirework();
        if (mc.player == null) {
            ElytraPursuit.resetState();
            this.disableForward = false;
        } else if (this.isRwNew()) {
            this.disableForward = false;
            this.rwNew.tick();
        } else if (this.isTestRw()) {
            this.disableForward = false;
            LivingEntity target = auraTarget();
            if (target != null && this.testRw.overtaking(target)) {
                return;
            }
            this.testRw.reset();
        } else if (this.isBravo()) {
            this.disableForward = false;
            LivingEntity target = auraTarget();
            if (target != null && this.shouldTarget(target)) {
                this.bravo.aimPoint(target);
                return;
            }
            this.bravo.reset();
        } else {
            LivingEntity target = auraTarget();
            if (target != null) {
                if (mc.player.hurtTime > 0 && TargetTimers.hasRecentSwing(target, 500L)) {
                    this.disableForward = true;
                    this.hurtTimer.reset();
                }
                if (this.hurtTimer.finished(500L)) {
                    this.disableForward = false;
                }
                ElytraPursuit.updateTarget(target);
                ElytraPursuit.processTargetLogic(this);
                ElytraPursuit.setVector(ElytraPursuit.getVector3d(mc.player, target));
                return;
            }
            this.disableForward = false;
            ElytraPursuit.resetState();
        }
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        if (this.isTestRw()) {
            this.testRw.render(event);
        } else {
            ElytraPursuit.renderPredictCube(event, this);
        }
    }

    @EventInit
    public void onWorldChange(EventChangeWorld event) {
        this.resetAll();
    }

    /** AutoFirework: while pursuing on elytra, use a firework rocket every timing ms. */
    private void tickAutoFirework() {
        if (!this.autoFirework.getValue() || mc.player == null || mc.world == null || !mc.player.isGliding()) {
            return;
        }
        LivingEntity target = auraTarget();
        if (target == null || !this.isPursuing(target)) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - this.lastFireworkAt < this.fireworkTiming.getValue().longValue()) {
            return;
        }
        this.lastFireworkAt = now;
        CombatItemUse.use();
    }

    private void resetAll() {
        this.rwNew.reset();
        this.bravo.reset();
        this.testRw.reset();
        ElytraPursuit.resetState();
        this.disableForward = false;
        this.visualReverseWasActive = false;
        this.lastFireworkAt = System.currentTimeMillis();
    }

    @Override
    public void onEnable() {
        PhobiaRotation.use(this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        this.resetAll();
        super.onDisable();
    }

    // ------------------------------------------------------------------ мост к ауре (NEWAttackAura)

    /** Аура сейчас в «режиме элитр» и модуль управляет прицеливанием/дальностью. */
    public static boolean engaged(LivingEntity target) {
        ElytraTarget module = active();
        return module != null && mcPlayerGliding() && target != null;
    }

    private static boolean mcPlayerGliding() {
        net.minecraft.client.network.ClientPlayerEntity player = net.minecraft.client.MinecraftClient.getInstance().player;
        return player != null && player.isGliding();
    }

    /** Радиус поиска цели/дальность ауры в полёте (AuraModule.getTargetSelectionRange/findTarget). */
    public static double searchRange(double base, LivingEntity candidate) {
        ElytraTarget module = active();
        if (module == null || !mcPlayerGliding()) {
            return base;
        }
        SmartElytraTargeting smart = module.rwNew;
        if (module.isRwNew()) {
            return smart.flightActive() ? smart.detectionRange(base) : base;
        }
        boolean gliding = candidate == null || candidate.isGliding() || module.isTestRw() && module.testRw.active();
        if (module.isOvertakeEnabled() && gliding) {
            return Math.max(base, module.isBravo() ? module.bravo.range.getValue()
                : (module.isTestRw() ? module.testRw.range() : module.pursuitdistance.getValue()));
        }
        return base;
    }

    /**
     * Прицеливание в полёте (AuraModule.updateRotation). Возвращает true, если модуль сам выставил ротацию
     * и обычную ротацию ауры в этот тик применять не нужно.
     */
    public static boolean rotate(LivingEntity target, boolean resolverEnabled) {
        ElytraTarget module = active();
        net.minecraft.client.network.ClientPlayerEntity player = net.minecraft.client.MinecraftClient.getInstance().player;
        if (module == null || player == null || target == null) {
            return false;
        }
        PhobiaRotation.use(module);
        if (module.isBravo() && module.bravo.active() && !resolverEnabled) {
            module.bravo.rotate(target);
            return true;
        }
        if (module.isTestRw() && module.testRw.overtaking(target) && !resolverEnabled && module.testRw.rotate(target, player)) {
            return true;
        }
        SmartElytraTargeting smart = module.rwNew;
        if (module.isRwNew() && smart.flightActive()) {
            smart.rotate(target);
            return true;
        }
        return false;
    }

    /** Точка преследования (AuraModule.elytraPursuitPoint) для режимов с «новым предиктором», либо null. */
    public static net.minecraft.util.math.Vec3d pursuitPoint(LivingEntity target, double strictDistance, double attackDistance) {
        ElytraTarget module = active();
        net.minecraft.client.network.ClientPlayerEntity player = net.minecraft.client.MinecraftClient.getInstance().player;
        if (module == null || player == null || target == null) {
            return null;
        }
        if (module.isRwNew() && module.rwNew.flightActive()) {
            return null;
        }
        if (module.usesNewPredictor() && module.shouldTarget(target) && !(strictDistance <= attackDistance + 0.35)) {
            return ElytraPursuit.getChasePoint(player, target);
        }
        return null;
    }

    /** Попадание по цели вместо обычной проверки луча ({@code null}: не переопределено). */
    public static Boolean rayTraceOverride(LivingEntity target) {
        ElytraTarget module = active();
        if (module == null || target == null) {
            return null;
        }
        if (module.isBravo() && module.bravo.active() && module.bravo.resolver.getValue()) {
            return module.bravo.canHit(target);
        }
        if (module.isTestRw() && module.testRw.overtaking(target)) {
            return module.testRw.canHit(target);
        }
        if (module.isRwNew() && module.rwNew.flightActive()) {
            return Boolean.TRUE;
        }
        return null;
    }

    /** Дальность удара (AuraModule.attackInRange): {@code null} — использовать обычную проверку ауры. */
    public static Boolean inRangeOverride(LivingEntity target, double auraAttackRange) {
        ElytraTarget module = active();
        if (module == null || target == null) {
            return null;
        }
        if (module.isBravo() && module.bravo.active()) {
            return module.bravo.canHit(target);
        }
        if (module.isTestRw() && module.testRw.overtaking(target) && module.testRw.unlimitedAttackRange()) {
            return Boolean.TRUE;
        }
        if (module.isRwNew() && module.rwNew.flightActive()) {
            return module.rwNew.attackInRange(target, auraAttackRange);
        }
        return null;
    }

    /** Готовность к удару в режиме RwNew (замена проверок кулдауна/критов ауры), {@code null} — не переопределено. */
    public static Boolean readyOverride(LivingEntity target, double auraAttackRange) {
        ElytraTarget module = active();
        if (module != null && target != null && module.isRwNew() && module.rwNew.flightActive()) {
            return module.rwNew.attackReady(target, auraAttackRange);
        }
        return null;
    }

    /** Удар нанесён (SmartElytraTargeting.attacked). */
    public static void attacked() {
        ElytraTarget module = active();
        if (module != null && module.rwNew.flightActive()) {
            module.rwNew.attacked();
        }
    }
}
