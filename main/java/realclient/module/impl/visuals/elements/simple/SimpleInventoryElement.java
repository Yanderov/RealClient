package realclient.module.impl.visuals.elements.simple;

import java.awt.Color;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import org.joml.Matrix3x2fStack;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.impl.visuals.HudElement;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;

/** Compact 9x3 view of the player's main inventory in the Simple HUD style. */
@Environment(EnvType.CLIENT)
public final class SimpleInventoryElement extends HudElement {
    private static final int FIRST_SLOT = 9;
    private static final int ROWS = 3;
    private static final int COLUMNS = 9;
    private static final float HEADER_W = 125f;
    private static final float HEADER_H = 44f;
    private static final float HEADER_GAP = 10f;
    private static final float GRID_PAD = 8f;
    private static final float CELL = 28f;
    private static final float CELL_GAP = 4f;

    private final ModeSetting backgroundEffect = new ModeSetting("\u0424\u043e\u043d", "\u0420\u0430\u0437\u043c\u044b\u0442\u0438\u0435",
            "\u0420\u0430\u0437\u043c\u044b\u0442\u0438\u0435", "\u0416\u0438\u0434\u043a\u043e\u0435 \u0441\u0442\u0435\u043a\u043b\u043e");
    private final SimpleHudSettingsPopup settingsPopup = new SimpleHudSettingsPopup();
    private float boundsW = gridWidth(COLUMNS);
    private float boundsH = HEADER_H + HEADER_GAP + gridHeight(ROWS);

    public SimpleInventoryElement() {
        super("Inventory", 10f, 470f);
        addSetting(blurSetting);
        addModeSetting(backgroundEffect);
        addSliderSetting(scaleSetting);
    }

    @Override
    public boolean usesLiquidGlass() {
        return backgroundEffect.get().equalsIgnoreCase("\u0416\u0438\u0434\u043a\u043e\u0435 \u0441\u0442\u0435\u043a\u043b\u043e") || realclient.module.impl.misc.ClickGui.isGlassStyle();}

    @Override
    public void render(Renderer2D r, FontObject font, int screenWidth, int screenHeight, DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;

        InventoryBounds inventory = inventoryBounds(mc);
        float gridW = gridWidth(inventory.columns());
        float gridH = gridHeight(inventory.rows());
        boolean alignRight = x + gridW * .5f >= screenWidth * .5f;
        float headerX = alignRight ? x + gridW - HEADER_W : x;
        drawSurface(r, headerX, y, HEADER_W, HEADER_H, 15f, true);
        r.text(FontRegistry.MON, headerX + 13f, y + 30.5f, 31f, "p", ColorUtil.theme(255));
        r.text(FontRegistry.SF_MEDIUM, headerX + 36f, y + 29.5f, 34f, "Inventory", -1, -0.1f);

        float gridY = y + HEADER_H + HEADER_GAP;
        drawSurface(r, x, gridY, gridW, gridH, 14f, false);
        if (ctx != null) {
            for (int row = inventory.minRow(); row <= inventory.maxRow(); row++) {
                for (int col = inventory.minCol(); col <= inventory.maxCol(); col++) {
                    ItemStack stack = mc.player.getInventory().getStack(FIRST_SLOT + row * COLUMNS + col);
                    if (stack.isEmpty()) continue;
                    float itemX = x + GRID_PAD + (col - inventory.minCol()) * (CELL + CELL_GAP) + (CELL - 16f) * .5f;
                    float itemY = gridY + GRID_PAD + (row - inventory.minRow()) * (CELL + CELL_GAP) + (CELL - 16f) * .5f - 2;
                    drawItem(ctx, stack, itemX, itemY);
                }
            }
        }
        boundsW = gridW;
        boundsH = HEADER_H + HEADER_GAP + gridH;
    }

