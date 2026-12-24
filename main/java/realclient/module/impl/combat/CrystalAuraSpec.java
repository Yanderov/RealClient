package realclient.module.impl.combat;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.util.math.BlockPos;

public final class CrystalAuraSpec {
    private final Set<BlockPos> blockPosItems = new HashSet<>();
    private UUID uuid;
    private BlockPos pos;
    private int count = -1;
    private int total;

    public void clear() {
        this.blockPosItems.clear();
        this.uuid = null;
        this.pos = null;
        this.count = -1;
        this.total = 0;
    }

    private boolean isUuidValid(UUID otherUuid, BlockPos otherPos) {
        return this.uuid != null && this.uuid.equals(otherUuid) && otherPos != null && this.pos.getSquaredDistance(otherPos) <= 4.0;
    }

    public void clearUuid(UUID otherUuid, BlockPos otherPos, int index, boolean flag) {
        if (this.isUuidValid(otherUuid, otherPos) && index >= this.count && index < this.total) {
            this.count = index;
            if (flag) {
                this.total = index + 60;
            }
        } else {
            this.clear();
        }
    }

    public void applyUuid(UUID otherUuid, BlockPos otherPos, BlockPos nextPos, int index) {
        this.clearUuid(otherUuid, otherPos, index, false);
        if (otherUuid != null && otherPos != null && nextPos != null) {
            this.uuid = otherUuid;
            if (this.pos == null) {
                this.pos = otherPos.toImmutable();
            }
            this.count = index;
            this.total = index + 60;
            this.blockPosItems.add(nextPos.toImmutable());
        }
    }

    public boolean isUuidValid(UUID otherUuid, BlockPos otherPos, BlockPos nextPos, int index) {
        return this.isUuidValid(otherUuid, otherPos) && index >= this.count && index < this.total && this.blockPosItems.contains(nextPos);
    }
}
