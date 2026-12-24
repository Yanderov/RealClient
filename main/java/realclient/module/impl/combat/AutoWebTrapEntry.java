package realclient.module.impl.combat;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;

/** Verbatim port of Dimasik's AutoWebTrapEntry (Yarn types only). */
public final class AutoWebTrapEntry {
    private static final Direction[] DIRECTIONS = new Direction[]{Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.UP};

    public static boolean isBoxValid(Box box, Predicate<BlockPos> predicate) {
        for (BlockPos pos : BlockPos.iterate(
                BlockPos.ofFloored(box.minX + 1.0E-5, box.minY + 1.0E-5, box.minZ + 1.0E-5),
                BlockPos.ofFloored(box.maxX - 1.0E-5, box.maxY - 1.0E-5, box.maxZ - 1.0E-5))) {
            if (predicate.test(pos)) {
                return true;
            }
        }
        return false;
    }

    private static EnterEntry computeEnterEntry(Box box, Box otherBox, BlockPos pos, double value, double delta) {
        double[] doubles = new double[]{box.minX, box.minY, box.minZ};
        double[] otherDoubles = new double[]{box.maxX, box.maxY, box.maxZ};
        double[] nextDoubles = new double[]{otherBox.minX - box.minX, otherBox.minY - box.minY, otherBox.minZ - box.minZ};
        double[] prevDoubles = new double[]{pos.getX(), pos.getY(), pos.getZ()};

        for (int i = 0; i < 3; i++) {
            double alpha = prevDoubles[i] + 0.03 - otherDoubles[i];
            double scale = prevDoubles[i] + 1.0 - 0.03 - doubles[i];
            if (Math.abs(nextDoubles[i]) < 1.0E-9) {
                if (alpha >= 0.0 || scale <= 0.0) {
                    return null;
                }
            } else {
                double offset = alpha / nextDoubles[i];
                double factor = scale / nextDoubles[i];
                value = Math.max(value, Math.min(offset, factor));
                delta = Math.min(delta, Math.max(offset, factor));
            }

            if (delta <= value + 1.0E-7) {
                return null;
            }
        }

        return new EnterEntry(value, delta);
    }

    private AutoWebTrapEntry() {
    }

    public static List<BlockPos> resolveItems(BlockPos pos, int count, Predicate<BlockPos> predicate, Predicate<BlockPos> otherPredicate) {
        if (!predicate.test(pos)) {
            return List.of();
        }

        ArrayDeque<List<BlockPos>> queue = new ArrayDeque<>();
        HashSet<BlockPos> set = new HashSet<>();
        queue.add(List.of(pos.toImmutable()));
        set.add(pos);
        int index = 0;

        while (!queue.isEmpty() && index++ < 64) {
            List<BlockPos> list = queue.removeFirst();
            BlockPos otherPos = list.getLast();
            if (otherPredicate.test(otherPos)) {
                ArrayList<BlockPos> reversed = new ArrayList<>(list);
                java.util.Collections.reverse(reversed);
                return reversed;
            }

            if (list.size() < count) {
                for (Direction direction : DIRECTIONS) {
                    BlockPos nextPos = otherPos.offset(direction);
                    if (set.add(nextPos) && predicate.test(nextPos)) {
                        ArrayList<BlockPos> otherList = new ArrayList<>(list);
                        otherList.add(nextPos);
                        queue.addLast(otherList);
                    }
                }
            }
        }

        return List.of();
    }

    private static boolean isBoxValid(Box box, double value, Predicate<BlockPos> predicate) {
        for (BlockPos pos : BlockPos.iterate(
                BlockPos.ofFloored(box.minX + 1.0E-5, value, box.minZ + 1.0E-5),
                BlockPos.ofFloored(box.maxX - 1.0E-5, value, box.maxZ - 1.0E-5))) {
            if (predicate.test(pos)) {
                return true;
            }
        }
        return false;
    }

    public static EnterEntry computeEnterEntry(List<Box> boxList, BlockPos pos, double value, double delta) {
        double alpha = Math.max(0.0, value);
        double scale = Math.min(delta, boxList.size() - 1);
        EnterEntry enterEntry = null;

        for (int i = (int) Math.floor(alpha); i < scale; i++) {
            EnterEntry otherEnterEntry = computeEnterEntry(
                    boxList.get(i), boxList.get(i + 1), pos, Math.max(0.0, alpha - i), Math.min(1.0, scale - i));
            if (otherEnterEntry == null) {
                if (enterEntry != null) {
                    break;
                }
            } else {
                double offset = i + otherEnterEntry.enter();
                double factor = i + otherEnterEntry.exit();
                if (enterEntry != null && offset > enterEntry.exit() + 1.0E-7) {
                    break;
                }

                enterEntry = new EnterEntry(enterEntry == null ? offset : enterEntry.enter(), factor);
            }
        }

        return enterEntry;
    }

    public static List<BlockPos> findItems(List<Box> boxList, double value, double delta) {
        LinkedHashSet<BlockPos> set = new LinkedHashSet<>();
        double alpha = Math.max(0.0, value);
        double scale = Math.min(delta, boxList.size() - 1);

        for (int i = (int) Math.floor(alpha); i < scale; i++) {
            Box box = boxList.get(i);
            Box otherBox = boxList.get(i + 1);
            BlockPos pos = BlockPos.ofFloored(Math.min(box.minX, otherBox.minX), Math.min(box.minY, otherBox.minY), Math.min(box.minZ, otherBox.minZ));
            BlockPos otherPos = BlockPos.ofFloored(Math.max(box.maxX, otherBox.maxX), Math.max(box.maxY, otherBox.maxY), Math.max(box.maxZ, otherBox.maxZ));

            for (BlockPos nextPos : BlockPos.iterate(pos, otherPos)) {
                if (!set.contains(nextPos) && computeEnterEntry(box, otherBox, nextPos, Math.max(0.0, alpha - i), Math.min(1.0, scale - i)) != null) {
                    set.add(nextPos.toImmutable());
                }
            }
        }

        return new ArrayList<>(set);
    }

    public static boolean isValidBounds(Box box, Predicate<BlockPos> predicate) {
        double value = box.minY + Math.min(0.2, box.getLengthY() * 0.2);
        double delta = box.minY + box.getLengthY() * 0.8;
        return isBoxValid(box, value, predicate) && isBoxValid(box, delta, predicate);
    }

    public record EnterEntry(double enter, double exit) {
    }
}
