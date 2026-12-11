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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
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
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Items;
import net.minecraft.item.MaceItem;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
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
import vesence.utils.render.ColorUtil;

/**
 * Hit effects ported from Dimasik's HitEffect: bubble / shader sphere (hit_sphere.fsh with
 * crack dissolve) / hit marker at the hit point on attack, plus the model squish animation
 * and mace matrix trigger kept from our previous HitVisuals module.
 */
@IModule(name = "HitEffect", description = "Эффекты при ударе", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class HitEffect extends Module {
    public static HitEffect INSTANCE;

    private static final long MACE_SMASH_MATCH_WINDOW_MS = 2000L;
    private static final double MACE_SMASH_MATCH_DISTANCE_SQUARED = 4.0D;
    private static final long LIFE_MS = 1600L;

    private static final Identifier BUBBLE_TEXTURE = Identifier.of("vesence", "textures/hitbubble/bubble.png");
    private static final Identifier CROSS_TEXTURE = Identifier.of("vesence", "textures/cross/cross.png");

    private static final Identifier SPHERE_SHADER = Identifier.of("vesence", "hit_sphere");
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

    // ---- settings (Dimasik HitEffect) ----
    private final BooleanSetting visual = new BooleanSetting("Визуал", true);
    private final MultiBooleanSetting mode = (MultiBooleanSetting) new MultiBooleanSetting("Режим",
            new BooleanSetting("Пузырь", true),
            new BooleanSetting("Сфера", true),
            new BooleanSetting("Маркер", true))
            .hidden(() -> !visual.get());
    private final SliderSetting speed = (SliderSetting) new SliderSetting("Скорость", 1.0, 0.3, 2.0, 0.1)
            .hidden(() -> !visual.get() || !mode.get("Сфера"));
    private final SliderSetting durationMs = (SliderSetting) new SliderSetting("Длительность", 900.0, 300.0, 2000.0, 50.0)
            .hidden(() -> !visual.get() || !mode.get("Сфера"));
    private final SliderSetting sphereSize = (SliderSetting) new SliderSetting("Размер сферы", 1.2, 0.4, 2.5, 0.05)
            .hidden(() -> !visual.get() || !mode.get("Сфера"));
    private final SliderSetting markerSize = (SliderSetting) new SliderSetting("Размер маркера", 0.5, 0.1, 2.0, 0.05)
            .hidden(() -> !visual.get() || !mode.get("Маркер"));
    private final SliderSetting fadeInTime = (SliderSetting) new SliderSetting("Время появления", 100.0, 50.0, 500.0, 10.0)
            .hidden(() -> !visual.get() || !mode.get("Маркер"));
    private final SliderSetting displayTime = (SliderSetting) new SliderSetting("Время показа", 300.0, 100.0, 1000.0, 50.0)
            .hidden(() -> !visual.get() || !mode.get("Маркер"));
    private final SliderSetting fadeOutTime = (SliderSetting) new SliderSetting("Время исчезновения", 200.0, 50.0, 500.0, 10.0)
            .hidden(() -> !visual.get() || !mode.get("Маркер"));
    private final BooleanSetting scaleAnim = (BooleanSetting) new BooleanSetting("Анимация масштаба", true)
            .hidden(() -> !visual.get() || !mode.get("Маркер"));
    private final BooleanSetting glow = (BooleanSetting) new BooleanSetting("Свечение", true)
            .hidden(() -> !visual.get() || !mode.get("Маркер"));
    private final BooleanSetting moreEffects = new BooleanSetting("Больше эффектов", true);
    private final BooleanSetting autoColorUnder = new BooleanSetting("Авто цвет под тему", true);
    private final ModeSetting colorPreset = (ModeSetting) new ModeSetting("Цвет", "Theme",
            "Theme", "Purple", "Red", "Green", "Blue", "Gold", "Cyan")
            .hidden(() -> autoColorUnder.get());

    // ---- squish animation (kept from HitVisuals, used by LivingEntityRendererMixin) ----
    private final TitleSetting hitAnimationTitle = new TitleSetting("HitAnimation");
    public final SliderSetting squishDuration = new SliderSetting("Длительность сжатия", 250.0, 50.0, 600.0, 10.0);
    public final SliderSetting squishAmount = new SliderSetting("Сила сжатия", 0.35, 0.05, 0.7, 0.05);
    public static final Map<Integer, Long> HIT_TIMES = new ConcurrentHashMap<>();
    public final BooleanSetting maceMatrix = new BooleanSetting("Matrix при сильном ударе булавой", true);

    private final CopyOnWriteArrayList<HitBubble> bubbles = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<SphereHit> spheres = new CopyOnWriteArrayList<>();
    private final ArrayList<HitMarkerData> hitMarkers = new ArrayList<>();
    private final ArrayList<PendingMaceSmash> pendingMaceSmashes = new ArrayList<>();

    private BufferAllocator bubbleAllocator;
    private VertexConsumerProvider.Immediate bubbleImmediate;
    private BufferAllocator markerAllocator;
    private VertexConsumerProvider.Immediate markerImmediate;
    private BufferAllocator sphereAllocator;

    public HitEffect() {
        INSTANCE = this;
        addSettings(new Setting[]{
                visual, mode, speed, durationMs, sphereSize, markerSize,
                fadeInTime, displayTime, fadeOutTime, scaleAnim, glow, moreEffects,
                autoColorUnder, colorPreset,
                hitAnimationTitle, squishDuration, squishAmount, maceMatrix
        });
    }

    @Override
    public void onDisable() {
        bubbles.clear();
        spheres.clear();
        HIT_TIMES.clear();
        synchronized (hitMarkers) {
            hitMarkers.clear();
        }
        synchronized (pendingMaceSmashes) {
            pendingMaceSmashes.clear();
        }
        if (bubbleAllocator != null) { bubbleAllocator.close(); bubbleAllocator = null; }
        bubbleImmediate = null;
        if (markerAllocator != null) { markerAllocator.close(); markerAllocator = null; }
        markerImmediate = null;
        if (sphereAllocator != null) { sphereAllocator.close(); sphereAllocator = null; }
        KillEffect killEffect = KillEffect.INSTANCE;
        if (killEffect != null) killEffect.cancelExternalMatrix();
        super.onDisable();
    }

    // ---- attack trigger ----

    @EventInit
    public void onAttack(AttackEvent event) {
        if (event == null || event.getTarget() == null || mc.player == null || mc.world == null) return;
        Entity target = event.getTarget();
        if (target instanceof LivingEntity living) {
            HIT_TIMES.put(living.getId(), System.currentTimeMillis());
        }
        long now = System.currentTimeMillis();
        Vec3d hitPos = resolveHitPosition(mc.player, target);

        if (visual.get()) {
            if (mode.get("Пузырь")) {
                Vec3d sideDir = target instanceof LivingEntity living
                        ? getHitSideDirection(living, mc.player.getEntityPos())
                        : new Vec3d(0, 0, 1);
                Vec3d bubblePos = target instanceof LivingEntity living
                        ? getHitPosition(living, sideDir) : hitPos;
                bubbles.add(new HitBubble(bubblePos, now,
                        (float) (Math.random() * 360.0),
                        (float) Math.toDegrees(Math.atan2(sideDir.x, sideDir.z))));
            }
            if (mode.get("Сфера")) {
                spheres.add(new SphereHit(hitPos, now, 0.0F, 1.0F, 0.0F));
                if (moreEffects.get()) {
                    spheres.add(new SphereHit(hitPos.add(0.14, 0.1, -0.1), now + 90L, 0.35F, 0.7F, 0.5F));
                    spheres.add(new SphereHit(hitPos.add(-0.12, -0.06, 0.12), now + 180L, 0.7F, 0.45F, 2.0F));
                }
            }
            if (mode.get("Маркер")) {
                synchronized (hitMarkers) {
                    hitMarkers.add(new HitMarkerData(hitPos, now,
                            fadeInTime.get().longValue(), displayTime.get().longValue(), fadeOutTime.get().longValue()));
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

    // ---- render ----

    @EventInit
    public void onRender3D(EventRender3D event) {
        if (mc.player == null || mc.world == null) return;
        long now = System.currentTimeMillis();
        bubbles.removeIf(b -> now - b.spawnTime >= LIFE_MS);
        spheres.removeIf(s -> now - s.spawnTime >= sphereLifeMs());
        synchronized (hitMarkers) {
            hitMarkers.removeIf(HitMarkerData::isDead);
        }
        if (bubbles.isEmpty() && spheres.isEmpty() && hitMarkers.isEmpty()) return;

        MatrixStack stack = event.getMatrixStack();
        Vec3d cameraPos = mc.gameRenderer.getCamera().getCameraPos();

        if (!bubbles.isEmpty()) {
            if (bubbleAllocator == null) bubbleAllocator = new BufferAllocator(65536);
            if (bubbleImmediate == null) bubbleImmediate = VertexConsumerProvider.immediate(bubbleAllocator);
            VertexConsumer buffer = bubbleImmediate.getBuffer(BUBBLE_LAYER);
            for (HitBubble bubble : bubbles) renderSingleBubble(stack, buffer, cameraPos, bubble, now);
            bubbleImmediate.draw();
        }

        if (!hitMarkers.isEmpty()) {
            renderMarkers(stack, cameraPos);
        }

        if (!spheres.isEmpty()) {
            renderSpheres(stack, cameraPos, now);
        }
    }

    private long sphereLifeMs() {
        return Math.max(1L, (long) (durationMs.get().doubleValue() / Math.max(0.05, speed.get().doubleValue())));
    }

    private int effectColor() {
        if (autoColorUnder.get()) return Renderer2D.ColorUtil.getClientColor();
        return switch (colorPreset.get()) {
            case "Purple" -> 0xFFA855F7;
            case "Red" -> 0xFFFF4D4D;
            case "Green" -> 0xFF4DFF88;
            case "Blue" -> 0xFF4DA6FF;
            case "Gold" -> 0xFFFFC14D;
            case "Cyan" -> 0xFF4DFFF2;
            default -> Renderer2D.ColorUtil.getClientColor();
        };
    }

    private void renderSpheres(MatrixStack stack, Vec3d cameraPos, long now) {
        Framebuffer framebuffer = mc.getFramebuffer();
        if (framebuffer == null) return;
        if (sphereAllocator == null) sphereAllocator = new BufferAllocator(65536);
        int tint = effectColor();
        float timeSeconds = (float) System.nanoTime() / 1.0E9F;

        for (SphereHit hit : spheres) {
            long elapsed = now - hit.spawnTime;
            if (elapsed < 0) continue;
            float progress = MathHelper.clamp(elapsed / (float) sphereLifeMs(), 0.0F, 1.0F);
            float alpha = progress < 0.15F ? progress / 0.15F : 1.0F - MathHelper.clamp((progress - 0.6F) / 0.4F, 0.0F, 1.0F);
            if (alpha <= 0.003F) continue;
            float ease = 1.0F - (1.0F - progress) * (1.0F - progress);
            float size = sphereSize.get().floatValue() * hit.sizeScale * (0.25F + 0.75F * ease);
            float shatterDt = progress > 0.72F ? 1.0F : 0.0F;

            stack.push();
            Vec3d rel = hit.pos.subtract(cameraPos);
            stack.translate((float) rel.x, (float) rel.y, (float) rel.z);
            stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-mc.gameRenderer.getCamera().getYaw()));
            stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(mc.gameRenderer.getCamera().getPitch()));
            Matrix4f mat = stack.peek().getPositionMatrix();

            BufferBuilder builder = new BufferBuilder(sphereAllocator,
                    VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
            float half = size * 0.5F;
            int r = tint >> 16 & 255, g = tint >> 8 & 255, b = tint & 255;
            int a = (int) (alpha * 255.0F);
            builder.vertex(mat, -half, -half, 0.0F).texture(0.0F, 1.0F).color(r, g, b, a);
            builder.vertex(mat, -half, half, 0.0F).texture(0.0F, 0.0F).color(r, g, b, a);
            builder.vertex(mat, half, half, 0.0F).texture(1.0F, 0.0F).color(r, g, b, a);
            builder.vertex(mat, half, -half, 0.0F).texture(1.0F, 1.0F).color(r, g, b, a);
            BuiltBuffer built = builder.end();
            stack.pop();
            if (built == null) continue;

            ByteBuffer uniformBytes;
            try (MemoryStack mem = MemoryStack.stackPush()) {
                uniformBytes = Std140Builder.onStack(mem, 32)
                        .putVec4(progress, 0.0F, 1.0F + hit.modeOffset, timeSeconds + hit.seed)
                        .putVec4(r / 255.0F, g / 255.0F, b / 255.0F, shatterDt)
                        .get().duplicate();
            }

            var device = RenderSystem.getDevice();
            GpuBuffer vertexBuffer = device.createBuffer(() -> "vesence-hit-sphere-verts",
                    GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, built.getBuffer().duplicate());
            GpuBuffer uniformBuffer = device.createBuffer(() -> "vesence-hit-sphere-uniforms",
                    GpuBuffer.USAGE_UNIFORM, uniformBytes);
            try {
                var params = built.getDrawParameters();
                var sequential = RenderSystem.getSequentialBuffer(VertexFormat.DrawMode.QUADS);
                GpuBuffer indexBuffer = sequential.getIndexBuffer(params.indexCount());
                CommandEncoder encoder = device.createCommandEncoder();
                RenderPass pass = encoder.createRenderPass(() -> "hitSphere",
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
                spheres.clear();
            } finally {
                vertexBuffer.close();
                uniformBuffer.close();
                built.close();
            }
        }
    }

    private void renderMarkers(MatrixStack matrices, Vec3d camera) {
        ArrayList<HitMarkerData> renderList;
        synchronized (hitMarkers) {
            renderList = new ArrayList<>(hitMarkers);
        }
        int color = ColorUtil.fade();
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        RenderLayer layer = glow.get() ? MARKER_GLOW_LAYER : MARKER_NORMAL_LAYER;
        if (markerAllocator == null) markerAllocator = new BufferAllocator(65536);
        if (markerImmediate == null) markerImmediate = VertexConsumerProvider.immediate(markerAllocator);
        VertexConsumer buffer = markerImmediate.getBuffer(layer);
        for (HitMarkerData marker : renderList) {
            float alpha = marker.getAlpha();
            if (alpha <= 0.0F) continue;
            matrices.push();
            matrices.translate((float) (marker.position.x - camera.x),
                    (float) (marker.position.y - camera.y),
                    (float) (marker.position.z - camera.z));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-mc.gameRenderer.getCamera().getYaw()));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(mc.gameRenderer.getCamera().getPitch()));
            float currentSize = markerSize.get().floatValue();
            if (scaleAnim.get()) currentSize *= marker.getScaleMultiplier();
            Matrix4f matrix = matrices.peek().getPositionMatrix();
            float half = currentSize / 2.0F;
            int alphaInt = (int) (alpha * 255.0F);
            buffer.vertex(matrix, -half, -half, 0.0F).texture(0.0F, 1.0F).color(r, g, b, alphaInt);
            buffer.vertex(matrix, -half, half, 0.0F).texture(0.0F, 0.0F).color(r, g, b, alphaInt);
            buffer.vertex(matrix, half, half, 0.0F).texture(1.0F, 0.0F).color(r, g, b, alphaInt);
            buffer.vertex(matrix, half, -half, 0.0F).texture(1.0F, 1.0F).color(r, g, b, alphaInt);
            matrices.pop();
        }
        markerImmediate.draw();
    }

    private void renderSingleBubble(MatrixStack stack, VertexConsumer buffer, Vec3d cameraPos, HitBubble bubble, long now) {
        float progress = (float) (now - bubble.spawnTime) / (float) LIFE_MS;
        if (progress >= 1.0F) return;
        float inPhase = Math.max(0.0F, Math.min(1.0F, progress / 0.22F));
        float outPhase = Math.max(0.0F, Math.min(1.0F, (progress - 0.225F) / 0.4F));
        float scaleIn = inPhase * inPhase * (3.0F - 2.0F * inPhase);
        float scaleOut = 1.0F - outPhase * outPhase;
        float scale = 0.02F + 1.55F * scaleIn * scaleOut;
        float alpha = 1.0F - outPhase * outPhase * outPhase;
        float rotation = (float) (now - bubble.spawnTime) / 1.5F + bubble.spinSeed;
        Vec3d rel = bubble.pos.subtract(cameraPos);
        int color = ColorUtil.multAlpha(ColorUtil.fade(), alpha);
        stack.push();
        stack.translate(rel.x, rel.y, rel.z);
        stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(bubble.sideYaw));
        stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-210.0F));
        stack.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rotation));
        drawTexturedQuad(stack, buffer, -scale * 0.5F, -scale * 0.5F, scale, scale, color);
        stack.pop();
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

    private Vec3d getHitSideDirection(LivingEntity target, Vec3d attackerPos) {
        Vec3d dir = attackerPos.subtract(target.getEntityPos());
        dir = new Vec3d(dir.x, 0.0, dir.z);
        if (dir.lengthSquared() < 1.0E-4) {
            Vec3d fallback = target.getRotationVector();
            dir = new Vec3d(fallback.x, 0.0, fallback.z);
        }
        if (dir.lengthSquared() < 1.0E-4) dir = new Vec3d(0.0, 0.0, 1.0);
        return dir.normalize();
    }

    private Vec3d getHitPosition(LivingEntity target, Vec3d sideDir) {
        Vec3d head = new Vec3d(target.getX(), target.getY() + target.getHeight() + 0.18, target.getZ());
        return head.add(sideDir.multiply(0.1));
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

    private record HitBubble(Vec3d pos, long spawnTime, float spinSeed, float sideYaw) {
    }

    private record SphereHit(Vec3d pos, long spawnTime, float seed, float sizeScale, float modeOffset) {
    }

    private record PendingMaceSmash(BlockPos targetPosition, Vec3d targetEyePosition, long attackedAt) {
    }

    static class HitMarkerData {
        Vec3d position;
        long birthTime;
        long fadeInTime;
        long displayTime;
        long fadeOutTime;

        HitMarkerData(Vec3d position, long birthTime, long fadeInTime, long displayTime, long fadeOutTime) {
            this.position = position;
            this.birthTime = birthTime;
            this.fadeInTime = fadeInTime;
            this.displayTime = displayTime;
            this.fadeOutTime = fadeOutTime;
        }

        boolean isDead() {
            return System.currentTimeMillis() - this.birthTime >= this.fadeInTime + this.displayTime + this.fadeOutTime;
        }

        float getAlpha() {
            long elapsed = System.currentTimeMillis() - this.birthTime;
            if (elapsed < this.fadeInTime) {
                return easeOutCubic((float) elapsed / (float) this.fadeInTime);
            } else if (elapsed < this.fadeInTime + this.displayTime) {
                return 1.0F;
            }
            long fadeOutElapsed = elapsed - this.fadeInTime - this.displayTime;
            return 1.0F - easeInCubic(Math.min(1.0F, (float) fadeOutElapsed / (float) this.fadeOutTime));
        }

        float getScaleMultiplier() {
            long elapsed = System.currentTimeMillis() - this.birthTime;
            if (elapsed < this.fadeInTime) {
                return 0.5F + 0.5F * easeOutBack((float) elapsed / (float) this.fadeInTime);
            } else if (elapsed < this.fadeInTime + this.displayTime) {
                return 1.0F;
            }
            long fadeOutElapsed = elapsed - this.fadeInTime - this.displayTime;
            return 1.0F - 0.3F * easeInCubic(Math.min(1.0F, (float) fadeOutElapsed / (float) this.fadeOutTime));
        }

        private float easeOutCubic(float x) {
            return 1.0F - (float) Math.pow(1.0 - x, 3.0);
        }

        private float easeInCubic(float x) {
            return x * x * x;
        }

        private float easeOutBack(float x) {
            float c1 = 1.70158F;
            float c3 = c1 + 1.0F;
            return 1.0F + c3 * (float) Math.pow(x - 1.0, 3.0) + c1 * (float) Math.pow(x - 1.0, 2.0);
        }
    }
}
