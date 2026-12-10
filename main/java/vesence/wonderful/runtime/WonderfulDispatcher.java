package vesence.wonderful.runtime;

import vesence.event.EventInit;
import vesence.event.Priority;
import vesence.event.impl.EventChangeWorld;
import vesence.event.impl.EventPacket;
import vesence.event.impl.EventUpdate;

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
