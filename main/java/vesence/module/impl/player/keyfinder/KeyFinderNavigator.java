package vesence.module.impl.player.keyfinder;

import java.util.List;
import java.util.Optional;
import net.minecraft.block.Block;
import net.minecraft.util.math.BlockPos;

/** Narrow Baritone adapter contract used by the donor's KeyFinder navigation state machine. */
public interface KeyFinderNavigator {
    boolean isMining();
    List<BlockPos> miningTargets();
    void begin(KeyFinderNavigationOptions options);
    Optional<BlockPos> currentGoal();
    default void beginParkour() { begin(KeyFinderNavigationOptions.walking()); }
    boolean isAvailable();
    boolean isPathing();
    void mine(int ticks, Block... blocks);
    void cancel();
    void pathTo(BlockPos position, int radius);
    Optional<Double> estimatedTicksToGoal();
    default void setMineAoeLevel(int level) { }
    void end();
    void pathToAny(List<BlockPos> positions);
    default void setMineRenderColor(int color) { }
    String diagnostics();
    void setMineBounds(BlockPos min, BlockPos max);
}
