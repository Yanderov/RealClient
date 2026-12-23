package realclient.wonderful.combat;

import java.util.Arrays;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.s2c.play.WorldTimeUpdateS2CPacket;
import net.minecraft.util.math.MathHelper;
import realclient.event.impl.EventPacket;

public final class WonderfulTpsCalculator {
    private static final int SAMPLE_SIZE = 20;
    private static final long STALE_NANOS = 3_500_000_000L;
    private final float[] samples = new float[SAMPLE_SIZE];
    private int sampleIndex;
    private long timestamp;
    private long lastPacketTime;
    private float tps = 20.0F;
    private float adjustTicks;

    public void onPacket(EventPacket event) {
        if (event.isReceive() && event.getPacket() instanceof WorldTimeUpdateS2CPacket) update();
    }

    private void update() {
        long now = System.nanoTime();
        lastPacketTime = now;
        if (timestamp == 0L) {
            timestamp = now;
            return;
        }
        long delay = now - timestamp;
        timestamp = now;
        if (delay <= 0L) return;
        float bounded = MathHelper.clamp(20.0F * (1_000_000_000.0F / delay), 0.0F, 20.0F);
        samples[sampleIndex % SAMPLE_SIZE] = bounded;
        sampleIndex++;
        int count = Math.min(sampleIndex, SAMPLE_SIZE);
        float sum = 0.0F;
        for (int i = 0; i < count; i++) sum += samples[i];
        tps = (float) (Math.round(sum / count * 10.0D) / 10.0D);
        adjustTicks = tps - 20.0F;
    }

    public float getTps() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (lastPacketTime != 0L && (client.getNetworkHandler() == null
                || System.nanoTime() - lastPacketTime > STALE_NANOS)) return 20.0F;
        return tps;
    }

    public float getAdjustTicks() {
        return adjustTicks;
    }

    public void reset() {
        Arrays.fill(samples, 0.0F);
        sampleIndex = 0;
        timestamp = 0L;
        lastPacketTime = 0L;
        tps = 20.0F;
        adjustTicks = 0.0F;
    }
}
