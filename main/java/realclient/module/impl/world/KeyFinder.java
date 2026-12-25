package realclient.module.impl.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.SpawnerBlock;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.ChestMinecartEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventPacketPostSend;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ListSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.utils.notifications.Notifications;

/**
 * Dimasik KeyFinderModule port (verbatim state machine SEARCH/GOTO/OPEN/LOOT/
 * EC_OPEN/EC_STORE/BREAK/BREAK_CART/EXPLORE, Mojang->Yarn API only):
 * chunk-section chest/spawner pre-scan, 6.25 arrive gate, void-teleport via
 * KeyFinderNuzhenFlyState, embedded Baritone via NechegoDobyvatScanner,
 * loot/EC/break flows. StopWatch = realclient.utils.other.StopWatch
 * (update()->reset(), isReady(ms)->isReached(ms), isTimeValid(ms,true)->every(ms) semantics;
 * source isTimeValid check-then-reset matches every()).
 */
@IModule(name = "KeyFinder", description = "Автоматически ищет ключ-карты на ReallyWorld", category = Category.PVE, bind = -1)
@Environment(EnvType.CLIENT)
public class KeyFinder extends Module {
    private final SliderSetting radiusPoiska = new SliderSetting("Радиус поиска", 64.0, 4.0, 64.0, 1.0);
    private final BooleanSetting poiskSundukov = new BooleanSetting("Поиск сундуков", true);
    private final BooleanSetting poiskVagonetok = new BooleanSetting("Поиск вагонеток", true);
    private final BooleanSetting onlyRyadomS = new BooleanSetting("Только рядом с спавнером", true);
    private final ListSetting chtoBreakZa = new ListSetting("Что ломать за собой", "Сундуки", "Вагонетки");
    private final ListSetting chtoLutat = new ListSetting("Что лутать",
        "Зачарованные яблоки", "Золотые яблоки", "Ключ Карты", "Зачар книги");
    private final BooleanSetting ec = new BooleanSetting("/ec", false);
    private final BooleanSetting vykidyvatMusor = new BooleanSetting("Выкидывать мусор", true);
    private final SliderSetting delayVzyatiya = new SliderSetting("Задержка взятия", 120.0, 0.0, 1000.0, 10.0);
    private final SliderSetting delayOtkrytiya = new SliderSetting("Задержка открытия", 600.0, 0.0, 3000.0, 50.0);
    private final SliderSetting radiusHodba = new SliderSetting("Радиус ходьба", 256.0, 16.0, 256.0, 1.0);
    private final BooleanSetting teleport = new BooleanSetting("Teleport", false);
    private final BooleanSetting statusVChate = new BooleanSetting("Статус в чате", false);
    private final BooleanSetting autoHeal = new BooleanSetting("Авто /heal", false);
    private final SliderSetting kogdaHealFood = new SliderSetting("Когда /heal(еда)", 7.0, 0.0, 20.0, 1.0)
        .hidden(() -> !this.autoHeal.get());
    private SearchMode searchMode = SearchMode.SEARCH;
    private BlockPos pos;
    private ChestMinecartEntity minecartChest;
    private BlockPos blockPos;
    private BlockPos currentBlockPos;
    private BlockPos lastBlockPos;
    private final realclient.utils.other.StopWatch stopWatch = new realclient.utils.other.StopWatch();
    private final realclient.utils.other.StopWatch currentStopWatch = new realclient.utils.other.StopWatch();
    private final realclient.utils.other.StopWatch lastStopWatch = new realclient.utils.other.StopWatch();
    private final realclient.utils.other.StopWatch nextStopWatch = new realclient.utils.other.StopWatch();
    private final realclient.utils.other.StopWatch prevStopWatch = new realclient.utils.other.StopWatch();
    private final realclient.utils.other.StopWatch activeStopWatch = new realclient.utils.other.StopWatch();
    private final realclient.utils.other.StopWatch pendingStopWatch = new realclient.utils.other.StopWatch();
    private final realclient.utils.other.StopWatch cachedStopWatch = new realclient.utils.other.StopWatch();
    private final Set<Long> longs = new HashSet<>();
    private final Set<BlockPos> blockPosItems = new HashSet<>();
    private final Set<Long> currentLongs = new HashSet<>();
    private final Set<Long> lastLongs = new HashSet<>();
    private final Set<Long> nextLongs = new HashSet<>();
    private boolean enabled;
    private boolean running;
    private boolean ready;
    private boolean visible;
    private boolean dirty;
    private boolean locked;
    private volatile BlockPos nextBlockPos;
    private long timestamp;
    private int count;
    private long elapsedMs = Long.MIN_VALUE;
    private String text;
    private int total;
    private int ticks;
    private int delay;
    private int interval = -1;
    private int duration;
    private boolean pending;
    private boolean initialized;
    private boolean valid;
    private long lastTickMs;
    private int elapsed;
    private long startTimeMs = Long.MIN_VALUE;
    private long deadlineMs = Long.MIN_VALUE;
    private int capacity;
    private static final Set<Item> ITEM_SET = Set.of(
        Items.COBBLESTONE,
        Items.COBBLED_DEEPSLATE,
        Items.MOSSY_COBBLESTONE,
        Items.STONE,
        Items.GRANITE,
        Items.POLISHED_GRANITE,
        Items.DIORITE,
        Items.POLISHED_DIORITE,
        Items.ANDESITE,
        Items.POLISHED_ANDESITE,
        Items.DEEPSLATE,
        Items.TUFF,
        Items.CALCITE,
        Items.DIRT,
        Items.COARSE_DIRT,
        Items.ROOTED_DIRT,
        Items.GRAVEL,
        Items.SAND,
        Items.RED_SAND,
        Items.NETHERRACK,
        Items.BASALT,
        Items.BLACKSTONE,
        Items.END_STONE
    );

    public KeyFinder() {
        this.chtoLutat.selected.addAll(List.of("Зачарованные яблоки", "Золотые яблоки", "Ключ Карты", "Зачар книги"));
        this.addSettings(radiusPoiska, poiskSundukov, poiskVagonetok, onlyRyadomS, chtoBreakZa, chtoLutat,
            ec, vykidyvatMusor, delayVzyatiya, delayOtkrytiya, radiusHodba, teleport, statusVChate, autoHeal, kogdaHealFood);
    }

    private KeyFinderNuzhenFlyState fly() {
        return KeyFinderNuzhenFlyState.getInstance();
    }

    private void setKey(KeyBinding key, boolean down) {
        try {
            var accessor = (realclient.mixin.KeyBindingAccessor) (Object) key;
            InputUtil.Key bound = accessor.realclient$getBoundKey();
            key.setPressed(down && bound != null && InputUtil.isKeyPressed(mc.getWindow(), bound.getCode())
                || down && key.isPressed());
        } catch (Throwable ignored) {
            key.setPressed(down);
        }
    }

