package vesence.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.Items;
import net.minecraft.util.Util;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BindSettings;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.utils.phobia.PhobiaRotation;
import vesence.utils.phobia.combat.CombatItemUse;

/**
 * Pearl catch on the bound key: throws a wind charge and then an ender pearl
 * in the same direction you were looking at when pressed. Both throws carry
 * the captured look angles (silent rotation held between them), with a
 * configurable delay between the charge and the pearl.
 */
@IModule(name = "PearlCatch", description = "Заряд ветра и перл по взгляду по бинду", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public final class PearlCatch extends Module {

    private final BindSettings key = new BindSettings("Бинд перла", -1);
    private final SliderSetting delay = new SliderSetting("Задержка (мс)", 250.0, 0.0, 1000.0, 10.0);

    private boolean wasDown;
    private long pendingPearlAt = -1L;
    private float capYaw;
    private float capPitch;
    private boolean pendingRestore;

    public PearlCatch() {
        addSettings(new Setting[]{key, delay});
    }

    @Override
    public void onDisable() {
        pendingPearlAt = -1L;
        pendingRestore = false;
        super.onDisable();
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null) return;

        if (pendingPearlAt >= 0L && Util.getMeasuringTimeMs() >= pendingPearlAt) {
            pendingPearlAt = -1L;
            PhobiaRotation.use(this);
            PhobiaRotation.setRotation(capYaw, capPitch);
            CombatItemUse.useItem(Items.ENDER_PEARL, capYaw, capPitch);
            pendingRestore = true;
        } else if (pendingRestore) {
            PhobiaRotation.use(this);
            PhobiaRotation.setRotation(mc.player.getYaw(), mc.player.getPitch());
            pendingRestore = false;
        }

        boolean down = key.isPressed();
        if (down && !wasDown && mc.currentScreen == null) {
            capYaw = mc.player.getYaw();
            capPitch = mc.player.getPitch();
            PhobiaRotation.use(this);
            PhobiaRotation.setRotation(capYaw, capPitch);
            CombatItemUse.useItem(Items.WIND_CHARGE, capYaw, capPitch);
            long wait = delay.get().longValue();
            if (wait <= 0L) {
                CombatItemUse.useItem(Items.ENDER_PEARL, capYaw, capPitch);
                pendingRestore = true;
            } else {
                pendingPearlAt = Util.getMeasuringTimeMs() + wait;
            }
        }
        wasDown = down;
    }
}
