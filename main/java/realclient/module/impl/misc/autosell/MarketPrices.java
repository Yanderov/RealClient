package realclient.module.impl.misc.autosell;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.utils.chat.ClientChat;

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

    /** Where a price came from: a lot listing, or the stats lines of the market item page. */
    enum Kind {
        LOT,
        MIN,
        AVG
    }

    record Listing(String name, String idPath, long price, Kind kind) {
        Listing(String name, String idPath, long price) {
            this(name, idPath, price, Kind.LOT);
        }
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
        realclient.event.EventManager.register(new Listener());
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
        public void onTick(realclient.event.lifecycle.ClientTickEvent event) {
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
            String title = mc.currentScreen.getTitle() == null ? "" : mc.currentScreen.getTitle().getString();
            boolean titleMatch = isMarketTitle(title);
            // The stats screen title varies; the marker path only runs inside a container GUI.
            if (!titleMatch && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.ingame.HandledScreen<?>)) return;
            List<Listing> found = new ArrayList<>();
            boolean markerSeen = false;
            for (net.minecraft.screen.slot.Slot slot : mc.player.currentScreenHandler.slots) {
                if (slot.inventory == mc.player.getInventory()) continue;
                ItemStack stack = slot.getStack();
                if (stack.isEmpty()) continue;
                if (hasMarketMarker(stack)) markerSeen = true;
                found.addAll(listingsOf(stack));
            }
            if (!titleMatch && !markerSeen) return;
            if (!found.isEmpty()) {
                latest = List.copyOf(found);
                latestAt = System.currentTimeMillis();
            }
        }

        /**
         * Prices of one market slot. The item stats page carries per-item stats lore
         * ("Минимальная цена: 250" / "Средняя цена: 404" next to a "68,496"-style count line
         * that must never be read as a price): both lines become kind-tagged listings so the
         * Cheapest/Average strategies each get their own number. Plain lot lore prices are
         * for the whole stack and are divided down to per-item, like AuctionHelper on /ah.
         */
        private List<Listing> listingsOf(ItemStack stack) {
            String idPath = Registries.ITEM.getId(stack.getItem()).getPath();
            String name = stack.getName().getString();
            List<Listing> out = new ArrayList<>();
            if (hasStatsLore(stack)) {
                for (net.minecraft.text.Text line : loreLines(stack)) {
                    String text = line.getString();
                    String normalized = normalizeName(text);
                    Kind kind = null;
                    if (normalized.contains("minimum price") || normalized.contains("минимальная цена") || normalized.contains("минимальная стоимость")
                            || normalized.contains("min price")) {
                        kind = Kind.MIN;
                    } else if (normalized.contains("средняя цена") || normalized.contains("средняя стоимость")
                            || normalized.contains("avg price") || normalized.contains("average price")) {
                        kind = Kind.AVG;
                    }
                    if (kind != null) {
                        Long amount = amountAfterLabel(text);
                        if (amount != null && amount > 0) {
                            out.add(new Listing(name, idPath, amount, kind));
                        }
                    }
                }
                return out;
            }
            long total = realclient.module.impl.misc.AuctionHelper.extractPrice(stack);
            if (total > 0) {
                long perItem = Math.max(1L, total / Math.max(1, stack.getCount()));
                out.add(new Listing(name, idPath, perItem, Kind.LOT));
            }
            return out;
        }

        private boolean hasStatsLore(ItemStack stack) {
            for (net.minecraft.text.Text line : loreLines(stack)) {
                String normalized = normalizeName(line.getString());
                if (normalized.contains("minimum price") || normalized.contains("средняя цена")
                        || normalized.contains("предметов на маркете")) {
                    return true;
                }
            }
            return false;
        }

        private boolean hasMarketMarker(ItemStack stack) {
            for (net.minecraft.text.Text line : loreLines(stack)) {
                String normalized = normalizeName(line.getString()).replace(",", "");
                if (normalized.contains("нажмите чтобы перейти к покупке")
                        || normalized.contains("предметов на маркете")
                        || normalized.contains("minimum price")
                        || normalized.contains("нажмите чтобы купить")
                        || normalized.contains("купить сейчас")) {
                    return true;
                }
            }
            return false;
        }

        private java.util.List<net.minecraft.text.Text> loreLines(ItemStack stack) {
            net.minecraft.component.type.LoreComponent lore = stack.get(net.minecraft.component.DataComponentTypes.LORE);
            return lore == null ? java.util.List.of() : lore.lines();
        }

    }

    /** Parses one chat line into (name, price) listings; empty when it is not a price line. */
    public static List<Listing> parse(String line) {
        if (line == null || line.isBlank()) return List.of();
        String clean = line.replaceAll("§.", "").trim();
        if (clean.isEmpty()) return List.of();

        List<Listing> out = new ArrayList<>();
        // Stats lines printed in chat ("Минимальная цена: 250" / "Средняя цена: 404"):
        // tag them by kind so the Average strategy does not average min+avg together.
        String lowered = clean.toLowerCase(Locale.ROOT);
        Kind statsKind = null;
        if (lowered.contains("minimum price") || lowered.contains("минимальная цена") || lowered.contains("минимальная стоимость")) {
            statsKind = Kind.MIN;
        } else if (lowered.contains("средняя цена") || lowered.contains("средняя стоимость")) {
            statsKind = Kind.AVG;
        }
        if (statsKind != null) {
            Long amount = amountAfterLabel(clean);
            if (amount != null && amount > 0) {
                out.add(new Listing(latestQuery, null, amount, statsKind));
                return out;
            }
        }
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

    /**
     * Market/auction container titles, same detection AuctionHelper uses on /ah
     * (аукцион/поиск/рынок/товары/лоты/market), minus shop screens that must not match.
     */
    public static boolean isMarketTitle(String title) {
        if (title == null || title.isBlank()) return false;
        String clean = title.replaceAll("§.", "").toLowerCase(Locale.ROOT);
        if (clean.contains("донат магазин") || clean.contains("все для pvp")
                || clean.startsWith("помощь") || clean.contains("премиум магазин")) {
            return false;
        }
        return clean.contains("аукцион") || clean.contains("auction")
                || clean.contains("поиск") || clean.contains("search")
                || clean.contains("рынок") || clean.contains("товары")
                || clean.contains("лоты") || clean.contains("market");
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
        return selectPrice(latest, strategy);
    }

    /**
     * First amount after the label colon of a stats line ("Минимальная цена: 1 250" -&gt; 1250).
     * Thousand separators (space, NBSP, comma, dot, apostrophe) are stripped by parsePaid.
     */
    static Long amountAfterLabel(String line) {
        if (line == null) return null;
        String clean = line.replaceAll("§.", "");
        int colon = clean.indexOf(':');
        String tail = colon >= 0 ? clean.substring(colon + 1) : clean;
        Matcher digits = AMOUNT.matcher(tail);
        return digits.find() ? parsePaid(digits.group(1)) : null;
    }

    private static final Pattern AMOUNT = Pattern.compile("(\\d[\\d\\s\\u00A0'_,.]*)");

    /**
     * Picks the sell price for a strategy: stats AVG lines feed only the Average strategy
     * (the "Средняя цена" number itself), MIN/LOT prices feed Cheapest and Undercut.
     */
    static long selectPrice(List<Listing> listings, Strategy strategy) {
        if (listings == null || listings.isEmpty()) return -1L;
        List<Long> base = new ArrayList<>();
        List<Long> avgKind = new ArrayList<>();
        for (Listing listing : listings) {
            if (listing.price() <= 0) continue;
            if (listing.kind() == Kind.AVG) {
                avgKind.add(listing.price());
            } else {
                base.add(listing.price());
            }
        }
        if (strategy == Strategy.AVG && !avgKind.isEmpty()) {
            return computeStrategy(avgKind, Strategy.AVG);
        }
        return computeStrategy(base, strategy);
    }

    /** Cheapest / average / undercut price of the listings that belong to this exact item, or -1. */
    public static long priceForItem(ItemStack stack, Strategy strategy) {
        if (stack == null || stack.isEmpty()) return -1L;
        var id = Registries.ITEM.getId(stack.getItem());
        return priceForItem(stack.getName().getString(), russianName(stack), id.getPath(), id.toString(), strategy);
    }

    public static long priceForItem(String displayName, String idPath, String idString, Strategy strategy) {
        return priceForItem(displayName, null, idPath, idString, strategy);
    }

    public static long priceForItem(String displayName, String russianName, String idPath, String idString, Strategy strategy) {
        List<Listing> all = latest;
        if (all.isEmpty()) return -1L;
        String wantedName = normalizeName(displayName);
        String wantedRu = normalizeName(russianName);
        String wantedPath = normalizeName(idPath);
        String wantedId = normalizeName(idString);
        String query = normalizeName(latestQuery);
        List<Listing> candidates = new ArrayList<>();
        for (Listing listing : all) {
            String name = normalizeName(listing.name());
            boolean match = name.equals(wantedName)
                    || (!wantedRu.isEmpty() && name.equals(wantedRu))
                    || name.equals(wantedPath)
                    || name.equals(wantedId)
                    || (listing.idPath() != null && normalizeName(listing.idPath()).equals(wantedPath))
                    || (name.equals(query) && (query.equals(wantedName) || query.equals(wantedRu)
                            || query.equals(wantedPath) || query.equals(wantedId)));
            if (match) candidates.add(listing);
        }
        return selectPrice(candidates, strategy);
    }

    /**
     * The item's name in Russian, from the game's ru_ru language table. The market search is
     * in Russian ("/market search морковь"), while the display name follows the client language,
     * so an English client would otherwise search for "Carrot" and find nothing.
     */
    public static String russianName(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "";
        return russianNames().getOrDefault(stack.getItem().getTranslationKey(), "");
    }

    /** What to type after "/market search": the server's (Russian) name for this stack. */
    public static String queryFor(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "";
        if (stack.getCustomName() != null) {
            String custom = cleanText(stack.getCustomName().getString());
            if (!custom.isEmpty()) return custom;
        }
        String ru = russianName(stack);
        if (!ru.isBlank()) return ru;
        return cleanText(stack.getName().getString());
    }

    private static String cleanText(String text) {
        return text == null ? "" : text.replaceAll("§.", "").trim();
    }

    private static volatile Map<String, String> RU_NAMES;

    private static Map<String, String> russianNames() {
        Map<String, String> loaded = RU_NAMES;
        if (loaded != null) return loaded;
        synchronized (MarketPrices.class) {
            if (RU_NAMES != null) return RU_NAMES;
            Map<String, String> map = new HashMap<>();
            try {
                MinecraftClient mc = MinecraftClient.getInstance();
                if (mc != null && mc.getResourceManager() != null) {
                    var resource = mc.getResourceManager().getResource(Identifier.ofVanilla("lang/ru_ru.json"));
                    if (resource.isPresent()) {
                        try (InputStream in = resource.get().getInputStream();
                             InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                            json.entrySet().forEach(e -> {
                                if (e.getValue().isJsonPrimitive()) map.put(e.getKey(), e.getValue().getAsString());
                            });
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            RU_NAMES = map;
            return map;
        }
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
        String s = raw.replaceAll("§.", "").toLowerCase(Locale.ROOT).replace('ё', 'е').trim().replace('_', ' ');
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
