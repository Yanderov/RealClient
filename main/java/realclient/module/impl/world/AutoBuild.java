package realclient.module.impl.world;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.lwjgl.glfw.GLFW;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.event.render.WorldRenderEvent;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ButtonSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.api.setting.impl.StringSetting;
import realclient.utils.notifications.Notifications;
import realclient.zenith.ZWorldRender;

@IModule(name = "AutoBuild", description = "Automatic building from schematics in the Dimasik/schematics folder", category = Category.PVE, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoBuild extends Module {
    private final ModeSetting rotation = new ModeSetting("Rotation", "0°", "0°", "90°", "180°", "270°");
    private final ModeSetting otrazhenie = new ModeSetting("Mirror", "None", "None", "By X", "By Z");
    private final ModeSetting privyazka = new ModeSetting("Anchor", "In Front Of Player", "In Front Of Player", "On Player");
    private final SliderSetting distance = new SliderSetting("Distance", 2.0, 0.0, 24.0, 1.0).hidden(() -> !this.isValid());
    private final SliderSetting offsetX = new SliderSetting("Offset X", 0.0, -64.0, 64.0, 1.0);
    private final SliderSetting offsetY = new SliderSetting("Offset Y", 0.0, -32.0, 64.0, 1.0);
    private final SliderSetting offsetZ = new SliderSetting("Offset Z", 0.0, -64.0, 64.0, 1.0);
    private final BooleanSetting breakMeshayuschieBlocks = new BooleanSetting("Break Blocking Blocks", false);
    private final BooleanSetting zamenyatTravuSnow = new BooleanSetting("Replace Grass/Snow", true);
    private final BooleanSetting showPrizrak = new BooleanSetting("Show Ghost", true);
    private final BindSettings keyOtmeny = new BindSettings("Клавиша отмены", -1);
    private final StringSetting textInputSetting = new StringSetting("Schematic", "").hidden(() -> false);
    // Deviation: source ButtonSetting opened a dedicated AutoBuildScreen; target has no
    // such screen, so the button re-selects the scheme by name from the settings GUI path.
    private final ButtonSetting actionSetting = new ButtonSetting("Open Schematic Library", this::apply);
    private PowerTracker powerTracker;
    private String text;
    private PowerTracker.BuildSchematicState buildSchematicState;
    private String label;
    private BlockPos pos;
    private Stage stage = Stage.IDLE;
    private List<LocalEntry> localEntrys = List.of();
    private BitSet bitSet = new BitSet();
    private int count;
    private int total;
    private int limit;
    private int ticks;
    private int delay;
    private String title;
    private boolean resolving;

    public AutoBuild() {
        this.addSettings(rotation, otrazhenie, privyazka, distance, offsetX, offsetY, offsetZ,
            breakMeshayuschieBlocks, zamenyatTravuSnow, showPrizrak, keyOtmeny, textInputSetting, actionSetting);
        SchematicsHandler.create();
    }

    public enum Stage { IDLE, START_PENDING, BUILD, STOP_PENDING }

    public record SlotEntry(Item item, int need, int have) {
        public int missing() { return Math.max(0, this.need - this.have); }
        public ItemStack stack() { return this.item.getDefaultStack(); }
        public String name() { return this.item.getDefaultStack().getName().getString(); }
    }

    private record LocalEntry(BlockPos local, BlockPos world, BlockState desired) {
    }

    private void dispatchChat(String message) {
        if (message == null) return;
        Notifications.add(message);
        if (mc.inGameHud != null) mc.inGameHud.getChatHud().addMessage(Text.literal(message));
    }

    private void handleText(String otherText) {
        if (this.stage != Stage.STOP_PENDING) {
            this.title = otherText;
            this.stage = Stage.STOP_PENDING;
        }
    }

    public boolean isValid() {
        return this.privyazka.is("In Front Of Player");
    }

    public boolean isReady() {
        return this.stage == Stage.START_PENDING || this.stage == Stage.BUILD;
    }

    public String resolveText() {
        return this.privyazka.get() == null ? "In Front Of Player" : this.privyazka.get();
    }

    public String buildText() {
        return this.rotation.get() == null ? "0°" : this.rotation.get();
    }

    public String findText() {
        return this.otrazhenie.get() == null ? "None" : this.otrazhenie.get();
    }

    public String createText() {
        return this.textInputSetting.get() == null ? "" : this.textInputSetting.get();
    }

    public BlockRotation computeRotation() {
        return switch (this.buildText()) {
            case "90°" -> BlockRotation.CLOCKWISE_90;
            case "180°" -> BlockRotation.CLOCKWISE_180;
            case "270°" -> BlockRotation.COUNTERCLOCKWISE_90;
            default -> BlockRotation.NONE;
        };
    }

    public BlockMirror computeMirror() {
        return switch (this.findText()) {
            case "By X" -> BlockMirror.LEFT_RIGHT;
            case "By Z" -> BlockMirror.FRONT_BACK;
            default -> BlockMirror.NONE;
        };
    }

    private void applyModeSetting(ModeSetting setting, int index) {
        List<String> options = setting.getDisplayModes(true);
        if (options.isEmpty()) return;
        int current = Math.max(0, options.indexOf(setting.get()));
        setting.set(options.get(Math.floorMod(current + index, options.size())));
    }

    public void process(int index) { applyModeSetting(this.otrazhenie, index); this.label = null; }
    public void tick(int index) { applyModeSetting(this.rotation, index); this.label = null; }
    public void refresh(int index) { applyModeSetting(this.privyazka, index); this.label = null; }
    public void update(int index) { this.distance.setValue(this.distance.get() + index); }

    public void update(int index, int delta) {
        SliderSetting target = switch (index) {
            case 1 -> this.offsetY;
            case 2 -> this.offsetZ;
            default -> this.offsetX;
        };
        target.setValue(target.get() + delta);
    }

    public void prepare() { this.zamenyatTravuSnow.set(!this.zamenyatTravuSnow.get()); }
    public void sync() { this.breakMeshayuschieBlocks.set(!this.breakMeshayuschieBlocks.get()); }

    public SliderSetting getSliderSettingState() { return this.offsetY; }
    public SliderSetting getSliderSettingValue() { return this.offsetX; }
    public SliderSetting getSliderSettingData() { return this.offsetZ; }
    public SliderSetting getSliderSetting() { return this.distance; }
    public ModeSetting getOtrazhenie() { return this.otrazhenie; }
    public ModeSetting getPrivyazka() { return this.privyazka; }
    public ModeSetting getRotation() { return this.rotation; }
    public BooleanSetting getZamenyatTravuSnow() { return this.zamenyatTravuSnow; }
    public BooleanSetting getShowPrizrak() { return this.showPrizrak; }
    public BooleanSetting getBreakMeshayuschieBlocks() { return this.breakMeshayuschieBlocks; }
    public String readText() { return this.text; }

    public PowerTracker computePowerTracker() {
        if (this.powerTracker == null && this.text == null && !this.createText().isBlank()) this.flush();
        return this.powerTracker;
    }

    public void applyNeizvestenEntry(NeizvestenEntry entry) {
        if (entry == null) {
            this.textInputSetting.set("");
            this.powerTracker = null;
            this.text = null;
        } else {
            this.textInputSetting.set(entry.relativePath());
            this.flush();
        }
    }

    private void flush() {
        this.powerTracker = null;
        this.text = null;
        this.buildSchematicState = null;
        this.label = null;
        String pathText = this.createText();
        if (!pathText.isBlank()) {
            Path path = SchematicsHandler.findPath(pathText);
            if (path == null) this.text = "Некорректный путь схемы";
            else {
                try {
                    this.powerTracker = SchematicsHandler.formatPowerTracker(path);
                } catch (Throwable ex) {
                    this.text = ex.getMessage() == null ? "Не удалось загрузить схему" : ex.getMessage();
                }
            }
        }
    }

    public PowerTracker.BuildSchematicState computeBuildSchematicState() {
        PowerTracker tracker = this.computePowerTracker();
        if (tracker == null) return null;
        String key = System.identityHashCode(tracker) + "|" + this.createText() + "|" + this.buildText() + "|" + this.findText();
        if (this.buildSchematicState == null || !key.equals(this.label)) {
            this.buildSchematicState = tracker.computeBuildSchematicState(computeRotation(), computeMirror());
            this.label = key;
        }
        return this.buildSchematicState;
    }

    public BlockPos resolvePos(PowerTracker.BuildSchematicState schematic) {
        if (schematic != null && mc.player != null) {
            int width = schematic.getLimit();
            int depth = schematic.calculate();
            BlockPos playerPos = mc.player.getBlockPos();
            BlockPos base;
            if ("On Player".equals(this.resolveText())) {
                base = playerPos.add(-(width - 1) / 2, 0, -(depth - 1) / 2);
            } else {
                Direction direction = mc.player.getHorizontalFacing();
                int span = direction.getAxis() == Direction.Axis.Z ? depth : width;
                BlockPos ahead = playerPos.offset(direction, Math.round(this.distance.get().floatValue()) + span / 2);
                base = ahead.add(-(width - 1) / 2, 0, -(depth - 1) / 2);
            }
            return base.add(this.offsetX.get().intValue(), this.offsetY.get().intValue(), this.offsetZ.get().intValue());
        }
        return BlockPos.ORIGIN;
    }

    public int selectItem(Item item) {
        if (mc.player == null) return 0;
        int sum = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.isOf(item)) sum += stack.getCount();
        }
        ItemStack offhand = mc.player.getOffHandStack();
        if (offhand.isOf(item)) sum += offhand.getCount();
        return sum;
    }

    public List<SlotEntry> scanItems(PowerTracker.BuildSchematicState schematic, BlockPos origin) {
        if (schematic == null || mc.player == null || mc.world == null || origin == null) return List.of();
        HashMap<Item, Integer> needed = new HashMap<>();
        for (BlockPos local : schematic.getPosList()) {
            BlockPos worldPos = origin.add(local);
            BlockState wanted = schematic.resolveBlockState(local.getX(), local.getY(), local.getZ());
            if (PowerTracker.isStateValid(wanted) && !PowerTracker.isStateValid(mc.world.getBlockState(worldPos), wanted)) {
                needed.merge(PowerTracker.resolveItem(wanted), 1, Integer::sum);
            }
        }
        ArrayList<SlotEntry> list = new ArrayList<>(needed.size());
        for (Map.Entry<Item, Integer> entry : needed.entrySet()) {
            list.add(new SlotEntry(entry.getKey(), entry.getValue(), this.selectItem(entry.getKey())));
        }
        list.sort(Comparator.comparingInt(SlotEntry::missing).reversed()
            .thenComparing(entry -> entry.item().getDefaultStack().getName().getString(), String.CASE_INSENSITIVE_ORDER));
        return list;
    }

    public List<SlotEntry> resolveItems() {
        PowerTracker.BuildSchematicState schematic = computeBuildSchematicState();
        return schematic == null ? List.of() : scanItems(schematic, resolvePos(schematic));
    }

    private String scanBuildSchematicState(PowerTracker.BuildSchematicState schematic, BlockPos origin) {
        if (mc.world == null) return "Нет мира";
        for (BlockPos local : schematic.getPosList()) {
            BlockPos worldPos = origin.add(local);
            BlockState current = mc.world.getBlockState(worldPos);
            BlockState wanted = schematic.resolveBlockState(local.getX(), local.getY(), local.getZ());
            if (PowerTracker.isStateValid(wanted) && !current.isAir()
                && !PowerTracker.isStateValid(current, wanted)
                && (!this.zamenyatTravuSnow.get() || !current.isReplaceable())
                && !this.breakMeshayuschieBlocks.get()) {
                return "Место занято: " + current.getBlock().getName().getString() + " @ " + worldPos.toShortString() + ". Включи «Ломать мешающие блоки»";
            }
        }
        return null;
    }

    private String selectBuildSchematicState(PowerTracker.BuildSchematicState schematic, BlockPos origin) {
        ArrayList<String> missing = new ArrayList<>();
        for (SlotEntry entry : scanItems(schematic, origin)) {
            if (entry.missing() > 0) {
                missing.add(entry.item().getDefaultStack().getName().getString() + " x" + entry.missing());
                if (missing.size() >= 8) break;
            }
        }
        return missing.isEmpty() ? null : "Не хватает: " + String.join(", ", missing);
    }

    public String resolveText(PowerTracker tracker) {
        if (this.stage != Stage.IDLE) return "Стройка уже идёт";
        if (tracker == null) return "Схема не выбрана";
        if (mc.player == null || mc.world == null) return "Нет активного мира";
        PowerTracker.BuildSchematicState schematic = tracker.computeBuildSchematicState(computeRotation(), computeMirror());
        if (schematic.measure() == 0) return "В схеме нет блоков";
        boolean placeable = false;
        for (BlockPos local : schematic.getPosList()) {
            if (PowerTracker.isStateValid(schematic.resolveBlockState(local.getX(), local.getY(), local.getZ()))) {
                placeable = true;
                break;
            }
        }
        if (!placeable) return "В схеме нет блоков, которые можно поставить";
        BlockPos origin = resolvePos(schematic);
        String blocked = scanBuildSchematicState(schematic, origin);
        if (blocked != null) return blocked;
        String missing = selectBuildSchematicState(schematic, origin);
        if (missing != null) return missing;
        this.powerTracker = tracker;
        this.text = null;
        this.buildSchematicState = schematic;
        this.label = System.identityHashCode(tracker) + "|" + createText() + "|" + buildText() + "|" + findText();
        this.pos = origin;
        this.title = null;
        this.total = 0;
        this.limit = 0;
        this.ticks = 0;
        this.stage = Stage.START_PENDING;
        return null;
    }

    private void apply() {
        if (mc.player != null && !this.enable && !this.isReady()) {
            String error = resolveText(computePowerTracker());
            if (error != null) dispatchChat(error);
        }
    }

    private void refreshBaritone() {
        try {
            if (this.stage == Stage.START_PENDING || this.stage == Stage.BUILD || this.stage == Stage.STOP_PENDING) {
                NechegoDobyvatScanner.clear();
                NechegoDobyvatScanner.tick();
            }
        } catch (Throwable ignored) {
        }
    }

    private void reconcile() {
        PowerTracker.BuildSchematicState schematic = computeBuildSchematicState();
        if (schematic != null) {
            try {
                NechegoDobyvatScanner.tick();
                NechegoDobyvatScanner.clear();
                String error = NechegoDobyvatScanner.buildText("AutoBuild", schematic, this.pos);
                if (error != null) handleText("Не удалось перезапустить Baritone: " + error);
                else NechegoDobyvatScanner.refresh();
            } catch (Throwable ignored) {
            }
        }
    }

    private LocalEntry resolveLocalEntry() {
        if (mc.player == null || this.localEntrys.isEmpty()) return null;
        BlockPos feet = mc.player.getBlockPos();
        BlockPos head = feet.up();
        for (int i = this.bitSet.nextSetBit(0); i >= 0 && i < this.localEntrys.size(); i = this.bitSet.nextSetBit(i + 1)) {
            LocalEntry entry = this.localEntrys.get(i);
            if (entry.world().equals(feet) || entry.world().equals(head)) return entry;
        }
        return null;
    }

    private LocalEntry computeLocalEntry() {
        if (this.localEntrys.isEmpty()) return null;
        for (int i = this.bitSet.nextSetBit(0); i >= 0; i = this.bitSet.nextSetBit(i + 1)) {
            if (i < this.localEntrys.size()) return this.localEntrys.get(i);
        }
        return this.localEntrys.get(0);
    }

    private void clearCount(int budget) {
        if (this.localEntrys.isEmpty() || this.bitSet.isEmpty() || mc.world == null) return;
        int size = this.localEntrys.size();
        int done = 0;
        while (done < budget && !this.bitSet.isEmpty()) {
            if (this.count >= size) this.count = 0;
            int index = this.count++;
            done++;
            if (this.bitSet.get(index)) {
                LocalEntry entry = this.localEntrys.get(index);
                if (PowerTracker.isStateValid(mc.world.getBlockState(entry.world()), entry.desired())) {
                    this.bitSet.clear(index);
                }
            }
        }
    }

    private void handleOverlay() {
        if (mc.inGameHud != null) {
            mc.inGameHud.setOverlayMessage(Text.literal("AutoBuild: remaining " + this.bitSet.cardinality() + " / " + this.localEntrys.size()), false);
        }
    }

    private void startBuild() {
        PowerTracker.BuildSchematicState schematic = computeBuildSchematicState();
        BlockPos origin = this.pos != null ? this.pos : resolvePos(schematic);
        if (schematic == null) {
            handleText("Схема не загружена");
            return;
        }
        this.pos = origin;
        try {
            NechegoDobyvatScanner.update();
            NechegoDobyvatScanner.handleText("allowPlace", true);
            NechegoDobyvatScanner.handleText("allowBreak", this.breakMeshayuschieBlocks.get());
            NechegoDobyvatScanner.handleText("allowInventory", true);
            NechegoDobyvatScanner.handleText("buildInLayers", true);
            NechegoDobyvatScanner.handleText("layerOrder", false);
            NechegoDobyvatScanner.handleText("distanceTrim", false);
            NechegoDobyvatScanner.handleText("rightClickContainerOnArrival", false);
            NechegoDobyvatScanner.handleText("mapArtMode", false);
            NechegoDobyvatScanner.handleText("okIfWater", true);
            NechegoDobyvatScanner.tick();
            NechegoDobyvatScanner.clear();
            String error = NechegoDobyvatScanner.buildText("AutoBuild", schematic, origin);
            if (error != null) {
                handleText("Baritone: " + error);
                return;
            }
            if (NechegoDobyvatScanner.shouldApply()) NechegoDobyvatScanner.refresh();
        } catch (Throwable ex) {
            ex.printStackTrace();
            handleText("Baritone: " + ex.getMessage());
            return;
        }
        ArrayList<LocalEntry> list = new ArrayList<>(schematic.measure());
        for (BlockPos local : schematic.getPosList()) {
            BlockState wanted = schematic.resolveBlockState(local.getX(), local.getY(), local.getZ());
            if (PowerTracker.isStateValid(wanted)) list.add(new LocalEntry(local, origin.add(local), wanted));
        }
        if (list.isEmpty()) {
            handleText("В схеме нечего строить");
        } else {
            this.localEntrys = list;
            this.bitSet = new BitSet(this.localEntrys.size());
            this.bitSet.set(0, this.localEntrys.size());
            this.count = 0; this.ticks = 0; this.total = 0; this.delay = 0;
            this.stage = Stage.BUILD;
            dispatchChat("Стройка началась: " + this.powerTracker.readText() + " (" + schematic.getLimit() + "x"
                + schematic.getDelay() + "x" + schematic.calculate() + ", блоков: " + this.localEntrys.size() + ")");
            dispatchChat("Оригинал: " + origin.toShortString() + ". Материалы проверены по инвентарю.");
        }
    }

    private void rebuild() {
        if (this.powerTracker == null || mc.world == null) {
            handleText("Мир или схема пропали");
            return;
        }
        boolean visible = NechegoDobyvatScanner.isVisible();
        boolean active = NechegoDobyvatScanner.shouldApply();
        if (active) {
            NechegoDobyvatScanner.refresh();
            this.total = 0;
        } else if (visible) {
            this.total = 0;
        } else {
            this.total++;
        }
        if (visible) {
            LocalEntry standing = resolveLocalEntry();
            if (standing != null) {
                if (++this.delay > 100) {
                    handleText("Игрок стоит в точке постройки " + standing.world().toShortString() + ". Отойди от схемы и запусти стройку снова");
                    return;
                }
            } else this.delay = 0;
        } else this.delay = 0;

        if (++this.ticks % 5 == 0) {
            clearCount(visible ? 32768 : 131072);
            handleOverlay();
        }
        if (this.bitSet.isEmpty()) {
            dispatchChat("Постройка завершена: " + this.powerTracker.readText());
            handleText(null);
        } else if (this.total > 100) {
            if (this.limit < 3) {
                this.limit++;
                this.total = 0;
                reconcile();
            } else {
                LocalEntry next = computeLocalEntry();
                String at = next == null ? "?" : next.world().toShortString();
                handleText("Baritone остановился. Проверь место/материалы около " + at);
            }
        }
    }

    private void resetBuildState() {
        this.stage = Stage.IDLE;
        this.localEntrys = List.of();
        this.bitSet = new BitSet();
        this.count = 0; this.total = 0; this.limit = 0; this.ticks = 0; this.delay = 0;
        this.title = null;
        this.pos = null;
    }

    private void clearBuild() {
        if (!this.resolving) {
            this.resolving = true;
            try {
                refreshBaritone();
                if (this.title != null && !this.title.isBlank()) dispatchChat(this.title);
                resetBuildState();
            } finally {
                this.resolving = false;
            }
        }
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        SchematicsHandler.create();
        Integer cancelKey = this.keyOtmeny.get();
        if (cancelKey != null && cancelKey != -1 && mc.getWindow() != null
            && GLFW.glfwGetKey(mc.getWindow().getHandle(), cancelKey) == GLFW.GLFW_PRESS
            && this.stage != Stage.IDLE) {
            handleText("Стройка отменена биндом");
        }
        if (mc.player != null && mc.world != null) {
            try {
                switch (this.stage) {
                    case START_PENDING -> startBuild();
                    case BUILD -> rebuild();
                    case STOP_PENDING -> clearBuild();
                    default -> {
                    }
                }
            } catch (Throwable ex) {
                ex.printStackTrace();
                handleText("Error: " + ex.getClass().getSimpleName() + (ex.getMessage() == null ? "" : ": " + ex.getMessage()));
            }
        } else if (this.stage != Stage.IDLE) {
            refreshBaritone();
            this.stage = Stage.IDLE;
        }
    }

    @EventInit
    public void onRender3D(WorldRenderEvent event) {
        // Source onRender3DEvent (XrayRenderPipeline lines) -> ZWorldRender boxes:
        // ghost outline -11549705, remaining blocks -1593835521, caps 4000 scanned / 220 drawn.
        if (!this.enable || !this.showPrizrak.get() || mc.world == null || mc.player == null) return;
        PowerTracker.BuildSchematicState schematic = computeBuildSchematicState();
        if (schematic == null) return;
        BlockPos origin = resolvePos(schematic);
        if (origin == null) return;
        try {
            ZWorldRender.queue(new net.minecraft.util.math.Box(
                origin.getX(), origin.getY(), origin.getZ(),
                origin.getX() + schematic.getLimit(),
                origin.getY() + schematic.getDelay(),
                origin.getZ() + schematic.calculate()), -11549705);
            int index = 0;
            int size = 0;
            for (BlockPos nextPos : schematic.getPosList()) {
                if (++index > 4000 || size >= 220) {
                    break;
                }
                BlockPos prevPos = origin.add(nextPos);
                BlockState state = schematic.resolveBlockState(nextPos.getX(), nextPos.getY(), nextPos.getZ());
                if (PowerTracker.isStateValid(state) && !PowerTracker.isStateValid(mc.world.getBlockState(prevPos), state)) {
                    ZWorldRender.queue(new net.minecraft.util.math.Box(prevPos), -1593835521);
                    size++;
                }
            }
        } catch (Throwable ex) {
        }
        if (this.bitSet.cardinality() > 0 && this.ticks % 20 == 0) handleOverlay();
    }

    @Override
    public void onEnable() {
        super.onEnable();
        SchematicsHandler.create();
        flush();
        if (mc.player != null) {
            String error = resolveText(computePowerTracker());
            if (error != null) dispatchChat(error);
        }
    }

    @Override
    public void onDisable() {
        refreshBaritone();
        resetBuildState();
        super.onDisable();
    }
}
