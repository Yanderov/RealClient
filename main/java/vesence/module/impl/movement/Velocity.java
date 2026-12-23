package vesence.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.util.Util;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import vesence.event.EventInit;
import vesence.event.impl.EventPacket;
import vesence.event.impl.EventUpdate;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.module.impl.combat.newreleon.NEWCombatRuntime;
import vesence.module.impl.combat.newreleon.event.annotation.NEWSubscribeEvent;
import vesence.module.impl.combat.newreleon.event.impl.NEWPlayerVelocityStrafeEvent;

/**
 * Velocity (anti-knockback) ported from Mio's VelocityModule strategies:
 * Plain scales the knockback velocity (H%/V%, optional horizontal inversion),
 * Grim cancels the velocity packet and follows up with a fake move + STOP_DESTROY_BLOCK
 * reset packet, Walls cancels it to zero near walls.
 * Anti-flag pacing (on top of the port): after a series of modified hits the module
 * takes full knockback for a pause, so anticheat velocity checks decay instead of
 * flagging ~10 hits straight — walk normally between series.
 */
@IModule(name = "Velocity", description = "Убирает/уменьшает отбрасывание", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public final class Velocity extends Module {

    private final ModeSetting mode = new ModeSetting("Bypass", "Grim", "Plain", "Grim", "Walls");
    private final SliderSetting horizontal = new SliderSetting("Horizontal %", 0.0, 0.0, 100.0, 1.0)
            .hidden(() -> !mode.is("Plain"));
    private final SliderSetting vertical = new SliderSetting("Vertical %", 0.0, 0.0, 100.0, 1.0)
            .hidden(() -> !mode.is("Plain"));
    private final BooleanSetting invertHorizontal = new BooleanSetting("Invert horizontal", false)
            .hidden(() -> !mode.is("Plain"));
    private final BooleanSetting applyToMovement = new BooleanSetting("Apply to movement", false)
            .hidden(() -> !mode.is("Plain"));
    private final BooleanSetting wallsOnlyNearWall = new BooleanSetting("Only near wall", false)
            .hidden(() -> !mode.is("Walls"));
    private final SliderSetting maxSeries = new SliderSetting("Hits in a row", 10.0, 1.0, 30.0, 1.0);
    private final SliderSetting pauseSeconds = new SliderSetting("Pause after series (s)", 4.0, 1.0, 30.0, 1.0);

    private int consecutiveHits;
    private long lastModifiedAt;
    private long cooldownUntil;
    private boolean grimPending;
    private float lastSentYaw;
    private float lastSentPitch;
    private boolean hasSentLook;

    public Velocity() {
        addSettings(new Setting[]{mode, horizontal, vertical, invertHorizontal, applyToMovement,
                wallsOnlyNearWall, maxSeries, pauseSeconds});
    }

    @Override
    public void onEnable() {
        NEWCombatRuntime.getEventBus().register(this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        NEWCombatRuntime.getEventBus().unregister(this);
        this.consecutiveHits = 0;
        this.cooldownUntil = 0L;
        this.grimPending = false;
        super.onDisable();
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (mc.player == null || mc.world == null || mc.getNetworkHandler() == null) return;
        if (event.isSend() && event.getPacket() instanceof PlayerMoveC2SPacket move && move.changesLook()) {
            this.lastSentYaw = move.getYaw(0.0F);
            this.lastSentPitch = move.getPitch(0.0F);
            this.hasSentLook = true;
            return;
        }
        if (!event.isReceive() || event.isCancelled()) return;
        if (!(event.getPacket() instanceof EntityVelocityUpdateS2CPacket velocityPacket)) return;
        if (velocityPacket.getEntityId() != mc.player.getId()) return;

        long now = Util.getMeasuringTimeMs();
        if (pacingBlocked(now)) return;

        Vec3d velocity = velocityPacket.getVelocity();
        if (mode.is("Plain")) {
            if (velocity.x == 0.0 && velocity.z == 0.0 && Math.abs(velocity.y) < 0.0788) return;
            double sign = invertHorizontal.get() ? -1.0 : 1.0;
            double h = horizontal.get() * 0.01 * sign;
            double v = vertical.get() * 0.01;
            event.cancel();
            mc.player.setVelocity(velocity.multiply(h, v, h));
            registerModified(now);
        } else if (mode.is("Grim")) {
            if (mc.player.isTouchingWater() || mc.player.isInLava() || mc.player.isGliding()) return;
            event.cancel();
            this.grimPending = true;
            registerModified(now);
        } else if (mode.is("Walls")) {
            if (wallsOnlyNearWall.get() && !nearSolid()) return;
            if (velocity.x == 0.0 && velocity.z == 0.0 && Math.abs(velocity.y) < 0.0788) return;
            event.cancel();
            mc.player.setVelocity(Vec3d.ZERO);
            registerModified(now);
        }
    }

    @NEWSubscribeEvent
    private void onVelocityStrafe(NEWPlayerVelocityStrafeEvent event) {
        if (!mode.is("Plain") || !applyToMovement.get() || mc.player == null) return;
        long now = Util.getMeasuringTimeMs();
        if (pacingBlocked(now)) return;
        Vec3d velocity = event.getVelocity();
        double sign = invertHorizontal.get() ? -1.0 : 1.0;
        double h = horizontal.get() * 0.01 * sign;
        double v = vertical.get() * 0.01;
        event.setVelocity(velocity.multiply(h, v, h));
        registerModified(now);
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null || mc.getNetworkHandler() == null) {
            this.grimPending = false;
            return;
        }
        if (!mode.is("Grim") || !this.grimPending || mc.player.age <= 20) return;
        this.grimPending = false;
        BlockPos support = findSupportBlock();
        if (support == null) return;
        float yaw = this.hasSentLook ? this.lastSentYaw : mc.player.getYaw();
        float pitch = this.hasSentLook ? this.lastSentPitch : mc.player.getPitch();
        mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.Full(
                mc.player.getX(), mc.player.getY(), mc.player.getZ(), yaw, pitch, mc.player.isOnGround(), false));
        mc.getNetworkHandler().sendPacket(new PlayerActionC2SPacket(
                PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, support, Direction.DOWN));
    }

    /** True while the post-series pause is running; also decays the counter when idle. */
    private boolean pacingBlocked(long now) {
        if (now < this.cooldownUntil) return true;
        if (now - this.lastModifiedAt > 2000L) this.consecutiveHits = 0;
        return false;
    }

    private void registerModified(long now) {
        this.consecutiveHits++;
        this.lastModifiedAt = now;
        if (this.consecutiveHits >= maxSeries.get().intValue()) {
            this.cooldownUntil = now + pauseSeconds.get().longValue() * 1000L;
            this.consecutiveHits = 0;
        }
    }

    private boolean nearSolid() {
        Box box = mc.player.getBoundingBox();
        return BlockPos.stream(box).anyMatch(pos -> !mc.world.getBlockState(pos).isAir());
    }

    /** Solid block intersecting the player box with the largest overlap (Mio's support pick). */
    private BlockPos findSupportBlock() {
        Box playerBox = mc.player.getBoundingBox();
        BlockPos best = null;
        float bestScore = -1.0F;
        for (BlockPos pos : BlockPos.stream(playerBox).toList()) {
            BlockPos immutable = pos.toImmutable();
            if (mc.world.getBlockState(immutable).isAir()) continue;
            Box overlap = playerBox.intersection(new Box(immutable));
            float score = (float) overlap.getAverageSideLength();
            if (score > bestScore) {
                bestScore = score;
                best = immutable;
            }
        }
        return best;
    }
}
