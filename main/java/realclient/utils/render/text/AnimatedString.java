package realclient.utils.render.text;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.ColorUtil;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

@Environment(EnvType.CLIENT)
public final class AnimatedString {
    private static final long TRANSITION_DURATION_MS = 240L;
    private static final long PRUNE_AFTER_MS = 15_000L;
    private static final float COLOR_RESPONSE = 16.0f;
    private static final Map<Object, State> STATES = new HashMap<>();
    private static long lastPrune;

    private AnimatedString() {
    }

    private static final class State {
        String previousText = "";
        String currentText = "";
        int previousColor;
        int animatedColor;
        long transitionStart;
        long lastUpdate;
        long lastTouch;
        boolean initialized;
        boolean transitioning;
    }

    public static float draw(Renderer2D renderer, FontObject font, Object key,
                             String text, float x, float y, float size, int color,
                             float layerX, float layerY, float layerWidth, float layerHeight,
                             float maximumBlur) {
        return draw(renderer, font, key, text, x, y, size, color,
                layerX, layerY, layerWidth, layerHeight, maximumBlur, "l");
    }

    public static float draw(Renderer2D renderer, FontObject font, Object key,
                             String text, float x, float y, float size, int color,
                             float layerX, float layerY, float layerWidth, float layerHeight,
                             float maximumBlur, String alignKey) {
        String requestedText = text == null ? "" : text;
        String alignment = alignKey == null ? "l" : alignKey;
        Object stateKey = key == null ? AnimatedString.class : key;
        long now = System.currentTimeMillis();
        State state = STATES.computeIfAbsent(stateKey, ignored -> new State());
        state.lastTouch = now;
        maybePrune(now);

        if (!state.initialized) {
            state.currentText = requestedText;
            state.previousText = requestedText;
            state.previousColor = color;
            state.animatedColor = color;
            state.lastUpdate = now;
            state.initialized = true;
        } else {
            updateColor(state, color, now);
            if (!Objects.equals(state.currentText, requestedText)) {
                state.previousText = state.currentText;
                state.previousColor = state.animatedColor;
                state.currentText = requestedText;
                state.transitionStart = now;
                state.transitioning = true;
            }
        }

        float targetWidth = renderer.measureText(font, requestedText, size).width;
        if (!state.transitioning) {
            if (!state.currentText.isEmpty()) {
                renderer.text(font, x, y, size, state.currentText, state.animatedColor, alignment);
            }
            return targetWidth;
        }

        float linearProgress = clamp01((now - state.transitionStart) / (float) TRANSITION_DURATION_MS);
        float progress = smootherStep(linearProgress);
        int transitionColor = ColorUtil.overCol(state.previousColor, state.animatedColor, progress);
        float blur = Math.max(0.0f, maximumBlur);

        if (!state.previousText.isEmpty() && progress < 0.998f) {
            renderer.drawBlurredLayer(layerX, layerY, layerWidth, layerHeight,
                    blur * progress, 1.0f - progress,
                    () -> renderer.text(font, x, y, size, state.previousText, transitionColor, alignment));
        }
        if (!state.currentText.isEmpty() && progress > 0.002f) {
            renderer.drawBlurredLayer(layerX, layerY, layerWidth, layerHeight,
                    blur * (1.0f - progress), progress,
                    () -> renderer.text(font, x, y, size, state.currentText, transitionColor, alignment));
        }

        if (linearProgress >= 1.0f) {
            state.previousText = state.currentText;
            state.previousColor = state.animatedColor;
            state.transitioning = false;
        }
        return targetWidth;
    }

    public static void reset(Object key) {
        if (key != null) STATES.remove(key);
    }

    public static void clear() {
        STATES.clear();
    }

    private static void updateColor(State state, int targetColor, long now) {
        long elapsed = Math.max(0L, Math.min(100L, now - state.lastUpdate));
        state.lastUpdate = now;
        if (state.animatedColor == targetColor || elapsed == 0L) return;
        float amount = 1.0f - (float) Math.exp(-COLOR_RESPONSE * elapsed / 1000.0f);
        state.animatedColor = ColorUtil.overCol(state.animatedColor, targetColor, amount);
    }

    private static void maybePrune(long now) {
        if (now - lastPrune < 4_000L) return;
        lastPrune = now;
        STATES.entrySet().removeIf(entry -> now - entry.getValue().lastTouch > PRUNE_AFTER_MS);
    }

    private static float clamp01(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    private static float smootherStep(float value) {
        float t = clamp01(value);
        return t * t * t * (t * (t * 6.0f - 15.0f) + 10.0f);
    }
}
