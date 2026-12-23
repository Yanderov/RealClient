package realclient.bots;

/** Implemented by ClientConnection through a mixin: the bot session that owns the connection, if any. */
public interface BotConnectionHolder {
    BotSession realclient$bot();

    void realclient$setBot(BotSession session);
}
