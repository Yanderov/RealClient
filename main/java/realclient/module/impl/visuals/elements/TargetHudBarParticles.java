package realclient.module.impl.visuals.elements;

import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.ColorUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class TargetHudBarParticles {
    public static final String OFF = "\u0412\u044b\u043a\u043b";
    public static final String SPARKS = "\u0418\u0441\u043a\u0440\u044b";
    public static final String RUNES = "\u0420\u0443\u043d\u044b";

    private static final Identifier BLOOM_TEXTURE =
            Identifier.of("realclient", "textures/particle/bloom.png");
    private static final long BURST_DEBOUNCE_MS = 90L;

    private final List<BarParticle> particles = new ArrayList<>();
    private LivingEntity trackedTarget;
    private float lastHealth;
    private long lastBurstAt;

    public void render(Renderer2D renderer, LivingEntity target, float displayedHealth, float maxHealth,
                       float barX, float barY, float barWidth, float barHeight,
                       float alpha, String style) {
        if (target == null || OFF.equalsIgnoreCase(style)) {
            reset();
            return;
        }

        float currentHealth = Math.max(0f, displayedHealth >= 0f ? displayedHealth : target.getHealth());
        float safeMaxHealth = Math.max(1f, maxHealth);
        if (trackedTarget != target) {
            trackedTarget = target;
            lastHealth = currentHealth;
            lastBurstAt = 0L;
            particles.clear();
        } else if (currentHealth + .01f < lastHealth) {
            long now = System.currentTimeMillis();
            if (now - lastBurstAt >= BURST_DEBOUNCE_MS) {
                spawn(style, lastHealth, currentHealth, safeMaxHealth,
                        barX, barY, barWidth, barHeight);
                lastBurstAt = now;
            }
            lastHealth = currentHealth;
        } else if (currentHealth > lastHealth) {
            lastHealth = currentHealth;
        }

        draw(renderer, Math.max(0f, Math.min(1f, alpha)));
    }

    private void spawn(String style, float previousHealth, float currentHealth, float maxHealth,
                       float barX, float barY, float barWidth, float barHeight) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        float from = barX + barWidth * Math.min(1f, currentHealth / maxHealth);
        float to = barX + barWidth * Math.min(1f, previousHealth / maxHealth);
        if (to < from) {
            float swap = from;
            from = to;
            to = swap;
        }

        float lost = Math.max(0f, previousHealth - currentHealth);
        int count = Math.max(8, Math.min(28, Math.round(8f + lost * 2.5f)));
        int theme = Renderer2D.ColorUtil.getClientColor();
        for (int i = 0; i < count; i++) {
            float x = from + random.nextFloat() * Math.max(1f, to - from);
            float y = barY + barHeight * (.25f + random.nextFloat() * .5f);
            particles.add(new BarParticle(x, y, theme, RUNES.equalsIgnoreCase(style), random));
        }
    }

    private void draw(Renderer2D renderer, float hudAlpha) {
        long now = System.currentTimeMillis();
        particles.removeIf(particle -> particle.progress(now) >= 1f);
        for (BarParticle particle : particles) {
            float progress = particle.progress(now);
            float alpha = particle.alpha(progress) * hudAlpha;
            if (alpha <= .005f) continue;

            float x = particle.x(progress);
            float y = particle.y(progress);
            float pop = Math.min(1f, progress / .12f);
            float size = particle.size * pop * (1f - progress * .38f);
            if (particle.rune) {
                float bloomSize = size * 3.2f;
                /* halo removed */
                renderer.drawImage(BLOOM_TEXTURE, x - size * .55f, y - size * .55f,
                        size * 1.1f, size * 1.1f,
                        ColorUtil.replAlpha(particle.accent, Math.round(alpha * 255f)));
                if (progress < .48f) {
                    float orbit = size * (1.5f + progress * 3.4f);
                    float orbitAlpha = alpha * (1f - progress / .48f);
                    for (int satellite = 0; satellite < 4; satellite++) {
                        double angle = Math.toRadians(particle.rotation(progress) + satellite * 90f);
                        float satelliteX = x + (float) Math.cos(angle) * orbit;
                        float satelliteY = y + (float) Math.sin(angle) * orbit;
                        float satelliteSize = size * .72f;
                        renderer.drawImage(BLOOM_TEXTURE,
                                satelliteX - satelliteSize * .5f, satelliteY - satelliteSize * .5f,
                                satelliteSize, satelliteSize,
                                ColorUtil.replAlpha(particle.accent,
                                        Math.round(orbitAlpha * 175f)));
                    }
                }
            } else {
                for (int step = 4; step >= 1; step--) {
                    float trailProgress = Math.max(0f, progress - step * .045f);
                    float trailX = particle.x(trailProgress);
                    float trailY = particle.y(trailProgress);
                    float trailSize = size * (1.6f - step * .2f);
                    renderer.drawImage(BLOOM_TEXTURE,
                            trailX - trailSize * .5f, trailY - trailSize * .5f,
                            trailSize, trailSize,
                            ColorUtil.replAlpha(particle.color,
                                    Math.round(alpha * (105f - step * 17f))));
                }
                float bloomSize = size * 3f;
                /* halo removed */
                renderer.drawImage(BLOOM_TEXTURE, x - size * .5f, y - size * .5f,
                        size, size,
                        ColorUtil.replAlpha(particle.accent, Math.round(alpha * 255f)));
            }
        }
    }

    private void reset() {
        particles.clear();
        trackedTarget = null;
        lastHealth = 0f;
        lastBurstAt = 0L;
    }

    private static final class BarParticle {
        private final float startX;
        private final float startY;
        private final float driftX;
        private final float lift;
        private final float curve;
        private final float startRotation;
        private final float spin;
        private final float size;
        private final int color;
        private final int accent;
        private final boolean rune;
        private final long spawnTime;
        private final long life;

        private BarParticle(float x, float y, int color, boolean rune, ThreadLocalRandom random) {
            this.startX = x;
            this.startY = y;
            this.driftX = random.nextFloat(-8f, 8f);
            this.lift = random.nextFloat(rune ? 13f : 16f, rune ? 24f : 30f);
            this.curve = random.nextFloat(-5f, 5f);
            this.startRotation = random.nextFloat(0f, 90f);
            this.spin = random.nextFloat(rune ? -330f : -220f, rune ? 330f : 220f);
            this.size = random.nextFloat(1.8f, rune ? 3.5f : 3.0f);
            this.color = color;
            this.accent = ColorUtil.interpolate(color, ColorUtil.getColor(255, 255, 255, 255), .58);
            this.rune = rune;
            this.spawnTime = System.currentTimeMillis();
            this.life = random.nextLong(rune ? 220L : 170L, rune ? 390L : 320L);
        }

        private float progress(long now) {
            return Math.max(0f, Math.min(1f, (float) (now - spawnTime) / life));
        }

        private float eased(float progress) {
            float inverse = 1f - progress;
            return 1f - inverse * inverse * inverse;
        }

        private float x(float progress) {
            return startX + driftX * eased(progress)
                    + curve * (float) Math.sin(progress * Math.PI);
        }

        private float y(float progress) {
            return startY - lift * eased(progress)
                    + Math.abs(curve) * .25f * (float) Math.sin(progress * Math.PI);
        }

        private float rotation(float progress) {
            return startRotation + spin * progress;
        }

        private float alpha(float progress) {
            float attack = Math.min(1f, progress / .08f);
            float release = 1f - progress;
            return attack * release * release;
        }
    }
}
