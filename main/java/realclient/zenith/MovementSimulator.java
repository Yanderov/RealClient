package realclient.zenith;

import it.unimi.dsi.fastutil.objects.Object2DoubleArrayMap;
import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LadderBlock;
import net.minecraft.block.PowderSnowBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.client.input.Input;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.UseEffectsComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.fluid.Fluid;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.BlockPos.Mutable;

public class MovementSimulator implements ClientAccess {
    public final PlayerEntity player;
    public final MovementSimulator.SimulatedInput simulatedInput;
    public Vec3d vec2;
    public Vec3d vec;
    public Box boxAt;
    public float yaw;
    public float pitch;
    public boolean flag5;
    public float value;
    public int value2;
    public boolean jump;
    public boolean flag6;
    public boolean flag4;
    public boolean flag3;
    public boolean flag2;
    public boolean flag10;
    public boolean flag7;
    public boolean flag;
    public EntityPose entityPose;
    public boolean inSneakingPose;
    public boolean flag8;
    private final Object2DoubleMap<TagKey<Fluid>> object2DoubleMap;
    private final HashSet<TagKey<Fluid>> tagKeys;
    private int value3 = 0;
    private boolean flag9 = false;

    public MovementSimulator(
        PlayerEntity player2,
        MovementSimulator.SimulatedInput simulatedInput2,
        Vec3d pos,
        Vec3d velocity,
        Box box,
        float yaw2,
        float pitch2,
        boolean isSprinting,
        float fallDistance,
        int jumpingCooldown,
        boolean jumping,
        boolean isGliding,
        boolean isOnGround,
        boolean horizontalCollision,
        boolean verticalCollision,
        boolean isTouchingWater,
        boolean isSwimming,
        boolean isSubmergedInWater,
        EntityPose pose,
        boolean isInSneakingPose,
        boolean isCrawling,
        Object2DoubleMap<TagKey<Fluid>> object2DoubleMap2,
        HashSet<TagKey<Fluid>> tagKeys2
    ) {
        this.player = player2;
        this.simulatedInput = simulatedInput2;
        this.vec2 = pos;
        this.vec = velocity;
        this.boxAt = box;
        this.yaw = yaw2;
        this.pitch = pitch2;
        this.flag5 = isSprinting;
        this.value = fallDistance;
        this.value2 = jumpingCooldown;
        this.jump = jumping;
        this.flag6 = isGliding;
        this.flag4 = isOnGround;
        this.flag3 = horizontalCollision;
        this.flag2 = verticalCollision;
        this.flag10 = isTouchingWater;
        this.flag7 = isSwimming;
        this.flag = isSubmergedInWater;
        this.entityPose = pose;
        this.inSneakingPose = isInSneakingPose;
        this.flag8 = isCrawling;
        this.object2DoubleMap = object2DoubleMap2;
        this.tagKeys = tagKeys2;
    }

    public static MovementSimulator simulateTicks(int value6) {
        MovementSimulator entityPos = getEntityPos(MovementSimulator.SimulatedInput.createSimulatedInput(mc.player.input.playerInput));

        for (int i = 0; i < value6; i++) {
            entityPos.tick();
        }

        return entityPos;
    }

    public static MovementSimulator computeMovementSimulator(PlayerEntity player2, int value6) {
        MovementSimulator movementSimulator = getPos(player2, MovementSimulator.SimulatedInput.computeSimulatedInput(player2));

        for (int i = 0; i < value6; i++) {
            movementSimulator.tick();
        }

        return movementSimulator;
    }

    public static MovementSimulator getEntityPos(MovementSimulator.SimulatedInput simulatedInput2) {
        ClientPlayerEntity player2 = mc.player;
        return new MovementSimulator(
            player2,
            simulatedInput2,
            player2.getEntityPos(),
            player2.getVelocity(),
            player2.getBoundingBox(),
            ZRotation.current().getYaw(),
            ZRotation.current().getPitch(),
            player2.isSprinting(),
            (float)player2.fallDistance,
            player2.jumpingCooldown,
            player2.jumping,
            player2.isGliding(),
            player2.isOnGround(),
            player2.horizontalCollision,
            player2.verticalCollision,
            player2.isTouchingWater(),
            player2.isSwimming(),
            player2.isSubmergedInWater(),
            player2.getPose(),
            player2.isInSneakingPose(),
            player2.isCrawling(),
            new Object2DoubleArrayMap<>(player2.fluidHeight),
            new HashSet<>(player2.submergedFluidTag)
        );
    }

    public static MovementSimulator getPos(PlayerEntity player2, MovementSimulator.SimulatedInput simulatedInput2) {
        Vec3d pos = player2.getTrackedPosition().getPos();
        Vec3d zenithDlcGetServerDelta = ServerPositionTracker.getServerDelta(player2);
        MovementSimulator movementSimulator = new MovementSimulator(
            player2,
            simulatedInput2,
            pos,
            zenithDlcGetServerDelta.multiply(0.5),
            player2.getDimensions(player2.getPose()).getBoxAt(pos),
            player2.getInterpolator() == null ? player2.getYaw() : player2.getInterpolator().getLerpedYaw(),
            player2.getInterpolator() == null ? player2.getPitch() : player2.getInterpolator().getLerpedPitch(),
            player2.isSprinting(),
            (float)player2.fallDistance,
            player2.jumpingCooldown,
            player2.jumping,
            player2.isGliding(),
            player2.isOnGround(),
            player2.horizontalCollision,
            player2.verticalCollision,
            player2.isTouchingWater(),
            player2.isSwimming(),
            player2.isSubmergedInWater(),
            player2.getPose(),
            player2.isInSneakingPose(),
            player2.isCrawling(),
            new Object2DoubleArrayMap<>(player2.fluidHeight),
            new HashSet<>(player2.submergedFluidTag)
        );
        movementSimulator.vec = movementSimulator.getVec();
        int zenithDlcGetServerPosAge = ServerPositionTracker.getServerPosAge(player2);

        for (int i = 0; i < MathHelper.clamp(zenithDlcGetServerPosAge, 0, 1); i++) {
            movementSimulator.tick();
        }

        return movementSimulator;
    }

