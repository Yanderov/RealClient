package realclient.bots.mine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import realclient.bots.BotContext;
import realclient.module.impl.player.Bots;

/**
 * SantaClient's mine engine: rejoins the anarchy, warps to the mines, walks to a corner, digs down three blocks
 * at a time and tunnels along the rows, picking nearby ores; then moves on to the next mine and anarchy.
 */
public final class BotMiner {
    private enum Phase { START, RECONNECT, WAIT_WORLD, WARP, WAIT_WARP, MINE, FINISHED }

    private enum Step { GO_START, DESCEND, TUNNEL }

    private record Node(BlockPos pos, Node parent, double cost, double heuristic) {
        double total() {
            return cost + heuristic;
        }
    }

    private static final MinecraftClient mc = MinecraftClient.getInstance();
    private static final List<BotMineArea> MINES = List.of(
            BotMineArea.of("Обычная шахта", "warp mine", -154, 61, -188, -174, 52, -168),
            BotMineArea.of("Эндер шахта", "warp mine2", -147, 62, -141, -127, 51, -161));
    private static final Set<Item> TRASH = Set.of(Items.GOLD_NUGGET, Items.NETHERRACK, Items.SMOOTH_STONE,
            Items.NETHER_BRICKS, Items.NETHER_BRICK);
    private static final Pattern DRILL = Pattern.compile("бур\\s+(iii|ii|i|\\d)\\b");

    private final BotRejoin rejoin;
    private final BotMineInput input = new BotMineInput();
    private final Random random = new Random();
    private final List<String> messages = new ArrayList<>();
    private final Map<ItemStack, Integer> drills = new WeakHashMap<>();
    private Phase phase = Phase.START;
    private long phaseAt;
    private int anarchy;
    private int mine;
    private int retries;
    private int warps;
    private Object worldBefore;
    private long arrivedAt;
    private Vec3d warpFrom;
    private long warpedAt;
    private final Set<BlockPos> skipped = new HashSet<>();
    private int blocksLeft;
    private boolean unloaded;
    private int scanCooldown;
    private int trashCooldown;
    private boolean throwing;
    private BlockPos breaking;
    private long breakingSince;
    private Step step;
    private int rowX;
    private int rowZ;
    private int rowDirection;
    private int descendFrom;
    private int descendTo;
    private boolean fromCorner;
    private int lastX;
    private long lastXAt;
    private BlockPos goal;
    private List<BlockPos> path = List.of();
    private int pathIndex;
    private long pathAt;
    private int pathFails;
    private Vec3d progressFrom;
    private long progressAt;
    private boolean aiming;
    private float targetYaw;
    private float targetPitch;
    private long frameAt;
    private float stiffness = 10.0F;
    private long stiffnessAt;
    private float yawSpeed;
    private float pitchSpeed;
    private float yawRest;
    private float pitchRest;

    public BotMiner(BotRejoin rejoin) {
        this.rejoin = rejoin;
    }

