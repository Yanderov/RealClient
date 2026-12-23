package realclient.module.impl.delta;

/** Exact, renderer-independent rectangle geometry used by Delta's crosshair. */
final class DeltaCrosshairGeometry {
    private DeltaCrosshairGeometry() {
    }

    static Layout calculate(float centerX, float centerY, float gap, float length) {
        return new Layout(
                new Rect(centerX + gap, centerY - 0.5F, length, 1.0F),
                new Rect(centerX - gap - length, centerY - 0.5F, length, 1.0F),
                new Rect(centerX - 0.5F, centerY - gap - length, 1.0F, length),
                new Rect(centerX - 0.5F, centerY + gap, 1.0F, length),
                new Rect((centerX + gap) - 0.5F, (centerY - 0.5F) - 0.5F, length + 1.0F, 2.0F),
                new Rect(((centerX - gap) - length) - 0.5F, (centerY - 0.5F) - 0.5F, length + 1.0F, 2.0F),
                new Rect((centerX - 0.5F) - 0.5F, ((centerY - gap) - length) - 0.5F, 2.0F, length + 1.0F),
                new Rect((centerX - 0.5F) - 0.5F, (centerY + gap) - 0.5F, 2.0F, length + 1.0F));
    }

    record Rect(float x, float y, float width, float height) {
    }

    record Layout(Rect right, Rect left, Rect top, Rect bottom,
                  Rect rightOutline, Rect leftOutline, Rect topOutline, Rect bottomOutline) {
    }
}
