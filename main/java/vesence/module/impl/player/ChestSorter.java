package vesence.module.impl.player;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.pathing.goals.GoalNear;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.block.entity.TrappedChestBlockEntity;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ShulkerBoxScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;
import vesence.event.EventInit;
import vesence.event.impl.EventChangeWorld;
import vesence.event.impl.EventUpdate;
import vesence.event.render.EventScreen;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BindSettings;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.MultiBooleanSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.utils.chat.ClientChat;
import vesence.utils.combat.CombatUtil;
import vesence.utils.config.VesencePaths;
import vesence.utils.other.Mathf;
import vesence.utils.render.text.FontRegistry;
import vesence.utils.rotation.impl.Rotation;
import vesence.utils.rotation.impl.URotations;

/**
 * Sorts items between marked containers and the player inventory.
 *
 * Mark a chest as "Куда" (items go there) or "Откуда" (items are taken from there) by aiming
 * at it and pressing the matching bind. The sorter then walks to it (Baritone), opens it,
 * moves one stack per click delay, closes it and moves on. "Внутри" only merges stacks in
 * the currently open container. Every step is announced in chat and in the status line.
 */
@IModule(name = "ChestSorter", description = "Автоматически раскладывает предметы по сундукам",
        category = Category.PVE, bind = -1)
@Environment(EnvType.CLIENT)
public final class ChestSorter extends Module {
    private enum Role { TARGET, SOURCE }

    private enum Phase { IDLE, ROTATE, OPEN_WAIT, WORKING }

    private static final int SETTLE_TICKS = 3;
    private static final int OPEN_TIMEOUT_TICKS = 30;
    private static final long WALK_TIMEOUT_MS = 15_000L;
    private static final long SKIP_MS = 5_000L;

    private final ModeSetting mode = new ModeSetting("Режим", "Раскладывать", "Раскладывать", "Внутри");
    private final BooleanSetting allSources = new BooleanSetting("Брать из всех рядом", false)
            .description("Считать все контейнеры в радиусе источником, даже без метки");
    private final ModeSetting speed = new ModeSetting("Скорость", "Легально", "Легально", "Быстро", "Максимум");
    private final BooleanSetting keepHotbar = new BooleanSetting("Не трогать хотбар", true);
    private final BooleanSetting walk = new BooleanSetting("Ходить к сундукам", true);
    private final SliderSetting radius = new SliderSetting("Радиус", 24.0, 4.0, 64.0, 1.0);
    private final MultiBooleanSetting containers = new MultiBooleanSetting("Контейнеры",
            new BooleanSetting("Сундук", true),
            new BooleanSetting("Ловушка", true),
            new BooleanSetting("Бочка", true),
            new BooleanSetting("Шалкер", true));
    private final SliderSetting playerRadius = new SliderSetting("Радиус игроков", 0.0, 0.0, 32.0, 1.0);
    private final BooleanSetting autoDisable = new BooleanSetting("Выключить когда готово", false);
    private final BooleanSetting debug = new BooleanSetting("Журнал в чат", false);
    private final BooleanSetting render = new BooleanSetting("Показывать метки", true);
    private final BindSettings markTarget = new BindSettings("Отметить «Куда»", -1);
    private final BindSettings markSource = new BindSettings("Отметить «Откуда»", -1);
    private final BindSettings clearMarks = new BindSettings("Сбросить метки", -1);
    private final SliderSetting markDistance = new SliderSetting("Дальность отметки", 6.0, 3.0, 12.0, 0.5);

    private final Map<BlockPos, Role> marks = new LinkedHashMap<>();
    private final Map<BlockPos, Long> skipUntil = new LinkedHashMap<>();
    private final List<BlockPos> containersNearby = new ArrayList<>();
    private final Set<BlockPos> seen = new LinkedHashSet<>();

    private boolean targetKey, sourceKey, clearKey;
    private Phase phase = Phase.IDLE;
    private int phaseTicks;
    private boolean settled;
    private int scanTicks;
    private BlockPos goalPos;
    private Role goalRole;
    private BlockPos walkingTo;
    private long walkingSince;
    private String status = "";
    private boolean doneLogged;
    private Object activePlayer;
    private Object activeWorld;

    public ChestSorter() {
        addSettings(new Setting[]{mode, allSources, speed, keepHotbar, walk, radius, containers,
                playerRadius, autoDisable, debug, render, markTarget, markSource, clearMarks, markDistance});
    }

