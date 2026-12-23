package realclient.module.impl.delta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.ClientBossBar;
import org.joml.Matrix3x2fStack;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventChangeWorld;
import realclient.event.lifecycle.ClientTickEvent;
import realclient.event.render.EventScreenPre;
import realclient.mixin.BossBarHudAccessor;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.other.Mathf;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;

/** Independent logic port of Delta's trap/plast structure recognizer. */
@Environment(EnvType.CLIENT)
@IModule(name = "Structures", description = "Показывает таймеры трапок и пластов", category = Category.PLAYER, bind = -1)
public final class DeltaStructures extends Module {
    private static DeltaStructures instance;

    private static final Set<Block> ALLOWED_BLOCKS = Set.of(
            Blocks.QUARTZ_BLOCK, Blocks.DEAD_TUBE_CORAL_BLOCK, Blocks.INFESTED_MOSSY_STONE_BRICKS,
            Blocks.PURPUR_PILLAR, Blocks.END_STONE_BRICKS, Blocks.NETHER_BRICKS,
            Blocks.GILDED_BLACKSTONE, Blocks.PRISMARINE_BRICKS, Blocks.ICE,
            Blocks.NETHER_WART_BLOCK, Blocks.RESPAWN_ANCHOR, Blocks.NETHERITE_BLOCK,
            Blocks.WHITE_STAINED_GLASS, Blocks.BLACK_CONCRETE, Blocks.POLISHED_BASALT);

    private final List<TrackedStructure> structures = new ArrayList<>();
    private final Set<BlockPos> pendingBlocks = new HashSet<>();
    private int collectTicks;

    public DeltaStructures() {
        instance = this;
    }

    public static void onBlockChanged(BlockPos position, BlockState oldState, BlockState newState) {
        DeltaStructures module = instance;
        if (module == null || !module.enable || position == null || oldState == null || newState == null) return;
        if (ALLOWED_BLOCKS.contains(newState.getBlock()) && !ALLOWED_BLOCKS.contains(oldState.getBlock())) {
            module.pendingBlocks.add(position.toImmutable());
            module.collectTicks = 2;
        }
    }

    @EventInit
    private void onTick(ClientTickEvent event) {
        long now = System.currentTimeMillis();
        for (int index = structures.size() - 1; index >= 0; index--) {
            TrackedStructure structure = structures.get(index);
            if (structure.expired(now)) {
                structure.removeBossBar();
                structures.remove(index);
                continue;
            }
            boolean inside = mc.player != null && structure.box.contains(mc.player.getBlockPos());
            if (inside) structure.updateBossBar(now); else structure.removeBossBar();
        }

        if (collectTicks > 0 && --collectTicks == 0) {
            recognizePending();
        }
    }

    private void recognizePending() {
        if (pendingBlocks.isEmpty()) return;
        BlockBox box = BlockBox.encompassPositions(pendingBlocks).orElse(null);
        if (box != null) {
            for (StructureType type : StructureType.values()) {
                if (type.matches(box, pendingBlocks)) {
                    structures.add(new TrackedStructure(type, box, System.currentTimeMillis()));
                    break;
                }
            }
        }
        pendingBlocks.clear();
    }

    @EventInit
    private void onRender2D(EventScreenPre event) {
        if (mc.world == null || mc.player == null || structures.isEmpty()) return;
        Renderer2D renderer = event.renderer();
        FontObject font = FontRegistry.SF_MEDIUM;
        float guiScale = (float) Mathf.getScaleFactor();
        long now = System.currentTimeMillis();

        for (TrackedStructure structure : List.copyOf(structures)) {
            float remaining = structure.remainingSeconds(now);
            String text = String.format(Locale.US, "%.1f", remaining);
            BlockPos center = structure.box.getCenter();
            Vec3d projected = Mathf.worldSpaceToScreenSpace(center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5);
            if (projected.z <= 0.0 || projected.z >= 1.0 || !Double.isFinite(projected.x) || !Double.isFinite(projected.y)) continue;

            float x = (float) projected.x * guiScale;
            float y = (float) projected.y * guiScale;
            float textSize = 15.0F;
            float textWidth = renderer.measureText(font, text, textSize).width;
            float textBoxWidth = textWidth + 4.0F;
            float totalWidth = 14.0F + textBoxWidth;
            float iconX = x - totalWidth / 2.0F;
            float iconY = y - 6.0F;
            float alpha = structure.fade(now);
            int background = ColorUtil.getColor(0, 0, 0, Math.round(120.0F * alpha));

            renderer.rect(iconX, iconY, 12.0F, 12.0F, background);
            drawItem(event.drawContext(), structure.type.item.getDefaultStack(), iconX + 6.0F, iconY + 6.0F, guiScale, 0.55F * alpha);
            float textX = iconX + 14.0F;
            renderer.rect(textX, iconY, textBoxWidth, 12.0F, background);
            renderer.text(font, textX + (textBoxWidth - textWidth) / 2.0F, iconY + 9.5F,
                    textSize, text, ColorUtil.getColor(255, 255, 255, Math.round(255.0F * alpha)));
        }
    }

