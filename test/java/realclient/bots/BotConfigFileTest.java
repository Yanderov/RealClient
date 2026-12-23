package realclient.bots;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Per-bot config naming: legacy botconfig<N>.json plus bots/<nickname>/botconfig.json. */
class BotConfigFileTest {

    @Test
    void validNames() {
        assertTrue(BotManager.isBotConfigFileName("botconfig1.json"));
        assertTrue(BotManager.isBotConfigFileName("botconfig12.json"));
        assertTrue(BotManager.isBotConfigFileName("bots/Steve/botconfig.json"));
        assertTrue(BotManager.isBotConfigFileName("bots/some_bot-1.2/botconfig.json"));
        assertFalse(BotManager.isBotConfigFileName("botconfig.json"));
        assertFalse(BotManager.isBotConfigFileName("config1.json"));
        assertFalse(BotManager.isBotConfigFileName("bots/Steve/other.json"));
        assertFalse(BotManager.isBotConfigFileName("../botconfig1.json"));
        assertFalse(BotManager.isBotConfigFileName(null));
    }
}
