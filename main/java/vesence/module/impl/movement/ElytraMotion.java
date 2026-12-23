package vesence.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.SliderSetting;

/**
 * ElytraMotion: while gliding, freeze in the air next to the aura target as soon as
 * it is inside the set distance, and unfreeze the moment it leaves that zone —
 * resuming flight along the look direction (Normal) or toward the overtake point
 * (Nursultan) instead of dropping.
 * The freeze itself is authoritative: ElytraTargetGlideMixin replaces the computed
 * glide velocity with the hover drift while {@link #zoneFrozen} is set (the same
 * hook Toshiba used). Plain setVelocity() gets overridden by vanilla glide physics
 * every tick, which is why earlier versions never visibly froze.
 * Deliberately independent from AirStuck.
 */
@IModule(name = "ElytraMotion", description = "Зависает рядом с целью на элитрах", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class ElytraMotion extends Module {
    public static ElytraMotion INSTANCE;

    private enum Phase { FLY, FREEZE }

    private final ModeSetting mode = new ModeSetting("Обход", "Обычный", "Обычный", "Nursultan");
    private final SliderSetting distance = new SliderSetting("Дистанция до игрока", 3.0, 0.0, 6.0, 0.1);

    private Phase phase = Phase.FLY;
    private boolean zoneFrozen;
    private double capturedSpeed;

    public ElytraMotion() {
        INSTANCE = this;
        addSettings(new Setting[]{mode, distance});
    }

    @Override
    public void onDisable() {
        this.phase = Phase.FLY;
        this.zoneFrozen = false;
        super.onDisable();
    }

    public boolean isZoneFrozen() {
        return this.zoneFrozen;
    }

    /** Velocity the glide-velocity mixin returns while frozen, or null when not freezing. */
    public static Vec3d frozenVelocity(ClientPlayerEntity player) {
        ElytraMotion module = INSTANCE;
        if (module == null || !module.enable || !module.zoneFrozen || player == null) return null;
        double yawRad = Math.toRadians(player.getYaw());
        return new Vec3d(-Math.sin(yawRad) * 0.01, -1.0E-4, Math.cos(yawRad) * 0.01);
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null || !mc.player.isGliding()) {
            this.phase = Phase.FLY;
            this.zoneFrozen = false;
            return;
        }
        LivingEntity target = currentAuraTarget();
        if (target == null || target == mc.player || !target.isAlive()) {
            this.phase = Phase.FLY;
            this.zoneFrozen = false;
            return;
        }

        double dist = mc.player.distanceTo(target);
        double trigger = distance.get().doubleValue();

        if (mode.is("Nursultan")) {
            this.phase = Phase.FLY;
            if (dist < trigger) {
                if (!this.zoneFrozen) {
                    this.capturedSpeed = mc.player.getVelocity().length();
                }
                this.zoneFrozen = true;
            } else if (this.zoneFrozen) {
                this.zoneFrozen = false;
                releaseTowardOvertake(target);
            }
            return;
        }

        switch (this.phase) {
            case FLY -> {
                if (dist < trigger) {
                    this.phase = Phase.FREEZE;
                    this.capturedSpeed = mc.player.getVelocity().length();
                }
            }
            case FREEZE -> {
                if (dist > trigger) {
                    // Target left the set-distance zone: unfreeze and fly on.
                    release();
                    this.phase = Phase.FLY;
                }
            }
        }
        this.zoneFrozen = this.phase == Phase.FREEZE;
    }

    /** Unfreeze: keep flying along the look direction at cruise speed, never drop. */
    private void release() {
        Vec3d look = Vec3d.fromPolar(mc.player.getPitch(), mc.player.getYaw());
        double speed = Math.max(0.9, Math.min(this.capturedSpeed, 1.6));
        mc.player.setVelocity(look.multiply(speed));
    }

    /** Nursultan unfreeze: launch toward the overtake point trailing the target. */
    private void releaseTowardOvertake(LivingEntity target) {
        Vec3d velocity = mc.player.getVelocity();
        Vec3d dir = velocity.lengthSquared() > 1.0E-6
                ? velocity.normalize()
                : Vec3d.fromPolar(0.0F, mc.player.getYaw());
        Vec3d point = target.getBoundingBox().getCenter()
                .add(dir.multiply(distance.get().doubleValue()));
        Vec3d toPoint = point.subtract(mc.player.getEntityPos());
        if (toPoint.lengthSquared() < 1.0E-6) {
            release();
            return;
        }
        double speed = Math.max(0.9, Math.min(this.capturedSpeed, 1.6));
        mc.player.setVelocity(toPoint.normalize().multiply(speed));
    }

    private LivingEntity currentAuraTarget() {
        return vesence.module.impl.combat.newreleon.NEWAttackAura.target;
    }
}
