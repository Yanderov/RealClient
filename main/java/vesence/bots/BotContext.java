package vesence.bots;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.HitResult;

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
        mc.currentScreen = session.screen();
        current = session;
        thread = Thread.currentThread();
        return true;
    }

    public static void exit(BotSession session) {
        if (current != session) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        session.setWorld(mc.world);
        session.setPlayer(mc.player);
        session.setInteraction(mc.interactionManager);
        session.setScreen(mc.currentScreen);
        if (mc.player != null) session.setHandler(mc.player.networkHandler);
        mc.world = world;
        mc.player = player;
        mc.interactionManager = interaction;
        mc.crosshairTarget = crosshair;
        mc.targetedEntity = targeted;
        mc.currentScreen = screen;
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
        return session != null && !BotManager.get().isForeground(session);
    }

    /** True on the thread that has a swapped context: client modules must not react to what happens there. */
    public static boolean swappedOnThisThread() {
        return thread == Thread.currentThread();
    }
}
