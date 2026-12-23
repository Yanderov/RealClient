package realclient.module.impl.combat.newreleon.event.types;

public enum NEWEventPriority {
    HIGHEST(0),
    HIGH(100),
    NORMAL(200),
    LOW(300),
    LOWEST(400),
    MONITOR(500);

    private final int order;

    NEWEventPriority(int order) {
        this.order = order;
    }

    public int getOrder() {
        return order;
    }
}
