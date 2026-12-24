package realclient.module.impl.combat.aura.attack;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Items;
import net.minecraft.item.consume.UseAction;
import net.minecraft.network.packet.c2s.play.ClientTickEndC2SPacket;
import net.minecraft.network.packet.c2s.play.HandSwingC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.aura.IMinecraft;
import realclient.module.impl.combat.aura.event.impl.PacketEvent;
import realclient.module.impl.combat.aura.event.impl.UsingItemEvent;
import realclient.module.impl.combat.aura.AttackAura;
import realclient.module.impl.combat.aura.TriggerBot;
import realclient.module.impl.combat.aura.context.AutoRegressionContext;
import realclient.module.impl.combat.aura.target.RaycastAngle;
import realclient.module.impl.combat.aura.util.MathUtils;
import realclient.module.impl.combat.ElytraTarget;
import realclient.module.impl.combat.aura.FreeCam;
import realclient.module.impl.movement.AirStuck;
import realclient.module.impl.movement.ElytraMotion;
import realclient.mixin.aura.LivingEntityAccessor;
import realclient.module.impl.combat.aura.PlayerInteractionHelper;
import realclient.module.impl.combat.aura.PlayerSimulation;
import realclient.module.impl.combat.aura.util.StopWatch;
import ru.zov.implement.features.modules.combat.killaura.util.AuraGuiAttackPolicy;

public class StrikeManager implements IMinecraft {
    private static final long CRIT_STARTUP_HOLD_MS = 450L;
    private long nextAttackDelayMs = 550L;
    private final StopWatch attackTimer = new StopWatch();
    private final Pressing clickScheduler = new Pressing();
    private final TriggerAttackTiming triggerTiming = new TriggerAttackTiming();
    private final FunTimeAttackCycle funTimeAttackCycle = new FunTimeAttackCycle();
    private final ShieldBreaker shieldBreaker = new ShieldBreaker();
    private int count = 0;
    private int tickCounter = 0;
    private int shieldSuppressedUntilTick = -1;
    private int lastShieldReleaseTick = -1;
    private boolean waitingForPostReleaseTick = false;

    void tick() {
        tickCounter++;
        syncShieldState();
        AttackAura aura = AttackAura.getInstance();
        if (aura == null || !aura.isEnabled() || AttackAura.target == null || !aura.getMode().is("FunTime")) {
            funTimeAttackCycle.reset();
        }
    }

    void onPacket(PacketEvent e) {
        if (!e.isSend()) {
            return;
        }

        Object packet = e.getPacket();
        if (packet instanceof HandSwingC2SPacket || packet instanceof UpdateSelectedSlotC2SPacket) {
            clickScheduler.recalculate();
            return;
        }
        if (packet instanceof PlayerMoveC2SPacket || packet instanceof ClientTickEndC2SPacket) {
            waitingForPostReleaseTick = false;
            return;
        }
        if (packet instanceof PlayerInteractEntityC2SPacket interactPacket
                && waitingForPostReleaseTick
                && isRightClickInteraction(interactPacket)) {
            e.cancel();
        }
    }

    void onUsingItem(UsingItemEvent e) {
    }

    public boolean unpressShield() {
        return false;
    }

    public void resetPendingState() {
        shieldSuppressedUntilTick = -1;
        lastShieldReleaseTick = -1;
        waitingForPostReleaseTick = false;
        funTimeAttackCycle.reset();
    }

    public boolean shouldCancelShieldUse(Hand hand) {
        if (mc.player == null || hand == null) {
            return false;
        }
        syncShieldState();
        if (waitingForPostReleaseTick) {
            return true;
        }
        return tickCounter <= shieldSuppressedUntilTick
                && mc.player.getStackInHand(hand).getItem() == Items.SHIELD;
    }

    public boolean shouldCancelUseItemOn() {
        return waitingForPostReleaseTick;
    }

    public boolean shouldCancelEntityInteraction() {
        return waitingForPostReleaseTick;
    }

