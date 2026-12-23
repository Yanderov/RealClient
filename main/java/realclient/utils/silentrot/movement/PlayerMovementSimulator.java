package realclient.utils.silentrot.movement;

import java.util.List;
import java.util.Objects;
import realclient.mixin.LivingEntityPhysicsAccessor;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.BlockPos.Mutable;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.math.MathHelper;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.component.type.UseEffectsComponent;
import net.minecraft.world.World;
import net.minecraft.block.Blocks;
import net.minecraft.block.BlockState;
import net.minecraft.fluid.Fluid;
import net.minecraft.fluid.FluidState;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

public final class PlayerMovementSimulator {

    private static final double BELOW_OFFSET = 0.5000001;

    private static final double COLLISION_EPSILON = 1.0E-7;

    private static final float DEFAULT_FRICTION = 0.6F;

    private static boolean hasEffect(SimState simState, RegistryEntry<StatusEffect> holder) {
        return simState.source.hasStatusEffect(holder);
    }

    private static void updateFluidState(SimState simState, World level) {
        Box bounds = simState.boundingBox.contract(0.001);
        simState.waterHeight = fluidHeight(level, bounds, FluidTags.WATER);
        simState.lavaHeight = fluidHeight(level, bounds, FluidTags.LAVA);
        simState.inWater = simState.waterHeight > 0.0;
        simState.inLava = simState.lavaHeight > 0.0;
        double var3 = simState.pos.y + simState.source.getStandingEyeHeight();
        simState.submergedInWater = simState.inWater && bounds.minY + simState.waterHeight > var3;
        if (simState.inWater) {
            simState.fallDistance = 0.0F;
        }
    }

    public static int ticksUntilCriticalWindow(LivingEntity entity, int var1, World level) {
        SimState simState = entity instanceof ClientPlayerEntity player ? new SimState(player).withLocalInput(player) : new SimState(entity);
        if (!simState.mobilityRestricted && !simState.passenger) {
            for (int index = 0; index <= var1; index++) {
                if (simState.isFallingCriticalWindow()) {
                    return index;
                }
                if (index < var1) {
                    simulateNextTick(simState, level);
                }
            }
            return -1;
        } else {
            return -1;
        }
    }

    private static void jumpOutOfFluid(SimState simState, World level, double var2) {
        if (simState.horizontalCollision) {
            Vec3d vector = simState.motion;
            Vec3d vector2 = new Vec3d(vector.x, vector.y + 0.6 - simState.pos.y + var2, vector.z);
            Vec3d vector3 = Entity.adjustMovementForCollisions(simState.source, vector2, simState.boundingBox, level, List.of());
            if (vector3.equals(vector2)) {
                simState.motion = new Vec3d(vector.x, 0.3, vector.z);
            }
        }
    }

    private static boolean isClimbing(SimState simState, World level) {
        BlockState blockState = level.getBlockState(BlockPos.ofFloored(simState.pos));
        return blockState.isIn(BlockTags.CLIMBABLE);
    }

    private static void clampSmallMovement(SimState simState) {
        double var1 = simState.motion.x;
        double var3 = simState.motion.y;
        double var5 = simState.motion.z;
        if (simState.source instanceof PlayerEntity) {
            if (simState.motion.horizontalLengthSquared() < 9.0E-6) {
                var1 = 0.0;
                var5 = 0.0;
            }
        } else {
            if (Math.abs(var1) < 0.003) {
                var1 = 0.0;
            }
            if (Math.abs(var5) < 0.003) {
                var5 = 0.0;
            }
        }
        if (Math.abs(var3) < 0.003) {
            var3 = 0.0;
        }
        simState.motion = new Vec3d(var1, var3, var5);
    }

    private static double attribute(SimState simState, RegistryEntry<EntityAttribute> holder) {
        return simState.source.getAttributeValue(holder);
    }

