package realclient.module.impl.delta.friend;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.List;

/** Direct FriendProcessor/FriendConstructor port with legacy-file migration. */
public final class DeltaFriendProcessor {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final File FILE = new File(MinecraftClient.getInstance().runDirectory,
            "configs/general/friends.json");
    private static final File LEGACY_FILE = new File(MinecraftClient.getInstance().runDirectory,
            "realclient/friends.json");
    public static final DeltaFriendProcessor INSTANCE = new DeltaFriendProcessor();
    private final List<DeltaFriendConstructor> friends = new ArrayList<>();
    private Runnable changeCallback;

    private DeltaFriendProcessor() {
        load();
    }

    public synchronized List<DeltaFriendConstructor> friends() {
        return new ArrayList<>(friends);
    }

    public synchronized void add(String name) {
        if (name != null && !contains(name)) friends.add(new DeltaFriendConstructor(name));
    }

    public synchronized void remove(String name) {
        if (name != null) friends.removeIf(friend -> friend.name().equalsIgnoreCase(name));
    }

    public synchronized boolean contains(String name) {
        return name != null && friends.stream().anyMatch(friend -> friend.name().equalsIgnoreCase(name));
    }

    public synchronized void clear() {
        friends.clear();
    }

    public synchronized void save() {
        try {
            File parent = FILE.getParentFile();
            if (parent != null) parent.mkdirs();
            JsonArray array = new JsonArray();
            for (DeltaFriendConstructor friend : friends) {
                JsonObject object = new JsonObject();
                object.addProperty("name", friend.name());
                array.add(object);
            }
            try (FileWriter writer = new FileWriter(FILE)) {
                GSON.toJson(array, writer);
            }
        } catch (Exception exception) {
            System.err.println("Failed to save friends: " + exception.getMessage());
        }
        if (changeCallback != null) changeCallback.run();
    }

    public synchronized void setChangeCallback(Runnable callback) {
        changeCallback = callback;
    }

    private synchronized void load() {
        File source = FILE.exists() ? FILE : LEGACY_FILE;
        if (!source.exists()) {
            save();
            return;
        }
        try (FileReader reader = new FileReader(source)) {
            JsonElement root = GSON.fromJson(reader, JsonElement.class);
            if (root == null || !root.isJsonArray()) return;
            for (JsonElement element : root.getAsJsonArray()) {
                String name = null;
                if (element.isJsonObject() && element.getAsJsonObject().has("name")) {
                    name = element.getAsJsonObject().get("name").getAsString();
                } else if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
                    name = element.getAsString();
                }
                if (name != null && !name.isEmpty() && !contains(name)) {
                    friends.add(new DeltaFriendConstructor(name));
                }
            }
            if (!FILE.equals(source)) save();
        } catch (Exception exception) {
            System.err.println("Failed to load friends: " + exception.getMessage());
        }
    }
}
