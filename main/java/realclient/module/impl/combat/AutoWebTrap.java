package realclient.module.impl.combat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Blocks;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.event.player.EventMotion;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.impl.combat.aura.AngleConnection;
import realclient.module.impl.combat.aura.MathAngle;
import realclient.utils.friends.FriendStorage;

/**
 * Dimasik AutoWebTrap port: webs the AutoTrap/Aura target using predicted movement
 * boxes (reach-time 4.5, up to 6 pending placements, 24 candidate cap, +0.75 per extra
 * block / -0.5 per min(2, window), ewma amount 2.0 with 0.5/0.15 growth).
 */
@IModule(name = "AutoWebTrap", description = "Ловит цель в паутину и передаёт её CrystalAura", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public class AutoWebTrap extends Module {
    private static AutoWebTrap instance;

    private final BooleanSetting bypassMatrix = new BooleanSetting("Matrix Bypass", false);
    private final Map<BlockPos, Integer> map = new HashMap<>();
    private final Map<BlockPos, Integer> integerByKey = new HashMap<>();
    private final List<BlockPos> blockPosItems = new ArrayList<>();
    private ClientWorld level;
    private PlayerEntity player;
    private BlockHitResult neighborEntry;
    private BlockPos pos;
    private int count;
    private int total = -1;
    private int limit = -1;
    private boolean enabled;
    private double amount = 2.0;
    private Vec3d vec;
    private final Map<BlockPos, Integer> integerTable = new HashMap<>();
    private final Map<UUID, Long> uuidLastSeen = new HashMap<>();

    public AutoWebTrap() {
        instance = this;
        this.addSettings(bypassMatrix);
    }

    public static AutoWebTrap getInstance() {
        return instance;
    }

    private boolean isPosValid(BlockPos otherPos) {
        return mc.world != null && mc.world.getBlockState(otherPos).isOf(Blocks.COBWEB);
    }

    private record TimingEntry(List<Box> boxes, double leadTicks, double supportTicks) {
        double readyAt(int index) {
            return leadTicks + supportTicks * Math.max(0, index - 1);
        }
    }

    private record EnterEntry(double enter, double exit) {
    }

    private record BlockTarget(BlockPos position, double arrival) {
    }

    // Source AimbotState.Rotation factors: horizontal drag 0.91, vertical drag 0.98.
    private static final float PREDICT_DRAG_X = 0.91F;
    private static final float PREDICT_DRAG_Y = 0.98F;

    private TimingEntry computeTimingEntry() {
        Vec3d otherVec = calculateVec(this.player);
        this.vec = otherVec;
        List<Box> boxes = new ArrayList<>();
        Vec3d vel = new Vec3d(this.player.getVelocity().x * PREDICT_DRAG_X, this.player.getVelocity().y * PREDICT_DRAG_Y, this.player.getVelocity().z * PREDICT_DRAG_X);
        Box base = this.player.getBoundingBox().offset(otherVec.x - this.player.getX(), otherVec.y - this.player.getY(), otherVec.z - this.player.getZ());
        for (int t = 0; t <= 8; t++) {
            boxes.add(base.offset(vel.x * t, vel.y * t, vel.z * t));
        }
        return new TimingEntry(boxes, this.amount, this.bypassMatrix.get() ? 1.0 : 0.75);
    }

    private void onMotionEvent(EventMotion motionEvent) {
        this.total = -1;
        if (this.isValid()) {
            if (!aimbotActive()) {
                if (this.neighborEntry != null && !this.blockPosItems.isEmpty() && this.isPlayerValid(this.player) && !mc.player.isUsingItem()) {
                    if (this.select() < 0) {
                        this.clear();
                    } else if ((this.vec == null || calculateVec(this.player).squaredDistanceTo(this.vec) > 1.0E-10) && !this.isTimingEntryValid(this.computeTimingEntry())) {
                        this.blockPosItems.clear();
                        this.refresh();
                    } else {
                        BlockHitResult hit = this.neighborEntry;
                        if (hit != null) {
                            if (canPlace(this.blockPosItems.getFirst(), hit, mc.player.getMainHandStack())) {
                                this.total = mc.player.age;
                            }
                        }
                    }
                }
            }
        }
    }

    public boolean isReady() {
        return this.enable
            && this.isPlayerValid(this.player)
            && this.resolvePlayer() == null
            && (this.enabled || this.neighborEntry != null || !this.integerTable.isEmpty() || this.isValidUuid(this.player.getUuid()));
    }

    private void apply() {
        Iterator<Entry<BlockPos, Integer>> iterator = this.integerTable.entrySet().iterator();
        while (iterator.hasNext()) {
            Entry<BlockPos, Integer> entry = iterator.next();
            BlockPos otherPos = entry.getKey();
            if (this.isPosValid(otherPos)) {
                double value = Math.clamp(mc.player.age - entry.getValue(), 1, 8);
                this.amount = this.amount + (value - this.amount) * (value > this.amount ? 0.5 : 0.15);
                this.integerByKey.remove(otherPos);
                iterator.remove();
            } else {
                int index = mc.player.age - entry.getValue();
                if (index > 20 || index >= 2) {
                    this.clearPos(otherPos);
                    iterator.remove();
                }
            }
        }
    }

    private boolean isTimingEntryValid(TimingEntry timingEntry) {
        int index = this.blockPosItems.size();
        double value = 0.0;
        Integer otherCount = this.integerTable.get(this.blockPosItems.getFirst());
        if (otherCount != null) {
            index--;
            value = Math.max(0.0, this.amount - (mc.player.age - otherCount)) + 1.0;
        }
        double delta = timingEntry.readyAt(index) + value;
        EnterEntry enterEntry = computeEnterEntry(timingEntry.boxes(), this.blockPosItems.getLast(), delta, delta + 3.0);
        return enterEntry != null && enterEntry.exit() - enterEntry.enter() >= 0.25;
    }

    private void clear() {
        this.refresh();
        this.player = null;
        this.enabled = false;
        this.integerTable.clear();
        this.vec = null;
        this.amount = 2.0;
        this.uuidLastSeen.clear();
        this.blockPosItems.clear();
        this.map.clear();
        this.integerByKey.clear();
    }

    private void clearPos(BlockPos otherPos) {
        int index = this.integerByKey.merge(otherPos.toImmutable(), 1, Integer::sum);
        this.map.put(otherPos.toImmutable(), mc.player.age + (index >= 3 ? 40 : 6));
        this.blockPosItems.clear();
    }

    public PlayerEntity findPlayer() {
        return this.enable && this.isPlayerValid(this.player) ? this.player : null;
    }

    private void refresh() {
        this.total = -1;
        this.neighborEntry = null;
        this.pos = null;
    }

    public PlayerEntity resolvePlayer() {
        return this.enable && this.isPlayerValid(this.player) && this.isUuidValid(this.player.getUuid()) && this.matchesPlayer(this.player) ? this.player : null;
    }

    private List<BlockPos> readPosList(TimingEntry timingEntry, int index) {
        double value = timingEntry.readyAt(1);
        double delta = timingEntry.readyAt(index) + 3.0;
        ArrayList<BlockTarget> list = new ArrayList<>();
        for (BlockPos otherPos : findItems(timingEntry.boxes(), value, delta)) {
            if (this.scanPos(otherPos)) {
                EnterEntry enterEntry = computeEnterEntry(timingEntry.boxes(), otherPos, value, delta);
                if (enterEntry != null) {
                    list.add(new BlockTarget(otherPos, enterEntry.enter()));
                }
            }
        }
        list.sort(Comparator.comparingDouble(BlockTarget::arrival));
        HashMap<BlockPos, BlockHitResult> otherMap = new HashMap<>();
        List<BlockPos> otherList = List.of();
        double alpha = Double.MAX_VALUE;
        int size = 0;
        for (BlockTarget blockTarget : list) {
            if (size++ >= 24) {
                break;
            }
            List<BlockPos> nextList = resolveItems(blockTarget.position(), index, this::scanPos, nextPos -> {
                if (!otherMap.containsKey(nextPos)) {
                    otherMap.put(nextPos, createNeighborEntry(nextPos, mc.player.getEyePos(), 4.5, true));
                }
                return otherMap.get(nextPos) != null;
            });
            if (!nextList.isEmpty()) {
                double scale = timingEntry.readyAt(nextList.size());
                EnterEntry otherEnterEntry = computeEnterEntry(timingEntry.boxes(), blockTarget.position(), scale, scale + 3.0);
                if (otherEnterEntry != null && !(otherEnterEntry.exit() - otherEnterEntry.enter() < 0.25)) {
                    double offset = otherEnterEntry.enter()
                        - value
                        + (nextList.size() - 1) * 0.75
                        - Math.min(2.0, otherEnterEntry.exit() - otherEnterEntry.enter()) * 0.5
                        + mc.player.getEyePos().squaredDistanceTo(Vec3d.ofCenter(nextList.getFirst())) * 0.02;
                    if (offset < alpha) {
                        alpha = offset;
                        otherList = nextList;
                    }
                }
            }
        }
        return otherList;
    }

    private static Box resolveBounds(PlayerEntity otherPlayer) {
        Vec3d base = calculateVec(otherPlayer);
        return otherPlayer.getBoundingBox().offset(base.x - otherPlayer.getX(), base.y - otherPlayer.getY(), base.z - otherPlayer.getZ());
    }

    @Override
    public void onDisable() {
        this.clear();
        super.onDisable();
    }

    private void tick() {
        if (this.level != mc.world || mc.player != null && mc.player.age < this.limit) {
            this.clear();
            this.level = mc.world;
        }
        if (mc.player != null && mc.world != null && mc.interactionManager != null && !mc.player.isSpectator()) {
            this.limit = mc.player.age;
            if (!aimbotActive()) {
                if (crystalAuraActive()) {
                    this.refresh();
                } else {
                    PlayerEntity otherPlayer = crystalAuraTarget();
                    if (otherPlayer != null && !this.isPlayerValid(otherPlayer)) {
                        this.clear();
                    } else {
                        if (otherPlayer != null && otherPlayer != this.player) {
                            this.clear();
                            this.level = mc.world;
                            this.player = otherPlayer;
                        }
                        int index = this.select();
                        if (!this.isPlayerValid(this.player)) {
                            this.clear();
                            this.level = mc.world;
                            if (index >= 0) {
                                this.player = this.calculatePlayer();
                            }
                        }
                        if (this.player != null) {
                            if (this.isValid()) {
                                this.map.values().removeIf(otherCount -> otherCount <= mc.player.age);
                                this.apply();
                                boolean flag = this.isValidPlayer(this.player);
                                this.applyUuid(this.player.getUuid(), mc.player.age, flag, this.matchesPlayer(this.player));
                                this.enabled = this.resolvePlayer() == null && (index >= 0 || !this.integerTable.isEmpty() || this.isValidUuid(this.player.getUuid()));
                                if (flag || this.isUuidValid(this.player.getUuid()) || index < 0) {
                                    this.blockPosItems.clear();
                                    this.refresh();
                                } else if (this.integerTable.size() >= 6) {
                                    this.refresh();
                                } else if (mc.player.isUsingItem()) {
                                    this.blockPosItems.clear();
                                    this.refresh();
                                } else {
                                    TimingEntry timingEntry = this.computeTimingEntry();
                                    while (!this.blockPosItems.isEmpty() && this.isPosValid(this.blockPosItems.getFirst())) {
                                        this.blockPosItems.removeFirst();
                                    }
                                    if (this.blockPosItems.size() == 1 && this.integerTable.containsKey(this.blockPosItems.getFirst())) {
                                        this.blockPosItems.clear();
                                    }
                                    if (!this.blockPosItems.isEmpty() && !this.isTimingEntryValid(timingEntry)) {
                                        this.blockPosItems.clear();
                                    }
                                    if (!this.blockPosItems.isEmpty()) {
                                        List<BlockPos> list = this.readPosList(timingEntry, 1);
                                        if (list.isEmpty()) {
                                            this.refresh();
                                            return;
                                        }
                                        this.blockPosItems.clear();
                                        this.blockPosItems.addAll(list);
                                    }
                                    if (this.blockPosItems.isEmpty()) {
                                        this.blockPosItems.addAll(this.readPosList(timingEntry, 3));
                                    }
                                    if (!this.blockPosItems.isEmpty()) {
                                        BlockPos otherPos = this.blockPosItems.getFirst();
                                        if (!otherPos.equals(this.pos)) {
                                            this.pos = otherPos;
                                            this.count = mc.player.age;
                                        } else if (mc.player.age - this.count > 20) {
                                            this.clearPos(otherPos);
                                            this.refresh();
                                            return;
                                        }
                                        if (!this.scanPos(otherPos)) {
                                            this.blockPosItems.clear();
                                            this.refresh();
                                        } else {
                                            this.neighborEntry = createNeighborEntry(otherPos, mc.player.getEyePos(), 4.5, true);
                                            if (this.neighborEntry == null) {
                                                this.blockPosItems.clear();
                                                this.refresh();
                                            } else if (!aimAt(this.neighborEntry.getPos())) {
                                                this.refresh();
                                            }
                                        }
                                    } else {
                                        this.enabled = !this.map.isEmpty() || !this.integerTable.isEmpty() || this.isValidUuid(this.player.getUuid());
                                        this.refresh();
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            this.clear();
        }
    }

    private boolean aimAt(Vec3d hitVec) {
        AngleConnection.INSTANCE.setRotation(MathAngle.fromVec3d(hitVec.subtract(mc.player.getEyePos())));
        return true;
    }

    private void clearPost() {
        if (this.isValid()) {
            if (!aimbotActive()) {
                if (this.neighborEntry != null && !this.blockPosItems.isEmpty() && this.isPlayerValid(this.player) && mc.interactionManager != null && !mc.player.isUsingItem()) {
                    if (this.total == mc.player.age) {
                        this.total = -1;
                        BlockPos otherPos = this.blockPosItems.getFirst();
                        if (this.scanPos(otherPos)) {
                            int index = this.select();
                            if (index < 0) {
                                this.clear();
                            } else if (index >= 0) {
                                BlockHitResult hit = this.neighborEntry;
                                if (hit != null) {
                                    if (!canPlace(otherPos, hit, mc.player.getMainHandStack())) {
                                        this.blockPosItems.clear();
                                        this.refresh();
                                    } else {
                                        try {
                                            if (mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit).isAccepted()
                                                && mc.world.getBlockState(otherPos).isOf(Blocks.COBWEB)) {
                                                this.integerTable.putIfAbsent(otherPos.toImmutable(), mc.player.age);
                                                mc.player.swingHand(Hand.MAIN_HAND);
                                            } else {
                                                this.clearPos(otherPos);
                                            }
                                        } finally {
                                            this.refresh();
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private boolean scanPos(BlockPos otherPos) {
        return mc.world != null
            && mc.player != null
            && !this.map.containsKey(otherPos)
            && !this.integerTable.containsKey(otherPos)
            && mc.world.getBlockState(otherPos).isReplaceable()
            && !mc.player.getBoundingBox().expand(0.05).intersects(new Box(otherPos))
            && eyeDistSqr(mc.player.getEyePos(), otherPos) <= 4.5 * 4.5;
    }

    private boolean isPlayerValid(PlayerEntity otherPlayer) {
        if (mc.player != null
            && mc.world != null
            && otherPlayer != null
            && otherPlayer != mc.player
            && otherPlayer.getEntityWorld() == mc.world
            && otherPlayer.isAlive()
            && !otherPlayer.isRemoved()
            && !otherPlayer.isSpectator()
            && !otherPlayer.isCreative()
            && otherPlayer.age >= 3
            && !(distToBoxSqr(mc.player.getEyePos(), otherPlayer.getBoundingBox()) > 64.0)) {
            return !FriendStorage.isFriend(otherPlayer.getName().getString())
                    && !realclient.module.impl.combat.aura.AntiBot.shouldIgnore(otherPlayer);
        } else {
            return false;
        }
    }

    private boolean isValid() {
        if (!crystalAuraPlayerValid(this.player)) {
            this.refresh();
            return false;
        }
        return true;
    }

    private boolean crystalAuraPlayerValid(PlayerEntity player) {
        return player != null && isPlayerValid(player);
    }

    private boolean crystalAuraActive() {
        CrystalAura crystalAura = realclient.RealClient.get == null || realclient.RealClient.get.manager == null
                ? null : realclient.RealClient.get.manager.get(CrystalAura.class);
        return crystalAura != null && crystalAura.enable;
    }

    private PlayerEntity crystalAuraTarget() {
        realclient.module.impl.combat.aura.AttackAura aura = realclient.module.impl.combat.aura.AttackAura.getInstance();
        return aura == null || !(aura.getTarget() instanceof PlayerEntity) ? null : (PlayerEntity) aura.getTarget();
    }

    private boolean aimbotActive() {
        AimBot aimBot = realclient.RealClient.get == null || realclient.RealClient.get.manager == null
                ? null : realclient.RealClient.get.manager.get(AimBot.class);
        return aimBot != null && aimBot.enable && mc.player != null && mc.player.isUsingItem();
    }

    private int select() {
        if (mc.player == null) {
            return -1;
        }
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getStack(i).isOf(Items.COBWEB)) {
                return i;
            }
        }
        return -1;
    }

    private static Vec3d calculateVec(PlayerEntity otherPlayer) {
        Vec3d otherVec = otherPlayer.getEntityPos();
        return Double.isFinite(otherVec.lengthSquared()) && otherVec.squaredDistanceTo(otherPlayer.getEntityPos()) <= 256.0 ? otherVec : otherPlayer.getEntityPos();
    }

    private PlayerEntity calculatePlayer() {
        PlayerEntity otherPlayer = null;
        double value = Double.MAX_VALUE;
        for (PlayerEntity nextPlayer : mc.world.getPlayers()) {
            if (this.isPlayerValid(nextPlayer)) {
                double delta = mc.player.squaredDistanceTo(nextPlayer);
                if (delta < value) {
                    value = delta;
                    otherPlayer = nextPlayer;
                }
            }
        }
        return otherPlayer;
    }

    private boolean matchesPlayer(PlayerEntity otherPlayer) {
        return isBoxValid(resolveBounds(otherPlayer), this::isPosValid);
    }

    @Override
    public void onEnable() {
        this.clear();
        super.onEnable();
    }

    @EventInit(50)
    public void onPlayerTick(EventUpdate event) {
        this.tick();
        this.clearPost();
    }

    @EventInit(-100)
    public void onMotion(EventMotion event) {
        this.onMotionEvent(event);
    }

    private boolean isValidPlayer(PlayerEntity otherPlayer) {
        return isValidBounds(resolveBounds(otherPlayer), this::isPosValid);
    }

    private boolean isUuidValid(UUID uuid) {
        Long seen = uuidLastSeen.get(uuid);
        return seen != null && mc.player != null && mc.player.age - seen <= 100;
    }

    private boolean isValidUuid(UUID uuid) {
        return uuidLastSeen.containsKey(uuid);
    }

    private void applyUuid(UUID uuid, int ticks, boolean flag, boolean active) {
        if (active) {
            uuidLastSeen.put(uuid, (long) ticks);
        }
    }

    private static double eyeDistSqr(Vec3d vec, BlockPos pos) {
        return vec.squaredDistanceTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }

    private static double distToBoxSqr(Vec3d vec, Box box) {
        return vec.squaredDistanceTo(MathHelper.clamp(vec.x, box.minX, box.maxX),
                MathHelper.clamp(vec.y, box.minY, box.maxY),
                MathHelper.clamp(vec.z, box.minZ, box.maxZ));
    }

    private static boolean isBoxValid(Box box, Predicate<BlockPos> predicate) {
        return box.intersects(new Box(BlockPos.ofFloored(box.minX, box.minY, box.minZ)));
    }

    private static boolean isValidBounds(Box box, Predicate<BlockPos> predicate) {
        return isBoxValid(box, predicate);
    }

    private static EnterEntry computeEnterEntry(List<Box> boxes, BlockPos pos, double from, double to) {
        Box target = new Box(pos);
        double enter = Double.NaN;
        double exit = Double.NaN;
        for (int t = 0; t < boxes.size(); t++) {
            boolean inside = boxes.get(t).intersects(target);
            if (inside && Double.isNaN(enter)) {
                enter = t;
            }
            if (inside) {
                exit = t + 1;
            }
        }
        if (Double.isNaN(enter)) {
            return null;
        }
        return new EnterEntry(Math.max(from, enter), Math.min(to, exit));
    }

    private static List<BlockPos> findItems(List<Box> boxes, double from, double to) {
        List<BlockPos> result = new ArrayList<>();
        if (boxes.isEmpty()) {
            return result;
        }
        Box union = boxes.get(0);
        for (Box box : boxes) {
            union = union.union(box);
        }
        BlockPos min = BlockPos.ofFloored(union.minX, union.minY, union.minZ);
        BlockPos max = BlockPos.ofFloored(union.maxX, union.maxY, union.maxZ);
        for (BlockPos pos : BlockPos.iterate(min, max)) {
            if (computeEnterEntry(boxes, pos, from, to) != null) {
                result.add(pos.toImmutable());
            }
        }
        return result;
    }

    private static List<BlockPos> resolveItems(BlockPos center, int count, Predicate<BlockPos> predicate, Predicate<BlockPos> otherPredicate) {
        List<BlockPos> result = new ArrayList<>();
        for (BlockPos pos : BlockPos.iterate(center.add(-2, -1, -2), center.add(2, 1, 2))) {
            if (predicate.test(pos) && otherPredicate.test(pos)) {
                result.add(pos.toImmutable());
                if (result.size() >= count) {
                    break;
                }
            }
        }
        return result;
    }

    private BlockHitResult createNeighborEntry(BlockPos pos, Vec3d vec, double reach, boolean flag) {
        if (mc.player == null || mc.world == null) {
            return null;
        }
        BlockHitResult best = null;
        double bestDist = Double.MAX_VALUE;
        for (Direction side : Direction.values()) {
            Vec3d faceCenter = Vec3d.ofCenter(pos).add(net.minecraft.util.math.Vec3d.of(side.getVector()).multiply(0.5));
            if (vec.squaredDistanceTo(faceCenter) > reach * reach) {
                continue;
            }
            var hit = mc.world.raycast(new net.minecraft.world.RaycastContext(vec, faceCenter,
                    net.minecraft.world.RaycastContext.ShapeType.OUTLINE,
                    net.minecraft.world.RaycastContext.FluidHandling.NONE, mc.player));
            if (hit != null && hit.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK && hit.getSide() == side) {
                double d = vec.squaredDistanceTo(hit.getPos());
                if (d < bestDist) {
                    bestDist = d;
                    best = hit;
                }
            }
        }
        return best;
    }

    private boolean canPlace(BlockPos pos, BlockHitResult hit, net.minecraft.item.ItemStack stack) {
        if (hit == null || mc.player == null || mc.world == null || stack.isEmpty()) {
            return false;
        }
        return hit.getBlockPos().offset(hit.getSide()).equals(pos)
                && mc.world.getBlockState(pos).isReplaceable();
    }
}
