package realclient.module.impl.combat;

import java.util.LinkedHashMap;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.SlabBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.RaycastContext;

/**
 * Port of Dimasik's PendingPredictionState + PendingPredictionEntry face sampling,
 * adapted to Yarn and to RealClient's lack of a BlockStatePredictionHandler mixin:
 * {@code isPosValid(pos)} (source: "pos is pending prediction") is replaced by a
 * locally tracked set of positions we have just placed into and not yet seen the
 * server confirm ({@link #markPending} / {@link #clearPending}). Mojmap's
 * VoxelShape.clip is replaced by an outline world raycast (as in AnchorAura).
 */
@Environment(EnvType.CLIENT)
public final class PendingPredictionState {
    private static final MinecraftClient mc = MinecraftClient.getInstance();

    private static final double[][] DOUBLES_ARRAY = new double[][]{{0.21, 0.21}, {0.79, 0.21}, {0.21, 0.79}, {0.79, 0.79}};
    private static final double[][] DOUBLES_ARRAY_VALUE = new double[][]{{0.21, 0.5}, {0.79, 0.5}, {0.5, 0.21}, {0.5, 0.79}};
    private static final Direction[] DIRECTIONS = new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
    private static final double[][] FACE_POINTS = new double[][]{{0.5, 0.5}, {0.25, 0.5}, {0.75, 0.5}, {0.5, 0.25}, {0.5, 0.75}};

    private static final LinkedHashMap<BlockPos, Integer> PENDING = new LinkedHashMap<>();

    private PendingPredictionState() {
    }

    public static void markPending(BlockPos pos, int ticks) {
        if (pos != null) {
            PENDING.put(pos.toImmutable(), ticks);
        }
    }

    public static void clearPending(BlockPos pos) {
        if (pos != null) {
            PENDING.remove(pos.toImmutable());
        }
    }

    public static void clearAllPending() {
        PENDING.clear();
    }

    public static boolean isPosValid(BlockPos pos) {
        return pos != null && PENDING.containsKey(pos.toImmutable());
    }

    public static void tickPending() {
        PENDING.values().removeIf(t -> --t <= 0);
    }

    public static double measure(double value) {
        return mc.player == null ? 0.0 : Math.max(0.0, Math.min(value, mc.player.getBlockInteractionRange()));
    }

    public static int interpolate() {
        if (mc.player != null && mc.getNetworkHandler() != null) {
            var playerInfo = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            int count = playerInfo == null ? 0 : Math.max(0, playerInfo.getLatency());
            return MathHelper.clamp(12 + (count + 49) / 50 * 2, 12, 60);
        }
        return 20;
    }

    public static boolean isInteractive(BlockPos pos) {
        if (mc.player != null && mc.player.isSneaking()) {
            return false;
        }
        BlockState state = mc.world.getBlockState(pos);
        var block = state.getBlock();
        return state.createScreenHandlerFactory(mc.world, pos) != null
                || block instanceof net.minecraft.block.DoorBlock
                || block instanceof net.minecraft.block.TrapdoorBlock
                || block instanceof net.minecraft.block.FenceGateBlock
                || block instanceof net.minecraft.block.ButtonBlock
                || block instanceof net.minecraft.block.BedBlock
                || block instanceof net.minecraft.block.LeverBlock
                || block instanceof net.minecraft.block.CakeBlock
                || block instanceof net.minecraft.block.NoteBlock
                || block instanceof net.minecraft.block.RespawnAnchorBlock
                || state.isOf(Blocks.ENDER_CHEST)
                || state.isOf(Blocks.JUKEBOX)
                || NoInteractBlockCheck.isBlocked(block);
    }

    private static BlockHitResult raycastBlock(Vec3d from, Vec3d to) {
        return mc.world.raycast(new RaycastContext(from, to,
                RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, mc.player));
    }

    public static NeighborEntry faceHit(VoxelShape voxelShape, BlockPos pos, Direction direction, Vec3d vec, double value) {
        return faceHit(voxelShape, pos, direction, vec, value, Double.NEGATIVE_INFINITY);
    }