    private boolean isPosValid(BlockPos otherPos) {
        if (otherPos == null || this.nextLongs.contains(otherPos.asLong()) || !this.scan(otherPos)) {
            return false;
        }
        if (this.pos != null && otherPos.down().equals(this.pos)) {
            return false;
        }
        Vec3d vec = this.resolveVec();
        if (vec == null) {
            return false;
        }
        Vec3d otherVec = this.resolveVec(otherPos);
        return otherVec.squaredDistanceTo(vec) <= 6.25 && this.isVecValid(otherVec, vec);
    }

    private boolean hasTarget() {
        return !this.teleport.get() && this.isVisible();
    }

    private void flush() {
        ScreenHandler containerMenu = mc.player.currentScreenHandler;
        if (containerMenu instanceof GenericContainerScreenHandler) {
            this.currentStopWatch.reset();
            this.searchMode = SearchMode.LOOT;
        } else if (this.shouldApply()) {
            if (!this.calculate()) {
                this.enabled = false;
                this.elapsedMs = Long.MIN_VALUE;
                this.lastBlockPos = null;
                this.enqueue();
                this.nextStopWatch.reset();
                this.searchMode = SearchMode.GOTO;
            } else if (!this.enabled) {
                this.compact();
                if (this.lastStopWatch.isReached(this.measure())) {
                    this.tickOpen();
                    this.enabled = true;
                    this.count++;
                    this.lastStopWatch.reset();
                }
            } else {
                if (this.lastStopWatch.isReached(this.minecartChest != null ? 500L : 1200L)) {
                    int index = this.minecartChest != null ? 2 : 3;
                    if (this.count < index && this.scan()) {
                        if (this.minecartChest != null) {
                            this.cleanup();
                            this.compact();
                            this.tickOpen();
                            this.count++;
                            this.lastStopWatch.reset();
                            return;
                        }
                        this.enabled = false;
                        this.elapsedMs = Long.MIN_VALUE;
                        this.lastBlockPos = null;
                        this.enqueue();
                        this.nextStopWatch.reset();
                        this.searchMode = SearchMode.GOTO;
                        return;
                    }
                    this.drain();
                    this.trigger();
                    this.searchMode = SearchMode.SEARCH;
                }
            }
        }
    }

    private long computeTime() {
        return Math.max(0L, this.delayVzyatiya.get().longValue());
    }

    private boolean canRun() {
        this.pos = null;
        this.minecartChest = null;
        double value = Double.MAX_VALUE;
        double delta = this.teleport.get() && this.fly().isReady(null) ? this.fly().getAmountState() : mc.player.getY();
        Vec3d vec = new Vec3d(mc.player.getX(), delta, mc.player.getZ());
        if (this.poiskVagonetok.get()) {
            double alpha = this.radiusPoiska.get() + 16.0F;
            double scale = alpha * alpha;
            for (Entity entity : mc.world.getEntities()) {
                if (entity instanceof ChestMinecartEntity otherMinecartChest) {
                    double offset = vec.squaredDistanceTo(entity.getEntityPos());
                    if (!(offset > scale)) {
                        BlockPos otherPos = otherMinecartChest.getBlockPos();
                        if (!this.longs.contains(otherPos.asLong()) && !this.checkPos(otherPos) && offset < value) {
                            value = offset;
                            this.minecartChest = otherMinecartChest;
                            this.pos = null;
                        }
                    }
                }
            }
        }
        if (this.poiskSundukov.get()) {
            int index = this.radiusPoiska.get().intValue() + 16;
            BlockPos nextPos = BlockPos.ofFloored(vec);
            ArrayList<BlockPos> list = new ArrayList<>();
            ArrayList<BlockPos> otherList = new ArrayList<>();
            this.scanPos(nextPos, index, this.onlyRyadomS.get(), list, otherList);
            double factor = 81.0;
            for (BlockPos prevPos : list) {
                if (!this.longs.contains(prevPos.asLong()) && !this.checkPos(prevPos) && (!this.onlyRyadomS.get() || this.isPosValid(prevPos, otherList, factor))) {
                    double ratio = vec.squaredDistanceTo(Vec3d.ofCenter(prevPos));
                    if (ratio < value) {
                        value = ratio;
                        this.pos = prevPos;
                        this.minecartChest = null;
                    }
                }
            }
        }
        return this.pos != null || this.minecartChest != null;
    }

