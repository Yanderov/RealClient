package realclient.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDeltaUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.network.packet.c2s.play.HandSwingC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.s2c.play.BlockEventS2CPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.RaycastContext;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventPacketPostSend;
import realclient.event.impl.EventUpdate;
import realclient.event.player.EventMotion;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.combat.aura.AttackAura;

/**
 * Dimasik WallActionBypass port: tries to place blocks, attack crystals and dig
 * behind a wall by shifting the player feet to a computed position, sending a
 * position+rotation packet, then the action packet, then restoring.
 * Modes: Синхронизация позиции (send real shift, wait tikiDoDeistviya ticks),
 * Поворот предметом (offhand totem use-item rotation packet),
 * Сдвиг позиции (immediate shift+action+restore in the same tick).
 */
@IModule(name = "WallActionBypass", description = "Пробует установку, атаку кристаллов и копание за преградой", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class WallActionBypass extends Module {
    private int count;
    private int total;
    private int limit = -1;
    private float value;
    private float amount;
    private Vec3d vec;
    private BlockPos pos;
    private TargetCandidate targetCandidate;
    private AttemptEntry attemptEntry;
    private BlockHitResult blockHitResult;
    private Item item;
    private final ModeSetting sposob = new ModeSetting(
        "Способ", "Синхронизация позиции", "Синхронизация позиции", "Поворот предметом", "Сдвиг позиции");
    private final SliderSetting tikiDoDeistviya = new SliderSetting("Тики до действия", 2.0, 1.0, 10.0, 1.0)
        .hidden(() -> sposob.is("Синхронизация позиции"));
    private final BooleanSetting diagnostika = new BooleanSetting("Диагностика", false);
    private Packet<?> packet;
    private FeetEntry feetEntry;
    private Object obj;
    private Object object;
    private ClientPlayerEntity player;
    private Item itemValue;
    private int ticks;
    private int delay;
    private int interval;
    private int duration = -1;
    private boolean enabled;

    public WallActionBypass() {
        this.addSettings(sposob, tikiDoDeistviya, diagnostika);
    }

    private void dispatch(String text) {
        if (mc.player != null) {
            mc.player.sendMessage(net.minecraft.text.Text.literal(text), false);
        }
    }

    void tick() {
        this.attemptEntry = null;
        this.blockHitResult = null;
        this.item = null;
    }

    private boolean isVecValid(Vec3d otherVec, Vec3d nextVec) {
        return otherVec.squaredDistanceTo(nextVec) > mc.player.getEntityInteractionRange() * mc.player.getEntityInteractionRange()
            ? false
            : mc.world.raycast(new RaycastContext(otherVec, nextVec, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player)).getType() == HitResult.Type.MISS;
    }

    private boolean isVecValid(Vec3d otherVec, Vec3d nextVec, BlockPos otherPos) {
        return this.isVecValid(otherVec, nextVec, otherPos, null);
    }

    private boolean isVecValid(Vec3d otherVec, Vec3d nextVec, BlockPos otherPos, Direction direction) {
        Vec3d prevVec = nextVec.subtract(otherVec);
        double delta = mc.player.getBlockInteractionRange();
        if (!(prevVec.lengthSquared() < 1.0E-6) && !(prevVec.lengthSquared() > delta * delta)) {
            BlockHitResult hit = mc.world.raycast(new RaycastContext(otherVec, nextVec.add(prevVec.normalize().multiply(0.06)), RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, mc.player));
            return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(otherPos) && (direction == null || hit.getSide() == direction);
        } else {
            return false;
        }
    }

    private FeetEntry computeFeetEntry(BlockPos otherPos, Direction direction) {
        Vec3d otherVec = mc.player.getEntityPos();
        FeetEntry otherFeetEntry = null;
        double delta = Double.MAX_VALUE;
        Vec3d nextVec = Vec3d.ofCenter(otherPos).add(Vec3d.of(direction.getVector()).multiply(0.5));
        double[] doubles = new double[]{-2.0, -1.0, -0.4, 0.0, 0.4, 1.0, 2.0};
        for (double alpha : doubles) {
            for (double scale : doubles) {
                for (int i = -1; i <= 3; i++) {
                    Vec3d prevVec = new Vec3d(otherPos.getX() + 0.5 + alpha, otherPos.getY() + i, otherPos.getZ() + 0.5 + scale);
                    double offset = otherVec.squaredDistanceTo(prevVec);
                    if (!(offset > 16.0)
                        && !(offset >= delta)
                        && mc.world.isSpaceEmpty(mc.player, mc.player.getBoundingBox().offset(prevVec.subtract(otherVec)))) {
                        Vec3d curVec = prevVec.add(0.0, mc.player.getStandingEyeHeight(), 0.0);
                        if (this.isVecValid(curVec, nextVec, otherPos, direction)) {
                            otherFeetEntry = new FeetEntry(prevVec, curVec, nextVec, direction);
                            delta = offset;
                        }
                    }
                }
            }
        }
        return otherFeetEntry;
    }

    private FeetEntry computeFeetEntry(EndCrystalEntity endCrystal) {
        Vec3d otherVec = mc.player.getEntityPos();
        Vec3d nextVec = endCrystal.getBoundingBox().getCenter();
        FeetEntry otherFeetEntry = null;
        double delta = Double.MAX_VALUE;
        double[] doubles = new double[]{-2.0, -1.0, -0.4, 0.0, 0.4, 1.0, 2.0};
        for (double alpha : doubles) {
            for (double scale : doubles) {
                for (int i = -1; i <= 2; i++) {
                    Vec3d prevVec = new Vec3d(nextVec.x + alpha, endCrystal.getY() + i, nextVec.z + scale);
                    double offset = otherVec.squaredDistanceTo(prevVec);
                    if (!(offset > 16.0)
                        && !(offset >= delta)
                        && mc.world.isSpaceEmpty(mc.player, mc.player.getBoundingBox().offset(prevVec.subtract(otherVec)))) {
                        Vec3d curVec = prevVec.add(0.0, mc.player.getStandingEyeHeight(), 0.0);
                        Box box = endCrystal.getBoundingBox().contract(0.01);
                        Vec3d tmpVec = new Vec3d(
                            MathHelper.clamp(curVec.x, box.minX, box.maxX), MathHelper.clamp(curVec.y, box.minY, box.maxY), MathHelper.clamp(curVec.z, box.minZ, box.maxZ)
                        );
                        if (curVec.squaredDistanceTo(tmpVec) < 1.0E-6) {
                            tmpVec = nextVec;
                        }
                        if (this.isVecValid(curVec, tmpVec)) {
                            otherFeetEntry = new FeetEntry(prevVec, curVec, tmpVec, Direction.UP);
                            delta = offset;
                        }
                    }
                }
            }
        }
        return otherFeetEntry;
    }

    private void send(Packet<?> packet) {
        if (mc.getNetworkHandler() != null) {
            mc.getNetworkHandler().sendPacket(packet);
        }
    }

    private void apply() {
        if (this.isValid() && this.vec != null) {
            Vec3d otherVec = this.vec;
            this.send(new net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket.Full(
                otherVec.x, otherVec.y, otherVec.z, this.value, this.amount, mc.player.isOnGround(), mc.player.horizontalCollision));
        }
        this.refresh();
        if (mc.player != null) {
            this.count = mc.player.age + 10;
        }
    }

    private boolean isValid() {
        return mc.player == this.player && mc.world == this.obj && mc.getNetworkHandler() == this.object && mc.player != null;
    }

    public boolean isReady() {
        return this.feetEntry != null;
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

    private void sendShift() {
        Vec3d otherVec = this.feetEntry.hit().subtract(this.feetEntry.eye());
        float delta = (float) Math.toDegrees(Math.atan2(otherVec.z, otherVec.x)) - 90.0F;
        float alpha = (float) (-Math.toDegrees(Math.atan2(otherVec.y, otherVec.horizontalLength())));
        Vec3d nextVec = this.feetEntry.feet();
        boolean flag = !mc.world.isSpaceEmpty(mc.player, mc.player.getBoundingBox().offset(nextVec.subtract(mc.player.getEntityPos())).offset(0.0, -0.05, 0.0));
        this.send(new net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket.Full(
            nextVec.x, nextVec.y, nextVec.z, delta, alpha, flag, false));
    }

    private void handle() {
        if (this.isValid() && mc.player.isAlive()) {
            if (this.vec != null) {
                mc.player.setPosition(this.vec.x, this.vec.y, this.vec.z);
                mc.player.setVelocity(Vec3d.ZERO);
            }
            if (mc.player.getInventory().getSelectedSlot() != this.ticks) {
                this.apply();
            } else {
                if (!this.enabled) {
                    if (mc.player.age < this.delay) {
                        return;
                    }
                    if (this.packet instanceof PlayerInteractBlockC2SPacket onPacket) {
                        if (mc.player.getStackInHand(onPacket.getHand()).getItem() != this.itemValue
                            || !this.isVecValid(this.feetEntry.eye(), this.feetEntry.hit(), onPacket.getBlockHitResult().getBlockPos(), this.feetEntry.face())) {
                            this.apply();
                            return;
                        }
                    } else if (mc.world.getEntityById(this.duration) == null
                        || !mc.world.getEntityById(this.duration).isAlive()
                        || !this.isVecValid(this.feetEntry.eye(), this.feetEntry.hit())) {
                        this.apply();
                        return;
                    }
                    this.sendShift();
                    Packet<?> otherPacket = scanPacket(
                        (float) Math.toDegrees(Math.atan2(this.feetEntry.hit().z - this.feetEntry.eye().z, this.feetEntry.hit().x - this.feetEntry.eye().x)) - 90.0F,
                        (float) (-Math.toDegrees(Math.atan2(this.feetEntry.hit().y - this.feetEntry.eye().y, this.feetEntry.hit().subtract(this.feetEntry.eye()).horizontalLength()))));
                    if (otherPacket != null) {
                        this.send(otherPacket);
                    }
                    this.send(this.packet);
                    this.enabled = true;
                    if (this.diagnostika.get()) {
                        System.out.println("[WallActionBypass] action-dispatched tick=" + mc.player.age + " packet=" + this.packet.getClass().getSimpleName());
                    }
                }
                boolean flag = this.duration >= 0
                    ? mc.world.getEntityById(this.duration) == null || !mc.world.getEntityById(this.duration).isAlive()
                    : this.targetCandidate != null
                        && (this.targetCandidate.active
                            ? !mc.world.getEntitiesByClass(EndCrystalEntity.class, new Box(this.targetCandidate.blockPos), e -> true).isEmpty()
                            : this.targetCandidate.block != null && this.targetCandidate.ready && mc.world.getBlockState(this.targetCandidate.blockPos).isOf(this.targetCandidate.block));
                if (flag || mc.player.age >= this.interval) {
                    if (this.diagnostika.get()) {
                        this.dispatch(flag ? "Действие подтверждено сервером" : "Нет подтверждения действия");
                    }
                    this.apply();
                }
            }
        } else {
            this.refresh();
        }
    }

    private void refresh() {
        this.feetEntry = null;
        this.packet = null;
        this.vec = null;
        this.player = null;
        this.obj = this.object = null;
        this.itemValue = null;
        this.duration = -1;
        this.enabled = false;
        this.limit = -1;
    }

    private static Packet<?> scanPacket(float value, float delta) {
        // Dimasik WallActionBypassState.scanPacket: offhand-totem gate + sequenced use-item packet.
        return WallActionBypassState.scanPacket(value, delta);
    }

    @EventInit
    public void onPacketReceive(EventPacket event) {
        if (!event.isReceive()) return;
        if (this.targetCandidate != null) {
            if (event.getPacket() instanceof net.minecraft.network.packet.s2c.play.PlayerActionResponseS2CPacket ackPacket
                && ackPacket.sequence() >= this.targetCandidate.elapsed) {
                this.targetCandidate.running = true;
            }
            if (event.getPacket() instanceof net.minecraft.network.packet.s2c.play.ChunkDataS2CPacket) {
                // block updates arrive via ChunkDelta/BlockUpdate below
            }
            if (event.getPacket() instanceof BlockUpdateS2CPacket updatePacket && updatePacket.getPos().equals(this.targetCandidate.blockPos)) {
                this.targetCandidate.ready = true;
                this.targetCandidate.text = updatePacket.getState().getBlock().toString();
            }
            if (event.getPacket() instanceof ChunkDeltaUpdateS2CPacket deltaPacket) {
                deltaPacket.visitUpdates((pos, state) -> {
                    if (pos.equals(this.targetCandidate.blockPos)) {
                        this.targetCandidate.ready = true;
                        this.targetCandidate.text = state.getBlock().toString();
                    }
                });
            }
        }
        if (event.getPacket() instanceof PlayerPositionLookS2CPacket) {
            if (this.isReady()) {
                if (this.diagnostika.get()) {
                    System.out.println("[WallActionBypass] correction stage=" + (this.enabled ? "after-action" : "before-action")
                        + " shift=" + this.feetEntry.feet().subtract(this.vec)
                        + " ticksUntilAction=" + (this.delay - mc.player.age));
                    this.dispatch("Сервер отклонил сдвиг, действие отменено");
                }
                this.refresh();
            }
            if (this.targetCandidate != null) {
                this.targetCandidate.visible = true;
            }
            this.vec = null;
            this.limit = -1;
            this.total = 100;
            this.pos = null;
        }
    }

    private void applyFeetEntry(FeetEntry otherFeetEntry, EventPacket packetSendEvent, Packet<?> otherPacket) {
        packetSendEvent.cancel();
        if (mc.player != null && mc.getNetworkHandler() != null) {
            this.feetEntry = otherFeetEntry;
            this.packet = otherPacket;
            this.player = mc.player;
            this.obj = mc.world;
            this.object = mc.getNetworkHandler();
            this.ticks = mc.player.getInventory().getSelectedSlot();
            this.itemValue = otherPacket instanceof PlayerInteractBlockC2SPacket onPacket ? mc.player.getStackInHand(onPacket.getHand()).getItem() : null;
            this.duration = otherPacket instanceof PlayerInteractEntityC2SPacket attackPacket ? ((realclient.mixin.PlayerInteractEntityC2SPacketMixin) (Object) attackPacket).realclient$getEntityId() : -1;
            this.enabled = false;
            this.delay = mc.player.age + this.tikiDoDeistviya.get().intValue();
            this.interval = this.delay + interpolate();
            this.vec = mc.player.getEntityPos();
            this.value = mc.player.getYaw();
            this.amount = mc.player.getPitch();
            this.limit = -1;
            this.sendShift();
        }
    }

    private void applyFeetEntry(FeetEntry otherFeetEntry, EventPacket packetSendEvent, Packet<?> otherPacket, boolean flag) {
        if (flag && this.sposob.is("Синхронизация позиции")) {
            this.applyFeetEntry(otherFeetEntry, packetSendEvent, otherPacket);
        } else {
            Vec3d otherVec = mc.player.getEntityPos();
            this.value = mc.player.getYaw();
            this.amount = mc.player.getPitch();
            this.limit = mc.player.age + 1;
            Vec3d nextVec = otherFeetEntry.hit().subtract(otherFeetEntry.eye());
            float delta = (float) (Math.toDegrees(Math.atan2(nextVec.z, nextVec.x)) - 90.0);
            float alpha = (float) (-Math.toDegrees(Math.atan2(nextVec.y, nextVec.horizontalLength())));
            packetSendEvent.cancel();
            boolean active = !mc.world.isSpaceEmpty(mc.player, mc.player.getBoundingBox().offset(otherFeetEntry.feet().subtract(otherVec)).offset(0.0, -0.05, 0.0));
            this.send(new net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket.Full(
                otherFeetEntry.feet().x, otherFeetEntry.feet().y, otherFeetEntry.feet().z, delta, alpha, active, false));
            this.send(otherPacket);
            if (this.diagnostika.get()) {
                System.out.println("[WallActionBypass] action-dispatched method=" + this.sposob.get()
                    + " shift=" + otherFeetEntry.feet().subtract(otherVec)
                    + " packet=" + otherPacket.getClass().getSimpleName());
            }
            if (flag) {
                this.vec = otherVec;
            } else {
                this.send(new net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket.Full(
                    otherVec.x, otherVec.y, otherVec.z, delta, alpha, mc.player.isOnGround(), mc.player.horizontalCollision));
            }
        }
    }

    @EventInit
    public void onPacketSend(EventPacket event) {
        if (!event.isSend()) return;
        if (this.isReady()) {
            if (event.getPacket() instanceof net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket
                || event.getPacket() instanceof PlayerInteractBlockC2SPacket
                || event.getPacket() instanceof PlayerInteractEntityC2SPacket) {
                event.cancel();
            }
        } else {
            boolean flag = this.sposob.is("Поворот предметом");
            if (flag) {
                if (mc.player != null && mc.world != null) {
                    Vec3d otherVec = null;
                    if (event.getPacket() instanceof PlayerInteractBlockC2SPacket onPacket) {
                        ItemStack stack = mc.player.getStackInHand(onPacket.getHand());
                        if (!(stack.getItem() instanceof BlockItem) && !stack.isOf(Items.END_CRYSTAL)) {
                            return;
                        }
                        BlockHitResult hit = onPacket.getBlockHitResult();
                        if (!this.isVecValid(mc.player.getEyePos(), hit.getPos(), hit.getBlockPos(), hit.getSide())) {
                            otherVec = hit.getPos();
                        }
                    } else if (event.getPacket() instanceof PlayerInteractEntityC2SPacket attackPacket
                            && mc.world.getEntityById(((realclient.mixin.PlayerInteractEntityC2SPacketMixin) (Object) attackPacket).realclient$getEntityId()) instanceof EndCrystalEntity endCrystal) {
                        Box box = endCrystal.getBoundingBox().contract(0.01);
                        Vec3d nextVec = mc.player.getEyePos();
                        Vec3d prevVec = new Vec3d(
                            MathHelper.clamp(nextVec.x, box.minX, box.maxX), MathHelper.clamp(nextVec.y, box.minY, box.maxY), MathHelper.clamp(nextVec.z, box.minZ, box.maxZ));
                        if (!this.isVecValid(nextVec, prevVec)) {
                            otherVec = prevVec;
                        }
                    }
                    if (otherVec != null) {
                        Vec3d curVec = otherVec.subtract(mc.player.getEyePos());
                        float delta = (float) Math.toDegrees(Math.atan2(curVec.z, curVec.x)) - 90.0F;
                        float alpha = (float) (-Math.toDegrees(Math.atan2(curVec.y, curVec.horizontalLength())));
                        Packet<?> otherPacket = scanPacket(delta, alpha);
                        if (otherPacket != null) {
                            this.send(otherPacket);
                        }
                    }
                }
            } else if (this.vec != null && event.getPacket() instanceof net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket) {
                event.cancel();
            } else if (mc.player != null && mc.world != null && mc.getNetworkHandler() != null && this.total <= 0) {
                if (event.getPacket() instanceof PlayerInteractEntityC2SPacket otherAttackPacket) {
                    if (!(mc.world.getEntityById(((realclient.mixin.PlayerInteractEntityC2SPacketMixin) (Object) otherAttackPacket).realclient$getEntityId()) instanceof EndCrystalEntity otherEndCrystal) || !otherEndCrystal.isAlive()) {
                        return;
                    }
                    Vec3d tmpVec = otherEndCrystal.getBoundingBox().getCenter();
                    if (this.isVecValid(mc.player.getEyePos(), tmpVec)) {
                        return;
                    }
                    FeetEntry otherFeetEntry = this.computeFeetEntry(otherEndCrystal);
                    if (otherFeetEntry != null) {
                        this.applyFeetEntry(otherFeetEntry, event, otherAttackPacket, true);
                    }
                } else if (event.getPacket() instanceof PlayerInteractBlockC2SPacket otherOnPacket) {
                    ItemStack otherStack = mc.player.getStackInHand(otherOnPacket.getHand());
                    if (!(otherStack.getItem() instanceof BlockItem) && !otherStack.isOf(Items.END_CRYSTAL)) {
                        return;
                    }
                    BlockHitResult otherHit = otherOnPacket.getBlockHitResult();
                    if (mc.player.age < this.count) {
                        return;
                    }
                    if (otherStack.isOf(Items.END_CRYSTAL)
                        && otherHit.getSide() == Direction.UP
                        && this.isVecValid(mc.player.getEyePos(), otherHit.getPos(), otherHit.getBlockPos(), otherHit.getSide())) {
                        return;
                    }
                    if (!otherStack.isOf(Items.END_CRYSTAL)
                        && this.isVecValid(mc.player.getEyePos(), otherHit.getPos(), otherHit.getBlockPos(), otherHit.getSide())) {
                        return;
                    }
                    boolean active = this.blockHitResult != null
                        && this.item == otherStack.getItem()
                        && this.blockHitResult.getBlockPos().equals(otherHit.getBlockPos())
                        && this.blockHitResult.getSide() == otherHit.getSide();
                    AttemptEntry otherAttemptEntry = active ? this.attemptEntry : this.computeAttemptEntry(otherHit, otherStack);
                    if (otherAttemptEntry == null) {
                        if (this.diagnostika.get()) {
                            this.dispatch("Нет позиции для установки за стеной " + otherHit.getBlockPos().toShortString() + " face=" + otherHit.getSide());
                        }
                        this.count = mc.player.age + 10;
                        return;
                    }
                    FeetEntry nextFeetEntry = otherAttemptEntry.attempt();
                    BlockHitResult nextHit = new BlockHitResult(nextFeetEntry.hit(), nextFeetEntry.face(), otherAttemptEntry.support(), false);
                    this.applyFeetEntry(nextFeetEntry, event, new PlayerInteractBlockC2SPacket(otherOnPacket.getHand(), nextHit, otherOnPacket.getSequence()), true);
                    if (this.diagnostika.get()) {
                        this.dispatch("Попытка установки " + otherAttemptEntry.support().toShortString() + " face=" + nextFeetEntry.face() + " method=" + this.sposob.get());
                    }
                    BlockPos otherPos = otherStack.isOf(Items.END_CRYSTAL) ? otherAttemptEntry.support().up() : otherAttemptEntry.support().offset(nextFeetEntry.face());
                    this.targetCandidate = new TargetCandidate(
                        otherPos.toImmutable(),
                        otherStack.isOf(Items.END_CRYSTAL),
                        otherStack.getItem() instanceof BlockItem blockItem ? blockItem.getBlock() : null,
                        otherOnPacket.getSequence(),
                        mc.player.age
                    );
                    this.count = mc.player.age + 10;
                } else if (event.getPacket() instanceof PlayerActionC2SPacket actionPacket
                    && (actionPacket.getAction() == PlayerActionC2SPacket.Action.START_DESTROY_BLOCK
                        || actionPacket.getAction() == PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK)) {
                    BlockPos nextPos = actionPacket.getPos();
                    boolean valid = actionPacket.getAction() == PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK && nextPos.equals(this.pos);
                    if (!valid && mc.player.age < this.count) {
                        return;
                    }
                    Vec3d altVec = Vec3d.ofCenter(nextPos)
                        .add(Vec3d.of(actionPacket.getDirection().getVector()).multiply(0.5));
                    if (this.isVecValid(mc.player.getEyePos(), altVec, nextPos)) {
                        return;
                    }
                    FeetEntry prevFeetEntry = this.computeFeetEntry(nextPos, actionPacket.getDirection());
                    if (prevFeetEntry == null) {
                        return;
                    }
                    this.applyFeetEntry(prevFeetEntry, event, new PlayerActionC2SPacket(actionPacket.getAction(), nextPos, actionPacket.getDirection(), actionPacket.getSequence()), false);
                    this.pos = actionPacket.getAction() == PlayerActionC2SPacket.Action.START_DESTROY_BLOCK ? nextPos : null;
                    if (!valid) {
                        this.count = mc.player.age + 10;
                    }
                }
            }
        }
    }

    private AttemptEntry computeAttemptEntry(BlockHitResult hit, ItemStack stack) {
        if (stack.isOf(Items.END_CRYSTAL)) {
            FeetEntry otherFeetEntry = this.computeFeetEntry(hit.getBlockPos(), Direction.UP);
            return otherFeetEntry == null ? null : new AttemptEntry(otherFeetEntry, hit.getBlockPos());
        }
        BlockPos otherPos = hit.getBlockPos().offset(hit.getSide());
        if (!mc.world.getBlockState(otherPos).isReplaceable()) {
            return null;
        }
        AttemptEntry otherAttemptEntry = null;
        double delta = Double.MAX_VALUE;
        for (Direction direction : Direction.values()) {
            BlockPos nextPos = otherPos.offset(direction.getOpposite());
            if (!mc.world.getBlockState(nextPos).isReplaceable()) {
                FeetEntry nextFeetEntry = this.computeFeetEntry(nextPos, direction);
                if (nextFeetEntry != null) {
                    BlockHitResult otherHit = new BlockHitResult(nextFeetEntry.hit(), direction, nextPos, false);
                    if (PendingPredictionState.isValidPos(otherPos, otherHit, stack)) {
                        double alpha = mc.player.getEntityPos().squaredDistanceTo(nextFeetEntry.feet());
                        if (alpha < delta) {
                            otherAttemptEntry = new AttemptEntry(nextFeetEntry, nextPos);
                            delta = alpha;
                        }
                    }
                }
            }
        }
        return otherAttemptEntry;
    }

    private void sendRestore() {
        if (this.vec != null) {
            Vec3d otherVec = this.vec;
            this.send(new net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket.Full(
                otherVec.x, otherVec.y, otherVec.z, this.value, this.amount, mc.player.isOnGround(), mc.player.horizontalCollision));
            this.vec = null;
        } else {
            this.send(new net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket.LookAndOnGround(
                this.value, this.amount, mc.player.isOnGround(), mc.player.horizontalCollision));
        }
        this.limit = -1;
    }

    @EventInit
    public void onPlayerTick(EventUpdate event) {
        if (this.isReady()) {
            this.handle();
        }
        if (this.total > 0) {
            this.total--;
        }
        if (!this.isReady() && this.targetCandidate != null && mc.player != null && mc.world != null && mc.player.age - this.targetCandidate.capacity >= 8) {
            TargetCandidate otherTargetCandidate = this.targetCandidate;
            this.targetCandidate = null;
            boolean flag = !otherTargetCandidate.visible
                && (otherTargetCandidate.active
                    ? !mc.world.getEntitiesByClass(EndCrystalEntity.class, new Box(otherTargetCandidate.blockPos), e -> true).isEmpty()
                    : otherTargetCandidate.ready && otherTargetCandidate.block != null && mc.world.getBlockState(otherTargetCandidate.blockPos).isOf(otherTargetCandidate.block));
            if (this.diagnostika.get()) {
                System.out.println("[WallActionBypass] "
                    + (otherTargetCandidate.active ? "crystal" : "block")
                    + " target=" + otherTargetCandidate.blockPos.toShortString()
                    + " confirmed=" + flag
                    + " ack=" + otherTargetCandidate.running
                    + " blockUpdate=" + otherTargetCandidate.ready
                    + " serverBlock=" + otherTargetCandidate.text
                    + " positionCorrection=" + otherTargetCandidate.visible);
            }
        }
        if (this.limit >= 0 && mc.player != null && mc.getNetworkHandler() != null && mc.player.age >= this.limit) {
            this.sendRestore();
        }
    }

    @EventInit
    public void onPlayerMove(EventMotion event) {
        // Source PlayerMoveEvent.setVec(ZERO) zeroes the pre-move displacement;
        // RealClient has no pre-move vec event, so velocity is zeroed here instead.
        if (this.isReady() && this.isValid()) {
            event.setYaw(mc.player.getYaw());
            event.setPitch(mc.player.getPitch());
            mc.player.setVelocity(Vec3d.ZERO);
        }
    }

    public void selectPlayer(ClientPlayerEntity otherPlayer, Hand interactionHand, BlockHitResult hit) {
        this.tick();
        if (this.enable && otherPlayer == mc.player && mc.world != null && !this.sposob.is("Поворот предметом")) {
            ItemStack stack = otherPlayer.getStackInHand(interactionHand);
            if (stack.getItem() instanceof BlockItem || stack.isOf(Items.END_CRYSTAL)) {
                if (!this.isVecValid(otherPlayer.getEyePos(), hit.getPos(), hit.getBlockPos(), hit.getSide())) {
                    this.blockHitResult = hit;
                    this.item = stack.getItem();
                    this.attemptEntry = this.computeAttemptEntry(hit, stack);
                }
            }
        }
    }

    @Override
    public void onDisable() {
        this.tick();
        if (this.isReady()) {
            this.apply();
        }
        if (this.limit >= 0 && mc.player != null && mc.getNetworkHandler() != null) {
            this.sendRestore();
        }
        this.vec = null;
        this.limit = -1;
        this.pos = null;
        this.total = 0;
        this.count = 0;
        this.targetCandidate = null;
        super.onDisable();
    }

    private record AttemptEntry(FeetEntry attempt, BlockPos support) {
    }

    private record FeetEntry(Vec3d feet, Vec3d eye, Vec3d hit, Direction face) {
    }

    private static final class TargetCandidate {
        private final BlockPos blockPos;
        private final boolean active;
        private final Block block;
        private final int elapsed;
        private final int capacity;
        private boolean running;
        private boolean ready;
        private boolean visible;
        private String text = "none";

        private TargetCandidate(BlockPos otherPos, boolean flag, Block otherBlock, int index, int size) {
            this.blockPos = otherPos;
            this.active = flag;
            this.block = otherBlock;
            this.elapsed = index;
            this.capacity = size;
        }
    }
}
