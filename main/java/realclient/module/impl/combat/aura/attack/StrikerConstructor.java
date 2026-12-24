package realclient.module.impl.combat.aura.attack;

import realclient.module.impl.combat.aura.IMinecraft;
import realclient.module.impl.combat.aura.event.impl.PacketEvent;
import realclient.module.impl.combat.aura.event.impl.UsingItemEvent;
import realclient.module.impl.combat.aura.TriggerBot;
import realclient.module.impl.combat.aura.Angle;
import realclient.module.impl.combat.aura.setting.ModeSetting;

import java.util.Set;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Box;

public class StrikerConstructor implements IMinecraft {
    private StrikeManager attackHandler = new StrikeManager();

    public void tick() {
        getAttackHandler().tick();
    }

    public void onPacket(PacketEvent event) {
        getAttackHandler().onPacket(event);
    }

    public void performAttack(NEWAttackPerpetratorConfigurable configurable) {
        getAttackHandler().handleAttack(configurable);
    }

    public void performTriggerAttack(NEWAttackPerpetratorConfigurable configurable, TriggerBot triggerBot) {
        getAttackHandler().handleTriggerAttack(configurable, triggerBot);
    }

    public void onUsingItem(UsingItemEvent event) {
        getAttackHandler().onUsingItem(event);
    }

    public StrikeManager getAttackHandler() {
        if (attackHandler == null) {
            attackHandler = new StrikeManager();
        }
        return attackHandler;
    }

    public static class NEWAttackPerpetratorConfigurable {
        private final LivingEntity target;
        private final Angle angle;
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
        private final ModeSetting aimMode;

        public NEWAttackPerpetratorConfigurable(LivingEntity target, Angle angle, float maximumRange,
                                             Set<String> options, ModeSetting aimMode, Box box) {
            this(target, angle, maximumRange, options, aimMode, box, options.contains("Only Crits"), false, false);
        }

        public NEWAttackPerpetratorConfigurable(LivingEntity target, Angle angle, float maximumRange,
                                             Set<String> options, ModeSetting aimMode, Box box, boolean onlyCritical) {
            this(target, angle, maximumRange, options, aimMode, box, onlyCritical, false, false);
        }

        public NEWAttackPerpetratorConfigurable(LivingEntity target, Angle angle, float maximumRange,
                                             Set<String> options, ModeSetting aimMode, Box box,
                                             boolean onlyCritical, boolean tpsSync, boolean legacyPvp) {
            this(target, angle, maximumRange, options, aimMode, box,
                    onlyCritical, tpsSync, legacyPvp, false);
        }

        public NEWAttackPerpetratorConfigurable(LivingEntity target, Angle angle, float maximumRange,
                                             Set<String> options, ModeSetting aimMode, Box box,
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

        public Angle getAngle() {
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

        public ModeSetting getAimMode() {
            return aimMode;
        }
    }
}
