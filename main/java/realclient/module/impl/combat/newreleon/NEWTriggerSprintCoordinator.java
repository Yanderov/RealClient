package realclient.module.impl.combat.newreleon;

import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.PlayerInput;
import realclient.module.impl.combat.newreleon.aura.attack.NEWStrikeManager;

public final class NEWTriggerSprintCoordinator {
    public static final NEWTriggerSprintCoordinator INSTANCE = new NEWTriggerSprintCoordinator();

    private static final int RELEASE_TICKS = 3;
    private static final int FORWARD_RELEASE_TICKS = 1;
    private static final int MAX_HOLD_TICKS = 4;
    /** Consecutive windows armed for the same target; a failed hit cannot hold sprint forever. */
    private static final int MAX_ARMED_WINDOWS = 4;

    /** Sprint-suppression window of one player session. Background and foreground players
     *  alternate every client tick, so a single shared context reset the window on every
     *  flip and crit windows for TriggerBot never actually armed. */
    private static final class Window {
        private Object world;
        private int targetId = Integer.MIN_VALUE;
        private int armedAtAge = Integer.MIN_VALUE;
        private int releaseUntilAge = Integer.MIN_VALUE;
        private int armedWindows;
    }

    private final Map<Object, Window> windows = new IdentityHashMap<>();

    private NEWTriggerSprintCoordinator() {
    }

    private Window windowFor(Object player, Object world, boolean create) {
        if (player == null) return null;
        Window window = this.windows.get(player);
        if (window == null) {
            if (!create) return null;
            window = new Window();
            window.world = world;
            this.windows.put(player, window);
            return window;
        }
        if (window.world != world) {
            if (!create) return null;
            clearWindow(window);
            window.armedWindows = 0;
            window.world = world;
        }
        return window;
    }

    public void update(NEWTriggerBot triggerBot, MinecraftClient client, NEWStrikeManager strikeManager) {
        if (client == null || client.player == null || client.world == null) {
            reset();
            return;
        }
        Window window = windowFor(client.player, client.world, true);

        if (!isEligible(triggerBot, client.player)) {
            clearWindow(window);
            return;
        }

        int age = client.player.age;
        int currentTargetId = triggerBot.target.getId();
        if (isArmed(window)) {
            if (currentTargetId != window.targetId || age > window.releaseUntilAge) {
                clearWindow(window);
            } else {
                return;
            }
        }

        boolean jumpIntent = client.options != null && client.options.jumpKey.isPressed();
        boolean criticalIntent = !client.player.isOnGround() || jumpIntent;
        if (!criticalIntent && !triggerBot.isSmartCritsEnabled()) {
            return;
        }

        boolean attackWindowPredicted = strikeManager != null
                && strikeManager.isTriggerAttackReadyWithin(triggerBot, RELEASE_TICKS);
        if (attackWindowPredicted) {
            if (currentTargetId == window.targetId && window.armedWindows >= MAX_ARMED_WINDOWS) {
                return; // give the sprint back; the actual hit check decides the rest
            }
            if (currentTargetId != window.targetId) {
                window.armedWindows = 0;
            }
            window.armedWindows++;
            window.targetId = currentTargetId;
            window.armedAtAge = age;
            window.releaseUntilAge = age + MAX_HOLD_TICKS;
        }
    }

    public PlayerInput apply(PlayerInput input) {
        if (input == null || !shouldSuppressSprint()) {
            return input;
        }
        return new PlayerInput(shouldReleaseForward() ? false : input.forward(),
                input.backward(), input.left(), input.right(),
                input.jump(), input.sneak(), false);
    }

    public boolean shouldReleaseForward() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null) return false;
        Window window = windowFor(client.player, client.world, false);
        if (window == null || !isArmed(window)) {
            return false;
        }
        int readyAge = window.armedAtAge + RELEASE_TICKS - 1;
        int releaseFromAge = readyAge - FORWARD_RELEASE_TICKS + 1;
        return client.player.age >= releaseFromAge && client.player.age <= readyAge;
    }

    public boolean shouldSuppressSprint() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || client.world == null) {
            return false;
        }
        Window window = windowFor(client.player, client.world, false);
        if (window == null || !isArmed(window)) {
            return false;
        }
        return client.player.age <= window.releaseUntilAge;
    }

    public boolean isAttackReady(NEWTriggerBot triggerBot) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (triggerBot == null || !triggerBot.isOnlyCrits()) {
            return true;
        }
        if (client == null || client.player == null) {
            return false;
        }
        // No sprint reset can help in water/lava/elytra/vehicle states; blocking the hit
        // there made TriggerBot silently do nothing even though the crit check passed.
        if (hasMovementRestrictions(client.player)) {
            return true;
        }
        boolean jumpIntent = client.options != null && client.options.jumpKey.isPressed();
        if (triggerBot.isSmartCritsEnabled() && client.player.isOnGround() && !jumpIntent) {
            return true;
        }
        Window window = windowFor(client.player, client.world, false);
        return window != null
                && isArmed(window)
                && triggerBot.target != null
                && triggerBot.target.getId() == window.targetId
                && client.player.age >= window.armedAtAge + RELEASE_TICKS - 1
                && client.player.age <= window.releaseUntilAge;
    }

    public void onAttackCompleted() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null) return;
        Window window = windowFor(client.player, client.world, false);
        if (window == null) return;
        window.armedWindows = 0;
        clearWindow(window);
    }

    public void reset() {
        this.windows.clear();
    }

    private boolean isEligible(NEWTriggerBot triggerBot, ClientPlayerEntity player) {
        return triggerBot != null
                && triggerBot.isEnabled()
                && triggerBot.isOnlyCrits()
                && triggerBot.target != null
                && triggerBot.target.isAlive()
                && !hasMovementRestrictions(player);
    }

    private boolean hasMovementRestrictions(ClientPlayerEntity player) {
        return player.hasVehicle()
                || player.isClimbing()
                || player.isTouchingWater()
                || player.isSubmergedInWater()
                || player.isInLava()
                || player.isGliding()
                || player.isSwimming()
                || player.getAbilities().flying
                || player.hasStatusEffect(StatusEffects.BLINDNESS)
                || player.hasStatusEffect(StatusEffects.LEVITATION);
    }

    private boolean isArmed(Window window) {
        return window != null && window.armedAtAge != Integer.MIN_VALUE;
    }

    private void clearWindow(Window window) {
        window.targetId = Integer.MIN_VALUE;
        window.armedAtAge = Integer.MIN_VALUE;
        window.releaseUntilAge = Integer.MIN_VALUE;
    }
}
