package vesence.module.impl.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.Items;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BindSettings;
import vesence.utils.phobia.PhobiaRotation;
import vesence.utils.phobia.combat.CombatItemUse;

/**
 * Throws a wind charge straight down at your feet on the bound key:
 * silent rotation to full pitch down + use packet with the same angles,
 * rotation restored after the next movement packet.
 */
@IModule(name = "WindCharge", description = "Бросает заряд ветра под себя по бинду", category = Category.PLAYER, bind = -1)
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
            PhobiaRotation.use(this);
            PhobiaRotation.setRotation(mc.player.getYaw(), mc.player.getPitch());
            pendingRestore = false;
        }

        boolean down = key.isPressed();
        if (down && !wasDown && mc.currentScreen == null) {
            float yaw = mc.player.getYaw();
            PhobiaRotation.use(this);
            PhobiaRotation.setRotation(yaw, 90.0F);
            CombatItemUse.useItem(Items.WIND_CHARGE, yaw, 90.0F);
            pendingRestore = true;
        }
        wasDown = down;
    }
}
