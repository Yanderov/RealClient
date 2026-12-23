package realclient.module.impl.combat.newreleon.aura;

/**
 * Aura "Target follow" movement: W walks to the target, S walks away from it and A/D circle around it.
 * The direction is taken from the player to the target. It used to be the target's own yaw, so W
 * walked away from an enemy that was looking at the player.
 */
public final class NEWTargetFollow {
    private NEWTargetFollow() {
    }

    /** Yaw (Minecraft convention) of the wanted walking direction. dx/dz go from the player to the target. */
    public static float heading(double dx, double dz, float forwardAxis, float leftAxis) {
        float bearing = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
        return bearing - (float) Math.toDegrees(Math.atan2(leftAxis, forwardAxis));
    }

    /** Movement keys {forward, back, left, right} that walk along {@code heading} while moving with {@code moveYaw}. */
    public static boolean[] keys(float heading, float moveYaw) {
        float diff = wrap(heading - moveYaw);
        int sector = Math.round(diff / 45.0F);
        boolean forward = sector >= -1 && sector <= 1;
        boolean back = sector >= 3 || sector <= -3;
        boolean left = sector <= -1 && sector >= -3;
        boolean right = sector >= 1 && sector <= 3;
        return new boolean[]{forward, back, left, right};
    }

    static float wrap(float degrees) {
        float wrapped = degrees % 360.0F;
        if (wrapped >= 180.0F) wrapped -= 360.0F;
        if (wrapped < -180.0F) wrapped += 360.0F;
        return wrapped;
    }
}
