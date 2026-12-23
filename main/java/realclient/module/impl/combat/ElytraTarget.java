package realclient.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventChangeWorld;
import realclient.event.impl.EventUpdate;
import realclient.event.render.EventRender3D;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.setting.Setting;
import realclient.module.impl.combat.newreleon.NEWAttackAura;
import realclient.utils.silentrot.SilentRotation;
import realclient.utils.silentrot.combat.AuraAimOptions;
import realclient.utils.silentrot.combat.CombatItemUse;
import realclient.utils.silentrot.combat.TargetTimers;
import realclient.utils.silentrot.elytra.ElytraPursuit;
import realclient.utils.silentrot.elytra.PredictiveElytraTargeting;
import realclient.utils.silentrot.elytra.SmartElytraTargeting;
import realclient.utils.silentrot.module.SilentModule;
import realclient.utils.silentrot.setting.BooleanSetting;
import realclient.utils.silentrot.setting.ModeSetting;
import realclient.utils.silentrot.setting.NumberSetting;
import realclient.utils.silentrot.util.MillisecondTimer;

/**
 * ElytraTarget — порт ElytraTargetModule из Silent: только ReallyWorld-предикт (бывший TestRW — теперь
 * единственный режим по умолчанию, выбора обхода нет), преследование цели на элитрах, отрисовка предикта.
 * Аура обращается к модулю через статические методы {@code searchRange}, {@code rotate} и оверрайды
 * (см. NEWAttackAura / NEWStrikeManager).
 */
