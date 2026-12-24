package realclient.module.impl.combat.aura.crit;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.event.player.EventInput;
import realclient.module.impl.combat.aura.AttackAura;

/** Registered after Delta Inventory, Useable and Stop handlers, like donor MaceHelper. */
@Environment(EnvType.CLIENT)
public final class CritPlayerTickBridge {
    public static final CritPlayerTickBridge INSTANCE = new CritPlayerTickBridge();

    private CritPlayerTickBridge() {
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        AttackAura aura = AttackAura.getInstance();
        if (aura != null) aura.tickDeltaPlayerHandlers();
    }

    /** Delta Aura's InputEvent listener; runs after the priority-0 StopHandler. */
    @EventInit
    public void onInput(EventInput event) {
        AttackAura aura = AttackAura.getInstance();
        if (aura != null) aura.applyDeltaInput(event);
    }
}