    private Vec3d getVec() {
        Vec3d vec3 = this.vec;
        if (!this.flag6 && !this.isFlag10() && !this.check6() && !this.player.getAbilities().flying) {
            float value6 = this.flag4 ? this.getBlockState(this.getPos2()).getBlock().getSlipperiness() : 1.0F;
            float value7 = value6 * 0.91F;
            StatusEffectInstance statusEffect = this.getStatusEffect(StatusEffects.LEVITATION);
            double value8 = statusEffect != null ? vec3.y + (0.05 * (statusEffect.getAmplifier() + 1) - vec3.y) * 0.2 : vec3.y - this.computeValue();
            return new Vec3d(vec3.x * value7, value8 * 0.98F, vec3.z * value7);
        } else {
            return vec3;
        }
    }

    public Vec3d getVec2() {
        return this.vec2;
    }

    public void tick() {
        this.value3++;
        this.flag9 = false;
        if (!(this.vec2.y <= -70.0)) {
            this.updateVehicle();
            this.isValidTagKey(FluidTags.LAVA, 0.007);
            this.clear();
            this.updateFluidState();
            this.updateAbilities();
            this.updateInSneakingPose();
            this.simulatedInput.update();
            this.sprint();
            this.speedMultiplier();
            if (this.isFlag10() && this.simulatedInput.playerInput2.sneak() && this.player.shouldSwimInFluids()) {
                this.run2();
            }

            if (this.value2 > 0) {
                this.value2--;
            }

            this.jump = this.simulatedInput.playerInput2.jump();
            double x = this.vec.x;
            double y = this.vec.y;
            double z = this.vec.z;
            if (this.vec.horizontalLengthSquared() < 9.0E-6) {
                x = 0.0;
                z = 0.0;
            }

            if (Math.abs(this.vec.y) < 0.003) {
                y = 0.0;
            }

            if (this.flag4) {
                this.flag6 = false;
            }

            this.vec = new Vec3d(x, y, z);
            if (this.jump && this.player.shouldSwimInFluids()) {
                double value6 = this.check6() ? this.getDouble(FluidTags.LAVA) : this.getDouble(FluidTags.WATER);
                boolean flag12 = this.isFlag10() && value6 > 0.0;
                double value7 = this.eyeHeight3();
                if (!flag12 || this.flag4 && !(value6 > value7)) {
                    if (!this.check6() || this.flag4 && !(value6 > value7)) {
                        if ((this.flag4 || flag12 && value6 <= value7) && this.value2 == 0) {
                            this.run3();
                            this.value2 = 10;
                        }
                    } else {
                        this.setVec(FluidTags.LAVA);
                    }
                } else {
                    this.setVec(FluidTags.WATER);
                }
            } else {
                this.value2 = 0;
            }

            float x2 = this.simulatedInput.value5 * 0.98F;
            float z2 = this.simulatedInput.value4 * 0.98F;
            float y2 = 0.0F;
            if (this.isValidRegistryEntry(StatusEffects.SLOW_FALLING) || this.isValidRegistryEntry(StatusEffects.LEVITATION)) {
                this.run();
            }

            this.handleVec(new Vec3d(x2, y2, z2));
        }
    }