    public static void simulateNextTick(SimState simState, World level) {
        Objects.requireNonNull(simState, "state");
        Objects.requireNonNull(level, "level");
        if (simState.noJumpDelay > 0) {
            simState.noJumpDelay--;
        }
        updateFluidState(simState, level);
        clampSmallMovement(simState);
        tickJump(simState, level);
        if (hasEffect(simState, StatusEffects.SLOW_FALLING) || hasEffect(simState, StatusEffects.LEVITATION)) {
            simState.fallDistance = 0.0F;
        }
        boolean var2 = (simState.inWater || simState.inLava) && !simState.flying && !canStandOnFluid(simState);
        if (var2) {
            if (simState.inWater) {
                travelInWater(simState, level);
            } else {
                travelInLava(simState, level);
            }
        } else {
            travelInAir(simState, level);
        }
    }

    private PlayerMovementSimulator() {
    }

    private static void jumpFromGround(SimState simState, World level) {
        float var2 = (float) attribute(simState, EntityAttributes.JUMP_STRENGTH) * blockJumpFactor(simState, level) + jumpBoostPower(simState);
        if (!(var2 <= 1.0E-5F)) {
            simState.motion = new Vec3d(simState.motion.x, Math.max((double) var2, simState.motion.y), simState.motion.z);
            if (simState.isSprinting) {
                float var3 = simState.yaw * (float) (Math.PI / 180.0);
                simState.motion = simState.motion.add(-MathHelper.sin(var3) * 0.2, 0.0, MathHelper.cos(var3) * 0.2);
            }
            simState.onGround = false;
        }
    }

    private static Vec3d fluidFallingAdjustedMovement(SimState simState, double var1, boolean var3, Vec3d vector) {
        if (var1 != 0.0 && !simState.isSprinting) {
            double var5;
            if (var3 && Math.abs(vector.y - 0.005) >= 0.003 && Math.abs(vector.y - var1 / 16.0) < 0.003) {
                var5 = -0.003;
            } else {
                var5 = vector.y - var1 / 16.0;
            }
            return new Vec3d(vector.x, var5, vector.z);
        } else {
            return vector;
        }
    }

    private static float modifiedFriction(float var0, float var1) {
        return MathHelper.clamp(1.0F - (1.0F - var0) * var1, 0.0F, 1.0F);
    }

    private static void move(SimState simState, World level) {
        Vec3d vector = simState.motion;
        if (simState.stuckSpeedMultiplier.lengthSquared() > 1.0E-7) {
            vector = vector.multiply(simState.stuckSpeedMultiplier);
            simState.stuckSpeedMultiplier = Vec3d.ZERO;
            simState.motion = Vec3d.ZERO;
        }
        Vec3d vector2 = Entity.adjustMovementForCollisions(simState.source, vector, simState.boundingBox, level, List.of());
        boolean var4 = differs(vector.x, vector2.x);
        boolean verticalCollision = differs(vector.y, vector2.y);
        boolean var6 = differs(vector.z, vector2.z);
        simState.horizontalCollision = var4 || var6;
        simState.verticalCollision = verticalCollision;
        simState.verticalCollisionBelow = verticalCollision && vector.y < 0.0;
        simState.onGround = simState.verticalCollisionBelow;
        simState.boundingBox = simState.boundingBox.offset(vector2);
        simState.pos = simState.pos.add(vector2);
        if (!simState.inWater && vector2.y < 0.0) {
            simState.fallDistance = simState.fallDistance + (float) (-vector2.y);
        }
        if (simState.onGround) {
            simState.fallDistance = 0.0F;
        }
        simState.motion = new Vec3d(var4 ? 0.0 : vector.x, verticalCollision ? 0.0 : vector.y, var6 ? 0.0 : vector.z);
        float var7 = blockSpeedFactor(simState, level);
        simState.motion = simState.motion.multiply(var7, 1.0, var7);
        applyStuckBlocks(simState, level);
        simState.climbing = isClimbing(simState, level);
    }

