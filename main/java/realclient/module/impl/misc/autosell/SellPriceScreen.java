package realclient.module.impl.misc.autosell;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.MathHelper;
import realclient.ui.PanelScreen;

/**
 * AutoSell setup: click items in your own inventory to sell them (all stacks of a selected
 * item are sold), set the price per item on the right. Search below adds items that are not
 * in the inventory right now. Items without a price are not sold.
 */
@Environment(EnvType.CLIENT)
public final class SellPriceScreen extends PanelScreen {
    private static final float ROW = 24.0F;
    private static final float CELL = 28.0F;
    private static final float CELL_GAP = 3.0F;

    private final Field search = new Field("Search item by name or id...", 40, c -> c >= 32 && c != 127, () -> {
    });
    private final Map<String, Field> priceFields = new HashMap<>();
    private float listScroll;
    private float foundScroll;
    private float listX;
    private float listY;
    private float listW;
    private float listH;
    private float pickX;
    private float pickY;
    private float pickW;
    private float pickH;

    public SellPriceScreen() {
        super("AutoSell");
    }

    @Override
    protected float panelWidth() {
        return 560.0F;
    }

    @Override
    protected float panelHeight() {
        return 340.0F;
    }

    @Override
    public void removed() {
        SellPrices.save();
    }

    @Override
    protected void draw(float x, float y, int mx, int my) {
        text("AutoSell", x + 12, y + 11, 10, WHITE);
        // Market parses automatically in the module loop (Price source: Market). No button here.
        String marketInfo = MarketPrices.prices().isEmpty()
                ? "Market: not searched"
                : "Market '" + MarketPrices.latestQuery() + "': " + MarketPrices.prices().size()
                        + " lots, min " + java.util.Collections.min(MarketPrices.prices()) + "$";
        String shownMarket = fit(marketInfo, 7, 230);
        text(shownMarket, x + panelWidth() - 10 - textWidth(shownMarket, 7), y + 13, 7,
                MarketPrices.prices().isEmpty() ? DIM : accent());
        text("Click an item in your inventory to sell it. Price is per item.",
                x + 12, y + 27, 7.5F, GRAY);
        this.pickX = x + 10;
        this.pickY = y + 42;
        this.pickW = 284;
        this.pickH = panelHeight() - 52;
        drawInventory(mx, my);
        this.listX = x + 302;
        this.listY = y + 42;
        this.listW = panelWidth() - 312;
        this.listH = panelHeight() - 52;
        drawList(mx, my);
    }

    /** Left side: the real inventory grid (click = sell this item type), search picker below. */
    private void drawInventory(int mx, int my) {
        float gridTop = this.pickY + 18;
        text("Your inventory", this.pickX + 2, this.pickY + 2, 7.5F, WHITE);
        MinecraftClient mc = MinecraftClient.getInstance();
        String hoveredName = null;
        if (mc.player != null) {
            // Vanilla order: main inventory (9..35) on top, hotbar (0..8) at the bottom.
            int[] order = new int[36];
            for (int i = 0; i < 27; i++) order[i] = 9 + i;
            for (int i = 0; i < 9; i++) order[27 + i] = i;
            for (int pos = 0; pos < 36; pos++) {
                int col = pos % 9;
                int row = pos / 9;
                float cellX = this.pickX + 6 + col * (CELL + CELL_GAP);
                float cellY = gridTop + row * (CELL + CELL_GAP);
                ItemStack stack = mc.player.getInventory().getStack(order[pos]);
                boolean selected = !stack.isEmpty() && SellPrices.all().containsKey(SellPrices.key(stack));
                boolean hover = hovered(mx, my, cellX, cellY, CELL, CELL);
                rect(cellX, cellY, CELL, CELL, 4, selected ? accent(56) : hover ? accent(30) : argb(255, 255, 255, 9));
                if (selected) outline(cellX, cellY, CELL, CELL, 4, accent());
                if (!stack.isEmpty()) {
                    item(stack, cellX + (CELL - 16) / 2f, cellY + (CELL - 16) / 2f);
                    if (stack.getCount() > 1) {
                        String count = Integer.toString(stack.getCount());
                        text(count, cellX + CELL - 3 - textWidth(count, 6.5F), cellY + CELL - 10, 6.5F, WHITE);
                    }
                    if (hover) hoveredName = stack.getName().getString();
                    String key = SellPrices.key(stack);
                    hit(cellX, cellY, CELL, CELL, () -> toggleKey(key));
                }
            }
        }
        float statusY = gridTop + 4 * (CELL + CELL_GAP) + 4;
        text(hoveredName != null ? fit(hoveredName, 7.5F, this.pickW)
                        : "Selected items sell from every slot.",
                this.pickX + 2, statusY, 7.5F, hoveredName != null ? WHITE : DIM);

        float searchY = statusY + 14;
        field(this.search, this.pickX, searchY, this.pickW, 17, mx, my);
        float top = searchY + 22;
        float height = this.pickY + this.pickH - top;
        if (height < 30) return;
        rect(this.pickX, top, this.pickW, height, 6, accent(26));
        List<Map.Entry<String, ItemStack>> found = new ArrayList<>(candidates().entrySet());
        if (found.isEmpty()) {
            text(this.search.value.isEmpty() ? "Inventory is empty" : "Nothing found", this.pickX + 10, top + 10, 7.5F, DIM);
            return;
        }
        this.foundScroll = MathHelper.clamp(this.foundScroll, Math.min(0.0F, height - 8 - found.size() * 20.0F), 0.0F);
        beginClip(this.pickX, top + 4, this.pickW, height - 8);
        float rowY = top + 4 + this.foundScroll;
        for (Map.Entry<String, ItemStack> entry : found) {
            if (rowY + 20 > top && rowY < top + height) {
                boolean added = SellPrices.all().containsKey(entry.getKey());
                if (hovered(mx, my, this.pickX + 4, rowY, this.pickW - 8, 19)) {
                    rect(this.pickX + 4, rowY, this.pickW - 8, 19, 4, accent(36));
                }
                item(entry.getValue(), this.pickX + 8, rowY + 1.5F);
                text(fit(entry.getValue().getName().getString(), 7.5F, this.pickW - 44),
                        this.pickX + 28, rowY + 5.5F, 7.5F, added ? DIM : WHITE);
                if (!added) text("+", this.pickX + this.pickW - 14, rowY + 5, 8, GRAY);
                String key = entry.getKey();
                hit(this.pickX + 4, rowY, this.pickW - 8, 19, () -> toggleKey(key));
            }
            rowY += 20;
        }
        endClip();
    }

