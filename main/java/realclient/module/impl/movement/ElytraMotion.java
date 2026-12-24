package realclient.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.EntityPosition;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInputC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.world.ClientWorld;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventUpdate;
import realclient.event.player.EventInput;
import realclient.event.player.EventPreMotion;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.combat.ElytraTarget;
import realclient.module.impl.combat.aura.AttackAura;
import realclient.utils.network.NetworkUtils;

/**
 * Skycore Elytra Motion port: stops elytra movement near aura targets. While
 * gliding inside the stopping window (distance to the target, current or
 * predicted by last tick's movement), movement input is cleared and the player
 * is held in place. With "Bypass Rw" the hold additionally suppresses outgoing
 * movement packets and sends silent empty-input / sprint packets, restoring
 * position, velocity and sprint state on release. Server position corrections
 * are folded into the held anchor (before/restore correction pair).
 */
@IModule(name = "ElytraMotion", description = "Stops elytra movement near aura targets", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public class ElytraMotion extends Module {

    public static ElytraMotion INSTANCE;

    private final SliderSetting distance = new SliderSetting("Дистанция", 1.5, 1.0, 3.0, 0.1);
    private final BooleanSetting bypass = new BooleanSetting("Bypass Rw", false);

    private boolean freezing;
    private boolean holdActive;
    private Vec3d anchor;
    private Vec3d savedDelta = Vec3d.ZERO;
    private Vec3d savedVelocity = Vec3d.ZERO;
    private float savedYaw;
    private float savedPitch;
    private boolean savedOnGround;
    private boolean improveFreezeLatch;
    private Packet<?> allowedPacket;
    private boolean correctionPending;
    private ClientPlayerEntity owner;
    private ClientWorld levelIdentity;
    private ClientPlayNetworkHandler connectionIdentity;

    public ElytraMotion() {
        INSTANCE = this;
        addSettings(distance, bypass);
    }

    public static ElytraMotion getInstance() {
        return INSTANCE;
    }

    @Override
    public void onEnable() {
        clearState();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        if (holdActive) {
            releaseBypass(true);
        }
        clearState();
        super.onDisable();
    }

    private void clearState() {
        freezing = false;
        holdActive = false;
        anchor = null;
        savedDelta = Vec3d.ZERO;
        savedVelocity = Vec3d.ZERO;
        improveFreezeLatch = false;
        correctionPending = false;
        owner = null;
        levelIdentity = null;
        connectionIdentity = null;
    }

    /** gj.hold.matches(player, level, connection): the hold only applies to the captured session. */
    private boolean matches(ClientPlayerEntity player) {
        return anchor != null && player != null && player == owner
                && mc.world == levelIdentity && mc.getNetworkHandler() == connectionIdentity;
    }

    private LivingEntity auraTarget() {
        AttackAura aura = AttackAura.getInstance();
        return aura != null ? aura.getTarget() : null;
    }

    private boolean inStoppingWindow(ClientPlayerEntity player, LivingEntity target, Vec3d delta) {
        double limit = distance.get();
        Vec3d eye = player.getEyePos();
        if (closestPoint(eye, target.getBoundingBox()).distanceTo(eye) <= limit) {
            return true;
        }
        Vec3d targetDelta = target.getEntityPos().subtract(target.lastX, target.lastY, target.lastZ);
        Vec3d predictedEye = eye.add(delta);
        Box moved = target.getBoundingBox().offset(targetDelta);
        return closestPoint(predictedEye, moved).distanceTo(predictedEye) <= limit;
    }

    private static Vec3d closestPoint(Vec3d point, Box box) {
        return new Vec3d(
                MathHelper.clamp(point.x, box.minX, box.maxX),
                MathHelper.clamp(point.y, box.minY, box.maxY),
                MathHelper.clamp(point.z, box.minZ, box.maxZ));
    }

    @EventInit
    public void onPreTick(EventUpdate event) {
        if (mc.player == null || mc.world == null || mc.getNetworkHandler() == null) {
            clearState();
            return;
        }
        ClientPlayerEntity player = mc.player;
        if (!player.isAlive()) {
            clearState();
            return;
        }

        if (correctionPending) {
            correctionPending = false;
            restoreAfterServerCorrection(player);
        }

        LivingEntity target = auraTarget();
        ElytraTarget elytraTarget = ElytraTarget.getInstance();
        boolean compatible = elytraTarget == null || elytraTarget.isMotionCompatible(target);
        boolean inWindow = player.isGliding() && target != null && compatible
                && inStoppingWindow(player, target, player.getVelocity());

        if (!inWindow) {
            if (freezing || holdActive) {
                releaseBypass(true);
            }
            freezing = false;
            return;
        }

        AirStuck airStuck = AirStuck.getInstance();
        boolean airFrozen = airStuck != null && airStuck.isFrozen();

        if (bypass.get()) {
            if (!airFrozen) {
                if (!holdActive) {
                    beginHold(player);
                    sendAllowed(new PlayerInputC2SPacket(PlayerInput.DEFAULT));
                    if (player.isSprinting()) {
                        sendAllowed(new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.STOP_SPRINTING));
                    }
                }
                freezeClientState(player);
            } else {
                freezeClientState(player);
            }
        } else {
            setImproveFreezeActive(true);
            freezing = true;
            if (anchor == null) {
                anchor = player.getEntityPos();
                savedVelocity = player.getVelocity();
                owner = player;
                levelIdentity = mc.world;
                connectionIdentity = mc.getNetworkHandler();
            }
            savedDelta = player.getVelocity();
            freezeClientState(player);
        }
    }

    private void beginHold(ClientPlayerEntity player) {
        owner = player;
        levelIdentity = mc.world;
        connectionIdentity = mc.getNetworkHandler();
        anchor = player.getEntityPos();
        savedVelocity = player.getVelocity();
        savedDelta = player.getVelocity();
        savedYaw = player.getYaw();
        savedPitch = player.getPitch();
        savedOnGround = player.isOnGround();
        holdActive = true;
        freezing = true;
        setImproveFreezeActive(true);
    }

    private void freezeClientState(ClientPlayerEntity player) {
        if (player == null || anchor == null) return;
        if (bypass.get() && !matches(player)) return;
        if (!bypass.get() && !freezing) return;
        player.setVelocity(Vec3d.ZERO);
        player.setPos(anchor.x, anchor.y, anchor.z);
        player.lastX = anchor.x;
        player.lastY = anchor.y;
        player.lastZ = anchor.z;
        player.fallDistance = 0.0;
    }

    private void releaseBypass(boolean restore) {
        if (!holdActive) {
            freezing = false;
            setImproveFreezeActive(false);
            return;
        }
        holdActive = false;
        freezing = false;
        setImproveFreezeActive(false);

        ClientPlayerEntity player = mc.player;
        if (restore && player != null && anchor != null) {
            player.setPos(anchor.x, anchor.y, anchor.z);
            player.lastX = anchor.x;
            player.lastY = anchor.y;
            player.lastZ = anchor.z;
            player.setVelocity(savedVelocity);
            player.setOnGround(savedOnGround);
            PlayerInput input = player.input != null ? player.input.playerInput : PlayerInput.DEFAULT;
            sendAllowed(new PlayerInputC2SPacket(input));
            sendAllowed(new ClientCommandC2SPacket(player,
                    player.isSprinting() ? ClientCommandC2SPacket.Mode.START_SPRINTING
                            : ClientCommandC2SPacket.Mode.STOP_SPRINTING));
        }
        anchor = null;
    }

    private void setImproveFreezeActive(boolean active) {
        if (improveFreezeLatch == active) return;
        improveFreezeLatch = active;
        if (active) {
            savedDelta = Vec3d.ZERO;
        }
    }

    private void sendAllowed(Packet<?> packet) {
        Packet<?> previous = allowedPacket;
        allowedPacket = packet;
        try {
            NetworkUtils.sendSilentPacket(packet);
        } finally {
            allowedPacket = previous;
        }
    }

    /** Skycore gi pre-motion hook (bi event): re-apply the freeze right before movement packets. */
    @EventInit
    public void onPreMotion(EventPreMotion event) {
        if (!enable || mc.player == null) return;
        if (freezing || holdActive) {
            freezeClientState(mc.player);
        }
    }

    public boolean interceptOutgoing(Packet<?> packet) {
        if (!enable) return false;
        if (!holdActive || !bypass.get()) return false;
        if (mc.player == null || !matches(mc.player)) return false;
        if (packet == allowedPacket) return false;
        if (packet instanceof PlayerMoveC2SPacket || packet instanceof PlayerInputC2SPacket) {
            return true;
        }
        return false;
    }

    public void beforeServerCorrection(PlayerPositionLookS2CPacket packet) {
        if (!holdActive || mc.player == null) return;
        try {
            Vec3d corrected = EntityPosition.apply(
                    EntityPosition.fromEntity(mc.player), packet.change(), packet.relatives()).position();
            anchor = corrected;
            correctionPending = true;
        } catch (Throwable ignored) {
        }
    }

    public void restoreAfterServerCorrection(ClientPlayerEntity player) {
        if (player != null && holdActive) {
            freezeClientState(player);
        }
    }

    @EventInit
    public void onInput(EventInput event) {
        if (!freezing) return;
        event.setForward(0.0F);
        event.setStrafe(0.0F);
        event.setJump(false);
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (event.isSend()) {
            if (interceptOutgoing(event.getPacket())) {
                event.cancel();
            }
        } else if (event.getPacket() instanceof PlayerPositionLookS2CPacket correction) {
            beforeServerCorrection(correction);
        }
    }

    public boolean isFreezing() {
        return freezing && enable;
    }

    public boolean isBypassFrozen() {
        return enable && bypass.get() && holdActive;
    }
}
