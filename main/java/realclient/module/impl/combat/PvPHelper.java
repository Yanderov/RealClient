package realclient.module.impl.combat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventPacketPostSend;
import realclient.event.player.EventInput;
import realclient.event.player.EventPostMotion;
import realclient.event.player.EventPreMotion;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.combat.aura.AntiBot;
import realclient.module.impl.combat.aura.AttackAura;
import realclient.module.impl.combat.aura.TriggerBot;
import realclient.module.impl.movement.GuiMove;
import realclient.utils.friends.FriendStorage;
import realclient.utils.silentrot.SilentRotation;

/**
 * Порт PvPHelper из Dimasik (Mojang -> Yarn).
 * SpearBoost / WindPearl / AntiMace / InstaCart / ComboAssist.
 *
 * ОТКЛОНЕНИЯ (API, не логика):
 * - Клавиши: вместо KeyPressEvent опрос BindSettings.isPressed() на EventPreMotion
 *   (фронт — предыдущее состояние), как в PearlCatch.
 * - «Легитный» свап: у нашего GuiMove нет режима свапов — определение isReady()
 *   всегда false, поэтому equip идёт прямым clickSlot (рейджовый путь оригинала).
 *   VisualAdapter/GuiMove-очередь оригинала не портирована (у нас свой holder).
 * - AttackAura pause: AttackAura — AuraModule без публичного pause API; вызовы
 *   update(flag) заменены на no-op (флаг пишется, аура не ставится на паузу).
 * - Ротация AntiMace: SmoothRotationMode/контроллер заменены SilentRotation.use(this)
 *   + setYaw/setPitch на время использования (как PearlCatch), захват — привязка
 *   к этому модулю; isRotationModeValid(6,20) -> всегда true при пройденной проверке.
 * - ServerMove пакет: PlayerMoveC2SPacket.PositionAndOnGround(x,y,z,onGround,horizontalCollision),
 *   сентинел-координаты getX(default) нет — берём сохран tyre позицию (поведение то же:
 *   пакет несёт серверную позицию игрока).
 * - ClientFeatureService.count (пинг в тиках) -> mc.player.age заменяет нечего:
 *   значение 0 тиков задержки (count/50 clamp) заменено прямым 0.
 * - Firework attached: элитровая ракета определяется по shooter == цель (поле FireworkRocketEntity.shooter).
 * - getKnownMovement/getPositionCodec/interpolation -> velocity / lastPos..pos / yaw,pitch
 *   (интерполяция рендера у OtherClientPlayerEntity отсутствует отдельно).
 * - Entity.collideBoundingBox -> Entity.adjustMovementForCollisions (та же семантика).
 * - AutoTrapState.isBoxValid -> встроенный Predicate (cobweb-в-коробке).
 * - ComboAssist isReady(): AttackAura/TriggerBot enable через manager.get(...).enable.
 */
