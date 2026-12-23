package realclient.utils.commands;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.packet.c2s.play.ChatMessageC2SPacket;
import net.minecraft.text.Text;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.utils.chat.ClientChat;

@Environment(EnvType.CLIENT)
public final class CommandHandler {
    private static final CommandHandler INSTANCE = new CommandHandler();
    private boolean initialized = false;

    private CommandHandler() {}

    public static CommandHandler getInstance() {
        return INSTANCE;
    }

    public void initialize() {
        if (!initialized) {
            initialized = true;
        }
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (event.isSend() && event.getPacket() instanceof ChatMessageC2SPacket packet) {
            String message = packet.chatMessage();
            if (message != null && !message.isEmpty()) {
                CommandManager commandManager = CommandManager.getInstance();
                if (commandManager.handleMessage(message)) {
                    event.cancel();
                } else if (message.trim().startsWith(".")) {
                    event.cancel();
                    String entered = message.trim().split("\\s+", 2)[0];
                    ClientChat.error("Commands", Text.empty()
                            .append(ClientChat.muted("Unknown command "))
                            .append(ClientChat.theme(entered))
                            .append(ClientChat.muted(". Check the spelling or suggestions.")));
                }
            }
        }
    }
}
