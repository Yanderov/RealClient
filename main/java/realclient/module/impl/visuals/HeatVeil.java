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
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.block.AbstractFurnaceBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CampfireBlock;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;
import realclient.event.EventInit;
import realclient.event.lifecycle.ClientTickEvent;
import realclient.event.render.EventRender3D;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;

@IModule(name = "HeatVeil", description = "Локальное дрожание горячего воздуха над лавой, огнём и печами", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class HeatVeil extends Module {
    private static final Identifier SHADER = Identifier.of("realclient", "core/heat_veil");
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("realclient", "pipeline/heat_veil"))
                    .withVertexShader(Identifier.of("realclient", "core/hands_fullscreen"))
                    .withFragmentShader(SHADER)
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("SurfaceEffect", UniformType.UNIFORM_BUFFER)
                    .withSampler("SceneSampler")
                    .withSampler("DepthSampler")
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build());

    private final BooleanSetting lava = new BooleanSetting("Лава", true);
    private final BooleanSetting fireIKostry = new BooleanSetting("Огонь и костры", true);
    private final BooleanSetting magmaIPechi = new BooleanSetting("Магма и печи", true);
    private final SliderSetting strengthIskazheniya = new SliderSetting("Сила искажения", 4.0, 0.5, 10.0, 0.25);
    private final SliderSetting heightMareva = new SliderSetting("Высота марева", 2.2, 0.5, 4.0, 0.1);
    private final SliderSetting speedVihrei = new SliderSetting("Скорость вихрей", 1.0, 0.2, 2.5, 0.1);
    private final SliderSetting radiusPoiska = new SliderSetting("Радиус поиска", 12.0, 4.0, 16.0, 1.0);
    private final SliderSetting limitObemov = new SliderSetting("Лимит объёмов", 16.0, 4.0, 24.0, 1.0);

    private final Matrix4f matrix = new Matrix4f();
    private final FrustumIntersection frustum = new FrustumIntersection();
    private final Map<BlockPos, BlockTarget> map = new HashMap<>();
    private final List<BlockPos> offsets = new ArrayList<>();
    private Object level;
    private BlockPos anchor;
    private int scanIndex;
    private int scanRadius;
    private int tickCounter;

    private GpuTexture sceneTexture;
    private GpuTextureView sceneView;
    private GpuBuffer uniformBuffer;
    private GpuBuffer dummyVertex;
    private int sceneWidth;
    private int sceneHeight;

    public HeatVeil() {
        addSettings(new Setting[]{lava, fireIKostry, magmaIPechi, strengthIskazheniya, heightMareva, speedVihrei, radiusPoiska, limitObemov});
    }

    @Override
    public void onDisable() {
        refresh();
        super.onDisable();
    }

    public void refresh() {
        closeFullscreen();
        map.clear();
        offsets.clear();
        level = null;
        anchor = null;
        scanIndex = scanRadius = tickCounter = 0;
    }

    private void closeFullscreen() {
        if (sceneView != null && !sceneView.isClosed()) sceneView.close();
        if (sceneTexture != null && !sceneTexture.isClosed()) sceneTexture.close();
        if (uniformBuffer != null && !uniformBuffer.isClosed()) uniformBuffer.close();
        if (dummyVertex != null && !dummyVertex.isClosed()) dummyVertex.close();
        sceneView = null;
        sceneTexture = null;
        uniformBuffer = null;
        dummyVertex = null;
        sceneWidth = sceneHeight = 0;
    }

    private static boolean isStateValid(BlockState state) {
        return state.contains(Properties.LIT) && state.get(Properties.LIT);
    }

    private BlockTarget scanPos(BlockPos pos) {
        if (level == null || !mc.world.isChunkLoaded(pos)) return null;
        BlockState state = mc.world.getBlockState(pos);
        float base;
        float power;
        FluidState fluid = state.getFluidState();
        if (lava.get() && fluid.isIn(FluidTags.LAVA)) {
            if (mc.world.getFluidState(pos.up()).isIn(FluidTags.LAVA)) return null;
            base = fluid.getHeight(mc.world, pos);
            power = 1.0F;
        } else if (fireIKostry.get() && state.getBlock() instanceof AbstractFireBlock) {
            base = 0.12F;
            power = 0.85F;
        } else if (fireIKostry.get() && state.getBlock() instanceof CampfireBlock && isStateValid(state)) {
            base = 0.45F;
            power = 0.85F;
        } else {
            if (!magmaIPechi.get() || (!state.isOf(Blocks.MAGMA_BLOCK)
                    && (!(state.getBlock() instanceof AbstractFurnaceBlock) || !isStateValid(state)))) {
                return null;
            }
            base = 1.0F;
            power = 0.5F;
        }
        return mc.world.getBlockState(pos.up()).isOpaque() ? null : new BlockTarget(pos, base, power);
    }

    private Box scanBlockTarget(BlockTarget target) {
        double value = target.block().getY() + target.base();
        double top = value + heightMareva.get().floatValue() * (0.65 + target.power() * 0.35);
        for (int y = target.block().getY() + 1; y < Math.ceil(top); y++) {
            BlockPos above = new BlockPos(target.block().getX(), y, target.block().getZ());
            if (mc.world.getBlockState(above).isOpaque()) {
                top = Math.min(top, y);
                break;
            }
        }
        return new Box(target.block().getX(), value, target.block().getZ(),
                target.block().getX() + 1, Math.max(value + 0.01, top), target.block().getZ() + 1);
    }

    private static boolean isBlockTargetValid(BlockTarget base, BlockTarget other, Set<BlockPos> used) {
        return other != null && !used.contains(other.block())
                && Math.abs(base.base() - other.base()) < 0.01 && base.power() == other.power();
    }

    @EventInit
    public void onTick(ClientTickEvent event) {
        scan();
    }

    private void scan() {
        if (level != mc.world) {
            refresh();
            level = mc.world;
        }
        if (level == null || mc.player == null || mc.isPaused()) return;
        tickCounter++;
        BlockPos playerPos = mc.player.getBlockPos();
        int radius = (int) Math.round(radiusPoiska.get());
        if (radius != scanRadius) {
            offsets.clear();
            for (int i = -Math.min(radius, 7); i <= Math.min(radius, 5); i++) {
                for (int j = -radius; j <= radius; j++) {
                    for (int k = -radius; k <= radius; k++) {
                        if (k * k + i * i + j * j <= radius * radius) offsets.add(new BlockPos(k, i, j));
                    }
                }
            }
            offsets.sort(Comparator.comparingDouble(p -> p.getX() * p.getX() + p.getY() * p.getY() + p.getZ() * p.getZ()));
            scanRadius = radius;
            scanIndex = 0;
            map.clear();
            anchor = playerPos;
        }
        if (anchor == null || anchor.getSquaredDistance(playerPos) > 16.0) {
            map.clear();
            anchor = playerPos;
            scanIndex = 0;
        }
        Iterator<Map.Entry<BlockPos, BlockTarget>> it = map.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, BlockTarget> entry = it.next();
            BlockTarget updated = entry.getKey().getSquaredDistance(playerPos) <= (double) radius * radius
                    ? scanPos(entry.getKey()) : null;
            if (updated == null) it.remove();
            else entry.setValue(updated);
        }
        for (int n = 0; n < 512 && !offsets.isEmpty(); n++) {
            if (scanIndex >= offsets.size()) {
                scanIndex = 0;
                anchor = playerPos;
                break;
            }
            BlockPos candidate = anchor.add(offsets.get(scanIndex++));
            if (candidate.getSquaredDistance(playerPos) > (double) radius * radius) continue;
            BlockTarget target = scanPos(candidate);
            if (target != null && (map.size() < 1024 || map.containsKey(candidate))) {
                map.put(candidate, target);
            }
        }
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        if (!enable || mc.player == null || mc.world == null || level != mc.world || map.isEmpty()) return;
        if (mc.currentScreen != null) return;
        if (!mc.world.getFluidState(mc.player.getBlockPos()).isEmpty()) return;

        Matrix4f viewProj = new Matrix4f(event.getProjectionMatrix()).mul(event.getMatrixStack().peek().getPositionMatrix());
        matrix.set(viewProj);
        frustum.set(matrix);
        matrix.invert();

        Vec3d cameraPos = event.getCameraPos();
        List<BlockTarget> sorted = new ArrayList<>(map.values());
        sorted.sort(Comparator.comparingDouble(t -> Vec3d.ofCenter(t.block()).squaredDistanceTo(cameraPos)));
        int limit = Math.min((int) Math.round(limitObemov.get()), 24);
        List<BoxEntry> boxes = new ArrayList<>();
        Set<BlockPos> used = new HashSet<>();
        for (BlockTarget target : sorted) {
            if (used.contains(target.block())) continue;
            Box box = scanBlockTarget(target);
            BlockTarget east = map.get(target.block().east());
            BlockTarget south = map.get(target.block().south());
            BlockTarget southEast = map.get(target.block().east().south());
            if (isBlockTargetValid(target, east, used)
                    && isBlockTargetValid(target, south, used)
                    && isBlockTargetValid(target, southEast, used)
                    && Math.abs(scanBlockTarget(east).maxY - box.maxY) < 0.01
                    && Math.abs(scanBlockTarget(south).maxY - box.maxY) < 0.01
                    && Math.abs(scanBlockTarget(southEast).maxY - box.maxY) < 0.01) {
                box = new Box(box.minX, box.minY, box.minZ, box.maxX + 1.0, box.maxY, box.maxZ + 1.0);
                used.add(east.block());
                used.add(south.block());
                used.add(southEast.block());
            }
            used.add(target.block());
            Box rel = box.offset(-cameraPos.x, -cameraPos.y, -cameraPos.z);
            if (frustum.intersectAab((float) rel.minX, (float) rel.minY, (float) rel.minZ, (float) rel.maxX, (float) rel.maxY, (float) rel.maxZ) != FrustumIntersection.OUTSIDE) {
                boxes.add(new BoxEntry(rel, target.power()));
                if (boxes.size() >= limit) break;
            }
        }
        if (boxes.isEmpty()) return;

        Framebuffer fb = mc.getFramebuffer();
        if (fb == null || fb.textureWidth <= 0 || fb.textureHeight <= 0) return;
        ensureScene(fb);
        if (sceneTexture == null || sceneView == null) return;

        float time = tickCounter / 20.0F;
        ByteBuffer buffer;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            Std140Builder builder = Std140Builder.onStack(stack, 864)
                    .putMat4f(matrix)
                    .putVec4(time % 3600.0F, boxes.size(), strengthIskazheniya.get().floatValue(), speedVihrei.get().floatValue())
                    .putVec4(fb.textureWidth, fb.textureHeight, 0.0F, 0.0F);
            for (int i = 0; i < 24; i++) {
                if (i >= boxes.size()) {
                    builder.putVec4(0.0F, 0.0F, 0.0F, 0.0F).putVec4(0.0F, 0.0F, 0.0F, 0.0F);
                } else {
                    BoxEntry e = boxes.get(i);
                    builder.putVec4((float) e.box().minX, (float) e.box().minY, (float) e.box().minZ, e.power())
                            .putVec4((float) e.box().maxX, (float) e.box().maxY, (float) e.box().maxZ, 0.0F);
                }
            }
            buffer = builder.get().duplicate();
        }
        if (uniformBuffer == null || uniformBuffer.isClosed()) {
            uniformBuffer = RenderSystem.getDevice().createBuffer(() -> "heat_veil uniforms", GpuBuffer.USAGE_UNIFORM, 864L);
        }
        if (dummyVertex == null || dummyVertex.isClosed()) {
            ByteBuffer dummy = ByteBuffer.allocateDirect(4);
            dummy.putInt(0);
            dummy.flip();
            dummyVertex = RenderSystem.getDevice().createBuffer(() -> "heat_veil dummy", GpuBuffer.USAGE_VERTEX, dummy);
        }
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.writeToBuffer(uniformBuffer.slice(), buffer);
        encoder.copyTextureToTexture(fb.getColorAttachment(), sceneTexture, 0, 0, 0, 0, 0, fb.textureWidth, fb.textureHeight);
        try (RenderPass pass = encoder.createRenderPass(() -> "heatVeil", fb.getColorAttachmentView(), OptionalInt.empty())) {
            pass.setPipeline(PIPELINE);
            pass.setVertexBuffer(0, dummyVertex);
            pass.setUniform("SurfaceEffect", uniformBuffer.slice());
            pass.bindTexture("SceneSampler", sceneView, RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
            pass.bindTexture("DepthSampler", fb.getDepthAttachmentView(), RenderSystem.getSamplerCache().get(FilterMode.NEAREST));
            pass.draw(0, 6);
        }
    }

    private void ensureScene(Framebuffer fb) {
        int w = fb.textureWidth;
        int h = fb.textureHeight;
        if (sceneTexture != null && sceneView != null && !sceneTexture.isClosed() && !sceneView.isClosed()
                && sceneWidth == w && sceneHeight == h
                && sceneTexture.getFormat() == fb.getColorAttachment().getFormat()) {
            return;
        }
        closeFullscreen();
        sceneTexture = RenderSystem.getDevice().createTexture(
                () -> "heat_veil scene", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC
                        | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                fb.getColorAttachment().getFormat(), w, h, 1, 1);
        sceneView = RenderSystem.getDevice().createTextureView(sceneTexture);
        sceneWidth = w;
        sceneHeight = h;
    }

    private record BoxEntry(Box box, float power) {
    }

    private record BlockTarget(BlockPos block, float base, float power) {
    }
}