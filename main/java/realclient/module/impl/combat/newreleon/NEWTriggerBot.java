package realclient.module.impl.combat.newreleon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Pair;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.newreleon.event.annotation.NEWSubscribeEvent;
import realclient.module.impl.combat.newreleon.event.impl.NEWPacketEvent;
import realclient.module.impl.combat.newreleon.event.impl.NEWRotationUpdateEvent;
import realclient.module.impl.combat.newreleon.event.impl.NEWTickEvent;
import realclient.module.impl.combat.newreleon.event.types.NEWEventPhase;
import realclient.module.impl.combat.newreleon.event.types.NEWEventPriority;
import realclient.module.impl.combat.newreleon.NEWModule;
import realclient.module.api.Category;
import realclient.module.impl.combat.newreleon.aura.NEWAngle;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConnection;
import realclient.module.impl.combat.newreleon.aura.NEWMathAngle;
import realclient.module.impl.combat.newreleon.aura.attack.NEWStrikerConstructor;
import realclient.module.impl.combat.newreleon.aura.impl.NEWLinearConstructor;
import realclient.module.impl.combat.newreleon.aura.impl.NEWRotateConstructor;
import realclient.module.impl.combat.newreleon.aura.target.NEWMultiPoint;
import realclient.module.impl.combat.newreleon.aura.target.NEWTargetFinder;
import realclient.module.impl.combat.newreleon.setting.NEWBooleanSetting;
import realclient.module.impl.combat.newreleon.setting.NEWMultiModeSetting;
import realclient.module.impl.combat.newreleon.setting.NEWNumberSetting;
import realclient.module.impl.combat.newreleon.NEWBaritoneMovementHelper;
import realclient.utils.combat.MaxDamageManager;

public class NEWTriggerBot extends NEWModule {
    private static NEWTriggerBot instance;
    private static final MaxDamageManager MAX_DAMAGE_MANAGER = new MaxDamageManager();

    private final NEWTargetFinder targetSelector = new NEWTargetFinder();
    private final NEWMultiPoint pointFinder = new NEWMultiPoint();
    private final NEWStrikerConstructor attackPerpetrator = new NEWStrikerConstructor();

    public LivingEntity target;

    private final NEWNumberSetting attackRange = register(new NEWNumberSetting("Дистанция удара", "Дистанция удара по цели.", 3.0D, 1.0D, 6.0D, 0.1D));
    private final NEWNumberSetting attackDelay = register(new NEWNumberSetting("Задержка удара", "Минимальная задержка между ударами.", 0.0D, 0.0D, 1000.0D, 10.0D));
    private final NEWMultiModeSetting targetType = register(new NEWMultiModeSetting("Цели", "Фильтр типов целей.", new String[]{"Players", "Friends", "Mobs", "Animals", "Invisible", "Armor Stands"}, "Players", "Mobs", "Animals"));
    private final NEWMultiModeSetting attackSetting = register(new NEWMultiModeSetting("Параметры", "Параметры атаки.", new String[]{"Only Critical", "Break Shield", "Release Shield", "Pause While Using", "Ignore Walls", "Hit Chance"}, "Only Critical", "Break Shield"));
    private final NEWBooleanSetting yieldAutoEat = register(new NEWBooleanSetting("Уступать AutoEat",
            "Пока AutoEat ест или собирается есть, TriggerBot ничего не делает.", true));
    private boolean yielding;
    /** Player/world the timing state was built for; any switch discards it. */
    private Object sessionPlayer;
    private Object sessionWorld;
    private final NEWNumberSetting hitChance = register(new NEWNumberSetting("Шанс удара", "Вероятность атаки цели.", 100.0D, 1.0D, 100.0D, 1.0D));
    private final NEWBooleanSetting smartCrits = register(new NEWBooleanSetting("Умные криты", "Разрешать умные удары с земли в ожидании крита.", false));
    private final NEWBooleanSetting tpsSync = register(new NEWBooleanSetting("Синхронизация TPS", "Подстраивать момент удара под TPS сервера.", true));
    private final NEWBooleanSetting maxDamage = register(new NEWBooleanSetting(
            "Максимальный урон", "Подменяет предмет во второй руке перед критическим ударом для максимального урона.", false));
    private final NEWBooleanSetting maxDamageGrimBypass = register(new NEWBooleanSetting(
            "Обход Grim", "Возвращает предмет из второй руки на следующем тике.", false));

