// Reconstructed from the supplied Zenith bytecode; this is not original source code.
package realclient.zenith;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.block.ShapeContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult.Type;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.RaycastContext.FluidHandling;
import net.minecraft.world.RaycastContext.ShapeType;

public final class ProjectileSimulator implements ClientAccess {
    public static final double VALUE_0_99 = 0.99F;
    public static final double VALUE_0_6 = 0.6F;
    public static final double VALUE = 0.99F;
    public static final double VALUE_0_05 = 0.05;
    public static final int VALUE_120 = 120;
    private static final int VALUE_200 = 200;
    private static final double[] VALUES = new double[]{0.5, 0.8, 0.2};
    private static final double[] VALUES2 = new double[]{0.0, 0.7, -0.7};
    private static final double VALUE_10_0 = 10.0;

    private ProjectileSimulator() {
    }

    /** Zenith target selection: closest aim angle, with 10 degrees of target stickiness. */
    public static LivingEntity getEntities(LivingEntity current, Predicate<LivingEntity> isValidTarget) {
        if (mc.player == null || mc.world == null || isValidTarget == null) {
            return null;
        }

        LivingEntity best = null;
        double bestAngle = Double.MAX_VALUE;
        for (Entity candidate : mc.world.getEntities()) {
            if (!(candidate instanceof LivingEntity living) || !isValidTarget.test(living)) {
                continue;
            }
            double angle = getTargetAngle(living);
            if (angle < bestAngle) {
                bestAngle = angle;
                best = living;
            }
        }

        return current != null
                && current != best
                && isValidTarget.test(current)
                && getTargetAngle(current) <= bestAngle + 10.0D
                ? current
                : best;
    }

    private static double getTargetAngle(LivingEntity entity) {
        RotationAngle current = new RotationAngle(mc.player.getYaw(), mc.player.getPitch());
        return current.angleTo(RotationAngle.lookAt(entity.getBoundingBox().getCenter(), mc.player.getEyePos()));
    }

    public static int getPlayerListEntry() {
        if (mc.getNetworkHandler() == null) {
            return 0;
        } else {
            PlayerListEntry playerListEntry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            return playerListEntry == null ? 0 : MathHelper.clamp(Math.round(playerListEntry.getLatency() / 50.0F), 0, 20);
        }
    }

    public static boolean isValidLaunchParams(ProjectileSimulator.LaunchParams launchParams, ProjectileSimulator.EntityPredictor entityPredictor, int value9) {
        int value10 = computeValue(launchParams, entityPredictor.tick(value9));
        return value10 < 120 && origin(launchParams, getCenter(entityPredictor.tick(value9 + value10), 0.0, 0.0, launchParams.origin())) != null;
    }

    public static ProjectileSimulator.Solution computeSolution2(ProjectileSimulator.LaunchParams pullProgress, ProjectileSimulator.EntityPredictor entityPredictor, int playerListEntry) {
        if (!isValidLaunchParams(pullProgress, entityPredictor, playerListEntry)) {
            return null;
        } else {
            for (double value9 : VALUES) {
                for (double value10 : VALUES2) {
                    ProjectileSimulator.Solution solution = computeSolution(pullProgress, entityPredictor, playerListEntry, value9, value10);
                    if (solution != null) {
                        return solution;
                    }
                }
            }

            return null;
        }
    }

    private static ProjectileSimulator.Solution computeSolution(
        ProjectileSimulator.LaunchParams launchParams, ProjectileSimulator.EntityPredictor entityPredictor, int value9, double value10, double value11
    ) {
        int value12 = computeValue(launchParams, entityPredictor.tick(value9));
        ProjectileSimulator.Trajectory trajectory = null;

        for (int i = 0; i < 4; i++) {
            trajectory = origin(launchParams, getCenter(entityPredictor.tick(value9 + value12), value10, value11, launchParams.origin()));
            if (trajectory == null || Double.isNaN(trajectory.ticks())) {
                return null;
            }

            int value13 = MathHelper.clamp(MathHelper.ceil(trajectory.ticks()), 1, 120);
            if (value13 == value12) {
                break;
            }

            value12 = value13;
        }

        RotationAngle rotationAngle = new RotationAngle((float)trajectory.yaw(), (float)trajectory.pitch());
        int value14 = getYaw2(launchParams, rotationAngle, entityPredictor, value9);
        return value14 > 0 ? new ProjectileSimulator.Solution(rotationAngle, value14) : null;
    }