    private void handleVec(Vec3d movementInput) {
        if (this.flag7 && !this.player.hasVehicle()) {
            double y = this.getVec3().y;
            double value6 = y < -0.2 ? 0.085 : 0.06;
            BlockPos pos = new BlockPos(
                MathHelper.floor(this.vec2.x),
                MathHelper.floor(this.vec2.y + 1.0 - 0.1),
                MathHelper.floor(this.vec2.z)
            );
            if (y <= 0.0 || this.simulatedInput.playerInput2.jump() || !this.player.getEntityWorld().getBlockState(pos).getFluidState().isEmpty()) {
                this.vec = this.vec.add(0.0, (y - this.vec.y) * value6, 0.0);
            }
        }

        double y2 = this.vec.y;
        double value7 = this.computeValue();
        boolean flag12 = this.vec.y <= 0.0;
        if (this.isFlag10() && this.player.shouldSwimInFluids()) {
            double y3 = this.vec2.y;
            float x = this.isFlag5() ? 0.9F : 0.8F;
            float speed = 0.02F;
            float value8 = (float)this.getValue(EntityAttributes.WATER_MOVEMENT_EFFICIENCY);
            if (!this.flag4) {
                value8 *= 0.5F;
            }

            if (value8 > 0.0F) {
                x += (0.54600006F - x) * value8;
                speed += (this.getValue3() - speed) * value8;
            }

            if (this.isValidRegistryEntry(StatusEffects.DOLPHINS_GRACE)) {
                x = 0.96F;
            }

            this.movementInputToVelocity(speed, movementInput);
            this.updateStepHeight(this.vec);
            Vec3d vec3 = this.vec;
            if (this.flag3 && this.isIn()) {
                vec3 = new Vec3d(vec3.x, 0.2, vec3.z);
            }

            this.vec = vec3.multiply(x, 0.8, x);
            Vec3d vec4 = this.computeVec2(value7, flag12, this.vec);
            this.vec = vec4;
            if (this.flag3 && this.check(vec4.x, vec4.y + 0.6 - this.vec2.y + y3, vec4.z)) {
                this.vec = new Vec3d(vec4.x, 0.3, vec4.z);
            }
        } else if (this.check6() && this.player.shouldSwimInFluids()) {
            double y4 = this.vec2.y;
            this.movementInputToVelocity(0.02F, movementInput);
            this.updateStepHeight(this.vec);
            if (this.getDouble(FluidTags.LAVA) <= this.eyeHeight3()) {
                this.vec = this.vec.multiply(0.5, 0.8, 0.5);
                this.vec = this.computeVec2(value7, flag12, this.vec);
            } else {
                this.vec = this.vec.multiply(0.5);
            }

            if (value7 != 0.0) {
                this.vec = this.vec.add(0.0, -value7 / 4.0, 0.0);
            }

            if (this.flag3
                && this.check(
                    this.vec.x, this.vec.y + 0.6 - this.vec2.y + y4, this.vec.z
                )) {
                this.vec = new Vec3d(this.vec.x, 0.3, this.vec.z);
            }
        } else if (this.flag6) {
            Vec3d vec5 = this.vec;
            Vec3d vec6 = this.getVec3();
            float value9 = this.pitch * (float) (Math.PI / 180.0);
            double value10 = Math.sqrt(vec6.x * vec6.x + vec6.z * vec6.z);
            double horizontalLength = this.vec.horizontalLength();
            double square = MathHelper.square(MathHelper.cos(value9));
            vec5 = this.vec.add(0.0, value7 * (-1.0 + square * 0.75), 0.0);
            if (vec5.y < 0.0 && value10 > 0.0) {
                double y5 = vec5.y * -0.1 * square;
                vec5 = vec5.add(vec6.x * y5 / value10, y5, vec6.z * y5 / value10);
            }

            if (value9 < 0.0F && value10 > 0.0) {
                double value11 = horizontalLength * -MathHelper.sin(value9) * 0.04;
                vec5 = vec5.add(-vec6.x * value11 / value10, value11 * 3.2, -vec6.z * value11 / value10);
            }

            if (value10 > 0.0) {
                vec5 = vec5.add((vec6.x / value10 * horizontalLength - vec5.x) * 0.1, 0.0, (vec6.z / value10 * horizontalLength - vec5.z) * 0.1);
            }

            this.vec = vec5.multiply(0.99, 0.98, 0.99);
            this.updateStepHeight(this.vec);
        } else {
            BlockPos pos2 = this.getPos2();
            float value12 = this.flag4 ? this.player.getEntityWorld().getBlockState(pos2).getBlock().getSlipperiness() : 1.0F;
            float value13 = value12 * 0.91F;
            Vec3d vec7 = this.movementInputToVelocity2(movementInput, value12);
            double y6 = vec7.y;
            if (this.isValidRegistryEntry(StatusEffects.LEVITATION)) {
                StatusEffectInstance statusEffect = this.getStatusEffect(StatusEffects.LEVITATION);
                if (statusEffect != null) {
                    y6 += (0.05 * (statusEffect.getAmplifier() + 1) - vec7.y) * 0.2;
                }
            } else if (this.player.getEntityWorld().isClient() && !this.player.getEntityWorld().isChunkLoaded(pos2)) {
                y6 = this.vec2.y > this.player.getEntityWorld().getBottomY() ? -0.1 : 0.0;
            } else if (value7 != 0.0) {
                y6 -= value7;
            }

            if (this.player.hasNoDrag()) {
                this.vec = new Vec3d(vec7.x, y6, vec7.z);
            } else {
                this.vec = new Vec3d(vec7.x * value13, y6 * 0.98F, vec7.z * value13);
            }
        }

        if (this.player.getAbilities().flying && !this.player.hasVehicle()) {
            this.vec = new Vec3d(this.vec.x, y2 * 0.6, this.vec.z);
            this.run();
        }
    }

    private Vec3d movementInputToVelocity2(Vec3d movementInput, float value6) {
        this.movementInputToVelocity(this.getAbilities2(value6), movementInput);
        this.vec = this.computeVec(this.vec);
        this.updateStepHeight(this.vec);
        Vec3d vec3 = this.vec;
        BlockPos pos = this.computePos(this.vec2);
        BlockState blockState = this.getBlockState(pos);
        if ((this.flag3 || this.jump)
            && (this.isIn() || blockState != null && blockState.isOf(Blocks.POWDER_SNOW) && PowderSnowBlock.canWalkOnPowderSnow(this.player))) {
            vec3 = new Vec3d(vec3.x, 0.2, vec3.z);
        }

        return vec3;
    }

