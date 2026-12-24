package realclient.module.impl.combat;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BedBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ButtonBlock;
import net.minecraft.block.CakeBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.FenceGateBlock;
import net.minecraft.block.LeverBlock;
import net.minecraft.block.NoteBlock;
import net.minecraft.block.RespawnAnchorBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import realclient.RealClient;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.event.player.EventMotion;
import realclient.event.render.EventRender3D;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.combat.aura.Angle;
import realclient.module.impl.combat.aura.AngleConfig;
import realclient.module.impl.combat.aura.AngleConnection;
import realclient.module.impl.combat.aura.AntiBot;
import realclient.module.impl.combat.aura.FriendUtils;
import realclient.module.impl.combat.aura.MathAngle;
import realclient.module.impl.combat.aura.util.StopWatch;
import realclient.module.impl.combat.aura.util.TaskPriority;
import realclient.module.impl.player.NoInteract;
import realclient.zenith.ZWorldRender;

/**
 * AnchorAura ported from Dimasik client (com.dimasik.module.combat.AnchorAuraModule,
 * Mojang mappings): charges a respawn anchor with glowstone as an explosion shield
 * for the owner, detonates it next to the target, phase delays and legit-click
 * rotation gating preserved. Entry/State helpers are nested copies of
 * AnchorAuraEntry / AnchorAuraState.
 */
