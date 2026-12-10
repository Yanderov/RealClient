package vesence.module.impl.player.keyfinder;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.MathHelper;

/** Direction planner and temporary exclusions used by the Phobia Baritone KeyFinder mode. */
public final class KeyFinderRoute {
    public int turns;
    public final Deque<Exclusion> excluded = new ArrayDeque<>();
    public final LinkedHashMap<Long, Integer> visits = new LinkedHashMap<>();

    public static boolean blocksApproach(BlockPos source, BlockPos current, BlockPos candidate) {
        if (horizontalDistanceSquared(source, current) < 36.0) {
            double dx = (candidate.getX() - current.getX()) * (current.getX() - source.getX());
            double dz = (candidate.getZ() - current.getZ()) * (current.getZ() - source.getZ());
            return dx + dz < 0.0;
        }
        return horizontalDistanceSquared(source, candidate) < 36.0;
    }

    public void avoid(BlockPos position, long tick) {
        excluded.addLast(new Exclusion(position.toImmutable(), tick + 6000L));
        while (excluded.size() > 128) excluded.removeFirst();
        turns++;
    }

    public static long chunk(BlockPos position) {
        return ChunkSectionPos.withZeroY(position.getX() >> 4, position.getZ() >> 4);
    }

    public static double horizontalDistanceSquared(BlockPos first, BlockPos second) {
        double dx = first.getX() - second.getX();
        double dz = first.getZ() - second.getZ();
        return dx * dx + dz * dz;
    }

    public Optional<BlockPos> next(BlockPos origin, int y, int distance,
                                   double minX, double maxX, double minZ, double maxZ,
                                   long tick, Predicate<BlockPos> allowed) {
        excluded.removeIf(exclusion -> exclusion.until() <= tick);
        minX = Math.max(minX + 4.0, -29_999_980.0);
        maxX = Math.min(maxX - 4.0, 29_999_980.0);
        minZ = Math.max(minZ + 4.0, -29_999_980.0);
        maxZ = Math.min(maxZ - 4.0, 29_999_980.0);
        if (minX >= maxX || minZ >= maxZ) return Optional.empty();

        double originAngle = Math.atan2(origin.getZ(), origin.getX());
        double bestScore = -Double.MAX_VALUE;
        BlockPos best = null;
        for (int candidateIndex = 0; candidateIndex < 16; candidateIndex++) {
            int offset = candidateIndex == 0 ? 0
                    : (candidateIndex + 1) / 2 * (candidateIndex % 2 == 1 ? 1 : -1);
            double angle = originAngle + (offset + turns) * Math.PI / 8.0;
            BlockPos candidate = BlockPos.ofFloored(
                    MathHelper.clamp(origin.getX() + Math.cos(angle) * distance, minX, maxX),
                    y,
                    MathHelper.clamp(origin.getZ() + Math.sin(angle) * distance, minZ, maxZ));
            double dx = candidate.getX() - origin.getX();
            double dz = candidate.getZ() - origin.getZ();
            double length = Math.hypot(dx, dz);
            if (length < 12.0) continue;

            boolean valid = true;
            int steps = Math.max(1, (int) Math.ceil(length / 4.0));
            for (int step = 1; step <= steps; step++) {
                double progress = (double) step / steps;
                BlockPos alongRoute = BlockPos.ofFloored(
                        origin.getX() + dx * progress,
                        origin.getY() + (y - origin.getY()) * progress,
                        origin.getZ() + dz * progress);
                if (!allowed.test(alongRoute) || !allows(origin, alongRoute, tick)) {
                    valid = false;
                    break;
                }
            }
            if (!valid) continue;

            long chunk = chunk(candidate);
            double score = Math.hypot(candidate.getX(), candidate.getZ())
                    - Math.hypot(origin.getX(), origin.getZ())
                    - visits.getOrDefault(chunk, 0) * distance
                    - candidateIndex * 0.01;
            if (score > bestScore) {
                bestScore = score;
                best = candidate;
            }
        }

        if (best == null) return Optional.empty();
        visits.merge(chunk(best), 1, Integer::sum);
        while (visits.size() > 512) visits.remove(visits.keySet().iterator().next());
        return Optional.of(best);
    }

    public boolean allows(BlockPos from, BlockPos to, long tick) {
        for (Exclusion exclusion : excluded) {
            if (exclusion.until() > tick && blocksApproach(exclusion.position(), from, to)) return false;
        }
        return true;
    }

    public record Exclusion(BlockPos position, long until) { }
}