    private void movementInputToVelocity(float speed, Vec3d movementInput) {
        Vec3d movementInputToVelocity = Entity.movementInputToVelocity(movementInput, speed, this.yaw);
        this.vec = this.vec.add(movementInputToVelocity);
    }

    private float getAbilities2(float value6) {
        return this.flag4 ? this.getValue3() * (0.21600002F / (value6 * value6 * value6)) : this.getAbilities();
    }

    private float getAbilities() {
        if (this.player.getAbilities().flying && !this.player.hasVehicle()) {
            float flySpeed = this.player.getAbilities().getFlySpeed();
            return this.isFlag5() ? flySpeed * 2.0F : flySpeed;
        } else {
            return this.isFlag5() ? 0.025999999F : 0.02F;
        }
    }

    private float getValue3() {
        return (float)this.getValue(EntityAttributes.MOVEMENT_SPEED);
    }

    private void updateStepHeight(Vec3d vec3) {
        Vec3d stepHeight = this.getStepHeight(vec3);
        Vec3d vec4 = this.emptyList(stepHeight);
        if (vec4.lengthSquared() > 1.0E-7) {
            this.vec2 = this.vec2.add(vec4);
            this.boxAt = this.boxAt.offset(vec4);
        }

        boolean flag12 = !MathHelper.approximatelyEquals(stepHeight.x, vec4.x);
        boolean flag13 = !MathHelper.approximatelyEquals(stepHeight.z, vec4.z);
        this.flag3 = flag12 || flag13;
        this.flag2 = stepHeight.y != vec4.y;
        this.flag4 = this.flag2 && stepHeight.y < 0.0;
        if (!this.isFlag10()) {
            this.updateVehicle();
        }

        if (this.flag4) {
            this.run();
        } else if (stepHeight.y < 0.0) {
            this.value = this.value - (float)stepHeight.y;
        }

        Vec3d vec5 = this.vec;
        if (this.flag3 || this.flag2) {
            this.vec = new Vec3d(flag12 ? 0.0 : vec5.x, this.flag2 ? 0.0 : vec5.y, flag13 ? 0.0 : vec5.z);
        }

        float x = this.getBlockState2();
        this.vec = this.vec.multiply(x, 1.0, x);
    }

    private Vec3d emptyList(Vec3d movement) {
        Box entityBoundingBox = this.boxAt;
        java.util.List<net.minecraft.util.shape.VoxelShape> emptyList = Collections.emptyList();
        Vec3d adjustMovementForCollisions;
        if (movement.lengthSquared() == 0.0) {
            adjustMovementForCollisions = movement;
        } else {
            adjustMovementForCollisions = Entity.adjustMovementForCollisions(this.player, movement, entityBoundingBox, this.player.getEntityWorld(), emptyList);
        }

        boolean flag12 = movement.x != adjustMovementForCollisions.x;
        boolean flag13 = movement.y != adjustMovementForCollisions.y;
        boolean flag14 = movement.z != adjustMovementForCollisions.z;
        boolean flag15 = this.flag4 || flag13 && movement.y < 0.0;
        if (this.player.getStepHeight() > 0.0F && flag15 && (flag12 || flag14)) {
            Vec3d adjustMovementForCollisions2 = Entity.adjustMovementForCollisions(this.player, new Vec3d(movement.x, this.player.getStepHeight(), movement.z), entityBoundingBox, this.player.getEntityWorld(), emptyList);
            Vec3d adjustMovementForCollisions3 = Entity.adjustMovementForCollisions(
                this.player, new Vec3d(0.0, this.player.getStepHeight(), 0.0), entityBoundingBox.stretch(movement.x, 0.0, movement.z), this.player.getEntityWorld(), emptyList
            );
            Vec3d vec3 = Entity.adjustMovementForCollisions(this.player, new Vec3d(movement.x, 0.0, movement.z), entityBoundingBox.offset(adjustMovementForCollisions3), this.player.getEntityWorld(), emptyList)
                .add(adjustMovementForCollisions3);
            if (adjustMovementForCollisions3.y < this.player.getStepHeight() && vec3.horizontalLengthSquared() > adjustMovementForCollisions2.horizontalLengthSquared()) {
                adjustMovementForCollisions2 = vec3;
            }

            if (adjustMovementForCollisions2.horizontalLengthSquared() > adjustMovementForCollisions.horizontalLengthSquared()) {
                return adjustMovementForCollisions2.add(
                    Entity.adjustMovementForCollisions(this.player, new Vec3d(0.0, -adjustMovementForCollisions2.y + movement.y, 0.0), entityBoundingBox.offset(adjustMovementForCollisions2), this.player.getEntityWorld(), emptyList)
                );
            }
        }

        return adjustMovementForCollisions;
    }

    private void run() {
        this.value = 0.0F;
    }

    public void run3() {
        float value6 = this.getValue2();
        if (!(value6 <= 1.0E-5F)) {
            this.vec = new Vec3d(
                this.vec.x, Math.max((double)value6, this.vec.y), this.vec.z
            );
            if (this.isFlag5()) {
                float value7 = (float)Math.toRadians(this.yaw);
                this.vec = this.vec.add(-MathHelper.sin(value7) * 0.2, 0.0, MathHelper.cos(value7) * 0.2);
            }
        }
    }

