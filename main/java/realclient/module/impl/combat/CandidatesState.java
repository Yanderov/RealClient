package realclient.module.impl.combat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/** Dimasik CandidatesState port (verbatim logic, Yarn types). */
public final class CandidatesState {
    private static final net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
    public static boolean enabled;
    public static String text = "";

    @Nullable
    public static CrystalAuraPosTarget tickCrystalAuraPosTarget(
        List<CrystalAuraPlayerEntry> list,
        Vec3d vec,
        float value,
        float delta,
        float alpha,
        float scale,
        boolean flag,
        boolean active,
        float offset,
        List<PlayerEntity> playerList,
        @Nullable BlockPos pos,
        float factor,
        @Nullable BlockPos otherPos,
        Collection<BlockPos> collection,
        boolean valid
    ) {
        if (mc.world != null && mc.player != null && !list.isEmpty()) {
            Collection<BlockPos> otherCollection = collection == null ? List.of() : collection;
            HashMap<BlockPos, BaseEntry> map = new HashMap<>();
            DamageTrackerView.clear();
            try {
                for (CrystalAuraPlayerEntry crystalAuraPlayerEntry : list) {
                    BlockPos nextPos = BlockPos.ofFloored(crystalAuraPlayerEntry.center());
                    for (int i = -3; i <= 3; i++) {
                        for (int j = -3; j <= 3; j++) {
                            for (int k = -4; k <= 1; k++) {
                                BlockPos prevPos = nextPos.add(i, k, j);
                                if (!map.containsKey(prevPos) && !otherCollection.contains(prevPos)) {
                                    BaseEntry baseEntry = computeBaseEntry(
                                        prevPos, nextPos, crystalAuraPlayerEntry.player(), vec, value, delta, flag, active, pos, factor, otherPos, otherCollection, valid
                                    );
                                    if (baseEntry != null) {
                                        map.put(prevPos, baseEntry);
                                    }
                                }
                            }
                        }
                    }
                }
                ArrayList<BaseEntry> otherList = new ArrayList<>(map.values());
                otherList.sort(
                    Comparator.<BaseEntry, CandidatesEntry.BlockTarget>comparing(otherBaseEntry -> otherBaseEntry.cost())
                        .thenComparingLong(nextBaseEntry -> nextBaseEntry.base().asLong())
                );
                CrystalAuraPosTarget crystalAuraPosTarget = null;
                CandidatesEntry.BlockTarget blockTarget = null;
                int count = 0;
                for (BaseEntry prevBaseEntry : otherList) {
                    if (count++ >= 150 || blockTarget != null && blockTarget.blocks() == 0 && !prevBaseEntry.digs().isEmpty()) {
                        break;
                    }
                    ActionEntry actionEntry = tickActionEntry(prevBaseEntry, list, playerList, alpha, scale, offset);
                    if (actionEntry != null) {
                        CandidatesEntry.BlockTarget otherBlockTarget = new CandidatesEntry.BlockTarget(
                            prevBaseEntry.digs().size(), prevBaseEntry.cost().ticks(), prevBaseEntry.cost().current(), prevBaseEntry.cost().preferred(), actionEntry.score()
                        );
                        if (blockTarget == null || otherBlockTarget.compareTo(blockTarget) < 0) {
                            blockTarget = otherBlockTarget;
                            crystalAuraPosTarget = actionEntry.action();
                        }
                    }
                }
                text = "candidates="
                    + otherList.size()
                    + " checked="
                    + Math.min(count, 150)
                    + " best="
                    + (crystalAuraPosTarget == null ? "none" : crystalAuraPosTarget.pos().toShortString() + " dig=" + crystalAuraPosTarget.digPos() + " ticks=" + blockTarget.ticks());
                return crystalAuraPosTarget;
            } finally {
                DamageTrackerView.update();
            }
        } else {
            return null;
        }
    }

    @Nullable
    public static CrystalAuraPosTarget computeCrystalAuraPosTarget(
        BlockPos pos,
        List<CrystalAuraPlayerEntry> list,
        Vec3d vec,
        float value,
        float delta,
        float alpha,
        float scale,
        boolean flag,
        boolean active,
        float offset,
        List<PlayerEntity> playerList,
        BlockPos otherPos,
        float factor,
        Collection<BlockPos> collection,
        boolean valid
    ) {
        if (pos != null && mc.world != null && mc.player != null && !collection.contains(pos)) {
            DamageTrackerView.clear();
            try {
                for (CrystalAuraPlayerEntry crystalAuraPlayerEntry : list) {
                    BlockPos nextPos = BlockPos.ofFloored(crystalAuraPlayerEntry.center());
                    if (Math.abs(pos.getX() - nextPos.getX()) <= 3
                        && Math.abs(pos.getZ() - nextPos.getZ()) <= 3
                        && pos.getY() >= nextPos.getY() - 4
                        && pos.getY() <= nextPos.getY() + 1) {
                        BaseEntry baseEntry = computeBaseEntry(
                            pos, nextPos, crystalAuraPlayerEntry.player(), vec, value, delta, flag, active, otherPos, factor, pos, collection, valid
                        );
                        if (baseEntry != null) {
                            ActionEntry actionEntry = tickActionEntry(baseEntry, list, playerList, alpha, scale, offset);
                            return actionEntry == null ? null : actionEntry.action();
                        }
                    }
                }
                return null;
            } finally {
                DamageTrackerView.update();
            }
        } else {
            return null;
        }
    }

