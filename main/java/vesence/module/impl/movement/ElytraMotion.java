package vesence.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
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
 * ElytraMotion ported from Toshiba: fly up to the aura target, freeze briefly at the
 * configured distance, then unfreeze and keep flying in the look direction.
 * The Toshiba original hard-replaced the velocity with ~zero every tick in range and
 * did nothing outside it, so unfreezing resumed from zero speed and the player fell.
 * Here the freeze is a timed phase with a smooth brake, and release re-launches the
 * player along the current look vector at cruise speed — flight continues, no drop.
 * Deliberately independent from AirStuck.
 */
@IModule(name = "ElytraMotion", description = "Зависает рядом с целью на элитрах", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class ElytraMotion extends Module {

    private enum Phase { FLY, FREEZE, COOLDOWN }

    private static final int FREEZE_TICKS = 10;
    private static final int COOLDOWN_TICKS = 20;

    private final ModeSetting mode = new ModeSetting("Режим", "Обычный", "Обычный");
    private final SliderSetting distance = new SliderSetting("Дистанция до игрока", 3.0, 0.0, 6.0, 0.1);

    private Phase phase = Phase.FLY;
    private int phaseTicks;
    private double capturedSpeed;

    public ElytraMotion() {
        addSettings(new Setting[]{mode, distance});
    }

    @Override
    public void onDisable() {
        this.phase = Phase.FLY;
        this.phaseTicks = 0;
        super.onDisable();
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null || !mc.player.isGliding()) {
            this.phase = Phase.FLY;
            this.phaseTicks = 0;
            return;
        }
        LivingEntity target = currentAuraTarget();
        if (target == null || target == mc.player || !target.isAlive()) {
            this.phase = Phase.FLY;
            this.phaseTicks = 0;
            return;
        }

        double dist = mc.player.distanceTo(target);
        double trigger = distance.get().doubleValue();

        switch (this.phase) {
            case FLY -> {
                if (dist < trigger) {
                    this.phase = Phase.FREEZE;
                    this.phaseTicks = 0;
                    this.capturedSpeed = mc.player.getVelocity().length();
                }
            }
            case FREEZE -> {
                this.phaseTicks++;
                brake();
                if (this.phaseTicks >= FREEZE_TICKS || dist > trigger + 2.5) {
                    release();
                    this.phase = Phase.COOLDOWN;
                    this.phaseTicks = 0;
                }
            }
            case COOLDOWN -> {
                this.phaseTicks++;
                if (this.phaseTicks >= COOLDOWN_TICKS) {
                    this.phase = Phase.FLY;
                    this.phaseTicks = 0;
                }
            }
        }
    }

    /** Smooth brake toward the hover drift (gentler under firework boost). */
    private void brake() {
        double yawRad = Math.toRadians(mc.player.getYaw());
        Vec3d drift = new Vec3d(-Math.sin(yawRad) * 0.01, -1.0E-4, Math.cos(yawRad) * 0.01);
        Vec3d velocity = mc.player.getVelocity();
        double blend = velocity.length() > 1.5 ? 0.15 : 0.35;
        mc.player.setVelocity(
                velocity.x + (drift.x - velocity.x) * blend,
                velocity.y + (drift.y - velocity.y) * blend,
                velocity.z + (drift.z - velocity.z) * blend);
    }

    /** Unfreeze: keep flying along the look direction at cruise speed, never drop. */
    private void release() {
        Vec3d look = Vec3d.fromPolar(mc.player.getPitch(), mc.player.getYaw());
        double speed = Math.max(0.9, Math.min(this.capturedSpeed, 1.6));
        mc.player.setVelocity(look.multiply(speed));
    }

    private LivingEntity currentAuraTarget() {
        return vesence.module.impl.combat.newreleon.NEWAttackAura.target;
    }
}
