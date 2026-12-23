package realclient.zenith.event;

import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import realclient.event.Event;

/** A server block update that is about to be applied: the new state and the state it replaces. */
public class ZBlockUpdateEvent extends Event {
    private final BlockPos pos;
    private final BlockState state;
    private final BlockState oldState;

    public ZBlockUpdateEvent(BlockPos pos, BlockState state, BlockState oldState) {
        this.pos = pos;
        this.state = state;
        this.oldState = oldState;
    }

    public BlockPos getPos() {
        return pos;
    }

    public BlockState getState() {
        return state;
    }

    public BlockState getOldState() {
        return oldState;
    }
}
