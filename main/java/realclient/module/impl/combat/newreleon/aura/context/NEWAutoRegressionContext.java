package realclient.module.impl.combat.newreleon.aura.context;

import realclient.module.impl.combat.newreleon.aura.util.NEWStopWatch;

public final class NEWAutoRegressionContext {
    private static final NEWAutoRegressionContext INSTANCE = new NEWAutoRegressionContext();

    private final NEWStopWatch attackWatch = new NEWStopWatch();
    private long cdMinecraftMs = 1000L / 12L;
    private int queuedHits;

    private NEWAutoRegressionContext() {
    }

    public static NEWAutoRegressionContext getInstance() {
        return INSTANCE;
    }

    public synchronized void setCdMinecraft(long cdMinecraftMs) {
        this.cdMinecraftMs = Math.max(1L, cdMinecraftMs);
    }

    public synchronized void updateLastAttackTime() {
        attackWatch.reset();
    }

    public synchronized void hitContentQueue() {
        if (queuedHits < 256) {
            queuedHits++;
        }
    }

    public synchronized void hitContentClear() {
        queuedHits = 0;
        attackWatch.reset();
    }

    public synchronized boolean isMinecraftCooldownPassed() {
        return attackWatch.finished(cdMinecraftMs);
    }

    public synchronized int getQueuedHits() {
        return queuedHits;
    }
}
