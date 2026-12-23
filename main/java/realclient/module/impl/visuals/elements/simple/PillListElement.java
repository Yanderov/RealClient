package realclient.module.impl.visuals.elements.simple;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.impl.visuals.HudElement;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.math.animation.anim.util.Animation2;
import realclient.utils.render.math.animation.anim.util.Easings;
import realclient.utils.render.text.ColorFormat;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;

/**
 * List HUD element drawn exactly like Keybinds: a header pill with icon and title, then one row per entry
 * made of three pills (icon, name, value). Staff List, Events and Macros use it so the HUD looks uniform.
 */
@Environment(EnvType.CLIENT)
public abstract class PillListElement extends HudElement {
    private static final float PANEL_PAD = 6f;
    private static final float HEADER_H = 35;
    /** Height of the header pill as actually drawn (44), used for bounds. */
    private static final float HEADER_DRAW_H = 44f;
    private static final float HEADER_GAP = 7;
    private static final float LINE_HEIGHT = 50;
    private static final float COL_PAD_V = 5f;
    private static final float MIN_WIDTH = 190f;
    private static final float NAME_SIZE = 30.5f;
    private static final float TEXT_SIZE = 33.5f;

    /** One visible line. {@code key} keeps the row animation stable between frames. */
    protected record Row(String key, String icon, String name, String value, int valueColor) {
    }

    private static final class RowState {
        Row row;
        boolean active;
        final Animation2 anim = new Animation2();
        final Animation2 slot = new Animation2();

        RowState() {
            anim.set(0.0);
            slot.set(0.0);
        }
    }

    private final ModeSetting backgroundEffect = new ModeSetting("Фон", "Размытие",
            "Размытие", "Жидкое стекло");
    private final SimpleHudSettingsPopup settingsPopup = new SimpleHudSettingsPopup();
    private final Map<String, RowState> states = new LinkedHashMap<>();
    private final Animation2 visibilityAnim = new Animation2();
    private final Animation2 elementAnim = new Animation2();
    private final Animation2 widthAnim = new Animation2();
    private float boundsW = MIN_WIDTH;
    private float boundsH = HEADER_H + PANEL_PAD * 2f;

    protected PillListElement(String name, float defaultX, float defaultY) {
        super(name, defaultX, defaultY);
        visibilityAnim.set(0.0);
        elementAnim.set(0.0);
        widthAnim.set(MIN_WIDTH);
        addSetting(blurSetting);
        addModeSetting(backgroundEffect);
        addSliderSetting(scaleSetting);
    }

    /** Title shown in the header pill. */
    protected abstract String title();

    /** Glyph of {@link FontRegistry#MON} shown in the header pill. */
    protected abstract String headerIcon();

    /** Current rows, in display order. */
    protected abstract List<Row> rows();

    @Override
    public boolean usesLiquidGlass() {
        return backgroundEffect.get().equalsIgnoreCase("Жидкое стекло") || realclient.module.impl.misc.ClickGui.isGlassStyle();}

    @Override
    public void render(Renderer2D r, FontObject font, int screenWidth, int screenHeight, DrawContext ctx) {
        boolean chatOpen = MinecraftClient.getInstance().currentScreen instanceof ChatScreen;
        boolean blur = blurSetting.get();

        for (RowState state : states.values()) state.active = false;
        for (Row row : rows()) {
            RowState state = states.computeIfAbsent(row.key(), k -> new RowState());
            state.row = row;
            state.active = true;
        }

        float totalSlotHeight = 0f;
        float maxRowWidth = 0f;
        Set<String> dead = new HashSet<>();
        for (Map.Entry<String, RowState> entry : states.entrySet()) {
            RowState state = entry.getValue();
            state.anim.update();
            state.slot.update();
            state.anim.run(state.active ? 1.0 : 0.0, 0.25, Easings.QUAD_OUT, true);
            state.slot.run(state.active ? LINE_HEIGHT : 0.0, 0.25, Easings.QUAD_OUT, true);
            totalSlotHeight += (float) state.slot.get();
            if (state.active) {
                maxRowWidth = Math.max(maxRowWidth, rowWidth(r, state.row));
            }
            if (!state.active && state.anim.get() < 0.01 && state.slot.get() < 0.5) dead.add(entry.getKey());
        }
        for (String key : dead) states.remove(key);

        boolean hasRows = totalSlotHeight >= 0.5f;
        boolean shouldShow = chatOpen || hasRows;
        visibilityAnim.update();
        widthAnim.update();
        elementAnim.update();
        visibilityAnim.run(shouldShow ? 1.0 : 0.0, 0.15, Easings.SINE_OUT, true);
        elementAnim.run(shouldShow ? 1.0 : 0.0, 0.25, Easings.BACK_OUT, true);

        // Bounds are dynamic and updated even while hidden: the editor outline always
        // matches what is (or would be) drawn, never a stale taller box.
        int theme = Renderer2D.ColorUtil.getClientColor();
        float headerW = headerWidth(r);
        float panelTarget = hasRows ? Math.max(MIN_WIDTH, Math.max(headerW, maxRowWidth)) : headerW;
        widthAnim.run(panelTarget, 0.2, Easings.CUBIC_OUT);
        float panelW = (float) widthAnim.get();
        boolean alignRight = x + panelW * 0.5f >= screenWidth * 0.5f;
        float headerX = alignRight ? x + panelW - headerW : x;

        // Header pill is drawn 44 high at y; row pills are 37 high inside 50-high slots.
        float panelH = hasRows
                ? HEADER_DRAW_H + HEADER_GAP + COL_PAD_V + (totalSlotHeight - (LINE_HEIGHT - 37f)) + PANEL_PAD
                : HEADER_DRAW_H + PANEL_PAD;
        boundsW = panelW;
        boundsH = panelH;

        float alpha = (float) visibilityAnim.get();
        if (alpha < 0.005f || elementAnim.get() < 0.005f) return;

        // header pill (same as Keybinds)
        drawSimpleBackground(r, backgroundEffect, headerX, y, headerW, 44, 15, blur, alpha, 10f, 65f, 2f, 35f);
        if (backgroundEffect.is("Размытие") && blur) r.blur(headerX, y, headerW, 44, 10, 15, alpha);
        r.hudShadow(headerX, y, headerW, 44, 15, 9, 0, ColorUtil.multDark(ColorUtil.theme((int) (85 * alpha)), 0.15f));
        r.rect(headerX, y, headerW, 44, 15, ColorUtil.multDark(ColorUtil.theme((int) (135 * alpha)), 0.15f));
        r.text(FontRegistry.MON, headerX + 11, y + 32, 33, headerIcon(), ColorUtil.theme((int) (255 * alpha)), -0.1f);
        r.text(FontRegistry.OUT_MED, headerX + 40, y + 30, 34, title(), ColorUtil.replAlpha(-1, alpha));

        if (hasRows) {
            float rowTop = y + HEADER_DRAW_H + HEADER_GAP + COL_PAD_V;
            for (RowState state : states.values()) {
                float slot = (float) state.slot.get();
                if (state.anim.get() < 0.01 && slot < 0.5f) continue;
                float rowAlpha = (float) state.anim.get() * alpha;
                drawRow(r, state.row, alignRight, x, panelW, rowTop, rowAlpha, theme, blur);
                rowTop += slot;
            }
        }

    }

