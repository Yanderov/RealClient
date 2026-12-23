package realclient.module.impl.visuals.elements.simple;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2fStack;
import realclient.mixin.ItemCooldownManagerAccessor;
import realclient.mixin.ItemCooldownManagerEntryAccessor;
import realclient.module.impl.misc.ClickGui;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.impl.visuals.HudElement;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.BorderRadius;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.math.animation.anim.util.Animation2;
import realclient.utils.render.math.animation.anim.util.Easings;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;
import realclient.utils.render.ttf.TtfFonts;

import java.awt.*;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Environment(EnvType.CLIENT)
public class SimpleCooldownsElement extends HudElement {

    private static final float PANEL_PAD   = 6f;
    private static final float COL_GAP     = 6f;
    private static final float HEADER_H    = 35f;
    private static final float HEADER_GAP  = 7f;
    private static final float ICON_COL_W  = 35;
    private static final float LINE_HEIGHT = 50;
    private static final float COL_PAD_V   = 5f;

    private static final float MIN_WIDTH   = 175;
    private static final float TITLE_SIZE  = 33f;
    private static final float NAME_SIZE   = 30.5f;
    private static final float ROW_ICON    = 16;

    private static final int   PILL_ALPHA  = 12;
    private static final String TITLE = "Cooldowns";

    private static final class RowState {
        String name, value;
        ItemStack stack = ItemStack.EMPTY;
        boolean active;
        final Animation2 anim = new Animation2();
        final Animation2 slot = new Animation2();
        RowState() { anim.set(0.0); slot.set(0.0); }
    }

    private record ItemIconDraw(ItemStack stack, float x, float y, float alpha) { }

    private final Map<String, RowState> rows = new LinkedHashMap<>();
    private final List<String> deadRows = new ArrayList<>();
    private final Set<Item> seenItems = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Animation2 visibilityAnim = new Animation2();
    private final Animation2 widthAnim = new Animation2();
    private final Animation2 elementAnim = new Animation2();
    private final List<ItemIconDraw> itemIconDraws = new ArrayList<>();
    private final SimpleHudSettingsPopup settingsPopup = new SimpleHudSettingsPopup();
    private final ModeSetting backgroundEffect = new ModeSetting("\u0424\u043e\u043d", "\u0420\u0430\u0437\u043c\u044b\u0442\u0438\u0435",
            "\u0420\u0430\u0437\u043c\u044b\u0442\u0438\u0435", "\u0416\u0438\u0434\u043a\u043e\u0435 \u0441\u0442\u0435\u043a\u043b\u043e");
    private float boundsW = MIN_WIDTH, boundsH = HEADER_H + PANEL_PAD * 2f;

    public SimpleCooldownsElement() {
        super("Cooldowns", 10f, 320f);
        addSetting(blurSetting);
        addModeSetting(backgroundEffect);
        addSliderSetting(scaleSetting);
        visibilityAnim.set(0.0);
        elementAnim.set(0.0);
        widthAnim.set(MIN_WIDTH);
    }

    @Override
    public boolean usesLiquidGlass() {
        return backgroundEffect.get().equalsIgnoreCase("Жидкое стекло") || realclient.module.impl.misc.ClickGui.isGlassStyle();}