    private static void drawItem(DrawContext context, ItemStack stack, float centerX, float centerY,
                                 float guiScale, float scale) {
        if (context == null || stack.isEmpty() || scale <= 0.01F) return;
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(centerX / guiScale, centerY / guiScale);
        matrices.scale(scale, scale);
        matrices.translate(-8.0F, -8.0F);
        context.drawItem(stack, 0, 0);
        matrices.popMatrix();
    }

    @EventInit
    private void onWorldChanged(EventChangeWorld event) {
        clearRuntime();
    }

    @Override
    public void onDisable() {
        clearRuntime();
        super.onDisable();
    }

    private void clearRuntime() {
        for (TrackedStructure structure : structures) structure.removeBossBar();
        structures.clear();
        pendingBlocks.clear();
        collectTicks = 0;
    }

    private enum StructureType {
        DRAGON_TRAPKA("Драконья трапка", new int[][]{{7, 7, 7}, {7, 7, 6}}, true, 30_000L, Items.NETHERITE_SCRAP),
        TRAPKA("Трапка", new int[][]{{5, 5, 5}, {5, 5, 4}, {5, 6, 5}, {5, 6, 4}}, true, 15_000L, Items.NETHERITE_SCRAP),
        DRAGON_PLAST("Драконий пласт", new int[][]{{7, 7, 2}, {7, 7, 1}}, true, 20_000L, Items.DRIED_KELP),
        PLAST("Пласт", new int[][]{{5, 5, 2}, {5, 5, 1}}, true, 20_000L, Items.DRIED_KELP),
        GARMOSHKA("Пласт", new int[][]{{5, 5, 5}, {5, 6, 5}}, false, 20_000L, Items.DRIED_KELP);

        private final String displayName;
        private final int[][] dimensions;
        private final boolean hollow;
        private final long lifetimeMillis;
        private final Item item;

        StructureType(String displayName, int[][] dimensions, boolean hollow, long lifetimeMillis, Item item) {
            this.displayName = displayName;
            this.dimensions = dimensions;
            this.hollow = hollow;
            this.lifetimeMillis = lifetimeMillis;
            this.item = item;
        }

        private boolean matches(BlockBox box, Set<BlockPos> positions) {
            int[] size = {box.getBlockCountX(), box.getBlockCountY(), box.getBlockCountZ()};
            Arrays.sort(size);
            for (int[] dimension : dimensions) {
                int[] sorted = dimension.clone();
                Arrays.sort(sorted);
                if (Arrays.equals(size, sorted)) {
                    boolean noInteriorBlocks = positions.stream().noneMatch(pos ->
                            pos.getX() > box.getMinX() && pos.getX() < box.getMaxX()
                                    && pos.getY() > box.getMinY() && pos.getY() < box.getMaxY()
                                    && pos.getZ() > box.getMinZ() && pos.getZ() < box.getMaxZ());
                    return hollow == noInteriorBlocks;
                }
            }
            return false;
        }
    }

    private static final class TrackedStructure {
        private final StructureType type;
        private final BlockBox box;
        private final long createdAt;
        private ClientBossBar bossBar;

        private TrackedStructure(StructureType type, BlockBox box, long createdAt) {
            this.type = type;
            this.box = box;
            this.createdAt = createdAt;
        }

        private boolean expired(long now) {
            return now - createdAt >= type.lifetimeMillis;
        }

        private float remainingSeconds(long now) {
            return Math.max(0.0F, (type.lifetimeMillis - (now - createdAt)) / 1000.0F);
        }

        private float fade(long now) {
            long age = now - createdAt;
            long remaining = type.lifetimeMillis - age;
            float enter = Math.min(1.0F, Math.max(0.0F, age / 200.0F));
            float exit = Math.min(1.0F, Math.max(0.0F, remaining / 200.0F));
            return Math.min(enter, exit);
        }

        private void updateBossBar(long now) {
            if (mc.inGameHud == null) return;
            float remaining = remainingSeconds(now);
            float progress = Math.max(0.0F, Math.min(1.0F, remaining / (type.lifetimeMillis / 1000.0F)));
            Text title = Text.literal(String.format(Locale.US, "%s — %.1f sec", type.displayName, remaining));
            if (bossBar == null) {
                bossBar = new ClientBossBar(UUID.randomUUID(), title, progress, BossBar.Color.WHITE,
                        BossBar.Style.PROGRESS, false, false, false);
                ((BossBarHudAccessor) mc.inGameHud.getBossBarHud()).getBossBars().put(bossBar.getUuid(), bossBar);
            } else {
                bossBar.setName(title);
                bossBar.setPercent(progress);
            }
        }

        private void removeBossBar() {
            if (bossBar != null && mc.inGameHud != null) {
                ((BossBarHudAccessor) mc.inGameHud.getBossBarHud()).getBossBars().remove(bossBar.getUuid());
            }
            bossBar = null;
        }
    }
}