    private static int computeValue(ProjectileSimulator.LaunchParams launchParams, Box tick) {
        Vec3d center = tick.getCenter();
        double dx = center.x - launchParams.origin().x;
        double dz = center.z - launchParams.origin().z;
        double value9 = Math.sqrt(dx * dx + dz * dz) * 0.00999999F / Math.max(launchParams.speed(), 0.001);
        return value9 >= 1.0 ? 120 : MathHelper.clamp(MathHelper.ceil(Math.log(1.0 - value9) / Math.log(0.99F)), 1, 120);
    }

    private static Vec3d getCenter(Box tick, double value9, double value10, Vec3d origin) {
        Vec3d center = tick.getCenter();
        double dx = center.x - origin.x;
        double dz = center.z - origin.z;
        double value11 = Math.sqrt(dx * dx + dz * dz);
        double value12 = value10 * tick.getLengthX() * 0.5;
        double value13 = value11 > 1.0E-6 ? -dz / value11 * value12 : 0.0;
        double value14 = value11 > 1.0E-6 ? dx / value11 * value12 : 0.0;
        return new Vec3d(center.x + value13, tick.minY + tick.getLengthY() * value9, center.z + value14);
    }

    private static ProjectileSimulator.Trajectory origin(ProjectileSimulator.LaunchParams launchParams, Vec3d vec2) {
        Vec3d origin = launchParams.origin();
        double dx = vec2.x - origin.x;
        double dy = vec2.y - origin.y;
        double dz = vec2.z - origin.z;
        double value9 = Math.sqrt(dx * dx + dz * dz);
        if (value9 < 1.0E-4) {
            return null;
        } else {
            ProjectileSimulator.Bounds bounds = new ProjectileSimulator.Bounds(launchParams, dx / value9, dz / value9, value9);
            double value10 = value9 * 0.00999999F / (1.0 - Math.pow(0.99F, 120.0));
            double max = Math.max(value10 - bounds.value4, 0.0);
            double value11 = Math.sqrt(max * max + bounds.value7 * bounds.value7) / bounds.speed;
            if (value11 >= 1.0) {
                return null;
            } else {
                double angdeg = Math.toDegrees(Math.acos(value11)) - 1.0E-6;
                double value12 = (Math.sqrt(5.0) - 1.0) / 2.0;
                double value13 = -angdeg;
                double value14 = angdeg;
                double angdeg2 = angdeg - value12 * (angdeg - value13);
                double angdeg3 = value13 + value12 * (angdeg - value13);
                double value15 = computeValue4(bounds.computeValue6(angdeg2));
                double value16 = computeValue4(bounds.computeValue6(angdeg3));

                for (int i = 0; i < 48; i++) {
                    if (value15 < value16) {
                        value13 = angdeg2;
                        angdeg2 = angdeg3;
                        value15 = value16;
                        angdeg3 = value13 + value12 * (value14 - value13);
                        value16 = computeValue4(bounds.computeValue6(angdeg3));
                    } else {
                        value14 = angdeg3;
                        angdeg3 = angdeg2;
                        value16 = value15;
                        angdeg2 = value14 - value12 * (value14 - value13);
                        value15 = computeValue4(bounds.computeValue6(angdeg2));
                    }
                }

                double angdeg4 = (value13 + value14) * 0.5;
                if (!(bounds.computeValue6(angdeg4) >= dy)) {
                    return null;
                } else if (!(computeValue4(bounds.computeValue6(angdeg)) < dy)) {
                    return null;
                } else {
                    double value17 = angdeg4;
                    double value18 = angdeg;

                    for (int i2 = 0; i2 < 50; i2++) {
                        double angdeg5 = (value17 + value18) * 0.5;
                        if (computeValue4(bounds.computeValue6(angdeg5)) >= dy) {
                            value17 = angdeg5;
                        } else {
                            value18 = angdeg5;
                        }
                    }

                    return bounds.computeTrajectory((value17 + value18) * 0.5);
                }
            }
        }
    }

    private static double computeValue4(double value9) {
        return Double.isNaN(value9) ? Double.NEGATIVE_INFINITY : value9;
    }

    private static double computeValue2(double value9) {
        return (1.0 - Math.pow(0.99F, value9)) / 0.00999999F;
    }

