package vesence.module.impl.combat.newreleon.aura.deltacrit;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.event.player.EventInput;
import vesence.module.impl.combat.newreleon.NEWAttackAura;

/** Registered after Delta Inventory, Useable and Stop handlers, like donor MaceHelper. */
@Environment(EnvType.CLIENT)
public final class DeltaCritPlayerTickBridge {
    public static final DeltaCritPlayerTickBridge INSTANCE = new DeltaCritPlayerTickBridge();

    private DeltaCritPlayerTickBridge() {
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        NEWAttackAura aura = NEWAttackAura.getInstance();
        if (aura != null) aura.tickDeltaPlayerHandlers();
    }

    /** Delta Aura's InputEvent listener; runs after the priority-0 StopHandler. */
    @EventInit
    public void onInput(EventInput event) {
        NEWAttackAura aura = NEWAttackAura.getInstance();
        if (aura != null) aura.applyDeltaInput(event);
    }
}
