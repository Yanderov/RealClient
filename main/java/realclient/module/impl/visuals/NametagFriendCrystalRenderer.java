package realclient.module.impl.visuals;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import realclient.event.render.EventRender3D;
import realclient.utils.friends.FriendStorage;

final class NametagFriendCrystalRenderer {
    private static final Identifier BLOOM = Identifier.of("realclient", "textures/targetesp/bloom.png");
    private static final RenderPipeline CRYSTAL_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(new RenderPipeline.Snippet[]{RenderPipelines.POSITION_COLOR_SNIPPET})
                    .withLocation(Identifier.of("realclient", "pipeline/world/nametag_friend_crystal"))
                    .withVertexFormat(net.minecraft.client.render.VertexFormats.POSITION_COLOR, DrawMode.TRIANGLES)
                    .withCull(false).withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false).withBlend(BlendFunction.TRANSLUCENT).build());
    private static final RenderLayer CRYSTAL_LAYER = RenderLayer.of(
            "realclient_nametag_friend_crystal",
            RenderSetup.builder(CRYSTAL_PIPELINE).expectedBufferSize(4096).translucent().build());
    private static final RenderPipeline GLOW_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(new RenderPipeline.Snippet[]{RenderPipelines.POSITION_TEX_COLOR_SNIPPET})
                    .withLocation(Identifier.of("realclient", "pipeline/world/nametag_friend_crystal_glow"))
                    .withVertexFormat(net.minecraft.client.render.VertexFormats.POSITION_TEXTURE_COLOR, DrawMode.QUADS)
                    .withCull(false).withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false).withBlend(BlendFunction.LIGHTNING).build());
    private static final RenderLayer GLOW_LAYER = RenderLayer.of(
            "realclient_nametag_friend_crystal_glow",
            RenderSetup.builder(GLOW_PIPELINE).expectedBufferSize(4096).translucent()
                    .texture("Sampler0", BLOOM).build());

    private static final int GREEN = 0xFF00FF66;
    private static final int GLOW_INNER = 0x7000FF66;
    private static final int GLOW_OUTER = 0x3800FF66;
    private static final float BASE_WIDTH = 0.12F;
    private static final float BASE_HEIGHT = 0.25F;
    private static final float MAX_VISUAL_SCALE = 4.0F;
    private final MinecraftClient client = MinecraftClient.getInstance();
    private final List<Placement> placements = new ArrayList<>();
    private final List<Placement> placementPool = new ArrayList<>();
    private BufferAllocator allocator;
    private VertexConsumerProvider.Immediate immediate;

    void render(EventRender3D event, List<Entity> candidates) {
        if (candidates.isEmpty()) return;
        float delta = event.getTickDelta();
        Vec3d camera = event.getCameraPos();
        placements.clear();
        for (Entity entity : candidates) {
            if (entity instanceof PlayerEntity player && player != client.player
                    && player.isAlive() && !player.isInvisible()
                    && FriendStorage.isFriend(player.getGameProfile().name())) {
                int index = placements.size();
                if (index == placementPool.size()) placementPool.add(new Placement());
                Placement placement = placementPool.get(index);
                updatePlacement(placement, player, delta, camera);
                placements.add(placement);
            }
        }
        if (placements.isEmpty()) return;
        if (allocator == null) {
            allocator = new BufferAllocator(16384);
            immediate = VertexConsumerProvider.immediate(allocator);
        }

        MatrixStack matrices = event.getMatrixStack();
        float cameraYaw = client.gameRenderer.getCamera().getYaw();
        float cameraPitch = client.gameRenderer.getCamera().getPitch();
        float rotation = (System.currentTimeMillis() % 6000L) * 0.06F;
        VertexConsumer crystal = immediate.getBuffer(CRYSTAL_LAYER);
        for (Placement placement : placements) {
            matrices.push();
            matrices.translate(placement.x - camera.x, placement.y - camera.y, placement.z - camera.z);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(rotation));
            crystal(crystal, matrices.peek().getPositionMatrix(), placement.width, placement.height, GREEN);
            matrices.pop();
        }

        VertexConsumer glow = immediate.getBuffer(GLOW_LAYER);
        for (Placement placement : placements) {
            glow(glow, matrices, camera, placement, placement.glowOuter, cameraYaw, cameraPitch, GLOW_OUTER);
            glow(glow, matrices, camera, placement, placement.glowInner, cameraYaw, cameraPitch, GLOW_INNER);
        }
        immediate.draw();
    }

    void close() {
        if (allocator != null) {
            allocator.close();
            allocator = null;
            immediate = null;
        }
    }

    private static void updatePlacement(Placement target, PlayerEntity player, float delta, Vec3d camera) {
        Vec3d position = player.getLerpedPos(delta);
        double dx = position.x - camera.x;
        double dy = position.y + player.getHeight() + 0.5 - camera.y;
        double dz = position.z - camera.z;
        double distance = Math.max(1.0, Math.sqrt(dx * dx + dy * dy + dz * dz));

        float screenScale = Math.max(0.8F, (float) distance / 6.0F);
        float visualScale = Math.min(screenScale, MAX_VISUAL_SCALE);
        float width = BASE_WIDTH * visualScale;
        float height = BASE_HEIGHT * visualScale;

        float clearance = 0.60F + 0.50F * screenScale
                + MathHelper.sin((player.age + delta) * 0.08F) * 0.025F * visualScale;
        target.x = position.x;
        target.y = position.y + player.getHeight() + clearance + height;
        target.z = position.z;
        target.width = width;
        target.height = height;
        target.glowInner = 0.38F * visualScale;
        target.glowOuter = 0.58F * visualScale;
    }

    private static void crystal(VertexConsumer out, Matrix4f matrix, float width, float height, int color) {
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255, a = color >>> 24;
        triangle(out, matrix, 0, height, 0, width, 0, 0, 0, 0, width, r, g, b, a);
        triangle(out, matrix, 0, height, 0, 0, 0, width, -width, 0, 0, r, g, b, a);
        triangle(out, matrix, 0, height, 0, -width, 0, 0, 0, 0, -width, r, g, b, a);
        triangle(out, matrix, 0, height, 0, 0, 0, -width, width, 0, 0, r, g, b, a);
        triangle(out, matrix, 0, -height, 0, 0, 0, width, width, 0, 0, r, g, b, a);
        triangle(out, matrix, 0, -height, 0, -width, 0, 0, 0, 0, width, r, g, b, a);
        triangle(out, matrix, 0, -height, 0, 0, 0, -width, -width, 0, 0, r, g, b, a);
        triangle(out, matrix, 0, -height, 0, width, 0, 0, 0, 0, -width, r, g, b, a);
    }

    private static void triangle(VertexConsumer out, Matrix4f matrix,
                                 float ax, float ay, float az, float bx, float by, float bz,
                                 float cx, float cy, float cz, int r, int g, int b, int a) {
        out.vertex(matrix, ax, ay, az).color(r, g, b, a);
        out.vertex(matrix, bx, by, bz).color(r, g, b, a);
        out.vertex(matrix, cx, cy, cz).color(r, g, b, a);
    }

    private static void glow(VertexConsumer out, MatrixStack matrices, Vec3d camera, Placement placement,
                             float size, float yaw, float pitch, int color) {
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255, a = color >>> 24;
        float half = size * 0.5F;
        matrices.push();
        matrices.translate(placement.x - camera.x, placement.y - camera.y, placement.z - camera.z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-yaw));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(pitch));
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        textureVertex(out, matrix, -half, half, 0, 0, 0, r, g, b, a);
        textureVertex(out, matrix, half, half, 0, 1, 0, r, g, b, a);
        textureVertex(out, matrix, half, -half, 0, 1, 1, r, g, b, a);
        textureVertex(out, matrix, -half, -half, 0, 0, 1, r, g, b, a);
        matrices.pop();
    }

    private static void textureVertex(VertexConsumer out, Matrix4f matrix, float x, float y, float z,
                                      float u, float v, int r, int g, int b, int a) {
        out.vertex(matrix, x, y, z).texture(u, v).color(r, g, b, a);
    }

    private static final class Placement {
        private double x;
        private double y;
        private double z;
        private float width;
        private float height;
        private float glowInner;
        private float glowOuter;
    }
}