    private Vec3d computeVec(Vec3d vec3) {
        if (!this.isIn()) {
            return vec3;
        } else {
            this.run();
            double x = MathHelper.clamp(vec3.x, -0.15F, 0.15F);
            double z = MathHelper.clamp(vec3.z, -0.15F, 0.15F);
            double max = Math.max(vec3.y, -0.15F);
            if (max < 0.0 && !this.getBlockState(this.computePos(this.vec2)).isOf(Blocks.SCAFFOLDING) && this.check4()) {
                max = 0.0;
            }

            return new Vec3d(x, max, z);
        }
    }

    public boolean isIn() {
        BlockPos pos = this.computePos(this.vec2);
        BlockState blockState = this.getBlockState(pos);
        return blockState.isIn(BlockTags.CLIMBABLE) ? true : blockState.getBlock() instanceof TrapdoorBlock && this.isOf(pos, blockState);
    }

    private boolean isOf(BlockPos pos, BlockState blockState) {
        if (!blockState.get(TrapdoorBlock.OPEN)) {
            return false;
        } else {
            BlockState state = this.player.getEntityWorld().getBlockState(pos.down());
            return state.isOf(Blocks.LADDER) && state.get(LadderBlock.FACING).equals(blockState.get(TrapdoorBlock.FACING));
        }
    }

    private Vec3d getStepHeight(Vec3d vec3) {
        double stepHeight = this.player.getStepHeight();
        if (vec3.y <= 0.0 && !this.player.getAbilities().flying && this.check2() && this.isValidValue2(stepHeight)) {
            double x = vec3.x;
            double z = vec3.z;
            double value6 = 0.05;
            double value7 = Math.signum(x) * value6;

            double value8;
            for (value8 = Math.signum(z) * value6; x != 0.0 && this.isValidValue(x, 0.0, stepHeight); x -= value7) {
                if (Math.abs(x) <= value6) {
                    x = 0.0;
                    break;
                }
            }

            while (z != 0.0 && this.isValidValue(0.0, z, stepHeight)) {
                if (Math.abs(z) <= value6) {
                    z = 0.0;
                    break;
                }

                z -= value8;
            }

            while (x != 0.0 && z != 0.0 && this.isValidValue(x, z, stepHeight)) {
                if (Math.abs(x) <= value6) {
                    x = 0.0;
                } else {
                    x -= value7;
                }

                if (Math.abs(z) <= value6) {
                    z = 0.0;
                    break;
                }

                z -= value8;
            }

            if (vec3.x != x || vec3.z != z) {
                this.flag9 = true;
            }

            vec3 = new Vec3d(x, vec3.y, z);
        }

        return vec3;
    }

    protected boolean check2() {
        return this.simulatedInput.playerInput2.sneak() || this.simulatedInput.flag11;
    }

    private boolean isValidValue2(double stepHeight) {
        return this.flag4 || this.value < stepHeight && !this.isValidValue(0.0, 0.0, stepHeight - this.value);
    }

    private boolean isValidValue(double x, double z, double stepHeight) {
        Box box = this.boxAt;
        return this.player
            .getEntityWorld()
            .isSpaceEmpty(this.player, new Box(box.minX + x, box.minY - stepHeight - 1.0E-5, box.minZ + z, box.maxX + x, box.minY, box.maxZ + z));
    }

    private boolean isFlag5() {
        return this.flag5;
    }

    private float getValue2() {
        return (float)this.getValue(EntityAttributes.JUMP_STRENGTH) * this.getBlock() + this.getStatusEffect2();
    }

    private float getStatusEffect2() {
        if (this.isValidRegistryEntry(StatusEffects.JUMP_BOOST)) {
            StatusEffectInstance statusEffect = this.getStatusEffect(StatusEffects.JUMP_BOOST);
            return 0.1F * (statusEffect.getAmplifier() + 1);
        } else {
            return 0.0F;
        }
    }

    private float getBlock() {
        float jumpVelocityMultiplier = 0.0F;
        Block block = this.getBlockState(this.computePos(this.vec2)).getBlock();
        if (block != null) {
            jumpVelocityMultiplier = block.getJumpVelocityMultiplier();
        }

        float jumpVelocityMultiplier2 = 0.0F;
        Block block2 = this.getBlockState(this.getPos2()).getBlock();
        if (block2 != null) {
            jumpVelocityMultiplier2 = block2.getJumpVelocityMultiplier();
        }

        return jumpVelocityMultiplier == 1.0F ? jumpVelocityMultiplier2 : jumpVelocityMultiplier;
    }

    private boolean check(double x, double y, double z) {
        return this.isValidBox(this.boxAt.offset(x, y, z));
    }

    private boolean isValidBox(Box box) {
        return this.player.getEntityWorld().isSpaceEmpty(this.player, box) && !this.player.getEntityWorld().containsFluid(box);
    }

    private double computeValue() {
        double value6 = this.player.hasNoGravity() ? 0.0 : this.getValue(EntityAttributes.GRAVITY);
        return this.vec.y <= 0.0 && this.isValidRegistryEntry(StatusEffects.SLOW_FALLING) ? Math.min(value6, 0.01) : value6;
    }

    private Vec3d computeVec2(double value6, boolean flag12, Vec3d vec3) {
        if (value6 != 0.0 && !this.isFlag5()) {
            double y = flag12 && Math.abs(vec3.y - 0.005) >= 0.003 && Math.abs(vec3.y - value6 / 16.0) < 0.003 ? -0.003 : vec3.y - value6 / 16.0;
            return new Vec3d(vec3.x, y, vec3.z);
        } else {
            return vec3;
        }
    }

