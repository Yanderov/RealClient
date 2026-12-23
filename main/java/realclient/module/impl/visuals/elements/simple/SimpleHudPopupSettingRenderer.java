package realclient.module.impl.visuals.elements.simple;

import java.awt.*;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.math.animation.anim.util.Animation2;
import realclient.utils.render.math.animation.anim.util.Easings;
import realclient.utils.render.text.FontRegistry;

/** Shared, type-driven renderers for settings shown by the Simple HUD popup. */
final class SimpleHudPopupSettingRenderer {
    private static final float ROW_HEIGHT = 36f;
    private static final float SLIDER_HEIGHT = 48f;
    private static final float CHOICE_TITLE_HEIGHT = 33;
    private static final float CHIP_HEIGHT = 24f;
    private static final float CHIP_GAP = 5f;
    private static final float CHIP_SIDE_PADDING = 8;

    private static final Map<Class<?>, Renderer<?>> RENDERERS = new LinkedHashMap<>();
    private static final Map<SliderSetting, Animation2> SLIDER_PROGRESS = new LinkedHashMap<>();
    private static final Map<Object, Map<String, Animation2>> CHIP_SELECTION = new IdentityHashMap<>();

    static {
        register(BooleanSetting.class, new BooleanRenderer());
        register(ModeSetting.class, new ModeRenderer());
        register(MultiBooleanSetting.class, new MultiBooleanRenderer());
        register(SliderSetting.class, new SliderRenderer());
    }

    private SimpleHudPopupSettingRenderer() {
    }

    static float height(Object setting) {
        return height(null, setting);
    }

    /** Uses the same font metrics as the draw pass, so wrapped chips reserve exactly their real height. */
    static float height(Renderer2D renderer, Object setting) {
        return renderer(setting).height(setting, renderer);
    }

    static void render(Renderer2D renderer, Object setting, float x, float y, float width) {
        renderer(setting).render(renderer, setting, x, y, width);
    }

    static boolean click(Renderer2D renderer, Object setting, double mouseX, double mouseY,
                         float x, float y, float width) {
        return renderer(setting).click(renderer, setting, mouseX, mouseY, x, y, width);
    }

    static void dragSlider(SliderSetting setting, double mouseX, float x, float width) {
        SliderRenderer.setFromMouse(setting, mouseX, x, width);
    }

    private static <T> void register(Class<T> type, Renderer<T> renderer) {
        RENDERERS.put(type, renderer);
    }

    @SuppressWarnings("unchecked")
    private static Renderer<Object> renderer(Object setting) {
        for (Map.Entry<Class<?>, Renderer<?>> entry : RENDERERS.entrySet()) {
            if (entry.getKey().isInstance(setting)) return (Renderer<Object>) entry.getValue();
        }
        return FallbackRenderer.INSTANCE;
    }

    private interface Renderer<T> {
        default float height(T setting, Renderer2D renderer) { return ROW_HEIGHT; }
        void render(Renderer2D renderer, T setting, float x, float y, float width);
        boolean click(Renderer2D renderer, T setting, double mouseX, double mouseY, float x, float y, float width);
    }

    private static void label(Renderer2D renderer, Object setting, float x, float y, float maxWidth) {
        String name = settingName(setting);
        int color = ColorUtil.replAlpha(-1, 232);
        float overflow = renderer.measureText(FontRegistry.SF_MEDIUM, name, 28.5f).width - maxWidth;
        if (maxWidth <= 0f || overflow <= 0.75f) {
            renderer.text(FontRegistry.SF_MEDIUM, x, y, 28.5f, name, color);
            return;
        }
        // Long names slide left and back inside their box instead of running under the value.
        float offset = realclient.wui.client.ui.clickgui.Marquee.offset(name, overflow);
        renderer.pushClipRect(x, y - 30f, maxWidth, 40f);
        try {
            renderer.text(FontRegistry.SF_MEDIUM, x - offset, y, 28.5f, name, color);
        } finally {
            renderer.popClipRect();
        }
    }

