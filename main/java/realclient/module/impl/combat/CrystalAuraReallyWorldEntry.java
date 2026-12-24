package realclient.module.impl.combat;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.BedBlock;
import net.minecraft.block.ButtonBlock;
import net.minecraft.block.CraftingTableBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.FallingBlock;
import net.minecraft.block.FenceGateBlock;
import net.minecraft.block.LeverBlock;
import net.minecraft.block.NoteBlock;
import net.minecraft.block.RespawnAnchorBlock;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import realclient.event.player.EventMotion;
import realclient.event.player.EventPostMotion;
import realclient.mixin.KeyBindingAccessor;

/** Dimasik CrystalAuraReallyWorldEntry port (verbatim): RW half-block/scaffolding mode fetched over HTTP. */
@Environment(EnvType.CLIENT)
public final class CrystalAuraReallyWorldEntry {
    private static final net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
    public static final int COUNT = 1;
    public static final int COUNT_VALUE = 2;
    private static final URI HTTP_ASSETS_DIMASIK = URI.create("http://217.60.245.54/assets/dimasik/funtime/mode.cfg");
    private static final int HTTP_TIMEOUT_MS = 3000;
    private static final Direction[] DIRECTIONS = new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
    private static volatile int count = 1;
    private static volatile long timestamp;
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);
    private final CrystalAura owner;
    private final RotationController rotationController = RotationController.getINSTANCE();

    public CrystalAuraReallyWorldEntry(CrystalAura otherOwner) {
        this.owner = otherOwner;
    }
    private final CrystalAuraReallyWorldData worldData = CrystalAuraReallyWorldData.getINSTANCE();
    private ClientWorld level;
    private ClientPlayerEntity player;
    private int total = -1;
    private int limit = 1;
    private boolean enabled;
    private int ticks = -1;
    private int delay;
    private int interval;
    private int duration;
    private BlockPos pos;
    private NeighborEntry neighborEntry;
    private int elapsed = -1;
    private String text = "";
    private boolean running;
    private boolean ready;
    private int capacity;
    private boolean visible;
    private boolean dirty;
    private int countCurrent;
    private boolean locked;
    private int countLast;
    private int stride;
    private Direction direction;
    private double amount = Double.NaN;
    private int depth = Integer.MIN_VALUE;
    private int priority = Integer.MIN_VALUE;

    private boolean isPosValid(BlockPos otherPos) {
        if (mc.world != null && otherPos != null) {
            BlockState state = mc.world.getBlockState(otherPos);
            return state.isOf(Blocks.SCAFFOLDING) ? true : state.createScreenHandlerFactory(mc.world, otherPos) != null;
        } else {
            return false;
        }
    }

    public boolean isVisible() {
        if (!this.enabled || this.isReady()) {
            return false;
        } else {
            return this.limit != 2 ? this.running : this.locked || !this.canRun();
        }
    }

    private int select() {
        if (mc.player != null && mc.world != null) {
            int index = -1;
            int size = -1;
            int width = mc.player.getInventory().getSelectedSlot();
            for (int i = 0; i < 9; i++) {
                ItemStack stack = mc.player.getInventory().getStack(i);
                int height = this.selectItemStack(stack);
                if (height >= 0) {
                    if (i == width) {
                        height++;
                    }
                    if (height > size) {
                        size = height;
                        index = i;
                    }
                }
            }
            return index;
        } else {
            return -1;
        }
    }

    public void scanPost(EventPostMotion post) {
        if (!this.isReady()
            && this.enabled
            && this.pos != null
            && this.neighborEntry != null
            && this.ticks == mc.player.age
            && this.rotationController.isValid(this.owner, this)) {
            try {
                if (this.limit != 1) {
                    if (this.limit != 2 || !this.locked) {
                        return;
                    }
                    int index = this.elapsed >= 0 && this.elapsed < 9 && this.selectItemStack(mc.player.getInventory().getStack(this.elapsed)) >= 0
                        ? this.elapsed
                        : this.select();
                    if (index < 0 || !mc.world.getBlockState(this.pos).isReplaceable() || !this.worldData.isCountValid(index, false)) {
                        return;
                    }
                    ItemStack stack = mc.player.getMainHandStack();
                    BlockHitResult hit = PendingPredictionState.computeHit(this.neighborEntry, 4.5, mc.player.getEyePos(), mc.player.getYaw(), mc.player.getPitch());
                    if (hit != null && PendingPredictionState.isValidPos(this.pos, hit, stack)) {
                        if (mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit).isAccepted()
                            && !mc.world.getBlockState(this.pos).isReplaceable()) {
                            mc.player.swingHand(Hand.MAIN_HAND);
                            this.countLast = mc.player.age;
                            this.delay = 0;
                            this.text = "";
                            BlockPos otherPos = this.scanPos();
                            if (otherPos != null && this.matchesPos(otherPos)) {
                                this.locked = false;
                            }
                            return;
                        }
                        this.delay = mc.player.age + 2;
                        return;
                    }
                    return;
                }
                int size = this.calculate();
                if (size < 0 || !this.scan(this.pos) || !this.worldData.isCountValid(size, false)) {
                    return;
                }
                ItemStack otherStack = mc.player.getMainHandStack();
                BlockHitResult otherHit = this.computeHit(this.neighborEntry, mc.player.getEyePos(), mc.player.getYaw(), mc.player.getPitch());
                if (otherHit != null && this.isPosValid(this.pos, otherHit, otherStack)) {
                    if (mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, otherHit).isAccepted()
                        && this.canHandlePos(this.pos)) {
                        mc.player.swingHand(Hand.MAIN_HAND);
                        this.interval = 0;
                        this.delay = 0;
                        this.text = "";
                        BlockPos nextPos = mc.player.getBlockPos();
                        if (this.canHandlePos(nextPos) && this.canHandlePos(nextPos.up())) {
                            this.running = false;
                            this.process(false);
                        }
                        return;
                    }
                    this.delay = mc.player.age + 3;
                    this.interval++;
                    this.handleText("Установка подмостков отклонена");
                    return;
                }
            } finally {
                this.update();
            }
        }
    }

    private static void handleKeyMapping(net.minecraft.client.option.KeyBinding keyMapping) {
        if (mc.getWindow() != null && mc.currentScreen == null) {
            boolean down;
            try {
                var bound = ((KeyBindingAccessor) (Object) keyMapping).realclient$getBoundKey();
                down = bound != null && net.minecraft.client.util.InputUtil.isKeyPressed(mc.getWindow(), bound.getCode());
            } catch (Throwable ignored) {
                down = keyMapping.isPressed();
            }
            keyMapping.setPressed(down);
        } else {
            keyMapping.setPressed(false);
        }
    }

    private boolean isReady() {
        return mc.player == null
            || mc.world == null
            || mc.interactionManager == null
            || !mc.player.isAlive()
            || mc.player.isSpectator()
            || mc.player.isUsingItem()
            || mc.currentScreen != null;
    }

    private NeighborEntry computeNeighborEntry(BlockPos otherPos, Vec3d vec, ItemStack stack) {
        if (mc.world != null && mc.player != null && stack != null && stack.isOf(Items.SCAFFOLDING)) {
            if (!this.scan(otherPos)) {
                return null;
            }
            double value = PendingPredictionState.measure(4.5);
            if (value <= 0.0) {
                return null;
            }
            NeighborEntry otherNeighborEntry = null;
            double delta = Double.MAX_VALUE;
            for (Direction otherDirection : Direction.values()) {
                BlockPos nextPos = otherPos.offset(otherDirection.getOpposite());
                BlockState state = mc.world.getBlockState(nextPos);
                if (!state.isAir()
                    && !state.isOf(Blocks.COBWEB)
                    && (state.isOf(Blocks.SCAFFOLDING) || !state.isReplaceable())
                    && !PendingPredictionState.scan(nextPos)
                    && (state.isOf(Blocks.SCAFFOLDING) || !PendingPredictionState.isPosValid(nextPos))) {
                    VoxelShape voxelShape = state.isOf(Blocks.SCAFFOLDING) ? VoxelShapes.fullCube() : state.getOutlineShape(mc.world, nextPos);
                    NeighborEntry nextNeighborEntry = PendingPredictionEntry.computeNeighborEntry(voxelShape, nextPos, otherDirection, vec, value);
                    if (nextNeighborEntry != null) {
                        BlockHitResult hit = new BlockHitResult(nextNeighborEntry.hitVec(), nextNeighborEntry.side(), nextNeighborEntry.neighbor(), nextNeighborEntry.inside());
                        if (this.isPosValid(otherPos, hit, stack)) {
                            double alpha = vec.squaredDistanceTo(nextNeighborEntry.hitVec());
                            if (alpha < delta) {
                                otherNeighborEntry = nextNeighborEntry;
                                delta = alpha;
                            }
                        }
                    }
                }
            }
            return otherNeighborEntry;
        } else {
            return null;
        }
    }

    private boolean isValidPos(BlockPos otherPos) {
        for (Direction otherDirection : Direction.values()) {
            if (this.acceptsPos(otherPos.offset(otherDirection))) {
                return true;
            }
        }
        return false;
    }

    public boolean hasTarget() {
        if (!this.enabled || this.isReady()) {
            return false;
        } else {
            return this.limit != 2 ? this.running : this.locked || !this.shouldApply();
        }
    }

    private void process(boolean flag) {
        if (!flag && this.ready && mc.options != null) {
            handleKeyMapping(mc.options.sneakKey);
        }
        this.ready = flag;
    }

    private boolean canHandlePos(BlockPos otherPos) {
        return mc.world != null && mc.world.getBlockState(otherPos).isOf(Blocks.SCAFFOLDING);
    }

    static int calculateText(String otherText) {
        if (otherText == null) {
            return -1;
        }
        String nextText = otherText.replace("\ufeff", "").trim();
        if (nextText.isEmpty()) {
            return -1;
        }
        if ("1".equals(nextText)) {
            return 1;
        }
        if ("2".equals(nextText)) {
            return 2;
        }
        for (int i = 0; i < nextText.length(); i++) {
            char ch = nextText.charAt(i);
            if (ch == '1') {
                return 1;
            }
            if (ch == '2') {
                return 2;
            }
        }
        return -1;
    }

    public void update(boolean flag) {
        read(false);
        int index = count;
        if (this.level != mc.world
            || this.player != mc.player
            || mc.player != null && mc.player.age < this.total
            || index != this.limit) {
            this.tick();
            this.level = mc.world;
            this.player = mc.player;
            this.limit = index;
        }
        this.enabled = flag;
        if (!this.isReady() && flag) {
            int size = mc.player.age;
            this.total = size;
            if (index == 2) {
                this.process();
                this.refresh(size);
            } else {
                this.apply();
                this.select(size);
            }
        } else {
            this.tick();
            this.level = mc.world;
            this.player = mc.player;
            this.limit = index;
        }
    }

    private void handleText(String otherText) {
        if (!otherText.equals(this.text)) {
            this.text = otherText;
            if (mc.player != null) {
                mc.player.sendMessage(net.minecraft.text.Text.literal("ReallyWorld: " + otherText), true);
            }
        }
    }

    private void update() {
        this.pos = null;
        this.neighborEntry = null;
        this.elapsed = -1;
        this.ticks = -1;
        this.worldData.update();
        this.rotationController.refresh(this.owner, this);
    }

    private boolean acceptsPos(BlockPos otherPos) {
        BlockState state = mc.world.getBlockState(otherPos);
        return !state.isAir() && !state.isReplaceable() && !state.isOf(Blocks.COBWEB) && !state.isOf(Blocks.SCAFFOLDING)
            ? !state.getOutlineShape(mc.world, otherPos).isEmpty()
            : false;
    }

    private void process() {
        this.update();
        this.process(false);
        this.running = false;
        this.delay = 0;
        this.interval = 0;
        this.duration = 0;
        this.text = "";
    }

    private boolean canRun() {
        return this.visible && mc.player != null && mc.world != null
            ? mc.player.isSneaking() && this.isBoxValid(mc.player.getBoundingBox())
            : false;
    }

    private BlockHitResult computeHit(NeighborEntry otherNeighborEntry, Vec3d eye, float yaw, float pitch) {
        if (otherNeighborEntry != null && mc.player != null && mc.world != null) {
            double value = PendingPredictionState.measure(4.5);
            if (value <= 0.0) {
                return null;
            }
            Vec3d vec = eye;
            Vec3d otherVec = Vec3d.fromPolar(pitch, yaw);
            BlockPos otherPos = otherNeighborEntry.neighbor();
            BlockState state = mc.world.getBlockState(otherPos);
            VoxelShape voxelShape = state.isOf(Blocks.SCAFFOLDING) ? VoxelShapes.fullCube() : state.getOutlineShape(mc.world, otherPos);
            BlockHitResult hit = voxelShape.raycast(vec, vec.add(otherVec.multiply(value)), otherPos);
            return hit != null
                    && hit.getType() == HitResult.Type.BLOCK
                    && hit.getBlockPos().equals(otherPos)
                    && hit.getSide() == otherNeighborEntry.side()
                    && vec.squaredDistanceTo(hit.getPos()) <= value * value
                ? hit
                : null;
        } else {
            return null;
        }
    }

    private boolean shouldApply() {
        if (!this.visible || mc.player == null || mc.world == null) {
            return false;
        }
        if (!mc.player.isSneaking() && mc.player.age <= this.countCurrent) {
            return false;
        }
        Box box = mc.player.getBoundingBox();
        if (this.isBoxValid(box)) {
            return true;
        }
        Vec3d vec = mc.player.getVelocity();
        return vec.lengthSquared() > 1.0E-6 && this.isBoxValid(box.offset(vec));
    }

    private int calculate() {
        if (mc.player == null) {
            return -1;
        }
        int index = mc.player.getInventory().getSelectedSlot();
        if (index >= 0 && index < 9 && mc.player.getInventory().getStack(index).isOf(Items.SCAFFOLDING)) {
            return index;
        }
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getStack(i).isOf(Items.SCAFFOLDING)) {
                return i;
            }
        }
        return -1;
    }

    public void refresh() {
        this.enabled = true;
    }

    private boolean checkPos(BlockPos otherPos) {
        Box box = new Box(otherPos);
        return mc.player.getBoundingBox().intersects(box)
            ? true
            : !mc.world.getOtherEntities(null, box, entity -> entity.isAlive() && !entity.isSpectator() && entity.canHit()).isEmpty();
    }

    private BlockPos scanPos() {
        int index = MathHelper.floor(mc.player.getX());
        int size = MathHelper.floor(mc.player.getZ());
        double value = Double.NaN;
        if (mc.player.isOnGround()) {
            value = mc.player.getY();
            this.amount = value;
            this.depth = index;
            this.priority = size;
        } else {
            int width = MathHelper.floor(mc.player.getY());
            for (int i = width; i >= width - 3; i--) {
                BlockPos otherPos = new BlockPos(index, i, size);
                BlockState state = mc.world.getBlockState(otherPos);
                if (!state.isOf(Blocks.SCAFFOLDING)) {
                    VoxelShape voxelShape = state.getCollisionShape(mc.world, otherPos);
                    if (!voxelShape.isEmpty()) {
                        double delta = i + voxelShape.getMax(Direction.Axis.Y);
                        if (delta <= mc.player.getY() + 0.08) {
                            value = delta;
                            break;
                        }
                    }
                }
            }
            if (!Double.isFinite(value) && index == this.depth && size == this.priority && Double.isFinite(this.amount)) {
                value = this.amount;
            }
        }
        if (!Double.isFinite(value)) {
            return null;
        }
        int height = MathHelper.ceil(value + 1.55);
        return new BlockPos(index, height, size);
    }

    public static void read(boolean flag) {
        long time = System.currentTimeMillis();
        if (flag || time - timestamp >= 15000L) {
            if (RUNNING.compareAndSet(false, true)) {
                Thread.ofVirtual().name("dimasik-rw-mode").start(() -> {
                    HttpURLConnection httpURLConnection = null;
                    try {
                        httpURLConnection = (HttpURLConnection) HTTP_ASSETS_DIMASIK.toURL().openConnection();
                        httpURLConnection.setConnectTimeout(3000);
                        httpURLConnection.setReadTimeout(3000);
                        httpURLConnection.setInstanceFollowRedirects(false);
                        httpURLConnection.setUseCaches(false);
                        httpURLConnection.setRequestProperty("Cache-Control", "no-cache");
                        httpURLConnection.setRequestProperty("Pragma", "no-cache");
                        httpURLConnection.setRequestProperty("Accept-Encoding", "identity");
                        if (httpURLConnection.getResponseCode() == 200) {
                            try (InputStream stream = httpURLConnection.getInputStream()) {
                                byte[] bytes = stream.readNBytes(64);
                                int index = calculateText(new String(bytes, StandardCharsets.UTF_8));
                                if (index == 1 || index == 2) {
                                    count = index;
                                }
                            }
                        }
                    } catch (IOException | RuntimeException ex) {
                    } finally {
                        timestamp = System.currentTimeMillis();
                        if (httpURLConnection != null) {
                            httpURLConnection.disconnect();
                        }
                        RUNNING.set(false);
                    }
                });
            }
        }
    }

    private TargetSnapshot computeTargetSnapshot(BlockPos otherPos, Vec3d vec, ItemStack stack) {
        if (!mc.world.getBlockState(otherPos).isReplaceable()) {
            return null;
        }
        if (this.isValidPos(otherPos)) {
            NeighborEntry otherNeighborEntry = PendingPredictionState.loadNeighborEntry(otherPos, vec, 4.5, stack, true);
            return new TargetSnapshot(otherPos, otherNeighborEntry);
        }
        int index = otherPos.getY() - 2;
        Direction otherDirection = null;
        int size = Integer.MAX_VALUE;
        BlockPos nextPos = null;
        for (Direction nextDirection : DIRECTIONS) {
            int width = otherPos.getX() + nextDirection.getVector().getX();
            int height = otherPos.getZ() + nextDirection.getVector().getZ();
            int color = Integer.MIN_VALUE;
            for (int i = otherPos.getY(); i >= index - 2; i--) {
                BlockPos prevPos = new BlockPos(width, i, height);
                if (this.acceptsPos(prevPos)) {
                    color = i;
                    break;
                }
            }
            if (color != Integer.MIN_VALUE) {
                boolean flag = false;
                for (int j = color + 1; j <= otherPos.getY(); j++) {
                    BlockPos curPos = new BlockPos(width, j, height);
                    if (!mc.world.getBlockState(curPos).isReplaceable() || this.checkPos(curPos)) {
                        flag = true;
                        break;
                    }
                }
                if (!flag) {
                    int slot = otherPos.getY() - color;
                    if (slot < size || slot == size && nextDirection == this.direction) {
                        size = slot;
                        otherDirection = nextDirection;
                        nextPos = new BlockPos(width, color + 1, height);
                    }
                }
            }
        }
        if (nextPos == null) {
            return null;
        }
        this.direction = otherDirection;
        NeighborEntry nextNeighborEntry = PendingPredictionState.loadNeighborEntry(nextPos, vec, 4.5, stack, true);
        return new TargetSnapshot(nextPos, nextNeighborEntry);
    }

    private void select(int index) {
        this.update();
        BlockPos otherPos = mc.player.getBlockPos();
        BlockPos nextPos = otherPos.up();
        boolean flag = this.canHandlePos(otherPos);
        boolean active = this.canHandlePos(nextPos);
        if (flag && active) {
            this.process(false);
            this.running = false;
            this.interval = 0;
            this.duration = 0;
            this.text = "";
        } else {
            int size = this.calculate();
            if (size < 0) {
                this.process(false);
                this.running = false;
                this.handleText("Нет подмостков в хотбаре");
            } else {
                BlockPos prevPos = this.scan(otherPos) ? otherPos : (this.scan(nextPos) ? nextPos : null);
                if (prevPos != null && index >= this.duration) {
                    this.running = true;
                    if (index >= this.delay) {
                        ItemStack stack = mc.player.getInventory().getStack(size);
                        Vec3d vec = mc.player.getEyePos();
                        NeighborEntry otherNeighborEntry = this.computeNeighborEntry(prevPos, vec, stack);
                        if (otherNeighborEntry == null) {
                            boolean valid = prevPos.equals(nextPos) && flag || this.scanPos(prevPos);
                            if (valid) {
                                if (!this.ready) {
                                    this.ready = true;
                                    this.capacity = index;
                                }
                                mc.options.sneakKey.setPressed(true);
                                if (!mc.player.isSneaking() || index <= this.capacity) {
                                    return;
                                }
                                otherNeighborEntry = this.computeNeighborEntry(prevPos, vec, stack);
                            }
                        }
                        if (otherNeighborEntry == null) {
                            this.handleText("Нет доступной опоры для подмостков");
                            if (++this.interval >= 3) {
                                this.interval = 0;
                                this.duration = index + 15;
                                this.running = false;
                                this.process(false);
                            } else {
                                this.delay = index + 3;
                            }
                        } else {
                            if (this.ready && !this.isPosValid(otherNeighborEntry.neighbor())) {
                                this.process(false);
                            } else if (this.ready) {
                                mc.options.sneakKey.setPressed(true);
                            }
                            this.pos = prevPos.toImmutable();
                            this.neighborEntry = otherNeighborEntry;
                            this.elapsed = size;
                            this.rotationController.isValidVec(this.owner, this.neighborEntry.hitVec(), 40, this);
                        }
                    }
                } else {
                    this.process(false);
                    this.running = false;
                }
            }
        }
    }

    private boolean scan(BlockPos otherPos) {
        if (mc.world != null && otherPos != null) {
            BlockState state = mc.world.getBlockState(otherPos);
            return !state.isOf(Blocks.SCAFFOLDING) && state.isReplaceable();
        } else {
            return false;
        }
    }

    public void onMotionEvent(EventMotion motionEvent) {
        this.ticks = -1;
        if (!this.isReady() && this.enabled && this.pos != null && this.neighborEntry != null && this.rotationController.isValid(this.owner, this)) {
            Vec3d vec = mc.player.getEyePos();
            if (this.limit == 1) {
                if (!this.scan(this.pos)) {
                    return;
                }
                int index = this.calculate();
                if (index < 0) {
                    return;
                }
                this.neighborEntry = this.computeNeighborEntry(this.pos, vec, mc.player.getInventory().getStack(index));
            } else {
                if (this.limit != 2) {
                    return;
                }
                if (!this.locked || !mc.world.getBlockState(this.pos).isReplaceable()) {
                    return;
                }
                int size = this.elapsed >= 0 && this.elapsed < 9 && this.selectItemStack(mc.player.getInventory().getStack(this.elapsed)) >= 0
                    ? this.elapsed
                    : this.select();
                if (size < 0) {
                    return;
                }
                this.elapsed = size;
                this.neighborEntry = PendingPredictionState.loadNeighborEntry(this.pos, vec, 4.5, mc.player.getInventory().getStack(size), true);
            }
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

    private boolean shouldProcessPos(BlockPos otherPos) {
        if (mc.world != null && otherPos != null) {
            BlockState state = mc.world.getBlockState(otherPos);
            return !state.isAir() && !state.isOf(Blocks.SCAFFOLDING) && !state.getBlock().getDefaultState().getFluidState().isEmpty() == false
                ? !state.getOutlineShape(mc.world, otherPos).isEmpty()
                : false;
        } else {
            return false;
        }
    }

    private int selectItemStack(ItemStack stack) {
        if (stack != null && !stack.isEmpty() && stack.getItem() instanceof BlockItem blockItem) {
            Block block = blockItem.getBlock();
            if (block != Blocks.SCAFFOLDING
                && block != Blocks.COBWEB
                && block != Blocks.TNT
                && !(block instanceof FallingBlock)
                && !(block instanceof ShulkerBoxBlock)
                && !(block instanceof BedBlock)
                && !(block instanceof RespawnAnchorBlock)
                && !(block instanceof net.minecraft.block.AbstractBlock)
                && !(block instanceof DoorBlock)
                && !(block instanceof TrapdoorBlock)
                && !(block instanceof FenceGateBlock)
                && !(block instanceof ButtonBlock)
                && !(block instanceof LeverBlock)
                && !(block instanceof NoteBlock)
                && !(block instanceof CraftingTableBlock)) {
                BlockState state = block.getDefaultState();
                VoxelShape voxelShape = state.getCollisionShape(mc.world, BlockPos.ORIGIN);
                if (voxelShape.isEmpty() || voxelShape.getMax(Direction.Axis.Y) < 0.5) {
                    return -1;
                                } else if (!voxelShape.equals(VoxelShapes.fullCube())) {
                    return 10;
                } else {
                    return block != Blocks.OBSIDIAN && block != Blocks.CRYING_OBSIDIAN ? 30 : 20;
                }
            } else {
                return -1;
            }
        } else {
            return -1;
        }
    }

    public void tick() {
        this.process();
        this.apply();
        this.enabled = false;
        this.total = -1;
    }

    public static int readCount() {
        return count;
    }

    private boolean isPosValid(BlockPos otherPos, BlockHitResult hit, ItemStack stack) {
        if (hit != null && mc.player != null && mc.world != null && stack.getItem() instanceof BlockItem blockItem) {
            ItemPlacementContext blockPlaceContext = new ItemPlacementContext(mc.player, Hand.MAIN_HAND, stack, hit);
            ItemPlacementContext otherBlockPlaceContext = blockItem.getPlacementContext(blockPlaceContext);
            return otherBlockPlaceContext != null && otherBlockPlaceContext.getBlockPos().equals(otherPos) && otherBlockPlaceContext.canPlace();
        } else {
            return false;
        }
    }

    private boolean matchesPos(BlockPos otherPos) {
        return this.shouldProcessPos(otherPos) || this.shouldProcessPos(otherPos.down());
    }

    private boolean scanPos(BlockPos otherPos) {
        if (mc.world != null && mc.player != null) {
            for (Direction otherDirection : Direction.values()) {
                BlockPos nextPos = otherPos.offset(otherDirection.getOpposite());
                BlockState state = mc.world.getBlockState(nextPos);
                if (!state.isAir() && !state.isReplaceable() && PendingPredictionState.scan(nextPos)) {
                    return true;
                }
            }
            return false;
        } else {
            return false;
        }
    }

    public boolean isBoxValid(Box box) {
        if (mc.world != null && mc.player != null && box != null) {
            if (mc.player.verticalCollision && !mc.player.isOnGround()) {
                return true;
            }
            double value = Math.max(box.minY + box.getLengthY() * 0.65, box.maxY - 0.55);
            Box otherBox = new Box(box.minX - 0.3, value, box.minZ - 0.3, box.maxX + 0.3, box.maxY + 0.3, box.maxZ + 0.3);
            int index = MathHelper.floor(otherBox.minX);
            int size = MathHelper.floor(otherBox.minY);
            int width = MathHelper.floor(otherBox.minZ);
            int height = MathHelper.floor(otherBox.maxX);
            int color = MathHelper.floor(otherBox.maxY);
            int slot = MathHelper.floor(otherBox.maxZ);
            for (BlockPos otherPos : BlockPos.iterate(index, size, width, height, color, slot)) {
                BlockState state = mc.world.getBlockState(otherPos);
                if (!state.isAir() && !state.isOf(Blocks.SCAFFOLDING) && state.getFluidState().isEmpty()) {
                    if (state.isOf(Blocks.COBWEB)) {
                        if (new Box(otherPos).intersects(otherBox)) {
                            return true;
                        }
                    } else {
                        VoxelShape voxelShape = state.getCollisionShape(mc.world, otherPos);
                        if (!voxelShape.isEmpty()) {
                            for (Box nextBox : voxelShape.getBoundingBoxes()) {
                                if (nextBox.offset(otherPos).intersects(otherBox)) {
                                    return true;
                                }
                            }
                        }
                    }
                }
            }
            return false;
        } else {
            return false;
        }
    }

    public boolean isValid() {
        return this.enabled && !this.isReady() && this.limit == 1 && this.running;
    }

    private void apply() {
        this.update();
        if (this.visible && mc.options != null) {
            handleKeyMapping(mc.options.sneakKey);
        }
        if (this.dirty && mc.options != null) {
            handleKeyMapping(mc.options.jumpKey);
        }
        this.visible = false;
        this.dirty = false;
        this.countCurrent = 0;
        this.locked = false;
        this.countLast = 0;
        this.stride = 0;
        this.direction = null;
        this.amount = Double.NaN;
        this.depth = Integer.MIN_VALUE;
        this.priority = Integer.MIN_VALUE;
        this.delay = 0;
        this.text = "";
    }

    private void refresh(int index) {
        this.update();
        if (!this.visible) {
            this.visible = true;
            this.countCurrent = index;
        }
        this.dirty = true;
        mc.options.sneakKey.setPressed(true);
        mc.options.jumpKey.setPressed(true);
        BlockPos otherPos = this.scanPos();
        if (otherPos == null) {
            this.locked = false;
        } else if (this.matchesPos(otherPos)) {
            this.locked = false;
            this.countLast = index;
            this.stride = 0;
            this.text = "";
        } else if (index < this.stride) {
            this.locked = false;
        } else {
            int size = this.select();
            if (size < 0) {
                this.locked = false;
                this.handleText("Нет подходящих блоков в хотбаре для потолка");
            } else {
                if (this.countLast <= 0) {
                    this.countLast = index;
                } else if (index - this.countLast > 35) {
                    this.locked = false;
                    this.countLast = 0;
                    this.stride = index + 25;
                    this.handleText("Не удалось поставить блок над головой");
                    return;
                }
                ItemStack stack = mc.player.getInventory().getStack(size);
                Vec3d vec = mc.player.getEyePos();
                TargetSnapshot targetSnapshot = this.computeTargetSnapshot(otherPos, vec, stack);
                if (targetSnapshot == null) {
                    this.locked = false;
                    this.countLast = 0;
                    this.stride = index + 20;
                } else {
                    this.locked = true;
                    if (index >= this.delay && targetSnapshot.hit() != null) {
                        this.pos = targetSnapshot.target().toImmutable();
                        this.neighborEntry = targetSnapshot.hit();
                        this.elapsed = size;
                        this.rotationController.isValidVec(this.owner, this.neighborEntry.hitVec(), 40, this);
                    }
                }
            }
        }
    }

    static {
        read(true);
    }

    private record TargetSnapshot(BlockPos target, NeighborEntry hit) {
    }
}
