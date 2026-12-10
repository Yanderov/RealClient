package vesence.module.impl.player.keyfinder;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;

/** Height constraints shared by the original Baritone search states. */
public final class KeyFinderUnderground {
    public static final int COVER = 6;
    private final int ceiling;

    public static Optional<BlockPos> firstUnsafe(List<? extends BlockPos> path, int start,
                                                  Predicate<BlockPos> safe) {
        for (int index = Math.max(0, start); index < path.size(); index++) {
            BlockPos position = path.get(index);
            if (!safe.test(position)) return Optional.of(position.toImmutable());
        }
        return Optional.empty();
    }

    public KeyFinderUnderground(int ceiling) {
        this.ceiling = ceiling;
    }

    public boolean allows(int y, int surfaceY) {
        return y <= ceiling && y + COVER <= surfaceY;
    }

    public int descentY(int targetY, int surfaceY, int minY) {
        int upperBound = Math.min(targetY, ceiling);
        return Math.max(minY, Math.min(upperBound, surfaceY - COVER - 2));
    }
}
