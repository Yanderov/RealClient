package vesence.utils.lang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class LangTransliterationTest {
    @Test
    void unknownCyrillicNeverReachesTheGui() {
        // A label with no dictionary entry is transliterated, never drawn in Cyrillic.
        String out = Lang.tr("фывапрог тест");
        assertEquals("fyvaprog test", out);
        assertFalse(out.chars().anyMatch(c -> c >= 0x0400 && c <= 0x04FF));
    }

    @Test
    void knownLabelUsesDictionary() {
        assertEquals("Your new name", Lang.tr("Ваше новое имя"));
    }

    @Test
    void englishPassesThrough() {
        assertEquals("Open menu", Lang.tr("Open menu"));
    }
}
