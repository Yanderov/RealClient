package realclient.module.impl.misc;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import java.nio.charset.StandardCharsets;
import net.minecraft.resource.PackVersion;
import net.minecraft.resource.ResourceType;
import net.minecraft.resource.metadata.PackOverlaysMetadata;
import net.minecraft.resource.metadata.PackResourceMetadata;

public final class RwFixerPackState {
    private static final JsonObject JSON = JsonParser.parseString(
            "{\n  \"translation\": [0.5, 0.0, 0.5],\n  \"left_rotation\": [1.0, 0.0, 0.0, -0.0],\n  \"scale\": [1.0, 1.0, 1.0],\n  \"right_rotation\": [0.0, 0.0, 0.0, 1.0]\n}\n"
        )
        .getAsJsonObject();

    public static byte[] parse(byte[] bytes) {
        JsonElement json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
        return isJsonValid(json) ? json.toString().getBytes(StandardCharsets.UTF_8) : bytes;
    }

    public static String resolveText(String text) {
        return "RwFixed-r5-" + text + ".zip";
    }

    private static int calculateJsonElement(JsonElement json) {
        return json instanceof JsonArray jsonArray ? jsonArray.get(0).getAsInt() : json.getAsInt();
    }

    public static boolean isBytesValid(byte[] bytes) {
        try {
            JsonObject json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject otherJson = json.getAsJsonObject("pack");
            boolean flag = json.has("dimasik_rwfixer_revision")
                && json.get("dimasik_rwfixer_revision").getAsInt() == 5
                && otherJson.get("min_format").getAsInt() == 88
                && otherJson.get("max_format").getAsInt() == 88;
            if (flag) {
                parseJson(json);
            }

            return flag;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    public static byte[] parseBytes(byte[] bytes) {
        JsonObject json;
        try {
            json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException ex) {
            return parseBytes();
        }

        return computeBytes(json);
    }

    private static JsonObject resolveJsonObject(JsonObject json, String text) {
        if (json.get(text) instanceof JsonObject otherJson) {
            return otherJson;
        } else {
            JsonObject nextJson = new JsonObject();
            json.add(text, nextJson);
            return nextJson;
        }
    }

    private static JsonElement computeJson(JsonElement json, String text) {
        if (json instanceof JsonObject otherJson && otherJson.has(text)) {
            return otherJson.get(text).deepCopy();
        } else if (json != null && json.isJsonPrimitive()) {
            return json.deepCopy();
        } else {
            return json instanceof JsonArray jsonArray && !jsonArray.isEmpty()
                ? jsonArray.get("min_inclusive".equals(text) ? 0 : jsonArray.size() - 1).deepCopy()
                : new JsonPrimitive(88);
        }
    }

    public static byte[] parseBytes() {
        JsonObject json = JsonParser.parseString(
                "{\n  \"pack\": {\"description\": \"ReallyWorld 26.2\"},\n  \"overlays\": {\"entries\": [{\"directory\": \"1_21_2\"}]},\n  \"sodium\": {\n    \"ignored_shaders\": [\n      \"rendertype_entity_translucent.fsh\",\n      \"rendertype_entity_translucent.vsh\"\n    ]\n  }\n}\n"
            )
            .getAsJsonObject();
        return computeBytes(json);
    }

    public static boolean isTextValid(String text) {
        return text.matches("(?:.*/)?assets/[^/]+/items/.+\\.json");
    }

    private static void parseJson(JsonObject json) {
        PackResourceMetadata.CLIENT_RESOURCES_SERIALIZER.codec().parse(JsonOps.INSTANCE, json.get("pack")).getOrThrow(IllegalArgumentException::new);
        if (json.has("overlays")) {
            PackOverlaysMetadata.CLIENT_RESOURCES_SERIALIZER.codec().parse(JsonOps.INSTANCE, json.get("overlays")).getOrThrow(IllegalArgumentException::new);
        }
    }

    private RwFixerPackState() {
    }

    private static byte[] computeBytes(JsonObject json) {
        JsonObject otherJson = resolveJsonObject(json, "pack");
        if (!otherJson.has("description")) {
            otherJson.addProperty("description", "ReallyWorld 26.2 (RwFixed)");
        }

        otherJson.remove("pack_format");
        otherJson.remove("supported_formats");
        otherJson.addProperty("min_format", 88);
        otherJson.addProperty("max_format", 88);
        if (json.get("overlays") instanceof JsonObject nextJson && nextJson.get("entries") instanceof JsonArray jsonArray) {
            boolean flag = false;

            for (JsonElement prevJson : jsonArray) {
                if (prevJson instanceof JsonObject curJson) {
                    JsonElement tmpJson = curJson.get("formats");
                    if (!curJson.has("min_format")) {
                        curJson.add("min_format", computeJson(tmpJson, "min_inclusive"));
                    }

                    if (!curJson.has("max_format")) {
                        curJson.add("max_format", computeJson(tmpJson, "max_inclusive"));
                    }

                    flag |= calculateJsonElement(curJson.get("min_format")) <= PackVersion.getLastOldPackVersion(ResourceType.CLIENT_RESOURCES);
                }
            }

            for (JsonElement altJson : jsonArray) {
                if (altJson instanceof JsonObject subJson) {
                    if (flag) {
                        JsonObject srcJson = new JsonObject();
                        srcJson.addProperty("min_inclusive", calculateJsonElement(subJson.get("min_format")));
                        srcJson.addProperty("max_inclusive", calculateJsonElement(subJson.get("max_format")));
                        subJson.add("formats", srcJson);
                    } else {
                        subJson.remove("formats");
                    }
                }
            }
        }

        JsonObject dstJson = resolveJsonObject(json, "sodium");
        JsonArray otherJsonArray = dstJson.get("ignored_shaders") instanceof JsonArray nextJsonArray ? nextJsonArray : new JsonArray();

        for (String text : new String[]{"rendertype_entity_translucent.fsh", "rendertype_entity_translucent.vsh"}) {
            JsonPrimitive jsonPrimitive = new JsonPrimitive(text);
            if (!otherJsonArray.contains(jsonPrimitive)) {
                otherJsonArray.add(jsonPrimitive);
            }
        }

        dstJson.add("ignored_shaders", otherJsonArray);
        json.addProperty("dimasik_rwfixer_revision", 5);
        parseJson(json);
        return json.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static boolean isJsonValid(JsonElement json) {
        boolean flag = false;
        if (json.isJsonArray()) {
            for (JsonElement otherJson : json.getAsJsonArray()) {
                flag |= isJsonValid(otherJson);
            }
        } else if (json.isJsonObject()) {
            JsonObject nextJson = json.getAsJsonObject();
            if (isJsonValid(nextJson, "type", "special") && nextJson.get("model") instanceof JsonObject prevJson) {
                if (isJsonValid(prevJson, "type", "head") && isJsonValid(prevJson, "kind", "player")) {
                    prevJson.addProperty("type", "minecraft:player_head");
                    flag = true;
                }

                if (isJsonValid(prevJson, "type", "player_head")) {
                    flag |= prevJson.remove("kind") != null;
                    if (!nextJson.has("transformation")) {
                        nextJson.add("transformation", JSON.deepCopy());
                        flag = true;
                    }
                }
            }

            if (isJsonValid(nextJson, "type", "range_dispatch") && isJsonValid(nextJson, "property", "custom_model_data") && !nextJson.has("index")) {
                nextJson.addProperty("index", 0);
                flag = true;
            }

            for (JsonElement curJson : nextJson.asMap().values()) {
                flag |= isJsonValid(curJson);
            }
        }

        return flag;
    }

    private static boolean isJsonValid(JsonObject json, String text, String otherText) {
        JsonElement otherJson = json.get(text);
        return otherJson != null && otherJson.isJsonPrimitive() && (otherText.equals(otherJson.getAsString()) || ("minecraft:" + otherText).equals(otherJson.getAsString()));
    }
}
