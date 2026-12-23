package realclient.utils.lang;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class LangTransliterationTest {
    @Test
    void unknownWordsStayReadable() {
        // No transliteration gibberish: unknown words pass through unchanged.
        assertEquals("фывапрог тест", Lang.tr("фывапрог тест"));
    }

    @Test
    void compositeLabelsTranslateWordByWord() {
        // HUD progress-bar labels are composites, not dictionary keys.
        assertEquals("Armor: 0", Lang.tr("Броня: 0"));
        assertEquals("Health: 20 of 20", Lang.tr("Здоровье: 20 из 20"));
        assertEquals("Saturation: 0.0", Lang.tr("Сытость: 0.0"));
        assertEquals("Hunger: 16/20", Lang.tr("Голод: 16/20"));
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