    private float headerWidth(Renderer2D r) {
        return 40f + r.measureText(FontRegistry.OUT_MED, title(), 34).width + 16f;
    }

    private static float rowWidth(Renderer2D r, Row row) {
        float nameWidth = r.measureText(FontRegistry.OUT_MED, ColorFormat.strip(row.name()), TEXT_SIZE).width;
        float valueWidth = row.value().isEmpty() ? 0f : r.measureText(FontRegistry.OUT_MED, row.value(), TEXT_SIZE).width;
        // Matches drawRow exactly: without a value the row is only icon + name pills.
        return row.value().isEmpty() ? 67.0f + nameWidth : 104.0f + nameWidth + valueWidth;
    }

    private void drawRow(Renderer2D r, Row row, boolean alignRight, float px, float panelW, float rowTop,
                         float rowAlpha, int theme, boolean blur) {
        String plainName = ColorFormat.strip(row.name());
        float nameWidth = r.measureText(FontRegistry.OUT_MED, plainName, TEXT_SIZE).width;
        boolean hasValue = !row.value().isEmpty();
        float valueWidth = hasValue ? r.measureText(FontRegistry.OUT_MED, row.value(), TEXT_SIZE).width : 0f;
        float width = hasValue ? 104.0f + nameWidth + valueWidth : 67f + nameWidth;
        float rowX = (alignRight ? px + panelW - width : px) + rowAlpha * 15 - 15;
        float baseY = rowTop + LINE_HEIGHT / 2f + NAME_SIZE * 0.33f - 2;
        int pill = ColorUtil.multDark(ColorUtil.theme((int) ((usesLiquidGlass() ? 75 : 85) * rowAlpha)), 0.15f);

        pill(r, rowX, rowTop, 37, rowAlpha, pill, blur);
        pill(r, rowX + 47, rowTop, nameWidth + 20, rowAlpha, pill, blur);
        if (hasValue) pill(r, rowX + 78 + nameWidth, rowTop, valueWidth + 26, rowAlpha, pill, blur);

        r.text(FontRegistry.MON, rowX + 10, baseY - 5, NAME_SIZE + 7, row.icon(),
                ColorUtil.replAlpha(theme, (int) (255 * rowAlpha)), -0.1f);
        r.text(FontRegistry.OUT_MED, rowX + 57.5f, baseY - 7.5f, TEXT_SIZE, plainName,
                ColorUtil.replAlpha(-1, (int) (255 * rowAlpha)), -0.1f);
        if (hasValue) {
            r.text(FontRegistry.OUT_MED, rowX + 92 + nameWidth, baseY - 7.5f, TEXT_SIZE, row.value(),
                    ColorUtil.replAlpha(row.valueColor() == 0 ? theme : row.valueColor(), (int) (255 * rowAlpha)));
        }
    }

    private void pill(Renderer2D r, float px, float py, float w, float alpha, int color, boolean blur) {
        if (usesLiquidGlass()) {
            r.glass(px, py, w, 37, 11, new Color(255, 255, 255, 10), alpha, 35, 2, 1, blur ? 0.2f : 0.0f, blur ? 25 : 0, true);
        } else if (blur) {
            r.blur(px, py, w, 37, 10, 11, alpha);
        }
        r.rect(px, py, w, 37, 11, color);
    }

    @Override
    public float getEffectiveWidth(Renderer2D r, FontObject font) {
        return (float) widthAnim.get();
    }

    @Override
    public float getWidth(Renderer2D r, FontObject font) {
        return boundsW;
    }

    @Override
    public float getHeight(Renderer2D r, FontObject font) {
        return boundsH;
    }

    @Override
    public boolean onEditorMousePress(double mouseX, double mouseY, int button,
                                      Renderer2D renderer, FontObject font, int screenWidth, int screenHeight) {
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

    @Override
    public boolean hasEditorOverlay() {
        return settingsPopup.hasOverlay();
    }

    @Override
    public void closeEditorOverlay() {
        settingsPopup.close();
    }

    /** Helper for subclasses building row lists. */
    protected static List<Row> newRows() {
        return new ArrayList<>();
    }
}
