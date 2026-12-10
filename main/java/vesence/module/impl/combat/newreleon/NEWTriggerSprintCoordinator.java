package vesence.module.impl.combat.newreleon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.PlayerInput;
import vesence.module.impl.combat.newreleon.aura.attack.NEWStrikeManager;

public final class NEWTriggerSprintCoordinator {
    public static final NEWTriggerSprintCoordinator INSTANCE = new NEWTriggerSprintCoordinator();

    private static final int RELEASE_TICKS = 3;
    private static final int FORWARD_RELEASE_TICKS = 1;
    private static final int MAX_HOLD_TICKS = 4;

    private Object playerContext;
    private Object worldContext;
    private int targetId = Integer.MIN_VALUE;
    private int armedAtAge = Integer.MIN_VALUE;
    private int releaseUntilAge = Integer.MIN_VALUE;
    /** Consecutive windows armed for the same target; a failed hit cannot hold sprint forever. */
    private int armedWindows;
    private static final int MAX_ARMED_WINDOWS = 4;

    private NEWTriggerSprintCoordinator() {
    }

    public void update(NEWTriggerBot triggerBot, MinecraftClient client, NEWStrikeManager strikeManager) {
        if (client == null || client.player == null || client.world == null) {
            reset();
            return;
        }
        ensureContext(client);

        if (!isEligible(triggerBot, client.player)) {
            clearWindow();
            return;
        }

        int age = client.player.age;
        int currentTargetId = triggerBot.target.getId();
        if (isArmed()) {
            if (currentTargetId != targetId || age > releaseUntilAge) {
                clearWindow();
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
            if (currentTargetId == targetId && armedWindows >= MAX_ARMED_WINDOWS) {
                return; // give the sprint back; the actual hit check decides the rest
            }
            if (currentTargetId != targetId) {
                armedWindows = 0;
            }
            armedWindows++;
            targetId = currentTargetId;
            armedAtAge = age;
            releaseUntilAge = age + MAX_HOLD_TICKS;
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
        if (!shouldSuppressSprint()) {
            return false;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        int readyAge = armedAtAge + RELEASE_TICKS - 1;
        int releaseFromAge = readyAge - FORWARD_RELEASE_TICKS + 1;
        return client.player.age >= releaseFromAge && client.player.age <= readyAge;
    }

    public boolean shouldSuppressSprint() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!isArmed() || client.player == null || client.world == null
                || client.player != playerContext || client.world != worldContext) {
            return false;
        }
        return client.player.age <= releaseUntilAge;
    }

    public boolean isAttackReady(NEWTriggerBot triggerBot) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (triggerBot == null || !triggerBot.isOnlyCrits()) {
            return true;
        }
        if (client.player == null) {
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
        return isArmed()
                && triggerBot.target != null
                && triggerBot.target.getId() == targetId
                && client.player.age >= armedAtAge + RELEASE_TICKS - 1
                && client.player.age <= releaseUntilAge;
    }

    public void onAttackCompleted() {
        armedWindows = 0;
        clearWindow();
    }

    public void reset() {
        playerContext = null;
        worldContext = null;
        clearWindow();
    }

    private void ensureContext(MinecraftClient client) {
        if (playerContext != client.player || worldContext != client.world) {
            playerContext = client.player;
            worldContext = client.world;
            clearWindow();
        }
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

    private boolean isArmed() {
        return armedAtAge != Integer.MIN_VALUE;
    }

    private void clearWindow() {
        targetId = Integer.MIN_VALUE;
        armedAtAge = Integer.MIN_VALUE;
        releaseUntilAge = Integer.MIN_VALUE;
    }
}
