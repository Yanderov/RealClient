package realclient.module.impl.world;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.util.math.BlockPos;

public final class SchematicsHandler {
    public static final Path SCHEMATICS = FabricLoader.getInstance().getGameDir().resolve("Dimasik").resolve("schematics");
    public static final Path PATH = SCHEMATICS.resolve("public");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final String README_TEXT = "AutoBuild — папка схем\n========================\n\nКидай сюда свои постройки. Поддерживаются:\n  • .json   — формат blocks (см. пример ниже)\n  • .schem  — Sponge Schematic (WorldEdit / FAWE)\n  • .nbt    — vanilla structure\n  • .schematic / .litematic — файл будет виден в списке, но пока не загружается\n\nПапка public\n------------\nЭто публичные постройки. Кнопка «Поделиться» в GUI копирует выбранную\nсхему сюда и создаёт рядом .meta.json с названием, автором и описанием.\nПапку public можно раздавать целиком (архивом, через Git, Discord и т.д.).\n\nФормат JSON\n-----------\n{\n  \"name\": \"Мой дом\",\n  \"author\": \"Nickname\",\n  \"description\": \"Небольшой стартовый дом\",\n  \"blocks\": [\n    {\"x\": 0, \"y\": 0, \"z\": 0, \"block\": \"minecraft:stone\"},\n    {\"x\": 1, \"y\": 0, \"z\": 0, \"block\": \"minecraft:oak_stairs\",\n     \"props\": {\"facing\": \"east\", \"half\": \"bottom\"}}\n  ]\n}\n\nКоординаты могут начинаться с любого числа — схема нормализуется\nавтоматически. Блоки с воздухом игнорируются.\n\nMeta-файл\n---------\nДля .schem / .nbt можно положить рядом файл\n<имя_файла>.meta.json:\n{\"name\": \"Название\", \"author\": \"Автор\", \"description\": \"Описание\"}\n\nПримечание\n----------\nЕсли файл лежит в public, он считается публичным. Импорт из интернета\nспециально не автоматизирован: сначала проверь схему, потом клади её\nв папку. Автоматическая стройка использует Baritone.\n";

    private SchematicsHandler() {
    }

