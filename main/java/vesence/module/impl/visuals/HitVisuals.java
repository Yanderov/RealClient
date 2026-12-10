package vesence.module.impl.visuals;

import java.util.concurrent.CopyOnWriteArrayList;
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
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.event.player.AttackEvent;
import vesence.event.render.EventRender3D;
import vesence.event.render.EventScreen;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.utils.render.ColorUtil;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.module.api.setting.impl.TitleSetting;
import java.util.ArrayList;
import java.util.Optional;
import vesence.module.api.setting.impl.BooleanSetting;
import net.minecraft.item.Items;
import net.minecraft.item.MaceItem;
import net.minecraft.util.math.BlockPos;

@IModule(name = "HitVisuals", description = "Эффекты при ударе", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class HitVisuals extends Module {

    public static HitVisuals INSTANCE;

    private static final long MACE_SMASH_MATCH_WINDOW_MS = 2000L;
    private static final double MACE_SMASH_MATCH_DISTANCE_SQUARED = 4.0D;

    private final ArrayList<PendingMaceSmash> pendingMaceSmashes = new ArrayList<>();

    private static final long LIFE_MS = 1600L;
    private static final Identifier BUBBLE_TEXTURE = Identifier.of("vesence", "textures/hitbubble/bubble.png");

    private final CopyOnWriteArrayList<HitBubble> bubbles = new CopyOnWriteArrayList<>();
    private BufferAllocator bubbleAllocator = null;
    private VertexConsumerProvider.Immediate bubbleImmediate = null;

    private static final RenderPipeline BUBBLE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(new RenderPipeline.Snippet[]{RenderPipelines.POSITION_TEX_COLOR_SNIPPET})
                    .withLocation(Identifier.of("vesence", "pipeline/world/hitbubbles"))
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, DrawMode.QUADS)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.LIGHTNING)
                    .build());

    private static final RenderLayer BUBBLE_LAYER = RenderLayer.of(
            "vesence_hitbubbles",
            RenderSetup.builder(BUBBLE_PIPELINE).expectedBufferSize(4096).translucent()
                    .texture("Sampler0", BUBBLE_TEXTURE).build());

    @EventInit
    public void onUpdate(EventUpdate event) {
        long now = System.currentTimeMillis();
        this.bubbles.removeIf(b -> now - b.spawnTime >= LIFE_MS);
    }

    @EventInit
    public void onBubblesAttack(AttackEvent event) {
        if (event == null || event.getTarget() == null || mc.player == null) return;
        if (!(event.getTarget() instanceof LivingEntity living)) return;

        Vec3d sideDir = getHitSideDirection(living, mc.player.getEntityPos());
        Vec3d pos = getHitPosition(living, sideDir);
        float sideYaw = (float) Math.toDegrees(Math.atan2(sideDir.x, sideDir.z));
        this.bubbles.add(new HitBubble(pos, System.currentTimeMillis(), (float) (Math.random() * 360.0), sideYaw));
    }

    @EventInit
    public void onWorldRender(EventRender3D event) {
        if (this.bubbles.isEmpty() || mc.player == null) return;

        MatrixStack stack = event.getMatrixStack();
        Vec3d cameraPos = mc.gameRenderer.getCamera().getCameraPos();
        long now = System.currentTimeMillis();

        if (bubbleAllocator == null) {
            bubbleAllocator = new BufferAllocator(65536);
        }
        if (bubbleImmediate == null) {
            bubbleImmediate = VertexConsumerProvider.immediate(bubbleAllocator);
        }
        VertexConsumerProvider.Immediate immediate = bubbleImmediate;
        try {
            VertexConsumer buffer = immediate.getBuffer(BUBBLE_LAYER);
            for (HitBubble bubble : this.bubbles) {
                renderSingleBubble(stack, buffer, cameraPos, bubble, now);
            }
            immediate.draw();
        } finally {

        }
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
        if (dir.lengthSquared() < 1.0E-4) {
            dir = new Vec3d(0.0, 0.0, 1.0);
        }
        return dir.normalize();
    }

    private Vec3d getHitPosition(LivingEntity target, Vec3d sideDir) {
        Vec3d head = new Vec3d(target.getX(), target.getY() + target.getHeight() + 0.18, target.getZ());
        return head.add(sideDir.multiply(0.1));
    }

    private record HitBubble(Vec3d pos, long spawnTime, float spinSeed, float sideYaw) {
    }

    public static final Map<Integer, Long> HIT_TIMES = new ConcurrentHashMap<>();

    private final TitleSetting hitAnimationTitle = new TitleSetting("HitAnimation");
    public final SliderSetting duration = new SliderSetting(
            "Длительность", 250.0, 50.0, 600.0, 10.0
    );
    public final SliderSetting squishAmount = new SliderSetting(
            "Сила сжатия", 0.35, 0.05, 0.7, 0.05
    );

    @EventInit
    public void onHitAnimationAttack(AttackEvent event) {
        if (event.getTarget() instanceof LivingEntity living) {
            HIT_TIMES.put(living.getId(), System.currentTimeMillis());
        }
    }

    public float[] getSquish(int entityId) {
        Long hitTime = HIT_TIMES.get(entityId);
        if (hitTime == null) return null;

        long elapsed = System.currentTimeMillis() - hitTime;
        float animationDuration = duration.get().floatValue();
        if (elapsed >= animationDuration) {
            HIT_TIMES.remove(entityId);
            return null;
        }

        float progress = elapsed / animationDuration;
        float squish = squishAmount.get().floatValue() * (float) Math.sin(progress * Math.PI);
        return new float[]{1.0F + squish * 0.5F, 1.0F - squish};
    }

    private static final Identifier CROSS_TEXTURE = Identifier.of("vesence", "textures/cross/cross.png");

    private final TitleSetting hitMarkerTitle = new TitleSetting("HitMarker");
    public final SliderSetting size = new SliderSetting("Размер", 0.5, 0.1, 2.0, 0.05);
    public final SliderSetting fadeInTime = new SliderSetting("Время появления", 100.0, 50.0, 500.0, 10.0);
    public final SliderSetting displayTime = new SliderSetting("Время показа", 300.0, 100.0, 1000.0, 50.0);
    public final SliderSetting fadeOutTime = new SliderSetting("Время исчезновения", 200.0, 50.0, 500.0, 10.0);
    public final BooleanSetting glow = new BooleanSetting("Свечение", true);
    public final BooleanSetting scale = new BooleanSetting("Анимация масштаба", true);

    public final BooleanSetting maceMatrix = new BooleanSetting("Matrix при сильном ударе булавой", true);

    private final ArrayList<HitMarkerData> hitMarkers = new ArrayList<>();
    private BufferAllocator markerAllocator = null;
    private VertexConsumerProvider.Immediate markerImmediate = null;

    private static final RenderPipeline MARKER_GLOW_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(new RenderPipeline.Snippet[]{RenderPipelines.POSITION_TEX_COLOR_SNIPPET})
                    .withLocation(Identifier.of("vesence", "pipeline/world/hitmarker_glow"))
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, DrawMode.QUADS)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.LIGHTNING)
                    .build());
    private static final RenderPipeline MARKER_NORMAL_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(new RenderPipeline.Snippet[]{RenderPipelines.POSITION_TEX_COLOR_SNIPPET})
                    .withLocation(Identifier.of("vesence", "pipeline/world/hitmarker_normal"))
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, DrawMode.QUADS)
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

    @EventInit
    public void onHitMarkerAttack(AttackEvent event) {
        if (mc.player == null || mc.world == null) return;
        Entity target = event.getTarget();
        if (target == null) return;
        synchronized (this.hitMarkers) {
            this.hitMarkers.add(new HitMarkerData(
                    resolveHitPosition(mc.player, target),
                    System.currentTimeMillis(),
                    (long) (double) this.fadeInTime.get(),
                    (long) (double) this.displayTime.get(),
                    (long) (double) this.fadeOutTime.get()));
        }
    }

    private Vec3d resolveHitPosition(Entity attacker, Entity target) {
        Vec3d fallback = new Vec3d(target.getX(), target.getY() + target.getHeight() / 2.0, target.getZ());
        if (attacker == null) return fallback;
        Vec3d eyePos = attacker.getCameraPosVec(1.0F);
        Vec3d lookVec = attacker.getRotationVec(1.0F);
        Vec3d targetCenter = target.getBoundingBox().getCenter();
        double distance = Math.max(eyePos.distanceTo(targetCenter) + 1.0, 6.0);
        Vec3d reachPos = eyePos.add(lookVec.multiply(distance));
        Optional<Vec3d> hitPos = target.getBoundingBox().raycast(eyePos, reachPos);
        return hitPos.isPresent() ? hitPos.get() : eyePos.add(lookVec.multiply(eyePos.distanceTo(targetCenter)));
    }

    @EventInit
    public void onRender3D(EventRender3D e) {
        if (mc.player == null || mc.world == null) return;

        synchronized (this.hitMarkers) {
            this.hitMarkers.removeIf(HitMarkerData::isDead);
        }
        if (this.hitMarkers.isEmpty()) return;

        MatrixStack matrices = e.getMatrixStack();
        Vec3d camera = mc.gameRenderer.getCamera().getCameraPos();

        ArrayList<HitMarkerData> renderList;
        synchronized (this.hitMarkers) {
            renderList = new ArrayList<>(this.hitMarkers);
        }

        int color = ColorUtil.fade();
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;

        RenderLayer layer = this.glow.get() ? MARKER_GLOW_LAYER : MARKER_NORMAL_LAYER;

        if (markerAllocator == null) {
            markerAllocator = new BufferAllocator(65536);
        }
        if (markerImmediate == null) {
            markerImmediate = VertexConsumerProvider.immediate(markerAllocator);
        }
        VertexConsumerProvider.Immediate immediate = markerImmediate;
        try {
            VertexConsumer buffer = immediate.getBuffer(layer);
            for (HitMarkerData marker : renderList) {
                float alpha = marker.getAlpha();
                if (alpha <= 0.0F) continue;

                double x = marker.position.x - camera.x;
                double y = marker.position.y - camera.y;
                double z = marker.position.z - camera.z;
                matrices.push();
                matrices.translate((float) x, (float) y, (float) z);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-mc.gameRenderer.getCamera().getYaw()));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(mc.gameRenderer.getCamera().getPitch()));

                float currentSize = (float) (double) this.size.get();
                if (this.scale.get()) {
                    currentSize *= marker.getScaleMultiplier();
                }

                Matrix4f matrix = matrices.peek().getPositionMatrix();
                float half = currentSize / 2.0F;
                int alphaInt = (int) (alpha * 255.0F);
                buffer.vertex(matrix, -half, -half, 0.0F).texture(0.0F, 1.0F).color(r, g, b, alphaInt);
                buffer.vertex(matrix, -half, half, 0.0F).texture(0.0F, 0.0F).color(r, g, b, alphaInt);
                buffer.vertex(matrix, half, half, 0.0F).texture(1.0F, 0.0F).color(r, g, b, alphaInt);
                buffer.vertex(matrix, half, -half, 0.0F).texture(1.0F, 1.0F).color(r, g, b, alphaInt);
                matrices.pop();
            }
            immediate.draw();
        } finally {

        }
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
                float progress = (float) elapsed / (float) this.fadeInTime;
                return easeOutCubic(progress);
            } else if (elapsed < this.fadeInTime + this.displayTime) {
                return 1.0F;
            } else {
                long fadeOutElapsed = elapsed - this.fadeInTime - this.displayTime;
                float progress = Math.min(1.0F, (float) fadeOutElapsed / (float) this.fadeOutTime);
                return 1.0F - easeInCubic(progress);
            }
        }

        float getScaleMultiplier() {
            long elapsed = System.currentTimeMillis() - this.birthTime;
            if (elapsed < this.fadeInTime) {
                float progress = (float) elapsed / (float) this.fadeInTime;
                return 0.5F + 0.5F * easeOutBack(progress);
            } else if (elapsed < this.fadeInTime + this.displayTime) {
                return 1.0F;
            } else {
                long fadeOutElapsed = elapsed - this.fadeInTime - this.displayTime;
                float progress = Math.min(1.0F, (float) fadeOutElapsed / (float) this.fadeOutTime);
                return 1.0F - 0.3F * easeInCubic(progress);
            }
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

    public HitVisuals() {
        INSTANCE = this;
        this.addSettings(new Setting[]{
                this.hitAnimationTitle, this.duration, this.squishAmount,
                this.hitMarkerTitle, this.size, this.fadeInTime, this.displayTime,
                this.fadeOutTime, this.glow, this.scale, this.maceMatrix
        });
    }

    @Override
    public void onDisable() {
        this.bubbles.clear();
        if (this.bubbleAllocator != null) {
            this.bubbleAllocator.close();
            this.bubbleAllocator = null;
        }
        this.bubbleImmediate = null;

        HIT_TIMES.clear();

        synchronized (this.hitMarkers) {
            this.hitMarkers.clear();
        }
        if (this.markerAllocator != null) {
            this.markerAllocator.close();
            this.markerAllocator = null;
        }
        this.markerImmediate = null;

        synchronized (this.pendingMaceSmashes) {
            this.pendingMaceSmashes.clear();
        }
        KillEffect killEffect = KillEffect.INSTANCE;
        if (killEffect != null) {
            killEffect.cancelExternalMatrix();
        }
        super.onDisable();
    }

    @EventInit
    public void onMaceAttack(AttackEvent event) {
        if (event == null || mc.player == null || mc.world == null) return;
        if (!this.maceMatrix.get()) return;
        if (!(event.getTarget() instanceof LivingEntity target)) return;
        if (!mc.player.getMainHandStack().isOf(Items.MACE)
                || !MaceItem.shouldDealAdditionalDamage(mc.player)) return;

        synchronized (this.pendingMaceSmashes) {
            this.pendingMaceSmashes.add(new PendingMaceSmash(
                    target.getSteppingPos(),
                    target.getEyePos(),
                    System.currentTimeMillis()));
        }
    }

    public static void onVanillaMaceSmashEffect(BlockPos effectPosition) {
        HitVisuals hitVisuals = INSTANCE;
        if (hitVisuals != null && hitVisuals.enable && effectPosition != null) {
            hitVisuals.handleVanillaMaceSmashEffect(effectPosition);
        }
    }

    private void handleVanillaMaceSmashEffect(BlockPos effectPosition) {
        if (!this.maceMatrix.get()) return;
        long now = System.currentTimeMillis();
        Vec3d effectCenter = Vec3d.ofCenter(effectPosition);
        PendingMaceSmash matched = null;

        synchronized (this.pendingMaceSmashes) {
            java.util.Iterator<PendingMaceSmash> iterator = this.pendingMaceSmashes.iterator();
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
        if (killEffect != null) {
            killEffect.triggerMatrix(matched.targetEyePosition);
        }
    }

    @EventInit
    public void onExternalMatrixUpdate(EventUpdate event) {
        KillEffect killEffect = KillEffect.INSTANCE;
        if (killEffect != null) {
            killEffect.tickExternalMatrix();
        }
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

    private record PendingMaceSmash(BlockPos targetPosition, Vec3d targetEyePosition, long attackedAt) {
    }
}