    public static boolean isValidBlockState(BlockState state) {
        return state != null
            && mc.world != null
            && !state.isAir()
            && state.getFluidState().isEmpty()
            && state.getHardness(mc.world, BlockPos.ORIGIN) >= 0.0F;
    }

    public static double measureVec(Vec3d vec, BlockPos pos) {
        return interpolateVec(vec, new Box(pos));
    }

    @Nullable
    public static NeighborEntry computeNeighborEntry(BlockPos pos, Vec3d vec, float value) {
        return PendingPredictionState.createNeighborEntry(pos, vec, value, false);
    }

    @Nullable
    private static ActionEntry tickActionEntry(
        BaseEntry baseEntry, List<CrystalAuraPlayerEntry> list, List<PlayerEntity> playerList, float value, float delta, float alpha
    ) {
        Vec3d vec = findVec(baseEntry.base());
        Box box = baseEntry.obsidian() ? new Box(baseEntry.base()).contract(1.0E-4) : null;
        float scale = 0.0F;
        for (CrystalAuraPlayerEntry crystalAuraPlayerEntry : list) {
            float offset = DamageTrackerView.measureVec(vec, crystalAuraPlayerEntry.player(), crystalAuraPlayerEntry.box(), box, baseEntry.digs());
            if (!crystalAuraPlayerEntry.box().equals(crystalAuraPlayerEntry.player().getBoundingBox())) {
                offset = Math.min(offset, DamageTrackerView.measureVec(vec, crystalAuraPlayerEntry.player(), crystalAuraPlayerEntry.player().getBoundingBox(), box, baseEntry.digs()));
            }
            scale = Math.max(scale, offset);
        }
        if (scale < delta) {
            return null;
        }
        float factor = DamageTrackerView.measureVec(vec, mc.player, mc.player.getBoundingBox(), box, baseEntry.digs());
        if (!(factor >= alpha) && !(factor > value)) {
            float ratio = calculateVec(vec, playerList, box, baseEntry.digs(), value);
            if (ratio < 0.0F) {
                return null;
            }
            float dist = scale - factor * 2.0F - ratio * 2.0F - (baseEntry.obsidian() ? 3 : 0);
            return new ActionEntry(
                new CrystalAuraPosTarget(
                    baseEntry.base(), vec, baseEntry.obsidian(), baseEntry.digs().isEmpty() ? null : baseEntry.digs().getFirst(), scale, factor, baseEntry.cost().ticks()
                ),
                dist
            );
        } else {
            return null;
        }
    }

    private static float estimateVec(Vec3d vec, List<PlayerEntity> playerList) {
        float value = 0.0F;
        for (PlayerEntity player : playerList) {
            if (player.isAlive()) {
                value = Math.max(value, DamageTrackerView.calculateVec(vec, player));
            }
        }
        return value;
    }

    private static boolean isPlayerValid(PlayerEntity player, BlockPos pos) {
        return mc.world.getBlockState(pos)
            .getCollisionShape(mc.world, pos)
            .getBoundingBoxes().stream()
            .anyMatch(box -> box.offset(pos).intersects(player.getBoundingBox()));
    }

    public static boolean isStateValid(BlockState state) {
        return isStateValid(state, BlockPos.ORIGIN);
    }

    public static boolean isPosValid(BlockPos pos) {
        return mc.player == null
            || mc.world == null
            || mc.player.getBoundingBox().intersects(new Box(pos))
            || !mc.world.isSpaceEmpty(mc.player, new Box(pos));
    }

    public static boolean isPosValid(BlockPos pos, Vec3d vec, float value) {
        return mc.world != null && mc.world.getBlockState(pos).isReplaceable() && !isPosValid(pos) && computeNeighborEntry(pos, vec, value) != null;
    }

