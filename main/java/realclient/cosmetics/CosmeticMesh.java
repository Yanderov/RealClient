package realclient.cosmetics;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Bones with ready quads in player-model space (Y down, one unit is one block). A bone is placed as
 * parent × [body part] × matrix × translate × rotateZYX × scale.
 */
public final class CosmeticMesh {
    private static final class Bone {
        int parent = -1;
        int anchor = -1;
        Matrix4f matrix;
        final float[] move = new float[3];
        final float[] turn = new float[3];
        /** 4 vertices × (x, y, z, u, v) per quad. */
        float[] quads = new float[0];
        float[] normals = new float[0];
        boolean head;
    }

    /** Keyframes [time, x, y, z] of one channel: rotation, position, scale. */
    private record Channels(float[][] rotation, float[][] position, float[][] scale) {
    }

    public static final class Clip {
        private final float length;
        private final boolean loop;
        private final Map<Integer, Channels> bones = new HashMap<>();

        private Clip(float length, boolean loop) {
            this.length = length;
            this.loop = loop;
        }
    }

    private final Bone[] bones;
    private final Clip idle;
    private final Clip walk;

    private CosmeticMesh(Bone[] bones, Clip idle, Clip walk) {
        this.bones = bones;
        this.idle = idle;
        this.walk = walk;
    }

    public Clip clip(boolean walking) {
        return walking && this.walk != null ? this.walk : this.idle;
    }

    static CosmeticMesh load(String path) {
        try (InputStream stream = CosmeticMesh.class.getClassLoader().getResourceAsStream(path)) {
            if (stream == null) return null;
            JsonObject json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray list = json.getAsJsonArray("b");
            Bone[] bones = new Bone[list.size()];
            for (int i = 0; i < bones.length; i++) bones[i] = bone(list.get(i).getAsJsonObject());
            Clip idle = null;
            Clip walk = null;
            if (json.has("c")) {
                JsonObject clips = json.getAsJsonObject("c");
                if (clips.has("idle")) idle = clip(clips.getAsJsonObject("idle"));
                if (clips.has("walk")) walk = clip(clips.getAsJsonObject("walk"));
            }
            return new CosmeticMesh(bones, idle, walk);
        } catch (Exception error) {
            System.err.println("[Cosmetics] failed to read " + path + ": " + error);
            return null;
        }
    }

    private static Bone bone(JsonObject json) {
        Bone bone = new Bone();
        bone.parent = json.get("p").getAsInt();
        if (json.has("a")) bone.anchor = json.get("a").getAsInt();
        if (json.has("m")) {
            JsonArray m = json.getAsJsonArray("m");
            // three rows of four values
            bone.matrix = new Matrix4f(
                    m.get(0).getAsFloat(), m.get(4).getAsFloat(), m.get(8).getAsFloat(), 0,
                    m.get(1).getAsFloat(), m.get(5).getAsFloat(), m.get(9).getAsFloat(), 0,
                    m.get(2).getAsFloat(), m.get(6).getAsFloat(), m.get(10).getAsFloat(), 0,
                    m.get(3).getAsFloat(), m.get(7).getAsFloat(), m.get(11).getAsFloat(), 1);
        }
        if (json.has("o")) fill(bone.move, json.getAsJsonArray("o"));
        if (json.has("r")) fill(bone.turn, json.getAsJsonArray("r"));
        bone.head = json.has("h");
        if (json.has("q")) {
            JsonArray q = json.getAsJsonArray("q");
            bone.quads = new float[q.size()];
            for (int i = 0; i < bone.quads.length; i++) bone.quads[i] = q.get(i).getAsFloat();
            bone.normals = normals(bone.quads);
        }
        return bone;
    }

    private static float[] normals(float[] q) {
        float[] out = new float[q.length / 20 * 3];
        Vector3f a = new Vector3f();
        Vector3f b = new Vector3f();
        for (int quad = 0; quad < q.length / 20; quad++) {
            int at = quad * 20;
            a.set(q[at + 10] - q[at], q[at + 11] - q[at + 1], q[at + 12] - q[at + 2]);
            b.set(q[at + 15] - q[at + 5], q[at + 16] - q[at + 6], q[at + 17] - q[at + 7]);
            a.cross(b);
            if (a.lengthSquared() < 1.0E-12F) a.set(0, -1, 0);
            a.normalize();
            out[quad * 3] = a.x;
            out[quad * 3 + 1] = a.y;
            out[quad * 3 + 2] = a.z;
        }
        return out;
    }

    private static void fill(float[] target, JsonArray source) {
        for (int i = 0; i < Math.min(target.length, source.size()); i++) target[i] = source.get(i).getAsFloat();
    }

