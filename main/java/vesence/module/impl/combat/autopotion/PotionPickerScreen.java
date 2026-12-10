package vesence.module.impl.combat.autopotion;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.ItemStack;
import vesence.module.impl.combat.AutoPotion;
import vesence.ui.PanelScreen;

/**
 * AutoPotion wheel picker: configured potion slots on top (click or release the wheel key
 * on one to throw it), throwable potions from the inventory below to configure slots.
 */
@Environment(EnvType.CLIENT)
public final class PotionPickerScreen extends PanelScreen {
    private static final float CELL = 56.0F;
    private static final float CELL_GAP = 6.0F;
    private static final float ROW = 24.0F;

    private final AutoPotion module;
    public int hoveredIndex = -1;
    private float listScroll;

    public PotionPickerScreen(AutoPotion module) {
        super("AutoPotion");
        this.module = module;
    }

    @Override
    protected float panelWidth() {
        return 560.0F;
    }

    @Override
    protected float panelHeight() {
        return 330.0F;
    }

    /** Called by the module when the wheel key is released while this screen is open. */
    public void finishByKeyRelease() {
        if (this.hoveredIndex >= 0) {
            throwHovered();
        } else {
            close();
        }
    }

    private void throwHovered() {
        int index = this.hoveredIndex;
        close();
        this.module.startSwap(index);
    }

    @Override
    protected void draw(float x, float y, int mx, int my) {
        text("AutoPotion", x + 12, y + 11, 10, WHITE);
        text("Click a potion (or release the key on it) to throw. X removes the slot.",
                x + 12, y + 27, 7.5F, GRAY);

        List<ItemStack> slots = this.module.getSlots();
        this.hoveredIndex = -1;
        float top = y + 44;
        float slotsWidth = slots.size() * (CELL + CELL_GAP) - CELL_GAP;
        float startX = x + (panelWidth() - slotsWidth) / 2.0F;
        for (int i = 0; i < slots.size(); i++) {
            ItemStack template = slots.get(i);
            float cellX = startX + i * (CELL + CELL_GAP);
            boolean hover = hovered(mx, my, cellX, top, CELL, CELL);
            if (hover) this.hoveredIndex = i;
            boolean empty = template.isEmpty();
            rect(cellX, top, CELL, CELL, 6, hover ? accent(48) : accent(22));
            if (hover) outline(cellX, top, CELL, CELL, 6, accent());
            if (!empty) {
                item(template, cellX + (CELL - 16) / 2.0F, top + 6);
                int count = this.module.countInInventory(template);
                String name = fit(template.getName().getString(), 7.0F, CELL - 6);
                text(name, cellX + (CELL - textWidth(name, 7.0F)) / 2.0F, top + 26, 7.0F, WHITE);
                String countText = count <= 0 ? "none" : "x" + count;
                text(countText, cellX + (CELL - textWidth(countText, 7.0F)) / 2.0F, top + 36, 7.0F,
                        count > 0 ? GRAY : accent());
                int index = i;
                hit(cellX, top, CELL, CELL, () -> {
                    close();
                    this.module.startSwap(index);
                });
                if (slots.size() > 2) {
                    button(cellX + CELL - 19, top + 2, 15, 15, "X", mx, my, () -> this.module.removePotion(index));
                }
            } else {
                text("+", cellX + CELL / 2.0F - 3, top + 22, 10, DIM);
                int index = i;
                hit(cellX, top, CELL, CELL, () -> assignFirstAvailable(index));
            }
        }
        if (slots.size() < 8) {
            float addX = startX + slots.size() * (CELL + CELL_GAP);
            if (addX + CELL <= x + panelWidth() - 10) {
                boolean hover = hovered(mx, my, addX, top, CELL, CELL);
                rect(addX, top, CELL, CELL, 6, hover ? accent(36) : accent(14));
                text("+", addX + CELL / 2.0F - 3, top + 22, 10, GRAY);
                hit(addX, top, CELL, CELL, () -> this.module.allocateSlot());
            }
        }

        float listTop = top + CELL + 14;
        float listX = x + 10;
        float listW = panelWidth() - 20;
        float listH = y + panelHeight() - 10 - listTop;
        text("From inventory — click + to add to a slot", listX + 2, listTop, 7.5F, WHITE);
        float rowsTop = listTop + 14;
        float rowsH = listH - 18;
        rect(listX, rowsTop, listW, rowsH, 6, accent(26));
        List<ItemStack> available = this.module.collectPotions();
        if (available.isEmpty()) {
            text("No throwable potions in inventory", listX + 10, rowsTop + 10, 7.5F, DIM);
            return;
        }
        this.listScroll = clampScroll(rowsH, available.size() * ROW);
        beginClip(listX, rowsTop, listW, rowsH);
        float rowY = rowsTop + 2 + this.listScroll;
        for (ItemStack template : available) {
            if (rowY + ROW > rowsTop && rowY < rowsTop + rowsH) {
                boolean configured = containsTemplate(slots, template);
                if (hovered(mx, my, listX + 4, rowY, listW - 8, 19)) {
                    rect(listX + 4, rowY, listW - 8, 19, 4, accent(36));
                }
                item(template, listX + 8, rowY + 2);
                text(fit(template.getName().getString(), 7.5F, listW - 90),
                        listX + 28, rowY + 6, 7.5F, configured ? DIM : WHITE);
                String countText = "x" + this.module.countInInventory(template);
                text(countText, listX + listW - 70, rowY + 6, 7.5F, GRAY);
                if (!configured) {
                    button(listX + listW - 25, rowY + 2, 17, 15, "+", mx, my, () -> addToSlot(template));
                }
            }
            rowY += ROW;
        }
        endClip();
    }

    private boolean containsTemplate(List<ItemStack> slots, ItemStack template) {
        for (ItemStack slot : slots) {
            if (!slot.isEmpty() && ItemStack.areItemsAndComponentsEqual(slot, template)) return true;
        }
        return false;
    }

    private void addToSlot(ItemStack template) {
        List<ItemStack> slots = this.module.getSlots();
        for (int i = 0; i < slots.size(); i++) {
            if (slots.get(i).isEmpty()) {
                this.module.setSlotItem(i, template);
                return;
            }
        }
        if (slots.size() < 8) {
            this.module.allocateSlot();
            this.module.setSlotItem(slots.size() - 1, template);
        }
    }

    private void assignFirstAvailable(int index) {
        for (ItemStack template : this.module.collectPotions()) {
            if (!containsTemplate(this.module.getSlots(), template)) {
                this.module.setSlotItem(index, template);
                return;
            }
        }
    }

    private float clampScroll(float rowsH, float contentH) {
        float min = Math.min(0.0F, rowsH - 4 - contentH);
        return Math.max(min, Math.min(0.0F, this.listScroll));
    }

    @Override
    protected void scrolled(double mx, double my, double amount) {
        this.listScroll += (float) amount * 24;
    }
}
