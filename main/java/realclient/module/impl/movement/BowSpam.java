package realclient.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.Items;
import realclient.event.EventInit;
import realclient.event.player.EventInput;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.SliderSetting;

/**
 * Skycore BowNoSlowTest port: while drawing a bow or crossbow, the input move
 * vector is scaled up by the compensation factor, cancelling the vanilla
 * use-item slowdown. Skipped while riding, flying, or standing still.
 */
@IModule(name = "BowSpam", description = "Bow/crossbow slowdown regression test", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public class BowSpam extends Module {

    private static final float MIN_MOVE_LENGTH_SQUARED = 1.0E-6F;

    private final SliderSetting compensation = new SliderSetting("Input compensation", 5.0, 1.0, 5.0, 0.25);

    public BowSpam() {
        addSetting(compensation);
    }

    @EventInit
    public void onInput(EventInput event) {
        if (mc.player == null) return;
        if (!mc.player.isUsingItem()) return;

        var useItem = mc.player.getActiveItem();
        if (!useItem.isOf(Items.BOW) && !useItem.isOf(Items.CROSSBOW)) return;
        if (mc.player.hasVehicle()) return;
        if (mc.player.getAbilities().flying) return;

        float forward = event.getForward();
        float strafe = event.getStrafe();
        if (forward * forward + strafe * strafe < MIN_MOVE_LENGTH_SQUARED) return;

        float scale = compensation.get().floatValue();
        event.setForward(forward * scale);
        event.setStrafe(strafe * scale);
    }
}
