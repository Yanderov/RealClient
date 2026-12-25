package realclient.module.impl.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.Items;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BindSettings;
import realclient.utils.silentrot.SilentRotation;
import realclient.utils.silentrot.combat.CombatItemUse;

/**
 * Throws a wind charge straight down at your feet on the bound key:
 * silent rotation to full pitch down + use packet with the same angles,
 * rotation restored after the next movement packet.
 */
@IModule(name = "WindCharge", description = "Throws a wind charge under yourself by bind", category = Category.PLAYER, bind = -1)
@Environment(EnvType.CLIENT)
public final class WindCharge extends Module {

    private final BindSettings key = new BindSettings("Бинд заряда ветра", -1);
    private boolean wasDown;
    private boolean pendingRestore;

    public WindCharge() {
        addSettings(new Setting[]{key});
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null) return;

        if (pendingRestore) {
            SilentRotation.use(this);
            SilentRotation.setRotation(mc.player.getYaw(), mc.player.getPitch());
            pendingRestore = false;
        }

        boolean down = key.isPressed();
        if (down && !wasDown && mc.currentScreen == null) {
            float yaw = mc.player.getYaw();
            SilentRotation.use(this);
            SilentRotation.setRotation(yaw, 90.0F);
            CombatItemUse.useItem(Items.WIND_CHARGE, yaw, 90.0F);
            pendingRestore = true;
        }
        wasDown = down;
    }
}
