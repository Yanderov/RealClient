package realclient.utils.silentrot.combat;

import realclient.event.EventInit;
import realclient.event.impl.EventChangeWorld;
import realclient.event.impl.EventPacket;
import net.minecraft.network.packet.s2c.play.WorldTimeUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.UpdateTickRateS2CPacket;

public final class ServerTickClock {

    private volatile float configuredTps = 20.0F;

    public static final ServerTickClock INSTANCE = new ServerTickClock();

    private volatile long lastGameTime;

    private volatile long lastTimePacketNanos;

    private static final float MIN_TPS = 1.0F;

    private volatile long lastValidSampleNanos;

    private static final float SAMPLE_WEIGHT = 0.25F;

    private volatile float reallyWorldAdjustTicks;

    private static final float DEFAULT_TPS = 20.0F;

    private static final long SAMPLE_STALE_NANOS = 10000000000L;

    private volatile float observedTps = 20.0F;

    private volatile boolean frozen;

    private volatile int validSamples;

    private static final long NANOS_PER_SECOND = 1000000000L;

    private long reallyWorldTimestamp;

    @EventInit
    public void onWorldJoin(EventChangeWorld event) {
        this.reset();
    }

    public void reset() {
        this.configuredTps = 20.0F;
        this.observedTps = 20.0F;
        this.frozen = false;
        this.validSamples = 0;
        this.lastGameTime = Long.MIN_VALUE;
        this.lastTimePacketNanos = 0L;
        this.lastValidSampleNanos = 0L;
    }

    public float reallyWorldAttackAdjustTicks() {
        return this.reallyWorldAdjustTicks;
    }

    @EventInit
    public void onPacketReceive(EventPacket event) {
        if (event.isReceive()) {
            if (event.getPacket() instanceof UpdateTickRateS2CPacket clientboundTickingStatePacket) {
                this.configuredTps = Math.max(1.0F, clientboundTickingStatePacket.tickRate());
                this.frozen = clientboundTickingStatePacket.isFrozen();
                if (this.validSamples == 0) {
                    this.observedTps = this.configuredTps;
                }
            } else {
                if (event.getPacket() instanceof WorldTimeUpdateS2CPacket clientboundSetTimePacket) {
                    long reallyWorldTimestamp = System.nanoTime();
                    this.reallyWorldAdjustTicks = Math.clamp(20.0F * (1.0E9F / (float) (reallyWorldTimestamp - this.reallyWorldTimestamp)), 0.0F, 20.0F) - 20.0F;
                    this.reallyWorldTimestamp = reallyWorldTimestamp;
                    this.observeTimePacket(clientboundSetTimePacket.time(), reallyWorldTimestamp);
                }
            }
        }
    }

    public double ticksUntilNextServerTick() {
        long var1 = this.tickNanos();
        if (var1 != Long.MAX_VALUE && this.lastTimePacketNanos != 0L) {
            long var3 = Math.max(0L, System.nanoTime() - this.lastTimePacketNanos);
            long var5 = var3 % var1;
            return (double) (var1 - var5) / var1;
        } else {
            return 0.0;
        }
    }

    private void observeTimePacket(long lastGameTime, long lastValidSampleNanos) {
        if (this.lastGameTime != Long.MIN_VALUE && lastGameTime > this.lastGameTime) {
            long var5 = lastGameTime - this.lastGameTime;
            long var7 = lastValidSampleNanos - this.lastTimePacketNanos;
            if (var5 <= 2000L && var7 > 0L) {
                float var9 = (float) (var5 * 1.0E9 / var7);
                float var10 = Math.max(1.0F, this.configuredTps);
                if (var9 >= 0.5F && var9 <= var10 * 1.25F) {
                    var9 = Math.clamp(var9, 1.0F, var10);
                    this.observedTps = this.validSamples == 0 ? var9 : this.observedTps + (var9 - this.observedTps) * 0.25F;
                    this.validSamples++;
                    this.lastValidSampleNanos = lastValidSampleNanos;
                }
            }
        }
        this.lastGameTime = lastGameTime;
        this.lastTimePacketNanos = lastValidSampleNanos;
    }

    private ServerTickClock() {
        this.lastGameTime = Long.MIN_VALUE;
    }

    public float effectiveTps() {
        if (this.frozen) {
            return 0.0F;
        } else {
            long var1 = System.nanoTime();
            return this.validSamples != 0 && 
                var1 - this.lastValidSampleNanos <= 10000000000L ? Math.clamp(this.observedTps, 1.0F, this.configuredTps) : this.configuredTps;
        }
    }

    public long tickNanos() {
        float var1 = this.effectiveTps();
        return var1 <= 0.0F ? Long.MAX_VALUE : Math.max(1L, Math.round(1.0E9 / var1));
    }

    public boolean isFrozen() {
        return this.frozen;
    }
}
