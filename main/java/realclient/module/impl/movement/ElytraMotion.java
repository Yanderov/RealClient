package realclient.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.combat.ElytraTarget;
import realclient.module.impl.combat.aura.AttackAura;

/**
 * Dimasik ElytraMotion port: zeroes the glide velocity inside the configured distance
 * to the aura target (unless ElytraTarget перегон is active), restoring the saved
 * velocity on zone exit when "Возвращать скорость" is on.
 * Compat for StrikeManager: isBypassFrozen() (dimasik has no such state; RW AirStuck
 * freeze is provided by AirStuck itself).
 */
@IModule(name = "ElytraMotion", description = "Останавливает полёт рядом с целью", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public class ElytraMotion extends Module {
    private static ElytraMotion instance;

    private final SliderSetting distance = new SliderSetting("Дистанция", 3.0, 1.0, 5.0, 0.1);
    private final BooleanSetting vozvraschatSpeed = new BooleanSetting("Возвращать скорость", true);
    private Vec3d vec;

    public ElytraMotion() {
        instance = this;
        this.addSettings(distance, vozvraschatSpeed);
    }

    public static ElytraMotion getInstance() {
        return instance;
    }

    public boolean isBypassFrozen() {
        return enable && vec == null;
    }

    @Override
    public void onDisable() {
        this.vec = null;
        super.onDisable();
    }

    @EventInit
    public void onPlayerTick(EventUpdate event) {
        if (mc.player == null || !mc.player.isGliding()) {
            this.vec = null;
            return;
        }
        if (mc.player == null || mc.world == null) {
            return;
        }
        AttackAura aura = AttackAura.getInstance();
        LivingEntity entity = aura == null ? null : aura.getTarget();
        ElytraTarget elytraTarget = ElytraTarget.getInstance();
        if (elytraTarget != null && elytraTarget.isReady()) {
            this.vec = null;
        } else {
            if (entity != null
                && mc.player.isGliding()
                && mc.player.getEyePos().distanceTo(entity.getBoundingBox().getCenter().add(0.0, (entity.getY() - entity.lastRenderY) * 2.0, 0.0))
                    < this.distance.get().floatValue()
                && !(elytraTarget != null && elytraTarget.selectLiving(entity))) {
                if (this.vozvraschatSpeed.get() && this.vec == null) {
                    this.vec = mc.player.getVelocity();
                }
                mc.player.setVelocity(Vec3d.ZERO);
            } else {
                if (this.vozvraschatSpeed.get() && this.vec != null) {
                    mc.player.setVelocity(this.vec);
                }
                this.vec = null;
            }
        }
    }
}
