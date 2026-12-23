package realclient.module.impl.visuals.world;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.Random;

@Environment(EnvType.CLIENT)
public final class AtmosphericFogController {
    private enum EventType { NORMAL, CALM, GUST, DENSITY_WAVE, VORTEX, HURRICANE }

    private final Random random = new Random();
    private final WeatherSnapshot liveSnapshot = new WeatherSnapshot();
    private EventType event = EventType.NORMAL;
    private long eventStartedAt;
    private long eventEndsAt;
    private long nextEventAt;
    private long nextHurricaneAt;
    private Vec3d vortexCenter;
    private float windAngle;
    private float smoothedActivity;
    private float eventPeak;
    private long lastUpdateAt;
    private double flowX;
    private double flowY;
    private double flowZ;

    public void update(Vec3d playerPos, float activity, boolean allowHurricanes,
                       String hurricaneRarity, float configuredHurricaneStrength) {
        if (playerPos == null) {
            clear();
            return;
        }

        long now = System.currentTimeMillis();
        if (lastUpdateAt == 0L) {
            windAngle = random.nextFloat() * MathHelper.TAU;
        }
        float deltaSeconds = lastUpdateAt == 0L
                ? 1.0F / 60.0F
                : MathHelper.clamp((now - lastUpdateAt) * 0.001F, 0.001F, 0.10F);
        lastUpdateAt = now;
        float targetActivity = MathHelper.clamp(activity, 0.0F, 2.0F);
        float activityBlend = 1.0F - (float) Math.exp(-deltaSeconds * 1.55F);
        smoothedActivity += (targetActivity - smoothedActivity) * activityBlend;
        float liveEvent = eventIntensity(now);
        float gustBoost = event == EventType.GUST ? liveEvent * 1.35F
                : event == EventType.DENSITY_WAVE ? liveEvent * 0.32F
                : event == EventType.VORTEX ? liveEvent * 0.46F
                : event == EventType.HURRICANE ? liveEvent * 1.85F : 0.0F;
        float turning = deltaSeconds * (0.010F * (0.35F + smoothedActivity)
                + (event == EventType.HURRICANE ? liveEvent * 0.048F : 0.0F));
        windAngle += turning;
        float gustMeander = (float) Math.sin(now * 0.00117) * liveEvent * 0.13F;
        float flowAngle = windAngle + gustMeander;
        float integratedWindSpeed = (1.15F + smoothedActivity * 1.90F) * (1.0F + gustBoost);
        flowX += MathHelper.cos(flowAngle) * integratedWindSpeed * deltaSeconds;
        flowZ += MathHelper.sin(flowAngle) * integratedWindSpeed * deltaSeconds;
        flowY += (0.035F + smoothedActivity * 0.045F + gustBoost * 0.075F) * deltaSeconds;

        if (!allowHurricanes) {
            nextHurricaneAt = 0L;
            if (event == EventType.HURRICANE) finishEvent(now);
        } else if (nextHurricaneAt == 0L) {
            nextHurricaneAt = now + randomHurricaneDelay(hurricaneRarity);
        }

        if (eventEndsAt > 0L && now >= eventEndsAt) finishEvent(now);

        if (event == EventType.NORMAL && allowHurricanes && now >= nextHurricaneAt) {
            startEvent(EventType.HURRICANE, now, playerPos, 25_000L + random.nextInt(20_001));
            eventPeak = MathHelper.clamp(configuredHurricaneStrength, 0.25F, 2.5F);
            nextHurricaneAt = 0L;
        } else if (event == EventType.NORMAL && now >= nextEventAt) {
            int roll = random.nextInt(100);
            EventType next = roll < 18 ? EventType.CALM
                    : roll < 47 ? EventType.GUST
                    : roll < 78 ? EventType.DENSITY_WAVE
                    : EventType.VORTEX;
            long duration = switch (next) {
                case CALM -> 18_000L + random.nextInt(18_001);
                case GUST -> 13_000L + random.nextInt(14_001);
                case DENSITY_WAVE -> 18_000L + random.nextInt(17_001);
                case VORTEX -> 20_000L + random.nextInt(16_001);
                default -> 20_000L;
            };
            startEvent(next, now, playerPos, duration);
            eventPeak = 0.55F + random.nextFloat() * 0.45F;
        }

        if (nextEventAt == 0L) scheduleOrdinaryEvent(now);
    }

