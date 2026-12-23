package realclient.module.impl.combat.newreleon.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.newreleon.event.annotation.NEWSubscribeEvent;
import realclient.module.impl.combat.newreleon.event.impl.NEWPacketEvent;
import realclient.module.impl.combat.newreleon.event.impl.NEWPlayerVelocityStrafeEvent;
import realclient.module.impl.combat.newreleon.event.impl.NEWRotationUpdateEvent;
import realclient.module.impl.combat.newreleon.event.impl.NEWTickEvent;
import realclient.module.impl.combat.newreleon.event.types.NEWEventPhase;
import realclient.module.api.Module;
import realclient.module.impl.combat.newreleon.aura.back.NEWBackAngle;
import realclient.module.impl.combat.newreleon.aura.impl.NEWRotateConstructor;
import realclient.module.impl.combat.newreleon.aura.util.NEWTaskPriority;
import realclient.module.impl.combat.newreleon.aura.util.NEWTaskProcessor;
import realclient.module.impl.combat.newreleon.NEWCombatRuntime;
import realclient.module.impl.combat.newreleon.NEWBaritoneMovementHelper;
import realclient.module.impl.combat.newreleon.NEWAttackAura;
import realclient.module.impl.delta.assistant.DeltaUseableHandler;
import realclient.utils.rotation.impl.FreeLookUtil;
import realclient.utils.rotation.impl.URotations;

public class NEWAngleConnection {
    public static final NEWAngleConnection INSTANCE = new NEWAngleConnection();
    private static final NEWRotateConstructor USE_ITEM_RETURN_SMOOTH = new NEWBackAngle(0.95F);

    private final NEWTaskProcessor<NEWAngleConstructor> rotationPlanTaskProcessor = new NEWTaskProcessor<>();
    private NEWAngleConstructor lastRotationPlan;
    private NEWAngle currentAngle;
    private NEWAngle previousAngle;
    private NEWAngle serverAngle = NEWAngle.DEFAULT;
    private NEWAngle fakeAngle;
    private NEWAngle previousFakeAngle;
    private Float fakeBodyYaw;
    private Float previousFakeBodyYaw;
    private boolean returning;
    private int forcePacketRotationTicks;
    private boolean useItemReturnPending;
    private int staleInactiveTicks;
    private boolean rotationRequestedThisTick;
    private boolean queuedRotationTaskThisTick;
    private boolean deltaUseLookOverrideThisTick;
    private int deltaWindUseRotationAge = -1;
    /** Session the rotation state belongs to; a bot switch or dimension change starts clean. */
    private net.minecraft.client.network.ClientPlayerEntity sessionPlayer;
    private net.minecraft.client.world.ClientWorld sessionWorld;

    public void setRotation(NEWAngle value) {
        if (value == null) {
            previousAngle = currentAngle != null ? currentAngle : NEWMathAngle.cameraAngle();
        } else {
            previousAngle = currentAngle;
        }
        currentAngle = value;
    }

    public NEWAngle getCurrentAngle() {
        return currentAngle;
    }

    public NEWAngle getRotation() {
        return currentAngle != null ? currentAngle : NEWMathAngle.cameraAngle();
    }

    public NEWAngle getServerAngle() {
        return serverAngle;
    }

    public float getPacketYaw() {
        return getPacketRotation().getYaw();
    }

    public float getPacketPitch() {
        return MathHelper.clamp(getPacketRotation().getPitch(), -90.0F, 90.0F);
    }

    public boolean shouldApplyPacketRotation() {
        if (shouldYieldToBaritone(MinecraftClient.getInstance().player)) {
            return false;
        }
        return currentAngle != null
                || fakeAngle != null
                || (forcePacketRotationTicks > 0 && previousAngle != null);
    }

    public void forcePacketRotation(int ticks) {
        if (ticks > 0) {
            forcePacketRotationTicks = Math.max(forcePacketRotationTicks, ticks);
        }
    }

