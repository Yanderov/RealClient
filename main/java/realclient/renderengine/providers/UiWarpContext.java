package realclient.renderengine.providers;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public final class UiWarpContext {
    private static boolean active;
    private static float left;
    private static float top;
    private static float width;
    private static float height;
    private static float topScale;
    private static float bottomScale;
    private static float verticalScale;
    private static float offsetY;

    private UiWarpContext() {
    }

    public static void begin(
            float sourceLeft,
            float sourceTop,
            float sourceWidth,
            float sourceHeight,
            float sourceTopScale,
            float sourceBottomScale,
            float sourceVerticalScale,
            float sourceOffsetY) {
        left = sourceLeft;
        top = sourceTop;
        width = Math.max(1.0e-4f, sourceWidth);
        height = Math.max(1.0e-4f, sourceHeight);
        topScale = clamp(sourceTopScale, 0.05f, 1.5f);
        bottomScale = clamp(sourceBottomScale, 0.05f, 1.5f);
        verticalScale = clamp(sourceVerticalScale, 0.05f, 1.5f);
        offsetY = sourceOffsetY;
        active = true;
    }

    public static void end() {
        active = false;
    }

    public static boolean isActive() {
        return active;
    }

    public static float warpX(float sourceX, float sourceY) {
        if (!active) return sourceX;
        float centerX = left + width * 0.5f;
        float scale = widthScaleAt(sourceY);
        return centerX + (sourceX - centerX) * scale;
    }

    public static float warpY(float sourceY) {
        if (!active) return sourceY;
        float normalizedY = (sourceY - top) / height;
        float targetBottom = top + height + offsetY;
        return targetBottom - height * verticalScale
                + normalizedY * height * verticalScale;
    }

    public static float inverseX(float targetX, float targetY) {
        if (!active) return targetX;
        float sourceY = inverseY(targetY);
        float centerX = left + width * 0.5f;
        return centerX + (targetX - centerX)
                / Math.max(1.0e-4f, widthScaleAt(sourceY));
    }

    public static float inverseY(float targetY) {
        if (!active) return targetY;
        float targetBottom = top + height + offsetY;
        float targetTop = targetBottom - height * verticalScale;
        return top + (targetY - targetTop) / verticalScale;
    }

    public static float getLeft() {
        return left;
    }

    public static float getTop() {
        return top;
    }

    public static float getWidth() {
        return width;
    }

    public static float getHeight() {
        return height;
    }

    public static float getTopScale() {
        return topScale;
    }

    public static float getBottomScale() {
        return bottomScale;
    }

    public static float getVerticalScale() {
        return verticalScale;
    }

    public static float getOffsetY() {
        return offsetY;
    }

    private static float widthScaleAt(float sourceY) {
        float normalizedY = clamp((sourceY - top) / height, 0f, 1f);
        return topScale + (bottomScale - topScale) * normalizedY;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