    public static int getYaw2(ProjectileSimulator.LaunchParams pullProgress, RotationAngle rotationAngle, ProjectileSimulator.EntityPredictor entityPredictor, int playerListEntry) {
        float value9 = rotationAngle.getYaw() * (float) (Math.PI / 180.0);
        float value10 = rotationAngle.getPitch() * (float) (Math.PI / 180.0);
        Vec3d vec2 = new Vec3d(-MathHelper.sin(value9) * MathHelper.cos(value10), -MathHelper.sin(value10), MathHelper.cos(value9) * MathHelper.cos(value10))
            .normalize()
            .multiply(pullProgress.speed())
            .add(pullProgress.inherited());
        Vec3d origin = pullProgress.origin();
        Vec3d from = origin;
        boolean isIn = false;

        for (int i = 1; i <= 120; i++) {
            Vec3d end = from.add(vec2);
            BlockHitResult raycast = mc.world.raycast(new RaycastContext(from, end, ShapeType.COLLIDER, FluidHandling.NONE, ShapeContext.absent()));
            boolean flag = raycast.getType() != Type.MISS;
            Vec3d to = flag ? raycast.getPos() : end;
            Box tick = entityPredictor.tick(playerListEntry + i);
            double max = Math.max(0.0F, Math.min(0.3F, (i - 2) / 20.0F));
            if (tick.raycast(from, to).isPresent() || max > 0.0 && tick.expand(max).raycast(from, to).isPresent()) {
                return i;
            }

            if (flag) {
                return -1;
            }

            vec2 = vec2.multiply(isIn ? pullProgress.waterDrag() : 0.99F).subtract(0.0, 0.05, 0.0);
            isIn = mc.world.getFluidState(BlockPos.ofFloored(end)).isIn(FluidTags.WATER);
            from = end;
            if (end.y < tick.minY - 4.0 && vec2.y < 0.0) {
                return -1;
            }

            double value11 = computeValue3(origin, tick.getCenter()) + tick.getLengthX() + 2.0;
            if (computeValue3(origin, end) > value11) {
                return -1;
            }
        }

        return -1;
    }

