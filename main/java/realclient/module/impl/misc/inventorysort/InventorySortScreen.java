package realclient.module.impl.misc.inventorysort;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.MathHelper;
import realclient.module.impl.misc.InventorySort;
import realclient.module.impl.misc.autosell.MarketPrices;
import realclient.ui.PanelScreen;

/**
 * InventorySort template editor: click a layout slot, then click a search result to assign
 * it there (or X to clear). "Sort" runs the sorter, "Default" restores the preset.
 */
@Environment(EnvType.CLIENT)
public final class InventorySortScreen extends PanelScreen {
    private static final float CELL = 28.0F;
    private static final float CELL_GAP = 3.0F;
    private static final float ROW = 20.0F;

    private final InventorySort module;
    private final Field search = new Field("Search item by name...", 40, c -> c >= 32 && c != 127, () -> {
    });
    private int selectedSlot;
    private float listScroll;
    private String cachedQuery;
    private List<ItemStack> cachedResults;

    public InventorySortScreen(InventorySort module) {
        super("InventorySort");
        this.module = module;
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
        text("InventorySort", x + 12, y + 11, 10, WHITE);
        text("Click a slot, then an item below. Snapshot saves current inventory. Edits auto-save.",
                x + 12, y + 27, 7.5F, GRAY);
        button(x + panelWidth() - 264, y + 8, 80, 16, "Snapshot", mx, my, this.module::snapshotCurrentInventory);
        button(x + panelWidth() - 176, y + 8, 80, 16, "Default", mx, my, this.module::loadDefaultPreset);
        button(x + panelWidth() - 88, y + 8, 76, 16, "Sort", mx, my, () -> {
            close();
            this.module.startSort();
        });

        float leftX = x + 10;
        float top = y + 44;
        int[] armorRow = {39, 38, 37, 36, 40};
        for (int i = 0; i < armorRow.length; i++) {
            slotCell(armorRow[i], leftX + i * (CELL + CELL_GAP), top, mx, my);
        }
        float hotbarY = top + CELL + CELL_GAP;
        for (int slot = 0; slot < 9; slot++) {
            slotCell(slot, leftX + 6 + slot * (CELL + CELL_GAP), hotbarY, mx, my);
        }
        float mainTop = hotbarY + CELL + CELL_GAP;
        for (int slot = 9; slot < 36; slot++) {
            int index = slot - 9;
            slotCell(slot, leftX + 6 + (index % 9) * (CELL + CELL_GAP),
                    mainTop + (index / 9) * (CELL + CELL_GAP), mx, my);
        }

        float listX = x + 310;
        float listW = panelWidth() - 322;
        float listH = panelHeight() - 52;
        rect(listX, y + 42, listW, listH, 6, accent(26));
        text("Slot " + slotLabel(this.selectedSlot), listX + 10, y + 50, 7.5F, WHITE);
        InventorySort.SortEntry entry = this.module.getEntries()[this.selectedSlot];
        if (entry != null) {
            item(entry.stack(), listX + 10, y + 62);
            text(fit(entry.label(), 7.5F, listW - 70), listX + 32, y + 66, 7.5F, WHITE);
            text(entry.kind().name(), listX + 32, y + 76, 7.0F, GRAY);
            button(listX + listW - 25, y + 58, 17, 15, "X", mx, my,
                    () -> this.module.clearEntry(this.selectedSlot));
        } else {
            text("empty — pick an item below", listX + 10, y + 66, 7.5F, DIM);
        }

        float searchY = mainTop + 3 * (CELL + CELL_GAP) + 6;
        field(this.search, leftX, searchY, 284, 17, mx, my);
        float resultsTop = searchY + 22;
        float resultsH = y + panelHeight() - 10 - resultsTop;
        rect(leftX, resultsTop, 284, resultsH, 6, accent(26));
        List<ItemStack> results = results();
        if (results.isEmpty()) {
            text("Nothing found", leftX + 10, resultsTop + 10, 7.5F, DIM);
            return;
        }
        this.listScroll = MathHelper.clamp(this.listScroll,
                Math.min(0.0F, resultsH - 8 - results.size() * ROW), 0.0F);
        beginClip(leftX, resultsTop + 4, 284, resultsH - 8);
        float rowY = resultsTop + 4 + this.listScroll;
        for (ItemStack stack : results) {
            if (rowY + ROW > resultsTop && rowY < resultsTop + resultsH) {
                if (hovered(mx, my, leftX + 4, rowY, 284 - 8, 19)) {
                    rect(leftX + 4, rowY, 284 - 8, 19, 4, accent(36));
                }
                item(stack, leftX + 8, rowY + 2);
                text(fit(stack.getName().getString(), 7.5F, 230), leftX + 28, rowY + 6, 7.5F, WHITE);
                text("+", leftX + 284 - 14, rowY + 5, 8, GRAY);
                ItemStack template = stack.copyWithCount(1);
                hit(leftX + 4, rowY, 284 - 8, 19,
                        () -> this.module.setEntry(this.selectedSlot, this.module.entryForStack(template)));
            }
            rowY += ROW;
        }
        endClip();
    }

