package vesence.module.impl.movement;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.KeepAliveC2SPacket;
import net.minecraft.util.Util;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import vesence.event.EventInit;
import vesence.event.impl.EventPacket;
import vesence.event.impl.EventUpdate;
import vesence.event.render.EventRender3D;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.MultiBooleanSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.module.impl.combat.newreleon.NEWAttackAura;
import vesence.utils.network.NetworkUtils;
import vesence.utils.phobia.PhobiaRotation;
import vesence.zenith.ZWorldRender;

/**
 * ElytraTarget 2 ported from ExoWare's ElytraTarget (separate module, the original
 * ElytraTarget stays untouched): Normal (predict chase) and Advanced (evasion
 * directions after a hit, resolver pitch/yaw evasion, fake-lag packet buffering,
 * timed firework use, wall avoidance and defensive leave conditions).
 * Rotations go through our silent pipeline with ExoWare's setSmooth math
 * (smooth 1.15, yaw step 140, pitch step 40, GCD quantization).
 */
@IModule(name = "ElytraTarget 2", description = "Target players to elytra!", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public final class ElytraTarget2 extends Module {

    public final ModeSetting mode = new ModeSetting("Тип", "Обычный", "Обычный", "Продвинутый");

    private final SliderSetting sila = new SliderSetting("Отлёт", 8.0, 5.0, 40.0, 1.0)
            .hidden(() -> !mode.is("Продвинутый"));
    private final SliderSetting silaTime = new SliderSetting("Время отлёта", 400.0, 200.0, 1000.0, 10.0)
            .hidden(() -> !mode.is("Продвинутый"));

    private final BooleanSetting perelet = new BooleanSetting("Перелёт", true);
    private final SliderSetting predict = new SliderSetting("Предикт", 2.6, 0.1, 6.0, 0.1)
            .hidden(() -> !perelet.get());

    private final BooleanSetting leaveHP = new BooleanSetting("Улетать", true)
            .hidden(() -> !mode.is("Продвинутый"));
    private final MultiBooleanSetting leaveList = new MultiBooleanSetting("Улетать при",
            new BooleanSetting("Мало здоровья", true),
            new BooleanSetting("При исп. предмета", true),
            new BooleanSetting("Отжим щита", false))
            .hidden(() -> !(leaveHP.get() && mode.is("Продвинутый")));

    private final BooleanSetting resolver = new BooleanSetting("Resolver уклонение", true)
            .hidden(() -> !mode.is("Продвинутый"));
    private final SliderSetting resolverStrength = new SliderSetting("Сила резольвера", 12.0, 4.0, 30.0, 1.0)
            .hidden(() -> !(resolver.get() && mode.is("Продвинутый")));

    public final BooleanSetting prefer = new BooleanSetting("Менять направление", true)
            .hidden(() -> !mode.is("Продвинутый"));

    private final MultiBooleanSetting preferDir = new MultiBooleanSetting("Направление",
            new BooleanSetting("Север", true),
            new BooleanSetting("Юг", true),
            new BooleanSetting("Запад", true),
            new BooleanSetting("Восток", true),
            new BooleanSetting("Верх", true),
            new BooleanSetting("Вниз", true))
            .hidden(() -> !(mode.is("Продвинутый") && prefer.get()));

    private final BooleanSetting avoidWalls = new BooleanSetting("Избегать стены", true)
            .hidden(() -> !mode.is("Продвинутый"));
    private final BooleanSetting firework = new BooleanSetting("Отправка фейерверков", true)
            .hidden(() -> !mode.is("Продвинутый"));
    private final SliderSetting fireworkTime = new SliderSetting("Время отправки", 800.0, 100.0, 2000.0, 10.0)
            .hidden(() -> !(firework.get() && mode.is("Продвинутый")));

    private final BooleanSetting fakelags = new BooleanSetting("Fake Lags", true)
            .hidden(() -> !mode.is("Продвинутый"));
    private final SliderSetting fakelagsDistance = new SliderSetting("Дистанция флагера", 10.0, 5.0, 20.0, 0.5)
            .hidden(() -> !(fakelags.get() && mode.is("Продвинутый")));
    private final SliderSetting fakelagsMaxDistance = new SliderSetting("Макс дистанция флагера", 30.0, 15.0, 50.0, 1.0)
            .hidden(() -> !(fakelags.get() && mode.is("Продвинутый")));

    private final CopyOnWriteArrayList<Packet<?>> packetBuffer = new CopyOnWriteArrayList<>();
    private boolean isAccumulatingPackets;
    private boolean wasInFarRange;
    private LivingEntity currentTarget;
    private Vec3d defensivePos;
    private long defensiveAt;

    private final BooleanSetting visual = new BooleanSetting("Рендерить позицию", false);

    boolean defensiveActive;
    boolean lastDefensive;

    private int rotationPhase;
    private int directionIndex;
    private long lastHitTime;
    private LivingEntity lastTarget;

    private long targetLastAttackTime;

    private final Map<String, Vec3d> namedDirections = Map.of(
            "Север", new Vec3d(0, 0, -1),
            "Юг", new Vec3d(0, 0, 1),
            "Запад", new Vec3d(-1, 0, 0),
            "Восток", new Vec3d(1, 0, 0),
            "Верх", new Vec3d(0, 1, 0),
            "Вниз", new Vec3d(0, -1, 0)
    );

    private List<Vec3d> airDirections = new ArrayList<>();

    private long lastFireworkAt;
    public boolean trueFireWork;

    private int x;
    private int y;
    private int z;

    private float smoothYaw;
    private float smoothPitch;
    private boolean hasSmooth;

    public static ElytraTarget2 INSTANCE;

    public ElytraTarget2() {
        INSTANCE = this;
        addSettings(new Setting[]{mode,
                sila, silaTime,
                perelet, predict,
                leaveHP, leaveList,
                resolver, resolverStrength,
                prefer, preferDir,
                avoidWalls,
                firework, fireworkTime,
                fakelags, fakelagsDistance, fakelagsMaxDistance,
                visual
        });
    }

    @Override
    public void onEnable() {
        rebuildAirDirections();
        packetBuffer.clear();
        isAccumulatingPackets = false;
        wasInFarRange = false;
        currentTarget = null;
        defensivePos = null;
        hasSmooth = false;
        super.onEnable();
    }

    @Override
    public void onDisable() {
        sendBufferedPackets();
        isAccumulatingPackets = false;
        wasInFarRange = false;
        currentTarget = null;
        defensivePos = null;
        super.onDisable();
    }

    private void rebuildAirDirections() {
        airDirections.clear();
        boolean isFlying = mc.player != null && mc.player.isGliding();

        for (String name : namedDirections.keySet()) {
            if (!preferDir.get(name)) continue;
            if (name.equals("Вниз") && !isFlying) continue;
            Vec3d dir = namedDirections.get(name);
            if (dir != null) airDirections.add(dir);
        }

        if (airDirections.isEmpty()) {
            for (Map.Entry<String, Vec3d> entry : namedDirections.entrySet()) {
                if (entry.getKey().equals("Вниз") && !isFlying) continue;
                airDirections.add(entry.getValue());
            }
        }
        if (directionIndex >= airDirections.size()) directionIndex = 0;
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (!mode.is("Продвинутый") || mc.player == null || !mc.player.isGliding()) return;
        handlePacketEvent(event);
    }

    private void handlePacketEvent(EventPacket packetEvent) {
        if (!fakelags.get() || !(packetEvent.getPacket() instanceof Packet)) return;
        if (isAccumulatingPackets && packetEvent.isSend() && !(packetEvent.getPacket() instanceof KeepAliveC2SPacket)) {
            packetBuffer.add(packetEvent.getPacket());
            packetEvent.cancel();
        }
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null) return;
        if (mc.player.isGliding()) {
            if (mode.is("Продвинутый")) {
                updateFakeLagsState();

                if (firework.get()) {
                    long now = Util.getMeasuringTimeMs();
                    if (now - lastFireworkAt >= fireworkTime.get().longValue()) {
                        // Fireworks are spent only while the aura actually holds a target.
                        if (trueFireWork && currentAuraTarget() != null) {
                            vesence.utils.phobia.combat.CombatItemUse.use();
                        }
                        lastFireworkAt = now;
                    }
                }
            }

            defensiveActive = shouldLeave();
            lastDefensive = defensiveActive;

            if (resolver.get() && rotationPhase != 0 && mode.is("Продвинутый")) {
                float evadePitch = (float) (Math.sin(System.currentTimeMillis() / 100.0) * resolverStrength.get().floatValue());
                float evadeYaw = (float) (Math.cos(System.nanoTime() / 100.0) * resolverStrength.get().floatValue());
                float cy = PhobiaRotation.getServerYaw();
                float cp = PhobiaRotation.getServerPitch();
                PhobiaRotation.use(this);
                PhobiaRotation.setRotation(cy + evadeYaw, MathHelper.clamp(cp + evadePitch, -89.9F, 89.9F));
            }

            if (rotationPhase != 0 && System.currentTimeMillis() - lastHitTime > silaTime.get().floatValue()) {
                rotationPhase = 0;
            }

            // Rotation is driven by the aura itself (handleRotation below, consulted
            // from NEWAttackAura like ExoWare's handleElytraRotation) — this update
            // only maintains fakeLags/firework/resolver/phase state, as in the original.
        }
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        if (visual.get() && mode.is("Продвинутый") && mc.player != null && mc.player.isGliding() && currentAuraTarget() != null) {
            BlockPos pos = new BlockPos(x, y, z);
            ZWorldRender.queue(new Box(pos).contract(0.01), 0xFF80FF80);
        }
        if (defensivePos != null && fakelags.get() && isAccumulatingPackets) {
            ZWorldRender.queue(new Box(defensivePos, defensivePos.add(0.6, 1.8, 0.6)),
                    vesence.renderengine.render.Renderer2D.ColorUtil.getClientColor() | 0x60000000);
        }
        ZWorldRender.flush(event);
    }

    /**
     * ExoWare AttackAura.handleElytraRotation equivalent: the aura asks this module
     * to drive the rotation for its target; returns true when it took over.
     */
    public boolean handleRotation(LivingEntity t) {
        if (!enable || mc.player == null || !mc.player.isGliding() || t == null) return false;
        if (mode.is("Продвинутый")) {
            overtakingElytra(t, false);
        } else {
            targetDefault(t, false);
        }
        return true;
    }

    public static boolean rotate(LivingEntity t) {
        ElytraTarget2 module = INSTANCE;
        return module != null && module.handleRotation(t);
    }

    private LivingEntity currentAuraTarget() {
        return NEWAttackAura.target;
    }

    private void updateFakeLagsState() {
        if (!fakelags.get()) {
            if (isAccumulatingPackets) {
                sendBufferedPackets();
                isAccumulatingPackets = false;
            }
            return;
        }

        boolean isFlying = mc.player.isGliding();
        LivingEntity target = currentAuraTarget();
        boolean hasTarget = target != null;

        if (target != null && !target.equals(currentTarget)) {
            currentTarget = target;
            if (isAccumulatingPackets) {
                sendBufferedPackets();
            }
        }

        if (!isFlying || !hasTarget || perelet.get() || defensiveActive) {
            if (isAccumulatingPackets) {
                sendBufferedPackets();
                isAccumulatingPackets = false;
            }
            wasInFarRange = false;
            defensivePos = null;
            return;
        }

        double distanceToTarget = mc.player.getEntityPos().distanceTo(target.getEntityPos());
        double triggerDistance = fakelagsDistance.get().doubleValue();
        double maxDistance = fakelagsMaxDistance.get().doubleValue();

        if (distanceToTarget > maxDistance) {
            if (isAccumulatingPackets) {
                sendBufferedPackets();
                isAccumulatingPackets = false;
            }
            wasInFarRange = false;
            defensivePos = null;
            return;
        }
        if (distanceToTarget > triggerDistance && distanceToTarget <= maxDistance) {
            if (!isAccumulatingPackets) {
                isAccumulatingPackets = true;
                defensivePos = mc.player.getEntityPos();
                defensiveAt = Util.getMeasuringTimeMs();
            }
            wasInFarRange = true;
        } else if (distanceToTarget <= triggerDistance && wasInFarRange) {
            sendBufferedPackets();
            isAccumulatingPackets = false;
            wasInFarRange = false;
            defensivePos = null;
        } else if (distanceToTarget <= triggerDistance) {
            isAccumulatingPackets = false;
            wasInFarRange = false;
            defensivePos = null;
        }

        if (isAccumulatingPackets && Util.getMeasuringTimeMs() - defensiveAt >= 1500L) {
            sendBufferedPackets();
            isAccumulatingPackets = true;
            defensiveAt = Util.getMeasuringTimeMs();
        }
    }

    private void sendBufferedPackets() {
        if (packetBuffer.isEmpty()) return;
        for (Packet<?> packet : packetBuffer) {
            NetworkUtils.sendSilentPacket(packet);
        }
        packetBuffer.clear();
    }

    public void onTargetAttack(LivingEntity attacker) {
        if (attacker != null && attacker.equals(lastTarget)) {
            targetLastAttackTime = System.currentTimeMillis();
            if (fakelags.get()) {
                sendBufferedPackets();
                isAccumulatingPackets = false;
                wasInFarRange = false;
                defensivePos = null;
            }
        }
    }

    private boolean shouldLeave() {
        if (!mode.is("Продвинутый")) return false;
        boolean lowHP = mc.player.getHealth() <= 4.0F && leaveList.get("Мало здоровья");
        boolean usingItem = mc.player.isUsingItem() && !mc.player.getActiveItem().isOf(Items.SHIELD) && leaveList.get("При исп. предмета");
        return leaveHP.get() && (lowHP || usingItem);
    }

    public void nextPhase(LivingEntity target) {
        lastTarget = target;
        lastHitTime = System.currentTimeMillis();
        rotationPhase = 1;

        if (fakelags.get()) {
            sendBufferedPackets();
            isAccumulatingPackets = false;
            wasInFarRange = false;
            defensivePos = null;
        }

        boolean isFlying = mc.player != null && mc.player.isGliding();
        List<Vec3d> newDirections = new ArrayList<>();
        for (String name : namedDirections.keySet()) {
            if (!preferDir.get(name)) continue;
            if (name.equals("Вниз") && !isFlying) continue;
            Vec3d dir = namedDirections.get(name);
            if (dir != null) newDirections.add(dir);
        }
        if (newDirections.isEmpty()) {
            for (Map.Entry<String, Vec3d> entry : namedDirections.entrySet()) {
                if (entry.getKey().equals("Вниз") && !isFlying) continue;
                newDirections.add(entry.getValue());
            }
        }

        int oldIndexInNew = -1;
        Vec3d oldDir = null;
        if (!airDirections.isEmpty() && directionIndex >= 0 && directionIndex < airDirections.size()) {
            oldDir = airDirections.get(directionIndex);
        }
        if (oldDir != null) {
            for (int i = 0; i < newDirections.size(); i++) {
                Vec3d v = newDirections.get(i);
                if (Double.compare(v.x, oldDir.x) == 0 && Double.compare(v.y, oldDir.y) == 0 && Double.compare(v.z, oldDir.z) == 0) {
                    oldIndexInNew = i;
                    break;
                }
            }
        }

        int size = newDirections.size();
        int candidateIndex = (oldIndexInNew == -1) ? 0 : (oldIndexInNew + 1) % size;
        int attempts = 0;
        int chosenIndex = candidateIndex;

        while (attempts < size) {
            Vec3d dir = newDirections.get(candidateIndex);
            if (resolver.get() && dir.y < 0 && !mc.player.isGliding()) {
                candidateIndex = (candidateIndex + 1) % size;
                attempts++;
                continue;
            }

            Vec3d candidatePos = target.getEntityPos().add(dir.normalize().multiply(sila.get().floatValue()));
            Vec3d tryBetter = findClosestValidPosAround(candidatePos, 4.5);
            Vec3d checkPos = tryBetter != null ? tryBetter : new Vec3d(candidatePos.x, Math.max(candidatePos.y, mc.player.getY() + 6), candidatePos.z);

            if (!(avoidWalls.get() && isObstructed(mc.player.getEyePos(), checkPos)) && isValidFlyPosition(checkPos)) {
                chosenIndex = candidateIndex;
                break;
            }

            candidateIndex = (candidateIndex + 1) % size;
            attempts++;
        }

        airDirections = newDirections;
        directionIndex = chosenIndex;
    }

    public void overtakingElytra(LivingEntity base, boolean attack) {
        boolean leave = shouldLeave();
        boolean inEvasion = rotationPhase != 0 || leave;

        Vec3d targetPos = base.getEntityPos().add(0, base.getHeight() / 2.0, 0);
        Vec3d modifiedPos;

        if (inEvasion) {
            Vec3d dir = airDirections.get(directionIndex);
            double strength = sila.get().floatValue();
            Vec3d candidatePos = targetPos.add(dir.normalize().multiply(strength));
            Vec3d tryBetter = findClosestValidPosAround(candidatePos, 10);
            if (tryBetter != null) {
                trueFireWork = true;
                candidatePos = tryBetter;
            } else {
                candidatePos = new Vec3d(candidatePos.x, Math.max(candidatePos.y, mc.player.getY() + 2), candidatePos.z);
            }
            modifiedPos = candidatePos;

            if (mc.player.getEntityPos().distanceTo(modifiedPos) < 1) {
                rotationPhase = 0;
            }
        } else {
            double bps = targetBps(base);
            boolean canPredict = perelet.get() && bps >= 20.0 && !mc.player.isTouchingWater() && !mc.player.isSubmergedInWater();

            if (canPredict) {
                Vec3d motion = new Vec3d(base.getX() - base.lastX, base.getY() - base.lastY, base.getZ() - base.lastZ);
                double predictFactor = MathHelper.clamp(predict.get().floatValue(), 0.2F, 2.5F);
                Vec3d predicted = motion.multiply(predictFactor * 1.5);

                if (predicted.lengthSquared() < 1.0E-4) {
                    predicted = base.getRotationVec(1.0F).normalize().multiply(predictFactor);
                }
                modifiedPos = base.getEntityPos().add(predicted).add(0, base.getHeight() / 2.0, 0);
            } else {
                modifiedPos = base.getEntityPos().add(0, base.getHeight() / 2.0, 0);
            }
        }

        double dx = modifiedPos.x - mc.player.getX();
        double dy = modifiedPos.y - (mc.player.getY() + mc.player.getEyeHeight(mc.player.getPose()));
        double dz = modifiedPos.z - mc.player.getZ();

        x = (int) modifiedPos.x;
        y = (int) modifiedPos.y;
        z = (int) modifiedPos.z;

        float targetYaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
        float targetPitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));

        applySmooth(targetYaw, targetPitch);
    }

    public void targetDefault(LivingEntity base, boolean attack) {
        Vec3d targetPos = base.getEntityPos();
        double bps = targetBps(base);

        boolean canPredict = perelet.get() && bps >= 20.0 && !mc.player.isTouchingWater() && !mc.player.isSubmergedInWater();

        if (canPredict) {
            Vec3d motion = new Vec3d(base.getX() - base.lastX, base.getY() - base.lastY, base.getZ() - base.lastZ);
            double predictFactor = MathHelper.clamp(predict.get().floatValue(), 0.2F, 2.5F);
            Vec3d predicted = motion.multiply(predictFactor * 1.5);

            if (predicted.lengthSquared() < 1.0E-4) {
                predicted = base.getRotationVec(1.0F).normalize().multiply(predictFactor);
            }
            targetPos = targetPos.add(predicted);
        }

        double diffX = targetPos.x - mc.player.getX();
        double diffY = targetPos.y - (mc.player.getY() + mc.player.getEyeHeight(mc.player.getPose()));
        double diffZ = targetPos.z - mc.player.getZ();

        x = (int) targetPos.x;
        y = (int) targetPos.y;
        z = (int) targetPos.z;

        float yaw = (float) (Math.toDegrees(Math.atan2(diffZ, diffX)) - 90.0F);
        float pitch = (float) (-Math.toDegrees(Math.atan2(diffY, Math.hypot(diffX, diffZ))));

        applySmooth(yaw, pitch);
    }

    private double targetBps(LivingEntity entity) {
        double dx = entity.getX() - entity.lastX;
        double dy = entity.getY() - entity.lastY;
        double dz = entity.getZ() - entity.lastZ;
        return Math.sqrt(dx * dx + dy * dy + dz * dz) * 20.0;
    }

    /** ExoWare RotationController.setSmooth(1.15, 140, 40, gcd) on our silent pipeline. */
    private void applySmooth(float targetYaw, float targetPitch) {
        if (!hasSmooth) {
            smoothYaw = mc.player.getYaw();
            smoothPitch = mc.player.getPitch();
            hasSmooth = true;
        }
        float dYaw = MathHelper.wrapDegrees(targetYaw - smoothYaw);
        float dPitch = targetPitch - smoothPitch;

        float stepYaw = Math.min(Math.max(Math.abs(dYaw), 1.0F), 140.0F);
        float stepPitch = Math.min(Math.max(Math.abs(dPitch), 1.0F), 40.0F);

        float ny = smoothYaw + (dYaw > 0.0F ? stepYaw : -stepYaw) * 1.15F;
        float np = MathHelper.clamp(smoothPitch + (dPitch > 0.0F ? stepPitch : -stepPitch) * 1.15F, -89.9F, 89.9F);

        float gcd = mouseStep();
        if (gcd > 0.0F) {
            ny -= (ny - smoothYaw) % gcd;
            np -= (np - smoothPitch) % gcd;
        }
        smoothYaw = ny;
        smoothPitch = np;
        PhobiaRotation.use(this);
        PhobiaRotation.setRotation(ny, np);
    }

    private static float mouseStep() {
        double sensitivity = mc.options != null ? mc.options.getMouseSensitivity().getValue() : 0.5D;
        float factor = (float) sensitivity * 0.6F + 0.2F;
        return factor * factor * factor * 8.0F * 0.15F;
    }

    private Vec3d findClosestValidPosAround(Vec3d center, double radius) {
        List<Vec3d> offsets = new ArrayList<>();
        for (int y = 2; y >= -1; y--) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0 && y == 0) continue;
                    offsets.add(new Vec3d(dx, y, dz));
                }
            }
        }

        Vec3d best = null;
        double bestDist = Double.MAX_VALUE;

        for (Vec3d offset : offsets) {
            Vec3d candidate = center;
            if (!isValidFlyPosition(candidate)) continue;
            if (isObstructed(mc.player.getEyePos(), candidate)) continue;
            double dist = candidate.squaredDistanceTo(center);
            if (dist < bestDist) {
                best = candidate;
                bestDist = dist;
            }
        }
        return best;
    }

    private boolean isObstructed(Vec3d from, Vec3d to) {
        return mc.world.raycast(new net.minecraft.world.RaycastContext(
                from, to,
                net.minecraft.world.RaycastContext.ShapeType.COLLIDER,
                net.minecraft.world.RaycastContext.FluidHandling.NONE,
                mc.player
        )).getType() != HitResult.Type.MISS;
    }

    private boolean isValidFlyPosition(Vec3d pos) {
        Vec3d head = new Vec3d(pos.x, pos.y + mc.player.getHeight(), pos.z);
        Vec3d feet = new Vec3d(pos.x, pos.y, pos.z);
        boolean obstructedVertically = mc.world.raycast(new net.minecraft.world.RaycastContext(
                head, feet,
                net.minecraft.world.RaycastContext.ShapeType.COLLIDER,
                net.minecraft.world.RaycastContext.FluidHandling.NONE,
                mc.player
        )).getType() != HitResult.Type.MISS;

        int blockX = (int) Math.floor(pos.x);
        int blockY = (int) Math.floor(pos.y);
        int blockZ = (int) Math.floor(pos.z);

        boolean isBlockSolid = mc.world.getBlockState(new BlockPos(blockX, blockY, blockZ)).isOpaqueFullCube();
        int groundY = mc.world.getTopPosition(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING, new BlockPos(blockX, 0, blockZ)).getY();

        boolean belowGround = pos.y < groundY + 1.0;

        return !obstructedVertically && !isBlockSolid && !belowGround;
    }
}