    public void tick() {
        if (this.phase == Phase.FINISHED) return;
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null || mc.interactionManager == null) return;
        this.rejoin.tick();
        if (this.rejoin.active()) {
            if (this.phase == Phase.WAIT_WORLD) this.phaseAt = System.currentTimeMillis();
            idle(player);
            return;
        }
        switch (this.phase) {
            case START -> start(player);
            case RECONNECT -> reconnect(player);
            case WAIT_WORLD -> waitWorld(player);
            case WARP -> warp(player);
            case WAIT_WARP -> waitWarp(player);
            case MINE -> mine(player);
            default -> { }
        }
    }

    public void stop() {
        if (this.rejoin.active() && this.phase != Phase.MINE) this.rejoin.stop();
        releaseControls();
        this.phase = Phase.FINISHED;
    }

    public boolean finished() {
        return this.phase == Phase.FINISHED;
    }

    public List<String> drainMessages() {
        if (this.messages.isEmpty()) return List.of();
        List<String> drained = new ArrayList<>(this.messages);
        this.messages.clear();
        return drained;
    }

    private void start(ClientPlayerEntity player) {
        int pickaxe = bestPickaxe(player);
        if (pickaxe == -1) {
            finish("Нет кирки в инвентаре");
            return;
        }
        int drill = drillLevel(player.getInventory().getStack(pickaxe));
        say("Кирка: " + switch (drill) {
            case 0 -> "без бура";
            case 1 -> "Бур I (3x1)";
            default -> "Бур " + "I".repeat(Math.min(drill, 3)) + " (3x3)";
        });
        this.retries = 0;
        this.warps = 0;
        this.anarchy = findAnarchy(Bots.firstAnarchy() - 1, false);
        if (this.anarchy == -1) {
            finish("Все анархии из диапазона в списке пропуска");
            return;
        }
        this.mine = 0;
        setPhase(Phase.RECONNECT);
    }

    private void reconnect(ClientPlayerEntity player) {
        idle(player);
        if (this.retries > 0 && !elapsed(3000L)) return;
        this.worldBefore = null;
        this.rejoin.start(this.anarchy);
        if (!this.rejoin.active()) {
            retry("не удалось начать .rct " + this.anarchy);
        } else {
            say("Захожу на анархию " + this.anarchy);
            setPhase(Phase.WAIT_WORLD);
        }
    }

    private void waitWorld(ClientPlayerEntity player) {
        idle(player);
        long now = System.currentTimeMillis();
        if (this.worldBefore == null) {
            this.worldBefore = mc.world;
            this.arrivedAt = 0L;
        } else if (this.arrivedAt == 0L && mc.world != this.worldBefore) {
            this.arrivedAt = now;
        }
        if (this.arrivedAt != 0L && now - this.arrivedAt >= 1500L) {
            this.retries = 0;
            this.warps = 0;
            this.mine = 0;
            setPhase(Phase.WARP);
        } else if (elapsed(25000L)) {
            retry("не дождался входа на анархию " + this.anarchy);
        }
    }

    private void warp(ClientPlayerEntity player) {
        idle(player);
        if (this.warps > 0 && !elapsed(3000L)) return;
        this.warpFrom = player.getEntityPos();
        this.worldBefore = mc.world;
        this.warpedAt = 0L;
        player.networkHandler.sendChatCommand(area().command());
        setPhase(Phase.WAIT_WARP);
    }

    private void waitWarp(ClientPlayerEntity player) {
        idle(player);
        long now = System.currentTimeMillis();
        if (this.warpedAt == 0L
                && (mc.world != this.worldBefore || player.getEntityPos().distanceTo(this.warpFrom) > 3.0)) {
            this.warpedAt = now;
        }
        if (this.warpedAt != 0L && now - this.warpedAt >= 700L) {
            startMining();
        } else if (elapsed(6000L)) {
            if (area().distance(player.getEntityPos()) < 96.0) {
                startMining();
            } else if (++this.warps >= 3) {
                retry("/" + area().command() + " не сработал на анархии " + this.anarchy);
            } else {
                setPhase(Phase.WARP);
            }
        }
    }

    private void startMining() {
        this.skipped.clear();
        stopBreaking();
        this.blocksLeft = 0;
        this.unloaded = false;
        clearPath();
        this.scanCooldown = 0;
        this.step = null;
        setPhase(Phase.MINE);
    }

    private void mine(ClientPlayerEntity player) {
        BotMineArea area = area();
        if (player.isDead()) {
            idle(player);
            return;
        }
        if (area.distance(player.getEntityPos()) > 96.0) {
            stopBreaking();
            this.warps = 0;
            setPhase(Phase.WARP);
            return;
        }
        if (--this.scanCooldown <= 0) {
            scan(area);
            this.scanCooldown = 20;
        }
        if (this.unloaded) {
            walkTo(player, area.entry(), null);
        } else if (this.blocksLeft == 0) {
            nextMine(player, area, "раскопана");
        } else if (!selectPickaxe(player)) {
            finish("Кирка закончилась");
        } else if (!dropTrash(player)) {
            if (this.step == null) pickCorner(player, area);
            switch (this.step) {
                case GO_START -> goStart(player, area);
                case DESCEND -> descend(player, area);
                case TUNNEL -> tunnel(player, area);
            }
        }
    }

    private void nextMine(ClientPlayerEntity player, BotMineArea area, String reason) {
        stopBreaking();
        idle(player);
        this.mine++;
        if (this.mine < MINES.size()) {
            say(area.name() + " " + reason + " — /" + area().command());
            this.warps = 0;
            setPhase(Phase.WARP);
        } else {
            say(area.name() + " " + reason + " — следующая анархия");
            nextAnarchy();
        }
    }

    private void nextAnarchy() {
        this.anarchy = findAnarchy(this.anarchy, Bots.loopAnarchies());
        if (this.anarchy == -1) {
            finish("Все анархии пройдены");
            return;
        }
        this.retries = 0;
        this.mine = 0;
        setPhase(Phase.RECONNECT);
    }

    private static int findAnarchy(int after, boolean loop) {
        int first = Bots.firstAnarchy();
        int last = Bots.lastAnarchy();
        int anarchy = after;
        for (int i = 0; i <= last - first + 1; i++) {
            if (++anarchy > last) {
                if (!loop) return -1;
                anarchy = first;
            }
            if (!BotRejoin.BLOCKED.contains(anarchy)) return anarchy;
        }
        return -1;
    }

    private void retry(String reason) {
        if (++this.retries > 2) {
            say(reason + " — пропускаю");
            nextAnarchy();
        } else {
            say(reason + " — повтор");
            setPhase(Phase.RECONNECT);
        }
    }

    private void finish(String message) {
        say(message);
        releaseControls();
        this.phase = Phase.FINISHED;
    }

    private void pickCorner(ClientPlayerEntity player, BotMineArea area) {
        BlockPos min = area.min();
        BlockPos max = area.max();
        boolean west = Math.abs(player.getX() - min.getX()) <= Math.abs(player.getX() - (max.getX() + 1));
        boolean north = Math.abs(player.getZ() - min.getZ()) <= Math.abs(player.getZ() - (max.getZ() + 1));
        this.rowX = west ? min.getX() + 1 : max.getX() - 1;
        this.rowZ = north ? min.getZ() + 1 : max.getZ() - 1;
        this.rowDirection = west ? 1 : -1;
        this.step = Step.GO_START;
        clearPath();
        say(area.name() + ": иду в угол " + this.rowX + " " + this.rowZ);
    }

    private void goStart(ClientPlayerEntity player, BotMineArea area) {
        BlockPos at = player.getBlockPos();
        if (player.isOnGround() && at.getX() == this.rowX && at.getZ() == this.rowZ) {
            beginDescend(at, true);
        } else {
            BlockPos corner = new BlockPos(this.rowX, surfaceY(area, this.rowX, this.rowZ), this.rowZ);
            walkTo(player, corner, pos -> pos.getX() == this.rowX && pos.getZ() == this.rowZ);
        }
    }

    private void beginDescend(BlockPos at, boolean corner) {
        this.step = Step.DESCEND;
        this.fromCorner = corner;
        this.descendFrom = at.getY();
        this.descendTo = Math.max(at.getY() - 3, area().min().getY());
        stopBreaking();
    }

    private void descend(ClientPlayerEntity player, BotMineArea area) {
        if (!player.isOnGround()) {
            idle(player);
            return;
        }
        BlockPos at = player.getBlockPos();
        BlockPos below = at.down();
        boolean bottom = at.getY() <= this.descendTo || !area.contains(below) || !breakable(below) && !passable(below);
        if (bottom) {
            if (at.getY() >= this.descendFrom && !this.fromCorner) nextMine(player, area, "пройдена до дна");
            else beginTunnel(at);
        } else if (centerOn(player, at)) {
            if (!breakable(below)) {
                idle(player);
            } else {
                breakBlock(player, below,
                        new Vec3d(below.getX() + 0.5 + jitter(0.15), below.getY() + 0.98, below.getZ() + 0.5 + jitter(0.15)));
            }
        }
    }

    private void beginTunnel(BlockPos at) {
        this.step = Step.TUNNEL;
        this.rowZ = at.getZ();
        this.lastX = at.getX();
        this.lastXAt = System.currentTimeMillis();
        stopBreaking();
    }

    private void tunnel(ClientPlayerEntity player, BotMineArea area) {
        if (!player.isOnGround()) {
            idle(player);
            return;
        }
        BlockPos at = player.getBlockPos();
        long now = System.currentTimeMillis();
        if (at.getX() != this.lastX) {
            this.lastX = at.getX();
            this.lastXAt = now;
        }
        BlockPos ore = nearestOre(player, area, at);
        if (ore != null) {
            this.lastXAt = now;
            breakBlock(player, ore, Vec3d.ofCenter(ore));
            return;
        }
        BlockPos ahead = new BlockPos(at.getX() + this.rowDirection, at.getY(), this.rowZ);
        if (ahead.getX() < area.min().getX() || ahead.getX() > area.max().getX() || now - this.lastXAt > 5000L) {
            turn(player, area, at);
            return;
        }
        double faceX = ahead.getX() + 0.5 - this.rowDirection * 0.49;
        BlockPos above = ahead.up();
        if (breakable(above)) {
            breakBlock(player, above,
                    new Vec3d(faceX, above.getY() + 0.5 + jitter(0.2), this.rowZ + 0.5 + jitter(0.2)));
        } else if (breakable(ahead)) {
            breakBlock(player, ahead,
                    new Vec3d(faceX, ahead.getY() + 0.5 + jitter(0.2), this.rowZ + 0.5 + jitter(0.2)));
        } else {
            stopBreaking();
            Vec3d target = new Vec3d(ahead.getX() + 0.5, ahead.getY(), this.rowZ + 0.5);
            float yaw = angles(player.getEyePos(), target)[0];
            lookAt(player, yaw, 15.0F);
            this.input.release();
            this.input.forward = Math.abs(MathHelper.wrapDegrees(yaw - player.getYaw())) < 40.0F;
            takeInput(player);
        }
    }

    private void turn(ClientPlayerEntity player, BotMineArea area, BlockPos at) {
        stopBreaking();
        idle(player);
        this.rowDirection = -this.rowDirection;
        if (at.getY() <= area.min().getY()) nextMine(player, area, "пройдена до дна");
        else beginDescend(at, false);
    }

    private BlockPos nearestOre(ClientPlayerEntity player, BotMineArea area, BlockPos at) {
        Vec3d eyes = player.getEyePos();
        double reach = player.getBlockInteractionRange() - 0.3;
        double reachSquared = reach * reach;
        if (this.breaking != null && isOre(this.breaking) && breakable(this.breaking)
                && eyes.squaredDistanceTo(Vec3d.ofCenter(this.breaking)) <= reachSquared) {
            return this.breaking;
        }
        int radius = (int) Math.ceil(reach);
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.iterate(at.add(-radius, 0, -radius), at.add(radius, radius + 1, radius))) {
            if (!area.contains(pos) || !isOre(pos) || !breakable(pos)) continue;
            double distance = eyes.squaredDistanceTo(Vec3d.ofCenter(pos));
            if (distance > reachSquared || distance >= bestDistance || !visible(eyes, pos)) continue;
            bestDistance = distance;
            best = pos.toImmutable();
        }
        return best;
    }

    private boolean isOre(BlockPos pos) {
        BlockState state = mc.world.getBlockState(pos);
        if (state.isOf(Blocks.ANCIENT_DEBRIS)) return true;
        return Registries.BLOCK.getId(state.getBlock()).getPath().endsWith("_ore");
    }

    private int surfaceY(BotMineArea area, int x, int z) {
        for (int y = area.max().getY(); y >= area.min().getY(); y--) {
            if (!passable(new BlockPos(x, y, z))) return y + 1;
        }
        return area.min().getY();
    }

    private boolean centerOn(ClientPlayerEntity player, BlockPos pos) {
        double x = pos.getX() + 0.5 - player.getX();
        double z = pos.getZ() + 0.5 - player.getZ();
        if (x * x + z * z < 0.04) return true;
        stopBreaking();
        float yaw = angles(player.getEyePos(), new Vec3d(pos.getX() + 0.5, player.getY(), pos.getZ() + 0.5))[0];
        lookAt(player, yaw, 60.0F);
        this.input.release();
        this.input.sneak = true;
        this.input.forward = Math.abs(MathHelper.wrapDegrees(yaw - player.getYaw())) < 30.0F;
        takeInput(player);
        return false;
    }

    private void scan(BotMineArea area) {
        int count = 0;
        this.unloaded = false;
        for (BlockPos pos : BlockPos.iterate(area.min(), area.max())) {
            if (!mc.world.isPosLoaded(pos)) this.unloaded = true;
            else if (breakable(pos)) count++;
        }
        this.blocksLeft = count;
    }

    private void breakBlock(ClientPlayerEntity player, BlockPos pos, Vec3d aim) {
        long now = System.currentTimeMillis();
        if (!pos.equals(this.breaking)) {
            stopBreaking();
            this.breaking = pos;
            this.breakingSince = now;
        }
        if (now - this.breakingSince > 7000L) {
            this.skipped.add(pos);
            stopBreaking();
            return;
        }
        this.input.release();
        takeInput(player);
        float[] angles = angles(player.getEyePos(), aim);
        lookAt(player, angles[0], angles[1]);
        BlockHitResult hit = crosshair(player);
        if (hit != null && hit.getBlockPos().equals(pos)) {
            if (mc.interactionManager.updateBlockBreakingProgress(pos, hit.getSide())) player.swingHand(Hand.MAIN_HAND);
            if (mc.world.getBlockState(pos).isAir()) this.breaking = null;
        }
    }

    private void stopBreaking() {
        if (this.breaking != null && mc.interactionManager != null) mc.interactionManager.cancelBlockBreaking();
        this.breaking = null;
    }

    private boolean breakable(BlockPos pos) {
        if (this.skipped.contains(pos) || !mc.world.isPosLoaded(pos)) return false;
        BlockState state = mc.world.getBlockState(pos);
        return !state.isAir() && state.getFluidState().isEmpty() && state.getHardness(mc.world, pos) >= 0.0F;
    }

    private boolean visible(Vec3d eyes, BlockPos pos) {
        BlockHitResult hit = mc.world.raycast(new RaycastContext(eyes, Vec3d.ofCenter(pos),
                RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, mc.player));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(pos);
    }

    private BlockHitResult crosshair(ClientPlayerEntity player) {
        Vec3d eyes = player.getEyePos();
        Vec3d end = eyes.add(player.getRotationVec(1.0F).multiply(player.getBlockInteractionRange()));
        BlockHitResult hit = mc.world.raycast(new RaycastContext(eyes, end,
                RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, player));
        return hit.getType() == HitResult.Type.BLOCK ? hit : null;
    }

    private double jitter(double amount) {
        return (this.random.nextDouble() - 0.5) * 2.0 * amount;
    }

    private int bestPickaxe(ClientPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        BlockState stone = Blocks.STONE.getDefaultState();
        int selected = inventory.getSelectedSlot();
        int best = -1;
        float bestScore = 0.0F;
        for (int i = -1; i < 36; i++) {
            int slot = i == -1 ? selected : i;
            if (i == slot && slot == selected) continue;
            ItemStack stack = inventory.getStack(slot);
            if (!stack.isIn(ItemTags.PICKAXES) || stack.isDamageable() && stack.getMaxDamage() - stack.getDamage() <= 2) {
                continue;
            }
            float score = drillLevel(stack) * 1000.0F + stack.getMiningSpeedMultiplier(stone);
            if (score > bestScore) {
                bestScore = score;
                best = slot;
            }
        }
        return best;
    }

    private int drillLevel(ItemStack stack) {
        Integer cached = this.drills.get(stack);
        if (cached != null) return cached;
        int level = 0;
        try {
            for (Text line : stack.getTooltip(Item.TooltipContext.create(mc.world), mc.player, TooltipType.BASIC)) {
                String text = line.getString().replaceAll("§.", "").toLowerCase(Locale.ROOT);
                Matcher matcher = DRILL.matcher(text);
                if (matcher.find()) {
                    level = switch (matcher.group(1)) {
                        case "i" -> 1;
                        case "ii" -> 2;
                        case "iii" -> 3;
                        default -> Integer.parseInt(matcher.group(1));
                    };
                    break;
                }
            }
        } catch (Exception ignored) {
        }
        this.drills.put(stack, level);
        return level;
    }

    private boolean dropTrash(ClientPlayerEntity player) {
        if (this.trashCooldown > 0) {
            this.trashCooldown--;
            return false;
        }
        if (mc.currentScreen != null) return false;
        PlayerInventory inventory = player.getInventory();
        int trash = 0;
        int empty = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (stack.isEmpty()) empty++;
            else if (TRASH.contains(stack.getItem())) trash++;
        }
        if (!this.throwing && (trash >= 18 || empty == 0 && trash > 0)) this.throwing = true;
        if (!this.throwing) {
            this.trashCooldown = 10;
            return false;
        }
        if (trash == 0) {
            this.throwing = false;
            return false;
        }
        stopBreaking();
        idle(player);
        int thrown = 0;
        for (int slot = 0; slot < 36 && thrown < 2; slot++) {
            if (TRASH.contains(inventory.getStack(slot).getItem())) {
                int handlerSlot = slot < 9 ? 36 + slot : slot;
                mc.interactionManager.clickSlot(player.playerScreenHandler.syncId, handlerSlot, 1, SlotActionType.THROW, player);
                thrown++;
            }
        }
        return true;
    }

    private boolean selectPickaxe(ClientPlayerEntity player) {
        int slot = bestPickaxe(player);
        if (slot == -1) return false;
        PlayerInventory inventory = player.getInventory();
        int selected = inventory.getSelectedSlot();
        if (slot == selected) return true;
        stopBreaking();
        if (slot < 9) {
            inventory.setSelectedSlot(slot);
            player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(slot));
        } else {
            mc.interactionManager.clickSlot(player.playerScreenHandler.syncId, slot, selected, SlotActionType.SWAP, player);
        }
        return true;
    }

    private void walkTo(ClientPlayerEntity player, BlockPos target, Predicate<BlockPos> arrived) {
        if (!target.equals(this.goal)) {
            clearPath();
            this.goal = target;
        }
        stopBreaking();
        long now = System.currentTimeMillis();
        if ((this.pathIndex >= this.path.size() || now - this.pathAt > 4000L) && player.isOnGround()) {
            List<BlockPos> found = findPath(player, this.goal, arrived != null ? arrived : this.goal::equals);
            if (found == null) {
                if (++this.pathFails > 3) {
                    clearPath();
                    this.step = null;
                    idle(player);
                    return;
                }
                found = List.of(this.goal);
            }
            this.path = found;
            this.pathIndex = 0;
            this.pathAt = now;
        }
        while (this.pathIndex < this.path.size() && reached(player, this.path.get(this.pathIndex))) this.pathIndex++;
        if (this.pathIndex >= this.path.size()) {
            idle(player);
            checkStuck(player, now);
            return;
        }
        BlockPos next = this.path.get(this.pathIndex);
        Vec3d point = new Vec3d(next.getX() + 0.5, next.getY(), next.getZ() + 0.5);
        float yaw = angles(player.getEyePos(), point)[0];
        lookAt(player, yaw, 12.0F);
        boolean facing = Math.abs(MathHelper.wrapDegrees(yaw - player.getYaw())) < 50.0F;
        this.input.release();
        this.input.forward = facing;
        this.input.sprint = facing && pathLength(player) > 3.0;
        this.input.jump = player.isOnGround()
                && (next.getY() > player.getY() + 0.5 || facing && player.horizontalCollision);
        takeInput(player);
        checkStuck(player, now);
    }

    private double pathLength(ClientPlayerEntity player) {
        double length = 0.0;
        Vec3d from = player.getEntityPos();
        for (int i = this.pathIndex; i < this.path.size(); i++) {
            Vec3d to = Vec3d.ofBottomCenter(this.path.get(i));
            length += from.distanceTo(to);
            from = to;
        }
        return length;
    }

    private boolean reached(ClientPlayerEntity player, BlockPos pos) {
        double x = pos.getX() + 0.5 - player.getX();
        double z = pos.getZ() + 0.5 - player.getZ();
        return x * x + z * z < 0.16 && player.getY() >= pos.getY() - 0.5;
    }

    private void checkStuck(ClientPlayerEntity player, long now) {
        Vec3d at = player.getEntityPos();
        if (this.progressFrom == null || at.distanceTo(this.progressFrom) > 0.6) {
            this.progressFrom = at;
            this.progressAt = now;
        } else if (now - this.progressAt >= 3000L) {
            this.progressFrom = null;
            this.path = List.of();
            this.pathFails++;
        }
    }

    private void clearPath() {
        this.goal = null;
        this.path = List.of();
        this.pathIndex = 0;
        this.pathFails = 0;
        this.progressFrom = null;
    }

    private List<BlockPos> findPath(ClientPlayerEntity player, BlockPos target, Predicate<BlockPos> arrived) {
        BlockPos from = player.getBlockPos();
        Vec3d aim = Vec3d.ofBottomCenter(target);
        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(Node::total));
        Map<BlockPos, Node> nodes = new HashMap<>();
        Set<BlockPos> closed = new HashSet<>();
        Node start = new Node(from, null, 0.0, distance(from, aim));
        open.add(start);
        nodes.put(from, start);
        Node closest = start;
        int visited = 0;
        while (!open.isEmpty() && visited++ < 4000) {
            Node node = open.poll();
            if (!closed.add(node.pos())) continue;
            if (arrived.test(node.pos())) return trace(node);
            if (node.heuristic() < closest.heuristic()) closest = node;
            for (Direction direction : Direction.Type.HORIZONTAL) {
                BlockPos side = node.pos().offset(direction);
                if (standable(side)) {
                    relax(open, nodes, closed, node, side, 1.0, aim);
                } else if (passable(side) && passable(side.up())) {
                    for (int drop = 1; drop <= 3; drop++) {
                        BlockPos lower = side.down(drop);
                        if (standable(lower)) {
                            relax(open, nodes, closed, node, lower, 1.0 + drop * 0.5, aim);
                            break;
                        }
                        if (!passable(lower)) break;
                    }
                } else if (standable(side.up()) && passable(node.pos().up(2))) {
                    relax(open, nodes, closed, node, side.up(), 2.0, aim);
                }
            }
        }
        return !open.isEmpty() && closest != start ? trace(closest) : null;
    }

    private static void relax(PriorityQueue<Node> open, Map<BlockPos, Node> nodes, Set<BlockPos> closed, Node from,
                              BlockPos pos, double step, Vec3d aim) {
        if (closed.contains(pos)) return;
        double cost = from.cost() + step;
        Node known = nodes.get(pos);
        if (known != null && known.cost() <= cost) return;
        Node node = new Node(pos, from, cost, distance(pos, aim));
        nodes.put(pos, node);
        open.add(node);
    }

    private static double distance(BlockPos pos, Vec3d point) {
        return Math.sqrt(Vec3d.ofBottomCenter(pos).squaredDistanceTo(point));
    }

    private static List<BlockPos> trace(Node end) {
        List<BlockPos> result = new ArrayList<>();
        for (Node node = end; node != null && node.parent() != null; node = node.parent()) result.add(0, node.pos());
        return result;
    }

    private boolean passable(BlockPos pos) {
        if (!mc.world.isPosLoaded(pos)) return false;
        BlockState state = mc.world.getBlockState(pos);
        return state.getFluidState().isEmpty() && state.getCollisionShape(mc.world, pos).isEmpty();
    }

    private boolean standable(BlockPos pos) {
        if (!passable(pos) || !passable(pos.up())) return false;
        BlockPos below = pos.down();
        return mc.world.isPosLoaded(below) && !mc.world.getBlockState(below).getCollisionShape(mc.world, below).isEmpty();
    }

    private void lookAt(ClientPlayerEntity player, float yaw, float pitch) {
        this.targetYaw = yaw;
        this.targetPitch = pitch;
        this.aiming = true;
        // a background bot has no frames of its own: turn once per tick
        if (BotContext.background()) rotate(player, 0.05F);
    }

    /** Smooth turning of the bot that is on screen. */
    public void frame() {
        long now = System.nanoTime();
        float delta = this.frameAt == 0L ? 0.0F : Math.min((now - this.frameAt) / 1.0E9F, 0.1F);
        this.frameAt = now;
        ClientPlayerEntity player = mc.player;
        if (this.aiming && player != null && this.phase != Phase.FINISHED && delta > 0.0F) {
            rotate(player, delta);
            player.lastYaw = player.getYaw();
            player.lastPitch = player.getPitch();
        }
    }

    private void rotate(ClientPlayerEntity player, float delta) {
        long now = System.currentTimeMillis();
        if (now - this.stiffnessAt > 400L) {
            this.stiffness = 8.0F + this.random.nextFloat() * 5.0F;
            this.stiffnessAt = now;
        }
        float maxSpeed = Bots.rotationSpeed() * 20.0F;
        float acceleration = maxSpeed * 6.0F * delta;
        float yawDelta = MathHelper.wrapDegrees(this.targetYaw - player.getYaw());
        float pitchDelta = this.targetPitch - player.getPitch();
        this.yawSpeed = approach(this.yawSpeed, MathHelper.clamp(yawDelta * this.stiffness, -maxSpeed, maxSpeed), acceleration);
        this.pitchSpeed = approach(this.pitchSpeed,
                MathHelper.clamp(pitchDelta * this.stiffness, -maxSpeed * 0.7F, maxSpeed * 0.7F), acceleration);
        double sensitivity = mc.options.getMouseSensitivity().getValue() * 0.6 + 0.2;
        float unit = (float) (sensitivity * sensitivity * sensitivity * 8.0 * 0.15);
        this.yawRest += this.yawSpeed * delta;
        this.pitchRest += this.pitchSpeed * delta;
        float yawStep = Math.round(this.yawRest / unit) * unit;
        float pitchStep = Math.round(this.pitchRest / unit) * unit;
        this.yawRest -= yawStep;
        this.pitchRest -= pitchStep;
        if (yawStep != 0.0F || pitchStep != 0.0F) {
            player.setYaw(player.getYaw() + yawStep);
            player.setPitch(MathHelper.clamp(player.getPitch() + pitchStep, -90.0F, 90.0F));
            player.setHeadYaw(player.getYaw());
        }
    }

    private static float approach(float value, float target, float step) {
        return value + MathHelper.clamp(target - value, -step, step);
    }

    private void resetRotation() {
        this.aiming = false;
        this.yawSpeed = 0.0F;
        this.pitchSpeed = 0.0F;
        this.yawRest = 0.0F;
        this.pitchRest = 0.0F;
    }

    private static float[] angles(Vec3d from, Vec3d to) {
        double x = to.x - from.x;
        double y = to.y - from.y;
        double z = to.z - from.z;
        double horizontal = Math.sqrt(x * x + z * z);
        return new float[]{(float) Math.toDegrees(Math.atan2(z, x)) - 90.0F,
                (float) -Math.toDegrees(Math.atan2(y, horizontal))};
    }

    private void idle(ClientPlayerEntity player) {
        this.input.release();
        takeInput(player);
    }

    private void takeInput(ClientPlayerEntity player) {
        if (player.input != this.input) player.input = this.input;
    }

    private void releaseControls() {
        stopBreaking();
        this.input.release();
        resetRotation();
        ClientPlayerEntity player = mc.player;
        if (player != null && player.input == this.input) {
            player.input = BotContext.background() ? new Input() : new KeyboardInput(mc.options);
        }
    }

    private BotMineArea area() {
        return MINES.get(Math.min(this.mine, MINES.size() - 1));
    }

    private void setPhase(Phase next) {
        this.phase = next;
        this.phaseAt = System.currentTimeMillis();
        if (next != Phase.MINE) resetRotation();
    }

    private boolean elapsed(long millis) {
        return System.currentTimeMillis() - this.phaseAt >= millis;
    }

    private void say(String message) {
        this.messages.add(message);
    }
}
