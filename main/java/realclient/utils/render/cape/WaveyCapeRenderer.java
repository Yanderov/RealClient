package realclient.utils.render.cape;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;

public final class WaveyCapeRenderer {
    private static final float WIDTH = 0.6F;
    private static final float HEIGHT = 0.96F;
    private static final float DEPTH = 0.06F;
    private static final Int2ObjectOpenHashMap<CapePhysics> SIMULATIONS = new Int2ObjectOpenHashMap<>();
    private static final ThreadLocal<Matrix4f[]> MATRIX_SCRATCH =
            ThreadLocal.withInitial(() -> new Matrix4f[]{new Matrix4f(), new Matrix4f()});
    private static ClientWorld cachedWorld;

    private WaveyCapeRenderer() {
    }

    public static boolean submit(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                                 PlayerEntityRenderState state, AbstractClientPlayerEntity player) {
        if (state.invisible || state.skinTextures == null || state.skinTextures.cape() == null
                || state.equippedChestStack.isOf(Items.ELYTRA)) return false;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world != cachedWorld) {
            SIMULATIONS.clear();
            cachedWorld = client.world;
        }
        if (SIMULATIONS.size() > 128) SIMULATIONS.clear();

        CapePhysics physics = SIMULATIONS.computeIfAbsent(player.getId(), ignored -> new CapePhysics());
        physics.update(player);
        float tickDelta = MathHelper.clamp(client.getRenderTickCounter().getTickProgress(false), 0.0F, 1.0F);
        boolean crouching = player.isInSneakingPose();
        boolean grounded = player.isOnGround();
        boolean swimming = player.isInSwimmingPose();
        boolean chestEquipped = !state.equippedChestStack.isEmpty();
        Identifier texture = state.skinTextures.cape().texturePath();
        RenderLayer layer = RenderLayers.entitySolid(texture);

