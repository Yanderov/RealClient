package vesence.module.impl.visuals;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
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
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Items;
import net.minecraft.item.MaceItem;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.event.player.AttackEvent;
import vesence.event.render.EventRender3D;
import vesence.event.render.EventScreen;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.MultiBooleanSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.module.api.setting.impl.TitleSetting;
import vesence.renderengine.render.Renderer2D;

/**
 * Hit effects ported line-by-line from Dimasik's HitEffect: the mode priority is
 * sphere (hit_sphere shader billboards with the "Пропадание" fade modes) over marker
 * over bubble shards, plus the attack sound, the model squish animation and the
 * mace matrix trigger kept from our previous HitVisuals module.
 */
@IModule(name = "HitEffect", description = "Эффекты при ударе", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class HitEffect extends Module {
    public static HitEffect INSTANCE;

    private static final long MACE_SMASH_MATCH_WINDOW_MS = 2000L;
    private static final double MACE_SMASH_MATCH_DISTANCE_SQUARED = 4.0D;
    /** Bubble/shard lifetime (Dimasik TEXT_410 / TEXT_58). */
    private static final long LIFE_MS = 1600L;
    /** Dimasik caps every effect list at Optimization.scaleRenderDistance(32). */
    private static final int MAX_EFFECTS = 32;

    private static final Identifier BUBBLE_TEXTURE = Identifier.of("vesence", "textures/hitbubble/bubble.png");
    private static final Identifier CROSS_TEXTURE = Identifier.of("vesence", "textures/cross/cross.png");
    private static final Identifier BLOOM_TEXTURE = Identifier.of("vesence", "textures/particle/bloom.png");

    private static final Identifier SPHERE_SHADER = Identifier.of("vesence", "core/hit_sphere");
    private static final RenderPipeline SPHERE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("vesence", "pipeline/hit_sphere"))
                    .withVertexShader(SPHERE_SHADER)
                    .withFragmentShader(SPHERE_SHADER)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .withUniform("HitSphere", UniformType.UNIFORM_BUFFER)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build());

    private static final RenderPipeline BUBBLE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(new RenderPipeline.Snippet[]{RenderPipelines.POSITION_TEX_COLOR_SNIPPET})
                    .withLocation(Identifier.of("vesence", "pipeline/world/hitbubbles"))
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.LIGHTNING)
                    .build());
    private static final RenderLayer BUBBLE_LAYER = RenderLayer.of(
            "vesence_hitbubbles",
            RenderSetup.builder(BUBBLE_PIPELINE).expectedBufferSize(4096).translucent()
                    .texture("Sampler0", BUBBLE_TEXTURE).build());
    private static final RenderLayer BLOOM_LAYER = RenderLayer.of(
            "vesence_hitbloom",
            RenderSetup.builder(BUBBLE_PIPELINE).expectedBufferSize(4096).translucent()
                    .texture("Sampler0", BLOOM_TEXTURE).build());

    private static final RenderPipeline MARKER_GLOW_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(new RenderPipeline.Snippet[]{RenderPipelines.POSITION_TEX_COLOR_SNIPPET})
                    .withLocation(Identifier.of("vesence", "pipeline/world/hitmarker_glow"))
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.LIGHTNING)
                    .build());
    private static final RenderPipeline MARKER_NORMAL_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(new RenderPipeline.Snippet[]{RenderPipelines.POSITION_TEX_COLOR_SNIPPET})
                    .withLocation(Identifier.of("vesence", "pipeline/world/hitmarker_normal"))
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build());
    private static final RenderLayer MARKER_GLOW_LAYER = RenderLayer.of(
            "vesence_hitmarker_glow",
            RenderSetup.builder(MARKER_GLOW_PIPELINE).expectedBufferSize(4096).translucent()
                    .texture("Sampler0", CROSS_TEXTURE).build());
    private static final RenderLayer MARKER_NORMAL_LAYER = RenderLayer.of(
            "vesence_hitmarker_normal",
            RenderSetup.builder(MARKER_NORMAL_PIPELINE).expectedBufferSize(4096).translucent()
                    .texture("Sampler0", CROSS_TEXTURE).build());

    /** Dimasik static flags/counters (enabled3 / count2 / hitEffectUvs). */
    private static boolean playingSelfSound;
    private static int sphereParticleCounter;
    private static final UvCell[] UV_TABLE = buildUvTable();

    // ---- settings (Dimasik HitEffect, names/defaults/ranges verbatim) ----
    private final BooleanSetting visual = new BooleanSetting("Визуал", true);
    private final MultiBooleanSetting mode = (MultiBooleanSetting) new MultiBooleanSetting("Режим",
            new BooleanSetting("Пузырь", true),
            new BooleanSetting("Сфера", true),
            new BooleanSetting("Маркер", true))
            .hidden(() -> !visual.get());
    private final MultiBooleanSetting propadanie = (MultiBooleanSetting) new MultiBooleanSetting("Пропадание",
            new BooleanSetting("Альфа", true),
            new BooleanSetting("Разлом", false),
            new BooleanSetting("Сжатие", false),
            new BooleanSetting("Спираль", false))
            .hidden(() -> !visual.get() || !mode.get("Сфера"));
    private final SliderSetting speed = (SliderSetting) new SliderSetting("Скорость", 1.0, 0.25, 3.0, 0.05)
            .hidden(() -> !visual.get() || !mode.get("Сфера"));
    private final SliderSetting dlitelnostMs = (SliderSetting) new SliderSetting("Длительность (мс)", 450.0, 100.0, 2000.0, 10.0)
            .hidden(() -> !visual.get() || !mode.get("Сфера"));
    private final SliderSetting size = (SliderSetting) new SliderSetting("Размер", 1.25, 0.3, 3.0, 0.05)
            .hidden(() -> !visual.get() || !mode.get("Сфера"));
    private final SliderSetting sizeMarkera = (SliderSetting) new SliderSetting("Размер маркера", 0.5, 0.1, 2.0, 0.05)
            .hidden(() -> !visual.get() || !mode.get("Маркер"));
    private final SliderSetting timePoyavleniya = (SliderSetting) new SliderSetting("Время появления", 100.0, 50.0, 500.0, 10.0)
            .hidden(() -> !visual.get() || !mode.get("Маркер"));
    private final SliderSetting timePokaza = (SliderSetting) new SliderSetting("Время показа", 300.0, 100.0, 1000.0, 50.0)
            .hidden(() -> !visual.get() || !mode.get("Маркер"));
    private final SliderSetting timeIscheznoveniya = (SliderSetting) new SliderSetting("Время исчезновения", 200.0, 50.0, 500.0, 10.0)
            .hidden(() -> !visual.get() || !mode.get("Маркер"));
    private final BooleanSetting scaleAnim = (BooleanSetting) new BooleanSetting("Масштаб-анимация", true)
            .hidden(() -> !visual.get() || !mode.get("Маркер"));
    private final BooleanSetting glow = (BooleanSetting) new BooleanSetting("Свечение", true)
            .hidden(() -> !visual.get() || !mode.get("Маркер"));
    private final BooleanSetting moreEffects = (BooleanSetting) new BooleanSetting("Больше эффектов", true)
            .hidden(() -> !visual.get() || !mode.get("Сфера"));
    private final BooleanSetting autoColorUnder = (BooleanSetting) new BooleanSetting("Авто цвет под тему", true)
            .hidden(() -> !visual.get());
    private final ModeSetting colorPreset = (ModeSetting) new ModeSetting("Цвет", "Theme",
            "Theme", "Purple", "Red", "Green", "Blue", "Gold", "Cyan")
            .hidden(() -> !visual.get() || autoColorUnder.get());
    private final ModeSetting colorPreset2 = (ModeSetting) new ModeSetting("Цвет 2", "Purple",
            "Theme", "Purple", "Red", "Green", "Blue", "Gold", "Cyan")
            .hidden(() -> !visual.get() || autoColorUnder.get() || !(mode.get("Пузырь") || mode.get("Сфера")));
    private final BooleanSetting hitSound = new BooleanSetting("Звук", true);
    private final SliderSetting volume = (SliderSetting) new SliderSetting("Громкость", 0.4, 0.1, 1.0, 0.05)
            .hidden(() -> !hitSound.get());

    // ---- squish animation (kept from HitVisuals, used by LivingEntityRendererMixin) ----
    private final TitleSetting hitAnimationTitle = new TitleSetting("HitAnimation");
    public final SliderSetting squishDuration = new SliderSetting("Длительность сжатия", 250.0, 50.0, 600.0, 10.0);
    public final SliderSetting squishAmount = new SliderSetting("Сила сжатия", 0.35, 0.05, 0.7, 0.05);
    public static final Map<Integer, Long> HIT_TIMES = new ConcurrentHashMap<>();
    public final BooleanSetting maceMatrix = new BooleanSetting("Matrix при сильном ударе булавой", true);

    private final ArrayList<HitEffectShard> shardList = new ArrayList<>();
    private final ArrayList<SphereParticle> sphereParticleList = new ArrayList<>();
    private final ArrayList<HitMarkerAnimation> markerList = new ArrayList<>();
    private final ArrayList<PendingMaceSmash> pendingMaceSmashes = new ArrayList<>();

    private BufferAllocator bubbleAllocator;
    private VertexConsumerProvider.Immediate bubbleImmediate;
    private BufferAllocator markerAllocator;
    private VertexConsumerProvider.Immediate markerImmediate;
    private BufferAllocator bloomAllocator;
    private VertexConsumerProvider.Immediate bloomImmediate;
    private BufferAllocator sphereAllocator;

    public HitEffect() {
        INSTANCE = this;
        addSettings(new Setting[]{
                visual, mode, propadanie, speed, dlitelnostMs, size, sizeMarkera,
                timePoyavleniya, timePokaza, timeIscheznoveniya, scaleAnim, glow, moreEffects,
                autoColorUnder, colorPreset, colorPreset2, hitSound, volume,
                hitAnimationTitle, squishDuration, squishAmount, maceMatrix
        });
    }

    @Override
    public void onEnable() {
        super.onEnable();
        shardList.clear();
        sphereParticleList.clear();
        markerList.clear();
    }

    @Override
    public void onDisable() {
        shardList.clear();
        sphereParticleList.clear();
        markerList.clear();
        HIT_TIMES.clear();
        synchronized (pendingMaceSmashes) {
            pendingMaceSmashes.clear();
        }
        if (bubbleAllocator != null) { bubbleAllocator.close(); bubbleAllocator = null; }
        bubbleImmediate = null;
        if (markerAllocator != null) { markerAllocator.close(); markerAllocator = null; }
        markerImmediate = null;
        if (bloomAllocator != null) { bloomAllocator.close(); bloomAllocator = null; }
        bloomImmediate = null;
        if (sphereAllocator != null) { sphereAllocator.close(); sphereAllocator = null; }
        KillEffect killEffect = KillEffect.INSTANCE;
        if (killEffect != null) killEffect.cancelExternalMatrix();
        super.onDisable();
    }

    // ---- attack trigger (Dimasik onInteract, InteractEvent.POST -> AttackEvent) ----

    @EventInit
    public void onAttack(AttackEvent event) {
        if (event == null || event.getTarget() == null || mc.player == null || mc.world == null) return;
        Entity target = event.getTarget();
        if (target instanceof LivingEntity living) {
            HIT_TIMES.put(living.getId(), System.currentTimeMillis());
        }
        long now = System.currentTimeMillis();

        if (target instanceof LivingEntity living && living.isAlive()) {
            playSound();
            if (visual.get()) {
                if (mode.get("Сфера")) {
                    float partialTick = mc.getRenderTickCounter().getTickProgress(true);
                    Vec3d pos = getInterpolatedPos(living, partialTick)
                            .add(0.0, living.getHeight() / 1.55 / (living.isBaby() ? 2.25 : 1.0), 0.0);
                    sphereParticleList.add(new SphereParticle(pos, getDuration()));
                    while (sphereParticleList.size() > MAX_EFFECTS) sphereParticleList.remove(0);
                } else if (mode.get("Маркер")) {
                    Vec3d hitPoint = resolveHitPosition(mc.player, living);
                    markerList.add(new HitMarkerAnimation(hitPoint, now,
                            timePoyavleniya.get().longValue(), timePokaza.get().longValue(), timeIscheznoveniya.get().longValue()));
                    while (markerList.size() > MAX_EFFECTS) markerList.remove(0);
                } else {
                    Vec3d playerPos = new Vec3d(mc.player.getX(), mc.player.getY(), mc.player.getZ());
                    Vec3d sideDir = computeHitDirection(living, playerPos);
                    Vec3d hitPoint = resolveHitPosition(mc.player, living);
                    float sideYaw = (float) Math.toDegrees(Math.atan2(sideDir.x, sideDir.z));
                    shardList.add(new HitEffectShard(hitPoint, now, (float) (Math.random() * 360.0), sideYaw));
                    while (shardList.size() > MAX_EFFECTS) shardList.remove(0);
                }
            }
        }

        if (maceMatrix.get() && target instanceof LivingEntity living
                && mc.player.getMainHandStack().isOf(Items.MACE)
                && MaceItem.shouldDealAdditionalDamage(mc.player)) {
            synchronized (pendingMaceSmashes) {
                pendingMaceSmashes.add(new PendingMaceSmash(
                        living.getSteppingPos(), living.getEyePos(), now));
            }
        }
    }

    public float[] getSquish(int entityId) {
        Long hitTime = HIT_TIMES.get(entityId);
        if (hitTime == null) return null;
        long elapsed = System.currentTimeMillis() - hitTime;
        float animationDuration = squishDuration.get().floatValue();
        if (elapsed >= animationDuration) {
            HIT_TIMES.remove(entityId);
            return null;
        }
        float progress = elapsed / animationDuration;
        float squish = squishAmount.get().floatValue() * (float) Math.sin(progress * Math.PI);
        return new float[]{1.0F + squish * 0.5F, 1.0F - squish};
    }

    public static void onVanillaMaceSmashEffect(BlockPos effectPosition) {
        HitEffect hitEffect = INSTANCE;
        if (hitEffect != null && hitEffect.enable && effectPosition != null) {
            hitEffect.handleVanillaMaceSmashEffect(effectPosition);
        }
    }

    private void handleVanillaMaceSmashEffect(BlockPos effectPosition) {
        if (!maceMatrix.get()) return;
        long now = System.currentTimeMillis();
        Vec3d effectCenter = Vec3d.ofCenter(effectPosition);
        PendingMaceSmash matched = null;
        synchronized (pendingMaceSmashes) {
            java.util.Iterator<PendingMaceSmash> iterator = pendingMaceSmashes.iterator();
            while (iterator.hasNext()) {
                PendingMaceSmash pending = iterator.next();
                if (now - pending.attackedAt > MACE_SMASH_MATCH_WINDOW_MS) {
                    iterator.remove();
                    continue;
                }
                if (matched == null
                        && Vec3d.ofCenter(pending.targetPosition).squaredDistanceTo(effectCenter)
                        <= MACE_SMASH_MATCH_DISTANCE_SQUARED) {
                    matched = pending;
                    iterator.remove();
                }
            }
        }
        if (matched == null) return;
        KillEffect killEffect = KillEffect.INSTANCE;
        if (killEffect != null) killEffect.triggerMatrix(matched.targetEyePosition);
    }

    @EventInit
    public void onExternalMatrixUpdate(EventUpdate event) {
        KillEffect killEffect = KillEffect.INSTANCE;
        if (killEffect != null) killEffect.tickExternalMatrix();
    }

    @EventInit
    public void onExternalMatrixRender3D(EventRender3D event) {
        KillEffect killEffect = KillEffect.INSTANCE;
        if (killEffect != null && killEffect.isExternalMatrixActive()) {
            killEffect.onRender3D(event);
        }
    }

    @EventInit
    public void onExternalMatrixRender2D(EventScreen event) {
        KillEffect killEffect = KillEffect.INSTANCE;
        if (killEffect != null && killEffect.isExternalMatrixActive()) {
            killEffect.onRender2D(event);
        }
    }

    // ---- sound (Dimasik playSound / canTrigger / vanilla-sound suppression) ----

    private void playSound() {
        if (!hitSound.get() || mc.player == null || mc.getSoundManager() == null) return;
        boolean crit = canTrigger();
        float pitch = crit
                ? 1.1F + (float) (Math.random() * 0.2)
                : 1.0F + (float) (Math.random() * 0.12);
        SoundEvent soundEvent = crit ? SoundEvents.ENTITY_PLAYER_ATTACK_CRIT : SoundEvents.ENTITY_PLAYER_ATTACK_STRONG;
        playingSelfSound = true;
        try {
            mc.getSoundManager().play(new PositionedSoundInstance(
                    soundEvent,
                    SoundCategory.PLAYERS,
                    volume.get().floatValue(),
                    pitch,
                    mc.player.getRandom(),
                    mc.player.getX(),
                    mc.player.getY(),
                    mc.player.getZ()));
        } finally {
            playingSelfSound = false;
        }
    }

    private boolean canTrigger() {
        return mc.player != null
                && mc.player.fallDistance > 0.0
                && !mc.player.isOnGround()
                && !mc.player.isClimbing()
                && !mc.player.isTouchingWater()
                && !mc.player.hasStatusEffect(StatusEffects.BLINDNESS)
                && !mc.player.hasVehicle();
    }

    public static boolean isHitSound(SoundEvent soundEvent) {
        return !playingSelfSound && soundEvent != null && isAttackSound(soundEvent.id());
    }

    public static boolean shouldCancelSound(SoundInstance soundInstance) {
        return !playingSelfSound && soundInstance != null && isAttackSound(soundInstance.getId());
    }

    private static boolean isAttackSound(Identifier identifier) {
        if (identifier != null && "minecraft".equals(identifier.getNamespace())
                && identifier.getPath().startsWith("entity.player.attack")) {
            HitEffect hitEffect = INSTANCE;
            return hitEffect != null && hitEffect.enable && hitEffect.hitSound.get();
        }
        return false;
    }

    // ---- render dispatch (Dimasik onWorldRender2: sphere > marker > bubble) ----

    @EventInit
    public void onRender3D(EventRender3D event) {
        if (mc.player == null || mc.world == null) return;
        if (!visual.get()) {
            shardList.clear();
            sphereParticleList.clear();
            markerList.clear();
            return;
        }
        if (shardList.isEmpty() && sphereParticleList.isEmpty() && markerList.isEmpty()) return;

        while (shardList.size() > MAX_EFFECTS) shardList.remove(0);
        while (sphereParticleList.size() > MAX_EFFECTS) sphereParticleList.remove(0);
        while (markerList.size() > MAX_EFFECTS) markerList.remove(0);

        if (mode.get("Сфера")) {
            shardList.clear();
            markerList.clear();
            renderSpheres(event);
        } else if (mode.get("Маркер")) {
            shardList.clear();
            sphereParticleList.clear();
            renderMarkers(event);
        } else {
            sphereParticleList.clear();
            markerList.clear();
            renderShards(event);
        }
    }

    /** Bubble mode (Dimasik renderShards). */
    private void renderShards(EventRender3D event) {
        if (shardList.isEmpty()) return;
        MatrixStack stack = event.getMatrixStack();
        Vec3d cameraPos = event.getCameraPos();
        long now = System.currentTimeMillis();
        if (bubbleAllocator == null) bubbleAllocator = new BufferAllocator(65536);
        if (bubbleImmediate == null) bubbleImmediate = VertexConsumerProvider.immediate(bubbleAllocator);
        VertexConsumer buffer = bubbleImmediate.getBuffer(BUBBLE_LAYER);
        for (HitEffectShard shard : shardList) {
            float progress = (float) (now - shard.spawnTime()) / (float) LIFE_MS;
            if (progress >= 1.0F) continue;
            float inPhase = MathHelper.clamp(progress / 0.22F, 0.0F, 1.0F);
            float outPhase = MathHelper.clamp((progress - 0.225F) / 0.4F, 0.0F, 1.0F);
            float scaleIn = inPhase * inPhase * (3.0F - 2.0F * inPhase);
            float scaleOut = 1.0F - outPhase * outPhase;
            float scale = 0.02F + 1.55F * scaleIn * scaleOut;
            float alpha = 1.0F - outPhase * outPhase * outPhase;
            float rotation = (float) (now - shard.spawnTime()) / 1.5F + shard.spinSeed();
            Vec3d rel = shard.pos().subtract(cameraPos);
            int color = withAlpha(getEffectColor(0), alpha);
            stack.push();
            stack.translate(rel.x, rel.y, rel.z);
            stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(shard.sideYaw()));
            stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-210.0F));
            stack.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rotation));
            drawTexturedQuad(stack, buffer, -scale * 0.5F, -scale * 0.5F, scale, scale, color);
            stack.pop();
        }
        bubbleImmediate.draw();
        shardList.removeIf(shard -> (float) (now - shard.spawnTime()) / (float) LIFE_MS >= 1.0F);
    }

    /** Marker mode (Dimasik render). */
    private void renderMarkers(EventRender3D event) {
        if (markerList.isEmpty()) return;
        MatrixStack stack = event.getMatrixStack();
        Vec3d cameraPos = event.getCameraPos();
        long now = System.currentTimeMillis();
        RenderLayer layer = glow.get() ? MARKER_GLOW_LAYER : MARKER_NORMAL_LAYER;
        if (markerAllocator == null) markerAllocator = new BufferAllocator(65536);
        if (markerImmediate == null) markerImmediate = VertexConsumerProvider.immediate(markerAllocator);
        VertexConsumer buffer = markerImmediate.getBuffer(layer);
        Iterator<HitMarkerAnimation> iterator = markerList.iterator();
        while (iterator.hasNext()) {
            HitMarkerAnimation marker = iterator.next();
            if (marker.isExpired(now)) {
                iterator.remove();
                continue;
            }
            float progress = marker.getAlpha(now);
            if (progress <= 0.01F) continue;
            float markerSize = sizeMarkera.get().floatValue();
            if (scaleAnim.get()) markerSize *= marker.getScaleMultiplier(now);
            Vec3d rel = marker.position.subtract(cameraPos);
            int color = withAlpha(getEffectColor(0), progress);
            drawBillboard(buffer, stack, rel.x, rel.y, rel.z, markerSize, markerSize,
                    mc.gameRenderer.getCamera().getYaw(), mc.gameRenderer.getCamera().getPitch(), 0.0F, color);
        }
        markerImmediate.draw();
    }

    /**
     * Sphere mode (Dimasik onWorldRender + flushDrawCalls): one hit_sphere billboard
     * per particle, uniform Data = (progress, alpha, fadeMode, time+count),
     * Tint = (rgb, shatterDt). Submitted one particle per manual GPU pass.
     * Corners are built in camera-relative world space and baked with the event
     * stack's modelView matrix, as Dimasik bakes poseStack.last().pose().
     */
    private void renderSpheres(EventRender3D event) {
        if (sphereParticleList.isEmpty()) return;
        Framebuffer framebuffer = mc.getFramebuffer();
        if (framebuffer == null) return;
        if (sphereAllocator == null) sphereAllocator = new BufferAllocator(65536);

        MatrixStack stack = event.getMatrixStack();
        Matrix4f poseMatrix = stack.peek().getPositionMatrix();
        Vec3d cameraPos = event.getCameraPos();
        Quaternionf cameraRotation = event.getCameraRotation();
        Vector3f rightF = new Vector3f(1.0F, 0.0F, 0.0F);
        cameraRotation.transform(rightF);
        Vector3f upF = new Vector3f(0.0F, 1.0F, 0.0F);
        cameraRotation.transform(upF);
        Vec3d right = new Vec3d(rightF.x, rightF.y, rightF.z);
        Vec3d up = new Vec3d(upF.x, upF.y, upF.z);

        long now = System.currentTimeMillis();
        String fadeMode = getFadeModeName();
        float effectScale = getEffectScale(fadeMode);
        float timeBase = (float) (now % 100000L) / 1000.0F;
        ArrayList<OrbitQuad> orbitQuads = new ArrayList<>();

        Iterator<SphereParticle> iterator = sphereParticleList.iterator();
        while (iterator.hasNext()) {
            SphereParticle particle = iterator.next();
            float progress = Math.min(1.0F, (float) (now - particle.time) / particle.value);
            if (progress >= 1.0F) {
                iterator.remove();
                continue;
            }
            float alpha = progress < 0.15F ? progress / 0.15F : 1.0F - (progress - 0.15F) / 0.85F;
            alpha = MathHelper.clamp(alpha, 0.0F, 1.0F);
            alpha *= alpha;
            if (alpha <= 0.01F) continue;

            float fadePhase = progress > 0.15F ? (progress - 0.15F) / 0.85F : 0.0F;
            double diameter = (0.4 + progress * 1.2) * size.get().floatValue();
            double baseHalf = diameter * 0.5;
            double halfSize = baseHalf;
            boolean shatter = false;
            float shatterDt = 0.0F;
            Vec3d axisRight = right;
            Vec3d axisUp = up;

            if (fadeMode.equals("Разлом")) {
                float inPhase = Math.min(1.0F, progress / 0.15F);
                if (progress < 0.65F) {
                    alpha = inPhase;
                } else {
                    shatterDt = (progress - 0.65F) / 0.35F;
                    alpha = (1.0F - shatterDt) * (1.0F - shatterDt);
                    shatter = true;
                }
            } else if (fadePhase > 0.0F) {
                if (fadeMode.equals("Сжатие")) {
                    halfSize = baseHalf * (1.0 - fadePhase);
                } else if (fadeMode.equals("Спираль")) {
                    halfSize = baseHalf * (1.0 - fadePhase * 0.85);
                    double angle = fadePhase * fadePhase * Math.toRadians(720.0);
                    double cos = Math.cos(angle);
                    double sin = Math.sin(angle);
                    axisRight = right.multiply(cos).add(up.multiply(sin));
                    axisUp = right.multiply(-sin).add(up.multiply(cos));
                }
            }

            Vec3d relCenter = particle.position.subtract(cameraPos);
            int tintColor = getEffectColor(particle.count * 40);

            BufferBuilder builder = new BufferBuilder(sphereAllocator,
                    VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
            if (shatter) {
                double spread = 2.0 * halfSize;
                double drop = shatterDt * shatterDt * 1.8;
                for (UvCell cell : UV_TABLE) {
                    double offsetX = (cell.cv() - 0.5) * spread + cell.spin() * 0.18 * shatterDt;
                    double offsetY = (cell.cu() - 0.5) * spread;
                    Vec3d cellCenter = relCenter
                            .add(right.multiply(offsetX))
                            .add(up.multiply(offsetY))
                            .add(0.0, -drop, 0.0);
                    double shardHalf = halfSize * 0.32 * (0.6 + 0.5 * Math.abs(cell.spin()));
                    float shardAlpha = alpha * (1.0F - shatterDt * 0.35F);
                    renderSphereQuad(builder, poseMatrix, cellCenter, right, up, shardHalf, withAlpha(tintColor, shardAlpha));
                }
            } else {
                renderSphereQuad(builder, poseMatrix, relCenter, axisRight, axisUp, halfSize, withAlpha(tintColor, alpha));
            }
            BuiltBuffer built = builder.end();
            if (built == null) continue;

            Vector4f tint = toVector4f(tintColor);
            ByteBuffer uniformBytes;
            try (MemoryStack mem = MemoryStack.stackPush()) {
                uniformBytes = Std140Builder.onStack(mem, 32)
                        .putVec4(progress, alpha, effectScale, timeBase + particle.count)
                        .putVec4(tint.x, tint.y, tint.z, shatterDt)
                        .get().duplicate();
            }

            GpuBuffer vertexBuffer = null;
            GpuBuffer uniformBuffer = null;
            try {
                var params = built.getDrawParameters();
                if (params.indexCount() == 0) continue;
                var device = RenderSystem.getDevice();
                vertexBuffer = device.createBuffer(() -> "vesence-hit-sphere-verts",
                        GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, built.getBuffer().duplicate());
                uniformBuffer = device.createBuffer(() -> "vesence-hit-sphere-uniforms",
                        GpuBuffer.USAGE_UNIFORM, uniformBytes);
                var sequential = RenderSystem.getSequentialBuffer(VertexFormat.DrawMode.QUADS);
                GpuBuffer indexBuffer = sequential.getIndexBuffer(params.indexCount());
                CommandEncoder encoder = device.createCommandEncoder();
                RenderPass pass = encoder.createRenderPass(() -> "hitSpheres",
                        framebuffer.getColorAttachmentView(), OptionalInt.empty(),
                        framebuffer.getDepthAttachmentView(), OptionalDouble.empty());
                try {
                    RenderSystem.bindDefaultUniforms(pass);
                    pass.setPipeline(SPHERE_PIPELINE);
                    pass.setUniform("HitSphere", uniformBuffer.slice());
                    pass.setVertexBuffer(0, vertexBuffer);
                    pass.setIndexBuffer(indexBuffer, sequential.getIndexType());
                    pass.drawIndexed(params.indexCount(), 1, 0, 0);
                } finally {
                    pass.close();
                }
            } catch (Throwable error) {
                System.err.println("[RealClient] HitEffect sphere error: " + error);
                sphereParticleList.clear();
            } finally {
                if (vertexBuffer != null) vertexBuffer.close();
                if (uniformBuffer != null) uniformBuffer.close();
                built.close();
            }

            if (moreEffects.get() && !shatter) {
                orbitQuads.add(new OrbitQuad(relCenter, halfSize, withAlpha(tintColor, alpha * 0.8F), particle.count));
            }
        }

        if (!orbitQuads.isEmpty()) {
            renderOrbitQuads(poseMatrix, right, up, orbitQuads, now);
        }
    }

    /** "Больше эффектов" bloom orbit quads (Dimasik onWorldRender tail). */
    private void renderOrbitQuads(Matrix4f poseMatrix, Vec3d right, Vec3d up, ArrayList<OrbitQuad> quads, long now) {
        if (bloomAllocator == null) bloomAllocator = new BufferAllocator(65536);
        if (bloomImmediate == null) bloomImmediate = VertexConsumerProvider.immediate(bloomAllocator);
        VertexConsumer buffer = bloomImmediate.getBuffer(BLOOM_LAYER);
        float baseAngle = (float) (now % 3600L) / 3600.0F * 360.0F;
        for (OrbitQuad quad : quads) {
            double orbitRadius = quad.halfSize() * 1.35;
            double orbitHalf = quad.halfSize() * 0.22;
            for (int i = 0; i < 6; i++) {
                double angle = Math.toRadians(baseAngle + i * 60.0 + quad.seed() * 37.0);
                Vec3d center = quad.center()
                        .add(right.multiply(Math.cos(angle) * orbitRadius))
                        .add(up.multiply(Math.sin(angle) * orbitRadius));
                drawOrbitQuad(buffer, poseMatrix, center, right, up, orbitHalf, quad.color());
            }
        }
        bloomImmediate.draw();
    }

    private void renderSphereQuad(BufferBuilder builder, Matrix4f poseMatrix, Vec3d center, Vec3d axisRight, Vec3d axisUp, double halfSize, int color) {
        double d = halfSize * 1.15;
        Vec3d corner1 = center.subtract(axisRight.multiply(d)).subtract(axisUp.multiply(d));
        Vec3d corner2 = center.add(axisRight.multiply(d)).subtract(axisUp.multiply(d));
        Vec3d corner3 = center.add(axisRight.multiply(d)).add(axisUp.multiply(d));
        Vec3d corner4 = center.subtract(axisRight.multiply(d)).add(axisUp.multiply(d));
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int a = (color >> 24) & 0xFF;
        builder.vertex(poseMatrix, (float) corner1.x, (float) corner1.y, (float) corner1.z).texture(0.0F, 1.0F).color(r, g, b, a);
        builder.vertex(poseMatrix, (float) corner2.x, (float) corner2.y, (float) corner2.z).texture(1.0F, 1.0F).color(r, g, b, a);
        builder.vertex(poseMatrix, (float) corner3.x, (float) corner3.y, (float) corner3.z).texture(1.0F, 0.0F).color(r, g, b, a);
        builder.vertex(poseMatrix, (float) corner4.x, (float) corner4.y, (float) corner4.z).texture(0.0F, 0.0F).color(r, g, b, a);
    }

    private void drawOrbitQuad(VertexConsumer buffer, Matrix4f poseMatrix, Vec3d center, Vec3d axisRight, Vec3d axisUp, double halfSize, int color) {
        Vec3d scaledRight = axisRight.multiply(halfSize);
        Vec3d scaledUp = axisUp.multiply(halfSize);
        Vec3d corner1 = center.subtract(scaledRight).subtract(scaledUp);
        Vec3d corner2 = center.add(scaledRight).subtract(scaledUp);
        Vec3d corner3 = center.add(scaledRight).add(scaledUp);
        Vec3d corner4 = center.subtract(scaledRight).add(scaledUp);
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int a = (color >> 24) & 0xFF;
        buffer.vertex(poseMatrix, (float) corner1.x, (float) corner1.y, (float) corner1.z).texture(0.0F, 1.0F).color(r, g, b, a);
        buffer.vertex(poseMatrix, (float) corner2.x, (float) corner2.y, (float) corner2.z).texture(1.0F, 1.0F).color(r, g, b, a);
        buffer.vertex(poseMatrix, (float) corner3.x, (float) corner3.y, (float) corner3.z).texture(1.0F, 0.0F).color(r, g, b, a);
        buffer.vertex(poseMatrix, (float) corner4.x, (float) corner4.y, (float) corner4.z).texture(0.0F, 0.0F).color(r, g, b, a);
    }

    private int drawBillboard(VertexConsumer buffer, MatrixStack stack, double x, double y, double z,
                              float width, float height, float yaw, float pitch, float roll, int color) {
        float halfWidth = width * 0.5F;
        float halfHeight = height * 0.5F;
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int a = (color >> 24) & 0xFF;
        stack.push();
        stack.translate(x, y, z);
        stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-yaw));
        stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(pitch));
        stack.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(roll));
        Matrix4f matrix = stack.peek().getPositionMatrix();
        buffer.vertex(matrix, -halfWidth, -halfHeight, 0.0F).texture(0.0F, 1.0F).color(r, g, b, a);
        buffer.vertex(matrix, -halfWidth, halfHeight, 0.0F).texture(0.0F, 0.0F).color(r, g, b, a);
        buffer.vertex(matrix, halfWidth, halfHeight, 0.0F).texture(1.0F, 0.0F).color(r, g, b, a);
        buffer.vertex(matrix, halfWidth, -halfHeight, 0.0F).texture(1.0F, 1.0F).color(r, g, b, a);
        stack.pop();
        return 4;
    }

    private void drawTexturedQuad(MatrixStack stack, VertexConsumer buffer, float x, float y, float width, float height, int color) {
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int a = (color >> 24) & 0xFF;
        if (a <= 0) return;
        Matrix4f mat = stack.peek().getPositionMatrix();
        buffer.vertex(mat, x, y, 0.0F).texture(0.0F, 0.0F).color(r, g, b, a);
        buffer.vertex(mat, x, y + height, 0.0F).texture(0.0F, 1.0F).color(r, g, b, a);
        buffer.vertex(mat, x + width, y + height, 0.0F).texture(1.0F, 1.0F).color(r, g, b, a);
        buffer.vertex(mat, x + width, y, 0.0F).texture(1.0F, 0.0F).color(r, g, b, a);
    }

    // ---- helpers (Dimasik getDuration / getEffectColor / positions) ----

    private float getDuration() {
        float attackScale = mc.player == null ? 1.0F : mc.player.getAttackCooldownProgress(0.0F);
        float base = attackScale > 0.8F ? 1100.0F : 750.0F;
        return Math.max(base * (dlitelnostMs.get().floatValue() / 450.0F) / Math.max(speed.get().floatValue(), 0.05F), 80.0F);
    }

    private int getEffectColor(int offset) {
        if (autoColorUnder.get()) {
            return Renderer2D.ColorUtil.getClientColor();
        }
        int color1 = presetColor(colorPreset.get());
        if (!mode.get("Пузырь") && !mode.get("Сфера")) {
            return color1;
        }
        int color2 = presetColor(colorPreset2.get());
        float factor = (float) (Math.sin((float) System.currentTimeMillis() / 300.0F + offset * 0.05F) + 1.0) * 0.5F;
        return lerpColor(color1, color2, factor);
    }

    private int presetColor(String preset) {
        return switch (preset) {
            case "Purple" -> 0xFFA855F7;
            case "Red" -> 0xFFFF4D4D;
            case "Green" -> 0xFF4DFF88;
            case "Blue" -> 0xFF4DA6FF;
            case "Gold" -> 0xFFFFC14D;
            case "Cyan" -> 0xFF4DFFF2;
            default -> Renderer2D.ColorUtil.getClientColor();
        };
    }

    private String getFadeModeName() {
        if (propadanie.get("Разлом")) return "Разлом";
        if (propadanie.get("Сжатие")) return "Сжатие";
        if (propadanie.get("Спираль")) return "Спираль";
        return "Альфа";
    }

    private static float getEffectScale(String fadeMode) {
        return switch (fadeMode) {
            case "Разлом" -> 1.0F;
            case "Сжатие" -> 2.0F;
            case "Спираль" -> 3.0F;
            default -> 0.0F;
        };
    }

    private static int withAlpha(int color, float alpha) {
        int a = (int) (MathHelper.clamp(alpha, 0.0F, 1.0F) * 255.0F);
        return (color & 0x00FFFFFF) | (a << 24);
    }

    private static int lerpColor(int color1, int color2, float factor) {
        int a = (int) MathHelper.lerp(factor, (color1 >> 24) & 0xFF, (color2 >> 24) & 0xFF);
        int r = (int) MathHelper.lerp(factor, (color1 >> 16) & 0xFF, (color2 >> 16) & 0xFF);
        int g = (int) MathHelper.lerp(factor, (color1 >> 8) & 0xFF, (color2 >> 8) & 0xFF);
        int b = (int) MathHelper.lerp(factor, color1 & 0xFF, color2 & 0xFF);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static Vector4f toVector4f(int color) {
        return new Vector4f(
                ((color >> 16) & 0xFF) / 255.0F,
                ((color >> 8) & 0xFF) / 255.0F,
                (color & 0xFF) / 255.0F,
                ((color >> 24) & 0xFF) / 255.0F);
    }

    private static float easeOutCubic(float x) {
        float var1 = 1.0F - x;
        return 1.0F - var1 * var1 * var1;
    }

    private static float cube(float x) {
        return x * x * x;
    }

    private static float easeOutBack(float x) {
        float clamped = MathHelper.clamp(x, 0.0F, 1.0F);
        float c1 = 1.70158F;
        float c3 = c1 + 1.0F;
        return 1.0F + c3 * (float) Math.pow(clamped - 1.0F, 3.0) + c1 * (float) Math.pow(clamped - 1.0F, 2.0);
    }

    private static Vec3d getInterpolatedPos(Entity entity, float partialTick) {
        return new Vec3d(
                MathHelper.lerp(partialTick, entity.lastRenderX, entity.getX()),
                MathHelper.lerp(partialTick, entity.lastRenderY, entity.getY()),
                MathHelper.lerp(partialTick, entity.lastRenderZ, entity.getZ()));
    }

    private Vec3d computeHitDirection(LivingEntity target, Vec3d attackerPos) {
        Vec3d dir = attackerPos.subtract(new Vec3d(target.getX(), target.getY(), target.getZ()));
        dir = new Vec3d(dir.x, 0.0, dir.z);
        if (dir.lengthSquared() < 1.0E-4) {
            Vec3d fallback = target.getRotationVector();
            dir = new Vec3d(fallback.x, 0.0, fallback.z);
        }
        if (dir.lengthSquared() < 1.0E-4) dir = new Vec3d(0.0, 0.0, 1.0);
        return dir.normalize();
    }

    private Vec3d resolveHitPosition(Entity attacker, Entity target) {
        Vec3d fallback = new Vec3d(target.getX(), target.getY() + target.getHeight() / 2.0, target.getZ());
        if (attacker == null) return fallback;
        Vec3d eyePos = attacker.getCameraPosVec(1.0F);
        Vec3d lookVec = attacker.getRotationVec(1.0F);
        Vec3d targetCenter = target.getBoundingBox().getCenter();
        double distance = Math.max(eyePos.distanceTo(targetCenter) + 1.0, 6.0);
        Vec3d reachPos = eyePos.add(lookVec.multiply(distance));
        return target.getBoundingBox().raycast(eyePos, reachPos)
                .orElseGet(() -> eyePos.add(lookVec.multiply(eyePos.distanceTo(targetCenter))));
    }

    /** Dimasik buildUvTable: seeded 4x4 jittered grid (Random(48879)). */
    private static UvCell[] buildUvTable() {
        int grid = 4;
        float[][][] table = new float[grid + 1][grid + 1][2];
        Random random = new Random(48879L);
        for (int x = 0; x <= grid; x++) {
            for (int y = 0; y <= grid; y++) {
                float u = (float) x / grid;
                float v = (float) y / grid;
                if (x > 0 && x < grid && y > 0 && y < grid) {
                    u += (random.nextFloat() - 0.5F) * (0.65F / grid);
                    v += (random.nextFloat() - 0.5F) * (0.65F / grid);
                }
                table[x][y][0] = v;
                table[x][y][1] = u;
            }
        }
        UvCell[] cells = new UvCell[grid * grid];
        int index = 0;
        for (int x = 0; x < grid; x++) {
            for (int y = 0; y < grid; y++) {
                float cu = (table[x][y][0] + table[x + 1][y][0] + table[x + 1][y + 1][0] + table[x][y + 1][0]) / 4.0F;
                float cv = (table[x][y][1] + table[x + 1][y][1] + table[x + 1][y + 1][1] + table[x][y + 1][1]) / 4.0F;
                float spin = (random.nextFloat() - 0.5F) * 2.0F;
                cells[index++] = new UvCell(cu, cv, spin);
            }
        }
        return cells;
    }

    private record HitEffectShard(Vec3d pos, long spawnTime, float spinSeed, float sideYaw) {
    }

    private record UvCell(float cu, float cv, float spin) {
    }

    private record OrbitQuad(Vec3d center, double halfSize, int color, int seed) {
    }

    private record PendingMaceSmash(BlockPos targetPosition, Vec3d targetEyePosition, long attackedAt) {
    }

    private static final class SphereParticle {
        final Vec3d position;
        final float value;
        final int count;
        final long time = System.currentTimeMillis();

        SphereParticle(Vec3d position, float value) {
            this.position = position;
            this.value = value;
            this.count = sphereParticleCounter++;
        }
    }

    /** Dimasik HitEffectAnimation: getAlpha is the opacity envelope, getScaleMultiplier the "Масштаб-анимация" envelope. */
    static class HitMarkerAnimation {
        final Vec3d position;
        final long birthTime;
        final long fadeInTime;
        final long displayTime;
        final long fadeOutTime;

        HitMarkerAnimation(Vec3d position, long birthTime, long fadeInTime, long displayTime, long fadeOutTime) {
            this.position = position;
            this.birthTime = birthTime;
            this.fadeInTime = fadeInTime;
            this.displayTime = displayTime;
            this.fadeOutTime = fadeOutTime;
        }

        boolean isExpired(long now) {
            return now - birthTime >= fadeInTime + displayTime + fadeOutTime;
        }

        float getAlpha(long now) {
            long elapsed = now - birthTime;
            if (elapsed < fadeInTime) {
                return easeOutCubic((float) elapsed / (float) Math.max(fadeInTime, 1L));
            }
            if (elapsed < fadeInTime + displayTime) {
                return 1.0F;
            }
            long fadeOutElapsed = elapsed - fadeInTime - displayTime;
            float fadeOutProgress = Math.min(1.0F, (float) fadeOutElapsed / (float) Math.max(fadeOutTime, 1L));
            return 1.0F - cube(fadeOutProgress);
        }

        float getScaleMultiplier(long now) {
            long elapsed = now - birthTime;
            if (elapsed < fadeInTime) {
                return 0.5F + 0.5F * easeOutBack((float) elapsed / (float) Math.max(fadeInTime, 1L));
            }
            if (elapsed < fadeInTime + displayTime) {
                return 1.0F;
            }
            long fadeOutElapsed = elapsed - fadeInTime - displayTime;
            float fadeOutProgress = Math.min(1.0F, (float) fadeOutElapsed / (float) Math.max(fadeOutTime, 1L));
            return 1.0F - 0.3F * cube(fadeOutProgress);
        }
    }
}