    @Override
    public void render(Renderer2D r, FontObject font, int screenWidth, int screenHeight, DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean chatOpen = mc.currentScreen instanceof ChatScreen;

        for (RowState st : rows.values()) st.active = false;
        collectCooldowns(mc);

        float totalSlotHeight = 0f, maxNameW = 0f, maxValueW = 0f;
        deadRows.clear();
        for (Map.Entry<String, RowState> e : rows.entrySet()) {
            RowState st = e.getValue();
            st.anim.update();
            st.slot.update();
            st.anim.run(st.active ? 1.0 : 0.0, 0.15, Easings.CUBIC_OUT, true);
            st.slot.run(st.active ? LINE_HEIGHT : 0.0, 0.15, Easings.CUBIC_OUT, true);
            totalSlotHeight += st.slot.get();
            if (st.active) {
                float nameW  = r.measureText(FontRegistry.SF_MEDIUM, st.name, 33.5f, -0.1f).width;
                float valueW = r.measureText(FontRegistry.SF_SEMI, st.value, 33.5f).width;
                if (nameW > maxNameW) maxNameW = nameW;
                if (valueW > maxValueW) maxValueW = valueW;
            }
            if (!st.active && st.anim.get() < 0.005 && st.slot.get() < 0.5) deadRows.add(e.getKey());
        }
        for (String k : deadRows) rows.remove(k);

        boolean hasAny = !rows.isEmpty();
        boolean shouldShow = chatOpen || hasAny;
        visibilityAnim.update();
        widthAnim.update();
        elementAnim.update();
        visibilityAnim.run(shouldShow ? 1.0 : 0.0, 0.15, Easings.CUBIC_OUT, true);
        elementAnim.run(shouldShow ? 1.0 : 0.0, 0.25, Easings.BACK_OUT, true);
        float alpha = (float) visibilityAnim.get();
        float Ealpha = (float) elementAnim.get();
        // Keep bounds dynamic even while hidden/sliding out (no stale tall box in the editor).
        {
            float earlyColsH = totalSlotHeight < 0.5f ? 0f : totalSlotHeight + COL_PAD_V * 2f;
            this.boundsH = PANEL_PAD + HEADER_H + (earlyColsH > 0.5f ? HEADER_GAP + earlyColsH : 0f) + PANEL_PAD;
            this.boundsW = (float) widthAnim.get();
        }
        if (alpha < 0.005f || Ealpha < 0.005f) return;

        int theme = Renderer2D.ColorUtil.getClientColor();
        if (renderKeybindStyle(r, ctx, screenWidth, alpha, theme,
                totalSlotHeight, maxNameW, maxValueW)) return;
        float nameColW = maxNameW + 24f;
        float valueColW = maxValueW + 24f;
        float titleW = r.measureText(FontRegistry.SF_SEMI, "Задержки", TITLE_SIZE, -0.15f).width;
        float rightBlockW = Math.max(14f + titleW + 40f, nameColW + COL_GAP + valueColW);
        if (rightBlockW > nameColW + COL_GAP + valueColW) nameColW = rightBlockW - COL_GAP - valueColW;

        float panelTarget = Math.max(MIN_WIDTH, PANEL_PAD * 2f + nameColW + valueColW);
        widthAnim.run(panelTarget, 0.2, Easings.CUBIC_OUT, true);
        float panelW = (float) widthAnim.get();
        float colsH = totalSlotHeight < 0.5f ? 0f : totalSlotHeight + COL_PAD_V * 2f;
        float panelH = PANEL_PAD + HEADER_H + (colsH > 0.5f ? HEADER_GAP + colsH : 0f) + PANEL_PAD;

        float drawY = y - Ealpha * 15f + 15f;
        if (HudElement.isBlurEnabled()) r.blurSquircle(x, drawY, panelW, panelH, ClickGui.blurStrengthHud.get().floatValue(), 5f, BorderRadius.all(35f), alpha);
        r.drawSquircle(x, drawY, panelW, panelH, 5f, BorderRadius.all(35f), ColorUtil.getColor(10, 10, 10, ClickGui.getHudAlpha() * alpha));
        drawSimpleHudShine(r, x, drawY, panelW, panelH, alpha);
        r.rect(x, y + HEADER_H / 2f - 2f - Ealpha * 15f + 15f, 2f, 15f, .5f, ColorUtil.theme((int) (255 * alpha)));
        r.rect(x, y + HEADER_H + 12f - Ealpha * 15f + 15f, panelW, 1f, .5f, ColorUtil.getColor(255, (int) (hasAny ? 7 : 0 * alpha)));
        r.textRight(FontRegistry.ICON, x + panelW - 13f - Ealpha * 15f + 15f, y + HEADER_H - 4.5f - Ealpha * 15f + 15f, 35f, "c", ColorUtil.theme((int) (255 * alpha)));
        r.text(FontRegistry.SF_MEDIUM, x + 14f + Ealpha * 15f - 15f, y + HEADER_H - 6f - Ealpha * 15f + 15f, 31.5f, "Cooldowns", ColorUtil.getColor(255, alpha));

        if (colsH < .5f) {
            boundsW = panelW;
            boundsH = panelH;
            return;
        }

        float rowTop = y + PANEL_PAD + HEADER_H + HEADER_GAP + COL_PAD_V;
        for (RowState st : rows.values()) {
            float rowAnim = (float) st.anim.get();
            if (rowAnim < .01f) continue;
            float rowAlpha = rowAnim * alpha;
            float baseY = rowTop + LINE_HEIGHT / 2f + NAME_SIZE * .33f - 2f;
            r.text(FontRegistry.SF_MEDIUM, x + 15f + rowAlpha * 15f - 15f, baseY + rowAlpha * 15f - 15f, NAME_SIZE, st.name, ColorUtil.replAlpha(-1, (int) (255 * rowAlpha)), -.1f);
            r.textRight(FontRegistry.SF_SEMI, x + panelW - 15f - rowAlpha * 15f + 15f, baseY + rowAlpha * 15f - 15f, NAME_SIZE, st.value, ColorUtil.replAlpha(theme, (int) (255 * rowAlpha)));
            rowTop += (float) st.slot.get();
        }

        boundsW = panelW;
        boundsH = panelH;
    }

