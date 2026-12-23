package realclient.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.util.Util;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;

/**
 * Removes thorns knockback while elytra flying (ported from Dimasik's AntiThors):
 * remembers thorns damage on the player and cancels the velocity packet that
 * follows it within 500ms while gliding.
 */
@IModule(name = "AntiThorn", description = "Убирает отбрасывание от шипов при полёте на элитрах", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class AntiThorn extends Module {
    private static final long WINDOW_MS = 500L;

    private long thornsAt = -1L;

    @EventInit
    public void onPacket(EventPacket event) {
        if (!event.isReceive() || mc.player == null || mc.world == null) return;
        long now = Util.getMeasuringTimeMs();
        if (event.getPacket() instanceof EntityDamageS2CPacket damage
                && damage.entityId() == mc.player.getId()
                && damage.sourceType().matchesKey(DamageTypes.THORNS)) {
            this.thornsAt = now;
        } else if (event.getPacket() instanceof EntityVelocityUpdateS2CPacket velocity
                && velocity.getEntityId() == mc.player.getId()
                && mc.player.isGliding()
                && this.thornsAt >= 0L
                && now - this.thornsAt <= WINDOW_MS) {
            event.cancel();
            this.thornsAt = -1L;
        }
    }
}
