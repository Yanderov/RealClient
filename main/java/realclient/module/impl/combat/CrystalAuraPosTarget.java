package realclient.module.impl.combat;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

public record CrystalAuraPosTarget(
    BlockPos pos, Vec3d crystalPos, boolean needsObsidian, @Nullable BlockPos digPos, float enemyDamage, float selfDamage, float estimatedBreakTicks
) {
    public CrystalAuraPosTarget(BlockPos otherPos, boolean flag, @Nullable BlockPos nextPos) {
        this(otherPos, new Vec3d(otherPos.getX() + 0.5, otherPos.getY() + 1.0, otherPos.getZ() + 0.5), flag, nextPos, 0.0F, 0.0F, 0.0F);
    }
}
