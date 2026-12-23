package realclient.module.impl.misc;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * Chat Helper must never process dot-prefixed client commands: detection happens
 * before any affix/Word Bypass processing, in both the module and the chat mixin.
 */
class ChatHelperCommandGuardTest {
    @Test
    void applyAffixesSkipsDotAndSlashCommands() throws Exception {
        String source = Files.readString(Path.of("main/java/realclient/module/impl/misc/ChatHelper.java"));
        assertTrue(source.contains("trimmed.startsWith(\".\")"), "ChatHelper must skip dot commands");
        assertTrue(source.contains("trimmed.startsWith(\"/\")"), "ChatHelper must skip slash commands");
        assertTrue(source.contains("WordBypass.bypass(message)"), "Word Bypass must go through the shared library");
    }

    @Test
    void chatScreenMixinDetectsCommandsBeforeAffixes() throws Exception {
        String source = Files.readString(Path.of("main/java/realclient/mixin/ChatScreenMixin.java"));
        assertTrue(source.contains("message.trim().startsWith(\".\")"),
                "ChatScreenMixin must detect dot commands before ChatHelper processing");
    }
}
