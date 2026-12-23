package realclient.module.impl.delta.assistant;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.event.player.EventInput;

/** Direct port of Delta's global StopHandler tick gate. */
@Environment(EnvType.CLIENT)
public final class DeltaStopHandler {
    public static final DeltaStopHandler INSTANCE = new DeltaStopHandler();

    private int ticks = -1;

    private DeltaStopHandler() {}

    public int ticks() {
        return ticks;
    }

    public void stopFor(int ticks) {
        this.ticks = ticks;
    }

    public boolean active() {
        return ticks != -1;
    }

    public boolean ready() {
        return ticks == 0;
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (ticks > 0) {
            ticks--;
        } else if (ticks == 0) {
            ticks = -1;
        }
    }

    @EventInit(0)
    public void onInput(EventInput event) {
        if (ticks >= 0) {
            event.setForward(0.0F);
            event.setStrafe(0.0F);
            event.setJump(false);
        }
    }
}