    private float getBlockState2() {
        BlockState blockState = this.getBlockState(this.computePos(this.vec2));
        float velocityMultiplier = blockState.getBlock().getVelocityMultiplier();
        if (!blockState.isOf(Blocks.WATER) && !blockState.isOf(Blocks.BUBBLE_COLUMN)) {
            velocityMultiplier = velocityMultiplier == 1.0F ? this.getBlockState(this.getPos2()).getBlock().getVelocityMultiplier() : velocityMultiplier;
        }

        return MathHelper.lerp((float)this.getValue(EntityAttributes.MOVEMENT_EFFICIENCY), velocityMultiplier, 1.0F);
    }

    private void run2() {
        this.vec = this.vec.add(0.0, -0.04F, 0.0);
    }

    private void setVec(TagKey<Fluid> tagKey) {
        this.vec = this.vec.add(0.0, 0.04F, 0.0);
    }

    private BlockPos getPos2() {
        return BlockPos.ofFloored(this.vec2.x, this.boxAt.minY - 0.5000001, this.vec2.z);
    }

    private double eyeHeight3() {
        return this.eyeHeight() < 0.4 ? 0.0 : 0.4;
    }

    private boolean isFlag10() {
        return this.flag10;
    }

    public boolean check6() {
        return this.object2DoubleMap.getDouble(FluidTags.LAVA) > 0.0;
    }

    private void updateVehicle() {
        if (this.player.getVehicle() instanceof BoatEntity) {
            BoatEntity vehicle = (BoatEntity)this.player.getVehicle();
            if (!vehicle.isSubmergedInWater()) {
                this.flag10 = false;
                return;
            }
        }

        if (this.isValidTagKey(FluidTags.WATER, 0.014)) {
            this.run();
            this.flag10 = true;
        } else {
            this.flag10 = false;
        }
    }

    private void updateFluidState() {
        if (this.flag7) {
            this.flag7 = this.isFlag5() && this.isFlag10() && !this.player.hasVehicle();
        } else {
            this.flag7 = this.isFlag5()
                && this.check3()
                && !this.player.hasVehicle()
                && this.player.getEntityWorld().getFluidState(this.computePos(this.vec2)).isIn(FluidTags.WATER);
        }
    }

    private void updateAbilities() {
        if (!this.isSpaceEmpty(EntityPose.SWIMMING)) {
            this.flag8 = this.entityPose == EntityPose.SWIMMING && !this.isFlag10();
        } else {
            EntityPose entityPose2;
            if (this.flag6) {
                entityPose2 = EntityPose.GLIDING;
            } else if (this.player.isSleeping()) {
                entityPose2 = EntityPose.SLEEPING;
            } else if (this.flag7) {
                entityPose2 = EntityPose.SWIMMING;
            } else if (this.player.isUsingRiptide()) {
                entityPose2 = EntityPose.SPIN_ATTACK;
            } else if (this.check4() && !this.player.getAbilities().flying) {
                entityPose2 = EntityPose.CROUCHING;
            } else {
                entityPose2 = EntityPose.STANDING;
            }

            EntityPose entityPose3;
            if (this.player.isSpectator() || this.player.hasVehicle() || this.isSpaceEmpty(entityPose2)) {
                entityPose3 = entityPose2;
            } else if (this.isSpaceEmpty(EntityPose.CROUCHING)) {
                entityPose3 = EntityPose.CROUCHING;
            } else {
                entityPose3 = EntityPose.SWIMMING;
            }

            this.updateBoxAt(entityPose3);
            this.flag8 = this.entityPose == EntityPose.SWIMMING && !this.isFlag10();
        }
    }

    private void updateInSneakingPose() {
        this.inSneakingPose = !this.player.getAbilities().flying
            && !this.flag7
            && !this.player.hasVehicle()
            && this.isSpaceEmpty(EntityPose.CROUCHING)
            && (this.check4() || !this.player.isSleeping() && !this.isSpaceEmpty(EntityPose.STANDING));
    }

    private void speedMultiplier() {
        if (this.player.isUsingItem() && !this.player.hasVehicle()) {
            float speedMultiplier = this.getActiveItem().speedMultiplier();
            this.simulatedInput.value5 *= speedMultiplier;
            this.simulatedInput.value4 *= speedMultiplier;
        }

        if (this.shouldSlowDown()) {
            float value6 = (float)this.getValue(EntityAttributes.SNEAKING_SPEED);
            this.simulatedInput.value5 *= value6;
            this.simulatedInput.value4 *= value6;
        }
    }

    private void sprint() {
        if (this.canStartSprinting() && this.simulatedInput.playerInput2.sprint()) {
            this.flag5 = true;
        }

        if (this.flag5) {
            if (this.flag7) {
                if (this.shouldStopSwimSprinting()) {
                    this.flag5 = false;
                }
            } else if (this.shouldStopSprinting()) {
                this.flag5 = false;
            }
        }
    }

    private boolean canStartSprinting() {
        return !this.flag5
            && this.check5()
            && this.canSprint(this.player.getAbilities().flying)
            && !this.isBlockedFromSprinting()
            && (!this.flag6 || this.check3())
            && (!this.shouldSlowDown() || this.check3());
    }

    private boolean shouldStopSprinting() {
        return !this.canSprint(this.player.getAbilities().flying) || !this.check5() || this.flag3 && !this.player.collidedSoftly;
    }

