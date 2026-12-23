package vesence.module.impl.misc;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.packet.s2c.play.ChatMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.ProfilelessChatMessageS2CPacket;
import vesence.event.EventInit;
import vesence.event.impl.EventPacket;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.utils.chat.ClientChat;
import vesence.utils.waypoint.WaypointManager;

/**
 * Auto waypoint for ReallyWorld event announcements (airdrops and every other
 * server event): any chat/actionbar message naming an event, with coordinates
 * in bracket / x-y-z / bare-pair form (possibly on the next line), puts/moves
 * that event's marker and reports it in chat. Handles all server chat packet
 * types, strips legacy colour codes, and deduplicates repeats per event+spot
 * for 30 seconds (actionbar refreshes do not spam, a genuinely new
 * announcement at the same spot re-marks after the cooldown).
 */
@IModule(name = "AutoEvent", description = "АвтоЭвент под ReallyWorld", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoEvent extends Module {

    /** Server keyword (lowercase) -> waypoint name. Same event list as EventHelper. */
    private static final Map<String, String> EVENT_NAMES = new LinkedHashMap<>();

    static {
        EVENT_NAMES.put("аирдроп", "AirDrop");
        EVENT_NAMES.put("аир дроп", "AirDrop");
        EVENT_NAMES.put("airdrop", "AirDrop");
        EVENT_NAMES.put("air drop", "AirDrop");
        EVENT_NAMES.put("эйрдроп", "AirDrop");
        EVENT_NAMES.put("тёмная башня", "Dark Tower");
        EVENT_NAMES.put("темная башня", "Dark Tower");
        EVENT_NAMES.put("таинственная бочка", "Mysterious Barrel");
        EVENT_NAMES.put("подпольный рынок", "Underground Market");
        EVENT_NAMES.put("состязание", "Contest");
        EVENT_NAMES.put("захват талисмана", "Talisman Capture");
        EVENT_NAMES.put("битва с боссом", "Boss Fight");
        EVENT_NAMES.put("защита особняка", "Mansion Defense");
        EVENT_NAMES.put("метеорит", "Meteorite");
        EVENT_NAMES.put("маяк", "Beacon");
        EVENT_NAMES.put("вулкан", "Volcano");
        EVENT_NAMES.put("гейзер", "Geyser");
        EVENT_NAMES.put("алтарь", "Undead Altar");
        EVENT_NAMES.put("мистик", "Mystic");
        EVENT_NAMES.put("адская резня", "Hell Carnage");
        EVENT_NAMES.put("смертельный сундук", "Death Chest");
    }

    private static final Pattern AXIS_COORDINATE = Pattern.compile("(?i)\\b([xyz])\\s*(?:[:=]\\s*)?(-?\\d+)");
    private static final Pattern BRACKET_COORDINATES = Pattern.compile("\\[\\s*(-?\\d+)\\s*[;,]?\\s*(-?\\d+)(?:\\s*[;,]?\\s*(-?\\d+))?\\s*\\]");
    private static final Pattern COORDINATE_RUN = Pattern.compile("(-?\\d+)[\\s,;]+(-?\\d+)(?:[\\s,;]+(-?\\d+))?");
    private static final Pattern NUMBERS = Pattern.compile("-?\\d+");

    private static final long DEDUP_MS = 30_000L;
    private static final long PENDING_MS = 15_000L;

    private final Map<String, Long> lastMarkAt = new LinkedHashMap<>();
    private String pendingName;
    private long pendingAt;

    @EventInit
    public void onPacketReceive(EventPacket event) {
        if (!event.isReceive() || mc.player == null) return;
        String content = packetText(event.getPacket());
        if (content == null) return;

        String[] lines = content.split("\\R");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.isBlank()) continue;
            // Name on this line, coordinates on the next one or two lines.
            if (eventNameOf(line) != null && !hasCoordinateMarker(line)) {
                for (int next = i + 1; next < Math.min(lines.length, i + 3); next++) {
                    if (hasCoordinateMarker(lines[next])) {
                        line = line + " " + lines[next];
                        i = next;
                        break;
                    }
                }
            }
            handleLine(line);
        }
    }

    /** All server chat kinds, actionbar (overlay) included — servers announce airdrops there too. */
    private static String packetText(net.minecraft.network.packet.Packet<?> packet) {
        if (packet instanceof GameMessageS2CPacket message) {
            return message.content().getString();
        }
        if (packet instanceof ProfilelessChatMessageS2CPacket message) {
            return message.message().getString();
        }
        if (packet instanceof ChatMessageS2CPacket message) {
            return message.unsignedContent() != null
                    ? message.unsignedContent().getString()
                    : message.body().content();
        }
        return null;
    }

    /** Server texts carry legacy colour codes inside the string: they split words and digit runs. */
    static String plain(String text) {
        return text.replaceAll("§.", "")
                .replace((char) 0x00A0, ' ').replace((char) 0x202F, ' ').replace((char) 0x2009, ' ')
                .replace((char) 0x2212, '-').replace((char) 0x2013, '-')
                .replaceAll("\\p{Cf}", "");
    }

    private static String eventNameOf(String text) {
        String lower = plain(text).toLowerCase(Locale.ROOT);
        for (Map.Entry<String, String> entry : EVENT_NAMES.entrySet()) {
            if (lower.contains(entry.getKey())) return entry.getValue();
        }
        return null;
    }

    private static boolean hasCoordinateMarker(String text) {
        String plain = plain(text);
        String lower = plain.toLowerCase(Locale.ROOT);
        return coordinateWordIndex(lower) >= 0
                || AXIS_COORDINATE.matcher(plain).find()
                || BRACKET_COORDINATES.matcher(plain).find();
    }

    private void handleLine(String raw) {
        String text = plain(raw);
        String name = eventNameOf(text);
        if (name == null) {
            // Coordinates-only line right after an event name line (separate packets).
            if (pendingName != null && System.currentTimeMillis() - pendingAt < PENDING_MS
                    && hasCoordinateMarker(text)) {
                name = pendingName;
            } else {
                return;
            }
        }

        int[] coordinates = parseCoordinates(text);
        if (coordinates == null) {
            pendingName = name;
            pendingAt = System.currentTimeMillis();
            return;
        }
        pendingName = null;

        int x = coordinates[0];
        int y = coordinates[1];
        int z = coordinates[2];

        String key = name + "@" + x + "," + z;
        long now = System.currentTimeMillis();
        Long last = lastMarkAt.get(key);
        if (last != null && now - last < DEDUP_MS) return;
        lastMarkAt.put(key, now);

        WaypointManager manager = WaypointManager.getInstance();
        manager.remove(name);
        manager.add(name, x, y, z);
        ClientChat.info("AutoEvent", name + ": " + x + ", " + z + " (mark placed)");
    }

    private static int coordinateWordIndex(String lower) {
        int index = lower.indexOf("координат");
        if (index < 0) index = lower.indexOf("coordinate");
        if (index < 0) index = lower.indexOf("location");
        if (index < 0) index = lower.indexOf("место:");
        if (index < 0) index = lower.indexOf("позици");
        return index;
    }

    private static int[] parseCoordinates(String text) {
        // x / y / z axes anywhere in the line, in any order.
        Integer x = null, y = null, z = null;
        Matcher axes = AXIS_COORDINATE.matcher(text);
        while (axes.find()) {
            try {
                int value = Integer.parseInt(axes.group(2));
                switch (axes.group(1).toLowerCase(Locale.ROOT)) {
                    case "x" -> x = value;
                    case "y" -> y = value;
                    case "z" -> z = value;
                }
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        if (x != null && z != null) return new int[]{x, y == null ? 80 : y, z};

        Matcher bracket = BRACKET_COORDINATES.matcher(text);
        if (bracket.find()) {
            try {
                int first = Integer.parseInt(bracket.group(1));
                int second = Integer.parseInt(bracket.group(2));
                if (bracket.group(3) == null) return new int[]{first, 80, second};
                return new int[]{first, second, Integer.parseInt(bracket.group(3))};
            } catch (NumberFormatException ignored) {
                return null;
            }
        }

        // Bare run after a coordinate word: "Координаты: X Y Z" or "Координаты: X Z".
        int wordAt = coordinateWordIndex(text.toLowerCase(Locale.ROOT));
        String searched = wordAt >= 0 ? text.substring(wordAt) : text;
        Matcher run = COORDINATE_RUN.matcher(searched);
        if (run.find()) {
            try {
                int first = Integer.parseInt(run.group(1));
                int second = Integer.parseInt(run.group(2));
                if (run.group(3) != null) return new int[]{first, second, Integer.parseInt(run.group(3))};
                return new int[]{first, 80, second};
            } catch (NumberFormatException ignored) {
                return null;
            }
        }

        // Last resort: first two numbers in an event announcement are almost always x/z.
        Matcher numbers = NUMBERS.matcher(text);
        if (!numbers.find()) return null;
        try {
            int first = Integer.parseInt(numbers.group());
            if (!numbers.find()) return null;
            int second = Integer.parseInt(numbers.group());
            return new int[]{first, 80, second};
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
