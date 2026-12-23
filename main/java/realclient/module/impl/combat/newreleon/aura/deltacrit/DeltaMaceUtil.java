package realclient.module.impl.combat.newreleon.aura.deltacrit;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.fluid.FluidState;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.World;
import realclient.mixin.newreleon.DeltaEntityCollisionPredictionInvoker;
import realclient.mixin.newreleon.DeltaLivingEntityGravityInvoker;
import realclient.mixin.newreleon.DeltaEntityMovementInvoker;

import java.util.ArrayList;
import java.util.Optional;

/** API-adapted port of Delta MaceUtil. Numerical constants and branch order are unchanged. */
public final class DeltaMaceUtil {
    private static final MinecraftClient MC = MinecraftClient.getInstance();

    private DeltaMaceUtil() {
    }

    public static boolean isHoldingMace() {
        return MC.player != null && MC.player.getMainHandStack().isOf(Items.MACE);
    }

    public static Optional<Vec3d> predictLanding(ClientPlayerEntity player, World world) {
        if (world == null || player == null || player.isOnGround()) {
            return Optional.empty();
        }
        if (player.getAbilities().flying || player.isGliding() || player.hasVehicle() || player.isClimbing()) {
            return Optional.empty();
        }
        if (player.hasStatusEffect(StatusEffects.LEVITATION)
                || player.isTouchingWater() || player.isInLava()) {
            return Optional.empty();
        }

        double gravity = ((DeltaLivingEntityGravityInvoker) player).deltaCrit$invokeGetGravity();
        Box baseBox = player.getBoundingBox();
        double offsetX = 0.0D;
        double offsetY = 0.0D;
        double offsetZ = 0.0D;
        Vec3d velocity = player.getVelocity();
        ArrayList<VoxelShape> shapes = new ArrayList<>();
        for (int tick = 0; tick < 400; tick++) {
            double velocityX = velocity.x * 0.9799995613681012D;
            double velocityY = (velocity.y - gravity) * 0.9799995613681012D;
            double velocityZ = velocity.z * 0.9799995613681012D;
            Vec3d step = new Vec3d(velocityX, velocityY, velocityZ);
            Box simulationBox = baseBox.offset(offsetX, offsetY, offsetZ);
            shapes.clear();
            DeltaEntityCollisionPredictionInvoker.deltaCrit$invokeFindCollisionsForMovement(
                    player, world, shapes, simulationBox);
            Vec3d allowed = DeltaEntityCollisionPredictionInvoker.deltaCrit$invokeAdjustMovementForCollisions(
                    player, step, simulationBox, world, shapes);
            if (step.y < -9.999995680744685E-5D
                    && allowed.y > step.y + 9.999995999686725E-5D) {
                return Optional.of(player.getEntityPos().add(
                        offsetX + allowed.x, offsetY + allowed.y, offsetZ + allowed.z));
            }
            offsetX += allowed.x;
            offsetY += allowed.y;
            offsetZ += allowed.z;
            if (touchesWaterOrLava(world, baseBox.offset(offsetX, offsetY, offsetZ))) {
                return Optional.of(player.getEntityPos().add(offsetX, offsetY, offsetZ));
            }
            if (Math.abs(allowed.x - step.x) > 9.999995999686725E-5D) velocityX = 0.0D;
            if (Math.abs(allowed.y - step.y) > 9.999995999686725E-5D) velocityY = 0.0D;
            if (Math.abs(allowed.z - step.z) > 9.999995999686725E-5D) velocityZ = 0.0D;
            velocity = new Vec3d(velocityX, velocityY, velocityZ);
            if (velocity.lengthSquared() < 1.0000000090069629E-12D
                    && step.y >= -9.999995680744685E-5D) {
                break;
            }
        }
        return Optional.empty();
    }

    public static boolean predictsHazardWithinTwoTicks() {
        if (MC.world == null || MC.player == null) {
            return false;
        }
        ClientPlayerEntity player = MC.player;
        double gravity = ((DeltaLivingEntityGravityInvoker) player).deltaCrit$invokeGetGravity();
        double offsetY = 0.0D;
        Vec3d velocity = player.getVelocity();
        for (int tick = 0; tick < 2; tick++) {
            double nextY = (velocity.y - gravity) * 0.9799995613681012D;
            Vec3d step = new Vec3d(0.0D, nextY, 0.0D);
            Box box = player.getBoundingBox().offset(0.0D, offsetY, 0.0D);
            Vec3d allowed = tick == 0 && offsetY == 0.0D
                    ? ((DeltaEntityMovementInvoker) player)
                    .deltaCrit$invokeAdjustMovementForCollisions(step)
                    : predictAdjustedMovement(player, step, box, MC.world);
            if (nextY < 0.0D && touchesHazard(MC.world, box.offset(allowed))) {
                return true;
            }
            offsetY += allowed.y;
            velocity = new Vec3d(velocity.x, allowed.y, velocity.z);
        }
        return false;
    }

    private static Vec3d predictAdjustedMovement(Entity player, Vec3d step, Box box, World world) {
        ArrayList<VoxelShape> shapes = new ArrayList<>();
        DeltaEntityCollisionPredictionInvoker.deltaCrit$invokeFindCollisionsForMovement(
                player, world, shapes, box);
        return DeltaEntityCollisionPredictionInvoker.deltaCrit$invokeAdjustMovementForCollisions(
                player, step, box, world, shapes);
    }

    private static boolean touchesWaterOrLava(World world, Box box) {
        for (BlockPos pos : BlockPos.iterate(
                BlockPos.ofFloored(box.minX, box.minY, box.minZ),
                BlockPos.ofFloored(box.maxX, box.maxY, box.maxZ))) {
            FluidState fluid = world.getBlockState(pos).getFluidState();
            if (!fluid.isEmpty() && (fluid.isIn(FluidTags.WATER) || fluid.isIn(FluidTags.LAVA))) {
                return true;
            }
        }
        return false;
    }

    private static boolean touchesHazard(World world, Box box) {
        BlockPos min = BlockPos.ofFloored(box.minX, box.minY, box.minZ);
        BlockPos max = BlockPos.ofFloored(box.maxX, box.maxY, box.maxZ);
        for (BlockPos pos : BlockPos.iterate(min, max)) {
            BlockState state = world.getBlockState(pos);
            if (state.isOf(Blocks.COBWEB) || state.isOf(Blocks.SWEET_BERRY_BUSH)) {
                return true;
            }
            FluidState fluid = state.getFluidState();
            if (!fluid.isEmpty() && (fluid.isIn(FluidTags.WATER) || fluid.isIn(FluidTags.LAVA))) {
                return true;
            }
        }
        return false;
    }
}
