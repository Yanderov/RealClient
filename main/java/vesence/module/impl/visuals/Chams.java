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
import vesence.access.ILivingEntityRendererAccess;
import vesence.event.EventInit;
import vesence.event.render.EventRender3D;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.MultiBooleanSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.renderengine.FrameEntityRenderStateCache;
import vesence.renderengine.render.Renderer2D;
import vesence.utils.friends.FriendStorage;

/**
 * Prismatic chams ported from Dimasik's Chams: the player/mob model is drawn with the
 * prismatic shader (Crystal / Void / Outline-rim modes) in visible and/or depth passes,
 * sampling a snapshot of the framebuffer taken before the chams pass.
 */
@IModule(name = "Chams", description = "Шейдерная заливка и обводка моделей", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class Chams extends Module {
    private static final Identifier SHADER = Identifier.of("vesence", "prismatic_chams");

    private static final RenderPipeline VISIBLE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("vesence", "pipeline/prismatic_chams_visible"))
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
                    .withLocation(Identifier.of("vesence", "pipeline/prismatic_chams_depth"))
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

    private final MultiBooleanSetting targets = new MultiBooleanSetting("Цели",
            new BooleanSetting("Игроков", true),
            new BooleanSetting("Друзей", true),
            new BooleanSetting("Мобов", true),
            new BooleanSetting("Себя", false),
            new BooleanSetting("Невидимых", true));
    private final ModeSetting mode = new ModeSetting("Режим", "Кристалл", "Кристалл", "Войд", "Обводка");
    private final ModeSetting depth = new ModeSetting("Глубина", "Гибрид", "Гибрид", "По сцене", "Сквозь стены");
    private final BooleanSetting hideArmorAndItems = new BooleanSetting("Скрывать броню и предметы", true);
    private final BooleanSetting hideVanillaShadow = new BooleanSetting("Скрывать ванильную тень", true);
    private final SliderSetting distance = new SliderSetting("Дистанция", 96.0, 8.0, 256.0, 1.0);
    private final BooleanSetting autoColorUnder = new BooleanSetting("Авто цвет под тему", true);
    private final ModeSetting topAccent = (ModeSetting) new ModeSetting("Верхний акцент", "Theme",
            "Theme", "Purple", "Red", "Green", "Blue", "Gold", "Cyan")
            .hidden(() -> autoColorUnder.get());
    private final ModeSetting bottomAccent = (ModeSetting) new ModeSetting("Нижний акцент", "Theme",
            "Theme", "Purple", "Red", "Green", "Blue", "Gold", "Cyan")
            .hidden(() -> autoColorUnder.get());
    private final SliderSetting intensity = new SliderSetting("Интенсивность", 1.35, 0.35, 3.0, 0.05);
    private final SliderSetting opacity = new SliderSetting("Прозрачность", 1.0, 0.25, 1.0, 0.01);
    private final SliderSetting refraction = (SliderSetting) new SliderSetting("Преломление", 0.72, 0.35, 1.15, 0.01)
            .hidden(() -> mode.is("Обводка"));

    private final Map<LivingEntity, LivingEntityRenderState> playerStates = new java.util.IdentityHashMap<>();
    private final java.util.Set<LivingEntity> activeEntities = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private final Map<Integer, Long> firstSeenAt = new HashMap<>();
    private final List<LivingEntity> frameEntities = new ArrayList<>();
    private final Quaternionf partRotation = new Quaternionf();

    private int frameMode;
    private float frameDepthPass;
    private float frameIntensity;
    private float frameOpacity;
    private float frameRefraction;
    private int frameTopColor;
    private int frameBottomColor;
    private int frameFriendTop;
    private int frameFriendBottom;

    private static GpuTexture snapshotTexture;
    private static GpuTextureView snapshotView;
    private static int snapshotWidth;
    private static int snapshotHeight;

    public Chams() {
        addSettings(new Setting[]{targets, mode, depth, hideArmorAndItems, hideVanillaShadow, distance,
                autoColorUnder, topAccent, bottomAccent, intensity, opacity, refraction});
    }

    @Override
    public void onDisable() {
        if (chamsAllocator != null) {
            chamsAllocator.close();
            chamsAllocator = null;
        }
        playerStates.clear();
        activeEntities.clear();
        frameEntities.clear();
        firstSeenAt.clear();
        super.onDisable();
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        try {
            renderFrame(event);
        } catch (Throwable error) {
            // A chams failure must never take the whole frame with it (black screen).
            System.err.println("[RealClient] Chams frame error: " + error);
            if (chamsAllocator != null) {
                chamsAllocator.close();
                chamsAllocator = null;
            }
            playerStates.clear();
            activeEntities.clear();
            frameEntities.clear();
            firstSeenAt.clear();
        }
    }

    private void renderFrame(EventRender3D event) {
        if (!enable || mc.world == null || mc.player == null) {
            playerStates.clear();
            activeEntities.clear();
            frameEntities.clear();
            firstSeenAt.clear();
            return;
        }

        prepareFrameStyle();
        Vec3d camera = event.getCameraPos();
        double maxDistanceSquared = distance.get() * distance.get();
        frameEntities.clear();
        activeEntities.clear();
        for (var entity : mc.world.getEntities()) {
            if (!(entity instanceof LivingEntity living)) continue;
            if (!affects(living) || living.squaredDistanceTo(camera) > maxDistanceSquared) continue;
            frameEntities.add(living);
            activeEntities.add(living);
        }
        playerStates.keySet().retainAll(activeEntities);
        firstSeenAt.keySet().retainAll(activeEntities.stream().map(Entity::getId).collect(java.util.stream.Collectors.toSet()));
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

            boolean friend = entity instanceof PlayerEntity player && FriendStorage.isFriend(player.getName().getString());
            int top = friend ? frameFriendTop : frameTopColor;
            int bottom = friend ? frameFriendBottom : frameBottomColor;
            float progress = animationProgress(entity.getId());
            Vec3d center = entity.getLerpedPos(event.getTickDelta()).add(0.0, entity.getHeight() * 0.5, 0.0);
            float[] entityScreen = projectToFramebuffer(center);

            var device = RenderSystem.getDevice();
            GpuBuffer vertexBuffer = device.createBuffer(() -> "vesence-prismatic-chams-verts",
                    GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, built.getBuffer().duplicate());
            var sequential = RenderSystem.getSequentialBuffer(params.mode());
            GpuBuffer indexBuffer = sequential.getIndexBuffer(params.indexCount());
            try {
                boolean hybrid = frameDepthPass > 1.5F;
                if (frameDepthPass > 0.5F) {
                    drawPass(device, framebuffer, DEPTH_PIPELINE, vertexBuffer, indexBuffer, params,
                            top, bottom, camera, hybrid ? 1.0F : 0.0F, entity, progress, entityScreen);
                }
                if (frameDepthPass < 1.5F) {
                    drawPass(device, framebuffer, VISIBLE_PIPELINE, vertexBuffer, indexBuffer, params,
                            top, bottom, camera, 0.0F, entity, progress, entityScreen);
                }
            } finally {
                vertexBuffer.close();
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
                    .putVec4(red(top) / 255.0F, green(top) / 255.0F, blue(top) / 255.0F, alpha(top) / 255.0F)
                    .putVec4(red(bottom) / 255.0F, green(bottom) / 255.0F, blue(bottom) / 255.0F, alpha(bottom) / 255.0F)
                    .putVec4((float) camera.x, (float) camera.y, (float) camera.z,
                            (float) (System.nanoTime() - START_NANOS) / 1.0E9F)
                    .putVec4(frameIntensity, frameOpacity, frameRefraction, frameMode)
                    .putVec4(animation, pass, computeHue(entity.getId()), frameDepthPass == 0 ? 2.0F : frameDepthPass == 1 ? 0.0F : 1.0F)
                    .putVec4(framebuffer.textureWidth, framebuffer.textureHeight,
                            1.0F / Math.max(1, framebuffer.textureWidth), 1.0F / Math.max(1, framebuffer.textureHeight))
                    .putVec4(entityScreen[0], entityScreen[1], 0.0F, 0.0F);
            uniformBytes = builder.get().duplicate();
        }
        GpuBuffer uniformBuffer = device.createBuffer(() -> "vesence-prismatic-chams-uniforms",
                GpuBuffer.USAGE_UNIFORM, uniformBytes);
        try {
            CommandEncoder encoder = device.createCommandEncoder();
            RenderPass renderPass = encoder.createRenderPass(() -> "prismaticChams",
                    framebuffer.getColorAttachmentView(), OptionalInt.empty(),
                    framebuffer.getDepthAttachmentView(), OptionalDouble.empty());
            try {
                RenderSystem.bindDefaultUniforms(renderPass);
                renderPass.setPipeline(pipeline);
                renderPass.setUniform("PrismaticChams", uniformBuffer.slice());
                renderPass.bindTexture("Sampler0", snapshotView,
                        RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
                renderPass.setVertexBuffer(0, vertexBuffer);
                renderPass.setIndexBuffer(indexBuffer, sequentialIndexType(params));
                renderPass.drawIndexed(params.indexCount(), 1, 0, 0);
            } finally {
                renderPass.close();
            }
        } finally {
            uniformBuffer.close();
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
                        () -> "vesence-prismatic-chams-screen", 5, source.getFormat(), w, h, 1, 1);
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

    private float animationProgress(int entityId) {
        long now = System.currentTimeMillis();
        long start = firstSeenAt.computeIfAbsent(entityId, id -> now);
        float p = Math.min(1.0F, (now - start) / 250.0F);
        return p;
    }

    private static float computeHue(int entityId) {
        int value = entityId;
        value ^= value << 13;
        value ^= value >>> 17;
        value ^= value << 5;
        return (value & 0xFFFF) / 65535.0F;
    }

    private float[] projectToFramebuffer(Vec3d worldPos) {
        Vec3d screen = vesence.utils.other.Mathf.worldSpaceToScreenSpace(worldPos);
        if (screen == null) return new float[]{0.0F, 0.0F};
        float scale = (float) vesence.utils.other.Mathf.getScaleFactor();
        return new float[]{(float) screen.x * scale, (float) screen.y * scale};
    }

    private void prepareFrameStyle() {
        frameMode = mode.is("Войд") ? 1 : mode.is("Обводка") ? 2 : 0;
        frameDepthPass = depth.is("По сцене") ? 1.0F : depth.is("Сквозь стены") ? 0.0F : 2.0F;
        frameIntensity = intensity.get().floatValue();
        frameOpacity = opacity.get().floatValue();
        frameRefraction = refraction.get().floatValue();
        if (autoColorUnder.get()) {
            frameTopColor = Renderer2D.ColorUtil.getClientColor();
            frameBottomColor = Renderer2D.ColorUtil.getClientColor2();
        } else {
            frameTopColor = accentColor(topAccent.get());
            frameBottomColor = accentColor(bottomAccent.get());
        }
        frameFriendTop = 0xFF64FF64;
        frameFriendBottom = 0xFF2ECC71;
    }

    private int accentColor(String preset) {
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
        access.vesence$invokeSetupTransforms(state, matrices, state.bodyYaw, scale);
        matrices.scale(-1.0F, -1.0F, 1.0F);
        access.vesence$invokeScale(state, matrices);
        matrices.translate(0.0F, -1.501F, 0.0F);
    }

    public boolean affects(LivingEntity entity) {
        if (!enable || entity == null || !entity.isAlive()) return false;
        if (entity.isInvisible() && !targets.get("Невидимых")) return false;
        if (entity == mc.player) {
            return targets.get("Себя") && mc.options.getPerspective() != Perspective.FIRST_PERSON;
        }
        if (entity instanceof PlayerEntity player) {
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
        return affects(player);
    }

    public boolean shouldHideItemsAndCape(PlayerEntity player) {
        return hideArmorAndItems.get() && affects(player);
    }

    public boolean shouldHideShadow(PlayerEntity player) {
        return hideVanillaShadow.get() && affects(player);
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