@IModule(name = "ElytraTarget", description = "Преследование цели на элитрах", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public class ElytraTarget extends SilentModule {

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
    /** Bypass choice: ReallyWorld (former TestRW predictor) or the Nursultan port. */
    public final ModeSetting predictMode = this.register(new ModeSetting(
            "Обход", "ReallyWorld", "ReallyWorld", "Nursultan"));
    public final NumberSetting nursultanChase = this.register(new NumberSetting(
            "Дистанция погони", 50.0, 10.0, 200.0, 5.0).visibleWhen(this::isNursultan));
    public final BooleanSetting nursultanOvertake = this.register(new BooleanSetting(
            "Перегон Nursultan", true).visibleWhen(this::isNursultan));
    public final NumberSetting nursultanOvertakeDist = this.register(new NumberSetting(
            "Дистанция перегона Nursultan", 5.0, 0.0, 6.0, 1.0)
            .visibleWhen(() -> this.isNursultan() && this.nursultanOvertake.getValue()));
    public boolean disableForward;

    private final SmartElytraTargeting rwNew;
    private final PredictiveElytraTargeting testRw;
    public final NumberSetting distance;
    public final NumberSetting pursuitdistance;

    public ElytraTarget() {
        INSTANCE = this;
        this.predictCube = this.register(new BooleanSetting("Рисовать предикт", true));
        this.predictFillAlpha = this.register(new NumberSetting("Прозрачность", 40.0, 0.0, 255.0, 1.0).visibleWhen(this.predictCube::getValue));
        this.visualReverse = this.register(new BooleanSetting("Разворот на 180°", false));
        this.distance = this.register(new NumberSetting("Сила предикта", 2.7, 1.0, 5.0, 0.1).visibleWhen(() -> false));
        this.pursuitdistance = this.register(new NumberSetting("Дистанция преследования", 30.0, 10.0, 100.0, 5.0));
        this.bravoStrength = this.register(new NumberSetting("Сила предикта Bravo", 3.0, 0.0, 10.0, 0.5).visibleWhen(this::isBravo));
        this.autoFirework = this.register(new BooleanSetting("Авто-фейерверк", false));
        this.fireworkTiming = this.register(new NumberSetting("Тайминг фейерверка (мс)", 1000.0, 10.0, 3000.0, 10.0).visibleWhen(this.autoFirework::getValue));
        this.hurtTimer = new MillisecondTimer();
        this.rwNew = new SmartElytraTargeting(this);
        this.bravo = new AuraAimOptions(this);
        this.testRw = new PredictiveElytraTargeting(this);
        this.distance.visibleWhen(() -> !this.isRwNew() && !this.isBravo() && !this.isReallyWorld());
        this.pursuitdistance.visibleWhen(() -> !this.isRwNew() && !this.isBravo() && !this.isReallyWorld());
        this.visualReverse.visibleWhen(() -> !this.isRwNew() && !this.isBravo() && !this.isReallyWorld());
        this.predictCube.visibleWhen(() -> !this.isReallyWorld());
        this.predictFillAlpha.visibleWhen(() -> false);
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
        return false;
    }

    public boolean isBravo() {
        return false;
    }

    /** ReallyWorld predictor (former TestRW), the default bypass. */
    public boolean isReallyWorld() {
        return this.predictMode.is("ReallyWorld");
    }

    /** Nursultan port (chase range + overtake aim point with jitter), second bypass. */
    public boolean isNursultan() {
        return this.predictMode.is("Nursultan");
    }

    public boolean usesNewPredictor() {
        return false;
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
        if (setting instanceof realclient.utils.silentrot.setting.SilentSetting silentrot) {
            silentrot.visibleWhen(this::isRwNew);
        }
        return this.register(setting);
    }

    public <S extends Setting<?>> S addRwNew(String ignored, S setting) {
        return this.addRwNew(setting);
    }

    public void rwNewSettingChanged() {
    }

    public boolean shouldTarget(LivingEntity entity) {
        return this.isPursuing(entity) && !this.disableForward;
    }

    public boolean isPursuing(LivingEntity entity) {
        if (!this.isEnabled() || entity == null || mc.player == null || mc.world == null) {
            return false;
        }
        if (this.isNursultan()) {
            return mc.player.isGliding() && entity.isAlive()
                    && mc.player.distanceTo(entity) <= this.nursultanChase.getValue();
        }
        return this.testRw.overtaking(entity) && mc.player.distanceTo(entity) <= this.testRw.range();
    }

    public boolean isReverseActive() {
        if (!this.isRwNew() && !this.isBravo() && !this.isReallyWorld() && this.isEnabled() && this.visualReverse.getValue()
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
        SilentRotation.use(this);
        this.tickAutoFirework();
        this.disableForward = false;
        if (mc.player == null) {
            ElytraPursuit.resetState();
        } else if (this.isReallyWorld()) {
            LivingEntity target = auraTarget();
            if (target != null && this.testRw.overtaking(target)) {
                return;
            }
            this.testRw.reset();
        } else {
            this.testRw.reset();
        }
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        this.testRw.render(event);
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
        SilentRotation.use(this);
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
        if (module.isNursultan()) {
            return Math.max(base, module.nursultanChase.getValue());
        }
        boolean gliding = candidate == null || candidate.isGliding() || module.testRw.active();
        if (module.isOvertakeEnabled() && gliding) {
            return Math.max(base, module.testRw.range());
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
        SilentRotation.use(module);
        if (module.isNursultan() && !resolverEnabled && module.nursultanRotate(target, player)) {
            return true;
        }
        if (module.isReallyWorld() && module.testRw.overtaking(target) && !resolverEnabled && module.testRw.rotate(target, player)) {
            return true;
        }
        return false;
    }

    /** Точка преследования: ReallyWorld ведёт ротацию сам (rotate), отдельная точка не нужна. */
    public static net.minecraft.util.math.Vec3d pursuitPoint(LivingEntity target, double strictDistance, double attackDistance) {
        return null;
    }

    /** Попадание по цели вместо обычной проверки луча ({@code null}: не переопределено). */
    public static Boolean rayTraceOverride(LivingEntity target) {
        ElytraTarget module = active();
        if (module == null || target == null) {
            return null;
        }
        if (module.isReallyWorld() && module.testRw.overtaking(target)) {
            return module.testRw.canHit(target);
        }
        return null;
    }

    /** Дальность удара (AuraModule.attackInRange): {@code null} — использовать обычную проверку ауры. */
    public static Boolean inRangeOverride(LivingEntity target, double auraAttackRange) {
        ElytraTarget module = active();
        if (module == null || target == null) {
            return null;
        }
        if (module.isReallyWorld() && module.testRw.overtaking(target) && module.testRw.unlimitedAttackRange()) {
            return Boolean.TRUE;
        }
        return null;
    }

    /** Готовность к удару: ReallyWorld не переопределяет (криты на элитрах — настройка ауры). */
    public static Boolean readyOverride(LivingEntity target, double auraAttackRange) {
        return null;
    }

    private static float[] anglesTo(Vec3d point, ClientPlayerEntity player) {
        double dx = point.x - player.getX();
        double dy = point.y - player.getEyeY();
        double dz = point.z - player.getZ();
        return new float[]{(float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0F,
                (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)))};
    }

    /**
     * Nursultan bypass rotation (ported from Nursultan ElytraTarget): aim at the
     * overtake point — target center shifted along our own velocity by the overtake
     * distance — with a small ±1° jitter on both axes. Returns false when not pursuing.
     */
    private boolean nursultanRotate(LivingEntity target, ClientPlayerEntity player) {
        if (!this.nursultanOvertake.getValue() && !this.isPursuing(target)) {
            return false;
        }
        Vec3d point = target.getBoundingBox().getCenter();
        Vec3d velocity = player.getVelocity();
        if (this.nursultanOvertake.getValue() && velocity.lengthSquared() > 1.0E-6) {
            point = point.add(velocity.normalize().multiply(this.nursultanOvertakeDist.getValue().doubleValue()));
        }
        float[] angles = anglesTo(point, player);
        float jitterYaw = (float) (Math.random() * 2.0 - 1.0);
        float jitterPitch = (float) (Math.random() * 2.0 - 1.0);
        SilentRotation.setRotation(angles[0] + jitterYaw,
                MathHelper.clamp(angles[1] + jitterPitch, -90.0F, 90.0F));
        return true;
    }

    /** Удар нанесён (SmartElytraTargeting.attacked). */
    public static void attacked() {
        ElytraTarget module = active();
        if (module != null && module.rwNew.flightActive()) {
            module.rwNew.attacked();
        }
    }
}
