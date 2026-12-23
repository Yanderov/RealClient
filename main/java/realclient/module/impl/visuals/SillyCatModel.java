package realclient.module.impl.visuals;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.consume.UseAction;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import realclient.access.ICustomModelRenderState;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

public final class SillyCatModel {
    private static final float UNIT = 1F / 16F;
    static final SillyCatModel INSTANCE = load();
    private static final Identifier[] TEXTURES = {
            Identifier.of("realclient", "textures/custommodels/silly_cat_face.png"),
            Identifier.of("realclient", "textures/custommodels/silly_cat_body.png"),
            Identifier.of("realclient", "textures/custommodels/silly_cat_clothes.png")
    };
    private static final int[] TEXTURE_WIDTHS = {256, 128, 32};
    private static final int[] TEXTURE_HEIGHTS = {64, 128, 32};
    private static final Map<Integer, VanillaPose> VANILLA_POSES = new ConcurrentHashMap<>();
    private static final Set<PlayerEntityModel> PLAYER_BODY_MODELS =
            Collections.newSetFromMap(Collections.synchronizedMap(new IdentityHashMap<>()));

    private final Node root;
    private final Map<String, Node> nodes;
    private final Map<String, AnimationClip> clips;
    private final List<RenderNodeDefinition> renderNodes;
    private final Map<String, ActiveAnimation> activeAnimations = new ConcurrentHashMap<>();
    private PlayerEntityRenderState cachedFrameState;
    private int cachedFrameAgeBits;
    private boolean cachedFrameInventoryPreview;
    private AnimationFrame cachedFrame;

    private SillyCatModel(Node root, Map<String, Node> nodes, Map<String, AnimationClip> clips) {
        this.root = root;
        this.nodes = nodes;
        this.clips = clips;
        List<RenderNodeDefinition> definitions = new ArrayList<>();
        collectRenderNodes(root, -1, definitions);
        this.renderNodes = List.copyOf(definitions);
    }

