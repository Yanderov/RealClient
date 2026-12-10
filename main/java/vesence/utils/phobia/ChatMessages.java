package vesence.utils.phobia;

import vesence.utils.chat.ClientChat;

/** Сообщения портированных модулей Phobia в чат клиента. */
public final class ChatMessages {
    private ChatMessages() {
    }

    public static void info(String message) {
        ClientChat.info("Phobia", message);
    }

    public static void error(String message) {
        ClientChat.error("Phobia", message);
    }

    public static void info(String source, String message) {
        ClientChat.info(source, message);
    }

    public static void error(String source, String message) {
        ClientChat.error(source, message);
    }
}