    @Nullable
    public static CrystalAuraEntry computeCrystalAuraEntry(List<PlayerEntity> playerList, Vec3d vec, float value, float delta, float alpha, float scale, List<PlayerEntity> otherPlayerList) {
        if (mc.world != null && mc.player != null && !playerList.isEmpty()) {
            CrystalAuraEntry crystalAuraEntry = null;
            float offset = -Float.MAX_VALUE;
            for (Entity entity : mc.world.getEntities()) {
                if (entity instanceof EndCrystalEntity endCrystal && resolveVec(endCrystal, vec, value) != null) {
                    float factor = estimateVec(endCrystal.getEntityPos(), playerList);
                    if (!(factor < alpha)) {
                        float ratio = DamageTrackerView.calculateVec(endCrystal.getEntityPos(), mc.player);
                        if (!(ratio >= scale) && !(ratio > delta)) {
                            float dist = calculateVec(endCrystal.getEntityPos(), otherPlayerList, null, List.of(), delta);
                            if (!(dist < 0.0F)) {
                                float coord = factor - ratio * 2.0F - dist * 2.0F;
                                if (coord > offset) {
                                    offset = coord;
                                    crystalAuraEntry = new CrystalAuraEntry(endCrystal, factor, ratio);
                                }
                            }
                        }
                    }
                }
            }
            return crystalAuraEntry;
        } else {
            return null;
        }
    }