    private int clickDelay() {
        if (speed.is("Легально")) return 4;
        return speed.is("Максимум") ? 1 : 2;
    }

    /** Important events always reach the chat; routine ones only with the debug toggle on. */
    private void log(String message, boolean important) {
        this.status = message;
        if (important || debug.get()) ClientChat.info("ChestSorter", message);
    }

    private void setStatus(String message) {
        this.status = message;
    }

    @Override
    public void onEnable() {
        super.onEnable();
        resetSession();
        loadMarks();
        if (mc.player != null && marks.isEmpty() && !mode.is("Внутри")) {
            log("No marks yet: aim at a chest and press your Target/Source bind "
                    + "(set the binds in this module's settings)", true);
        }
    }

    @Override
    public void onDisable() {
        stopWalk();
        if (mc.player != null && mc.currentScreen instanceof HandledScreen<?>) {
            mc.player.closeHandledScreen();
        }
        saveMarks();
        resetSession();
        super.onDisable();
    }

    @EventInit
    public void onWorldChange(EventChangeWorld event) {
        // Do not save here: the event fires after the world changed, so the old
        // marks would be filed under the new dimension. They were saved on change.
        marks.clear();
        skipUntil.clear();
        containersNearby.clear();
        resetSession();
        loadMarks();
    }

    private void resetSession() {
        this.phase = Phase.IDLE;
        this.phaseTicks = 0;
        this.settled = false;
        this.scanTicks = 0;
        this.goalPos = null;
        this.goalRole = null;
        this.walkingTo = null;
        this.walkingSince = 0L;
        this.doneLogged = false;
        activePlayer = mc.player;
        activeWorld = mc.world;
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) {
            resetSession();
            return;
        }
        if (mc.player != activePlayer || mc.world != activeWorld) {
            // Another bot/world: drop transient work but keep marks.
            stopWalk();
            resetSession();
        }
        handleMarkKeys();

        if (mc.currentScreen instanceof HandledScreen<?> screen && isContainerScreen(screen)) {
            handleScreen(screen);
            return;
        }
        if (mc.currentScreen != null) return; // some other GUI is open: do not interfere