    private void slotCell(int slot, float cellX, float cellY, int mx, int my) {
        boolean selected = slot == this.selectedSlot;
        boolean hover = hovered(mx, my, cellX, cellY, CELL, CELL);
        boolean assigned = this.module.getEntries()[slot] != null;
        rect(cellX, cellY, CELL, CELL, 4, selected ? accent(56) : hover ? accent(30) : argb(255, 255, 255, 9));
        if (assigned) outline(cellX, cellY, CELL, CELL, 4, accent());
        else if (selected) outline(cellX, cellY, CELL, CELL, 4, accent(160));
        ItemStack current = this.module.getStackBySlot(slot);
        if (!current.isEmpty()) {
            item(current, cellX + (CELL - 16) / 2.0F, cellY + (CELL - 16) / 2.0F);
        } else if (assigned) {
            item(this.module.getEntries()[slot].stack(), cellX + (CELL - 16) / 2.0F, cellY + (CELL - 16) / 2.0F);
        }
        hit(cellX, cellY, CELL, CELL, () -> this.selectedSlot = slot);
    }

    private String slotLabel(int slot) {
        return switch (slot) {
            case 36 -> "FEET";
            case 37 -> "LEGS";
            case 38 -> "CHEST";
            case 39 -> "HEAD";
            case 40 -> "OFFHAND";
            default -> slot < 9 ? "HOTBAR " + (slot + 1) : "MAIN " + (slot - 8);
        };
    }

    private List<ItemStack> results() {
        String query = normalize(this.search.value.toString());
        if (query.equals(this.cachedQuery) && this.cachedResults != null) return this.cachedResults;
        this.cachedQuery = query;
        List<ItemStack> result = new ArrayList<>();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (query.isEmpty()) {
            if (mc.player != null) {
                for (int slot = 0; slot < 36; slot++) {
                    ItemStack stack = mc.player.getInventory().getStack(slot);
                    if (!stack.isEmpty()) {
                        boolean duplicate = false;
                        for (ItemStack taken : result) {
                            if (net.minecraft.item.ItemStack.areItemsAndComponentsEqual(taken, stack)) {
                                duplicate = true;
                                break;
                            }
                        }
                        if (!duplicate) result.add(stack.copyWithCount(1));
                    }
                }
            }
        } else {
            for (Item item : Registries.ITEM) {
                if (item == Items.AIR) continue;
                ItemStack stack = new ItemStack(item);
                if (normalize(Registries.ITEM.getId(item).getPath()).contains(query)
                        || normalize(stack.getName().getString()).contains(query)
                        || normalize(MarketPrices.russianName(stack)).contains(query)) {
                    result.add(stack);
                    if (result.size() >= 80) break;
                }
            }
        }
        this.cachedResults = result;
        return result;
    }

    private static String normalize(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).replace('ё', 'е').trim().replace('_', ' ');
    }

    @Override
    protected void scrolled(double mx, double my, double amount) {
        this.listScroll += (float) amount * 24;
    }
}
