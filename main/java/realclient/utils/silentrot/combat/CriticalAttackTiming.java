package realclient.utils.silentrot.combat;

import realclient.mixin.LivingEntityPhysicsAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Direction.Axis;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShapes;

public final class CriticalAttackTiming {

    private int cycle;

    private boolean holdingSprint;

    private double groundY = Double.NaN;

    private boolean wasGrounded;

    private long lastAttackNanos;

    private long landedAt;

    public static boolean environment(ClientPlayerEntity player) {
        return !player.isTouchingWater() && 
            !player.isSubmergedIn(FluidTags.LAVA) && 
            !player.isGliding() && 
            !player.getAbilities().flying && 
            !player.isClimbing() && 
            !player.hasVehicle() && 
            !player.hasStatusEffect(StatusEffects.BLINDNESS) && 
            !player.hasStatusEffect(StatusEffects.LEVITATION) && 
            !player.hasStatusEffect(StatusEffects.SLOW_FALLING);
    }

    public static boolean sprintHold(boolean var0, boolean var1, boolean var2) {
        return var0 && (var1 || var2);
    }

    public void releaseSprint() {
        this.holdingSprint = false;
    }

    public static boolean waitsForFall(boolean var0, boolean var1, boolean var2, boolean var3, double var4, boolean var6) {
        return var0 && var1 && (!var6 || var3) && (var2 ? var3 : var4 <= 0.0);
    }

    public boolean holdingSprint() {
        return this.holdingSprint;
    }

    public static boolean fastCycleReady(int var0, long var1) {
        return var0 != 18 || var1 >= 610000000L;
    }

    public boolean prepareSprint(ClientPlayerEntity player) {
        boolean var2 = !player.isTouchingWater() && 
            !player.isSubmergedIn(FluidTags.LAVA) && 
            !player.getAbilities().flying && 
            !player.isClimbing() && 
            !player.hasVehicle() && 
            !player.hasStatusEffect(StatusEffects.BLINDNESS) && 
            !player.hasStatusEffect(StatusEffects.LEVITATION) && 
            !player.hasStatusEffect(StatusEffects.SLOW_FALLING);
        boolean var3 = var2 && !player.isOnGround() && (player.fallDistance > 0.0 || player.isGliding());
        StatusEffectInstance effect = player.getStatusEffect(StatusEffects.SLOWNESS);
        var3 &= effect == null || effect.getAmplifier() < 5;
        this.holdingSprint = sprintHold(var3, player.isSprinting(), SentSprintState.isServerSprinting());
        if (this.holdingSprint) {
            player.setSprinting(false);
        }
        return !this.holdingSprint;
    }

    public static long swordDelay(float var0, boolean var1) {
        if (Float.isFinite(var0) && !(var0 <= 0.0F)) {
            return var1 ? 550000000L : (long) Math.ceil(Math.max(5.0E8, var0 * 5.0E7 * 0.9));
        } else {
            return -1L;
        }
    }

    public boolean cooldownReady(ClientPlayerEntity player) {
        long var2 = this.lastAttackNanos == 0L ? Long.MAX_VALUE : System.nanoTime() - this.lastAttackNanos;
        if (!fastCycleReady(this.cycle, var2)) {
            return false;
        } else {
            boolean hasEffect = player.hasStatusEffect(StatusEffects.MINING_FATIGUE);
            if (player.getAttackCooldownProgress(0.5F) < (hasEffect ? 1.0F : 0.85F)) {
                return false;
            } else {
                if (player.getMainHandStack().isIn(ItemTags.SWORDS)) {
                    if (player.getAttackCooldownProgress(1.0F) <= 0.9F || 
                        ((LivingEntityPhysicsAccessor) player).silentrot$getAttackStrengthTicker() + 0.5F < 10.0F) {
                        return false;
                    }
                    long var5 = swordDelay(player.getAttackCooldownProgressPerTick(), this.lowCeiling(player, 3));
                    if (var5 < 0L || var2 < var5) {
                        return false;
                    }
                }
                return true;
            }
        }
    }