    private static void tickJump(SimState simState, World level) {
        if (!simState.jumpHeld) {
            simState.noJumpDelay = 0;
        } else {
            double var2 = simState.inLava ? simState.lavaHeight : simState.waterHeight;
            boolean var4 = simState.inWater && var2 > 0.0;
            double var5 = fluidJumpThreshold(simState);
            if (!var4 || simState.onGround && !(var2 > var5)) {
                if (!simState.inLava || simState.onGround && !(var2 > var5)) {
                    if ((simState.onGround || var4 && var2 <= var5) && simState.noJumpDelay == 0) {
                        jumpFromGround(simState, level);
                        simState.noJumpDelay = 10;
                    }
                } else {
                    simState.motion = simState.motion.add(0.0, 0.04, 0.0);
                }
            } else {
                simState.motion = simState.motion.add(0.0, 0.04, 0.0);
            }
        }
    }

    private static float jumpBoostPower(SimState simState) {
        StatusEffectInstance mobEffectInstance = effect(simState, StatusEffects.JUMP_BOOST);
        return mobEffectInstance == null ? 0.0F : 0.1F * (mobEffectInstance.getAmplifier() + 1.0F);
    }

    private static float blockSpeedFactor(SimState simState, World level) {
        if (simState.flying) {
            return 1.0F;
        } else {
            BlockState blockState = level.getBlockState(BlockPos.ofFloored(simState.pos));
            float speedFactor = blockState.getBlock().getVelocityMultiplier();
            if (!blockState.isOf(Blocks.WATER) && !blockState.isOf(Blocks.BUBBLE_COLUMN) && speedFactor == 1.0F) {
                speedFactor = level.getBlockState(blockPosBelow(simState)).getBlock().getVelocityMultiplier();
            }
            float var4 = (float) attribute(simState, EntityAttributes.MOVEMENT_EFFICIENCY);
            return MathHelper.lerp(var4, speedFactor, 1.0F);
        }
    }

    public static SimState getPredictedState(LivingEntity entity, int var1, World level) {
        if (var1 < 0) {
            throw new IllegalArgumentException("Prediction tick count cannot be negative");
        } else {
            Objects.requireNonNull(level, "level");
            SimState simState = new SimState(entity);
            for (int index = 0; index < var1; index++) {
                simulateNextTick(simState, level);
            }
            return simState;
        }
    }

    private static void travelInLava(SimState simState, World level) {
        boolean var2 = simState.motion.y <= 0.0;
        double var3 = simState.pos.y;
        double var5 = effectiveGravity(simState, simState.motion.y);
        moveRelative(simState, 0.02F);
        move(simState, level);
        if (simState.lavaHeight <= fluidJumpThreshold(simState)) {
            simState.motion = simState.motion.multiply(0.5, 0.8, 0.5);
            simState.motion = fluidFallingAdjustedMovement(simState, var5, var2, simState.motion);
        } else {
            simState.motion = simState.motion.multiply(0.5);
        }
        if (var5 != 0.0) {
            simState.motion = simState.motion.add(0.0, -var5 / 4.0, 0.0);
        }
        jumpOutOfFluid(simState, level, var3);
    }

    private static double fluidHeight(World level, Box bounds, TagKey<Fluid> tagKey) {
        int var3 = MathHelper.floor(bounds.minX);
        int var4 = MathHelper.ceil(bounds.maxX);
        int var5 = MathHelper.floor(bounds.minY);
        int var6 = MathHelper.ceil(bounds.maxY);
        int var7 = MathHelper.floor(bounds.minZ);
        int var8 = MathHelper.ceil(bounds.maxZ);
        double var9 = 0.0;
        Mutable pos = new Mutable();
        for (int index = var3; index < var4; index++) {
            for (int index2 = var5; index2 < var6; index2++) {
                for (int index3 = var7; index3 < var8; index3++) {
                    pos.set(index, index2, index3);
                    FluidState fluidState = level.getFluidState(pos);
                    if (fluidState.isIn(tagKey)) {
                        double var16 = index2 + fluidState.getHeight(level, pos);
                        if (var16 >= bounds.minY) {
                            var9 = Math.max(var9, var16 - bounds.minY);
                        }
                    }
                }
            }
        }
        return var9;
    }