    private void scanPos(BlockPos otherPos, int index, boolean flag, List<BlockPos> posList, List<BlockPos> otherPosList) {
        int size = otherPos.getX() - index;
        int width = otherPos.getX() + index;
        int height = otherPos.getZ() - index;
        int color = otherPos.getZ() + index;
        int slot = Math.max(mc.world.getBottomY(), otherPos.getY() - index);
        int limit = Math.min(mc.world.getBottomY() + mc.world.getHeight(), otherPos.getY() + index);
        int offset = size >> 4;
        int len = width >> 4;
        int step = height >> 4;
        int code = color >> 4;
        for (int i = offset; i <= len; i++) {
            for (int j = step; j <= code; j++) {
                if (mc.world.isChunkLoaded(i, j)) {
                    WorldChunk levelChunk = mc.world.getChunk(i, j);
                    if (levelChunk != null) {
                        int mask = i << 4;
                        int otherCount = j << 4;
                        ChunkSection[] levelChunkSections = levelChunk.getSectionArray();
                        for (int k = 0; k < levelChunkSections.length; k++) {
                            ChunkSection levelChunkSection = levelChunkSections[k];
                            if (levelChunkSection != null && !levelChunkSection.isEmpty()) {
                                int nextCount = mc.world.getBottomY() + (k << 4);
                                if (nextCount <= limit && nextCount + 15 >= slot) {
                                    for (int idx = 0; idx < 16; idx++) {
                                        int prevCount = nextCount + idx;
                                        if (prevCount >= slot && prevCount <= limit) {
                                            for (int n = 0; n < 16; n++) {
                                                int curCount = mask + n;
                                                if (curCount >= size && curCount <= width) {
                                                    for (int m = 0; m < 16; m++) {
                                                        int tmpCount = otherCount + m;
                                                        if (tmpCount >= height && tmpCount <= color) {
                                                            BlockState state = levelChunkSection.getBlockState(n, idx, m);
                                                            if (state.isOf(Blocks.CHEST)) {
                                                                posList.add(new BlockPos(curCount, prevCount, tmpCount));
                                                            } else if (flag && state.isOf(Blocks.SPAWNER)) {
                                                                otherPosList.add(new BlockPos(curCount, prevCount, tmpCount));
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
                    }
                }
            }
        }
    }

    private boolean calculate() {
        Vec3d vec = this.resolveVec();
        if (vec == null) {
            return false;
        }
        Vec3d otherVec = mc.player.getEyePos();
        return otherVec.squaredDistanceTo(vec) > 6.25 ? false : this.isVecValid(otherVec, vec);
    }

    private void invoke() {
        if (this.pos != null && this.chtoBreakZa.isSelected("Сундуки")) {
            this.blockPos = this.pos;
            this.rebuild();
            this.interval = mc.player.getInventory().getSelectedSlot();
            this.currentStopWatch.reset();
            this.handleText("breaking chest");
            this.searchMode = SearchMode.BREAK;
        } else if (this.minecartChest != null && this.chtoBreakZa.isSelected("Вагонетки")) {
            this.currentStopWatch.reset();
            this.timestamp = System.currentTimeMillis() + 6000L;
            this.handleText("breaking chest minecart");
            this.searchMode = SearchMode.BREAK_CART;
        } else {
            this.drain();
            this.trigger();
            this.searchMode = SearchMode.SEARCH;
        }
    }

    private void apply() {
        if (!this.scan()) {
            this.handleText("target lost");
            this.drain();
            this.trigger();
            this.submit();
            this.searchMode = SearchMode.SEARCH;
        } else {
            this.compose();
            if (mc.player.isTouchingWater()) {
                this.setKey(mc.options.jumpKey, true);
            }
            if (this.isReady()) {
                this.submit();
                this.cleanup();
                this.enabled = false;
                this.running = false;
                this.ready = false;
                this.count = 0;
                this.lastStopWatch.reset();
                this.handleText("opening target");
                this.searchMode = SearchMode.OPEN;
            } else {
                BlockPos otherPos = this.minecartChest != null ? this.minecartChest.getBlockPos() : this.pos;
                if (otherPos != null) {
                    if (this.teleport.get()) {
                        BlockPos nextPos = this.lastBlockPos;
                        if (!this.isPosValid(nextPos)) {
                            nextPos = this.calculatePos();
                        }
                        if (nextPos == null) {
                            this.updateView();
                            return;
                        }
                        this.elapsedMs = otherPos.asLong();
                        this.lastBlockPos = nextPos;
                        this.updatePos(nextPos, false);
                    } else if (this.hasTarget() && (this.nextStopWatch.isReached(3000L) || this.elapsedMs != otherPos.asLong() || this.lastBlockPos == null)) {
                        this.enqueue();
                        this.nextStopWatch.reset();
                    }
                }
            }
        }
    }

    private void applyContainerMenu(ScreenHandler containerMenu) {
        mc.player.closeHandledScreen();
    }

    private boolean isPosValid(BlockPos otherPos, List<BlockPos> posList, double value) {
        for (BlockPos nextPos : posList) {
            if (otherPos.getSquaredDistance(nextPos) <= value) {
                return true;
            }
        }
        return false;
    }

    private boolean isVecValid(Vec3d vec, Vec3d otherVec) {
        BlockHitResult hit = this.computeHit(vec, otherVec);
        if (this.pos == null) {
            return hit.getType() == HitResult.Type.MISS ? true : vec.distanceTo(hit.getPos()) + 0.1 >= vec.distanceTo(otherVec);
        } else {
            return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(this.pos);
        }
    }

    private BlockPos resolvePos(int index, int size, int width, int height) {
        BlockPos otherPos = null;
        for (int i = Math.max(16, height); i >= 16; i /= 2) {
            for (int j = 0; j < 120; j++) {
                int color = ThreadLocalRandom.current().nextInt(-i, i + 1);
                int slot = ThreadLocalRandom.current().nextInt(-i, i + 1);
                if (Math.abs(color) >= 8 || Math.abs(slot) >= 8) {
                    BlockPos nextPos = new BlockPos(index + color, size, width + slot);
                    if (this.acceptsPos(nextPos)) {
                        if (!this.isValidPos(nextPos)) {
                            return nextPos;
                        }
                        if (otherPos == null) {
                            otherPos = nextPos;
                        }
                    }
                }
            }
        }
        return otherPos;
    }

    private void reconcile() {
        long time;
        if (this.pos != null) {
            time = this.pos.asLong();
        } else if (this.minecartChest != null) {
            time = this.minecartChest.getBlockPos().asLong();
        } else {
            time = Long.MIN_VALUE;
        }
        if (time != this.startTimeMs) {
            this.broadcast();
            this.startTimeMs = time;
        }
    }

    private BlockPos resolvePos(BlockPos otherPos, int index, int size) {
        return this.calculatePos(otherPos, index, size, false);
    }

    private long calculate(int index, int size) {
        return this.computeTime(index >> 3, size >> 3);
    }

    private Slot selectSlot(ScreenHandler containerMenu, int index) {
        for (int i = index; i < containerMenu.slots.size(); i++) {
            Slot slot = containerMenu.slots.get(i);
            ItemStack stack = slot.getStack();
            if (!stack.isEmpty() && this.isStackValid(stack)) {
                return slot;
            }
        }
        return null;
    }

    private void trigger() {
        this.pos = null;
        this.minecartChest = null;
        this.blockPos = null;
        this.enabled = false;
        this.running = false;
        this.ready = false;
        this.align();
        this.count = 0;
        this.lastBlockPos = null;
        this.broadcast();
    }

    private boolean scanPos(BlockPos otherPos) {
        BlockState state = mc.world.getBlockState(otherPos);
        BlockState otherState = mc.world.getBlockState(otherPos.up());
        BlockState nextState = mc.world.getBlockState(otherPos.down());
        return state.getCollisionShape(mc.world, otherPos).isEmpty()
            && otherState.getCollisionShape(mc.world, otherPos.up()).isEmpty()
            && state.getFluidState().isEmpty()
            && otherState.getFluidState().isEmpty()
            && !nextState.getCollisionShape(mc.world, otherPos.down()).isEmpty();
    }

    private void handlePos(BlockPos otherPos) {
        this.handlePos(otherPos, this.calculatePos(otherPos, 1));
    }

    private long computeTime(int index, int size) {
        return (index & 4294967295L) << 32 | size & 4294967295L;
    }

    private void handlePos(BlockPos otherPos, BlockPos nextPos) {
        if (this.teleport.get()) {
            this.cleanup();
            this.elapsedMs = otherPos.asLong();
            this.lastBlockPos = nextPos;
            this.elapsed = 0;
        } else if (this.hasTarget() && this.isTextValid("goto " + nextPos.getX() + " " + nextPos.getY() + " " + nextPos.getZ(), true)) {
            this.elapsedMs = otherPos.asLong();
            this.lastBlockPos = nextPos;
        }
    }

    private void prune() {
        KeyFinderNuzhenFlyState flyState = this.fly();
        switch (flyState.readState()) {
            case DONE -> {
                flyState.reset();
                this.valid = true;
                this.lastTickMs = System.nanoTime();
                this.cachedStopWatch.reset();
            }
            case FAILED -> {
                flyState.reset();
                this.cachedStopWatch.reset();
                if (this.searchMode == SearchMode.EXPLORE) {
                    this.currentBlockPos = null;
                    this.lastBlockPos = null;
                    this.elapsedMs = Long.MIN_VALUE;
                }
                this.handleText("void teleport failed");
            }
            default -> {
            }
        }
    }

    private void sync() {
        this.cleanup();
        if (this.stopWatch.every(400L)) {
            if (this.canRun()) {
                this.enqueue();
                this.handleText(this.minecartChest != null ? "found chest minecart" : "found chest");
                this.nextStopWatch.reset();
                this.searchMode = SearchMode.GOTO;
            } else {
                this.layout();
                this.searchMode = SearchMode.EXPLORE;
            }
        }
    }

    private boolean isValidItemStack(ItemStack stack) {
        String otherText = "Ключ-Карта";
        if (!otherText.trim().isEmpty()) {
            String nextText = stack.getName().getString();
            String prevText = nextText.replaceAll("§.", "");
            if (prevText == null) {
                prevText = nextText;
            }
            return prevText.toLowerCase(Locale.ROOT).contains(otherText.trim().toLowerCase(Locale.ROOT));
        } else {
            return false;
        }
    }

    @Override
    public void onEnable() {
        super.onEnable();
        this.clear();
    }

    @Override
    public void onDisable() {
        this.fly().reset();
        this.submit();
        this.cleanup();
        this.trigger();
        super.onDisable();
    }

    private boolean scan(BlockPos otherPos) {
        BlockState state = mc.world.getBlockState(otherPos);
        BlockState otherState = mc.world.getBlockState(otherPos.up());
        BlockState nextState = mc.world.getBlockState(otherPos.down());
        double value = otherPos.getX() + 0.5;
        double delta = otherPos.getZ() + 0.5;
        Vec3d vec = new Vec3d(value, otherPos.getY(), delta);
        return state.getFluidState().isEmpty()
            && otherState.getFluidState().isEmpty()
            && !nextState.getCollisionShape(mc.world, otherPos.down()).isEmpty()
            && mc.world.isSpaceEmpty(mc.player, mc.player.getDimensions(EntityPose.STANDING).getBoxAt(vec));
    }

    private void layout() {
        if (!this.teleport.get() || this.fly().isReady(null) || this.cachedStopWatch.isReached(1500L)) {
            int index = Math.max(1, this.radiusHodba.get().intValue());
            int size = MathHelper.floor(mc.player.getX());
            int width = MathHelper.floor(mc.player.getY());
            int height = MathHelper.floor(mc.player.getZ());
            if (this.teleport.get()) {
                double value = this.fly().isReady(null) ? this.fly().getAmountState() : mc.player.getY();
                this.currentBlockPos = this.resolvePos(size, MathHelper.ceil(value), height, index);
                this.lastBlockPos = this.currentBlockPos;
                this.elapsedMs = this.currentBlockPos == null ? Long.MIN_VALUE : this.currentBlockPos.asLong();
                if (this.currentBlockPos != null) {
                    this.lastLongs.add(this.computeTime(this.currentBlockPos));
                }
            } else {
                BlockPos otherPos = this.resolvePos(size, width, height, index, 80, 8, 6);
                if (otherPos == null) {
                    otherPos = this.resolvePos(size, width, height, index * 2, 120, 10, 6);
                }
                if (otherPos == null) {
                    otherPos = this.calculatePos(new BlockPos(size + index, width, height), 10, 6, false);
                }
                if (otherPos == null) {
                    otherPos = new BlockPos(size + index, width, height);
                }
                this.currentBlockPos = otherPos;
                this.configure();
                this.lastLongs.add(this.computeTime(this.currentBlockPos));
            }
        }
    }

    private boolean shouldApply() {
        return !this.teleport.get() || !this.valid || System.nanoTime() - this.lastTickMs >= 150000000L;
    }

    private void onPlayerTickEvent() {
        this.track();
        this.fly().tick(mc.player);
        this.prune();
        if (this.fly().isReady(null)) {
            if (this.teleport.get() && this.fly().stage() != KeyFinderNuzhenFlyState.Stage.IDLE) {
                switch (this.searchMode) {
                    case SEARCH -> this.sync();
                    case GOTO -> this.apply();
                    case EXPLORE -> this.publish();
                    default -> {
                    }
                }
            }
        } else {
            BlockPos otherPos = this.nextBlockPos;
            if (otherPos != null) {
                this.nextBlockPos = null;
                this.blockPosItems.add(otherPos);
                this.handleText("access denied, blacklisted 10 blocks around target");
                this.trigger();
                this.submit();
                this.cleanup();
                this.searchMode = SearchMode.SEARCH;
            } else if (!this.isValid()) {
                if (this.locked) {
                    this.locked = false;
                    this.handleText("break denied, rerouting");
                    this.drain();
                    this.trigger();
                    this.submit();
                    if (mc.interactionManager != null) {
                        mc.interactionManager.cancelBlockBreaking();
                    }
                    this.searchMode = SearchMode.SEARCH;
                } else {
                    this.prepare();
                    if (!this.matches()) {
                        if (this.searchMode != SearchMode.EC_OPEN && this.searchMode != SearchMode.EC_STORE) {
                            this.send();
                        }
                        switch (this.searchMode) {
                            case SEARCH -> this.sync();
                            case GOTO -> this.apply();
                            case OPEN -> this.flush();
                            case LOOT -> this.handle();
                            case EC_OPEN -> this.adjust();
                            case EC_STORE -> this.advance();
                            case BREAK -> this.register();
                            case BREAK_CART -> this.dispatch();
                            case EXPLORE -> this.publish();
                        }
                    }
                }
            }
        }
    }

    private BlockPos calculatePos(BlockPos otherPos, int index) {
        if (this.teleport.get() && this.matchesPos(otherPos)) {
            BlockPos nextPos = this.calculatePos();
            if (nextPos != null) {
                return nextPos;
            }
        }
        BlockPos prevPos = null;
        double value = Double.MAX_VALUE;
        int size = Math.max(1, index);
        for (int i = -1; i <= 1; i++) {
            for (int j = -size; j <= size; j++) {
                for (int k = -size; k <= size; k++) {
                    if (j != 0 || i != 0 || k != 0) {
                        BlockPos curPos = otherPos.add(j, i, k);
                        if (this.scanPos(curPos)) {
                            double delta = mc.player.squaredDistanceTo(Vec3d.ofCenter(curPos));
                            if (delta < value) {
                                value = delta;
                                prevPos = curPos;
                            }
                        }
                    }
                }
            }
        }
        if (prevPos != null) {
            return prevPos;
        }
        BlockPos tmpPos = this.resolvePos(otherPos, Math.max(4, index + 3), 4);
        return tmpPos != null ? tmpPos : otherPos;
    }

    private Vec3d resolveVec(BlockPos otherPos) {
        return new Vec3d(otherPos.getX() + 0.5, otherPos.getY() + mc.player.getEyeHeight(EntityPose.STANDING), otherPos.getZ() + 0.5);
    }

    private void tickOpen() {
        if (mc.interactionManager != null) {
            if (this.minecartChest != null) {
                this.compact();
                Vec3d vec = this.minecartChest.getBoundingBox().getCenter();
                EntityHitResult hit = new EntityHitResult(this.minecartChest, vec);
                mc.interactionManager.interactEntityAtLocation(mc.player, this.minecartChest, hit, Hand.MAIN_HAND);
                mc.player.swingHand(Hand.MAIN_HAND);
            } else {
                if (this.pos != null) {
                    Vec3d otherVec = this.resolveVec();
                    if (otherVec == null) {
                        return;
                    }
                    this.compact();
                    BlockHitResult otherHit = this.computeHit(mc.player.getEyePos(), otherVec);
                    if (otherHit.getType() != HitResult.Type.BLOCK || !otherHit.getBlockPos().equals(this.pos)) {
                        return;
                    }
                    mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, otherHit);
                    mc.player.swingHand(Hand.MAIN_HAND);
                }
            }
        }
    }

    private void handleText(String otherText) {
        if (this.statusVChate.get()) {
            Notifications.add(otherText);
            if (mc.inGameHud != null) {
                mc.inGameHud.getChatHud().addMessage(net.minecraft.text.Text.literal(otherText));
            }
        }
    }

    private boolean isValidPos(BlockPos otherPos) {
        long time = this.computeTime(otherPos);
        if (!this.currentLongs.contains(time) && !this.lastLongs.contains(time)) {
            int index = otherPos.getX() >> 3;
            int size = otherPos.getZ() >> 3;
            for (int i = -1; i <= 1; i++) {
                for (int j = -1; j <= 1; j++) {
                    long otherTime = this.computeTime(index + i, size + j);
                    if (this.currentLongs.contains(otherTime) || this.lastLongs.contains(otherTime)) {
                        return true;
                    }
                }
            }
            return false;
        } else {
            return true;
        }
    }

    private BlockPos calculatePos() {
        this.reconcile();
        Vec3d vec = this.resolveVec();
        BlockPos otherPos = this.pos != null ? this.pos : (this.minecartChest != null ? this.minecartChest.getBlockPos() : null);
        if (vec != null && otherPos != null) {
            BlockPos nextPos = null;
            double value = Double.MAX_VALUE;
            for (int i = -2; i <= 2; i++) {
                for (int j = -3; j <= 3; j++) {
                    for (int k = -3; k <= 3; k++) {
                        BlockPos prevPos = otherPos.add(j, i, k);
                        if (this.isPosValid(prevPos)) {
                            Vec3d otherVec = new Vec3d(prevPos.getX() + 0.5, prevPos.getY(), prevPos.getZ() + 0.5);
                            Vec3d nextVec = this.resolveVec(prevPos);
                            double delta = nextVec.squaredDistanceTo(vec) * 1000.0 + mc.player.squaredDistanceTo(otherVec);
                            if (delta < value) {
                                value = delta;
                                nextPos = prevPos;
                            }
                        }
                    }
                }
            }
            return nextPos;
        } else {
            return null;
        }
    }

    private void refresh() {
        if (mc.player != null && mc.getNetworkHandler() != null) {
            this.cleanup();
            mc.interactionManager.cancelBlockBreaking();
            if (this.duration > 0) {
                this.duration--;
            } else {
                this.sendCount(this.interval);
                this.pending = false;
                this.duration = 0;
                this.ticks = 0;
                this.delay = 0;
            }
        } else {
            this.rebuild();
        }
    }

    private void interpolateVec(Vec3d vec) {
        Vec3d otherVec = mc.player.getEyePos();
        Vec3d nextVec = vec.subtract(otherVec);
        double value = Math.sqrt(nextVec.x * nextVec.x + nextVec.z * nextVec.z);
        float delta = (float) Math.toDegrees(Math.atan2(nextVec.z, nextVec.x)) - 90.0F;
        float alpha = (float) (-Math.toDegrees(Math.atan2(nextVec.y, value)));
        mc.player.setYaw(MathHelper.wrapDegrees(delta));
        mc.player.setPitch(MathHelper.clamp(alpha, -90.0F, 90.0F));
    }

    private boolean scan() {
        return this.minecartChest != null ? this.minecartChest.isAlive() : this.pos != null && mc.world.getBlockState(this.pos).isOf(Blocks.CHEST);
    }

    private void processPos(BlockPos otherPos, int index) {
        this.handlePos(otherPos, this.calculatePos(otherPos, index));
    }

    private BlockPos resolvePos(int index, int size, int width, int height, int color, int slot, int limit) {
        int offset = Math.max(1, height);
        for (int i = 0; i < color; i++) {
            int len = ThreadLocalRandom.current().nextInt(-offset, offset + 1);
            int step = ThreadLocalRandom.current().nextInt(-offset, offset + 1);
            if (Math.abs(len) >= 8 || Math.abs(step) >= 8) {
                BlockPos otherPos = new BlockPos(index + len, size, width + step);
                if (!this.isValidPos(otherPos)) {
                    BlockPos nextPos = this.calculatePos(otherPos, slot, limit, true);
                    if (nextPos != null && !this.isValidPos(nextPos)) {
                        return nextPos;
                    }
                }
            }
        }
        return null;
    }

    private void compose() {
        this.currentLongs.add(this.calculate(MathHelper.floor(mc.player.getX()), MathHelper.floor(mc.player.getZ())));
    }

    private void sendCount(int index) {
        if (mc.player != null && mc.getNetworkHandler() != null) {
            if (index >= 0 && index <= 8) {
                mc.player.getInventory().setSelectedSlot(index);
                mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(index));
            }
        }
    }

    private boolean selectItemStack(ItemStack stack) {
        return ITEM_SET.contains(stack.getItem());
    }

    private boolean checkPos(BlockPos otherPos) {
        for (BlockPos nextPos : this.blockPosItems) {
            if (Math.abs(otherPos.getX() - nextPos.getX()) <= 10 && Math.abs(otherPos.getZ() - nextPos.getZ()) <= 10) {
                return true;
            }
        }
        return false;
    }

    private boolean isValid() {
        if (this.text == null) {
            return false;
        }
        this.cleanup();
        this.setKey(mc.options.leftKey, false);
        this.setKey(mc.options.rightKey, false);
        this.setKey(mc.options.backKey, false);
        if (mc.interactionManager != null) {
            mc.interactionManager.cancelBlockBreaking();
        }
        if (this.total > 0) {
            this.total--;
            return true;
        }
        String otherText = this.text;
        this.text = null;
        if (this.hasTarget() && !NechegoDobyvatScanner.isTextValid(otherText)) {
            this.handleText("Не удалось выполнить команду встроенного Baritone: " + otherText);
        }
        this.prevStopWatch.reset();
        return true;
    }

    private void compact() {
        Vec3d vec = this.resolveVec();
        if (vec != null) {
            this.interpolateVec(vec);
        }
    }

    private boolean select() {
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (!stack.isEmpty() && this.isStackValid(stack)) {
                return true;
            }
        }
        return false;
    }

    private void updatePos(BlockPos otherPos, boolean flag) {
        KeyFinderNuzhenFlyState flyState = this.fly();
        if (otherPos != null && mc.player != null && mc.world != null) {
            if (!flyState.isReady(null) || flyState.stage() != KeyFinderNuzhenFlyState.Stage.IDLE) {
                if (this.teleport.get()) {
                    if (flag) {
                        if (!this.acceptsPos(otherPos)) {
                            this.currentBlockPos = null;
                            return;
                        }
                    } else if (!this.scan() || !this.isPosValid(otherPos)) {
                        return;
                    }
                    if (flag && flyState.stage() == KeyFinderNuzhenFlyState.Stage.IDLE) {
                        flyState.isValidPlayer(mc.player, mc.world, otherPos.getX() + 0.5, otherPos.getY(), otherPos.getZ() + 0.5);
                    } else if (flyState.stage() == KeyFinderNuzhenFlyState.Stage.IDLE || this.cachedStopWatch.isReached(1500L)) {
                        if (!mc.player.getAbilities().allowFlying) {
                            this.handleText("need /fly for teleport");
                            this.cachedStopWatch.reset();
                        } else {
                            if (!flag) {
                                long time = otherPos.asLong();
                                if (time == this.deadlineMs) {
                                    this.capacity++;
                                } else {
                                    this.deadlineMs = time;
                                    this.capacity = 1;
                                }
                                if (this.capacity > 3) {
                                    this.nextLongs.add(time);
                                    this.lastBlockPos = null;
                                    this.elapsedMs = Long.MIN_VALUE;
                                    this.deadlineMs = Long.MIN_VALUE;
                                    this.capacity = 0;
                                    this.handleText("teleport point failed 3 times, choosing another");
                                    return;
                                }
                            }
                            this.cleanup();
                            flyState.reset();
                            boolean active;
                            if (flag) {
                                active = flyState.isValidPlayer(mc.player, mc.world, otherPos.getX() + 0.5, otherPos.getY(), otherPos.getZ() + 0.5);
                            } else if (flyState.stage() != KeyFinderNuzhenFlyState.Stage.IDLE) {
                                active = flyState.isValidPlayer(mc.player, mc.world, otherPos.getX() + 0.5, otherPos.getY(), otherPos.getZ() + 0.5);
                            } else {
                                active = flyState.isValidPlayer(mc.player, mc.world, otherPos.getX() + 0.5, otherPos.getY(), otherPos.getZ() + 0.5);
                            }
                            if (!active) {
                                flyState.reset();
                                this.cachedStopWatch.reset();
                                if (flag) {
                                    this.currentBlockPos = null;
                                    this.lastBlockPos = null;
                                    this.elapsedMs = Long.MIN_VALUE;
                                    this.handleText("explore teleport failed, choosing another point");
                                } else {
                                    this.handleText("target too high for void teleport, skipping");
                                    this.drain();
                                    this.trigger();
                                    this.searchMode = SearchMode.SEARCH;
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private boolean acceptsPos(BlockPos otherPos) {
        return otherPos != null && mc.world.isChunkLoaded(otherPos.getX() >> 4, otherPos.getZ() >> 4);
    }

    private boolean isContainerMenuValid(ScreenHandler containerMenu, int index) {
        for (int i = 0; i < index; i++) {
            if (containerMenu.slots.get(i).getStack().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private void broadcast() {
        this.startTimeMs = Long.MIN_VALUE;
        this.deadlineMs = Long.MIN_VALUE;
        this.capacity = 0;
        this.nextLongs.clear();
    }

    private void publish() {
        this.compose();
        if (this.stopWatch.every(250L) && this.canRun()) {
            this.submit();
            this.cleanup();
            this.enqueue();
            this.handleText(this.minecartChest != null ? "found chest minecart while exploring" : "found chest while exploring");
            this.nextStopWatch.reset();
            this.searchMode = SearchMode.GOTO;
        } else if (this.currentBlockPos != null && !this.isPosValid(this.currentBlockPos, 1.0) && (!this.teleport.get() || !this.fly().isReady(null))) {
            if (this.teleport.get()) {
                this.updatePos(this.currentBlockPos, true);
            } else if (this.nextStopWatch.isReached(10000L)) {
                this.configure();
            }
        } else {
            this.layout();
        }
    }

    private void dispatch() {
        if (this.minecartChest != null && this.minecartChest.isAlive()) {
            if (System.currentTimeMillis() >= this.timestamp) {
                this.longs.add(this.minecartChest.getBlockPos().asLong());
                this.trigger();
                this.searchMode = SearchMode.SEARCH;
            } else {
                this.interpolateVec(this.minecartChest.getEyePos());
                if (this.currentStopWatch.every(Math.max(50L, this.computeTime())) && mc.interactionManager != null) {
                    mc.interactionManager.attackEntity(mc.player, this.minecartChest);
                    mc.player.swingHand(Hand.MAIN_HAND);
                }
            }
        } else {
            if (this.minecartChest != null) {
                this.longs.add(this.minecartChest.getBlockPos().asLong());
            }
            this.trigger();
            this.searchMode = SearchMode.SEARCH;
        }
    }

    private void updateExplore(boolean flag) {
        if (!this.teleport.get() && this.currentBlockPos != null) {
            BlockPos otherPos = this.calculatePos(this.currentBlockPos, 8, 6, !flag);
            if (otherPos != null) {
                this.currentBlockPos = otherPos;
            }
            if (this.hasTarget() && this.isTextValid("goto " + this.currentBlockPos.getX() + " " + this.currentBlockPos.getZ(), true)) {
                this.elapsedMs = this.currentBlockPos.asLong();
                this.lastBlockPos = this.currentBlockPos;
            }
            this.nextStopWatch.reset();
        }
    }

    private void prepare() {
        boolean flag = this.ec.get();
        if (flag != this.dirty) {
            this.dirty = flag;
            this.pendingStopWatch.reset();
            if (!flag && (this.searchMode == SearchMode.EC_OPEN || this.searchMode == SearchMode.EC_STORE)) {
                ScreenHandler containerMenu = mc.player.currentScreenHandler;
                if (containerMenu instanceof GenericContainerScreenHandler) {
                    this.applyContainerMenu(containerMenu);
                }
                this.visible = false;
                this.searchMode = SearchMode.SEARCH;
            }
        }
    }

    private void refresh(boolean flag) {
        this.handleText(flag ? "stored farmed loot in /ec" : "could not store farmed loot in /ec");
        this.pendingStopWatch.reset();
        this.trigger();
        this.searchMode = SearchMode.SEARCH;
    }

    private long measure() {
        return Math.max(0L, this.delayOtkrytiya.get().longValue());
    }

    private boolean isStackValid(ItemStack stack) {
        return this.chtoLutat.isSelected("Ключ Карты") && this.isValidItemStack(stack)
            || this.chtoLutat.isSelected("Зачарованные яблоки") && stack.isOf(Items.ENCHANTED_GOLDEN_APPLE)
            || this.chtoLutat.isSelected("Золотые яблоки") && stack.isOf(Items.GOLDEN_APPLE)
            || this.chtoLutat.isSelected("Зачар книги") && stack.isOf(Items.ENCHANTED_BOOK);
    }

    private void send() {
        if (this.autoHeal.get()) {
            if (mc.player.getHungerManager().getFoodLevel() < this.kogdaHealFood.get().intValue()) {
                if (this.activeStopWatch.every(5000L)) {
                    if (mc.getNetworkHandler() != null) {
                        mc.getNetworkHandler().sendChatCommand("heal");
                    }
                    this.handleText("low hunger, sent /heal");
                }
            }
        }
    }

    private void register() {
        if (this.blockPos != null && mc.interactionManager != null && mc.player != null) {
            BlockState state = mc.world.getBlockState(this.blockPos);
            if (state.isAir() || !state.isOf(Blocks.CHEST)) {
                this.longs.add(this.blockPos.asLong());
                this.blockPos = null;
                this.trigger();
                mc.interactionManager.cancelBlockBreaking();
                this.rebuild();
                this.searchMode = SearchMode.SEARCH;
            } else if (this.pending) {
                this.refresh();
            } else {
                this.interpolateVec(Vec3d.ofCenter(this.blockPos));
                mc.interactionManager.updateBlockBreakingProgress(this.blockPos, Direction.UP);
                mc.player.swingHand(Hand.MAIN_HAND);
                this.ticks++;
                if (this.ticks >= 20) {
                    this.ticks = 0;
                    this.delay++;
                    mc.interactionManager.cancelBlockBreaking();
                    if (this.delay >= 2) {
                        this.delay = 0;
                        this.restore();
                    }
                }
            }
        } else {
            this.rebuild();
            this.searchMode = SearchMode.SEARCH;
        }
    }

    private boolean isReady() {
        return this.calculate();
    }

    private void enqueue() {
        if (this.minecartChest != null) {
            this.processPos(this.minecartChest.getBlockPos(), 1);
        } else if (this.pos != null) {
            this.handlePos(this.pos);
        }
    }

    private void drain() {
        if (this.minecartChest != null) {
            this.longs.add(this.minecartChest.getBlockPos().asLong());
        } else if (this.pos != null) {
            this.longs.add(this.pos.asLong());
        }
    }

    @EventInit
    public void onPacketReceive(EventPacket event) {
        if (!event.isReceive()) {
            return;
        }
        Packet<?> packet = event.getPacket();
        if (packet instanceof PlayerPositionLookS2CPacket && this.teleport.get() && this.fly().isReady(null)) {
            this.fly().tick(mc.player);
        }
        if (packet instanceof GameMessageS2CPacket chatPacket) {
            String otherText = chatPacket.content().getString().toLowerCase(Locale.ROOT);
            if (otherText.contains("извините, но вы не можете") && this.searchMode == SearchMode.OPEN && this.enabled) {
                BlockPos otherPos = this.minecartChest != null ? this.minecartChest.getBlockPos() : this.pos;
                if (otherPos != null) {
                    this.nextBlockPos = otherPos.toImmutable();
                }
                return;
            }
            if (otherText.contains("не можете сломать блок")) {
                this.locked = true;
            }
        }
    }

    @EventInit
    public void onPacketSend(EventPacketPostSend event) {
        if (this.fly().isReady(event.getPacket())) {
            this.fly().tick(mc.player);
        }
    }

    private void track() {
        boolean flag = this.teleport.get();
        if (flag != this.initialized) {
            this.initialized = flag;
            this.fly().reset();
            this.text = null;
            this.total = 0;
            this.elapsedMs = Long.MIN_VALUE;
            this.lastBlockPos = null;
            this.valid = false;
            this.lastTickMs = 0L;
            this.elapsed = 0;
            this.broadcast();
            this.cleanup();
            if (flag && this.searchMode == SearchMode.EXPLORE) {
                this.currentBlockPos = null;
                this.searchMode = SearchMode.SEARCH;
            }
            if (flag && this.isVisible()) {
                NechegoDobyvatScanner.tick();
                NechegoDobyvatScanner.clear();
            }
            if (!flag) {
                if (this.searchMode != SearchMode.GOTO || this.minecartChest == null && this.pos == null) {
                    if (this.searchMode == SearchMode.EXPLORE && this.currentBlockPos != null) {
                        this.configure();
                    }
                } else {
                    this.enqueue();
                }
            }
        }
    }

    private boolean isPosValid(BlockPos otherPos, double value) {
        double delta = mc.player.getX() - (otherPos.getX() + 0.5);
        double alpha = mc.player.getZ() - (otherPos.getZ() + 0.5);
        return delta * delta + alpha * alpha <= value * value;
    }

    private void advance() {
        ScreenHandler containerMenu = mc.player.currentScreenHandler;
        if (!(containerMenu instanceof GenericContainerScreenHandler)) {
            this.refresh(false);
        } else {
            int index = Math.max(0, containerMenu.slots.size() - 36);
            Slot slot = this.selectSlot(containerMenu, index);
            if (slot == null) {
                this.applyContainerMenu(containerMenu);
                this.refresh(true);
            } else if (this.lastStopWatch.isReached(5000L)) {
                this.applyContainerMenu(containerMenu);
                this.refresh(false);
            } else if (this.currentStopWatch.every(this.computeTime()) && mc.interactionManager != null) {
                mc.interactionManager.clickSlot(containerMenu.syncId, slot.id, 0, SlotActionType.QUICK_MOVE, mc.player);
            }
        }
    }

    private void align() {
        this.visible = false;
    }

    private void handle() {
        ScreenHandler containerMenu = mc.player.currentScreenHandler;
        if (!(containerMenu instanceof GenericContainerScreenHandler)) {
            this.invoke();
        } else {
            int index = Math.max(0, containerMenu.slots.size() - 36);
            Slot slot = null;
            for (int i = 0; i < index; i++) {
                Slot otherSlot = containerMenu.slots.get(i);
                ItemStack stack = otherSlot.getStack();
                if (!stack.isEmpty() && this.isStackValid(stack)) {
                    slot = otherSlot;
                    break;
                }
            }
            if (slot == null) {
                this.applyContainerMenu(containerMenu);
                this.invoke();
            } else {
                if (this.vykidyvatMusor.get() && !this.isContainerMenuValid(containerMenu, index, slot.getStack()) && this.isContainerMenuValid(containerMenu, index)) {
                    Slot nextSlot = this.selectAbstractContainerMenu(containerMenu, index);
                    if (nextSlot != null) {
                        if (this.currentStopWatch.every(this.computeTime())) {
                            if (mc.interactionManager != null) {
                                mc.interactionManager.clickSlot(containerMenu.syncId, nextSlot.id, 0, SlotActionType.QUICK_MOVE, mc.player);
                            }
                            if (!this.ready) {
                                this.handleText("dumping junk for loot");
                            }
                            this.ready = true;
                        }
                        return;
                    }
                }
                if (this.currentStopWatch.every(this.computeTime())) {
                    ItemStack otherStack = slot.getStack();
                    boolean flag = this.isValidItemStack(otherStack);
                    if (mc.interactionManager != null) {
                        mc.interactionManager.clickSlot(containerMenu.syncId, slot.id, 0, SlotActionType.QUICK_MOVE, mc.player);
                    }
                    if (!this.running) {
                        this.handleText(flag ? "taking key card" : "taking extra loot");
                    }
                    this.running = true;
                }
            }
        }
    }

    private void rebuild() {
        this.ticks = 0;
        this.delay = 0;
        this.interval = -1;
        this.duration = 0;
        this.pending = false;
    }

    private void restore() {
        if (mc.player != null && mc.getNetworkHandler() != null) {
            this.interval = mc.player.getInventory().getSelectedSlot();
            int index = this.interval == 0 ? 1 : 0;
            mc.interactionManager.cancelBlockBreaking();
            this.sendCount(index);
            this.pending = true;
            this.duration = 1;
            this.handleText("resyncing tool slot");
        }
    }

    private long computeTime(BlockPos otherPos) {
        return this.calculate(otherPos.getX(), otherPos.getZ());
    }

    private void adjust() {
        this.cleanup();
        if (!this.visible) {
            if (mc.getNetworkHandler() == null) {
                this.refresh(false);
            } else {
                mc.getNetworkHandler().sendChatCommand("ec f");
                this.visible = true;
                this.lastStopWatch.reset();
                this.handleText("opening /ec");
            }
        } else if (mc.player.currentScreenHandler instanceof GenericContainerScreenHandler) {
            this.currentStopWatch.reset();
            this.lastStopWatch.reset();
            this.searchMode = SearchMode.EC_STORE;
        } else {
            if (this.lastStopWatch.isReached(5000L)) {
                this.refresh(false);
            }
        }
    }

    private void cleanup() {
        this.setKey(mc.options.forwardKey, false);
        this.setKey(mc.options.backKey, false);
        this.setKey(mc.options.leftKey, false);
        this.setKey(mc.options.rightKey, false);
        this.setKey(mc.options.sprintKey, false);
        this.setKey(mc.options.jumpKey, false);
    }

    private BlockPos calculatePos(BlockPos otherPos, int index, int size, boolean flag) {
        if (otherPos == null) {
            return null;
        }
        BlockPos nextPos = null;
        double value = Double.MAX_VALUE;
        int width = Math.max(1, index);
        int height = Math.max(1, size);
        for (int i = -height; i <= height; i++) {
            for (int j = -width; j <= width; j++) {
                for (int k = -width; k <= width; k++) {
                    BlockPos prevPos = otherPos.add(j, i, k);
                    if (this.scanPos(prevPos) && (!flag || !this.isValidPos(prevPos))) {
                        double delta = j * j + i * i + k * k;
                        double alpha = mc.player.squaredDistanceTo(Vec3d.ofCenter(prevPos));
                        double scale = delta * 1000.0 + alpha;
                        if (scale < value) {
                            value = scale;
                            nextPos = prevPos;
                        }
                    }
                }
            }
        }
        return nextPos;
    }

    private void clear() {
        this.searchMode = SearchMode.SEARCH;
        this.trigger();
        this.longs.clear();
        this.blockPosItems.clear();
        this.nextBlockPos = null;
        this.currentLongs.clear();
        this.lastLongs.clear();
        this.currentBlockPos = null;
        this.lastBlockPos = null;
        this.elapsedMs = Long.MIN_VALUE;
        this.locked = false;
        this.timestamp = 0L;
        this.count = 0;
        this.stopWatch.reset();
        this.currentStopWatch.reset();
        this.lastStopWatch.reset();
        this.nextStopWatch.reset();
        this.prevStopWatch.reset();
        this.activeStopWatch.reset();
        this.pendingStopWatch.reset();
        this.cachedStopWatch.reset();
        this.dirty = false;
        this.text = null;
        this.total = 0;
        this.initialized = false;
        this.valid = false;
        this.lastTickMs = 0L;
        this.elapsed = 0;
        this.rebuild();
    }

    private Vec3d resolveVec() {
        if (this.minecartChest != null) {
            return this.minecartChest.getBoundingBox().getCenter();
        } else {
            return this.pos != null ? Vec3d.ofCenter(this.pos) : null;
        }
    }

    private boolean isTextValid(String otherText, boolean flag) {
        if (mc.getNetworkHandler() == null) {
            return false;
        }
        if (this.text != null) {
            return false;
        }
        if (!flag && !this.prevStopWatch.every(500L)) {
            return false;
        }
        this.cleanup();
        this.setKey(mc.options.leftKey, false);
        this.setKey(mc.options.rightKey, false);
        this.setKey(mc.options.backKey, false);
        this.text = otherText;
        this.total = 5;
        this.prevStopWatch.reset();
        return true;
    }

    private boolean isVisible() {
        return NechegoDobyvatScanner.canRun();
    }

    private void submit() {
        this.elapsedMs = Long.MIN_VALUE;
        this.lastBlockPos = null;
        this.text = null;
        this.total = 0;
        this.cleanup();
        if (this.hasTarget()) {
            NechegoDobyvatScanner.tick();
            NechegoDobyvatScanner.clear();
            this.prevStopWatch.reset();
        }
    }

    private void updateView() {
        this.elapsed++;
        if (this.elapsed >= 100) {
            this.elapsed = 0;
            this.handleText("teleport target unavailable, skipping");
            this.drain();
            this.trigger();
            this.searchMode = SearchMode.SEARCH;
        }
    }

    private boolean isContainerMenuValid(ScreenHandler containerMenu, int index, ItemStack stack) {
        for (int i = index; i < containerMenu.slots.size(); i++) {
            ItemStack otherStack = containerMenu.slots.get(i).getStack();
            if (otherStack.isEmpty()) {
                return true;
            }
            if (ItemStack.areEqual(otherStack, stack) && otherStack.getCount() < otherStack.getMaxCount()) {
                return true;
            }
        }
        return false;
    }

    private Slot selectAbstractContainerMenu(ScreenHandler containerMenu, int index) {
        for (int i = index; i < containerMenu.slots.size(); i++) {
            Slot slot = containerMenu.slots.get(i);
            ItemStack stack = slot.getStack();
            if (!stack.isEmpty() && this.selectItemStack(stack)) {
                return slot;
            }
        }
        return null;
    }

    private boolean matchesPos(BlockPos otherPos) {
        if (otherPos == null) {
            return false;
        } else {
            return this.pos != null ? this.pos.equals(otherPos) : this.minecartChest != null && this.minecartChest.getBlockPos().equals(otherPos);
        }
    }

    private void configure() {
        this.updateExplore(true);
    }

    private BlockHitResult computeHit(Vec3d vec, Vec3d otherVec) {
        return mc.world.raycast(new RaycastContext(vec, otherVec, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
    }

    private boolean matches() {
        if (!this.ec.get()
            || this.searchMode == SearchMode.EC_OPEN
            || this.searchMode == SearchMode.EC_STORE
            || !this.pendingStopWatch.isReached(30000L)) {
            return false;
        } else if (this.searchMode == SearchMode.OPEN
            || this.searchMode == SearchMode.LOOT
            || this.searchMode == SearchMode.BREAK
            || this.searchMode == SearchMode.BREAK_CART) {
            return false;
        } else if (!this.select()) {
            this.pendingStopWatch.reset();
            return false;
        } else {
            this.submit();
            this.cleanup();
            this.trigger();
            this.visible = false;
            this.lastStopWatch.reset();
            this.currentStopWatch.reset();
            this.handleText("depositing farmed loot to /ec");
            this.searchMode = SearchMode.EC_OPEN;
            return true;
        }
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (!this.enable || mc.player == null || mc.world == null) {
            return;
        }
        this.onPlayerTickEvent();
    }

    private enum SearchMode {
        SEARCH,
        GOTO,
        OPEN,
        LOOT,
        EC_OPEN,
        EC_STORE,
        BREAK,
        BREAK_CART,
        EXPLORE;
    }
}