    private boolean renderKeybindStyle(Renderer2D r, DrawContext ctx, int screenWidth, float alpha,
                                       int theme, float totalSlotHeight, float maxNameW, float maxValueW) {
        float nameColW = maxNameW + 24f;
        float valueColW = maxValueW + 24f;
        float titleW = r.measureText(FontRegistry.SF_SEMI, TITLE, TITLE_SIZE, -0.15f).width;
        float rightBlockW = Math.max(14f + titleW + 40f, nameColW + COL_GAP + valueColW);
        if (rightBlockW > nameColW + COL_GAP + valueColW) {
            nameColW = rightBlockW - COL_GAP - valueColW;
        }
        float panelTarget = totalSlotHeight < 0.5f ? 137f : Math.max(MIN_WIDTH,
                PANEL_PAD * 2f + ICON_COL_W + COL_GAP + nameColW + COL_GAP + valueColW);
        widthAnim.run(panelTarget, 0.2, Easings.CUBIC_OUT, true);
        float panelW = (float) widthAnim.get();
        boolean alignRowsToRight = x + panelW * 0.5f >= screenWidth * 0.5f;
        float headerX = alignRowsToRight ? x + panelW - 137f : x;
        float colsH = totalSlotHeight < 0.5f ? 0f : totalSlotHeight + COL_PAD_V * 2f;
        float panelH = colsH > 0.5f
                ? 44f + HEADER_GAP + COL_PAD_V + (totalSlotHeight - (LINE_HEIGHT - 37f)) + PANEL_PAD
                : 44f + PANEL_PAD;

        drawSimpleBackground(r, backgroundEffect, headerX, y, 137, 44, 15, blurSetting.get(), alpha, 10f, 65f, 2f, 35f);
        if(backgroundEffect.is("Размытие") && blurSetting.get()) r.blur(headerX, y, 137, 44, 10, 15, alpha);
        r.hudShadow(headerX, y, 137, 44f, 15f, 9f, 0f,
                ColorUtil.multDark(ColorUtil.theme((int) (85f * alpha)), 0.15f));
        r.rect(headerX, y, 137, 44f, 15f,
                ColorUtil.multDark(ColorUtil.theme((int) (135 * alpha)), 0.15f));
        r.text(FontRegistry.RELAKE, headerX + 13f, y + 30.5f, 31f, "n",
                ColorUtil.theme((int) (255f * alpha)));
        r.text(FontRegistry.SF_MEDIUM, headerX + 36f, y + 30f, 34f, TITLE,
                ColorUtil.replAlpha(-1, (int) (255f * alpha)));

        if (colsH < 0.5f) {
            boundsW = panelW;
            boundsH = panelH;
            return true;
        }

        itemIconDraws.clear();
        float rowTop = y + 44f + HEADER_GAP + COL_PAD_V;
        for (RowState state : rows.values()) {
            float rowAnim = (float) state.anim.get();
            if (rowAnim < 0.01f) continue;
            float rowAlpha = rowAnim * alpha;
            float nameWidth = r.measureText(FontRegistry.SF_MEDIUM, state.name, 33.5f).width;
            float valueWidth = r.measureText(FontRegistry.SF_MEDIUM, state.value, 33.5f).width;
            float rowWidth = 104f + nameWidth + valueWidth;
            float rowX = (alignRowsToRight ? x + panelW - rowWidth : x) + rowAlpha * 15 - 15;
            float baseY = rowTop + LINE_HEIGHT / 2f + NAME_SIZE * 0.33f - 2f;
            int rowSurface = ColorUtil.multDark(ColorUtil.theme((int) (85f * rowAlpha)), 0.15f);

            if (!usesLiquidGlass()) {
                if(blurSetting.get()) r.blur(rowX, rowTop, 37, 37, 10, 11, rowAlpha);
                r.rect(rowX, rowTop, 37, 37, 11, ColorUtil.multDark(ColorUtil.theme((int) (85 * rowAlpha)), 0.15f));
                if(blurSetting.get()) r.blur(rowX + 47, rowTop, nameWidth + 20, 37, 10, 11, rowAlpha);
                r.rect(rowX + 47, rowTop, nameWidth + 20, 37, 11, ColorUtil.multDark(ColorUtil.theme((int) (85 * rowAlpha)), 0.15f));
                if(blurSetting.get()) r.blur(rowX + 78 + nameWidth, rowTop, valueWidth + 26, 37, 10, 11, rowAlpha);
                r.rect(rowX + 78 + nameWidth, rowTop, valueWidth + 26, 37, 11, ColorUtil.multDark(ColorUtil.theme((int) (85 * rowAlpha)), 0.15f));
            } else {
                r.glass(rowX, rowTop, 37, 37, 11, new Color(255, 255, 255, 10), rowAlpha,
                        35, 2, 1, blurSetting.get() ? 0.2f : 0.0f, blurSetting.get() ? 25 : 0, true);
                r.rect(rowX, rowTop, 37, 37, 11, ColorUtil.multDark(ColorUtil.theme((int) (75 * rowAlpha)), 0.15f));
                r.glass(rowX + 47, rowTop, nameWidth + 20, 37, 11, new Color(255, 255, 255, 10), rowAlpha,
                        35, 2, 1, blurSetting.get() ? 0.2f : 0.0f, blurSetting.get() ? 25 : 0, true);
                r.rect(rowX + 47, rowTop, nameWidth + 20, 37, 11, ColorUtil.multDark(ColorUtil.theme((int) (75 * rowAlpha)), 0.15f));
                r.glass(rowX + 78 + nameWidth, rowTop, valueWidth + 26, 37, 11, new Color(255, 255, 255, 10), rowAlpha,
                        35, 2, 1, blurSetting.get() ? 0.2f : 0.0f, blurSetting.get() ? 25 : 0, true);
                r.rect(rowX + 78 + nameWidth, rowTop, valueWidth + 26, 37, 11, ColorUtil.multDark(ColorUtil.theme((int) (75 * rowAlpha)), 0.15f));

            }
            r.text(FontRegistry.SF_MEDIUM, rowX + 57.5f, baseY - 7.5f, 33.5f, state.name,
                    ColorUtil.replAlpha(-1, (int) (255f * rowAlpha)), -0.1f);
            r.text(FontRegistry.SF_MEDIUM, rowX + 92f + nameWidth, baseY - 7.5f, 33.5f, state.value,
                    ColorUtil.replAlpha(theme, (int) (255f * rowAlpha)));
            itemIconDraws.add(new ItemIconDraw(state.stack, rowX + 10.5f, rowTop + 10.5f, rowAlpha));
            rowTop += (float) state.slot.get();
        }

        if (ctx != null && !itemIconDraws.isEmpty()) {
            r.flush();
            for (ItemIconDraw icon : itemIconDraws) {
                drawItemIcon(ctx, icon.stack(), icon.x(), icon.y(), ROW_ICON, icon.alpha());
            }
            // Vanilla item rendering has no alpha parameter in 1.21.11. A
            // matching surface-color veil produces a stable fade without
            // shrinking the icon or leaking render state into the HUD batch.
            for (ItemIconDraw icon : itemIconDraws) {
                float fade = 1.0f - icon.alpha();
                if (fade > 0.005f) {
                    r.rect(icon.x(), icon.y(), ROW_ICON, ROW_ICON, 4f,
                            ColorUtil.multDark(ColorUtil.theme(Math.round(220f * fade)), 0.15f));
                }
            }
        }
        boundsW = panelW;
        boundsH = panelH;
        return true;
    }