    private boolean shouldStopSwimSprinting() {
        return !this.canSprint(true)
            || !this.isFlag10()
            || !this.check5() && !this.flag4 && !this.simulatedInput.playerInput2.sneak();
    }

    private boolean canSprint(boolean flying) {
        Entity vehicle = this.player.getVehicle();
        return !this.isValidRegistryEntry(StatusEffects.BLINDNESS)
            && (
                vehicle != null
                    ? vehicle.canSprintAsVehicle() && vehicle.isLogicalSideForUpdatingMovement()
                    : this.player.getHungerManager().canSprint() || this.player.getAbilities().allowFlying
            )
            && (flying || !this.isFlag10() || this.check3());
    }

    private boolean isBlockedFromSprinting() {
        return this.player.isUsingItem() && !this.getActiveItem().canSprint();
    }

    private UseEffectsComponent getActiveItem() {
        return this.player.getActiveItem().getOrDefault(DataComponentTypes.USE_EFFECTS, UseEffectsComponent.DEFAULT);
    }

    private boolean check5() {
        return this.simulatedInput.value4 > 1.0E-5F;
    }

    private boolean shouldSlowDown() {
        return this.inSneakingPose || this.flag8;
    }

    private boolean check4() {
        return this.simulatedInput.playerInput2.sneak();
    }

    private boolean isSpaceEmpty(EntityPose pose) {
        return this.player.getEntityWorld().isSpaceEmpty(this.player, this.player.getDimensions(pose).getBoxAt(this.vec2).contract(1.0E-7));
    }

    private void updateBoxAt(EntityPose pose) {
        if (this.entityPose != pose || !this.boxAt.equals(this.player.getDimensions(pose).getBoxAt(this.vec2))) {
            this.entityPose = pose;
            this.boxAt = this.player.getDimensions(pose).getBoxAt(this.vec2);
        }
    }

    private void clear() {
        this.flag = this.tagKeys.contains(FluidTags.WATER);
        this.tagKeys.clear();
        double y = this.eyeHeight2() - 0.11111111F;
        if (!(
            this.player.getVehicle() instanceof BoatEntity var4
                && !var4.isSubmergedInWater()
                && var4.getBoundingBox().maxY >= y
                && var4.getBoundingBox().minY <= y
        )) {
            BlockPos pos = BlockPos.ofFloored(this.vec2.x, y, this.vec2.z);
            FluidState fluidState = this.player.getEntityWorld().getFluidState(pos);
            double value6 = pos.getY() + fluidState.getHeight(this.player.getEntityWorld(), pos);
            if (value6 > y) {
                this.tagKeys.addAll(fluidState.streamTags().toList());
            }
        }
    }

    private double eyeHeight2() {
        return this.vec2.y + this.eyeHeight();
    }

    private float eyeHeight() {
        return this.player.getDimensions(this.entityPose).eyeHeight();
    }

    public boolean check3() {
        return this.flag && this.isFlag10();
    }

    private double getDouble(TagKey<Fluid> tagKey) {
        return this.object2DoubleMap.getDouble(tagKey);
    }

    private boolean isValidTagKey(TagKey<Fluid> tag, double value6) {
        if (this.isRegionLoaded()) {
            return false;
        } else {
            Box contract = this.boxAt.contract(0.001);
            int value7 = MathHelper.floor(contract.minX);
            int value8 = MathHelper.ceil(contract.maxX);
            int value9 = MathHelper.floor(contract.minY);
            int value10 = MathHelper.ceil(contract.maxY);
            int value11 = MathHelper.floor(contract.minZ);
            int value12 = MathHelper.ceil(contract.maxZ);
            double max = 0.0;
            boolean flag12 = true;
            boolean flag13 = false;
            Vec3d zero = Vec3d.ZERO;
            int value13 = 0;
            Mutable pos = new Mutable();

            for (int i = value7; i < value8; i++) {
                for (int y = value9; y < value10; y++) {
                    for (int z = value11; z < value12; z++) {
                        pos.set(i, y, z);
                        FluidState fluidState = this.player.getEntityWorld().getFluidState(pos);
                        if (fluidState.isIn(tag)) {
                            double value14 = y + fluidState.getHeight(this.player.getEntityWorld(), pos);
                            if (value14 >= contract.minY) {
                                flag13 = true;
                                max = Math.max(value14 - contract.minY, max);
                                if (flag12) {
                                    Vec3d velocity = fluidState.getVelocity(this.player.getEntityWorld(), pos);
                                    if (max < 0.4) {
                                        velocity = velocity.multiply(max);
                                    }

                                    zero = zero.add(velocity);
                                    value13++;
                                }
                            }
                        }
                    }
                }
            }

            if (zero.length() > 0.0) {
                if (value13 > 0) {
                    zero = zero.multiply(1.0 / value13);
                }

                zero = zero.multiply(value6);
                if (Math.abs(this.vec.x) < 0.003 && Math.abs(this.vec.z) < 0.003 && zero.length() < 0.0045) {
                    zero = zero.normalize().multiply(0.0045);
                }

                this.vec = this.vec.add(zero);
            }

            this.object2DoubleMap.put(tag, max);
            return flag13;
        }
    }

