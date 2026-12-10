package vesence.module.impl.player.chestcleaner;

import java.util.ArrayList;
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
import vesence.module.impl.misc.autosell.MarketPrices;
import vesence.module.impl.misc.autosell.SellPrices;
import vesence.ui.PanelScreen;

/**
 * ChestCleaner setup: click items in your own inventory (or find any item with the search,
 * English or Russian) to mark them as trash. Marked items stay marked until clicked again.
 */
@Environment(EnvType.CLIENT)
public final class TrashListScreen extends PanelScreen {
    private static final float ROW = 24.0F;
    private static final float CELL = 28.0F;
    private static final float CELL_GAP = 3.0F;

    private final Field search = new Field("Search item by name or id...", 40, c -> c >= 32 && c != 127, () -> {
    });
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

    public TrashListScreen() {
        super("ChestCleaner");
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
    protected void draw(float x, float y, int mx, int my) {
        text("ChestCleaner", x + 12, y + 11, 10, WHITE);
        text("Click an item to mark it as trash. Search works in English and Russian.",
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

    /** Left side: the real inventory grid (click = mark as trash), search picker below. */
    private void drawInventory(int mx, int my) {
        float gridTop = this.pickY + 18;
        text("Your inventory", this.pickX + 2, this.pickY + 2, 7.5F, WHITE);
        MinecraftClient mc = MinecraftClient.getInstance();
        String hoveredName = null;
        if (mc.player != null) {
            int[] order = new int[36];
            for (int i = 0; i < 27; i++) order[i] = 9 + i;
            for (int i = 0; i < 9; i++) order[27 + i] = i;
            for (int pos = 0; pos < 36; pos++) {
                int col = pos % 9;
                int row = pos / 9;
                float cellX = this.pickX + 6 + col * (CELL + CELL_GAP);
                float cellY = gridTop + row * (CELL + CELL_GAP);
                ItemStack stack = mc.player.getInventory().getStack(order[pos]);
                boolean marked = !stack.isEmpty() && TrashItems.contains(SellPrices.key(stack));
                boolean hover = hovered(mx, my, cellX, cellY, CELL, CELL);
                rect(cellX, cellY, CELL, CELL, 4, marked ? accent(56) : hover ? accent(30) : argb(255, 255, 255, 9));
                if (marked) outline(cellX, cellY, CELL, CELL, 4, accent());
                if (!stack.isEmpty()) {
                    item(stack, cellX + (CELL - 16) / 2f, cellY + (CELL - 16) / 2f);
                    if (stack.getCount() > 1) {
                        String count = Integer.toString(stack.getCount());
                        text(count, cellX + CELL - 3 - textWidth(count, 6.5F), cellY + CELL - 10, 6.5F, WHITE);
                    }
                    String key = SellPrices.key(stack);
                    if (hover) hoveredName = stack.getName().getString() + (marked ? " (trash)" : "");
                    hit(cellX, cellY, CELL, CELL, () -> TrashItems.toggle(key));
                }
            }
        }
        float statusY = gridTop + 4 * (CELL + CELL_GAP) + 4;
        text(hoveredName != null ? fit(hoveredName, 7.5F, this.pickW)
                        : "Marked items are thrown out of chests.",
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
                boolean marked = TrashItems.contains(entry.getKey());
                if (hovered(mx, my, this.pickX + 4, rowY, this.pickW - 8, 19)) {
                    rect(this.pickX + 4, rowY, this.pickW - 8, 19, 4, accent(36));
                }
                item(entry.getValue(), this.pickX + 8, rowY + 1.5F);
                text(fit(entry.getValue().getName().getString(), 7.5F, this.pickW - 44),
                        this.pickX + 28, rowY + 5.5F, 7.5F, marked ? accent() : WHITE);
                if (!marked) text("+", this.pickX + this.pickW - 14, rowY + 5, 8, GRAY);
                else text("x", this.pickX + this.pickW - 14, rowY + 5, 8, GRAY);
                String key = entry.getKey();
                hit(this.pickX + 4, rowY, this.pickW - 8, 19, () -> TrashItems.toggle(key));
            }
            rowY += 20;
        }
        endClip();
    }

    /** Right side: items currently marked as trash. */
    private void drawList(int mx, int my) {
        rect(listX, listY, listW, listH, 6, accent(26));
        text("Trash list", listX + 10, listY + 8, 7.5F, WHITE);
        var all = TrashItems.all();
        if (all.isEmpty()) {
            text("Nothing marked yet:", listX + 12, listY + 26, 7.5F, DIM);
            text("click items on the left to mark them.", listX + 12, listY + 37, 7.5F, DIM);
            return;
        }
        float rowsTop = listY + 20;
        float rowsH = listH - 24;
        this.listScroll = MathHelper.clamp(this.listScroll, Math.min(0.0F, rowsH - 4 - all.size() * ROW), 0.0F);
        beginClip(listX, rowsTop, listW, rowsH);
        float rowY = rowsTop + 2 + this.listScroll;
        for (String key : new ArrayList<>(all)) {
            if (rowY + ROW > rowsTop && rowY < rowsTop + rowsH) {
                item(SellPrices.icon(key), listX + 8, rowY + 3);
                text(fit(SellPrices.name(key), 7.5F, listW - 60), listX + 30, rowY + 8, 7.5F, WHITE);
                button(listX + listW - 25, rowY + 3, 17, 17, "X", mx, my, () -> TrashItems.remove(key));
            }
            rowY += ROW;
        }
        endClip();
    }

    /**
     * Search candidates: with an empty query, the distinct items in the inventory; otherwise
     * every registry item whose id, English name, or Russian name contains the query.
     */
    private Map<String, ItemStack> candidates() {
        Map<String, ItemStack> result = new LinkedHashMap<>();
        String query = normalize(this.search.value.toString());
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
            String idPath = Registries.ITEM.getId(item).getPath();
            if (normalize(idPath).contains(query)
                    || normalize(stack.getName().getString()).contains(query)
                    || normalize(MarketPrices.russianName(stack)).contains(query)) {
                result.put(SellPrices.key(stack), stack);
                if (result.size() >= 60) break;
            }
        }
        return result;
    }

    private static String normalize(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).replace('ё', 'е').trim().replace('_', ' ');
    }

    @Override
    protected void scrolled(double mx, double my, double amount) {
        if (inside(mx, my, listX, listY, listW, listH)) this.listScroll += (float) amount * 24;
        else if (mx >= pickX && mx < pickX + pickW && my > pickY + pickH - 90) this.foundScroll += (float) amount * 20;
    }
}