        queue.submitCustom(matrices, layer, (entry, out) -> renderSmooth(
                out, entry.getPositionMatrix(), physics, tickDelta, light,
                crouching, grounded, swimming, chestEquipped));
        return true;
    }

    public static void clear() {
        SIMULATIONS.clear();
        cachedWorld = null;
    }

    private static void renderSmooth(VertexConsumer out, Matrix4f base, CapePhysics physics,
                                     float delta, int light, boolean crouching,
                                     boolean grounded, boolean swimming, boolean chestEquipped) {
        Matrix4f[] scratch = MATRIX_SCRATCH.get();
        Matrix4f previous = scratch[0];
        Matrix4f current = scratch[1];
        for (int part = 0; part < CapePhysics.PART_COUNT; part++) {
            createPartMatrix(base, current, physics, delta, part, crouching,
                    grounded, swimming, chestEquipped);
            if (part == 0) {
                previous.set(current);
                top(out, current, light);
            }

            float topY = part * (HEIGHT / CapePhysics.PART_COUNT);
            float bottomY = (part + 1) * (HEIGHT / CapePhysics.PART_COUNT);
            float minV = 0.03125F + part * (0.5F / CapePhysics.PART_COUNT);
            float maxV = minV + 0.5F / CapePhysics.PART_COUNT;

            back(out, previous, current, topY, bottomY, minV, maxV, light);
            front(out, previous, current, topY, bottomY, minV, maxV, light);
            left(out, previous, current, topY, bottomY, minV, maxV, light);
            right(out, previous, current, topY, bottomY, minV, maxV, light);
            if (part == CapePhysics.PART_COUNT - 1) bottom(out, current, bottomY, light);
            previous.set(current);
        }
    }

    private static void createPartMatrix(Matrix4f base, Matrix4f destination, CapePhysics physics,
                                         float delta, int part, boolean crouching,
                                         boolean grounded, boolean swimming, boolean chestEquipped) {
        destination.set(base).translate(0.0F, 0.0F, chestEquipped ? 0.15F : 0.125F);
        float baseX = physics.lerpX(0, delta);
        float baseY = physics.lerpY(0, delta);
        float baseZ = physics.lerpZ(0, delta);
        float x = Math.min(0.0F, physics.lerpX(part, delta) - baseX);
        float y = baseY - part - physics.lerpY(part, delta);
        float z = baseZ - physics.lerpZ(part, delta);

        float crouchAngle = crouching ? 25.0F : 0.0F;
        if (crouching) destination.translate(0.0F, 0.15F, 0.0F);
        float wind = grounded ? naturalWind(part, swimming) : 0.0F;
        destination.rotateX((6.0F + crouchAngle + wind) * MathHelper.RADIANS_PER_DEGREE);
        destination.rotateY((float) Math.PI);
        destination.translate(-z / CapePhysics.PART_COUNT,
                y / CapePhysics.PART_COUNT, x / CapePhysics.PART_COUNT);
        float pivot = part / (float) CapePhysics.PART_COUNT;
        destination.translate(0.0F, 0.03F + pivot, -0.03F)
                .rotateX(-physics.rotation(part, delta) * MathHelper.RADIANS_PER_DEGREE)
                .translate(0.0F, -0.03F - pivot, 0.03F);
    }

    private static float naturalWind(int part, boolean underwater) {
        long phase = System.currentTimeMillis() / (underwater ? 9L : 3L) % 360L;
        float relative = (part + 1) / (float) CapePhysics.PART_COUNT;
        return (float) Math.sin(Math.toRadians(relative * 360.0F - phase)) * 3.0F;
    }

    private static void back(VertexConsumer out, Matrix4f top, Matrix4f bottom,
                             float topY, float bottomY, float minV, float maxV, int light) {
        vertex(out, top, WIDTH / 2, topY, -DEPTH, 0.171875F, minV, light, 0, 0, -1);
        vertex(out, top, -WIDTH / 2, topY, -DEPTH, 0.015625F, minV, light, 0, 0, -1);
        vertex(out, bottom, -WIDTH / 2, bottomY, -DEPTH, 0.015625F, maxV, light, 0, 0, -1);
        vertex(out, bottom, WIDTH / 2, bottomY, -DEPTH, 0.171875F, maxV, light, 0, 0, -1);
    }

    private static void front(VertexConsumer out, Matrix4f top, Matrix4f bottom,
                              float topY, float bottomY, float minV, float maxV, int light) {
        vertex(out, bottom, WIDTH / 2, bottomY, 0, 0.34375F, maxV, light, 0, 0, 1);
        vertex(out, bottom, -WIDTH / 2, bottomY, 0, 0.1875F, maxV, light, 0, 0, 1);
        vertex(out, top, -WIDTH / 2, topY, 0, 0.1875F, minV, light, 0, 0, 1);
        vertex(out, top, WIDTH / 2, topY, 0, 0.34375F, minV, light, 0, 0, 1);
    }

    private static void left(VertexConsumer out, Matrix4f top, Matrix4f bottom,
                             float topY, float bottomY, float minV, float maxV, int light) {
        vertex(out, bottom, -WIDTH / 2, bottomY, 0, 0.015625F, maxV, light, -1, 0, 0);
        vertex(out, bottom, -WIDTH / 2, bottomY, -DEPTH, 0, maxV, light, -1, 0, 0);
        vertex(out, top, -WIDTH / 2, topY, -DEPTH, 0, minV, light, -1, 0, 0);
        vertex(out, top, -WIDTH / 2, topY, 0, 0.015625F, minV, light, -1, 0, 0);
    }

    private static void right(VertexConsumer out, Matrix4f top, Matrix4f bottom,
                              float topY, float bottomY, float minV, float maxV, int light) {
        vertex(out, bottom, WIDTH / 2, bottomY, -DEPTH, 0.171875F, maxV, light, 1, 0, 0);
        vertex(out, bottom, WIDTH / 2, bottomY, 0, 0.1875F, maxV, light, 1, 0, 0);
        vertex(out, top, WIDTH / 2, topY, 0, 0.1875F, minV, light, 1, 0, 0);
        vertex(out, top, WIDTH / 2, topY, -DEPTH, 0.171875F, minV, light, 1, 0, 0);
    }

    private static void top(VertexConsumer out, Matrix4f matrix, int light) {
        vertex(out, matrix, WIDTH / 2, 0, 0, 0.171875F, 0.03125F, light, 0, -1, 0);
        vertex(out, matrix, -WIDTH / 2, 0, 0, 0.015625F, 0.03125F, light, 0, -1, 0);
        vertex(out, matrix, -WIDTH / 2, 0, -DEPTH, 0.015625F, 0, light, 0, -1, 0);
        vertex(out, matrix, WIDTH / 2, 0, -DEPTH, 0.171875F, 0, light, 0, -1, 0);
    }

    private static void bottom(VertexConsumer out, Matrix4f matrix, float y, int light) {
        vertex(out, matrix, WIDTH / 2, y, -DEPTH, 0.328125F, 0.03125F, light, 0, 1, 0);
        vertex(out, matrix, -WIDTH / 2, y, -DEPTH, 0.171875F, 0.03125F, light, 0, 1, 0);
        vertex(out, matrix, -WIDTH / 2, y, 0, 0.171875F, 0, light, 0, 1, 0);
        vertex(out, matrix, WIDTH / 2, y, 0, 0.328125F, 0, light, 0, 1, 0);
    }

    private static void vertex(VertexConsumer out, Matrix4f matrix, float x, float y, float z,
                               float u, float v, int light, float nx, float ny, float nz) {
        out.vertex(matrix, x, y, z).color(255, 255, 255, 255).texture(u, v)
                .overlay(OverlayTexture.DEFAULT_UV).light(light).normal(nx, ny, nz);
    }
}