    public NEWAngle getFakeRotation() {
        if (fakeAngle != null) {
            return fakeAngle;
        }
        return currentAngle != null ? currentAngle : previousAngle != null ? previousAngle : NEWMathAngle.cameraAngle();
    }

    public NEWAngle getFakeAngle() {
        return fakeAngle;
    }

    public NEWAngle getPreviousFakeRotation() {
        if (previousFakeAngle != null) {
            return previousFakeAngle;
        }
        return getFakeRotation();
    }

    public float getFakeBodyYaw() {
        return fakeBodyYaw != null ? fakeBodyYaw : getFakeRotation().getYaw();
    }

    public float getPreviousFakeBodyYaw() {
        return previousFakeBodyYaw != null ? previousFakeBodyYaw : getFakeBodyYaw();
    }

    public void setFakeRotation(NEWAngle angle) {
        angle = normalizeAngle(angle, fakeAngle);
        if (angle == null) {
            previousFakeAngle = null;
            fakeAngle = null;
            previousFakeBodyYaw = null;
            fakeBodyYaw = null;
            return;
        }
        previousFakeAngle = fakeAngle != null ? fakeAngle : angle;
        fakeAngle = angle;

        float targetYaw = angle.getYaw();
        if (fakeBodyYaw == null) {
            fakeBodyYaw = targetYaw;
            previousFakeBodyYaw = targetYaw;
            return;
        }
        previousFakeBodyYaw = fakeBodyYaw;
        float diff = MathHelper.wrapDegrees(targetYaw - fakeBodyYaw);
        fakeBodyYaw += MathHelper.clamp(diff, -8.0F, 8.0F);
    }

