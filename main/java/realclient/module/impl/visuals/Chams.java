package realclient.module.impl.visuals;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.OptionalDouble;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.lwjgl.system.MemoryStack;
import realclient.RealClient;
import realclient.access.ILivingEntityRendererAccess;
import realclient.event.EventInit;
import realclient.event.render.EventRender3D;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.HueSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.combat.aura.AntiBot;
import realclient.renderengine.FrameEntityRenderStateCache;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.friends.FriendStorage;

/**
 * Prismatic chams ported from Dimasik's Chams: the player/mob model is drawn with the
 * prismatic shader (Crystal / Void / Outline-rim modes) in visible and/or depth passes,
 * sampling a snapshot of the framebuffer taken before the chams pass.
 */
@IModule(name = "Chams", description = "Шейдерная заливка и обводка моделей", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class Chams extends Module {
    private static final Identifier SHADER = Identifier.of("realclient", "core/prismatic_chams");

    private static final RenderPipeline VISIBLE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("realclient", "pipeline/prismatic_chams_visible"))
                    .withVertexShader(SHADER)
                    .withFragmentShader(SHADER)
                    .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
                    .withUniform("PrismaticChams", UniformType.UNIFORM_BUFFER)
                    .withSampler("Sampler0")
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build());
    private static final RenderPipeline DEPTH_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("realclient", "pipeline/prismatic_chams_depth"))
                    .withVertexShader(SHADER)
                    .withFragmentShader(SHADER)
                    .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
                    .withUniform("PrismaticChams", UniformType.UNIFORM_BUFFER)
                    .withSampler("Sampler0")
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.GREATER_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build());

    private static final long START_NANOS = System.nanoTime();

    private BufferAllocator chamsAllocator;

    // Настройки — verbatim из Dimasik ChamsModule (имена/дефолты/шаги). ColorSetting -> HueSetting,
    // MultiSelect -> MultiBooleanSetting; видимость — оригинал computeSliderSetting(pred) прятал при pred=true,
    // наш hidden(pred) делает то же, поэтому предикаты инвертированы относительно оригинала.
    private final MultiBooleanSetting targets = new MultiBooleanSetting("Цели",
            new BooleanSetting("Игроков", true),
            new BooleanSetting("Друзей", true),
            new BooleanSetting("Мобов", true),
            new BooleanSetting("Себя", false),
            new BooleanSetting("Невидимых", true));
    private final ModeSetting mode = new ModeSetting("Режим", "Свечение", "Свечение", "Войд", "Обводка");
    private final ModeSetting depth = new ModeSetting("Глубина", "Гибрид", "Гибрид", "По сцене", "Сквозь стены");
    private final BooleanSetting hideArmorAndItems = (BooleanSetting) new BooleanSetting("Скрывать броню и предметы", true)
            .hidden(() -> !mode.is("Свечение"));
    private final BooleanSetting hideVanillaShadow = new BooleanSetting("Скрывать ванильную тень", true);
    private final SliderSetting distance = new SliderSetting("Дистанция", 96.0, 8.0, 256.0, 1.0);
    private final BooleanSetting autoColorUnder = new BooleanSetting("Авто цвет под тему", true);
    private final HueSetting topAccent = (HueSetting) new HueSetting("Верхний акцент", hueOf(-14757377), saturationOf(-14757377), brightnessOf(-14757377))
            .hidden(() -> autoColorUnder.get());
    private final HueSetting bottomAccent = (HueSetting) new HueSetting("Нижний акцент", hueOf(-3068161), saturationOf(-3068161), brightnessOf(-3068161))
            .hidden(() -> autoColorUnder.get() || mode.is("Свечение"));
    private final SliderSetting glow = (SliderSetting) new SliderSetting("Свечение", 1.2, 0.0, 3.0, 0.05)
            .hidden(() -> !mode.is("Свечение"));
    private final SliderSetting glowRadius = (SliderSetting) new SliderSetting("Радиус свечения", 1.4, 0.5, 4.0, 0.1)
            .hidden(() -> !mode.is("Свечение"));
    private final SliderSetting intensity = new SliderSetting("Интенсивность", 1.35, 0.35, 3.0, 0.05);
    private final SliderSetting opacity = new SliderSetting("Прозрачность", 1.0, 0.25, 1.0, 0.01);
    private final SliderSetting refraction = (SliderSetting) new SliderSetting("Преломление", 0.72, 0.35, 1.15, 0.01)
            .hidden(() -> !mode.is("Войд"));

    private final Map<LivingEntity, LivingEntityRenderState> playerStates = new java.util.IdentityHashMap<>();
    private final java.util.Set<LivingEntity> activeEntities = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private final Map<Integer, ChamsAnimation> animations = new HashMap<>();
    private final List<LivingEntity> frameEntities = new ArrayList<>();
    private final java.util.Set<Integer> activeIds = new java.util.HashSet<>();
    private final Quaternionf partRotation = new Quaternionf();

    // Reused GPU buffers: creating/destroying them per entity per frame was pure driver churn.
    private GpuBuffer uniformBuffer;
    private GpuBuffer vertexBuffer;
    private int vertexCapacity;

    private int frameMode;
    private float frameDepthPass;
    private float frameIntensity;
    private float frameOpacity;
    private float frameRefraction;
    private int frameTopColor;
    private int frameBottomColor;

    private static GpuTexture snapshotTexture;
    private static GpuTextureView snapshotView;
    private static int snapshotWidth;
    private static int snapshotHeight;

    public Chams() {
        addSettings(new Setting[]{targets, mode, depth, hideArmorAndItems, hideVanillaShadow, distance,
                autoColorUnder, topAccent, bottomAccent, intensity, opacity, glow, glowRadius, refraction});
    }

    private static float[] hsbOf(int argb) {
        return java.awt.Color.RGBtoHSB((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, null);
    }

    private static float hueOf(int argb) {
        return hsbOf(argb)[0] * 106.0F;
    }

    private static float saturationOf(int argb) {
        return hsbOf(argb)[1];
    }

    private static float brightnessOf(int argb) {
        return hsbOf(argb)[2];
    }

    private static int hueArgb(HueSetting setting) {
        java.awt.Color c = setting.getColor();
        int a = setting.getAlpha255();
        return (a << 24) | (c.getRed() << 16) | (c.getGreen() << 8) | c.getBlue();
    }

    private void closeGpuBuffers() {
        if (this.uniformBuffer != null) {
            this.uniformBuffer.close();
            this.uniformBuffer = null;
        }
        if (this.vertexBuffer != null) {
            this.vertexBuffer.close();
            this.vertexBuffer = null;
            this.vertexCapacity = 0;
        }
    }

    @Override
    public void onDisable() {
        closeGpuBuffers();
        if (chamsAllocator != null) {
            chamsAllocator.close();
            chamsAllocator = null;
        }
        playerStates.clear();
        activeEntities.clear();
        frameEntities.clear();
        animations.clear();
        super.onDisable();
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        try {
            renderFrame(event);
        } catch (Throwable error) {
            // A chams failure must never take the whole frame with it (black screen).
            System.err.println("[RealClient] Chams frame error: " + error);
            closeGpuBuffers();
            if (chamsAllocator != null) {
                chamsAllocator.close();
                chamsAllocator = null;
            }
            playerStates.clear();
            activeEntities.clear();
            frameEntities.clear();
            animations.clear();
        }
    }

    private void renderFrame(EventRender3D event) {
        if (!enable || mc.world == null || mc.player == null) {
            playerStates.clear();
            activeEntities.clear();
            frameEntities.clear();
            animations.clear();
            return;
        }

        prepareFrameStyle();
        Vec3d camera = event.getCameraPos();
        double maxDistance = Math.max(1.0, distance.get());
        double maxDistanceSquared = maxDistance * maxDistance;
        frameEntities.clear();
        activeEntities.clear();
        for (var entity : mc.world.getEntities()) {
            if (!(entity instanceof LivingEntity living)) continue;
            boolean target = affects(living) && living.squaredDistanceTo(camera) <= maxDistanceSquared;
            if (!target && !isAnimatingEntity(living.getId())) continue;
            frameEntities.add(living);
            activeEntities.add(living);
        }
        playerStates.keySet().retainAll(activeEntities);
        this.activeIds.clear();
        for (LivingEntity living : activeEntities) {
            this.activeIds.add(living.getId());
        }
        animations.keySet().retainAll(this.activeIds);
        if (frameEntities.isEmpty()) return;

        Framebuffer framebuffer = mc.getFramebuffer();
        if (!ensureSnapshot(framebuffer)) return;

        if (chamsAllocator == null) {
            chamsAllocator = new BufferAllocator(262144);
        }
        for (LivingEntity entity : frameEntities) {
            renderPrismatic(event, camera, entity, framebuffer);
        }
        frameEntities.clear();
    }

    private void renderPrismatic(EventRender3D event, Vec3d camera, LivingEntity entity, Framebuffer framebuffer) {
        EntityRenderer<?, ?> raw = mc.getEntityRenderDispatcher().getRenderer(entity);
        if (!(raw instanceof LivingEntityRenderer<?, ?, ?> renderer)) return;

        LivingEntityRenderState state = FrameEntityRenderStateCache.get(
                entity, event.getTickDelta(), LivingEntityRenderState.class);
        boolean updateState = state == null;
        if (state == null) state = playerStates.get(entity);
        if (state == null) {
            @SuppressWarnings("unchecked")
            EntityRenderer<LivingEntity, LivingEntityRenderState> typed = (EntityRenderer<LivingEntity, LivingEntityRenderState>) renderer;
            state = typed.createRenderState();
            playerStates.put(entity, state);
            updateState = true;
        }
        if (updateState) {
            @SuppressWarnings("unchecked")
            EntityRenderer<LivingEntity, LivingEntityRenderState> typed = (EntityRenderer<LivingEntity, LivingEntityRenderState>) renderer;
            typed.updateRenderState(entity, state, event.getTickDelta());
        }
        @SuppressWarnings({"unchecked", "rawtypes"})
        EntityModel model = (EntityModel) renderer.getModel();
        if (model == null) return;
        model.setAngles(state);

        var matrices = event.getMatrixStack();
        matrices.push();
        setupModelMatrix(matrices, state, renderer, camera, entity, event.getTickDelta());

        BuiltBuffer built = null;
        try {
            BufferBuilder builder = new BufferBuilder(chamsAllocator, VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            model.render(matrices, builder, 15728880, 0, 0xFFFFFFFF);
            built = builder.end();
            if (built == null) return;
            var params = built.getDrawParameters();
            if (params.indexCount() <= 0) return;

            int top = frameTopColor;
            int bottom = frameBottomColor;
            double maxDistance = Math.max(1.0, distance.get());
            boolean target = affects(entity) && entity.squaredDistanceTo(camera) <= maxDistance * maxDistance;
            float progress = animationProgress(entity.getId(), target);
            if (progress <= 0.001F) return;
            Vec3d center = entity.getLerpedPos(event.getTickDelta()).add(0.0, entity.getHeight() * 0.5, 0.0);
            float[] entityScreen = projectToFramebuffer(center);

            var device = RenderSystem.getDevice();
            ByteBuffer verts = built.getBuffer().duplicate();
            int vertsBytes = verts.remaining();
            if (this.vertexBuffer == null || this.vertexCapacity < vertsBytes) {
                if (this.vertexBuffer != null) this.vertexBuffer.close();
                this.vertexBuffer = device.createBuffer(() -> "realclient-prismatic-chams-verts",
                        GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, vertsBytes);
                this.vertexCapacity = vertsBytes;
            }
            device.createCommandEncoder().writeToBuffer(this.vertexBuffer.slice(), verts);
            var sequential = RenderSystem.getSequentialBuffer(params.mode());
            GpuBuffer indexBuffer = sequential.getIndexBuffer(params.indexCount());
            // Depth encoding: scene=0 (visible only), through-walls=1 (depth only), hybrid=2 (both).
            boolean hybrid = frameDepthPass > 1.5F;
            if (frameDepthPass > 0.5F) {
                drawPass(device, framebuffer, DEPTH_PIPELINE, this.vertexBuffer, indexBuffer, params,
                        top, bottom, camera, hybrid ? 1.0F : frameDepthPass, entity, progress, entityScreen);
            }
            if (frameDepthPass < 0.5F || hybrid) {
                drawPass(device, framebuffer, VISIBLE_PIPELINE, this.vertexBuffer, indexBuffer, params,
                        top, bottom, camera, 0.0F, entity, progress, entityScreen);
            }
        } finally {
            matrices.pop();
            if (built != null) built.close();
        }
    }

    private void drawPass(com.mojang.blaze3d.systems.GpuDevice device, Framebuffer framebuffer, RenderPipeline pipeline,
                          GpuBuffer vertexBuffer, GpuBuffer indexBuffer, BuiltBuffer.DrawParameters params,
                          int top, int bottom, Vec3d camera, float pass, LivingEntity entity,
                          float animation, float[] entityScreen) {
        ByteBuffer uniformBytes;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            Std140Builder builder = Std140Builder.onStack(stack, 112)
                    .putVec4(red(top) / 255.0F, green(top) / 255.0F, blue(top) / 255.0F, alpha(top) == 0 ? 1.0F : alpha(top) / 255.0F)
                    .putVec4(red(bottom) / 255.0F, green(bottom) / 255.0F, blue(bottom) / 255.0F, alpha(bottom) == 0 ? 1.0F : alpha(bottom) / 255.0F)
                    .putVec4((float) camera.x, (float) camera.y, (float) camera.z,
                            (float) (System.nanoTime() - START_NANOS) / 1.0E9F)
                    .putVec4(frameIntensity, frameOpacity, frameRefraction, frameMode)
                    .putVec4(animation, pass, computeHue(entity), frameDepthPass == 0 ? 0.0F : frameDepthPass == 2 ? 1.0F : 2.0F)
                    .putVec4(framebuffer.textureWidth, framebuffer.textureHeight,
                            1.0F / Math.max(1, framebuffer.textureWidth), 1.0F / Math.max(1, framebuffer.textureHeight))
                    .putVec4(entityScreen[0], entityScreen[1], 0.0F, 0.0F);
            uniformBytes = builder.get().duplicate();
        }
        if (this.uniformBuffer == null) {
            this.uniformBuffer = device.createBuffer(() -> "realclient-prismatic-chams-uniforms",
                    GpuBuffer.USAGE_UNIFORM, 112L);
        }
        CommandEncoder encoder = device.createCommandEncoder();
        encoder.writeToBuffer(this.uniformBuffer.slice(), uniformBytes);
        RenderPass renderPass = encoder.createRenderPass(() -> "prismaticChams",
                framebuffer.getColorAttachmentView(), OptionalInt.empty(),
                framebuffer.getDepthAttachmentView(), OptionalDouble.empty());
        try {
            RenderSystem.bindDefaultUniforms(renderPass);
            renderPass.setPipeline(pipeline);
            renderPass.setUniform("PrismaticChams", this.uniformBuffer.slice());
            renderPass.bindTexture("Sampler0", snapshotView,
                    RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
            renderPass.setVertexBuffer(0, vertexBuffer);
            renderPass.setIndexBuffer(indexBuffer, sequentialIndexType(params));
            renderPass.drawIndexed(params.indexCount(), 1, 0, 0);
        } finally {
            renderPass.close();
        }
    }

    private static com.mojang.blaze3d.vertex.VertexFormat.IndexType sequentialIndexType(BuiltBuffer.DrawParameters params) {
        return RenderSystem.getSequentialBuffer(params.mode()).getIndexType();
    }

    private boolean ensureSnapshot(Framebuffer framebuffer) {
        try {
            var colorView = framebuffer.getColorAttachmentView();
            if (colorView == null || colorView.isClosed()) return false;
            GpuTexture source = colorView.texture();
            int w = Math.max(1, framebuffer.textureWidth);
            int h = Math.max(1, framebuffer.textureHeight);
            if (snapshotTexture == null || snapshotView == null || snapshotTexture.isClosed() || snapshotView.isClosed()
                    || snapshotWidth != w || snapshotHeight != h || snapshotTexture.getFormat() != source.getFormat()) {
                closeSnapshot();
                snapshotTexture = RenderSystem.getDevice().createTexture(
                        () -> "realclient-prismatic-chams-screen", 5, source.getFormat(), w, h, 1, 1);
                snapshotView = RenderSystem.getDevice().createTextureView(snapshotTexture);
                snapshotWidth = w;
                snapshotHeight = h;
            }
            RenderSystem.getDevice().createCommandEncoder()
                    .copyTextureToTexture(source, snapshotTexture, 0, 0, 0, 0, 0, w, h);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void closeSnapshot() {
        if (snapshotView != null && !snapshotView.isClosed()) snapshotView.close();
        if (snapshotTexture != null && !snapshotTexture.isClosed()) snapshotTexture.close();
        snapshotView = null;
        snapshotTexture = null;
        snapshotWidth = 0;
        snapshotHeight = 0;
    }

    private float animationProgress(int entityId, boolean target) {
        // The hide-model mixins query this several times per entity per frame; the
        // spring integrates at most once per render frame, later queries reuse it.
        ChamsAnimation existing = animations.get(entityId);
        long frame = RealClient.getRenderFrameId();
        if (existing != null && existing.computedFrame == frame) {
            return existing.computedValue;
        }
        float value = computeAnimationProgress(entityId, target);
        ChamsAnimation updated = animations.get(entityId);
        if (updated != null) {
            updated.computedFrame = frame;
            updated.computedValue = value;
        }
        return value;
    }

    private float computeAnimationProgress(int entityId, boolean target) {
        ChamsAnimation animation = animations.get(entityId);
        if (animation == null && !target) {
            return 0.0F;
        }
        if (animation == null) {
            animation = new ChamsAnimation();
            animation.value = target ? 1.0F : 0.0F;
            animations.put(entityId, animation);
        }

        long now = System.nanoTime();
        float dt = animation.time == 0L ? 0.0F : Math.min((float) (now - animation.time) / 1.0E9F, 0.05F);
        animation.time = now;
        float goal = target ? 1.0F : 0.0F;
        float diff = goal - animation.value;
        animation.velocity += diff * 42.0F * dt;
        animation.velocity *= (float) Math.exp(-13.0F * dt);
        animation.value += animation.velocity * dt;
        if (animation.value < 0.0F) {
            animation.value = 0.0F;
            animation.velocity = 0.0F;
        } else if (animation.value > 1.12F) {
            animation.value = 1.12F;
            animation.velocity *= -0.22F;
        }

        if (!target && animation.value <= 0.001F) {
            animations.remove(entityId);
            return 0.0F;
        }
        return animation.value;
    }

    private boolean isAnimatingEntity(int entityId) {
        ChamsAnimation animation = animations.get(entityId);
        return animation != null && (animation.value > 0.001F || Math.abs(animation.velocity) > 0.001F);
    }

    private boolean shouldRender(LivingEntity entity) {
        if (!affects(entity)) return false;
        Entity cameraEntity = mc.getCameraEntity();
        if (cameraEntity == null) return true;
        double maxDistance = Math.max(1.0, distance.get());
        return entity.squaredDistanceTo(cameraEntity) <= maxDistance * maxDistance;
    }

    private static float computeHue(LivingEntity entity) {
        int value = entity.getId();
        if (value == Integer.MIN_VALUE) {
            value = Float.floatToIntBits((float) entity.getX() * 17.0F + (float) entity.getZ() * 31.0F);
        }
        value ^= value << 13;
        value ^= value >>> 17;
        value ^= value << 5;
        return (value & 0xFFFF) / 65535.0F;
    }

    private float[] projectToFramebuffer(Vec3d worldPos) {
        Vec3d screen = realclient.utils.other.Mathf.worldSpaceToScreenSpace(worldPos);
        if (screen == null) return new float[]{0.0F, 0.0F};
        float scale = (float) realclient.utils.other.Mathf.getScaleFactor();
        return new float[]{(float) screen.x * scale, (float) screen.y * scale};
    }

    private void prepareFrameStyle() {
        // Миграция старых режимов оригинала (refresh() в Dimasik): Void -> Войд, Crystal/Кристалл -> Свечение.
        if ("Void".equals(mode.get())) {
            mode.set("Войд");
        } else if ("Crystal".equals(mode.get()) || "Кристалл".equals(mode.get())) {
            mode.set("Свечение");
        }
        frameMode = mode.is("Войд") ? 1 : mode.is("Обводка") ? 2 : 0;
        frameDepthPass = depth.is("По сцене") ? 0.0F : depth.is("Сквозь стены") ? 1.0F : 2.0F;
        frameIntensity = intensity.get().floatValue();
        frameOpacity = opacity.get().floatValue();
        frameRefraction = refraction.get().floatValue();
        // Оригинал: верх = MAIN (или цвет1), низ = MAIN_TWO (или цвет2); в Void/Outline оба = цвет2.
        if (frameMode != 0) {
            frameTopColor = autoColorUnder.get() ? Renderer2D.ColorUtil.getClientColor2() : hueArgb(bottomAccent);
            frameBottomColor = frameTopColor;
        } else if (autoColorUnder.get()) {
            frameTopColor = Renderer2D.ColorUtil.getClientColor();
            frameBottomColor = Renderer2D.ColorUtil.getClientColor2();
        } else {
            frameTopColor = hueArgb(topAccent);
            frameBottomColor = hueArgb(bottomAccent);
        }
    }

    private void setupModelMatrix(MatrixStack matrices, LivingEntityRenderState state,
                                  LivingEntityRenderer<?, ?, ?> renderer, Vec3d camera,
                                  LivingEntity entity, float tickDelta) {
        Vec3d pos = entity.getLerpedPos(tickDelta);
        matrices.translate(pos.x - camera.x, pos.y - camera.y, pos.z - camera.z);
        if (state.sleepingDirection != null) {
            float eyeOffset = state.standingEyeHeight - 0.1F;
            matrices.translate(-state.sleepingDirection.getOffsetX() * eyeOffset, 0.0F,
                    -state.sleepingDirection.getOffsetZ() * eyeOffset);
        }
        float scale = state.baseScale;
        matrices.scale(scale, scale, scale);
        ILivingEntityRendererAccess access = (ILivingEntityRendererAccess) renderer;
        access.realclient$invokeSetupTransforms(state, matrices, state.bodyYaw, scale);
        matrices.scale(-1.0F, -1.0F, 1.0F);
        access.realclient$invokeScale(state, matrices);
        matrices.translate(0.0F, -1.501F, 0.0F);
    }

    public boolean affects(LivingEntity entity) {
        if (!enable || entity == null || !entity.isAlive()) return false;
        if (entity.isInvisible() && !targets.get("Невидимых")) return false;
        if (entity == mc.player) {
            return targets.get("Себя")
                    && !(mc.options.getPerspective() == Perspective.FIRST_PERSON && mc.getCameraEntity() == entity);
        }
        if (entity instanceof PlayerEntity player) {
            if (AntiBot.isBotEntity(player)) return false;
            return FriendStorage.isFriend(player.getName().getString())
                    ? targets.get("Друзей") : targets.get("Игроков");
        }
        return targets.get("Мобов");
    }

    public boolean affects(PlayerEntity player) {
        return affects((LivingEntity) player);
    }

    /** The prismatic pass replaces the vanilla body shading for affected players. */
    public boolean shouldHideBaseModel(PlayerEntity player) {
        return player != null && animationProgress(player.getId(), shouldRender(player)) > 0.001F;
    }

    public boolean shouldHideItemsAndCape(PlayerEntity player) {
        return hideArmorAndItems.get() && player != null
                && animationProgress(player.getId(), shouldRender(player)) > 0.001F;
    }

    public boolean shouldHideShadow(PlayerEntity player) {
        return hideVanillaShadow.get() && player != null
                && animationProgress(player.getId(), shouldRender(player)) > 0.001F;
    }

    private static final class ChamsAnimation {
        private float value;
        private float velocity;
        private long time;
        private long computedFrame = -1L;
        private float computedValue;
    }

    private static int red(int color) {
        return color >> 16 & 255;
    }

    private static int green(int color) {
        return color >> 8 & 255;
    }

    private static int blue(int color) {
        return color & 255;
    }

    private static int alpha(int color) {
        return color >>> 24;
    }
}
