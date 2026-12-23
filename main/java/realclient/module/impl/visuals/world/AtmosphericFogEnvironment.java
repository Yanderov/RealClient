package realclient.module.impl.visuals.world;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

@Environment(EnvType.CLIENT)
public final class AtmosphericFogEnvironment implements AutoCloseable {
    public static final int MAP_SIZE = 32;
    public static final int CELL_SIZE = 4;
    private static final long UPDATE_INTERVAL_MS = 750L;

    private GpuTexture texture;
    private GpuTextureView textureView;
    private NativeImage image;
    private long updatedAt;
    private int centerX = Integer.MIN_VALUE;
    private int centerZ = Integer.MIN_VALUE;
    private int originX;
    private int originZ;
    private float bottomY;
    private float worldHeight = 384.0F;
    private float indoorFactor = 1.0F;
    private float targetIndoorFactor = 1.0F;
    private Object worldIdentity;
    private final BlockPos.Mutable samplePos = new BlockPos.Mutable();
    private final Snapshot liveSnapshot = new Snapshot();

    public Snapshot update(MinecraftClient client, Camera camera) {
        ensureTexture();
        if (client == null || client.world == null || camera == null) {
            targetIndoorFactor = 1.0F;
            indoorFactor += (targetIndoorFactor - indoorFactor) * 0.08F;
            return snapshot();
        }

        Vec3d pos = camera.getCameraPos();
        int blockX = MathHelper.floor(pos.x);
        int blockY = MathHelper.floor(pos.y);
        int blockZ = MathHelper.floor(pos.z);
        long now = System.currentTimeMillis();
        boolean worldChanged = worldIdentity != client.world;
        boolean uninitialized = centerX == Integer.MIN_VALUE;
        boolean moved = uninitialized
                || Math.abs(blockX - centerX) >= CELL_SIZE * 2
                || Math.abs(blockZ - centerZ) >= CELL_SIZE * 2;

        if (worldChanged || moved || now - updatedAt >= UPDATE_INTERVAL_MS) {
            worldIdentity = client.world;

            if (worldChanged || moved) {
                centerX = Math.floorDiv(blockX, CELL_SIZE) * CELL_SIZE;
                centerZ = Math.floorDiv(blockZ, CELL_SIZE) * CELL_SIZE;
                originX = centerX - MAP_SIZE * CELL_SIZE / 2;
                originZ = centerZ - MAP_SIZE * CELL_SIZE / 2;
            }
            bottomY = client.world.getBottomY();
            worldHeight = Math.max(1.0F, client.world.getHeight());
            rebuild(client, blockX, blockY, blockZ);
            RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, image);
            updatedAt = now;
        }

        indoorFactor += (targetIndoorFactor - indoorFactor) * 0.055F;
        return snapshot();
    }

    private void rebuild(MinecraftClient client, int cameraX, int cameraY, int cameraZ) {
        int openSamples = 0;
        int totalExposureSamples = 0;

        for (int z = 0; z < MAP_SIZE; ++z) {
            for (int x = 0; x < MAP_SIZE; ++x) {
                int worldX = originX + x * CELL_SIZE + CELL_SIZE / 2;
                int worldZ = originZ + z * CELL_SIZE + CELL_SIZE / 2;
                int chunkX = worldX >> 4;
                int chunkZ = worldZ >> 4;
                boolean loaded = client.world.isChunkLoaded(chunkX, chunkZ);
                int ground = loaded
                        ? client.world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, worldX, worldZ)
                        : cameraY - 16;
                int canopy = loaded
                        ? client.world.getTopY(Heightmap.Type.MOTION_BLOCKING, worldX, worldZ)
                        : ground;
                boolean skyOpen = loaded && client.world.isSkyVisibleAllowingSea(samplePos.set(worldX, cameraY, worldZ));

                int heightByte = MathHelper.clamp(Math.round((ground - bottomY) / worldHeight * 255.0F), 0, 255);
                int canopyByte = MathHelper.clamp((canopy - ground) * 16, 0, 255);
                int exposureByte = skyOpen ? 255 : 0;
                image.setColorArgb(x, z, 0xFF000000 | heightByte << 16 | canopyByte << 8 | exposureByte);

                if ((x & 3) == 0 && (z & 3) == 0) {
                    totalExposureSamples++;
                    if (skyOpen) openSamples++;
                }
            }
        }

        float broadExposure = totalExposureSamples == 0 ? 1.0F : openSamples / (float) totalExposureSamples;
        boolean cameraOpen = client.world.isSkyVisibleAllowingSea(samplePos.set(cameraX, cameraY, cameraZ));
        targetIndoorFactor = MathHelper.clamp(
                0.12F + broadExposure * 0.38F + (cameraOpen ? 0.50F : 0.0F),
                0.12F, 1.0F
        );
    }

    private void ensureTexture() {
        if (texture != null) return;
        image = new NativeImage(NativeImage.Format.RGBA, MAP_SIZE, MAP_SIZE, true);
        image.fillRect(0, 0, MAP_SIZE, MAP_SIZE, 0xFFFFFFFF);
        int usage = GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING;
        texture = RenderSystem.getDevice().createTexture(
                () -> "realclient:atmospheric_fog_environment",
                usage, TextureFormat.RGBA8, MAP_SIZE, MAP_SIZE, 1, 1
        );
        textureView = RenderSystem.getDevice().createTextureView(texture);
        RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, image);
    }

    private Snapshot snapshot() {
        return liveSnapshot.set(textureView, originX, originZ, MAP_SIZE * CELL_SIZE,
                bottomY, worldHeight, indoorFactor);
    }

    public void reset() {
        updatedAt = 0L;
        centerX = centerZ = Integer.MIN_VALUE;
        worldIdentity = null;
        indoorFactor = targetIndoorFactor = 1.0F;
    }

    @Override
    public void close() {
        if (textureView != null) { textureView.close(); textureView = null; }
        if (texture != null) { texture.close(); texture = null; }
        if (image != null) { image.close(); image = null; }
        reset();
    }

    public static final class Snapshot {
        private GpuTextureView textureView;
        private float originX;
        private float originZ;
        private float span;
        private float bottomY;
        private float worldHeight;
        private float indoorFactor;

        private Snapshot set(GpuTextureView textureView, float originX, float originZ, float span,
                             float bottomY, float worldHeight, float indoorFactor) {
            this.textureView = textureView;
            this.originX = originX;
            this.originZ = originZ;
            this.span = span;
            this.bottomY = bottomY;
            this.worldHeight = worldHeight;
            this.indoorFactor = indoorFactor;
            return this;
        }

        public GpuTextureView textureView() { return textureView; }
        public float originX() { return originX; }
        public float originZ() { return originZ; }
        public float span() { return span; }
        public float bottomY() { return bottomY; }
        public float worldHeight() { return worldHeight; }
        public float indoorFactor() { return indoorFactor; }
    }
}