        this.phaseTicks++;
        switch (this.phase) {
            case WORKING -> {
                // The container screen closed under us (server closed it / player pressed Esc).
                if (this.goalPos != null) skipUntil.put(this.goalPos, System.currentTimeMillis() + 3000L);
                this.phase = Phase.IDLE;
                this.phaseTicks = 0;
                this.goalPos = null;
                this.goalRole = null;
            }
            case ROTATE -> {
                if (this.phaseTicks >= 2) {
                    doInteract();
                    this.phase = Phase.OPEN_WAIT;
                    this.phaseTicks = 0;
                }
            }
            case OPEN_WAIT -> {
                if (this.phaseTicks > OPEN_TIMEOUT_TICKS) {
                    log("Chest at " + shortPos(this.goalPos) + " did not open, skipping", false);
                    skipGoal(3000L);
                    this.phase = Phase.IDLE;
                    this.phaseTicks = 0;
                }
            }
            case IDLE -> chooseAndOpen();
        }
    }

    // ---- marking ----

    private void handleMarkKeys() {
        boolean targetDown = markTarget.isPressed();
        boolean sourceDown = markSource.isPressed();
        boolean clearDown = clearMarks.isPressed();
        if (targetDown && !targetKey) mark(Role.TARGET);
        if (sourceDown && !sourceKey) mark(Role.SOURCE);
        if (clearDown && !clearKey) {
            marks.clear();
            skipUntil.clear();
            saveMarks();
            log("Marks cleared", true);
        }
        targetKey = targetDown;
        sourceKey = sourceDown;
        clearKey = clearDown;
    }

    private void mark(Role role) {
        BlockPos pos = lookedAtContainer();
        if (pos == null) {
            log("Aim at a chest to mark it", true);
            return;
        }
        if (marks.get(pos) == role) {
            marks.remove(pos);
            log((role == Role.TARGET ? "Target" : "Source") + " mark removed: " + shortPos(pos), true);
        } else {
            marks.put(pos, role);
            skipUntil.remove(pos);
            log((role == Role.TARGET ? "Target" : "Source") + " mark: " + shortPos(pos), true);
        }
        saveMarks();
    }

    private BlockPos lookedAtContainer() {
        ClientPlayerEntity player = mc.player;
        double range = markDistance.get();
        Vec3d eyes = player.getEyePos();
        Vec3d look = player.getRotationVec(1.0F);
        BlockHitResult hit = mc.world.raycast(new RaycastContext(eyes, eyes.add(look.multiply(range)),
                RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, player));
        if (hit.getType() != net.minecraft.util.hit.HitResult.Type.BLOCK) return null;
        BlockPos pos = canonical(hit.getBlockPos());
        return isContainer(pos) ? pos : null;
    }

    // ---- containers ----

    private boolean isContainer(BlockPos pos) {
        BlockEntity entity = mc.world.getBlockEntity(pos);
        if (entity == null) return false;
        if (entity instanceof TrappedChestBlockEntity) return containers.get("Ловушка");
        if (entity instanceof ChestBlockEntity) return containers.get("Сундук");
        if (entity instanceof BarrelBlockEntity) return containers.get("Бочка");
        if (entity instanceof ShulkerBoxBlockEntity) return containers.get("Шалкер");
        return false;
    }

    private boolean isContainerScreen(HandledScreen<?> screen) {
        var handler = screen.getScreenHandler();
        return handler instanceof GenericContainerScreenHandler
                || handler instanceof ShulkerBoxScreenHandler;
    }

    /** Both halves of a double chest share one inventory; marks are stored on the lower position. */
    private BlockPos canonical(BlockPos pos) {
        BlockState state = mc.world.getBlockState(pos);
        if (!(state.getBlock() instanceof ChestBlock)
                || state.get(ChestBlock.CHEST_TYPE) == net.minecraft.block.enums.ChestType.SINGLE) {
            return pos;
        }
        for (Direction direction : Direction.Type.HORIZONTAL) {
            BlockPos next = pos.offset(direction);
            BlockState other = mc.world.getBlockState(next);
            if (other.getBlock() instanceof ChestBlock
                    && other.get(ChestBlock.CHEST_TYPE) != net.minecraft.block.enums.ChestType.SINGLE
                    && other.get(ChestBlock.FACING) == state.get(ChestBlock.FACING)) {
                return pos.asLong() <= next.asLong() ? pos : next;
            }
        }
        return pos;
    }

    /** Only used for "all sources": with plain marks there is nothing to scan. */
    private void scanContainers() {
        containersNearby.clear();
        if (mc.player == null || mc.world == null) return;
        int r = radius.get().intValue();
        BlockPos center = mc.player.getBlockPos();
        int minChunkX = (center.getX() - r) >> 4;
        int maxChunkX = (center.getX() + r) >> 4;
        int minChunkZ = (center.getZ() - r) >> 4;
        int maxChunkZ = (center.getZ() + r) >> 4;
        seen.clear();
        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                WorldChunk chunk = (WorldChunk) mc.world.getChunkManager().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (BlockEntity entity : chunk.getBlockEntities().values()) {
                    BlockPos pos = entity.getPos();
                    if (pos.getSquaredDistance(center) > (double) r * r) continue;
                    if (!seen.add(canonical(pos))) continue;
                    if (isContainer(pos)) containersNearby.add(pos);
                }
            }
        }
    }

    private List<BlockPos> marked(Role role) {
        List<BlockPos> out = new ArrayList<>();
        for (Map.Entry<BlockPos, Role> entry : marks.entrySet()) {
            if (entry.getValue() == role) out.add(entry.getKey());
        }
        out.sort(java.util.Comparator.comparingDouble(pos ->
                mc.player.getBlockPos().getSquaredDistance(pos)));
        return out;
    }

    private boolean skip(BlockPos pos) {
        Long until = skipUntil.get(pos);
        if (until == null) return false;
        if (until < System.currentTimeMillis()) {
            skipUntil.remove(pos);
            return false;
        }
        return true;
    }

    private void skipGoal(long millis) {
        if (this.goalPos != null) skipUntil.put(this.goalPos, System.currentTimeMillis() + millis);
        this.goalPos = null;
        this.goalRole = null;
    }

    // ---- picking / walking / opening ----

    private void chooseAndOpen() {
        if (allSources.get() && --scanTicks <= 0) {
            scanTicks = 10;
            scanContainers();
        }
        BlockPos goal = pickChest();
        Role role = goal == null ? null : marks.get(goal);
        if (goal == null) {
            if (!doneLogged) {
                doneLogged = true;
                setStatus("ChestSorter: nothing to do");
                log("Nothing to do (no reachable marked chest with matching items)", false);
            }
            if (autoDisable.get()) this.toggle();
            return;
        }
        doneLogged = false;
        double range = mc.player.getBlockInteractionRange();
        if (mc.player.getEyePos().distanceTo(goal.toCenterPos()) > range + 0.5) {
            if (!walk.get()) {
                setStatus("ChestSorter: walk closer to the chest at " + shortPos(goal));
                return;
            }
            walkTo(goal);
            return;
        }
        stopWalk();
        this.goalPos = goal;
        this.goalRole = role;
        Vec2f angle = CombatUtil.getRotations(goal.toCenterPos());
        URotations.updateExact(new Rotation(angle.x, angle.y), 5, 2);
        setStatus("ChestSorter: opening chest at " + shortPos(goal));
        this.phase = Phase.ROTATE;
        this.phaseTicks = 0;
    }

    private BlockPos pickChest() {
        List<BlockPos> targets = marked(Role.TARGET);
        List<BlockPos> sources = marked(Role.SOURCE);
        boolean inventoryHasItems = inventoryHasMovableItems();
        if (mode.is("Раскладывать") && inventoryHasItems) {
            for (BlockPos pos : targets) {
                if (!skip(pos) && safeFromPlayers(pos)) return pos;
            }
        }
        if (!sources.isEmpty()) {
            for (BlockPos pos : sources) {
                if (!skip(pos) && safeFromPlayers(pos)) return pos;
            }
        }
        if (allSources.get()) {
            for (BlockPos pos : containersNearby) {
                if (!marks.containsKey(pos) && !skip(pos) && safeFromPlayers(pos)) return pos;
            }
        }
        if (mode.is("Внутри")) {
            for (BlockPos pos : targets) {
                if (!skip(pos) && safeFromPlayers(pos)) return pos;
            }
            for (BlockPos pos : sources) {
                if (!skip(pos) && safeFromPlayers(pos)) return pos;
            }
        }
        return null;
    }

    private boolean inventoryHasMovableItems() {
        if (mc.player == null) return false;
        for (int slot = keepHotbar.get() ? 9 : 0; slot < 36; slot++) {
            if (!mc.player.getInventory().getStack(slot).isEmpty()) return true;
        }
        return false;
    }

    private boolean safeFromPlayers(BlockPos pos) {
        double r = playerRadius.get();
        if (r <= 0.0 || mc.world == null) return true;
        for (var player : mc.world.getPlayers()) {
            if (player == mc.player) continue;
            if (player.getEntityPos().squaredDistanceTo(pos.toCenterPos()) <= r * r) return false;
        }
        return true;
    }

    private void walkTo(BlockPos pos) {
        if (pos.equals(walkingTo)) {
            // Baritone could not path there and never will: give up on it for a while
            // instead of walking (in place) at it forever.
            if (System.currentTimeMillis() - walkingSince > WALK_TIMEOUT_MS) {
                stopWalk();
                skipUntil.put(pos, System.currentTimeMillis() + SKIP_MS);
                log("Cannot reach chest at " + shortPos(pos) + ", skipping", false);
            }
            return;
        }
        walkingTo = pos;
        walkingSince = System.currentTimeMillis();
        setStatus("ChestSorter: walking to chest at " + shortPos(pos));
        try {
            IBaritone baritone = BaritoneAPI.getProvider().getPrimaryBaritone();
            if (baritone != null) {
                baritone.getCustomGoalProcess().setGoalAndPath(new GoalNear(pos, 2));
            } else {
                log("Baritone unavailable, walk closer manually", true);
            }
        } catch (Throwable ignored) {
            walkingTo = null;
        }
    }

    private void stopWalk() {
        if (walkingTo == null) return;
        walkingTo = null;
        walkingSince = 0L;
        try {
            IBaritone baritone = BaritoneAPI.getProvider().getPrimaryBaritone();
            if (baritone != null) baritone.getPathingBehavior().cancelEverything();
        } catch (Throwable ignored) {
        }
    }

    private void doInteract() {
        BlockPos pos = this.goalPos;
        if (pos == null) {
            this.phase = Phase.IDLE;
            return;
        }
        Vec3d center = pos.toCenterPos();
        Vec2f angle = CombatUtil.getRotations(center);
        URotations.updateExact(new Rotation(angle.x, angle.y), 5, 2);
        BlockHitResult hit = new BlockHitResult(center, Direction.getFacing(mc.player.getEyePos().subtract(center)),
                pos, false);
        mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
    }

    // ---- container screen ----

    private void handleScreen(HandledScreen<?> screen) {
        ScreenHandler handler = screen.getScreenHandler();
        if (this.phase != Phase.WORKING) {
            this.phase = Phase.WORKING;
            this.phaseTicks = 0;
            this.settled = false;
            // Manually opened chest: adopt the nearest marked container (within 10 blocks)
            // as its identity, unless "Inside" mode needs no identity at all.
            if (this.goalPos == null && !mode.is("Внутри")) {
                this.goalPos = nearestMarked();
                this.goalRole = this.goalPos == null ? null : marks.get(this.goalPos);
            }
        }
        this.phaseTicks++;
        // First action waits for the container slots to settle; after that, one action
        // per click-delay tick of the chosen speed.
        if (this.phaseTicks < (this.settled ? clickDelay() : SETTLE_TICKS)) return;

        Role role = this.goalPos == null ? null : marks.get(this.goalPos);
        if (role == null && !allSources.get() && !mode.is("Внутри")) {
            // A chest the user opened by hand with no mark and no role: leave it alone.
            return;
        }

        boolean action;
        String moving = null;
        if (mode.is("Внутри")) {
            action = mergeInside(handler);
            moving = "merging stacks";
        } else if (role == Role.TARGET) {
            action = playerToContainer(handler);
            moving = "putting items in";
        } else {
            action = containerToPlayer(handler);
            moving = "taking items out";
        }

        if (action) {
            this.settled = true;
            this.phaseTicks = 0;
            setStatus("ChestSorter: " + moving + (this.goalPos != null ? " — chest at " + shortPos(this.goalPos) : ""));
            return;
        }

        // Nothing left for this chest.
        if (isInventoryFull() && role != Role.TARGET) {
            log("Inventory is full", true);
            if (autoDisable.get()) {
                this.toggle();
                return;
            }
        }
        log("Chest at " + (this.goalPos != null ? shortPos(this.goalPos) : "here") + " done", false);
        skipGoal(SKIP_MS);
        mc.player.closeHandledScreen();
        this.phase = Phase.IDLE;
        this.phaseTicks = 0;
    }

    private BlockPos nearestMarked() {
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (BlockPos pos : marks.keySet()) {
            double distance = mc.player.getBlockPos().getSquaredDistance(pos);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = pos;
            }
        }
        return bestDistance <= 100.0 ? best : null;
    }

    private boolean isPlayerSlot(Slot slot) {
        return slot.inventory == mc.player.getInventory();
    }

    private boolean playerToContainer(ScreenHandler handler) {
        for (Slot slot : handler.slots) {
            if (!isPlayerSlot(slot) || slot.getStack().isEmpty()) continue;
            if (keepHotbar.get() && slot.getIndex() >= 0 && slot.getIndex() < 9) continue;
            if (!containerAccepts(handler, slot.getStack())) continue;
            mc.interactionManager.clickSlot(handler.syncId, slot.id, 0, SlotActionType.QUICK_MOVE, mc.player);
            return true;
        }
        return false;
    }

    private boolean containerAccepts(ScreenHandler handler, ItemStack stack) {
        for (Slot slot : handler.slots) {
            if (isPlayerSlot(slot)) continue;
            ItemStack there = slot.getStack();
            if (there.isEmpty() || (there.getCount() < there.getMaxCount()
                    && ItemStack.areItemsAndComponentsEqual(there, stack))) {
                return true;
            }
        }
        return false;
    }

    private boolean containerToPlayer(ScreenHandler handler) {
        for (Slot slot : handler.slots) {
            if (isPlayerSlot(slot) || slot.getStack().isEmpty()) continue;
            if (!playerAccepts(handler, slot.getStack())) continue;
            mc.interactionManager.clickSlot(handler.syncId, slot.id, 0, SlotActionType.QUICK_MOVE, mc.player);
            return true;
        }
        return false;
    }

    private boolean playerAccepts(ScreenHandler handler, ItemStack stack) {
        for (Slot slot : handler.slots) {
            if (!isPlayerSlot(slot)) continue;
            ItemStack there = slot.getStack();
            if (there.isEmpty() || (there.getCount() < there.getMaxCount()
                    && ItemStack.areItemsAndComponentsEqual(there, stack))) {
                return true;
            }
        }
        return false;
    }

    /** Merges equal stacks of the open container (one pair per click round). */
    private boolean mergeInside(ScreenHandler handler) {
        List<Slot> slots = new ArrayList<>();
        for (Slot slot : handler.slots) {
            if (!isPlayerSlot(slot) && !slot.getStack().isEmpty()) slots.add(slot);
        }
        for (int i = 0; i < slots.size(); i++) {
            Slot from = slots.get(i);
            for (int j = 0; j < slots.size(); j++) {
                if (i == j) continue;
                Slot to = slots.get(j);
                if (!ItemStack.areItemsAndComponentsEqual(from.getStack(), to.getStack())) continue;
                if (to.getStack().getCount() >= to.getStack().getMaxCount()) continue;
                mc.interactionManager.clickSlot(handler.syncId, from.id, 0, SlotActionType.PICKUP, mc.player);
                mc.interactionManager.clickSlot(handler.syncId, to.id, 0, SlotActionType.PICKUP, mc.player);
                if (!mc.player.currentScreenHandler.getCursorStack().isEmpty()) {
                    mc.interactionManager.clickSlot(handler.syncId, from.id, 0, SlotActionType.PICKUP, mc.player);
                }
                return true;
            }
        }
        return false;
    }

    private boolean isInventoryFull() {
        for (int slot = 9; slot < 36; slot++) {
            if (mc.player.getInventory().getStack(slot).isEmpty()) return false;
        }
        return true;
    }

    // ---- rendering ----

    @EventInit
    public void onRender(EventScreen event) {
        if (mc.player == null || mc.world == null) return;
        var renderer = event.renderer();
        float scale = (float) Mathf.getScaleFactor();
        if (render.get() && !marks.isEmpty()) {
            for (Map.Entry<BlockPos, Role> entry : marks.entrySet()) {
                Vec3d screen = Mathf.worldSpaceToScreenSpace(entry.getKey().toCenterPos().add(0.0, 1.2, 0.0));
                if (screen == null) continue;
                float x = (float) screen.x * scale;
                float y = (float) screen.y * scale;
                String label = (entry.getValue() == Role.TARGET ? "Куда" : "Откуда") + " "
                        + shortPos(entry.getKey());
                int color = entry.getValue() == Role.TARGET
                        ? vesence.utils.render.ColorUtil.getColor(120, 255, 150, 255)
                        : vesence.utils.render.ColorUtil.getColor(120, 180, 255, 255);
                renderer.textCenter(FontRegistry.SF_MEDIUM, x, y, 22.0F, label, color);
            }
        }
        if (!status.isBlank()) {
            float centerX = mc.getWindow().getScaledWidth() * 0.5f * scale;
            renderer.textCenter(FontRegistry.SF_MEDIUM, centerX, 10.0F * scale, 22.0F, status,
                    vesence.utils.render.ColorUtil.getColor(255, 255, 255, 230));
        }
    }

    private static String shortPos(BlockPos pos) {
        return pos == null ? "?" : pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    // ---- persistence ----

    private static File file() {
        return new File(VesencePaths.dataDirectory(), "chestsorter.json");
    }

    private static String dimension() {
        return mc.world == null ? "" : mc.world.getRegistryKey().getValue().toString();
    }

    private void saveMarks() {
        if (mc.world == null) return;
        try {
            File file = file();
            JsonObject root = file.isFile()
                    ? JsonParser.parseString(Files.readString(file.toPath(), StandardCharsets.UTF_8)).getAsJsonObject()
                    : new JsonObject();
            JsonObject entries = new JsonObject();
            for (Map.Entry<BlockPos, Role> entry : marks.entrySet()) {
                entries.addProperty(entry.getKey().getX() + "," + entry.getKey().getY() + "," + entry.getKey().getZ(),
                        entry.getValue().name().toLowerCase(Locale.ROOT));
            }
            root.add(dimension(), entries);
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            Files.writeString(file.toPath(), root.toString(), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    private void loadMarks() {
        marks.clear();
        if (mc.world == null) return;
        try {
            File file = file();
            if (!file.isFile()) return;
            JsonObject root = JsonParser.parseString(Files.readString(file.toPath(), StandardCharsets.UTF_8)).getAsJsonObject();
            JsonElement element = root.get(dimension());
            if (element == null || !element.isJsonObject()) return;
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                String[] parts = entry.getKey().split(",");
                if (parts.length != 3) continue;
                BlockPos pos = new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
                        Integer.parseInt(parts[2]));
                marks.put(pos, "target".equalsIgnoreCase(entry.getValue().getAsString())
                        ? Role.TARGET : Role.SOURCE);
            }
        } catch (Exception ignored) {
        }
    }
}
