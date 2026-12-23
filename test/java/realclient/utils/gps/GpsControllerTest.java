package realclient.utils.gps;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class GpsControllerTest {
    @Test
    void cardinalDirections() {
        assertEquals(0.0F, GpsController.bearing(0, 100), 0.01F);     // +Z = south = yaw 0
        assertEquals(90.0F, GpsController.bearing(-100, 0), 0.01F);   // -X = west = yaw 90
        assertEquals(-90.0F, GpsController.bearing(100, 0), 0.01F);   // +X = east = yaw -90
        assertEquals(180.0F, Math.abs(GpsController.bearing(0, -100)), 0.01F); // -Z = north
    }

    @Test
    void relativeToView() {
        // looking south (yaw 0), target to the east (+X) -> on the left (yaw decreases to the left)
        assertEquals(-90.0F, GpsController.relative(100, 0, 0.0F), 0.01F);
        // looking west (yaw 90), target west -> straight ahead
        assertEquals(0.0F, GpsController.relative(-1500, 0, 90.0F), 0.01F);
        // negative coordinates: player at 0,0, target (1500, -2300)
        float rel = GpsController.relative(1500, -2300, 180.0F); // looking north
        assertEquals(33.11F, rel, 0.05F); // north-east while facing north -> to the right
    }
}
