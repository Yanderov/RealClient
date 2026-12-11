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
import vesence.utils.waypoint.WaypointManager;

/**
 * Auto waypoint for ReallyWorld airdrop announcements (ported from Dimasik's AutoEvent):
 * "Аирдроп » Координаты: [-1721; -347]" in system chat puts an "AirDrop" marker.
 */
@IModule(name = "AutoEvent", description = "АвтоЭвент под ReallyWorld", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoEvent extends Module {
    private static final Pattern COORDS = Pattern.compile("\\[\\s*(-?\\d+)\\s*[;,]\\s*(-?\\d+)\\s*]");

    @EventInit
    public void onPacketReceive(EventPacket event) {
        if (!event.isReceive() || mc.player == null) return;
        if (!(event.getPacket() instanceof GameMessageS2CPacket packet) || packet.overlay()) return;
        String text = packet.content().getString();
        String lower = text.toLowerCase(Locale.ROOT);
        if (!lower.contains("аирдроп") || !lower.contains("координат")) return;
        Matcher matcher = COORDS.matcher(text);
        if (!matcher.find()) return;
        try {
            int x = Integer.parseInt(matcher.group(1));
            int z = Integer.parseInt(matcher.group(2));
            WaypointManager manager = WaypointManager.getInstance();
            manager.remove("AirDrop");
            manager.add("AirDrop", x, 80, z);
        } catch (NumberFormatException ignored) {
        }
    }
}
