package realclient.module.impl.combat.newreleon.aura;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class NEWTargetFollowTest {
    private static final boolean[] FORWARD = {true, false, false, false};
    private static final boolean[] BACK = {false, true, false, false};
    private static final boolean[] LEFT = {false, false, true, false};
    private static final boolean[] RIGHT = {false, false, false, true};

    @Test
    void headingPointsFromPlayerToTarget() {
        // Minecraft yaw: 0 = south (+Z), 90 = west (-X), 180 = north (-Z), -90 = east (+X)
        assertEquals(0.0F, NEWTargetFollow.wrap(NEWTargetFollow.heading(0, 5, 1, 0)), 1.0E-3F);
        assertEquals(90.0F, NEWTargetFollow.wrap(NEWTargetFollow.heading(-5, 0, 1, 0)), 1.0E-3F);
        assertEquals(-180.0F, Math.abs(NEWTargetFollow.wrap(NEWTargetFollow.heading(0, -5, 1, 0))) * -1.0F, 1.0E-3F);
        assertEquals(-90.0F, NEWTargetFollow.wrap(NEWTargetFollow.heading(5, 0, 1, 0)), 1.0E-3F);
    }

    @Test
    void forwardWalksIntoTheTargetWhateverWayTheTargetLooks() {
        // Target 4 blocks east, the aura yaw already looks at it (east = -90). Its own yaw does not matter anymore.
        float moveYaw = -90.0F;
        assertArrayEquals(FORWARD, NEWTargetFollow.keys(NEWTargetFollow.heading(4, 0, 1, 0), moveYaw));
        assertArrayEquals(BACK, NEWTargetFollow.keys(NEWTargetFollow.heading(4, 0, -1, 0), moveYaw));
        // Strafing circles around it: left is a negative yaw turn, right a positive one.
        assertArrayEquals(LEFT, NEWTargetFollow.keys(NEWTargetFollow.heading(4, 0, 0, 1), moveYaw));
        assertArrayEquals(RIGHT, NEWTargetFollow.keys(NEWTargetFollow.heading(4, 0, 0, -1), moveYaw));
    }

    @Test
    void keysFollowTheTargetWhenTheSilentYawLagsBehind() {
        // Target to the south, rotation still 90 degrees off (looking east): W must turn into "right".
        assertArrayEquals(RIGHT, NEWTargetFollow.keys(NEWTargetFollow.heading(0, 4, 1, 0), -90.0F));
        // Yaw unwrapped past several turns still maps correctly.
        assertArrayEquals(FORWARD, NEWTargetFollow.keys(NEWTargetFollow.heading(0, 4, 1, 0), 720.0F));
    }
}
