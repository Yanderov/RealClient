package realclient.module.impl.combat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Blocks;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.event.render.EventRender3D;
import realclient.event.player.EventMotion;
import realclient.zenith.ZWorldRender;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.impl.combat.aura.AttackAura;
import realclient.module.impl.combat.aura.AngleConnection;
import realclient.module.impl.combat.aura.MathAngle;
import realclient.module.impl.combat.aura.attack.StrikeManager;
import realclient.utils.friends.FriendStorage;

/**
 * Dimasik AutoTrap port: closes the nearest enemy in obsidian and hands the target to
 * AutoWebTrap/CrystalAura. Positions: horizontal ring above(0..1) then above(2) ring
 * then above(2) centre; reach-time 4.5; failed placements retry after 3 ticks.
 */
@IModule(name = "AutoTrap", description = "Закрывает противника обсидианом и передаёт цель AutoWebTrap и CrystalAura", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public class AutoTrap extends Module {
    private static AutoTrap instance;

    private final Map<BlockPos, Integer> map = new HashMap<>();
    private final Map<BlockPos, Integer> integerByKey = new HashMap<>();
    private final Map<BlockPos, Long> longByKey = new HashMap<>();
    private ClientWorld level;
    private ClientPlayerEntity player;
    private PlayerEntity currentPlayer;
    private BlockPos pos;
    private BlockHitResult neighborEntry;
    private int count = -1;
    private int total = -1;

    public AutoTrap() {
        instance = this;
    }

    public static AutoTrap getInstance() {
        return instance;
    }

    private void calculate() {
        if (this.level != mc.world || this.player != mc.player || mc.player != null && mc.player.age < this.total) {
            this.clear();
            this.level = mc.world;
            this.player = mc.player;
        }
        this.refresh();
        if (!this.isReady()) {
            this.total = mc.player.age;
            if (!this.isPlayerValid(this.currentPlayer)) {
                this.map.clear();
                this.integerByKey.clear();
                this.currentPlayer = mc.world.getPlayers().stream()
                    .filter(this::isPlayerValid)
                    .min(Comparator.comparingDouble(otherPlayer -> mc.player.squaredDistanceTo(otherPlayer)))
                    .orElse(null);
            }
            if (this.currentPlayer != null) {
                this.integerByKey.values().removeIf(otherCount -> otherCount <= this.total);
                this.map.entrySet().removeIf(entry -> {
                    if (this.isPosValid(entry.getKey()) && this.total - entry.getValue() < interpolate()) {
                        return false;
                    }
                    if (!mc.world.getBlockState(entry.getKey()).isOf(Blocks.OBSIDIAN)) {
                        this.integerByKey.put(entry.getKey(), this.total + 3);
                    }
                    return true;
                });
                if (this.select() >= 0 && this.map.isEmpty()) {
                    for (BlockPos otherPos : this.resolveItems()) {
                        if (this.isPosValid(otherPos) && !this.integerByKey.containsKey(otherPos)) {
                            BlockHitResult otherNeighborEntry = createNeighborEntry(otherPos, mc.player.getEyePos(), 4.5, false);
                            if (otherNeighborEntry != null) {
                                this.pos = otherPos;
                                this.neighborEntry = otherNeighborEntry;
                                AngleConnection.INSTANCE.setRotation(MathAngle.fromVec3d(otherNeighborEntry.getPos().subtract(mc.player.getEyePos())));
                                break;
                            }
                        }
                    }
                }
            }
        }
    }

    private void refresh() {
        this.pos = null;
        this.neighborEntry = null;
        this.count = -1;
    }

    private int select() {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getStack(i).isOf(Items.OBSIDIAN)) {
                return i;
            }
        }
        return -1;
    }

    private boolean isPlayerValid(PlayerEntity otherPlayer) {
        return mc.player != null
            && mc.world != null
            && otherPlayer != null
            && otherPlayer != mc.player
            && mc.world.getPlayers().contains(otherPlayer)
            && otherPlayer.isAlive()
            && !otherPlayer.isSpectator()
            && mc.player.squaredDistanceTo(otherPlayer) <= 36.0
            && !FriendStorage.isFriend(otherPlayer.getName().getString())
            && !isBot(otherPlayer);
    }

    private boolean isBot(PlayerEntity player) {
        return realclient.module.impl.combat.aura.AntiBot.shouldIgnore(player);
    }

    @Override
    public void onDisable() {
        this.clear();
        this.level = null;
        this.player = null;
        super.onDisable();
    }

    private void scanPost() {
        if (!this.isReady() && this.pos != null && this.count == mc.player.age) {
            try {
                int index = this.select();
                if (index < 0 || !this.isPosValid(this.pos)) {
                    return;
                }
                BlockHitResult hit = this.neighborEntry;
                if (hit == null || !canPlace(this.pos, hit, Items.OBSIDIAN.getDefaultStack())) {
                    return;
                }
                if (index >= 0) {
                    if (mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit).isAccepted()
                        && mc.world.getBlockState(this.pos).isOf(Blocks.OBSIDIAN)) {
                        this.map.put(this.pos, mc.player.age);
                        this.longByKey.put(this.pos, System.nanoTime());
                        mc.player.swingHand(Hand.MAIN_HAND);
                        return;
                    }
                    this.integerByKey.put(this.pos, mc.player.age + 3);
                    return;
                }
            } finally {
                this.refresh();
            }
        }
    }

    private void clear() {
        this.refresh();
        this.map.clear();
        this.integerByKey.clear();
        this.longByKey.clear();
        this.currentPlayer = null;
        this.total = -1;
    }

    private boolean isReady() {
        return mc.player == null
            || mc.world == null
            || mc.interactionManager == null
            || !mc.player.isAlive()
            || mc.player.isSpectator()
            || mc.player.isUsingItem()
            || mc.currentScreen != null
            || aimbotActive();
    }

    private boolean aimbotActive() {
        AimBot aimBot = realclient.RealClient.get == null || realclient.RealClient.get.manager == null
                ? null : realclient.RealClient.get.manager.get(AimBot.class);
        return aimBot != null && aimBot.enable && mc.player != null && mc.player.isUsingItem();
    }

    private boolean isPosValid(BlockPos otherPos) {
        if (this.isPlayerValid(this.currentPlayer) && mc.world.getBlockState(otherPos).isReplaceable()) {
            if (crystalAuraActive() && otherPos.getY() <= this.currentPlayer.getBlockPos().getY()) {
                return false;
            } else {
                Box box = new Box(otherPos);
                if (box.intersects(mc.player.getBoundingBox())
                    || box.intersects(this.currentPlayer.getBoundingBox())
                    || box.intersects(resolveBounds(mc.player, 2))) {
                    return false;
                } else {
                    return mc.world.isSpaceEmpty(mc.player, box) && mc.world.getOtherEntities(mc.player, box).isEmpty()
                        ? eyeDistSqr(mc.player.getEyePos(), otherPos) <= 20.25
                        : false;
                }
            }
        } else {
            return false;
        }
    }

    private boolean crystalAuraActive() {
        CrystalAura crystalAura = realclient.RealClient.get == null || realclient.RealClient.get.manager == null
                ? null : realclient.RealClient.get.manager.get(CrystalAura.class);
        return crystalAura != null && crystalAura.enable;
    }

    private List<BlockPos> resolveItems() {
        if (!this.isPlayerValid(this.currentPlayer)) {
            return List.of();
        }
        LinkedHashSet<BlockPos> set = new LinkedHashSet<>();
        BlockPos otherPos = this.currentPlayer.getBlockPos();
        int index = crystalAuraActive() ? 1 : 0;
        for (int i = index; i <= 1; i++) {
            for (Direction direction : Direction.Type.HORIZONTAL) {
                set.add(otherPos.offset(direction).up(i));
            }
        }
        for (Direction otherDirection : Direction.Type.HORIZONTAL) {
            set.add(otherPos.offset(otherDirection).up(2));
        }
        set.add(otherPos.up(2));
        return new ArrayList<>(set);
    }

    public boolean isValid() {
        return this.resolvePlayer() != null && (this.pos != null || !this.map.isEmpty());
    }

    private void onMotionEvent(EventMotion motionEvent) {
        this.count = -1;
        if (!this.isReady() && this.pos != null && this.neighborEntry != null) {
            BlockHitResult hit = createNeighborEntry(this.pos, mc.player.getEyePos(), 4.5, false);
            if (hit != null) {
                this.neighborEntry = hit;
                AngleConnection.INSTANCE.setRotation(MathAngle.fromVec3d(hit.getPos().subtract(mc.player.getEyePos())));
                this.count = mc.player.age;
                this.scanPost();
            }
        }
    }

    public PlayerEntity resolvePlayer() {
        return this.enable && this.isPlayerValid(this.currentPlayer) ? this.currentPlayer : null;
    }

    @Override
    public void onEnable() {
        this.clear();
        this.level = mc.world;
        this.player = mc.player;
        super.onEnable();
    }

    @EventInit(55)
    public void onPlayerTick(EventUpdate event) {
        this.calculate();
    }

    @EventInit(-100)
    public void onMotion(EventMotion event) {
        this.onMotionEvent(event);
    }

    private static double eyeDistSqr(net.minecraft.util.math.Vec3d vec, BlockPos pos) {
        return vec.squaredDistanceTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }

    private static Box resolveBounds(ClientPlayerEntity player, int ticks) {
        var pos = player.getEntityPos().add(player.getVelocity().multiply(ticks));
        return player.getBoundingBox().offset(pos.x - player.getX(), pos.y - player.getY(), pos.z - player.getZ());
    }

    private int interpolate() {
        if (mc.player != null && mc.getNetworkHandler() != null) {
            var playerInfo = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            int count = playerInfo == null ? 0 : Math.max(0, playerInfo.getLatency());
            return MathHelper.clamp(12 + (count + 49) / 50 * 2, 12, 60);
        } else {
            return 20;
        }
    }

    private BlockHitResult createNeighborEntry(BlockPos pos, net.minecraft.util.math.Vec3d vec, double reach, boolean flag) {
        if (mc.player == null || mc.world == null) {
            return null;
        }
        Vec3dTarget best = null;
        double bestDist = Double.MAX_VALUE;
        Box box = new Box(pos);
        for (Direction side : Direction.values()) {
            Vec3d faceCenter = net.minecraft.util.math.Vec3d.ofCenter(pos).add(net.minecraft.util.math.Vec3d.of(side.getVector()).multiply(0.5));
            if (vec.squaredDistanceTo(faceCenter) > reach * reach) {
                continue;
            }
            var hit = mc.world.raycast(new net.minecraft.world.RaycastContext(vec, faceCenter,
                    net.minecraft.world.RaycastContext.ShapeType.OUTLINE,
                    net.minecraft.world.RaycastContext.FluidHandling.NONE, mc.player));
            if (hit != null && hit.getType() == HitResult.Type.BLOCK && hit.getSide() == side) {
                double d = vec.squaredDistanceTo(hit.getPos());
                if (d < bestDist) {
                    bestDist = d;
                    best = new Vec3dTarget(pos, side, hit.getPos(), hit.isInsideBlock());
                }
            }
        }
        return best == null ? null : new BlockHitResult(best.hitVec, best.side, best.neighbor, best.inside);
    }

    private record Vec3dTarget(BlockPos neighbor, Direction side, net.minecraft.util.math.Vec3d hitVec, boolean inside) {
    }

    private boolean canPlace(BlockPos pos, BlockHitResult hit, net.minecraft.item.ItemStack stack) {
        if (hit == null || mc.player == null || mc.world == null || stack.isEmpty()) {
            return false;
        }
        return hit.getBlockPos().offset(hit.getSide()).equals(pos)
                && mc.world.getBlockState(pos).isReplaceable();
    }

    public static boolean auraAttackReady() {
        StrikeManager manager = null;
        AttackAura aura = AttackAura.getInstance();
        return aura != null && aura.isEnabled() && aura.getAttackHandlerRaw() != null && aura.getAttackHandlerRaw().canAttack(aura.getConfig(), 0);
    }

    @SuppressWarnings("unused")
    private Predicate<BlockPos> posPredicate() {
        return this::isPosValid;
    }
    /** Source onRender3DEvent (Xray quads+lines) -> ZWorldRender boxes. */
    @EventInit
    public void onRender3D(EventRender3D event) {
        if (this.level == mc.world && this.player == mc.player && mc.player != null) {
            long time = System.nanoTime();
            this.longByKey.entrySet().removeIf(entry -> time - entry.getValue() > 400000000L);
            java.util.Map<BlockPos, Long> otherMap = new HashMap<>(this.longByKey);
            if (this.pos != null) {
                otherMap.putIfAbsent(this.pos, time - 80000000L);
            }
            otherMap.forEach((otherPos, otherTime) -> {
                float value = (float) (time - otherTime) / 1000000.0F;
                float delta = Math.min(1.0F, value / 80.0F);
                float alpha = 1.0F - Math.max(0.0F, (value - 180.0F) / 220.0F);
                double scale = 0.25 + 0.25 * delta;
                double offset = otherPos.getX() + 0.5;
                double factor = otherPos.getY() + 0.5;
                double ratio = otherPos.getZ() + 0.5;
                int argb = ZWorldRender.multiplyAlpha(0xFFFFFFFF, 0.25F * delta * alpha);
                ZWorldRender.queue(new Box(offset - scale, factor - scale, ratio - scale, offset + scale, factor + scale, ratio + scale), argb);
            });
        }
    }

}
