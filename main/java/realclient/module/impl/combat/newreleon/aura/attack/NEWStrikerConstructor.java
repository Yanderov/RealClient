package realclient.module.impl.combat.newreleon.aura.attack;

import realclient.module.impl.combat.newreleon.NEWIMinecraft;
import realclient.module.impl.combat.newreleon.event.impl.NEWPacketEvent;
import realclient.module.impl.combat.newreleon.event.impl.NEWUsingItemEvent;
import realclient.module.impl.combat.newreleon.NEWTriggerBot;
import realclient.module.impl.combat.newreleon.aura.NEWAngle;
import realclient.module.impl.combat.newreleon.setting.NEWModeSetting;

import java.util.Set;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Box;

public class NEWStrikerConstructor implements NEWIMinecraft {
    private NEWStrikeManager attackHandler = new NEWStrikeManager();

    public void tick() {
        getAttackHandler().tick();
    }

    public void onPacket(NEWPacketEvent event) {
        getAttackHandler().onPacket(event);
    }

    public void performAttack(NEWAttackPerpetratorConfigurable configurable) {
        getAttackHandler().handleAttack(configurable);
    }

    public void performTriggerAttack(NEWAttackPerpetratorConfigurable configurable, NEWTriggerBot triggerBot) {
        getAttackHandler().handleTriggerAttack(configurable, triggerBot);
    }

    public void onUsingItem(NEWUsingItemEvent event) {
        getAttackHandler().onUsingItem(event);
    }

    public NEWStrikeManager getAttackHandler() {
        if (attackHandler == null) {
            attackHandler = new NEWStrikeManager();
        }
        return attackHandler;
    }

    public static class NEWAttackPerpetratorConfigurable {
        private final LivingEntity target;
        private final NEWAngle angle;
        private final float maximumRange;
        private final boolean onlyCritical;
        private final boolean shouldBreakShield;
        private final boolean shouldUnPressShield;
        private final boolean eatAndAttack;
        private final boolean multiPoints;
        private final boolean ignoreWalls;
        private final boolean tpsSync;
        private final boolean legacyPvp;
        private final boolean keepSprintWhenPossible;
        private final Box box;
        private final NEWModeSetting aimMode;

        public NEWAttackPerpetratorConfigurable(LivingEntity target, NEWAngle angle, float maximumRange,
                                             Set<String> options, NEWModeSetting aimMode, Box box) {
            this(target, angle, maximumRange, options, aimMode, box, options.contains("Only Crits"), false, false);
        }

        public NEWAttackPerpetratorConfigurable(LivingEntity target, NEWAngle angle, float maximumRange,
                                             Set<String> options, NEWModeSetting aimMode, Box box, boolean onlyCritical) {
            this(target, angle, maximumRange, options, aimMode, box, onlyCritical, false, false);
        }

        public NEWAttackPerpetratorConfigurable(LivingEntity target, NEWAngle angle, float maximumRange,
                                             Set<String> options, NEWModeSetting aimMode, Box box,
                                             boolean onlyCritical, boolean tpsSync, boolean legacyPvp) {
            this(target, angle, maximumRange, options, aimMode, box,
                    onlyCritical, tpsSync, legacyPvp, false);
        }

        public NEWAttackPerpetratorConfigurable(LivingEntity target, NEWAngle angle, float maximumRange,
                                             Set<String> options, NEWModeSetting aimMode, Box box,
                                             boolean onlyCritical, boolean tpsSync, boolean legacyPvp,
                                             boolean keepSprintWhenPossible) {
            Set<String> safeOptions = options == null ? Set.of() : options;
            this.target = target;
            this.angle = angle;
            this.maximumRange = maximumRange;
            this.onlyCritical = onlyCritical;
            this.shouldBreakShield = safeOptions.contains("Break Shield");
            this.shouldUnPressShield = safeOptions.contains("Release Shield");
            this.eatAndAttack = safeOptions.contains("Pause While Using");
            this.multiPoints = safeOptions.contains("Multi Points");
            this.ignoreWalls = safeOptions.contains("Ignore Walls");
            this.tpsSync = tpsSync;
            this.legacyPvp = legacyPvp;
            this.keepSprintWhenPossible = keepSprintWhenPossible;
            this.box = box;
            this.aimMode = aimMode;
        }

        public LivingEntity getTarget() {
            return target;
        }

        public NEWAngle getAngle() {
            return angle;
        }

        public float getMaximumRange() {
            return maximumRange;
        }

        public boolean isOnlyCritical() {
            return onlyCritical;
        }

        public boolean isShouldBreakShield() {
            return shouldBreakShield;
        }

        public boolean isShouldUnPressShield() {
            return shouldUnPressShield;
        }

        public boolean isEatAndAttack() {
            return eatAndAttack;
        }

        public boolean isMultiPoints() {
            return multiPoints;
        }

        public boolean isIgnoreWalls() {
            return ignoreWalls;
        }

        public boolean isTpsSync() {
            return tpsSync;
        }

        public boolean isLegacyPvp() {
            return legacyPvp;
        }

        public boolean isKeepSprintWhenPossible() {
            return keepSprintWhenPossible;
        }

        public Box getBox() {
            return box;
        }

        public NEWModeSetting getAimMode() {
            return aimMode;
        }
    }
}