    private static Clip clip(JsonObject json) {
        Clip clip = new Clip(Math.max(0.05F, json.get("l").getAsFloat()), json.get("loop").getAsBoolean());
        for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("b").entrySet()) {
            JsonObject data = entry.getValue().getAsJsonObject();
            clip.bones.put(Integer.parseInt(entry.getKey()),
                    new Channels(frames(data, "r"), frames(data, "p"), frames(data, "s")));
        }
        return clip;
    }

    private static float[][] frames(JsonObject data, String key) {
        if (!data.has(key)) return null;
        JsonArray list = data.getAsJsonArray(key);
        float[][] out = new float[list.size()][4];
        for (int i = 0; i < out.length; i++) fill(out[i], list.get(i).getAsJsonArray());
        return out;
    }

    private static void sample(float[][] frames, float time, float[] out) {
        int next = 0;
        while (next < frames.length && frames[next][0] < time) next++;
        float[] after = frames[Math.min(next, frames.length - 1)];
        float[] before = frames[Math.max(0, Math.min(next, frames.length) - 1)];
        float span = after[0] - before[0];
        float part = span <= 0.0F ? 0.0F : Math.max(0.0F, Math.min(1.0F, (time - before[0]) / span));
        for (int i = 0; i < 3; i++) out[i] = before[i + 1] + (after[i + 1] - before[i + 1]) * part;
    }

    /**
     * @param base    where the model origin is
     * @param anchors transforms of head, body, arms and legs, or null when nothing hangs on the body
     * @param seconds animation time
     * @param headYaw radians added to the bone named "head" (pets look around)
     */
    public void render(VertexConsumer vertices, Matrix4f base, Matrix4f[] anchors, Clip clip, float seconds,
                       float headYaw, float headPitch, int light, float vScale, float vOffset,
                       float modelScale) {
        Matrix4f[] world = new Matrix4f[this.bones.length];
        float[] rotate = new float[3];
        float[] move = new float[3];
        float[] grow = new float[3];
        Vector3f point = new Vector3f();
        Vector3f normal = new Vector3f();
        Matrix3f normalMatrix = new Matrix3f();
        float time = clip == null ? 0.0F : clip.loop ? seconds % clip.length : Math.min(seconds, clip.length);
        for (int index = 0; index < this.bones.length; index++) {
            Bone bone = this.bones[index];
            Matrix4f matrix = new Matrix4f(bone.parent >= 0 && bone.parent < index ? world[bone.parent] : base);
            if (bone.parent < 0 && bone.anchor >= 0 && anchors != null) matrix.mul(anchors[bone.anchor]);
            if (bone.matrix != null) matrix.mul(bone.matrix);
            rotate[0] = bone.turn[0];
            rotate[1] = bone.turn[1];
            rotate[2] = bone.turn[2];
            move[0] = bone.move[0];
            move[1] = bone.move[1];
            move[2] = bone.move[2];
            grow[0] = grow[1] = grow[2] = 1.0F;
            Channels channels = clip == null ? null : clip.bones.get(index);
            if (channels != null) {
                float[] value = new float[3];
                if (channels.rotation() != null) {
                    sample(channels.rotation(), time, value);
                    for (int i = 0; i < 3; i++) rotate[i] += value[i];
                }
                if (channels.position() != null) {
                    sample(channels.position(), time, value);
                    for (int i = 0; i < 3; i++) move[i] += value[i];
                }
                if (channels.scale() != null) sample(channels.scale(), time, grow);
            }
            if (bone.head) {
                rotate[0] += headPitch;
                rotate[1] += headYaw;
            }
            matrix.translate(move[0], move[1], move[2]).rotateZYX(rotate[2], rotate[1], rotate[0]).scale(grow[0], grow[1], grow[2]);
            // User size is applied to roots only: after the anchor/placement transform so the model
            // grows in place, and once per hierarchy so children are not scaled twice.
            boolean root = !(bone.parent >= 0 && bone.parent < index);
            if (root && modelScale != 1.0F) matrix.scale(modelScale);
            world[index] = matrix;
            if (bone.quads.length == 0) continue;
            matrix.normal(normalMatrix);
            float[] q = bone.quads;
            for (int quad = 0; quad < q.length / 20; quad++) {
                normalMatrix.transform(bone.normals[quad * 3], bone.normals[quad * 3 + 1], bone.normals[quad * 3 + 2], normal);
                if (normal.lengthSquared() > 1.0E-12F) normal.normalize();
                for (int corner = 0; corner < 4; corner++) {
                    int at = quad * 20 + corner * 5;
                    matrix.transformPosition(q[at], q[at + 1], q[at + 2], point);
                    vertices.vertex(point.x, point.y, point.z, -1, q[at + 3], q[at + 4] * vScale + vOffset,
                            OverlayTexture.DEFAULT_UV, light, normal.x, normal.y, normal.z);
                }
            }
        }
    }
}
