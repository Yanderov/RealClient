package realclient.module.impl.visuals.elements;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.ColorUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class TargetHudHitParticles {
    public static final String OFF = "\u0412\u044b\u043a\u043b";
    public static final String HALO = "\u041e\u0440\u0435\u043e\u043b";
    public static final String SHARDS = "\u041e\u0441\u043a\u043e\u043b\u043a\u0438";

    public static final BooleanSetting enabled =
            new BooleanSetting("\u0427\u0430\u0441\u0442\u0438\u0446\u044b \u043f\u0440\u0438 \u0443\u0434\u0430\u0440\u0435", true);

    private static final int WINNING_GREEN = ColorUtil.getColor(44, 246, 53, 255);
    private static final int LOSING_RED = ColorUtil.getColor(255, 75, 75, 255);
    private static final Identifier BLOOM_TEXTURE =
            Identifier.of("realclient", "textures/particle/bloom.png");
    private static final long BURST_DEBOUNCE_MS = 65L;

    private final List<ImpactParticle> particles = new ArrayList<>();
    private LivingEntity trackedTarget;
    private float lastTotalHealth;
    private int previousHurtTime;
    private long lastBurstAt;

    public void render(Renderer2D renderer, LivingEntity target, float displayedHealth,
                       float headX, float headY, float headSize, float alpha, boolean effectEnabled) {
        render(renderer, target, displayedHealth, headX, headY, headSize, alpha,
                effectEnabled ? HALO : OFF);
    }

    public void render(Renderer2D renderer, LivingEntity target, float displayedHealth,
                       float headX, float headY, float headSize, float alpha, String style) {
        if (target == null || OFF.equalsIgnoreCase(style)) {
            reset();
            return;
        }

        float totalHealth = totalHealth(target, displayedHealth);
        if (trackedTarget != target) {
            trackedTarget = target;
            lastTotalHealth = totalHealth;
            previousHurtTime = target.hurtTime;
            lastBurstAt = 0L;
            particles.clear();
        } else {
            boolean hitStarted = target.hurtTime > previousHurtTime;
            boolean healthDropped = totalHealth + .01f < lastTotalHealth;
            long now = System.currentTimeMillis();
            if ((hitStarted || healthDropped) && now - lastBurstAt >= BURST_DEBOUNCE_MS) {
                spawnBurst(style, totalHealth, Math.max(0f, lastTotalHealth - totalHealth),
                        headX, headY, headSize, now);
                lastBurstAt = now;
            }
            lastTotalHealth = totalHealth;
            previousHurtTime = target.hurtTime;
        }

        draw(renderer, Math.max(0f, Math.min(1f, alpha)));
    }

    private void spawnBurst(String style, float targetTotalHealth, float lostHealth,
                            float headX, float headY, float headSize, long now) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;

        float playerHealth = Math.max(0f, client.player.getHealth())
                + client.player.getAbsorptionAmount();
        int duelColor = targetTotalHealth > playerHealth ? LOSING_RED : WINNING_GREEN;
        int theme = Renderer2D.ColorUtil.getClientColor();
        int accent = ColorUtil.interpolate(duelColor, theme, .46);
        boolean shards = SHARDS.equalsIgnoreCase(style);
        int count = shards
                ? Math.max(14, Math.min(22, Math.round(14f + lostHealth)))
                : 20;
        float centerX = headX + headSize * .5f;
        float centerY = headY + headSize * .5f;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        float rotation = random.nextFloat(0f, (float) (Math.PI * 2.0));

        for (int i = 0; i < count; i++) {
            float angle = rotation + (float) (Math.PI * 2.0 * i / count)
                    + random.nextFloat(-.09f, .09f);
            particles.add(new ImpactParticle(centerX, centerY, headSize, angle,
                    duelColor, accent, shards, i, now, random));
        }
    }

    private void draw(Renderer2D renderer, float hudAlpha) {
        long now = System.currentTimeMillis();
        particles.removeIf(particle -> particle.progress(now) >= 1f);
        for (ImpactParticle particle : particles) {
            float progress = particle.progress(now);
            float alpha = fastAlpha(progress) * hudAlpha;
            if (alpha <= .005f) continue;

            float x = particle.x(progress);
            float y = particle.y(progress);
            int accent = ColorUtil.replAlpha(particle.accent, Math.round(alpha * 255f));
            float core = particle.coreSize * (1f - progress * .35f);
            int trailSteps = particle.shard ? 4 : 3;
            for (int step = trailSteps; step >= 1; step--) {
                float trailProgress = Math.max(0f, progress - step * (particle.shard ? .045f : .035f));
                float trailX = particle.x(trailProgress);
                float trailY = particle.y(trailProgress);
                float trailSize = core * (1.75f - step * .22f);
                int trailColor = ColorUtil.replAlpha(particle.color,
                        Math.round(alpha * (105f - step * 17f)));
                renderer.drawImage(BLOOM_TEXTURE, trailX - trailSize * .5f,
                        trailY - trailSize * .5f, trailSize, trailSize, trailColor);
            }

            float bloomSize = core * (particle.shard ? 3.35f : 2.8f);
            /* halo removed */
            renderer.drawImage(BLOOM_TEXTURE, x - core * .5f, y - core * .5f,
                    core, core, accent);

            if (!particle.shard && progress < .42f) {
                float orbit = core * (1.15f + progress * 3.2f);
                float orbitAlpha = alpha * (1f - progress / .42f);
                for (int satellite = 0; satellite < 3; satellite++) {
                    double orbitAngle = satellite * Math.PI * 2.0 / 3.0
                            + Math.toRadians(particle.spin(progress));
                    float satelliteX = x + (float) Math.cos(orbitAngle) * orbit;
                    float satelliteY = y + (float) Math.sin(orbitAngle) * orbit;
                    float satelliteSize = core * .72f;
                    renderer.drawImage(BLOOM_TEXTURE,
                            satelliteX - satelliteSize * .5f, satelliteY - satelliteSize * .5f,
                            satelliteSize, satelliteSize,
                            ColorUtil.replAlpha(particle.accent, Math.round(orbitAlpha * 145f)));
                }
            }
        }
    }

    private static float fastAlpha(float progress) {
        float attack = Math.min(1f, progress / .08f);
        float release = 1f - progress;
        return attack * release * release;
    }

    private void reset() {
        particles.clear();
        trackedTarget = null;
        lastTotalHealth = 0f;
        previousHurtTime = 0;
        lastBurstAt = 0L;
    }

    private static float totalHealth(LivingEntity entity, float displayedHealth) {
        float health = displayedHealth >= 0f ? displayedHealth : entity.getHealth();
        return Math.max(0f, health)
                + entity.getAbsorptionAmount();
    }

    private static final class ImpactParticle {
        private final float centerX;
        private final float centerY;
        private final float angle;
        private final float startRadius;
        private final float travel;
        private final float curve;
        private final float coreSize;
        private final float spinSpeed;
        private final int color;
        private final int accent;
        private final boolean shard;
        private final long spawnTime;
        private final long life;

        private ImpactParticle(float centerX, float centerY, float headSize, float angle,
                               int color, int accent, boolean shard, int index, long now,
                               ThreadLocalRandom random) {
            this.centerX = centerX;
            this.centerY = centerY;
            this.angle = angle;
            this.startRadius = headSize * (shard ? .13f : .38f);
            this.travel = headSize * random.nextFloat(shard ? .72f : .48f, shard ? 1.02f : .76f);
            this.curve = (index % 2 == 0 ? 1f : -1f)
                    * headSize * random.nextFloat(shard ? .04f : .08f, shard ? .12f : .19f);
            this.coreSize = random.nextFloat(shard ? 2.3f : 1.6f, shard ? 4.2f : 3.1f);
            this.spinSpeed = (index % 2 == 0 ? 1f : -1f)
                    * random.nextFloat(shard ? 210f : 120f, shard ? 420f : 280f);
            this.color = color;
            this.accent = accent;
            this.shard = shard;
            this.spawnTime = now;
            this.life = random.nextLong(shard ? 250L : 190L, shard ? 430L : 330L);
        }

        private float progress(long now) {
            return Math.max(0f, Math.min(1f, (float) (now - spawnTime) / life));
        }

        private float eased(float progress) {
            float inverse = 1f - progress;
            return 1f - inverse * inverse * inverse;
        }

        private float x(float progress) {
            float radial = startRadius + travel * eased(progress);
            float tangent = curve * (float) Math.sin(progress * Math.PI);
            return centerX + (float) Math.cos(angle) * radial
                    + (float) Math.cos(angle + Math.PI * .5) * tangent;
        }

        private float y(float progress) {
            float radial = startRadius + travel * eased(progress);
            float tangent = curve * (float) Math.sin(progress * Math.PI);
            return centerY + (float) Math.sin(angle) * radial
                    + (float) Math.sin(angle + Math.PI * .5) * tangent;
        }

        private float spin(float progress) {
            return spinSpeed * progress;
        }
    }
}