@IModule(name = "PvPHelper", description = "AntiMace, SpearBoost, InstaCart, WindPearl и ComboAssist", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public class PvPHelper extends Module {
    private final Set<Item> items = Set.of(
            Items.WOODEN_SPEAR, Items.STONE_SPEAR, Items.COPPER_SPEAR, Items.IRON_SPEAR, Items.GOLDEN_SPEAR, Items.DIAMOND_SPEAR, Items.NETHERITE_SPEAR
    );
    private final BindSettings spearBoost = new BindSettings("SpearBoost", -1);
    private final BooleanSetting spearelytra = (BooleanSetting) new BooleanSetting("SpearElytra", false)
            .hidden(() -> spearBoost.key == -1);
    private final BooleanSetting instaCart = new BooleanSetting("InstaCart", false);
    private final BindSettings windPearl = new BindSettings("WindPearl", -1);
    private final BindSettings antiMace = new BindSettings("AntiMace", -1);
    private final SliderSetting antimaceRange = (SliderSetting) new SliderSetting("AntiMace дальность", 48.0, 4.0, 64.0, 1.0)
            .hidden(() -> antiMace.key == -1);
    private final BooleanSetting comboAssist = new BooleanSetting("ComboAssist", false);
    private final BooleanSetting raytracing = (BooleanSetting) new BooleanSetting("RayTracing", true)
            .hidden(() -> !comboAssist.get());
    private final BooleanSetting selfprotect = (BooleanSetting) new BooleanSetting("SelfProtect", false)
            .hidden(() -> !comboAssist.get());
    private final BooleanSetting farstop = (BooleanSetting) new BooleanSetting("FarStop", false)
            .hidden(() -> !comboAssist.get());

    private final SpearState state = new SpearState();
    private final WindEntry entry = new WindEntry();
    private final AntiMaceState renderState = new AntiMaceState();
    private final TargetCandidate targetCandidate = new TargetCandidate();
    private final ComboLayer drawLayer = new ComboLayer();

    private boolean spearWasDown;
    private boolean windWasDown;
    private boolean antiWasDown;

    public PvPHelper() {
        addSettings(spearBoost, spearelytra, instaCart, windPearl, antiMace, antimaceRange, comboAssist, raytracing, selfprotect, farstop);
        // Эталоны видимости у оригинала инвертированы (computeSliderSetting прячет,
        // когда условие истинно); наши hidden() уже инвертированы выше.
    }

    private int selectSet(Set<Item> set) {
        if (mc.player == null) return -1;
        for (int i = 0; i < 9; i++) {
            if (set.contains(mc.player.getInventory().getStack(i).getItem())) return i;
        }
        return -1;
    }

    private int calculate() {
        return selectSet(items);
    }

    private int select() {
        return mc.player.getInventory().getSelectedSlot();
    }

    private void select(int slot) {
        if (isVisible() && slot >= 0 && slot <= 8) {
            mc.player.getInventory().setSelectedSlot(slot);
            if (mc.getNetworkHandler() != null) {
                mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(slot));
            }
        }
    }

    private int selectItem(Item item) {
        if (mc.player == null) return -1;
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getStack(i).isOf(item)) return i;
        }
        return -1;
    }

    private boolean isVisible() {
        return mc.player != null && mc.world != null && mc.interactionManager != null;
    }

    private boolean isValid() {
        return state.isValid() || entry.isVisible() || renderState.isValid();
    }

    /** GuiMove «Легитный» режим свапов: у нашего GuiMove такого режима нет — всегда рейджовый путь. */
    private boolean isReady() {
        return false;
    }

    private void updateAuraPause(boolean flag) {
        // AttackAura не имеет публичной паузы — см. ОТКЛОНЕНИЯ в javadoc.
    }

    private void refresh(int count) {
        if (isInventorySlot(count)) {
            handleCount(measure(count), 6);
        } else {
            processSwap(count);
        }
    }

    private void processSwap(int count) {
        handleCount(8, count);
        handleCount(8, 6);
        handleCount(8, count);
    }

    private boolean isCountValid(int count) {
        if (count < 0 || !isVisible()) return false;
        if (isReady()) {
            return computeSeverity(count);
        }
        refresh(count);
        return true;
    }

    private boolean computeSeverity(int count) {
        // VisualAdapter оригинала блокируется GuiMove-очередью; у нас её нет — свап выполняется сразу.
        if (isInventorySlot(count)) {
            handleCount(measure(count), 6);
        } else {
            processSwap(count);
        }
        return true;
    }

    private static boolean isInventorySlot(int index) {
        return index >= 36 && index <= 44;
    }

    private static int measure(int index) {
        return index >= 36 ? index - 36 : index;
    }

    /** Аналог InventoryUtil.handleCount(hotbarButton, screenSlot): SWAP клик в инвентарь-меню. */
    private void handleCount(int hotbarButton, int screenSlot) {
        if (mc.player != null && mc.interactionManager != null && mc.player.isAlive()
                && mc.player.playerScreenHandler == mc.player.currentScreenHandler
                && mc.player.playerScreenHandler.getCursorStack().isEmpty()
                && (hotbarButton == 40 || hotbarButton >= 0 && hotbarButton <= 8)
                && screenSlot >= 0 && screenSlot < mc.player.playerScreenHandler.slots.size()) {
            mc.interactionManager.clickSlot(0, screenSlot, hotbarButton, SlotActionType.SWAP, mc.player);
        }
    }

    private void refresh() {
        if (isVisible()) {
            mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
            mc.player.swingHand(Hand.MAIN_HAND);
        }
    }

    private void send() {
        if (isVisible() && !mc.player.isOnGround() && mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) {
            mc.player.startGliding();
            ClientPlayNetworkHandler connection = mc.getNetworkHandler();
            if (connection != null) {
                connection.sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.START_FALL_FLYING));
            }
        }
    }

    /** Лучший (по тиру) нагрудник в инвентаре, экранный слот (InventoryTrackerEntry.measure). */
    private int measureChestplate() {
        int count = -1;
        int index = -1;
        for (int i = 0; i < mc.player.getInventory().size(); i++) {
            var stack = mc.player.getInventory().getStack(i);
            if (!stack.isEmpty() && !stack.isOf(Items.ELYTRA)) {
                int size = chestplateTier(stack);
                if (size > index) {
                    index = size;
                    count = i;
                }
            }
        }
        return count >= 0 && count < 9 ? count + 36 : count;
    }

    private static int chestplateTier(net.minecraft.item.ItemStack stack) {
        if (stack.isOf(Items.NETHERITE_CHESTPLATE)) return 5;
        if (stack.isOf(Items.DIAMOND_CHESTPLATE)) return 4;
        if (stack.isOf(Items.IRON_CHESTPLATE)) return 3;
        if (stack.isOf(Items.CHAINMAIL_CHESTPLATE)) return 2;
        if (stack.isOf(Items.GOLDEN_CHESTPLATE)) return 1;
        return stack.isOf(Items.LEATHER_CHESTPLATE) ? 0 : -1;
    }

    /** InventoryUtil.selectItem: экранный слот предмета (хотбар +36). */
    private int selectItemSlot(Item item) {
        int index = -1;
        if (mc.player != null) {
            for (int i = 0; i < 36; i++) {
                if (mc.player.getInventory().getStack(i).getItem() == item) {
                    index = i;
                    break;
                }
            }
        }
        if (index != -1 && index < 9) index += 36;
        return index;
    }

    @Override
    public void onEnable() {
        super.onEnable();
    }

    @Override
    public void onDisable() {
        state.update(true);
        entry.tick(true);
        renderState.update();
        targetCandidate.clear();
        drawLayer.handle();
        updateAuraPause(false);
        super.onDisable();
    }

    @EventInit
    public void onPreMotion(EventPreMotion event) {
        drawLayer.refresh();
        if (mc.currentScreen == null && mc.player != null) {
            boolean spear = spearBoost.isPressed();
            if (spear && !spearWasDown) state.execute();
            spearWasDown = spear;
            boolean wind = windPearl.isPressed();
            if (wind && !windWasDown) entry.refresh();
            windWasDown = wind;
            boolean anti = antiMace.isPressed();
            if (anti && !antiWasDown) renderState.execute();
            antiWasDown = anti;
        }
    }

    @EventInit
    public void onUpdate(realclient.event.impl.EventUpdate event) {
        renderState.refresh();
        drawLayer.dispatch();
        state.refresh();
        entry.tick();
        targetCandidate.update();
    }

    @EventInit
    public void onInput(EventInput event) {
        drawLayer.processMovementInputEvent(event);
    }

    @EventInit
    public void onPostMotion(EventPostMotion event) {
        renderState.handlePost();
    }

    @EventInit
    public void onPostPacketSend(EventPacketPostSend event) {
        renderState.onPostPacketSend(event.getPacket());
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (event.isReceive() && !event.isCancelled()
                && event.getPacket() instanceof PlayerPositionLookS2CPacket) {
            renderState.active = true;
        }
    }

    // ==================== AntiMace ====================

    private final class AntiMaceState {
        private final PlayerTracker tracker = new PlayerTracker();
        private final SelfState self = new SelfState();
        private final VolleySolver solver = new VolleySolver();
        private PlayerEntity player;
        private Object localPlayer;
        private Object level;
        private boolean enabled;
        private int count;
        private int total = -1;
        private volatile boolean active;

        private void refresh() {
            if (isVisible() && antiMace.key != -1) {
                if (!enabled || mc.currentScreen == null && mc.player.age - count <= 4) {
                    if (total >= 0 && mc.player.age >= total) {
                        total = -1;
                    }
                    apply();
                } else {
                    update();
                }
            } else {
                update();
            }
        }

        private Hand selectInteractionHand() {
            if (mc.player.getOffHandStack().isOf(Items.WIND_CHARGE)
                    && !mc.player.getItemCooldownManager().isCoolingDown(mc.player.getOffHandStack())) {
                return Hand.OFF_HAND;
            }
            int index = selectItem(Items.WIND_CHARGE);
            return index != -1 && !mc.player.getItemCooldownManager().isCoolingDown(mc.player.getInventory().getStack(index))
                    ? Hand.MAIN_HAND : null;
        }

        private void update() {
            enabled = false;
            total = -1;
            player = null;
            localPlayer = null;
            level = null;
            tracker.update();
        }

        private void apply() {
            tick();
            PlayerEntity otherPlayer = null;
            double value = (double) antimaceRange.get() * (double) antimaceRange.get();
            for (PlayerEntity nextPlayer : mc.world.getPlayers()) {
                if (isPlayerValid(nextPlayer)) {
                    double delta = mc.player.squaredDistanceTo(nextPlayer);
                    if (delta < value || delta == value && (otherPlayer == null || nextPlayer.getId() < otherPlayer.getId())) {
                        otherPlayer = nextPlayer;
                        value = delta;
                    }
                }
            }
            if (otherPlayer != player) {
                tracker.update();
            }
            player = otherPlayer;
            if (player != null) {
                calculateBlockTarget();
            }
        }

        private boolean isValid() {
            return enabled || total >= 0;
        }

        private void tick() {
            if (active) {
                update();
                active = false;
            }
            if (level != mc.world || localPlayer != mc.player) {
                update();
                level = mc.world;
                localPlayer = mc.player;
                self.processVec(new Vec3d(mc.player.getX(), mc.player.getY(), mc.player.getZ()), mc.player.isOnGround());
            }
        }

        private double calculateVec(Vec3d from, Vec3d to) {
            BlockHitResult hit = mc.world.raycast(new RaycastContext(from, to,
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
            double value = hit.getType() == HitResult.Type.MISS ? Double.POSITIVE_INFINITY : from.distanceTo(hit.getPos());
            Box search = new Box(from.x, from.y, from.z, to.x, to.y, to.z).expand(1.0);
            for (Entity entity : mc.world.getOtherEntities(mc.player, search)) {
                if (entity != player && entity.canHit() && !entity.isSpectator()
                        && !(entity instanceof net.minecraft.entity.projectile.WindChargeEntity)
                        && !(entity instanceof EndCrystalEntity)) {
                    Box box = entity.getBoundingBox().expand(0.3);
                    if (box.contains(from)) return 0.0;
                    Optional<Vec3d> opt = box.raycast(from, to);
                    if (opt.isPresent()) {
                        value = Math.min(value, from.distanceTo(opt.get()));
                    }
                }
            }
            return value;
        }

        private void onPostPacketSend(net.minecraft.network.packet.Packet<?> packet) {
            if (isVisible() && antiMace.key != -1) {
                tick();
                if (packet instanceof PlayerMoveC2SPacket.PositionAndOnGround move) {
                    Vec3d pos = self.resolve().position();
                    self.handleVec(new Vec3d(move.getX(mc.player.getX()), move.getY(mc.player.getY()), move.getZ(mc.player.getZ())), move.isOnGround());
                } else if (packet instanceof PlayerMoveC2SPacket.LookAndOnGround || packet instanceof PlayerMoveC2SPacket.OnGroundOnly) {
                    self.update();
                }
            }
        }

        private PlayerTracker.BlockTarget calculateBlockTarget() {
            Vec3d vec = new Vec3d(player.lastX, player.lastY, player.lastZ);
            if (vec.squaredDistanceTo(player.getEntityPos()) > 256.0) {
                vec = player.getEntityPos();
            }
            return tracker.resolveBlockTarget(player.getId(), mc.player.age, vec, player.getVelocity(), player.getYaw(), player.getPitch());
        }

        private void handlePost() {
            if (!enabled) return;
            if (isVisible()
                    && level == mc.world
                    && localPlayer == mc.player
                    && mc.getNetworkHandler() != null
                    && !active
                    && !mc.player.hasVehicle()
                    && mc.currentScreen == null
                    && !mc.player.isSpectator()
                    && !mc.player.isUsingItem()) {
                apply();
                Hand hand = selectInteractionHand();
                if (player != null && hand != null) {
                    PlayerTracker.BlockTarget blockTarget = calculateBlockTarget();
                    double value = blockTarget.age();
                    StatusEffectInstance levitation = player.getStatusEffect(StatusEffects.LEVITATION);
                    final PlayerEntity targetPlayer = player;
                    boolean boosted = targetPlayer.isGliding()
                            && mc.world.getEntitiesByClass(FireworkRocketEntity.class,
                                    targetPlayer.getBoundingBox().expand(4.0), Entity::isAlive)
                            .stream().anyMatch(r -> r.shooter == targetPlayer);
                    AimbotState.Rotation rotation = new AimbotState.Rotation(
                            targetPlayer.isOnGround(),
                            targetPlayer.isGliding(),
                            targetPlayer.getAbilities().flying,
                            targetPlayer.isTouchingWater() || targetPlayer.isInLava(),
                            targetPlayer.isClimbing(),
                            targetPlayer.hasStatusEffect(StatusEffects.SLOW_FALLING),
                            levitation == null ? -1 : levitation.getAmplifier(),
                            boosted,
                            targetPlayer.hasNoGravity() ? 0.0 : 0.08,
                            0.91F,
                            0.98F,
                            0.6,
                            targetPlayer.getYaw(),
                            targetPlayer.getPitch());
                    Box box = targetPlayer.getBoundingBox().offset(blockTarget.position().subtract(targetPlayer.getEntityPos()));
                    List<Box> list = AimbotState.resolveItems(
                            box, blockTarget, rotation,
                            40 + (int) Math.ceil(value) + 1,
                            (otherBox, vec) -> Entity.adjustMovementForCollisions(targetPlayer, vec, otherBox, mc.world, List.of()),
                            PvPHelper::isCobwebBox);
                    SelfState.BlockTarget otherBlockTarget = self.resolve();
                    Vec3d otherVec = otherBlockTarget.inherited();
                    Vec3d nextVec = otherBlockTarget.position().add(0.0, mc.player.getStandingEyeHeight(), 0.0);
                    VolleySolver.Rotation otherRotation = solver.computeRotation(nextVec, otherVec, list, value, this::calculateVec);
                    if (otherRotation == null) {
                        update();
                    } else {
                        int index = select();
                        float yaw = mc.player.getYaw();
                        float pitch = mc.player.getPitch();
                        SilentRotation.use(PvPHelper.this);
                        SilentRotation.setRotation(otherRotation.yaw(), otherRotation.pitch());
                        try {
                            if (hand == Hand.MAIN_HAND) {
                                select(selectItem(Items.WIND_CHARGE));
                            }
                            mc.player.setYaw(otherRotation.yaw());
                            mc.player.setPitch(otherRotation.pitch());
                            if (mc.interactionManager.interactItem(mc.player, hand).isAccepted()) {
                                mc.player.swingHand(hand);
                            }
                        } finally {
                            mc.player.setYaw(yaw);
                            mc.player.setPitch(pitch);
                            select(index);
                            enabled = false;
                            total = mc.player.age + 2;
                        }
                    }
                } else {
                    update();
                }
            } else {
                update();
            }
        }

        private boolean isPlayerValid(PlayerEntity otherPlayer) {
            return otherPlayer != mc.player
                    && otherPlayer.isAlive()
                    && !otherPlayer.isRemoved()
                    && !otherPlayer.isSpectator()
                    && otherPlayer.getEntityWorld() == mc.world
                    && drawLayer.isPlayerValid(mc.player, otherPlayer);
        }

        private void execute() {
            if (isVisible()
                    && mc.getNetworkHandler() != null
                    && !PvPHelper.this.isValid()
                    && !mc.player.isSpectator()
                    && !mc.player.isUsingItem()) {
                apply();
                if (player != null && selectInteractionHand() != null) {
                    SilentRotation.use(PvPHelper.this);
                    SilentRotation.setRotation(mc.player.getYaw(), mc.player.getPitch());
                    enabled = true;
                    count = mc.player.age;
                }
            }
        }
    }

    private static boolean isCobwebBox(Box box) {
        if (mc.world == null) return false;
        BlockPos min = BlockPos.ofFloored(box.minX + 1.0E-5, box.minY + 1.0E-5, box.minZ + 1.0E-5);
        BlockPos max = BlockPos.ofFloored(box.maxX - 1.0E-5, box.maxY - 1.0E-5, box.maxZ - 1.0E-5);
        for (BlockPos pos : BlockPos.iterate(min, max)) {
            if (mc.world.getBlockState(pos).isOf(Blocks.COBWEB)) return true;
        }
        return false;
    }

    /** PvPHelperState: позиция/движение локального игрока по серверным пакетам. */
    private static final class SelfState {
        private Vec3d vec = Vec3d.ZERO;
        private Vec3d vec3 = Vec3d.ZERO;
        private boolean enabled;
        private boolean active;

        private void processVec(Vec3d otherVec, boolean flag) {
            this.vec = otherVec;
            this.enabled = flag;
            this.vec3 = Vec3d.ZERO;
            this.active = false;
        }

        private void handleVec(Vec3d otherVec, boolean flag) {
            this.vec3 = otherVec.subtract(vec);
            this.vec = otherVec;
            this.enabled = flag;
            this.active = true;
        }

        private BlockTarget resolve() {
            return new BlockTarget(vec, vec3, enabled);
        }

        private void update() {
            if (!active) {
                vec3 = Vec3d.ZERO;
            }
            active = false;
        }

        private record BlockTarget(Vec3d position, Vec3d movement, boolean onGround) {
            private Vec3d inherited() {
                return new Vec3d(movement.x, onGround ? 0.0 : movement.y, movement.z);
            }
        }
    }

    /** PvPHelperEntry: баллистический решатель (скорость ветра 1.5, до 40 тиков). */
    private static final class VolleySolver {
        private static final double AMOUNT = 1.5;
        private static final int COUNT = 40;

        @FunctionalInterface
        private interface Callback {
            double calculateVec(Vec3d vec, Vec3d otherVec);
        }

        private record Rotation(float yaw, float pitch, double flightTicks) {
            private Vec3d direction() {
                return Vec3d.fromPolar(pitch, yaw).normalize();
            }
        }

        private boolean isVecValid(Vec3d vec, Vec3d otherVec, List<Box> boxList, double value, double delta, Callback callback) {
            double alpha = 0.0;
            while (alpha < delta) {
                double scale = Math.min(delta, Math.floor(value + alpha + 1.0E-8) + 1.0 - value);
                if (scale <= alpha) return false;
                Vec3d nextVec = vec.add(otherVec.multiply(alpha));
                Vec3d prevVec = vec.add(otherVec.multiply(scale));
                Box box = AimbotState.interpolateList(boxList, value + alpha);
                Box otherBox = AimbotState.interpolateList(boxList, value + scale);
                Vec3d curVec = prevVec.subtract(otherBox.getCenter().subtract(box.getCenter()));
                Optional<Vec3d> opt = box.raycast(nextVec, curVec);
                if (box.contains(nextVec)) return true;
                if (opt.isPresent()) {
                    double offset = nextVec.distanceTo(curVec);
                    double factor = offset < 1.0E-9 ? 0.0 : nextVec.distanceTo(opt.get()) / offset;
                    Vec3d tmpVec = nextVec.lerp(prevVec, factor);
                    return callback.calculateVec(nextVec, tmpVec) + 1.0E-6 >= nextVec.distanceTo(tmpVec);
                }
                if (callback.calculateVec(nextVec, prevVec) + 1.0E-6 < nextVec.distanceTo(prevVec)) {
                    return false;
                }
                alpha = scale;
            }
            return false;
        }

        private static double[] resolveResult(double value, double delta, double alpha) {
            if (Math.abs(value) < 1.0E-10) {
                return Math.abs(delta) < 1.0E-10 ? new double[0] : new double[]{-alpha / delta};
            }
            double scale = delta * delta - 4.0 * value * alpha;
            if (scale < 0.0) return new double[0];
            double offset = -0.5 * (delta + Math.copySign(Math.sqrt(scale), delta));
            return Math.abs(offset) < 1.0E-12 ? new double[]{-delta / (2.0 * value)} : new double[]{offset / value, alpha / offset};
        }

        private static Vec3d resolveVec(Box box, double value) {
            return new Vec3d((box.minX + box.maxX) * 0.5, box.minY + box.getLengthY() * value, (box.minZ + box.maxZ) * 0.5);
        }

        private Rotation computeRotation(Vec3d vec, Vec3d otherVec, List<Box> boxList, double value, Callback callback) {
            if (!Double.isFinite(vec.lengthSquared()) || !Double.isFinite(otherVec.lengthSquared())
                    || !Double.isFinite(value) || value < 0.0 || boxList.size() < 2) {
                return null;
            }
            double delta = Math.min(40.0, boxList.size() - 1 - value);
            Rotation rotation = null;
            for (double alpha : new double[]{0.5, 0.72, 0.28}) {
                double scale = 0.0;
                while (scale < delta) {
                    double offset = Math.min(delta, Math.floor(value + scale + 1.0E-8) + 1.0 - value);
                    if (offset <= scale) break;
                    Vec3d nextVec = resolveVec(AimbotState.interpolateList(boxList, value + scale), alpha);
                    Vec3d prevVec = resolveVec(AimbotState.interpolateList(boxList, value + offset), alpha)
                            .subtract(nextVec).multiply(1.0 / (offset - scale));
                    Vec3d curVec = nextVec.subtract(prevVec.multiply(scale)).subtract(vec);
                    Vec3d tmpVec = prevVec.subtract(otherVec);
                    double factor = tmpVec.lengthSquared() - 2.25;
                    double ratio = 2.0 * curVec.dotProduct(tmpVec);
                    double dist = curVec.lengthSquared();
                    for (double coord : resolveResult(factor, ratio, dist)) {
                        if (Double.isFinite(coord) && coord > 1.0E-6 && coord >= scale - 1.0E-7 && coord <= offset + 1.0E-7
                                && (rotation == null || coord < rotation.flightTicks())) {
                            Vec3d altVec = resolveVec(AimbotState.interpolateList(boxList, value + coord), alpha);
                            Vec3d subVec = altVec.subtract(vec).multiply(1.0 / coord).subtract(otherVec);
                            if (Math.abs(subVec.length() - 1.5) <= 1.0E-5) {
                                float amount = (float) Math.toDegrees(Math.atan2(-subVec.x, subVec.z));
                                float weight = (float) (-Math.toDegrees(Math.atan2(subVec.y, subVec.horizontalLength())));
                                Rotation otherRotation = new Rotation(amount, weight, coord);
                                if (isVecValid(vec, otherRotation.direction().multiply(1.5).add(otherVec), boxList, value, coord, callback)) {
                                    rotation = otherRotation;
                                }
                            }
                        }
                    }
                    scale = offset;
                }
                if (rotation != null) return rotation;
            }
            return null;
        }
    }

    // ==================== ComboAssist ====================

    private final class ComboLayer {
        private UUID uuid;
        private UUID currentUuid;
        private long timestamp;
        private long elapsedMs;
        private long lastTickMs;
        private int count;
        private float value;
        private boolean enabled;
        private boolean active;
        private long startTimeMs;
        private Vec3d vec;
        private Vec3d vec3;

        private boolean isReady() {
            AttackAura aura = (realclient.RealClient.get == null || realclient.RealClient.get.manager == null ? null : realclient.RealClient.get.manager.get(AttackAura.class));
            TriggerBot trigger = TriggerBot.getInstance();
            return (aura != null && aura.enable) || (trigger != null && trigger.isEnabled());
        }

        private boolean isValidPlayer(PlayerEntity otherPlayer) {
            if (otherPlayer == null || otherPlayer == mc.player || !otherPlayer.isAlive() || otherPlayer.isRemoved()) {
                return false;
            }
            boolean isBot = AntiBot.isBotEntity(otherPlayer);
            if (isBot) return false;
            if (!FriendStorage.isFriend(otherPlayer.getName().getString())) return true;
            NoFriendDamage noFriend = (realclient.RealClient.get == null || realclient.RealClient.get.manager == null ? null : realclient.RealClient.get.manager.get(NoFriendDamage.class));
            return noFriend != null && !noFriend.enable;
        }

        private PlayerEntity findPlayer() {
            PlayerEntity otherPlayer = resolvePlayer();
            return isValidPlayer(otherPlayer) && isPlayerValid(mc.player, otherPlayer, 6.0) ? otherPlayer : null;
        }

        private PlayerEntity resolvePlayer() {
            if (mc.crosshairTarget instanceof EntityHitResult hit) {
                return hit.getEntity() instanceof PlayerEntity player ? player : null;
            }
            return null;
        }

        private PlayerEntity resolvePlayer(PlayerEntity self) {
            PlayerEntity otherPlayer = resolvePlayer();
            if (!isPlayerValid(self, otherPlayer)) return null;
            double delta = calculatePlayer(self);
            if (!isPlayerValid(self, otherPlayer, delta)) return null;
            if (!raytracing.get()) return otherPlayer;
            PlayerEntity nextPlayer = calculate(delta);
            return nextPlayer != null && nextPlayer.getUuid().equals(otherPlayer.getUuid()) ? otherPlayer : null;
        }

        private PlayerEntity calculate(double delta) {
            if (mc.world == null || delta <= 0.0) return null;
            Vec3d eye = mc.player.getEyePos();
            Vec3d look = mc.player.getRotationVec(1.0F);
            Vec3d end = eye.add(look.multiply(delta));
            BlockHitResult hit = mc.world.raycast(new RaycastContext(eye, end,
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
            Box box = mc.player.getBoundingBox().stretch(look.multiply(delta)).expand(1.0, 1.0, 1.0);
            EntityHitResult otherHit = ProjectileUtil.getEntityCollision(mc.world, mc.player, eye, end, box,
                    e -> e instanceof PlayerEntity p && isPlayerValid(mc.player, p), (float) (delta * delta));
            if (otherHit == null) return null;
            if (hit.getType() != HitResult.Type.MISS) {
                double alpha = eye.squaredDistanceTo(otherHit.getPos());
                double scale = eye.squaredDistanceTo(hit.getPos());
                if (scale < alpha) return null;
            }
            return otherHit.getEntity() instanceof PlayerEntity p ? p : null;
        }

        private double calculatePlayer(PlayerEntity player) {
            return player.getEntityInteractionRange();
        }

        private boolean isPlayerValid(PlayerEntity player, PlayerEntity otherPlayer) {
            return isPlayerValid(player, otherPlayer, player.getEntityInteractionRange());
        }

        private boolean isPlayerValid(PlayerEntity player, PlayerEntity otherPlayer, double delta) {
            return otherPlayer != null && interpolateVec(player.getEyePos(), otherPlayer.getBoundingBox()) <= delta + 1.0E-4;
        }

        private double interpolateVec(Vec3d pos, Box box) {
            double x = MathHelper.clamp(pos.x, box.minX, box.maxX);
            double y = MathHelper.clamp(pos.y, box.minY, box.maxY);
            double z = MathHelper.clamp(pos.z, box.minZ, box.maxZ);
            return pos.distanceTo(new Vec3d(x, y, z));
        }

        private boolean isKeyMappingValid(net.minecraft.client.option.KeyBinding keyBinding) {
            // InputConstants.isKeyDown(window, key) из оригинала: физическое состояние клавиши,
            // а не setPressed-override, чтобы выполненный execute() не зацикливал restore.
            try {
                var bound = ((realclient.mixin.KeyBindingAccessor) (Object) keyBinding).realclient$getBoundKey();
                if (bound == null) return false;
                return InputUtil.isKeyPressed(mc.getWindow(), bound.getCode());
            } catch (Throwable ignored) {
                return keyBinding.isPressed();
            }
        }

        private boolean isValidPlayerSelf() {
            return mc.player.getAttackCooldownProgress(1.0F) >= 1.0F;
        }

        private boolean isValidPlayerChecks(PlayerEntity self) {
            if (isValid(System.currentTimeMillis())) return false;
            if (matchesPlayer(self, System.currentTimeMillis())) return false;
            PlayerEntity otherPlayer = findPlayer();
            if (farstop.get() && isValidPlayer(otherPlayer) && acceptsPlayer(self, otherPlayer)) return false;
            if (!isKeyMappingValid(mc.options.forwardKey) || isKeyMappingValid(mc.options.backKey)) return false;
            if (self.isSneaking() || self.isUsingItem()) return false;
            if (self.isTouchingWater() || self.isClimbing() || self.isSwimming()) return false;
            return !self.isGliding() && !self.hasVehicle() && !self.horizontalCollision
                    ? self.getAbilities().creativeMode || self.getHungerManager().getFoodLevel() > 6
                    : false;
        }

        private boolean isValidPlayer(PlayerEntity self, PlayerEntity otherPlayer) {
            return currentUuid != null && otherPlayer != null && currentUuid.equals(otherPlayer.getUuid())
                    ? self.age >= count : false;
        }

        private boolean checkPlayer(PlayerEntity self, long time) {
            if (timestamp <= time && lastTickMs <= time && currentUuid != null) {
                return Math.abs(MathHelper.wrapDegrees(self.getYaw() - value)) > 10.0F ? false : isValidPlayer(self);
            }
            return false;
        }

        private boolean matchesPlayer(PlayerEntity self, long time) {
            if (startTimeMs <= time || self == null || vec == null || vec3 == null) {
                tickSelfProtect();
                return false;
            }
            if (!self.horizontalCollision && !self.isTouchingWater() && !self.isClimbing() && !self.isSwimming() && !self.hasVehicle()) {
                Vec3d delta = self.getEntityPos().subtract(vec);
                double along = delta.x * vec3.x + delta.z * vec3.z;
                if (along >= 1.0) {
                    tickSelfProtect();
                    return false;
                }
                return true;
            }
            tickSelfProtect();
            return false;
        }

        private void tickSelfProtect() {
            startTimeMs = 0L;
            vec = null;
            vec3 = null;
        }

        private boolean isValid(long time) {
            if (elapsedMs <= time) {
                elapsedMs = 0L;
                return false;
            }
            return true;
        }

        private boolean isTimeValid(long time) {
            if (timestamp <= time) {
                timestamp = 0L;
                uuid = null;
                if (lastTickMs <= time) {
                    lastTickMs = 0L;
                }
            }
            return timestamp > time || lastTickMs > time;
        }

        private boolean canHandlePlayer(PlayerEntity self, long time) {
            if (farstop.get() && timestamp <= time && lastTickMs <= time) {
                PlayerEntity otherPlayer = findPlayer();
                return isValidPlayer(otherPlayer) && acceptsPlayer(self, otherPlayer);
            }
            return false;
        }

        private boolean acceptsPlayer(PlayerEntity self, PlayerEntity otherPlayer) {
            if (otherPlayer == null) return false;
            double delta = calculatePlayer(self);
            double alpha = calculatePlayer(otherPlayer);
            Vec3d otherVec = resolveVec(self.getVelocity());
            Vec3d nextVec = resolveVec(otherPlayer.getVelocity());
            Vec3d prevVec = self.getEntityPos().subtract(otherPlayer.getEntityPos());
            double scale = calculateVec(otherVec, nextVec, prevVec);
            double offset = 0.05 + Math.min(0.4, scale * 2.5);
            double factor = interpolateVec(self.getEyePos(), otherPlayer.getBoundingBox());
            double ratio = interpolateVec(otherPlayer.getEyePos(), self.getBoundingBox());
            Vec3d curVec = self.getEyePos().add(otherVec.multiply(2.5));
            Box box = self.getBoundingBox().offset(otherVec.multiply(2.5));
            Vec3d tmpVec = otherPlayer.getEyePos().add(nextVec.multiply(2.5));
            Box otherBox = otherPlayer.getBoundingBox().offset(nextVec.multiply(2.5));
            double dist = interpolateVec(curVec, otherBox);
            double coord = interpolateVec(tmpVec, box);
            if (factor > delta) {
                return false;
            } else if (coord <= alpha + offset) {
                return true;
            } else if (ratio <= alpha + 0.05) {
                return true;
            } else {
                return dist >= delta - 0.12 || factor >= delta - Math.max(0.12, 0.08 + offset * 0.5);
            }
        }

        private double calculateVec(Vec3d selfVel, Vec3d otherVel, Vec3d deltaPos) {
            Vec3d cur = new Vec3d(otherVel.x, 0.0, otherVel.z);
            double lenSq = cur.lengthSquared();
            if (lenSq < 1.0E-6) return 0.0;
            Vec3d tmp = cur.normalize();
            Vec3d alt = deltaPos;
            return Math.max(0.0, alt.dotProduct(tmp));
        }

        private Vec3d resolveVec(Vec3d otherVec) {
            return new Vec3d(otherVec.x, 0.0, otherVec.z);
        }

        private void processPlayer(PlayerEntity self, long time) {
            float delta = self.getYaw() * (float) (Math.PI / 180.0);
            vec3 = new Vec3d(MathHelper.sin(delta), 0.0, -MathHelper.cos(delta)).normalize();
            vec = self.getEntityPos();
            startTimeMs = time + 400L;
        }

        private void handlePlayer(PlayerEntity self) {
            if (isValidPlayerSelf()) {
                mc.options.sprintKey.setPressed(true);
                active = true;
                // Оригинал опирался на то, что execute() сбросит клавишу в начале
                // следующего PlayerTickEventImpl; здесь — тот же сброс на EventPreMotion.
            }
        }

        private void handlePlayer(PlayerEntity self, PlayerEntity otherPlayer) {
            if (currentUuid == null || !currentUuid.equals(otherPlayer.getUuid())) {
                currentUuid = otherPlayer.getUuid();
                count = self.age + 1;
                value = self.getYaw();
            }
            handlePlayer(self);
        }

        private void handlePlayer(PlayerEntity self, PlayerEntity otherPlayer, long time, boolean flag) {
            apply();
            if (flag) {
                handlePlayer(self);
            } else {
                execute();
            }
            ((realclient.mixin.aura.MinecraftClientInvoker) (Object) mc).crit$invokeDoAttack();
            uuid = otherPlayer.getUuid();
            timestamp = time + 500L;
            if (selfprotect.get()) {
                processPlayer(self, time);
                lastTickMs = 0L;
                elapsedMs = 0L;
            } else {
                lastTickMs = time + 200L;
                elapsedMs = lastTickMs;
            }
            enabled = flag;
        }

        private void execute() {
            if (active) {
                if (mc.options != null) {
                    mc.options.sprintKey.setPressed(isKeyMappingValid(mc.options.sprintKey));
                }
                active = false;
            }
        }

        private void apply() {
            currentUuid = null;
            count = Integer.MIN_VALUE;
            value = 0.0F;
        }

        private void update() {
            apply();
            execute();
        }

        private void handle() {
            execute();
            uuid = null;
            apply();
            timestamp = 0L;
            elapsedMs = 0L;
            enabled = false;
            lastTickMs = 0L;
            tickSelfProtect();
        }

        private void refresh() {
            if (comboAssist.get()) {
                if (enabled) {
                    execute();
                    enabled = false;
                }
            }
        }

        private void dispatch() {
            if (!comboAssist.get()) {
                handle();
            } else if (!isVisible()) {
                handle();
            } else if (mc.currentScreen != null || mc.player.isSpectator() || !mc.player.isAlive()) {
                handle();
            } else if (!isReady() && !isValid(System.currentTimeMillis())) {
                long time = System.currentTimeMillis();
                boolean matches = matchesPlayer(mc.player, time);
                if (isTimeValid(time)) {
                    if (!matches && lastTickMs > time) {
                        elapsedMs = Math.max(lastTickMs, time + 50L);
                    }
                } else if (!isValid(time)) {
                    if (!mc.player.isUsingItem()
                            && !isKeyMappingValid(mc.options.backKey)
                            && !mc.player.isSneaking()) {
                        PlayerEntity player = resolvePlayer(mc.player);
                        if (!isValidPlayer(player)) {
                            update();
                        } else if (!isValidPlayerSelf()) {
                            update();
                        } else {
                            if (!isValidPlayerChecks(mc.player)) {
                                update();
                                handlePlayer(mc.player, player, time, false);
                            } else if (isValidPlayer(mc.player, player)) {
                                handlePlayer(mc.player, player, time, true);
                            } else {
                                handlePlayer(mc.player, player);
                            }
                        }
                    } else {
                        update();
                    }
                }
            } else {
                update();
            }
        }

        private void processMovementInputEvent(EventInput event) {
            if (!comboAssist.get() || mc.player == null) return;
            long time = System.currentTimeMillis();
            if (matchesPlayer(mc.player, time)) {
                event.setForward(-1.0F);
                event.setStrafe(0.0F);
                event.setSprint(false);
                event.setJump(false);
                event.setSneak(false);
            } else if (checkPlayer(mc.player, time)) {
                event.setForward(1.0F);
                event.setStrafe(0.0F);
                event.setSprint(true);
                event.setJump(false);
                event.setSneak(false);
            } else if (isValid(time) || canHandlePlayer(mc.player, time)) {
                event.setForward(0.0F);
                event.setStrafe(0.0F);
                event.setSprint(false);
                event.setJump(false);
                event.setSneak(false);
            }
        }
    }

    // ==================== SpearBoost ====================

    private enum Phase {
        IDLE, EQUIP_CHESTPLATE, WAIT_CHESTPLATE, EQUIP_ELYTRA, CONFIRM_ELYTRA, RESUME_FLIGHT, WAIT_SLOT_RESTORE
    }

    private final class SpearState {
        private Phase phase = Phase.IDLE;
        private int count = -1;
        private int total = -1;
        private int limit = -1;
        private int ticks;
        private int delay;
        private int interval;
        private boolean enabled;

        private void execute() {
            if (isVisible() && !PvPHelper.this.isValid()) {
                int index = calculate();
                if (index != -1) {
                    count = select();
                    total = index;
                    if (isReadyChestplate()) {
                        int size = measureChestplate();
                        if (size != -1) {
                            limit = size;
                            enabled = true;
                            phase = Phase.EQUIP_CHESTPLATE;
                            return;
                        }
                    }
                    tick();
                }
            }
        }

        private void update(boolean flag) {
            if (flag && isVisible()) {
                if (enabled) {
                    if (mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) {
                        send();
                    } else {
                        int index = selectItemSlot(Items.ELYTRA);
                        if (index != -1 && isCountValid(index)
                                && mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) {
                            send();
                        }
                    }
                }
                if (count != -1 && select() != count) {
                    select(count);
                }
            }
            phase = Phase.IDLE;
            count = -1;
            total = -1;
            limit = -1;
            ticks = 0;
            delay = 0;
            interval = 0;
            enabled = false;
        }

        private boolean isReadyChestplate() {
            return spearelytra.get()
                    && mc.player.isGliding()
                    && mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA);
        }

        private void sync() {
            enabled = false;
            delay = 0;
            interval = 0;
            phase = Phase.WAIT_SLOT_RESTORE;
            ticks = 1;
        }

        private void tick() {
            if (!isVisible()) {
                update(false);
                return;
            }
            if (total < 0 || total > 8
                    || !items.contains(mc.player.getInventory().getStack(total).getItem())) {
                total = calculate();
            }
            if (total == -1) {
                reset();
            } else {
                if (select() != total) {
                    select(total);
                }
                phase = enabled ? Phase.EQUIP_ELYTRA : Phase.WAIT_SLOT_RESTORE;
                ticks = 1;
                ((realclient.mixin.aura.MinecraftClientInvoker) (Object) mc).crit$invokeDoAttack();
                if (enabled) {
                    selectElytra();
                }
            }
        }

        private void update() {
            phase = Phase.WAIT_CHESTPLATE;
            ticks = 1;
        }

        private void prepare() {
            if (count != -1 && isVisible() && select() != count) {
                select(count);
            }
            update(false);
        }

        private void dispatch() {
            limit = -1;
            phase = Phase.RESUME_FLIGHT;
            ticks = 1;
            delay = 8;
            interval = 0;
        }

        private void selectElytra() {
            if (mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) {
                dispatch();
            } else {
                int index = selectItemSlot(Items.ELYTRA);
                if (index != -1 && isCountValid(index)) {
                    if (mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) {
                        dispatch();
                    } else {
                        phase = Phase.CONFIRM_ELYTRA;
                    }
                }
            }
        }

        private void apply() {
            if (!mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) {
                interval = 0;
                phase = Phase.EQUIP_ELYTRA;
            } else if (mc.player.isOnGround()) {
                sync();
            } else if (ticks > 0) {
                ticks--;
            } else {
                if (mc.player.isGliding()) {
                    interval++;
                } else {
                    interval = 0;
                    send();
                }
                if (delay > 0) delay--;
                if (interval >= 2 || delay <= 0) {
                    sync();
                }
            }
        }

        private void rebuild() {
            if (!mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) {
                update();
            } else {
                if (limit < 0) {
                    limit = measureChestplate();
                }
                if (limit == -1) {
                    enabled = false;
                    tick();
                } else if (isCountValid(limit)) {
                    limit = -1;
                    update();
                }
            }
        }

        private void refresh() {
            if (!isValidState()) return;
            if (!isVisible()) {
                update(false);
                return;
            }
            switch (phase) {
                case IDLE -> {
                }
                case EQUIP_CHESTPLATE -> rebuild();
                case WAIT_CHESTPLATE -> clearWait();
                case EQUIP_ELYTRA -> selectElytra();
                case CONFIRM_ELYTRA -> handleConfirm();
                case RESUME_FLIGHT -> apply();
                case WAIT_SLOT_RESTORE -> flush();
            }
        }

        private void flush() {
            if (ticks <= 0 || --ticks <= 0) {
                prepare();
            }
        }

        private void handleConfirm() {
            if (mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) {
                dispatch();
            } else {
                phase = Phase.EQUIP_ELYTRA;
            }
        }

        private void clearWait() {
            if (ticks <= 0 || --ticks <= 0) {
                if (mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) {
                    limit = measureChestplate();
                    phase = Phase.EQUIP_CHESTPLATE;
                } else {
                    tick();
                }
            }
        }

        private boolean isValidState() {
            return phase != Phase.IDLE;
        }

        private void reset() {
            if (enabled) {
                phase = Phase.EQUIP_ELYTRA;
            } else {
                phase = Phase.WAIT_SLOT_RESTORE;
                ticks = 0;
            }
        }

        private boolean isValid() {
            return phase != Phase.IDLE;
        }
    }

    // ==================== WindPearl ====================

    private enum Stage {
        IDLE, WAITING_WIND
    }

    private final class WindEntry {
        private Stage stage = Stage.IDLE;
        private int count = -1;
        private int total;
        private float value;
        private float amount;

        private void refresh() {
            if (isVisible() && !PvPHelper.this.isValid()) {
                int index = selectItem(Items.ENDER_PEARL);
                int size = selectItem(Items.WIND_CHARGE);
                if (index != -1 && size != -1) {
                    count = select();
                    value = mc.player.getYaw();
                    amount = mc.player.getPitch();
                    stage = Stage.WAITING_WIND;
                    total = 3;
                    updateAuraPause(true);
                    select(index);
                    mc.options.jumpKey.setPressed(true);
                    try {
                        PvPHelper.this.refresh();
                    } finally {
                        mc.options.jumpKey.setPressed(false);
                    }
                }
            }
        }

        private void update() {
            if (count != -1 && isVisible() && select() != count) {
                select(count);
            }
            tick(false);
        }

        private void tick(boolean flag) {
            if (flag && isVisibleStage() && isVisible() && count != -1 && select() != count) {
                select(count);
            }
            updateAuraPause(false);
            stage = Stage.IDLE;
            count = -1;
            total = 0;
            value = 0.0F;
            amount = 0.0F;
        }

        private void tick() {
            if (isVisibleStage()) {
                updateAuraPause(true);
                if (!isVisible()) {
                    tick(false);
                } else if (total > 0) {
                    total--;
                } else {
                    int index = selectItem(Items.WIND_CHARGE);
                    if (index == -1) {
                        update();
                    } else {
                        float yaw = mc.player.getYaw();
                        float pitch = mc.player.getPitch();
                        try {
                            mc.player.setYaw(value);
                            mc.player.setPitch(amount);
                            select(index);
                            PvPHelper.this.refresh();
                        } finally {
                            mc.player.setYaw(yaw);
                            mc.player.setPitch(pitch);
                            update();
                        }
                    }
                }
            }
        }

        private boolean isVisibleStage() {
            return stage != Stage.IDLE;
        }

        private boolean isVisible() {
            return stage != Stage.IDLE;
        }
    }

    // ==================== InstaCart ====================

    private final class TargetCandidate {
        private final Set<Integer> integers = new HashSet<>();

        private void update() {
            if (!instaCart.get() || !isVisible()) {
                clear();
            } else if (!PvPHelper.this.isValid()) {
                integers.removeIf(id -> mc.world.getEntityById(id) == null);
                for (ArrowEntity arrow : mc.world.getEntitiesByClass(ArrowEntity.class,
                        mc.player.getBoundingBox().expand(128.0),
                        otherArrow -> otherArrow.getOwner() == mc.player)) {
                    if (!integers.contains(arrow.getId())) {
                        if (arrow.age > 10) {
                            integers.add(arrow.getId());
                        } else {
                            BlockPos pos = findPos(arrow);
                            if (pos != null && isPosValid(pos)) {
                                int index = selectItem(Items.RAIL);
                                int size = selectItem(Items.TNT_MINECART);
                                if (index != -1 && size != -1) {
                                    integers.add(arrow.getId());
                                    handlePos(pos, index, size);
                                    break;
                                }
                            }
                        }
                    }
                }
            }
        }

        private void processPos(BlockPos pos) {
            BlockPos otherPos = pos.down();
            Vec3d vec = Vec3d.ofCenter(otherPos).add(0.0, 0.5, 0.0);
            BlockHitResult hit = new BlockHitResult(vec, Direction.UP, otherPos, false);
            mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
        }

        private void handlePos(BlockPos pos) {
            Vec3d vec = Vec3d.ofCenter(pos).add(0.0, 0.25, 0.0);
            BlockHitResult hit = new BlockHitResult(vec, Direction.UP, pos, false);
            mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
        }

        private BlockPos resolvePos(BlockHitResult hit) {
            BlockPos pos = hit.getBlockPos();
            BlockPos otherPos = hit.getSide() == Direction.UP ? pos.up() : pos;
            for (int i = 2; i >= -4; i--) {
                BlockPos nextPos = otherPos.add(0, i, 0);
                if (scanPos(nextPos)) return nextPos;
            }
            return null;
        }

        private void handlePos(BlockPos pos, int count, int index) {
            int size = select();
            try {
                select(count);
                processPos(pos);
                select(index);
                handlePos(pos);
            } finally {
                if (isVisible() && select() != size) {
                    select(size);
                }
            }
        }

        private void clear() {
            integers.clear();
        }

        private boolean scanPos(BlockPos pos) {
            BlockState otherState = mc.world.getBlockState(pos);
            BlockState nextState = mc.world.getBlockState(pos.down());
            return otherState.isReplaceable() && !nextState.getCollisionShape(mc.world, pos.down()).isEmpty()
                    && nextState.getCollisionShape(mc.world, pos.down()).getMax(Direction.Axis.Y) >= 1.0;
        }

        private boolean isPosValid(BlockPos pos) {
            return mc.player.getEyePos().squaredDistanceTo(net.minecraft.util.math.Vec3d.ofCenter(pos.down())) <= mc.player.getBlockInteractionRange() * mc.player.getBlockInteractionRange()
                    && mc.player.getEyePos().squaredDistanceTo(net.minecraft.util.math.Vec3d.ofCenter(pos)) <= mc.player.getBlockInteractionRange() * mc.player.getBlockInteractionRange();
        }

        private BlockPos findPos(ArrowEntity arrow) {
            Vec3d vec = arrow.getEntityPos();
            Vec3d otherVec = arrow.getVelocity();
            for (int i = 0; i < 160; i++) {
                Vec3d nextVec = vec.add(otherVec);
                BlockHitResult hit = mc.world.raycast(new RaycastContext(vec, nextVec,
                        RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, arrow));
                if (hit.getType() == HitResult.Type.BLOCK) {
                    return resolvePos(hit);
                }
                vec = nextVec;
                otherVec = otherVec.multiply(0.99).add(0.0, -0.05, 0.0);
            }
            return null;
        }
    }

    // ==================== AimbotEntry / AimbotState (вложенные помощники AntiMace) ====================

    private static final class PlayerTracker {
        private int count = Integer.MIN_VALUE;
        private int total = -1;
        private int limit = -1;
        private int ticks = -1;
        private Vec3d vec;
        private Vec3d vel = Vec3d.ZERO;
        private Vec3d accel = Vec3d.ZERO;
        private Vec3d lastVec;
        private int delay;
        private boolean enabled;
        private float yaw0;
        private float pitch0;
        private float yawRate;
        private float pitchRate;

        private BlockTarget resolveBlockTarget(int entityId, int tick, Vec3d pos, Vec3d velocity, float yaw, float pitch) {
            return interpolateVec(entityId, tick, pos, velocity, yaw, pitch, false);
        }

        private void update() {
            count = Integer.MIN_VALUE;
            total = limit = ticks = -1;
            vec = null;
            vel = accel = Vec3d.ZERO;
            lastVec = null;
            delay = 0;
            enabled = false;
            yawRate = pitchRate = 0.0F;
        }

        private BlockTarget interpolateVec(int entityId, int tick, Vec3d pos, Vec3d velocity, float yaw, float pitch, boolean flag) {
            double scale = 16.0;
            if (flag && vec != null && tick >= limit) {
                double offset = Math.max(vel.length(), clampVec(velocity, 8.0).length());
                scale = Math.max(scale, offset * Math.min(10, tick - limit) * 1.5 + 2.0);
            }
            if (entityId != count || vec == null || tick < total || tick - total > 10
                    || enabled != flag || pos.squaredDistanceTo(vec) > scale * scale) {
                update();
                enabled = flag;
                count = entityId;
                vec = pos;
                vel = clampVec(velocity, 8.0);
                limit = ticks = total = tick;
                yaw0 = yaw;
                pitch0 = pitch;
                return snapshot(tick);
            }
            if (tick == total) return snapshot(tick);
            Vec3d deltaPos = pos.subtract(vec);
            if (deltaPos.lengthSquared() > 1.0E-8) {
                int width = Math.max(1, tick - limit);
                Vec3d cur = clampVec(deltaPos.multiply(1.0 / width), 8.0);
                if (enabled) {
                    double factor = (delay + width) * 0.5;
                    accel = lastVec == null ? Vec3d.ZERO : clampVec(cur.subtract(lastVec).multiply(1.0 / factor), 0.6);
                    vel = clampVec(cur.add(accel.multiply((width - 1) * 0.5)), 8.0);
                    lastVec = cur;
                    delay = width;
                } else {
                    accel = clampVec(cur.subtract(vel).multiply(1.0 / width), 0.6);
                    vel = cur;
                }
                vec = pos;
                limit = tick;
            } else {
                if (!enabled) accel = Vec3d.ZERO;
                if (tick - limit >= (enabled ? 6 : 3)) {
                    vel = accel = Vec3d.ZERO;
                    lastVec = null;
                    delay = 0;
                }
                if (!enabled && vel.lengthSquared() < 1.0E-8) limit = tick;
            }
            float ratio = MathHelper.wrapDegrees(yaw - yaw0);
            float dist = pitch - pitch0;
            if (Math.abs(ratio) <= 1.0E-4 && Math.abs(dist) <= 1.0E-4) {
                if (tick - ticks >= 3) yawRate = pitchRate = 0.0F;
                if (yawRate == 0.0F && pitchRate == 0.0F) ticks = tick;
            } else {
                int height = Math.max(1, tick - ticks);
                yawRate = MathHelper.clamp(ratio / height, -15.0F, 15.0F);
                pitchRate = MathHelper.clamp(dist / height, -10.0F, 10.0F);
                yaw0 = yaw;
                pitch0 = pitch;
                ticks = tick;
            }
            total = tick;
            return snapshot(tick);
        }

        private BlockTarget snapshot(int tick) {
            return new BlockTarget(vec, vel, accel, yawRate, pitchRate,
                    enabled ? MathHelper.clamp(tick - limit, 0, 6)
                            : (vel.lengthSquared() < 1.0E-8 ? 0 : MathHelper.clamp(tick - limit, 0, 2)));
        }

        private static Vec3d clampVec(Vec3d v, double max) {
            double len = v.length();
            if (!Double.isFinite(len)) return Vec3d.ZERO;
            return len > max ? v.multiply(max / len) : v;
        }

        private record BlockTarget(Vec3d position, Vec3d velocity, Vec3d acceleration, float yawRate, float pitchRate, int age) {
        }
    }

    private static final class AimbotState {
        private interface Callback {
            Vec3d findVec(Box box, Vec3d vec);
        }

        private record Rotation(
                boolean grounded, boolean gliding, boolean flying, boolean fluid,
                boolean climbing, boolean slowFalling, int levitation,
                boolean boosted, double gravity, double horizontalDrag,
                double verticalDrag, double stepHeight, float yaw, float pitch) {
        }

        private static Vec3d resolveVec(Vec3d vec, float yaw, float pitch) {
            return vec.multiply(0.5).add(Vec3d.fromPolar(pitch, yaw).multiply(0.85));
        }

        private static Box interpolateList(List<Box> boxes, double value) {
            double clamped = MathHelper.clamp(value, 0.0, boxes.size() - 1);
            int index = (int) clamped;
            Box box = boxes.get(index);
            if (index == boxes.size() - 1) return box;
            Vec3d move = boxes.get(index + 1).getCenter().subtract(box.getCenter()).multiply(clamped - index);
            return box.offset(move);
        }

        private static List<Box> resolveItems(Box box, PlayerTracker.BlockTarget target, Rotation rotation,
                                               int count, Callback callback, Predicate<Box> predicate) {
            return interpolateBounds(box, target, rotation, count, rotation.boosted() ? 8 : 0, callback, predicate);
        }

        private static List<Box> interpolateBounds(Box box, PlayerTracker.BlockTarget target, Rotation rotation,
                                                   int count, int boostTicks, Callback callback, Predicate<Box> predicate) {
            ArrayList<Box> list = new ArrayList<>();
            Box otherBox = box;
            Vec3d vec = target.velocity();
            boolean grounded = rotation.grounded() && vec.y <= 0.03;
            boolean gliding = rotation.gliding();
            list.add(otherBox);
            for (int i = 1; i <= MathHelper.clamp(count, 0, 80); i++) {
                double time = 3.0 * (1.0 - Math.exp(-i / 3.0));
                float yaw = rotation.yaw() + (float) (target.yawRate() * time);
                float pitch = MathHelper.clamp(rotation.pitch() + (float) (target.pitchRate() * time), -90.0F, 90.0F);
                double gravity = rotation.slowFalling() && vec.y <= 0.0 ? Math.min(0.01, rotation.gravity()) : rotation.gravity();
                Vec3d otherVec;
                if (gliding && !grounded && !rotation.fluid()) {
                    boolean boosted = rotation.boosted() && i <= boostTicks;
                    if (boosted) vec = resolveVec(vec, yaw, pitch);
                    otherVec = findGlideVec(vec, yaw, pitch, gravity);
                    if (!rotation.boosted()) {
                        Vec3d next = findGlideVec(target.velocity().subtract(target.acceleration()), rotation.yaw(), rotation.pitch(), gravity);
                        Vec3d prev = target.velocity().subtract(next);
                        if (prev.lengthSquared() < 0.16) {
                            otherVec = otherVec.add(prev.multiply(Math.exp(-i / 2.0)));
                        }
                    }
                } else if (!rotation.flying() && !rotation.fluid()) {
                    double vy = grounded ? -0.08 : (vec.y - gravity) * rotation.verticalDrag();
                    if (rotation.levitation() >= 0) {
                        vy = (vec.y + (0.05 * (rotation.levitation() + 1) - vec.y) * 0.2) * rotation.verticalDrag();
                    }
                    double decay = Math.exp(-i / 2.0);
                    double vx = grounded
                            ? vec.x + target.acceleration().x * decay
                            : vec.x * rotation.horizontalDrag() + (target.acceleration().x + target.velocity().x * (1.0 - rotation.horizontalDrag())) * decay;
                    double vz = grounded
                            ? vec.z + target.acceleration().z * decay
                            : vec.z * rotation.horizontalDrag() + (target.acceleration().z + target.velocity().z * (1.0 - rotation.horizontalDrag())) * decay;
                    if (grounded) {
                        double horiz = Math.hypot(vx, vz);
                        double amount = target.velocity().horizontalLength() + 0.03;
                        if (horiz > amount) {
                            vx *= amount / horiz;
                            vz *= amount / horiz;
                        }
                    }
                    otherVec = new Vec3d(vx, vy, vz);
                    if (rotation.climbing()) {
                        otherVec = new Vec3d(MathHelper.clamp(vx, -0.15, 0.15), Math.max(vy, -0.15), MathHelper.clamp(vz, -0.15, 0.15));
                    }
                } else {
                    otherVec = vec.add(target.acceleration().multiply(Math.exp(-i / 2.0)));
                }
                if (predicate.test(otherBox)) {
                    otherVec = new Vec3d(otherVec.x * 0.25, otherVec.y * 0.05, otherVec.z * 0.25);
                }
                Vec3d curVec = callback.findVec(otherBox, otherVec);
                if (grounded && rotation.stepHeight() > 0.0 && isVecValid(otherVec, curVec)) {
                    Vec3d tmp = callback.findVec(otherBox, new Vec3d(0.0, rotation.stepHeight(), 0.0));
                    Vec3d alt = callback.findVec(otherBox.offset(tmp), new Vec3d(otherVec.x, 0.0, otherVec.z));
                    Vec3d sub = callback.findVec(otherBox.offset(tmp).offset(alt), new Vec3d(0.0, otherVec.y - tmp.y, 0.0));
                    Vec3d src = tmp.add(alt).add(sub);
                    if (src.horizontalLengthSquared() > curVec.horizontalLengthSquared() + 1.0E-7) {
                        curVec = src;
                    }
                }
                grounded = otherVec.y < 0.0 && curVec.y > otherVec.y + 1.0E-7;
                if (grounded) gliding = false;
                otherBox = otherBox.offset(curVec);
                list.add(otherBox);
                vec = new Vec3d(
                        Math.abs(curVec.x - otherVec.x) > 1.0E-7 ? 0.0 : otherVec.x,
                        Math.abs(curVec.y - otherVec.y) > 1.0E-7 ? 0.0 : otherVec.y,
                        Math.abs(curVec.z - otherVec.z) > 1.0E-7 ? 0.0 : otherVec.z);
            }
            return list;
        }

        private static Vec3d findGlideVec(Vec3d vec, float yaw, float pitch, double gravity) {
            Vec3d dir = Vec3d.fromPolar(pitch, yaw);
            double horiz = dir.horizontalLength();
            double speed = vec.horizontalLength();
            double pitchRad = Math.toRadians(pitch);
            double cosSq = Math.pow(Math.cos(pitchRad), 2.0);
            Vec3d next = vec.add(0.0, gravity * (-1.0 + cosSq * 0.75), 0.0);
            if (next.y < 0.0 && horiz > 1.0E-8) {
                double dist = -next.y * 0.1 * cosSq;
                next = next.add(dir.x * dist / horiz, dist, dir.z * dist / horiz);
            }
            if (pitch < 0.0F && horiz > 1.0E-8) {
                double coord = speed * -Math.sin(pitchRad) * 0.04;
                next = next.add(-dir.x * coord / horiz, coord * 3.2, -dir.z * coord / horiz);
            }
            if (horiz > 1.0E-8) {
                next = next.add((dir.x / horiz * speed - next.x) * 0.1, 0.0, (dir.z / horiz * speed - next.z) * 0.1);
            }
            return new Vec3d(next.x * 0.99, next.y * 0.98, next.z * 0.99);
        }

        private static boolean isVecValid(Vec3d vec, Vec3d otherVec) {
            return Math.abs(vec.x - otherVec.x) > 1.0E-7 || Math.abs(vec.z - otherVec.z) > 1.0E-7;
        }
    }
}