    public static NeighborEntry faceHit(VoxelShape voxelShape, BlockPos pos, Direction direction, Vec3d vec, double value, double minYExclusive) {
        if (voxelShape.isEmpty()) {
            return null;
        }
        Box box = voxelShape.getBoundingBox().offset(pos);
        if (box.contains(vec)) {
            Vec3d back = vec.add(-direction.getVector().getX() * 0.1, -direction.getVector().getY() * 0.1, -direction.getVector().getZ() * 0.1);
            BlockHitResult hit = raycastBlock(vec, back);
            if (hit != null
                    && hit.getType() == HitResult.Type.BLOCK
                    && hit.isInsideBlock()
                    && hit.getSide() == direction
                    && hit.getPos().y > minYExclusive
                    && vec.squaredDistanceTo(hit.getPos()) <= value * value) {
                return new NeighborEntry(pos.toImmutable(), direction, hit.getPos(), true);
            }
        }
        boolean onFace = switch (direction) {
            case UP -> vec.y >= box.maxY - 1.0E-7;
            case DOWN -> vec.y <= box.minY + 1.0E-7;
            case EAST -> vec.x >= box.maxX - 1.0E-7;
            case WEST -> vec.x <= box.minX + 1.0E-7;
            case SOUTH -> vec.z >= box.maxZ - 1.0E-7;
            case NORTH -> vec.z <= box.minZ + 1.0E-7;
        };
        if (!box.contains(vec) && !onFace) {
            return null;
        }
        for (Box otherBox : voxelShape.getBoundingBoxes()) {
            Box nextBox = otherBox.offset(pos);
            for (double[] doubles : FACE_POINTS) {
                Vec3d point = facePoint(nextBox, direction, doubles[0], doubles[1]);
                Vec3d diff = point.subtract(vec);
                if (!(point.y <= minYExclusive) && !(diff.lengthSquared() < 1.0E-10) && !(diff.lengthSquared() > value * value)) {
                    BlockHitResult hit = raycastBlock(vec, point.add(diff.normalize().multiply(0.001)));
                    if (hit != null
                            && hit.getType() == HitResult.Type.BLOCK
                            && hit.getBlockPos().equals(pos)
                            && hit.getSide() == direction
                            && !(vec.squaredDistanceTo(hit.getPos()) > value * value)
                            && (hit.isInsideBlock() || !(hit.getPos().squaredDistanceTo(point) > 1.0E-6))) {
                        return new NeighborEntry(pos.toImmutable(), direction, hit.getPos(), hit.isInsideBlock());
                    }
                }
            }
        }
        return null;
    }

    private static Vec3d facePoint(Box box, Direction direction, double u, double v) {
        return switch (direction) {
            case UP -> new Vec3d(MathHelper.lerp(u, box.minX, box.maxX), box.maxY, MathHelper.lerp(v, box.minZ, box.maxZ));
            case DOWN -> new Vec3d(MathHelper.lerp(u, box.minX, box.maxX), box.minY, MathHelper.lerp(v, box.minZ, box.maxZ));
            case EAST -> new Vec3d(box.maxX, MathHelper.lerp(v, box.minY, box.maxY), MathHelper.lerp(u, box.minZ, box.maxZ));
            case WEST -> new Vec3d(box.minX, MathHelper.lerp(v, box.minY, box.maxY), MathHelper.lerp(u, box.minZ, box.maxZ));
            case SOUTH -> new Vec3d(MathHelper.lerp(u, box.minX, box.maxX), MathHelper.lerp(v, box.minY, box.maxY), box.maxZ);
            case NORTH -> new Vec3d(MathHelper.lerp(u, box.minX, box.maxX), MathHelper.lerp(v, box.minY, box.maxY), box.minZ);
        };
    }