    void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, PlayerEntityRenderState state) {
        if (root == null) return;
        AnimationFrame frame = frameFor(state);
        Matrix4f base = new Matrix4f(matrices.peek().getPositionMatrix());
        Matrix4f[] poseMatrices = buildRenderPose(base, state, frame);
        for (int texture = 0; texture < TEXTURES.length; texture++) {
            int textureIndex = texture;
            RenderLayer layer = RenderLayers.entityCutoutNoCull(TEXTURES[texture]);
            queue.submitCustom(matrices, layer,
                    (entry, vertices) -> renderPose(vertices, poseMatrices, frame, light, textureIndex));
        }
    }

    public static void triggerAnimation(String name) {
        SillyCatModel model = INSTANCE;
        AnimationClip clip = model.clips.get(name);
        if (clip != null) {
            model.activeAnimations.put(name, new ActiveAnimation(clip, System.nanoTime()));
            model.cachedFrame = null;
        }
    }

    public static void registerPlayerBodyModel(PlayerEntityModel model) {
        if (model != null) PLAYER_BODY_MODELS.add(model);
    }

    public static boolean isPlayerBodyModel(PlayerEntityModel model) {
        return PLAYER_BODY_MODELS.contains(model);
    }

    public static void clearWorldCache() {
        VANILLA_POSES.clear();
        INSTANCE.cachedFrameState = null;
        INSTANCE.cachedFrame = null;
    }

    public static void renderHeldItems(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                                       PlayerEntityRenderState state) {
        SillyCatModel model = INSTANCE;
        if (model.root == null) return;
        AnimationFrame frame = model.frameFor(state);
        model.renderHeldItem(matrices, queue, light, state, Arm.RIGHT, state.rightHandItemState, frame);
        model.renderHeldItem(matrices, queue, light, state, Arm.LEFT, state.leftHandItemState, frame);
    }

    public static void renderFirstPersonArm(MatrixStack matrices, OrderedRenderCommandQueue queue,
                                            int light, Arm arm) {
        SillyCatModel model = INSTANCE;
        if (model.root == null) return;
        Node node = model.nodes.get(arm == Arm.RIGHT ? "RightArm" : "LeftArm");
        if (node == null || node.cubes.isEmpty()) return;

        Matrix4f base = new Matrix4f(matrices.peek().getPositionMatrix());
        float side = arm == Arm.RIGHT ? -1F : 1F;
        float pivotX = side * 5F * UNIT;
        float pivotY = 2F * UNIT;

        base.translate(pivotX, pivotY, 0F);
        base.rotateZ(side * -0.1F);
        base.translate(-pivotX, -pivotY, 0F);
        base.translate(side * 10.5F * UNIT, 0F, 0F);

        for (int texture = 0; texture < TEXTURES.length; texture++) {
            int textureIndex = texture;
            RenderLayer layer = RenderLayers.entityCutoutNoCull(TEXTURES[texture]);
            queue.submitCustom(matrices, layer, (entry, vertices) -> {
                for (Cube cube : node.cubes) {
                    renderCube(vertices, base, node, cube, textureIndex, light, null);
                }
            });
        }
    }

    private void renderHeldItem(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                                PlayerEntityRenderState state, Arm arm, ItemRenderState item, AnimationFrame frame) {
        if (item == null || item.isEmpty()) return;
        Arm activeArm = state.activeHand == net.minecraft.util.Hand.MAIN_HAND
                ? state.mainArm : state.mainArm == Arm.RIGHT ? Arm.LEFT : Arm.RIGHT;
        boolean spyglass = state.isUsingItem && activeArm == arm && state.handSwingProgress < 1.0E-5F
                && !state.spyglassState.isEmpty();
        Node pivot = nodes.get(arm == Arm.RIGHT
                ? spyglass ? "RightSpyglassPivot" : "RightItemPivot"
                : spyglass ? "LeftSpyglassPivot" : "LeftItemPivot");
        if (pivot == null) return;
        matrices.push();
        applyNodePath(matrices, pivot, state, frame);
        matrices.translate(pivot.origin[0] * UNIT, (24F - pivot.origin[1]) * UNIT, pivot.origin[2] * UNIT);
        if (spyglass) {
            item = state.spyglassState;
        } else {
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90F));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180F));
        }
        item.render(matrices, queue, light, OverlayTexture.DEFAULT_UV, state.outlineColor);
        matrices.pop();
    }

    private void applyNodePath(MatrixStack matrices, Node target, PlayerEntityRenderState state, AnimationFrame frame) {
        List<Node> path = new ArrayList<>();
        for (Node node = target; node != null; node = node.parent) path.add(node);
        for (int i = path.size() - 1; i >= 0; i--) {
            Node node = path.get(i);
            float[] dynamic = animation(node.name, state, frame);
            float ox = node.origin[0] * UNIT;
            float oy = (24F - node.origin[1]) * UNIT;
            float oz = node.origin[2] * UNIT;
            matrices.translate(ox + dynamic[3] * UNIT, oy - dynamic[4] * UNIT, oz + dynamic[5] * UNIT);
            matrices.multiply(new Quaternionf().rotateXYZ(
                    (float) Math.toRadians(-node.rotation[0] - dynamic[0]),
                    (float) Math.toRadians(node.rotation[1] + dynamic[1]),
                    (float) Math.toRadians(-node.rotation[2] - dynamic[2])));
            matrices.scale(dynamic[6], dynamic[7], dynamic[8]);
            matrices.translate(-ox, -oy, -oz);
        }
    }

    public static void captureVanillaPose(PlayerEntityRenderState state, ModelPart head, ModelPart body,
                                           ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg) {
        try {
            VANILLA_POSES.put(state.id, new VanillaPose(
                    BonePose.of(head), BonePose.of(body), BonePose.of(rightArm), BonePose.of(leftArm),
                    BonePose.of(rightLeg), BonePose.of(leftLeg)));

            INSTANCE.cachedFrame = null;
        } catch (Throwable ignored) {
            // Never let a pose-capture failure (e.g. class briefly unavailable during a
            // concurrent recompile) take down the render thread.
        }
    }

    static void addArmorHierarchy(ModelPartData parent, Function<String, ModelPartBuilder> armorPartFactory) {
        SillyCatModel model = INSTANCE;
        if (model.root != null) model.addArmorNode(parent, model.root, armorPartFactory);
    }

    static Map<String, ModelPart> bindArmorHierarchy(ModelPart parent) {
        SillyCatModel model = INSTANCE;
        if (model.root == null) return Map.of();
        Map<String, ModelPart> result = new HashMap<>();
        model.bindArmorNode(parent, model.root, result);
        return result;
    }

    static void poseArmorHierarchy(PlayerEntityRenderState state, Map<String, ModelPart> parts) {
        SillyCatModel model = INSTANCE;
        if (model.root == null || parts.isEmpty()) return;
        AnimationFrame frame = model.frameFor(state);
        model.poseArmorNode(model.root, state, frame, parts);
    }

    private void addArmorNode(ModelPartData parent, Node node,
                              Function<String, ModelPartBuilder> armorPartFactory) {
        float[] origin = relativeOrigin(node);
        float[] scale = armorPivotScale(node.name);
        ModelTransform transform = ModelTransform.of(
                origin[0], origin[1], origin[2],
                radians(-node.rotation[0]), radians(node.rotation[1]), radians(-node.rotation[2]))
                .scaled(scale[0], scale[1], scale[2]);
        ModelPartBuilder builder = armorPartFactory.apply(node.name);
        ModelPartData part = parent.addChild(node.name,
                builder == null ? ModelPartBuilder.create() : builder, transform);
        for (Node child : node.children) addArmorNode(part, child, armorPartFactory);
    }

    private void bindArmorNode(ModelPart parent, Node node, Map<String, ModelPart> parts) {
        ModelPart part = parent.getChild(node.name);
        parts.put(node.name, part);
        for (Node child : node.children) bindArmorNode(part, child, parts);
    }

    private void poseArmorNode(Node node, PlayerEntityRenderState state, AnimationFrame frame,
                               Map<String, ModelPart> parts) {
        ModelPart part = parts.get(node.name);
        if (part != null) {
            float[] origin = relativeOrigin(node);
            float[] dynamic = animation(node.name, state, frame);
            float[] scale = armorPivotScale(node.name);
            part.originX = origin[0] + dynamic[3];
            part.originY = origin[1] - dynamic[4];
            part.originZ = origin[2] + dynamic[5];
            part.pitch = radians(-node.rotation[0] - dynamic[0]);
            part.yaw = radians(node.rotation[1] + dynamic[1]);
            part.roll = radians(-node.rotation[2] - dynamic[2]);
            part.xScale = scale[0] * dynamic[6];
            part.yScale = scale[1] * dynamic[7];
            part.zScale = scale[2] * dynamic[8];
        }
        for (Node child : node.children) poseArmorNode(child, state, frame, parts);
    }

    private static float[] relativeOrigin(Node node) {
        if (node.parent == null) {
            return new float[] {node.origin[0], 24F - node.origin[1], node.origin[2]};
        }
        return new float[] {
                node.origin[0] - node.parent.origin[0],
                node.parent.origin[1] - node.origin[1],
                node.origin[2] - node.parent.origin[2]
        };
    }

    private static float[] armorPivotScale(String name) {
        return switch (name) {
            case "LeggingsPivot" -> new float[] {1.1F, 1.1F, 1.1F};
            case "RightLeggingPivot2", "LeftLeggingPivot2" -> new float[] {1.2F, 1F, 1.2F};
            case "LeggingsPivotRight2", "LeggingsPivotLeft2" -> new float[] {0.5F, 1.2F, 1.2F};
            case "LeggingsPivotRight3", "LeggingsPivotLeft3" -> new float[] {0.74F, 1.19F, 1.19F};
            case "LeggingsPivotRight", "LeggingsPivotLeft" -> new float[] {0.988F, 1.033F, 1.103F};
            case "RightBootPivot", "RightBootPivot2", "LeftBootPivot", "LeftBootPivot2" ->
                    new float[] {0.85F, 1F, 0.75F};
            case "RightShoulderPivot", "LeftShoulderPivot" -> new float[] {0.8F, 0.8F, 0.8F};
            default -> new float[] {1F, 1F, 1F};
        };
    }

    private static float radians(float degrees) {
        return (float) Math.toRadians(degrees);
    }

    private static SillyCatModel load() {
        try (var stream = SillyCatModel.class.getResourceAsStream("/figura_avatars/Silly Cat/model.bbmodel")) {
            if (stream == null) throw new IllegalStateException("Silly Cat model resource is missing");
            JsonObject document = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            Map<String, Cube> cubes = new HashMap<>();
            for (JsonElement element : document.getAsJsonArray("elements")) {
                JsonObject json = element.getAsJsonObject();
                if (!"cube".equals(getString(json, "type"))) continue;
                cubes.put(getString(json, "uuid"), Cube.read(json));
            }
            Map<String, Node> nodes = new HashMap<>();
            JsonArray outliner = document.getAsJsonArray("outliner");
            Node root = readNode(outliner.get(0).getAsJsonObject(), cubes, null, nodes);
            return new SillyCatModel(root, nodes, readAnimations(document));
        } catch (Throwable error) {
            System.err.println("[CustomModels] Cannot load Silly Cat model: " + error.getMessage());
            return new SillyCatModel(null, Map.of(), Map.of());
        }
    }

    private static Node readNode(JsonObject json, Map<String, Cube> cubes, Node parent, Map<String, Node> nodes) {
        Node node = new Node(getString(json, "name"), vector(json, "origin"), vector(json, "rotation"), parent);
        nodes.putIfAbsent(node.name, node);
        JsonArray children = json.getAsJsonArray("children");
        if (children == null) return node;
        for (JsonElement child : children) {
            if (child.isJsonPrimitive()) {
                Cube cube = cubes.get(child.getAsString());
                if (cube != null) node.cubes.add(cube);
            } else if (child.isJsonObject()) {
                node.children.add(readNode(child.getAsJsonObject(), cubes, node, nodes));
            }
        }
        return node;
    }

    private static Map<String, AnimationClip> readAnimations(JsonObject document) {
        Map<String, AnimationClip> result = new HashMap<>();
        JsonArray animations = document.getAsJsonArray("animations");
        if (animations == null) return result;
        for (JsonElement element : animations) {
            JsonObject json = element.getAsJsonObject();
            String name = getString(json, "name");
            float length = json.has("length") ? json.get("length").getAsFloat() : 0F;
            String loop = getString(json, "loop");
            Map<String, BoneTrack> tracks = new HashMap<>();
            JsonObject animators = json.getAsJsonObject("animators");
            if (animators != null) for (Map.Entry<String, JsonElement> entry : animators.entrySet()) {
                JsonObject animator = entry.getValue().getAsJsonObject();
                String bone = getString(animator, "name");
                if (bone.isEmpty() || "Effects".equals(bone)) continue;
                BoneTrack track = tracks.computeIfAbsent(bone, ignored -> new BoneTrack());
                JsonArray keyframes = animator.getAsJsonArray("keyframes");
                if (keyframes == null) continue;
                for (JsonElement keyframeElement : keyframes) {
                    JsonObject keyframe = keyframeElement.getAsJsonObject();
                    String channel = getString(keyframe, "channel");
                    TransformChannel target = track.channel(channel);
                    if (target == null) continue;
                    JsonArray points = keyframe.getAsJsonArray("data_points");
                    if (points == null || points.isEmpty()) continue;
                    JsonObject point = points.get(0).getAsJsonObject();
                    target.keys.add(new Keyframe(
                            keyframe.has("time") ? keyframe.get("time").getAsFloat() : 0F,
                            number(point, "x"), number(point, "y"), number(point, "z"),
                            getString(keyframe, "interpolation")));
                }
            }
            for (BoneTrack track : tracks.values()) track.sort();
            result.put(name, new AnimationClip(name, loop, length, tracks));
        }
        return result;
    }

    private Matrix4f[] buildRenderPose(Matrix4f base, PlayerEntityRenderState state, AnimationFrame frame) {
        Matrix4f[] matrices = new Matrix4f[renderNodes.size()];
        float[] dynamic = new float[9];
        for (int i = 0; i < renderNodes.size(); i++) {
            RenderNodeDefinition definition = renderNodes.get(i);
            Matrix4f parent = definition.parentIndex < 0 ? base : matrices[definition.parentIndex];
            Matrix4f matrix = new Matrix4f(parent);
            Node node = definition.node;
            fillAnimation(node.name, state, frame, dynamic);
            float ox = node.origin[0] * UNIT;
            float oy = (24F - node.origin[1]) * UNIT;
            float oz = node.origin[2] * UNIT;
            matrix.translate(ox + dynamic[3] * UNIT, oy - dynamic[4] * UNIT, oz + dynamic[5] * UNIT);
            matrix.rotateXYZ((float) Math.toRadians(-node.rotation[0] - dynamic[0]),
                    (float) Math.toRadians(node.rotation[1] + dynamic[1]),
                    (float) Math.toRadians(-node.rotation[2] - dynamic[2]));
            matrix.scale(dynamic[6], dynamic[7], dynamic[8]);
            matrix.translate(-ox, -oy, -oz);
            matrices[i] = matrix;
        }
        return matrices;
    }

    private void renderPose(VertexConsumer out, Matrix4f[] matrices, AnimationFrame frame,
                            int light, int texture) {
        for (int i = 0; i < renderNodes.size(); i++) {
            Node node = renderNodes.get(i).node;
            Matrix4f matrix = matrices[i];
            for (Cube cube : node.cubes) {
                renderCube(out, matrix, node, cube, texture, light, frame);
            }
        }
    }

    private static void collectRenderNodes(Node node, int parentIndex,
                                           List<RenderNodeDefinition> output) {
        if (node == null || isVanillaAttachment(node.name)) return;
        int nodeIndex = output.size();
        output.add(new RenderNodeDefinition(node, parentIndex));
        for (Node child : node.children) {
            collectRenderNodes(child, nodeIndex, output);
        }
    }

    private static boolean isVanillaAttachment(String name) {
        return name.endsWith("Pivot")
                || name.contains("Item")
                || name.contains("Spyglass")
                || name.contains("Parrot")
                || name.contains("Elytra")
                || name.contains("Helmet")
                || name.contains("Chestplate")
                || name.contains("Legging")
                || name.contains("Boot");
    }

    private float[] animation(String name, PlayerEntityRenderState state, AnimationFrame frame) {
        float[] value = new float[9];
        fillAnimation(name, state, frame, value);
        return value;
    }

    private void fillAnimation(String name, PlayerEntityRenderState state,
                               AnimationFrame frame, float[] value) {
        value[0] = value[1] = value[2] = 0F;
        value[3] = value[4] = value[5] = 0F;
        value[6] = value[7] = value[8] = 1F;

        VanillaPose pose = frame.vanillaPose;
        if (frame.inventoryPreview) {

            switch (name) {
                case "Frame" -> { value[0] = state.pitch * 0.25F; value[1] = state.relativeHeadYaw * 0.25F; }
                case "Head" -> { value[0] = state.pitch * 0.75F; value[1] = state.relativeHeadYaw * 0.75F; }
                default -> { }
            }
        } else if (pose != null) {
            switch (name) {

                case "Frame" -> copyRotation(value, pose.head, 0.25F);
                case "Head" -> copyRotation(value, pose.head, 0.75F);
                case "Body" -> copyPose(value, pose.body);
                case "RightArm" -> copyPose(value, pose.rightArm);
                case "LeftArm" -> copyPose(value, pose.leftArm);
                case "RightLeg" -> copyPose(value, pose.rightLeg);
                case "LeftLeg" -> copyPose(value, pose.leftLeg);
                default -> { }
            }
        } else {
            float swing = state.limbSwingAnimationProgress * 0.6662F;
            float amplitude = Math.min(state.limbSwingAmplitude, 1F);
            switch (name) {
                case "Frame" -> { value[0] = state.pitch * 0.25F; value[1] = state.relativeHeadYaw * 0.25F; }
                case "Head" -> { value[0] = state.pitch * 0.75F; value[1] = state.relativeHeadYaw * 0.75F; }
                case "RightArm" -> value[0] = MathHelper.cos(swing + (float) Math.PI) * 2F * amplitude;
                case "LeftArm" -> value[0] = MathHelper.cos(swing) * 2F * amplitude;
                case "RightLeg" -> value[0] = MathHelper.cos(swing) * 1.4F * amplitude;
                case "LeftLeg" -> value[0] = MathHelper.cos(swing + (float) Math.PI) * 1.4F * amplitude;
                default -> { }
            }
        }

        if ("RightArm".equals(name)) value[2] += -5F;
        if ("LeftArm".equals(name)) value[2] += 5F;
        if ("Tail".equals(name)) { value[0] = 30F + MathHelper.sin(state.age * 0.13F) * 8F; value[1] = MathHelper.cos(state.age * 0.09F) * 12F; }
        if ("LeftEar".equals(name)) value[2] = MathHelper.sin(state.age * 0.11F) * 5F;
        if ("RightEar".equals(name)) value[2] = -MathHelper.sin(state.age * 0.11F + 0.7F) * 5F;
        if (!frame.inventoryPreview && state.isInSneakingPose) {
            if ("root".equals(name)) value[4] = 2.5F;
            if ("Frame".equals(name)) value[5] = 5F;
            if ("Body".equals(name)) { value[4] += 1.5F; value[5] -= 5.5F; }
            if ("RightArm".equals(name)) { value[0] += 30F; value[2] -= 7.5F; value[4] += 1.5F; value[5] -= 4.5F; }
            if ("LeftArm".equals(name)) { value[0] += 30F; value[2] += 7.5F; value[4] += 1.5F; value[5] -= 4.5F; }
            if ("Head".equals(name)) { value[4] -= 2F; value[5] -= 5.5F; }
            if ("Tail".equals(name)) value[0] += 30F;
        }

        for (AnimationSample active : frame.active) {
            BoneTrack track = active.clip.tracks.get(name);
            if (track != null) track.addTo(value, active.timeSeconds());
        }
        if (frame.itemUseClip != null) {
            BoneTrack track = frame.itemUseClip.tracks.get(name);
            if (track != null) track.addTo(value, frame.itemUseTime);
        }
    }

    private static void copyPose(float[] output, BonePose pose) {
        copyRotation(output, pose, 1F);

        output[3] = -pose.originDeltaX;
        output[4] = -pose.originDeltaY;
        output[5] = pose.originDeltaZ;
    }

    private static void copyRotation(float[] output, BonePose pose, float strength) {
        output[0] = (float) Math.toDegrees(-pose.pitch) * strength;
        output[1] = (float) Math.toDegrees(pose.yaw) * strength;
        output[2] = (float) Math.toDegrees(-pose.roll) * strength;
    }

    private AnimationFrame createFrame(PlayerEntityRenderState state) {
        long now = System.nanoTime();
        boolean inventoryPreview = state instanceof ICustomModelRenderState customState
                && customState.realclient$isInventoryPreview();
        MinecraftClient client = MinecraftClient.getInstance();
        boolean localPlayer = client != null && client.player != null && state.id == client.player.getId();
        List<AnimationSample> samples = new ArrayList<>();
        if (!inventoryPreview && localPlayer) {
            for (Map.Entry<String, ActiveAnimation> entry : activeAnimations.entrySet()) {
                ActiveAnimation active = entry.getValue();
                float elapsed = (now - active.startedNanos) / 1_000_000_000F;
                if (active.clip.isFinished(elapsed)) {
                    activeAnimations.remove(entry.getKey(), active);
                    continue;
                }
                samples.add(new AnimationSample(active.clip, active.clip.resolveTime(elapsed)));
            }
        }
        if (!inventoryPreview && state.hasVehicle) {
            AnimationClip sitting = clips.get("sit");
            if (sitting != null) samples.add(new AnimationSample(sitting, 0F));
        }

        AnimationClip itemClip = null;
        float itemTime = 0F;
        if (!inventoryPreview && state.isUsingItem && state.activeHand != null) {
            Arm arm = state.activeHand == net.minecraft.util.Hand.MAIN_HAND
                    ? state.mainArm : state.mainArm == Arm.RIGHT ? Arm.LEFT : Arm.RIGHT;
            ItemStack stack = state.getItemStackForArm(arm);
            if (stack != null && !stack.isEmpty()) {
                UseAction action = stack.getUseAction();
                String side = arm == Arm.RIGHT ? "R" : "L";
                String clipName = action == UseAction.EAT ? "eat" + side : action == UseAction.DRINK ? "drink" + side : null;
                if (clipName != null) {
                    itemClip = clips.get(clipName);
                    if (itemClip != null && itemClip.length > 0F) itemTime = (state.age / 20F) % itemClip.length;
                }
            }
        }

        int eye = 0;
        int mouth = 0;
        boolean faceOverridden = false;
        for (AnimationSample sample : samples) {
            float time = sample.timeSeconds;
            switch (sample.clip.name) {
                case "meow" -> {
                    if (time < 0.25F) { eye = 2; mouth = 2; faceOverridden = true; }
                }
                case "speak" -> {
                    if (time < 0.375F) { mouth = 2; faceOverridden = true; }
                }
                case "blowKiss" -> {
                    faceOverridden = true;
                    if (time >= 1.04167F && time < 1.75F) { eye = 2; mouth = 1; }
                    else if (time >= 0.41667F) eye = 1;
                }
                case "pat" -> {
                    if (time < 0.20833F) { eye = 6; faceOverridden = true; }
                }
                case "wave" -> {
                    if (time >= 0.20833F && time < 1.75F) {
                        eye = 6;
                        if (time < 1.45833F) mouth = 2;
                        faceOverridden = true;
                    }
                }
                case "dance" -> {
                    eye = time < 1.16667F ? 5 : time < 2.25F ? 4 : time < 3.16667F ? 5 : time < 4.16667F ? 3 : 5;
                    faceOverridden = true;
                }
                default -> { }
            }
        }
        if (itemClip != null && itemTime < 0.20833F) {
            mouth = 2;
            faceOverridden = true;
        }
        float blinkTime = Math.floorMod((int) Math.floor(state.age), 100) + (state.age - (float) Math.floor(state.age));
        if (!faceOverridden && blinkTime >= 3F && blinkTime < 5.5F) eye = 1;
        return new AnimationFrame(List.copyOf(samples), itemClip, itemTime, eye, mouth,
                inventoryPreview ? null : VANILLA_POSES.get(state.id), inventoryPreview);
    }

    private AnimationFrame frameFor(PlayerEntityRenderState state) {
        int ageBits = Float.floatToIntBits(state.age);
        boolean inventoryPreview = state instanceof ICustomModelRenderState customState
                && customState.realclient$isInventoryPreview();
        AnimationFrame frame = cachedFrame;
        if (frame != null && cachedFrameState == state && cachedFrameAgeBits == ageBits
                && cachedFrameInventoryPreview == inventoryPreview) return frame;
        frame = createFrame(state);
        cachedFrameState = state;
        cachedFrameAgeBits = ageBits;
        cachedFrameInventoryPreview = inventoryPreview;
        cachedFrame = frame;
        return frame;
    }

    private static void renderCube(VertexConsumer out, Matrix4f matrix, Node node, Cube cube,
                                   int texture, int light, AnimationFrame frame) {
        float uvShiftX = 0F;
        if (texture == 0 && "Head".equals(node.name)) {
            if ("Head".equals(cube.name) || "HeadLayer".equals(cube.name)) uvShiftX = frame.eyeUv * 32F;
            if ("Snout".equals(cube.name) || "SnoutLayer".equals(cube.name)) uvShiftX = frame.mouthUv * 32F;
        }
        for (Map.Entry<String, Face> entry : cube.faces.entrySet()) {
            Face face = entry.getValue();
            if (face.texture != texture) continue;
            float u0 = (face.u0 + uvShiftX) / TEXTURE_WIDTHS[texture];
            float v0 = face.v0 / TEXTURE_HEIGHTS[texture];
            float u1 = (face.u1 + uvShiftX) / TEXTURE_WIDTHS[texture];
            float v1 = face.v1 / TEXTURE_HEIGHTS[texture];
            switch (entry.getKey()) {
                case "north" -> quad(out, matrix, cube.x0, cube.y0, cube.z0, cube.x1, cube.y0, cube.z0, cube.x1, cube.y1, cube.z0, cube.x0, cube.y1, cube.z0, u0, v0, u1, v1, light, 0, 0, -1);
                case "south" -> quad(out, matrix, cube.x1, cube.y0, cube.z1, cube.x0, cube.y0, cube.z1, cube.x0, cube.y1, cube.z1, cube.x1, cube.y1, cube.z1, u0, v0, u1, v1, light, 0, 0, 1);
                case "east" -> quad(out, matrix, cube.x1, cube.y0, cube.z0, cube.x1, cube.y0, cube.z1, cube.x1, cube.y1, cube.z1, cube.x1, cube.y1, cube.z0, u0, v0, u1, v1, light, 1, 0, 0);
                case "west" -> quad(out, matrix, cube.x0, cube.y0, cube.z1, cube.x0, cube.y0, cube.z0, cube.x0, cube.y1, cube.z0, cube.x0, cube.y1, cube.z1, u0, v0, u1, v1, light, -1, 0, 0);
                case "up" -> quad(out, matrix, cube.x0, cube.y1, cube.z0, cube.x1, cube.y1, cube.z0, cube.x1, cube.y1, cube.z1, cube.x0, cube.y1, cube.z1, u0, v0, u1, v1, light, 0, 1, 0);
                case "down" -> quad(out, matrix, cube.x0, cube.y0, cube.z1, cube.x1, cube.y0, cube.z1, cube.x1, cube.y0, cube.z0, cube.x0, cube.y0, cube.z0, u0, v0, u1, v1, light, 0, -1, 0);
                default -> { }
            }
        }
    }

    private static void quad(VertexConsumer out, Matrix4f matrix,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             float u0, float v0, float u1, float v1, int light, float nx, float ny, float nz) {
        vertex(out, matrix, x0, y0, z0, u0, v0, light, nx, ny, nz);
        vertex(out, matrix, x1, y1, z1, u1, v0, light, nx, ny, nz);
        vertex(out, matrix, x2, y2, z2, u1, v1, light, nx, ny, nz);
        vertex(out, matrix, x3, y3, z3, u0, v1, light, nx, ny, nz);
    }

    private static void vertex(VertexConsumer out, Matrix4f matrix, float x, float y, float z,
                               float u, float v, int light, float nx, float ny, float nz) {
        out.vertex(matrix, x * UNIT, (24F - y) * UNIT, z * UNIT)
                .color(1F, 1F, 1F, 1F).texture(u, v).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(nx, ny, nz);
    }

    private static String getString(JsonObject object, String key) {
        return object.has(key) ? object.get(key).getAsString() : "";
    }

    private static float[] vector(JsonObject object, String key) {
        float[] result = new float[3];
        JsonArray array = object.getAsJsonArray(key);
        if (array != null) for (int i = 0; i < Math.min(3, array.size()); i++) result[i] = array.get(i).getAsFloat();
        return result;
    }

    private static float number(JsonObject object, String key) {
        if (!object.has(key)) return 0F;
        try {
            return Float.parseFloat(object.get(key).getAsString().trim());
        } catch (RuntimeException ignored) {
            return 0F;
        }
    }

    private static final class Node {
        final String name;
        final float[] origin;
        final float[] rotation;
        final Node parent;
        final List<Cube> cubes = new ArrayList<>();
        final List<Node> children = new ArrayList<>();

        Node(String name, float[] origin, float[] rotation, Node parent) {
            this.name = name;
            this.origin = origin;
            this.rotation = rotation;
            this.parent = parent;
        }
    }

    private record RenderNodeDefinition(Node node, int parentIndex) {
    }

    private static final class Cube {
        final String name;
        final float x0, y0, z0, x1, y1, z1;
        final Map<String, Face> faces;

        Cube(String name, float[] from, float[] to, float inflate, Map<String, Face> faces) {
            this.name = name;
            x0 = from[0] - inflate; y0 = from[1] - inflate; z0 = from[2] - inflate;
            x1 = to[0] + inflate; y1 = to[1] + inflate; z1 = to[2] + inflate;
            this.faces = faces;
        }

        static Cube read(JsonObject json) {
            Map<String, Face> faces = new HashMap<>();
            JsonObject sourceFaces = json.getAsJsonObject("faces");
            if (sourceFaces != null) for (Map.Entry<String, JsonElement> entry : sourceFaces.entrySet()) {
                JsonObject face = entry.getValue().getAsJsonObject();
                JsonArray uv = face.getAsJsonArray("uv");
                if (uv != null && uv.size() == 4) faces.put(entry.getKey(), new Face(
                        uv.get(0).getAsFloat(), uv.get(1).getAsFloat(), uv.get(2).getAsFloat(), uv.get(3).getAsFloat(),
                        face.has("texture") ? face.get("texture").getAsInt() : 0));
            }
            float inflate = json.has("inflate") ? json.get("inflate").getAsFloat() : 0F;
            return new Cube(getString(json, "name"), vector(json, "from"), vector(json, "to"), inflate, faces);
        }
    }

    private static final class BoneTrack {
        final TransformChannel rotation = new TransformChannel();
        final TransformChannel position = new TransformChannel();
        final TransformChannel scale = new TransformChannel();

        TransformChannel channel(String name) {
            return switch (name) {
                case "rotation" -> rotation;
                case "position" -> position;
                case "scale" -> scale;
                default -> null;
            };
        }

        void sort() {
            rotation.sort();
            position.sort();
            scale.sort();
        }

        void addTo(float[] transform, float time) {
            if (!rotation.keys.isEmpty()) {
                float[] value = rotation.sample(time);
                transform[0] += value[0]; transform[1] += value[1]; transform[2] += value[2];
            }
            if (!position.keys.isEmpty()) {
                float[] value = position.sample(time);
                transform[3] += value[0]; transform[4] += value[1]; transform[5] += value[2];
            }
            if (!scale.keys.isEmpty()) {
                float[] value = scale.sample(time);
                transform[6] *= value[0]; transform[7] *= value[1]; transform[8] *= value[2];
            }
        }
    }

    private static final class TransformChannel {
        final List<Keyframe> keys = new ArrayList<>();

        void sort() {
            keys.sort(Comparator.comparingDouble(Keyframe::time));
        }

        float[] sample(float time) {
            if (keys.size() == 1 || time <= keys.get(0).time) return keys.get(0).value();
            int next = 1;
            while (next < keys.size() && time > keys.get(next).time) next++;
            if (next >= keys.size()) return keys.get(keys.size() - 1).value();
            Keyframe a = keys.get(next - 1);
            Keyframe b = keys.get(next);
            float span = Math.max(0.00001F, b.time - a.time);
            float t = MathHelper.clamp((time - a.time) / span, 0F, 1F);
            if ("bezier".equals(a.interpolation)) t = t * t * (3F - 2F * t);
            if ("catmullrom".equals(a.interpolation)) {
                Keyframe p0 = keys.get(Math.max(0, next - 2));
                Keyframe p3 = keys.get(Math.min(keys.size() - 1, next + 1));
                return new float[] {
                        catmull(p0.x, a.x, b.x, p3.x, t),
                        catmull(p0.y, a.y, b.y, p3.y, t),
                        catmull(p0.z, a.z, b.z, p3.z, t)
                };
            }
            return new float[] {
                    MathHelper.lerp(t, a.x, b.x),
                    MathHelper.lerp(t, a.y, b.y),
                    MathHelper.lerp(t, a.z, b.z)
            };
        }

        private static float catmull(float p0, float p1, float p2, float p3, float t) {
            float t2 = t * t;
            float t3 = t2 * t;
            return 0.5F * ((2F * p1) + (-p0 + p2) * t
                    + (2F * p0 - 5F * p1 + 4F * p2 - p3) * t2
                    + (-p0 + 3F * p1 - 3F * p2 + p3) * t3);
        }
    }

    private static final class AnimationClip {
        final String name;
        final String loop;
        final float length;
        final Map<String, BoneTrack> tracks;

        AnimationClip(String name, String loop, float length, Map<String, BoneTrack> tracks) {
            this.name = name;
            this.loop = loop;
            this.length = Math.max(length, 0F);
            this.tracks = tracks;
        }

        boolean isFinished(float elapsed) {
            return "once".equals(loop) && elapsed > length;
        }

        float resolveTime(float elapsed) {
            if (length <= 0F) return 0F;
            if ("loop".equals(loop)) return elapsed % length;
            return Math.min(elapsed, length);
        }
    }

    private record Keyframe(float time, float x, float y, float z, String interpolation) {
        float[] value() { return new float[] {x, y, z}; }
    }

    private record ActiveAnimation(AnimationClip clip, long startedNanos) { }
    private record AnimationSample(AnimationClip clip, float timeSeconds) { }
    private record AnimationFrame(List<AnimationSample> active, AnimationClip itemUseClip, float itemUseTime,
                                  int eyeUv, int mouthUv, VanillaPose vanillaPose, boolean inventoryPreview) { }

    private record Face(float u0, float v0, float u1, float v1, int texture) { }

    private record BonePose(float pitch, float yaw, float roll,
                            float originDeltaX, float originDeltaY, float originDeltaZ) {
        static BonePose of(ModelPart part) {
            ModelTransform defaults = part.getDefaultTransform();
            return new BonePose(part.pitch, part.yaw, part.roll,
                    part.originX - defaults.x(), part.originY - defaults.y(), part.originZ - defaults.z());
        }
    }

    private record VanillaPose(BonePose head, BonePose body, BonePose rightArm, BonePose leftArm,
                               BonePose rightLeg, BonePose leftLeg) { }

}
