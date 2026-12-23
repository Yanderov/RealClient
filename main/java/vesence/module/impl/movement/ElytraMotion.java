package vesence.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.LivingEntity;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.SliderSetting;

/**
 * ElytraMotion ported from Toshiba: while gliding, hover-brake right next to the aura
 * target. Fixed freeze/unfreeze fall: Toshiba hard-replaced the velocity every tick
 * inside the distance (and did nothing outside it), so flight stalled instantly and,
 * once the condition flipped off, resumed from zero speed as a fall. Here braking is
 * a smooth velocity lerp toward the hover drift with hysteresis on the distance, so
 * entering/leaving the hover never snaps the velocity.
 * Deliberately independent from AirStuck.
 */
@IModule(name = "ElytraMotion", description = "Зависает рядом с целью на элитрах", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class ElytraMotion extends Module {

    private final ModeSetting mode = new ModeSetting("Режим", "Обычный", "Обычный");
    private final SliderSetting distance = new SliderSetting("Дистанция до игрока", 3.0, 0.0, 6.0, 0.1);

    private boolean engaged;

    public ElytraMotion() {
        addSettings(new Setting[]{mode, distance});
    }

    @Override
    public void onDisable() {
        this.engaged = false;
        super.onDisable();
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null || !mc.player.isGliding()) {
            this.engaged = false;
            return;
        }
        LivingEntity target = currentAuraTarget();
        if (target == null || target == mc.player || !target.isAlive()) {
            this.engaged = false;
            return;
        }
        double dist = mc.player.distanceTo(target);
        double trigger = distance.get().doubleValue();
        // Hysteresis: engage inside the slider distance, release only well outside it,
        // so hovering on the boundary doesn't flicker freeze on/off every tick.
        if (!this.engaged && dist < trigger) {
            this.engaged = true;
        } else if (this.engaged && dist > trigger + 1.5) {
            this.engaged = false;
        }
        if (!this.engaged) return;

        double yawRad = Math.toRadians(mc.player.getYaw());
        net.minecraft.util.math.Vec3d drift = new net.minecraft.util.math.Vec3d(
                -Math.sin(yawRad) * 0.01, -1.0E-4, Math.cos(yawRad) * 0.01);
        net.minecraft.util.math.Vec3d velocity = mc.player.getVelocity();
        // Smooth brake instead of a hard velocity replace; gentler while a firework
        // boost is carrying us so the rocket isn't cancelled into a freeze.
        double blend = velocity.length() > 1.5 ? 0.15 : 0.35;
        mc.player.setVelocity(
                velocity.x + (drift.x - velocity.x) * blend,
                velocity.y + (drift.y - velocity.y) * blend,
                velocity.z + (drift.z - velocity.z) * blend);
    }

    private LivingEntity currentAuraTarget() {
        return vesence.module.impl.combat.newreleon.NEWAttackAura.target;
    }
}