    /** Right side: selected items with a price field each (price per item). */
    private void drawList(int mx, int my) {
        rect(listX, listY, listW, listH, 6, accent(26));
        text("Sell list — price per item", listX + 10, listY + 8, 7.5F, WHITE);
        Map<String, Long> prices = SellPrices.all();
        if (prices.isEmpty()) {
            text("Nothing selected yet:", listX + 12, listY + 26, 7.5F, DIM);
            text("click items in your inventory on the left.", listX + 12, listY + 37, 7.5F, DIM);
            return;
        }
        float rowsTop = listY + 20;
        float rowsH = listH - 24;
        this.listScroll = MathHelper.clamp(this.listScroll, Math.min(0.0F, rowsH - 4 - prices.size() * ROW), 0.0F);
        beginClip(listX, rowsTop, listW, rowsH);
        float rowY = rowsTop + 2 + this.listScroll;
        for (String key : new ArrayList<>(prices.keySet())) {
            if (rowY + ROW > rowsTop && rowY < rowsTop + rowsH) {
                item(SellPrices.icon(key), listX + 8, rowY + 3);
                long price = prices.getOrDefault(key, 0L);
                text(fit(SellPrices.name(key), 7.5F, listW - 118), listX + 30, rowY + 3, 7.5F, WHITE);
                int inInv = countInInventory(key);
                text(inInv > 0 ? "x" + inInv + " in inventory" : "not in inventory",
                        listX + 30, rowY + 13, 6.5F, price > 0 ? GRAY : accent());
                field(priceField(key), listX + listW - 92, rowY + 3, 62, 17, mx, my);
                button(listX + listW - 25, rowY + 3, 17, 17, "X", mx, my, () -> {
                    SellPrices.all().remove(key);
                    this.priceFields.remove(key);
                    SellPrices.save();
                });
            }
            rowY += ROW;
        }
        endClip();
    }

    private int countInInventory(String key) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return 0;
        int total = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = mc.player.getInventory().getStack(slot);
            if (!stack.isEmpty() && SellPrices.key(stack).equals(key)) total += stack.getCount();
        }
        return total;
    }

    private Field priceField(String key) {
        return this.priceFields.computeIfAbsent(key, name -> {
            Field[] holder = new Field[1];
            holder[0] = new Field("price", 12, c -> c >= '0' && c <= '9', () -> {
                String value = holder[0].value.toString();
                SellPrices.all().put(name, value.isEmpty() ? 0L : Long.parseLong(value));
                SellPrices.save();
            });
            long price = SellPrices.all().getOrDefault(name, 0L);
            if (price > 0) holder[0].set(Long.toString(price));
            return holder[0];
        });
    }

    private void toggleKey(String key) {
        if (SellPrices.all().containsKey(key)) {
            SellPrices.all().remove(key);
            this.priceFields.remove(key);
        } else {
            SellPrices.all().put(key, 0L);
            this.focused = priceField(key);
            // scroll to the new row
            int index = new ArrayList<>(SellPrices.all().keySet()).indexOf(key);
            this.listScroll = Math.min(0.0F, this.listH - 24 - (index + 1) * ROW);
        }
        SellPrices.save();
    }

    private Map<String, ItemStack> candidates() {
        Map<String, ItemStack> result = new LinkedHashMap<>();
        String query = this.search.value.toString().trim().toLowerCase(Locale.ROOT);
        MinecraftClient mc = MinecraftClient.getInstance();
        if (query.isEmpty()) {
            if (mc.player == null) return result;
            for (int slot = 0; slot < 36; slot++) {
                ItemStack stack = mc.player.getInventory().getStack(slot);
                if (!stack.isEmpty()) result.putIfAbsent(SellPrices.key(stack), stack.copyWithCount(1));
            }
            return result;
        }
        for (Item item : Registries.ITEM) {
            if (item == Items.AIR) continue;
            ItemStack stack = new ItemStack(item);
            if (stack.getName().getString().toLowerCase(Locale.ROOT).contains(query)
                    || Registries.ITEM.getId(item).getPath().contains(query)) {
                result.put(SellPrices.key(stack), stack);
                if (result.size() >= 60) break;
            }
        }
        return result;
    }

    @Override
    protected void scrolled(double mx, double my, double amount) {
        if (inside(mx, my, listX, listY, listW, listH)) this.listScroll += (float) amount * 24;
        else if (mx >= pickX && mx < pickX + pickW && my > pickY + pickH - 90) this.foundScroll += (float) amount * 20;
    }
}