    private static double effectiveGravity(SimState simState, double var1) {
        double var3 = attribute(simState, EntityAttributes.GRAVITY);
        boolean var5 = var1 <= 0.0;
        if (var5 && hasEffect(simState, StatusEffects.SLOW_FALLING)) {
            simState.fallDistance = 0.0F;
            return Math.min(var3, 0.01);
        } else {
            return var3;
        }
    }

    private static float speedAttribute(SimState simState) {
        return (float) attribute(simState, EntityAttributes.MOVEMENT_SPEED);
    }

    private static void moveRelative(SimState simState, float var1) {
        Vec3d vector = new Vec3d(simState.impulseX, 0.0, simState.impulseZ);
        double var3 = vector.lengthSquared();
        if (!(var3 < 1.0E-7)) {
            Vec3d vector2 = (var3 > 1.0 ? vector.normalize() : vector).multiply(var1);
            float var6 = MathHelper.sin(simState.yaw * (float) (Math.PI / 180.0));
            float var7 = MathHelper.cos(simState.yaw * (float) (Math.PI / 180.0));
            simState.motion = simState.motion.add(vector2.x * var7 - vector2.z * var6, vector2.y, vector2.z * var7 + vector2.x * var6);
        }
    }

    private static void travelInAir(SimState simState, World level) {
        BlockPos pos = blockPosBelow(simState);
        float var3 = simState.onGround ? modifiedFriction(level.getBlockState(pos)
            .getBlock()
            .getSlipperiness(), 1.0F /* FRICTION_MODIFIER: в 1.21.11 атрибута нет, значение по умолчанию */) : 1.0F;
        moveRelative(simState, frictionInfluencedSpeed(simState, var3));
        simState.motion = handleOnClimbable(simState, level);
        move(simState, level);
        Vec3d vector = simState.motion;
        if ((simState.horizontalCollision || simState.jumpHeld) && simState.climbing) {
            vector = new Vec3d(vector.x, 0.2, vector.z);
        }
        double var5 = vector.y;
        StatusEffectInstance mobEffectInstance = effect(simState, StatusEffects.LEVITATION);
        if (mobEffectInstance != null) {
            var5 += (0.05 * (mobEffectInstance.getAmplifier() + 1) - vector.y) * 0.2;
            simState.fallDistance = 0.0F;
        } else {
            var5 -= effectiveGravity(simState, vector.y);
        }
        float var8 = 1.0F /* AIR_DRAG_MODIFIER */;
        float var9 = modifiedFriction(0.91F, var8);
        float var10 = var3 * var9;
        float var11 = modifiedFriction(0.98F, var8);
        simState.motion = new Vec3d(vector.x * var10, var5 * var11, vector.z * var10);
    }

    private static boolean differs(double var0, double var2) {
        return Math.abs(var0 - var2) > 1.0E-7;
    }

    private static Vec3d handleOnClimbable(SimState simState, World level) {
        Vec3d vector = simState.motion;
        if (!simState.climbing) {
            return vector;
        } else {
            simState.fallDistance = 0.0F;
            double var3 = MathHelper.clamp(vector.x, -0.15, 0.15);
            double var5 = MathHelper.clamp(vector.z, -0.15, 0.15);
            double var7 = Math.max(vector.y, -0.15);
            if (var7 < 0.0 && 
                simState.source instanceof PlayerEntity player && 
                player.isHoldingOntoLadder() && 
                !level.getBlockState(BlockPos.ofFloored(simState.pos))
                .isOf(Blocks.SCAFFOLDING)) {
                var7 = 0.0;
            }
            return new Vec3d(var3, var7, var5);
        }
    }

    public static SimState simulateLocalPlayer(ClientPlayerEntity player, int var1, World level) {
        if (var1 < 0) {
            throw new IllegalArgumentException("Prediction tick count cannot be negative");
        } else {
            Objects.requireNonNull(level, "level");
            SimState simState = new SimState(player).withLocalInput(player);
            for (int index = 0; index < var1; index++) {
                simulateNextTick(simState, level);
            }
            return simState;
        }
    }

    private static StatusEffectInstance effect(SimState simState, RegistryEntry<StatusEffect> holder) {
        return simState.source.getStatusEffect(holder);
    }