    @Override
    public boolean onEditorMousePress(double mouseX, double mouseY, int button,
                                      Renderer2D renderer, FontObject font, int screenWidth, int screenHeight) {
        return settingsPopup.onMousePress(this, mouseX, mouseY, button,
                renderer, font, screenWidth, screenHeight);
    }

    @Override
    public void updateEditorOverlay(double mouseX, double mouseY, boolean leftDown,
                                    int screenWidth, int screenHeight) {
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

    private void drawItemIcon(DrawContext ctx, ItemStack stack, float px, float py, float size, float alpha) {
        if (stack == null || stack.isEmpty() || alpha <= 0.01f) return;
        float elemScale = getScale();
        float guiScale = (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
        float sx = this.x + (px - this.x) * elemScale;
        float sy = this.y + (py - this.y) * elemScale;
        float drawSize = size * elemScale;

        Matrix3x2fStack m = ctx.getMatrices();
        m.pushMatrix();
        float cx = (sx + drawSize / 2f) / guiScale;
        float cy = (sy + drawSize / 2f) / guiScale;
        m.translate(cx, cy);
        float sc = (drawSize / guiScale) / 16f;
        m.scale(sc, sc);
        m.translate(-8f, -8f);
        try {
            ctx.drawItem(stack, 0, 0);
        } finally {
            m.popMatrix();
        }
    }

    private void collectCooldowns(MinecraftClient mc) {
        if (mc.player == null) return;
        seenItems.clear();

        ItemCooldownManager cdm = mc.player.getItemCooldownManager();

        Map<Identifier, ?> entriesMap = null;
        int currentTick = 0;
        try {
            ItemCooldownManagerAccessor accessor = (ItemCooldownManagerAccessor) cdm;
            entriesMap = accessor.getEntries();
            currentTick = accessor.getTick();
        } catch (ClassCastException ignored) {}

        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.isEmpty()) continue;
            Item item = stack.getItem();
            if (seenItems.contains(item)) continue;

            float progress = cdm.getCooldownProgress(stack, 0.0f);
            if (progress <= 0f) continue;

            seenItems.add(item);
            int remainingTicks = entriesMap != null ? getRemainingTicks(stack, entriesMap, currentTick) : 0;
            activateCooldown(stack, progress, remainingTicks);
        }

        ItemStack offHand = mc.player.getOffHandStack();
        if (!offHand.isEmpty()) {
            Item item = offHand.getItem();
            if (!seenItems.contains(item)) {
                float progress = cdm.getCooldownProgress(offHand, 0.0f);
                if (progress > 0f) {
                    int remainingTicks = entriesMap != null ? getRemainingTicks(offHand, entriesMap, currentTick) : 0;
                    activateCooldown(offHand, progress, remainingTicks);
                }
            }
        }
    }

    private void activateCooldown(ItemStack stack, float progress, int remainingTicks) {
        String key = stack.getItem().toString();
        RowState state = rows.computeIfAbsent(key, ignored -> new RowState());
        state.name = stack.getName().getString();
        state.value = formatCooldown(progress, remainingTicks);
        state.stack = stack;
        state.active = true;
    }

    private int getRemainingTicks(ItemStack stack, Map<Identifier, ?> entries, int currentTick) {
        try {
            Identifier itemId = stack.getItem().getRegistryEntry().getKey().map(k -> k.getValue()).orElse(null);
            if (itemId == null) return 0;
            Object entry = entries.get(itemId);
            if (entry instanceof ItemCooldownManagerEntryAccessor entryAcc) {
                return entryAcc.invokeEndTick() - currentTick;
            }
        } catch (Throwable ignored) {}
        return 0;
    }

    private String formatCooldown(float progress, int remainingTicks) {
        if (remainingTicks > 0) {
            int totalSec = remainingTicks / 20;
            int min = totalSec / 60;
            int sec = totalSec % 60;
            if (min > 0) return min + "\u043C " + String.format("%02d", sec) + "\u0441";
            return sec + "\u0441";
        }
        return String.format("%.0f%%", progress * 100);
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
}
