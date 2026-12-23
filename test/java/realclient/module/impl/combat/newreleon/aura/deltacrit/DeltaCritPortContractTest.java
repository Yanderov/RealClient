package realclient.module.impl.combat.newreleon.aura.deltacrit;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeltaCritPortContractTest {
    private static final Path ROOT = Path.of(
            "main/java/realclient/module/impl/combat/newreleon/aura/deltacrit");

    @Test
    void deltaEngineOwnsTargetReadinessAndPacketOrder() throws Exception {
        String source = Files.readString(ROOT.resolve("DeltaCritEngine.java"));
        assertTrue(source.contains("search(false).or(() -> search(true))"));
        assertTrue(source.contains("public void beforeRotation()"));
        assertTrue(source.contains("public void prepareRotation()"));
        assertTrue(source.contains("DeltaAttackSequence.execute("));
        assertTrue(source.contains("deltaCrit$setLastSprinting(false)"));
        assertTrue(source.contains("ATTACK_DISPATCH_DEPTH"));
        assertFalse(source.contains("NEWStrikeManager"));
        assertFalse(source.contains("NEWTargetFinder"));
        assertFalse(source.contains("NEWAutoMaceController"));
        assertTrue(source.contains("DeltaUseableHandler.INSTANCE.tasks()"));
        assertTrue(source.contains("boolean auraMovementStop = consumeAuraMovementStop();\n"
                + "        if (DeltaStopHandler.INSTANCE.active()) {\n"
                + "            event.setForward(0.0F);\n"
                + "            event.setStrafe(0.0F);\n"
                + "            event.setJump(false);\n"
                + "        } else if (auraMovementStop) {\n"
                + "            event.setForward(0.0F);\n"
                + "            event.setStrafe(0.0F);\n"
                + "        }"));
        assertTrue(source.contains(": MC.player.getYaw();\n            float silentYaw = NEWAngleConnection.INSTANCE.getRotation().getYaw();"));
        assertTrue(source.contains("DeltaMovementPolicy.correct(\n"
                + "                    event.getForward(), event.getStrafe(), intentYaw, silentYaw)"));
        assertTrue(source.contains("if (itemUse) ticksSinceAttack = 8"));
        assertTrue(source.contains("if (target != null) {\n            float intentYaw"));
        assertTrue(source.indexOf("if (target != null) {\n            float intentYaw")
                < source.indexOf("boolean auraMovementStop = consumeAuraMovementStop()"));
        assertTrue(source.indexOf("boolean auraMovementStop = consumeAuraMovementStop()")
                < source.indexOf("if (DeltaStopHandler.INSTANCE.active())"));
        assertFalse(source.contains("NEWRealClientIntegration.isFriend"));
        assertFalse(source.contains("aura.targetType"));
        assertFalse(source.contains("aura.ignoreWalls"));
        assertFalse(source.contains("aura.noHitEatingOffhand"));
    }

    @Test
    void funTimeRoutesExclusivelyThroughDeltaEngine() throws Exception {
        String aura = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/newreleon/NEWAttackAura.java"));
        assertTrue(aura.contains("return mode.is(\"FunTime\")"));
        assertTrue(aura.contains("target = deltaCritEngine.updateTarget()"));
        assertTrue(aura.contains("deltaCritEngine.beforeRotation()"));
        assertTrue(aura.contains("deltaCritEngine.prepareRotation()"));
        assertTrue(aura.contains("deltaCritEngine.afterRotation()"));
        int deltaPre = aura.indexOf("if (isDeltaCritPath()) {", aura.indexOf("NEWEventPhase.PRE"));
        int deltaPreReturn = aura.indexOf("return;", aura.indexOf("target = deltaCritEngine.updateTarget()", deltaPre));
        int transferredState = aura.indexOf("syncTransferredRotationState();", deltaPre);
        assertTrue(deltaPre < deltaPreReturn && deltaPreReturn < transferredState);
        assertTrue(aura.contains("? deltaCritEngine.isRotationReady()"));
        assertTrue(aura.contains("public void applyDeltaInput(realclient.event.player.EventInput event)"));
        assertTrue(aura.contains("deltaCritEngine.applyInput(event, deltaMoveFix.is(\"Strong\"))"));
        assertTrue(aura.contains("!isDeltaCritPath() && NEWRealClientIntegration.isCombatActionBlocked()"));
        assertTrue(aura.contains("!isDeltaCritPath() && NEWBaritoneMovementHelper.isBaritoneActive"));
        assertTrue(aura.contains("return !isDeltaCritPath() && tpsSync.getValue()"));
        assertTrue(aura.contains("migrateNumber(settings, \"Дистанция атаки\", "
                + "\"Delta дистанция атаки\", deltaAttackRange)"));
        assertFalse(aura.contains("migrateNumber(settings, \"Дистанция атаки#2\""));
        assertTrue(aura.contains("if (event.getPhase() == NEWEventPhase.POST)"));
        assertTrue(aura.contains("public void tickDeltaGlobalCounter() {\n"
                + "        if (isEnabled() && isDeltaCritPath()) {\n"
                + "            deltaCritEngine.globalTick();\n"
                + "        }\n"
                + "    }"));
        int deltaConfig = aura.indexOf("if (isDeltaCritPath()) {", aura.indexOf("getConfig()"));
        int donorAimVector = aura.indexOf("DeltaAuraUtil.findAimVector(", deltaConfig);
        int deltaConfigReturn = aura.indexOf("return new NEWStrikerConstructor.NEWAttackPerpetratorConfigurable(",
                donorAimVector);
        int realclientPointFinder = aura.indexOf("pointFinder.computeVector(", deltaConfigReturn);
        assertTrue(deltaConfig < donorAimVector && donorAimVector < deltaConfigReturn
                && deltaConfigReturn < realclientPointFinder);
        assertTrue(aura.substring(donorAimVector, deltaConfigReturn)
                .contains("DeltaMaceUtil.isHoldingMace()"));
        assertTrue(aura.substring(donorAimVector, deltaConfigReturn)
                .contains("? NEWMathAngle.cameraAngle()"));

        String source = Files.readString(ROOT.resolve("DeltaCritEngine.java"));
        String afterRotation = source.substring(source.indexOf("public void afterRotation()"),
                source.indexOf("public void playerTick()"));
        assertTrue(afterRotation.contains("tryAttack()"));
        assertFalse(afterRotation.contains("mace.tick"));
        assertTrue(source.contains("public void playerTick()"));
        assertTrue(source.contains("mace.tick(target, ticksSinceAttack)"));
        assertTrue(source.contains("public void globalTick()"));
        assertTrue(source.contains("private int attackCount = -1"));
        assertTrue(source.contains("if (auraTicks <= 1 || landing == null"));
        assertTrue(source.contains("DeltaInventoryHandler.INSTANCE.tasks()"));
        assertTrue(source.contains("restoreSlot, sourceSlot, 1"));
        assertFalse(source.contains("class DeltaInventoryQueue"));

        String runtime = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/newreleon/NEWCombatRuntime.java"));
        assertTrue(runtime.indexOf("DeltaCritGlobalTickBridge.INSTANCE")
                < runtime.indexOf("NEWAngleConnection.INSTANCE"));

        String bootstrap = Files.readString(Path.of("main/java/realclient/RealClient.java"));
        int inventory = bootstrap.indexOf("DeltaInventoryHandler.INSTANCE");
        int useable = bootstrap.indexOf("DeltaUseableHandler.INSTANCE");
        int stop = bootstrap.indexOf("DeltaStopHandler.INSTANCE");
        int maceBridge = bootstrap.indexOf("DeltaCritPlayerTickBridge.INSTANCE");
        assertTrue(inventory < useable && useable < stop && stop < maceBridge);

        String playerBridge = Files.readString(ROOT.resolve("DeltaCritPlayerTickBridge.java"));
        assertTrue(playerBridge.contains("public void onInput(EventInput event)"));
        assertTrue(playerBridge.contains("aura.applyDeltaInput(event)"));
        String newInputBranch = slice(aura, "private void onInput(NEWInputEvent event)",
                "private void followTargetHeading");
        assertFalse(newInputBranch.contains("deltaCritEngine.applyInput"));
    }

    @Test
    void requiredAccessorsAreRegistered() throws Exception {
        String mixins = Files.readString(Path.of("main/resources/realclient.mixins.json"));
        assertTrue(mixins.contains("newreleon.DeltaClientPlayerEntityAccessor"));
        assertTrue(mixins.contains("newreleon.DeltaMinecraftClientInvoker"));
        assertTrue(mixins.contains("newreleon.DeltaLivingEntityGravityInvoker"));
        assertTrue(mixins.contains("newreleon.DeltaEntityMovementInvoker"));
        assertTrue(mixins.contains("newreleon.DeltaEntityCollisionPredictionInvoker"));

        String mace = Files.readString(ROOT.resolve("DeltaMaceUtil.java"));
        assertTrue(mace.contains("deltaCrit$invokeFindCollisionsForMovement"));
        assertTrue(mace.contains("deltaCrit$invokeAdjustMovementForCollisions"));
    }

    @Test
    void manualCrosshairAttackBranchRetainsDonorConstantsAndOrder() throws Exception {
        String source = Files.readString(ROOT.resolve("DeltaCritEngine.java"));
        String aura = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/newreleon/NEWAttackAura.java"));
        int firstAttack = aura.indexOf("deltaCritEngine.beforeRotation();");
        int sampling = aura.indexOf(
                "NEWStrikerConstructor.NEWAttackPerpetratorConfigurable deltaConfig = getConfig();",
                firstAttack);
        int manualAttack = aura.indexOf("deltaCritEngine.prepareRotation();", sampling);
        int rotation = aura.indexOf("rotateToTarget(deltaConfig);", manualAttack);
        assertTrue(firstAttack < sampling && sampling < manualAttack && manualAttack < rotation);

        int prepareMethod = source.indexOf("public void prepareRotation()");
        int manualCall = source.indexOf("tryManualCrosshairAttack();", prepareMethod);
        int preparation = source.indexOf("boolean blocked = blocksForUseOrScreen();", manualCall);
        assertTrue(prepareMethod < manualCall && manualCall < preparation);
        assertTrue(source.contains("ticksSinceAttack < 2"));
        assertTrue(source.contains("donorScoreboardHealth(target) > 6.0F || attackCount > 43"));
        assertTrue(source.contains("attackCount >= 33"));
        assertTrue(source.contains("ticksSinceAttack == 4 || Math.random() > 0.5D"));
        assertTrue(source.contains("NEWAngle silentRotation = NEWAngleConnection.INSTANCE.getRotation()"));
        assertTrue(source.contains("silentRotation.getYaw(), silentRotation.getPitch(), 3.0D, target, false"));
        assertTrue(source.contains("deltaCrit$invokeDoAttack()"));
        assertTrue(source.contains("attackCount = (int) random(-10.0F, 10.0F)"));
    }

    @Test
    void maceAndTargetBranchesRetainDonorOrder() throws Exception {
        String source = Files.readString(ROOT.resolve("DeltaCritEngine.java"));
        int minimumFall = source.indexOf("MC.player.fallDistance < 1.5F");
        int landing = source.indexOf("DeltaMaceUtil.predictLanding(MC.player, MC.world)", minimumFall);
        int hitNow = source.indexOf("landingDistance > 2.0D", landing);
        int hazard = source.indexOf("DeltaMaceUtil.predictsHazardWithinTwoTicks()", hitNow);
        int heldMace = source.indexOf("!DeltaMaceUtil.isHoldingMace()", hazard);
        int gliding = source.indexOf("MC.player.isGliding()", heldMace);
        assertTrue(minimumFall < landing && landing < hitNow && hitNow < hazard
                && hazard < heldMace && heldMace < gliding);

        int visible = source.indexOf("search(false).or(() -> search(true))");
        int directBehindWalls = source.indexOf(": search(true).orElse(null)", visible);
        // shield breaking moved to the shared Silent NEWShieldBreaker (restores the slot itself)
        assertTrue(visible >= 0 && visible < directBehindWalls);
    }

    @Test
    void anglePipelineDoesNotReintroduceRealClientCombatGuards() throws Exception {
        String source = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/newreleon/aura/NEWAngleConnection.java"));
        assertTrue(source.contains("isDeltaAuraProvider(provider)"));
        assertTrue(source.contains("isDeltaAuraPathActive() || shouldYieldToBaritone"));
        assertTrue(source.contains("&& !isDeltaAuraPathActive()"));
        assertTrue(source.contains("if (isDeltaAuraPathActive() && currentAngle != null) {\n"
                + "            event.setVelocity(fixVelocity(event.getVelocity(), event.getMovementInput(), event.getSpeed()));\n"
                + "            return;\n"
                + "        }"));

        assertTrue(Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/Criticals.java"))
                .contains("DeltaCritEngine.isDispatchingAttack()"));
        assertFalse(Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/NoFriendDamage.java"))
                .contains("DeltaCritEngine.isDispatchingAttack()"));
    }

    @Test
    void deltaSettingsKeepTheDonorDefaultsAndRanges() throws Exception {
        String aura = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/newreleon/NEWAttackAura.java"));

        assertTrue(slice(aura, "deltaMoveFix =", "deltaExtraRange =")
                .contains("\"Lite\", \"Lite\", \"Strong\""));
        assertTrue(slice(aura, "deltaExtraRange =", "deltaTargetType =")
                .contains("0.5, 0.1, 3.0, 0.1"));
        String targets = slice(aura, "deltaTargetType =", "deltaOnlyCriticals =");
        assertTrue(targets.contains("new String[]{\"Players\", \"Friends\", \"Mobs\", \"Animals\", \"Naked Players\"}"));
        assertTrue(targets.contains("\"Players\", \"Naked Players\""));
        assertTrue(slice(aura, "deltaAttackRange =", "deltaTargetPriority =")
                .contains("3.0, 0.1, 6.0, 0.1"));
        assertTrue(slice(aura, "deltaTargetPriority =", "deltaAdaptiveHits =")
                .contains("\"Aim\", \"Aim\", \"Distance\", \"Health\""));

        assertTrue(slice(aura, "deltaOnlyCriticals =", "deltaBlockUsingItem =").contains("true));"));
        assertTrue(slice(aura, "deltaBlockUsingItem =", "deltaBlockBehindWalls =").contains("true));"));
        assertTrue(slice(aura, "deltaBlockBehindWalls =", "deltaAttackRange =").contains("true));"));
        assertTrue(slice(aura, "deltaAdaptiveHits =", "deltaSmartSprint =").contains("true));"));
        assertTrue(slice(aura, "deltaSmartSprint =", "deltaBlockContainers =").contains("false));"));
        assertTrue(slice(aura, "deltaBlockContainers =", "deltaBreakShield =").contains("true));"));
        assertTrue(slice(aura, "deltaBreakShield =", "deltaMaceHelper =").contains("true));"));
        assertTrue(slice(aura, "deltaMaceHelper =", "deltaAutoMace =").contains("false));"));
        assertTrue(slice(aura, "deltaAutoMace =", "deltaMaceDamageBoost =").contains("false));"));
        assertTrue(slice(aura, "deltaMaceDamageBoost =", "private LivingEntity lastTarget").contains("true));"));
    }

    @Test
    void lifecyclePreservesDonorLongLivedCountersButReleasesOwnedResources() throws Exception {
        String engine = Files.readString(ROOT.resolve("DeltaCritEngine.java"));
        String enable = slice(engine, "public void enable()", "public void disable()");
        String disable = slice(engine, "public void disable()", "public void globalTick()");

        for (String retained : new String[]{"ticksSinceAttack =", "attackCount =", "manualCrosshairGate ="}) {
            assertFalse(enable.contains(retained));
            assertFalse(disable.contains(retained));
        }
        assertTrue(enable.contains("target = null"));
        assertTrue(enable.contains("willLand = false"));
        assertTrue(enable.contains("movementStopTicks = 0"));
        assertTrue(disable.contains("mace.reset(MC.player, true)"));
        // the axe swap is a transaction inside NEWShieldBreaker (slot restored in finally), nothing to restore here
        assertTrue(engine.contains("shieldBreaker.tryBreakShield("));

        String aura = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/newreleon/NEWAttackAura.java"));
        String transition = slice(aura, "boolean deltaPath = isDeltaCritPath()", "deltaPathWasActive = deltaPath");
        assertTrue(transition.contains("deltaCritEngine.enable()"));
        assertTrue(transition.contains("deltaCritEngine.disable()"));
        assertTrue(transition.contains("autoMaceController.disable(client.player)"));
        assertTrue(transition.contains("targetSelector.releaseTarget()"));
    }

    @Test
    void rotationEventAppliesTheNewAngleBetweenTheTwoDeltaAttempts() throws Exception {
        String angle = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/newreleon/aura/NEWAngleConnection.java"));
        int pre = angle.indexOf("new NEWRotationUpdateEvent(NEWEventPhase.PRE)");
        int advance = angle.indexOf("advanceRotation(client)", pre);
        int post = angle.indexOf("new NEWRotationUpdateEvent(NEWEventPhase.POST)", advance);
        assertTrue(pre < advance && advance < post);

        String aura = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/newreleon/NEWAttackAura.java"));
        int first = aura.indexOf("deltaCritEngine.beforeRotation()");
        int queueAngle = aura.indexOf("rotateToTarget(deltaConfig)", first);
        int second = aura.indexOf("deltaCritEngine.afterRotation()", queueAngle);
        assertTrue(first < queueAngle && queueAngle < second);

        String globalBridge = Files.readString(ROOT.resolve("DeltaCritGlobalTickBridge.java"));
        assertTrue(globalBridge.contains("priority = NEWEventPriority.HIGHEST"));
        String runtime = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/newreleon/NEWCombatRuntime.java"));
        assertTrue(runtime.indexOf("EVENT_BUS.register(DeltaCritGlobalTickBridge.INSTANCE)")
                < runtime.indexOf("EVENT_BUS.register(NEWAngleConnection.INSTANCE)"));
    }

    @Test
    void targetSearchKeepsDeltaRetentionFiltersFallbackAndPriorities() throws Exception {
        String engine = Files.readString(ROOT.resolve("DeltaCritEngine.java"));
        String update = slice(engine, "public LivingEntity updateTarget()", "public void beforeRotation()");
        assertTrue(update.contains("target == null || !isValidTarget(target)"));
        assertTrue(update.contains("DeltaMaceUtil.isHoldingMace() && !willLand"));
        assertTrue(update.contains("search(false).or(() -> search(true))"));
        assertTrue(update.contains(": search(true).orElse(null)"));


        String search = slice(engine, "private Optional<LivingEntity> search", "private boolean isInDynamicRange");
        assertTrue(search.contains("case \"Distance\" -> Comparator.comparingDouble(DeltaAuraUtil::squaredDistanceToBox)"));
        assertTrue(search.contains("case \"Health\" -> Comparator.comparingDouble(LivingEntity::getHealth)"));
        assertTrue(search.contains("Math.acos(MathHelper.clamp("));
        assertTrue(search.contains("entity != MC.player && entity.isAlive()"));
        assertTrue(search.indexOf(".filter(this::isInDynamicRange)")
                < search.indexOf(".filter(this::isValidTarget)"));
        assertTrue(search.contains("if (!allowBehindWalls)"));
        assertTrue(search.contains("DeltaAuraUtil.hasVisibleSurfacePoint(eye, entity, reach)"));

        String range = slice(engine, "private boolean isInDynamicRange", "private boolean isValidTarget");
        assertTrue(range.contains("ElytraTarget.active() != null && MC.player.isGliding()"));
        assertTrue(range.contains("MC.player.getVelocity().length() * 3.0D"));
        assertTrue(range.contains("MC.player.fallDistance <= 1.5F ? 0.0D : 1.5D"));
        assertTrue(range.contains("? 10.0D : 0.0D"));

        String valid = slice(engine, "private boolean isValidTarget", "private boolean hasArmor");
        assertTrue(valid.contains("FriendStorage.isFriend(entity.getName().getString())"));
        assertTrue(valid.contains("return !naked || aura.deltaTargetType.isSelected(\"Naked Players\")"));
        assertTrue(valid.contains("entity instanceof GhastEntity || entity instanceof PhantomEntity"));
        assertTrue(valid.contains("entity instanceof AllayEntity || entity instanceof AmbientEntity"));
    }

    @Test
    void mainAttackResetsCountersOnlyAfterTheExactDispatchSequence() throws Exception {
        String engine = Files.readString(ROOT.resolve("DeltaCritEngine.java"));
        String attack = slice(engine, "private void tryAttack()", "private void tryManualCrosshairAttack()");
        int sequence = attack.indexOf("DeltaAttackSequence.execute(");
        int reset = attack.indexOf("ticksSinceAttack = 0", sequence);
        int increment = attack.indexOf("attackCount++", reset);
        int timestamp = attack.indexOf("lastAttackTimeMs = System.currentTimeMillis()", increment);
        assertTrue(sequence >= 0 && sequence < reset && reset < increment && increment < timestamp);
        // Before the normal sequence the counters may only be reset by a completed Silent shield break
        // (that hit IS the attack of this tick and returns right after updating them).
        String beforeSequence = attack.substring(0, sequence);
        int shieldBranch = beforeSequence.indexOf("shieldBreaker.tryBreakShield(");
        String outsideShieldBranch = shieldBranch < 0 ? beforeSequence
                : beforeSequence.substring(0, shieldBranch)
                + beforeSequence.substring(beforeSequence.indexOf("return;", shieldBranch) + "return;".length());
        assertFalse(outsideShieldBranch.contains("ticksSinceAttack = 0"));
        assertFalse(attack.contains("airborneAttackGate"));

        String manual = slice(engine, "private void tryManualCrosshairAttack()", "private float donorScoreboardHealth");
        assertFalse(manual.contains("ticksSinceAttack = 0"));
        assertFalse(manual.contains("attackCount++"));
        assertTrue(manual.indexOf("deltaCrit$invokeDoAttack()")
                < manual.indexOf("attackCount = (int) random(-10.0F, 10.0F)"));
        assertTrue(manual.contains("ClientChat.info(\"Delta 1.21.4\", Boolean.toString(manualCrosshairGate))"));
        assertFalse(manual.contains("airborneAttackGate"));

        // Silent shield breaking: axe found by WEAPON component / axe tag, slot restored even if the attack throws
        String breaker = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/newreleon/aura/attack/NEWShieldBreaker.java"));
        assertTrue(breaker.contains("disableBlockingForSeconds() > 0.0F"));
        assertTrue(breaker.contains("player.getInventory().setSelectedSlot(previousSlot);"));
        assertFalse(breaker.contains("isOnGround()"));
    }

    @Test
    void directionalDeltaUseTasksOwnRotationBeforeBothAttackAttempts() throws Exception {
        String aura = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/newreleon/NEWAttackAura.java"));
        int targetUpdate = aura.indexOf("target = deltaCritEngine.updateTarget()");
        int first = aura.indexOf("deltaCritEngine.beforeRotation()", targetUpdate);
        int prepare = aura.indexOf("deltaCritEngine.prepareRotation()", first);
        int rotate = aura.indexOf("rotateToTarget(deltaConfig)", prepare);
        int second = aura.indexOf("deltaCritEngine.afterRotation()", rotate);
        assertTrue(targetUpdate >= 0 && targetUpdate < first
                && first < prepare && prepare < rotate && rotate < second);

        String angle = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/newreleon/aura/NEWAngleConnection.java"));
        int preRotation = angle.indexOf("NEWCombatRuntime.postEvent(new NEWRotationUpdateEvent(NEWEventPhase.PRE))");
        int ownership = angle.indexOf("DeltaUseableHandler.INSTANCE.claimsAuraRotation()", preRotation);
        int override = angle.indexOf("yieldDeltaAuraToCameraForUse()", ownership);
        int advance = angle.indexOf("advanceRotation(client)", override);
        assertTrue(preRotation >= 0 && preRotation < ownership && ownership < override && override < advance);
        assertTrue(angle.contains("claimsAuraRotation() && hasActiveRotationOwner()"));
        String overrideMethod = slice(angle, "public void yieldDeltaAuraToCameraForUse()",
                "public void restoreVanillaLook()");
        assertFalse(overrideMethod.contains("currentAngle == null"));
        assertTrue(overrideMethod.contains("deltaUseLookOverrideThisTick = true"));
        assertTrue(overrideMethod.contains("setRotation(deltaFreeLookAngle())"));
        assertFalse(overrideMethod.contains("reset()"));
        String freeLook = slice(angle, "private static NEWAngle deltaFreeLookAngle()",
                "public void restoreVanillaLook()");
        assertTrue(freeLook.contains("if (FreeLookUtil.active)"));
        assertTrue(freeLook.contains("new NEWAngle(FreeLookUtil.freeYaw, FreeLookUtil.freePitch)"));
        String advanceMethod = slice(angle, "private void advanceRotation(MinecraftClient client)",
                "public void applyPlayerRotation");
        assertTrue(advanceMethod.contains("if (deltaUseLookOverrideThisTick)"));
        assertTrue(advanceMethod.contains("rotationPlanTaskProcessor.tick(1)"));

        String useable = Files.readString(Path.of(
                "main/java/realclient/module/impl/delta/assistant/DeltaUseableHandler.java"));
        assertTrue(useable.contains("item == Items.WIND_CHARGE"));
        assertTrue(useable.contains("item == Items.ENDER_PEARL"));
        assertTrue(useable.contains("item == Items.SNOWBALL"));
        assertTrue(useable.contains("item == Items.SPLASH_POTION"));
        assertTrue(useable.contains("item == Items.DRIED_KELP"));
        assertTrue(useable.contains("ticks < 1 && (windCharge || enderPearl || snowball || splashPotion || driedKelp)"));
    }

    private static String slice(String source, String from, String to) {
        int start = source.indexOf(from);
        int end = source.indexOf(to, start + from.length());
        assertTrue(start >= 0 && end > start, () -> "Missing source slice: " + from + " -> " + to);
        return source.substring(start, end);
    }
}