    private void startEvent(EventType type, long now, Vec3d playerPos, long duration) {
        event = type;
        eventStartedAt = now;
        eventEndsAt = now + duration;
        nextEventAt = 0L;
        if (type == EventType.VORTEX || type == EventType.HURRICANE) {
            double angle = random.nextDouble() * MathHelper.TAU;
            double radius = type == EventType.HURRICANE
                    ? 20.0 + random.nextDouble() * 24.0
                    : 12.0 + random.nextDouble() * 20.0;
            vortexCenter = playerPos.add(Math.cos(angle) * radius, -3.0, Math.sin(angle) * radius);
        } else {
            vortexCenter = null;
        }
    }

    private void finishEvent(long now) {
        event = EventType.NORMAL;
        eventStartedAt = 0L;
        eventEndsAt = 0L;
        eventPeak = 0.0F;
        vortexCenter = null;
        scheduleOrdinaryEvent(now);
    }

    private void scheduleOrdinaryEvent(long now) {
        double activityScale = 1.0 / Math.max(0.45, 0.55 + smoothedActivity * 0.75);
        long delay = (long) ((55_000L + random.nextInt(95_001)) * activityScale);
        nextEventAt = now + Math.max(35_000L, delay);
    }

    private long randomHurricaneDelay(String rarity) {
        if ("Иногда".equalsIgnoreCase(rarity)) {
            return 180_000L + (long) (random.nextDouble() * 180_000L);
        }
        if ("Очень редко".equalsIgnoreCase(rarity)) {
            return 480_000L + (long) (random.nextDouble() * 360_000L);
        }
        return 300_000L + (long) (random.nextDouble() * 300_000L);
    }

    public WeatherSnapshot snapshot(Camera camera, float eventStrength) {
        if (camera == null) return WeatherSnapshot.CLEAR;
        long now = System.currentTimeMillis();
        float intensity = eventIntensity(now) * MathHelper.clamp(eventStrength, 0.0F, 2.0F);
        float windPower = 0.18F + smoothedActivity * 0.42F;
        float windX = MathHelper.cos(windAngle) * windPower;
        float windZ = MathHelper.sin(windAngle) * windPower;
        float front = event == EventType.GUST ? intensity : 0.0F;
        float wave = event == EventType.DENSITY_WAVE ? intensity : 0.0F;
        float calm = event == EventType.CALM ? intensity : 0.0F;
        float vortex = event == EventType.VORTEX || event == EventType.HURRICANE ? intensity : 0.0F;
        float hurricane = event == EventType.HURRICANE ? intensity * eventPeak : 0.0F;
        float radius = event == EventType.HURRICANE ? 38.0F : 23.0F;
        float spin = eventStartedAt == 0L ? 0.0F : (now - eventStartedAt) * 0.001F;
        float immersion = event == EventType.DENSITY_WAVE
                ? intensity * smoothPulse((now - eventStartedAt) / Math.max(1.0F, eventEndsAt - eventStartedAt))
                : 0.0F;

        Vec3d cameraPos = camera.getCameraPos();
        float relativeX = vortexCenter == null ? 0.0F : (float) (vortexCenter.x - cameraPos.x);
        float relativeY = vortexCenter == null ? 0.0F : (float) (vortexCenter.y - cameraPos.y);
        float relativeZ = vortexCenter == null ? 0.0F : (float) (vortexCenter.z - cameraPos.z);
        return liveSnapshot.set(
                windX, windZ, front, wave, calm,
                relativeX, relativeY, relativeZ,
                vortex, hurricane, radius, spin, immersion,
                (float) flowX, (float) flowY, (float) flowZ
        );
    }