    public void handleAttack(StrikerConstructor.NEWAttackPerpetratorConfigurable config) {
        AttackAura aura = AttackAura.getInstance();
        if (aura != null && aura.isAutoMaceActionPending()) {
            return;
        }
        if (handleAutoMaceSmash(config, aura)) {
            return;
        }
        if (canAttack(config, 1)) {
            preAttackEntity(config);
        }

        boolean maceSmashReady = aura != null && aura.isAutoMaceSmashReady(0);
        if (!maceSmashReady && shouldDelayRandomAttack(config)) {
            return;
        }

        // Check the hit with the rotation applied this tick (it goes out in this tick's movement packet,
        // which is what Grim-style checks use). Also requiring the previously sent angle delayed gradual Neuro
        // rotations by a tick and the attack missed the falling (critical) window.
        boolean raytrace = RaycastAngle.rayTrace(config);
        boolean sprint = mc.player.isSprinting();
        if (mc.player.isSwimming()) {
            sprint = false;
        }
        PlayerSimulation simulated = PlayerSimulation.simulateLocalPlayer(0);
        boolean wallSprintBypass = sprint && shouldBypassSprintGateInTightSpace(config, simulated);
        boolean resetSprintForAttack = shouldResetSprintForAttack(config, simulated);
        boolean effectiveSprint = sprint && !wallSprintBypass && resetSprintForAttack;
        boolean canAttackNow = canAttack(config, 0);
        AttackAura resetOwner = AttackAura.getInstance();
        if (raytrace && canAttackNow && effectiveSprint && resetOwner != null && !resetOwner.sprintReset.is("Легитный")) {
            if (resetOwner.sprintReset.is("Пакетный") && mc.getNetworkHandler() != null) {
                // dimasik: drop sprint with a packet right before the hit, the client re-sprints by itself next tick
                mc.player.setSprinting(false);
                mc.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket(
                        mc.player, net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket.Mode.STOP_SPRINTING));
            }
            effectiveSprint = false;
        }
        if (raytrace && canAttackNow && effectiveSprint && shouldDropGuiSprintForCritical(config)) {
            stopSprintForAttack();
            effectiveSprint = false;
        }