    public static void create() {
        try {
            Files.createDirectories(SCHEMATICS);
            Files.createDirectories(PATH);
            Path readme = SCHEMATICS.resolve("README.txt");
            if (!Files.exists(readme)) Files.writeString(readme, README_TEXT, StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    private static NbtCompound readCompoundTag(Path path) throws IOException {
        try {
            return NbtIo.readCompressed(path, NbtSizeTracker.of(67108864L));
        } catch (Throwable ex) {
            try {
                return NbtIo.read(path);
            } catch (Throwable err) {
                throw new IOException("Не удалось прочитать NBT: " + err.getMessage(), err);
            }
        }
    }

    private static int intAt(NbtList list, int index, int fallback) {
        if (list == null || index < 0 || index >= list.size()) return fallback;
        NbtElement element = list.get(index);
        return element.asInt().orElse(fallback);
    }

    private static String stringOf(NbtCompound compound, String key, String fallback) {
        return compound.getString(key).orElse(fallback);
    }

    private static Map<String, String> findTable(NbtCompound compound) {
        LinkedHashMap<String, String> table = new LinkedHashMap<>();
        NbtCompound props = compound.getCompoundOrEmpty("Properties");
        for (String key : props.getKeys()) table.put(key, props.getString(key).orElse(""));
        return table;
    }

    private static List<BlockState> parsePalette(NbtList paletteTag) {
        ArrayList<BlockState> palette = new ArrayList<>();
        for (int i = 0; i < paletteTag.size(); i++) {
            NbtCompound entry = paletteTag.getCompoundOrEmpty(i);
            String name = stringOf(entry, "Name", "minecraft:air");
            palette.add(PowerTracker.resolveBlockState(name, findTable(entry)));
        }
        return palette;
    }

    /** Vanilla structure (.nbt): size / palette / blocks[{pos,state}]. */
    private static PowerTracker parseVanillaNbt(Path path, NbtCompound root, String name, String author, String description) throws IOException {
        NbtList sizeTag = root.getListOrEmpty("size");
        int sx = intAt(sizeTag, 0, -1), sy = intAt(sizeTag, 1, -1), sz = intAt(sizeTag, 2, -1);
        if (sx <= 0 || sy <= 0 || sz <= 0) throw new IOException("В .nbt не указан размер");
        NbtList paletteTag = root.getListOrEmpty("palette");
        if (paletteTag.isEmpty() && root.contains("palettes")) {
            NbtList palettes = root.getListOrEmpty("palettes");
            if (!palettes.isEmpty() && palettes.get(0) instanceof NbtList first) paletteTag = first;
        }
        if (paletteTag.isEmpty()) throw new IOException("В .nbt не найдена палитра");
        List<BlockState> palette = parsePalette(paletteTag);
        ArrayList<PowerTracker.PositionEntry> entries = new ArrayList<>();
        NbtList blocks = root.getListOrEmpty("blocks");
        for (int i = 0; i < blocks.size(); i++) {
            NbtCompound block = blocks.getCompoundOrEmpty(i);
            NbtList pos = block.getListOrEmpty("pos");
            if (pos.size() < 3) continue;
            int stateIndex = block.getInt("state", -1);
            if (stateIndex < 0 || stateIndex >= palette.size()) continue;
            BlockState state = palette.get(stateIndex);
            if (state.isAir()) continue;
            entries.add(new PowerTracker.PositionEntry(
                BlockPos.ofFloored(intAt(pos, 0, 0), intAt(pos, 1, 0), intAt(pos, 2, 0)), state));
        }
        return new PowerTracker(name, author, description, path, true, "", sx, sy, 1, entries);
    }

    /** Sponge schematic (.schem): Palette (map name -> id) / Blocks[{Pos,State}] / block data as varints in newer versions handled as ints. */
    private static PowerTracker parseSpongeNbt(Path path, NbtCompound root, String name, String author, String description) throws IOException {
        NbtList sizeTag = root.getListOrEmpty("size");
        int sx = Math.max(1, intAt(sizeTag, 0, 1)), sy = Math.max(1, intAt(sizeTag, 1, 1)), sz = Math.max(1, intAt(sizeTag, 2, 1));
        NbtCompound paletteCompound = root.getCompoundOrEmpty("Palette");
        if (paletteCompound.isEmpty()) throw new IOException("В .schem не найдена палитра");
        ArrayList<BlockState> palette = new ArrayList<>();
        ArrayList<Integer> ids = new ArrayList<>();
        for (Map.Entry<String, NbtElement> entry : paletteCompound.entrySet()) {
            if (entry.getValue().asInt().isPresent()) {
                ids.add(entry.getValue().asInt().get());
                palette.add(PowerTracker.createBlockState(entry.getKey()));
            }
        }
        NbtCompound blocksCompound = root.getCompoundOrEmpty("Blocks");
        ArrayList<PowerTracker.PositionEntry> entries = new ArrayList<>();
        int maxId = ids.stream().mapToInt(Integer::intValue).max().orElse(-1);
        List<BlockState> byId = new ArrayList<>();
        for (int i = 0; i <= maxId; i++) byId.add(Blocks.AIR.getDefaultState());
        for (int i = 0; i < ids.size(); i++) byId.set(ids.get(i), palette.get(i));
        NbtList blockList = blocksCompound.getListOrEmpty("data");
        // Older Sponge variants store a list of Block compounds; both shapes are handled.
        if (!blockList.isEmpty() && blockList.get(0) instanceof NbtCompound) {
            for (int i = 0; i < blockList.size(); i++) {
                NbtCompound block = blockList.getCompoundOrEmpty(i);
                NbtList pos = block.getListOrEmpty("Pos");
                if (pos.size() < 3) continue;
                int stateIndex = block.getInt("State", -1);
                if (stateIndex < 0 || stateIndex >= byId.size()) continue;
                BlockState state = byId.get(stateIndex);
                if (state.isAir()) continue;
                entries.add(new PowerTracker.PositionEntry(
                    BlockPos.ofFloored(intAt(pos, 0, 0), intAt(pos, 1, 0), intAt(pos, 2, 0)), state));
            }
        } else {
            throw new IOException("Неподдерживаемый формат блоках .schem");
        }
        return new PowerTracker(name, author, description, path, true, "", sx, sy, 1, entries);
    }

    private static PowerTracker parseJson(Path path, String name, String author, String description) throws IOException {
        JsonObject root = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
        if (root.has("name")) name = root.get("name").getAsString();
        if (root.has("author")) author = root.get("author").getAsString();
        if (root.has("description")) description = root.get("description").getAsString();
        ArrayList<PowerTracker.PositionEntry> entries = new ArrayList<>();
        int maxX = 0, maxY = 0, maxZ = 0;
        if (root.has("blocks") && root.get("blocks").isJsonArray()) {
            for (JsonElement element : root.getAsJsonArray("blocks")) {
                JsonObject block = element.getAsJsonObject();
                int x = block.has("x") ? block.get("x").getAsInt() : 0;
                int y = block.has("y") ? block.get("y").getAsInt() : 0;
                int z = block.has("z") ? block.get("z").getAsInt() : 0;
                String blockId = block.has("block") ? block.get("block").getAsString() : "minecraft:air";
                LinkedHashMap<String, String> props = new LinkedHashMap<>();
                if (block.has("props") && block.get("props").isJsonObject()) {
                    for (Map.Entry<String, JsonElement> prop : block.getAsJsonObject("props").entrySet()) {
                        props.put(prop.getKey(), prop.getValue().getAsString());
                    }
                }
                BlockState state = PowerTracker.resolveBlockState(blockId, props);
                if (state.isAir()) continue;
                entries.add(new PowerTracker.PositionEntry(BlockPos.ofFloored(x, y, z), state));
                maxX = Math.max(maxX, x); maxY = Math.max(maxY, y); maxZ = Math.max(maxZ, z);
            }
        }
        return new PowerTracker(name, author, description, path, true, "", Math.max(1, maxX + 1), Math.max(1, maxY + 1), 1, entries);
    }

    public static PowerTracker formatPowerTracker(Path path) throws IOException {
        create();
        String fileName = path.getFileName().toString();
        String lower = fileName.toLowerCase(Locale.ROOT);
        JsonObject meta = readMeta(path);
        String name = meta.has("name") ? meta.get("name").getAsString() : stripExtension(fileName);
        String author = meta.has("author") ? meta.get("author").getAsString() : "";
        String description = meta.has("description") ? meta.get("description").getAsString() : "";
        if (lower.endsWith(".json")) return parseJson(path, name, author, description);
        if (lower.endsWith(".nbt")) return parseVanillaNbt(path, readCompoundTag(path), name, author, description);
        if (lower.endsWith(".schem")) return parseSpongeNbt(path, readCompoundTag(path), name, author, description);
        throw new IOException("Формат схемы не поддерживается: " + fileName);
    }

    public static PowerTracker computePowerTracker(NeizvestenEntry entry) throws IOException {
        return formatPowerTracker(entry.file());
    }

    private static JsonObject readMeta(Path path) {
        Path meta = path.resolveSibling(path.getFileName().toString() + ".meta.json");
        try {
            if (Files.exists(meta)) return JsonParser.parseString(Files.readString(meta, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException | IOException ignored) {
        }
        return new JsonObject();
    }

    private static String stripExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }

    public static String parseText(Path path) {
        return readMeta(path).has("name") ? readMeta(path).get("name").getAsString() : stripExtension(path.getFileName().toString());
    }

    public static Path findPath(String text) {
        if (text == null || text.isBlank()) return null;
        create();
        for (NeizvestenEntry entry : parseItems()) {
            if (entry.displayName().equalsIgnoreCase(text) || entry.file().getFileName().toString().equalsIgnoreCase(text)) {
                return entry.file();
            }
        }
        return SCHEMATICS.resolve(text);
    }

    public static NeizvestenEntry parseNeizvestenEntry(Path path) {
        try {
            JsonObject meta = readMeta(path);
            String fileName = path.getFileName().toString();
            boolean shared = path.startsWith(PATH);
            Path relative;
            try {
                relative = SCHEMATICS.relativize(path);
            } catch (IllegalArgumentException ex) {
                relative = path;
            }
            String format = fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
            return new NeizvestenEntry(path, relative.toString(), meta.has("name") ? meta.get("name").getAsString() : fileName,
                meta.has("author") ? meta.get("author").getAsString() : "", meta.has("description") ? meta.get("description").getAsString() : "",
                shared, format, Files.size(path), Files.getLastModifiedTime(path).toMillis());
        } catch (IOException ex) {
            return new NeizvestenEntry(path, path.getFileName().toString(), path.getFileName().toString(), "", "", path.startsWith(PATH), "", 0L, 0L);
        }
    }

    public static List<NeizvestenEntry> parseItems() {
        create();
        ArrayList<NeizvestenEntry> entries = new ArrayList<>();
        try (Stream<Path> stream = Files.walk(SCHEMATICS)) {
            stream.filter(Files::isRegularFile)
                .filter(path -> {
                    String lower = path.getFileName().toString().toLowerCase(Locale.ROOT);
                    return lower.endsWith(".json") && !lower.endsWith(".meta.json") || lower.endsWith(".nbt")
                        || lower.endsWith(".schem") || lower.endsWith(".schematic") || lower.endsWith(".litematic");
                })
                .sorted(Comparator.comparing(path -> path.getFileName().toString(), String.CASE_INSENSITIVE_ORDER))
                .forEach(path -> entries.add(parseNeizvestenEntry(path)));
        } catch (IOException ignored) {
        }
        return entries;
    }

    public static NeizvestenEntry resolveNeizvestenEntry(PowerTracker tracker, String author) throws IOException {
        Files.createDirectories(PATH);
        String base = tracker.getPath() != null ? stripExtension(tracker.getPath().getFileName().toString()) : tracker.readText();
        Path target = PATH.resolve(base + ".json");
        JsonObject out = new JsonObject();
        out.addProperty("name", tracker.readText());
        out.addProperty("author", author == null ? "" : author);
        out.addProperty("description", tracker.getTitle());
        JsonArray blocks = new JsonArray();
        for (PowerTracker.PositionEntry entry : tracker.getPositionEntryList()) {
            JsonObject block = new JsonObject();
            block.addProperty("x", entry.pos().getX());
            block.addProperty("y", entry.pos().getY());
            block.addProperty("z", entry.pos().getZ());
            block.addProperty("block", net.minecraft.registry.Registries.BLOCK.getId(entry.state().getBlock()).toString());
            blocks.add(block);
        }
        out.add("blocks", blocks);
        Files.writeString(target, GSON.toJson(out), StandardCharsets.UTF_8);
        return parseNeizvestenEntry(target);
    }
}
