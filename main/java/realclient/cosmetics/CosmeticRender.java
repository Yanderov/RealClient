package realclient.cosmetics;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.render.model.json.Transformation;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemDisplayContext;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** Places and submits cosmetics: on the player's body, beside the player, and in the hand. */
public final class CosmeticRender {
    private static final String[] PARTS = {"head", "body", "right_arm", "left_arm", "right_leg", "left_leg"};
    private static final float TO_RADIANS = (float) (Math.PI / 180.0);

    private CosmeticRender() {
    }

    public static void player(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                              PlayerEntityRenderState state, PlayerEntityModel model) {
        CosmeticItem character = Cosmetics.active("character");
        Matrix4f[] anchors = anchors(model, character);
        for (CosmeticItem item : Cosmetics.allWorn()) {
            if (item.isHeld() || item.kind.equals("cape") || !Cosmetics.visible()) continue;
            if (item.kind.equals("pet")) pet(matrices, queue, light, state, item);
            else submit(matrices, queue, light, state, item, anchors);
        }
    }

    private static Matrix4f[] anchors(PlayerEntityModel model, CosmeticItem character) {
        ModelPart[] parts = {model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg};
        Matrix4f[] out = new Matrix4f[parts.length];
        for (int i = 0; i < parts.length; i++) {
            MatrixStack stack = new MatrixStack();
            parts[i].applyTransform(stack);
            out[i] = new Matrix4f(stack.peek().getPositionMatrix());
            float[] pose = character == null ? null : character.pose(PARTS[i]);
            if (pose != null) out[i].rotateZYX(pose[2], pose[1], pose[0]);
        }
        return out;
    }

    private static float seconds(PlayerEntityRenderState state) {
        return state.age / 20.0F;
    }

    private static void submit(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                               PlayerEntityRenderState state, CosmeticItem item, Matrix4f[] anchors) {
        CosmeticMesh mesh = item.mesh();
        if (mesh == null) return;
        float seconds = seconds(state);
        CosmeticMesh.Clip clip = mesh.clip(state.limbSwingAmplitude > 0.1F);
        float frameScale = 1.0F / item.frames;
        float offset = frameScale * ((int) (state.age / Math.max(1, item.ticks)) % item.frames);
        float bob = item.flag("bob") ? (float) Math.sin(seconds * 2.4F) * 0.035F : 0.0F;
        float modelScale = Cosmetics.scaleOf(item);
        matrices.push();
        matrices.translate(0.0F, bob, 0.0F);
        queue.submitCustom(matrices, RenderLayers.entityTranslucent(item.texture()), (entry, vertices) ->
                mesh.render(vertices, entry.getPositionMatrix(), anchors, clip, seconds, 0.0F, 0.0F, light, frameScale, offset, modelScale));
        matrices.pop();
    }

    /** A pet of its own: beside the player on the ground (or in the air), looking where the player looks. */
    private static void pet(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                            PlayerEntityRenderState state, CosmeticItem item) {
        CosmeticMesh mesh = item.mesh();
        if (mesh == null) return;
        float seconds = seconds(state);
        boolean walking = state.limbSwingAmplitude > 0.1F;
        CosmeticMesh.Clip clip = mesh.clip(walking);
        float size = item.number("size", 1.0F);
        float hover = item.number("hover", 0.0F);
        float lift = hover + (item.flag("flies") ? (float) Math.sin(seconds * 2.4F) * 0.08F : 0.0F);
        float headYaw = Math.max(-45.0F, Math.min(45.0F, state.relativeHeadYaw)) * TO_RADIANS * 0.6F;
        float headPitch = state.pitch * TO_RADIANS * 0.5F;
        float frameScale = 1.0F / item.frames;
        float offset = frameScale * ((int) (state.age / Math.max(1, item.ticks)) % item.frames);
        float modelScale = Cosmetics.scaleOf(item);
        matrices.push();
        // model space: -X is the player's right, +Y is down, the ground is 1.5 below the origin
        matrices.translate(-0.95F, 1.5F - lift, 0.3F);
        matrices.scale(size, size, size);
        matrices.translate(0.0F, -1.5F, 0.0F);
        queue.submitCustom(matrices, RenderLayers.entityTranslucent(item.texture()), (entry, vertices) ->
                mesh.render(vertices, entry.getPositionMatrix(), null, clip, seconds, headYaw, headPitch, light, frameScale, offset, modelScale));
        matrices.pop();
    }

    /** Draws a held item's skin instead of the vanilla model. The matrices are those of the vanilla item. */
    public static void held(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, CosmeticItem item,
                            ItemDisplayContext context, Transformation vanilla) {
        CosmeticMesh mesh = item.mesh();
        if (mesh == null) return;
        boolean left = context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        boolean first = context.isFirstPerson();
        matrices.push();
        if (item.kind.equals("java")) {
            float[] display = item.display(first ? (left ? "fpl" : "fp") : (left ? "tpl" : "tp"));
            if (display == null) display = item.display(first ? "fp" : "tp");
            if (display != null) {
                int mirror = left ? -1 : 1;
                matrices.translate(mirror * display[3] / 16.0F, display[4] / 16.0F, display[5] / 16.0F);
                matrices.multiply(new Quaternionf().rotationXYZ(display[0] * TO_RADIANS,
                        mirror * display[1] * TO_RADIANS, mirror * display[2] * TO_RADIANS));
                matrices.scale(display[6], display[7], display[8]);
            }
            matrices.translate(-0.5F, -0.5F, -0.5F);
        } else {
            if (vanilla != null) vanilla.apply(left, matrices.peek());
            float[] grip = item.values("grip");
            if (grip != null) matrices.translate(grip[0] / 16.0F, grip[1] / 16.0F, grip[2] / 16.0F);
            matrices.multiply(new Quaternionf().rotationZ(item.number("angle", 0.0F) * TO_RADIANS));
            matrices.multiply(new Quaternionf().rotationX((180.0F + item.number("roll", 0.0F)) * TO_RADIANS));
            float size = item.number("size", 1.0F);
            matrices.scale(size, size, size);
        }
        float seconds = (System.currentTimeMillis() % 600_000L) / 1000.0F;
        float frameScale = 1.0F / item.frames;
        MinecraftClient mc = MinecraftClient.getInstance();
        long tick = mc.world == null ? 0L : mc.world.getTime();
        float offset = frameScale * (int) ((tick / Math.max(1, item.ticks)) % item.frames);
        CosmeticMesh.Clip clip = mesh.clip(false);
        float modelScale = Cosmetics.scaleOf(item);
        queue.submitCustom(matrices, RenderLayers.entityTranslucent(item.texture()), (entry, vertices) ->
                mesh.render(vertices, entry.getPositionMatrix(), null, clip, seconds, 0.0F, 0.0F, light, frameScale, offset, modelScale));
        matrices.pop();
    }
}
