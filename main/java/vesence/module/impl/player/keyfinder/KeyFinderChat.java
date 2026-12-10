package vesence.module.impl.player.keyfinder;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** Chat feedback equivalent for the donor's KeyFinder status messages. */
public final class KeyFinderChat {
    private KeyFinderChat() { }

    public static void info(String message) {
        send(message, Formatting.GRAY);
    }

    public static void success(String message) {
        send(message, Formatting.GREEN);
    }

    public static void error(String message) {
        send(message, Formatting.RED);
    }

    private static void send(String message, Formatting formatting) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.inGameHud != null) {
            client.inGameHud.getChatHud().addMessage(Text.literal(message).formatted(formatting));
        }
    }
}
