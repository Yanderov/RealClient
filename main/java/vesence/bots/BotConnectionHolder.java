package vesence.bots;

/** Implemented by ClientConnection through a mixin: the bot session that owns the connection, if any. */
public interface BotConnectionHolder {
    BotSession vesence$bot();

    void vesence$setBot(BotSession session);
}
