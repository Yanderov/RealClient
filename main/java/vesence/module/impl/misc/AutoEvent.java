package vesence.module.impl.misc;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import vesence.event.EventInit;
import vesence.event.impl.EventPacket;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.utils.chat.ClientChat;
import vesence.utils.waypoint.WaypointManager;

/**
 * Auto waypoint for ReallyWorld airdrop announcements: any chat/actionbar message
 * mentioning an airdrop with coordinates like [-1721; -347] (bracketed or x:/z: form)
 * puts/moves the "AirDrop" marker and reports it in chat. Repeated identical
 * announcements (actionbar refreshes) are deduplicated.
 */
@IModule(name = "AutoEvent", description = "АвтоЭвент под ReallyWorld", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoEvent extends Module {
    private static final Pattern BRACKET_COORDS = Pattern.compile(
            "\\[\\s*(-?\\d+)\\s*(?:[,;\\s]+(-?\\d+))?\\s*(?:[,;\\s]+(-?\\d+))?\\s*\\]");
    private static final Pattern XY_COORDS = Pattern.compile(
            "(?i)(?:x|х)\\s*[:=]?\\s*(-?\\d+)\\D{0,12}?(?:z|з)\\s*[:=]?\\s*(-?\\d+)");

    private boolean hasLast;
    private int lastX;
    private int lastZ;

    @EventInit
    public void onPacketReceive(EventPacket event) {
        if (!event.isReceive() || mc.player == null) return;
        if (!(event.getPacket() instanceof GameMessageS2CPacket packet)) return;
        // Actionbar (overlay) announcements count too: servers often put the
        // airdrop line there, and the previous overlay skip missed every one.
        String text = packet.content().getString();
        String lower = text.toLowerCase(Locale.ROOT);
        if (!lower.contains("аирдроп") && !lower.contains("airdrop") && !lower.contains("эйрдроп")) return;

        int x;
        int y = 80;
        int z;
        Matcher bracket = BRACKET_COORDS.matcher(text);
        if (bracket.find()) {
            x = Integer.parseInt(bracket.group(1));
            if (bracket.group(3) != null) {
                y = Integer.parseInt(bracket.group(2));
                z = Integer.parseInt(bracket.group(3));
            } else if (bracket.group(2) != null) {
                z = Integer.parseInt(bracket.group(2));
            } else {
                return;
            }
        } else {
            Matcher xy = XY_COORDS.matcher(text);
            if (!xy.find()) return;
            x = Integer.parseInt(xy.group(1));
            z = Integer.parseInt(xy.group(2));
        }

        if (this.hasLast && this.lastX == x && this.lastZ == z) return;
        this.hasLast = true;
        this.lastX = x;
        this.lastZ = z;

        WaypointManager manager = WaypointManager.getInstance();
        manager.remove("AirDrop");
        manager.add("AirDrop", x, y, z);
        ClientChat.info("AutoEvent", "Аирдроп: " + x + ", " + z + " (метка поставлена)");
    }
}
