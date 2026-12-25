package realclient.module.impl.visuals;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;
import net.minecraft.block.entity.*;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexConsumerProvider.Immediate;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.WorldChunk;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import realclient.event.EventInit;
import realclient.event.render.EventRender3D;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.HueSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.mixin.FrustumInvoker;

import java.util.ArrayList;
import java.util.List;

@IModule(name = "Storage ESP", description = "Outline around chests and other storage", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class ContainerESP extends Module {

    private static final int SCAN_RADIUS = 8;

    private final BooleanSetting chests = new BooleanSetting("Chests", true);
    private final BooleanSetting enderChests = new BooleanSetting("Ender Chests", true);
    private final BooleanSetting barrels = new BooleanSetting("Barrels", true);
    private final BooleanSetting shulkers = new BooleanSetting("Shulkers", true);
    private final BooleanSetting spawners = new BooleanSetting("Spawners", true);
    private final BooleanSetting minecarts = new BooleanSetting("Minecarts", true);
    private final BooleanSetting hoppers = new BooleanSetting("Hoppers And Furnaces", false);
    private final realclient.module.api.setting.impl.MultiBooleanSetting types = new realclient.module.api.setting.impl.MultiBooleanSetting(
            "Что подсвечивать", chests, enderChests, barrels, shulkers, spawners, minecarts, hoppers);
    private final HueSetting outlineColor = new HueSetting("Main Color", 10.0F);
    private final SliderSetting lineThickness = new SliderSetting("Line Thickness", 0.003, 0.0005, 0.01, 0.0005);
    private int appliedFilter = -1;

    // В 1.21.11 линии (DrawMode.LINES) требуют формат с нормалью и шириной, поэтому контур рисуется тонкими
    // параллелепипедами-рёбрами через обычный пайплайн квадов — это гарантированно видно.
    private static final RenderPipeline OUTLINE_PIPELINE = RenderPipelines.register(
          RenderPipeline.builder(new Snippet[] { RenderPipelines.POSITION_COLOR_SNIPPET })
                .withLocation(Identifier.of("realclient", "container_esp_outline"))
                .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.QUADS)
                .withCull(false)
                .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                .withDepthWrite(false)
                .withBlend(BlendFunction.LIGHTNING)
                .build());
    private static final RenderLayer OUTLINE_LAYER = RenderLayer.of("container_esp_outline", RenderSetup.builder(OUTLINE_PIPELINE).expectedBufferSize(4096).translucent().build());
    private static final float[][] CORNER_OFFSETS = {
            {0F, 0F, 0F}, {1F, 0F, 0F}, {1F, 1F, 0F}, {0F, 1F, 0F},
            {0F, 0F, 1F}, {1F, 0F, 1F}, {1F, 1F, 1F}, {0F, 1F, 1F}
    };
    private static final int[][] BOX_EDGES = {
            {0, 1}, {1, 2}, {2, 3}, {3, 0},
            {4, 5}, {5, 6}, {6, 7}, {7, 4},
            {0, 4}, {1, 5}, {2, 6}, {3, 7}
    };
    private boolean renderErrorLogged;
    private BufferAllocator allocator = null;
    private Immediate immediate = null;
    private final List<ContainerEntry> cachedContainers = new ArrayList<>();
    private final List<ContainerEntry> containerPool = new ArrayList<>();
    private final List<ContainerEntry> minecartPool = new ArrayList<>();
    private final List<ContainerEntry> visibleContainers = new ArrayList<>();
    private Object cachedWorld;
    private long blockEntityRevision;
    private long cachedBlockEntityRevision = Long.MIN_VALUE;
    private int cachedPlayerChunkX = Integer.MIN_VALUE;
    private int cachedPlayerChunkZ = Integer.MIN_VALUE;
    private Frustum viewFrustum;
    private final Vector3f edgeDirection = new Vector3f();
    private final Vector3f edgeToCamera = new Vector3f();
    private final Vector3f edgeSide = new Vector3f();
    private final Vector3f cameraUp = new Vector3f(0F, 1F, 0F);
    private final Vector3f cameraRight = new Vector3f(1F, 0F, 0F);
    private final Vector3f edgeUp = new Vector3f(0F, 1F, 0F);
    private final Vector3f edgeRight = new Vector3f(1F, 0F, 0F);

    public ContainerESP() {
        addSettings(types, outlineColor, lineThickness);
        ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register((blockEntity, world) -> blockEntityRevision++);
        ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((blockEntity, world) -> blockEntityRevision++);
    }

    @EventInit
    private void onRender3D(EventRender3D event) {
        if (mc.world == null || mc.player == null) return;

        Vec3d cameraPos = mc.gameRenderer.getCamera().getCameraPos();
        var cameraRotation = mc.gameRenderer.getCamera().getRotation();
        cameraRotation.transform(cameraUp.set(0F, 1F, 0F));
        cameraRotation.transform(cameraRight.set(1F, 0F, 0F));
        MatrixStack matrices = event.getMatrixStack();

        if (allocator == null) {
            allocator = new BufferAllocator(262144);
            immediate = VertexConsumerProvider.immediate(allocator);
        }

        try {
            refreshContainerCache();
            collectVisibleContainers(event, cameraPos);

            Matrix4f baseMatrix = matrices.peek().getPositionMatrix();
            int color = outlineColor.getRGB();
            float red = ((color >> 16) & 0xFF) / 255F;
            float green = ((color >> 8) & 0xFF) / 255F;
            float blue = (color & 0xFF) / 255F;
            // только контур (outline): без заливки и свечения
            if (!visibleContainers.isEmpty()) {
                VertexConsumer lineBuffer = immediate.getBuffer(SoftOutline.LAYER);
                for (ContainerEntry entry : visibleContainers) {
                    emitBoxLines(lineBuffer, baseMatrix, entry, cameraPos, lineThickness.get().floatValue(), color);
                }
            }
            immediate.draw();
        } catch (Exception e) {
            if (!renderErrorLogged) {
                renderErrorLogged = true;
                System.err.println("[RealClient] Storage ESP render failed: " + e);
            }
            if (allocator != null) { try { allocator.close(); } catch (Exception ignored) {} }
            allocator = null;
            immediate = null;
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        if (allocator != null) {
            try { allocator.close(); } catch (Exception ignored) {}
            allocator = null;
            immediate = null;
        }
        cachedContainers.clear();
        containerPool.clear();
        minecartPool.clear();
        visibleContainers.clear();
        cachedWorld = null;
        cachedBlockEntityRevision = Long.MIN_VALUE;
        cachedPlayerChunkX = cachedPlayerChunkZ = Integer.MIN_VALUE;
    }

    @Override
    public void toggle() {
        this.enable = !this.enable;
        if (this.enable) {
            this.onEnable();
        } else {
            this.onDisable();
        }
        if (realclient.RealClient.get.configManager != null) {
            realclient.RealClient.get.configManager.autoSave();
        }
    }

    private void refreshContainerCache() {
        int playerChunkX = mc.player.getChunkPos().x;
        int playerChunkZ = mc.player.getChunkPos().z;
        int filter = (chests.get() ? 1 : 0)
                | (enderChests.get() ? 1 << 1 : 0)
                | (barrels.get() ? 1 << 2 : 0)
                | (shulkers.get() ? 1 << 3 : 0)
                | (spawners.get() ? 1 << 4 : 0)
                | (hoppers.get() ? 1 << 5 : 0);
        if (cachedWorld == mc.world && cachedBlockEntityRevision == blockEntityRevision
                && cachedPlayerChunkX == playerChunkX && cachedPlayerChunkZ == playerChunkZ
                && filter == appliedFilter) {
            return;
        }
        appliedFilter = filter;

        cachedWorld = mc.world;
        cachedBlockEntityRevision = blockEntityRevision;
        cachedPlayerChunkX = playerChunkX;
        cachedPlayerChunkZ = playerChunkZ;
        cachedContainers.clear();
        int poolCursor = 0;

        for (int cx = playerChunkX - SCAN_RADIUS; cx <= playerChunkX + SCAN_RADIUS; cx++) {
            for (int cz = playerChunkZ - SCAN_RADIUS; cz <= playerChunkZ + SCAN_RADIUS; cz++) {
                WorldChunk chunk = mc.world.getChunkManager().getWorldChunk(cx, cz, false);
                if (chunk == null) continue;
                for (BlockEntity tile : chunk.getBlockEntities().values()) {
                    int color = getContainerColor(tile);
                    if (color != -1) {
                        ContainerEntry entry = poolCursor < containerPool.size()
                                ? containerPool.get(poolCursor) : new ContainerEntry();
                        if (poolCursor >= containerPool.size()) containerPool.add(entry);
                        entry.set(tile.getPos());
                        cachedContainers.add(entry);
                        poolCursor++;
                    }
                }
            }
        }

    }

    private void collectVisibleContainers(EventRender3D event, Vec3d cameraPos) {
        visibleContainers.clear();
        Matrix4f view = event.getMatrixStack().peek().getPositionMatrix();
        Matrix4f projection = event.renderProjectionMatrixView();
        if (viewFrustum == null) {
            viewFrustum = new Frustum(view, projection);
        } else {
            ((FrustumInvoker) (Object) viewFrustum).realclient$invokeInit(view, projection);
        }
        viewFrustum.setPosition(cameraPos.x, cameraPos.y, cameraPos.z);
        for (ContainerEntry entry : cachedContainers) {
            if (viewFrustum.isVisible(entry.visibilityBox)) visibleContainers.add(entry);
        }
        int minecartIndex = 0;
        for (net.minecraft.entity.Entity entity : realclient.renderengine.FrameEntityIndex.entities(mc.world)) {
            if (!minecarts.get()) break;
            if (!(entity instanceof net.minecraft.entity.vehicle.ChestMinecartEntity) || entity.isRemoved()) continue;
            ContainerEntry entry;
            if (minecartIndex < minecartPool.size()) {
                entry = minecartPool.get(minecartIndex);
            } else {
                entry = new ContainerEntry();
                minecartPool.add(entry);
            }
            entry.set(entity.getBlockPos());
            if (viewFrustum.isVisible(entry.visibilityBox)) visibleContainers.add(entry);
            minecartIndex++;
        }
    }

    private int getContainerColor(BlockEntity tile) {
        if (tile instanceof ChestBlockEntity && !chests.get()) return -1;
        if (tile instanceof EnderChestBlockEntity && !enderChests.get()) return -1;
        if (tile instanceof BarrelBlockEntity && !barrels.get()) return -1;
        if (tile instanceof ShulkerBoxBlockEntity && !shulkers.get()) return -1;
        if (tile instanceof MobSpawnerBlockEntity && !spawners.get()) return -1;
        if (hoppers.get()) {
            if (tile instanceof HopperBlockEntity) return 0xFF9AA4B0;
            if (tile instanceof AbstractFurnaceBlockEntity) return 0xFFB0B0B0;
        }
        if (tile instanceof ChestBlockEntity chest) {
            if (chest instanceof TrappedChestBlockEntity) {
                return 0xFF8F6D3E;
            }
            return 0xFFF3AC52;
        } else if (tile instanceof EnderChestBlockEntity) {
            return 0xFF5231EE;
        } else if (tile instanceof BarrelBlockEntity) {
            return 0xFFFAE13E;
        } else if (tile instanceof ShulkerBoxBlockEntity) {
            return 0xFFF67B7B;
        } else if (tile instanceof MobSpawnerBlockEntity) {
            return 0xFF70ECA6;
        }
        return -1;
    }

    private void emitBoxLines(VertexConsumer buf, Matrix4f matrix, ContainerEntry entry, Vec3d cameraPos,
                              float widthSetting, int rgb) {
        float x0 = (float) (entry.x - cameraPos.x);
        float y0 = (float) (entry.y - cameraPos.y);
        float z0 = (float) (entry.z - cameraPos.z);
        // 0.003 is the default slider value, i.e. width multiplier 1
        SoftOutline.box(buf, matrix, x0, y0, z0, x0 + 1.0F, y0 + 1.0F, z0 + 1.0F, rgb, 0.6F, widthSetting / 0.003F);
    }

    private static final class ContainerEntry {
        private int x = Integer.MIN_VALUE;
        private int y = Integer.MIN_VALUE;
        private int z = Integer.MIN_VALUE;
        private Box visibilityBox = Box.of(Vec3d.ZERO, 0.0, 0.0, 0.0);

        private void set(BlockPos pos) {
            int nextX = pos.getX();
            int nextY = pos.getY();
            int nextZ = pos.getZ();
            if (nextX != x || nextY != y || nextZ != z) {
                this.x = nextX;
                this.y = nextY;
                this.z = nextZ;
                this.visibilityBox = new Box(x - 1.0, y - 1.0, z - 1.0, x + 2.0, y + 2.0, z + 2.0);
            }
        }
    }
}
