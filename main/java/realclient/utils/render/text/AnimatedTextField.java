package realclient.utils.render.text;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.renderengine.render.Renderer2D;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

@Environment(EnvType.CLIENT)
public final class AnimatedTextField {
    private static final long PRUNE_AFTER_MS = 30_000L;
    private static final Map<Object, State> STATES = new HashMap<>();
    private static long lastPrune;

    private AnimatedTextField() {
    }

    public record Result(float textWidth, float caretX, float scrollOffset) {
    }

    public static final class Style {
        private FontObject font = FontRegistry.SF_MEDIUM;
        private float fontSize = 12f;
        private float letterSpacing;
        private float paddingLeft = 3f;
        private float paddingRight = 3f;
        private float baselineOffset = Float.NaN;
        private float caretWidth = 1.1f;
        private float caretHeight = 7f;
        private float caretGap = 1.2f;
        private float enterYOffset = 3f;
        private float enterDurationMs = 180f;
        private float caretSpeed = 22f;
        private float scrollSpeed = 20f;
        private int textColor = 0xFFFFFFFF;
        private int placeholderColor = 0x78FFFFFF;
        private int caretColor = 0xFFFFFFFF;
        private int selectionColor = 0x463C8CFF;
        private boolean caretGlow;

        public Style font(FontObject value) { font = Objects.requireNonNull(value, "font"); return this; }
        public Style fontSize(float value) { fontSize = value; return this; }
        public Style letterSpacing(float value) { letterSpacing = value; return this; }
        public Style padding(float horizontal) { paddingLeft = horizontal; paddingRight = horizontal; return this; }
        public Style padding(float left, float right) { paddingLeft = left; paddingRight = right; return this; }
        public Style baselineOffset(float value) { baselineOffset = value; return this; }
        public Style caret(float width, float height, float gap) { caretWidth = width; caretHeight = height; caretGap = gap; return this; }
        public Style enterAnimation(float yOffset, float durationMs) { enterYOffset = yOffset; enterDurationMs = durationMs; return this; }
        public Style motion(float caretUnitsPerSecond, float scrollUnitsPerSecond) { caretSpeed = caretUnitsPerSecond; scrollSpeed = scrollUnitsPerSecond; return this; }
        public Style textColor(int value) { textColor = value; return this; }
        public Style placeholderColor(int value) { placeholderColor = value; return this; }
        public Style caretColor(int value) { caretColor = value; return this; }
        public Style selectionColor(int value) { selectionColor = value; return this; }
        public Style caretGlow(boolean value) { caretGlow = value; return this; }
    }

    private static final class State {
        String text = "";
        long[] characterStarts = new long[0];
        float caret;
        float scroll;
        float focus;
        float[] advances = new float[]{0f};
        String layoutText = "";
        FontObject layoutFont;
        float layoutFontSize;
        float layoutLetterSpacing;
        long blinkStart;
        long lastFrame;
        long lastTouch;
        boolean initialized;
        boolean wasFocused;
    }