    private void drawSurface(Renderer2D r, float px, float py, float width, float height, float radius, boolean header) {
        drawSimpleBackground(r, backgroundEffect, px, py, width, height, radius,
                blurSetting.get(), 1f, 10f, header ? 65f : 35f, 2f, header ? 35f : 25f);
        if (header) {
            r.hudShadow(px, py, width, height, radius, 9f, 0f, ColorUtil.multDark(ColorUtil.theme(85), .15f));
            r.rect(px, py, width, height, radius, ColorUtil.multDark(ColorUtil.theme(135), .15f));
        } else {
            r.rect(px, py, width, height, radius,
                    ColorUtil.multDark(ColorUtil.theme(usesLiquidGlass() ? 75 : 85), .15f));
        }
    }

    private void drawItem(DrawContext ctx, ItemStack stack, float px, float py) {
        float guiScale = (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
        float elementScale = getScale();
        float sx = x + (px - x) * elementScale;
        float sy = y + (py - y) * elementScale;
        Matrix3x2fStack matrices = ctx.getMatrices();
        matrices.pushMatrix();
        matrices.translate(sx / guiScale, sy / guiScale);
        matrices.scale(elementScale * 0.6f, elementScale * 0.6f);
        ctx.drawItem(stack, 0, 0);
        if (stack.getCount() > 1) {
            ctx.drawStackOverlay(MinecraftClient.getInstance().textRenderer, stack, 0, 0, String.valueOf(stack.getCount()));
        }
        matrices.popMatrix();
    }

    /** Smallest rectangular range that contains every non-empty inventory slot. */
    private static InventoryBounds inventoryBounds(MinecraftClient mc) {
        int minCol = COLUMNS - 1, maxCol = 0, minRow = ROWS - 1, maxRow = 0;
        boolean hasItems = false;
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLUMNS; col++) {
                if (mc.player.getInventory().getStack(FIRST_SLOT + row * COLUMNS + col).isEmpty()) continue;
                hasItems = true;
                minCol = Math.min(minCol, col);
                maxCol = Math.max(maxCol, col);
                minRow = Math.min(minRow, row);
                maxRow = Math.max(maxRow, row);
            }
        }
        return hasItems ? new InventoryBounds(minCol, maxCol, minRow, maxRow) : new InventoryBounds(0, 0, 0, 0);
    }

    private static float gridWidth(int columns) {
        return GRID_PAD * 2f + columns * CELL + Math.max(0, columns - 1) * CELL_GAP + 4f;
    }

    private static float gridHeight(int rows) {
        return GRID_PAD * 2f + rows * CELL + Math.max(0, rows - 1) * CELL_GAP;
    }

    private record InventoryBounds(int minCol, int maxCol, int minRow, int maxRow) {
        int columns() { return maxCol - minCol + 1; }
        int rows() { return maxRow - minRow + 1; }
    }

    @Override public float getWidth(Renderer2D r, FontObject font) { return boundsW; }
    @Override public float getHeight(Renderer2D r, FontObject font) { return boundsH; }

    @Override
    public boolean onEditorMousePress(double mouseX, double mouseY, int button, Renderer2D renderer,
                                      FontObject font, int screenWidth, int screenHeight) {
        return settingsPopup.onMousePress(this, mouseX, mouseY, button, renderer, font, screenWidth, screenHeight);
    }

    @Override
    public void updateEditorOverlay(double mouseX, double mouseY, boolean leftDown, int screenWidth, int screenHeight) {
        settingsPopup.update(mouseX, mouseY, leftDown, screenWidth, screenHeight, this);
    }

    @Override
    public void renderEditorOverlay(Renderer2D renderer, FontObject font, int screenWidth, int screenHeight,
                                    DrawContext context, double mouseX, double mouseY) {
        settingsPopup.render(renderer, this);
    }

    @Override public boolean hasEditorOverlay() { return settingsPopup.hasOverlay(); }
    @Override public void closeEditorOverlay() { settingsPopup.close(); }
}
