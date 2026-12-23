package realclient.module.impl.movement;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.EntityAnimationS2CPacket;
import net.minecraft.util.Util;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.RaycastContext;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventUpdate;
import realclient.event.render.EventRender3D;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.combat.newreleon.NEWAttackAura;
import realclient.utils.network.NetworkUtils;
import realclient.utils.silentrot.SilentRotation;
import realclient.zenith.ZWorldRender;

/**
 * ElytraTarget 2 ported from RealClient (decompiled): separate module, the original
 * ElytraTarget stays untouched. Normal mode predicts and chases; Advanced adds
 * fly-out evasion directions (distance 50) after aura hits, a time-bucketed
 * resolver evasion point, fake-lag packet buffering (everything but movement
 * packets, flushed every 10 ticks once armed after the fly-out window),
 * fireworks, wall avoidance with trajectory adjustment, and miss-chat.
 * Rotation is a direct silent set (no smoothing) driven by the aura through
 * handleRotation, exactly like RealClient's AttackAura hook.
 */
@IModule(name = "ElytraTarget 2", description = "Target players to elytra!", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public final class ElytraTarget2 extends Module {

    public static ElytraTarget2 INSTANCE;

    public final ModeSetting mode = new ModeSetting("Тип", "Обычный", "Обычный", "Продвинутый");

    private final BooleanSetting predictEnabled = new BooleanSetting("Перелёт", true)
            .description("Предиктит позицию цели если она улетает");
    private final SliderSetting predictAdvanced = new SliderSetting("Предикт", 2.6, 0.1, 6.0, 0.1)
            .hidden(() -> !(predictEnabled.get() && mode.is("Продвинутый")));
    private final SliderSetting predictNormal = new SliderSetting("Предикт", 2.6, 0.1, 6.0, 0.1)
            .hidden(() -> !(predictEnabled.get() && mode.is("Обычный")));
    private final SliderSetting flyOutTime = new SliderSetting("Время отлёта", 400.0, 200.0, 1000.0, 10.0)
            .hidden(() -> !mode.is("Продвинутый"));
    private final BooleanSetting flyOutEnabled = new BooleanSetting("Отлёт", true)
            .hidden(() -> !mode.is("Продвинутый"));
    private final MultiBooleanSetting flyOutTriggers = new MultiBooleanSetting("Отлёт при",
            new BooleanSetting("Мало здоровья", true),
            new BooleanSetting("При поедании", true),
            new BooleanSetting("По бинду", true))
            .hidden(() -> !(flyOutEnabled.get() && mode.is("Продвинутый")));
    private final BindSettings flyOutBind = new BindSettings("Кнопка отлёта", -1)
            .hidden(() -> !flyOutTriggers.get("По бинду"));
    public final BooleanSetting changeDirection = new BooleanSetting("Менять направление", true)
            .description("Менять направление полёта при ударе")
            .hidden(() -> !mode.is("Продвинутый"));
    // RealClient quirk: "Вниз" is default-selected but not in the advertised available
    // list, so direction builds iterate the five advertised directions; the full
    // map (incl. Вниз) is only the fallback when nothing is selected.
    private final MultiBooleanSetting directions = new MultiBooleanSetting("Направление",
            new BooleanSetting("Север", true),
            new BooleanSetting("Юг", true),
            new BooleanSetting("Запад", true),
            new BooleanSetting("Восток", true),
            new BooleanSetting("Верх", true),
            new BooleanSetting("Вниз", true))
            .hidden(() -> !(mode.is("Продвинутый") && changeDirection.get()));
    private final BooleanSetting missChat = new BooleanSetting("Сообщение о миссе противника", false)
            .description("Пишет в чат когда противник мисснул по вам")
            .hidden(() -> !mode.is("Продвинутый"));
    private final BooleanSetting avoidWalls = new BooleanSetting("Избегать стены", true)
            .description("Отклоняет траекторию, если впереди стена")
            .hidden(() -> !mode.is("Продвинутый"));
    private final BooleanSetting fireworkEnabled = new BooleanSetting("Отправка фейерверков", true)
            .hidden(() -> !mode.is("Продвинутый"));
    private final SliderSetting fireworkTime = new SliderSetting("Время отправки", 800.0, 100.0, 2000.0, 10.0)
            .hidden(() -> !(fireworkEnabled.get() && mode.is("Продвинутый")));
    private final BooleanSetting fakeLag = new BooleanSetting("Fake Lags", true)
            .hidden(() -> !mode.is("Продвинутый"));
    private final BooleanSetting renderPos = new BooleanSetting("Рендерить позицию", false);

    private static final String[] DIRECTION_NAMES = {"Север", "Юг", "Запад", "Восток", "Верх"};
    private static final double DIRECTION_DISTANCE = 50.0;
    private static final Map<String, Vec3d> NAMED_DIRECTIONS = new LinkedHashMap<>();

    static {
        NAMED_DIRECTIONS.put("Север", new Vec3d(0, 0, -1));
        NAMED_DIRECTIONS.put("Юг", new Vec3d(0, 0, 1));
        NAMED_DIRECTIONS.put("Запад", new Vec3d(-1, 0, 0));
        NAMED_DIRECTIONS.put("Восток", new Vec3d(1, 0, 0));
        NAMED_DIRECTIONS.put("Верх", new Vec3d(0, 1, 0));
        NAMED_DIRECTIONS.put("Вниз", new Vec3d(0, -1, 0));
    }

    private static final String[] MISS_PHRASES = {
            "%s промахнулся %d мисса", "%s missed shot due to resolver %d miss", "%s не попал %d мисса",
            "%s мимо! %d мисса", "%s промазал как нуб %d мисса", "%s опять мимо кассы %d мисса",
            "%s бьёт воздух %d мисса", "%s отхезолёвелет %d мисса", "%s ударил пустоту %d мисса",
            "%s в молоко %d мисса", "%s resolver denied %d мисса", "%s не туда бьёшь %d мисса",
            "%s miss! get resolved %d miss", "%s мазила %d мисса", "%s зря старался %d мисса",
            "%s хватит мазать %d мисса", "%s сколько можно мимо? %d мисса", "%s resolver сработал %d мисса",
            "%s try harder %d miss", "%s пролетело мимо %d мисса", "%s снова мимо %d мисса",
            "%s can't touch this %d miss", "%s resolved + dodged %d miss", "%s куда бьёшь вообще? %d мисса",
            "%s ещё раз мимо %d мисса", "%s nice aim bro %d miss", "%s пошёл мимо %d мисса",
            "%s промах %d мисса", "%s skill issue %d miss", "%s ты точно целишься? %d мисса"
    };

    private final CopyOnWriteArrayList<Packet<?>> packetBuffer = new CopyOnWriteArrayList<>();
    private Box fakeLagBox;
    private boolean fakeLagActive;
    private int lagTickCounter;
    boolean defensiveActive;
    boolean lastDefensive;

    private int rotationPhase;
    private int directionIndex;
    private long lastPhaseTime;
    private List<Vec3d> dirList = new ArrayList<>();
    private Vec3d predictedPos;
    private boolean bindHeld;
    private long lastFireworkAt;
    public boolean trueFireWork;
    private final Random random = new Random();

    private long swingTime;
    private boolean swingFlag;
    private int missCount;
    private int missThreshold;

    public ElytraTarget2() {
        INSTANCE = this;
        addSettings(mode, flyOutTime, predictEnabled, predictAdvanced, predictNormal,
                flyOutEnabled, flyOutTriggers, flyOutBind, changeDirection, directions,
                missChat, avoidWalls, fireworkEnabled, fireworkTime, fakeLag, renderPos);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        flushPackets();
        fakeLagActive = false;
        lagTickCounter = 0;
        fakeLagBox = null;
        lastDefensive = false;
        predictedPos = null;
        bindHeld = false;
        rebuildDirections();
    }

    @Override
    public void onDisable() {
        flushPackets();
        fakeLagActive = false;
        lagTickCounter = 0;
        fakeLagBox = null;
        lastDefensive = false;
        predictedPos = null;
        bindHeld = false;
        super.onDisable();
    }

    private List<Vec3d> buildDirectionList() {
        boolean flying = mc.player != null && mc.player.isGliding();
        List<Vec3d> list = new ArrayList<>();
        for (String name : DIRECTION_NAMES) {
            if (!directions.get(name)) continue;
            Vec3d dir = NAMED_DIRECTIONS.get(name);
            if (dir != null) list.add(dir);
        }
        if (list.isEmpty()) {
            for (Map.Entry<String, Vec3d> entry : NAMED_DIRECTIONS.entrySet()) {
                if (entry.getKey().equals("Вниз") && !flying) continue;
                list.add(entry.getValue());
            }
        }
        return list;
    }

    private void rebuildDirections() {
        dirList = buildDirectionList();
        if (directionIndex >= dirList.size()) directionIndex = 0;
    }

    // ------------------------------------------------------------------ rotation entry (aura hook)

    /** RealClient AttackAura.handleElytraRotation equivalent. */
    public boolean handleRotation(LivingEntity t) {
        if (!enable || mc.player == null || !mc.player.isGliding() || t == null) return false;
        if (mode.is("Продвинутый")) {
            overtakingElytra(t);
        } else {
            targetDefault(t);
        }
        return true;
    }

    public static boolean rotate(LivingEntity t) {
        ElytraTarget2 module = INSTANCE;
        return module != null && module.handleRotation(t);
    }

    // ------------------------------------------------------------------ events

    @EventInit
    public void onPacket(EventPacket event) {
        if (mc.player == null || mc.world == null) return;
        if (!mode.is("Продвинутый") || !mc.player.isGliding()) return;
        LivingEntity living = NEWAttackAura.target;
        if (event.isReceive() && event.getPacket() instanceof EntityAnimationS2CPacket anim
                && living != null && anim.getEntityId() == living.getId()
                && anim.getAnimationId() == 0) {
            swingTime = System.currentTimeMillis();
            swingFlag = true;
        }
        if (event.isSend() && fakeLagActive && event.getPacket() instanceof Packet<?> pkt
                && !(pkt instanceof PlayerMoveC2SPacket)) {
            packetBuffer.add(pkt);
            event.cancel();
        }
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null) return;
        if (!flyOutBind.hidden.get()) {
            bindHeld = flyOutBind.isPressed();
        } else {
            bindHeld = false;
        }
        if (!mode.is("Продвинутый") || !mc.player.isGliding()) return;

        LivingEntity living = NEWAttackAura.target;
        defensiveActive = !isFlyOutCondition();
        handleFakeLag(living);

        if (living == null) {
            flushPackets();
            fakeLagActive = false;
            lagTickCounter = 0;
            fakeLagBox = null;
            lastDefensive = false;
            predictedPos = null;
            return;
        }

        handleMissChat(living);

        if (fireworkEnabled.get()
                && System.currentTimeMillis() - lastFireworkAt > fireworkTime.get().longValue()) {
            if (trueFireWork) {
                realclient.utils.silentrot.combat.CombatItemUse.use();
            }
            lastFireworkAt = System.currentTimeMillis();
        }

        if (rotationPhase != 0
                && System.currentTimeMillis() - lastPhaseTime > flyOutTime.get().floatValue()) {
            rotationPhase = 0;
        }
        lastDefensive = defensiveActive;
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        if (renderPos.get() && mc.player != null && mc.player.isGliding() && predictedPos != null) {
            double c = 0.3;
            ZWorldRender.queue(new Box(
                    predictedPos.x - c, predictedPos.y - c, predictedPos.z - c,
                    predictedPos.x + c, predictedPos.y + c, predictedPos.z + c), 0xFFFFFFFF);
        }
        if (mode.is("Продвинутый") && mc.player != null && mc.player.isGliding()
                && fakeLagBox != null && fakeLag.get() && fakeLagActive) {
            ZWorldRender.queue(fakeLagBox, (180 << 24) | (0 << 16) | (255 << 8));
        }
        ZWorldRender.flush(event);
    }

    private void handleFakeLag(LivingEntity living) {
        if (!(fakeLag.get() && living != null && mc.player.isGliding() && changeDirection.get())) {
            flushPackets();
            fakeLagActive = false;
            lagTickCounter = 0;
            return;
        }
        if (rotationPhase != 0) {
            flushPackets();
            fakeLagActive = false;
            lagTickCounter = 0;
            return;
        }
        long now = System.currentTimeMillis();
        if (lastPhaseTime > 0L && now - lastPhaseTime > flyOutTime.get().floatValue()) {
            if (!fakeLagActive) {
                fakeLagBox = mc.player.getBoundingBox();
                lagTickCounter = 0;
            }
            fakeLagActive = true;
        }
        if (fakeLagActive) {
            lagTickCounter++;
            if (lagTickCounter >= 10) {
                flushPackets();
                fakeLagBox = mc.player.getBoundingBox();
                lagTickCounter = 0;
            }
        }
    }

    private void flushPackets() {
        if (packetBuffer.isEmpty()) return;
        for (Packet<?> packet : packetBuffer) {
            try {
                NetworkUtils.sendSilentPacket(packet);
            } catch (Throwable ignored) {
            }
        }
        packetBuffer.clear();
    }

    private void handleMissChat(LivingEntity living) {
        if (!swingFlag || !missChat.get()) return;
        long dt = System.currentTimeMillis() - swingTime;
        if (dt > 100L && dt < 400L && mc.player.hurtTime == 0
                && mc.player.distanceTo(living) < 10.0F && !isFlyingAway(living)) {
            missCount++;
            if (missThreshold == 0) missThreshold = 2 + random.nextInt(2);
            if (missCount >= missThreshold) {
                String phrase = MISS_PHRASES[random.nextInt(MISS_PHRASES.length)];
                String message = "! " + String.format(phrase, living.getName().getString(), missCount);
                if (mc.getNetworkHandler() != null) {
                    mc.getNetworkHandler().sendChatMessage(message);
                }
                missCount = 0;
                missThreshold = 0;
            }
            swingFlag = false;
        } else if (dt >= 400L) {
            swingFlag = false;
        }
    }

    private boolean isFlyingAway(LivingEntity target) {
        if (!target.isGliding()) return false;
        Vec3d pos = target.getEntityPos();
        Vec3d prev = new Vec3d(target.lastX, target.lastY, target.lastZ);
        Vec3d ahead = pos.add(pos.subtract(prev));
        return mc.player.getEntityPos().squaredDistanceTo(ahead)
                > mc.player.getEntityPos().squaredDistanceTo(pos);
    }

    // ------------------------------------------------------------------ modes

    public void targetDefault(LivingEntity base) {
        Vec3d targetPos = base.getEntityPos();
        Vec3d aim;
        if (canPredict(base)) {
            double factor = MathHelper.clamp(predictNormal.get().floatValue(), 0.2F, 12.0F);
            Vec3d predicted = predictOffset(base, factor);
            aim = targetPos.add(0, base.getHeight() * 0.9, 0).add(predicted);
            predictedPos = aim;
        } else {
            predictedPos = null;
            aim = targetPos;
        }
        setRotationTo(aim);
    }

    public void overtakingElytra(LivingEntity base) {
        boolean leave = isFlyOutCondition();
        boolean active = rotationPhase != 0 || leave;
        Vec3d targetPos = base.getEntityPos();
        Vec3d center = targetPos.add(0, base.getHeight() / 2.0, 0);
        Vec3d finalPos;

        if (active) {
            Vec3d aim;
            if (leave) {
                aim = resolverEvasionPos(base);
                predictedPos = null;
            } else {
                Vec3d dir = dirList.isEmpty() || directionIndex >= dirList.size()
                        ? new Vec3d(0, 1, 0) : dirList.get(directionIndex);
                aim = center.add(dir.normalize().multiply(DIRECTION_DISTANCE));
            }
            Vec3d cand = findClosestValidPosAround(aim, 10.0);
            if (cand != null && !isCollision(cand, 0.1) && isValidFlyPosition(cand)) {
                trueFireWork = true;
                finalPos = cand;
            } else {
                finalPos = new Vec3d(aim.x, mc.player.getY() + 1.0, aim.z);
                if (isCollision(finalPos, 0.1)) {
                    finalPos = new Vec3d(finalPos.x, mc.player.getY() + 4.0, finalPos.z);
                }
            }
            if (mc.player.getEntityPos().squaredDistanceTo(finalPos) < 1.0) {
                rotationPhase = 0;
            }
        } else if (canPredict(base)) {
            double factor = MathHelper.clamp(predictAdvanced.get().floatValue(), 0.2F, 12.0F);
            Vec3d predicted = predictOffset(base, factor);
            finalPos = targetPos.add(0, base.getHeight() * 0.9, 0).add(predicted);
            predictedPos = finalPos;
        } else {
            predictedPos = null;
            double heightOffset = base.isOnGround() ? 1.4 : Math.max(1.0, base.getHeight() * 0.8);
            finalPos = targetPos.add(0, heightOffset, 0);
        }

        if (avoidWalls.get() && (isCollision(finalPos, 0.12)
                || isPathObstructed(mc.player.getEntityPos(), finalPos))) {
            Vec3d c2 = findClosestValidPosAround(finalPos, 5.0);
            finalPos = c2 != null && !isCollision(c2, 0.1)
                    ? c2
                    : new Vec3d(finalPos.x, Math.max(finalPos.y, mc.player.getY() + 5.0), finalPos.z);
        }
        if (avoidWalls.get()) {
            finalPos = adjustTrajectory(mc.player.getEntityPos(), finalPos);
        }
        setRotationTo(finalPos);
    }

    private Vec3d predictOffset(LivingEntity base, double factor) {
        Vec3d motion = new Vec3d(
                base.getX() - base.lastX, base.getY() - base.lastY, base.getZ() - base.lastZ);
        Vec3d predicted = motion.multiply(factor * 1.5);
        if (predicted.lengthSquared() < 0.0001) {
            predicted = base.getRotationVec(1.0F).normalize().multiply(factor);
        }
        return predicted;
    }

    private boolean canPredict(LivingEntity base) {
        if (!predictEnabled.get()) return false;
        double bps = targetBps(base);
        return bps >= 20.0 && !mc.player.isTouchingWater() && !mc.player.isSubmergedInWater();
    }

    private double targetBps(LivingEntity entity) {
        double dx = entity.getX() - entity.lastX;
        double dy = entity.getY() - entity.lastY;
        double dz = entity.getZ() - entity.lastZ;
        return Math.sqrt(dx * dx + dy * dy + dz * dz) * 20.0;
    }

    private Vec3d resolverEvasionPos(LivingEntity target) {
        Vec3d from = mc.player.getEntityPos();
        Vec3d toT = target.getEntityPos().subtract(from);
        if (toT.lengthSquared() < 0.0001) {
            toT = mc.player.getRotationVec(1.0F).multiply(-1.0);
        }
        Vec3d dirN = toT.normalize();
        Vec3d perp = new Vec3d(-dirN.z, 0, dirN.x);
        perp = perp.lengthSquared() < 1e-4 ? new Vec3d(1, 0, 0) : perp.normalize();
        Vec3d perp2 = new Vec3d(perp.z, 0, -perp.x);
        perp2 = perp2.lengthSquared() < 1e-4 ? new Vec3d(1, 0, 0) : perp2.normalize();
        long bucket = (long) Math.floor(System.currentTimeMillis() / 65.0);
        double sign = bucket % 2L == 0L ? 1.0 : -1.0;
        double f = (bucket % 3L) - 1.0;
        double forward = DIRECTION_DISTANCE * 2.35;
        double side = DIRECTION_DISTANCE * 2.4;
        long mod4 = Math.floorMod(bucket, 4L);
        double upY = 2.5 + (mod4 == 0L ? 5.4 : mod4 == 2L ? 4.2 : 2.9);
        return from
                .add(dirN.multiply(forward))
                .add(perp.multiply(sign * side))
                .add(perp2.multiply(f * side * 0.65))
                .add(0, upY, 0);
    }

    public void nextPhase(LivingEntity target) {
        if (mc.player == null || target == null) return;
        lastPhaseTime = System.currentTimeMillis();
        rotationPhase = 1;

        if (fakeLag.get()) {
            flushPackets();
            fakeLagActive = false;
            lagTickCounter = 0;
            fakeLagBox = mc.player.getBoundingBox();
        }

        List<Vec3d> newDirections = buildDirectionList();
        int size = newDirections.size();
        if (size == 0) {
            dirList = newDirections;
            directionIndex = 0;
            return;
        }
        int oldIndex = -1;
        Vec3d oldDir = null;
        if (!dirList.isEmpty() && directionIndex >= 0 && directionIndex < dirList.size()) {
            oldDir = dirList.get(directionIndex);
        }
        if (oldDir != null) {
            for (int i = 0; i < size; i++) {
                Vec3d v = newDirections.get(i);
                if (Double.compare(v.x, oldDir.x) == 0 && Double.compare(v.y, oldDir.y) == 0
                        && Double.compare(v.z, oldDir.z) == 0) {
                    oldIndex = i;
                    break;
                }
            }
        }
        int candidateIndex = oldIndex == -1 ? 0 : (oldIndex + 1) % size;
        int chosenIndex = candidateIndex;
        Vec3d targetPos = target.getEntityPos();
        for (int attempt = 0; attempt < size; attempt++) {
            Vec3d dir = newDirections.get(candidateIndex);
            Vec3d candCenter = targetPos.add(dir.normalize().multiply(DIRECTION_DISTANCE));
            Vec3d cand = findClosestValidPosAround(candCenter, 4.5);
            Vec3d checkPos = cand != null ? cand
                    : new Vec3d(candCenter.x, Math.max(candCenter.y, mc.player.getY() + 6.0), candCenter.z);
            boolean blocked = avoidWalls.get()
                    && (isPathObstructed(mc.player.getEyePos(), checkPos) || isCollision(checkPos, 0.1));
            if (!blocked && isValidFlyPosition(checkPos) && !isCollision(checkPos, 0.1)) {
                chosenIndex = candidateIndex;
                break;
            }
            candidateIndex = (candidateIndex + 1) % size;
        }
        dirList = newDirections;
        directionIndex = chosenIndex;
    }

    private boolean isFlyOutCondition() {
        boolean lowHp = mc.player.getHealth() <= 4.0F && flyOutTriggers.get("Мало здоровья");
        boolean usingItem = mc.player.isUsingItem()
                && !mc.player.getActiveItem().isOf(Items.SHIELD)
                && flyOutTriggers.get("При поедании");
        boolean byBind = !flyOutBind.hidden.get() && bindHeld;
        return flyOutEnabled.get() && (lowHp || usingItem || byBind);
    }

    public boolean isDefensiveActive() {
        return defensiveActive;
    }

    public boolean isLastDefensive() {
        return lastDefensive;
    }

    /** Last aim angles handed to the aura this tick (its attack raycast uses them). */
    public float lastAimYaw;
    public float lastAimPitch;

    private void setRotationTo(Vec3d aim) {
        double dx = aim.x - mc.player.getX();
        double dy = aim.y - (mc.player.getY() + mc.player.getEyeHeight(mc.player.getPose()));
        double dz = aim.z - mc.player.getZ();
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        lastAimYaw = yaw;
        lastAimPitch = pitch;
        SilentRotation.use(this);
        SilentRotation.setRotation(yaw, pitch);
    }

    // ------------------------------------------------------------------ geometry

    private Vec3d findClosestValidPosAround(Vec3d center, double radius) {
        if (mc.player == null || mc.world == null) return null;
        Vec3d from = mc.player.getEntityPos();
        double f = Math.min(radius, 4.5);
        double[] radii = {0.0, 1.0, 2.0, 3.0, f};
        double[] heights = {0.0, 0.9, 1.8, -0.6};
        Vec3d best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (double r : radii) {
            int anglesCount = r < 0.2 ? 1 : 8;
            for (double h : heights) {
                for (int a = 0; a < anglesCount; a++) {
                    double angle = anglesCount == 1 ? 0.0 : a * Math.PI * 2.0 / anglesCount;
                    Vec3d candidate = new Vec3d(center.x + Math.cos(angle) * r,
                            center.y + h, center.z + Math.sin(angle) * r);
                    if (!isValidFlyPosition(candidate)) continue;
                    if (isCollision(candidate, 0.1)) continue;
                    if (!isLineClear(from, candidate)) continue;
                    double distSqFrom = from.squaredDistanceTo(candidate);
                    if (distSqFrom > 2.5 && !segmentsClear(from, candidate, 0.08,
                            MathHelper.clamp((int) (distSqFrom * 1.2), 3, 8))) {
                        continue;
                    }
                    double distSq = candidate.squaredDistanceTo(center);
                    if (distSq < bestDistSq) {
                        bestDistSq = distSq;
                        best = candidate;
                    }
                }
            }
        }
        return best;
    }

    private boolean isCollision(Vec3d pos, double inset) {
        if (mc.world == null || mc.player == null) return true;
        double hw = mc.player.getWidth() / 2.0;
        double h = mc.player.getHeight();
        Box box = new Box(pos.x - hw + inset, pos.y + inset, pos.z - hw + inset,
                pos.x + hw - inset, pos.y + h - inset, pos.z + hw - inset);
        return !mc.world.getOtherEntities(mc.player, box).isEmpty();
    }

    private boolean isValidFlyPosition(Vec3d pos) {
        if (isCollision(pos, 0.12)) return false;
        double hw = mc.player.getWidth() / 2.0;
        double h = mc.player.getHeight();
        Vec3d[] offsets = {
                new Vec3d(0, 0, 0),
                new Vec3d(0, h / 2.0, 0),
                new Vec3d(0, -0.5, 0),
                new Vec3d(hw, 0, 0),
                new Vec3d(-hw, 0, 0),
                new Vec3d(0, 0, hw),
                new Vec3d(0, 0, -hw)
        };
        for (Vec3d off : offsets) {
            if (isCollision(pos.add(off), 0.1)) return false;
        }
        if (isCollision(pos.add(0, h + 0.3, 0), 0.1)) return false;
        int topY = mc.world.getTopY(Heightmap.Type.WORLD_SURFACE,
                new BlockPos(MathHelper.floor(pos.x), 0, MathHelper.floor(pos.z)));
        return !(pos.y < topY - 10);
    }

    private boolean isLineClear(Vec3d a, Vec3d b) {
        double h = mc.player.getHeight();
        double[] heights = {0.0, h * 0.35, h * 0.7};
        for (double off : heights) {
            var hit = mc.world.raycast(new RaycastContext(
                    a.add(0, off, 0), b.add(0, off, 0),
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
            if (hit.getType() == HitResult.Type.MISS) return true;
        }
        return false;
    }

    private boolean isPathObstructed(Vec3d a, Vec3d b) {
        if (mc.world == null || mc.player == null) return true;
        if (!isLineClear(a, b)) return true;
        int steps = MathHelper.clamp((int) (a.squaredDistanceTo(b) * 1.1), 3, 10);
        return !segmentsClear(a, b, 0.08, steps);
    }

    private boolean segmentsClear(Vec3d a, Vec3d b, double inset, int steps) {
        if (steps <= 1) return !isCollision(b, inset);
        int stride = steps > 10 ? 2 : 1;
        for (int k = 1; k <= steps; k += stride) {
            Vec3d point = a.lerp(b, (double) k / steps);
            if (isCollision(point, inset)) return false;
        }
        return steps % stride == 0 || !isCollision(b, inset);
    }

    private Vec3d adjustTrajectory(Vec3d start, Vec3d end) {
        Vec3d delta = end.subtract(start);
        double dist = delta.length();
        if (dist < 0.2) return end;
        Vec3d dir = delta.normalize();
        double maxScan = Math.min(14.0, Math.max(5.0, dist));
        Vec3d blocked = null;
        for (double f = 0.8; f <= maxScan; f += 0.6) {
            Vec3d point = start.add(dir.multiply(f));
            if (isCollision(point, 0.08) || isPathObstructed(start, point)) {
                blocked = point;
                break;
            }
        }
        if (blocked == null) return end;
        Vec3d perp = new Vec3d(-dir.z, 0, dir.x);
        perp = perp.lengthSquared() < 1e-4 ? new Vec3d(1, 0, 0) : perp.normalize();
        Vec3d[] candidates = {
                blocked.add(perp.multiply(4.5)).add(0, 2.4, 0),
                blocked.add(perp.multiply(-4.5)).add(0, 2.4, 0),
                blocked.add(perp.multiply(6.0)).add(0, 3.2, 0),
                blocked.add(perp.multiply(-6.0)).add(0, 3.2, 0),
                blocked.add(0, 7.8, 0),
                blocked.add(dir.multiply(4.5)).add(0, 5.2, 0),
                start.add(0, 8.0, 0)
        };
        for (Vec3d candidate : candidates) {
            if (isValidFlyPosition(candidate) && !isCollision(candidate, 0.08)
                    && isLineClear(start, candidate) && segmentsClear(start, candidate, 0.08, 8)) {
                return candidate;
            }
        }
        Vec3d fallback = findClosestValidPosAround(blocked.add(0, 4.5, 0), 4.0);
        return fallback != null ? fallback : end.add(0, 4.0, 0);
    }
}
