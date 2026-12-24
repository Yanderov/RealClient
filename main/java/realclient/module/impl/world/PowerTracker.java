package realclient.module.impl.world;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.Property;
import net.minecraft.structure.StructureTemplate;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

public final class PowerTracker {
    private static final Set<String> POWER = Set.of(
        "power", "powered", "lit", "enabled", "triggered", "extended", "in_wall", "occupied",
        "waterlogged", "conditional", "snowy", "has_bottle_0", "has_bottle_1", "has_bottle_2"
    );
    private final String text;
    private final String label;
    private final String title;
    private final Path path;
    private final boolean enabled;
    private final String message;
    private final int count;
    private final int total;
    private final int ticks;
    private final List<PositionEntry> positionEntrys;
    private final Map<Item, Integer> map;
    private final Set<Item> items;

    public static BlockState resolveBlockState(String blockId, Map<String, String> properties) {
        if (blockId != null && !blockId.isBlank()) {
            String namespaced = blockId.contains(":") ? blockId : "minecraft:" + blockId;
            Identifier id = Identifier.tryParse(namespaced);
            if (id == null) throw new IllegalArgumentException("Некорректный ID блока: " + blockId);
            Block block = Registries.BLOCK.get(id);
            if (block != null && (block != Blocks.AIR || namespaced.equals("minecraft:air"))) {
                BlockState state = block.getDefaultState();
                if (properties != null && !properties.isEmpty()) {
                    for (Map.Entry<String, String> entry : properties.entrySet()) {
                        Property<?> property = block.getStateManager().getProperty(entry.getKey());
                        if (property != null) {
                            Optional<?> opt = property.parse(entry.getValue());
                            if (opt.isPresent()) state = withValue(state, property, (Comparable<?>) opt.get());
                        }
                    }
                }
                return findBlockState(state);
            }
            throw new IllegalArgumentException("Неизвестный блок: " + blockId);
        }
        return Blocks.AIR.getDefaultState();
    }

    public static BlockState createBlockState(String text) {
        if (text != null && !text.isBlank()) {
            String trimmed = text.trim();
            int bracket = trimmed.indexOf(91);
            String blockPart = bracket >= 0 ? trimmed.substring(0, bracket) : trimmed;
            LinkedHashMap<String, String> props = new LinkedHashMap<>();
            if (bracket >= 0) {
                int end = trimmed.lastIndexOf(93);
                String inside = end > bracket ? trimmed.substring(bracket + 1, end) : trimmed.substring(bracket + 1);
                for (String pair : inside.split(",")) {
                    int eq = pair.indexOf(61);
                    if (eq > 0) props.put(pair.substring(0, eq).trim(), pair.substring(eq + 1).trim());
                }
            }
            return resolveBlockState(blockPart, props);
        }
        return Blocks.AIR.getDefaultState();
    }