    private static void travelInWater(SimState simState, World level) {
        boolean var2 = simState.motion.y <= 0.0;
        double var3 = simState.pos.y;
        double var5 = effectiveGravity(simState, simState.motion.y);
        float var7 = simState.isSprinting ? 0.9F : 0.8F;
        float var8 = 0.02F;
        float var9 = (float) attribute(simState, EntityAttributes.WATER_MOVEMENT_EFFICIENCY);
        if (!simState.onGround) {
            var9 *= 0.5F;
        }
        if (var9 > 0.0F) {
            var7 += (0.54600006F - var7) * var9;
            var8 += (speedAttribute(simState) - var8) * var9;
        }
        if (hasEffect(simState, StatusEffects.DOLPHINS_GRACE)) {
            var7 = 0.96F;
        }
        moveRelative(simState, var8);
        move(simState, level);
        Vec3d vector = simState.motion;
        if (simState.horizontalCollision && simState.climbing) {
            vector = new Vec3d(vector.x, 0.2, vector.z);
        }
        vector = vector.multiply(var7, 0.8, var7);
        simState.motion = fluidFallingAdjustedMovement(simState, var5, var2, vector);
        jumpOutOfFluid(simState, level, var3);
    }

    private static float blockJumpFactor(SimState simState, World level) {
        float jumpFactor = level.getBlockState(BlockPos.ofFloored(simState.pos)).getBlock().getJumpVelocityMultiplier();
        return jumpFactor == 1.0F ? level.getBlockState(blockPosBelow(simState)).getBlock().getJumpVelocityMultiplier() : jumpFactor;
    }

    private static double fluidJumpThreshold(SimState simState) {
        return simState.source.getStandingEyeHeight() < 0.4 ? 0.0 : 0.4;
    }

    private static float itemUseSpeedMultiplier(ClientPlayerEntity player) {
        UseEffectsComponent useEffects = player.getActiveItem().get(DataComponentTypes.USE_EFFECTS);
        return useEffects == null ? 1.0F : useEffects.speedMultiplier();
    }

    private static boolean canStandOnFluid(SimState simState) {
        return false;
    }

    private static void applyStuckBlocks(SimState simState, World level) {
        simState.inCobweb = false;
        Box bounds = simState.boundingBox.contract(1.0E-7);
        int var3 = MathHelper.floor(bounds.minX);
        int var4 = MathHelper.floor(bounds.maxX);
        int var5 = MathHelper.floor(bounds.minY);
        int var6 = MathHelper.floor(bounds.maxY);
        int var7 = MathHelper.floor(bounds.minZ);
        int var8 = MathHelper.floor(bounds.maxZ);
        Mutable pos = new Mutable();
        for (int index = var3; index <= var4; index++) {
            for (int index2 = var5; index2 <= var6; index2++) {
                for (int index3 = var7; index3 <= var8; index3++) {
                    pos.set(index, index2, index3);
                    BlockState blockState = level.getBlockState(pos);
                    if (blockState.isOf(Blocks.COBWEB)) {
                        simState.inCobweb = true;
                        simState.stuckSpeedMultiplier = new Vec3d(0.25, 0.05, 0.25);
                        simState.fallDistance = 0.0F;
                    } else if (blockState.isOf(Blocks.POWDER_SNOW)) {
                        simState.stuckSpeedMultiplier = new Vec3d(0.9, 1.5, 0.9);
                        simState.fallDistance = 0.0F;
                    } else if (blockState.isOf(Blocks.SWEET_BERRY_BUSH)) {
                        simState.stuckSpeedMultiplier = new Vec3d(0.8, 0.75, 0.8);
                        simState.fallDistance = 0.0F;
                    }
                }
            }
        }
    }

    private static BlockPos blockPosBelow(SimState simState) {
        return BlockPos.ofFloored(simState.pos.x, simState.boundingBox.minY - 0.5000001, simState.pos.z);
    }

    private static float frictionInfluencedSpeed(SimState simState, float var1) {
        if (simState.onGround) {
            float var2 = speedAttribute(simState);
            return var1 > 0.6F ? var2 * (0.21600002F / (var1 * var1 * var1)) : var2;
        } else {
            return simState.isSprinting ? 0.025999999F : 0.02F;
        }
    }

