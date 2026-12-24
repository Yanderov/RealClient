package realclient.module.impl.combat.aura.crit;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CritPortContractTest {
    private static final Path ROOT = Path.of(
            "main/java/realclient/module/impl/combat/aura/crit");

    @Test
    void critEngineOwnsTargetReadinessAndPacketOrder() throws Exception {
        String source = Files.readString(ROOT.resolve("CritEngine.java"));
        assertTrue(source.contains("search(false).or(() -> search(true))"));
        assertTrue(source.contains("public void beforeRotation()"));
        assertTrue(source.contains("public void prepareRotation()"));
        assertTrue(source.contains("AttackSequence.execute("));
        assertTrue(source.contains("crit$setLastSprinting(false)"));
        assertTrue(source.contains("ATTACK_DISPATCH_DEPTH"));
        assertFalse(source.contains("StrikeManager"));
        assertFalse(source.contains("TargetFinder"));
        assertFalse(source.contains("AutoMaceController"));
        assertTrue(source.contains("UseableHandler.INSTANCE.tasks()"));
        assertTrue(source.contains("boolean auraMovementStop = consumeAuraMovementStop();\n"
                + "        if (StopHandler.INSTANCE.active()) {\n"
                + "            event.setForward(0.0F);\n"
                + "            event.setStrafe(0.0F);\n"
                + "            event.setJump(false);\n"
                + "        } else if (auraMovementStop) {\n"
                + "            event.setForward(0.0F);\n"
                + "            event.setStrafe(0.0F);\n"
                + "        }"));
        assertTrue(source.contains(": MC.player.getYaw();\n            float silentYaw = AngleConnection.INSTANCE.getRotation().getYaw();"));
        assertTrue(source.contains("MovementPolicy.correct(\n"
                + "                    event.getForward(), event.getStrafe(), intentYaw, silentYaw)"));
        assertTrue(source.contains("if (itemUse) ticksSinceAttack = 8"));
        assertTrue(source.contains("if (target != null) {\n            float intentYaw"));
        assertTrue(source.indexOf("if (target != null) {\n            float intentYaw")
                < source.indexOf("boolean auraMovementStop = consumeAuraMovementStop()"));
        assertTrue(source.indexOf("boolean auraMovementStop = consumeAuraMovementStop()")
                < source.indexOf("if (StopHandler.INSTANCE.active())"));
        assertFalse(source.contains("RealClientIntegration.isFriend"));
        assertFalse(source.contains("aura.targetType"));
        assertFalse(source.contains("aura.ignoreWalls"));
        assertFalse(source.contains("aura.noHitEatingOffhand"));
    }

    @Test
    void funTimeRoutesExclusivelyThroughDeltaEngine() throws Exception {
        String aura = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/aura/AttackAura.java"));
        assertTrue(aura.contains("return mode.is(\"FunTime\")"));
        assertTrue(aura.contains("target = critEngine.updateTarget()"));
        assertTrue(aura.contains("critEngine.beforeRotation()"));
        assertTrue(aura.contains("critEngine.prepareRotation()"));
        assertTrue(aura.contains("critEngine.afterRotation()"));
        int critPre = aura.indexOf("if (isCritPath()) {", aura.indexOf("EventPhase.PRE"));
        int critPreReturn = aura.indexOf("return;", aura.indexOf("target = critEngine.updateTarget()", critPre));
        int transferredState = aura.indexOf("syncTransferredRotationState();", critPre);
        assertTrue(critPre < critPreReturn && critPreReturn < transferredState);
        assertTrue(aura.contains("? critEngine.isRotationReady()"));
        assertTrue(aura.contains("public void applyDeltaInput(realclient.event.player.EventInput event)"));
        assertTrue(aura.contains("critEngine.applyInput(event, critMoveFix.is(\"Strong\"))"));
        assertTrue(aura.contains("!isCritPath() && RealClientIntegration.isCombatActionBlocked()"));
        assertTrue(aura.contains("!isCritPath() && BaritoneMovementHelper.isBaritoneActive"));
        assertTrue(aura.contains("return !isCritPath() && tpsSync.getValue()"));
        assertTrue(aura.contains("migrateNumber(settings, \"Дистанция атаки\", "
                + "\"Delta дистанция атаки\", critAttackRange)"));
        assertFalse(aura.contains("migrateNumber(settings, \"Дистанция атаки#2\""));
        assertTrue(aura.contains("if (event.getPhase() == EventPhase.POST)"));
        assertTrue(aura.contains("public void tickCritGlobalCounter() {\n"
                + "        if (isEnabled() && isCritPath()) {\n"
                + "            critEngine.globalTick();\n"
                + "        }\n"
                + "    }"));
        int critConfig = aura.indexOf("if (isCritPath()) {", aura.indexOf("getConfig()"));
        int donorAimVector = aura.indexOf("AuraUtil.findAimVector(", critConfig);
        int critConfigReturn = aura.indexOf("return new StrikerConstructor.NEWAttackPerpetratorConfigurable(",
                donorAimVector);
        int pointFinderCall = aura.indexOf("pointFinder.computeVector(", critConfigReturn);
        assertTrue(critConfig < donorAimVector && donorAimVector < critConfigReturn
                && critConfigReturn < pointFinderCall);
        assertTrue(aura.substring(donorAimVector, critConfigReturn)
                .contains("MaceUtil.isHoldingMace()"));
        assertTrue(aura.substring(donorAimVector, critConfigReturn)
                .contains("? MathAngle.cameraAngle()"));

        String source = Files.readString(ROOT.resolve("CritEngine.java"));
        String afterRotation = source.substring(source.indexOf("public void afterRotation()"),
                source.indexOf("public void playerTick()"));
        assertTrue(afterRotation.contains("tryAttack()"));
        assertFalse(afterRotation.contains("mace.tick"));
        assertTrue(source.contains("public void playerTick()"));
        assertTrue(source.contains("mace.tick(target, ticksSinceAttack)"));
        assertTrue(source.contains("public void globalTick()"));
        assertTrue(source.contains("private int attackCount = -1"));
        assertTrue(source.contains("if (auraTicks <= 1 || landing == null"));
        assertTrue(source.contains("InventoryHandler.INSTANCE.tasks()"));
        assertTrue(source.contains("restoreSlot, sourceSlot, 1"));
        assertFalse(source.contains("class CritInventoryQueue"));

        String runtime = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/aura/CombatRuntime.java"));
        assertTrue(runtime.indexOf("CritGlobalTickBridge.INSTANCE")
                < runtime.indexOf("AngleConnection.INSTANCE"));

        String bootstrap = Files.readString(Path.of("main/java/realclient/RealClient.java"));
        int inventory = bootstrap.indexOf("InventoryHandler.INSTANCE");
        int useable = bootstrap.indexOf("UseableHandler.INSTANCE");
        int stop = bootstrap.indexOf("StopHandler.INSTANCE");
        int maceBridge = bootstrap.indexOf("CritPlayerTickBridge.INSTANCE");
        assertTrue(inventory < useable && useable < stop && stop < maceBridge);

        String playerBridge = Files.readString(ROOT.resolve("CritPlayerTickBridge.java"));
        assertTrue(playerBridge.contains("public void onInput(EventInput event)"));
        assertTrue(playerBridge.contains("aura.applyDeltaInput(event)"));
        String newInputBranch = slice(aura, "private void onInput(InputEvent event)",
                "private void followTargetHeading");
        assertFalse(newInputBranch.contains("critEngine.applyInput"));
    }

    @Test
    void requiredAccessorsAreRegistered() throws Exception {
        String mixins = Files.readString(Path.of("main/resources/realclient.mixins.json"));
        assertTrue(mixins.contains("aura.ClientPlayerEntityAccessor"));
        assertTrue(mixins.contains("aura.MinecraftClientInvoker"));
        assertTrue(mixins.contains("aura.LivingEntityGravityInvoker"));
        assertTrue(mixins.contains("aura.EntityMovementInvoker"));
        assertTrue(mixins.contains("aura.EntityCollisionPredictionInvoker"));

        String mace = Files.readString(ROOT.resolve("MaceUtil.java"));
        assertTrue(mace.contains("crit$invokeFindCollisionsForMovement"));
        assertTrue(mace.contains("crit$invokeAdjustMovementForCollisions"));
    }

    @Test
    void manualCrosshairAttackBranchRetainsDonorConstantsAndOrder() throws Exception {
        String source = Files.readString(ROOT.resolve("CritEngine.java"));
        String aura = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/aura/AttackAura.java"));
        int firstAttack = aura.indexOf("critEngine.beforeRotation();");
        int sampling = aura.indexOf(
                "StrikerConstructor.NEWAttackPerpetratorConfigurable critConfig = getConfig();",
                firstAttack);
        int manualAttack = aura.indexOf("critEngine.prepareRotation();", sampling);
        int rotation = aura.indexOf("rotateToTarget(critConfig);", manualAttack);
        assertTrue(firstAttack < sampling && sampling < manualAttack && manualAttack < rotation);

        int prepareMethod = source.indexOf("public void prepareRotation()");
        int manualCall = source.indexOf("tryManualCrosshairAttack();", prepareMethod);
        int preparation = source.indexOf("boolean blocked = blocksForUseOrScreen();", manualCall);
        assertTrue(prepareMethod < manualCall && manualCall < preparation);
        assertTrue(source.contains("ticksSinceAttack < 2"));
        assertTrue(source.contains("donorScoreboardHealth(target) > 6.0F || attackCount > 43"));
        assertTrue(source.contains("attackCount >= 33"));
        assertTrue(source.contains("ticksSinceAttack == 4 || Math.random() > 0.5D"));
        assertTrue(source.contains("Angle silentRotation = AngleConnection.INSTANCE.getRotation()"));
        assertTrue(source.contains("silentRotation.getYaw(), silentRotation.getPitch(), 3.0D, target, false"));
        assertTrue(source.contains("crit$invokeDoAttack()"));
        assertTrue(source.contains("attackCount = (int) random(-10.0F, 10.0F)"));
    }

    @Test
    void maceAndTargetBranchesRetainDonorOrder() throws Exception {
        String source = Files.readString(ROOT.resolve("CritEngine.java"));
        int minimumFall = source.indexOf("MC.player.fallDistance < 1.5F");
        int landing = source.indexOf("MaceUtil.predictLanding(MC.player, MC.world)", minimumFall);
        int hitNow = source.indexOf("landingDistance > 2.0D", landing);
        int hazard = source.indexOf("MaceUtil.predictsHazardWithinTwoTicks()", hitNow);
        int heldMace = source.indexOf("!MaceUtil.isHoldingMace()", hazard);
        int gliding = source.indexOf("MC.player.isGliding()", heldMace);
        assertTrue(minimumFall < landing && landing < hitNow && hitNow < hazard
                && hazard < heldMace && heldMace < gliding);

        int visible = source.indexOf("search(false).or(() -> search(true))");
        int directBehindWalls = source.indexOf(": search(true).orElse(null)", visible);
        // shield breaking moved to the shared Silentrot ShieldBreaker (restores the slot itself)
        assertTrue(visible >= 0 && visible < directBehindWalls);
    }

    @Test
    void anglePipelineDoesNotReintroduceLegacyCombatGuards() throws Exception {
        String source = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/aura/AngleConnection.java"));
        assertTrue(source.contains("isDeltaAuraProvider(provider)"));
        assertTrue(source.contains("isDeltaAuraPathActive() || shouldYieldToBaritone"));
        assertTrue(source.contains("&& !isDeltaAuraPathActive()"));
        assertTrue(source.contains("if (isDeltaAuraPathActive() && currentAngle != null) {\n"
                + "            event.setVelocity(fixVelocity(event.getVelocity(), event.getMovementInput(), event.getSpeed()));\n"
                + "            return;\n"
                + "        }"));

        assertTrue(Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/Criticals.java"))
                .contains("CritEngine.isDispatchingAttack()"));
        assertFalse(Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/NoFriendDamage.java"))
                .contains("CritEngine.isDispatchingAttack()"));
    }

    @Test
    void critSettingsKeepTheDonorDefaultsAndRanges() throws Exception {
        String aura = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/aura/AttackAura.java"));

        assertTrue(slice(aura, "critMoveFix =", "critExtraRange =")
                .contains("\"Lite\", \"Lite\", \"Strong\""));
        assertTrue(slice(aura, "critExtraRange =", "critTargetType =")
                .contains("0.5, 0.1, 3.0, 0.1"));
        String targets = slice(aura, "critTargetType =", "critOnlyCriticals =");
        assertTrue(targets.contains("new String[]{\"Players\", \"Friends\", \"Mobs\", \"Animals\", \"Naked Players\"}"));
        assertTrue(targets.contains("\"Players\", \"Naked Players\""));
        assertTrue(slice(aura, "critAttackRange =", "critTargetPriority =")
                .contains("3.0, 0.1, 6.0, 0.1"));
        assertTrue(slice(aura, "critTargetPriority =", "critAdaptiveHits =")
                .contains("\"Aim\", \"Aim\", \"Distance\", \"Health\""));

        assertTrue(slice(aura, "critOnlyCriticals =", "critBlockUsingItem =").contains("true));"));
        assertTrue(slice(aura, "critBlockUsingItem =", "critBlockBehindWalls =").contains("true));"));
        assertTrue(slice(aura, "critBlockBehindWalls =", "critAttackRange =").contains("true));"));
        assertTrue(slice(aura, "critAdaptiveHits =", "critSmartSprint =").contains("true));"));
        assertTrue(slice(aura, "critSmartSprint =", "critBlockContainers =").contains("false));"));
        assertTrue(slice(aura, "critBlockContainers =", "critBreakShield =").contains("true));"));
        assertTrue(slice(aura, "critBreakShield =", "critMaceHelper =").contains("true));"));
        assertTrue(slice(aura, "critMaceHelper =", "critAutoMace =").contains("false));"));
        assertTrue(slice(aura, "critAutoMace =", "critMaceDamageBoost =").contains("false));"));
        assertTrue(slice(aura, "critMaceDamageBoost =", "private LivingEntity lastTarget").contains("true));"));
    }

    @Test
    void lifecyclePreservesDonorLongLivedCountersButReleasesOwnedResources() throws Exception {
        String engine = Files.readString(ROOT.resolve("CritEngine.java"));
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
        // the axe swap is a transaction inside ShieldBreaker (slot restored in finally), nothing to restore here
        assertTrue(engine.contains("shieldBreaker.tryBreakShield("));

        String aura = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/aura/AttackAura.java"));
        String transition = slice(aura, "boolean critPath = isCritPath()", "critPathWasActive = critPath");
        assertTrue(transition.contains("critEngine.enable()"));
        assertTrue(transition.contains("critEngine.disable()"));
        assertTrue(transition.contains("autoMaceController.disable(client.player)"));
        assertTrue(transition.contains("targetSelector.releaseTarget()"));
    }

    @Test
    void rotationEventAppliesTheNewAngleBetweenTheTwoDeltaAttempts() throws Exception {
        String angle = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/aura/AngleConnection.java"));
        int pre = angle.indexOf("new RotationUpdateEvent(EventPhase.PRE)");
        int advance = angle.indexOf("advanceRotation(client)", pre);
        int post = angle.indexOf("new RotationUpdateEvent(EventPhase.POST)", advance);
        assertTrue(pre < advance && advance < post);

        String aura = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/aura/AttackAura.java"));
        int first = aura.indexOf("critEngine.beforeRotation()");
        int queueAngle = aura.indexOf("rotateToTarget(critConfig)", first);
        int second = aura.indexOf("critEngine.afterRotation()", queueAngle);
        assertTrue(first < queueAngle && queueAngle < second);

        String globalBridge = Files.readString(ROOT.resolve("CritGlobalTickBridge.java"));
        assertTrue(globalBridge.contains("priority = EventPriority.HIGHEST"));
        String runtime = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/aura/CombatRuntime.java"));
        assertTrue(runtime.indexOf("EVENT_BUS.register(CritGlobalTickBridge.INSTANCE)")
                < runtime.indexOf("EVENT_BUS.register(AngleConnection.INSTANCE)"));
    }

    @Test
    void targetSearchKeepsDeltaRetentionFiltersFallbackAndPriorities() throws Exception {
        String engine = Files.readString(ROOT.resolve("CritEngine.java"));
        String update = slice(engine, "public LivingEntity updateTarget()", "public void beforeRotation()");
        assertTrue(update.contains("target == null || !isValidTarget(target)"));
        assertTrue(update.contains("MaceUtil.isHoldingMace() && !willLand"));
        assertTrue(update.contains("search(false).or(() -> search(true))"));
        assertTrue(update.contains(": search(true).orElse(null)"));


        String search = slice(engine, "private Optional<LivingEntity> search", "private boolean isInDynamicRange");
        assertTrue(search.contains("case \"Distance\" -> Comparator.comparingDouble(AuraUtil::squaredDistanceToBox)"));
        assertTrue(search.contains("case \"Health\" -> Comparator.comparingDouble(LivingEntity::getHealth)"));
        assertTrue(search.contains("Math.acos(MathHelper.clamp("));
        assertTrue(search.contains("entity != MC.player && entity.isAlive()"));
        assertTrue(search.indexOf(".filter(this::isInDynamicRange)")
                < search.indexOf(".filter(this::isValidTarget)"));
        assertTrue(search.contains("if (!allowBehindWalls)"));
        assertTrue(search.contains("AuraUtil.hasVisibleSurfacePoint(eye, entity, reach)"));

        String range = slice(engine, "private boolean isInDynamicRange", "private boolean isValidTarget");
        assertTrue(range.contains("ElytraTarget.getInstance()"));
        assertTrue(range.contains("elytraTarget.enable && MC.player.isGliding()"));
        assertTrue(range.contains("MC.player.getVelocity().length() * 3.0D"));
        assertTrue(range.contains("MC.player.fallDistance <= 1.5F ? 0.0D : 1.5D"));
        assertTrue(range.contains("? 10.0D : 0.0D"));

        String valid = slice(engine, "private boolean isValidTarget", "private boolean hasArmor");
        assertTrue(valid.contains("FriendStorage.isFriend(entity.getName().getString())"));
        assertTrue(valid.contains("return !naked || aura.critTargetType.isSelected(\"Naked Players\")"));
        assertTrue(valid.contains("entity instanceof GhastEntity || entity instanceof PhantomEntity"));
        assertTrue(valid.contains("entity instanceof AllayEntity || entity instanceof AmbientEntity"));
    }

    @Test
    void mainAttackResetsCountersOnlyAfterTheExactDispatchSequence() throws Exception {
        String engine = Files.readString(ROOT.resolve("CritEngine.java"));
        String attack = slice(engine, "private void tryAttack()", "private void tryManualCrosshairAttack()");
        int sequence = attack.indexOf("AttackSequence.execute(");
        int reset = attack.indexOf("ticksSinceAttack = 0", sequence);
        int increment = attack.indexOf("attackCount++", reset);
        int timestamp = attack.indexOf("lastAttackTimeMs = System.currentTimeMillis()", increment);
        assertTrue(sequence >= 0 && sequence < reset && reset < increment && increment < timestamp);
        // Before the normal sequence the counters may only be reset by a completed Silentrot shield break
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
        assertTrue(manual.indexOf("crit$invokeDoAttack()")
                < manual.indexOf("attackCount = (int) random(-10.0F, 10.0F)"));
        assertTrue(manual.contains("ClientChat.info(\"Delta 1.21.4\", Boolean.toString(manualCrosshairGate))"));
        assertFalse(manual.contains("airborneAttackGate"));

        // Silentrot shield breaking: axe found by WEAPON component / axe tag, slot restored even if the attack throws
        String breaker = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/aura/attack/ShieldBreaker.java"));
        assertTrue(breaker.contains("disableBlockingForSeconds() > 0.0F"));
        assertTrue(breaker.contains("player.getInventory().setSelectedSlot(previousSlot);"));
        assertFalse(breaker.contains("isOnGround()"));
    }

    @Test
    void directionalDeltaUseTasksOwnRotationBeforeBothAttackAttempts() throws Exception {
        String aura = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/aura/AttackAura.java"));
        int targetUpdate = aura.indexOf("target = critEngine.updateTarget()");
        int first = aura.indexOf("critEngine.beforeRotation()", targetUpdate);
        int prepare = aura.indexOf("critEngine.prepareRotation()", first);
        int rotate = aura.indexOf("rotateToTarget(critConfig)", prepare);
        int second = aura.indexOf("critEngine.afterRotation()", rotate);
        assertTrue(targetUpdate >= 0 && targetUpdate < first
                && first < prepare && prepare < rotate && rotate < second);

        String angle = Files.readString(Path.of(
                "main/java/realclient/module/impl/combat/aura/AngleConnection.java"));
        int preRotation = angle.indexOf("CombatRuntime.postEvent(new RotationUpdateEvent(EventPhase.PRE))");
        int ownership = angle.indexOf("UseableHandler.INSTANCE.claimsAuraRotation()", preRotation);
        int override = angle.indexOf("yieldCritAuraToCameraForUse()", ownership);
        int advance = angle.indexOf("advanceRotation(client)", override);
        assertTrue(preRotation >= 0 && preRotation < ownership && ownership < override && override < advance);
        assertTrue(angle.contains("claimsAuraRotation() && hasActiveRotationOwner()"));
        String overrideMethod = slice(angle, "public void yieldCritAuraToCameraForUse()",
                "public void restoreVanillaLook()");
        assertFalse(overrideMethod.contains("currentAngle == null"));
        assertTrue(overrideMethod.contains("critUseLookOverrideThisTick = true"));
        assertTrue(overrideMethod.contains("setRotation(critFreeLookAngle())"));
        assertFalse(overrideMethod.contains("reset()"));
        String freeLook = slice(angle, "private static Angle critFreeLookAngle()",
                "public void restoreVanillaLook()");
        assertTrue(freeLook.contains("if (FreeLookUtil.active)"));
        assertTrue(freeLook.contains("new Angle(FreeLookUtil.freeYaw, FreeLookUtil.freePitch)"));
        String advanceMethod = slice(angle, "private void advanceRotation(MinecraftClient client)",
                "public void applyPlayerRotation");
        assertTrue(advanceMethod.contains("if (critUseLookOverrideThisTick)"));
        assertTrue(advanceMethod.contains("rotationPlanTaskProcessor.tick(1)"));

        String useable = Files.readString(Path.of(
                "main/java/realclient/module/impl/extra/assistant/UseableHandler.java"));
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