    public static BlockState findBlockState(BlockState state) {
        if (state == null) return Blocks.AIR.getDefaultState();
        BlockState result = state;
        for (Property<?> property : List.copyOf(state.getProperties())) {
            if (POWER.contains(property.getName())) result = buildBlockState(result, property);
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> BlockState withValue(BlockState state, Property<T> property, Comparable<?> value) {
        return state.with(property, (T) value);
    }

    private static BlockState buildBlockState(BlockState state, Property<?> property) {
        List<?> values = property.getValues();
        if (values.isEmpty()) return state;
        Comparable<?> comparable = switch (property.getName()) {
            case "lit", "enabled" -> property.getType() == Boolean.class ? Boolean.TRUE : (Comparable<?>) values.get(0);
            default -> (Comparable<?>) values.get(0);
        };
        try {
            return withValue(state, property, comparable);
        } catch (Throwable ex) {
            return state;
        }
    }

    public static Item resolveItem(BlockState state) {
        if (state != null && !state.isAir()) {
            Block block = state.getBlock();
            if (block == Blocks.WATER || block == Blocks.LAVA || block == Blocks.FIRE || block == Blocks.SOUL_FIRE
                || block == Blocks.PISTON_HEAD || block == Blocks.MOVING_PISTON) return Items.AIR;
            if (block == Blocks.REDSTONE_WIRE) return Items.REDSTONE;
            if (block == Blocks.REDSTONE_WALL_TORCH) return Items.REDSTONE_TORCH;
            if (block == Blocks.WALL_TORCH) return Items.TORCH;
            if (block == Blocks.SOUL_WALL_TORCH) return Items.SOUL_TORCH;
            Item item = block.asItem();
            return item == null ? Items.AIR : item;
        }
        return Items.AIR;
    }

    public static boolean isStateValid(BlockState state) {
        return resolveItem(state) != Items.AIR;
    }

    public static boolean isStateValid(BlockState state, BlockState otherState) {
        if (state == null || otherState == null) return false;
        if (state.getBlock() != otherState.getBlock()) return false;
        for (Property<?> property : otherState.getProperties()) {
            if (!POWER.contains(property.getName())) {
                if (!state.contains(property)) return false;
                if (!Objects.equals(state.get(property), otherState.get(property))) return false;
            }
        }
        return true;
    }

    public PowerTracker(String name, String author, String description, Path path, boolean enabled, String message,
                        int count, int total, int ticks, List<PositionEntry> entries) {
        this.text = name != null && !name.isBlank() ? name : "Без названия";
        this.label = author == null ? "" : author;
        this.title = description == null ? "" : description;
        this.path = path;
        this.enabled = enabled;
        this.message = message == null ? "" : message;
        this.count = Math.max(1, count);
        this.total = Math.max(1, total);
        this.ticks = Math.max(1, ticks);
        this.positionEntrys = List.copyOf(entries);
        LinkedHashMap<Item, Integer> counts = new LinkedHashMap<>();
        LinkedHashSet<Item> others = new LinkedHashSet<>();
        for (PositionEntry entry : this.positionEntrys) {
            Item item = resolveItem(entry.state());
            if (item == Items.AIR) others.add(entry.state().getBlock().asItem());
            else counts.merge(item, 1, Integer::sum);
        }
        others.remove(Items.AIR);
        this.map = Map.copyOf(counts);
        this.items = Set.copyOf(others);
    }

    public String getMessage() { return this.message; }
    public int getTotal() { return this.total; }
    public Path getPath() { return this.path; }
    public int calculate() { return this.positionEntrys.size(); }
    public String readText() { return this.text; }
    public int getTicks() { return this.ticks; }
    public Map<Item, Integer> getMap() { return this.map; }
    public Set<Item> getItemSet() { return this.items; }
    public String getLabel() { return this.label; }
    public String getTitle() { return this.title; }
    public List<PositionEntry> getPositionEntryList() { return this.positionEntrys; }
    public boolean readEnabled() { return this.enabled; }
    public int readCount() { return this.count; }

    public String selectText() {
        ArrayList<String> list = new ArrayList<>();
        this.map.entrySet().stream()
            .sorted(Comparator.comparing(entry -> entry.getKey().getDefaultStack().getName().getString(), String.CASE_INSENSITIVE_ORDER))
            .forEach(entry -> list.add(entry.getKey().getDefaultStack().getName().getString() + " x" + entry.getValue()));
        return String.join(", ", list);
    }

    public BuildSchematicState computeBuildSchematicState(BlockRotation rotation, BlockMirror mirror) {
        BlockRotation rot = rotation == null ? BlockRotation.NONE : rotation;
        BlockMirror mir = mirror == null ? BlockMirror.NONE : mirror;
        ArrayList<BlockTarget> list = new ArrayList<>(this.positionEntrys.size());
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (PositionEntry entry : this.positionEntrys) {
            BlockPos pos = StructureTemplate.transformAround(entry.pos(), mir, rot, BlockPos.ORIGIN);
            BlockState state = entry.state().rotate(rot).mirror(mir);
            list.add(new BlockTarget(pos, state));
            minX = Math.min(minX, pos.getX()); minY = Math.min(minY, pos.getY()); minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX()); maxY = Math.max(maxY, pos.getY()); maxZ = Math.max(maxZ, pos.getZ());
        }
        if (list.isEmpty()) return new BuildSchematicState(this.text, 1, 1, 1, Map.of(), List.of());
        int ox = -minX, oy = -minY, oz = -minZ;
        HashMap<Long, BlockState> byKey = new HashMap<>(Math.max(16, list.size() * 2));
        ArrayList<BlockPos> positions = new ArrayList<>(list.size());
        for (BlockTarget target : list) {
            BlockPos shifted = target.pos().add(ox, oy, oz);
            byKey.put(shifted.asLong(), target.state());
            positions.add(shifted);
        }
        return new BuildSchematicState(this.text, maxX - minX + 1, maxY - minY + 1, maxZ - minZ + 1, byKey, positions);
    }

    private record BlockTarget(BlockPos pos, BlockState state) {
    }

    public record PositionEntry(BlockPos pos, BlockState state) {
    }

    public static final class BuildSchematicState implements NechegoDobyvatScanner.Contract {
        private final String query;
        private final int limit;
        private final int delay;
        private final int interval;
        private final Map<Long, BlockState> blockStateByKey;
        private final List<BlockPos> blockPosItems;

        private BuildSchematicState(String query, int limit, int delay, int interval,
                                    Map<Long, BlockState> blockStateByKey, List<BlockPos> blockPosItems) {
            this.query = query; this.limit = limit; this.delay = delay; this.interval = interval;
            this.blockStateByKey = blockStateByKey; this.blockPosItems = blockPosItems;
        }

        @Override public boolean isCountValid(int x, int y, int z) {
            return this.blockStateByKey.containsKey(BlockPos.ofFloored(x, y, z).asLong());
        }
        public int measure() { return this.blockStateByKey.size(); }
        @Override public BlockState findBlockState(int x, int y, int z, BlockState current, List<BlockState> stateList) {
            BlockState wanted = this.resolveBlockState(x, y, z);
            if (wanted == null) return current != null ? current : Blocks.AIR.getDefaultState();
            if (current != null && PowerTracker.isStateValid(current, wanted)) return current;
            if (stateList != null && !stateList.isEmpty()) {
                BlockState first = null;
                for (BlockState candidate : stateList) {
                    if (candidate != null && candidate.getBlock() == wanted.getBlock()) {
                        if (first == null) first = candidate;
                        if (PowerTracker.isStateValid(candidate, wanted)) return candidate;
                    }
                }
                if (first != null) return first;
            }
            return wanted;
        }
        @Override public int calculate() { return this.interval; }
        public List<BlockPos> getPosList() { return this.blockPosItems; }
        @Override public String toString() { return "BuildSchematic[" + this.query + ", " + this.limit + "x" + this.delay + "x" + this.interval + "]"; }
        @Override public int getDelay() { return this.delay; }
        @Override public int getLimit() { return this.limit; }
        public BlockState resolveBlockState(int x, int y, int z) { return this.blockStateByKey.get(BlockPos.ofFloored(x, y, z).asLong()); }
        public String getQuery() { return this.query; }
    }
}
