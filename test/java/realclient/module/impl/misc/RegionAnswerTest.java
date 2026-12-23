package realclient.module.impl.misc;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class RegionAnswerTest {
    private static RegionAnswer read(String... lines) {
        RegionAnswer answer = new RegionAnswer();
        for (String line : lines) answer.accept(line);
        return answer;
    }

    @Test
    void readsEnglishWorldGuardInfo() {
        RegionAnswer answer = read("Region: xata (type=cuboid, priority=0)", "Flags: pvp: deny",
                "Owners: Tranzure820", "Members: friend_1", "Bounds: (110, -64, -20) -> (90, 319, -40)");
        assertEquals("xata", answer.name);
        assertArrayEquals(new int[]{90, -64, -40, 110, 319, -20}, answer.bounds);
        assertTrue(answer.isOwner("tranzure820"));
        assertTrue(answer.isOwner("friend_1"));
        assertFalse(answer.isOwner("friend"));
        assertTrue(answer.contains(100, 70, -30));
        assertFalse(answer.contains(111, 70, -30));
    }

    @Test
    void readsRussianInfoWithDecorations() {
        RegionAnswer answer = read("§8=========== §7Информация о регионе §8===========",
                "§7 | §fРегион: §aдом_1", "Владельцы: Steve", "Границы: (0, 0, 0) -> (15, 255, 15)");
        assertEquals("дом_1", answer.name);
        assertTrue(answer.contains(8, 64, 8));
        assertFalse(answer.isOwner("Alex"));
    }

    @Test
    void playerChatIsNotARegion() {
        RegionAnswer answer = new RegionAnswer();
        assertFalse(answer.accept("▣ ꔖ ggtty1 » продам регион: xata (0, 0, 0) -> (900, 255, 900)"));
        assertFalse(answer.accept("<Steve> Region: fake (0,0,0) -> (5,5,5)"));
        assertFalse(answer.accept("Регион с таким именем уже существует, выберите другое."));
        assertNull(answer.bounds);
        assertEquals("", answer.name);
    }

    @Test
    void severalRegionsAndNoRegion() {
        RegionAnswer several = read("Several regions affect your position (please pick one): spawn, market, __global__");
        assertEquals(List.of("spawn", "market"), several.several);
        assertTrue(read("You're not in a region; no region ID specified.").none);
        assertTrue(read("Вы не в регионе").none);
    }
}