    public void tick(ClientPlayerEntity player) {
        if (player.isOnGround()) {
            if (!this.wasGrounded) {
                this.landedAt = System.currentTimeMillis();
            }
            this.groundY = player.getY();
        }
        this.wasGrounded = player.isOnGround();
        if (player.isOnGround() || !environment(player)) {
            this.holdingSprint = false;
        }
    }

    public void attacked() {
        this.lastAttackNanos = System.nanoTime();
        this.cycle = this.cycle % 18 + 1;
        this.holdingSprint = false;
    }

    public void reset() {
        this.holdingSprint = this.wasGrounded = false;
        this.landedAt = this.lastAttackNanos = 0L;
        this.groundY = Double.NaN;
        this.cycle = 0;
    }

    private boolean lowCeiling(ClientPlayerEntity player, int var2) {
        ClientWorld level = MinecraftClient.getInstance().world;
        if (level != null && 
            Double.isFinite(this.groundY) && 
            !player.isOnGround() && 
            !(player.fallDistance <= 0.0) && 
            !(player.getVelocity().y >= 0.0) && 
            environment(player)) {
            double var4 = this.groundY + var2 - player.getBoundingBox().maxY + 1.0E-5;
            double var6 = var2 == 2 ? 0.20001000000000002 : 3.0;
            return var4 > 0.0 && 
                var4 <= var6 && 
                VoxelShapes.calculateMaxOffset(Axis.Y, player.getBoundingBox(), level.getBlockCollisions(player, player.getBoundingBox()
                .offset(0.0, var4, 0.0)), var4) < var4 - 1.0E-6;
        } else {
            return false;
        }
    }

    public boolean allowsAttack(ClientPlayerEntity player, boolean var2, boolean var3) {
        if (!this.cooldownReady(player)) {
            return false;
        } else {
            MinecraftClient client = MinecraftClient.getInstance();
            boolean down = client.options.jumpKey.isPressed();
            StatusEffectInstance effect = player.getStatusEffect(StatusEffects.SLOWNESS);
            boolean var7 = effect != null && effect.getAmplifier() >= 5;
            boolean var8 = environment(player);
            if (waitsForFall(var2, var8, player.isOnGround(), down, player.fallDistance, var7)) {
                return false;
            } else if (var8 && !player.isGliding() && !player.getAbilities().flying && !player.isTouchingWater()) {
                boolean var9 = !player.isOnGround() && player.fallDistance > 0.0;
                boolean var10 = var3 && this.wasGrounded && player.isOnGround() && System.currentTimeMillis() - this.landedAt >= 200L;
                double var11 = Math.max(Math.hypot(player.lastX - player.getX(), player.lastZ - player.getZ()), player.getVelocity()
                    .horizontalLength()) * 20.0;
                if (var2 && var11 >= 0.5 && !var9 && !var10) {
                    return false;
                } else {
                    if (var2 && 
                        var9 && 
                        player.getMainHandStack()
                        .isIn(ItemTags.SWORDS) && 
                        player.getVelocity().y < 0.0 && 
                        client.world != null) {
                        Vec3d vector = player.getVelocity().add(0.0, -0.0625, 0.0);
                        Box boundingBox = player.getBoundingBox();
                        Vec3d vector2 = Entity.adjustMovementForCollisions(
                            player, 
                            vector, 
                            boundingBox, 
                            client.world, 
                            client.world.getEntityCollisions(player, boundingBox.stretch(vector)));
                        boolean var16 = Double.isFinite(this.groundY) && player.getY() + vector2.y > this.groundY + 1.0E-6;
                        if (vector2.y > vector.y + 1.0E-6 && !var16 && !this.lowCeiling(player, 2)) {
                            return false;
                        }
                    }
                    return !var2 || var10 || var9;
                }
            } else {
                return true;
            }
        }
    }
}