    private static NeighborEntry computeSampled(
            BlockPos pos, VoxelShape voxelShape, Box box, Direction direction, Vec3d vec,
            double value, Vec3d preferred, boolean requireWorldHit, boolean active, double[][] samples) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        double delta = value * value;
        NeighborEntry best = null;
        int count = 0;
        NeighborEntry fallback = null;
        int fallbackCount = 0;
        for (double[] doubles : samples) {
            if (!active || !(doubles[1] < 0.5)) {
                double u = MathHelper.clamp(doubles[0] + rnd.nextDouble(-0.065, 0.065), 0.14, 0.86);
                double v = MathHelper.clamp(doubles[1] + rnd.nextDouble(-0.065, 0.065), 0.14, 0.86);
                Vec3d point = facePoint(box, direction, u, v);
                if (!(vec.squaredDistanceTo(point) > delta)) {
                    BlockHitResult hit = raycastBlock(vec, point);
                    if (hit != null && hit.getType() == HitResult.Type.BLOCK && hit.getSide() == direction) {
                        Vec3d hitPos = hit.getPos();
                        if (!(vec.squaredDistanceTo(hitPos) > delta)) {
                            if (requireWorldHit) {
                                BlockHitResult worldHit = raycastBlock(vec, point.add(point.subtract(vec).normalize().multiply(0.001)));
                                if (worldHit == null || worldHit.getType() != HitResult.Type.BLOCK || !worldHit.getBlockPos().equals(pos)) {
                                    continue;
                                }
                            }
                            NeighborEntry entry = new NeighborEntry(pos.toImmutable(), direction, hitPos, hit.isInsideBlock());
                            boolean preferredOk = preferred == null
                                    || hitPos.subtract(pos.getX(), pos.getY(), pos.getZ()).squaredDistanceTo(preferred) >= 0.07840000000000001;
                            if (preferredOk) {
                                if (rnd.nextInt(++count) == 0) {
                                    best = entry;
                                }
                            } else if (rnd.nextInt(++fallbackCount) == 0) {
                                fallback = entry;
                            }
                        }
                    }
                }
            }
        }
        return best != null ? best : fallback;
    }

    private static NeighborEntry computeSampledDir(
            BlockPos pos, VoxelShape voxelShape, Direction direction, Vec3d vec,
            double value, Vec3d preferred, boolean requireWorldHit, boolean active) {
        Box box = voxelShape.getBoundingBox().offset(pos);
        if (!isBoxValid(box, direction, vec)) {
            return null;
        }
        NeighborEntry entry = computeSampled(pos, voxelShape, box, direction, vec, value, preferred, requireWorldHit, active, DOUBLES_ARRAY);
        return entry == null && !active
                ? computeSampled(pos, voxelShape, box, direction, vec, value, preferred, requireWorldHit, false, DOUBLES_ARRAY_VALUE)
                : entry;
    }

    private static NeighborEntry computeSampledAll(
            BlockPos pos, VoxelShape voxelShape, Vec3d vec, double value, Vec3d preferred, boolean requireWorldHit, boolean active) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        NeighborEntry best = null;
        int count = 0;
        for (Direction direction : DIRECTIONS) {
            NeighborEntry entry = computeSampledDir(pos, voxelShape, direction, vec, value, preferred, requireWorldHit, active);
            if (entry != null && rnd.nextInt(++count) == 0) {
                best = entry;
            }
        }
        return best;
    }

    private static NeighborEntry computeSampledAllDirs(
            BlockPos pos, VoxelShape voxelShape, Vec3d vec, double value, Vec3d preferred, boolean requireWorldHit) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        NeighborEntry best = null;
        int count = 0;
        for (Direction direction : Direction.values()) {
            NeighborEntry entry = computeSampledDir(pos, voxelShape, direction, vec, value, preferred, requireWorldHit, false);
            if (entry != null && rnd.nextInt(++count) == 0) {
                best = entry;
            }
        }
        return best;
    }

    private static boolean isBoxValid(Box box, Direction direction, Vec3d vec) {
        return switch (direction) {
            case UP -> vec.y >= box.maxY;
            case DOWN -> vec.y <= box.minY;
            case EAST -> vec.x >= box.maxX;
            case WEST -> vec.x <= box.minX;
            case SOUTH -> vec.z >= box.maxZ;
            case NORTH -> vec.z <= box.minZ;
        };
    }

    private static NeighborEntry scanFace(BlockPos pos, Direction direction, Vec3d vec, double value, boolean flag) {
        return !flag && isPosValid(pos) ? null
                : faceHit(mc.world.getBlockState(pos).getOutlineShape(mc.world, pos), pos, direction, vec, value);
    }

    public static NeighborEntry calculatePos(BlockPos pos, Vec3d vec, double value, boolean flag) {
        if (mc.world != null && mc.player != null) {
            NeighborEntry best = null;
            double delta = Double.MAX_VALUE;
            for (Direction direction : Direction.values()) {
                NeighborEntry entry = scanFace(pos, direction, vec, measure(value), flag);
                if (entry != null && vec.squaredDistanceTo(entry.hitVec()) < delta) {
                    best = entry;
                    delta = vec.squaredDistanceTo(entry.hitVec());
                }
            }
            return best;
        }
        return null;
    }

    /** Source PendingPredictionState.scan: interactive/menu-provider check (sneaking bypasses). */
    public static boolean scan(BlockPos pos) {
        return mc.world != null && mc.player != null && isInteractive(pos);
    }

    public static NeighborEntry pickNeighborEntry(BlockPos pos, Vec3d vec, double value) {
        return calculatePos(pos, vec, value, false);
    }

    /** Crystal base check (was CandidatesState.scan): obsidian or bedrock. */
    private static boolean isCrystalBase(BlockPos pos) {
        return mc.world != null && (mc.world.getBlockState(pos).isOf(Blocks.OBSIDIAN)
                || mc.world.getBlockState(pos).isOf(Blocks.BEDROCK));
    }

    public static NeighborEntry gatherNeighborEntry(BlockPos pos, Vec3d vec, double value, boolean flag) {
        if (!isCrystalBase(pos)) {
            return null;
        }
        NeighborEntry entry = scanFace(pos, Direction.UP, vec, measure(value), flag);
        return entry != null ? entry : calculatePos(pos, vec, value, flag);
    }

    public static NeighborEntry buildNeighborEntry(BlockPos pos, Vec3d vec, double value) {
        return gatherNeighborEntry(pos, vec, value, false);
    }

    public static NeighborEntry computeNeighborEntry(BlockPos pos, Vec3d vec, double value, boolean flag, Vec3d preferred) {
        if (mc.world == null || mc.player == null || !isCrystalBase(pos)) {
            return null;
        }
        if (!flag && isPosValid(pos)) {
            return null;
        }
        double delta = measure(value);
        if (delta <= 0.0) {
            return null;
        }
        VoxelShape voxelShape = mc.world.getBlockState(pos).getOutlineShape(mc.world, pos);
        if (voxelShape.isEmpty()) {
            return null;
        }
        boolean active = vec.y >= pos.getY() + 1.12;
        if (active) {
            NeighborEntry entry = computeSampledDir(pos, voxelShape, Direction.UP, vec, delta, preferred, true, false);
            if (entry != null) {
                return entry;
            }
            entry = computeSampledAll(pos, voxelShape, vec, delta, preferred, true, true);
            if (entry != null) {
                return entry;
            }
            entry = computeSampledDir(pos, voxelShape, Direction.UP, vec, delta, preferred, false, false);
            if (entry != null) {
                return entry;
            }
        } else {
            NeighborEntry entry = computeSampledAll(pos, voxelShape, vec, delta, preferred, true, true);
            if (entry != null) {
                return entry;
            }
            entry = computeSampledDir(pos, voxelShape, Direction.UP, vec, delta, preferred, true, false);
            if (entry != null) {
                return entry;
            }
        }
        NeighborEntry entry = computeSampledAllDirs(pos, voxelShape, vec, delta, preferred, false);
        return entry != null ? entry : gatherNeighborEntry(pos, vec, value, flag);
    }

    private static NeighborEntry selectNeighborEntry(BlockPos pos, Vec3d vec, double value, ItemStack stack, boolean flag, boolean active) {
        if (mc.world != null && mc.player != null && stack != null && !stack.isEmpty()) {
            if (!mc.world.getBlockState(pos).isReplaceable()) {
                return null;
            }
            NeighborEntry best = null;
            double delta = Double.MAX_VALUE;
            boolean enabled = stack.isOf(Items.COBWEB);
            for (Direction direction : Direction.values()) {
                BlockPos otherPos = pos.offset(direction.getOpposite());
                BlockState state = mc.world.getBlockState(otherPos);
                boolean valid = stack.isOf(Items.STRING) && state.isOf(Blocks.TRIPWIRE);
                if (!state.isAir() && (!state.isReplaceable() || valid) && (enabled || !state.isOf(Blocks.COBWEB)) && !isInteractive(otherPos)) {
                    NeighborEntry entry = active && direction.getAxis().isHorizontal()
                            ? faceHit(state.getOutlineShape(mc.world, otherPos), otherPos, direction, vec, measure(value), pos.getY() + 0.50001)
                            : scanFace(otherPos, direction, vec, measure(value), flag);
                    if ((flag || !isPosValid(otherPos))
                            && entry != null
                            && isValidPos(pos, entry, stack)
                            && (!active || isNeighborEntryValid(entry, stack))
                            && vec.squaredDistanceTo(entry.hitVec()) < delta) {
                        best = entry;
                        delta = vec.squaredDistanceTo(entry.hitVec());
                    }
                }
            }
            return best;
        }
        return null;
    }

    public static NeighborEntry loadNeighborEntry(BlockPos pos, Vec3d vec, double value, ItemStack stack, boolean flag) {
        return selectNeighborEntry(pos, vec, value, stack, flag, false);
    }

    public static NeighborEntry collectNeighborEntry(BlockPos pos, Vec3d vec, double value, ItemStack stack) {
        return loadNeighborEntry(pos, vec, value, stack, false);
    }

    public static NeighborEntry computeNeighborEntry(BlockPos pos, Vec3d vec, double value, ItemStack stack) {
        return selectNeighborEntry(pos, vec, value, stack, false, true);
    }

    public static NeighborEntry createNeighborEntry(BlockPos pos, Vec3d vec, double value, boolean flag) {
        return collectNeighborEntry(pos, vec, value, (flag ? Items.COBWEB : Items.OBSIDIAN).getDefaultStack());
    }

    public static NeighborEntry calculate(BlockPos pos, Vec3d vec, double value, ItemStack stack, boolean flag) {
        if (mc.world != null && mc.player != null && stack != null && !stack.isEmpty()) {
            if (!mc.world.getBlockState(pos).isReplaceable()) {
                return null;
            }
            NeighborEntry best = null;
            double delta = Double.MAX_VALUE;
            boolean active = stack.isOf(Items.COBWEB);
            for (Direction direction : Direction.values()) {
                BlockPos otherPos = pos.offset(direction.getOpposite());
                BlockState state = mc.world.getBlockState(otherPos);
                if (!state.isReplaceable() && !state.isAir() && (active || !state.isOf(Blocks.COBWEB)) && !isInteractive(otherPos)) {
                    NeighborEntry entry = scanFace(otherPos, direction, vec, measure(value), flag);
                    if (entry != null && isVecValid(vec, otherPos, entry.hitVec()) && isValidPos(pos, entry, stack)) {
                        double dist = vec.squaredDistanceTo(entry.hitVec());
                        if (dist < delta) {
                            best = entry;
                            delta = dist;
                        }
                    }
                }
            }
            return best;
        }
        return null;
    }

    public static NeighborEntry findNeighborEntry(NeighborEntry neighborEntry, Vec3d vec, double value, boolean flag) {
        return neighborEntry != null && mc.world != null && mc.player != null
                ? scanFace(neighborEntry.neighbor(), neighborEntry.side(), vec, measure(value), flag)
                : null;
    }

    public static NeighborEntry computeNeighborEntry(NeighborEntry neighborEntry, Vec3d vec, double value) {
        return findNeighborEntry(neighborEntry, vec, value, false);
    }

    public static NeighborEntry calculateNeighborEntry(NeighborEntry neighborEntry, Vec3d vec, double value, boolean flag) {
        if (neighborEntry != null && mc.world != null && mc.player != null) {
            BlockPos pos = neighborEntry.neighbor();
            if (!flag && isPosValid(pos)) {
                return null;
            }
            double delta = measure(value);
            if (!(delta <= 0.0) && !(vec.squaredDistanceTo(neighborEntry.hitVec()) > delta * delta)) {
                VoxelShape voxelShape = mc.world.getBlockState(pos).getOutlineShape(mc.world, pos);
                if (!voxelShape.isEmpty() && isBoxValid(voxelShape.getBoundingBox().offset(pos), neighborEntry.side(), vec)) {
                    BlockHitResult hit = raycastBlock(vec, neighborEntry.hitVec());
                    if (hit != null && hit.getType() == HitResult.Type.BLOCK && hit.getSide() == neighborEntry.side()) {
                        return vec.squaredDistanceTo(hit.getPos()) <= delta * delta ? neighborEntry : null;
                    }
                }
            }
        }
        return null;
    }

    public static NeighborEntry lookupNeighborEntry(BlockPos pos, Vec3d vec, double value, ItemStack stack, boolean flag, Vec3d preferred) {
        if (mc.world != null && mc.player != null && stack != null && !stack.isEmpty()) {
            if (!mc.world.getBlockState(pos).isReplaceable()) {
                return null;
            }
            double delta = measure(value);
            if (delta <= 0.0) {
                return null;
            }
            boolean active = stack.isOf(Items.COBWEB);
            NeighborEntry best = null;
            double alpha = Double.MAX_VALUE;
            NeighborEntry fallback = null;
            double scale = Double.MAX_VALUE;
            for (Direction direction : Direction.values()) {
                BlockPos otherPos = pos.offset(direction.getOpposite());
                BlockState state = mc.world.getBlockState(otherPos);
                boolean enabled = stack.isOf(Items.STRING) && state.isOf(Blocks.TRIPWIRE);
                if (!state.isAir() && (!state.isReplaceable() || enabled) && (active || !state.isOf(Blocks.COBWEB)) && !isInteractive(otherPos) && (flag || !isPosValid(otherPos))) {
                    VoxelShape voxelShape = state.getOutlineShape(mc.world, otherPos);
                    if (!voxelShape.isEmpty()) {
                        NeighborEntry strict = computeSampledDir(otherPos, voxelShape, direction, vec, delta, preferred, true, false);
                        if (strict != null && isValidPos(pos, strict, stack)) {
                            double offset = vec.squaredDistanceTo(strict.hitVec());
                            if (offset < alpha) {
                                best = strict;
                                alpha = offset;
                            }
                        } else if (best == null) {
                            NeighborEntry loose = computeSampledDir(otherPos, voxelShape, direction, vec, delta, preferred, false, false);
                            if (loose != null && isValidPos(pos, loose, stack)) {
                                double factor = vec.squaredDistanceTo(loose.hitVec());
                                if (factor < scale) {
                                    fallback = loose;
                                    scale = factor;
                                }
                            }
                        }
                    }
                }
            }
            if (best != null) {
                return best;
            }
            return fallback != null ? fallback : loadNeighborEntry(pos, vec, value, stack, flag);
        }
        return null;
    }

    public static boolean isVecValid(Vec3d vec, BlockPos pos, Vec3d target) {
        if (mc.world != null && mc.player != null) {
            BlockHitResult hit = raycastBlock(vec, target);
            return hit != null && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos);
        }
        return false;
    }

    public static boolean isValidPos(BlockPos pos, NeighborEntry neighborEntry, ItemStack stack) {
        return neighborEntry != null && isValidPos(pos, neighborEntry.toHitResult(), stack);
    }

    public static boolean isValidPos(BlockPos pos, BlockHitResult hit, ItemStack stack) {
        if (hit != null && mc.player != null && mc.world != null && !stack.isEmpty()) {
            ItemPlacementContext context = new ItemPlacementContext(mc.player, Hand.MAIN_HAND, stack, hit);
            if (stack.isOf(Items.SCAFFOLDING) && stack.getItem() instanceof BlockItem blockItem) {
                context = blockItem.getPlacementContext(context);
                if (context == null) {
                    return false;
                }
            }
            return context.getBlockPos().equals(pos) && context.canPlace();
        }
        return false;
    }

    public static boolean isNeighborEntryValid(NeighborEntry neighborEntry, ItemStack stack) {
        if (neighborEntry != null && stack.getItem() instanceof BlockItem blockItem && blockItem.getBlock() instanceof SlabBlock slabBlock) {
            ItemPlacementContext context = new ItemPlacementContext(mc.player, Hand.MAIN_HAND, stack, neighborEntry.toHitResult());
            BlockState state = slabBlock.getPlacementState(context);
            return state != null && state.get(SlabBlock.TYPE) == net.minecraft.block.enums.SlabType.TOP;
        }
        return false;
    }

    private static boolean isValidNeighborEntry(NeighborEntry neighborEntry, BlockHitResult hit) {
        return hit != null && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(neighborEntry.neighbor()) && hit.getSide() == neighborEntry.side();
    }

    public static BlockHitResult computeHit(NeighborEntry neighborEntry, double value, Vec3d eye, float yaw, float pitch) {
        if (neighborEntry == null || mc.player == null || mc.world == null) {
            return null;
        }
        if (isPosValid(neighborEntry.neighbor())) {
            return null;
        }
        double delta = measure(value);
        if (delta <= 0.0) {
            return null;
        }
        Vec3d dir = Vec3d.fromPolar(pitch, yaw);
        BlockHitResult hit = raycastBlock(eye, eye.add(dir.multiply(delta)));
        return isValidNeighborEntry(neighborEntry, hit) && eye.squaredDistanceTo(hit.getPos()) <= delta * delta ? hit : null;
    }

    public static boolean canPlace(BlockPos pos, BlockHitResult hit, ItemStack stack) {
        return isValidPos(pos, hit, stack);
    }

    public static ActionResult useItemOn(BlockHitResult hit) {
        return mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
    }
}
