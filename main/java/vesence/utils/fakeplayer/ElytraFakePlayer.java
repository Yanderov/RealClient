package vesence.utils.fakeplayer;

import com.mojang.authlib.GameProfile;
import java.util.Objects;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity.RemovalReason;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

/** Фейк-плеер, летающий на элитрах: порт Phobia ElytraFakePlayer. */
public final class ElytraFakePlayer extends FakePlayer {

    private final FakeFlight flight;

    private double lastGroundHeight;

    private FireworkRocketEntity rocket;

    private int rocketTicks;

    @Override
    public void remove(RemovalReason removalReason) {
        this.clearRocket();
        super.remove(removalReason);
    }

    private double groundHeight(double x, double z, double fallback) {
        BlockPos pos = BlockPos.ofFloored(x, 0.0, z);
        return !this.getEntityWorld().isChunkLoaded(pos) ? fallback : this.getEntityWorld().getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
    }

    @Override
    public void tick() {
        super.tick();
        Vec3d vector = this.getEntityPos();
        boolean fire = this.flight.advance();
        this.lastGroundHeight = this.groundHeight(this.flight.x(), this.flight.z(), this.lastGroundHeight);
        this.flight.followGround(this.lastGroundHeight);
        Vec3d vector2 = new Vec3d(this.flight.x() - vector.x, this.flight.y() - vector.y, this.flight.z() - vector.z);
        this.setPosition(this.flight.x(), this.flight.y(), this.flight.z());
        this.setVelocity(vector2);
        this.setOnGround(false);
        this.startGliding();
        this.setPose(EntityPose.GLIDING);
        float yaw = (float) Math.toDegrees(Math.atan2(-vector2.x, vector2.z));
        this.setYaw(this.getYaw() + MathHelper.wrapDegrees(yaw - this.getYaw()));
        this.setPitch((float) (-Math.toDegrees(Math.atan2(vector2.y, vector2.horizontalLength()))));
        this.headYaw = this.getYaw();
        this.bodyYaw = this.getYaw();
        if (this.rocket != null && (++this.rocketTicks >= 50 || this.rocket.isRemoved())) {
            this.clearRocket();
        }
        if (fire) {
            this.clearRocket();
            this.rocket = new FireworkRocketEntity(this.getEntityWorld(), new ItemStack(Items.FIREWORK_ROCKET), this) {

                {
                    Objects.requireNonNull(ElytraFakePlayer.this);
                }

                @Override
                public void tick() {
                    Vec3d deltaMovement = ElytraFakePlayer.this.getVelocity();
                    try {
                        super.tick();
                    } finally {
                        ElytraFakePlayer.this.setVelocity(deltaMovement);
                    }
                    if (this.age >= 50 || ElytraFakePlayer.this.isRemoved()) {
                        this.discard();
                    }
                }
            };
            this.rocket.setId(-100000);
            ((ClientWorld) this.getEntityWorld()).addEntity(this.rocket);
            this.rocketTicks = 0;
            this.swingHand(Hand.MAIN_HAND);
        }
    }

    public void prepareFlight() {
        this.equipStack(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
        this.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.FIREWORK_ROCKET));
        this.setOnGround(false);
        this.startGliding();
        this.setPose(EntityPose.GLIDING);
    }

    private void clearRocket() {
        if (this.rocket != null) {
            this.rocket.discard();
            this.rocket = null;
        }
    }

    public ElytraFakePlayer(ClientWorld level, GameProfile gameProfile, double centerX, double centerZ, float yaw, double baseY) {
        super(level, gameProfile);
        FakeFlight fakeFlight = new FakeFlight(centerX, centerZ, yaw, baseY);
        double lastGroundHeight = this.groundHeight(fakeFlight.x(), fakeFlight.z(), baseY);
        this.lastGroundHeight = lastGroundHeight;
        this.flight = new FakeFlight(centerX, centerZ, yaw, lastGroundHeight);
        this.noClip = true;
        this.setNoGravity(true);
        this.setPosition(this.flight.x(), this.flight.y(), this.flight.z());
        this.setYaw(yaw + 90.0F);
        this.setPitch(0.0F);
        this.headYaw = this.getYaw();
        this.bodyYaw = this.getYaw();
        this.resetPosition();
    }
}
