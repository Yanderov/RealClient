package realclient.wui.api.storages.implement;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import realclient.wui.api.utils.draggable.Draggable;

/** HUD element positions of the wonderful HUD, saved to hud_positions.json in the client data folder. */
public class DragStorage {
    public static HashMap<String, Draggable> draggables = new HashMap<>();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static JsonObject saved;

    private static File file() {
        return new File(realclient.utils.config.RealClientPaths.dataDirectory(), "hud_positions.json");
    }

    private static JsonObject saved() {
        if (saved == null) {
            saved = new JsonObject();
            try {
                File file = file();
                if (file.exists()) {
                    saved = JsonParser.parseString(Files.readString(file.toPath(), StandardCharsets.UTF_8)).getAsJsonObject();
                }
            } catch (Exception ignored) {
                saved = new JsonObject();
            }
        }
        return saved;
    }

    public static void applySaved(Draggable draggable) {
        JsonObject all = saved();
        if (!all.has(draggable.getName())) return;
        JsonObject pos = all.getAsJsonObject(draggable.getName());
        if (pos.has("x")) draggable.setX(pos.get("x").getAsFloat());
        if (pos.has("y")) draggable.setY(pos.get("y").getAsFloat());
    }

    /** Current positions, written into the active config next to the main HUD positions. */
    public static JsonObject snapshot() {
        JsonObject all = new JsonObject();
        for (Map.Entry<String, Draggable> entry : draggables.entrySet()) {
            JsonObject pos = new JsonObject();
            pos.addProperty("x", entry.getValue().getX());
            pos.addProperty("y", entry.getValue().getY());
            all.add(entry.getKey(), pos);
        }
        return all;
    }

    /** Applies positions stored in a config and keeps hud_positions.json in step with them. */
    public static void applyConfig(JsonObject positions) {
        if (positions == null) return;
        JsonObject all = saved();
        for (String name : positions.keySet()) {
            if (!positions.get(name).isJsonObject()) continue;
            JsonObject pos = positions.getAsJsonObject(name);
            all.add(name, pos);
            Draggable draggable = draggables.get(name);
            if (draggable == null) continue;
            if (pos.has("x")) draggable.setX(pos.get("x").getAsFloat());
            if (pos.has("y")) draggable.setY(pos.get("y").getAsFloat());
        }
    }

    public static void save() {
        JsonObject all = saved();
        for (Map.Entry<String, Draggable> entry : draggables.entrySet()) {
            JsonObject pos = new JsonObject();
            pos.addProperty("x", entry.getValue().getX());
            pos.addProperty("y", entry.getValue().getY());
            all.add(entry.getKey(), pos);
        }
        try {
            File file = file();
            File parent = file.getParentFile();
            if (parent != null) parent.mkdirs();
            Files.writeString(file.toPath(), GSON.toJson(all), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }
}
