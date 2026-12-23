package realclient.module.impl.visuals;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import org.joml.Matrix4f;
import realclient.event.EventInit;
import realclient.event.render.EventRender3D;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.renderengine.render.Renderer2D;
import realclient.renderengine.render.WaveBlockOverlayRenderer;
import realclient.utils.render.ColorUtil;

@IModule(name = "Shader Block", description = "Анимированная обводка блока", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class BlockOutline extends Module {

    public final ModeSetting shaderMode = new ModeSetting("Режим шейдера", "Default",
        "Default", "Cloud", "Rainbow", "Water", "Ocean");
    public final SliderSetting shaderAlpha = new SliderSetting("Прозрачность шейдера", 0.75, 0.05, 1.0, 0.05)
        .hidden(() -> shaderMode.is("Default"));
    public final BooleanSetting breakEffect = new BooleanSetting("Эффект ломания", true);
    public final SliderSetting breakSpeed = new SliderSetting("Скорость эффекта", 1.0, 0.5, 3.0, 0.1, false);

    private float smoothTopAlpha = -1.0f;
    private float smoothBottomAlpha = -1.0f;
    private BufferAllocator blockOutlineAllocator = null;
    private VertexConsumerProvider.Immediate blockOutlineImmediate;
    private BlockPos lastBreakPos = null;
    private long breakStartTime = 0L;
    private boolean isBreaking = false;
    private BlockPos hoveredBlock;
    private BlockPos lastTargetPos;
    private long lastTargetAt;
    private Vec3d animatedHoverCenter;

    private static final RenderPipeline QUADS_PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(new RenderPipeline.Snippet[]{ RenderPipelines.POSITION_COLOR_SNIPPET })
            .withLocation(Identifier.of("realclient", "pipeline/blockoutline_quads"))
            .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.QUADS)
            .withCull(false)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withBlend(BlendFunction.TRANSLUCENT)
            .build());
    private static final RenderPipeline LINES_PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(new RenderPipeline.Snippet[]{ RenderPipelines.POSITION_COLOR_SNIPPET })
            .withLocation(Identifier.of("realclient", "pipeline/blockoutline_lines"))
            .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.DEBUG_LINES)
            .withCull(false)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withBlend(BlendFunction.TRANSLUCENT)
            .build());

    private static final RenderLayer QUADS_LAYER = RenderLayer.of("blockoutline_quads",
        RenderSetup.builder(QUADS_PIPELINE).expectedBufferSize(2097152).translucent().build());
    private static final RenderLayer LINES_LAYER = RenderLayer.of("blockoutline_lines",
        RenderSetup.builder(LINES_PIPELINE).expectedBufferSize(65536).translucent().build());

    public BlockOutline() {
        addSettings(shaderMode, shaderAlpha, breakEffect, breakSpeed);
    }

    @Override
    public void onDisable() {
        super.onDisable();
        if (blockOutlineAllocator != null) { blockOutlineAllocator.close(); blockOutlineAllocator = null; }
        blockOutlineImmediate = null;
        WaveBlockOverlayRenderer.getInstance().invalidate();
        hoveredBlock = null;
        animatedHoverCenter = null;
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        if (!this.enable) return;
        if (mc.world == null || mc.player == null) return;
        long frameNow = System.currentTimeMillis();
        BlockPos blockPos;
        if (mc.crosshairTarget != null && mc.crosshairTarget.getType() == HitResult.Type.BLOCK) {
            blockPos = ((BlockHitResult) mc.crosshairTarget).getBlockPos();
            lastTargetPos = blockPos;
            lastTargetAt = frameNow;
        } else if (lastTargetPos != null && frameNow - lastTargetAt < 150L) {
            // the crosshair target flips for a frame now and then: do not drop the shader for that
            blockPos = lastTargetPos;
        } else {
            isBreaking = false;
            hoveredBlock = null;
            animatedHoverCenter = null;
            lastTargetPos = null;
            return;
        }
        updateHoverAnimation(blockPos);

        boolean attacking = mc.options.attackKey.isPressed();
        if (attacking) {
            if (lastBreakPos == null || !lastBreakPos.equals(blockPos)) {
                lastBreakPos = blockPos;
                breakStartTime = System.currentTimeMillis();
            }
            isBreaking = true;
        } else {
            isBreaking = false;
        }

        BlockState state = mc.world.getBlockState(blockPos);
        VoxelShape shape = state.getOutlineShape(mc.world, blockPos);
        if (shape.isEmpty()) return;

        Vec3d camPos = mc.gameRenderer.getCamera().getCameraPos();
        Box rawBB = shape.getBoundingBox();
        Box bb = new Box(
            rawBB.minX + blockPos.getX() - camPos.x - 0.002,
            rawBB.minY + blockPos.getY() - camPos.y - 0.002,
            rawBB.minZ + blockPos.getZ() - camPos.z - 0.002,
            rawBB.maxX + blockPos.getX() - camPos.x + 0.002,
            rawBB.maxY + blockPos.getY() - camPos.y + 0.002,
            rawBB.maxZ + blockPos.getZ() - camPos.z + 0.002
        );

        int color = Renderer2D.ColorUtil.getClientColor();
        int[] themePalette = Renderer2D.ColorUtil.getClientPalette(255);

        MatrixStack matrices = event.getMatrixStack();
        Matrix4f matrix = matrices.peek().getPositionMatrix();

        if (!shaderMode.is("Default")) {
            Vec3d animated = animatedHoverCenter != null ? animatedHoverCenter : blockPos.toCenterPos();
            Box shaderBox = new Box(
                rawBB.minX + animated.x - 0.5 - camPos.x - 0.002,
                rawBB.minY + animated.y - 0.5 - camPos.y - 0.002,
                rawBB.minZ + animated.z - 0.5 - camPos.z - 0.002,
                rawBB.maxX + animated.x - 0.5 - camPos.x + 0.002,
                rawBB.maxY + animated.y - 0.5 - camPos.y + 0.002,
                rawBB.maxZ + animated.z - 0.5 - camPos.z + 0.002
            );
            WaveBlockOverlayRenderer.getInstance().render(matrix, event.projectionMatrixView(), shaderBox,
                shaderMode.get(), shaderAlpha.get().floatValue(), themePalette);
        }

        BufferAllocator allocator = blockOutlineAllocator;
        if (allocator == null) {
            allocator = new BufferAllocator(2097152);
            blockOutlineAllocator = allocator;
            blockOutlineImmediate = VertexConsumerProvider.immediate(allocator);
        }
        VertexConsumerProvider.Immediate immediate = blockOutlineImmediate;

        try {
            if (shaderMode.is("Default")) {
                VertexConsumer quadBuf = immediate.getBuffer(QUADS_LAYER);

                double timeSec = System.currentTimeMillis() / 1000.0;
                float t = (float) ((Math.sin(timeSec * 2.0 * Math.PI * 0.35) + 1.0) * 0.5);
                int targetTop = (int) (255 * (1.0f - t) + 30 * t);
                int targetBottom = (int) (30 * (1.0f - t) + 255 * t);

                if (smoothTopAlpha < 0) {
                    smoothTopAlpha = targetTop;
                    smoothBottomAlpha = targetBottom;
                } else {
                    smoothTopAlpha += (targetTop - smoothTopAlpha) * 0.06f;
                    smoothBottomAlpha += (targetBottom - smoothBottomAlpha) * 0.06f;
                }

                int topColor = setAlpha(ColorUtil.themeAt(0.0f, 255), (int) smoothTopAlpha);
                int bottomColor = setAlpha(ColorUtil.themeAt(2.0f / 3.0f, 255), (int) smoothBottomAlpha);
                renderGradientBox(quadBuf, matrix, bb, topColor, bottomColor);
            }

            if (breakEffect.get() && isBreaking) {
                long now = System.currentTimeMillis();
                float timeSinceBreak = (now - breakStartTime) / 1000.0f;
                float speed = (float) breakSpeed.current;
                VertexConsumer lineBuf = immediate.getBuffer(LINES_LAYER);
                renderBreakWaves(lineBuf, matrix, bb, color, timeSinceBreak, speed);
            }

            immediate.draw();
        } finally {

        }
    }

    private static int setAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    private void updateHoverAnimation(BlockPos target) {
        Vec3d targetCenter = target.toCenterPos();
        if (hoveredBlock == null || animatedHoverCenter == null) {
            hoveredBlock = target;
            animatedHoverCenter = targetCenter;
            return;
        }
        hoveredBlock = target;
        Vec3d delta = targetCenter.subtract(animatedHoverCenter);
        animatedHoverCenter = delta.lengthSquared() > 0.0001D
            ? animatedHoverCenter.add(delta.multiply(0.15D)) : targetCenter;
    }

    private void renderGradientBox(VertexConsumer buf, Matrix4f m, Box bb, int top, int bot) {
        float rT = ((top >> 16) & 0xFF) / 255f, gT = ((top >> 8) & 0xFF) / 255f, bT = (top & 0xFF) / 255f, aT = ((top >> 24) & 0xFF) / 255f;
        float rB = ((bot >> 16) & 0xFF) / 255f, gB = ((bot >> 8) & 0xFF) / 255f, bB = (bot & 0xFF) / 255f, aB = ((bot >> 24) & 0xFF) / 255f;
        float x0 = (float)bb.minX, y0 = (float)bb.minY, z0 = (float)bb.minZ;
        float x1 = (float)bb.maxX, y1 = (float)bb.maxY, z1 = (float)bb.maxZ;

        buf.vertex(m, x0, y0, z0).color(rB, gB, bB, aB);
        buf.vertex(m, x1, y0, z0).color(rB, gB, bB, aB);
        buf.vertex(m, x1, y0, z1).color(rB, gB, bB, aB);
        buf.vertex(m, x0, y0, z1).color(rB, gB, bB, aB);
        buf.vertex(m, x0, y1, z0).color(rT, gT, bT, aT);
        buf.vertex(m, x0, y1, z1).color(rT, gT, bT, aT);
        buf.vertex(m, x1, y1, z1).color(rT, gT, bT, aT);
        buf.vertex(m, x1, y1, z0).color(rT, gT, bT, aT);
        buf.vertex(m, x0, y0, z1).color(rB, gB, bB, aB); buf.vertex(m, x1, y0, z1).color(rB, gB, bB, aB);
        buf.vertex(m, x1, y1, z1).color(rT, gT, bT, aT); buf.vertex(m, x0, y1, z1).color(rT, gT, bT, aT);
        buf.vertex(m, x0, y0, z0).color(rB, gB, bB, aB); buf.vertex(m, x0, y1, z0).color(rT, gT, bT, aT);
        buf.vertex(m, x1, y1, z0).color(rT, gT, bT, aT); buf.vertex(m, x1, y0, z0).color(rB, gB, bB, aB);
        buf.vertex(m, x0, y0, z0).color(rB, gB, bB, aB); buf.vertex(m, x0, y0, z1).color(rB, gB, bB, aB);
        buf.vertex(m, x0, y1, z1).color(rT, gT, bT, aT); buf.vertex(m, x0, y1, z0).color(rT, gT, bT, aT);
        buf.vertex(m, x1, y0, z0).color(rB, gB, bB, aB); buf.vertex(m, x1, y1, z0).color(rT, gT, bT, aT);
        buf.vertex(m, x1, y1, z1).color(rT, gT, bT, aT); buf.vertex(m, x1, y0, z1).color(rB, gB, bB, aB);
    }

    private void renderBreakWaves(VertexConsumer buf, Matrix4f m, Box bb, int color, float timeSince, float speed) {
        int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, b = color & 0xFF;
        for (int wave = 0; wave < 3; wave++) {
            float wt = (timeSince * speed + wave * 0.3f) % 1.5f;
            if (wt > 1.0f) continue;
            float expand = wt * 0.3f;
            float alpha = (1.0f - wt);
            Box wb = bb.expand(expand);
            float x0 = (float)wb.minX, y0 = (float)wb.minY, z0 = (float)wb.minZ;
            float x1 = (float)wb.maxX, y1 = (float)wb.maxY, z1 = (float)wb.maxZ;
            int a = (int)(alpha*255);
            buf.vertex(m, x0, y0, z0).color(r, g, b, a); buf.vertex(m, x1, y0, z0).color(r, g, b, a);
            buf.vertex(m, x1, y0, z0).color(r, g, b, a); buf.vertex(m, x1, y0, z1).color(r, g, b, a);
            buf.vertex(m, x1, y0, z1).color(r, g, b, a); buf.vertex(m, x0, y0, z1).color(r, g, b, a);
            buf.vertex(m, x0, y0, z1).color(r, g, b, a); buf.vertex(m, x0, y0, z0).color(r, g, b, a);
            buf.vertex(m, x0, y1, z0).color(r, g, b, a); buf.vertex(m, x1, y1, z0).color(r, g, b, a);
            buf.vertex(m, x1, y1, z0).color(r, g, b, a); buf.vertex(m, x1, y1, z1).color(r, g, b, a);
            buf.vertex(m, x1, y1, z1).color(r, g, b, a); buf.vertex(m, x0, y1, z1).color(r, g, b, a);
            buf.vertex(m, x0, y1, z1).color(r, g, b, a); buf.vertex(m, x0, y1, z0).color(r, g, b, a);
        }
    }
}
