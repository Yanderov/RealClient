package vesence.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.event.player.EventPreMotion;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.SliderSetting;

/**
 * ElytraMotion ported from ExoWare: while gliding, the player position is captured
 * every tick; when the aura target is inside the set distance, the player is snapped
 * back to the captured position with zero velocity and the movement packet is frozen
 * at that spot — a hard mid-air freeze next to the target. Outside the distance the
 * freeze simply stops applying and flight continues from the frozen spot.
 */
@IModule(name = "ElytraMotion", description = "Замораживает игрока при полёте на элитрах и таргете", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public final class ElytraMotion extends Module {

    private final SliderSetting distance = new SliderSetting("Дистанция работы", 3.0, 0.1, 5.0, 0.1);

    private boolean shouldFreeze;
    private Vec3d freezePosition = Vec3d.ZERO;

    public ElytraMotion() {
        addSettings(new Setting[]{distance});
    }

    @Override
    public void onDisable() {
        this.shouldFreeze = false;
        super.onDisable();
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || vesence.bots.BotContext.background()) return;
        if (mc.player.isGliding()) {
            this.freezePosition = mc.player.getEntityPos();
        }
        this.shouldFreeze = shouldFreeze();
    }

    @EventInit
    public void onPreMotion(EventPreMotion event) {
        // Fired at sendMovementPackets HEAD, like ExoWare's EventMotion: the snapback
        // lands after this tick's movement, so the packet goes out exactly at the
        // frozen spot instead of drifting with this tick's input.
        if (mc.player == null || vesence.bots.BotContext.background()) return;
        if (this.shouldFreeze) {
            mc.player.setPosition(this.freezePosition);
            mc.player.setVelocity(Vec3d.ZERO);
        }
    }

    private boolean shouldFreeze() {
        if (!mc.player.isGliding()) return false;
        LivingEntity target = vesence.module.impl.combat.newreleon.NEWAttackAura.target;
        if (target == null) return false;
        return target.distanceTo(mc.player) < distance.get().floatValue();
    }
}
