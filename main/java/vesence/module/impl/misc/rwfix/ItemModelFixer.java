package vesence.module.impl.misc.rwfix;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.nio.charset.StandardCharsets;

/**
 * JSON-level pack.mcmeta / item-model fixes ported from Dimasik's RWFixer ItemModelFixer,
 * adapted to this client's mappings (no Mojang pack-metadata codec classes here).
 */
public final class ItemModelFixer {
    private static final int PACK_FORMAT = 88;
    private static final int REVISION = 3;
    private static final String ASSETS_ITEMS_JSON = "(?:.*/)?assets/[^/]+/items/.+\\.json";
    private static final JsonObject HEAD_TRANSFORMATION = JsonParser.parseString("""
            {
              "translation": [0.5, 0.0, 0.5],
              "left_rotation": [1.0, 0.0, 0.0, -0.0],
              "scale": [1.0, 1.0, 1.0],
              "right_rotation": [0.0, 0.0, 0.0, 1.0]
            }
            """).getAsJsonObject();
    private static final String DEFAULT_PACK_MCMETA = """
            {
              "pack": {"description": "ReallyWorld 26.2 (Dimasik fixed)"},
              "overlays": {"entries": [{"directory": "1_21_2"}]},
              "sodium": {
                "ignored_shaders": [
                  "rendertype_entity_translucent.fsh",
                  "rendertype_entity_translucent.vsh"
                ]
              }
            }
            """;

    private ItemModelFixer() {
    }

    /** True when the pack already carries our revision marker at format 88. */
    public static boolean needsFix(byte[] bytes) {
        try {
            JsonObject root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject pack = root.getAsJsonObject("pack");
            return root.has("dimasik_rwfixer_revision")
                    && root.get("dimasik_rwfixer_revision").getAsInt() == REVISION
                    && pack.get("min_format").getAsInt() == PACK_FORMAT
                    && pack.get("max_format").getAsInt() == PACK_FORMAT;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    public static byte[] buildPack() {
        return buildPackMcmeta(JsonParser.parseString(DEFAULT_PACK_MCMETA).getAsJsonObject());
    }

    public static byte[] fixModel(byte[] bytes) {
        JsonObject root;
        try {
            root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException ignored) {
            return buildPack();
        }
        return buildPackMcmeta(root);
    }

    public static byte[] fixModel2(byte[] bytes) {
        JsonElement element = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
        return fixModel(element) ? element.toString().getBytes(StandardCharsets.UTF_8) : bytes;
    }

    public static boolean isItemModel(String entryName) {
        return entryName.matches(ASSETS_ITEMS_JSON);
    }

    public static String identity(String sha1Hex) {
        return sha1Hex;
    }

    private static boolean fixModel(JsonElement element) {
        boolean changed = false;
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                changed |= fixModel(child);
            }
        } else if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            if (matchesValue(object, "type", "special") && object.get("model") instanceof JsonObject model) {
                if (matchesValue(model, "type", "head") && matchesValue(model, "kind", "player")) {
                    model.addProperty("type", "minecraft:player_head");
                    changed = true;
                }
                if (matchesValue(model, "type", "player_head")) {
                    changed |= model.remove("kind") != null;
                    if (!object.has("transformation")) {
                        object.add("transformation", HEAD_TRANSFORMATION.deepCopy());
                        changed = true;
                    }
                }
            }
            if (matchesValue(object, "type", "range_dispatch")
                    && matchesValue(object, "property", "custom_model_data") && !object.has("index")) {
                object.addProperty("index", 0);
                changed = true;
            }
            for (JsonElement child : object.asMap().values()) {
                changed |= fixModel(child);
            }
        }
        return changed;
    }

    private static byte[] buildPackMcmeta(JsonObject root) {
        JsonObject pack = getOrCreateObject(root, "pack");
        if (!pack.has("description")) {
            pack.addProperty("description", "ReallyWorld 26.2 (RwFixed)");
        }
        pack.remove("pack_format");
        pack.remove("supported_formats");
        pack.addProperty("min_format", PACK_FORMAT);
        pack.addProperty("max_format", PACK_FORMAT);

        if (root.get("overlays") instanceof JsonObject overlays
                && overlays.get("entries") instanceof JsonArray entries) {
            boolean convertFormats = false;
            for (JsonElement entry : entries) {
                if (entry instanceof JsonObject overlay) {
                    JsonElement formats = overlay.get("formats");
                    if (!overlay.has("min_format")) {
                        overlay.add("min_format", copyChild(formats, "min_inclusive"));
                    }
                    if (!overlay.has("max_format")) {
                        overlay.add("max_format", copyChild(formats, "max_inclusive"));
                    }
                    convertFormats |= readInt(overlay.get("min_format")) <= PACK_FORMAT;
                }
            }
            for (JsonElement entry : entries) {
                if (entry instanceof JsonObject overlay) {
                    if (convertFormats) {
                        JsonObject range = new JsonObject();
                        range.addProperty("min_inclusive", readInt(overlay.get("min_format")));
                        range.addProperty("max_inclusive", readInt(overlay.get("max_format")));
                        overlay.add("formats", range);
                    } else {
                        overlay.remove("formats");
                    }
                }
            }
        }

        JsonObject sodium = getOrCreateObject(root, "sodium");
        JsonArray ignored = sodium.get("ignored_shaders") instanceof JsonArray array
                ? array : new JsonArray();
        for (String shader : new String[]{"rendertype_entity_translucent.fsh", "rendertype_entity_translucent.vsh"}) {
            JsonPrimitive value = new JsonPrimitive(shader);
            if (!ignored.contains(value)) ignored.add(value);
        }
        sodium.add("ignored_shaders", ignored);
        root.addProperty("dimasik_rwfixer_revision", REVISION);
        return root.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static JsonElement copyChild(JsonElement formats, String key) {
        if (formats instanceof JsonObject object && object.has(key)) {
            return object.get(key).deepCopy();
        }
        if (formats != null && formats.isJsonPrimitive()) {
            return formats.deepCopy();
        }
        if (formats instanceof JsonArray array && !array.isEmpty()) {
            return array.get("min_inclusive".equals(key) ? 0 : array.size() - 1).deepCopy();
        }
        return new JsonPrimitive(PACK_FORMAT);
    }

    private static boolean matchesValue(JsonObject object, String key, String expected) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() && expected.equals(value.getAsString());
    }

    private static JsonObject getOrCreateObject(JsonObject object, String key) {
        if (object.get(key) instanceof JsonObject child) return child;
        JsonObject created = new JsonObject();
        object.add(key, created);
        return created;
    }

    private static int readInt(JsonElement element) {
        return element instanceof JsonArray array ? array.get(0).getAsInt() : element.getAsInt();
    }
}
