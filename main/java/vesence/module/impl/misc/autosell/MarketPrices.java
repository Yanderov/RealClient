package vesence.module.impl.misc.autosell;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import vesence.event.EventInit;
import vesence.event.impl.EventPacket;
import vesence.utils.chat.ClientChat;

/**
 * Parses `/market search <name>` output (chat lines and the market container GUI) and keeps
 * per-item prices. Listings are matched to a concrete item by name or registry id, so a price
 * parsed for one item is never applied to another.
 */
public final class MarketPrices {
    private MarketPrices() {
    }

    public enum Strategy {
        UNDER,
        CHEAPEST,
        AVG
    }

    record Listing(String name, String idPath, long price) {
    }

    private static final Pattern NAME_PRICE = Pattern.compile("^(.+?)\\s*(?:—|-|:|•|x\\d+)?\\s*(\\d[\\d\\s'_,.]*)\\s*(?:\\$|руб|монет|coins|бакс).*$");
    private static final Pattern ANY_NUMBER = Pattern.compile("(\\d[\\d\\s'_,.]*?)\\s*(?:\\$|руб|монет|coins|бакс)");
    private static final Pattern BARE_PRICE = Pattern.compile("(?:цена|price|стоимость)\\D{0,6}(\\d[\\d\\s'_,.]*)");
    private static final Pattern COUNT_SUFFIX = Pattern.compile("\\s*[x×]\\s*\\d+$");

    private static volatile List<Listing> latest = List.of();
    private static volatile String latestQuery = "";
    private static volatile long latestAt;
    private static volatile boolean registered;

    /** Subscribes to chat packets once; the listener stays registered for the whole session. */
    public static synchronized void ensureListening() {
        if (registered) return;
        registered = true;
        vesence.event.EventManager.register(new Listener());
    }

    public static final class Listener {
        @EventInit
        public void onPacket(EventPacket event) {
            if (!event.isReceive()) return;
            // Market results can arrive as chat lines or as a container menu opened by
            // /market search. Parse both; the screen scan below runs on the tick after the
            // menu opens, when its slots are already filled.
            if (event.getPacket() instanceof net.minecraft.network.packet.s2c.play.GameMessageS2CPacket packet
                    && !packet.overlay()) {
                List<Listing> parsed = parse(packet.content().getString());
                if (!parsed.isEmpty()) {
                    accumulate(parsed);
                }
            }
            scanOpenMarketScreen();
        }

        @EventInit
        public void onTick(vesence.event.lifecycle.ClientTickEvent event) {
            scanOpenMarketScreen();
        }

        /** Chat lines of one search arrive one after another: keep accumulating them. */
        private static synchronized void accumulate(List<Listing> parsed) {
            long now = System.currentTimeMillis();
            List<Listing> out = latest.isEmpty() || now - latestAt > 4000L
                    ? new ArrayList<>()
                    : new ArrayList<>(latest);
            out.addAll(parsed);
            latest = List.copyOf(out);
            latestAt = now;
        }

        private void scanOpenMarketScreen() {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.player == null || mc.currentScreen == null) return;
            String title = mc.currentScreen.getTitle() == null ? "" : mc.currentScreen.getTitle().getString().toLowerCase(Locale.ROOT);
            boolean marketScreen = title.contains("market") || title.contains("рынок") || title.contains("аукцион");
            if (!marketScreen) return;
            List<Listing> found = new ArrayList<>();
            for (net.minecraft.screen.slot.Slot slot : mc.player.currentScreenHandler.slots) {
                if (slot.inventory == mc.player.getInventory()) continue;
                ItemStack stack = slot.getStack();
                if (stack.isEmpty()) continue;
                long price = extractPrice(stack);
                if (price > 0) {
                    String idPath = Registries.ITEM.getId(stack.getItem()).getPath();
                    found.add(new Listing(stack.getName().getString(), idPath, price));
                }
            }
            if (!found.isEmpty()) {
                latest = List.copyOf(found);
                latestAt = System.currentTimeMillis();
            }
        }

