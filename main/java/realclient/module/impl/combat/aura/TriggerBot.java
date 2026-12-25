package realclient.module.impl.combat.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Pair;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.aura.event.annotation.SubscribeEvent;
import realclient.module.impl.combat.aura.event.impl.PacketEvent;
import realclient.module.impl.combat.aura.event.impl.RotationUpdateEvent;
import realclient.module.impl.combat.aura.event.impl.TickEvent;
import realclient.module.impl.combat.aura.event.types.EventPhase;
import realclient.module.impl.combat.aura.event.types.EventPriority;
import realclient.module.impl.combat.aura.AuraModule;
import realclient.module.api.Category;
import realclient.module.impl.combat.aura.Angle;
import realclient.module.impl.combat.aura.AngleConnection;
import realclient.module.impl.combat.aura.MathAngle;
import realclient.module.impl.combat.aura.attack.StrikerConstructor;
import realclient.module.impl.combat.aura.impl.LinearConstructor;
import realclient.module.impl.combat.aura.impl.RotateConstructor;
import realclient.module.impl.combat.aura.target.MultiPoint;
import realclient.module.impl.combat.aura.target.TargetFinder;
import realclient.module.impl.combat.aura.setting.BooleanSetting;
import realclient.module.impl.combat.aura.setting.MultiModeSetting;
import realclient.module.impl.combat.aura.setting.NumberSetting;
import realclient.module.impl.combat.aura.BaritoneMovementHelper;
import realclient.utils.combat.MaxDamageManager;

public class TriggerBot extends AuraModule {
    private static TriggerBot instance;
    private static final MaxDamageManager MAX_DAMAGE_MANAGER = new MaxDamageManager();

    private final TargetFinder targetSelector = new TargetFinder();
    private final MultiPoint pointFinder = new MultiPoint();
    private final StrikerConstructor attackPerpetrator = new StrikerConstructor();

    public LivingEntity target;

    private final NumberSetting attackRange = register(new NumberSetting("Дистанция удара", "Дистанция удара по цели.", 3.0D, 1.0D, 6.0D, 0.1D));
    private final NumberSetting attackDelay = register(new NumberSetting("Задержка удара", "Минимальная задержка между ударами.", 0.0D, 0.0D, 1000.0D, 10.0D));
    private final MultiModeSetting targetType = register(new MultiModeSetting("Targets", "Фильтр типов целей.", new String[]{"Players", "Friends", "Mobs", "Animals", "Invisible", "Armor Stands"}, "Players", "Mobs", "Animals"));
    private final MultiModeSetting attackSetting = register(new MultiModeSetting("Параметры", "Параметры атаки.", new String[]{"Only Critical", "Break Shield", "Release Shield", "Pause While Using", "Ignore Walls", "Hit Chance"}, "Only Critical", "Break Shield"));
    private final BooleanSetting yieldAutoEat = register(new BooleanSetting("Уступать AutoEat",
            "Пока AutoEat ест или собирается есть, TriggerBot ничего не делает.", true));
    private boolean yielding;
    /** Player/world the timing state was built for; any switch discards it. */
    private Object sessionPlayer;
    private Object sessionWorld;
    private final NumberSetting hitChance = register(new NumberSetting("Шанс удара", "Вероятность атаки цели.", 100.0D, 1.0D, 100.0D, 1.0D));
    private final BooleanSetting smartCrits = register(new BooleanSetting("Smart Crits", "Разрешать умные удары с земли в ожидании крита.", false));
    private final BooleanSetting tpsSync = register(new BooleanSetting("Синхронизация TPS", "Подстраивать момент удара под TPS сервера.", true));
    private final BooleanSetting maxDamage = register(new BooleanSetting(
            "Максимальный урон", "Подменяет предмет во второй руке перед критическим ударом для максимального урона.", false));
    private final BooleanSetting maxDamageGrimBypass = register(new BooleanSetting(
            "Обход Grim", "Возвращает предмет из второй руки на следующем тике.", false));

    public TriggerBot() {
        super("Triggerbot", "Автоматически атакует цель под прицелом.", Category.COMBAT);
        this.displayName = "Триггер Бот";
        instance = this;
        hitChance.visibleWhen(() -> attackSetting.isSelected("Hit Chance"));
        smartCrits.visibleWhen(() -> attackSetting.isSelected("Only Critical"));
        maxDamageGrimBypass.visibleWhen(maxDamage::getValue);
    }

    public static TriggerBot getInstance() {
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
        TriggerSprintCoordinator.INSTANCE.reset();
        MAX_DAMAGE_MANAGER.reset();
        attackPerpetrator.getAttackHandler().resetTriggerTiming();
        attackPerpetrator.getAttackHandler().resetPendingState();
    }

    // Before the shared rotation handler (NORMAL): session reset and timing upkeep must be
    // current when the PRE/POST rotation callbacks run in the same tick.
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    private void onPreTick(TickEvent.Pre event) {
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
        TriggerSprintCoordinator.INSTANCE.update(this, client, attackPerpetrator.getAttackHandler());
    }

    @SubscribeEvent
    private void onPacket(PacketEvent event) {
        attackPerpetrator.onPacket(event);
    }

    @SubscribeEvent
    private void onRotationUpdate(RotationUpdateEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            targetSelector.releaseTarget();
            target = null;
            return;
        }
        if (BaritoneMovementHelper.isBaritoneActive(client.player)
                || yieldingNow()) {
            targetSelector.releaseTarget();
            target = null;
            return;
        }

        if (event.getPhase() == EventPhase.PRE) {
            target = updateTarget(client);
            return;
        }
        if (event.getPhase() == EventPhase.POST && target != null) {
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
            TriggerSprintCoordinator.INSTANCE.reset();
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
        TargetFinder.NEWEntityFilter filter = new TargetFinder.NEWEntityFilter(targetType.getValue());
        float range = attackRange.getFloat();
        targetSelector.searchTargets(client.world.getEntities(), range, 360.0F, isAttackSettingSelected("Ignore Walls"), filter::isValid);
        targetSelector.validateTarget(filter::isValid);
        return targetSelector.getCurrentTarget();
    }

    public StrikerConstructor.NEWAttackPerpetratorConfigurable getConfig(MinecraftClient client) {
        float range = attackRange.getFloat();
        Pair<Vec3d, Box> point = pointFinder.computeVector(
                target,
                range,
                AngleConnection.INSTANCE.getRotation(),
                getSmoothMode().randomValue(),
                isAttackSettingSelected("Ignore Walls")
        );
        Vec3d computedPoint = point.getLeft();
        Box hitbox = point.getRight();
        Angle angle = MathAngle.fromVec3d(computedPoint.subtract(client.player.getEyePos()));

        return new StrikerConstructor.NEWAttackPerpetratorConfigurable(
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

    public RotateConstructor getSmoothMode() {
        return LinearConstructor.INSTANCE;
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
        return isEnabled() && TriggerSprintCoordinator.INSTANCE.shouldSuppressSprint();
    }

    public boolean isLegitSprintResetReady() {
        return TriggerSprintCoordinator.INSTANCE.isAttackReady(this);
    }

    public void finishLegitSprintReset() {
        TriggerSprintCoordinator.INSTANCE.onAttackCompleted();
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
