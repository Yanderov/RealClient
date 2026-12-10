package vesence.module.impl.player.keyfinder;

import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.SignBlock;
import net.minecraft.block.enums.ChestType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.fluid.Fluids;

/** Environment checks used by the original KeyFinder target classifier and safe-stand search. */
public final class KeyFinderWorldRules {
    private KeyFinderWorldRules() { }

    public static boolean isHomeBlock(BlockState state) {
        return state.getBlock() instanceof BedBlock
                || state.getBlock() instanceof DoorBlock
                || state.getBlock() instanceof SignBlock
                || state.isOf(Blocks.CRAFTING_TABLE)
                || state.isOf(Blocks.FURNACE)
                || state.isOf(Blocks.BLAST_FURNACE)
                || state.isOf(Blocks.SMOKER)
                || state.isOf(Blocks.BARREL)
                || state.isOf(Blocks.HOPPER)
                || state.isOf(Blocks.ENCHANTING_TABLE)
                || state.isOf(Blocks.ANVIL)
                || state.isOf(Blocks.CHIPPED_ANVIL)
                || state.isOf(Blocks.DAMAGED_ANVIL)
                || state.isOf(Blocks.BREWING_STAND)
                || state.isOf(Blocks.RESPAWN_ANCHOR)
                || state.isOf(Blocks.BEACON);
    }

    public static boolean matchesDungeonChest(BlockPos chest,
            Function<BlockPos, BlockState> getBlockState, Predicate<BlockPos> isLoaded) {
        BlockState chestState = getBlockState.apply(chest);
        if (!chestState.isOf(Blocks.CHEST)
                || !chestState.contains(ChestBlock.CHEST_TYPE)
                || chestState.get(ChestBlock.CHEST_TYPE) != ChestType.SINGLE) return false;

        BlockPos nearestSpawner = null;
        boolean trialSpawner = false;
        for (BlockPos position : BlockPos.iterate(chest.add(-8, -4, -8), chest.add(8, 4, 8))) {
            if (!isLoaded.test(position)) return false;
            BlockState state = getBlockState.apply(position);
            if (isHomeBlock(state)) return false;
            if (Math.abs(position.getX() - chest.getX()) <= 5
                    && Math.abs(position.getZ() - chest.getZ()) <= 5
                    && Math.abs(position.getY() - chest.getY()) <= 1
                    && (state.isOf(Blocks.SPAWNER) || state.isOf(Blocks.TRIAL_SPAWNER))
                    && (nearestSpawner == null || position.getSquaredDistance(chest) < nearestSpawner.getSquaredDistance(chest))) {
                nearestSpawner = position.toImmutable();
                trialSpawner = state.isOf(Blocks.TRIAL_SPAWNER);
            }
        }
        if (nearestSpawner == null) return false;

        int matchingFloorBlocks = 0;
        int mossyCobblestone = 0;
        for (BlockPos position : BlockPos.iterate(nearestSpawner.add(-2, -1, -2), nearestSpawner.add(2, -1, 2))) {
            BlockState state = getBlockState.apply(position);
            if (trialSpawner
                    ? state.isOf(Blocks.TUFF_BRICKS) || state.isOf(Blocks.POLISHED_TUFF) || state.isOf(Blocks.CHISELED_TUFF_BRICKS)
                    : state.isOf(Blocks.COBBLESTONE) || state.isOf(Blocks.MOSSY_COBBLESTONE)) {
                matchingFloorBlocks++;
            }
            if (state.isOf(Blocks.MOSSY_COBBLESTONE)) mossyCobblestone++;
        }
        return matchingFloorBlocks >= 20 && (trialSpawner || mossyCobblestone >= 3);
    }

    public static boolean isLavaSafe(Box bounds,
            Function<BlockPos, BlockState> getBlockState, Predicate<BlockPos> isLoaded) {
        Box expanded = new Box(bounds.minX - 0.75, bounds.minY - 1.0, bounds.minZ - 0.75,
                bounds.maxX + 0.75, bounds.maxY + 0.25, bounds.maxZ + 0.75);
        BlockPos min = BlockPos.ofFloored(expanded.minX, expanded.minY, expanded.minZ);
        BlockPos max = BlockPos.ofFloored(expanded.maxX, expanded.maxY, expanded.maxZ);
        for (BlockPos position : BlockPos.iterate(min, max)) {
            if (!isLoaded.test(position)) return false;
            if (getBlockState.apply(position).getFluidState().isOf(Fluids.LAVA)) return false;
        }
        return true;
    }

    public static Direction otherChestHalf(BlockState state) {
        if (!state.contains(ChestBlock.CHEST_TYPE) || !state.contains(ChestBlock.FACING)) return null;
        ChestType type = state.get(ChestBlock.CHEST_TYPE);
        if (type == ChestType.SINGLE) return null;
        Direction facing = state.get(ChestBlock.FACING);
        return type == ChestType.LEFT ? facing.rotateYClockwise() : facing.rotateYCounterclockwise();
    }
}
