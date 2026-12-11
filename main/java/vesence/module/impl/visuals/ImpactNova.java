package vesence.module.impl.visuals;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.OptionalInt;
import java.util.Random;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector2f;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import vesence.event.EventInit;
import vesence.event.player.AttackEvent;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.MultiBooleanSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.renderengine.render.Renderer2D;
import vesence.utils.other.Mathf;

/**
 * Impact nova ported from Dimasik's ImpactNova: after a hit, the impacted entity gets a
 * magenta outline marker (set in LivingEntityRendererMixin) and the fullscreen
 * {@code impact_nova_model} shader draws the impulse/burn pattern masked to that silhouette
 * from the entity-outline framebuffer. Rendering happens inside WorldRendererMixin's
 * drawEntityOutlinesFramebuffer hook, replacing the vanilla outline post pass while active.
 */
@IModule(name = "ImpactNova", description = "Шейдерная накладка на модель после удара", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class ImpactNova extends Module {
    // Source TEXT_17 / TEXT_110 = -65282
    public static final int OUTLINE_MARKER = 0xFFFF00FE;

    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("vesence", "pipeline/impact_nova_model"))
                    .withVertexShader(Identifier.of("vesence", "core/hands_fullscreen"))
                    .withFragmentShader(Identifier.of("vesence", "core/impact_nova_model"))
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("ImpactNova", UniformType.UNIFORM_BUFFER)
                    .withSampler("MaskSampler")
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build());

    private static final ImpactNovaParams EMPTY_PARAMS = new ImpactNovaParams(0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

    private final MultiBooleanSetting view = new MultiBooleanSetting("Вид",
            new BooleanSetting("Импульс", true),
            new BooleanSetting("Сжигание", false));
    private final BooleanSetting themeColor = new BooleanSetting("Цвет темы", true);
    private final ModeSetting colorPreset = (ModeSetting) new ModeSetting("Цвет", "Theme",
            "Theme", "Purple", "Red", "Green", "Blue", "Gold", "Cyan")
            .hidden(() -> themeColor.get());
    private final SliderSetting scale = new SliderSetting("Масштаб", 1.0, 0.5, 2.0, 0.1);
    private final SliderSetting strength = new SliderSetting("Сила", 1.0, 0.3, 2.0, 0.1);
    private final SliderSetting duration = new SliderSetting("Длительность", 1.4, 0.4, 3.0, 0.1);

    private final List<NovaImpact> impacts = new ArrayList<>();
    private final Random random = new Random();
    private GpuBuffer dummyVertexBuffer;

    public ImpactNova() {
        addSettings(new Setting[]{view, themeColor, colorPreset, scale, strength, duration});
    }

    @Override
    public void onDisable() {
        impacts.clear();
        super.onDisable();
    }

    @EventInit
    public void onAttack(AttackEvent event) {
        // Mirrors source onInteract(InteractEvent.POST): no enabled/alive/self filtering
        // (handler registration is gated by enable in Module.onEnable/onDisable).
        Entity target = event.getTarget();
        if (target == null) return;
        Vec3d hitPos = findHitPosition(target);
        Vec3d local = hitPos.subtract(interpolatedPosition(target));
        impacts.removeIf(i -> i.target == target);
        impacts.add(new NovaImpact(target, local, System.currentTimeMillis(), random.nextFloat()));
        while (impacts.size() > 6) impacts.remove(0);
    }

    public boolean isImpacted(Entity entity) {
        if (!enable || entity == null || isNearCamera(entity)) return false;
        updateImpacts();
        for (NovaImpact impact : impacts) {
            if (impact.target == entity) return true;
        }
        return false;
    }

    public boolean updateNova() {
        updateImpacts();
        return enable && !impacts.isEmpty();
    }

    private void updateImpacts() {
        long now = System.currentTimeMillis();
        long lifeMs = (long) (Math.max(duration.get().floatValue(), 0.1F) * 1000.0F);
        Iterator<NovaImpact> it = impacts.iterator();
        while (it.hasNext()) {
            NovaImpact impact = it.next();
            if (impact.target == null || impact.target.isRemoved() || now - impact.startedAt >= lifeMs) {
                it.remove();
            }
        }
    }

    /** Called from WorldRendererMixin.drawEntityOutlinesFramebuffer hook. */
    public void renderNova(Framebuffer outlineFramebuffer) {
        if (!updateNova() || outlineFramebuffer == null) return;
        Framebuffer main = mc.getFramebuffer();
        if (main == null || main.getColorAttachmentView() == null
                || outlineFramebuffer.getColorAttachmentView() == null) return;

        long now = System.currentTimeMillis();
        float lifeSeconds = Math.max(duration.get().floatValue(), 0.1F);
        float tickDelta = mc.getRenderTickCounter().getTickProgress(true);
        // Source render(var1=maskTarget, var2): aspect from the mask (outline) target size.
        float aspect = (float) outlineFramebuffer.textureWidth / Math.max(1, outlineFramebuffer.textureHeight);
        List<ImpactNovaParams> params = new ArrayList<>(6);

        for (NovaImpact impact : List.copyOf(impacts)) {
            if (params.size() >= 6) break;
            if (isNearCamera(impact.target)) continue;
            float age = (now - impact.startedAt) / 1000.0F;
            float progress = MathHelper.clamp(age / lifeSeconds, 0.0F, 1.0F);
            float envelope = novaAlpha(progress);
            if (envelope <= 0.002F) continue;
            ImpactNovaParams p = createParams(impact, tickDelta, aspect, progress, age, envelope);
            if (p != null) params.add(p);
        }
        if (params.isEmpty()) return;

        int tint = effectColor();
        float burn = view.get("Сжигание") ? 1.0F : 0.0F;
        ByteBuffer uniformBytes;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            Std140Builder builder = Std140Builder.onStack(stack, 336)
                    .putVec4(burn, strength.get().floatValue(), params.size(), scale.get().floatValue())
                    .putVec4((tint >> 16 & 255) / 255.0F, (tint >> 8 & 255) / 255.0F, (tint & 255) / 255.0F, 1.0F)
                    .putVec4(outlineFramebuffer.textureWidth, outlineFramebuffer.textureHeight, 0.0F, 0.0F);
            for (int i = 0; i < 6; i++) {
                ImpactNovaParams p = i < params.size() ? params.get(i) : EMPTY_PARAMS;
                builder.putVec4(p.centerU, p.centerV, p.blockScale, p.seed);
            }
            for (int i = 0; i < 6; i++) {
                ImpactNovaParams p = i < params.size() ? params.get(i) : EMPTY_PARAMS;
                builder.putVec4(p.hitLocalX, p.hitLocalY, 0.0F, 0.0F);
            }
            for (int i = 0; i < 6; i++) {
                ImpactNovaParams p = i < params.size() ? params.get(i) : EMPTY_PARAMS;
                builder.putVec4(p.progress, p.age, p.envelope, p.growth);
            }
            uniformBytes = builder.get().duplicate();
        }

        var device = RenderSystem.getDevice();
        GpuBuffer uniformBuffer = device.createBuffer(() -> "impactNovaUniforms",
                GpuBuffer.USAGE_UNIFORM, uniformBytes);
        try {
            ensureDummy();
            CommandEncoder encoder = device.createCommandEncoder();
            RenderPass pass = encoder.createRenderPass(() -> "impactNovaOverlay",
                    main.getColorAttachmentView(), OptionalInt.empty());
            try {
                RenderSystem.bindDefaultUniforms(pass);
                pass.setPipeline(PIPELINE);
                pass.setUniform("ImpactNova", uniformBuffer.slice());
                pass.bindTexture("MaskSampler", outlineFramebuffer.getColorAttachmentView(),
                        RenderSystem.getSamplerCache().get(FilterMode.NEAREST));
                pass.setVertexBuffer(0, dummyVertexBuffer);
                pass.draw(0, 3);
            } finally {
                pass.close();
            }
        } catch (Throwable error) {
            System.err.println("[RealClient] ImpactNova render error: " + error);
            impacts.clear();
        } finally {
            uniformBuffer.close();
        }
    }

    private void ensureDummy() {
        if (dummyVertexBuffer != null && !dummyVertexBuffer.isClosed()) return;
        ByteBuffer dummy = MemoryUtil.memAlloc(4);
        try {
            dummy.putInt(0).flip();
            dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
                    () -> "vesence:impact_nova_dummy", GpuBuffer.USAGE_VERTEX, dummy);
        } finally {
            MemoryUtil.memFree(dummy);
        }
    }

    private int effectColor() {
        if (themeColor.get()) return Renderer2D.ColorUtil.getClientColor();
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

    private ImpactNovaParams createParams(NovaImpact impact, float tickDelta, float aspect,
                                          float progress, float age, float envelope) {
        Entity entity = impact.target;
        Vec3d base = interpolatedPosition(entity);
        float height = Math.max(entity.getHeight(), 0.2F);
        float width = Math.max(entity.getWidth(), 0.2F);
        Vec3d center = base.add(0.0, height * 0.5, 0.0);
        // Source: center uses toNormalizedScreen(pos, true) (strict), hit point uses false.
        Vector2f centerUv = toNormalizedScreen(center, true);
        if (centerUv == null) return null;
        // Source: project(center, entity.getYRot(tickDelta)) -> Yarn entity.getYaw(tickDelta).
        float blockScale = Math.max(projectOneBlock(center, entity.getYaw(tickDelta)), computeScale(base, width, height));
        if (blockScale < 1.0E-5F) return null;
        Vector2f hitUv = toNormalizedScreen(base.add(impact.localHit), false);
        if (hitUv == null) return null;
        float hitX = (hitUv.x - centerUv.x) * aspect / blockScale;
        float hitY = (hitUv.y - centerUv.y) / blockScale;
        float growth = easeOutCubic(MathHelper.clamp(progress / 0.55F, 0.0F, 1.0F));
        return new ImpactNovaParams(centerUv.x, centerUv.y, blockScale, impact.seed,
                hitX, hitY, progress, age, envelope, growth);
    }

    private float projectOneBlock(Vec3d center, float yawDegrees) {
        float rad = (float) Math.toRadians(yawDegrees);
        Vector2f c = toNormalizedScreen(center, false);
        if (c == null) return 0.0F;
        float best = 0.0F;
        Vec3d[] dirs = {
                new Vec3d(Math.cos(rad), 0, Math.sin(rad)),
                new Vec3d(0, 1, 0),
                new Vec3d(-Math.sin(rad), 0, Math.cos(rad))
        };
        for (Vec3d dir : dirs) {
            Vector2f p = toNormalizedScreen(center.add(dir), false);
            if (p != null) best = Math.max(best, (float) Math.hypot(p.x - c.x, p.y - c.y));
        }
        return best;
    }

    private float computeScale(Vec3d base, float width, float height) {
        float half = width * 0.5F;
        float minU = Float.POSITIVE_INFINITY, minV = Float.POSITIVE_INFINITY;
        float maxU = Float.NEGATIVE_INFINITY, maxV = Float.NEGATIVE_INFINITY;
        int points = 0;
        for (float dy : new float[]{0.0F, height}) {
            for (float dx : new float[]{-half, half}) {
                for (float dz : new float[]{-half, half}) {
                    Vector2f p = toNormalizedScreen(base.add(dx, dy, dz), false);
                    if (p != null) {
                        minU = Math.min(minU, p.x);
                        minV = Math.min(minV, p.y);
                        maxU = Math.max(maxU, p.x);
                        maxV = Math.max(maxV, p.y);
                        points++;
                    }
                }
            }
        }
        if (points < 2) return 0.0F;
        float su = (maxU - minU) / Math.max(width, 0.2F);
        float sv = (maxV - minV) / Math.max(height, 0.2F);
        return Math.max(su, sv);
    }

    /**
     * Port of Dimasik WorldToScreen.toNormalizedScreen(pos, strict):
     * u = (ndcX+1)/2, v = (ndcY+1)/2 (bottom-origin), null when behind the camera,
     * and - only when strict - null when off-screen (|ndcX| > 1 or |ndcY| > 1,
     * i.e. u/v outside [0,1]). Non-strict calls return off-screen coordinates as-is.
     * Mathf.worldSpaceToScreenSpace returns GUI px with y top-origin, hence the
     * u/v reconstruction below; the w <= 0 behind check is replicated with a
     * camera-forward dot product.
     */
    private Vector2f toNormalizedScreen(Vec3d worldPos, boolean strict) {
        if (mc.gameRenderer == null) return null;
        Vec3d camPos = mc.gameRenderer.getCamera().getCameraPos();
        Vec3d look = Vec3d.fromPolar(mc.gameRenderer.getCamera().getPitch(), mc.gameRenderer.getCamera().getYaw());
        if (worldPos.subtract(camPos).dotProduct(look) <= 0.0) return null;
        Vec3d screen = Mathf.worldSpaceToScreenSpace(worldPos);
        if (screen == null) return null;
        float scaleFactor = (float) Mathf.getScaleFactor();
        int fbW = Math.max(1, mc.getWindow().getFramebufferWidth());
        int fbH = Math.max(1, mc.getWindow().getFramebufferHeight());
        float u = (float) (screen.x * scaleFactor) / fbW;
        float v = 1.0F - (float) (screen.y * scaleFactor) / fbH;
        if (strict && (u < 0.0F || u > 1.0F || v < 0.0F || v > 1.0F)) return null;
        return new Vector2f(u, v);
    }

    private boolean isNearCamera(Entity entity) {
        if (entity == null || mc.gameRenderer == null) return false;
        Vec3d camPos = mc.gameRenderer.getCamera().getCameraPos();
        return entity.getBoundingBox().expand(0.25).contains(camPos);
    }

    private Vec3d interpolatedPosition(Entity entity) {
        float tickDelta = mc.getRenderTickCounter().getTickProgress(true);
        return entity.getLerpedPos(tickDelta);
    }

    private Vec3d findHitPosition(Entity target) {
        // Source: mc.hitResult EntityHitResult location when it points at the attacked entity.
        if (mc.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() == target) {
            return hit.getPos();
        }
        Vec3d fallback = target.getBoundingBox().getCenter();
        if (mc.player == null) return fallback;
        Vec3d eyePos = mc.player.getCameraPosVec(1.0F);
        Vec3d lookVec = mc.player.getRotationVec(1.0F);
        Vec3d reachPos = eyePos.add(lookVec.multiply(Math.max(eyePos.distanceTo(fallback) + 1.0, 6.0)));
        // Source fallback inflates the bbox by TEXT_16 = 0.001 before clipping.
        return target.getBoundingBox().expand(0.001).raycast(eyePos, reachPos).orElse(fallback);
    }

    private float easeOutCubic(float p) {
        float q = 1.0F - p;
        return 1.0F - q * q * q;
    }

    private float easeOutCubic4(float p) {
        return p * p * p * (p * (p * 6.0F - 15.0F) + 10.0F);
    }

    private float novaAlpha(float progress) {
        float fadeIn = easeOutCubic4(MathHelper.clamp(progress / 0.16F, 0.0F, 1.0F));
        float fadeOut = easeOutCubic4(MathHelper.clamp((progress - 0.65999997F) / 0.34F, 0.0F, 1.0F));
        return fadeIn * (1.0F - fadeOut);
    }

    private record NovaImpact(Entity target, Vec3d localHit, long startedAt, float seed) {
    }

    private record ImpactNovaParams(float centerU, float centerV, float blockScale, float seed,
                                    float hitLocalX, float hitLocalY, float progress, float age,
                                    float envelope, float growth) {
    }
}