    public NEWAngle getPreviousRotation() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) {
            return currentAngle != null ? currentAngle : NEWAngle.DEFAULT;
        }
        return currentAngle != null && previousAngle != null ? previousAngle : new NEWAngle(client.player.lastYaw, client.player.lastPitch);
    }

    public NEWAngle getMoveRotation() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (shouldYieldToBaritone(client.player)) {
            return NEWMathAngle.cameraAngle();
        }
        NEWAngleConstructor rotationPlan = getCurrentRotationPlan();
        return currentAngle != null && rotationPlan != null && rotationPlan.isMoveCorrection()
                ? currentAngle
                : NEWMathAngle.cameraAngle();
    }

    public boolean isMoveCorrectionActive() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (isDeltaAuraPathActive() || shouldYieldToBaritone(client.player)) {
            return false;
        }
        NEWAngleConstructor rotationPlan = getCurrentRotationPlan();
        return currentAngle != null && rotationPlan != null && rotationPlan.isMoveCorrection();
    }

    public boolean isFreeCorrectionActive() {
        NEWAngleConstructor rotationPlan = getCurrentRotationPlan();
        return isMoveCorrectionActive() && rotationPlan != null && rotationPlan.isFreeCorrection();
    }

    public boolean isReturning() {
        return returning;
    }

    public boolean isUseItemReturnPending() {
        return useItemReturnPending;
    }

    public NEWAngleConstructor getCurrentRotationPlan() {
        NEWAngleConstructor activePlan = rotationPlanTaskProcessor.fetchActiveTaskValue();
        return activePlan != null ? activePlan : lastRotationPlan;
    }

    public void rotateTo(NEWAngle.NEWVecRotation vecRotation, LivingEntity entity, int reset, NEWAngleConfig configurable, NEWTaskPriority taskPriority, Module provider) {
        rotateTo(configurable.createRotationPlan(vecRotation.getAngle(), vecRotation.getVec(), entity, reset), taskPriority, provider);
    }

    public void rotateTo(NEWAngle angle, int reset, NEWAngleConfig configurable, NEWTaskPriority taskPriority, Module provider) {
        rotateTo(configurable.createRotationPlan(angle, angle.toVector(), null, reset), taskPriority, provider);
    }

    public void rotateTo(NEWAngle angle, NEWAngleConfig configurable, NEWTaskPriority taskPriority, Module provider) {
        rotateTo(configurable.createRotationPlan(angle, angle.toVector(), null, 1), taskPriority, provider);
    }

    public void rotateTo(NEWAngleConstructor plan, NEWTaskPriority taskPriority, Module provider) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (NEWBaritoneMovementHelper.isBaritoneActive(client.player) && !isDeltaAuraProvider(provider)) {
            return;
        }
        returning = false;
        useItemReturnPending = false;
        rotationRequestedThisTick = true;
        rotationPlanTaskProcessor.addTask(new NEWTaskProcessor.NEWTask<>(1, taskPriority.getPriority(), provider, plan));
    }

    public void update(MinecraftClient client) {
        tick(client);
    }

    public void tick(MinecraftClient client) {
        if (client == null || client.player == null || client.world == null) {
            reset();
            return;
        }
        if (!realclient.bots.BotContext.background()
                && (sessionPlayer != client.player || sessionWorld != client.world)) {
            // The rotation plan was built for another player/world (bot switch, respawn, dimension).
            // Background bot ticks alternate with foreground ticks: resetting on every flip
            // would wipe rotation state every tick.
            sessionPlayer = client.player;
            sessionWorld = client.world;
            reset();
        }
        if (shouldYieldToBaritone(client.player)) {
            if (hasAnyRotationState()) {
                reset();
            }
            return;
        }

        if (forcePacketRotationTicks > 0) {
            forcePacketRotationTicks--;
        }

        rotationRequestedThisTick = false;
        queuedRotationTaskThisTick = false;
        deltaUseLookOverrideThisTick = false;
        advanceDeltaWindUseRotation(client);
        realclient.event.EventManager.call(new realclient.zenith.event.ZClientTickEvent());
        NEWCombatRuntime.postEvent(new NEWRotationUpdateEvent(NEWEventPhase.PRE));
        queuedRotationTaskThisTick = rotationPlanTaskProcessor.fetchActiveTaskValue() != null;
        if (DeltaUseableHandler.INSTANCE.claimsAuraRotation() && hasActiveRotationOwner()) {
            yieldDeltaAuraToCameraForUse();
        }
        advanceRotation(client);
        NEWCombatRuntime.postEvent(new NEWRotationUpdateEvent(NEWEventPhase.POST));

        if (useItemReturnPending && !shouldDelayUseAction()) {
            useItemReturnPending = false;
        }
        if (!hasActiveRotationOwner() && hasAnyRotationState()) {
            staleInactiveTicks++;
            if (staleInactiveTicks >= 6) {
                hardResetStaleRotationState();
                return;
            }
        } else {
            staleInactiveTicks = 0;
        }
    }

    private void advanceRotation(MinecraftClient client) {
        // Bot-switch crutch: while the user is taking over a switched-to bot session,
        // do not advance/apply the previous session's aim angle onto its player.
        if (URotations.frozenForForeground()) {
            return;
        }
        if (deltaUseLookOverrideThisTick) {
            // Age the one-tick Aura request normally so it cannot become a stale target plan
            // when the use task releases ownership on the following tick.
            rotationPlanTaskProcessor.tick(1);
            return;
        }
        NEWAngleConstructor activePlan = getCurrentRotationPlan();
        if (activePlan == null) {
            return;
        }

        NEWAngle clientAngle = new NEWAngle(client.player.getYaw(), client.player.getPitch());
        if (returning && currentAngle != null && computeRotationDifference(currentAngle, clientAngle) < 1.0F) {
            restoreVanillaLook();
            return;
        }
        if (lastRotationPlan != null) {
            double differenceFromCurrentToPlayer = computeRotationDifference(serverAngle, clientAngle);
            if (activePlan.getTicksUntilReset() <= rotationPlanTaskProcessor.tickCounter() && differenceFromCurrentToPlayer < 1.0F) {
                client.player.setYaw(getRotation().getYaw());
                client.player.setPitch(getRotation().getPitch());
                setRotation(null);
                setFakeRotation(null);
                lastRotationPlan = null;
                rotationPlanTaskProcessor.clear();
                returning = false;
                useItemReturnPending = false;
                return;
            }
        }

        NEWAngle baseAngle = currentAngle != null ? currentAngle : clientAngle;
        NEWAngle newAngle = activePlan.nextRotation(baseAngle, rotationPlanTaskProcessor.fetchActiveTaskValue() == null).adjustSensitivity();
        setRotation(newAngle);
        lastRotationPlan = activePlan;
        rotationPlanTaskProcessor.tick(1);
    }

    public void applyPlayerRotation(MinecraftClient client) {
        if (URotations.frozenForForeground()) {
            return;
        }
        if (client == null || client.player == null || currentAngle == null) {
            return;
        }
        client.player.setYaw(currentAngle.getYaw());
        client.player.setPitch(currentAngle.getPitch());
        client.player.setHeadYaw(currentAngle.getYaw());
        client.player.setBodyYaw(currentAngle.getYaw());
    }

    public void clear() {
        rotationPlanTaskProcessor.clear();
        currentAngle = null;
        previousAngle = null;
        lastRotationPlan = null;
        useItemReturnPending = false;
    }

    public void startReturning() {
        startReturning(null);
    }

    public void startReturningForUse() {
        useItemReturnPending = true;
        startReturning(USE_ITEM_RETURN_SMOOTH);
    }

    public boolean requestUseRotationRestore() {
        if (!shouldDelayUseAction()) {
            useItemReturnPending = false;
            return false;
        }
        if (!useItemReturnPending) {
            startReturningForUse();
        }
        return true;
    }

    public boolean shouldDelayUseAction() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) {
            return false;
        }
        NEWAngle cameraAngle = NEWMathAngle.cameraAngle();
        return returning
                || currentAngle != null && computeRotationDifference(currentAngle, cameraAngle) > 0.35D
                || fakeAngle != null && computeRotationDifference(fakeAngle, cameraAngle) > 0.35D
                || forcePacketRotationTicks > 0 && previousAngle != null && computeRotationDifference(previousAngle, cameraAngle) > 0.35D;
    }

    /** Snapshot of the whole connection state (bot sessions swap it in/out per tick). */
    public record State(NEWAngle currentAngle, NEWAngle previousAngle, NEWAngle serverAngle,
                        NEWAngle fakeAngle, NEWAngle previousFakeAngle, Float fakeBodyYaw,
                        Float previousFakeBodyYaw, NEWAngleConstructor lastRotationPlan,
                        NEWTaskProcessor.Snapshot<NEWAngleConstructor> tasks, boolean returning,
                        int forcePacketRotationTicks, boolean useItemReturnPending,
                        int staleInactiveTicks, boolean rotationRequestedThisTick,
                        boolean queuedRotationTaskThisTick, boolean deltaUseLookOverrideThisTick,
                        int deltaWindUseRotationAge,
                        net.minecraft.client.network.ClientPlayerEntity sessionPlayer,
                        net.minecraft.client.world.ClientWorld sessionWorld) {
    }

    public State captureState() {
        return new State(currentAngle, previousAngle, serverAngle, fakeAngle, previousFakeAngle,
                fakeBodyYaw, previousFakeBodyYaw, lastRotationPlan, rotationPlanTaskProcessor.snapshot(),
                returning, forcePacketRotationTicks, useItemReturnPending, staleInactiveTicks,
                rotationRequestedThisTick, queuedRotationTaskThisTick, deltaUseLookOverrideThisTick,
                deltaWindUseRotationAge, sessionPlayer, sessionWorld);
    }

    public void restoreState(State state) {
        if (state == null) return;
        currentAngle = state.currentAngle();
        previousAngle = state.previousAngle();
        serverAngle = state.serverAngle();
        fakeAngle = state.fakeAngle();
        previousFakeAngle = state.previousFakeAngle();
        fakeBodyYaw = state.fakeBodyYaw();
        previousFakeBodyYaw = state.previousFakeBodyYaw();
        lastRotationPlan = state.lastRotationPlan();
        rotationPlanTaskProcessor.restore(state.tasks());
        returning = state.returning();
        forcePacketRotationTicks = state.forcePacketRotationTicks();
        useItemReturnPending = state.useItemReturnPending();
        staleInactiveTicks = state.staleInactiveTicks();
        rotationRequestedThisTick = state.rotationRequestedThisTick();
        queuedRotationTaskThisTick = state.queuedRotationTaskThisTick();
        deltaUseLookOverrideThisTick = state.deltaUseLookOverrideThisTick();
        deltaWindUseRotationAge = state.deltaWindUseRotationAge();
        sessionPlayer = state.sessionPlayer();
        sessionWorld = state.sessionWorld();
    }

    public void reset() {
        clear();
        fakeAngle = null;
        previousFakeAngle = null;
        fakeBodyYaw = null;
        previousFakeBodyYaw = null;
        serverAngle = NEWAngle.DEFAULT;
        returning = false;
        forcePacketRotationTicks = 0;
        staleInactiveTicks = 0;
        rotationRequestedThisTick = false;
        queuedRotationTaskThisTick = false;
        deltaUseLookOverrideThisTick = false;
        deltaWindUseRotationAge = -1;
    }

    /**
     * Delta RotationProcessor keeps its AIM owner while a directional use task temporarily
     * replaces the requested Aura angle with the player's free look. Do not clear the plan:
     * the same override must remain eligible on every preparation tick until the use task runs.
     */
    public void yieldDeltaAuraToCameraForUse() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) {
            return;
        }
        deltaUseLookOverrideThisTick = true;
        rotationRequestedThisTick = true;
        returning = false;
        useItemReturnPending = false;
        setRotation(deltaDirectionalUseLook());
    }

    /**
     * Starts Delta RotationProcessor's priority-3, look-mode-1 wind-charge owner.
     * It blocks Aura's priority-1 request for donor ages 1..9 and resets before Aura at age 10.
     */
    public void beginDeltaWindUseRotationFromPlayer() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) {
            return;
        }
        setRotation(new NEWAngle(client.player.getYaw(), client.player.getPitch()));
        rotationRequestedThisTick = true;
        deltaWindUseRotationAge = 0;
    }

    public boolean isDeltaWindUseRotationLocked() {
        return deltaWindUseRotationAge >= 0 && deltaWindUseRotationAge <= 9;
    }

    private void advanceDeltaWindUseRotation(MinecraftClient client) {
        if (!isDeltaWindUseRotationLocked()) {
            return;
        }
        deltaWindUseRotationAge++;
        if (deltaWindUseRotationAge >= 10) {
            // Donor RESET reaches the stored free look before Aura's lower-priority
            // request is accepted again in this same GlobalEvent (donor h > g, with g=9).
            URotations.finishDeltaModeOne();
            setRotation(deltaFreeLookAngle());
            deltaWindUseRotationAge = -1;
            return;
        }
        if (deltaWindUseRotationAge >= 2 && deltaWindUseRotationAge <= 9) {
            NEWAngle free = deltaFreeLookAngle();
            NEWAngle current = getRotation();
            float t = client.player.age + client.getRenderTickCounter().getTickProgress(false);
            float sway = (float) ((Math.sin(t * 0.31F) * 0.5D
                    + Math.sin(t * 0.73F + 1.1F) * 0.3000000002422922D
                    + Math.sin(t * 1.7F + 2.6F) * 0.19999998556632664D) * 3.0D);
            float desiredYaw = deltaAngleLerp(current.getYaw(), free.getYaw(), random(0.1F, 0.45F)) + sway;
            float desiredPitch = MathHelper.clamp(
                    deltaAngleLerp(current.getPitch(), free.getPitch(), random(0.1F, 0.45F)) + sway,
                    -90.0F, 90.0F);
            setRotation(deltaApplyTurn(current, new NEWAngle(desiredYaw, desiredPitch), 180.0F));
        }
        deltaUseLookOverrideThisTick = true;
        rotationRequestedThisTick = true;
    }

    private static float deltaAngleLerp(float start, float end, float amount) {
        float clamped = MathHelper.clamp(amount, 0.0F, 1.0F);
        float difference = MathHelper.wrapDegrees(end - start);
        if (Math.abs(difference) < 0.5F) {
            return end;
        }
        float stepped = MathHelper.wrapDegrees(start + difference * clamped);
        float patched = deltaSensitivityPatch(start, stepped);
        return Math.abs(MathHelper.wrapDegrees(end - patched)) < 0.5F ? end : patched;
    }

    private static float deltaSensitivityPatch(float last, float current) {
        MinecraftClient client = MinecraftClient.getInstance();
        double sensitivity = client.options.getMouseSensitivity().getValue() * 0.6000000498956214D
                + 0.19999998556632664D;
        double gcd = sensitivity * sensitivity * sensitivity * 8.0D;
        return (float) (last + Math.ceil(((current - last) / gcd) / 0.15000006556510925D)
                * gcd * 0.15000006556510925D);
    }

    private static NEWAngle deltaApplyTurn(NEWAngle current, NEWAngle desired, float turnSpeed) {
        float yawDelta = MathHelper.wrapDegrees(desired.getYaw() - current.getYaw());
        float pitchDelta = desired.getPitch() - current.getPitch();
        float totalDelta = Math.abs(yawDelta) + Math.abs(pitchDelta);
        float yawSpeed = totalDelta == 0.0F ? 0.0F : Math.abs(yawDelta / totalDelta) * turnSpeed;
        float pitchSpeed = totalDelta == 0.0F ? 0.0F : Math.abs(pitchDelta / totalDelta) * turnSpeed;
        float nextYaw = current.getYaw() + MathHelper.clamp(yawDelta, -yawSpeed, yawSpeed);
        float nextPitch = current.getPitch() + MathHelper.clamp(pitchDelta, -pitchSpeed, pitchSpeed);
        return new NEWAngle(
                deltaSensitivityPatch(current.getYaw(), nextYaw),
                MathHelper.clamp(deltaSensitivityPatch(current.getPitch(), nextPitch), -90.0F, 90.0F));
    }

    private static float random(float min, float max) {
        return (float) (Math.random() * (max - min) + min);
    }

    private static NEWAngle deltaFreeLookAngle() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (FreeLookUtil.active) {
            return new NEWAngle(FreeLookUtil.freeYaw, FreeLookUtil.freePitch);
        }
        return client.player == null
                ? NEWAngle.DEFAULT
                : new NEWAngle(client.player.getYaw(), client.player.getPitch());
    }

    private NEWAngle deltaDirectionalUseLook() {
        MinecraftClient client = MinecraftClient.getInstance();
        NEWAngle free = deltaFreeLookAngle();
        float t = client.player.age + client.getRenderTickCounter().getTickProgress(false);
        float yawNoise = (float) ((Math.sin(t * 0.8F) * 11.0D
                + Math.sin(t * 0.04000001502137623D + 17.200010267039897D) * 1.5D
                + Math.sin(t * 0.10999997113093289D + 5.8000000238651515D) * 3.0D
                + Math.sin(t * 0.07000004685868849D + 12.300000009313816D)) / 6.0D);
        float pitchNoise = (float) ((Math.sin(t * 0.09999998815548458D)
                + Math.sin(t * 0.029999993539464892D + 54.10000012300467D) * 0.5D) / 4.0D);
        NEWAngle desired = new NEWAngle(
                free.getYaw() + MathHelper.clamp(yawNoise, -0.15F, 0.15F),
                MathHelper.clamp(free.getPitch() + MathHelper.clamp(pitchNoise, -0.15F, 0.15F),
                        -90.0F, 90.0F));
        return deltaApplyTurn(getRotation(), desired, 180.0F);
    }

    public void restoreVanillaLook() {
        reset();
        syncVanillaHeadAndBody();
    }

    public void syncAfterFirstPersonRestore() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) {
            reset();
            return;
        }
        NEWAngle playerAngle = NEWMathAngle.cameraAngle();
        NEWAngle syncedAngle = normalizeAngle(playerAngle, currentAngle != null ? currentAngle : playerAngle);
        currentAngle = syncedAngle;
        previousAngle = syncedAngle;
        fakeAngle = null;
        previousFakeAngle = null;
        fakeBodyYaw = null;
        previousFakeBodyYaw = null;
        returning = false;
        forcePacketRotationTicks = 0;
        useItemReturnPending = false;
    }

    public void onMovePacket(PlayerMoveC2SPacket packet) {
        if (packet != null && packet.changesLook()) {
            serverAngle = new NEWAngle(packet.getYaw(1), packet.getPitch(1));
        }
    }

    public void onPlayerPosition(PlayerPositionLookS2CPacket packet) {
        if (packet != null) {
            serverAngle = new NEWAngle(packet.change().yaw(), packet.change().pitch());
        }
    }

    public static double computeRotationDifference(NEWAngle a, NEWAngle b) {
        return Math.hypot(Math.abs(computeAngleDifference(a.getYaw(), b.getYaw())), Math.abs(a.getPitch() - b.getPitch()));
    }

    public static float computeAngleDifference(float a, float b) {
        return MathHelper.wrapDegrees(a - b);
    }

    private Vec3d fixVelocity(Vec3d currentVelocity, Vec3d movementInput, float speed) {
        if (currentAngle == null) {
            return currentVelocity;
        }
        double length = movementInput.lengthSquared();
        if (length < 1.0E-7D) {
            return Vec3d.ZERO;
        }
        Vec3d scaled = (length > 1.0D ? movementInput.normalize() : movementInput).multiply(speed);
        float sin = MathHelper.sin(currentAngle.getYaw() * MathHelper.RADIANS_PER_DEGREE);
        float cos = MathHelper.cos(currentAngle.getYaw() * MathHelper.RADIANS_PER_DEGREE);
        return new Vec3d(scaled.x * cos - scaled.z * sin, scaled.y, scaled.z * cos + scaled.x * sin);
    }

    private NEWAngle getPacketRotation() {
        if (currentAngle != null) {
            return currentAngle;
        }
        if (fakeAngle != null) {
            return fakeAngle;
        }
        if (forcePacketRotationTicks > 0 && previousAngle != null) {
            return previousAngle;
        }
        return NEWMathAngle.cameraAngle();
    }

    private NEWAngle normalizeAngle(NEWAngle angle, NEWAngle reference) {
        if (angle == null) {
            return null;
        }
        float yaw = angle.getYaw();
        if (reference != null) {
            yaw = reference.getYaw() + MathHelper.wrapDegrees(yaw - reference.getYaw());
        } else {
            yaw = MathHelper.wrapDegrees(yaw);
        }
        return new NEWAngle(yaw, MathHelper.clamp(angle.getPitch(), -90.0F, 90.0F));
    }

    private void startReturning(NEWRotateConstructor returnSmooth) {
        NEWAngleConstructor sourcePlan = rotationPlanTaskProcessor.fetchActiveTaskValue();
        NEWAngleConstructor returnPlan = sourcePlan != null ? sourcePlan : lastRotationPlan;
        if (returnPlan != null && returnSmooth != null) {
            returnPlan = cloneRotationPlan(returnPlan, returnSmooth);
        } else if (returnPlan == null && returnSmooth != null && currentAngle != null) {
            returnPlan = new NEWAngleConstructor(currentAngle, currentAngle.toVector(), null, returnSmooth, 1, 1.0F, false, false);
        }
        lastRotationPlan = returnPlan;
        rotationPlanTaskProcessor.clear();
        returning = currentAngle != null && lastRotationPlan != null;
        if (!returning && !shouldDelayUseAction()) {
            useItemReturnPending = false;
        }
    }

    private NEWAngleConstructor cloneRotationPlan(NEWAngleConstructor sourcePlan, NEWRotateConstructor returnSmooth) {
        return new NEWAngleConstructor(
                sourcePlan.getAngle(),
                sourcePlan.getVec3d(),
                sourcePlan.getEntity(),
                returnSmooth,
                sourcePlan.getTicksUntilReset(),
                sourcePlan.getResetThreshold(),
                sourcePlan.isMoveCorrection(),
                sourcePlan.isFreeCorrection()
        );
    }

    private boolean hasAnyRotationState() {
        return currentAngle != null
                || fakeAngle != null
                || previousAngle != null
                || previousFakeAngle != null
                || lastRotationPlan != null
                || returning
                || useItemReturnPending;
    }

    private boolean hasActiveRotationOwner() {
        return rotationRequestedThisTick
                || queuedRotationTaskThisTick
                || returning
                || useItemReturnPending
                || forcePacketRotationTicks > 0;
    }

    private void hardResetStaleRotationState() {
        restoreVanillaLook();
    }

    private void syncVanillaHeadAndBody() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            float yaw = client.player.getYaw();
            client.player.setHeadYaw(yaw);
            client.player.setBodyYaw(yaw);
        }
    }

    @NEWSubscribeEvent
    private void onPlayerVelocityStrafe(NEWPlayerVelocityStrafeEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (shouldYieldToBaritone(client.player)) {
            return;
        }
        // Delta rotates the physical player before vanilla movement. RealClient keeps the local
        // camera detached, so apply the same silent yaw to the produced velocity instead.
        if (isDeltaAuraPathActive() && currentAngle != null) {
            event.setVelocity(fixVelocity(event.getVelocity(), event.getMovementInput(), event.getSpeed()));
            return;
        }
        if (isMoveCorrectionActive()) {
            event.setVelocity(fixVelocity(event.getVelocity(), event.getMovementInput(), event.getSpeed()));
        }
    }

    @NEWSubscribeEvent
    private void onTick(NEWTickEvent.NEWPre event) {
        tick(event.getClient());
    }

    private static boolean isDeltaAuraPathActive() {
        NEWAttackAura aura = NEWAttackAura.getInstance();
        return aura != null && aura.isEnabled() && aura.isDeltaCritPath();
    }

    private static boolean isDeltaAuraProvider(Module provider) {
        return provider instanceof NEWAttackAura aura && aura.isEnabled() && aura.isDeltaCritPath();
    }

    private static boolean shouldYieldToBaritone(net.minecraft.client.network.ClientPlayerEntity player) {
        return NEWBaritoneMovementHelper.isBaritoneActive(player) && !isDeltaAuraPathActive();
    }

    @NEWSubscribeEvent
    private void onPacket(NEWPacketEvent event) {
        if (event.isCancelled()) {
            return;
        }
        if (event.isSend()) {
            if (event.getPacket() instanceof PlayerMoveC2SPacket movePacket) {
                onMovePacket(movePacket);
            }
            return;
        }
        if (event.getPacket() instanceof PlayerPositionLookS2CPacket positionPacket) {
            onPlayerPosition(positionPacket);
        }
    }
}
