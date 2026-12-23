package realclient.module.impl.visuals;

public final class HudAnchorMath {

    private HudAnchorMath() {
    }

    public enum Alignment {
        NONE(0.0f),
        START(0.0f),
        CENTER(0.5f),
        END(1.0f);

        private final float elementFactor;

        Alignment(float elementFactor) {
            this.elementFactor = elementFactor;
        }

        public float elementFactor() {
            return elementFactor;
        }

        public static Alignment fromConfig(String value) {
            if (value == null) return NONE;
            try {
                return Alignment.valueOf(value);
            } catch (IllegalArgumentException ignored) {
                return NONE;
            }
        }
    }

    public static float anchoredPosition(float screenSize, float elementSize,
                                         float screenFraction, float screenOffset,
                                         Alignment alignment) {
        float safeScreen = finiteOr(screenSize, 0.0f);
        float safeSize = Math.max(0.0f, finiteOr(elementSize, 0.0f));
        float safeFraction = clamp(finiteOr(screenFraction, 0.0f), 0.0f, 1.0f);
        float safeOffset = finiteOr(screenOffset, 0.0f);
        Alignment safeAlignment = alignment == null ? Alignment.NONE : alignment;

        float position = safeScreen * safeFraction + safeOffset
                - safeSize * safeAlignment.elementFactor();
        return clamp(position, 0.0f, Math.max(0.0f, safeScreen - safeSize));
    }

    public static Alignment alignmentForScreenZone(float visualCenter, float screenSize) {
        if (!Float.isFinite(visualCenter) || !Float.isFinite(screenSize) || screenSize <= 0.0f) {
            return Alignment.START;
        }
        if (visualCenter < screenSize / 3.0f) return Alignment.START;
        if (visualCenter > screenSize * 2.0f / 3.0f) return Alignment.END;
        return Alignment.CENTER;
    }

    private static float finiteOr(float value, float fallback) {
        return Float.isFinite(value) ? value : fallback;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(value, max));
    }
}
