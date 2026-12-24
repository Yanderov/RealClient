package realclient.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/** Dimasik NeighborEntry record (neighbor pos, face, hit vec, inside flag). */
@Environment(EnvType.CLIENT)
public record NeighborEntry(BlockPos neighbor, Direction side, Vec3d hitVec, boolean inside) {
    public NeighborEntry(BlockPos pos, Direction direction, Vec3d vec) {
        this(pos, direction, vec, false);
    }

    public BlockHitResult toHitResult() {
        return new BlockHitResult(hitVec, side, neighbor, inside);
    }
}