    public NEWTriggerBot() {
        super("Triggerbot", "Автоматически атакует цель под прицелом.", Category.COMBAT);
        this.displayName = "Триггер Бот";
        instance = this;
        hitChance.visibleWhen(() -> attackSetting.isSelected("Hit Chance"));
        smartCrits.visibleWhen(() -> attackSetting.isSelected("Only Critical"));
        maxDamageGrimBypass.visibleWhen(maxDamage::getValue);
    }

    public static NEWTriggerBot getInstance() {
        return instance;
    }

    @Override
    public void onDisable() {
        resetRuntimeState();
        super.onDisable();
    }

    /** Everything that belongs to one fight/session; also used when the bot or world changes. */
    private void resetRuntimeState() {
        target = null;
        yielding = false;
        targetSelector.releaseTarget();
        NEWTriggerSprintCoordinator.INSTANCE.reset();
        MAX_DAMAGE_MANAGER.reset();
        attackPerpetrator.getAttackHandler().resetTriggerTiming();
        attackPerpetrator.getAttackHandler().resetPendingState();
    }

    // Before the shared rotation handler (NORMAL): session reset and timing upkeep must be
    // current when the PRE/POST rotation callbacks run in the same tick.
    @NEWSubscribeEvent(priority = NEWEventPriority.HIGHEST)
    private void onPreTick(NEWTickEvent.NEWPre event) {
        MinecraftClient client = event.getClient();
        if (client == null || client.player == null || client.world == null) {
            targetSelector.releaseTarget();
            target = null;
            attackPerpetrator.getAttackHandler().resetTriggerTiming();
            return;
        }
        // Background bot ticks alternate with foreground ticks every client tick: resetting
        // on every identity flip would wipe attack timing forever. Only a real foreground
        // session switch (player/world change while focused) resets.
        if (!realclient.bots.BotContext.background()
                && (sessionPlayer != client.player || sessionWorld != client.world)) {
            sessionPlayer = client.player;
            sessionWorld = client.world;
            resetRuntimeState();
        }
        if (yieldingNow()) {
            return;
        }
        attackPerpetrator.tick();
        MAX_DAMAGE_MANAGER.onTick();
        NEWTriggerSprintCoordinator.INSTANCE.update(this, client, attackPerpetrator.getAttackHandler());
    }

    @NEWSubscribeEvent
    private void onPacket(NEWPacketEvent event) {
        attackPerpetrator.onPacket(event);
    }

    @NEWSubscribeEvent
    private void onRotationUpdate(NEWRotationUpdateEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            targetSelector.releaseTarget();
            target = null;
            return;
        }
        if (NEWBaritoneMovementHelper.isBaritoneActive(client.player)
                || yieldingNow()) {
            targetSelector.releaseTarget();
            target = null;
            return;
        }

