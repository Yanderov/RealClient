package realclient.wonderful.runtime;

import realclient.event.EventInit;
import realclient.event.Priority;
import realclient.event.impl.EventChangeWorld;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventUpdate;

public final class WonderfulDispatcher {
    private final WonderfulRuntime runtime;

    WonderfulDispatcher(WonderfulRuntime runtime) {
        this.runtime = runtime;
    }

    @EventInit(Priority.HIGHEST)
    public void onUpdate(EventUpdate event) {
        runtime.onPlayerTickHead();
    }

    @EventInit(Priority.HIGHEST)
    public void onPacket(EventPacket event) {
        runtime.onPacket(event);
    }

    @EventInit(Priority.HIGHEST)
    public void onWorldChanged(EventChangeWorld event) {
        runtime.onWorldChanged();
    }
}
