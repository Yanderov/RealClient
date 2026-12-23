package realclient.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.event.player.EventPreMotion;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.SliderSetting;

/**
 * ElytraMotion ported from RealClient (decompiled): when the aura target enters the
 * set distance while gliding, the current position is captured ONCE; every tick
 * while the target stays inside, the player is snapped back to that captured spot
 * with zero velocity right before the movement packet — a hard mid-air freeze.
 * Leaving the distance releases the latch (next entry captures a fresh spot).
 */
@IModule(name = "ElytraMotion", description = "Замораживает игрока при полёте на элитрах и таргете", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public final class ElytraMotion extends Module {

    private final SliderSetting distance = new SliderSetting("Дистанция", 3.0, 0.1, 6.0, 0.1);

    private boolean shouldFreeze;
    private boolean freezeLatched;
    private Vec3d freezePosition = Vec3d.ZERO;

    public ElytraMotion() {
        addSettings(new Setting[]{distance});
    }

    @Override
    public void onDisable() {
        this.shouldFreeze = false;
        this.freezeLatched = false;
        super.onDisable();
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || realclient.bots.BotContext.background()) return;
        this.shouldFreeze = shouldFreeze();
        if (this.shouldFreeze && !this.freezeLatched) {
            this.freezePosition = mc.player.getEntityPos();
            this.freezeLatched = true;
        }
        if (!this.shouldFreeze) {
            this.freezeLatched = false;
        }
    }

    @EventInit
    public void onPreMotion(EventPreMotion event) {
        // Fired at sendMovementPackets HEAD, like RealClient's EventMotion: the snapback
        // lands after this tick's movement, so the packet goes out exactly at the
        // frozen spot instead of drifting with this tick's input.
        if (mc.player == null || realclient.bots.BotContext.background()) return;
        if (this.shouldFreeze) {
            mc.player.setPosition(this.freezePosition);
            mc.player.setVelocity(Vec3d.ZERO);
        }
    }

    private boolean shouldFreeze() {
        if (!mc.player.isGliding()) return false;
        LivingEntity target = realclient.module.impl.combat.newreleon.NEWAttackAura.target;
        if (target == null) return false;
        return target.distanceTo(mc.player) <= distance.get().floatValue();
    }
}