        if (event.getPhase() == NEWEventPhase.PRE) {
            target = updateTarget(client);
            return;
        }
        if (event.getPhase() == NEWEventPhase.POST && target != null) {
            attackPerpetrator.performTriggerAttack(getConfig(client), this);
        }
    }

    /** Drops everything it was about to do when AutoEat needs the hands. */
    private boolean yieldingNow() {
        MinecraftClient client = MinecraftClient.getInstance();
        // isUsingItem covers the gap between AutoEat's tick (ClientTickEvent) and this
        // pre-tick: while eating/using anything, an attack would cancel the use action.
        boolean usingItem = client != null && client.player != null && client.player.isUsingItem();
        boolean now = yieldAutoEat.getValue()
                && (usingItem || realclient.module.impl.player.AutoEat.shouldPauseAutomation());
        if (now && !yielding) {
            targetSelector.releaseTarget();
            target = null;
            NEWTriggerSprintCoordinator.INSTANCE.reset();
            MAX_DAMAGE_MANAGER.reset();
            attackPerpetrator.getAttackHandler().resetTriggerTiming();
            attackPerpetrator.getAttackHandler().resetPendingState();
        }
        yielding = now;
        return now;
    }

    public boolean yieldsToAutoEat() {
        return yieldAutoEat.getValue();
    }

    private LivingEntity updateTarget(MinecraftClient client) {
        NEWTargetFinder.NEWEntityFilter filter = new NEWTargetFinder.NEWEntityFilter(targetType.getValue());
        float range = attackRange.getFloat();
        targetSelector.searchTargets(client.world.getEntities(), range, 360.0F, isAttackSettingSelected("Ignore Walls"), filter::isValid);
        targetSelector.validateTarget(filter::isValid);
        return targetSelector.getCurrentTarget();
    }

    public NEWStrikerConstructor.NEWAttackPerpetratorConfigurable getConfig(MinecraftClient client) {
        float range = attackRange.getFloat();
        Pair<Vec3d, Box> point = pointFinder.computeVector(
                target,
                range,
                NEWAngleConnection.INSTANCE.getRotation(),
                getSmoothMode().randomValue(),
                isAttackSettingSelected("Ignore Walls")
        );
        Vec3d computedPoint = point.getLeft();
        Box hitbox = point.getRight();
        NEWAngle angle = NEWMathAngle.fromVec3d(computedPoint.subtract(client.player.getEyePos()));

        return new NEWStrikerConstructor.NEWAttackPerpetratorConfigurable(
                target,
                angle,
                range,
                attackSetting.getValue(),
                null,
                hitbox,
                isAttackSettingSelected("Only Critical"),
                tpsSync.getValue(),
                false
        );
    }

    public NEWRotateConstructor getSmoothMode() {
        return NEWLinearConstructor.INSTANCE;
    }

    private boolean isAttackSettingSelected(String... names) {
        for (String name : names) {
            if (attackSetting.isSelected(name)) {
                return true;
            }
        }
        return false;
    }

    public boolean shouldPreventSprinting() {
        return isEnabled() && NEWTriggerSprintCoordinator.INSTANCE.shouldSuppressSprint();
    }

    public boolean isLegitSprintResetReady() {
        return NEWTriggerSprintCoordinator.INSTANCE.isAttackReady(this);
    }

    public void finishLegitSprintReset() {
        NEWTriggerSprintCoordinator.INSTANCE.onAttackCompleted();
    }

    public void prepareMaximumDamage() {
        MAX_DAMAGE_MANAGER.onPreAttack(maxDamage.getValue(), maxDamageGrimBypass.getValue());
    }

    public void finishMaximumDamage() {
        MAX_DAMAGE_MANAGER.onPostAttack(maxDamage.getValue(), maxDamageGrimBypass.getValue());
    }

    public static MaxDamageManager getMaxDamageManager() {
        return MAX_DAMAGE_MANAGER;
    }

    public boolean isRandomizeCrit() {
        return false;
    }

    public boolean isSmartCritsEnabled() {
        return isOnlyCrits() && smartCrits.getValue();
    }

    public boolean isOnlyCrits() {
        return isAttackSettingSelected("Only Critical");
    }

    public int getAttackDelayMs() {
        return Math.max(0, attackDelay.getValue().intValue());
    }

    public boolean shouldPassHitChance() {
        return attackPerpetrator.getAttackHandler().shouldPassTriggerHitChance(this);
    }

    public boolean isHitChanceEnabled() {
        return isAttackSettingSelected("Hit Chance");
    }

    public float getHitChancePercent() {
        return hitChance.getFloat();
    }

    public boolean isTpsSyncEnabled() {
        return tpsSync.getValue();
    }

    public long getActivationTimeMs() {
        return 0L;
    }
}