@IModule(name = "AnchorAura", description = "Взрывает якорь возрождения рядом с целью", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public class AnchorAura extends Module {
    private static final int COUNT = (255 << 24) | (255 << 16) | (130 << 8) | 30;
    private static final int COUNT_VALUE = (255 << 24) | (230 << 16) | (210 << 8) | 50;
    private static final double[] DOUBLES = new double[]{0.5, 0.35, 0.65, 0.2, 0.8};
    private static final double[] DOUBLES_VALUE = new double[]{0.5, 0.35, 0.65};
    private static final Random RANDOM = new Random();

    private final SliderSetting radiusTargets = new SliderSetting("Радиус цели", 6.0, 3.0, 12.0, 0.5);
    private final SliderSetting rangePostanovki = new SliderSetting("Дальность постановки", 4.5, 3.0, 6.0, 0.1);
    private final SliderSetting minDamageTargets = new SliderSetting("Мин. урон цели", 6.0, 1.0, 20.0, 0.5);
    private final SliderSetting maxDamageSelf = new SliderSetting("Макс. урон себе", 8.0, 0.0, 20.0, 0.5);
    private final SliderSetting delayFaz = new SliderSetting("Задержка фаз", 50.0, 0.0, 300.0, 10.0);
    private final SliderSetting predictTiki = new SliderSetting("Предикт (тики)", 3.0, 0.0, 8.0, 1.0);
    private final BooleanSetting cherezWalls = new BooleanSetting("Через стены", true);
    private final BooleanSetting antiSuitsid = new BooleanSetting("Анти-суицид", true);
    private final BooleanSetting legitnyyKlik = new BooleanSetting("Легитный клик", false);
    private final BooleanSetting render = new BooleanSetting("Рендер", true);
    private final BooleanSetting logi = new BooleanSetting("Логи", false);

    private final Map<BlockPos, Integer> map = new HashMap<>();
    private final Map<BlockPos, Integer> pendingPlaced = new HashMap<>();
    private final Deque<BlockPos> queue = new ArrayDeque<>();
    private final StopWatch stopWatch = new StopWatch();
    private final SlotSyncHandler slotSync = new SlotSyncHandler();
    private final RotationHandler rotationHandler = new RotationHandler();
    private final AnchorAuraEntry anchorAuraEntry = new AnchorAuraEntry();
    private AnchorAura.Stage stage = AnchorAura.Stage.IDLE;
    private PlayerEntity player;
    private BlockPos blockPos;
    private BlockPos currentBlockPos;
    private AnchorAura.BlockTarget blockTarget;
    private Vec3d vec;
    private int count = -1;
    private Vec3d vec3;
    private int total = -1;
    private int limit = -1;
    private boolean enabled;
    private BlockPos lastBlockPos;
    private int ticks = -1;
    private String text = "";
    private int delay = -1;
    private ClientWorld level;
    private ClientPlayerEntity currentPlayer;
    private int interval = -1;
    private int duration = -1;
    private int elapsed = 0;
    private int capacity = -1;
    private int countCurrent = -1;
    private int countLast = -1;
    private boolean running = true;
    private int stride = -1;
    private UUID uuid;
    private AnchorAuraState.TimingEntry timingEntry;

    public AnchorAura() {
        addSettings(radiusTargets, rangePostanovki, minDamageTargets, maxDamageSelf, delayFaz, predictTiki,
                cherezWalls, antiSuitsid, legitnyyKlik, render, logi);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        this.clearText("модуль включён");
        this.level = mc.world;
        this.currentPlayer = mc.player;
    }

    @Override
    public void onDisable() {
        this.clearText("модуль выключен");
        super.onDisable();
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (this.level != mc.world || this.currentPlayer != mc.player
                || mc.player != null && mc.player.age < this.interval) {
            String otherText = this.level != mc.world
                    ? "сменился мир"
                    : (this.currentPlayer != mc.player ? "сменился объект игрока" : "tickCount откатился (" + this.interval + " → " + (mc.player == null ? -1 : mc.player.age) + ")");
            this.clearText(otherText);
            this.level = mc.world;
            this.currentPlayer = mc.player;
            this.interval = -1;
            this.vec3 = null;
            this.total = -1;
        }

        if (mc.player != null && mc.world != null && mc.interactionManager != null && mc.player.isAlive() && !mc.player.isSpectator()) {
            this.interval = mc.player.age;
            this.trigger();
            this.rebuild();
            if (this.blockTarget == null) {
                this.prepare();
            }
        } else {
            this.renderText("нет игрока/мира или игрок мёртв");
        }
    }

    private boolean isVisible() {
        return mc.player == null
                || mc.world == null
                || mc.interactionManager == null
                || !mc.player.isAlive()
                || mc.player.isSpectator()
                || this.level != mc.world
                || this.currentPlayer != mc.player
                || mc.player.isUsingItem()
                || mc.currentScreen instanceof HandledScreen
                || this.aimbotHolding();
    }

    private boolean aimbotHolding() {
        AimBot aimBot = RealClient.get.manager.get(AimBot.class);
        return aimBot != null && aimBot.enable && mc.player != null && mc.player.isUsingItem();
    }

    private boolean crystalAuraActive() {
        CrystalAura crystalAura = RealClient.get.manager.get(CrystalAura.class);
        return crystalAura != null && crystalAura.enable && crystalAura.hasRotationTarget();
    }

    /**
     * Approximation of the source pending-block-prediction lookup
     * ({@code BlockStatePredictionHandler.dimasik$getPendingBlockStates()}):
     * Yarn exposes no such accessor, so blocks this module placed successfully
     * are tracked for one latency window ({@link PendingPredictionHandler#interpolate()} ticks).
     */
    private boolean hasPending(BlockPos pos) {
        Integer placedTick = this.pendingPlaced.get(pos);
        if (placedTick == null) {
            return false;
        }
        if (mc.player == null || mc.player.age - placedTick > PendingPredictionHandler.interpolate()) {
            this.pendingPlaced.remove(pos);
            return false;
        }
        return true;
    }

    private NeighborEntry resolveNeighborEntry(BlockPos pos, Vec3d otherVec, double value) {
        if (this.hasPending(pos)) {
            return null;
        }

        double delta = PendingPredictionHandler.measure(value);
        NeighborEntry neighborEntry = null;
        double alpha = Double.MAX_VALUE;

        for (Direction direction : Direction.values()) {
            NeighborEntry otherNeighborEntry = this.computeNeighborEntry(pos, direction, otherVec, delta);
            if (otherNeighborEntry != null) {
                double scale = this.interpolateVec(otherVec, otherNeighborEntry.hitVec());
                if (scale < alpha) {
                    alpha = scale;
                    neighborEntry = otherNeighborEntry;
                }
            }
        }

        return neighborEntry;
    }

    private void clear() {
        if (mc.world.getRegistryKey() == World.NETHER) {
            this.processText("в Незере якоря не взрываются");
            this.flush();
        } else {
            int index = mc.player.age;
            int size = this.legitnyyKlik.get() ? 1 : 2;
            if (this.anchorAuraEntry.isCountValid(index, size)) {
                List<PlayerEntity> playerList = this.calculateItems();
                if (playerList.isEmpty()) {
                    this.processText("нет подходящей цели в радиусе");
                    this.flush();
                } else {
                    Vec3d otherVec = mc.player.getEyePos();
                    BlockPos pos = mc.player.getBlockPos();
                    boolean flag = this.select() >= 0;
                    if (flag) {
                        for (PlayerEntity otherPlayer : playerList) {
                            BlockPos otherPos = this.scanPlayer(otherPlayer, otherVec, pos);
                            if (otherPos != null) {
                                BlockPos nextPos = this.calculate(otherPos, pos, otherVec);
                                AnchorAura.PlaceGlowEntry placeGlowEntry = this.computePlaceGlowEntry(otherPos, nextPos);
                                if (placeGlowEntry != null && (!placeGlowEntry.placeGlow() || this.isPosValid(nextPos, otherVec))) {
                                    this.player = otherPlayer;
                                    this.blockPos = otherPos;
                                    this.currentBlockPos = nextPos;
                                    this.queue.clear();
                                    this.stage = placeGlowEntry.placeGlow()
                                            ? AnchorAura.Stage.PLACE_GLOW
                                            : AnchorAura.Stage.DETONATE;
                                    this.anchorAuraEntry.setLimit(index);
                                    this.text = "";
                                    this.stopWatch.reset();
                                    this.dispatchText(
                                            "reuse anchor @ "
                                                    + fmt(otherPos)
                                                    + " target="
                                                    + otherPlayer.getGameProfile().name()
                                                    + " → "
                                                    + this.stage
                                                    + this.formatText(placeGlowEntry)
                                    );
                                    this.apply();
                                    return;
                                }
                            }
                        }
                    }

                    if (this.isReady() && flag) {
                        for (PlayerEntity nextPlayer : playerList) {
                            List<BlockPos> posList = this.resolveItems(nextPlayer, otherVec, pos);
                            if (!posList.isEmpty()) {
                                BlockPos prevPos = posList.get(0);
                                this.queue.clear();

                                for (int i = 1; i < posList.size(); i++) {
                                    this.queue.addLast(posList.get(i));
                                }

                                BlockPos curPos = this.calculate(prevPos, pos, otherVec);
                                this.player = nextPlayer;
                                this.blockPos = prevPos;
                                this.currentBlockPos = curPos;
                                this.stage = AnchorAura.Stage.PLACE_ANCHOR;
                                this.anchorAuraEntry.setLimit(index);
                                this.text = "";
                                this.stopWatch.reset();
                                this.dispatchText(
                                        "target="
                                                + nextPlayer.getGameProfile().name()
                                                + " anchor="
                                                + fmt(prevPos)
                                                + " glow="
                                                + fmt(curPos)
                                                + " glow_total="
                                                + this.elapsed
                                                + " запасных="
                                                + this.queue.size()
                                );
                                this.apply();
                                return;
                            }
                        }

                        this.processText("нет доступной позиции с допустимым уроном");
                        this.flush();
                    } else {
                        this.processText("не хватает предметов — hotbar: " + this.selectText());
                        this.flush();
                    }
                }
            }
        }
    }

    private void clearText(String otherText, boolean flag) {
        if (otherText != null) {
            this.updateText("reset: " + otherText);
        }

        this.stage = AnchorAura.Stage.IDLE;
        this.anchorAuraEntry.update();
        this.map.entrySet().removeIf(entry -> mc.player != null && mc.player.age - entry.getValue() >= 20);
        this.player = null;
        this.blockPos = null;
        this.currentBlockPos = null;
        this.blockTarget = null;
        this.vec = null;
        this.limit = -1;
        this.queue.clear();
        this.stride = -1;
        this.uuid = null;
        this.timingEntry = null;
        if (!flag) {
            this.refresh();
        }
    }

    private static float measure(float value, float delta) {
        float alpha = Math.abs(value - delta) % 360.0F;
        return alpha > 180.0F ? 360.0F - alpha : alpha;
    }

    private int select() {
        if (mc.player == null) {
            return -1;
        }

        int index = mc.player.getInventory().getSelectedSlot();
        int size = -1;
        int width = Integer.MAX_VALUE;

        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (!stack.isOf(Items.GLOWSTONE)) {
                byte b;
                if (stack.isEmpty()) {
                    b = 1;
                } else if (!(stack.getItem() instanceof BlockItem)) {
                    b = 0;
                } else if (stack.isOf(Items.RESPAWN_ANCHOR)) {
                    b = 3;
                } else {
                    b = 2;
                }

                b = (byte) (b * 2 + (i == index ? 0 : 1));
                if (b < width) {
                    width = b;
                    size = i;
                }
            }
        }

        return size;
    }

    private void rebuild() {
        if (!mc.player.isUsingItem()
                && !(mc.currentScreen instanceof HandledScreen)
                && !this.aimbotHolding()) {
            if (this.stage != AnchorAura.Stage.IDLE
                    && this.anchorAuraEntry.isValid(mc.player.age, PendingPredictionHandler.interpolate() + 20 + (int) Math.ceil(this.estimate() / 50.0F) * 4)) {
                this.handleText("нет прогресса: phase=" + this.stage + " pending=" + this.limit + ", освобождаем слот и повторяем поиск");
                this.refresh();
            } else {
                CrystalAura crystalAuraModule = RealClient.get.manager.get(CrystalAura.class);
                if (crystalAuraModule != null && crystalAuraModule.enable && crystalAuraModule.hasRotationTarget()) {
                    List<PlayerEntity> playerList = this.calculateItems();
                    PlayerEntity otherPlayer = playerList.isEmpty() ? null : playerList.get(0);
                    if (this.stage != AnchorAura.Stage.IDLE && this.player != null) {
                        if (otherPlayer == null || !this.player.getUuid().equals(otherPlayer.getUuid())) {
                            this.clearText("общая цель изменилась", false);
                            this.slotSync.update(this);
                            this.enabled = false;
                            return;
                        }

                        otherPlayer = this.player;
                    }

                    if (otherPlayer != null) {
                        // RealClient's CrystalAura exposes no per-target timing entry, so an
                        // active CrystalAura rotation target always wins the arbitration
                        // (source compared DPS/ETA of both TimingEntrys via AnchorAuraState).
                        this.slotSync.isValid(this, crystalAuraModule);
                        this.processText("уступаем CrystalAura: её действие выгоднее");
                        this.clearText("CrystalAura выгоднее по DPS", false);
                        this.slotSync.update(this);
                        this.enabled = false;
                        return;
                    } else if (this.stage == AnchorAura.Stage.IDLE) {
                        this.processText("нет общей цели с CrystalAura");
                        this.flush();
                        return;
                    }
                }

                if (this.blockTarget != null) {
                    if (mc.player.age - this.blockTarget.startTick() > 15) {
                        this.syncText("таймаут prepared [" + this.blockTarget.kind() + "]");
                    } else {
                        this.tick();
                    }
                } else {
                    if (this.stage != AnchorAura.Stage.IDLE) {
                        if (!this.shouldApply()) {
                            this.handleText("цель умерла или вышла из радиуса");
                            return;
                        }

                        if (!this.isValid()) {
                            this.handleText("расчётный урон по цели упал ниже минимума");
                            return;
                        }
                    }

                    if (!this.canRun()) {
                        this.handle();
                    } else {
                        this.dispatch();
                        this.handle();
                    }
                }
            }
        } else {
            this.processText(
                    mc.player.isUsingItem()
                            ? "использование предмета"
                            : (mc.currentScreen instanceof HandledScreen ? "открыт контейнер" : "Aimbot отпускает лук")
            );
            this.advance();
        }
    }

    private boolean isReady() {
        return this.capacity >= 0 && this.elapsed >= 1;
    }

    private NeighborEntry computeNeighborEntry(BlockPos pos, Direction direction, Vec3d otherVec, double value) {
        BlockState state = mc.world.getBlockState(pos);
        VoxelShape voxelShape = state.getOutlineShape(mc.world, pos);
        if (voxelShape.isEmpty()) {
            return null;
        }

        double delta = value * value;
        boolean flag = this.legitnyyKlik.get();
        double[] doubles = flag ? DOUBLES_VALUE : DOUBLES;
        NeighborEntry neighborEntry = null;
        double alpha = Double.MAX_VALUE;

        for (Box box : voxelShape.getBoundingBoxes()) {
            Box otherBox = box.offset(pos);
            if (isBoxValid(otherBox, direction, otherVec)) {
                for (double scale : doubles) {
                    for (double offset : doubles) {
                        Vec3d nextVec = interpolateBounds(otherBox, direction, scale, offset);
                        if (!(otherVec.squaredDistanceTo(nextVec) > delta)) {
                            Vec3d prevVec = nextVec.subtract(otherVec);
                            double factor = prevVec.length();
                            if (!(factor < 1.0E-6)) {
                                Vec3d curVec = otherVec.add(prevVec.multiply((factor + 0.1) / factor));
                                BlockHitResult hit = raycastBlock(otherVec, curVec);
                                if (hit.getType() == HitResult.Type.BLOCK
                                        && hit.getBlockPos().equals(pos)
                                        && hit.getSide() == direction
                                        && !(otherVec.squaredDistanceTo(hit.getPos()) > delta)) {
                                    NeighborEntry otherNeighborEntry = new NeighborEntry(pos.toImmutable(), direction, hit.getPos(), hit.isInsideBlock());
                                    if (!flag) {
                                        return otherNeighborEntry;
                                    }

                                    double ratio = this.interpolateVec(otherVec, hit.getPos()) + (Math.abs(scale - 0.5) + Math.abs(offset - 0.5)) * 20.0;
                                    if (ratio < alpha) {
                                        alpha = ratio;
                                        neighborEntry = otherNeighborEntry;
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        return neighborEntry;
    }

    private BlockHitResult computeHit(BlockPos pos, Vec3d otherVec, float value, float delta, boolean flag) {
        double alpha = PendingPredictionHandler.measure(this.rangePostanovki.get().doubleValue());
        if (alpha <= 0.0) {
            return null;
        }

        Vec3d nextVec = otherVec.add(Vec3d.fromPolar(delta, value).multiply(alpha));
        if (flag) {
            BlockHitResult hit = raycastBlock(otherVec, nextVec);
            return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos) ? hit : null;
        }

        VoxelShape voxelShape = mc.world.getBlockState(pos).getOutlineShape(mc.world, pos);
        if (voxelShape.isEmpty()) {
            return null;
        }

        Box bounds = voxelShape.getBoundingBox().offset(pos);
        java.util.Optional<Vec3d> hitPos = bounds.raycast(otherVec, nextVec);
        if (hitPos.isEmpty()) {
            return null;
        }
        Vec3d point = hitPos.get();
        Direction side = faceSide(bounds, point);
        return new BlockHitResult(point, side, pos, bounds.contains(otherVec));
    }

    private NeighborEntry calculatePos(BlockPos pos, Vec3d otherVec, ItemStack stack) {
        if (!mc.world.getBlockState(pos).isReplaceable()) {
            return null;
        }

        double value = PendingPredictionHandler.measure(this.rangePostanovki.get().doubleValue());
        NeighborEntry neighborEntry = null;
        double delta = value * value;

        for (Direction direction : Direction.values()) {
            BlockPos otherPos = pos.offset(direction.getOpposite());
            BlockState state = mc.world.getBlockState(otherPos);
            if (!state.isReplaceable()
                    && !state.isAir()
                    && !this.hasPending(otherPos)
                    && state.isFullCube(mc.world, otherPos)
                    && !PendingPredictionHandler.isInteractive(otherPos)) {
                Vec3d nextVec = buildVec(otherPos, direction);
                if (isVecValid(nextVec, direction, otherVec)) {
                    double alpha = otherVec.squaredDistanceTo(nextVec);
                    if (!(alpha >= delta)) {
                        NeighborEntry otherNeighborEntry = new NeighborEntry(otherPos, direction, nextVec);
                        if (PendingPredictionHandler.isValidPos(pos, otherNeighborEntry, stack)) {
                            delta = alpha;
                            neighborEntry = otherNeighborEntry;
                        }
                    }
                }
            }
        }

        return neighborEntry;
    }

    private boolean shouldApply() {
        if (this.player == null || this.blockPos == null) {
            return false;
        } else if (!this.player.isRemoved() && this.player.isAlive() && !this.player.isSpectator()) {
            double value = this.radiusTargets.get().doubleValue();
            return mc.player.squaredDistanceTo(this.player) <= value * value;
        } else {
            return false;
        }
    }

    private int scanPos(BlockPos pos, Predicate<BlockState> predicate) {
        int index = mc.player.age - this.limit;
        boolean flag = this.hasPending(pos);
        boolean active = predicate.test(mc.world.getBlockState(pos));
        if (!flag && active) {
            return 1;
        } else {
            return index <= PendingPredictionHandler.interpolate() && (index < 2 || flag || active) ? -1 : 0;
        }
    }

    private List<BlockPos> resolveItems(PlayerEntity otherPlayer, Vec3d otherVec, BlockPos otherPos) {
        int index = this.predictTiki.get().intValue();
        Vec3d nextVec = otherPlayer.getEntityPos();
        Vec3d prevVec = nextVec;
        if (index > 0) {
            Vec3d curVec = new Vec3d(otherPlayer.getX() - otherPlayer.lastX, otherPlayer.getY() - otherPlayer.lastY, otherPlayer.getZ() - otherPlayer.lastZ);
            prevVec = nextVec.add(curVec.multiply(index));
        }

        Box box = otherPlayer.getBoundingBox().expand(0.2);
        Box otherBox = box.offset(prevVec.subtract(nextVec));
        BlockPos nextPos = BlockPos.ofFloored(prevVec);
        double value = PendingPredictionHandler.measure(this.rangePostanovki.get().doubleValue());
        double delta = value * value;
        record AnchorCandidate(BlockPos pos, float score) {
        }

        ArrayList<AnchorCandidate> list = new ArrayList<>();
        BlockPos.Mutable prevPos = new BlockPos.Mutable();

        for (int i = -3; i <= 2; i++) {
            for (int j = -2; j <= 2; j++) {
                for (int k = -2; k <= 2; k++) {
                    prevPos.set(nextPos.getX() + j, nextPos.getY() + i, nextPos.getZ() + k);
                    if (!(CandidatesState.measureVec(otherVec, prevPos) > delta)) {
                        Box nextBox = new Box(prevPos);
                        if (!nextBox.intersects(box) && !nextBox.intersects(otherBox) && this.isPosValid(prevPos)) {
                            float alpha = this.calculatePos(prevPos, otherPlayer, prevVec, false, null);
                            if (!(alpha < this.minDamageTargets.get().floatValue())) {
                                list.add(new AnchorCandidate(prevPos.toImmutable(), alpha));
                            }
                        }
                    }
                }
            }
        }

        list.sort((anchorCandidate, otherAnchorCandidate) -> Float.compare(otherAnchorCandidate.score(), anchorCandidate.score()));
        float scale = this.antiSuitsid.get() ? this.calculate() : Float.MAX_VALUE;
        Vec3d tmpVec = mc.player.getEntityPos();
        float offset = otherPlayer.getHealth() + otherPlayer.getAbsorptionAmount();
        ArrayList<AnchorCandidate> otherList = new ArrayList<>();
        int size = Math.min(8, list.size());

        for (int idx = 0; idx < size; idx++) {
            BlockPos curPos = list.get(idx).pos();
            float factor = this.calculatePos(curPos, otherPlayer, otherPlayer.getEntityPos(), true, null);
            if (!(factor < this.minDamageTargets.get().floatValue())) {
                float ratio = 0.0F;
                boolean flag = false;
                if (this.antiSuitsid.get()) {
                    ratio = this.calculatePos(curPos, mc.player, tmpVec, true, null);
                    if (ratio > scale) {
                        BlockPos tmpPos = this.calculate(curPos, otherPos, otherVec);
                        AnchorAura.PlaceGlowEntry placeGlowEntry = this.computePlaceGlowEntry(curPos, tmpPos);
                        if (placeGlowEntry == null || placeGlowEntry.placeGlow() && !this.isPosValid(tmpPos, otherVec)) {
                            continue;
                        }

                        ratio = placeGlowEntry.selfDamage();
                        flag = placeGlowEntry.placeGlow();
                    }
                }

                if (PendingPredictionHandler.collectNeighborEntry(curPos, otherVec,
                        this.rangePostanovki.get().doubleValue(), Items.RESPAWN_ANCHOR.getDefaultStack()) != null
                        || this.computeNeighborEntry(AnchorAura.PlaceAnchorMode.PLACE_ANCHOR, curPos, otherVec) != null) {
                    float dist = factor - ratio * 2.0F - (flag ? 3.0F : 0.0F) + (factor >= offset ? 8.0F : 0.0F);
                    otherList.add(new AnchorCandidate(curPos, dist));
                }
            }
        }

        otherList.sort((nextAnchorCandidate, prevAnchorCandidate) -> Float.compare(prevAnchorCandidate.score(), nextAnchorCandidate.score()));
        ArrayList<BlockPos> nextList = new ArrayList<>(3);

        for (int step = 0; step < otherList.size() && step < 3; step++) {
            nextList.add(otherList.get(step).pos());
        }

        return nextList;
    }

    private double interpolateVec(Vec3d otherVec, Vec3d nextVec) {
        if (!this.legitnyyKlik.get()) {
            return otherVec.squaredDistanceTo(nextVec);
        }

        Vec3d prevVec = this.vec3 != null ? this.vec3.subtract(otherVec) : mc.player.getRotationVec(1.0F);
        Vec3d curVec = nextVec.subtract(otherVec);
        double value = prevVec.length() * curVec.length();
        return value < 1.0E-6 ? 0.0 : Math.toDegrees(Math.acos(MathHelper.clamp(prevVec.dotProduct(curVec) / value, -1.0, 1.0)));
    }

    private static Vec3d resolveVec(NeighborEntry neighborEntry) {
        Direction direction = neighborEntry.side();
        Vec3d otherVec = neighborEntry.hitVec();
        double value = 0.18;
        double delta = direction.getVector().getX() == 0 ? (RANDOM.nextDouble() * 2.0 - 1.0) * value : 0.0;
        double alpha = direction.getVector().getY() == 0 ? (RANDOM.nextDouble() * 2.0 - 1.0) * value : 0.0;
        double scale = direction.getVector().getZ() == 0 ? (RANDOM.nextDouble() * 2.0 - 1.0) * value : 0.0;
        return new Vec3d(otherVec.x + delta, otherVec.y + alpha, otherVec.z + scale);
    }

    private void dispatchText(String otherText) {
        System.out.println("[AnchorAura] " + otherText);
    }

    private void format() {
        BlockState state = mc.world.getBlockState(this.blockPos);
        if (!state.isOf(Blocks.RESPAWN_ANCHOR)) {
            this.dispatchText("DETONATE: якорь @ " + fmt(this.blockPos) + " исчез — сброс");
            this.renderText("якорь исчез перед подрывом");
        } else {
            int index = state.get(RespawnAnchorBlock.CHARGES);
            if (index < 1) {
                this.handleText("DETONATE: якорь не заряжен (charge=" + index + ")");
            } else if (!this.hasPending(this.blockPos)) {
                if (index < 4 && mc.player.getOffHandStack().isOf(Items.GLOWSTONE)) {
                    this.updateText("DETONATE: убери светокамень из оффхенда (charge=" + index + ")");
                    this.flush();
                } else {
                    int size = this.select();
                    if (size < 0) {
                        if (this.logi.get()) {
                            this.dispatchText("DETONATE: нет слота без светокамня — hotbar: " + this.selectText());
                        }

                        this.flush();
                    } else {
                        if (this.antiSuitsid.get()) {
                            Box box = null;
                            if (this.currentBlockPos != null && mc.world.getBlockState(this.currentBlockPos).isOf(Blocks.GLOWSTONE)) {
                                box = new Box(this.currentBlockPos);
                            }

                            float value = this.calculatePos(this.blockPos, box);
                            float delta = this.calculate();
                            this.updateText(String.format("DETONATE анти-суицид: урон=%.1f лимит=%.1f", value, delta));
                            if (value > delta) {
                                this.dispatchText(String.format("DETONATE заблокирован анти-суицидом (%.1f > %.1f)", value, delta));
                                if (this.currentBlockPos != null && this.countCurrent >= 0 && this.isPosValid(this.currentBlockPos, mc.player.getEyePos())) {
                                    this.stage = AnchorAura.Stage.PLACE_GLOW;
                                    this.stopWatch.reset();
                                    this.dispatchText("DETONATE небезопасно → PLACE_GLOW @ " + fmt(this.currentBlockPos));
                                    return;
                                }

                                this.handleText("анти-суицид: нет безопасного варианта");
                                return;
                            }
                        }

                        this.updateText("DETONATE готов: anchor=" + fmt(this.blockPos) + " charge=" + index + " слот=" + size);
                        this.applyPlaceAnchorMode(AnchorAura.PlaceAnchorMode.DETONATE, this.blockPos);
                    }
                }
            }
        }
    }

    private boolean isValidVec(Vec3d otherVec, Vec3d nextVec, BlockPos pos) {
        Vec3d prevVec = nextVec.subtract(otherVec);
        double value = prevVec.length();
        if (value < 1.0E-6) {
            return false;
        }

        Vec3d curVec = otherVec.add(prevVec.multiply((value + 0.1) / value));
        BlockHitResult hit = raycastBlock(otherVec, curVec);
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos);
    }

    private NeighborEntry computeNeighborEntry(AnchorAura.PlaceAnchorMode placeAnchorMode, BlockPos pos, Vec3d otherVec) {
        double value = this.rangePostanovki.get().doubleValue();
        boolean flag = this.legitnyyKlik.get();
        boolean active = isPlaceAnchorModeValid(placeAnchorMode);
        if (active) {
            ItemStack stack = (placeAnchorMode == AnchorAura.PlaceAnchorMode.PLACE_GLOW ? Items.GLOWSTONE : Items.RESPAWN_ANCHOR).getDefaultStack();
            NeighborEntry neighborEntry = flag ? this.scanPos(pos, otherVec, value, stack)
                    : PendingPredictionHandler.collectNeighborEntry(pos, otherVec, value, stack, this::hasPending);
            return neighborEntry == null && !flag && this.cherezWalls.get() ? this.calculatePos(pos, otherVec, stack) : neighborEntry;
        } else {
            NeighborEntry otherNeighborEntry = flag ? this.resolveNeighborEntry(pos, otherVec, value)
                    : PendingPredictionHandler.pickNeighborEntry(pos, otherVec, value, this::hasPending);
            return otherNeighborEntry == null && !flag && this.cherezWalls.get() ? this.computeNeighborEntry(pos, otherVec) : otherNeighborEntry;
        }
    }

    private void dispatch() {
        switch (this.stage) {
            case IDLE:
                this.clear();
                break;
            case PLACE_ANCHOR:
                this.invoke();
                break;
            case CHARGE_ANCHOR:
                this.scan();
                break;
            case PLACE_GLOW:
                this.reconcile();
                break;
            case DETONATE:
                this.format();
        }
    }

    private void prepare() {
        if (this.enabled && this.anchorAuraEntry.isCountValid(mc.player.age)) {
            this.slotSync.update(this);
            this.enabled = false;
        }
    }

    private boolean isPosValid(BlockPos pos) {
        if (mc.world == null) {
            return false;
        }

        if (!mc.world.getBlockState(pos).isReplaceable()) {
            return false;
        }

        if (!this.scanPos(pos)) {
            return false;
        }

        Integer otherCount = this.map.get(pos);
        if (otherCount != null) {
            if (mc.player.age - otherCount < 20) {
                return false;
            }

            this.map.remove(pos);
        }

        return !CandidatesState.isPosValid(pos);
    }

    private boolean scanPos(BlockPos pos) {
        for (Direction direction : Direction.values()) {
            BlockState state = mc.world.getBlockState(pos.offset(direction));
            if (!state.isReplaceable() && !state.isAir()) {
                return true;
            }
        }

        return false;
    }

    private float calculatePos(BlockPos pos, Box box) {
        return this.calculatePos(pos, mc.player, mc.player.getEntityPos(), true, box);
    }

    private void refresh() {
        this.rotationHandler.refresh(this);
    }

    private void scan() {
        if (this.limit < 0) {
            if (!mc.world.getBlockState(this.blockPos).isOf(Blocks.RESPAWN_ANCHOR)) {
                this.handleText("CHARGE_ANCHOR: якорь пропал @ " + fmt(this.blockPos));
            } else if (!this.hasPending(this.blockPos)) {
                if (this.countCurrent < 0) {
                    this.handleText("CHARGE_ANCHOR: светокамень не в хотбаре (total=" + this.elapsed + ")");
                } else {
                    this.updateText("CHARGE_ANCHOR попытка @ " + fmt(this.blockPos) + " | glow=" + this.elapsed);
                    this.applyPlaceAnchorMode(AnchorAura.PlaceAnchorMode.CHARGE_ANCHOR, this.blockPos);
                }
            }
        } else {
            switch (this.scanPos(this.blockPos, state -> state.isOf(Blocks.RESPAWN_ANCHOR) && state.get(RespawnAnchorBlock.CHARGES) > 0)) {
                case 0:
                    this.handleText("CHARGE_ANCHOR: сервер не подтвердил зарядку @ " + fmt(this.blockPos));
                    break;
                case 1:
                    this.limit = -1;
                    this.stopWatch.reset();
                    Vec3d otherVec = mc.player.getEyePos();
                    BlockPos pos = mc.player.getBlockPos();
                    this.currentBlockPos = this.calculate(this.blockPos, pos, otherVec);
                    AnchorAura.PlaceGlowEntry placeGlowEntry = this.computePlaceGlowEntry(this.blockPos, this.currentBlockPos);
                    if (placeGlowEntry != null && placeGlowEntry.placeGlow() && !this.isPosValid(this.currentBlockPos, otherVec)) {
                        placeGlowEntry = null;
                    }

                    this.stage = placeGlowEntry != null && placeGlowEntry.placeGlow()
                            ? AnchorAura.Stage.PLACE_GLOW
                            : AnchorAura.Stage.DETONATE;
                    this.dispatchText("CHARGE_ANCHOR подтверждено → " + this.stage + this.formatText(placeGlowEntry));
                    this.apply();
            }
        }
    }

    private void updateText(String otherText) {
        if (this.logi.get()) {
            this.dispatchText(otherText);
        }
    }

    private BlockPos scanPlayer(PlayerEntity otherPlayer, Vec3d otherVec, BlockPos pos) {
        double value = PendingPredictionHandler.measure(this.rangePostanovki.get().doubleValue());
        double delta = value * value;
        BlockPos otherPos = otherPlayer.getBlockPos();
        Vec3d nextVec = otherPlayer.getEntityPos();
        BlockPos nextPos = null;
        float alpha = -Float.MAX_VALUE;
        BlockPos.Mutable prevPos = new BlockPos.Mutable();

        for (int i = -3; i <= 2; i++) {
            for (int j = -2; j <= 2; j++) {
                for (int k = -2; k <= 2; k++) {
                    prevPos.set(otherPos.getX() + j, otherPos.getY() + i, otherPos.getZ() + k);
                    BlockState state = mc.world.getBlockState(prevPos);
                    if (state.isOf(Blocks.RESPAWN_ANCHOR)
                            && state.get(RespawnAnchorBlock.CHARGES) >= 1
                            && !this.isValidPos(prevPos)
                            && !this.hasPending(prevPos)
                            && !(CandidatesState.measureVec(otherVec, prevPos) > delta)) {
                        float scale = this.calculatePos(prevPos, otherPlayer, nextVec, true, null);
                        if (!(scale < this.minDamageTargets.get().floatValue())) {
                            BlockPos curPos = this.calculate(prevPos, pos, otherVec);
                            AnchorAura.PlaceGlowEntry placeGlowEntry = this.computePlaceGlowEntry(prevPos, curPos);
                            if (placeGlowEntry != null && (!placeGlowEntry.placeGlow() || this.isPosValid(curPos, otherVec))) {
                                float offset = scale - placeGlowEntry.selfDamage() * 2.0F - (placeGlowEntry.placeGlow() ? 3.0F : 0.0F);
                                if (!(offset <= alpha)) {
                                    alpha = offset;
                                    nextPos = prevPos.toImmutable();
                                }
                            }
                        }
                    }
                }
            }
        }

        return nextPos;
    }

    private void reconcile() {
        if (this.limit >= 0) {
            switch (this.scanPos(this.currentBlockPos, state -> state.isOf(Blocks.GLOWSTONE))) {
                case 0:
                    this.handleText("PLACE_GLOW: сервер не подтвердил блок @ " + fmt(this.currentBlockPos));
                    break;
                case 1:
                    this.limit = -1;
                    this.stage = AnchorAura.Stage.DETONATE;
                    this.stopWatch.reset();
                    this.dispatchText("PLACE_GLOW подтверждено → DETONATE @ " + fmt(this.currentBlockPos));
                    this.apply();
            }
        } else if (!mc.world.getBlockState(this.blockPos).isOf(Blocks.RESPAWN_ANCHOR)) {
            this.handleText("PLACE_GLOW: якорь пропал перед установкой светокамня");
        } else {
            Vec3d otherVec = mc.player.getEyePos();
            BlockPos pos = mc.player.getBlockPos();
            this.currentBlockPos = this.calculate(this.blockPos, pos, otherVec);
            AnchorAura.PlaceGlowEntry placeGlowEntry = this.computePlaceGlowEntry(this.blockPos, this.currentBlockPos);
            if (placeGlowEntry == null || !placeGlowEntry.placeGlow()) {
                this.dispatchText("PLACE_GLOW: щит не нужен или небезопасен → DETONATE" + this.formatText(placeGlowEntry));
                this.stage = AnchorAura.Stage.DETONATE;
                this.stopWatch.reset();
                this.apply();
            } else if (!this.isPosValid(this.currentBlockPos, otherVec)) {
                this.dispatchText("PLACE_GLOW: нет валидной glow-позиции → DETONATE без щита");
                this.stage = AnchorAura.Stage.DETONATE;
                this.stopWatch.reset();
                this.apply();
            } else {
                this.updateText("PLACE_GLOW попытка @ " + fmt(this.currentBlockPos) + " (слот " + this.countCurrent + ")");
                this.applyPlaceAnchorMode(AnchorAura.PlaceAnchorMode.PLACE_GLOW, this.currentBlockPos);
            }
        }
    }

    private static Vec3d buildVec(BlockPos pos, Direction direction) {
        return Vec3d.ofCenter(pos).add(direction.getVector().getX() * 0.5, direction.getVector().getY() * 0.5, direction.getVector().getZ() * 0.5);
    }

    private void tick() {
        AnchorAura.BlockTarget otherBlockTarget = this.blockTarget;
        if (otherBlockTarget != null) {
            Vec3d otherVec = mc.player.getEyePos();
            double value = this.rangePostanovki.get().doubleValue();
            boolean flag = this.legitnyyKlik.get();
            NeighborEntry neighborEntry = otherBlockTarget.hit();
            boolean active;
            if (isPlaceAnchorModeValid(otherBlockTarget.kind())) {
                NeighborEntry otherNeighborEntry = PendingPredictionHandler.computeNeighborEntry(neighborEntry, otherVec, value, this::hasPending);
                active = otherNeighborEntry != null && (!flag || this.isValidVec(otherVec, otherBlockTarget.lookTarget(), neighborEntry.neighbor()));
                if (active) {
                    neighborEntry = otherNeighborEntry;
                }
            } else {
                double delta = PendingPredictionHandler.measure(value);
                active = !flag && this.cherezWalls.get() ? otherVec.squaredDistanceTo(otherBlockTarget.lookTarget()) <= delta * delta : this.isValidVec(otherVec, otherBlockTarget.lookTarget(), otherBlockTarget.pos());
            }

            Vec3d nextVec = otherBlockTarget.lookTarget();
            if (!active) {
                NeighborEntry nextNeighborEntry = this.computeNeighborEntry(otherBlockTarget.kind(), otherBlockTarget.pos(), otherVec);
                if (nextNeighborEntry == null) {
                    this.syncText("грань пропала для " + otherBlockTarget.kind());
                    return;
                }

                neighborEntry = nextNeighborEntry;
                nextVec = this.findVec(nextNeighborEntry);
                this.updateText("пересчёт грани для " + otherBlockTarget.kind() + " → " + nextNeighborEntry.side());
            }

            this.blockTarget = new AnchorAura.BlockTarget(otherBlockTarget.kind(), otherBlockTarget.pos(), neighborEntry, nextVec, otherBlockTarget.startTick());
            this.vec = nextVec;
            this.vec3 = nextVec;
            this.count = mc.player.age;
            if (!this.isVecValid(nextVec) && !this.rotationHandler.isValid(this)) {
                this.sync();
            }
        }
    }

    private BlockPos calculate(BlockPos pos, BlockPos otherPos, Vec3d otherVec) {
        double value = PendingPredictionHandler.measure(this.rangePostanovki.get().doubleValue());
        double delta = value * value;
        BlockPos nextPos = null;
        double alpha = Double.MAX_VALUE;

        for (Direction direction : Direction.Type.HORIZONTAL) {
            BlockPos prevPos = pos.offset(direction);
            if (!prevPos.equals(otherPos) && !prevPos.equals(otherPos.up())) {
                double scale = distSqr(prevPos, otherPos);
                if (scale < alpha) {
                    alpha = scale;
                    nextPos = prevPos;
                }
            }
        }

        if (nextPos != null && CandidatesState.measureVec(otherVec, nextPos) <= delta) {
            return nextPos;
        }

        for (Direction otherDirection : Direction.Type.HORIZONTAL) {
            BlockPos curPos = pos.offset(otherDirection);
            if (!curPos.equals(otherPos) && !curPos.equals(otherPos.up()) && CandidatesState.measureVec(otherVec, curPos) <= delta) {
                return curPos;
            }
        }

        return nextPos == null ? pos.offset(Direction.EAST) : nextPos;
    }

    private NeighborEntry scanPos(BlockPos pos, Vec3d otherVec, double value, ItemStack stack) {
        if (!mc.world.getBlockState(pos).isReplaceable()) {
            return null;
        }

        double delta = PendingPredictionHandler.measure(value);
        NeighborEntry neighborEntry = null;
        double alpha = Double.MAX_VALUE;

        for (Direction direction : Direction.values()) {
            BlockPos otherPos = pos.offset(direction.getOpposite());
            BlockState state = mc.world.getBlockState(otherPos);
            if (!state.isReplaceable() && !state.isAir() && !state.isOf(Blocks.COBWEB) && !this.hasPending(otherPos) && !PendingPredictionHandler.isInteractive(otherPos)) {
                NeighborEntry otherNeighborEntry = this.computeNeighborEntry(otherPos, direction, otherVec, delta);
                if (otherNeighborEntry != null && PendingPredictionHandler.isValidPos(pos, otherNeighborEntry, stack)) {
                    double scale = this.interpolateVec(otherVec, otherNeighborEntry.hitVec());
                    if (scale < alpha) {
                        alpha = scale;
                        neighborEntry = otherNeighborEntry;
                    }
                }
            }
        }

        return neighborEntry;
    }

    private void processText(String otherText) {
        if (this.logi.get()) {
            int index = mc.player == null ? 0 : mc.player.age;
            if (!otherText.equals(this.text) || index < this.delay || index - this.delay >= 100) {
                this.dispatchText("WAIT [" + this.stage + "]: " + otherText);
                this.text = otherText;
                this.delay = index;
            }
        }
    }

    private boolean isPosValid(BlockPos pos, Vec3d otherVec) {
        return !this.isPosValid(pos) ? false : this.computeNeighborEntry(AnchorAura.PlaceAnchorMode.PLACE_GLOW, pos, otherVec) != null;
    }

    private NeighborEntry computeNeighborEntry(BlockPos pos, Vec3d otherVec) {
        if (this.hasPending(pos)) {
            return null;
        }

        double value = PendingPredictionHandler.measure(this.rangePostanovki.get().doubleValue());
        NeighborEntry neighborEntry = null;
        double delta = value * value;

        for (Direction direction : Direction.values()) {
            Vec3d nextVec = buildVec(pos, direction);
            if (isVecValid(nextVec, direction, otherVec)) {
                double alpha = otherVec.squaredDistanceTo(nextVec);
                if (alpha < delta) {
                    delta = alpha;
                    neighborEntry = new NeighborEntry(pos, direction, nextVec);
                }
            }
        }

        return neighborEntry;
    }

    private static boolean isPlaceAnchorModeValid(AnchorAura.PlaceAnchorMode placeAnchorMode) {
        return placeAnchorMode == AnchorAura.PlaceAnchorMode.PLACE_ANCHOR || placeAnchorMode == AnchorAura.PlaceAnchorMode.PLACE_GLOW;
    }

    private boolean isVecValid(Vec3d otherVec) {
        this.total = mc.player.age;
        return this.rotationHandler.matchesVec(this, otherVec);
    }

    private float estimate() {
        float value = this.delayFaz.get().floatValue();
        return this.legitnyyKlik.get() ? Math.min(value, 0.0F) : value;
    }

    private void invoke() {
        if (this.limit >= 0) {
            switch (this.scanPos(this.blockPos, state -> state.isOf(Blocks.RESPAWN_ANCHOR))) {
                case 0:
                    this.map.put(this.blockPos.toImmutable(), mc.player.age);
                    String otherText = "PLACE_ANCHOR: сервер не подтвердил блок @ " + fmt(this.blockPos);
                    if (!this.isTextValid(otherText)) {
                        this.handleText(otherText);
                    }
                    break;
                case 1:
                    this.limit = -1;
                    this.stage = AnchorAura.Stage.CHARGE_ANCHOR;
                    this.stopWatch.reset();
                    this.dispatchText("PLACE_ANCHOR подтверждено → CHARGE_ANCHOR @ " + fmt(this.blockPos));
                    this.apply();
            }
        } else if (this.capacity < 0) {
            this.handleText("PLACE_ANCHOR: якорь пропал из хотбара");
        } else if (!this.isPosValid(this.blockPos)) {
            String nextText = "PLACE_ANCHOR: позиция " + fmt(this.blockPos) + " заблокирована";
            if (!this.isTextValid(nextText)) {
                this.handleText(nextText);
            }
        } else {
            this.updateText("PLACE_ANCHOR попытка @ " + fmt(this.blockPos));
            this.applyPlaceAnchorMode(AnchorAura.PlaceAnchorMode.PLACE_ANCHOR, this.blockPos);
        }
    }

    private boolean isValid() {
        int index = mc.player.age;
        if (index == this.countLast) {
            return this.running;
        }

        float value = this.calculatePos(this.blockPos, this.player, this.player.getEntityPos(), true, null);
        this.running = value >= this.minDamageTargets.get().floatValue() * 0.6F;
        this.countLast = index;
        if (!this.running) {
            this.updateText(String.format("урон по цели с лучами=%.1f", value));
        }

        return this.running;
    }

    private void handle() {
        if (this.stage != AnchorAura.Stage.IDLE && this.blockTarget == null && mc.player != null) {
            int index = mc.player.age;
            if (this.total != index) {
                Vec3d otherVec = this.vec;
                if (this.legitnyyKlik.get() && this.stage == AnchorAura.Stage.PLACE_ANCHOR && this.limit >= 0 && this.blockPos != null) {
                    otherVec = Vec3d.ofCenter(this.blockPos);
                    this.vec3 = otherVec;
                    this.count = index;
                }

                if (otherVec != null && index - this.count <= PendingPredictionHandler.interpolate()) {
                    this.isVecValid(otherVec);
                }
            }
        }
    }

    private float calculatePos(BlockPos pos, PlayerEntity otherPlayer, Vec3d otherVec, boolean flag, Box box) {
        Box otherBox = otherPlayer.getBoundingBox().offset(otherVec.subtract(otherPlayer.getEntityPos()));
        return ExplosionDamage.estimateVec(Vec3d.ofCenter(pos), otherPlayer, otherBox, box, List.of(pos.toImmutable()), 10.0, flag);
    }

    private boolean isTextValid(String otherText) {
        if (this.stage == AnchorAura.Stage.PLACE_ANCHOR && this.player != null) {
            Vec3d otherVec = mc.player.getEyePos();
            BlockPos pos = mc.player.getBlockPos();

            BlockPos otherPos;
            while ((otherPos = this.queue.pollFirst()) != null) {
                if (this.isPosValid(otherPos) && this.computeNeighborEntry(AnchorAura.PlaceAnchorMode.PLACE_ANCHOR, otherPos, otherVec) != null) {
                    this.dispatchText("запасной якорь @ " + fmt(otherPos) + " (причина: " + otherText + ")");
                    this.blockPos = otherPos;
                    this.currentBlockPos = this.calculate(otherPos, pos, otherVec);
                    this.blockTarget = null;
                    this.limit = -1;
                    return true;
                }
            }

            return false;
        } else {
            return false;
        }
    }

    private static float[] interpolate(Vec3d otherVec, Vec3d nextVec) {
        double value = nextVec.x - otherVec.x;
        double delta = nextVec.y - otherVec.y;
        double alpha = nextVec.z - otherVec.z;
        double scale = Math.sqrt(value * value + delta * delta + alpha * alpha);
        if (scale < 1.0E-6) {
            return new float[]{0.0F, 0.0F};
        }

        float offset = (float) Math.toDegrees(Math.atan2(-value, alpha));
        float factor = (float) Math.toDegrees(Math.asin(MathHelper.clamp(-delta / scale, -1.0, 1.0)));
        return new float[]{offset, factor};
    }

    private void applyPlaceAnchorMode(AnchorAura.PlaceAnchorMode placeAnchorMode, BlockPos pos) {
        Vec3d otherVec = mc.player.getEyePos();
        NeighborEntry neighborEntry = this.computeNeighborEntry(placeAnchorMode, pos, otherVec);
        if (neighborEntry == null) {
            String otherText = "нет доступной грани для " + placeAnchorMode + " @ " + fmt(pos);
            if (placeAnchorMode != AnchorAura.PlaceAnchorMode.PLACE_ANCHOR || !this.isTextValid(otherText)) {
                this.handleText(otherText);
            }
        } else {
            int index = this.calculatePlaceAnchorMode(placeAnchorMode);
            if (index < 0) {
                this.handleText("нет предмета для " + placeAnchorMode);
            } else {
                Vec3d nextVec = this.findVec(neighborEntry);
                this.updateText(
                        "prepareAction " + placeAnchorMode + " @ " + fmt(pos) + " грань=" + neighborEntry.side() + " слот=" + index + " legit=" + this.legitnyyKlik.get()
                );
                this.blockTarget = new AnchorAura.BlockTarget(placeAnchorMode, pos.toImmutable(), neighborEntry, nextVec, mc.player.age);
                this.vec = nextVec;
                this.vec3 = nextVec;
                this.count = mc.player.age;
                if (!this.isVecValid(nextVec) && !this.rotationHandler.isValid(this)) {
                    this.processText("ожидание ротации: другой модуль держит приоритет");
                    this.sync();
                }
            }
        }
    }

    private void advance() {
        this.blockTarget = null;
        this.flush();
    }

    private float calculate(int index) {
        float value = this.estimate();
        float delta = value <= 0.0F ? 0.0F : (float) Math.ceil(value / 50.0F);
        return Math.max(1.0F, index + delta * Math.max(0, index - 1));
    }

    private static Vec3d interpolateBounds(Box box, Direction direction, double value, double delta) {
        return switch (direction) {
            case UP -> new Vec3d(MathHelper.lerp(value, box.minX, box.maxX), box.maxY, MathHelper.lerp(delta, box.minZ, box.maxZ));
            case DOWN -> new Vec3d(MathHelper.lerp(value, box.minX, box.maxX), box.minY, MathHelper.lerp(delta, box.minZ, box.maxZ));
            case EAST -> new Vec3d(box.maxX, MathHelper.lerp(delta, box.minY, box.maxY), MathHelper.lerp(value, box.minZ, box.maxZ));
            case WEST -> new Vec3d(box.minX, MathHelper.lerp(delta, box.minY, box.maxY), MathHelper.lerp(value, box.minZ, box.maxZ));
            case SOUTH -> new Vec3d(MathHelper.lerp(value, box.minX, box.maxX), MathHelper.lerp(delta, box.minY, box.maxY), box.maxZ);
            case NORTH -> new Vec3d(MathHelper.lerp(value, box.minX, box.maxX), MathHelper.lerp(delta, box.minY, box.maxY), box.minZ);
        };
    }

    private boolean isValidPos(BlockPos pos) {
        return this.lastBlockPos != null && this.lastBlockPos.equals(pos) && mc.player.age - this.ticks <= PendingPredictionHandler.interpolate();
    }

    private void syncText(String otherText) {
        AnchorAura.BlockTarget otherBlockTarget = this.blockTarget;
        this.blockTarget = null;
        if (otherBlockTarget == null || otherBlockTarget.kind() != AnchorAura.PlaceAnchorMode.PLACE_ANCHOR || !this.isTextValid(otherText)) {
            this.handleText(otherText);
        }
    }

    private int calculatePlaceAnchorMode(AnchorAura.PlaceAnchorMode placeAnchorMode) {
        return switch (placeAnchorMode) {
            case PLACE_ANCHOR -> this.capacity;
            case CHARGE_ANCHOR, PLACE_GLOW -> this.countCurrent;
            case DETONATE -> this.select();
        };
    }

    private void apply() {
        if (this.stage != AnchorAura.Stage.IDLE && this.blockTarget == null && this.estimate() <= 0.0F) {
            this.dispatch();
        }
    }

    private String formatText(AnchorAura.PlaceGlowEntry placeGlowEntry) {
        return placeGlowEntry == null
                ? " (небезопасно, анти-суицид подождёт)"
                : String.format(" (урон себе %.1f, щит: %s)", placeGlowEntry.selfDamage(), placeGlowEntry.placeGlow() ? "свой светокамень" : "уже стоит или не нужен");
    }

    @EventInit(-90)
    public void onMotion(EventMotion motionEvent) {
        if (this.blockTarget != null && !this.isVisible()) {
            if (!this.rotationHandler.isValid(this)) {
                this.updateText("ротация не наша");
            } else {
                AnchorAura.BlockTarget otherBlockTarget = this.blockTarget;
                AnchorAura.PlaceAnchorMode placeAnchorMode = otherBlockTarget.kind();
                boolean flag = this.legitnyyKlik.get();
                boolean active = isPlaceAnchorModeValid(placeAnchorMode);
                double value = this.rangePostanovki.get().doubleValue();
                Vec3d otherVec = new Vec3d(motionEvent.getPosX(), motionEvent.getPosY(), motionEvent.getPosZ())
                        .add(0.0, mc.player.getEyeHeight(mc.player.getPose()), 0.0);
                float motionYaw = motionEvent.getYaw();
                float motionPitch = motionEvent.getPitch();
                if (flag && active) {
                    float[] floats = interpolate(otherVec, otherBlockTarget.lookTarget());
                    float delta = measure(floats[0], motionYaw);
                    float alpha = Math.abs(floats[1] - motionPitch);
                    if (delta > 12.0F || alpha > 12.0F) {
                        this.updateText(String.format("legit: ждём ротации yawΔ=%.1f pitchΔ=%.1f", delta, alpha));
                        return;
                    }
                }

                BlockHitResult hit;
                if (active) {
                    NeighborEntry neighborEntry = PendingPredictionHandler.computeNeighborEntry(otherBlockTarget.hit(), otherVec, value, this::hasPending);
                    if (neighborEntry == null && !flag && this.cherezWalls.get()) {
                        neighborEntry = otherBlockTarget.hit();
                    }

                    if (neighborEntry == null) {
                        this.updateText("грань недоступна, ждём пересчёта");
                        return;
                    }

                    if (flag) {
                        Vec3d nextVec = otherVec.add(Vec3d.fromPolar(motionPitch, motionYaw).multiply(PendingPredictionHandler.measure(value)));
                        BlockHitResult otherHit = raycastBlock(otherVec, nextVec);
                        if (otherHit.getType() != HitResult.Type.BLOCK
                                || !otherHit.getBlockPos().equals(neighborEntry.neighbor())
                                || otherHit.getSide() != neighborEntry.side()
                                || !otherHit.getBlockPos().offset(otherHit.getSide()).equals(otherBlockTarget.pos())) {
                            this.updateText(String.format("legit: луч не на грани %s (yaw=%.1f pitch=%.1f)", neighborEntry.side(), motionYaw, motionPitch));
                            return;
                        }

                        hit = otherHit;
                    } else {
                        hit = PendingPredictionHandler.computeHit(neighborEntry, value, motionYaw, motionPitch, otherVec, this::hasPending);
                        if (hit == null) {
                            this.updateText(String.format("луч не попал в грань %s (yaw=%.1f pitch=%.1f)", neighborEntry.side(), motionYaw, motionPitch));
                            return;
                        }
                    }
                } else {
                    if (mc.player.isSneaking()) {
                        this.updateText("ждём: отпусти шифт для " + placeAnchorMode);
                        return;
                    }

                    hit = this.computeHit(otherBlockTarget.pos(), otherVec, motionYaw, motionPitch, flag || !this.cherezWalls.get());
                    if (hit == null) {
                        this.updateText(String.format("луч не попал в якорь (yaw=%.1f pitch=%.1f)", motionYaw, motionPitch));
                        return;
                    }
                }

                int index = this.calculatePlaceAnchorMode(placeAnchorMode);
                if (index < 0) {
                    this.handleText("предмет исчез перед отправкой для " + placeAnchorMode);
                } else {
                    this.enabled = false;
                    if (!this.slotSync.isValid(this, index, false)) {
                        this.enabled = true;
                        this.updateText("слот ещё не переключён");
                    } else {
                        this.blockTarget = null;
                        boolean valid = false;

                        try {
                            ActionResult interactionResult = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
                            this.anchorAuraEntry.setTotal(mc.player.age);
                            // Mojang Success / wasItemInteraction / consumesAction collapse to
                            // Yarn's isAccepted() here (PLACE/CHARGE/DETONATE all consume the action).
                            valid = interactionResult != null && interactionResult.isAccepted();
                            if (valid) {
                                this.limit = mc.player.age;
                                this.pendingPlaced.put(otherBlockTarget.pos().toImmutable(), mc.player.age);
                            }

                            if (interactionResult instanceof ActionResult.Success) {
                                mc.player.swingHand(Hand.MAIN_HAND);
                            }

                            if (valid) {
                                this.anchorAuraEntry.setLimit(mc.player.age);
                                this.text = "";
                                this.dispatchText(placeAnchorMode + " @ " + fmt(otherBlockTarget.pos()) + " грань=" + hit.getSide() + " result=" + interactionResult);
                                if (placeAnchorMode == AnchorAura.PlaceAnchorMode.DETONATE) {
                                    this.lastBlockPos = otherBlockTarget.pos();
                                    this.ticks = mc.player.age;
                                    this.clearText(null, true);
                                }
                            } else {
                                this.dispatchText(placeAnchorMode + " отклонён клиентом @ " + fmt(otherBlockTarget.pos()) + " (result=" + interactionResult + ")");
                            }
                        } finally {
                            if (!valid) {
                                String otherText = "клиент отклонил: " + placeAnchorMode;
                                if (placeAnchorMode != AnchorAura.PlaceAnchorMode.PLACE_ANCHOR || !this.isTextValid(otherText)) {
                                    this.handleText(otherText);
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        if (this.render.get() && mc.player != null && mc.world != null) {
            if (this.blockPos != null) {
                ZWorldRender.queue(new Box(this.blockPos), ZWorldRender.multiplyAlpha(COUNT, 0.45F));
            }

            if (this.currentBlockPos != null && this.stage == AnchorAura.Stage.PLACE_GLOW) {
                ZWorldRender.queue(new Box(this.currentBlockPos), ZWorldRender.multiplyAlpha(COUNT_VALUE, 0.35F));
            }
            ZWorldRender.flush(event);
        }
    }

    private String selectText() {
        if (mc.player == null) {
            return "(нет игрока)";
        }

        StringBuilder sb = new StringBuilder(128);

        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            sb.append(i).append(':').append(stack.isEmpty() ? "air" : Registries.ITEM.getId(stack.getItem()).getPath());
            if (i < 8) {
                sb.append(' ');
            }
        }

        return sb.toString();
    }

    private float calculate() {
        float value = mc.player.getHealth() + mc.player.getAbsorptionAmount();
        return Math.min(this.maxDamageSelf.get().floatValue(), value - 1.0F);
    }

    private void sync() {
        this.enabled = true;
    }

    private void renderText(String otherText) {
        this.clearText(otherText, false);
        this.sync();
    }

    public AnchorAuraState.TimingEntry computeTimingEntry(PlayerEntity otherPlayer) {
        if (this.enabledCheck()
                && otherPlayer != null
                && mc.player != null
                && mc.world != null
                && mc.interactionManager != null
                && otherPlayer.isAlive()
                && !otherPlayer.isSpectator()
                && mc.world.getRegistryKey() != World.NETHER) {
            double value = this.radiusTargets.get().doubleValue();
            if (mc.player.squaredDistanceTo(otherPlayer) > value * value) {
                return null;
            }

            int index = mc.player.age;
            UUID otherUuid = otherPlayer.getUuid();
            if (this.stride == index && otherUuid.equals(this.uuid)) {
                return this.timingEntry;
            }

            this.trigger();
            AnchorAuraState.TimingEntry otherTimingEntry = null;
            float delta = otherPlayer.getHealth() + otherPlayer.getAbsorptionAmount();
            if (this.stage != AnchorAura.Stage.IDLE && this.player != null && this.blockPos != null && this.player.getUuid().equals(otherUuid)) {
                float alpha = this.calculatePos(this.blockPos, otherPlayer, otherPlayer.getEntityPos(), true, null);
                if (alpha >= this.minDamageTargets.get().floatValue() * 0.6F) {
                    boolean flag = this.stage == AnchorAura.Stage.PLACE_GLOW && this.currentBlockPos != null;
                    boolean active = this.currentBlockPos != null && mc.world.getBlockState(this.currentBlockPos).isOf(Blocks.GLOWSTONE);
                    Box box = !flag && !active ? null : new Box(this.currentBlockPos);
                    float scale = this.calculatePos(this.blockPos, box);

                    int size = switch (this.stage) {
                        case IDLE -> 1;
                        case PLACE_ANCHOR -> this.limit >= 0 ? 2 : 3;
                        case CHARGE_ANCHOR -> this.limit >= 0 ? 1 : 2;
                        case PLACE_GLOW -> this.limit >= 0 ? 1 : 2;
                        case DETONATE -> 1;
                    };
                    otherTimingEntry = new AnchorAuraState.TimingEntry(
                            AnchorAuraState.CrystalMode.ANCHOR,
                            this.stage == AnchorAura.Stage.DETONATE
                                    ? AnchorAuraState.CrystalExplodeMode.ANCHOR_DETONATE
                                    : AnchorAuraState.CrystalExplodeMode.ANCHOR_CYCLE,
                            alpha,
                            scale,
                            this.calculate(size),
                            alpha >= delta,
                            true
                    );
                }
            }

            if (otherTimingEntry == null) {
                Vec3d otherVec = mc.player.getEyePos();
                BlockPos pos = mc.player.getBlockPos();
                boolean valid = this.select() >= 0;
                if (valid) {
                    BlockPos otherPos = this.scanPlayer(otherPlayer, otherVec, pos);
                    if (otherPos != null) {
                        BlockPos nextPos = this.calculate(otherPos, pos, otherVec);
                        AnchorAura.PlaceGlowEntry placeGlowEntry = this.computePlaceGlowEntry(otherPos, nextPos);
                        if (placeGlowEntry != null && (!placeGlowEntry.placeGlow() || this.isPosValid(nextPos, otherVec))) {
                            float offset = this.calculatePos(otherPos, otherPlayer, otherPlayer.getEntityPos(), true, null);
                            Box otherBox = placeGlowEntry.placeGlow() ? new Box(nextPos) : null;
                            float factor = this.calculatePos(otherPos, otherBox);
                            int width = placeGlowEntry.placeGlow() ? 2 : 1;
                            otherTimingEntry = new AnchorAuraState.TimingEntry(
                                    AnchorAuraState.CrystalMode.ANCHOR,
                                    AnchorAuraState.CrystalExplodeMode.ANCHOR_DETONATE,
                                    offset,
                                    factor,
                                    this.calculate(width),
                                    offset >= delta,
                                    false
                            );
                        }
                    }
                }

                if (otherTimingEntry == null && this.isReady() && valid) {
                    List<BlockPos> posList = this.resolveItems(otherPlayer, otherVec, pos);
                    if (!posList.isEmpty()) {
                        BlockPos prevPos = posList.get(0);
                        BlockPos curPos = this.calculate(prevPos, pos, otherVec);
                        AnchorAura.PlaceGlowEntry otherPlaceGlowEntry = this.computePlaceGlowEntry(prevPos, curPos);
                        if (otherPlaceGlowEntry != null && (!otherPlaceGlowEntry.placeGlow() || this.isPosValid(curPos, otherVec))) {
                            float ratio = this.calculatePos(prevPos, otherPlayer, otherPlayer.getEntityPos(), true, null);
                            Box nextBox = otherPlaceGlowEntry.placeGlow() ? new Box(curPos) : null;
                            float dist = this.calculatePos(prevPos, nextBox);
                            int height = 3 + (otherPlaceGlowEntry.placeGlow() ? 1 : 0);
                            otherTimingEntry = new AnchorAuraState.TimingEntry(
                                    AnchorAuraState.CrystalMode.ANCHOR,
                                    AnchorAuraState.CrystalExplodeMode.ANCHOR_CYCLE,
                                    ratio,
                                    dist,
                                    this.calculate(height),
                                    ratio >= delta,
                                    false
                            );
                        }
                    }
                }
            }

            this.stride = index;
            this.uuid = otherUuid;
            this.timingEntry = otherTimingEntry;
            return otherTimingEntry;
        } else {
            return null;
        }
    }

    private boolean enabledCheck() {
        return this.enable;
    }

    private List<PlayerEntity> calculateItems() {
        ArrayList<PlayerEntity> playerList = new ArrayList<>();
        if (mc.world != null && mc.player != null) {
            double value = this.radiusTargets.get().doubleValue() * this.radiusTargets.get().doubleValue();

            for (PlayerEntity otherPlayer : mc.world.getPlayers()) {
                if (otherPlayer != mc.player
                        && otherPlayer.isAlive()
                        && !otherPlayer.isSpectator()
                        && !FriendUtils.isFriend(otherPlayer.getGameProfile().name())
                        && !AntiBot.isBotEntity(otherPlayer)
                        && !(mc.player.squaredDistanceTo(otherPlayer) > value)) {
                    playerList.add(otherPlayer);
                }
            }

            playerList.sort(Comparator.comparingDouble(nextPlayer -> mc.player.squaredDistanceTo(nextPlayer)));
            if (this.crystalAuraActive()) {
                PlayerEntity prevPlayer = AnchorAuraState.getINSTANCE().buildPlayer(playerList, mc.player.age);
                return prevPlayer == null ? List.of() : List.of(prevPlayer);
            } else {
                return playerList;
            }
        } else {
            return playerList;
        }
    }

    private void flush() {
        this.sync();
        this.refresh();
    }

    private void handleText(String otherText) {
        this.dispatchText("FAIL [" + this.stage + "]: " + otherText);
        this.clearText(null, true);
        this.sync();
        this.stopWatch.reset();
    }

    private static boolean isVecValid(Vec3d otherVec, Direction direction, Vec3d nextVec) {
        double value = (nextVec.x - otherVec.x) * direction.getVector().getX() + (nextVec.y - otherVec.y) * direction.getVector().getY() + (nextVec.z - otherVec.z) * direction.getVector().getZ();
        return value > 0.05;
    }

    private static boolean isBoxValid(Box box, Direction direction, Vec3d otherVec) {
        return switch (direction) {
            case UP -> otherVec.y > box.maxY;
            case DOWN -> otherVec.y < box.minY;
            case EAST -> otherVec.x > box.maxX;
            case WEST -> otherVec.x < box.minX;
            case SOUTH -> otherVec.z > box.maxZ;
            case NORTH -> otherVec.z < box.minZ;
        };
    }

    private void trigger() {
        if (mc.player != null) {
            int index = mc.player.age;
            if (index != this.duration) {
                this.duration = index;
                int size = mc.player.getInventory().getSelectedSlot();
                this.capacity = -1;
                this.countCurrent = -1;
                this.elapsed = 0;

                for (int i = 0; i < 9; i++) {
                    ItemStack stack = mc.player.getInventory().getStack(i);
                    if (stack.isOf(Items.RESPAWN_ANCHOR)) {
                        if (this.capacity < 0 || i == size) {
                            this.capacity = i;
                        }
                    } else if (stack.isOf(Items.GLOWSTONE)) {
                        if (this.countCurrent < 0 || i == size) {
                            this.countCurrent = i;
                        }

                        this.elapsed = this.elapsed + stack.getCount();
                    }
                }
            }
        }
    }

    private boolean canRun() {
        float value = this.estimate();
        return value <= 0.0F || this.stopWatch.finished(value);
    }

    private Vec3d findVec(NeighborEntry neighborEntry) {
        return this.legitnyyKlik.get() ? neighborEntry.hitVec() : resolveVec(neighborEntry);
    }

    private AnchorAura.PlaceGlowEntry computePlaceGlowEntry(BlockPos pos, BlockPos otherPos) {
        if (!this.antiSuitsid.get()) {
            return new AnchorAura.PlaceGlowEntry(false, 0.0F);
        } else {
            float value = this.calculate();
            float delta = this.calculatePos(pos, null);
            if (delta <= value) {
                return new AnchorAura.PlaceGlowEntry(false, delta);
            } else if (this.countCurrent >= 0 && this.elapsed >= 1) {
                float alpha = this.calculatePos(pos, new Box(otherPos));
                return alpha <= value ? new AnchorAura.PlaceGlowEntry(true, alpha) : null;
            } else {
                return null;
            }
        }
    }

    private void clearText(String otherText) {
        this.clearText(null, false);
        this.slotSync.update(this);
        this.anchorAuraEntry.refresh();
        this.enabled = false;
        this.map.clear();
        this.pendingPlaced.clear();
        this.interval = -1;
        this.vec3 = null;
        this.count = this.total = -1;
        this.lastBlockPos = null;
        this.ticks = -1;
        this.duration = this.countLast = -1;
        this.capacity = this.countCurrent = -1;
        this.elapsed = 0;
        this.running = true;
        this.text = "";
        this.delay = -1;
        this.stopWatch.reset();
        this.dispatchText("reset session: " + otherText);
    }

    private static String fmt(BlockPos pos) {
        return "(" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")";
    }

    private static double distSqr(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dy = a.getY() - b.getY();
        double dz = a.getZ() - b.getZ();
        return dx * dx + dy * dy + dz * dz;
    }

    private static BlockHitResult raycastBlock(Vec3d from, Vec3d to) {
        return mc.world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, mc.player));
    }

    private static Direction faceSide(Box bounds, Vec3d point) {
        double dxMin = Math.abs(point.x - bounds.minX);
        double dxMax = Math.abs(point.x - bounds.maxX);
        double dyMin = Math.abs(point.y - bounds.minY);
        double dyMax = Math.abs(point.y - bounds.maxY);
        double dzMin = Math.abs(point.z - bounds.minZ);
        double dzMax = Math.abs(point.z - bounds.maxZ);
        double best = Math.min(Math.min(dxMin, dxMax), Math.min(Math.min(dyMin, dyMax), Math.min(dzMin, dzMax)));
        if (best == dxMin) return Direction.WEST;
        if (best == dxMax) return Direction.EAST;
        if (best == dyMin) return Direction.DOWN;
        if (best == dyMax) return Direction.UP;
        if (best == dzMin) return Direction.NORTH;
        return Direction.SOUTH;
    }

    // ------------------------------------------------------------------ nested helpers

    public record NeighborEntry(BlockPos neighbor, Direction side, Vec3d hitVec, boolean inside) {
        public NeighborEntry(BlockPos pos, Direction direction, Vec3d vec) {
            this(pos, direction, vec, false);
        }
    }

    private enum Stage {
        IDLE,
        PLACE_ANCHOR,
        CHARGE_ANCHOR,
        PLACE_GLOW,
        DETONATE;
    }

    private record BlockTarget(AnchorAura.PlaceAnchorMode kind, BlockPos pos, NeighborEntry hit, Vec3d lookTarget, int startTick) {
    }

    private enum PlaceAnchorMode {
        PLACE_ANCHOR,
        CHARGE_ANCHOR,
        PLACE_GLOW,
        DETONATE;
    }

    private record PlaceGlowEntry(boolean placeGlow, float selfDamage) {
    }

    /** Verbatim port of com.dimasik.module.combat.AnchorAuraEntry. */
    public static final class AnchorAuraEntry {
        private int count = -1;
        private int total = -1;
        private int limit = -1;

        public void refresh() {
            this.count = this.total = this.limit = -1;
        }

        public void update() {
            this.limit = -1;
        }

        public boolean isValid(int index, int size) {
            if (this.limit >= 0 && index >= this.limit) {
                return index - this.limit > size;
            }

            this.limit = index;
            return false;
        }

        public boolean isCountValid(int index, int size) {
            if (this.count >= 0 && index >= this.count && index - this.count < size) {
                return false;
            }

            this.count = index;
            return true;
        }

        public void setLimit(int index) {
            this.limit = index;
        }

        public boolean isCountValid(int index) {
            return this.total < 0 || index < this.total || index > this.total;
        }

        public void setTotal(int index) {
            this.total = index;
        }
    }

    /** Verbatim port of com.dimasik.module.combat.AnchorAuraState (Yarn types). */
    public static final class AnchorAuraState {
        private static final AnchorAuraState INSTANCE = new AnchorAuraState();
        private UUID uuid;
        private int count = -100;
        private UUID currentUuid;
        private int total = -100;
        private AnchorAuraState.CrystalMode crystalMode;

        public static AnchorAuraState getINSTANCE() {
            return INSTANCE;
        }

        private AnchorAuraState() {
        }

        private AnchorAuraState.CrystalMode computeCrystalMode(AnchorAuraState.TimingEntry timingEntry, AnchorAuraState.TimingEntry otherTimingEntry) {
            if (timingEntry == null) {
                return otherTimingEntry == null ? null : AnchorAuraState.CrystalMode.ANCHOR;
            }

            if (otherTimingEntry == null) {
                return AnchorAuraState.CrystalMode.CRYSTAL;
            }

            if (timingEntry.lethal() && otherTimingEntry.lethal()) {
                int index = Float.compare(timingEntry.etaTicks(), otherTimingEntry.etaTicks());
                if (index != 0) {
                    return index < 0 ? AnchorAuraState.CrystalMode.CRYSTAL : AnchorAuraState.CrystalMode.ANCHOR;
                }
            } else if (timingEntry.lethal() != otherTimingEntry.lethal()) {
                AnchorAuraState.TimingEntry nextTimingEntry = timingEntry.lethal() ? timingEntry : otherTimingEntry;
                AnchorAuraState.TimingEntry prevTimingEntry = timingEntry.lethal() ? otherTimingEntry : timingEntry;
                if (nextTimingEntry.etaTicks() <= prevTimingEntry.etaTicks() * 1.25F) {
                    return nextTimingEntry.owner();
                }
            }

            float value = timingEntry.dps();
            float delta = otherTimingEntry.dps();
            float alpha = Math.max(1.0F, Math.max(value, delta));
            if (Math.abs(value - delta) > alpha * 0.05F) {
                return value > delta ? AnchorAuraState.CrystalMode.CRYSTAL : AnchorAuraState.CrystalMode.ANCHOR;
            } else {
                int size = Float.compare(timingEntry.etaTicks(), otherTimingEntry.etaTicks());
                if (size != 0) {
                    return size < 0 ? AnchorAuraState.CrystalMode.CRYSTAL : AnchorAuraState.CrystalMode.ANCHOR;
                } else {
                    int width = Float.compare(timingEntry.enemyDamage(), otherTimingEntry.enemyDamage());
                    if (width != 0) {
                        return width > 0 ? AnchorAuraState.CrystalMode.CRYSTAL : AnchorAuraState.CrystalMode.ANCHOR;
                    } else {
                        int height = Float.compare(timingEntry.selfDamage(), otherTimingEntry.selfDamage());
                        if (height != 0) {
                            return height < 0 ? AnchorAuraState.CrystalMode.CRYSTAL : AnchorAuraState.CrystalMode.ANCHOR;
                        } else {
                            return AnchorAuraState.CrystalMode.CRYSTAL;
                        }
                    }
                }
            }
        }

        public void update() {
            this.uuid = null;
            this.count = -100;
            this.currentUuid = null;
            this.total = -100;
            this.crystalMode = null;
        }

        public PlayerEntity buildPlayer(List<PlayerEntity> playerList, int index) {
            if (playerList != null && !playerList.isEmpty()) {
                if (this.uuid != null && index >= this.count && index - this.count <= 2) {
                    return findPlayer(playerList, this.uuid);
                }

                if (this.uuid == null && this.count == index) {
                    return null;
                }

                PlayerEntity player = playerList.get(0);
                this.uuid = player.getUuid();
                this.count = index;
                return player;
            } else {
                return null;
            }
        }

        private static PlayerEntity findPlayer(List<PlayerEntity> playerList, UUID otherUuid) {
            if (otherUuid == null) {
                return null;
            }

            for (PlayerEntity player : playerList) {
                if (otherUuid.equals(player.getUuid())) {
                    return player;
                }
            }

            return null;
        }

        public AnchorAuraState.CrystalMode computeCrystalMode(PlayerEntity player, int index, AnchorAuraState.TimingEntry timingEntry, AnchorAuraState.TimingEntry otherTimingEntry) {
            UUID otherUuid = player == null ? null : player.getUuid();
            if (otherUuid != null && otherUuid.equals(this.currentUuid) && this.total == index && this.crystalMode != null) {
                return this.crystalMode;
            }

            AnchorAuraState.CrystalMode otherCrystalMode = this.computeCrystalMode(timingEntry, otherTimingEntry);
            this.currentUuid = otherUuid;
            this.total = index;
            this.crystalMode = otherCrystalMode;
            return otherCrystalMode;
        }

        public PlayerEntity resolvePlayer(List<PlayerEntity> playerList, int index) {
            if (playerList != null && !playerList.isEmpty()) {
                PlayerEntity player = findPlayer(playerList, this.uuid);
                if (player == null) {
                    player = playerList.get(0);
                }

                this.uuid = player.getUuid();
                this.count = index;
                return player;
            } else {
                this.uuid = null;
                this.count = index;
                return null;
            }
        }

        public enum CrystalExplodeMode {
            CRYSTAL_EXPLODE,
            CRYSTAL_PLACE,
            CRYSTAL_OBSIDIAN,
            CRYSTAL_DIG,
            CRYSTAL_WAIT,
            ANCHOR_DETONATE,
            ANCHOR_CYCLE;
        }

        public record TimingEntry(
                AnchorAuraState.CrystalMode owner,
                AnchorAuraState.CrystalExplodeMode kind,
                float enemyDamage,
                float selfDamage,
                float etaTicks,
                boolean lethal,
                boolean committed
        ) {
            public float dps() {
                float value = Math.max(0.0F, this.enemyDamage - this.selfDamage * 0.15F);
                float delta = this.committed ? 1.08F : 1.0F;
                return value / this.etaTicks * delta;
            }

            public TimingEntry(
                    AnchorAuraState.CrystalMode owner,
                    AnchorAuraState.CrystalExplodeMode kind,
                    float enemyDamage,
                    float selfDamage,
                    float etaTicks,
                    boolean lethal,
                    boolean committed
            ) {
                etaTicks = Math.max(1.0F, etaTicks);
                enemyDamage = Math.max(0.0F, enemyDamage);
                selfDamage = Math.max(0.0F, selfDamage);
                this.owner = owner;
                this.kind = kind;
                this.enemyDamage = enemyDamage;
                this.selfDamage = selfDamage;
                this.etaTicks = etaTicks;
                this.lethal = lethal;
                this.committed = committed;
            }
        }

        public enum CrystalMode {
            CRYSTAL,
            ANCHOR;
        }
    }

    /**
     * Inline adaptation of dimasik's RotationController used by AnchorAura
     * (matchesVec / isValid / refresh only), backed by RealClient's
     * {@link AngleConnection}. Source quantized the target angle against the
     * motion-event yaw/pitch with the mouse-sensitivity GCD and arbitrated
     * owners in a per-tick map; AngleConnection's plan processor (with its own
     * sensitivity adjustment) replaces that arbitration, provider = this module.
     */
    private final class RotationHandler {
        private Object currentOwner;

        boolean matchesVec(Object owner, Vec3d vec) {
            if (owner == null || vec == null || mc.player == null) {
                return false;
            }
            Angle target = MathAngle.fromTo(mc.player.getEyePos(), vec);
            AngleConnection.INSTANCE.rotateTo(target, 2, AngleConfig.DEFAULT, TaskPriority.MODULE_OVERRIDE, AnchorAura.this);
            this.currentOwner = owner;
            return true;
        }

        boolean isValid(Object owner) {
            return owner != null && owner == this.currentOwner
                    && AngleConnection.INSTANCE.getCurrentAngle() != null
                    && AngleConnection.INSTANCE.getCurrentRotationPlan() != null;
        }

        void refresh(Object owner) {
            if (owner == this.currentOwner) {
                AngleConnection.INSTANCE.startReturning();
                this.currentOwner = null;
            }
        }
    }

    /**
     * Inline adaptation of dimasik's CrystalAuraReallyWorldData slot save/restore:
     * remembers the previously selected hotbar slot, switches (and syncs) to the
     * requested slot before interacting, and restores it on release. The source
     * read the server-side slot via a network-handler spec; here the last synced
     * slot is tracked locally and {@code syncSelectedSlot()} performs the sync.
     */
    private static final class SlotSyncHandler {
        private int count = -1;
        private int total = -1;
        private int limit = -1;
        private ClientPlayerEntity player;
        private Object obj;
        private int serverSlot = -1;

        private void reset() {
            this.count = this.total = this.limit = -1;
            this.player = null;
            this.obj = null;
        }

        boolean isValid(Object otherObj, Object nextObj) {
            if (otherObj != null && nextObj != null && this.obj == otherObj && mc.player != null && mc.player == this.player) {
                this.obj = nextObj;
                return true;
            } else {
                return false;
            }
        }

        boolean isValid(Object otherObj, int index, boolean flag) {
            if (otherObj != null && mc.player != null && mc.interactionManager != null && index >= 0 && index <= 8) {
                if (this.player != mc.player) {
                    this.reset();
                }

                int size = mc.player.getInventory().getSelectedSlot();
                int width = this.serverSlot >= 0 ? this.serverSlot : size;
                if (this.obj == null) {
                    this.count = size;
                }

                this.obj = otherObj;
                this.player = mc.player;
                this.total = index;
                boolean active = size != index || width != index;
                if (active) {
                    this.limit = mc.player.age;
                    select(index);
                }

                return !flag || mc.player.age > this.limit;
            } else {
                return false;
            }
        }

        void update(Object otherObj) {
            if (otherObj != null && this.obj == otherObj) {
                if (this.count != -1
                        && mc.player != null
                        && mc.player == this.player
                        && mc.interactionManager != null
                        && mc.player.getInventory().getSelectedSlot() == this.total
                        && this.count != this.total) {
                    select(this.count);
                }

                this.reset();
            }
        }

        private void select(int index) {
            if (mc.player.getInventory().getSelectedSlot() != index) {
                mc.player.getInventory().setSelectedSlot(index);
            }

            if (this.serverSlot != index) {
                mc.interactionManager.syncSelectedSlot();
                this.serverSlot = index;
            }
        }
    }

    /** Subset of dimasik's CandidatesState used by AnchorAura. */
    private static final class CandidatesState {
        private CandidatesState() {
        }

        static boolean isPosValid(BlockPos pos) {
            return mc.player == null
                    || mc.world == null
                    || mc.player.getBoundingBox().intersects(new Box(pos))
                    || !mc.world.isSpaceEmpty(mc.player, new Box(pos));
        }

        static double measureVec(Vec3d vec, BlockPos pos) {
            return interpolateVec(vec, new Box(pos));
        }

        static double interpolateVec(Vec3d vec, Box box) {
            return vec.squaredDistanceTo(MathHelper.clamp(vec.x, box.minX, box.maxX), MathHelper.clamp(vec.y, box.minY, box.maxY), MathHelper.clamp(vec.z, box.minZ, box.maxZ));
        }
    }

    /**
     * Inline port of the PendingPredictionState helpers AnchorAura calls
     * (measure / interpolate / collect / pick / computeNeighborEntry / computeHit /
     * isValidPos / isInteractive), with PendingPredictionEntry's face sampling.
     * Mojang's VoxelShape.clip is replaced by an outline world raycast.
     */
    private static final class PendingPredictionHandler {
        private static final double[][] FACE_POINTS = new double[][]{{0.5, 0.5}, {0.25, 0.5}, {0.75, 0.5}, {0.5, 0.25}, {0.5, 0.75}};

        private PendingPredictionHandler() {
        }

        static double measure(double value) {
            return mc.player == null ? 0.0 : Math.max(0.0, Math.min(value, mc.player.getBlockInteractionRange()));
        }

        static int interpolate() {
            if (mc.player != null && mc.getNetworkHandler() != null) {
                var playerInfo = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
                int count = playerInfo == null ? 0 : Math.max(0, playerInfo.getLatency());
                return MathHelper.clamp(12 + (count + 49) / 50 * 2, 12, 60);
            } else {
                return 20;
            }
        }

        static boolean isInteractive(BlockPos pos) {
            if (mc.player == null || mc.world == null) {
                return false;
            }
            if (mc.player.isSneaking()) {
                return false;
            }

            BlockState state = mc.world.getBlockState(pos);
            Block block = state.getBlock();
            NoInteract noInteract = RealClient.get.manager.get(NoInteract.class);
            return state.createScreenHandlerFactory(mc.world, pos) != null
                    || block instanceof DoorBlock
                    || block instanceof TrapdoorBlock
                    || block instanceof FenceGateBlock
                    || block instanceof ButtonBlock
                    || block instanceof BedBlock
                    || block instanceof LeverBlock
                    || block instanceof CakeBlock
                    || block instanceof NoteBlock
                    || block instanceof RespawnAnchorBlock
                    || state.isOf(Blocks.ENDER_CHEST)
                    || state.isOf(Blocks.JUKEBOX)
                    || noInteract != null && noInteract.shouldBlock(block);
        }

        static NeighborEntry collectNeighborEntry(BlockPos pos, Vec3d vec, double value, ItemStack stack) {
            return collectNeighborEntry(pos, vec, value, stack, pending -> false);
        }

        static NeighborEntry collectNeighborEntry(BlockPos pos, Vec3d vec, double value, ItemStack stack, Predicate<BlockPos> hasPending) {
            return selectNeighborEntry(pos, vec, value, stack, false, hasPending);
        }

        static NeighborEntry pickNeighborEntry(BlockPos pos, Vec3d vec, double value, Predicate<BlockPos> hasPending) {
            return calculatePos(pos, vec, value, false, hasPending);
        }

        static NeighborEntry computeNeighborEntry(NeighborEntry neighborEntry, Vec3d vec, double value, Predicate<BlockPos> hasPending) {
            return findNeighborEntry(neighborEntry, vec, value, false, hasPending);
        }

        static NeighborEntry findNeighborEntry(NeighborEntry neighborEntry, Vec3d vec, double value, boolean flag, Predicate<BlockPos> hasPending) {
            return neighborEntry != null && mc.world != null && mc.player != null
                    ? scanFace(neighborEntry.neighbor(), neighborEntry.side(), vec, measure(value), flag, hasPending)
                    : null;
        }

        static NeighborEntry calculatePos(BlockPos pos, Vec3d vec, double value, boolean flag, Predicate<BlockPos> hasPending) {
            if (mc.world != null && mc.player != null) {
                NeighborEntry neighborEntry = null;
                double delta = Double.MAX_VALUE;

                for (Direction direction : Direction.values()) {
                    NeighborEntry otherNeighborEntry = scanFace(pos, direction, vec, measure(value), flag, hasPending);
                    if (otherNeighborEntry != null && vec.squaredDistanceTo(otherNeighborEntry.hitVec()) < delta) {
                        neighborEntry = otherNeighborEntry;
                        delta = vec.squaredDistanceTo(otherNeighborEntry.hitVec());
                    }
                }

                return neighborEntry;
            } else {
                return null;
            }
        }

        private static NeighborEntry scanFace(BlockPos pos, Direction direction, Vec3d vec, double value, boolean flag, Predicate<BlockPos> hasPending) {
            return !flag && hasPending.test(pos) ? null
                    : faceHit(mc.world.getBlockState(pos).getOutlineShape(mc.world, pos), pos, direction, vec, value);
        }

        private static NeighborEntry selectNeighborEntry(BlockPos pos, Vec3d vec, double value, ItemStack stack, boolean flag, Predicate<BlockPos> hasPending) {
            if (mc.world != null && mc.player != null && stack != null && !stack.isEmpty()) {
                if (!mc.world.getBlockState(pos).isReplaceable()) {
                    return null;
                }

                NeighborEntry neighborEntry = null;
                double delta = Double.MAX_VALUE;
                boolean enabled = stack.isOf(Items.COBWEB);

                for (Direction direction : Direction.values()) {
                    BlockPos otherPos = pos.offset(direction.getOpposite());
                    BlockState state = mc.world.getBlockState(otherPos);
                    boolean valid = stack.isOf(Items.STRING) && state.isOf(Blocks.TRIPWIRE);
                    if (!state.isAir() && (!state.isReplaceable() || valid) && (enabled || !state.isOf(Blocks.COBWEB)) && !isInteractive(otherPos)) {
                        NeighborEntry otherNeighborEntry = scanFace(otherPos, direction, vec, measure(value), flag, hasPending);
                        if ((flag || hasPending.negate().test(otherPos))
                                && otherNeighborEntry != null
                                && isValidPos(pos, otherNeighborEntry, stack)
                                && vec.squaredDistanceTo(otherNeighborEntry.hitVec()) < delta) {
                            neighborEntry = otherNeighborEntry;
                            delta = vec.squaredDistanceTo(otherNeighborEntry.hitVec());
                        }
                    }
                }

                return neighborEntry;
            } else {
                return null;
            }
        }

        static boolean isValidPos(BlockPos pos, NeighborEntry neighborEntry, ItemStack stack) {
            return neighborEntry != null && isValidPos(pos, new BlockHitResult(neighborEntry.hitVec(), neighborEntry.side(), neighborEntry.neighbor(), neighborEntry.inside()), stack);
        }

        static boolean isValidPos(BlockPos pos, BlockHitResult hit, ItemStack stack) {
            if (hit != null && mc.player != null && mc.world != null && !stack.isEmpty()) {
                ItemPlacementContext blockPlaceContext = new ItemPlacementContext(mc.player, Hand.MAIN_HAND, stack, hit);
                return blockPlaceContext.getBlockPos().equals(pos) && blockPlaceContext.canPlace();
            } else {
                return false;
            }
        }

        static BlockHitResult computeHit(NeighborEntry neighborEntry, double value, float yaw, float pitch, Vec3d eye, Predicate<BlockPos> hasPending) {
            if (neighborEntry == null || mc.player == null || mc.world == null) {
                return null;
            } else if (hasPending.test(neighborEntry.neighbor())) {
                return null;
            } else {
                double delta = measure(value);
                if (delta <= 0.0) {
                    return null;
                }
                Vec3d dir = Vec3d.fromPolar(pitch, yaw);
                BlockPos pos = neighborEntry.neighbor();
                BlockHitResult hit = raycastBlock(eye, eye.add(dir.multiply(delta)));
                return isValidNeighborEntry(neighborEntry, hit) && eye.squaredDistanceTo(hit.getPos()) <= delta * delta ? hit : null;
            }
        }

        private static boolean isValidNeighborEntry(NeighborEntry neighborEntry, BlockHitResult hit) {
            return hit != null && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(neighborEntry.neighbor()) && hit.getSide() == neighborEntry.side();
        }

        static NeighborEntry faceHit(VoxelShape voxelShape, BlockPos pos, Direction direction, Vec3d vec, double value) {
            return faceHit(voxelShape, pos, direction, vec, value, Double.NEGATIVE_INFINITY);
        }

        static NeighborEntry faceHit(VoxelShape voxelShape, BlockPos pos, Direction direction, Vec3d vec, double value, double minYExclusive) {
            if (voxelShape.isEmpty()) {
                return null;
            }

            Box box = voxelShape.getBoundingBox().offset(pos);
            if (box.contains(vec)) {
                Vec3d back = vec.add(-direction.getVector().getX() * 0.1, -direction.getVector().getY() * 0.1, -direction.getVector().getZ() * 0.1);
                BlockHitResult hit = raycastBlock(vec, back);
                if (hit.getType() == HitResult.Type.BLOCK
                        && hit.isInsideBlock()
                        && hit.getSide() == direction
                        && hit.getPos().y > minYExclusive
                        && vec.squaredDistanceTo(hit.getPos()) <= value * value) {
                    return new NeighborEntry(pos.toImmutable(), direction, hit.getPos(), true);
                }
            }
            boolean onFace = switch (direction) {
                case UP -> vec.y >= box.maxY - 1.0E-7;
                case DOWN -> vec.y <= box.minY + 1.0E-7;
                case EAST -> vec.x >= box.maxX - 1.0E-7;
                case WEST -> vec.x <= box.minX + 1.0E-7;
                case SOUTH -> vec.z >= box.maxZ - 1.0E-7;
                case NORTH -> vec.z <= box.minZ + 1.0E-7;
            };
            if (!box.contains(vec) && !onFace) {
                return null;
            }

            for (Box otherBox : voxelShape.getBoundingBoxes()) {
                Box nextBox = otherBox.offset(pos);

                for (double[] doubles : FACE_POINTS) {
                    Vec3d point = facePoint(nextBox, direction, doubles[0], doubles[1]);
                    Vec3d diff = point.subtract(vec);
                    if (!(point.y <= minYExclusive) && !(diff.lengthSquared() < 1.0E-10) && !(diff.lengthSquared() > value * value)) {
                        BlockHitResult hit = raycastBlock(vec, point.add(diff.normalize().multiply(0.001)));
                        if (hit.getType() == HitResult.Type.BLOCK
                                && hit.getBlockPos().equals(pos)
                                && hit.getSide() == direction
                                && !(vec.squaredDistanceTo(hit.getPos()) > value * value)
                                && (hit.isInsideBlock() || !(hit.getPos().squaredDistanceTo(point) > 1.0E-6))) {
                            return new NeighborEntry(pos.toImmutable(), direction, hit.getPos(), hit.isInsideBlock());
                        }
                    }
                }
            }

            return null;
        }

        private static Vec3d facePoint(Box box, Direction direction, double u, double v) {
            return switch (direction) {
                case UP -> new Vec3d(MathHelper.lerp(u, box.minX, box.maxX), box.maxY, MathHelper.lerp(v, box.minZ, box.maxZ));
                case DOWN -> new Vec3d(MathHelper.lerp(u, box.minX, box.maxX), box.minY, MathHelper.lerp(v, box.minZ, box.maxZ));
                case EAST -> new Vec3d(box.maxX, MathHelper.lerp(v, box.minY, box.maxY), MathHelper.lerp(u, box.minZ, box.maxZ));
                case WEST -> new Vec3d(box.minX, MathHelper.lerp(v, box.minY, box.maxY), MathHelper.lerp(u, box.minZ, box.maxZ));
                case SOUTH -> new Vec3d(MathHelper.lerp(u, box.minX, box.maxX), MathHelper.lerp(v, box.minY, box.maxY), box.maxZ);
                case NORTH -> new Vec3d(MathHelper.lerp(u, box.minX, box.maxX), MathHelper.lerp(v, box.minY, box.maxY), box.minZ);
            };
        }
    }

    /**
     * Inline port of the InventoryTrackerView explosion-damage estimate used by
     * AnchorAura ({@code estimateVec} with the raycast exposure sampling, armor,
     * protection/blast-protection enchantment and resistance scaling). The source's
     * snapshot cache (only active while its static {@code enabled} flag was set,
     * which AnchorAura never does) and its tool-selection pass (only used for
     * breaking-time estimates) are not needed here.
     */
    private static final class ExplosionDamage {
        private static final EquipmentSlot[] EQUIPMENT_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

        private ExplosionDamage() {
        }

        static float estimateVec(Vec3d vec, LivingEntity entity, Box box, Box otherBox, List<BlockPos> posList, double value, boolean flag) {
            if (vec != null && entity != null && box != null && mc.world != null && entity.isAlive()) {
                Vec3d otherVec = new Vec3d((box.minX + box.maxX) * 0.5, box.minY, (box.minZ + box.maxZ) * 0.5);
                double delta = otherVec.distanceTo(vec);
                if (delta > value) {
                    return 0.0F;
                }

                float alpha = flag ? countVec(vec, box, entity, otherBox, posList == null ? List.of() : posList) : 1.0F;
                double scale = (1.0 - delta / value) * alpha;
                float offset = (float) ((scale * scale + scale) * 0.5 * 7.0 * value + 1.0);
                if (entity instanceof PlayerEntity) {
                    offset = calculateDifficulty(offset);
                }

                offset = applyArmor(entity, offset);
                offset = applyEnchantments(entity, offset);
                offset = applyResistance(entity, offset);
                return Math.max(0.0F, offset);
            } else {
                return 0.0F;
            }
        }

        private static float calculateDifficulty(float value) {
            return switch (mc.world.getDifficulty()) {
                case PEACEFUL -> 0.0F;
                case EASY -> Math.min(value / 2.0F + 1.0F, value);
                case HARD -> value * 1.5F;
                default -> value;
            };
        }

        private static float applyArmor(LivingEntity entity, float value) {
            float armor = entity.getArmor();
            if (armor <= 0.0F) {
                return value;
            }

            float toughness = (float) entity.getAttributeValue(EntityAttributes.ARMOR_TOUGHNESS);
            float toughnessScale = 2.0F + toughness / 4.0F;
            float effective = MathHelper.clamp(armor - value / toughnessScale, armor * 0.2F, 20.0F);
            return value * (1.0F - effective / 25.0F);
        }

        private static float applyEnchantments(LivingEntity entity, float value) {
            int levels = 0;

            for (EquipmentSlot slot : EQUIPMENT_SLOTS) {
                ItemStack stack = entity.getEquippedStack(slot);
                if (!stack.isEmpty()) {
                    stack.getEnchantments().getEnchantments().forEach(entry -> {
                    });
                    levels += enchantmentLevels(stack, "minecraft:protection");
                    levels += enchantmentLevels(stack, "minecraft:blast_protection") * 2;
                }
            }

            levels = MathHelper.clamp(levels, 0, 20);
            return value * (1.0F - levels / 25.0F);
        }

        private static int enchantmentLevels(ItemStack stack, String id) {
            int[] levels = {0};
            stack.getEnchantments().getEnchantments().forEach(entry -> {
                if (id.equals(entry.getIdAsString())) {
                    levels[0] += EnchantmentHelper.getLevel(entry, stack);
                }
            });
            return levels[0];
        }

        private static float applyResistance(LivingEntity entity, float value) {
            var instance = entity.getStatusEffect(StatusEffects.RESISTANCE);
            if (instance == null) {
                return value;
            }

            float reduction = MathHelper.clamp((instance.getAmplifier() + 1) * 0.2F, 0.0F, 1.0F);
            return value * (1.0F - reduction);
        }

        static float countVec(Vec3d vec, Box box, LivingEntity entity, Box otherBox, List<BlockPos> posList) {
            return exposure(vec, box, entity, otherBox, posList == null ? List.of() : posList);
        }

        private static float exposure(Vec3d vec, Box box, LivingEntity entity, Box otherBox, List<BlockPos> posList) {
            double stepX = 1.0 / ((box.maxX - box.minX) * 2.0 + 1.0);
            double stepY = 1.0 / ((box.maxY - box.minY) * 2.0 + 1.0);
            double stepZ = 1.0 / ((box.maxZ - box.minZ) * 2.0 + 1.0);
            if (!(stepX < 0.0) && !(stepY < 0.0) && !(stepZ < 0.0)) {
                double offsetX = (1.0 - Math.floor(1.0 / stepX) * stepX) * 0.5;
                double offsetZ = (1.0 - Math.floor(1.0 / stepZ) * stepZ) * 0.5;
                int visible = 0;
                int total = 0;

                for (double fx = 0.0; fx <= 1.0; fx += stepX) {
                    for (double fy = 0.0; fy <= 1.0; fy += stepY) {
                        for (double fz = 0.0; fz <= 1.0; fz += stepZ) {
                            Vec3d sample = new Vec3d(
                                    MathHelper.lerp(fx, box.minX, box.maxX) + offsetX,
                                    MathHelper.lerp(fy, box.minY, box.maxY),
                                    MathHelper.lerp(fz, box.minZ, box.maxZ) + offsetZ
                            );
                            if (isVisible(sample, vec, entity, otherBox, posList)) {
                                visible++;
                            }

                            total++;
                        }
                    }
                }

                return total == 0 ? 0.0F : (float) visible / total;
            } else {
                return 0.0F;
            }
        }

        private static boolean isVisible(Vec3d sample, Vec3d explosion, LivingEntity entity, Box shieldBox, List<BlockPos> posList) {
            if (shieldBox != null && shieldBox.raycast(explosion, sample).isPresent()) {
                return false;
            }

            Vec3d from = explosion;
            int passable = posList == null ? 0 : posList.size();
            int index = 0;

            while (index <= passable) {
                BlockHitResult hit = mc.world.raycast(new RaycastContext(from, sample, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, entity));
                if (hit.getType() == HitResult.Type.MISS) {
                    return true;
                }

                if (posList != null && posList.contains(hit.getBlockPos())) {
                    Vec3d direction = sample.subtract(explosion).normalize();
                    Vec3d continuation = exitPoint(hit.getPos(), direction, hit.getBlockPos());
                    if (continuation != null && !(sample.subtract(continuation).dotProduct(direction) <= 0.0)) {
                        from = continuation;
                        index++;
                        continue;
                    }

                    return true;
                }

                return false;
            }

            return false;
        }

        private static Vec3d exitPoint(Vec3d from, Vec3d direction, BlockPos pos) {
            Box box = new Box(pos);
            double t = Double.POSITIVE_INFINITY;
            double epsilon = 1.0E-8;
            if (direction.x > epsilon) {
                t = Math.min(t, (box.maxX - from.x) / direction.x);
            } else if (direction.x < -epsilon) {
                t = Math.min(t, (box.minX - from.x) / direction.x);
            }

            if (direction.y > epsilon) {
                t = Math.min(t, (box.maxY - from.y) / direction.y);
            } else if (direction.y < -epsilon) {
                t = Math.min(t, (box.minY - from.y) / direction.y);
            }

            if (direction.z > epsilon) {
                t = Math.min(t, (box.maxZ - from.z) / direction.z);
            } else if (direction.z < -epsilon) {
                t = Math.min(t, (box.minZ - from.z) / direction.z);
            }

            return Double.isFinite(t) && !(t < 0.0) ? from.add(direction.multiply(t + 1.0E-4)) : from.add(direction.multiply(1.0E-4));
        }
    }
}