    private boolean isRegionLoaded() {
        Box expand = this.boxAt.expand(1.0);
        int minX = MathHelper.floor(expand.minX);
        int maxX = MathHelper.ceil(expand.maxX);
        int minZ = MathHelper.floor(expand.minZ);
        int maxZ = MathHelper.ceil(expand.maxZ);
        return !this.player.getEntityWorld().isRegionLoaded(minX, minZ, maxX, maxZ);
    }

    private Vec3d getVec3() {
        return this.computeVec3(this.pitch, this.yaw);
    }

    private Vec3d computeVec3(float pitch2, float yaw2) {
        float value6 = (float)(pitch2 * Math.PI / 180.0);
        float value7 = (float)(-yaw2 * Math.PI / 180.0);
        float value8 = MathHelper.cos(value7);
        float value9 = MathHelper.sin(value7);
        float value10 = MathHelper.cos(value6);
        float value11 = MathHelper.sin(value6);
        return new Vec3d(value9 * value10, -value11, value8 * value10);
    }

    public boolean isValidRegistryEntry(RegistryEntry<StatusEffect> effect) {
        StatusEffectInstance statusEffect = this.player.getStatusEffect(effect);
        return statusEffect != null && statusEffect.getDuration() >= this.value3;
    }

    private StatusEffectInstance getStatusEffect(RegistryEntry<StatusEffect> effect) {
        StatusEffectInstance statusEffect = this.player.getStatusEffect(effect);
        return statusEffect != null && statusEffect.getDuration() >= this.value3 ? statusEffect : null;
    }

    public double getValue(RegistryEntry<EntityAttribute> attribute) {
        return this.player.getAttributes().getValue(attribute);
    }

    public MovementSimulator clone() {
        return new MovementSimulator(
            this.player,
            this.simulatedInput.getSimulatedInput(),
            this.vec2,
            this.vec,
            this.boxAt,
            this.yaw,
            this.pitch,
            this.flag5,
            this.value,
            this.value2,
            this.jump,
            this.flag6,
            this.flag4,
            this.flag3,
            this.flag2,
            this.flag10,
            this.flag7,
            this.flag,
            this.entityPose,
            this.inSneakingPose,
            this.flag8,
            new Object2DoubleArrayMap<>(this.object2DoubleMap),
            new HashSet<>(this.tagKeys)
        );
    }

    public BlockPos getPos3() {
        return new BlockPos(
            MathHelper.floor(this.vec2.x), MathHelper.floor(this.vec2.y), MathHelper.floor(this.vec2.z)
        );
    }

    public BlockPos computePos(Vec3d vec3) {
        return new BlockPos(MathHelper.floor(vec3.x), MathHelper.floor(vec3.y), MathHelper.floor(vec3.z));
    }

    public BlockState getBlockState(BlockPos pos) {
        return this.player.getEntityWorld().getBlockState(pos);
    }

    public static class SimulatedInput extends Input {
        public boolean flag11 = false;
        public float value4;
        public float value5;
        public PlayerInput playerInput2;

        public SimulatedInput(PlayerInput playerInput3) {
            this.playerInput2 = playerInput3;
        }

        private MovementSimulator.SimulatedInput getSimulatedInput() {
            MovementSimulator.SimulatedInput simulatedInput2 = new MovementSimulator.SimulatedInput(this.playerInput2);
            simulatedInput2.flag11 = this.flag11;
            simulatedInput2.value4 = this.value4;
            simulatedInput2.value5 = this.value5;
            return simulatedInput2;
        }

        public void update() {
            if (this.playerInput2.forward() != this.playerInput2.backward()) {
                this.value4 = this.playerInput2.forward() ? 1.0F : -1.0F;
            } else {
                this.value4 = 0.0F;
            }

            if (this.playerInput2.left() == this.playerInput2.right()) {
                this.value5 = 0.0F;
            } else {
                this.value5 = this.playerInput2.left() ? 1.0F : -1.0F;
            }
        }

        @Override
        public String toString() {
            return "SimulatedPlayerInput(forwards={"
                + this.playerInput2.forward()
                + "}, backwards={"
                + this.playerInput2.backward()
                + "}, left={"
                + this.playerInput2.left()
                + "}, right={"
                + this.playerInput2.right()
                + "}, jumping={"
                + this.playerInput2.jump()
                + "}, sprinting="
                + this.playerInput2.sprint()
                + ", slowDown="
                + this.playerInput2.sneak()
                + ")";
        }

        public static MovementSimulator.SimulatedInput createSimulatedInput(PlayerInput playerInput4) {
            return new MovementSimulator.SimulatedInput(playerInput4);
        }

        public static MovementSimulator.SimulatedInput computeSimulatedInput(PlayerEntity player2) {
            Vec3d vec3 = player2.getEntityPos().subtract(new Vec3d(player2.lastX, player2.lastY, player2.lastZ));
            double horizontalLengthSquared = vec3.horizontalLengthSquared();
            PlayerInput playerInput5 = new PlayerInput(false, false, false, false, !player2.isOnGround(), player2.isSneaking(), player2.isSprinting());
            if (horizontalLengthSquared > 0.0025000000000000005) {
                double degrees = MovementUtil.computeValue3(vec3, player2.getYaw());
                double value6 = MathHelper.wrapDegrees(degrees);
                playerInput5 = MovementUtil.computePlayerInput(playerInput5, value6);
            }

            return new MovementSimulator.SimulatedInput(playerInput5);
        }
    }
}
