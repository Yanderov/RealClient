package vesence.utils.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/**
 * Word Bypass coverage: Russian and English roots, case, leet-speak, homoglyphs,
 * separators inside words, spaced letters, repeated letters, punctuation handling,
 * idempotence, and clean-text false-positive guards.
 */
class WordBypassTest {
    @Test
    void plainRussianAndEnglish() {
        assertEquals("это сука1", WordBypass.bypass("это сука"));
        assertEquals("СУКА1", WordBypass.bypass("СУКА"));
        assertEquals("fuck1 you", WordBypass.bypass("fuck you"));
        assertEquals("SHIT1 happens", WordBypass.bypass("SHIT happens"));
        assertEquals("доебался1", WordBypass.bypass("доебался"));
    }

    @Test
    void leetSpeakDecoded() {
        assertEquals("sh!t1 happens", WordBypass.bypass("sh!t happens"));
        assertEquals("b!tch1", WordBypass.bypass("b!tch"));
        assertEquals("@ss1", WordBypass.bypass("@ss"));
    }

    @Test
    void homoglyphsFoldedBothWays() {
        // Cyrillic у (U+0443) inside an English word.
        assertEquals("fуck1", WordBypass.bypass("fуck"));
        // Latin x inside a Russian word.
        assertEquals("xуй1", WordBypass.bypass("xуй"));
    }

    @Test
    void separatorsInsideWords() {
        assertEquals("f.u.c.k1 you", WordBypass.bypass("f.u.c.k you"));
        assertEquals("ху_й1", WordBypass.bypass("ху_й"));
        assertEquals("s-h-i-t1", WordBypass.bypass("s-h-i-t"));
    }

    @Test
    void spacedSingleLetters() {
        assertEquals("f u c k1", WordBypass.bypass("f u c k"));
        assertEquals("х у й1", WordBypass.bypass("х у й"));
        assertEquals("i am a cat", WordBypass.bypass("i am a cat"));
    }

    @Test
    void repeatedLettersCollapsed() {
        assertEquals("хуууй1", WordBypass.bypass("хуууй"));
        assertEquals("fuuuck1", WordBypass.bypass("fuuuck"));
    }

    @Test
    void punctuationPreservedAndDigitInsertedBeforeIt() {
        assertEquals("fuck1!", WordBypass.bypass("fuck!"));
        assertEquals("хуй1,", WordBypass.bypass("хуй,"));
        assertEquals("(shit1)", WordBypass.bypass("(shit)"));
    }

    @Test
    void multipleProfanitiesInOneMessage() {
        assertEquals("fuck1 this shit1", WordBypass.bypass("fuck this shit"));
        assertEquals("сука1 и пидор1", WordBypass.bypass("сука и пидор"));
    }

    @Test
    void cleanTextUnchanged() {
        assertEquals("hello world", WordBypass.bypass("hello world"));
        assertEquals("class assembly pass", WordBypass.bypass("class assembly pass"));
        assertEquals("titanic", WordBypass.bypass("titanic"));
        assertEquals("привет мир", WordBypass.bypass("привет мир"));
        assertEquals("хутор", WordBypass.bypass("хутор"));
        assertEquals("This is fine", WordBypass.bypass("This is fine"));
    }

    @Test
    void idempotent() {
        String once = WordBypass.bypass("fuck");
        assertEquals("fuck1", once);
        assertEquals(once, WordBypass.bypass(once));
        assertEquals("сука1", WordBypass.bypass(WordBypass.bypass("сука")));
    }

    @Test
    void nullAndEmpty() {
        assertNull(WordBypass.bypass(null));
        assertEquals("", WordBypass.bypass(""));
        assertEquals("  ", WordBypass.bypass("  "));
    }
}
