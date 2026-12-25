package realclient.module.impl.misc;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.setting.Setting;
import realclient.utils.silentrot.automation.AuctionLore;
import realclient.utils.silentrot.automation.ServerAmounts;
import realclient.utils.silentrot.module.SilentModule;
import realclient.utils.silentrot.setting.BooleanSetting;

/**
 * AuctionHelper — порт AuctionHelperModule из Silent, только режим ReallyWorld: подсветка самых выгодных лотов
 * (зелёный/жёлтый/оранжевый), красная подсветка просроченных, строка «Цена за 1 шт» и эффекты зелий в подсказке.
 */
@IModule(name = "AuctionHelper", description = "Highlights profitable lots and prices at the ReallyWorld auction", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public class AuctionHelper extends SilentModule {

    private static final Pattern PAGE_FRACTION = Pattern.compile("(?U)\\b\\d+\\s*/\\s*\\d+\\b");
    private static final Pattern AMOUNT = Pattern.compile("(?iu)(\\d+(?:[\\s\\u00A0,_.'’]\\d+)*)(?:\\s*([kкmмbб]))?");
    private static final Pattern EXPIRED = Pattern.compile("(?Ui)\\b(?:ист[её]к|истекло|просрочен(?:а|о|ы)?|expired|outdated)\\b");
    private static final Pattern LEGACY_FORMATTING = Pattern.compile("(?i)§[0-9a-fk-orx]");
    private static final Pattern DECORATIVE_X = Pattern.compile("(?iu)(^|\\s)[xх]{2,}(?=\\s|$)");
    private static final Pattern CUSTOM_GLYPHS = Pattern.compile("[\\u4E00-\\u9FFF\\u3400-\\u4DBF\\uF900-\\uFAFF\\uE000-\\uF8FF■□▲△▼▽◆◇○●★☆✓→←↑↓‡†¬∽]+");
    private static final Pattern NON_NAME_CHARACTER = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    public final BooleanSetting moreThanOne = this.register(new BooleanSetting("More Than One", false));
    public final BooleanSetting priceForOneItem = this.register(new BooleanSetting("Price Per Item", true));

    private static HandledScreen<?> cachedScreen;
    private static int cachedMenuHash;
    private static long cachedMenuTime;
    private static Map<Slot, Integer> cachedRanks = new HashMap<>();
    private static HandledScreen<?> lastAuctionScreen;
    private static int lastAuctionHash;
    private static boolean lastAuctionResult;
    private static long lastAuctionCheckTime;

    private static AuctionHelper instance;

    public AuctionHelper() {
        instance = this;
    }

    private static boolean enabled() {
        return instance != null && instance.enable;
    }

    // ------------------------------------------------------------------ заголовок / экран

    private static String normalizeName(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFKC);
        normalized = LEGACY_FORMATTING.matcher(normalized).replaceAll("");
        normalized = normalized.toLowerCase(Locale.ROOT).replace('ё', 'е');
        normalized = CUSTOM_GLYPHS.matcher(normalized).replaceAll(" ");
        normalized = NON_NAME_CHARACTER.matcher(normalized).replaceAll(" ");
        normalized = DECORATIVE_X.matcher(normalized).replaceAll(" ");
        return WHITESPACE.matcher(normalized).replaceAll(" ").trim();
    }

    private static boolean matchesTitle(String title) {
        if (title == null || title.isBlank()) {
            return false;
        }
        String clean = LEGACY_FORMATTING.matcher(title).replaceAll("");
        String normalized = normalizeName(clean);
        if (normalized.contains("донат магазин") || normalized.contains("все для pvp")
            || normalized.startsWith("помощь") || normalized.contains("премиум магазин")) {
            return false;
        }
        boolean auction = normalized.contains("аукцион") || normalized.contains("auction")
            || normalized.contains("поиск") || normalized.contains("search");
        return auction || normalized.contains("рынок") || normalized.contains("товары") || normalized.contains("лоты");
    }

    public static boolean isAuctionTitle(String title) {
        return enabled() && title != null && !title.isBlank() && matchesTitle(title);
    }

    private static int computeMenuHash(ScreenHandler handler) {
        int hash = handler.slots.size();
        for (Slot slot : handler.slots) {
            if (slot.hasStack()) {
                ItemStack stack = slot.getStack();
                hash = 31 * hash + stack.getItem().hashCode() + stack.getCount();
            }
        }
        return hash;
    }

    public static boolean isAuctionScreen(HandledScreen<?> screen) {
        if (enabled() && screen != null) {
            long now = System.currentTimeMillis();
            int hash = computeMenuHash(screen.getScreenHandler());
            if (screen == lastAuctionScreen && hash == lastAuctionHash && now - lastAuctionCheckTime < 250L) {
                return lastAuctionResult;
            }
            boolean result = checkIsAuctionScreen(screen);
            lastAuctionScreen = screen;
            lastAuctionHash = hash;
            lastAuctionCheckTime = now;
            lastAuctionResult = result;
            return result;
        }
        return false;
    }

    private static boolean checkIsAuctionScreen(HandledScreen<?> screen) {
        if (isAuctionTitle(screen.getTitle().getString())) {
            return true;
        }
        ScreenHandler handler = screen.getScreenHandler();
        if (handler == null) {
            return false;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        for (Slot slot : handler.slots) {
            if (slot != null && slot.hasStack() && (client.player == null || slot.inventory != client.player.getInventory())) {
                ItemStack stack = slot.getStack();
                if (hasListingMarker(stack) || extractPrice(stack) > 0L) {
                    return true;
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ цена / лот

    private static List<Text> lore(ItemStack stack) {
        LoreComponent lore = stack.get(DataComponentTypes.LORE);
        return lore == null ? List.of() : lore.lines();
    }

    private static boolean hasListingMarker(ItemStack stack) {
        for (Text text : lore(stack)) {
            String normalized = normalizeName(LEGACY_FORMATTING.matcher(text.getString()).replaceAll(""));
            if (normalized.contains("нажмите чтобы купить") || normalized.contains("нажмите для покупки")
                || normalized.contains("нажмите лкм") || normalized.contains("нажмите")
                || normalized.contains("Seller") || normalized.contains("seller")
                || normalized.contains("click to buy") || normalized.contains("купить сейчас")
                || normalized.contains("истекает через") || normalized.contains("время действия")
                || normalized.contains("истекает")) {
                return true;
            }
        }
        return false;
    }

    private static boolean isPriceLine(String line) {
        if (line == null || line.isBlank()) {
            return false;
        }
        String clean = LEGACY_FORMATTING.matcher(line).replaceAll("");
        String normalized = normalizeName(clean);
        if (normalized.contains("Seller") || normalized.contains("seller") || normalized.contains("истекает")) {
            return false;
        }
        return normalized.contains("Price") || normalized.contains("стоимост") || normalized.contains("buy")
            || normalized.contains("price") || normalized.contains("cost") || normalized.contains("coins")
            || normalized.contains("за штуку") || normalized.contains("за 1 шт")
            || clean.contains("$") || clean.contains("⛃") || clean.contains("₽");
    }

    private static long parseAmount(String number, String suffix) {
        String lowered = suffix == null ? "" : suffix.toLowerCase(Locale.ROOT);
        long multiplier = switch (lowered) {
            case "k", "к" -> 1000L;
            case "m", "м" -> 1000000L;
            case "b", "б" -> 1000000000L;
            default -> 1L;
        };
        try {
            String text = lowered;
            if (multiplier > 1L) {
                text = number.replaceAll("[\\s\\u00A0_'’]", "");
                int separator = Math.max(text.lastIndexOf(46), text.lastIndexOf(44));
                if (separator >= 0 && text.length() - separator - 1 <= 2) {
                    double value = Double.parseDouble(text.replace(',', '.'));
                    return Math.round(value * multiplier);
                }
            }
            text = number.replaceAll("\\D", "");
            if (text.isEmpty()) {
                return -1L;
            }
            long value = Long.parseLong(text);
            return multiplier != 1L && value > Long.MAX_VALUE / multiplier ? Long.MAX_VALUE : value * multiplier;
        } catch (NumberFormatException failure) {
            return -1L;
        }
    }

    private static long parseLargestAmount(String text) {
        if (text == null || text.isBlank()) {
            return -1L;
        }
        String clean = LEGACY_FORMATTING.matcher(text).replaceAll("");
        long best = -1L;
        Matcher matcher = AMOUNT.matcher(clean);
        while (matcher.find()) {
            best = Math.max(best, parseAmount(matcher.group(1), matcher.group(2)));
        }
        if (best <= 0L) {
            OptionalLong largest = ServerAmounts.largestAmount(clean);
            if (largest.isPresent()) {
                best = Math.max(best, largest.getAsLong());
            }
        }
        return best;
    }

    public static long extractPrice(ItemStack stack) {
        long price = -1L;
        for (Text text : lore(stack)) {
            String line = text.getString();
            if (isPriceLine(line)) {
                price = Math.max(price, parseLargestAmount(line));
            }
        }
        if (price <= 0L) {
            OptionalLong listing = AuctionLore.listingPrice(stack);
            if (listing.isPresent()) {
                price = listing.getAsLong();
            }
        }
        return price;
    }

    public static String formatPrice(long price) {
        return String.format(Locale.ROOT, "%,d", price).replace(',', ' ');
    }

    public static boolean isOutdated(ItemStack stack) {
        for (Text text : lore(stack)) {
            String clean = LEGACY_FORMATTING.matcher(text.getString()).replaceAll("");
            String normalized = normalizeName(clean);
            if (!normalized.contains("истекает через") && !normalized.contains("время действия") && !normalized.contains("истекает")
                && (EXPIRED.matcher(clean).find()
                || normalized.contains("снят с продажи") || normalized.contains("already bought")
                || normalized.contains("лот просрочен") || normalized.contains("срок истек")
                || normalized.contains("товар недоступен") || normalized.contains("listing unavailable"))) {
                return true;
            }
        }
        return false;
    }

    private static String unitPriceLabel(String price) {
        return "§7Price per item: §6" + price;
    }

    private static void insertAfterPrice(List<Text> texts, Text text) {
        for (int i = 0; i < texts.size(); i++) {
            if (isPriceLine(texts.get(i).getString())) {
                texts.add(i + 1, text);
                return;
            }
        }
        texts.add(text);
    }

    // ------------------------------------------------------------------ ранги лотов

    private record SlotPrice(Slot slot, ItemStack stack, double unitPrice, long totalPrice) {
    }

    private static Map<Slot, Integer> computeMenuRanks(HandledScreen<?> screen) {
        ScreenHandler handler = screen.getScreenHandler();
        if (handler == null) {
            return Map.of();
        }
        long now = System.currentTimeMillis();
        int hash = computeMenuHash(handler);
        if (screen == cachedScreen && hash == cachedMenuHash && now - cachedMenuTime < 250L) {
            return cachedRanks;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        ArrayList<SlotPrice> prices = new ArrayList<>();
        for (Slot slot : handler.slots) {
            if (slot != null && slot.hasStack() && (client.player == null || slot.inventory != client.player.getInventory())) {
                ItemStack stack = slot.getStack();
                if (!stack.isEmpty() && !isOutdated(stack)) {
                    long total = extractPrice(stack);
                    if (total > 0L) {
                        int count = Math.max(1, stack.getCount());
                        double unit = instance != null && instance.priceForOneItem.getValue() ? (double) total / count : total;
                        prices.add(new SlotPrice(slot, stack, unit, total));
                    }
                }
            }
        }
        HashMap<Slot, Integer> ranks = new HashMap<>();
        boolean more = instance != null && instance.moreThanOne.getValue();
        if (!prices.isEmpty()) {
            prices.sort(Comparator.comparingDouble(price -> price.unitPrice));
            double best = prices.get(0).unitPrice;
            double second = -1.0;
            double third = -1.0;
            for (SlotPrice price : prices) {
                if (Math.abs(price.unitPrice - best) < 0.001) {
                    ranks.put(price.slot, 1);
                } else if (more) {
                    if (second < 0.0 || Math.abs(price.unitPrice - second) < 0.001) {
                        second = price.unitPrice;
                        ranks.put(price.slot, 2);
                    } else if (third < 0.0 || Math.abs(price.unitPrice - third) < 0.001) {
                        third = price.unitPrice;
                        ranks.put(price.slot, 3);
                    }
                }
            }
        }
        cachedScreen = screen;
        cachedMenuHash = hash;
        cachedMenuTime = now;
        cachedRanks = ranks;
        return ranks;
    }

    private static int getSlotRank(HandledScreen<?> screen, Slot slot) {
        if (instance == null || screen == null || slot == null || screen.getScreenHandler() == null) {
            return 0;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && slot.inventory == client.player.getInventory()) {
            return 0;
        }
        return computeMenuRanks(screen).getOrDefault(slot, 0);
    }

    private static int getStackRankOnScreen(HandledScreen<?> screen, Slot hovered, ItemStack stack) {
        if (screen == null) {
            return 0;
        }
        Map<Slot, Integer> ranks = computeMenuRanks(screen);
        if (hovered != null && ranks.containsKey(hovered)) {
            return ranks.get(hovered);
        }
        for (Map.Entry<Slot, Integer> entry : ranks.entrySet()) {
            if (entry.getKey().getStack() == stack) {
                return entry.getValue();
            }
        }
        return 0;
    }

    private static int rgba(int r, int g, int b, int a) {
        return (a & 0xFF) << 24 | (r & 0xFF) << 16 | (g & 0xFF) << 8 | b & 0xFF;
    }

    /** Цвет подсветки слота аукциона (ARGB) или 0. */
    public static int slotOverlayColor(HandledScreen<?> screen, Slot slot) {
        if (!enabled() || screen == null || slot == null || !slot.hasStack() || !isAuctionScreen(screen)) {
            return 0;
        }
        ItemStack stack = slot.getStack();
        if (stack.isEmpty()) {
            return 0;
        }
        if (extractPrice(stack) <= 0L && !hasListingMarker(stack)) {
            return 0;
        }
        if (isOutdated(stack)) {
            return rgba(255, 52, 62, 105);
        }
        int rank = getSlotRank(screen, slot);
        if (rank == 1) {
            return rgba(0, 230, 80, 110);
        }
        if (instance.moreThanOne.getValue()) {
            if (rank == 2) {
                return rgba(255, 215, 0, 100);
            }
            if (rank == 3) {
                return rgba(255, 140, 0, 100);
            }
        }
        return 0;
    }

    // ------------------------------------------------------------------ подсказка

    private static String roman(int value) {
        return switch (value) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            case 6 -> "VI";
            case 7 -> "VII";
            case 8 -> "VIII";
            case 9 -> "IX";
            case 10 -> "X";
            default -> String.valueOf(value);
        };
    }

    private static String formatDuration(int ticks) {
        if (ticks <= 0) {
            return "";
        }
        long seconds = Math.max(1L, (ticks + 19L) / 20L);
        long hours = seconds / 3600L;
        long minutes = seconds % 3600L / 60L;
        long rest = seconds % 60L;
        return hours > 0L ? String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, rest)
            : String.format(Locale.ROOT, "%d:%02d", minutes, rest);
    }

    private static void appendPotionEffects(List<Text> texts, ItemStack stack) {
        PotionContentsComponent contents = stack.get(DataComponentTypes.POTION_CONTENTS);
        if (contents == null) {
            return;
        }
        List<StatusEffectInstance> effects = new ArrayList<>();
        contents.getEffects().forEach(effects::add);
        if (effects.isEmpty()) {
            return;
        }
        texts.add(Text.literal("Effects:").formatted(Formatting.DARK_GRAY));
        for (StatusEffectInstance effect : effects) {
            String name = effect.getEffectType().value().getName().getString();
            String duration = effect.isInfinite() ? "∞" : formatDuration(effect.getDuration());
            String suffix = duration.isEmpty() ? "" : " • " + duration;
            texts.add(Text.literal(" • " + name + " " + roman(effect.getAmplifier() + 1) + suffix)
                .formatted(effect.getEffectType().value().getCategory().getFormatting()));
        }
    }

    /** Дополняет подсказку предмета на экране аукциона (вызывается из HandledScreenAuctionMixin). */
    public static List<Text> augmentTooltip(HandledScreen<?> screen, Slot hovered, ItemStack stack, List<Text> texts) {
        if (!enabled() || stack == null || stack.isEmpty() || texts == null || screen == null || !isAuctionScreen(screen)) {
            return texts;
        }
        long price = extractPrice(stack);
        if (price <= 0L && !hasListingMarker(stack)) {
            return texts;
        }
        ArrayList<Text> result = new ArrayList<>(texts);
        if (instance.priceForOneItem.getValue() && price > 0L && stack.getCount() > 1) {
            long unit = Math.max(1L, price / stack.getCount());
            insertAfterPrice(result, Text.literal(unitPriceLabel(formatPrice(unit))));
        }
        appendPotionEffects(result, stack);
        if (!isOutdated(stack)) {
            int rank = getStackRankOnScreen(screen, hovered, stack);
            MutableText mark = null;
            if (rank == 1) {
                mark = Text.literal("§a✔ Most profitable lot");
            } else if (instance.moreThanOne.getValue()) {
                if (rank == 2) {
                    mark = Text.literal("§e✔ 2nd most profitable lot");
                } else if (rank == 3) {
                    mark = Text.literal("§6✔ 3rd most profitable lot");
                }
            }
            if (mark != null) {
                int buyLine = -1;
                for (int i = 0; i < result.size(); i++) {
                    String line = normalizeName(result.get(i).getString());
                    if (line.contains("нажмите чтобы купить") || line.contains("click to buy") || line.contains("купить сейчас")) {
                        buyLine = i;
                        break;
                    }
                }
                if (buyLine >= 0) {
                    result.add(buyLine, mark);
                } else {
                    result.add(mark);
                }
            }
        }
        return result;
    }
}
