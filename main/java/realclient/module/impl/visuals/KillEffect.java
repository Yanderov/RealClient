package realclient.module.impl.visuals;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ThreadLocalRandom;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.event.player.AttackEvent;
import realclient.event.render.EventRender3D;
import realclient.event.render.EventScreen;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.HueSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.utils.friends.FriendStorage;
import realclient.utils.render.ColorUtil;

@IModule(name = "KillEffect", description = "Эффект при убийстве", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class KillEffect extends Module {

    public static KillEffect INSTANCE;

    private static final Identifier VIGNETTE_TEXTURE = Identifier.of("realclient", "images/world/lightarroundscreen.png");
    private static final long BASE_EFFECT_DURATION_MS = 5200L;
    private static final double SPAWN_MAX_DISTANCE = 64.0;
    private static final Random random = new Random();

    private static final SoundEvent FRAG_EFFECT_ECHO_MAIN = SoundEvent.of(Identifier.of("realclient", "frag_effect_echo_main"));
    private static final SoundEvent FRAG_EFFECT_KNOCK_MAIN = SoundEvent.of(Identifier.of("realclient", "frag_effect_knock_main"));
    private static final SoundEvent FRAG_EFFECT_PULSE = SoundEvent.of(Identifier.of("realclient", "frag_effect_pulse"));
    private static final SoundEvent FRAG_EFFECT_SPARKS_COLLISION = SoundEvent.of(Identifier.of("realclient", "frag_effect_sparks_collision"));

    // Particles are the only effect (Matrix/Default/Lightning modes were removed).
    public final MultiBooleanSetting effectTargets = new MultiBooleanSetting("Цели эффекта",
            new BooleanSetting("Players", true),
            new BooleanSetting("Friends", true),
            new BooleanSetting("Mobs", true),
            new BooleanSetting("Animals", true));
    public final BooleanSetting gravity = new BooleanSetting("Гравитация", true);
    public final HueSetting particleColor = new HueSetting("Цвет частиц", 66.0F, 0.85F, 1.0F);
    public final SliderSetting particleCount = new SliderSetting("Количество частиц", 194.0, 24.0, 400.0, 2.0);

    private boolean animate;
    private boolean externalEffectActive;
    private float activeEffectSpeedMultiplier = 1.0f;
    private long effectStartTime;
    private final List<FragParticle> fragParticles = new CopyOnWriteArrayList<>();
    private final List<PendingSound> pendingSounds = new ArrayList<>();

    private final List<Particle> particles = new CopyOnWriteArrayList<>();

    private final Map<Entity, Tracked> tracked = new IdentityHashMap<>();

    private BufferAllocator killEffectAlloc = null;
    private VertexConsumerProvider.Immediate killEffectImmediate = null;

    private static final RenderPipeline GLOW_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(new RenderPipeline.Snippet[]{RenderPipelines.POSITION_TEX_COLOR_SNIPPET})
                    .withLocation(Identifier.of("realclient", "pipeline/world/killeffect_glow"))
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, DrawMode.QUADS)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.LIGHTNING)
                    .build());
    private static final Identifier GLOW_TEX = Identifier.of("realclient", "textures/targetesp/bloom.png");
    private static final RenderLayer GLOW_LAYER = RenderLayer.of(
            "realclient_killeffect_frag_glow",
            RenderSetup.builder(GLOW_PIPELINE).expectedBufferSize(524288).translucent()
                    .texture("Sampler0", GLOW_TEX).build());

    public KillEffect() {
        INSTANCE = this;
        this.addSettings(new Setting[]{this.effectTargets, this.gravity, this.particleColor, this.particleCount});
    }

    @Override
    public void onDisable() {
        resetState();
        if (killEffectAlloc != null) { killEffectAlloc.close(); killEffectAlloc = null; }
        killEffectImmediate = null;
        super.onDisable();
    }

    @EventInit
    public void onAttack(AttackEvent event) {
        if (mc.player == null || mc.world == null) return;
        if (!(event.getTarget() instanceof LivingEntity target)) return;
        if (!target.isAlive() || target.getHealth() <= 0.0f || !shouldTriggerFor(target)) return;
        this.tracked.put(target, new Tracked(target.getEntityPos(), target.getEyePos()));
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null) {
            resetState();
            return;
        }

        detectDeaths();
        tickParticles();
        tickSounds();
    }

    private void detectDeaths() {
        long now = System.currentTimeMillis();
        Vec3d playerPos = mc.player.getEntityPos();
        Iterator<Map.Entry<Entity, Tracked>> it = this.tracked.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Entity, Tracked> entry = it.next();
            Entity entity = entry.getKey();
            Tracked t = entry.getValue();
            if (entity != mc.player && entity.isAlive() && !entity.isRemoved()) {
                t.feet = entity.getEntityPos();
                t.eye = entity.getEyePos();
            } else {
                if (t.feet.distanceTo(playerPos) <= SPAWN_MAX_DISTANCE) {
                    spawnEffect(entity, t.feet, t.eye, now);
                }
                it.remove();
            }
        }
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        if (mc.player == null || mc.world == null) return;

        boolean hasGlow = !this.fragParticles.isEmpty() || !this.particles.isEmpty();
        if (!hasGlow) return;

        MatrixStack ms = event.getMatrixStack();
        Vec3d cameraPos = mc.gameRenderer.getCamera().getCameraPos();
        float partialTicks = event.getTickDelta();
        long now = System.currentTimeMillis();
        int accent = accentColor();

        if (killEffectAlloc == null) { killEffectAlloc = new BufferAllocator(524288); }
        if (killEffectImmediate == null) {
            killEffectImmediate = VertexConsumerProvider.immediate(killEffectAlloc);
        }
        VertexConsumerProvider.Immediate immediate = killEffectImmediate;
        VertexConsumer buffer = immediate.getBuffer(GLOW_LAYER);

        for (FragParticle p : this.fragParticles) {
            p.render(buffer, ms, cameraPos, partialTicks);
        }

        for (Particle particle : this.particles) {
            if (!particle.isDead()) {
                particle.update();
                particle.render(buffer, ms, cameraPos);
            }
        }
        this.particles.removeIf(Particle::isDead);

        immediate.draw();
    }

    private void spawnEffect(Entity entity, Vec3d feet, Vec3d eye, long now) {
        if (!(entity instanceof LivingEntity living) || !matchesEffectTarget(living)) return;
        this.spawnParticles(living, feet, realclient.module.impl.misc.ClickGui.isCustomColor() ? this.particleColor.getRGBAWithAlpha() : accentColor());
    }

    /** External particle burst (HitEffect mace-smash hook): same burst the old Matrix mode spawned. */
    public void triggerParticles(Vec3d effectPosition) {
        if (effectPosition == null) return;
        this.externalEffectActive = !this.enable;
        restartEffect(1.0f);
        spawnBurst(effectPosition, 480, 900, 1.9f, 96, 0.012f);
        scheduleCharmSounds();
    }

    public boolean isExternalEffectActive() {
        return this.externalEffectActive;
    }

    public void tickExternalParticles() {
        if (!this.externalEffectActive || this.enable) return;
        if (mc.player == null || mc.world == null) {
            resetState();
            return;
        }

        tickParticles();
        tickSounds();
        if (System.currentTimeMillis() - this.effectStartTime >= effectDurationMs()) {
            this.animate = false;
        }
        if (!this.animate && this.fragParticles.isEmpty()
                && this.pendingSounds.isEmpty()) {
            this.externalEffectActive = false;
        }
    }

    public void cancelExternalEffect() {
        if (this.externalEffectActive) {
            resetState();
        }
    }

    private void scheduleCharmSounds() {
        long offset = scaleDuration(150L);
        scheduleSound(FRAG_EFFECT_PULSE, 1.0f, 0L);
        scheduleSound(FRAG_EFFECT_KNOCK_MAIN, 1.0f, offset);
        scheduleSound(FRAG_EFFECT_SPARKS_COLLISION, 0.2f, offset * 2L);
        scheduleSound(FRAG_EFFECT_ECHO_MAIN, 0.6f, offset * 3L);
    }

    private void restartEffect(float effectSpeedMultiplier) {
        this.animate = true;
        this.activeEffectSpeedMultiplier = MathHelper.clamp(effectSpeedMultiplier, 0.25f, 2.0f);
        this.effectStartTime = System.currentTimeMillis();
    }

    private boolean shouldTriggerFor(LivingEntity entity) {
        return entity != null && entity != mc.player && entity.isAlive()
                && entity.getHealth() > 0.0f && matchesEffectTarget(entity);
    }

    private boolean matchesEffectTarget(LivingEntity entity) {
        if (entity == null || entity == mc.player) return false;
        if (entity instanceof PlayerEntity player) {
            if (FriendStorage.isFriend(player.getName().getString())) {
                return this.effectTargets.get("Friends");
            }
            return this.effectTargets.get("Players");
        }
        if (entity instanceof AnimalEntity) {
            return this.effectTargets.get("Animals");
        }
        if (entity instanceof MobEntity) {
            return this.effectTargets.get("Mobs");
        }
        return false;
    }

    private float effectProgress() {
        long duration = effectDurationMs();
        float progress = this.animate ? Math.min((float) (System.currentTimeMillis() - effectStartTime) / (float) duration, 1.0f) : 0.0f;
        if (progress >= 1.0f) this.animate = false;
        return progress;
    }

    private float effectEnvelope(long attackMs, long releaseMs) {
        if (!this.animate) return 0.0f;
        long duration = effectDurationMs();
        long elapsed = Math.min(System.currentTimeMillis() - effectStartTime, duration);
        if (elapsed <= 0L) return 0.0f;
        long attack = MathHelper.clamp(scaleDuration(attackMs), 1L, duration);
        long release = MathHelper.clamp(scaleDuration(releaseMs), 1L, duration);
        long releaseStart = Math.max(duration - release, attack);
        if (elapsed < attack) return sineOut((float) elapsed / (float) attack);
        if (elapsed >= releaseStart) {
            float rp = MathHelper.clamp((float) (elapsed - releaseStart) / (float) release, 0.0f, 1.0f);
            return 1.0f - sineInOut(rp);
        }
        return 1.0f;
    }

    private void resetState() {
        this.animate = false;
        this.externalEffectActive = false;
        this.activeEffectSpeedMultiplier = speedMultiplier();
        this.pendingSounds.clear();
        this.tracked.clear();
        this.fragParticles.clear();
        this.particles.clear();
    }

    private int accentColor() {
        int c = ColorUtil.fade();
        if ((c >> 24 & 0xFF) == 0) c |= 0xFF000000;
        return c;
    }

    private float speedMultiplier() {
        return 1.0f;
    }

    private long effectDurationMs() {
        return scaleDuration(BASE_EFFECT_DURATION_MS);
    }

    private long scaleDuration(long durationMs) {
        if (durationMs <= 0L) return 0L;
        return Math.max(1L, Math.round(durationMs / MathHelper.clamp(this.activeEffectSpeedMultiplier, 0.25f, 2.0f)));
    }

    private void scheduleSound(SoundEvent sound, float volume, long delayMs) {
        if (sound == null) return;
        if (delayMs <= 0L) {
            playSound(sound, volume);
            return;
        }
        this.pendingSounds.add(new PendingSound(sound, volume, System.currentTimeMillis() + delayMs));
    }

    private void tickSounds() {
        long now = System.currentTimeMillis();
        Iterator<PendingSound> it = this.pendingSounds.iterator();
        while (it.hasNext()) {
            PendingSound s = it.next();
            if (now < s.playAt) continue;
            playSound(s.sound, s.volume);
            it.remove();
        }
    }

    private void playSound(SoundEvent sound, float volume) {
        if (mc.getSoundManager() == null) return;
        SoundInstance instance = PositionedSoundInstance.ui(sound, 1.0f, volume);
        mc.getSoundManager().play(instance);
    }

    private void spawnBurst(Vec3d center, int lifetimeMin, int lifetimeMax, float maxFlight, int count, float gravity) {
        float maxXz = maxFlight / (lifetimeMin / 50.0f) * 1.12f;
        float maxY = maxFlight / (lifetimeMin / 50.0f) * 0.31f;
        for (int i = 0; i < count; i++) {
            this.fragParticles.add(new FragParticle(center, lifetimeMin + ThreadLocalRandom.current().nextInt(lifetimeMax - lifetimeMin), maxXz, maxY, gravity));
        }
    }

    private void tickParticles() {
        for (FragParticle p : this.fragParticles) {
            p.tick();
        }
        this.fragParticles.removeIf(FragParticle::isExpired);
    }

    private void spawnParticles(LivingEntity entity, Vec3d pos, int color) {
        float width = entity != null ? entity.getWidth() : 0.6f;
        float height = entity != null ? entity.getHeight() : 1.8f;
        float yaw = entity != null ? (float) Math.toRadians(-entity.getYaw() + 90.0f) : 0.0f;
        boolean hasGravity = this.gravity.get();
        int count = Math.max(8, this.particleCount.get().intValue());
        float hOffset = height - 0.2f;
        float spread = width * 0.4f;

        spawnSphere(pos.add(0.0, hOffset, 0.0), spread, count / 10, color, hasGravity);
        spawnBody(pos, width * 0.4f, height * 0.85f, width * 0.2f, yaw, count / 4, color, hasGravity);

        for (int i = -1; i <= 1; i += 2) {
            Vec3d armPos = new Vec3d(Math.sin(yaw) * width * 0.5 * i, height * 0.75f, Math.cos(yaw) * width * 0.5 * i);
            spawnLimb(pos.add(armPos), width * 0.4f, width * 0.15f, count / 8, color, hasGravity);
            Vec3d legPos = new Vec3d(Math.sin(yaw) * width * 0.15 * i, height * 0.4f, Math.cos(yaw) * width * 0.15 * i);
            spawnLimb(pos.add(legPos), height * 0.45f, width * 0.15f, count / 6, color, hasGravity);
        }
    }

    private void spawnSphere(Vec3d pos, float radius, int count, int color, boolean hasGravity) {
        for (int i = 0; i < count; ++i) {
            float angle1 = random.nextFloat() * (float) Math.PI * 2.0f;
            float angle2 = (float) Math.acos(2.0f * random.nextFloat() - 1.0f);
            float r = radius * (float) Math.cbrt(random.nextFloat());
            float px = r * (float) (Math.sin(angle2) * Math.cos(angle1));
            float py = r * (float) (Math.sin(angle2) * Math.sin(angle1));
            float pz = r * (float) Math.cos(angle2);
            this.particles.add(new Particle(pos, px, py, pz, color, hasGravity));
        }
    }

    private void spawnBody(Vec3d pos, float radiusX, float height, float spread, float yaw, int count, int color, boolean hasGravity) {
        for (int i = 0; i < count; ++i) {
            float ox = (random.nextFloat() - 0.5f) * radiusX * 2.0f;
            float oy = random.nextFloat() * height;
            float oz = (random.nextFloat() - 0.5f) * spread * 2.0f;
            float px = (float) ((double) ox * Math.cos(yaw) - (double) oz * Math.sin(yaw));
            float pz = (float) ((double) ox * Math.sin(yaw) + (double) oz * Math.cos(yaw));
            this.particles.add(new Particle(pos, px, oy, pz, color, hasGravity));
        }
    }

    private void spawnLimb(Vec3d pos, float height, float radius, int count, int color, boolean hasGravity) {
        for (int i = 0; i < count; ++i) {
            float oy = -random.nextFloat() * height;
            float ox = (random.nextFloat() - 0.5f) * radius * 2.0f;
            float oz = (random.nextFloat() - 0.5f) * radius * 2.0f;
            this.particles.add(new Particle(pos, ox, oy, oz, color, hasGravity));
        }
    }

    private static float quintOut(float v) {
        float t = MathHelper.clamp(v, 0.0f, 1.0f);
        return 1.0f - (float) Math.pow(1.0f - t, 5.0);
    }

    private static float expoInOut(float v) {
        float t = MathHelper.clamp(v, 0.0f, 1.0f);
        if (t == 0.0f) return 0.0f;
        if (t == 1.0f) return 1.0f;
        return t < 0.5f ? (float) Math.pow(2.0, 20.0 * t - 10.0) / 2.0f
                : (2.0f - (float) Math.pow(2.0, -20.0 * t + 10.0)) / 2.0f;
    }

    private static float sineOut(float v) {
        float t = MathHelper.clamp(v, 0.0f, 1.0f);
        return (float) Math.sin(t * Math.PI / 2.0);
    }

    private static float sineInOut(float v) {
        float t = MathHelper.clamp(v, 0.0f, 1.0f);
        return (float) (-(Math.cos(Math.PI * t) - 1.0) / 2.0);
    }

    private static float bounceOut(float v) {
        float t = MathHelper.clamp(v, 0.0f, 1.0f);
        float n1 = 7.5625f, d1 = 2.75f;
        if (t < 1.0f / d1) return n1 * t * t;
        if (t < 2.0f / d1) { t -= 1.5f / d1; return n1 * t * t + 0.75f; }
        if (t < 2.5f / d1) { t -= 2.25f / d1; return n1 * t * t + 0.9375f; }
        t -= 2.625f / d1;
        return n1 * t * t + 0.984375f;
    }

    private static float bounceIn(float v) {
        return 1.0f - bounceOut(1.0f - MathHelper.clamp(v, 0.0f, 1.0f));
    }

    private static int lighten(int color, float amount) {
        float c = MathHelper.clamp(amount, 0.0f, 1.0f);
        int r = color >> 16 & 0xFF, g = color >> 8 & 0xFF, b = color & 0xFF, a = color >> 24 & 0xFF;
        r = (int) MathHelper.clamp(r + (255 - r) * c, 0, 255);
        g = (int) MathHelper.clamp(g + (255 - g) * c, 0, 255);
        b = (int) MathHelper.clamp(b + (255 - b) * c, 0, 255);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static void appendQuadRGBA(VertexConsumer buffer, Matrix4f matrix, float size, int r, int g, int b, float alphaMul) {
        float half = size * 0.5f;
        int a = (int) MathHelper.clamp(255.0f * alphaMul, 0, 255);
        if (a <= 1) return;
        buffer.vertex(matrix, -half, -half, 0.0f).texture(0.0f, 1.0f).color(r, g, b, a);
        buffer.vertex(matrix, -half, half, 0.0f).texture(0.0f, 0.0f).color(r, g, b, a);
        buffer.vertex(matrix, half, half, 0.0f).texture(1.0f, 0.0f).color(r, g, b, a);
        buffer.vertex(matrix, half, -half, 0.0f).texture(1.0f, 1.0f).color(r, g, b, a);
    }


    private static final class FragParticle {
        private Vec3d pos;
        private Vec3d prevPos;
        private Vec3d motion;
        private final int maxTime;
        private final float gravity;
        private final long startTime = System.currentTimeMillis();
        private final float baseSize;
        private final float baseBright;

        FragParticle(Vec3d spawn, int maxTime, float xzSpeedMax, float ySpeedMax, float gravity) {
            this.pos = spawn;
            this.prevPos = spawn;
            ThreadLocalRandom r = ThreadLocalRandom.current();
            this.motion = new Vec3d(
                    (r.nextFloat() - 0.5f) * 2f * xzSpeedMax,
                    (r.nextFloat() - 0.5f) * 2f * ySpeedMax - ySpeedMax / 4.0f + ySpeedMax / 4.0f,
                    (r.nextFloat() - 0.5f) * 2f * xzSpeedMax);
            this.maxTime = maxTime;
            this.gravity = gravity;
            this.baseSize = 0.035f + r.nextFloat() * 0.045f;
            this.baseBright = expoInOut(r.nextFloat());
        }

        void tick() {
            this.prevPos = this.pos;
            this.pos = this.pos.add(this.motion);
            this.motion = new Vec3d(this.motion.x * 0.99, (this.motion.y - gravity) * 0.994, this.motion.z * 0.99);
        }

        boolean isExpired() {
            return System.currentTimeMillis() - startTime > maxTime;
        }

        private float alpha() {
            return 1.0f - Math.min((float) (System.currentTimeMillis() - startTime) / maxTime, 1.0f);
        }

        void render(VertexConsumer buffer, MatrixStack ms, Vec3d cameraPos, float partialTicks) {
            float a = alpha();
            if (a <= 0.001f) return;
            Vec3d rp = new Vec3d(
                    MathHelper.lerp(partialTicks, prevPos.x, pos.x),
                    MathHelper.lerp(partialTicks, prevPos.y, pos.y),
                    MathHelper.lerp(partialTicks, prevPos.z, pos.z));
            int bright = (int) (baseBright * 255) & 0xFF;

            ms.push();
            ms.translate(rp.x - cameraPos.x, rp.y - cameraPos.y, rp.z - cameraPos.z);
            ms.multiply(mc.gameRenderer.getCamera().getRotation());
            Matrix4f matrix = ms.peek().getPositionMatrix();
            appendQuadRGBA(buffer, matrix, baseSize, bright, bright, bright, a * 0.38f);
            appendQuadRGBA(buffer, matrix, baseSize * 0.22f, bright, bright, bright, a * 0.9f);
            ms.pop();
        }
    }


    private static final class Particle {
        double x, y, z;
        float vx, vy, vz;
        long startTime, lastUpdate;
        float gravityFactor;
        long lifeTime;
        boolean hasGravity;
        float friction;
        int color;

        Particle(Vec3d origin, float ox, float oy, float oz, int color, boolean hasGravity) {
            this.x = origin.x + ox;
            this.y = origin.y + oy;
            this.z = origin.z + oz;
            this.color = color;
            this.startTime = this.lastUpdate = System.currentTimeMillis();
            this.hasGravity = hasGravity;
            this.gravityFactor = 0.005f + random.nextFloat() * 0.005f;
            this.lifeTime = 1508 + random.nextInt(1508);
            this.friction = hasGravity ? 0.999f : 0.995f;
            float spread = hasGravity ? 0.04f : 0.03f;
            this.vx = (random.nextFloat() - 0.5f) * spread;
            this.vy = hasGravity ? 0.025f + random.nextFloat() * 0.035f : (random.nextFloat() - 0.5f) * 0.03f;
            this.vz = (random.nextFloat() - 0.5f) * spread;
        }

        void update() {
            float bounceFriction = 0.5f;
            long current = System.currentTimeMillis();
            float delta = (float) (current - this.lastUpdate) / 16.67f;
            this.lastUpdate = current;
            if (delta > 5.0f) delta = 5.0f;

            if (this.hasGravity) {
                this.vy -= this.gravityFactor * delta;
            }
            float drag = (float) Math.pow(this.friction, delta);
            this.vx *= drag;
            this.vy *= drag;
            this.vz *= drag;

            double nextX = this.x + this.vx * delta;
            double nextY = this.y + this.vy * delta;
            double nextZ = this.z + this.vz * delta;

            if (this.hasGravity && mc.world != null) {
                if (!mc.world.getBlockState(BlockPos.ofFloored(this.x, nextY - 0.05, this.z)).isAir()) {
                    this.vy = -this.vy * bounceFriction;
                    nextY = this.y;
                }
                if (!mc.world.getBlockState(BlockPos.ofFloored(nextX, this.y, this.z)).isAir()) {
                    this.vx = -this.vx * bounceFriction;
                    nextX = this.x;
                }
                if (!mc.world.getBlockState(BlockPos.ofFloored(this.x, this.y, nextZ)).isAir()) {
                    this.vz = -this.vz * bounceFriction;
                    nextZ = this.z;
                }
            }

            if (Math.abs(this.vy) <= 1.0E-4f) {
                this.vx = 0.0f;
                this.vz = 0.0f;
            }

            this.x = nextX;
            this.y = nextY;
            this.z = nextZ;
        }

        float getAlpha() {
            float progress = MathHelper.clamp((float) (System.currentTimeMillis() - this.startTime) / this.lifeTime, 0.0f, 1.0f);
            return 1.0f - progress;
        }

        boolean isDead() {
            return System.currentTimeMillis() - this.startTime > this.lifeTime;
        }

        void render(VertexConsumer buffer, MatrixStack ms, Vec3d cameraPos) {
            float innerSize = 0.1f;
            float alpha = this.getAlpha();
            int r = this.color >> 16 & 0xFF;
            int g = this.color >> 8 & 0xFF;
            int b = this.color & 0xFF;
            ms.push();
            ms.translate(this.x - cameraPos.x, this.y - cameraPos.y, this.z - cameraPos.z);
            ms.multiply(mc.gameRenderer.getCamera().getRotation());
            appendQuadRGBA(buffer, ms.peek().getPositionMatrix(), innerSize, r, g, b, 0.9f * alpha);
            ms.pop();
        }
    }


    private static final class Tracked {
        Vec3d feet;
        Vec3d eye;

        Tracked(Vec3d feet, Vec3d eye) {
            this.feet = feet;
            this.eye = eye;
        }
    }

    private record PendingSound(SoundEvent sound, float volume, long playAt) {
    }
}
