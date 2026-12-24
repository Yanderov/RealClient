package realclient.module.impl.world;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.Settings;
import baritone.api.pathing.goals.GoalBlock;
import baritone.api.pathing.goals.GoalNear;
import baritone.api.process.IBuilderProcess;
import baritone.api.schematic.ISchematic;
import baritone.api.utils.input.Input;
import java.util.List;
import java.util.Locale;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;

/** Adapter over the real Baritone API with the Dimasik helper method names used by the ported modules. */
public final class NechegoDobyvatScanner {
    private NechegoDobyvatScanner() {
    }

    public static IBaritone resolveBaritone() {
        return BaritoneAPI.getProvider().getPrimaryBaritone();
    }

    public static boolean shouldApply() {
        return resolveBaritone().getBuilderProcess().isActive();
    }

    public static boolean isVisible() {
        return shouldApply();
    }

    public static boolean isReady() {
        return resolveBaritone().getPathingBehavior().isPathing();
    }

    public static boolean isValid() {
        return resolveBaritone().getPathingBehavior().getGoal() != null;
    }

    public static boolean canRun() {
        return true;
    }

    public static void tick() {
        resolveBaritone().getPathingBehavior().cancelEverything();
    }

    public static void clear() {
        resolveBaritone().getInputOverrideHandler().clearAllKeys();
    }

    public static void refresh() {
        revealSettings();
        resolveBaritone().getBuilderProcess().resume();
    }

    public static void execute() {
        revealSettings();
    }

    private static void revealSettings() {
        Settings settings = BaritoneAPI.getSettings();
        settings.allowPlace.value = true;
        settings.allowBreak.value = true;
        settings.allowInventory.value = true;
        settings.buildInLayers.value = true;
        settings.layerOrder.value = false;
        settings.mapArtMode.value = false;
        settings.okIfWater.value = true;
        settings.distanceTrim.value = false;
        settings.rightClickContainerOnArrival.value = false;
        settings.exploreForBlocks.value = true;
    }

    public static void update() {
        revealSettings();
    }

    public static void update(boolean flag) {
        resolveBaritone().getInputOverrideHandler().setInputForceState(Input.SNEAK, flag);
    }

    public static void handleText(String text, boolean flag) {
        processText(text, flag);
    }

    public static void processText(String text, Object obj) {
        Settings settings = BaritoneAPI.getSettings();
        String key = text.toLowerCase(Locale.ROOT);
        switch (key) {
            case "allowplace" -> settings.allowPlace.value = asBoolean(obj);
            case "allowbreak" -> settings.allowBreak.value = asBoolean(obj);
            case "allowinventory" -> settings.allowInventory.value = asBoolean(obj);
            case "buildinlayers" -> settings.buildInLayers.value = asBoolean(obj);
            case "layerorder" -> settings.layerOrder.value = asBoolean(obj);
            case "distancetrim" -> settings.distanceTrim.value = asBoolean(obj);
            case "rightclickcontaineronarrival" -> settings.rightClickContainerOnArrival.value = asBoolean(obj);
            case "mapartmode" -> settings.mapArtMode.value = asBoolean(obj);
            case "okifwater" -> settings.okIfWater.value = asBoolean(obj);
            default -> throw new IllegalArgumentException("Нет настройки Baritone: " + text);
        }
    }

    private static Boolean asBoolean(Object obj) {
        if (obj instanceof Boolean bool) return bool;
        if (obj instanceof Number number) return number.intValue() != 0;
        throw new IllegalArgumentException("Неверный тип настройки Baritone: " + obj);
    }

    public static void apply(int x, int y, int z) {
        resolveBaritone().getCustomGoalProcess().setGoalAndPath(new GoalBlock(x, y, z));
    }

    public static String findText(BlockPos pos, int range) {
        try {
            resolveBaritone().getCustomGoalProcess().setGoalAndPath(new GoalNear(pos, range));
            return null;
        } catch (RuntimeException ex) {
            return "Не удалось запустить движение: " + ex.getMessage();
        }
    }

    public static void handleBlock(Block block, boolean flag) {
        List<Block> list = BaritoneAPI.getSettings().blocksToAvoid.value;
        if (flag) {
            if (!list.contains(block)) list.add(block);
        } else {
            list.remove(block);
        }
    }

    public static String resolveText(int count, String... texts) {
        if (texts != null && texts.length != 0) {
            try {
                process();
                resolveBaritone().getMineProcess().mineByName(count, texts);
                return null;
            } catch (RuntimeException ex) {
                return "Не удалось запустить добычу: " + ex.getMessage();
            }
        }
        return "Нечего добывать";
    }

    public static void process() {
        Settings settings = BaritoneAPI.getSettings();
        settings.allowBreak.value = true;
        settings.allowPlace.value = true;
        settings.allowInventory.value = true;
        settings.exploreForBlocks.value = true;
    }

    public static List<String> resolveItems() {
        // Deviation: real Baritone API has no mined-blocks accessor; fall back
        // to the blocks-to-allow-break list so callers still get item ids.
        try {
            return BaritoneAPI.getSettings().allowBreakAnyway.value.stream()
                .filter(block -> block != Blocks.AIR)
                .map(block -> Registries.BLOCK.getId(block).getPath())
                .map(path -> path == null ? "" : path)
                .filter(path -> !path.isEmpty())
                .distinct().toList();
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    public static boolean isTextValid(String text) {
        // Deviation: Dimasik validated against its internal Baritone command
        // manager; here a non-blank command is accepted when a goal/path exists.
        String other = text == null ? "" : text.strip();
        return !other.isEmpty() && resolveBaritone().getPathingBehavior().getGoal() != null;
    }

    public static String buildText(String name, Contract contract, BlockPos pos) {
        try {
            IBuilderProcess builder = resolveBaritone().getBuilderProcess();
            builder.build(name, toSchematic(contract), pos);
            contract.handle();
            return null;
        } catch (RuntimeException ex) {
            return "Ошибка Baritone: " + ex.getMessage();
        }
    }

    public static ISchematic toSchematic(Contract contract) {
        return new ISchematic() {
            @Override
            public BlockState desiredState(int x, int y, int z, BlockState current, List<BlockState> stateList) {
                BlockState next = contract.findBlockState(x, y, z, current, stateList);
                return next == null ? Blocks.AIR.getDefaultState() : next;
            }

            @Override public int widthX() { return contract.getLimit(); }
            @Override public int heightY() { return contract.getDelay(); }
            @Override public int lengthZ() { return contract.calculate(); }
        };
    }

    public interface Contract {
        int getLimit();
        boolean isCountValid(int x, int y, int z);
        default void handle() {
        }
        BlockState findBlockState(int x, int y, int z, BlockState state, List<BlockState> stateList);
        int calculate();
        int getDelay();
    }
}