        private long extractPrice(ItemStack stack) {
            // Price is usually in the lore ("100$", "Цена: 100") or the custom name.
            List<String> lines = new ArrayList<>();
            if (stack.getCustomName() != null) lines.add(stack.getCustomName().getString());
            net.minecraft.component.type.LoreComponent lore = stack.get(net.minecraft.component.DataComponentTypes.LORE);
            if (lore != null) {
                for (net.minecraft.text.Text line : lore.lines()) {
                    lines.add(line.getString());
                }
            }
            for (String line : lines) {
                List<Listing> parsed = parse(line);
                if (!parsed.isEmpty()) return parsed.get(0).price();
                Matcher m = ANY_NUMBER.matcher(line.replaceAll("§.", ""));
                if (m.find()) {
                    Long p = parsePaid(m.group(1));
                    if (p != null && p > 0) return p;
                }
            }
            return -1L;
        }
    }

    /** Parses one chat line into (name, price) listings; empty when it is not a price line. */
    public static List<Listing> parse(String line) {
        if (line == null || line.isBlank()) return List.of();
        String clean = line.replaceAll("§.", "").trim();
        if (clean.isEmpty()) return List.of();

        List<Listing> out = new ArrayList<>();
        Matcher named = NAME_PRICE.matcher(clean);
        if (named.matches()) {
            String name = named.group(1).trim().replaceAll("[\\s\\-•:]+$", "");
            Long price = parsePaid(named.group(2));
            // A name of pure digits ("100$") is a price-only line, not a named listing.
            if (price != null && price > 0 && name.chars().anyMatch(Character::isLetter)) {
                out.add(new Listing(name, null, price));
                return out;
            }
        }
        Matcher any = ANY_NUMBER.matcher(clean);
        while (any.find()) {
            Long price = parsePaid(any.group(1));
            if (price != null && price > 0) {
                out.add(new Listing(latestQuery, null, price));
            }
        }
        if (out.isEmpty()) {
            // Russian servers often print just "Цена: 250" without a currency sign.
            Matcher bare = BARE_PRICE.matcher(clean.toLowerCase(Locale.ROOT));
            if (bare.find()) {
                Long price = parsePaid(bare.group(1));
                if (price != null && price > 0) {
                    out.add(new Listing(latestQuery, null, price));
                }
            }
        }
        return out;
    }

    private static Long parsePaid(String raw) {
        if (raw == null) return null;
        String digits = raw.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) return null;
        try {
            return Long.parseLong(digits);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Runs `/market search <query>` and remembers it as the current query. */
    public static void requestSearch(String query) {
        if (query == null || query.isBlank()) return;
        String trimmed = query.trim();
        synchronized (MarketPrices.class) {
            if (!trimmed.equalsIgnoreCase(latestQuery)) {
                latest = List.of();
            }
            latestQuery = trimmed;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.getNetworkHandler() != null) {
            mc.getNetworkHandler().sendChatCommand("market search " + trimmed);
        }
    }

    public static List<Long> prices() {
        List<Long> result = new ArrayList<>();
        for (Listing listing : latest) result.add(listing.price());
        return result;
    }

    public static List<String> names() {
        List<String> result = new ArrayList<>();
        for (Listing listing : latest) result.add(listing.name());
        return result;
    }

    /** Cheapest / average / undercut price over all latest listings, or -1 when nothing parsed yet. */
    public static long priceFor(Strategy strategy) {
        return computeStrategy(prices(), strategy);
    }

    /** Cheapest / average / undercut price of the listings that belong to this exact item, or -1. */
    public static long priceForItem(ItemStack stack, Strategy strategy) {
        if (stack == null || stack.isEmpty()) return -1L;
        var id = Registries.ITEM.getId(stack.getItem());
        return priceForItem(stack.getName().getString(), id.getPath(), id.toString(), strategy);
    }

    public static long priceForItem(String displayName, String idPath, String idString, Strategy strategy) {
        List<Listing> all = latest;
        if (all.isEmpty()) return -1L;
        String wantedName = normalizeName(displayName);
        String wantedPath = normalizeName(idPath);
        String wantedId = normalizeName(idString);
        String query = normalizeName(latestQuery);
        List<Long> candidates = new ArrayList<>();
        for (Listing listing : all) {
            String name = normalizeName(listing.name());
            boolean match = name.equals(wantedName)
                    || name.equals(wantedPath)
                    || name.equals(wantedId)
                    || (listing.idPath() != null && normalizeName(listing.idPath()).equals(wantedPath))
                    || (name.equals(query) && (query.equals(wantedName) || query.equals(wantedPath) || query.equals(wantedId)));
            if (match) candidates.add(listing.price());
        }
        return computeStrategy(candidates, strategy);
    }

    static long computeStrategy(List<Long> all, Strategy strategy) {
        if (all == null || all.isEmpty()) return -1L;
        long min = Collections.min(all);
        if (strategy == Strategy.AVG) {
            long sum = 0;
            for (long p : all) sum += p;
            return sum / all.size();
        }
        if (strategy == Strategy.UNDER) {
            long under = min - Math.max(1L, min / 20L); // ~5% below
            return under > 0 ? under : min;
        }
        return min;
    }

    /** Lowercase, no color codes, underscores become spaces, a trailing "x64" count is dropped. */
    static String normalizeName(String raw) {
        if (raw == null) return "";
        String s = raw.replaceAll("§.", "").toLowerCase(Locale.ROOT).trim().replace('_', ' ');
        s = COUNT_SUFFIX.matcher(s).replaceAll("");
        return s.replaceAll("\\s+", " ").replaceAll("[\\s\\-•:]+$", "").trim();
    }

    public static String latestQuery() {
        return latestQuery;
    }

    public static long latestAt() {
        return latestAt;
    }

    public static void reset() {
        latest = List.of();
        latestAt = 0L;
        latestQuery = "";
    }

    /** Small info line for the sell screen header. */
    public static void announce() {
        if (latest.isEmpty()) {
            ClientChat.info("AutoSell", "Market search: no listings parsed yet — run /market search <item> in chat");
        } else {
            ClientChat.info("AutoSell", "Market '" + latestQuery + "': " + latest.size()
                    + " listing(s), cheapest " + Collections.min(prices()) + "$");
        }
    }
}
