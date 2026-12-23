package realclient.module.impl.misc;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;

/** Coordinate parsing of real ReallyWorld / Zenith-style event announcements. */
class EventHelperParseTest {
    private static int[] parse(String text) throws Exception {
        Method m = EventHelper.class.getDeclaredMethod("parseCoordinates", String.class);
        m.setAccessible(true);
        return (int[]) m.invoke(null, text);
    }

    @Test
    void twoNumbersAreXAndZ() throws Exception {
        // "Таинственная бочка » Координаты: -2448 152" (from the user's log)
        assertArrayEquals(new int[]{-2448, 80, 152}, parse("координаты: -2448 152"));
    }

    @Test
    void threeNumbersAreStillXZOnly() throws Exception {
        // ReallyWorld never sends Y: a bare run is always X/Z, never XYZ.
        assertArrayEquals(new int[]{100, 80, 70}, parse("Координаты: 100 70 -200"));
    }

    @Test
    void countdownNumberIsNotTakenAsZ() throws Exception {
        assertArrayEquals(new int[]{-2448, 80, 152}, parse("координаты: -2448 152, 5 мин"));
        assertArrayEquals(new int[]{-2448, 80, 152}, parse("координаты: -2448 152 через 5 мин"));
    }

    @Test
    void axisLabels() throws Exception {
        assertArrayEquals(new int[]{-2206, -58, 292}, parse("X: -2206 Y: -58 Z: 292"));
    }

    @Test
    void colourCodesAreRemovedBeforeParsing() throws Exception {
        String line = EventHelper.plain("§6Таинственная §6бочка §8» §fКоординаты: §2-3656 §2-2992");
        assertEquals("Таинственная бочка » Координаты: -3656 -2992", line);
        assertArrayEquals(new int[]{-3656, 80, -2992}, parse(line.toLowerCase(java.util.Locale.ROOT)));
    }

    @Test
    void bracketSemicolonXZ() throws Exception {
        // "Аирдроп » Координаты: [-1721; -347]" (from the user's chat log)
        assertArrayEquals(new int[]{-1721, 80, -347}, parse("координаты: [-1721; -347]"));
        assertArrayEquals(new int[]{-1721, 80, -347}, parse("координаты: [-1721,-347]"));
    }

    @Test
    void axisLabelsXZOnly() throws Exception {
        assertArrayEquals(new int[]{-1731, 80, -347}, parse("x: -1731 z: -347"));
    }

    @Test
    void noNumbers() throws Exception {
        assertNull(parse("координаты скоро"));
    }
}