    @SuppressWarnings("rawtypes")
    private static String settingName(Object setting) {
        return setting instanceof Setting value ? realclient.utils.lang.Lang.tr(value.name) : "Setting";
    }

    private static boolean inside(double mouseX, double mouseY, float x, float y, float width, float height) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }

    private static String number(double value) {
        return Math.abs(value - Math.rint(value)) < 0.00001
                ? Integer.toString((int) Math.rint(value))
                : String.format(Locale.ROOT, "%.2f", value).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private static float chipWidth(String text, float available) {
        return Math.min(available, Math.max(42f, text.length() * 11.5f + CHIP_SIDE_PADDING * 2f));
    }

    private static float chipWidth(Renderer2D renderer, String text, float available) {
        return Math.min(available, Math.max(42f,
                renderer.measureText(FontRegistry.SF_MEDIUM, text, 26).width + CHIP_SIDE_PADDING * 2f));
    }

    private static float choicesHeight(List<String> choices, float width, Renderer2D renderer) {
        if (choices.isEmpty()) return CHOICE_TITLE_HEIGHT;
        float available = Math.max(1f, width - 16f);
        float cursor = 0f;
        int lines = 1;
        for (String choice : choices) {
            float chipWidth = renderer == null ? chipWidth(choice, available) : chipWidth(renderer, choice, available);
            if (cursor > 0f && cursor + chipWidth > available) {
                lines++;
                cursor = 0f;
            }
            cursor += chipWidth + CHIP_GAP;
        }
        return CHOICE_TITLE_HEIGHT + lines * CHIP_HEIGHT + (lines - 1) * CHIP_GAP + 3f;
    }

    private static Animation2 chipAnimation(Object owner, String id, boolean selected) {
        Map<String, Animation2> animations = CHIP_SELECTION.computeIfAbsent(owner, ignored -> new LinkedHashMap<>());
        Animation2 animation = animations.computeIfAbsent(id, ignored -> {
            Animation2 created = new Animation2();
            created.set(selected ? 1.0 : 0.0);
            return created;
        });
        animation.update();
        animation.run(selected ? 1.0 : 0.0, 0.16, Easings.CUBIC_OUT, true);
        return animation;
    }

    private static void chip(Renderer2D renderer, Object owner, String id, boolean selected,
                             String text, float x, float y, float width) {
        float progress = (float) chipAnimation(owner, id, selected).get();
        int idle = ColorUtil.replAlpha(-1, 15);
        int active = ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), 145);
        int fill = ColorUtil.interpolate(idle, active, progress);
        int textColor = ColorUtil.interpolate(ColorUtil.replAlpha(-1, 190), ColorUtil.replAlpha(-1, 255), progress);
        renderer.rect(x, y, width, CHIP_HEIGHT, 6f, fill);
        renderer.rectOutline(x, y, width, CHIP_HEIGHT, 6f, fill, 0.5f);
        renderer.textCenter(FontRegistry.SF_MEDIUM, x + width * 0.5f, y + 17f, 26, text, textColor);
    }

    private static final class BooleanRenderer implements Renderer<BooleanSetting> {
        @Override
        public void render(Renderer2D renderer, BooleanSetting setting, float x, float y, float width) {
            float checkX = x + 12;
            float checkY = y + 11;
            float progress = (float) chipAnimation(setting, "dcheckbox", setting.get()).get();
            int boxColor = ColorUtil.interpolate(
                    ColorUtil.replAlpha(-1, 15),
                    ColorUtil.replAlpha(-1, 35), progress);
            renderer.rect(checkX, checkY, 22, 22, 6, boxColor);
            renderer.rectOutline(checkX, checkY, 22, 22, 6, boxColor, 1);

            if (progress > 0.01f) {
                renderer.text(FontRegistry.MON, x + 16.5f, checkY + 17.25f, 25, "i",
                        ColorUtil.replAlpha(-1, Math.round(245f * progress)));
            }
            renderer.pushClipRect(x, y, width - 13, 35);
            label(renderer, setting, x + 45, y + 29, width - 45 - 12);
            renderer.popClipRect();
        }

        @Override
        public boolean click(Renderer2D renderer, BooleanSetting setting, double mouseX, double mouseY,
                             float x, float y, float width) {
            if (!inside(mouseX, mouseY, x, y, width, ROW_HEIGHT)) return false;
            setting.set(!setting.get());
            return true;
        }
    }

    private static final class ModeRenderer implements Renderer<ModeSetting> {
        @Override
        public float height(ModeSetting setting, Renderer2D renderer) {
            return choicesHeight(setting.modes.stream().map(realclient.utils.lang.Lang::tr).toList(), 179f, renderer);
        }

        @Override
        public void render(Renderer2D renderer, ModeSetting setting, float x, float y, float width) {
            setting.opened = false;
            label(renderer, setting, x + 12, y + 22.5f, width - 24);
            float available = width - 16f;
            float chipX = x + 12;
            float chipY = y + CHOICE_TITLE_HEIGHT;
            float right = chipX + available;
            for (String mode : setting.modes) {
                float chipWidth = chipWidth(renderer, realclient.utils.lang.Lang.tr(mode), available);
                if (chipX > x + 8f && chipX + chipWidth > right) {
                    chipX = x + 12;
                    chipY += CHIP_HEIGHT + CHIP_GAP;
                }
                chip(renderer, setting, mode, setting.is(mode), realclient.utils.lang.Lang.tr(mode), chipX, chipY, chipWidth);
                chipX += chipWidth + CHIP_GAP;
            }
        }

        @Override
        public boolean click(Renderer2D renderer, ModeSetting setting, double mouseX, double mouseY,
                             float x, float y, float width) {
            float available = width - 16f;
            float chipX = x + 12f;
            float chipY = y + CHOICE_TITLE_HEIGHT;
            float right = chipX + available;
            for (int i = 0; i < setting.modes.size(); i++) {
                String mode = setting.modes.get(i);
                float chipWidth = chipWidth(renderer, realclient.utils.lang.Lang.tr(mode), available);
                if (chipX > x + 12f && chipX + chipWidth > right) {
                    chipX = x + 12f;
                    chipY += CHIP_HEIGHT + CHIP_GAP;
                }
                if (inside(mouseX, mouseY, chipX, chipY, chipWidth, CHIP_HEIGHT)) {
                    setting.index = i;
                    setting.currentMode = mode;
                    setting.opened = false;
                    return true;
                }
                chipX += chipWidth + CHIP_GAP;
            }
            return false;
        }
    }

    private static final class MultiBooleanRenderer implements Renderer<MultiBooleanSetting> {
        @Override
        public float height(MultiBooleanSetting setting, Renderer2D renderer) {
            return choicesHeight(setting.settings.stream().map(child -> realclient.utils.lang.Lang.tr(child.name)).toList(), 179f, renderer);
        }

        @Override
        public void render(Renderer2D renderer, MultiBooleanSetting setting, float x, float y, float width) {
            setting.opened = false;
            label(renderer, setting, x + 12, y + 22.5f, width - 24);
            float available = width - 16f;
            float chipX = x + 12;
            float chipY = y + CHOICE_TITLE_HEIGHT;
            float right = chipX + available;
            for (BooleanSetting child : setting.settings) {
                float chipWidth = chipWidth(renderer, realclient.utils.lang.Lang.tr(child.name), available);
                if (chipX > x + 8f && chipX + chipWidth > right) {
                    chipX = x + 12;
                    chipY += CHIP_HEIGHT + CHIP_GAP;
                }
                chip(renderer, setting, child.name, child.get(), realclient.utils.lang.Lang.tr(child.name), chipX, chipY, chipWidth);
                chipX += chipWidth + CHIP_GAP;
            }
        }

        @Override
        public boolean click(Renderer2D renderer, MultiBooleanSetting setting, double mouseX, double mouseY,
                             float x, float y, float width) {
            float available = width - 16f;
            float chipX = x + 12f;
            float chipY = y + CHOICE_TITLE_HEIGHT;
            float right = chipX + available;
            for (BooleanSetting child : setting.settings) {
                float chipWidth = chipWidth(renderer, realclient.utils.lang.Lang.tr(child.name), available);
                if (chipX > x + 12f && chipX + chipWidth > right) {
                    chipX = x + 12f;
                    chipY += CHIP_HEIGHT + CHIP_GAP;
                }
                if (inside(mouseX, mouseY, chipX, chipY, chipWidth, CHIP_HEIGHT)) {
                    child.set(!child.get());
                    return true;
                }
                chipX += chipWidth + CHIP_GAP;
            }
            return false;
        }
    }

    private static final class SliderRenderer implements Renderer<SliderSetting> {
        @Override
        public float height(SliderSetting setting, Renderer2D renderer) {
            return SLIDER_HEIGHT;
        }

        @Override
        public void render(Renderer2D renderer, SliderSetting setting, float x, float y, float width) {
            String valueText = number(setting.get()) + (setting.percent ? "%" : "");
            float valueWidth = renderer.measureText(FontRegistry.SF_SEMI, valueText, 28.5f).width;
            label(renderer, setting, x + 12, y + 22.5f, width - 24 - valueWidth - 8);
            renderer.textRight(FontRegistry.SF_SEMI, x + width - 12, y + 22.5f, 28.5f,
                    valueText,
                    ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), 240));
            float trackX = x + 12f;
            float trackW = width - 24f;
            float progress = (float) ((setting.get() - setting.minimum)
                    / Math.max(0.000001, setting.maximum - setting.minimum));
            progress = Math.max(0f, Math.min(1f, progress));
            final float targetProgress = progress;
            Animation2 progressAnimation = SLIDER_PROGRESS.computeIfAbsent(setting, ignored -> {
                Animation2 animation = new Animation2();
                animation.set(targetProgress);
                return animation;
            });
            progressAnimation.update();
            progressAnimation.run(targetProgress, 0.10, Easings.CUBIC_OUT, true);
            float displayProgress = (float) progressAnimation.get();
            renderer.rect(trackX, y + 34f, trackW, 6, 2, ColorUtil.replAlpha(-1, 38));
            renderer.gradient(trackX, y + 34f, trackW * displayProgress, 6, 2,
                    ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), 238),
                    ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), 55),
                    ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), 55),
                    ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), 238));
            renderer.circle(trackX + trackW * displayProgress, y + 37.25f, 6, 0f, 1f,
                    ColorUtil.replAlpha(-1, 250));
        }

        @Override
        public boolean click(Renderer2D renderer, SliderSetting setting, double mouseX, double mouseY,
                             float x, float y, float width) {
            if (!inside(mouseX, mouseY, x, y, width, SLIDER_HEIGHT)) return false;
            setFromMouse(setting, mouseX, x, width);
            return true;
        }

        private static void setFromMouse(SliderSetting setting, double mouseX, float x, float width) {
            float trackX = x + 12f;
            float trackW = width - 24f;
            double progress = Math.max(0.0, Math.min(1.0, (mouseX - trackX) / trackW));
            double raw = setting.minimum + (setting.maximum - setting.minimum) * progress;
            double stepped = Math.round(raw / setting.increment) * setting.increment;
            setting.setValue(Math.max(setting.minimum, Math.min(setting.maximum, stepped)));
        }
    }

    private enum FallbackRenderer implements Renderer<Object> {
        INSTANCE;

        @Override
        public void render(Renderer2D renderer, Object setting, float x, float y, float width) {
            label(renderer, setting, x + 3f, y + 22.5f, width - 6f);
        }

        @Override
        public boolean click(Renderer2D renderer, Object setting, double mouseX, double mouseY,
                             float x, float y, float width) {
            return inside(mouseX, mouseY, x, y, width, ROW_HEIGHT);
        }
    }
}
