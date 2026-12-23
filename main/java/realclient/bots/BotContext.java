package realclient.bots;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConnection;
import realclient.utils.rotation.impl.URotations;

/**
 * Temporarily makes one session's world, player, interaction manager and screen the client's current ones, so that
 * vanilla code (packet handlers, entity ticks) works on that session. Render thread only.
 */
public final class BotContext {
    private static BotSession current;
    private static volatile Thread thread;
    private static ClientWorld world;
    private static ClientPlayerEntity player;
    private static ClientPlayerInteractionManager interaction;
    private static HitResult crosshair;
    private static Entity targeted;
    private static Screen screen;
    private static URotations.State savedRotationState;
    private static NEWAngleConnection.State savedConnectionState;
    private static Map<UUID, BossBar> savedBossBars;

    private BotContext() {
    }

    public static boolean enter(BotSession session) {
        if (current != null) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        world = mc.world;
        player = mc.player;
        interaction = mc.interactionManager;
        crosshair = mc.crosshairTarget;
        targeted = mc.targetedEntity;
        screen = mc.currentScreen;
        mc.world = session.world();
        mc.player = session.player();
        mc.interactionManager = session.interaction();
        mc.crosshairTarget = null;
        mc.targetedEntity = null;
        // A background bot has no real screen: installing its stored container screen
        // made every module bail on its mc.currentScreen == null checks forever.
        BotManager manager0 = BotManager.peek();
        mc.currentScreen = (manager0 == null || manager0.isForeground(session)) ? session.screen() : null;
        current = session;
        thread = Thread.currentThread();
        // Rotation/FreeLook state is global: park the foreground session's aim task and
        // start this session from its own yaw/pitch, so neither session inherits the
        // other's rotation target (the bot visibly turned "somewhere" on switch).
        savedRotationState = URotations.captureState();
        URotations.resetForSession();
        // The aura rotation connection is a global singleton whose currentAngle is
        // applied straight into mc.player yaw/pitch. Without swapping it, a background
        // bot's aura aim leaked into the foreground account every tick and the camera
        // twitched between the two sessions' angles. Park the foreground state and
        // start the bot from a clean connection; restore on exit.
        savedConnectionState = NEWAngleConnection.INSTANCE.captureState();
        NEWAngleConnection.INSTANCE.reset();
        swapBossBarsIn(session);
        computeCrosshair(session.player());
        return true;
    }

    /** The HUD boss-bar map is global: park the foreground session's bars and install this session's. */
    private static void swapBossBarsIn(BotSession session) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.inGameHud == null) return;
            Map<UUID, BossBar> live = ((realclient.mixin.BossBarHudAccessor) (Object) mc.inGameHud.getBossBarHud()).getBossBars();
            savedBossBars = new HashMap<>(live);
            live.clear();
            live.putAll(session.bossBars());
        } catch (Throwable ignored) {
        }
    }

    private static void swapBossBarsOut(BotSession session) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.inGameHud == null) return;
            Map<UUID, BossBar> live = ((realclient.mixin.BossBarHudAccessor) (Object) mc.inGameHud.getBossBarHud()).getBossBars();
            session.setBossBars(new HashMap<>(live));
            live.clear();
            if (savedBossBars != null) live.putAll(savedBossBars);
        } catch (Throwable ignored) {
        }
        savedBossBars = null;
    }

    /**
     * The renderer only computes the crosshair for the session on screen; background module
     * code (TapeMouse doAttack, aura raycasts through crosshairTarget) needs this session's
     * own. Same block/entity search the vanilla GameRenderer does, once per entered tick.
     */
    private static void computeCrosshair(ClientPlayerEntity player) {
        if (player == null || player.getEntityWorld() == null) return;
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            Vec3d eye = player.getEyePos();
            Vec3d look = player.getRotationVec(1.0F);
            double range = player.getBlockInteractionRange();
            Vec3d end = eye.add(look.multiply(range));
            BlockHitResult blockHit = player.getEntityWorld().raycast(
                    new RaycastContext(eye, end, RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, player));
            double best = blockHit.getType() == HitResult.Type.MISS ? range : eye.distanceTo(blockHit.getPos());
            EntityHitResult entityHit = null;
            Box search = player.getBoundingBox().stretch(look.multiply(range)).expand(1.0);
            for (Entity entity : player.getEntityWorld().getEntitiesByClass(Entity.class, search, Entity::canHit)) {
                if (entity == player) continue;
                Optional<Vec3d> hit = entity.getBoundingBox().raycast(eye, end);
                if (hit.isEmpty()) continue;
                double distance = eye.distanceTo(hit.get());
                if (distance < best) {
                    best = distance;
                    entityHit = new EntityHitResult(entity, hit.get());
                }
            }
            mc.crosshairTarget = entityHit != null ? entityHit : blockHit;
            mc.targetedEntity = entityHit != null ? entityHit.getEntity() : null;
        } catch (Throwable ignored) {
            MinecraftClient mc = MinecraftClient.getInstance();
            mc.crosshairTarget = null;
            mc.targetedEntity = null;
        }
    }

    public static void exit(BotSession session) {
        if (current != session) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        session.setWorld(mc.world);
        session.setPlayer(mc.player);
        session.setInteraction(mc.interactionManager);
        BotManager manager1 = BotManager.peek();
        if (manager1 == null || manager1.isForeground(session)) session.setScreen(mc.currentScreen);
        if (mc.player != null) session.setHandler(mc.player.networkHandler);
        mc.world = world;
        mc.player = player;
        mc.interactionManager = interaction;
        mc.crosshairTarget = crosshair;
        mc.targetedEntity = targeted;
        mc.currentScreen = screen;
        URotations.restoreState(savedRotationState);
        savedRotationState = null;
        NEWAngleConnection.INSTANCE.restoreState(savedConnectionState);
        savedConnectionState = null;
        swapBossBarsOut(session);
        thread = null;
        current = null;
        world = null;
        player = null;
        interaction = null;
        crosshair = null;
        targeted = null;
        screen = null;
        if (session.state() == BotState.CONNECTING && session.world() != null && session.player() != null) {
            session.setState(BotState.CONNECTED);
        }
    }

    public static BotSession current() {
        return current;
    }

    /** Client code is running on behalf of a session that is not the one on screen. */
    public static boolean background() {
        BotSession session = current;
        if (session == null) return false;
        BotManager manager = BotManager.peek();
        return manager != null && !manager.isForeground(session);
    }

    /** True on the thread that has a swapped context: client modules must not react to what happens there. */
    public static boolean swappedOnThisThread() {
        return thread == Thread.currentThread();
    }
}
