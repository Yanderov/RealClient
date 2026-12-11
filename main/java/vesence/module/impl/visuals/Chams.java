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
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.OptionalInt;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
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
 * Outline chams (new, simple): draws a fresnel rim shell expanded along normals around
 * affected entities. The vanilla model is NEVER hidden - the outline is purely additive,
 * so players can never "disappear" even if a draw fails.
 */
@IModule(name = "Chams", description = "Pleasant outline around players and mobs", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class Chams extends Module {
    private static final Identifier SHADER = Identifier.of("vesence", "core/chams_outline");

    private static final RenderPipeline OUTLINE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("vesence", "pipeline/chams_outline"))
                    .withVertexShader(SHADER)
                    .withFragmentShader(SHADER)
                    .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
                    .withUniform("ChamsOutline", UniformType.UNIFORM_BUFFER)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build());

    private static final long FADE_IN_MS = 150L;

    private BufferAllocator allocator;

    private final MultiBooleanSetting targets = new MultiBooleanSetting("Targets",
            new BooleanSetting("Players", true),
            new BooleanSetting("Friends", true),
            new BooleanSetting("Mobs", false),
            new BooleanSetting("Self", false),
            new BooleanSetting("Invisible", true));
    private final ModeSetting colorPreset = new ModeSetting("Color", "Theme",
            "Theme", "Purple", "Red", "Green", "Blue", "Gold", "Cyan");
    private final SliderSetting thickness = new SliderSetting("Thickness", 0.02, 0.0, 0.08, 0.005);
    private final SliderSetting glow = new SliderSetting("Glow", 1.2, 0.2, 3.0, 0.1);
    private final SliderSetting opacity = new SliderSetting("Opacity", 1.0, 0.25, 1.0, 0.01);
    private final SliderSetting distance = new SliderSetting("Distance", 96.0, 8.0, 256.0, 1.0);

    private final Map<LivingEntity, LivingEntityRenderState> states = new IdentityHashMap<>();
    private final Map<Integer, Long> firstSeenAt = new HashMap<>();
    private int failuresLogged;

    public Chams() {
        addSettings(new Setting[]{targets, colorPreset, thickness, glow, opacity, distance});
    }

    @Override
    public void onDisable() {
        if (allocator != null) {
            allocator.close();
            allocator = null;
        }
        states.clear();
        firstSeenAt.clear();
        super.onDisable();
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        if (!enable || mc.world == null || mc.player == null) {
            states.clear();
            firstSeenAt.clear();
            return;
        }
        Framebuffer framebuffer = mc.getFramebuffer();
        if (framebuffer == null || framebuffer.getColorAttachmentView() == null) return;
        if (allocator == null) allocator = new BufferAllocator(262144);

        Vec3d camera = event.getCameraPos();
        double maxDist = Math.max(1.0, distance.get());
        double maxSq = maxDist * maxDist;
        long now = System.currentTimeMillis();
        java.util.Set<LivingEntity> active = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        java.util.Set<Integer> activeIds = new java.util.HashSet<>();

        for (var entity : mc.world.getEntities()) {
            if (!(entity instanceof LivingEntity living)) continue;
            if (!affects(living) || living.squaredDistanceTo(camera) > maxSq) continue;
            active.add(living);
            activeIds.add(living.getId());
            long firstSeen = firstSeenAt.computeIfAbsent(living.getId(), id -> now);
            float fade = Math.min(1.0F, (now - firstSeen) / (float) FADE_IN_MS);
            try {
                renderOutline(event, camera, living, framebuffer, fade);
            } catch (Throwable error) {
                if (failuresLogged++ < 5) {
                    System.err.println("[Chams] outline draw failed for "
                            + living.getClass().getSimpleName() + ": " + error);
                }
            }
        }
        states.keySet().retainAll(active);
        firstSeenAt.keySet().retainAll(activeIds);
    }

    private void renderOutline(EventRender3D event, Vec3d camera, LivingEntity entity,
                               Framebuffer framebuffer, float fade) {
        EntityRenderer<?, ?> raw = mc.getEntityRenderDispatcher().getRenderer(entity);
        if (!(raw instanceof LivingEntityRenderer<?, ?, ?> renderer)) return;

        LivingEntityRenderState state = FrameEntityRenderStateCache.get(
                entity, event.getTickDelta(), LivingEntityRenderState.class);
        boolean updateState = state == null;
        if (state == null) state = states.get(entity);
        if (state == null) {
            @SuppressWarnings("unchecked")
            EntityRenderer<LivingEntity, LivingEntityRenderState> typed =
                    (EntityRenderer<LivingEntity, LivingEntityRenderState>) renderer;
            state = typed.createRenderState();
            states.put(entity, state);
            updateState = true;
        }
        if (updateState) {
            @SuppressWarnings("unchecked")
            EntityRenderer<LivingEntity, LivingEntityRenderState> typed =
                    (EntityRenderer<LivingEntity, LivingEntityRenderState>) renderer;
            typed.updateRenderState(entity, state, event.getTickDelta());
        }
        @SuppressWarnings({"unchecked", "rawtypes"})
        EntityModel model = (EntityModel) renderer.getModel();
        if (model == null) return;
        model.setAngles(state);

        MatrixStack matrices = event.getMatrixStack();
        matrices.push();
        BuiltBuffer built = null;
        try {
            setupModelMatrix(matrices, state, renderer, camera, entity, event.getTickDelta());
            BufferBuilder builder = new BufferBuilder(allocator, VertexFormat.DrawMode.QUADS,
                    VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            model.render(matrices, builder, 15728880, 0, 0xFFFFFFFF);
            built = builder.end();
            if (built == null) return;
            var params = built.getDrawParameters();
            if (params.vertexCount() <= 0 || params.indexCount() <= 0) return;

            int color = outlineColor(entity);
            float[] params4 = {
                    thickness.get().floatValue(), glow.get().floatValue(),
                    opacity.get().floatValue() * fade, 0.0F
            };
            ByteBuffer uniformBytes;
            try (MemoryStack stack = MemoryStack.stackPush()) {
                uniformBytes = Std140Builder.onStack(stack, 32)
                        .putVec4((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F,
                                (color & 255) / 255.0F, (color >>> 24) / 255.0F)
                        .putVec4(params4[0], params4[1], params4[2], params4[3])
                        .get().duplicate();
            }

            var device = RenderSystem.getDevice();
            GpuBuffer vertexBuffer = device.createBuffer(() -> "vesence-chams-outline-verts",
                    GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, built.getBuffer().duplicate());
            GpuBuffer uniformBuffer = device.createBuffer(() -> "vesence-chams-outline-uniforms",
                    GpuBuffer.USAGE_UNIFORM, uniformBytes);
            try {
                var sequential = RenderSystem.getSequentialBuffer(VertexFormat.DrawMode.QUADS);
                GpuBuffer indexBuffer = sequential.getIndexBuffer(params.vertexCount());
                CommandEncoder encoder = device.createCommandEncoder();
                RenderPass pass = encoder.createRenderPass(() -> "chamsOutline",
                        framebuffer.getColorAttachmentView(), OptionalInt.empty(),
                        framebuffer.getDepthAttachmentView(), java.util.OptionalDouble.empty());
                try {
                    RenderSystem.bindDefaultUniforms(pass);
                    pass.setPipeline(OUTLINE_PIPELINE);
                    pass.setUniform("ChamsOutline", uniformBuffer.slice());
                    pass.setVertexBuffer(0, vertexBuffer);
                    pass.setIndexBuffer(indexBuffer, params.indexType());
                    pass.drawIndexed(params.indexCount(), 1, 0, 0);
                } finally {
                    pass.close();
                }
            } finally {
                vertexBuffer.close();
                uniformBuffer.close();
            }
        } finally {
            matrices.pop();
            if (built != null) built.close();
        }
    }

    private int outlineColor(LivingEntity entity) {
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
        if (entity.isInvisible() && !targets.get("Invisible")) return false;
        if (entity == mc.player) {
            return targets.get("Self")
                    && !(mc.options.getPerspective() == Perspective.FIRST_PERSON && mc.getCameraEntity() == entity);
        }
        if (entity instanceof PlayerEntity player) {
            if (vesence.module.impl.combat.newreleon.NEWAntiBot.isBotEntity(player)) return false;
            return FriendStorage.isFriend(player.getName().getString())
                    ? targets.get("Friends") : targets.get("Players");
        }
        return targets.get("Mobs");
    }

    public boolean affects(PlayerEntity player) {
        return affects((LivingEntity) player);
    }

    /** Outline-only chams: the vanilla model is never hidden. */
    public boolean shouldHideBaseModel(PlayerEntity player) {
        return false;
    }

    public boolean shouldHideItemsAndCape(PlayerEntity player) {
        return false;
    }

    public boolean shouldHideShadow(PlayerEntity player) {
        return false;
    }
}
