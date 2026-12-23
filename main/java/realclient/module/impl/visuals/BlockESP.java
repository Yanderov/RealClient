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
import realclient.event.EventInit;
import realclient.event.render.EventRender3D;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ButtonSetting;
import realclient.module.api.setting.impl.StringSetting;
import realclient.mixin.FrustumInvoker;

import java.util.ArrayList;
import java.util.List;

@IModule(name = "Block ESP", description = "Подсветка руд и редких блоков", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class BlockESP extends Module {

    private static final int SCAN_RADIUS = 5;
    private static final int MAX_BLOCKS = 3000;

    private final BooleanSetting glowEffect = new BooleanSetting("Свечение", false)
            .description("Glow around highlighted blocks. Custom blocks are pink: type a block id in the field above and press Add (or use chat .blockesp add <id>).");
    private final BooleanSetting diamond = new BooleanSetting("Алмазы", true);
    private final BooleanSetting debris = new BooleanSetting("Древние обломки", true);
    private final BooleanSetting emerald = new BooleanSetting("Изумруды", false);
    private final BooleanSetting gold = new BooleanSetting("Золото", false);
    private final BooleanSetting iron = new BooleanSetting("Железо", false);
    private final BooleanSetting redstone = new BooleanSetting("Редстоун", false);
    private final BooleanSetting lapis = new BooleanSetting("Лазурит", false);
    private final BooleanSetting spawner = new BooleanSetting("Спавнеры", true);
    private final realclient.module.api.setting.impl.MultiBooleanSetting blocks = new realclient.module.api.setting.impl.MultiBooleanSetting(
            "Блоки", diamond, debris, emerald, gold, iron, redstone, lapis, spawner);
    // Custom blocks from the GUI: type an id (e.g. minecraft:chest) and press Add/Remove.
    // Chat equivalent: .blockesp add <id> | remove <id> | list | clear
    private final StringSetting customBlockId = new StringSetting("Custom block id (e.g. minecraft:chest)", "", 64);
    private final ButtonSetting addCustomBlockButton = new ButtonSetting("Add block", this::addBlockFromField);
    private final ButtonSetting removeCustomBlockButton = new ButtonSetting("Remove block", this::removeBlockFromField);
    private final ButtonSetting clearCustomBlocksButton = new ButtonSetting("Clear custom blocks", () -> {
        BlockESP.clearCustomBlocks();
        realclient.utils.chat.ClientChat.success("BlockESP", "Custom block list cleared");
    });
    private long lastScanAt;

    private static final Identifier GLOW_TEXTURE_C = Identifier.of("realclient", "textures/world/dashbloom.png");

    private static final RenderPipeline BOX_PIPELINE = RenderPipelines.register(
          RenderPipeline.builder(new Snippet[] { RenderPipelines.POSITION_COLOR_SNIPPET })
                .withLocation(Identifier.of("realclient", "block_esp_box"))
                .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.QUADS)
                .withCull(false)
                .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                .withDepthWrite(false)
                .withBlend(BlendFunction.LIGHTNING)
                .build());
    private static final RenderLayer BOX_LAYER = RenderLayer.of("block_esp_box", RenderSetup.builder(BOX_PIPELINE).expectedBufferSize(2048).translucent().build());

    private static final RenderPipeline LINE_PIPELINE = RenderPipelines.register(
          RenderPipeline.builder(new Snippet[] { RenderPipelines.POSITION_COLOR_SNIPPET })
                .withLocation(Identifier.of("realclient", "block_esp_line"))
                .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.LINES)
                .withCull(false)
                .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                .withDepthWrite(false)
                .withBlend(BlendFunction.LIGHTNING)
                .build());
    private static final RenderLayer LINE_LAYER = RenderLayer.of("block_esp_line", RenderSetup.builder(LINE_PIPELINE).expectedBufferSize(1024).translucent().build());

    private static final RenderPipeline TEXTURED_QUADS_NO_DEPTH_ADDITIVE_PIPELINE = RenderPipelines.register(
          RenderPipeline.builder(new Snippet[] { RenderPipelines.POSITION_TEX_COLOR_SNIPPET })
                .withLocation(Identifier.of("realclient", "block_esp_glow"))
                .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, DrawMode.QUADS)
                .withCull(false)
                .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                .withDepthWrite(false)
                .withBlend(BlendFunction.LIGHTNING)
                .build());
    private static final RenderLayer GLOW_LAYER = RenderLayer.of("block_esp_glow_layer", RenderSetup.builder(TEXTURED_QUADS_NO_DEPTH_ADDITIVE_PIPELINE).expectedBufferSize(1024).translucent().texture("Sampler0", GLOW_TEXTURE_C).build());

    private float smoothTopAlpha = -1.0f;
    private float smoothBottomAlpha = -1.0f;
    private BufferAllocator allocator = null;
    private Immediate immediate = null;
    private final List<ContainerEntry> cachedContainers = new ArrayList<>();
    private final List<ContainerEntry> containerPool = new ArrayList<>();
    private final List<ContainerEntry> visibleContainers = new ArrayList<>();
    private final Matrix4f glowMatrix = new Matrix4f();
    private Object cachedWorld;
    private long blockEntityRevision;
    private long cachedBlockEntityRevision = Long.MIN_VALUE;
    private int cachedPlayerChunkX = Integer.MIN_VALUE;
    private int cachedPlayerChunkZ = Integer.MIN_VALUE;
    private Frustum viewFrustum;

    private static final int CUSTOM_COLOR = 0xFFFF6BFF;
    private static final java.util.Set<net.minecraft.block.Block> CUSTOM_BLOCKS = new java.util.concurrent.CopyOnWriteArraySet<>();
    private static final java.nio.file.Path CUSTOM_FILE =
            realclient.utils.config.RealClientPaths.dataDirectory().toPath().resolve("blockesp.txt");

    static {
        loadCustomBlocks();
    }

    public BlockESP() {
        addSettings(blocks, customBlockId, addCustomBlockButton, removeCustomBlockButton, clearCustomBlocksButton, glowEffect);
    }

    private void addBlockFromField() {
        String text = customBlockId.get();
        net.minecraft.block.Block block = parseBlock(text);
        if (block == null) {
            realclient.utils.chat.ClientChat.error("BlockESP",
                    "Block not found: '" + text + "' (example: minecraft:chest)");
            return;
        }
        String id = net.minecraft.registry.Registries.BLOCK.getId(block).toString();
        if (addCustomBlock(block)) {
            realclient.utils.chat.ClientChat.success("BlockESP", "Block added: " + id);
        } else {
            realclient.utils.chat.ClientChat.info("BlockESP", "Already in BlockESP: " + id);
        }
    }

    private void removeBlockFromField() {
        String text = customBlockId.get();
        net.minecraft.block.Block block = parseBlock(text);
        if (block == null) {
            realclient.utils.chat.ClientChat.error("BlockESP",
                    "Block not found: '" + text + "' (example: minecraft:chest)");
            return;
        }
        String id = net.minecraft.registry.Registries.BLOCK.getId(block).toString();
        if (removeCustomBlock(block)) {
            realclient.utils.chat.ClientChat.success("BlockESP", "Block removed: " + id);
        } else {
            realclient.utils.chat.ClientChat.info("BlockESP", "Not in BlockESP list: " + id);
        }
    }

    /** Блоки, добавленные командой .blockesp add. */
    public static java.util.List<String> customBlockIds() {
        java.util.List<String> ids = new ArrayList<>();
        for (net.minecraft.block.Block block : CUSTOM_BLOCKS) {
            ids.add(net.minecraft.registry.Registries.BLOCK.getId(block).toString());
        }
        java.util.Collections.sort(ids);
        return ids;
    }

    /** Разбирает «minecraft:ancient_debris» или «ancient_debris»; null, если такого блока нет. */
    public static net.minecraft.block.Block parseBlock(String text) {
        if (text == null) return null;
        Identifier id = Identifier.tryParse(text.trim().toLowerCase(java.util.Locale.ROOT));
        if (id == null || !net.minecraft.registry.Registries.BLOCK.containsId(id)) return null;
        net.minecraft.block.Block block = net.minecraft.registry.Registries.BLOCK.get(id);
        return block == net.minecraft.block.Blocks.AIR ? null : block;
    }

    public static boolean addCustomBlock(net.minecraft.block.Block block) {
        boolean added = CUSTOM_BLOCKS.add(block);
        if (added) saveCustomBlocks();
        return added;
    }

    public static boolean removeCustomBlock(net.minecraft.block.Block block) {
        boolean removed = CUSTOM_BLOCKS.remove(block);
        if (removed) saveCustomBlocks();
        return removed;
    }

    public static void clearCustomBlocks() {
        CUSTOM_BLOCKS.clear();
        saveCustomBlocks();
    }

    private static void loadCustomBlocks() {
        try {
            if (java.nio.file.Files.exists(CUSTOM_FILE)) {
                for (String line : java.nio.file.Files.readAllLines(CUSTOM_FILE, java.nio.charset.StandardCharsets.UTF_8)) {
                    net.minecraft.block.Block block = parseBlock(line);
                    if (block != null) CUSTOM_BLOCKS.add(block);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static void saveCustomBlocks() {
        try {
            java.nio.file.Files.createDirectories(CUSTOM_FILE.getParent());
            java.nio.file.Files.write(CUSTOM_FILE, customBlockIds(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    @EventInit
    private void onRender3D(EventRender3D event) {
        if (mc.world == null || mc.player == null) return;

        updateAlphas();

        Vec3d cameraPos = mc.gameRenderer.getCamera().getCameraPos();
        MatrixStack matrices = event.getMatrixStack();

        if (allocator == null) {
            allocator = new BufferAllocator(262144);
            immediate = VertexConsumerProvider.immediate(allocator);
        }

        try {
            refreshContainerCache();
            collectVisibleContainers(event, cameraPos);

            Matrix4f baseMatrix = matrices.peek().getPositionMatrix();
            if (this.glowEffect.get() && !visibleContainers.isEmpty()) {
                VertexConsumer glowBuffer = immediate.getBuffer(GLOW_LAYER);
                float yaw = mc.gameRenderer.getCamera().getYaw();
                float pitch = mc.gameRenderer.getCamera().getPitch();
                for (ContainerEntry entry : visibleContainers) {
                    emitGlow(glowBuffer, baseMatrix, entry, cameraPos, yaw, pitch);
                }
            }
            if (!visibleContainers.isEmpty()) {
                VertexConsumer boxBuffer = immediate.getBuffer(BOX_LAYER);
                for (ContainerEntry entry : visibleContainers) {
                    emitGradientBox(boxBuffer, baseMatrix, entry, cameraPos);
                }
                VertexConsumer lineBuffer = immediate.getBuffer(SoftOutline.LAYER);
                for (ContainerEntry entry : visibleContainers) {
                    emitBoxLines(lineBuffer, baseMatrix, entry, cameraPos);
                }
            }
            immediate.draw();
        } catch (Exception e) {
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

    /** Color for a wanted block, or -1. */
    private int blockColor(net.minecraft.block.BlockState state) {
        net.minecraft.block.Block block = state.getBlock();
        if (!CUSTOM_BLOCKS.isEmpty() && CUSTOM_BLOCKS.contains(block)) return realclient.module.impl.misc.ClickGui.isCustomColor() ? CUSTOM_COLOR : (realclient.renderengine.render.Renderer2D.ColorUtil.getClientColor() | 0xFF000000);
        if (diamond.get() && (block == net.minecraft.block.Blocks.DIAMOND_ORE || block == net.minecraft.block.Blocks.DEEPSLATE_DIAMOND_ORE)) return 0xFF5DE8F0;
        if (debris.get() && block == net.minecraft.block.Blocks.ANCIENT_DEBRIS) return 0xFFB07A5A;
        if (emerald.get() && (block == net.minecraft.block.Blocks.EMERALD_ORE || block == net.minecraft.block.Blocks.DEEPSLATE_EMERALD_ORE)) return 0xFF3BE07A;
        if (gold.get() && (block == net.minecraft.block.Blocks.GOLD_ORE || block == net.minecraft.block.Blocks.DEEPSLATE_GOLD_ORE
                || block == net.minecraft.block.Blocks.NETHER_GOLD_ORE)) return 0xFFF5D142;
        if (iron.get() && (block == net.minecraft.block.Blocks.IRON_ORE || block == net.minecraft.block.Blocks.DEEPSLATE_IRON_ORE)) return 0xFFD8AF93;
        if (redstone.get() && (block == net.minecraft.block.Blocks.REDSTONE_ORE || block == net.minecraft.block.Blocks.DEEPSLATE_REDSTONE_ORE)) return 0xFFF04A4A;
        if (lapis.get() && (block == net.minecraft.block.Blocks.LAPIS_ORE || block == net.minecraft.block.Blocks.DEEPSLATE_LAPIS_ORE)) return 0xFF3F64E8;
        if (spawner.get() && block == net.minecraft.block.Blocks.SPAWNER) return 0xFF70ECA6;
        return -1;
    }

    /** Rescans at most once a second, and only chunk sections that contain a wanted block. */
    private void refreshContainerCache() {
        long now = System.currentTimeMillis();
        int playerChunkX = mc.player.getChunkPos().x;
        int playerChunkZ = mc.player.getChunkPos().z;
        if (cachedWorld == mc.world && now - lastScanAt < 1000L
                && cachedPlayerChunkX == playerChunkX && cachedPlayerChunkZ == playerChunkZ) {
            return;
        }
        lastScanAt = now;
        cachedWorld = mc.world;
        cachedPlayerChunkX = playerChunkX;
        cachedPlayerChunkZ = playerChunkZ;
        cachedContainers.clear();
        int poolCursor = 0;
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int cx = playerChunkX - SCAN_RADIUS; cx <= playerChunkX + SCAN_RADIUS && poolCursor < MAX_BLOCKS; cx++) {
            for (int cz = playerChunkZ - SCAN_RADIUS; cz <= playerChunkZ + SCAN_RADIUS && poolCursor < MAX_BLOCKS; cz++) {
                WorldChunk chunk = mc.world.getChunkManager().getWorldChunk(cx, cz, false);
                if (chunk == null) continue;
                net.minecraft.world.chunk.ChunkSection[] sections = chunk.getSectionArray();
                for (int si = 0; si < sections.length && poolCursor < MAX_BLOCKS; si++) {
                    net.minecraft.world.chunk.ChunkSection section = sections[si];
                    if (section == null || section.isEmpty() || !section.hasAny(state -> blockColor(state) != -1)) continue;
                    int baseY = chunk.sectionIndexToCoord(si) << 4;
                    for (int y = 0; y < 16; y++) {
                        for (int z = 0; z < 16; z++) {
                            for (int x = 0; x < 16; x++) {
                                int color = blockColor(section.getBlockState(x, y, z));
                                if (color == -1) continue;
                                pos.set((cx << 4) + x, baseY + y, (cz << 4) + z);
                                ContainerEntry entry = poolCursor < containerPool.size()
                                        ? containerPool.get(poolCursor) : new ContainerEntry();
                                if (poolCursor >= containerPool.size()) containerPool.add(entry);
                                entry.set(pos, color);
                                cachedContainers.add(entry);
                                poolCursor++;
                            }
                        }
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
    }

    private int getContainerColor(BlockEntity tile) {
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

    private void updateAlphas() {
        double timeSec = System.currentTimeMillis() / 1000.0;
        float t = (float) ((Math.sin(timeSec * 2.0 * Math.PI * 0.35) + 1.0) * 0.5);
        int targetTop = (int) (255 * (1.0f - t) + 30 * t);
        int targetBottom = (int) (30 * (1.0f - t) + 255 * t);

        if (this.smoothTopAlpha < 0) {
            this.smoothTopAlpha = targetTop;
            this.smoothBottomAlpha = targetBottom;
        } else {
            this.smoothTopAlpha += (targetTop - this.smoothTopAlpha) * 0.06f;
            this.smoothBottomAlpha += (targetBottom - this.smoothBottomAlpha) * 0.06f;
        }
    }

    private void emitGradientBox(VertexConsumer quadBuf, Matrix4f matrix, ContainerEntry entry, Vec3d cameraPos) {
        int color = entry.color;
        float r = ((color >> 16) & 0xFF) / 255.0f;
        float g = ((color >> 8) & 0xFF) / 255.0f;
        float b = (color & 0xFF) / 255.0f;

        float aT = this.smoothTopAlpha / 255.0f * 0.25f;
        float aB = this.smoothBottomAlpha / 255.0f * 0.25f;

        float minX = (float) (entry.x - cameraPos.x);
        float minY = (float) (entry.y - cameraPos.y);
        float minZ = (float) (entry.z - cameraPos.z);
        float maxX = minX + 1.0F;
        float maxY = minY + 1.0F;
        float maxZ = minZ + 1.0F;

        quadBuf.vertex(matrix, minX, minY, minZ).color(r, g, b, aB);
        quadBuf.vertex(matrix, maxX, minY, minZ).color(r, g, b, aB);
        quadBuf.vertex(matrix, maxX, minY, maxZ).color(r, g, b, aB);
        quadBuf.vertex(matrix, minX, minY, maxZ).color(r, g, b, aB);
        quadBuf.vertex(matrix, minX, maxY, minZ).color(r, g, b, aT);
        quadBuf.vertex(matrix, minX, maxY, maxZ).color(r, g, b, aT);
        quadBuf.vertex(matrix, maxX, maxY, maxZ).color(r, g, b, aT);
        quadBuf.vertex(matrix, maxX, maxY, minZ).color(r, g, b, aT);
        quadBuf.vertex(matrix, minX, minY, minZ).color(r, g, b, aB);
        quadBuf.vertex(matrix, minX, maxY, minZ).color(r, g, b, aT);
        quadBuf.vertex(matrix, maxX, maxY, minZ).color(r, g, b, aT);
        quadBuf.vertex(matrix, maxX, minY, minZ).color(r, g, b, aB);
        quadBuf.vertex(matrix, minX, minY, maxZ).color(r, g, b, aB);
        quadBuf.vertex(matrix, maxX, minY, maxZ).color(r, g, b, aB);
        quadBuf.vertex(matrix, maxX, maxY, maxZ).color(r, g, b, aT);
        quadBuf.vertex(matrix, minX, maxY, maxZ).color(r, g, b, aT);
        quadBuf.vertex(matrix, minX, minY, minZ).color(r, g, b, aB);
        quadBuf.vertex(matrix, minX, minY, maxZ).color(r, g, b, aB);
        quadBuf.vertex(matrix, minX, maxY, maxZ).color(r, g, b, aT);
        quadBuf.vertex(matrix, minX, maxY, minZ).color(r, g, b, aT);
        quadBuf.vertex(matrix, maxX, minY, minZ).color(r, g, b, aB);
        quadBuf.vertex(matrix, maxX, maxY, minZ).color(r, g, b, aT);
        quadBuf.vertex(matrix, maxX, maxY, maxZ).color(r, g, b, aT);
        quadBuf.vertex(matrix, maxX, minY, maxZ).color(r, g, b, aB);
    }

    private void emitBoxLines(VertexConsumer lineBuf, Matrix4f matrix, ContainerEntry entry, Vec3d cameraPos) {
        float x = (float) (entry.x - cameraPos.x);
        float y = (float) (entry.y - cameraPos.y);
        float z = (float) (entry.z - cameraPos.z);
        SoftOutline.box(lineBuf, matrix, x, y, z, x + 1.0F, y + 1.0F, z + 1.0F, entry.color, 0.55F, 1.0F);
    }

    private void emitGlow(VertexConsumer bloomBuf, Matrix4f baseMatrix, ContainerEntry entry,
                          Vec3d cameraPos, float yaw, float pitch) {
        float x = (float) ((entry.x + 0.5) - cameraPos.x);
        float y = (float) ((entry.y + 0.5) - cameraPos.y);
        float z = (float) ((entry.z + 0.5) - cameraPos.z);
        Matrix4f matrix = glowMatrix.set(baseMatrix)
                .translate(x, y, z)
                .rotateY((float) Math.toRadians(-yaw))
                .rotateX((float) Math.toRadians(pitch))
                .rotateZ((float) Math.PI);

        float r = ((entry.color >> 16) & 0xFF) / 255.0f;
        float g = ((entry.color >> 8) & 0xFF) / 255.0f;
        float b = (entry.color & 0xFF) / 255.0f;

        for (int i = 0; i < 3; i++) {
            float alpha = (0.2f - i * 0.05f);
            float size = 2.5f + i * 0.2f;
            float half = size / 2.0f;

            bloomBuf.vertex(matrix, -half, -half, 0.0f).color(r, g, b, alpha).texture(0.0f, 1.0f);
            bloomBuf.vertex(matrix, half, -half, 0.0f).color(r, g, b, alpha).texture(1.0f, 1.0f);
            bloomBuf.vertex(matrix, half, half, 0.0f).color(r, g, b, alpha).texture(1.0f, 0.0f);
            bloomBuf.vertex(matrix, -half, half, 0.0f).color(r, g, b, alpha).texture(0.0f, 0.0f);
        }
    }

    private static final class ContainerEntry {
        private int x = Integer.MIN_VALUE;
        private int y = Integer.MIN_VALUE;
        private int z = Integer.MIN_VALUE;
        private int color;
        private Box visibilityBox = Box.of(Vec3d.ZERO, 0.0, 0.0, 0.0);

        private void set(BlockPos pos, int color) {
            int nextX = pos.getX();
            int nextY = pos.getY();
            int nextZ = pos.getZ();
            if (nextX != x || nextY != y || nextZ != z) {
                this.x = nextX;
                this.y = nextY;
                this.z = nextZ;
                this.visibilityBox = new Box(x - 1.0, y - 1.0, z - 1.0, x + 2.0, y + 2.0, z + 2.0);
            }
            this.color = color;
        }
    }
}
