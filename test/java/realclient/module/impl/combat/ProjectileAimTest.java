package realclient.module.impl.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ProjectileAimTest {
    @Test
    void solutionPassesThroughTheTarget() {
        for (double distance : new double[]{5, 20, 45}) {
            for (double height : new double[]{-8, 0, 6}) {
                ProjectileAim.Shot shot = ProjectileAim.solve(3.0, distance, height);
                double[] at = ProjectileAim.fly(3.0, Math.toRadians(-shot.pitch()), distance);
                assertEquals(height, at[0], 0.02, "distance " + distance + " height " + height);
                assertTrue(shot.ticks() > 0);
            }
        }
    }

    @Test
    void outOfRangeHasNoSolution() {
        assertNull(ProjectileAim.solve(1.0, 120.0, 0.0));
    }
}
