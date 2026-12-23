package realclient.event.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.event.Event;

/** Fired when the right mouse button triggers an item use; cancelling it cancels the use. */
@Environment(EnvType.CLIENT)
public class ClickUseEvent extends Event {
}
