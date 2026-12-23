package realclient.utils.silentrot;

import realclient.utils.chat.ClientChat;

/** Сообщения портированных модулей Silent в чат клиента. */
public final class ChatMessages {
    private ChatMessages() {
    }

    public static void info(String message) {
        ClientChat.info("Silent", message);
    }

    public static void error(String message) {
        ClientChat.error("Silent", message);
    }

    public static void info(String source, String message) {
        ClientChat.info(source, message);
    }

    public static void error(String source, String message) {
        ClientChat.error(source, message);
    }
}