    private static double computeValue3(Vec3d origin, Vec3d end) {
        double dx = end.x - origin.x;
        double dz = end.z - origin.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    public static final class EntityPredictor {
        private final List<Box> boxes = new ArrayList<>();
        private final MovementSimulator movementSimulator;
        private final Vec3d vec;

        public EntityPredictor(LivingEntity entity) {
            Vec3d pos = entity.getTrackedPosition().getPos();
            if (entity instanceof PlayerEntity var3) {
                this.movementSimulator = MovementSimulator.getPos(
                    var3, MovementSimulator.SimulatedInput.computeSimulatedInput(var3)
                );
                this.vec = Vec3d.ZERO;
                this.boxes.add(this.movementSimulator.boxAt);
            } else {
                this.movementSimulator = null;
                Vec3d vec2 = entity.getEntityPos().subtract(entity.lastX, entity.lastY, entity.lastZ);
                this.vec = entity.isOnGround() ? new Vec3d(vec2.x, 0.0, vec2.z) : vec2;
                this.boxes.add(entity.getBoundingBox().offset(pos.subtract(entity.getEntityPos())));
            }
        }

        public Box tick(int value9) {
            int value10 = MathHelper.clamp(value9, 0, 200);

            while (this.boxes.size() <= value10) {
                if (this.movementSimulator != null) {
                    this.movementSimulator.tick();
                    this.boxes.add(this.movementSimulator.boxAt);
                } else {
                    this.boxes.add(this.boxes.getLast().offset(this.vec));
                }
            }

            return this.boxes.get(value10);
        }
    }

    private record Trajectory(double pitch, double yaw, double ticks) {
    }

    public record LaunchParams(Vec3d origin, double speed, Vec3d inherited, double waterDrag) {
    }

    private static final class Bounds {
        private final double speed;
        private final double value;
        private final double value2;
        private final double value3;
        private final double value4;
        private final double value5;
        private final double value6;
        private final double value7;
        private final double value8;

        private Bounds(ProjectileSimulator.LaunchParams launchParams, double value9, double value10, double value11) {
            this.speed = launchParams.speed();
            this.value = value9;
            this.value2 = value10;
            this.value3 = value11;
            Vec3d inherited = launchParams.inherited();
            this.value4 = inherited.x * value9 + inherited.z * value10;
            this.value5 = inherited.x - this.value4 * value9;
            this.value6 = inherited.z - this.value4 * value10;
            this.value7 = Math.sqrt(this.value5 * this.value5 + this.value6 * this.value6);
            this.value8 = inherited.y;
        }

        private double computeValue5(double value12) {
            double value13 = value12 * value12 - this.value7 * this.value7;
            return value13 <= 0.0 ? Double.NaN : Math.sqrt(value13) + this.value4;
        }

        private double computeValue6(double angdeg) {
            double value14 = Math.toRadians(angdeg);
            double value15 = this.computeValue5(this.speed * Math.cos(value14));
            if (!(value15 > 1.0E-9)) {
                return Double.NaN;
            } else {
                double value16 = this.computeValue7(value15);
                if (Double.isNaN(value16)) {
                    return Double.NaN;
                } else {
                    int value17 = (int)value16;
                    double value18 = -this.speed * Math.sin(value14) + this.value8;
                    double value19 = ProjectileSimulator.computeValue2((double)value17);
                    double value20 = ProjectileSimulator.computeValue2((double)(value17 + 1));
                    double value21 = (this.value3 / value15 - value19) / (value20 - value19);
                    double value22 = value18 * value19 - 0.05 * (value17 - value19) / 0.00999999F;
                    double value23 = value18 * value20 - 0.05 * (value17 + 1 - value20) / 0.00999999F;
                    return value22 + (value23 - value22) * value21;
                }
            }
        }

        private double computeValue7(double value24) {
            double value25 = this.value3 * 0.00999999F / value24;
            if (value25 >= 1.0) {
                return Double.NaN;
            } else {
                double value26 = Math.log(1.0 - value25) / Math.log(0.99F);
                return value26 > 120.0 ? Double.NaN : value26;
            }
        }

        private ProjectileSimulator.Trajectory computeTrajectory(double angdeg2) {
            double value27 = Math.toRadians(angdeg2);
            double value28 = this.speed * Math.cos(value27);
            double value29 = Math.sqrt(Math.max(value28 * value28 - this.value7 * this.value7, 0.0));
            double value30 = (value29 * this.value - this.value5) / value28;
            double x = (value29 * this.value2 - this.value6) / value28;
            double value31 = Math.toDegrees(Math.atan2(-value30, x));
            return new ProjectileSimulator.Trajectory(angdeg2, value31, this.computeValue7(value29 + this.value4));
        }
    }

    public record Solution(RotationAngle rotation, int ticks) {
    }

    private record SimState(Vec3d pos, Vec3d movement, boolean onGround, float eyeHeight) {
    }

    public static final class EyePredictor {
        private final List<ProjectileSimulator.SimState> simStates = new ArrayList<>();
        private MovementSimulator entityPos;

        public EyePredictor() {
            Vec3d entityPos2 = MinecraftAccess.mc.player.getEntityPos();
            Vec3d vec2 = entityPos2.subtract(
                MinecraftAccess.mc.player.lastX, MinecraftAccess.mc.player.lastY, MinecraftAccess.mc.player.lastZ
            );
            this.simStates
                .add(
                    new ProjectileSimulator.SimState(
                        entityPos2, vec2, MinecraftAccess.mc.player.isOnGround(), MinecraftAccess.mc.player.getStandingEyeHeight()
                    )
                );
        }

        private ProjectileSimulator.SimState movement(int value9) {
            int value10 = MathHelper.clamp(value9, 0, 200);

            while (this.simStates.size() <= value10) {
                ProjectileSimulator.SimState simState = this.simStates.getLast();
                if (MinecraftAccess.mc.player.hasVehicle()) {
                    this.simStates.add(new ProjectileSimulator.SimState(simState.pos().add(simState.movement()), simState.movement(), false, simState.eyeHeight()));
                } else {
                    if (this.entityPos == null) {
                        this.entityPos = MovementSimulator.getEntityPos(
                            MovementSimulator.SimulatedInput.createSimulatedInput(MinecraftAccess.mc.player.input.playerInput)
                        );
                    }

                    this.entityPos.tick();
                    this.simStates
                        .add(
                            new ProjectileSimulator.SimState(
                                this.entityPos.vec2,
                                this.entityPos.vec2.subtract(simState.pos()),
                                this.entityPos.flag4,
                                MinecraftAccess.mc.player.getEyeHeight(this.entityPos.entityPose)
                            )
                        );
                }
            }

            return this.simStates.get(value10);
        }

        public Vec3d computeVec(int value11) {
            ProjectileSimulator.SimState movement = this.movement(value11);
            return movement.pos().add(0.0, movement.eyeHeight() - 0.1F, 0.0);
        }

        public ProjectileSimulator.LaunchParams computeLaunchParams(int value12, double value13, double value14, boolean isEnabled) {
            ProjectileSimulator.SimState movement2 = this.movement(value12);
            Vec3d vec3 = isEnabled && !MinecraftAccess.mc.player.hasVehicle()
                ? new Vec3d(movement2.movement().x, movement2.onGround() ? 0.0 : movement2.movement().y, movement2.movement().z)
                : Vec3d.ZERO;
            return new ProjectileSimulator.LaunchParams(this.computeVec(value12), value13, vec3, value14);
        }
    }
}