    private static boolean isPosValid(BlockPos pos, List<BlockPos> posList) {
        for (Direction direction : Direction.values()) {
            BlockPos otherPos = pos.offset(direction);
            BlockState state = mc.world.getBlockState(otherPos);
            if (!posList.contains(otherPos) && !state.isReplaceable() && !state.isOf(Blocks.COBWEB) && !state.getOutlineShape(mc.world, otherPos).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static boolean isValidPos(BlockPos pos) {
        return !mc.world.getOtherEntities(null, new Box(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 2, pos.getZ() + 1),
            entity -> entity.isAlive() && !entity.isSpectator())
            .isEmpty();
    }

    public static boolean scan(BlockPos pos) {
        return mc.world != null && (mc.world.getBlockState(pos).isOf(Blocks.OBSIDIAN) || mc.world.getBlockState(pos).isOf(Blocks.BEDROCK));
    }

    private static boolean isStateValid(BlockState state, BlockPos pos) {
        if (isValidBlockState(state) && mc.player != null && !state.isOf(Blocks.COBWEB) && !state.isOf(Blocks.SWEET_BERRY_BUSH)) {
            float value = DamageTrackerView.selectBlockState(state, pos);
            boolean flag = state.isOf(Blocks.OBSIDIAN) || state.isOf(Blocks.CRYING_OBSIDIAN);
            boolean active = !mc.player.isOnGround();
            return value <= 240.0F && CandidatesEntry.isValid(flag, active, flag && active && AutoTrapState.isPlayerValid(mc.player), value);
        } else {
            return false;
        }
    }

    public static double interpolateVec(Vec3d vec, Box box) {
        return vec.squaredDistanceTo(MathHelper.clamp(vec.x, box.minX, box.maxX), MathHelper.clamp(vec.y, box.minY, box.maxY), MathHelper.clamp(vec.z, box.minZ, box.maxZ));
    }

    @Nullable
    public static BlockPos scanPlayer(PlayerEntity player) {
        if (mc.world != null && player != null && player != mc.player && player.isAlive()) {
            BlockPos pos = player.getBlockPos();
            BlockState state = mc.world.getBlockState(pos);
            if (!state.isReplaceable() && isStateValid(state, pos)) {
                return isPlayerValid(player, pos) ? pos.toImmutable() : null;
            } else {
                return null;
            }
        } else {
            return null;
        }
    }

    public static boolean scanPos(BlockPos pos) {
        return scan(pos) && mc.world.getBlockState(pos.up()).isAir() && !isValidPos(pos.up());
    }

    public static boolean isEndCrystalValid(EndCrystalEntity endCrystal, List<PlayerEntity> playerList, float value, float delta, float alpha, List<PlayerEntity> otherPlayerList) {
        if (endCrystal != null && endCrystal.isAlive() && mc.player != null && mc.world != null) {
            if (estimateVec(endCrystal.getEntityPos(), playerList) < delta) {
                return false;
            }
            float scale = DamageTrackerView.calculateVec(endCrystal.getEntityPos(), mc.player);
            return scale < alpha && scale <= value && calculateVec(endCrystal.getEntityPos(), otherPlayerList, null, List.of(), value) >= 0.0F;
        } else {
            return false;
        }
    }

    private CandidatesState() {
    }

    @Nullable
    public static Vec3d resolveVec(EndCrystalEntity endCrystal, Vec3d vec, double value) {
        return endCrystal != null && endCrystal.isAlive() && mc.player != null
            ? CrystalAuraState.interpolateBounds(
                endCrystal.getBoundingBox(), vec, mc.player.getYaw(), mc.player.getPitch(), Math.min(value, mc.player.getEntityInteractionRange())
            )
            : null;
    }

    private static float calculateVec(Vec3d vec, List<PlayerEntity> playerList, Box box, List<BlockPos> posList, float value) {
        float delta = 0.0F;
        if (playerList == null) {
            return delta;
        }
        for (PlayerEntity player : playerList) {
            if (player != mc.player && player.isAlive()) {
                float alpha = DamageTrackerView.measureVec(vec, player, player.getBoundingBox(), box, posList);
                if (alpha > value || alpha > 0.0F && alpha >= player.getHealth() + player.getAbsorptionAmount() - 1.0F) {
                    return -1.0F;
                }
                delta = Math.max(delta, alpha);
            }
        }
        return delta;
    }

    private static BaseEntry computeBaseEntry(
        BlockPos pos,
        BlockPos otherPos,
        PlayerEntity player,
        Vec3d vec,
        float value,
        float delta,
        boolean flag,
        boolean active,
        BlockPos nextPos,
        float alpha,
        BlockPos prevPos,
        Collection<BlockPos> collection,
        boolean valid
    ) {
        BlockPos curPos = pos.up();
        if (measureVec(vec, pos) > value * value) {
            return null;
        }
        Vec3d otherVec = findVec(pos);
        Box box = new Box(otherVec.x - 1.0, otherVec.y, otherVec.z - 1.0, otherVec.x + 1.0, otherVec.y + 2.0, otherVec.z + 1.0);
        if (interpolateVec(vec, box) > delta * delta) {
            return null;
        }
        BlockState state = mc.world.getBlockState(pos);
        BlockState otherState = mc.world.getBlockState(curPos);
        ArrayList<BlockPos> list = new ArrayList<>(2);
        if (!otherState.isAir()) {
            if (!active || !isStateValid(otherState, curPos)) {
                return null;
            }
            list.add(curPos);
        }
        boolean ready = !scan(pos);
        if (ready) {
            if (!flag) {
                return null;
            }
            if (!state.isReplaceable()) {
                if (!active || !isStateValid(state, pos)) {
                    return null;
                }
                list.add(pos);
            }
        }
        BlockPos tmpPos = player.getBlockPos();
        if (active && (isPlayerValid(player, tmpPos) || isPlayerValid(player, tmpPos.up()))) {
            for (BlockPos altPos : list) {
                if (!altPos.equals(tmpPos)) {
                    return null;
                }
            }
        }
        if (!isValidPos(curPos) && (!ready || !isPosValid(pos) && isPosValid(pos, list))) {
            float scale = 0.0F;
            for (BlockPos subPos : list) {
                if (collection.contains(subPos) || subPos.getY() > otherPos.getY() + 1 || subPos.getY() < otherPos.getY() - 4 || measureVec(vec, subPos) > value * value) {
                    return null;
                }
                float offset = DamageTrackerView.selectBlockState(mc.world.getBlockState(subPos), subPos);
                if (subPos.equals(nextPos)) {
                    offset *= 1.0F - MathHelper.clamp(alpha, 0.0F, 1.0F);
                }
                scale += offset;
            }
            if (scale > 480.0F) {
                return null;
            }
            if (list.isEmpty()) {
                if (ready
                    ? isPosValid(pos) || PendingPredictionState.loadNeighborEntry(pos, vec, value, Items.OBSIDIAN.getDefaultStack(), valid) == null
                    : PendingPredictionState.gatherNeighborEntry(pos, vec, value, valid) == null) {
                    return null;
                }
            } else {
                if (nextPos != null && list.remove(nextPos)) {
                    list.addFirst(nextPos);
                }
                if (PendingPredictionState.calculatePos(list.getFirst(), vec, value, valid) == null) {
                    if (list.size() != 2 || PendingPredictionState.calculatePos(list.getLast(), vec, value, valid) == null) {
                        return null;
                    }
                    BlockPos srcPos = list.removeLast();
                    list.addFirst(srcPos);
                }
            }
            return new BaseEntry(
                pos.toImmutable(),
                ready,
                List.copyOf(list),
                new CandidatesEntry.BlockTarget(list.size(), scale, list.contains(nextPos), pos.equals(prevPos), -((float) vec.squaredDistanceTo(otherVec)))
            );
        } else {
            return null;
        }
    }

    private static Vec3d findVec(BlockPos pos) {
        return new Vec3d(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
    }

    public static void update() {
        text = "";
    }

    private record BaseEntry(BlockPos base, boolean obsidian, List<BlockPos> digs, CandidatesEntry.BlockTarget cost) {
    }

    private record ActionEntry(CrystalAuraPosTarget action, float score) {
    }
}
