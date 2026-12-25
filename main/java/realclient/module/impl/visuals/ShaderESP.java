package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Frustum;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import realclient.event.EventInit;
import realclient.event.Priority;
import realclient.event.render.EventRender3D;
import realclient.event.render.EventScreenPre;
import realclient.mixin.FrustumInvoker;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.HueSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.renderengine.EntityFramebufferCaptureManager;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.render.Renderer2D;
import realclient.renderengine.shaders.ShaderEspPipeline;
import realclient.utils.friends.FriendStorage;
import realclient.utils.other.Mathf;

import java.util.ArrayList;
import java.util.List;

@IModule(name = "Shader ESP", description = "Shader entity highlighting", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class ShaderESP extends Module {

    private static final int FRIEND_COLOR = 0xFF54FF54;
    private static final double CAMERA_INTERSECTION_PADDING = 0.10;
    private static final double PROXIMITY_FADE_NEAR = 0.25;
    private static final float PROXIMITY_CAPTURE_EPSILON = 0.02F;
    private static final int POST_PROCESS_REGION_PADDING = 192;

    public static ShaderESP INSTANCE;
    private static boolean renderingShaderPass;

    private final MultiBooleanSetting selectEntities = new MultiBooleanSetting("Apply To",
            new BooleanSetting("Players", true),
            new BooleanSetting("Mobs", true),
            new BooleanSetting("Items", true),
            new BooleanSetting("Self And Friends", true));

    private final MultiBooleanSetting effects = new MultiBooleanSetting("Effects",
            new BooleanSetting("Outline", true),
            new BooleanSetting("Glow", true),
            new BooleanSetting("Fill Model", true),
            new BooleanSetting("Animation", true));

    private final ModeSetting colorMode = new ModeSetting("Color Mode", "Theme", "Theme", "Rainbow", "Custom");
    private final HueSetting color = (HueSetting) new HueSetting("Shader Color", 0.0F)
            .hidden(() -> !colorMode.is("Custom"));
    private final SliderSetting animationSpeed = (SliderSetting) new SliderSetting("Animation Speed", 0.5, 0.3, 1.5, 0.1)
            .hidden(() -> !effects.get("Animation"));
    private final SliderSetting outlineWidth = (SliderSetting) new SliderSetting("Outline Thickness", 2.0, 1.0, 5.0, 0.5)
            .hidden(() -> !effects.get("Outline"));
    private final SliderSetting glow = (SliderSetting) new SliderSetting("Glow Strength", 6.0, 3.0, 10.0, 1.0)
            .hidden(() -> !effects.get("Glow"));

    private final MultiBooleanSetting donorTargets = new MultiBooleanSetting("Chams Targets",
            new BooleanSetting("Players", true),
            new BooleanSetting("Hostile", true),
            new BooleanSetting("Passive", false),
            new BooleanSetting("Crystals", true),
            new BooleanSetting("Items", false));
    private final MultiBooleanSetting chamsEffects = new MultiBooleanSetting("Chams Effects",
            new BooleanSetting("Shader Fill", true),
            new BooleanSetting("Solid", false),
            new BooleanSetting("Glass", false),
            new BooleanSetting("Outline", false),
            new BooleanSetting("Glow", true));
    private final ModeSetting chamsMode = (ModeSetting) new ModeSetting("Chams Mode", "External", "External", "Internal", "Both")
            .hidden(() -> !hasAnyChamsEffect());
    private final BooleanSetting originalTexture = new BooleanSetting("Original Texture", false)
            .hidden(() -> !hasAnyChamsEffect());
    private final ModeSetting chamsShader = new ModeSetting("Chams Shader", "Plasma", "Plasma", "Nebula", "Hologram", "Magma")
            .hidden(() -> !chamsEffects.get("Shader Fill"));
    private final SliderSetting chamsShaderSpeed = (SliderSetting) new SliderSetting("Chams Shader Speed", 4.0, 0.1, 8.0, 0.1)
            .hidden(() -> !chamsEffects.get("Shader Fill"));
    private final ModeSetting chamsColorMode = new ModeSetting("Chams Color Mode", "Theme", "Theme", "Rainbow", "Custom")
            .hidden(() -> !hasAnyChamsEffect());
    private final HueSetting chamsColor = (HueSetting) new HueSetting("Visible Color", 0.0F)
            .hidden(() -> !chamsColorMode.is("Custom"));
    private final SliderSetting chamsOpacity = (SliderSetting) new SliderSetting("Chams Opacity", 1.0, 0.0, 1.0, 0.01)
            .hidden(() -> !hasAnyChamsEffect());
    private final SliderSetting chamsDistance = (SliderSetting) new SliderSetting("Chams Distance", 96.0, 8.0, 192.0, 1.0)
            .hidden(() -> !hasAnyChamsEffect());
    private final SliderSetting chamsOutlineThickness = (SliderSetting) new SliderSetting("Chams Outline Thickness", 1.5, 0.5, 5.0, 0.1)
            .hidden(() -> !chamsEffects.get("Outline"));
    private final SliderSetting chamsGlowRadius = (SliderSetting) new SliderSetting("Glow Radius", 1.3, 0.5, 8.0, 0.1)
            .hidden(() -> !hasChamsGlow());
    private final SliderSetting chamsGlowStrength = (SliderSetting) new SliderSetting("Chams Glow Strength", 0.33, 0.0, 3.0, 0.01)
            .hidden(() -> !hasChamsGlow());
    private final BooleanSetting chamsAdditiveGlow = new BooleanSetting("Additive Glow", true)
            .hidden(() -> !hasChamsGlow());
    private final SliderSetting chamsGlassBlur = (SliderSetting) new SliderSetting("Glass Blur", 0.0, 0.0, 60.0, 1.0)
            .hidden(() -> !chamsEffects.get("Glass"));
    private final BooleanSetting chamsMirror = new BooleanSetting("Mirror", true)
            .hidden(() -> !chamsEffects.get("Glass"));
    private final BooleanSetting proximityFade = new BooleanSetting("Fade Nearby", false);
    private final SliderSetting proximityFadeDistance = (SliderSetting) new SliderSetting("Fade Distance", 3.0, 0.5, 3.0, 0.1)
            .hidden(() -> !proximityFade.get());

    private double animationOffset;
    private double animationTime;
    private long lastAnimationNanos;
    private boolean renderedThisFrame;
    private int capturedTextureId;
    private final EntityFramebufferCaptureManager friendCapture = new EntityFramebufferCaptureManager("realclient_shader_esp_friends");
    private final EntityFramebufferCaptureManager proximityCapture = new EntityFramebufferCaptureManager("realclient_shader_esp_proximity");
    private final EntityFramebufferCaptureManager proximityFriendCapture = new EntityFramebufferCaptureManager("realclient_shader_esp_proximity_friends");
    private final EntityFramebufferCaptureManager chamsCapture = new EntityFramebufferCaptureManager("realclient_shader_esp_chams");
    private final EntityFramebufferCaptureManager chamsFriendCapture = new EntityFramebufferCaptureManager("realclient_shader_esp_chams_friends");
    private final List<Entity> normalEntities = new ArrayList<>();
    private final List<Entity> friendEntities = new ArrayList<>();
    private final List<Entity> proximityEntities = new ArrayList<>();
    private final List<Entity> proximityFriendEntities = new ArrayList<>();
    private final List<Entity> chamsEntities = new ArrayList<>();
    private final List<Entity> chamsFriendEntities = new ArrayList<>();
    private final ScreenBounds normalBounds = new ScreenBounds();
    private final ScreenBounds friendBounds = new ScreenBounds();
    private final ScreenBounds proximityBounds = new ScreenBounds();
    private final ScreenBounds proximityFriendBounds = new ScreenBounds();
    private final ScreenBounds chamsBounds = new ScreenBounds();
    private final ScreenBounds chamsFriendBounds = new ScreenBounds();
    private final Vector3f boundsProjectionScratch = new Vector3f();
    private final int[] paletteScratch = new int[3];
    private final int[] paletteOne = new int[1];
    private final int[] paletteTwo = new int[2];
    private final int[] paletteThree = new int[3];
    private final Matrix4f worldViewMatrix = new Matrix4f();
    private Frustum viewFrustum;
    private long lastProximityNanos;
    private float proximityOpacity;
    private boolean friendsRenderedThisFrame;
    private int friendCapturedTextureId;
    private boolean proximityRenderedThisFrame;
    private int proximityCapturedTextureId;
    private boolean proximityFriendsRenderedThisFrame;
    private int proximityFriendCapturedTextureId;
    private boolean proximityModelAvailable;
    private long captureFrameId;
    private long compositedCaptureFrameId = -1L;

    private int compositeFramebufferWidth;
    private int compositeFramebufferHeight;
    private int compositeConfiguredColor;
    private boolean compositeGlow;
    private boolean compositeFill;
    private boolean compositeOutline;
    private boolean compositeAnimate;
    private int compositeGlowIterations;
    private float compositeOutlineWidth;
    private float compositeTime;
    private int chamsSceneTexture;
    private boolean renderedChamsThisFrame;
    private boolean renderedChamsFriendsThisFrame;
    private int chamsCapturedTextureId;
    private int chamsFriendCapturedTextureId;

    public ShaderESP() {
        INSTANCE = this;
        addSettings(selectEntities, effects, colorMode, color, animationSpeed, outlineWidth, glow,
                donorTargets, chamsEffects, chamsMode, originalTexture, chamsShader, chamsShaderSpeed,
                chamsColorMode, chamsColor, chamsOpacity, chamsDistance, chamsOutlineThickness,
                chamsGlowRadius, chamsGlowStrength, chamsAdditiveGlow, chamsGlassBlur, chamsMirror,
                proximityFade, proximityFadeDistance);
    }

    @Override
    public void onDisable() {
        renderedThisFrame = false;
        capturedTextureId = 0;
        friendCapturedTextureId = 0;
        proximityCapturedTextureId = 0;
        proximityFriendCapturedTextureId = 0;
        friendsRenderedThisFrame = false;
        proximityRenderedThisFrame = false;
        proximityFriendsRenderedThisFrame = false;
        renderedChamsThisFrame = false;
        renderedChamsFriendsThisFrame = false;
        chamsCapturedTextureId = 0;
        chamsFriendCapturedTextureId = 0;
        proximityModelAvailable = false;
        proximityOpacity = 0.0F;
        lastProximityNanos = 0L;
        animationOffset = 0.0;
        animationTime = 0.0;
        lastAnimationNanos = 0L;
        renderingShaderPass = false;
        EntityFramebufferCaptureManager.getInstance().setEnabled(false);
        friendCapture.setEnabled(false);
        proximityCapture.setEnabled(false);
        proximityFriendCapture.setEnabled(false);
        chamsCapture.setEnabled(false);
        chamsFriendCapture.setEnabled(false);
        super.onDisable();
    }

    public static boolean isRenderingShaderPass() {
        return renderingShaderPass;
    }

    public static boolean shouldHideClosePlayer(Entity entity) {
        ShaderESP esp = INSTANCE;
        return esp != null && esp.enable && esp.proximityFade.get()
                && !renderingShaderPass
                && (esp.proximityModelAvailable || esp.proximityOpacity <= PROXIMITY_CAPTURE_EPSILON)
                && esp.proximityOpacity < 0.995F
                && esp.isProximityTarget(entity);
    }

    public void beginCaptureFrame(Camera camera) {
        captureFrameId++;
        compositedCaptureFrameId = -1L;
        renderedThisFrame = false;
        capturedTextureId = 0;
        friendsRenderedThisFrame = false;
        friendCapturedTextureId = 0;
        proximityRenderedThisFrame = false;
        proximityCapturedTextureId = 0;
        proximityFriendsRenderedThisFrame = false;
        proximityFriendCapturedTextureId = 0;
        renderedChamsThisFrame = false;
        renderedChamsFriendsThisFrame = false;
        chamsCapturedTextureId = 0;
        chamsFriendCapturedTextureId = 0;
        EntityFramebufferCaptureManager capture = EntityFramebufferCaptureManager.getInstance();
        boolean active = enable && mc.world != null && mc.player != null && isAnyEffectEnabled() && camera != null;
        configureCaptureManagers(active);
        if (active) {
            capture.invalidateFrame();
            if (friendCapture.isEnabled()) friendCapture.invalidateFrame();
            if (proximityCapture.isEnabled()) proximityCapture.invalidateFrame();
            if (proximityFriendCapture.isEnabled()) proximityFriendCapture.invalidateFrame();
            if (chamsCapture.isEnabled()) chamsCapture.invalidateFrame();
            if (chamsFriendCapture.isEnabled()) chamsFriendCapture.invalidateFrame();
        }
    }

    private void configureCaptureManagers(boolean active) {
        boolean players = selectEntities.get("Players");
        boolean selfAndFriends = selectEntities.get("Self And Friends");
        boolean donorPlayers = isChamsActive() && donorTargets.get("Players");
        boolean captureFriends = active && (players || selfAndFriends);
        boolean captureProximityPlayers = active && proximityFade.get() && players;
        boolean captureProximityFriends = active && proximityFade.get() && (players || selfAndFriends);

        EntityFramebufferCaptureManager.getInstance().setEnabled(active);
        friendCapture.setEnabled(captureFriends);
        proximityCapture.setEnabled(captureProximityPlayers);
        proximityFriendCapture.setEnabled(captureProximityFriends);
        chamsCapture.setEnabled(active && isChamsActive());
        chamsFriendCapture.setEnabled(active && isChamsActive() && donorPlayers);
    }

    @EventInit(Priority.HIGHEST)
    public void onRender3D(EventRender3D event) {
        if (!enable || mc.world == null || mc.player == null || !isAnyEffectEnabled()) {
            renderingShaderPass = false;
            clearCapturedFrameState();
            configureCaptureManagers(false);
            return;
        }

        configureCaptureManagers(true);
        EntityFramebufferCaptureManager capture = EntityFramebufferCaptureManager.getInstance();
        if (!capture.isEnabled()) {
            clearCapturedFrameState();
            return;
        }

        worldViewMatrix.set(event.getMatrixStack().peek().getPositionMatrix());
        if (viewFrustum == null) {
            viewFrustum = new Frustum(worldViewMatrix, event.renderProjectionMatrixView());
        } else {
            ((FrustumInvoker) (Object) viewFrustum).realclient$invokeInit(
                    worldViewMatrix, event.renderProjectionMatrixView());
        }
        final net.minecraft.util.math.Vec3d cameraPos = event.getCameraPos();
        viewFrustum.setPosition(cameraPos.x, cameraPos.y, cameraPos.z);

        normalEntities.clear();
        friendEntities.clear();
        proximityEntities.clear();
        proximityFriendEntities.clear();
        chamsEntities.clear();
        chamsFriendEntities.clear();
        normalBounds.reset();
        friendBounds.reset();
        proximityBounds.reset();
        proximityFriendBounds.reset();
        chamsBounds.reset();
        chamsFriendBounds.reset();
        final double cameraX = cameraPos.x;
        final double cameraY = cameraPos.y;
        final double cameraZ = cameraPos.z;
        final boolean selectPlayers = selectEntities.get("Players");
        final boolean selectMobs = selectEntities.get("Mobs");
        final boolean selectItems = selectEntities.get("Items");
        final boolean selectSelfAndFriends = selectEntities.get("Self And Friends");
        final boolean selectDonorPlayers = donorTargets.get("Players");
        final boolean selectDonorHostile = donorTargets.get("Hostile");
        final boolean selectDonorPassive = donorTargets.get("Passive");
        final boolean selectDonorCrystals = donorTargets.get("Crystals");
        final boolean selectDonorItems = donorTargets.get("Items");
        final boolean chamsEnabled = isChamsActive();
        final double chamsDistanceSquared = chamsDistance.get() * chamsDistance.get();
        final boolean proximityEnabled = proximityFade.get();
        final double proximityRange = proximityFadeDistance.get() + 1.5;
        final double proximityRangeSquared = proximityRange * proximityRange;
        double closestProximityTargetSquared = Double.POSITIVE_INFINITY;
        final float projectionScale = (float) Mathf.getScaleFactor();
        final float tickDelta = event.getTickDelta();
        final var entityRenderDispatcher = mc.getEntityRenderDispatcher();
        final boolean thirdPerson = mc.options.getPerspective() != Perspective.FIRST_PERSON;
        final int captureFramebufferWidth = mc.getWindow().getFramebufferWidth();
        final int captureFramebufferHeight = mc.getWindow().getFramebufferHeight();
        for (Entity entity : realclient.renderengine.FrameEntityIndex.entities(mc.world)) {
            if (entity == null || !entity.isAlive() || entity.isRemoved()
                    || containsCamera(entity, cameraX, cameraY, cameraZ)
                    || !entityRenderDispatcher.shouldRender(
                    entity, viewFrustum, cameraX, cameraY, cameraZ)) {
                continue;
            }

            double distanceSquared = mc.player.squaredDistanceTo(entity);
            boolean friend = entity instanceof AbstractClientPlayerEntity player
                    && player != mc.player
                    && FriendStorage.isFriend(player.getGameProfile().name());
            boolean realclientTarget = false;
            if (distanceSquared <= 128.0 * 128.0) {
                if (entity instanceof AbstractClientPlayerEntity player) {
                    if (player == mc.player) {
                        realclientTarget = selectSelfAndFriends && thirdPerson;
                    } else {
                        realclientTarget = (selectSelfAndFriends && friend) || selectPlayers;
                    }
                } else if (entity instanceof MobEntity) {
                    realclientTarget = selectMobs;
                } else if (entity instanceof ItemEntity || entity instanceof ExperienceOrbEntity) {
                    realclientTarget = selectItems;
                }
            }
            boolean donorTarget = chamsEnabled
                    && !entity.isInvisible() && distanceSquared <= chamsDistanceSquared
                    && ((entity instanceof PlayerEntity player && selectDonorPlayers
                    && (player != mc.player || thirdPerson))
                    || (!(entity instanceof PlayerEntity) && !(entity instanceof ItemEntity)
                    && !(entity instanceof ExperienceOrbEntity)
                    && (entity instanceof EndCrystalEntity ? selectDonorCrystals
                    : (entity.getType().getSpawnGroup() == SpawnGroup.MONSTER
                        ? selectDonorHostile : selectDonorPassive)))
                    || ((entity instanceof ItemEntity || entity instanceof ExperienceOrbEntity) && selectDonorItems));
            if (!realclientTarget && !donorTarget) {
                continue;
            }

            boolean proximity = realclientTarget && proximityEnabled && entity instanceof PlayerEntity && entity != mc.player
                    && distanceSquared <= proximityRangeSquared;
            if (realclientTarget) {
                List<Entity> targetEntities;
                ScreenBounds targetBounds;
                if (friend) {
                    if (proximity) {
                        targetEntities = proximityFriendEntities;
                        targetBounds = proximityFriendBounds;
                    } else {
                        targetEntities = friendEntities;
                        targetBounds = friendBounds;
                    }
                } else if (proximity) {
                    targetEntities = proximityEntities;
                    targetBounds = proximityBounds;
                } else {
                    targetEntities = normalEntities;
                    targetBounds = normalBounds;
                }
                targetEntities.add(entity);
                includeEntityScreenBounds(targetBounds, entity, tickDelta, projectionScale,
                        captureFramebufferWidth, captureFramebufferHeight);
                if (proximity) {
                    closestProximityTargetSquared = Math.min(closestProximityTargetSquared, distanceSquared);
                }
            }
            if (donorTarget) {
                List<Entity> targetEntities = friend ? chamsFriendEntities : chamsEntities;
                ScreenBounds targetBounds = friend ? chamsFriendBounds : chamsBounds;
                targetEntities.add(entity);
                includeEntityScreenBounds(targetBounds, entity, tickDelta, projectionScale,
                        captureFramebufferWidth, captureFramebufferHeight);
            }
        }
        boolean hasNormalTargets = !normalEntities.isEmpty();
        boolean hasFriends = !friendEntities.isEmpty();
        boolean hasProximityTargets = !proximityEntities.isEmpty();
        boolean hasProximityFriends = !proximityFriendEntities.isEmpty();
        boolean hasChamsTargets = !chamsEntities.isEmpty();
        boolean hasChamsFriends = !chamsFriendEntities.isEmpty();

        updateProximityOpacity(Double.isFinite(closestProximityTargetSquared)
                ? Math.sqrt(closestProximityTargetSquared) : Double.POSITIVE_INFINITY);
        boolean captureProximity = (hasProximityTargets || hasProximityFriends)
                && proximityOpacity > PROXIMITY_CAPTURE_EPSILON;
        if (hasNormalTargets) {
            capture.beginFrame(cameraPos, event.cameraRotationView(), worldViewMatrix);
        }
        if (hasFriends) {
            friendCapture.beginFrame(cameraPos, event.cameraRotationView(), worldViewMatrix);
        }
        if (hasProximityTargets && captureProximity) {
            proximityCapture.beginFrame(cameraPos, event.cameraRotationView(), worldViewMatrix);
        }
        if (hasProximityFriends && captureProximity) {
            proximityFriendCapture.beginFrame(cameraPos, event.cameraRotationView(), worldViewMatrix);
        }
        if (hasChamsTargets) chamsCapture.beginFrame(cameraPos, event.cameraRotationView(), worldViewMatrix);
        if (hasChamsFriends) chamsFriendCapture.beginFrame(cameraPos, event.cameraRotationView(), worldViewMatrix);

        boolean found = false;
        boolean foundFriends = false;
        boolean foundProximity = false;
        boolean foundProximityFriends = false;
        boolean foundChams = false;
        boolean foundChamsFriends = false;
        renderingShaderPass = true;
        try {

            if (hasNormalTargets) {
                for (Entity entity : normalEntities) {
                    capture.captureEntity(entity, tickDelta);
                    found = true;
                }
                capture.endFrame();
            }

            if (hasFriends) {
                for (Entity entity : friendEntities) {
                    friendCapture.captureEntity(entity, tickDelta);
                    foundFriends = true;
                }
                friendCapture.endFrame();
            }

            if (hasProximityTargets && captureProximity) {
                for (Entity entity : proximityEntities) {
                    proximityCapture.captureEntity(entity, tickDelta);
                    foundProximity = true;
                }
                proximityCapture.endFrame();
            }

            if (hasProximityFriends && captureProximity) {
                for (Entity entity : proximityFriendEntities) {
                    proximityFriendCapture.captureEntity(entity, tickDelta);
                    foundProximityFriends = true;
                }
                proximityFriendCapture.endFrame();
            }
            if (hasChamsTargets) {
                for (Entity entity : chamsEntities) {
                    chamsCapture.captureEntity(entity, tickDelta);
                    foundChams = true;
                }
                chamsCapture.endFrame();
            }
            if (hasChamsFriends) {
                for (Entity entity : chamsFriendEntities) {
                    chamsFriendCapture.captureEntity(entity, tickDelta);
                    foundChamsFriends = true;
                }
                chamsFriendCapture.endFrame();
            }
        } finally {
            renderingShaderPass = false;
            if (capture.isCaptureFrameActive()) {
                capture.endFrame();
            }
            if (friendCapture.isCaptureFrameActive()) {
                friendCapture.endFrame();
            }
            if (proximityCapture.isCaptureFrameActive()) {
                proximityCapture.endFrame();
            }
            if (proximityFriendCapture.isCaptureFrameActive()) {
                proximityFriendCapture.endFrame();
            }
            if (chamsCapture.isCaptureFrameActive()) chamsCapture.endFrame();
            if (chamsFriendCapture.isCaptureFrameActive()) chamsFriendCapture.endFrame();
        }

        capturedTextureId = found && capture.hasCapturedFrame() ? capture.getCapturedColorTextureId() : 0;
        renderedThisFrame = capturedTextureId > 0;
        friendCapturedTextureId = foundFriends && friendCapture.hasCapturedFrame() ? friendCapture.getCapturedColorTextureId() : 0;
        friendsRenderedThisFrame = friendCapturedTextureId > 0;
        proximityCapturedTextureId = foundProximity && proximityCapture.hasCapturedFrame()
                ? proximityCapture.getCapturedColorTextureId() : 0;
        proximityRenderedThisFrame = proximityCapturedTextureId > 0;
        proximityFriendCapturedTextureId = foundProximityFriends && proximityFriendCapture.hasCapturedFrame()
                ? proximityFriendCapture.getCapturedColorTextureId() : 0;
        proximityFriendsRenderedThisFrame = proximityFriendCapturedTextureId > 0;
        chamsCapturedTextureId = foundChams && chamsCapture.hasCapturedFrame() ? chamsCapture.getCapturedColorTextureId() : 0;
        renderedChamsThisFrame = chamsCapturedTextureId > 0;
        chamsFriendCapturedTextureId = foundChamsFriends && chamsFriendCapture.hasCapturedFrame()
                ? chamsFriendCapture.getCapturedColorTextureId() : 0;
        renderedChamsFriendsThisFrame = chamsFriendCapturedTextureId > 0;
        proximityModelAvailable = proximityRenderedThisFrame || proximityFriendsRenderedThisFrame;
        if (renderedThisFrame || friendsRenderedThisFrame || proximityRenderedThisFrame
                || proximityFriendsRenderedThisFrame || renderedChamsThisFrame || renderedChamsFriendsThisFrame) {
            compositedCaptureFrameId = captureFrameId;
        }
    }

    @EventInit
    public void onRender2D(EventScreenPre event) {
        if (!enable || !isPipelineReady()) {
            clearCapturedFrameState();
            return;
        }
        if (compositedCaptureFrameId != captureFrameId) {
            clearCapturedFrameState();
            return;
        }
        boolean hasNormal = renderedThisFrame && capturedTextureId > 0;
        boolean hasFriends = friendsRenderedThisFrame && friendCapturedTextureId > 0;
        boolean hasProximity = proximityRenderedThisFrame && proximityCapturedTextureId > 0
                && proximityOpacity > PROXIMITY_CAPTURE_EPSILON;
        boolean hasProximityFriends = proximityFriendsRenderedThisFrame && proximityFriendCapturedTextureId > 0
                && proximityOpacity > PROXIMITY_CAPTURE_EPSILON;
        boolean hasChams = renderedChamsThisFrame && chamsCapturedTextureId > 0;
        boolean hasChamsFriends = renderedChamsFriendsThisFrame && chamsFriendCapturedTextureId > 0;
        if (!hasNormal && !hasFriends && !hasProximity && !hasProximityFriends && !hasChams && !hasChamsFriends) {
            clearCapturedFrameState();
            return;
        }
        if ((hasNormal && !isSafeCaptureTexture(capturedTextureId))
                || (hasFriends && !isSafeCaptureTexture(friendCapturedTextureId))
                || (hasProximity && !isSafeCaptureTexture(proximityCapturedTextureId))
                || (hasProximityFriends && !isSafeCaptureTexture(proximityFriendCapturedTextureId))
                || (hasChams && !isSafeCaptureTexture(chamsCapturedTextureId))
                || (hasChamsFriends && !isSafeCaptureTexture(chamsFriendCapturedTextureId))) {

            clearCapturedFrameState();
            return;
        }

        event.renderer().flush();

        ShaderEspPipeline.beginShaderEspFrame();
        updateAnimation();
        compositeFramebufferWidth = mc.getWindow().getFramebufferWidth();
        compositeFramebufferHeight = mc.getWindow().getFramebufferHeight();
        if (compositeFramebufferWidth <= 0 || compositeFramebufferHeight <= 0) {
            clearCapturedFrameState();
            return;
        }
        compositeConfiguredColor = resolveConfiguredColor();
        compositeGlow = effects.get("Glow");
        compositeFill = effects.get("Fill Model");
        compositeOutline = effects.get("Outline");
        compositeAnimate = effects.get("Animation");
        compositeGlowIterations = Math.max(1, Math.min(3, Math.round(glow.get().floatValue() / 2.0f)));
        compositeOutlineWidth = outlineWidth.get().floatValue();
        compositeTime = compositeAnimate ? (float) animationTime : 0.0F;

        GlState.Snapshot snapshot = ShaderEspPipeline.beginRender();
        try {
            chamsSceneTexture = (hasChams || hasChamsFriends) && chamsEffects.get("Glass")
                    ? ShaderEspPipeline.captureChamsScene() : 0;
            if (hasNormal) {
                applyCompositeRegion(normalBounds);
                renderRealClientComposite(snapshot, capturedTextureId, 0, 1.0F, false);
            }
            if (hasFriends) {
                applyCompositeRegion(friendBounds);
                renderRealClientComposite(snapshot, friendCapturedTextureId, FRIEND_COLOR, 1.0F, false);
            }
            if (hasProximity) {
                applyCompositeRegion(proximityBounds);
                if (renderProximityDissolve(snapshot, proximityCapturedTextureId, 0, proximityOpacity)) {
                    renderRealClientComposite(snapshot, proximityCapturedTextureId, 0, proximityOpacity, true);
                }
            }
            if (hasProximityFriends) {
                applyCompositeRegion(proximityFriendBounds);
                if (renderProximityDissolve(snapshot, proximityFriendCapturedTextureId,
                        FRIEND_COLOR, proximityOpacity)) {
                    renderRealClientComposite(snapshot, proximityFriendCapturedTextureId, FRIEND_COLOR,
                            proximityOpacity, true);
                }
            }

            if (hasChams) {
                applyCompositeRegion(chamsBounds);
                renderSilentChamsComposite(snapshot, chamsCapturedTextureId, 0);
            }
            if (hasChamsFriends) {
                applyCompositeRegion(chamsFriendBounds);
                renderSilentChamsComposite(snapshot, chamsFriendCapturedTextureId, FRIEND_COLOR);
            }
        } finally {
            ShaderEspPipeline.useFullRenderRegion();
            ShaderEspPipeline.endRender(snapshot);
            clearCapturedFrameState();
        }
    }

    private void renderRealClientComposite(GlState.Snapshot snapshot, int entityTexture, int colorOverride,
                                        float opacity, boolean dissolve) {
        int rawBaseColor = colorOverride != 0 ? colorOverride : compositeConfiguredColor;
        int baseColor = withOpacity(rawBaseColor, opacity);
        int darkColor = withOpacity(Renderer2D.ColorUtil.multDark(rawBaseColor, 0.4f), opacity);
        boolean themeGradient = colorOverride == 0 && !colorMode.is("Custom") && !colorMode.is("Rainbow");
        int[] palette = null;
        if (themeGradient) {
            int paletteCount = Renderer2D.ColorUtil.fillClientPalette(
                    Math.round(255.0f * opacity), paletteScratch);
            palette = paletteCount <= 1 ? paletteOne : paletteCount == 2 ? paletteTwo : paletteThree;
            System.arraycopy(paletteScratch, 0, palette, 0, palette.length);
        }
        if (compositeGlow) {
            int bloomTexture = ShaderEspPipeline.renderShaderEspBloom(entityTexture, compositeGlowIterations, 1.0f, 12.0f);
            if (bloomTexture > 0) {
                ShaderEspPipeline.bindMainTarget(snapshot, compositeFramebufferWidth, compositeFramebufferHeight);
                if (themeGradient) {
                    ShaderEspPipeline.drawPaletteBloomTinted(bloomTexture, palette,
                            compositeFramebufferWidth, compositeFramebufferHeight,
                            dissolve, opacity, compositeTime);
                } else if (dissolve) {
                    ShaderEspPipeline.drawDissolvingBloomTinted(bloomTexture, baseColor,
                            compositeFramebufferWidth, compositeFramebufferHeight, opacity, compositeTime);
                } else {
                    ShaderEspPipeline.drawBloomTinted(bloomTexture, baseColor,
                            compositeFramebufferWidth, compositeFramebufferHeight);
                }
            }
        }
        if (compositeFill) {
            ShaderEspPipeline.bindMainTarget(snapshot, compositeFramebufferWidth, compositeFramebufferHeight);
            if (themeGradient) {
                ShaderEspPipeline.drawPaletteTinted(entityTexture, palette,
                        compositeFramebufferWidth, compositeFramebufferHeight,
                        (float) animationOffset, dissolve, opacity, compositeTime);
            } else if (dissolve) {
                ShaderEspPipeline.drawDissolvingTinted(entityTexture, baseColor, darkColor,
                        compositeFramebufferWidth, compositeFramebufferHeight, compositeAnimate,
                        (float) animationOffset, 0.0f, opacity, compositeTime);
            } else {
                ShaderEspPipeline.drawTinted(entityTexture, baseColor, darkColor,
                        compositeFramebufferWidth, compositeFramebufferHeight, compositeAnimate,
                        (float) animationOffset, 0.0f);
            }
        }
        if (compositeOutline) {
            ShaderEspPipeline.bindMainTarget(snapshot, compositeFramebufferWidth, compositeFramebufferHeight);

            if (themeGradient) {
                ShaderEspPipeline.drawPaletteSharpOutline(entityTexture, palette,
                        compositeOutlineWidth, compositeFramebufferWidth,
                        compositeFramebufferHeight, dissolve, opacity, compositeTime);
            } else if (dissolve) {
                ShaderEspPipeline.drawDissolvingSharpOutline(entityTexture, baseColor, compositeOutlineWidth,
                        compositeFramebufferWidth, compositeFramebufferHeight, opacity, compositeTime);
            } else {
                ShaderEspPipeline.drawSharpOutline(entityTexture, baseColor, compositeOutlineWidth,
                        compositeFramebufferWidth, compositeFramebufferHeight);
            }
        }
    }

    private boolean renderProximityDissolve(GlState.Snapshot snapshot, int entityTexture, int colorOverride,
                                             float opacity) {
        int accent = withOpacity(colorOverride != 0 ? colorOverride : compositeConfiguredColor, 1.0F);
        if (!ShaderEspPipeline.prepareProximityDissolveMask(entityTexture, opacity, compositeTime)) {
            return false;
        }
        ShaderEspPipeline.bindMainTarget(snapshot, compositeFramebufferWidth, compositeFramebufferHeight);
        ShaderEspPipeline.drawProximityDissolve(entityTexture, accent, opacity, compositeTime,
                compositeFramebufferWidth, compositeFramebufferHeight);
        return true;
    }

    private void renderSilentChamsComposite(GlState.Snapshot snapshot, int entityTexture, int colorOverride) {
        boolean fill = chamsEffects.get("Shader Fill");
        boolean internal = chamsMode.is("Internal") || chamsMode.is("Both");
        boolean glow = chamsEffects.get("Glow") && !chamsMode.is("Internal");
        int baseColor = colorOverride != 0 ? colorOverride : resolveChamsColor();
        float time = (System.nanoTime() / 1_000_000_000.0F) * chamsShaderSpeed.get().floatValue();
        ShaderEspPipeline.drawSilentChams(snapshot, entityTexture, chamsSceneTexture, baseColor,
                chamsShader.get(), originalTexture.get(), fill, chamsEffects.get("Solid"), chamsEffects.get("Glass"),
                chamsEffects.get("Outline"), glow, internal,
                chamsMirror.get(), chamsAdditiveGlow.get(), chamsOpacity.get().floatValue(), time,
                chamsOutlineThickness.get().floatValue(), chamsGlowRadius.get().floatValue(),
                chamsGlowStrength.get().floatValue(), chamsGlassBlur.get().floatValue(),
                compositeFramebufferWidth, compositeFramebufferHeight);
    }

    private int resolveConfiguredColor() {
        if (colorMode.is("Custom")) return color.getRGBAWithAlpha();
        if (colorMode.is("Rainbow")) {
            float hue = (System.nanoTime() % 6_000_000_000L) / 6_000_000_000.0F;
            return java.awt.Color.HSBtoRGB(hue, 1.0F, 1.0F) | 0xFF000000;
        }
        return Renderer2D.ColorUtil.getClientColor();
    }

    private int resolveChamsColor() {
        if (chamsColorMode.is("Custom")) return chamsColor.getRGBAWithAlpha();
        if (chamsColorMode.is("Rainbow")) {
            float hue = (System.nanoTime() % 6_000_000_000L) / 6_000_000_000.0F;
            return java.awt.Color.HSBtoRGB(hue, 1.0F, 1.0F) | 0xFF000000;
        }
        return Renderer2D.ColorUtil.getClientColor();
    }

    private void clearCapturedFrameState() {
        renderedThisFrame = false;
        capturedTextureId = 0;
        friendsRenderedThisFrame = false;
        friendCapturedTextureId = 0;
        proximityRenderedThisFrame = false;
        proximityCapturedTextureId = 0;
        proximityFriendsRenderedThisFrame = false;
        proximityFriendCapturedTextureId = 0;
        renderedChamsThisFrame = false;
        renderedChamsFriendsThisFrame = false;
        chamsCapturedTextureId = 0;
        chamsFriendCapturedTextureId = 0;
        chamsSceneTexture = 0;
        compositedCaptureFrameId = -1L;
        EntityFramebufferCaptureManager.getInstance().invalidateFrame();
        friendCapture.invalidateFrame();
        proximityCapture.invalidateFrame();
        proximityFriendCapture.invalidateFrame();
        chamsCapture.invalidateFrame();
        chamsFriendCapture.invalidateFrame();
    }

    private boolean isSafeCaptureTexture(int textureId) {
        if (textureId <= 0) {
            return false;
        }
        if (mc.getFramebuffer() != null && mc.getFramebuffer().getColorAttachment() instanceof GlTexture mainColor) {
            return mainColor.getGlId() != textureId;
        }
        return true;
    }

    private boolean isFriend(Entity entity) {
        return entity instanceof AbstractClientPlayerEntity player
                && player != mc.player
                && FriendStorage.isFriend(player.getGameProfile().name());
    }

    private static boolean containsCamera(Entity entity, double x, double y, double z) {
        net.minecraft.util.math.Box box = entity.getBoundingBox();
        return x >= box.minX - CAMERA_INTERSECTION_PADDING && x < box.maxX + CAMERA_INTERSECTION_PADDING
                && y >= box.minY - CAMERA_INTERSECTION_PADDING && y < box.maxY + CAMERA_INTERSECTION_PADDING
                && z >= box.minZ - CAMERA_INTERSECTION_PADDING && z < box.maxZ + CAMERA_INTERSECTION_PADDING;
    }

    private void includeEntityScreenBounds(ScreenBounds bounds, Entity entity, float tickDelta,
                                           float projectionScale, int framebufferWidth, int framebufferHeight) {
        if (bounds.fullFramebuffer || framebufferWidth <= 0 || framebufferHeight <= 0) return;
        Box box = entity.getBoundingBox();
        double offsetX = MathHelper.lerp(tickDelta, entity.lastRenderX, entity.getX()) - entity.getX();
        double offsetY = MathHelper.lerp(tickDelta, entity.lastRenderY, entity.getY()) - entity.getY();
        double offsetZ = MathHelper.lerp(tickDelta, entity.lastRenderZ, entity.getZ()) - entity.getZ();
        double minX = box.minX + offsetX;
        double minY = box.minY + offsetY;
        double minZ = box.minZ + offsetZ;
        double maxX = box.maxX + offsetX;
        double maxY = box.maxY + offsetY;
        double maxZ = box.maxZ + offsetZ;
        float entityMinX = Float.POSITIVE_INFINITY;
        float entityMinY = Float.POSITIVE_INFINITY;
        float entityMaxX = Float.NEGATIVE_INFINITY;
        float entityMaxY = Float.NEGATIVE_INFINITY;

        for (int corner = 0; corner < 8; corner++) {
            Vector3f projected = Mathf.worldSpaceToScreenSpace(
                    (corner & 1) == 0 ? minX : maxX,
                    (corner & 4) == 0 ? minY : maxY,
                    (corner & 2) == 0 ? minZ : maxZ,
                    boundsProjectionScratch);
            float x = projected.x * projectionScale;
            float y = projected.y * projectionScale;
            if (!(projected.z > 0.0F && projected.z < 1.0F)
                    || !Float.isFinite(x) || !Float.isFinite(y)
                    || Math.abs(x) > framebufferWidth * 8.0F
                    || Math.abs(y) > framebufferHeight * 8.0F) {
                bounds.fullFramebuffer = true;
                return;
            }
            bounds.include(x, y);
            if (x < entityMinX) entityMinX = x;
            if (y < entityMinY) entityMinY = y;
            if (x > entityMaxX) entityMaxX = x;
            if (y > entityMaxY) entityMaxY = y;
        }

        bounds.modelReserve = Math.max(bounds.modelReserve,
                Math.max(entityMaxX - entityMinX, entityMaxY - entityMinY) * 0.5F);
    }

    private void applyCompositeRegion(ScreenBounds bounds) {
        if (bounds.fullFramebuffer || bounds.empty()) {
            ShaderEspPipeline.useFullRenderRegion();
            return;
        }
        int padding = Math.max(POST_PROCESS_REGION_PADDING, (int) Math.ceil(bounds.modelReserve));
        ShaderEspPipeline.setRenderRegion(
                (int) Math.floor(bounds.minX) - padding,
                (int) Math.floor(bounds.minY) - padding,
                (int) Math.ceil(bounds.maxX) + padding,
                (int) Math.ceil(bounds.maxY) + padding);
    }

    private static final class ScreenBounds {
        float minX;
        float minY;
        float maxX;
        float maxY;
        float modelReserve;
        boolean fullFramebuffer;

        void reset() {
            minX = minY = Float.POSITIVE_INFINITY;
            maxX = maxY = Float.NEGATIVE_INFINITY;
            modelReserve = 0.0F;
            fullFramebuffer = false;
        }

        void include(float x, float y) {
            if (x < minX) minX = x;
            if (y < minY) minY = y;
            if (x > maxX) maxX = x;
            if (y > maxY) maxY = y;
        }

        boolean empty() {
            return minX == Float.POSITIVE_INFINITY;
        }
    }

    private boolean isProximityTarget(Entity entity) {
        if (!proximityFade.get()) {
            return false;
        }
        double captureRange = proximityFadeDistance.get() + 1.5;
        return entity instanceof PlayerEntity
                && entity != mc.player
                && mc.player.squaredDistanceTo(entity) <= captureRange * captureRange;
    }

    private void updateProximityOpacity(double closestDistance) {
        float target = 1.0F;
        if (Double.isFinite(closestDistance)) {
            double fadeFar = proximityFadeDistance.get();
            float progress = (float) Math.max(0.0, Math.min(1.0,
                    (closestDistance - PROXIMITY_FADE_NEAR) / (fadeFar - PROXIMITY_FADE_NEAR)));

            target = progress * progress * (3.0F - 2.0F * progress);
        }

        long now = System.nanoTime();
        if (lastProximityNanos == 0L) {
            proximityOpacity = target;
        } else {
            double delta = Math.min(0.1, (now - lastProximityNanos) / 1_000_000_000.0);
            float blend = (float) (1.0 - Math.exp(-delta * 9.0));
            proximityOpacity += (target - proximityOpacity) * blend;
        }
        lastProximityNanos = now;
    }

    private static int withOpacity(int color, float opacity) {
        int sourceAlpha = (color >>> 24) & 0xFF;
        if (sourceAlpha == 0) {
            sourceAlpha = 0xFF;
        }
        int alpha = Math.max(0, Math.min(0xFF, Math.round(sourceAlpha * opacity)));
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    private boolean isPipelineReady() {
        try {
            return ShaderEspPipeline.isReady();
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private boolean isAnyEffectEnabled() {
        return effects.get("Outline") || effects.get("Glow") || effects.get("Fill Model") || isChamsActive();
    }

    private boolean isChamsActive() {
        return chamsOpacity.get().floatValue() > 0.001F
                && (chamsEffects.get("Shader Fill") || chamsEffects.get("Solid")
                || chamsEffects.get("Glass") || chamsEffects.get("Outline") || chamsEffects.get("Glow"));
    }

    private boolean hasChamsGlow() {
        return chamsEffects.get("Glow") && !chamsMode.is("Internal");
    }

    private boolean hasAnyChamsEffect() {
        return chamsEffects.get("Shader Fill") || chamsEffects.get("Solid") || chamsEffects.get("Glass")
                || chamsEffects.get("Outline") || chamsEffects.get("Glow");
    }

    private void updateAnimation() {
        long now = System.nanoTime();
        if (effects.get("Animation")) {
            if (lastAnimationNanos != 0L) {
                double delta = Math.max(0.0, Math.min(0.1,
                        (now - lastAnimationNanos) / 1_000_000_000.0));
                animationTime += delta * animationSpeed.get();
                animationOffset = animationTime - Math.floor(animationTime);
            }
        } else {
            animationOffset = 0.0;
        }
        lastAnimationNanos = now;
    }
}
