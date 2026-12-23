package realclient.zenith;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.block.AbstractCauldronBlock;
import net.minecraft.block.AbstractChestBlock;
import net.minecraft.block.AbstractFurnaceBlock;
import net.minecraft.block.AbstractSignBlock;
import net.minecraft.block.BarrelBlock;
import net.minecraft.block.BeaconBlock;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BellBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.BrewingStandBlock;
import net.minecraft.block.ButtonBlock;
import net.minecraft.block.CakeBlock;
import net.minecraft.block.CandleCakeBlock;
import net.minecraft.block.CaveVines;
import net.minecraft.block.ChiseledBookshelfBlock;
import net.minecraft.block.ComparatorBlock;
import net.minecraft.block.ComposterBlock;
import net.minecraft.block.CopperGolemStatueBlock;
import net.minecraft.block.CrafterBlock;
import net.minecraft.block.DaylightDetectorBlock;
import net.minecraft.block.DecoratedPotBlock;
import net.minecraft.block.DispenserBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.DragonEggBlock;
import net.minecraft.block.FenceGateBlock;
import net.minecraft.block.FlowerPotBlock;
import net.minecraft.block.HopperBlock;
import net.minecraft.block.JukeboxBlock;
import net.minecraft.block.LecternBlock;
import net.minecraft.block.LeverBlock;
import net.minecraft.block.LightBlock;
import net.minecraft.block.NoteBlock;
import net.minecraft.block.OperatorBlock;
import net.minecraft.block.RedstoneWireBlock;
import net.minecraft.block.RepeaterBlock;
import net.minecraft.block.RespawnAnchorBlock;
import net.minecraft.block.ShelfBlock;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.block.SweetBerryBushBlock;
import net.minecraft.block.TntBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.block.VaultBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProperties.SpawnPoint;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.dimension.DimensionTypes;

public final class PlacementRules {
    private static final List<Class<?>> CLASSES = List.of(
        BedBlock.class,
        AbstractChestBlock.class,
        ShulkerBoxBlock.class,
        BarrelBlock.class,
        AbstractFurnaceBlock.class,
        DispenserBlock.class,
        HopperBlock.class,
        BrewingStandBlock.class,
        BeaconBlock.class,
        CrafterBlock.class,
        FenceGateBlock.class,
        ButtonBlock.class,
        LeverBlock.class,
        RepeaterBlock.class,
        ComparatorBlock.class,
        NoteBlock.class,
        DaylightDetectorBlock.class,
        BellBlock.class,
        RedstoneWireBlock.class,
        DragonEggBlock.class,
        CopperGolemStatueBlock.class,
        LightBlock.class,
        OperatorBlock.class,
        CakeBlock.class,
        CandleCakeBlock.class,
        ComposterBlock.class,
        FlowerPotBlock.class,
        DecoratedPotBlock.class,
        ChiseledBookshelfBlock.class,
        ShelfBlock.class,
        AbstractSignBlock.class,
        VaultBlock.class,
        SweetBerryBushBlock.class,
        AbstractCauldronBlock.class,
        TntBlock.class
    );
    private static final Map<Block, Boolean> VALUE_BY_BLOCK = new ConcurrentHashMap<>();
    private static volatile WeakReference<World> weakReference = new WeakReference<>(null);

    private PlacementRules() {
    }

    public static boolean isReplaceable(World world, PlayerEntity player, BlockPos pos, BlockState state) {
        if (state.isReplaceable()) {
            return false;
        } else {
            return shouldCancelInteraction(player) ? true : !hasBerries(world, pos, state);
        }
    }

    public static boolean isValidWorld(World world) {
        return matchesKey(world, getEntityWorld(world));
    }

    public static boolean matchesKey(World world, BlockPos pos) {
        if (world.getRegistryKey() == World.NETHER || world.getDimensionEntry().matchesKey(DimensionTypes.THE_NETHER)) {
            return false;
        } else {
            return world.getEnvironmentAttributes().getAttributeValue(EnvironmentAttributes.WATER_EVAPORATES_GAMEPLAY, pos)
                ? false
                : weakReference.get() != world;
        }
    }

    public static void setWeakReference(World referent) {
        weakReference = new WeakReference<>(referent);
    }

    public static boolean check(World world) {
        return world != null && weakReference.get() == world;
    }

    private static boolean shouldCancelInteraction(PlayerEntity player) {
        if (!player.shouldCancelInteraction()) {
            return false;
        } else {
            if (player instanceof ClientPlayerEntity var1) {
                PlayerInput lastPlayerInput = var1.lastPlayerInput;
                if (lastPlayerInput == null || !lastPlayerInput.sneak()) {
                    return false;
                }
            }

            return !player.getMainHandStack().isEmpty() || !player.getOffHandStack().isEmpty();
        }
    }

    private static boolean hasBerries(World world, BlockPos pos, BlockState state) {
        Block block = state.getBlock();
        if (VALUE_BY_BLOCK.computeIfAbsent(block, PlacementRules::isInstance)) {
            return true;
        } else if (block instanceof RespawnAnchorBlock) {
            return state.get(RespawnAnchorBlock.CHARGES) > 0;
        } else if (block instanceof JukeboxBlock) {
            return state.get(JukeboxBlock.HAS_RECORD);
        } else if (block instanceof LecternBlock) {
            return state.get(LecternBlock.HAS_BOOK);
        } else {
            return block instanceof CaveVines ? CaveVines.hasBerries(state) : state.createScreenHandlerFactory(world, pos) != null;
        }
    }

    private static boolean isInstance(Block block) {
        for (Class classValue : CLASSES) {
            if (classValue.isInstance(block)) {
                return true;
            }
        }

        return block instanceof DoorBlock var3 ? var3.getBlockSetType().canOpenByHand() : block instanceof TrapdoorBlock && block != Blocks.IRON_TRAPDOOR;
    }

    private static BlockPos getEntityWorld(World world) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null && player.getEntityWorld() == world) {
            return player.getBlockPos();
        } else {
            SpawnPoint spawnPoint = world.getSpawnPoint();
            return spawnPoint != null ? spawnPoint.getPos() : BlockPos.ORIGIN;
        }
    }
}
