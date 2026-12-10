package vesence.module.impl.visuals;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntIterator;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import vesence.access.ILivingEntityRendererAccess;
import vesence.event.EventInit;
import vesence.event.render.EventRender3D;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.MultiBooleanSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.renderengine.render.Renderer2D;
import vesence.renderengine.FrameEntityRenderStateCache;
import vesence.utils.friends.FriendStorage;
import vesence.utils.render.ColorUtil;

@IModule(name = "Chams", description = "Чамсы по модели игрока", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class Chams extends Module {
    private static final int FRIEND_FILL = 0x3C55FF55;
    private static final int FRIEND_OUTLINE = 0xFF64FF64;
    private static final float MODEL_SCALE = 0.0625F;
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    // Depth-tested fill (players behind walls are occluded by the wall itself) and a
    // no-depth outline drawn as thin quads. DEBUG_LINES needs a line-width attribute the
    // old code never wrote, which flooded the frame with garbage triangles (black screen).
    private static final RenderPipeline FILL_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(new RenderPipeline.Snippet[]{RenderPipelines.POSITION_COLOR_SNIPPET})
                    .withLocation(Identifier.of("vesence", "pipeline/chams_fill2"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.QUADS)
                    .withCull(false).withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false).withBlend(BlendFunction.TRANSLUCENT).build());
    private static final RenderPipeline OUTLINE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(new RenderPipeline.Snippet[]{RenderPipelines.POSITION_COLOR_SNIPPET})
                    .withLocation(Identifier.of("vesence", "pipeline/chams_outline2"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.QUADS)
                    .withCull(false).withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false).withBlend(BlendFunction.TRANSLUCENT).build());
    private static final RenderLayer FILL_LAYER = RenderLayer.of("vesence_chams_fill",
            RenderSetup.builder(FILL_PIPELINE).expectedBufferSize(65536).translucent().build());
    private static final RenderLayer OUTLINE_LAYER = RenderLayer.of("vesence_chams_outline",
            RenderSetup.builder(OUTLINE_PIPELINE).expectedBufferSize(65536).translucent().build());

    private BufferAllocator chamsAllocator;
    private VertexConsumerProvider.Immediate chamsImmediate;

    private final Int2ObjectOpenHashMap<PlayerEntityRenderState> playerStates = new Int2ObjectOpenHashMap<>();
    private final IntOpenHashSet activePlayerIds = new IntOpenHashSet();
    private final IntOpenHashSet friendPlayerIds = new IntOpenHashSet();
    private final List<PlayerEntity> framePlayers = new ArrayList<>();
    private final Quaternionf partRotation = new Quaternionf();
    private final float[] hsbScratch = new float[3];
    private double frameWaveTime;
    private float frameWaveScale;
    private float frameWaveDensity;
    private float frameWaveSpeedX;
    private float frameWaveSpeedY;
    private float frameWaveGlow;
    private int frameFillColor;
    private int frameOutlineColor;
    private int frameFriendFillColor;
    private int frameFriendOutlineColor;
    private boolean frameWaves;
    private boolean frameGlow;
    private boolean frameOnlyOutline;
    private int frameGlowLayers;
    private float frameGlowIntensity;

    public final MultiBooleanSetting rendering = new MultiBooleanSetting("Отображать",
            new BooleanSetting("Игроков", true), new BooleanSetting("Друзей", true), new BooleanSetting("Себя", false));
    /** Only the outline: no fill, no waves, no glow, no pulse — nothing else. */
    public final BooleanSetting onlyOutline = new BooleanSetting("Only outline", false);
    public final BooleanSetting waves = new BooleanSetting("Волны", true)
            .hidden(() -> onlyOutline.get());
    public final SliderSetting waveSpeedX = new SliderSetting("Скорость X", 0.22, 0.0, 1.5, 0.01).hidden(() -> !waves.get() || onlyOutline.get());
    public final SliderSetting waveSpeedY = new SliderSetting("Скорость Y", 0.15, 0.0, 1.5, 0.01).hidden(() -> !waves.get() || onlyOutline.get());
    public final SliderSetting waveScale = new SliderSetting("Размер волн", 1.35, 0.2, 4.0, 0.05).hidden(() -> !waves.get() || onlyOutline.get());
    public final SliderSetting waveDensity = new SliderSetting("Плотность волн", 1.15, 0.5, 3.0, 0.05).hidden(() -> !waves.get() || onlyOutline.get());
    public final SliderSetting waveGlow = new SliderSetting("Сила волн", 1.0, 0.2, 3.0, 0.05).hidden(() -> !waves.get() || onlyOutline.get());
    public final BooleanSetting glow = new BooleanSetting("Свечение", true)
            .hidden(() -> onlyOutline.get());
    public final SliderSetting glowIntensity = new SliderSetting("Сила свечения", 2.0, 1.0, 5.0, 0.1).hidden(() -> !glow.get() || onlyOutline.get());
    public final SliderSetting glowLayers = new SliderSetting("Слои свечения", 3.0, 1.0, 6.0, 1.0).hidden(() -> !glow.get() || onlyOutline.get());
    public final BooleanSetting pulse = new BooleanSetting("Пульсация", false)
            .hidden(() -> onlyOutline.get());
    public final SliderSetting pulseSpeed = new SliderSetting("Скорость пульсации", 2.0, 0.5, 5.0, 0.1).hidden(() -> !pulse.get() || onlyOutline.get());
    public final BooleanSetting hideOriginal = new BooleanSetting("Скрыть оригинал", false);
    public final BooleanSetting hideItemsAndCape = new BooleanSetting("Скрывать предметы и плащ", false);
    public final BooleanSetting hideNaked = new BooleanSetting("Скрыть голых", false);
    public final SliderSetting renderDistance = new SliderSetting("Дальность", 256.0, 16.0, 256.0, 1.0);

    public Chams() {
        addSettings(rendering, onlyOutline, waves, waveSpeedX, waveSpeedY, waveScale, waveDensity, waveGlow, glow,
                glowIntensity, glowLayers, pulse, pulseSpeed, hideOriginal, hideItemsAndCape, hideNaked, renderDistance);
    }

    @Override
    public void onDisable() {
        if (chamsAllocator != null) {
            chamsAllocator.close();
            chamsAllocator = null;
            chamsImmediate = null;
        }
        super.onDisable();
        playerStates.clear();
        activePlayerIds.clear();
        friendPlayerIds.clear();
        framePlayers.clear();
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
                chamsImmediate = null;
            }
            playerStates.clear();
            activePlayerIds.clear();
            friendPlayerIds.clear();
            framePlayers.clear();
        }
    }

    private void renderFrame(EventRender3D event) {
        if (!enable || mc.world == null || mc.player == null) {
            playerStates.clear();
            activePlayerIds.clear();
            friendPlayerIds.clear();
            framePlayers.clear();
            return;
        }

        prepareFrameStyle();
        Vec3d camera = event.getCameraPos();
        double maxDistanceSquared = renderDistance.get() * renderDistance.get();
        framePlayers.clear();
        activePlayerIds.clear();
        friendPlayerIds.clear();
        for (PlayerEntity player : vesence.renderengine.FrameEntityIndex.players(mc.world)) {
            boolean friend = isFriend(player);
            if (!affects(player, friend) || player.squaredDistanceTo(camera) > maxDistanceSquared) continue;
            framePlayers.add(player);
            activePlayerIds.add(player.getId());
            if (friend) friendPlayerIds.add(player.getId());
        }
        IntIterator cachedIds = playerStates.keySet().iterator();
        while (cachedIds.hasNext()) {
            if (!activePlayerIds.contains(cachedIds.nextInt())) cachedIds.remove();
        }

        if (chamsAllocator == null) {
            chamsAllocator = new BufferAllocator(262144);
            chamsImmediate = VertexConsumerProvider.immediate(chamsAllocator);
        }
        if (!frameOnlyOutline) {
            VertexConsumer fill = chamsImmediate.getBuffer(FILL_LAYER);
            for (PlayerEntity player : framePlayers) {
                renderPlayer(event.getMatrixStack(), event.getTickDelta(), camera, player, fill, true, true);
            }
        }
        VertexConsumer outline = chamsImmediate.getBuffer(OUTLINE_LAYER);
        for (PlayerEntity player : framePlayers) {
            renderPlayer(event.getMatrixStack(), event.getTickDelta(), camera, player, outline, false, false);
        }
        try {
            chamsImmediate.draw();
        } catch (Throwable error) {
            if (chamsAllocator != null) {
                chamsAllocator.close();
                chamsAllocator = null;
                chamsImmediate = null;
            }
            throw error;
        }
        framePlayers.clear();
    }

    private void renderPlayer(MatrixStack matrices, float tickDelta, Vec3d camera, PlayerEntity player,
                              VertexConsumer consumer, boolean filled, boolean updateState) {
        if (!(player instanceof AbstractClientPlayerEntity clientPlayer)) return;
        EntityRenderer<?, ?> raw = mc.getEntityRenderDispatcher().getRenderer(player);
        if (!(raw instanceof PlayerEntityRenderer renderer)) return;

        PlayerEntityRenderState state = FrameEntityRenderStateCache.get(
                player, tickDelta, PlayerEntityRenderState.class);
        if (state != null) updateState = false;
        if (state == null) state = playerStates.get(player.getId());
        if (state == null) {
            state = renderer.createRenderState();
            playerStates.put(player.getId(), state);
            updateState = true;
        }
        if (updateState) renderer.updateRenderState(clientPlayer, state, tickDelta);
        PlayerEntityModel model = (PlayerEntityModel) renderer.getModel();
        model.setAngles(state);

        matrices.push();
        setupModelMatrix(matrices, state, renderer, camera, player, tickDelta);
        boolean friend = friendPlayerIds.contains(player.getId());
        if (filled) {
            drawModelBoxes(matrices, model, consumer, 0.0F,
                    friend ? frameFriendFillColor : frameFillColor, true);
        } else {
            int outlineColor = friend ? frameFriendOutlineColor : frameOutlineColor;
            if (frameGlow) {
                for (int layer = frameGlowLayers; layer >= 1; layer--) {
                    float expand = layer * 0.5F * frameGlowIntensity;
                    drawModelBoxes(matrices, model, consumer, expand, withAlpha(outlineColor,
                            Math.max(1, Math.round(alpha(outlineColor) * 0.7F / (layer + 1)))), false);
                }
            }
            drawModelBoxes(matrices, model, consumer, 0.0F, outlineColor, false);
        }
        matrices.pop();
    }

    private void setupModelMatrix(MatrixStack matrices, PlayerEntityRenderState state, PlayerEntityRenderer renderer,
                                  Vec3d camera, PlayerEntity player, float tickDelta) {
        Vec3d pos = player.getLerpedPos(tickDelta);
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

    private void drawModelBoxes(MatrixStack matrices, PlayerEntityModel model, VertexConsumer consumer,
                                float expand, int color, boolean filled) {
        ModelPart root = model.getRootPart();
        drawPart(matrices, root, model.head, consumer, -4, -8, -4, 8, 8, 8, expand, color, filled);
        drawPart(matrices, root, model.body, consumer, -4, 0, -2, 8, 12, 4, expand, color, filled);
        drawPart(matrices, root, model.rightArm, consumer, -3, -2, -2, 4, 12, 4, expand, color, filled);
        drawPart(matrices, root, model.leftArm, consumer, -1, -2, -2, 4, 12, 4, expand, color, filled);
        drawPart(matrices, root, model.rightLeg, consumer, -2, 0, -2, 4, 12, 4, expand, color, filled);
        drawPart(matrices, root, model.leftLeg, consumer, -2, 0, -2, 4, 12, 4, expand, color, filled);
    }

    private void drawPart(MatrixStack stack, ModelPart root, ModelPart part, VertexConsumer out,
                          float x, float y, float z, float width, float height, float depth,
                          float expand, int color, boolean filled) {
        stack.push();
        applyPartTransform(stack, root);
        applyPartTransform(stack, part);
        float e = expand * MODEL_SCALE;
        float x0 = x * MODEL_SCALE - e, y0 = y * MODEL_SCALE - e, z0 = z * MODEL_SCALE - e;
        float x1 = (x + width) * MODEL_SCALE + e, y1 = (y + height) * MODEL_SCALE + e, z1 = (z + depth) * MODEL_SCALE + e;
        Matrix4f matrix = stack.peek().getPositionMatrix();
        if (filled) drawBoxFaces(out, matrix, x0, y0, z0, x1, y1, z1, color);
        else drawBoxLines(out, matrix, x0, y0, z0, x1, y1, z1, color);
        stack.pop();
    }

    private void drawBoxFaces(VertexConsumer out, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int color) {
        quad(out, m, x0,y0,z0, x1,y0,z0, x1,y1,z0, x0,y1,z0, color);
        quad(out, m, x1,y0,z1, x0,y0,z1, x0,y1,z1, x1,y1,z1, color);
        quad(out, m, x0,y0,z1, x0,y0,z0, x0,y1,z0, x0,y1,z1, color);
        quad(out, m, x1,y0,z0, x1,y0,z1, x1,y1,z1, x1,y1,z0, color);
        quad(out, m, x0,y1,z0, x1,y1,z0, x1,y1,z1, x0,y1,z1, color);
        quad(out, m, x0,y0,z1, x1,y0,z1, x1,y0,z0, x0,y0,z0, color);
    }

    private static final float OUTLINE_HALF = 0.012F;

    private void drawBoxLines(VertexConsumer out, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int color) {
        // Edges as thin billboard-free quads (axis-aligned): DEBUG_LINES without a
        // line-width attribute produced garbage geometry (black screen).
        float h = OUTLINE_HALF;
        edge(out, m, x0, y0, z0, x1, y0, z0, h, color);
        edge(out, m, x1, y0, z0, x1, y0, z1, h, color);
        edge(out, m, x1, y0, z1, x0, y0, z1, h, color);
        edge(out, m, x0, y0, z1, x0, y0, z0, h, color);
        edge(out, m, x0, y1, z0, x1, y1, z0, h, color);
        edge(out, m, x1, y1, z0, x1, y1, z1, h, color);
        edge(out, m, x1, y1, z1, x0, y1, z1, h, color);
        edge(out, m, x0, y1, z1, x0, y1, z0, h, color);
        edge(out, m, x0, y0, z0, x0, y1, z0, h, color);
        edge(out, m, x1, y0, z0, x1, y1, z0, h, color);
        edge(out, m, x1, y0, z1, x1, y1, z1, h, color);
        edge(out, m, x0, y0, z1, x0, y1, z1, h, color);
    }

    /** One axis-aligned thin quad along the dominant axis of segment a-b. */
    private void edge(VertexConsumer out, Matrix4f m, float ax, float ay, float az,
                      float bx, float by, float bz, float h, int color) {
        float dx = Math.abs(bx - ax), dy = Math.abs(by - ay), dz = Math.abs(bz - az);
        if (dx >= dy && dx >= dz) {
            quad(out, m, ax, ay - h, az - h, bx, by - h, bz - h, bx, by + h, bz + h, ax, ay + h, az + h, color);
        } else if (dy >= dz) {
            quad(out, m, ax - h, ay, az - h, bx - h, by, bz - h, bx + h, by, bz + h, ax + h, ay, az + h, color);
        } else {
            quad(out, m, ax - h, ay - h, az, bx - h, by - h, bz, bx + h, by + h, bz, ax + h, ay + h, az, color);
        }
    }

    private void quad(VertexConsumer out, Matrix4f m, float x1, float y1, float z1, float x2, float y2, float z2,
                      float x3, float y3, float z3, float x4, float y4, float z4, int color) {
        vertex(out,m,x1,y1,z1,color); vertex(out,m,x2,y2,z2,color); vertex(out,m,x3,y3,z3,color); vertex(out,m,x4,y4,z4,color);
    }

    private void line(VertexConsumer out, Matrix4f m, float x1, float y1, float z1, float x2, float y2, float z2, int color) {
        vertex(out,m,x1,y1,z1,color); vertex(out,m,x2,y2,z2,color);
    }

    private void vertex(VertexConsumer out, Matrix4f m, float x, float y, float z, int baseColor) {
        int rgb = baseColor & 0xFFFFFF;
        boolean friendColor = rgb == (FRIEND_FILL & 0xFFFFFF)
                || rgb == (FRIEND_OUTLINE & 0xFFFFFF);
        int spatialColor = friendColor
                ? baseColor
                : ColorUtil.themeAt(
                        x * 0.31f + y * 0.47f + z * 0.23f,
                        alpha(baseColor));
        int color = frameWaves ? waveColor(spatialColor, x, y, z) : spatialColor;
        out.vertex(m, x, y, z).color(color);
    }

    private int waveColor(int color, float x, float y, float z) {
        double phase = (x * frameWaveScale * frameWaveDensity + z * frameWaveDensity
                + frameWaveTime * frameWaveSpeedX + y * frameWaveScale
                - frameWaveTime * frameWaveSpeedY) * 7.0;
        float energy = (float) (0.55 + 0.45 * Math.sin(phase));
        float brightness = 0.35F + energy * (0.35F + 0.30F * frameWaveGlow);
        return scaleRgb(color, brightness, 0.45F + energy * 0.55F);
    }

    private void prepareFrameStyle() {
        frameWaveTime = System.currentTimeMillis() / 1000.0;
        // Only outline: no fill pass, no waves, no glow layers, no pulse — just the outline.
        frameOnlyOutline = onlyOutline.get();
        frameWaves = !frameOnlyOutline && waves.get();
        frameWaveScale = waveScale.get().floatValue();
        frameWaveDensity = waveDensity.get().floatValue();
        frameWaveSpeedX = waveSpeedX.get().floatValue();
        frameWaveSpeedY = waveSpeedY.get().floatValue();
        frameWaveGlow = waveGlow.get().floatValue();
        frameGlow = !frameOnlyOutline && glow.get();
        frameGlowLayers = Math.max(1, Math.round(glowLayers.get().floatValue()));
        frameGlowIntensity = glowIntensity.get().floatValue();

        float pulseMultiplier = 1.0F;
        if (!frameOnlyOutline && pulse.get()) {
            float value = (float) ((Math.sin(frameWaveTime * pulseSpeed.get() * Math.PI) + 1.0) * 0.5);
            pulseMultiplier = 0.65F + 0.35F * value;
        }
        int clientColor = Renderer2D.ColorUtil.getClientColor();
        frameFillColor = applyPulse(vivid(clientColor, 1.18F, 1.12F, 130), pulseMultiplier);
        frameOutlineColor = applyPulse(vivid(clientColor, 1.12F, 1.08F, 255), pulseMultiplier);
        frameFriendFillColor = applyPulse(FRIEND_FILL, pulseMultiplier);
        frameFriendOutlineColor = applyPulse(FRIEND_OUTLINE, pulseMultiplier);
    }

    private static int applyPulse(int color, float multiplier) {
        return multiplier == 1.0F
                ? color
                : withAlpha(color, Math.round(alpha(color) * multiplier));
    }

    private int vivid(int color, float saturationBoost, float brightnessBoost, int alpha) {
        float[] hsb = Color.RGBtoHSB(red(color), green(color), blue(color), hsbScratch);
        int rgb = Color.HSBtoRGB(hsb[0], MathHelper.clamp(hsb[1] * saturationBoost, 0.0F, 1.0F),
                MathHelper.clamp(Math.max(hsb[2], 0.8F) * brightnessBoost, 0.0F, 1.0F));
        return (alpha << 24) | (rgb & 0xFFFFFF);
    }

    private static int scaleRgb(int color, float brightness, float alphaMultiplier) {
        return (Math.max(0, Math.min(255, Math.round(alpha(color) * alphaMultiplier)) ) << 24)
                | (Math.max(0, Math.min(255, Math.round(red(color) * brightness))) << 16)
                | (Math.max(0, Math.min(255, Math.round(green(color) * brightness))) << 8)
                | Math.max(0, Math.min(255, Math.round(blue(color) * brightness)));
    }

    private boolean affects(PlayerEntity player, boolean friend) {
        if (!enable || player == null || !player.isAlive()
                || (hideNaked.get() && isNaked(player))) {
            return false;
        }
        if (player == mc.player) {
            // Never draw chams on yourself: in first person the boxes sit on the camera and
            // (no depth test) flood the whole screen black. Self-chams only in 3rd person.
            return rendering.settings.get(2).get()
                    && mc.options.getPerspective() != Perspective.FIRST_PERSON;
        }
        return friend ? rendering.settings.get(1).get() : rendering.settings.get(0).get();
    }

    public boolean affects(PlayerEntity player) {
        if (!enable || player == null || !player.isAlive() || (hideNaked.get() && isNaked(player))) return false;
        if (player == mc.player) return rendering.get("Себя") && mc.options.getPerspective() != Perspective.FIRST_PERSON;
        return isFriend(player) ? rendering.get("Друзей") : rendering.get("Игроков");
    }


    public boolean shouldHideBaseModel(PlayerEntity player) { return hideOriginal.get() && affects(player); }
    public boolean shouldHideItemsAndCape(PlayerEntity player) { return hideItemsAndCape.get() && affects(player); }

    private static boolean isNaked(PlayerEntity player) {
        for (EquipmentSlot slot : ARMOR_SLOTS)
            if (!player.getEquippedStack(slot).isEmpty()) return false;
        return true;
    }
    private static boolean isFriend(PlayerEntity player) { return FriendStorage.isFriend(player.getName().getString()); }
    private static int red(int color) { return color >> 16 & 255; }
    private static int green(int color) { return color >> 8 & 255; }
    private static int blue(int color) { return color & 255; }
    private static int alpha(int color) { return color >>> 24; }
    private static int withAlpha(int color, int alpha) { return (color & 0xFFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24); }

    private void applyPartTransform(MatrixStack matrices, ModelPart part) {
        matrices.translate(part.originX * MODEL_SCALE, part.originY * MODEL_SCALE, part.originZ * MODEL_SCALE);
        if (part.roll != 0.0F || part.yaw != 0.0F || part.pitch != 0.0F)
            matrices.multiply(partRotation.identity().rotateZYX(part.roll, part.yaw, part.pitch));
        if (part.xScale != 1.0F || part.yScale != 1.0F || part.zScale != 1.0F)
            matrices.scale(part.xScale, part.yScale, part.zScale);
    }
}
