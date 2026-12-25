package realclient.module.impl.misc;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.text.Text;

/** Auction container/lore parsing helpers, ported from Dimasik AutoBuySortirovkaState to Yarn. */
public final class AutoBuySortirovkaState {
    private static final Pattern TSENA_SS = Pattern.compile("^цена\\s*:\\s*([0-9][0-9\\s\\u00a0\\u202f.,]*)\\s*[$¤₽]?\\s*$");
    private static final Pattern PRODAVETS_SS = Pattern.compile("^продавец\\s*:\\s*([^\\s(]+)(?:\\s*\\((?:онлайн|оффлайн)\\))?\\s*$");

    private AutoBuySortirovkaState() {
    }

    public static boolean isValidAbstractContainerMenu(ScreenHandler handler) {
        return isContainerMenuValid(handler, 53, Items.ARROW, "следующая страница");
    }

    static boolean isValidScreenHandler(ScreenHandler handler) {
        return isValidAbstractContainerMenu(handler);
    }

    public static boolean matchesAbstractContainerMenu(ScreenHandler handler) {
        return isContainerMenuValid(handler, 45, Items.ARROW, "предыдущая страница");
    }

    public static int calculateAbstractContainerMenu(ScreenHandler handler) {
        return calculateScreenHandler(handler);
    }

    public static String selectAbstractContainerMenu(ScreenHandler handler) {
        return selectScreenHandlerText(handler);
    }

    public static boolean isContainerMenuValid(ScreenHandler handler) {
        return handler != null && handler.slots.size() >= 54
            && isContainerMenuValid(handler, 3, Items.HOPPER, "сортировка")
            && isContainerMenuValid(handler, 5, Items.COMPARATOR, "выбрать категорию");
    }

    private static boolean isContainerMenuValid(ScreenHandler handler, int slot, Item item, String text) {
        if (handler == null || slot >= handler.slots.size()) return false;
        ItemStack stack = handler.getSlot(slot).getStack();
        return stack.isOf(item) && resolveText(stack.getName().getString()).equals(text);
    }

    public static String resolveText(String text) {
        return text == null ? "" : text.replace('\u00a0', ' ').replace('\u202f', ' ').trim().toLowerCase(Locale.ROOT);
    }

    public static long parseTime(String text) {
        Matcher matcher = TSENA_SS.matcher(resolveText(text));
        if (!matcher.matches()) return 0L;
        try {
            return Long.parseLong(matcher.group(1).replaceAll("[^0-9]", ""));
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    public static int calculateScreenHandler(ScreenHandler handler) {
        return handler != null && isContainerMenuValid(handler, 4, Items.SNOWBALL, "обновить аукцион") ? 4 : -1;
    }

    public static boolean isStackValid(ItemStack stack) {
        if (!stack.isEmpty() && computeTime(stack) > 0L && findText(stack) != null) {
            LoreComponent lore = stack.get(DataComponentTypes.LORE);
            return lore != null && lore.lines().stream().anyMatch(line -> resolveText(line.getString()).equals("нажмите, чтобы купить"));
        }
        return false;
    }

    public static String findText(ItemStack stack) {
        LoreComponent lore = stack.get(DataComponentTypes.LORE);
        if (lore == null) return null;
        for (Text line : lore.lines()) {
            String seller = buildText(line.getString());
            if (seller != null) return seller;
        }
        return null;
    }

    public static int select(ScreenHandler handler) {
        if (handler != null && !isContainerMenuValid(handler)) {
            int first = -1;
            for (int i = 0; i < Math.min(54, handler.slots.size()); i++) {
                ItemStack stack = handler.getSlot(i).getStack();
                if (stack.isOf(Items.LIME_STAINED_GLASS_PANE)) {
                    if (resolveText(stack.getName().getString()).contains("купить")) return i;
                    if (first == -1) first = i;
                }
            }
            return first;
        }
        return -1;
    }

    public static String buildText(String text) {
        Matcher matcher = PRODAVETS_SS.matcher(resolveText(text));
        return matcher.matches() ? matcher.group(1) : null;
    }

    public static long computeTime(ItemStack stack) {
        LoreComponent lore = stack.get(DataComponentTypes.LORE);
        if (lore == null) return 0L;
        for (Text line : lore.lines()) {
            long time = parseTime(line.getString());
            if (time > 0L) return time;
        }
        return 0L;
    }

    static String createText(ItemStack stack, long time) {
        ItemStack copy = stack.copy();
        copy.remove(DataComponentTypes.LORE);
        StringBuilder builder = new StringBuilder()
            .append(findText(stack)).append('|').append(time).append('|').append(stack.getCount())
            .append('|').append(ItemStack.hashCode(copy));
        LoreComponent lore = stack.get(DataComponentTypes.LORE);
        if (lore != null) {
            for (Text line : lore.lines()) {
                String text = resolveText(line.getString());
                if (text.startsWith("продавец:")) break;
                builder.append('|').append(text);
            }
        }
        return builder.toString();
    }

    static String selectScreenHandlerText(ScreenHandler handler) {
        if (handler == null || handler.slots.isEmpty()) return null;
        LoreComponent lore = handler.getSlot(3).getStack().get(DataComponentTypes.LORE);
        if (lore == null) return null;
        for (Text line : lore.lines()) {
            Optional<String> found = line.visit((style, text) -> {
                var color = style.getColor();
                String cleaned = resolveText(text).replace("•", "").trim();
                return color != null && color.getRgb() == 16755200 && cleaned.startsWith("сначала ")
                    ? Optional.of(cleaned) : Optional.empty();
            }, net.minecraft.text.Style.EMPTY);
            if (found.isPresent()) return found.get();
        }
        return null;
    }
}
