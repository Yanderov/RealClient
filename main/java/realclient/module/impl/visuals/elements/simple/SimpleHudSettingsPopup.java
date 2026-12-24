package realclient.module.impl.visuals.elements.simple;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.DrawContext;
import org.lwjgl.glfw.GLFW;
import realclient.RealClient;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.visuals.HudElement;
import realclient.module.impl.visuals.Hud;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.math.animation.anim.util.Animation2;
import realclient.utils.render.math.animation.anim.util.Easings;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;

/** Shared, scrollable and clipped settings popup for every Simple HUD element. */
public final class SimpleHudSettingsPopup {
    // Keep the original popup frame. Only the spacing between setting rows is enlarged.
    private static final float WIDTH = 195f;
    private static final float HEADER_HEIGHT = 50f;
    private static final float OUTER_PAD = 8f;
    private static final float CONTENT_TOP = 2;
    private static final float CONTENT_BOTTOM = 14f;
    private static final float FOOTER_HEIGHT = 30f;
    private static final float SETTING_GAP = 2f;
    private static final float MAX_CONTENT_HEIGHT = 190f;
    private static final List<SimpleHudSettingsPopup> INSTANCES = new ArrayList<>();

    private final Animation2 animation = new Animation2();
    private final Animation2 scrollAnimation = new Animation2();
    private boolean open;
    private boolean dragging;
    private SliderSetting draggingSlider;
    private float x;
    private float y;
    private float dragOffsetX;
    private float dragOffsetY;
    private float scrollTarget;
    private int lastScreenHeight = 1080;
    private float lastViewportHeight = MAX_CONTENT_HEIGHT;
    private float maxScroll;
    private Renderer2D layoutRenderer;
    private List<Object> cachedSettings;
    private long cachedSettingsFrame = -1L;
    private float hoverX = -1f;
    private float hoverY = -1f;

    public SimpleHudSettingsPopup() {
        animation.set(0.0);
        scrollAnimation.set(0.0);
        INSTANCES.add(this);
    }

    public boolean onMousePress(HudElement owner, double mouseX, double mouseY, int button,
                                Renderer2D renderer, FontObject font, int screenWidth, int screenHeight) {
        layoutRenderer = renderer;
        lastScreenHeight = screenHeight;
        if (!open) {
            if (button != GLFW.GLFW_MOUSE_BUTTON_RIGHT || !owner.isHovered(mouseX, mouseY, renderer, font)) return false;
            open = true;
            scrollTarget = 0f;
            scrollAnimation.set(0f);
            position(owner, renderer, font, screenWidth, screenHeight);
            return true;
        }

        float popupHeight = popupHeight(owner);
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && inside(mouseX, mouseY, x + WIDTH - 34f, y + 10f, 24f, 24f)) {
            close();
            return true;
        }