        if (raytrace && canAttackNow && !effectiveSprint) {
            if (config.isShouldUnPressShield() && waitingForPostReleaseTick) {
                return;
            }
            if (config.isShouldUnPressShield() && lastShieldReleaseTick == tickCounter) {
                return;
            }
            if (config.isShouldUnPressShield() && releaseShieldForAttack()) {
                return;
            }
            boolean shieldBroken = config.isShouldBreakShield()
                    && config.getTarget() instanceof net.minecraft.entity.player.PlayerEntity targetPlayer
                    && shieldBreaker.tryBreakShield(targetPlayer);
            if (shieldBroken) {
                recordAttack(config);
            } else {
                attackEntity(config);
            }
        }
    }

    private boolean handleAutoMaceSmash(
            StrikerConstructor.NEWAttackPerpetratorConfigurable config,
            AttackAura aura) {
        if (aura == null || !aura.isEnabled() || !aura.isAutoMaceSmashReady(0)) {
            return false;
        }
        if (mc.player == null
                || mc.interactionManager == null
                || config == null
                || config.getTarget() == null
                || !config.getTarget().isAlive()) {
            return true;
        }
        if (aura.noHitInGuis.getValue()
                && AuraGuiAttackPolicy.blocksAttack(true, mc.currentScreen)) {
            return true;
        }
        if (aura.onlyWeapon.getValue() && !mc.player.getMainHandStack().isOf(Items.MACE)) {
            return true;
        }
        if (mc.player.isUsingItem()) {
            UseAction useAction = mc.player.getActiveItem().getUseAction();
            boolean attackBlockingUse = useAction == UseAction.EAT
                    || useAction == UseAction.DRINK
                    || useAction == UseAction.CROSSBOW
                    || useAction == UseAction.SPEAR
                    || useAction == UseAction.BOW;
            if (attackBlockingUse
                    && (mc.player.getActiveHand() == Hand.MAIN_HAND
                    || mc.player.getActiveHand() == Hand.OFF_HAND && config.isEatAndAttack())) {
                return true;
            }
        }
        if (!RaycastAngle.rayTrace(config)) {
            return true;
        }
        if (shouldDelayAttackAfterShieldRelease(config)) {
            return true;
        }
        attackEntity(config);
        return true;
    }

    void handleTriggerAttack(StrikerConstructor.NEWAttackPerpetratorConfigurable config, TriggerBot triggerBot) {
        if (triggerBot == null || config == null || config.getTarget() == null || !config.getTarget().isAlive()) {
            triggerTiming.clearTarget();
            return;
        }
        triggerTiming.updateTarget(config.getTarget().getId(), System.currentTimeMillis());
        if (isTriggerTimingReady(triggerBot, 1)
                && canAttackTrigger(config, triggerBot, 1)) {
            if (!preAttackEntity(config)) {
                return;
            }
        }

        if (!isTriggerTimingReady(triggerBot, 0)) {
            return;
        }
        boolean raytrace = RaycastAngle.rayTrace(config);
        if (raytrace && canAttackTrigger(config, triggerBot, 0)) {
            // Only wait for the sprint window while the coordinator is really holding sprint.
            if (triggerBot.shouldPreventSprinting() && !triggerBot.isLegitSprintResetReady()) {
                return;
            }
            if (shouldDelayAttackAfterShieldRelease(config)) {
                return;
            }
            if (!triggerBot.shouldPassHitChance()) {
                consumeTriggerAttempt(triggerBot);
                return;
            }
            AttackAura owner = AttackAura.getInstance();
            if (owner != null && owner.isEnabled() && owner.wasAuraAttackWithin(50L)) {
                return; // one attack per tick: Aura already sent its hit
            }
            stopSprintForAttack();
            triggerBot.prepareMaximumDamage();
            try {
                attackEntity(config);
            } finally {
                triggerBot.finishMaximumDamage();
                triggerBot.finishLegitSprintReset();
                triggerTiming.finishAttempt(System.currentTimeMillis());
            }
        }
    }

    public boolean isTriggerAttackReadyWithin(TriggerBot triggerBot, int futureTicks) {
        if (triggerBot == null || triggerBot.target == null || !triggerBot.target.isAlive() || mc.player == null) {
            triggerTiming.clearTarget();
            return false;
        }
        triggerTiming.updateTarget(triggerBot.target.getId(), System.currentTimeMillis());
        int horizon = Math.max(0, futureTicks);
        return isTriggerTimingReady(triggerBot, horizon);
    }

    public boolean shouldPassTriggerHitChance(TriggerBot triggerBot) {
        return triggerBot != null && triggerTiming.consumeHitChance(
                triggerBot.isHitChanceEnabled(), triggerBot.getHitChancePercent());
    }

    public void resetTriggerTiming() {
        clickScheduler.reset();
        triggerTiming.reset();
    }

    private boolean isTriggerTimingReady(TriggerBot triggerBot, int futureTicks) {
        if (triggerBot == null || mc.player == null) {
            return false;
        }
        int ticks = Math.max(0, futureTicks);
        float predictedCooldown = mc.player.getAttackCooldownProgress(ticks);
        float tpsFactor = triggerBot.isTpsSyncEnabled()
                ? 20.0F / Math.max(1.0F, AttackAura.activeTps())
                : 1.0F;
        long futureMs = Math.round(ticks * 50.0F * tpsFactor);
        return triggerTiming.isReady(
                attackTimer.elapsedTime(),
                System.currentTimeMillis(),
                futureMs,
                triggerBot.getAttackDelayMs(),
                predictedCooldown);
    }

    private void consumeTriggerAttempt(TriggerBot triggerBot) {
        attackTimer.reset();
        triggerTiming.finishAttempt(System.currentTimeMillis());
        triggerBot.finishLegitSprintReset();
    }

    boolean preAttackEntity(StrikerConstructor.NEWAttackPerpetratorConfigurable config) {
        return true;
    }

    private boolean shouldDelayRandomAttack(StrikerConstructor.NEWAttackPerpetratorConfigurable config) {
        return isRandomAttackDelayMode(config)
                && count > 0
                && !attackTimer.finished(nextAttackDelayMs);
    }

    private boolean isRandomAttackDelayMode(StrikerConstructor.NEWAttackPerpetratorConfigurable config) {
        if (config == null || config.getAimMode() == null) {
            return false;
        }

        String aimMode = config.getAimMode().getValue();
        return "SpookyTime".equals(aimMode) || "SPAngle".equals(aimMode);
    }

    private boolean shouldDelayAttackAfterShieldRelease(StrikerConstructor.NEWAttackPerpetratorConfigurable config) {
        if (config == null || !config.isShouldUnPressShield()) {
            return false;
        }
        if (waitingForPostReleaseTick) {
            return true;
        }
        if (lastShieldReleaseTick == tickCounter) {
            return true;
        }
        return releaseShieldForAttack();
    }

    private boolean shouldDropGuiSprintForCritical(StrikerConstructor.NEWAttackPerpetratorConfigurable config) {
        return config != null
                && config.isOnlyCritical()
                && mc.currentScreen != null
                && mc.player != null
                && !mc.player.isSwimming();
    }

    private void stopSprintForAttack() {
        if (mc.player == null) return;
        // Tell the server before the attack packet: without this the hit is not critical.
        // The sprint key itself is left alone, so sprinting resumes on the next tick.
        if ((mc.player.isSprinting() || realclient.utils.silentrot.combat.SentSprintState.isServerSprinting())
                && mc.getNetworkHandler() != null) {
            mc.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket(
                    mc.player, net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket.Mode.STOP_SPRINTING));
            realclient.utils.silentrot.combat.SentSprintState.setServerSprinting(false);
        }
        mc.player.setSprinting(false);
    }

    public void syncShieldState() {
        if (mc.options == null || !mc.options.useKey.isPressed()) {
            shieldSuppressedUntilTick = -1;
        }
    }

    private boolean releaseShieldForAttack() {
        if (mc.player == null || mc.interactionManager == null) {
            return false;
        }
        if (!mc.player.isUsingItem()
                || mc.player.getActiveItem().isEmpty()
                || mc.player.getActiveItem().getItem() != Items.SHIELD) {
            return false;
        }

        mc.interactionManager.stopUsingItem(mc.player);
        mc.player.clearActiveItem();
        lastShieldReleaseTick = tickCounter;
        shieldSuppressedUntilTick = tickCounter;
        waitingForPostReleaseTick = true;
        return true;
    }

    void attackEntity(StrikerConstructor.NEWAttackPerpetratorConfigurable config) {
        if (mc.interactionManager == null || mc.player == null || config == null || config.getTarget() == null) {
            return;
        }
        mc.interactionManager.attackEntity(mc.player, config.getTarget());
        mc.player.swingHand(Hand.MAIN_HAND);
        // The wall-bypass double hit belongs to Aura; a TriggerBot hit must stay one hit.
        if (config.getAimMode() != null
                && realclient.module.impl.combat.aura.target.WallBypass.applies(config.getTarget())) {
            // SantaClient's RW bypass sends the hit twice
            mc.interactionManager.attackEntity(mc.player, config.getTarget());
            mc.player.swingHand(Hand.MAIN_HAND);
        }
        recordAttack(config);
    }

    private void recordAttack(StrikerConstructor.NEWAttackPerpetratorConfigurable config) {
        if (isFunTimeMode(config)) {
            funTimeAttackCycle.consume();
        }
        AttackAura aura = AttackAura.getInstance();
        // Only an Aura attack may advance Aura's rotation/mace state; TriggerBot hits are its own.
        if (aura != null && aura.isEnabled() && config != null && config.getAimMode() != null) {
            aura.onAuraAttackIssued();
            if (aura.mode.is("Neuro")
                    && aura.getSmoothMode() instanceof realclient.module.impl.combat.aura.rotations.NeuroAngle neuro) {
                neuro.notifyHit();
            }
        }
        realclient.module.impl.combat.AutoTrap autoTrap = realclient.module.impl.combat.AutoTrap.INSTANCE;
        if (autoTrap != null && config != null) autoTrap.noteAttacked(config.getTarget());
        attackTimer.reset();
        count++;
        if (isRandomAttackDelayMode(config)) {
            nextAttackDelayMs = (long) MathUtils.getRandom(500, 600);
        }
        if (config != null && config.getAimMode() != null && "FunTime".equals(config.getAimMode().getValue())) {
            AutoRegressionContext context = AutoRegressionContext.getInstance();
            context.updateLastAttackTime();
            context.hitContentQueue();
        }
    }

    private boolean isRightClickInteraction(PlayerInteractEntityC2SPacket packet) {
        final boolean[] interaction = {false};
        packet.handle(new PlayerInteractEntityC2SPacket.Handler() {
            @Override
            public void interact(Hand hand) {
                interaction[0] = true;
            }

            @Override
            public void interactAt(Hand hand, Vec3d pos) {
                interaction[0] = true;
            }

            @Override
            public void attack() {
                interaction[0] = false;
            }
        });
        return interaction[0];
    }

    public boolean canAttack(StrikerConstructor.NEWAttackPerpetratorConfigurable config, int ticks) {
        for (int i = 0; i <= ticks; i++) {
            if (canCrit(config, i)) {
                return true;
            }
        }
        return false;
    }

    /** A TriggerBot hit with "Уступать AutoEat" switched off: it goes on while the player eats. */
    private static boolean isTriggerThatKeepsHitting(StrikerConstructor.NEWAttackPerpetratorConfigurable config) {
        realclient.module.impl.combat.aura.TriggerBot trigger =
                realclient.module.impl.combat.aura.TriggerBot.getInstance();
        return config.getAimMode() == null && trigger != null && trigger.isEnabled() && !trigger.yieldsToAutoEat();
    }

    public boolean canCrit(StrikerConstructor.NEWAttackPerpetratorConfigurable config, int ticks) {
        if (mc.player == null || mc.options == null || config == null) {
            return false;
        }
        if (realclient.module.impl.player.AutoEat.isEatingNow() && !isTriggerThatKeepsHitting(config)) {
            return false;
        }

        AttackAura aura = AttackAura.getInstance();
        boolean maceSmashReady = false;
        boolean donorCooldownReady;
        if (aura != null && aura.isEnabled()) {
            if (aura.noHitInGuis.getValue()
                    && AuraGuiAttackPolicy.blocksAttack(true, mc.currentScreen)) {
                return false;
            }
            if (aura.onlyWeapon.getValue()
                    && !mc.player.getMainHandStack().isIn(ItemTags.SWORDS)
                    && !mc.player.getMainHandStack().isIn(ItemTags.AXES)) {
                return false;
            }
            if (aura.isAutoMaceActionPending()) {
                return false;
            }
            maceSmashReady = aura.isAutoMaceSmashReady(ticks);
            if (aura.isAutoMaceDivePrepared(ticks) && !maceSmashReady) {
                return false;
            }
            donorCooldownReady = clickScheduler.isCooldownComplete(config.isTpsSync(), ticks);
            if (!maceSmashReady && !donorCooldownReady) {
                observeFunTimeRecharge(config, ticks);
                return false;
            }
        } else {
            donorCooldownReady = clickScheduler.isCooldownComplete(config.isTpsSync(), ticks);
            if (!donorCooldownReady) {
                observeFunTimeRecharge(config, ticks);
                return false;
            }
        }

        // Skycore by.canAttack: gliding with ElytraTarget, AirStuck frozen or ElytraMotion
        // bypass-frozen attacks skip the crit-only checks (cooldown already verified above).
        ElytraTarget elytraTarget = ElytraTarget.getInstance();
        AirStuck airStuck = AirStuck.getInstance();
        ElytraMotion elytraMotion = ElytraMotion.getInstance();
        if ((elytraTarget != null && elytraTarget.enable && mc.player.isGliding())
                || (airStuck != null && airStuck.isFrozen())
                || (elytraMotion != null && elytraMotion.isBypassFrozen())) {
            return true;
        }

        if (mc.player.isUsingItem()) {
            UseAction useAction = mc.player.getActiveItem().getUseAction();
            boolean attackBlockingUse = useAction == UseAction.EAT
                    || useAction == UseAction.DRINK
                    || useAction == UseAction.CROSSBOW
                    || useAction == UseAction.SPEAR
                    || useAction == UseAction.BOW;
            if (attackBlockingUse
                    && (mc.player.getActiveHand() == Hand.MAIN_HAND
                    || mc.player.getActiveHand() == Hand.OFF_HAND && config.isEatAndAttack())) {
                return false;
            }
        }

        PlayerSimulation simulated = PlayerSimulation.simulateLocalPlayer(ticks);
        if (!maceSmashReady && isFunTimeMode(config)
                && !isFunTimeCycleReady(config, ticks, simulated, donorCooldownReady)) {
            return false;
        }
        // Elytra: a crit window basically never opens while gliding, so with only-crits
        // on the aura would wait forever and never hit. Hit on cooldown instead.
        if (mc.player.isGliding() && aura != null && aura.elytraNoCrits.getValue()) {
            return true;
        }
        if (config.isOnlyCritical() && !hasCriticalAttackStrength(ticks)) {
            return false;
        }
        realclient.module.impl.combat.Criticals criticals = realclient.module.impl.combat.Criticals.getInstance();
        if (criticals != null && criticals.allowsAuraCritical(mc.player)) {
            // Silent Criticals: в паутине и при плавном падении в воздухе удар считается критическим
            return true;
        }
        if (!config.isOnlyCritical()) {
            return true;
        }
        if (isAirAttackMode(simulated)) {
            return true;
        }
        if (hasMovementRestrictions(simulated)) {
            return true;
        }
        // Vanilla crits are impossible in water (fall distance never builds up / server
        // rejects the crit flag), so waiting for a crit window there meant never attacking
        // at all while wading or swimming at the surface. Hit normally instead.
        if (simulated.touchingWater || simulated.isSubmergedInWater() || simulated.isSwimming) {
            return true;
        }

        boolean tightSpaceCritical = isInsideTightSpace(simulated);
        boolean smartCritJumpRequired = isSmartCritJumpRequired();
        boolean smartCritJumpIntent = smartCritJumpRequired && isSmartCritJumpIntent();
        boolean debuffFallback = hasDebuffThatBreaksCrit(simulated);
        if (shouldHoldCriticalOnStartup(simulated, smartCritJumpRequired, smartCritJumpIntent)) {
            return false;
        }
        if (smartCritJumpRequired && !smartCritJumpIntent && !debuffFallback) {
            return !tightSpaceCritical;
        }
        if (debuffFallback) {
            return true;
        }
        if (tightSpaceCritical) {
            return isTightSpaceCriticalWindow(simulated);
        }
        return isPlayerInCriticalState(simulated, ticks);
    }

    private boolean isFunTimeCycleReady(
            StrikerConstructor.NEWAttackPerpetratorConfigurable config,
            int ticks,
            PlayerSimulation simulated,
            boolean donorCooldownReady) {
        if (mc.player == null || config == null || config.getTarget() == null || simulated == null) {
            return false;
        }
        boolean jumpPriority = isSmartCritJumpIntent();
        boolean realCritical = isFunTimeRealCriticalWindow(simulated, ticks);
        boolean criticalImpossible = isAirAttackMode(simulated) || hasMovementRestrictions(simulated);
        if (ticks == 0) {
            funTimeAttackCycle.observe(
                    config.getTarget().getId(),
                    tickCounter,
                    donorCooldownReady,
                    jumpPriority,
                    realCritical,
                    criticalImpossible,
                    simulated.onGround);
            return funTimeAttackCycle.allowsAttack(
                    donorCooldownReady, realCritical, criticalImpossible);
        }
        return funTimeAttackCycle.allowsPredictedAttack(
                donorCooldownReady, jumpPriority, realCritical, criticalImpossible);
    }

    private void observeFunTimeRecharge(
            StrikerConstructor.NEWAttackPerpetratorConfigurable config,
            int ticks) {
        if (ticks != 0 || !isFunTimeMode(config) || config.getTarget() == null || mc.player == null) {
            return;
        }
        funTimeAttackCycle.observe(
                config.getTarget().getId(),
                tickCounter,
                false,
                false,
                false,
                false,
                mc.player.isOnGround());
    }

    private boolean isFunTimeRealCriticalWindow(PlayerSimulation simulated, int ticks) {
        if (simulated == null || simulated.onGround || hasCriticalRestrictions(simulated)) {
            return false;
        }
        if (isInsideTightSpace(simulated)) {
            return isTightSpaceCriticalWindow(simulated);
        }
        return isPlayerInCriticalState(simulated, ticks);
    }

    private boolean isFunTimeMode(StrikerConstructor.NEWAttackPerpetratorConfigurable config) {
        return config != null
                && config.getAimMode() != null
                && "FunTime".equals(config.getAimMode().getValue());
    }

    private boolean canAttackTrigger(StrikerConstructor.NEWAttackPerpetratorConfigurable config, TriggerBot triggerBot,
                                     int ticks) {
        for (int i = 0; i <= ticks; i++) {
            if (canCritTrigger(config, triggerBot, i)) {
                return true;
            }
        }
        return false;
    }

    private boolean canCritTrigger(StrikerConstructor.NEWAttackPerpetratorConfigurable config, TriggerBot triggerBot, int ticks) {
        if (mc.player.isUsingItem()
                && !mc.player.getActiveItem().getItem().equals(Items.SHIELD)
                && config.isEatAndAttack()) {
            return false;
        }

        if (!clickScheduler.isCooldownComplete(false, ticks)) {
            return false;
        }
        if (triggerBot.isOnlyCrits() && !hasCriticalAttackStrength(ticks)) {
            return false;
        }

        PlayerSimulation simulated = PlayerSimulation.simulateLocalPlayer(ticks);
        if (isFreeCamMode()) {
            if (triggerBot.isOnlyCrits()) {
                return isFreeCamCritWindow(simulated);
            }
            return true;
        }
        if (isAirAttackMode(simulated)) {
            return true;
        }

        if (triggerBot.isOnlyCrits()) {
            if (triggerBot.isSmartCritsEnabled() && !isSmartCritJumpIntent() && simulated.onGround) {
                return true;
            }
            // No crits exist in water on the server: hit without the crit requirement there.
            if (simulated.touchingWater || simulated.isSubmergedInWater() || simulated.isSwimming) {
                return true;
            }
            return isActualTriggerCriticalState(simulated);
        }

        return true;
    }

    private boolean shouldResetSprintForAttack(
            StrikerConstructor.NEWAttackPerpetratorConfigurable config,
            PlayerSimulation simulated) {
        if (config == null || !config.isKeepSprintWhenPossible()) {
            return true;
        }
        AttackAura aura = AttackAura.getInstance();
        if (aura != null && aura.isEnabled() && aura.isAutoMaceSmashReady(0)) {
            return false;
        }
        if (simulated == null
                || simulated.onGround
                || simulated.fallDistance <= 0.0F
                || simulated.isFallFlying
                || simulated.touchingWater
                || simulated.isSubmergedInWater()
                || simulated.isInLava()
                || simulated.isClimbing()
                || mc.player.hasVehicle()
                || mc.player.getAbilities().flying
                || simulated.hasStatusEffect(StatusEffects.LEVITATION)
                || simulated.hasStatusEffect(StatusEffects.BLINDNESS)
                || simulated.hasStatusEffect(StatusEffects.SLOW_FALLING)
                || PlayerInteractionHelper.isBoxInBlock(
                        simulated.boundingBox, Blocks.COBWEB)) {
            return false;
        }
        return true;
    }

    private boolean isActualTriggerCriticalState(PlayerSimulation simulated) {
        return simulated != null
                && !simulated.onGround
                && simulated.fallDistance > 0.0F
                && simulated.velocity.y < 0.0D
                && !hasCriticalRestrictions(simulated);
    }

    private boolean hasMovementRestrictions(PlayerSimulation simulated) {
        return simulated.hasStatusEffect(StatusEffects.BLINDNESS)
                || simulated.hasStatusEffect(StatusEffects.LEVITATION)
                || PlayerInteractionHelper.isBoxInBlock(simulated.boundingBox.expand(-1e-3), Blocks.COBWEB)
                || simulated.isSubmergedInWater()
                || simulated.isInLava()
                || simulated.isClimbing()
                || simulated.player.getAbilities().flying;
    }

    private boolean isInsideTightSpace(PlayerSimulation simulated) {
        return !PlayerInteractionHelper.canChangeIntoPose(EntityPose.STANDING, simulated.pos)
                || simulated.horizontalCollision
                || hasHorizontalBoxPressure(simulated)
                || countBlockingSides(simulated) >= 2;
    }

    private boolean isTightSpaceCriticalWindow(PlayerSimulation simulated) {
        if (isPvpTradeCriticalWindow(simulated)) {
            return true;
        }

        float requiredFallDistance = resolveCriticalFallDistance(simulated, true);
        double requiredVelocity = resolveCriticalVelocity(simulated, true);
        if (simulated.horizontalCollision || hasHorizontalBoxPressure(simulated)) {
            requiredFallDistance = Math.min(requiredFallDistance, 0.004F);
            requiredVelocity = Math.max(requiredVelocity, -0.010D);
        }
        return !simulated.onGround
                && simulated.fallDistance > requiredFallDistance
                && simulated.velocity.y < requiredVelocity;
    }

    private boolean hasHorizontalBoxPressure(PlayerSimulation simulated) {
        if (mc.world == null || simulated == null) {
            return false;
        }
        Box expandedBox = simulated.boundingBox.expand(0.22D, 0.0D, 0.22D).contract(1.0E-7D);
        return !mc.world.isSpaceEmpty(simulated.player, expandedBox);
    }

    private int countBlockingSides(PlayerSimulation simulated) {
        int blockingSides = 0;
        if (isLateralSideBlocked(simulated, 0.72D, 0.0D)) {
            blockingSides++;
        }
        if (isLateralSideBlocked(simulated, -0.72D, 0.0D)) {
            blockingSides++;
        }
        if (isLateralSideBlocked(simulated, 0.0D, 0.72D)) {
            blockingSides++;
        }
        if (isLateralSideBlocked(simulated, 0.0D, -0.72D)) {
            blockingSides++;
        }
        return blockingSides;
    }

    private boolean isLateralSideBlocked(PlayerSimulation simulated, double offsetX, double offsetZ) {
        if (mc.world == null || simulated == null) {
            return false;
        }

        double footY = simulated.boundingBox.minY + 0.10D;
        double bodyY = Math.min(simulated.boundingBox.maxY - 0.10D, simulated.boundingBox.minY + 0.95D);
        return isSolidCollisionBlock(BlockPos.ofFloored(simulated.pos.x + offsetX, footY, simulated.pos.z + offsetZ))
                || isSolidCollisionBlock(BlockPos.ofFloored(simulated.pos.x + offsetX, bodyY, simulated.pos.z + offsetZ));
    }

    private boolean isSolidCollisionBlock(BlockPos pos) {
        if (mc.world == null) {
            return false;
        }
        BlockState state = mc.world.getBlockState(pos);
        return !state.isAir() && !state.getCollisionShape(mc.world, pos).isEmpty();
    }

    private boolean shouldBypassSprintGateInTightSpace(StrikerConstructor.NEWAttackPerpetratorConfigurable config,
                                                       PlayerSimulation simulated) {
        if (mc.player == null || config == null || simulated == null || config.getTarget() == null) {
            return false;
        }

        if (!isInsideTightSpace(simulated)) {
            return false;
        }

        boolean wallPressure = simulated.horizontalCollision
                || hasHorizontalBoxPressure(simulated)
                || countBlockingSides(simulated) >= 1;
        if (!wallPressure) {
            return false;
        }

        double distance = mc.player.distanceTo(config.getTarget());
        return distance <= Math.min(config.getMaximumRange() + 0.35F, 2.35F);
    }

    private boolean hasCriticalAttackStrength(float ticks) {
        return mc.player != null && mc.player.getAttackCooldownProgress(ticks) > 0.88F;
    }

    private boolean hasCriticalRestrictions(PlayerSimulation simulated) {
        return simulated.hasStatusEffect(StatusEffects.BLINDNESS)
                || simulated.hasStatusEffect(StatusEffects.LEVITATION)
                || simulated.isSubmergedInWater()
                || simulated.isInLava()
                || simulated.isClimbing()
                || simulated.isSwimming
                || simulated.isFallFlying
                || simulated.player.getAbilities().flying;
    }

    private boolean hasDebuffThatBreaksCrit(PlayerSimulation simulated) {
        return simulated.hasStatusEffect(StatusEffects.BLINDNESS)
                || simulated.hasStatusEffect(StatusEffects.LEVITATION);
    }

    private boolean isSmartCritJumpRequired() {
        AttackAura aura = AttackAura.getInstance();
        return aura != null
                && aura.isEnabled()
                && aura.getOnlyCriticals().getValue()
                && aura.getSmartCriticals().getValue();
    }

    private boolean isSmartCritJumpIntent() {
        if (mc.player == null) {
            return false;
        }
        if (mc.options.jumpKey.isPressed()) {
            return true;
        }
        LivingEntityAccessor accessor = (LivingEntityAccessor) mc.player;
        if (accessor.aura$isJumping()) {
            return true;
        }
        if (accessor.aura$getJumpingCooldown() > 0 && !mc.player.isOnGround()) {
            return true;
        }
        return !mc.player.isOnGround() && mc.player.getVelocity().y > 0.08D;
    }

    private boolean isAirAttackMode(PlayerSimulation simulated) {
        return simulated.isFallFlying
                || simulated.player.getAbilities().flying
                || mc.player.isGliding();
    }

    private boolean shouldHoldCriticalOnStartup(PlayerSimulation simulated, boolean smartCritJumpRequired, boolean smartCritJumpIntent) {
        AttackAura aura = AttackAura.getInstance();
        if (aura == null || !aura.isEnabled() || !aura.getOnlyCriticals().getValue()) {
            return false;
        }
        if (smartCritJumpRequired && !smartCritJumpIntent) {
            return false;
        }
        long activatedAt = aura.getActivationTimeMs();
        if (activatedAt <= 0L || System.currentTimeMillis() - activatedAt > CRIT_STARTUP_HOLD_MS) {
            return false;
        }
        if (simulated.onGround) {
            return false;
        }
        if (simulated.fallDistance > 0.0F) {
            return false;
        }
        return simulated.velocity.y > -0.03D;
    }

    private boolean isFreeCamMode() {
        FreeCam freeCam = FreeCam.getInstance();
        return freeCam != null && freeCam.isEnabled();
    }

    private boolean isFreeCamCritWindow(PlayerSimulation simulated) {
        return !simulated.onGround
                && simulated.velocity.y <= -0.01D
                && !hasCriticalRestrictions(simulated);
    }

    private boolean isPlayerInCriticalState(PlayerSimulation simulated, int ticks) {
        if (simulated.onGround || hasCriticalRestrictions(simulated)) {
            return false;
        }

        if (isPvpTradeCriticalWindow(simulated)) {
            return true;
        }

        boolean fallingByDistance = simulated.fallDistance > resolveCriticalFallDistance(simulated, false);
        boolean fallingByVelocity = simulated.velocity.y < resolveCriticalVelocity(simulated, false);
        boolean leavingGroundSoon = ticks > 0 ? !PlayerSimulation.simulateLocalPlayer(ticks).onGround : !simulated.onGround;
        return fallingByDistance && fallingByVelocity && leavingGroundSoon;
    }

    private boolean isPvpTradeCriticalWindow(PlayerSimulation simulated) {
        return isPvpPressureState(simulated)
                && !simulated.onGround
                && simulated.fallDistance > 0.0F
                && simulated.velocity.y < -0.01D;
    }

    private boolean isPvpPressureState(PlayerSimulation simulated) {
        return (mc.player != null && mc.player.hurtTime > 0)
                || simulated.hasStatusEffect(StatusEffects.SLOWNESS);
    }

    private float resolveCriticalFallDistance(PlayerSimulation simulated, boolean tightSpace) {
        float required = tightSpace ? 0.01F : 0.03F;
        if (isPvpPressureState(simulated)) {
            required = Math.min(required, tightSpace ? 0.008F : 0.012F);
        }
        if (simulated.horizontalCollision) {
            required = Math.min(required, 0.012F);
        }
        return required;
    }

    private double resolveCriticalVelocity(PlayerSimulation simulated, boolean tightSpace) {
        double required = tightSpace ? -0.02D : -0.03D;
        if (isPvpPressureState(simulated)) {
            required = Math.max(required, tightSpace ? -0.012D : -0.018D);
        }
        if (simulated.horizontalCollision) {
            required = Math.max(required, -0.015D);
        }
        return required;
    }

    public StopWatch getAttackTimer() {
        return attackTimer;
    }

    public int getCount() {
        return count;
    }

}