    public static final class SimState {

        public float fallDistance;

        public double lavaHeight;

        public boolean isSprinting;

        public boolean submergedInWater;

        public boolean inLava;

        public boolean onGround;

        public Vec3d motion;

        public boolean passenger;

        public float impulseX;

        public final LivingEntity source;

        public float impulseZ;

        public boolean flying;

        public boolean swimming;

        public Vec3d pos;

        public Box boundingBox;

        public boolean verticalCollisionBelow;

        public double waterHeight;

        public int noJumpDelay;

        public boolean climbing;

        public Vec3d stuckSpeedMultiplier = Vec3d.ZERO;

        public boolean inWater;

        public boolean jumpHeld;

        public boolean horizontalCollision;

        public boolean mobilityRestricted;

        public boolean inCobweb;

        public boolean verticalCollision;

        public float yaw;

        public boolean isFallingCriticalWindow() {
            return this.fallDistance > 0.0F && 
                !this.onGround && 
                !this.inWater && 
                !this.climbing && 
                !this.mobilityRestricted && 
                !this.passenger;
        }

        public SimState(LivingEntity entity) {
            this.source = Objects.requireNonNull(entity, "entity");
            this.pos = entity.getEntityPos();
            this.motion = entity.getVelocity();
            this.boundingBox = entity.getBoundingBox();
            this.onGround = entity.isOnGround();
            this.horizontalCollision = entity.horizontalCollision;
            this.verticalCollision = entity.verticalCollision;
            this.verticalCollisionBelow = entity.groundCollision;
            this.fallDistance = (float) entity.fallDistance;
            this.isSprinting = entity.isSprinting();
            this.inWater = entity.isTouchingWater();
            this.submergedInWater = entity.isSubmergedInWater();
            this.swimming = entity.isSwimming();
            this.inLava = entity.isInLava();
            this.climbing = entity.isClimbing();
            this.mobilityRestricted = entity instanceof PlayerEntity player && player.hasBlindnessEffect();
            this.passenger = entity.hasVehicle();
            this.flying = entity instanceof PlayerEntity player2 && player2.getAbilities().flying;
            this.yaw = entity.getYaw();
            this.waterHeight = entity.getFluidHeight(FluidTags.WATER);
            this.lavaHeight = entity.getFluidHeight(FluidTags.LAVA);
            this.noJumpDelay = ((LivingEntityPhysicsAccessor) entity).getNoJumpDelay();
            if (entity instanceof ClientPlayerEntity player3 && player3.input != null) {
                this.jumpHeld = player3.input.playerInput.jump();
            }
            PlayerMovementSimulator.applyStuckBlocks(this, entity.getEntityWorld());
        }

        public SimState withLocalInput(ClientPlayerEntity player) {
            if (player.input != null) {
                float var2 = 0.98F;
                if (player.isUsingItem() && !player.hasVehicle()) {
                    var2 *= PlayerMovementSimulator.itemUseSpeedMultiplier(player);
                }
                if (player.shouldSlowDown()) {
                    var2 *= (float) player.getAttributeValue(EntityAttributes.SNEAKING_SPEED);
                }
                float impulseX = player.input.getMovementInput().x * var2;
                float impulseZ = player.input.getMovementInput().y * var2;
                float var5 = (float) Math.sqrt(impulseX * impulseX + impulseZ * impulseZ);
                if (var5 > 0.0F) {
                    float var6 = Math.abs(impulseX / var5);
                    float var7 = Math.abs(impulseZ / var5);
                    float var8 = var7 > var6 ? var6 / var7 : var7 / var6;
                    float var9 = (float) Math.sqrt(1.0F + var8 * var8);
                    float var10 = Math.min(var5 * var9, 1.0F) / var5;
                    impulseX *= var10;
                    impulseZ *= var10;
                }
                this.impulseX = impulseX;
                this.impulseZ = impulseZ;
                this.jumpHeld = player.input.playerInput.jump();
            }
            return this;
        }
    }
}