    private float eventIntensity(long now) {
        if (event == EventType.NORMAL || eventStartedAt == 0L || eventEndsAt <= eventStartedAt) return 0.0F;
        float age = (now - eventStartedAt) / 1000.0F;
        float left = (eventEndsAt - now) / 1000.0F;
        float fadeIn = smoothStep(MathHelper.clamp(age / 5.0F, 0.0F, 1.0F));
        float fadeOut = smoothStep(MathHelper.clamp(left / 7.0F, 0.0F, 1.0F));
        return Math.min(fadeIn, fadeOut) * Math.max(0.45F, eventPeak);
    }

    private static float smoothStep(float value) {
        return value * value * (3.0F - 2.0F * value);
    }

    private static float smoothPulse(float value) {
        return 0.5F - 0.5F * MathHelper.cos(MathHelper.clamp(value, 0.0F, 1.0F) * MathHelper.TAU);
    }

    public void clear() {
        event = EventType.NORMAL;
        eventStartedAt = eventEndsAt = nextEventAt = nextHurricaneAt = 0L;
        vortexCenter = null;
        smoothedActivity = 0.0F;
        eventPeak = 0.0F;
        lastUpdateAt = 0L;
        flowX = flowY = flowZ = 0.0;
    }

    public static final class WeatherSnapshot {
        public static final WeatherSnapshot CLEAR = new WeatherSnapshot(
                0.15F, 0.0F, 0.0F, 0.0F, 0.0F,
                0.0F, 0.0F, 0.0F,
                0.0F, 0.0F, 24.0F, 0.0F, 0.0F,
                0.0F, 0.0F, 0.0F
        );
        private float windX, windZ, front, wave, calm;
        private float vortexX, vortexY, vortexZ;
        private float vortexStrength, hurricaneStrength;
        private float vortexRadius, spin, immersion;
        private float flowX, flowY, flowZ;

        private WeatherSnapshot() {}

        private WeatherSnapshot(float windX, float windZ, float front, float wave, float calm,
                                float vortexX, float vortexY, float vortexZ,
                                float vortexStrength, float hurricaneStrength,
                                float vortexRadius, float spin, float immersion,
                                float flowX, float flowY, float flowZ) {
            set(windX, windZ, front, wave, calm, vortexX, vortexY, vortexZ,
                    vortexStrength, hurricaneStrength, vortexRadius, spin, immersion,
                    flowX, flowY, flowZ);
        }

        private WeatherSnapshot set(float windX, float windZ, float front, float wave, float calm,
                                    float vortexX, float vortexY, float vortexZ,
                                    float vortexStrength, float hurricaneStrength,
                                    float vortexRadius, float spin, float immersion,
                                    float flowX, float flowY, float flowZ) {
            this.windX = windX; this.windZ = windZ; this.front = front; this.wave = wave; this.calm = calm;
            this.vortexX = vortexX; this.vortexY = vortexY; this.vortexZ = vortexZ;
            this.vortexStrength = vortexStrength; this.hurricaneStrength = hurricaneStrength;
            this.vortexRadius = vortexRadius; this.spin = spin; this.immersion = immersion;
            this.flowX = flowX; this.flowY = flowY; this.flowZ = flowZ;
            return this;
        }

        public float windX() { return windX; }
        public float windZ() { return windZ; }
        public float front() { return front; }
        public float wave() { return wave; }
        public float calm() { return calm; }
        public float vortexX() { return vortexX; }
        public float vortexY() { return vortexY; }
        public float vortexZ() { return vortexZ; }
        public float vortexStrength() { return vortexStrength; }
        public float hurricaneStrength() { return hurricaneStrength; }
        public float vortexRadius() { return vortexRadius; }
        public float spin() { return spin; }
        public float immersion() { return immersion; }
        public float flowX() { return flowX; }
        public float flowY() { return flowY; }
        public float flowZ() { return flowZ; }
    }
}
