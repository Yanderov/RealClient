package realclient.bots.ui;

import net.minecraft.block.MapColor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.Heightmap;

/** 64×64 top-down map around a bot, redrawn a few times per second. */
final class BotMinimap {
    static final int SIZE = 64;
    private static final int UNKNOWN = 0xFF0B0D16;
    private static int counter;

    private final Identifier id;
    private final NativeImageBackedTexture texture;
    private long updatedAt;

    BotMinimap() {
        this.id = Identifier.of("realclient", "bots/minimap_" + counter++);
        this.texture = new NativeImageBackedTexture(this.id::toString, SIZE, SIZE, true);
        MinecraftClient.getInstance().getTextureManager().registerTexture(this.id, this.texture);
    }

    Identifier update(ClientWorld world, Entity center) {
        long now = System.currentTimeMillis();
        if (now - this.updatedAt < 400L) return this.id;
        this.updatedAt = now;
        NativeImage image = this.texture.getImage();
        if (image == null) return this.id;
        int startX = center.getBlockX() - SIZE / 2;
        int startZ = center.getBlockZ() - SIZE / 2;
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int x = 0; x < SIZE; x++) {
            int worldX = startX + x;
            int northHeight = surface(world, worldX, startZ - 1);
            for (int z = 0; z < SIZE; z++) {
                int worldZ = startZ + z;
                if (!world.isChunkLoaded(ChunkSectionPos.getSectionCoord(worldX), ChunkSectionPos.getSectionCoord(worldZ))) {
                    image.setColorArgb(x, z, UNKNOWN);
                    northHeight = Integer.MIN_VALUE;
                    continue;
                }
                int height = surface(world, worldX, worldZ);
                MapColor color = MapColor.CLEAR;
                for (int depth = 0; height >= world.getBottomY() && depth < 24; depth++) {
                    pos.set(worldX, height, worldZ);
                    color = world.getBlockState(pos).getMapColor(world, pos);
                    if (color != MapColor.CLEAR) break;
                    height--;
                }
                MapColor.Brightness brightness = northHeight == Integer.MIN_VALUE || height == northHeight
                        ? MapColor.Brightness.NORMAL
                        : height > northHeight ? MapColor.Brightness.HIGH : MapColor.Brightness.LOW;
                image.setColorArgb(x, z, color == MapColor.CLEAR ? UNKNOWN : color.getRenderColor(brightness));
                northHeight = height;
            }
        }
        this.texture.upload();
        return this.id;
    }

    private static int surface(ClientWorld world, int x, int z) {
        return world.getTopY(Heightmap.Type.WORLD_SURFACE, x, z) - 1;
    }

    void close() {
        MinecraftClient.getInstance().getTextureManager().destroyTexture(this.id);
    }
}
