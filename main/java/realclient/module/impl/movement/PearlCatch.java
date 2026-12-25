package realclient.module.impl.movement;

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
 * Pearl catch on the bound key: throws a wind charge and literally in the same
 * tick an ender pearl into that same charge, in the direction you were looking
 * at when pressed. No jump and no delay between the two throws. Both uses
 * carry the captured look angles (silent rotation restored next tick).
 */
@IModule(name = "PearlCatch", description = "Wind charge and pearl along look by bind", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public final class PearlCatch extends Module {

    private final BindSettings key = new BindSettings("Бинд перла", -1);

    private boolean wasDown;
    private float capYaw;
    private float capPitch;
    private boolean pendingRestore;

    public PearlCatch() {
        addSettings(new Setting[]{key});
    }

    @Override
    public void onDisable() {
        pendingRestore = false;
        super.onDisable();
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
            capYaw = mc.player.getYaw();
            capPitch = mc.player.getPitch();
            SilentRotation.use(this);
            SilentRotation.setRotation(capYaw, capPitch);
            CombatItemUse.useItem(Items.WIND_CHARGE, capYaw, capPitch);
            CombatItemUse.useItem(Items.ENDER_PEARL, capYaw, capPitch);
            pendingRestore = true;
        }
        wasDown = down;
    }
}
