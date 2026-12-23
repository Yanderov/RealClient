package realclient.utils.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * WordBypass must append "1" only inside profane words - never to clean words,
 * including clean words that merely contain soft root substrings
 * ("неба" contains "еба", "команда" contains "манд", "когда-нибудь" contains "ебу").
 */
class WordBypassTest {

    @Test
    void cleanMessagesAreUntouched() {
        assertEquals("hello world", WordBypass.bypass("hello world"));
        assertEquals("good morning everyone", WordBypass.bypass("good morning everyone"));
        assertEquals("this is a test", WordBypass.bypass("this is a test"));
        assertEquals("normal message here", WordBypass.bypass("normal message here"));
        assertEquals("class assembly", WordBypass.bypass("class assembly"));
        assertEquals("молодец хорошо", WordBypass.bypass("молодец хорошо"));
        assertEquals("продам меч дорого", WordBypass.bypass("продам меч дорого"));
    }

    @Test
    void cleanWordsContainingShortRootsAreUntouched() {
        assertEquals("неба больше нет", WordBypass.bypass("неба больше нет"));
        assertEquals("команда готова", WordBypass.bypass("команда готова"));
        assertEquals("когда-нибудь придём", WordBypass.bypass("когда-нибудь придём"));
        assertEquals("ребята надо ехать", WordBypass.bypass("ребята надо ехать"));
    }

    @Test
    void profaneWordsGetBypassDigit() {
        assertEquals("fuck1 you", WordBypass.bypass("fuck you"));
        assertEquals("shit1 happens", WordBypass.bypass("shit happens"));
        assertEquals("сука1 всё", WordBypass.bypass("сука всё"));
        assertEquals("заебись1", WordBypass.bypass("заебись"));
        assertEquals("ебать1 ты", WordBypass.bypass("ебать ты"));
    }

    @Test
    void bypassIsIdempotentAndPreservesPunctuation() {
        assertEquals("fuck1!", WordBypass.bypass("fuck1!"));
        assertEquals("fuck1,", WordBypass.bypass("fuck,"));
        assertEquals("", WordBypass.bypass(""));
    }

    @Test
    void spacedProfanityStillCaught() {
        assertEquals("f u c k1", WordBypass.bypass("f u c k"));
    }
}
