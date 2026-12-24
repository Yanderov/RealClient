package realclient.module.impl.combat;

import java.util.function.Consumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.SlabBlock;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import realclient.event.player.EventMotion;
import realclient.event.player.EventPostMotion;

/** Dimasik CrystalAuraReallyWorldState port (verbatim): scaffolding/slab-over-head placement while sneaking. */
@Environment(EnvType.CLIENT)
public final class CrystalAuraReallyWorldState {
    private static final net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
    private final Consumer<String> consumer;
    private final CrystalAura owner;
    private boolean enabled;
    private BlockPos pos;
    private BlockPos blockPos;
    private int count;
    private final RotationController rotationController = RotationController.getINSTANCE();
    private final CrystalAuraReallyWorldData worldData = CrystalAuraReallyWorldData.getINSTANCE();
    private ClientWorld level;
    private ClientPlayerEntity player;
    private boolean running;
    private boolean ready;
    private int total;
    private int limit = -1;
    private int ticks = -1;
    private int delay;
    private BlockPos currentBlockPos;
    private NeighborEntry neighborEntry;
    private String text = "";

    public CrystalAuraReallyWorldState(CrystalAura otherOwner, Consumer<String> otherConsumer) {
        this.owner = otherOwner;
        this.consumer = otherConsumer;
    }

    public void update(boolean flag, boolean active) {
        if (!this.isVisible() && flag) {
            if (this.level != mc.world || this.player != mc.player || mc.player.age < this.limit) {
                this.update();
            }
            this.update(active);
            this.level = mc.world;
            this.player = mc.player;
            this.refresh();
            int index = mc.player.age;
            this.limit = index;
            if (!active || this.isCountValid(index)) {
                if (!this.ready) {
                    this.ready = true;
                    this.total = index;
                }
                mc.options.sneakKey.setPressed(true);
                if (!active) {
                    this.currentBlockPos = mc.player.getBlockPos().up();
                }
                if (mc.player.isSneaking() && index > this.total && index >= this.delay && (active || !this.isPosValid(this.currentBlockPos))) {
                    int size = this.select();
                    if (size < 0) {
                        if (active) {
                            this.handleText("Нет подмосток в хотбаре");
                        } else {
                            this.processText("Нет полублока в хотбаре");
                        }
                    } else if (mc.world.getBlockState(this.currentBlockPos).isReplaceable() && !PendingPredictionState.isPosValid(this.currentBlockPos)) {
                        this.neighborEntry = this.computeNeighborEntry(mc.player.getEyePos(), mc.player.getInventory().getStack(size));
                        if (this.neighborEntry != null) {
                            this.rotationController.isValidVec(this.owner, this.neighborEntry.hitVec(), 40, this);
                        } else if (active) {
                            this.handleText("Нет доступной опоры для подмосток");
                        } else {
                            this.processText("Нет доступной опоры для полублока над головой");
                            this.delay = index + 5;
                        }
                    }
                }
            }
        } else {
            this.update();
        }
    }

    public boolean isValid() {
        if (!this.running || this.isVisible()) {
            return false;
        } else if (this.enabled) {
            BlockPos otherPos = mc.player.getBlockPos();
            return this.blockPos != null || !this.scanPos(otherPos) || !this.scanPos(otherPos.up());
        } else {
            return !this.ready
                || !mc.player.isSneaking()
                || this.currentBlockPos == null
                || !this.currentBlockPos.equals(mc.player.getBlockPos().up())
                || !this.isPosValid(this.currentBlockPos);
        }
    }

    public void onMotionEvent(EventMotion motionEvent) {
        this.ticks = -1;
        if (!this.isVisible()
            && this.running
            && this.neighborEntry != null
            && this.rotationController.isValid(this.owner, this)
            && mc.player.isSneaking()
            && this.isReady()) {
            int index = this.select();
            if (index >= 0) {
                Vec3d vec = mc.player.getEyePos();
                this.neighborEntry = this.computeNeighborEntry(vec, mc.player.getInventory().getStack(index));
                if (this.neighborEntry != null && this.rotationController.interpolateVec(this.owner, this.neighborEntry.hitVec(), new RotationController.MotionView() {
                    @Override public double x() { return motionEvent.getPosX(); }
                    @Override public double y() { return motionEvent.getPosY(); }
                    @Override public double z() { return motionEvent.getPosZ(); }
                    @Override public float yaw() { return motionEvent.getYaw(); }
                    @Override public float pitch() { return motionEvent.getPitch(); }
                    @Override public void setYaw(float yaw) { motionEvent.setYaw(yaw); }
                    @Override public void setPitch(float pitch) { motionEvent.setPitch(pitch); }
                }, this)) {
                    this.ticks = mc.player.age;
                }
            }
        }
    }

    private void refresh() {
        this.neighborEntry = null;
        this.ticks = -1;
        this.worldData.update();
        this.rotationController.refresh(this.owner, this);
    }

    public void update() {
        this.refresh();
        this.running = false;
        if (this.ready && mc.options != null) {
            var keyMapping = mc.options.sneakKey;
            try {
                var bound = ((realclient.mixin.KeyBindingAccessor) (Object) keyMapping).realclient$getBoundKey();
                keyMapping.setPressed(bound != null && InputUtil.isKeyPressed(mc.getWindow(), bound.getCode()));
            } catch (Throwable ignored) {
                keyMapping.setPressed(keyMapping.isPressed());
            }
        }
        this.ready = false;
        this.level = null;
        this.player = null;
        this.pos = null;
        this.blockPos = null;
        this.currentBlockPos = null;
        this.delay = 0;
        this.limit = -1;
        this.text = "";
    }

