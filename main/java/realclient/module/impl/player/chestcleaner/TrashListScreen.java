package realclient.module.impl.player.chestcleaner;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.MathHelper;
import realclient.module.impl.misc.autosell.MarketPrices;
import realclient.module.impl.misc.autosell.SellPrices;
import realclient.ui.PanelScreen;

/**
 * ChestCleaner setup: a window with every item in the game (searchable in English and
 * Russian). Click an item to mark it as trash; marked items are listed on the right.
 */
@Environment(EnvType.CLIENT)
public final class TrashListScreen extends PanelScreen {
    private static final float ROW = 24.0F;
    private static final float CELL = 28.0F;
    private static final float CELL_GAP = 3.0F;
    private static final int COLUMNS = 9;

    private final Field search = new Field("Search item by name...", 40, c -> c >= 32 && c != 127, () -> {
    });
    private float listScroll;
    private float gridScroll;
    private float gridTop;
    private float gridHeight;
    private float listX;
    private float listY;
    private float listW;
    private float listH;
    private float pickX;
    private float pickY;
    private float pickW;
    private float pickH;

    private String cachedQuery;
    private List<ItemStack> cachedItems;

    private boolean dragActive;
    private boolean dragMarking;
    private String dragLastKey;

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
        drawRegistry(mx, my);
        this.listX = x + 302;
        this.listY = y + 42;
        this.listW = panelWidth() - 312;
        this.listH = panelHeight() - 52;
        drawList(mx, my);
    }

    /** Left side: search on top, then a scrollable grid of every item in the game. */
    private void drawRegistry(int mx, int my) {
        field(this.search, this.pickX, this.pickY + 2, this.pickW, 17, mx, my);
        this.gridTop = this.pickY + 24;
        this.gridHeight = this.pickY + this.pickH - this.gridTop;
        rect(this.pickX, this.gridTop, this.pickW, this.gridHeight, 6, accent(26));

        List<ItemStack> items = filteredItems();
        if (items.isEmpty()) {
            text("Nothing found", this.pickX + 10, this.gridTop + 10, 7.5F, DIM);
            return;
        }
        float contentHeight = rows(items.size()) * (CELL + CELL_GAP);
        this.gridScroll = MathHelper.clamp(this.gridScroll,
                Math.min(0.0F, this.gridHeight - 8 - contentHeight), 0.0F);

        beginClip(this.pickX, this.gridTop + 4, this.pickW, this.gridHeight - 8);
        for (int index = 0; index < items.size(); index++) {
            int col = index % COLUMNS;
            int row = index / COLUMNS;
            float cellX = this.pickX + 6 + col * (CELL + CELL_GAP);
            float cellY = this.gridTop + 4 + this.gridScroll + row * (CELL + CELL_GAP);
            if (cellY + CELL < this.gridTop || cellY > this.gridTop + this.gridHeight) continue;
            ItemStack stack = items.get(index);
            String key = SellPrices.key(stack);
            boolean marked = TrashItems.contains(key);
            boolean hover = hovered(mx, my, cellX, cellY, CELL, CELL);
            rect(cellX, cellY, CELL, CELL, 4, marked ? accent(56) : hover ? accent(30) : argb(255, 255, 255, 9));
            if (marked) outline(cellX, cellY, CELL, CELL, 4, accent());
            item(stack, cellX + (CELL - 16) / 2f, cellY + (CELL - 16) / 2f);
            hit(cellX, cellY, CELL, CELL, () -> TrashItems.toggle(key));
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

    /** All registry items matching the query (id, English name, or Russian name), cached per query. */
    private List<ItemStack> filteredItems() {
        String query = normalize(this.search.value.toString());
        if (query.equals(this.cachedQuery) && this.cachedItems != null) return this.cachedItems;
        this.cachedQuery = query;
        List<ItemStack> result = new ArrayList<>();
        for (Item item : Registries.ITEM) {
            if (item == Items.AIR) continue;
            ItemStack stack = new ItemStack(item);
            if (query.isEmpty()
                    || normalize(Registries.ITEM.getId(item).getPath()).contains(query)
                    || normalize(stack.getName().getString()).contains(query)
                    || normalize(MarketPrices.russianName(stack)).contains(query)) {
                result.add(stack);
            }
        }
        this.cachedItems = result;
        return result;
    }

    private static int rows(int count) {
        return (count + COLUMNS - 1) / COLUMNS;
    }

    private static String normalize(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).replace('ё', 'е').trim().replace('_', ' ');
    }

    /** Key of the grid cell under the cursor (panel coords), or null outside the grid. */
    private String cellKeyAt(double mx, double my) {
        if (mx < this.pickX || mx >= this.pickX + this.pickW
                || my < this.gridTop || my >= this.gridTop + this.gridHeight) {
            return null;
        }
        double localX = mx - (this.pickX + 6);
        double localY = my - (this.gridTop + 4 + this.gridScroll);
        if (localX < 0 || localY < 0) return null;
        int col = (int) (localX / (CELL + CELL_GAP));
        int row = (int) (localY / (CELL + CELL_GAP));
        if (col < 0 || col >= COLUMNS || row < 0) return null;
        if (localX - col * (CELL + CELL_GAP) > CELL || localY - row * (CELL + CELL_GAP) > CELL) return null;
        List<ItemStack> items = filteredItems();
        int index = row * COLUMNS + col;
        return index < items.size() ? SellPrices.key(items.get(index)) : null;
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
        if (click.button() == 0) {
            // Same zoom the panel renders with (PanelScreen recomputes it every frame).
            float zoom = Math.min(1.0F, Math.min((this.width - 20) / panelWidth(), (this.height - 20) / panelHeight()));
            String key = cellKeyAt(click.x() / zoom, click.y() / zoom);
            if (key != null) {
                TrashItems.toggle(key);
                this.dragActive = true;
                this.dragMarking = TrashItems.contains(key);
                this.dragLastKey = key;
                return true;
            }
        }
        this.dragActive = false;
        this.dragLastKey = null;
        return super.mouseClicked(click, doubled);
    }

    @Override
    protected void dragged(double mx, double my, double dx) {
        if (!this.dragActive) return;
        String key = cellKeyAt(mx, my);
        if (key == null || key.equals(this.dragLastKey)) return;
        if (this.dragMarking) TrashItems.add(key);
        else TrashItems.remove(key);
        this.dragLastKey = key;
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.gui.Click click) {
        this.dragActive = false;
        this.dragLastKey = null;
        return super.mouseReleased(click);
    }

    @Override
    protected void scrolled(double mx, double my, double amount) {
        if (inside(mx, my, listX, listY, listW, listH)) this.listScroll += (float) amount * 24;
        else if (mx >= pickX && mx < pickX + pickW && my >= gridTop && my < gridTop + gridHeight) {
            this.gridScroll += (float) amount * (CELL + CELL_GAP) * 3;
        }
    }
}
