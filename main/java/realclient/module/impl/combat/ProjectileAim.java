package realclient.module.impl.combat;

/**
 * Arrow / trident ballistics of vanilla: every tick the projectile moves by its velocity, then the velocity
 * is multiplied by 0.99 and gravity 0.05 is subtracted from the vertical part.
 */
public final class ProjectileAim {
    private static final double DRAG = 0.99;
    private static final double GRAVITY = 0.05;
    private static final int MAX_TICKS = 200;

    private ProjectileAim() {
    }

    /** @param pitch Minecraft pitch (negative is up), @param ticks flight time in ticks */
    public record Shot(float pitch, double ticks) {
    }

    /** Height and flight time at horizontal distance {@code distance}, or null when it is never reached. */
    static double[] fly(double speed, double elevation, double distance) {
        double vx = speed * Math.cos(elevation);
        double vy = speed * Math.sin(elevation);
        double x = 0.0;
        double y = 0.0;
        for (int tick = 0; tick < MAX_TICKS; tick++) {
            double nextX = x + vx;
            double nextY = y + vy;
            if (nextX >= distance) {
                double part = vx <= 1.0E-9 ? 0.0 : (distance - x) / vx;
                return new double[]{y + vy * part, tick + part};
            }
            x = nextX;
            y = nextY;
            vx *= DRAG;
            vy = vy * DRAG - GRAVITY;
        }
        return null;
    }

    /** Lowest arc that passes through the point {@code distance} away horizontally and {@code height} above. */
    public static Shot solve(double speed, double distance, double height) {
        if (speed <= 0.0 || distance < 0.05) return null;
        double low = Math.atan2(height, distance) - 0.01;
        double high = Math.toRadians(45.0);
        if (low >= high) high = Math.toRadians(85.0);
        double[] top = fly(speed, high, distance);
        if (top == null || top[0] < height) return null; // out of range
        for (int i = 0; i < 28; i++) {
            double middle = (low + high) * 0.5;
            double[] at = fly(speed, middle, distance);
            if (at == null || at[0] < height) low = middle;
            else high = middle;
        }
        double[] result = fly(speed, high, distance);
        return result == null ? null : new Shot((float) -Math.toDegrees(high), result[1]);
    }

    /** How far velocity inherited from the shooter carries the projectile in {@code ticks} ticks. */
    public static double inheritedTravel(double ticks) {
        return (1.0 - Math.pow(DRAG, ticks)) / (1.0 - DRAG);
    }
}
