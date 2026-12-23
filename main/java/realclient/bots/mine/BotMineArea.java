package realclient.bots.mine;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/** A server mine: its name, the command that leads to it and its bounds. */
record BotMineArea(String name, String command, BlockPos min, BlockPos max) {
    static BotMineArea of(String name, String command, int x1, int y1, int z1, int x2, int y2, int z2) {
        return new BotMineArea(name, command,
                new BlockPos(Math.min(x1, x2), Math.min(y1, y2), Math.min(z1, z2)),
                new BlockPos(Math.max(x1, x2), Math.max(y1, y2), Math.max(z1, z2)));
    }

    boolean contains(BlockPos pos) {
        return pos.getX() >= min.getX() && pos.getX() <= max.getX()
                && pos.getY() >= min.getY() && pos.getY() <= max.getY()
                && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ();
    }

    BlockPos entry() {
        return new BlockPos((min.getX() + max.getX()) / 2, max.getY() + 1, (min.getZ() + max.getZ()) / 2);
    }

    /** Horizontal distance from the point to the mine's footprint. */
    double distance(Vec3d point) {
        double x = Math.max(Math.max(min.getX() - point.x, 0.0), point.x - (max.getX() + 1));
        double z = Math.max(Math.max(min.getZ() - point.z, 0.0), point.z - (max.getZ() + 1));
        return Math.sqrt(x * x + z * z);
    }
}
