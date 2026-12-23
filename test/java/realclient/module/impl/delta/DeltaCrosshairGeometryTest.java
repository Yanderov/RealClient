package realclient.module.impl.delta;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DeltaCrosshairGeometryTest {
    @Test
    void keepsDeltaArmAndOutlineDimensionsExactly() {
        DeltaCrosshairGeometry.Layout layout = DeltaCrosshairGeometry.calculate(100.0F, 50.0F, 2.0F, 2.5F);

        assertRect(layout.right(), 102.0F, 49.5F, 2.5F, 1.0F);
        assertRect(layout.left(), 95.5F, 49.5F, 2.5F, 1.0F);
        assertRect(layout.top(), 99.5F, 45.5F, 1.0F, 2.5F);
        assertRect(layout.bottom(), 99.5F, 52.0F, 1.0F, 2.5F);

        assertRect(layout.rightOutline(), 101.5F, 49.0F, 3.5F, 2.0F);
        assertRect(layout.leftOutline(), 95.0F, 49.0F, 3.5F, 2.0F);
        assertRect(layout.topOutline(), 99.0F, 45.0F, 2.0F, 3.5F);
        assertRect(layout.bottomOutline(), 99.0F, 51.5F, 2.0F, 3.5F);
    }

    private static void assertRect(DeltaCrosshairGeometry.Rect actual,
                                   float x, float y, float width, float height) {
        assertEquals(x, actual.x());
        assertEquals(y, actual.y());
        assertEquals(width, actual.width());
        assertEquals(height, actual.height());
    }
}
