package realclient.event.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.event.Event;

@Environment(EnvType.CLIENT)
public class EventPostMotion extends Event {
    public EventPostMotion() {
    }
}
