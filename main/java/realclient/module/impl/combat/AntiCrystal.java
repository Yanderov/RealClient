package realclient.module.impl.combat;

import java.util.HashMap;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Blocks;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDeltaUpdateS2CPacket;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.BlockBreakingEvent;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventUpdate;
import realclient.event.render.EventRender3D;
import realclient.zenith.ZWorldRender;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.impl.combat.aura.AttackAura;
import realclient.module.impl.combat.aura.AngleConnection;

/**
 * Dimasik AntiCrystal port: covers dangerous obsidian bases (enemy crystal spots)
 * with planks/obsidian from the hotbar before enemies can place crystals on them.
 * Scan volume: x/z ±5, y -3..+2 around the player; reach gate 36 (6 blocks squared);
 * recent-obsidian priority bonus +1000; green placement fade over 350ms.
 */
@IModule(name = "AntiCrystal", description = "Blocks dangerous obsidian from crystal placement", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public class AntiCrystal extends Module {
    private final ModeSetting typeBloka = new ModeSetting("Block Type", "Planks", "Planks", "Obsidian");
    private final Map<BlockPos, Integer> map = new HashMap<>();
    private final Map<BlockPos, Long> longByKey = new HashMap<>();
    private final Map<BlockPos, Long> longTable = new HashMap<>();
    private ClientWorld level;
    private Object obj;
    private int count = -1;
    private int total = -1;
    private BlockPos pos;
    private BlockHitResult neighborEntry;
    private boolean enabled;

    public AntiCrystal() {
        this.addSettings(typeBloka);
    }

    private record NeighborPos(BlockPos neighbor, Direction side, Vec3d hitVec, boolean inside) {
    }

    private void refresh() {
        this.pos = null;
        this.neighborEntry = null;
        this.total = -1;
    }

    @EventInit
    public void onPacketReceiveEvent(EventPacket event) {
        if (event.isReceive()
                && (event.getPacket() instanceof BlockUpdateS2CPacket
                        || event.getPacket() instanceof ChunkDeltaUpdateS2CPacket)) {
            ClientWorld otherLevel = mc.world;
            if (otherLevel != null) {
                long time = System.nanoTime();
                mc.execute(() -> {
                    if (this.enable && otherLevel == mc.world && System.nanoTime() - time < 500000000L) {
                        this.clear();
                        if (event.getPacket() instanceof BlockUpdateS2CPacket updatePacket) {
                            this.applyLevel(otherLevel, updatePacket.getPos(), updatePacket.getState(), time);
                        } else if (event.getPacket() instanceof ChunkDeltaUpdateS2CPacket deltaPacket) {
                            deltaPacket.visitUpdates((otherPos, state) -> this.applyLevel(otherLevel, otherPos, state, time));
                        }
                    }
                });
            }
        }
    }

    private boolean isPosValid(BlockPos otherPos) {
        BlockPos nextPos = otherPos.up();
        return (mc.world.getBlockState(otherPos).isOf(Blocks.OBSIDIAN) || mc.world.getBlockState(otherPos).isOf(Blocks.BEDROCK))
            && mc.world.getBlockState(nextPos).isAir()
            && !new Box(nextPos).intersects(mc.player.getBoundingBox())
            && !mc.world.isSpaceEmpty(mc.player, new Box(nextPos));
    }

    private NeighborPos computeNeighborEntry(BlockPos otherPos, Vec3d vec, ItemStack stack) {
        if (mc.player == null || mc.world == null) {
            return null;
        }
        Vec3d from = vec;
        Vec3d to = Vec3d.ofCenter(otherPos.up());
        var hit = mc.world.raycast(new net.minecraft.world.RaycastContext(from, to,
                net.minecraft.world.RaycastContext.ShapeType.OUTLINE,
                net.minecraft.world.RaycastContext.FluidHandling.NONE, mc.player));
        if (hit == null || hit.getType() != net.minecraft.util.hit.HitResult.Type.BLOCK) {
            return null;
        }
        BlockPos clicked = hit.getBlockPos();
        if (!clicked.equals(otherPos)) {
            return null;
        }
        return new NeighborPos(hit.getBlockPos(), hit.getSide(), hit.getPos(), hit.isInsideBlock());
    }

    private boolean isValid() {
        return mc.player == null
            || mc.world == null
            || mc.interactionManager == null
            || !mc.player.isAlive()
            || mc.player.isSpectator()
            || mc.player.isUsingItem()
            || !this.calculate();
    }

    private boolean calculate() {
        return mc.world.getPlayers().stream()
            .anyMatch(player -> player != mc.player && player.isAlive() && !player.isSpectator() && mc.player.squaredDistanceTo(player) <= 64.0);
    }

    private void scanPost() {
        if (!this.isValid()
            && this.pos != null
            && this.total == mc.player.age) {
            try {
                if (!this.isPosValid(this.pos) || this.calculatePos(this.pos, resolveBounds(mc.player, 2)) <= 0.0F) {
                    return;
                }
                int index = this.select();
                if (index < 0) {
                    return;
                }
                ItemStack stack = mc.player.getInventory().getStack(index);
                BlockHitResult hit = this.neighborEntry;
                if (hit == null) {
                    return;
                }
                if (mc.interactionManager.isBreakingBlock()) {
                    mc.interactionManager.cancelBlockBreaking();
                }
                if (stack.getItem() instanceof BlockItem) {
                    var result = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
                    boolean flag = mc.world.getBlockState(this.pos.up()).isOf(((BlockItem) stack.getItem()).getBlock());
                    if (flag) {
                        this.map.put(this.pos, mc.player.age + interpolate());
                    }
                    if (result.isAccepted()) {
                        mc.player.swingHand(Hand.MAIN_HAND);
                        this.longByKey.put(this.pos.up(), System.nanoTime());
                    }
                }
            } finally {
                this.refresh();
            }
        }
    }

    private int select() {
        boolean flag = this.typeBloka.is("Planks");
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.getItem() instanceof BlockItem && (flag ? stack.isIn(net.minecraft.registry.tag.ItemTags.PLANKS) : stack.isOf(Items.OBSIDIAN))) {
                return i;
            }
        }
        return -1;
    }

    private void applyLevel(ClientWorld otherLevel, BlockPos otherPos, net.minecraft.block.BlockState state, long time) {
        if (!state.isOf(Blocks.OBSIDIAN)) {
            this.longTable.remove(otherPos);
        } else if (mc.player != null
            && mc.player.getEyePos().squaredDistanceTo(Vec3d.ofCenter(otherPos.up())) <= 36.0
            && !otherLevel.getBlockState(otherPos).isOf(Blocks.OBSIDIAN)) {
            this.longTable.put(otherPos.toImmutable(), time);
            this.map.remove(otherPos);
        }
    }

    private void clear() {
        if (this.level != mc.world || this.obj != mc.player || mc.player != null && mc.player.age < this.count) {
            this.map.clear();
            this.longByKey.clear();
            this.longTable.clear();
            this.level = mc.world;
            this.obj = mc.player;
            this.count = mc.player == null ? -1 : mc.player.age;
        }
    }

    private float calculatePos(BlockPos otherPos, Box box) {
        if (new Box(otherPos.up()).intersects(box)) {
            return 0.0F;
        } else {
            Vec3d vec = Vec3d.ofCenter(otherPos.up(), 0.0);
            double value = Math.min(distToSqr(vec, mc.player.getBoundingBox()), distToSqr(vec, box));
            if (!(value > 6.25) && !(otherPos.getY() > mc.player.getY())) {
                float delta = Math.max(6.0F, 0.0F);
                float alpha = mc.player.getHealth() + mc.player.getAbsorptionAmount();
                return !(delta > 0.0F) || !(delta >= 6.0F) && !(delta >= alpha - 1.0F) ? 0.0F : delta;
            } else {
                return 0.0F;
            }
        }
    }

    private static double distToSqr(Vec3d vec, Box box) {
        return vec.squaredDistanceTo(MathHelper.clamp(vec.x, box.minX, box.maxX),
                MathHelper.clamp(vec.y, box.minY, box.maxY),
                MathHelper.clamp(vec.z, box.minZ, box.maxZ));
    }

    /** AutoTrapState.resolveBounds equivalent: predicted player box two ticks ahead. */
    private static Box resolveBounds(ClientPlayerEntity player, int ticks) {
        Vec3d pos = player.getEntityPos().add(player.getVelocity().multiply(ticks));
        return player.getBoundingBox().offset(pos.x - player.getX(), pos.y - player.getY(), pos.z - player.getZ());
    }

    /** PendingPredictionState.interpolate(): ping-based placement cooldown clamp(12 + (ping+49)/50*2, 12, 60). */
    private int interpolate() {
        if (mc.player != null && mc.getNetworkHandler() != null) {
            var playerInfo = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            int count = playerInfo == null ? 0 : Math.max(0, playerInfo.getLatency());
            return MathHelper.clamp(12 + (count + 49) / 50 * 2, 12, 60);
        } else {
            return 20;
        }
    }

    @Override
    public void onDisable() {
        this.refresh();
        this.map.clear();
        this.longByKey.clear();
        this.longTable.clear();
        this.level = null;
        this.obj = null;
        this.count = -1;
        super.onDisable();
    }

    @EventInit
    public void onBreaking(BlockBreakingEvent event) {
        // Dimasik stops the current destroy before placing (isDestroying check in scanPost).
        if (mc.interactionManager != null && mc.interactionManager.isBreakingBlock()) {
            mc.interactionManager.cancelBlockBreaking();
        }
    }

    @EventInit(100)
    public void onPlayerTickEvent(EventUpdate event) {
        this.refresh();
        this.clear();
        long time = System.nanoTime();
        this.longTable.values().removeIf(otherTime -> time - otherTime >= 500000000L);
        if (!this.isValid()) {
            int index = this.select();
            if (index >= 0) {
                ItemStack stack = mc.player.getInventory().getStack(index);
                this.count = mc.player.age;
                this.map.values().removeIf(otherCount -> otherCount <= this.count);
                Vec3d vec = mc.player.getEyePos();
                Box box = resolveBounds(mc.player, 2);
                double value = -Double.MAX_VALUE;
                BlockPos otherPos = mc.player.getBlockPos();
                for (BlockPos nextPos : BlockPos.iterate(otherPos.add(-5, -3, -5), otherPos.add(5, 2, 5))) {
                    if (!this.map.containsKey(nextPos) && !(vec.squaredDistanceTo(Vec3d.ofCenter(nextPos.up())) > 36.0) && this.isPosValid(nextPos)) {
                        float delta = this.calculatePos(nextPos, box);
                        if (!(delta <= 0.0F)) {
                            double alpha = delta + (this.longTable.containsKey(nextPos) ? 1000 : 0);
                            if (!(alpha <= value)) {
                                NeighborPos otherNeighborEntry = this.computeNeighborEntry(nextPos, vec, stack);
                                if (otherNeighborEntry != null) {
                                    value = alpha;
                                    this.pos = nextPos.toImmutable();
                                    this.neighborEntry = new BlockHitResult(otherNeighborEntry.hitVec(), otherNeighborEntry.side(), otherNeighborEntry.neighbor(), otherNeighborEntry.inside());
                                }
                            }
                        }
                    }
                }
                if (this.neighborEntry != null) {
                    AngleConnection.INSTANCE.setRotation(realclient.module.impl.combat.aura.MathAngle.fromVec3d(
                            this.neighborEntry.getPos().subtract(vec)));
                    this.total = mc.player.age;
                    if (mc.getNetworkHandler() != null) {
                        mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                                mc.player.getYaw(), mc.player.getPitch(), mc.player.isOnGround(), mc.player.horizontalCollision));
                    }
                    this.enabled = true;
                    try {
                        this.scanPost();
                    } finally {
                        this.enabled = false;
                    }
                }
            }
        }
    }
    /** Source onRender3DEvent (XrayRenderPipeline quads) -> ZWorldRender boxes. */
    @EventInit
    public void onRender3D(EventRender3D event) {
        if (mc.world != null && mc.world == this.level && mc.player == this.obj) {
            long time = System.nanoTime();
            this.longByKey.entrySet().removeIf(entry -> time - entry.getValue() >= 350000000L);
            this.longByKey.forEach((otherPos, otherTime) -> {
                float value = (float) (time - otherTime) / 1000000.0F;
                float delta = Math.min(1.0F, value / 80.0F);
                float alpha = 1.0F - (1.0F - delta) * (1.0F - delta) * (1.0F - delta);
                float scale = 1.0F - Math.max(0.0F, Math.min(1.0F, (value - 150.0F) / 200.0F));
                double offset = (0.5 + 0.5 * alpha) * 0.5;
                double factor = otherPos.getX() + 0.5;
                double ratio = otherPos.getY() + 0.5;
                double dist = otherPos.getZ() + 0.5;
                int argb = ZWorldRender.multiplyAlpha(0xFF41FF64, 0.42F * alpha * scale);
                ZWorldRender.queue(new Box(factor - offset, ratio - offset, dist - offset, factor + offset, ratio + offset, dist + offset), argb);
            });
        }
    }

}