    public static Result render(Renderer2D renderer, Object key, String value, String placeholder,
                                boolean focused, boolean selectAll,
                                float x, float y, float width, float height, Style style) {
        Objects.requireNonNull(renderer, "renderer");
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(style, "style");
        String text = value == null ? "" : value;
        String hint = placeholder == null ? "" : placeholder;
        long now = System.currentTimeMillis();
        State state = state(key, now);

        boolean changed = !state.text.equals(text);
        updateCharacters(state, text, now);
        updateLayout(renderer, state, text, style);

        float dt = state.lastFrame == 0L ? 1f / 60f
                : Math.min(0.1f, Math.max(0f, (now - state.lastFrame) / 1000f));
        state.lastFrame = now;

        float textWidth = state.advances[text.length()];
        float contentWidth = Math.max(0f, width - style.paddingLeft - style.paddingRight);
        float caretTarget = textWidth;
        if (!state.initialized) {
            state.caret = caretTarget;
            state.focus = focused ? 1f : 0f;
            state.initialized = true;
        }
        state.caret = damp(state.caret, caretTarget, style.caretSpeed, dt);

        float scrollTarget = focused
                ? Math.max(0f, textWidth + style.caretGap + style.caretWidth - contentWidth)
                : 0f;
        state.scroll = damp(state.scroll, scrollTarget, style.scrollSpeed, dt);
        if (Math.abs(state.scroll - scrollTarget) < 0.01f) state.scroll = scrollTarget;
        state.focus = damp(state.focus, focused ? 1f : 0f, 18f, dt);
        if (changed || (focused && !state.wasFocused)) state.blinkStart = now;
        state.wasFocused = focused;

        float textHeight = Math.max(1f, renderer.measureText(style.font, "Ag", style.fontSize).height);
        float baseline = Float.isNaN(style.baselineOffset)
                ? y + (height + textHeight) * 0.5f - 0.5f
                : y + style.baselineOffset;
        float contentX = x + style.paddingLeft;

        renderer.pushClipRect(contentX, y, contentWidth, height);
        try {
            if (selectAll && !text.isEmpty()) {
                float selectionX = contentX - state.scroll;
                renderer.rect(selectionX - 1.5f, baseline - textHeight * 0.78f - 1.25f,
                        textWidth + 2f, Math.min(height, textHeight + 2f), 2f, style.selectionColor);
            }

            if (text.isEmpty()) {
                if (!focused && !hint.isEmpty()) {
                    renderer.text(style.font, contentX, baseline, style.fontSize, hint,
                            style.placeholderColor, style.letterSpacing);
                }
            } else {
                for (int i = 0; i < text.length(); i++) {
                    String glyph = text.substring(i, i + 1);
                    float advance = state.advances[i];
                    float progress = state.characterStarts[i] == 0L || style.enterDurationMs <= 0f
                            ? 1f : clamp01((now - state.characterStarts[i]) / style.enterDurationMs);
                    float eased = cubicOut(progress);
                    renderer.text(style.font, contentX + advance - state.scroll,
                            baseline + style.enterYOffset * (1f - eased), style.fontSize, glyph,
                            multiplyAlpha(style.textColor, eased), style.letterSpacing);
                }
            }

            if (state.focus > 0.002f) {
                float phase = (now - state.blinkStart) / 1050f * (float) (Math.PI * 2.0);
                float pulse = 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.cos(phase));
                float caretAlpha = state.focus * pulse;
                float caretX = contentX + state.caret - state.scroll + style.caretGap + 1;
                float caretY = baseline - style.caretHeight * 0.9f;
                if (style.caretGlow) {
                    renderer.rect(caretX - 0.65f, caretY - 0.65f,
                            style.caretWidth + 1.3f, style.caretHeight + 1.3f,
                            Math.max(0.5f, style.caretWidth), multiplyAlpha(style.caretColor, caretAlpha * 0.18f));
                }
                renderer.rect(caretX, caretY, style.caretWidth, style.caretHeight,
                        Math.max(0.45f, style.caretWidth * 0.5f),
                        multiplyAlpha(style.caretColor, caretAlpha));
            }
        } finally {
            renderer.popClipRect();
        }

        return new Result(textWidth, contentX + state.caret - state.scroll, state.scroll);
    }

    public static void reset(Object key) {
        if (key != null) STATES.remove(key);
    }

    private static State state(Object key, long now) {
        State state = STATES.computeIfAbsent(key, ignored -> new State());
        state.lastTouch = now;
        if (now - lastPrune > 4_000L) {
            lastPrune = now;
            STATES.entrySet().removeIf(entry -> now - entry.getValue().lastTouch > PRUNE_AFTER_MS);
        }
        return state;
    }

    private static void updateCharacters(State state, String text, long now) {
        if (state.text.equals(text)) return;
        if (!state.initialized && state.text.isEmpty()) {
            state.text = text;
            state.characterStarts = new long[text.length()];
            return;
        }

        int prefix = commonPrefix(state.text, text);
        long[] starts = new long[text.length()];
        int copy = Math.min(prefix, state.characterStarts.length);
        if (copy > 0) System.arraycopy(state.characterStarts, 0, starts, 0, copy);
        Arrays.fill(starts, prefix, starts.length, now);
        state.text = text;
        state.characterStarts = starts;
    }

    private static void updateLayout(Renderer2D renderer, State state, String text, Style style) {
        boolean sameStyle = style.font.equals(state.layoutFont)
                && Float.compare(style.fontSize, state.layoutFontSize) == 0
                && Float.compare(style.letterSpacing, state.layoutLetterSpacing) == 0;
        if (sameStyle && state.layoutText.equals(text)) return;

        float[] advances = new float[text.length() + 1];
        for (int i = 1; i <= text.length(); i++) {
            advances[i] = renderer.measureText(style.font, text.substring(0, i),
                    style.fontSize, style.letterSpacing).width;
        }
        state.advances = advances;
        state.layoutText = text;
        state.layoutFont = style.font;
        state.layoutFontSize = style.fontSize;
        state.layoutLetterSpacing = style.letterSpacing;
    }

    private static int commonPrefix(String first, String second) {
        int limit = Math.min(first.length(), second.length());
        int i = 0;
        while (i < limit && first.charAt(i) == second.charAt(i)) i++;
        return i;
    }

    private static float damp(float current, float target, float speed, float dt) {
        if (speed <= 0f) return target;
        return current + (target - current) * (1f - (float) Math.exp(-speed * dt));
    }

    private static float cubicOut(float value) {
        float inverse = 1f - clamp01(value);
        return 1f - inverse * inverse * inverse;
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    private static int alpha(int color) {
        return color >>> 24;
    }

    private static int multiplyAlpha(int color, float multiplier) {
        int resultAlpha = Math.round(alpha(color) * clamp01(multiplier));
        return (resultAlpha << 24) | (color & 0x00FFFFFF);
    }

}