        float footerY = y + popupHeight - FOOTER_HEIGHT;
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT
                && inside(mouseX, mouseY, x + OUTER_PAD, footerY + 5f, WIDTH - OUTER_PAD * 2f, FOOTER_HEIGHT - 10f)) {
            if (realclient.RealClient.get != null && realclient.RealClient.get.manager != null) {
                realclient.module.impl.visuals.Hud hud =
                        realclient.RealClient.get.manager.get(realclient.module.impl.visuals.Hud.class);
                if (hud != null) {
                    hud.removeElement(owner.name);
                    hud.savePersistentState();
                }
            }
            close();
            return true;
        }

        float contentY = contentY();
        float viewportH = contentViewportHeight(owner);
        lastViewportHeight = viewportH;
        if (inside(mouseX, mouseY, x + OUTER_PAD, contentY, WIDTH - OUTER_PAD * 2f, viewportH)) {
            float rowY = contentY - scroll();
            for (Object setting : settings(owner)) {
                float rowHeight = settingHeight(setting);
                if (rowY + rowHeight >= contentY && rowY <= contentY + viewportH
                        && button == GLFW.GLFW_MOUSE_BUTTON_LEFT
                        && SimpleHudPopupSettingRenderer.click(renderer, setting, mouseX, mouseY,
                        x + OUTER_PAD, rowY, WIDTH - OUTER_PAD * 2f)) {
                    draggingSlider = setting instanceof SliderSetting slider ? slider : null;
                    save();
                    return true;
                }
                rowY += rowHeight + SETTING_GAP;
            }
            return true;
        }

        if (inside(mouseX, mouseY, x, y, WIDTH, popupHeight)) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && mouseY <= y + HEADER_HEIGHT) {
                dragging = true;
                dragOffsetX = (float) mouseX - x;
                dragOffsetY = (float) mouseY - y;
            }
            return true;
        }
        close();
        return true;
    }

    public void update(double mouseX, double mouseY, boolean leftDown, int screenWidth, int screenHeight, HudElement owner) {
        hoverX = (float) mouseX;
        hoverY = (float) mouseY;
        lastScreenHeight = screenHeight;
        animation.update();
        animation.run(open ? 1.0 : 0.0, 0.17, Easings.CUBIC_OUT, true);
        scrollAnimation.update();
        clampScroll(owner);
        lastViewportHeight = contentViewportHeight(owner);
        scrollAnimation.run(scrollTarget, 0.14, Easings.CUBIC_OUT, true);
        if (!leftDown) {
            dragging = false;
            if (draggingSlider != null) save();
            draggingSlider = null;
        }
        if (dragging) {
            x = clamp((float) mouseX - dragOffsetX, 4f, screenWidth - WIDTH - 4f);
            y = clamp((float) mouseY - dragOffsetY, 4f, screenHeight - popupHeight(owner) - 4f);
        }
        if (draggingSlider != null) {
            SimpleHudPopupSettingRenderer.dragSlider(draggingSlider, mouseX, x + OUTER_PAD, WIDTH - OUTER_PAD * 2f);
        }
    }

    /**
     * An open HUD editor is the active scroll target.  Do not require an exact
     * hit against the transformed clip rectangle: GLFW and GUI coordinates can
     * differ while chat is open, which previously made the wheel appear dead.
     */
    public static boolean scrollOpen(double mouseX, double mouseY, double amount) {
        for (int i = INSTANCES.size() - 1; i >= 0; i--) {
            SimpleHudSettingsPopup popup = INSTANCES.get(i);
            if (!popup.open || popup.maxScroll <= 0.5f) continue;
            popup.scrollTarget = clamp(popup.scrollTarget - (float) amount * 34f, 0f, popup.maxScroll);
            return true;
        }
        return false;
    }

    public void render(Renderer2D renderer, HudElement owner) {
        layoutRenderer = renderer;
        float progress = (float) animation.get();
        if (progress < 0.005f) return;
        float popupHeight = popupHeight(owner);
        float contentY = contentY();
        float viewportH = contentViewportHeight(owner);
        lastViewportHeight = viewportH;
        renderer.pushAlpha(progress);
        renderer.pushScale(0.94f + progress * 0.06f, x + WIDTH * 0.5f, y + popupHeight * 0.5f);
        try {
            if (owner.usesLiquidGlass()) {
                renderer.glass(x, y, WIDTH, popupHeight, 14f, ColorUtil.glassTint(), progress,
                        65f, 2f, 1f, owner.blurSetting.get() ? 0.2f : 0f,
                        owner.blurSetting.get() ? 35f : 0f, true);
                renderer.rect(x, y, WIDTH, popupHeight, 14f, ColorUtil.multDark(ColorUtil.theme(115), 0.15f));
            } else {
                if (owner.blurSetting.get()) renderer.blur(x, y, WIDTH, popupHeight, 16f, 14f, 1f);
                renderer.rect(x, y, WIDTH, popupHeight, 14f, ColorUtil.multDark(ColorUtil.theme(145), 0.15f));
            }
            renderer.hudShadow(x, y, WIDTH, popupHeight, 14f, 9f, 0f, ColorUtil.getColor(0, Math.round(70f * progress)));
            renderer.rect(x + 9f, y + 11f, WIDTH - 18f, HEADER_HEIGHT - 12f, 10f,
                    ColorUtil.multDark(ColorUtil.theme(75), 0.15f));
            renderer.text(FontRegistry.MON, x + 21.5f, y + 37f, 28f, "p", ColorUtil.theme(255));
            renderer.pushClipRect(x + 45f, y + 12f, WIDTH - 84f, HEADER_HEIGHT - 16f);
            try {
                renderer.text(FontRegistry.SF_MEDIUM, x + 45f, y + 37f, 30f, owner.name, ColorUtil.replAlpha(-1, 255));
            } finally {
                renderer.popClipRect();
            }
            drawClose(renderer);

            renderer.pushClipRect(x, contentY, WIDTH , viewportH);
            try {
                float rowY = contentY - scroll();
                for (Object setting : settings(owner)) {
                    SimpleHudPopupSettingRenderer.render(renderer, setting, x + OUTER_PAD, rowY, WIDTH - OUTER_PAD * 2f);
                    rowY += settingHeight(setting) + SETTING_GAP;
                }
            } finally {
                renderer.popClipRect();
            }
            drawScrollBar(renderer, owner, contentY, viewportH);
            float footerY = y + popupHeight - FOOTER_HEIGHT;
            float btnX = x + OUTER_PAD;
            float btnW = WIDTH - OUTER_PAD * 2f;
            float btnY = footerY + 5f;
            float btnH = FOOTER_HEIGHT - 10f;
            boolean removeHovered = hoverX >= btnX && hoverX <= btnX + btnW && hoverY >= btnY && hoverY <= btnY + btnH;
            renderer.rect(x + OUTER_PAD, footerY + 1f, WIDTH - OUTER_PAD * 2f, 1f, 0.5f,
                    ColorUtil.getColor(255, 255, 255, Math.round(16f * progress)));
            renderer.rect(btnX, btnY, btnW, btnH, 9f,
                    ColorUtil.getColor(removeHovered ? 214 : 172, removeHovered ? 62 : 42, removeHovered ? 66 : 48,
                            Math.round(235f * progress)));
            renderer.rect(btnX + 6f, btnY + 1.5f, btnW - 12f, 1f, 0.5f,
                    ColorUtil.getColor(255, 255, 255, Math.round((removeHovered ? 80f : 40f) * progress)));
            String removeLabel = "Remove element";
            float labelW = renderer.measureText(FontRegistry.SF_MEDIUM, removeLabel, 22f).width;
            renderer.text(FontRegistry.SF_MEDIUM, btnX + (btnW - labelW) / 2.0F,
                    btnY + btnH / 2.0F + 7f, 22f, removeLabel, ColorUtil.replAlpha(-1, 255));
        } finally {
            renderer.popScale();
            renderer.popAlpha();
        }
    }

    public boolean hasOverlay() { return open || animation.get() > 0.005; }

    public void close() {
        open = false;
        dragging = false;
        draggingSlider = null;
    }

    private void drawScrollBar(Renderer2D renderer, HudElement owner, float contentY, float viewportH) {
        float total = contentHeight(owner);
        if (total <= viewportH + 0.5f) return;
        float trackX = x - 10;
        float thumbH = Math.max(22f, viewportH * viewportH / total);
        float maxScroll = Math.max(1f, total - viewportH);
        float thumbY = contentY + (viewportH - thumbH) * (scroll() / maxScroll);
        renderer.rect(trackX, contentY + 2f, 3f, viewportH - 4f, 1.5f, ColorUtil.replAlpha(-1, 22));
        renderer.rect(trackX, thumbY, 3f, thumbH, 1.5f, ColorUtil.replAlpha(ColorUtil.theme(255), 170));
    }

    private List<Object> settings(HudElement owner) {
        long frame = RealClient.getRenderFrameId();
        if (this.cachedSettings != null && this.cachedSettingsFrame == frame) {
            return this.cachedSettings;
        }
        List<Object> result = new ArrayList<>();
        // Every element gets its scale here even if it never registered one explicitly.
        addVisible(result, List.of(owner.scaleSetting));
        addVisible(result, owner.popupSettings);
        addVisible(result, owner.settings);
        addVisible(result, owner.modeSettings);
        addVisible(result, owner.multiBooleanSettings);
        addVisible(result, owner.sliderSettings);
        addVisible(result, owner.bottomSettings);
        addVisible(result, owner.bottomModeSettings);
        addVisible(result, owner.bottomMultiBooleanSettings);
        addVisible(result, owner.bottomSliderSettings);
        this.cachedSettings = result;
        this.cachedSettingsFrame = frame;
        return result;
    }

    private static void addVisible(List<Object> target, List<?> settings) {
        for (Object setting : settings) {
            if (setting instanceof Setting<?> visible && visible.getVisibility() > 0.005f && !target.contains(setting)) {
                target.add(setting);
            }
        }
    }

    private float contentHeight(HudElement owner) {
        float height = 0f;
        List<Object> values = settings(owner);
        for (int i = 0; i < values.size(); i++) {
            height += settingHeight(values.get(i));
            if (i < values.size() - 1) height += SETTING_GAP;
        }
        return height;
    }

    private float contentViewportHeight(HudElement owner) {
        float screenLimit = Math.max(64f, lastScreenHeight - HEADER_HEIGHT - CONTENT_TOP - CONTENT_BOTTOM - 16f);
        return Math.min(contentHeight(owner), Math.min(MAX_CONTENT_HEIGHT, screenLimit));
    }

    private float popupHeight(HudElement owner) {
        return HEADER_HEIGHT + CONTENT_TOP + contentViewportHeight(owner) + CONTENT_BOTTOM + FOOTER_HEIGHT;
    }

    private float contentY() { return y + HEADER_HEIGHT + CONTENT_TOP; }
    private float scroll() { return Math.max(0f, (float) scrollAnimation.get()); }
    private float settingHeight(Object setting) {
        return SimpleHudPopupSettingRenderer.height(layoutRenderer, setting);
    }

    private void clampScroll(HudElement owner) {
        maxScroll = Math.max(0f, contentHeight(owner) - contentViewportHeight(owner));
        scrollTarget = clamp(scrollTarget, 0f, maxScroll);
    }

    private void position(HudElement owner, Renderer2D renderer, FontObject font, int screenWidth, int screenHeight) {
        float scale = owner.getScale();
        float visualX = owner.x + (owner.getRenderX(renderer, font) - owner.x) * scale;
        float visualY = owner.y + (owner.getRenderY(renderer, font) - owner.y) * scale;
        float visualW = owner.getEffectiveWidth(renderer, font) * scale;
        float rightX = visualX + visualW + 12f;
        float leftX = visualX - WIDTH - 12f;
        boolean placeLeft = visualX + visualW * 0.5f < screenWidth * 0.5f;
        x = clamp(placeLeft ? leftX : rightX, 4f, screenWidth - WIDTH - 4f);
        y = clamp(visualY, 4f, screenHeight - popupHeight(owner) - 4f);
    }

    private void drawClose(Renderer2D renderer) {
        float cx = x + WIDTH - 26f;
        float cy = y + 31f;
        renderer.pushRotationAround(45f, cx, cy);
        try { renderer.rect(cx - 1.15f, cy - 6f, 2.3f, 12f, 1f, ColorUtil.getColor(255, 95, 95, 255)); }
        finally { renderer.popRotation(); }
        renderer.pushRotationAround(-45f, cx, cy);
        try { renderer.rect(cx - 1.15f, cy - 6f, 2.3f, 12f, 1f, ColorUtil.getColor(255, 95, 95, 255)); }
        finally { renderer.popRotation(); }
    }

    private static boolean inside(double mouseX, double mouseY, float x, float y, float width, float height) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static void save() {
        if (RealClient.get == null) return;
        if (RealClient.get.configManager != null) RealClient.get.configManager.autoSave();
        Hud hud = RealClient.get.manager.get(Hud.class);
        if (hud != null) hud.savePersistentState();
    }
}