    public void scanPost(EventPostMotion post) {
        if (!this.isVisible()
            && this.running
            && this.neighborEntry != null
            && this.ticks == mc.player.age
            && this.rotationController.isValid(this.owner, this)
            && mc.player.isSneaking()
            && this.isReady()) {
            try {
                int index = this.select();
                if (index < 0 || !mc.world.getBlockState(this.currentBlockPos).isReplaceable() || !this.worldData.isCountValid(index, false)) {
                    return;
                }
                ItemStack stack = mc.player.getMainHandStack();
                BlockHitResult hit = PendingPredictionState.computeHit(this.neighborEntry, 4.5, mc.player.getEyePos(), mc.player.getYaw(), mc.player.getPitch());
                if (hit == null
                    || !PendingPredictionState.isValidPos(this.currentBlockPos, hit, stack)
                    || !this.enabled
                        && !PendingPredictionState.isNeighborEntryValid(
                            new NeighborEntry(hit.getBlockPos(), hit.getSide(), hit.getPos(), hit.isInsideBlock()), stack)) {
                    return;
                }
                var interactionResult = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
                if (!this.enabled) {
                    this.delay = mc.player.age + 5;
                    if (interactionResult.isAccepted() && this.isPosValid(this.currentBlockPos)) {
                        mc.player.swingHand(Hand.MAIN_HAND);
                        this.text = "";
                        return;
                    }
                    this.processText("Установка полублока отклонена");
                    return;
                }
                if (interactionResult.isAccepted()) {
                    mc.player.swingHand(Hand.MAIN_HAND);
                    this.blockPos = this.currentBlockPos;
                    this.count = mc.player.age + PendingPredictionState.interpolate();
                } else {
                    this.handleText("Установка подмосток отклонена");
                }
            } finally {
                this.refresh();
            }
        }
    }

    private boolean isCountValid(int index) {
        BlockPos otherPos = mc.player.getBlockPos();
        BlockPos nextPos = otherPos.up();
        if (this.blockPos != null && !PendingPredictionState.isPosValid(this.blockPos)) {
            if (!mc.world.getBlockState(this.blockPos).isOf(Blocks.SCAFFOLDING)) {
                this.handleText("Сервер отклонил установку подмосток");
                return false;
            }
            this.blockPos = null;
            this.count = index + PendingPredictionState.interpolate();
        }
        boolean flag = !this.scanPos(otherPos);
        boolean active = !this.scanPos(nextPos);
        if (!flag && !active) {
            this.update();
            return false;
        }
        if (this.pos == null) {
            this.pos = otherPos;
            this.count = index + PendingPredictionState.interpolate();
        } else if (!this.pos.equals(otherPos)) {
            this.handleText("Позиция изменилась во время установки подмосток");
            return false;
        }
        if (index >= this.count) {
            this.handleText("Не удалось установить подмостки вовремя");
            return false;
        }
        if (this.blockPos == null && !PendingPredictionState.isPosValid(otherPos) && !PendingPredictionState.isPosValid(nextPos)) {
            if ((!flag || mc.world.getBlockState(otherPos).isReplaceable()) && (!active || mc.world.getBlockState(nextPos).isReplaceable())) {
                int size = flag && active && !mc.player.isCreative() ? 2 : 1;
                for (int i = 0; i < 9 && size > 0; i++) {
                    ItemStack stack = mc.player.getInventory().getStack(i);
                    if (stack.isOf(Items.SCAFFOLDING)) {
                        size -= stack.getCount();
                    }
                }
                if (size > 0) {
                    this.handleText("Недостаточно подмосток в хотбаре");
                    return false;
                } else {
                    this.currentBlockPos = flag ? otherPos : nextPos;
                    return true;
                }
            } else {
                this.handleText("Место для подмосток занято");
                return false;
            }
        } else {
            return false;
        }
    }

    private boolean isVisible() {
        return mc.player == null
            || mc.world == null
            || mc.interactionManager == null
            || !mc.player.isAlive()
            || mc.player.isSpectator()
            || mc.player.isUsingItem()
            || mc.currentScreen != null;
    }

    private void processText(String otherText) {
        if (!otherText.equals(this.text)) {
            this.text = otherText;
            if (mc.player != null) {
                mc.player.sendMessage(net.minecraft.text.Text.literal("ReallyWorld: " + otherText), true);
            }
        }
    }

    private boolean isPosValid(BlockPos otherPos) {
        BlockState state = mc.world.getBlockState(otherPos);
        return state.getBlock() instanceof SlabBlock && state.get(SlabBlock.TYPE) == net.minecraft.block.enums.SlabType.TOP;
    }

    private boolean isReady() {
        return this.enabled ? mc.player.getBlockPos().equals(this.pos) : mc.player.getBlockPos().up().equals(this.currentBlockPos);
    }

    private boolean scanPos(BlockPos otherPos) {
        return mc.world.getBlockState(otherPos).isOf(Blocks.SCAFFOLDING) && !PendingPredictionState.isPosValid(otherPos);
    }

    private int select() {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (this.enabled ? stack.isOf(Items.SCAFFOLDING) : stack.getItem() instanceof BlockItem blockItem && blockItem.getBlock() instanceof SlabBlock) {
                return i;
            }
        }
        return -1;
    }

    private NeighborEntry computeNeighborEntry(Vec3d vec, ItemStack stack) {
        return this.enabled ? PendingPredictionState.collectNeighborEntry(this.currentBlockPos, vec, 4.5, stack) : PendingPredictionState.computeNeighborEntry(this.currentBlockPos, vec, 4.5, stack);
    }

    private void handleText(String otherText) {
        this.update();
        this.consumer.accept(otherText);
    }

    public void update(boolean flag) {
        if (this.running && this.enabled != flag) {
            this.update();
        }
        this.enabled = flag;
        this.running = true;
    }
}
