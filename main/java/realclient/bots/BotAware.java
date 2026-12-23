package realclient.bots;

/** Implemented by the client packet listeners through mixins. */
public interface BotAware {
    BotSession realclient$bot();
}
