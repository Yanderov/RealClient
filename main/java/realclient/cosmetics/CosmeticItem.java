package realclient.cosmetics;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.util.Identifier;

/** One entry of the cosmetics catalog. */
public final class CosmeticItem {
    public final String id;
    public final String slot;
    public final String name;
    /** wear, pet, character, cape, grip (held, placed like the vanilla item) or java (held, own display). */
    public final String kind;
    public final int frames;
    public final int ticks;
    private final String mesh;
    private final String texture;
    private final String icon;
    private final JsonObject extra;
    private CosmeticMesh loaded;
    private boolean failed;

    CosmeticItem(JsonObject json) {
        this.id = json.get("id").getAsString();
        this.slot = json.get("s").getAsString();
        this.name = json.get("n").getAsString();
        this.kind = json.get("k").getAsString();
        this.mesh = json.has("m") ? json.get("m").getAsString() : null;
        this.texture = json.get("t").getAsString();
        this.icon = json.get("i").getAsString();
        this.frames = json.has("f") ? json.get("f").getAsInt() : 1;
        this.ticks = json.has("d") ? json.get("d").getAsInt() : 2;
        this.extra = json.has("x") ? json.getAsJsonObject("x") : new JsonObject();
    }

    public Identifier texture() {
        return Identifier.of("realclient", "cosmetics/pack/tex/" + this.texture + ".png");
    }

    public Identifier icon() {
        return Identifier.of("realclient", "cosmetics/pack/icon/" + this.icon + ".png");
    }

    String textureHash() {
        return this.texture;
    }

    public boolean isHeld() {
        return this.kind.equals("grip") || this.kind.equals("java");
    }

    /** The geometry, read on first use; null for capes and unreadable files. */
    public synchronized CosmeticMesh mesh() {
        if (this.loaded == null && !this.failed && this.mesh != null) {
            this.loaded = CosmeticMesh.load("assets/realclient/cosmetics/pack/mesh/" + this.mesh + ".json");
            this.failed = this.loaded == null;
        }
        return this.loaded;
    }

    float number(String key, float fallback) {
        return this.extra.has(key) ? this.extra.get(key).getAsFloat() : fallback;
    }

    boolean flag(String key) {
        return this.extra.has(key) && this.extra.get(key).getAsBoolean();
    }

    float[] values(String key) {
        return this.extra.has(key) ? floats(this.extra.getAsJsonArray(key)) : null;
    }

    /** rotation, translation, scale of a held "java" model for the hand, or null. */
    float[] display(String context) {
        if (!this.extra.has("display")) return null;
        JsonObject display = this.extra.getAsJsonObject("display");
        return display.has(context) ? floats(display.getAsJsonArray(context)) : null;
    }

    /** Extra rotation (radians) of a body part while a character is worn. */
    float[] pose(String part) {
        if (!this.extra.has("pose")) return null;
        JsonObject pose = this.extra.getAsJsonObject("pose");
        return pose.has(part) ? floats(pose.getAsJsonArray(part)) : null;
    }

    private static float[] floats(JsonArray array) {
        float[] out = new float[array.size()];
        for (int i = 0; i < out.length; i++) out[i] = array.get(i).getAsFloat();
        return out;
    }
}
