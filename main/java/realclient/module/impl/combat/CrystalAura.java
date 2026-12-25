package realclient.module.impl.combat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.aura.AngleConnection;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.RaycastContext;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventUpdate;
import realclient.event.player.EventMotion;
import realclient.event.player.EventPostMotion;
import realclient.event.render.EventRender3D;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ButtonSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.mixin.ClientPlayerInteractionManagerAccessor;
import realclient.module.impl.combat.CrystalAuraReallyWorldEntry;
import realclient.module.impl.combat.CrystalAuraReallyWorldState;
import realclient.module.impl.visuals.FakePlayer;
import realclient.utils.friends.FriendStorage;

/**
 * Dimasik CrystalAura port (verbatim logic/settings): automatically places obsidian
 * and crystals in favorable conditions, modes ReallyWorld/LonyGrief, wall bypasses
 * (полублок/подмостки), Matrix/RW checks, anti-suicide, auto-dig, delayed confirmation.
 */
@IModule(name = "CrystalAura", description = "Automatically places obsidian/crystal in favorable conditions", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public class CrystalAura extends Module {
    private static CrystalAura instance;

    private int count = -1;
    private int total = -1;
    private final ModeSetting mode = new ModeSetting("Mode", "ReallyWorld", "ReallyWorld", "LonyGrief");
    private final SliderSetting radiusTargets = new SliderSetting("Target Radius", 8.0, 4.0, 12.0, 0.5);
    private final SliderSetting rangeUstanovki = new SliderSetting("Place Range", 4.5, 3.0, 6.0, 0.1);
    private final SliderSetting rangeVzryva = new SliderSetting("Explode Range", 3.0, 1.0, 6.0, 0.1);
    private final SliderSetting minDamageVragu = new SliderSetting("Min Enemy Damage", 6.0, 1.0, 20.0, 0.5);
    private final SliderSetting maxDamageSelf = new SliderSetting("Max Self Damage", 8.0, 0.0, 20.0, 0.5);
    private final SliderSetting delay = new SliderSetting("Delay", 0.0, 0.0, 500.0, 10.0);
    private final SliderSetting predictTikov = new SliderSetting("Predict Ticks", 2.0, 0.0, 4.0, 1.0);
    private final BooleanSetting placeObsidian = new BooleanSetting("Place Obsidian", true);
    private UUID uuid;
    private boolean enabled;
    private boolean running;
    private final CrystalAuraReallyWorldState worldState = new CrystalAuraReallyWorldState(this, otherText -> {
        this.enabled = true;
        if (!this.running) {
            this.running = true;
            this.dispatch(otherText + ". Continuing without scaffolding.");
        }
    });
    private final CrystalAuraReallyWorldEntry worldEntry = new CrystalAuraReallyWorldEntry(this);
    private boolean visible;
    private final ModeSetting bypassCherezWalls = new ModeSetting(
        "Wall Bypass", "None", "ReallyWorld Half-Block", "None", "ReallyWorld Scaffolding") {
        @Override
        public void set(String otherText) {
            super.set("ReallyWorld Threads".equals(otherText) ? "ReallyWorld Half-Block" : otherText);
        }
    };
    private final BooleanSetting bypassMatrix = new BooleanSetting("Matrix Bypass", false);
    private final BooleanSetting bypassRw = new BooleanSetting("RW Bypass", false);
    private final BooleanSetting neZhdatPodtverzhdenie = new BooleanSetting("No Server Confirm Wait", false);
    private final BooleanSetting legitnyy = new BooleanSetting("Legit", false);
    private final BooleanSetting antiSuitsid = new BooleanSetting("Anti-Suicide", true);
    private final BooleanSetting autoPodkop = new BooleanSetting("Auto Dig", true);
    private final BooleanSetting renderPozitsii = new BooleanSetting("Render Position", true);
    private final BooleanSetting logi = new BooleanSetting("Logs", false);
    private final BooleanSetting seyvitSebya = new BooleanSetting("Save Yourself", false);
    private final CrystalAuraReallyWorldData worldData = CrystalAuraReallyWorldData.getINSTANCE();
    private final CrystalAuraConfig crystalAuraConfig = new CrystalAuraConfig();
    private boolean dirty;
    private boolean locked;
    private Vec3d vec;
    private Vec3d vec3;
    private Vec3d currentVec3;
    private Box box;
    private int limit = -1;
    private int ticks;
    /** Randomised phase duration (ms) set by applyObsidianMode; gated by {@link #stopWatch}. */
    private long timestamp;
    private final realclient.module.impl.combat.aura.util.StopWatch stopWatch = new realclient.module.impl.combat.aura.util.StopWatch();
    private ClientWorld level;
    private PlayerEntity player;
    private int interval = -1;
    private BlockPos blockPos;
    private UUID currentUuid;
    private final CrystalAuraSpec crystalAuraSpec = new CrystalAuraSpec();
    private NeighborEntry neighborEntry;
    private float value;
    private int duration;
    private final Map<BlockPos, Integer> map = new HashMap<>();
    private final Map<BlockPos, Integer> integerByKey = new HashMap<>();
    private final Map<BlockPos, Integer> integerTable = new HashMap<>();
    private final Map<BlockPos, Integer> integerRegistry = new HashMap<>();
    private BlockPos currentBlockPos;
    private int elapsed;
    private BlockPos lastBlockPos;
    private BlockTarget blockTarget;
    private int capacity = -1;
    private final List<CrystalAuraPosTargetState> crystalAuraPosTargetStates = new ArrayList<>();
    private final CrystalAuraModelState crystalAuraModelState = new CrystalAuraModelState();
    private Vec3d lastVec3;
    private long elapsedMs;
    private BlockPos nextBlockPos;
    private float amount;
    private long lastTickMs;
    private String text = "";
    private int stride = -1;
    private UUID lastUuid;
    private AnchorAura.AnchorAuraState.TimingEntry timingEntry;
    private int countCurrent = -1;
    private boolean pending = false;
    private float progress = Float.NaN;
    private int countLast = 1;
    private final ButtonSetting actionSetting = new ButtonSetting("Preset ReallyWorld", this::sync);
    private final ButtonSetting presetLonygrief = new ButtonSetting("Preset LonyGrief", this::render);

    public CrystalAura() {
        instance = this;
        realclient.module.impl.misc.CrystalOptimizer.crystalAuraActive = () -> instance != null && instance.enable;
        bypassRw.hidden(() -> !shouldApply());
        bypassCherezWalls.hidden(() -> !shouldApply());
        this.addSettings(
            mode, radiusTargets, rangeUstanovki, rangeVzryva, minDamageVragu, maxDamageSelf,
            delay, predictTikov, placeObsidian, legitnyy, bypassMatrix, bypassRw, bypassCherezWalls,
            neZhdatPodtverzhdenie, antiSuitsid, autoPodkop, renderPozitsii, logi, seyvitSebya,
            actionSetting, presetLonygrief);
    }

    public static CrystalAura getInstance() {
        return instance;
    }

    private void dispatch(String text) {
        if (mc.player != null) {
            mc.player.sendMessage(net.minecraft.text.Text.literal(text), false);
        }
    }

    public boolean isValidPlayer(PlayerEntity otherPlayer, BlockPos pos) {
        return this.enable
            && this.autoPodkop.get()
            && mc.player != null
            && mc.world != null
            && this.level == mc.world
            && this.player == mc.player
            && otherPlayer != null
            && this.crystalAuraSpec.isUuidValid(otherPlayer.getUuid(), otherPlayer.getBlockPos(), pos, mc.player.age);
    }

    private boolean isPlayerValid(PlayerEntity otherPlayer, AnchorAura.AnchorAuraState.TimingEntry otherTimingEntry) {
        if (otherPlayer == null) {
            return false;
        }
        AnchorAura anchorAuraModule = realclient.RealClient.get == null || realclient.RealClient.get.manager == null
                ? null : realclient.RealClient.get.manager.get(AnchorAura.class);
        if (anchorAuraModule != null && anchorAuraModule.enable) {
            AnchorAura.AnchorAuraState.TimingEntry nextTimingEntry = anchorAuraModule.computeTimingEntry(otherPlayer);
            boolean flag = AnchorAura.AnchorAuraState.getINSTANCE().computeCrystalMode(otherPlayer, mc.player.age, otherTimingEntry, nextTimingEntry) == AnchorAura.AnchorAuraState.CrystalMode.ANCHOR;
            if (flag) {
                this.worldData.isValid(this, anchorAuraModule);
            }
            return flag;
        } else {
            return false;
        }
    }

    private boolean scanVec(Vec3d otherVec, List<PlayerEntity> playerList, List<PlayerEntity> otherPlayerList) {
        if (this.blockPos == null) {
            return false;
        }
        BlockPos pos = this.blockPos;
        BlockState state = mc.world.getBlockState(pos);
        if (!state.isAir() && !state.isReplaceable()) {
            if (!this.autoPodkop.get()
                || !CandidatesState.isStateValid(state)
                || CandidatesState.measureVec(otherVec, pos) > Math.pow(PendingPredictionState.measure(rangeUstanovki.get().floatValue()), 2.0)
                || mc.player.age - this.duration > Math.max(10, this.bypassMatrix.get() ? 16 : 10)) {
                this.map.put(pos, mc.player.age + 40);
                this.refresh();
                return false;
            }
            if (this.currentUuid != null) {
                boolean flag = playerList.stream().anyMatch(otherPlayer -> otherPlayer.getUuid().equals(this.currentUuid) && pos.equals(CandidatesState.scanPlayer(otherPlayer)));
                if (!flag) {
                    this.refresh();
                    return false;
                } else {
                    this.scanPos(pos, this.currentUuid);
                    return this.blockTarget != null;
                }
            } else {
                CrystalAuraPosTarget crystalAuraPosTarget = this.computeCrystalAuraPosTarget(this.lastBlockPos, playerList, otherPlayerList, otherVec);
                if (crystalAuraPosTarget != null && pos.equals(crystalAuraPosTarget.digPos())) {
                    this.handlePos(pos);
                    return this.blockPos != null;
                }
                this.refresh();
                if (crystalAuraPosTarget == null) {
                    this.lastBlockPos = null;
                }
                return false;
            }
        } else {
            this.refresh();
            return false;
        }
    }

    private int interpolate() {
        var playerInfo = mc.getNetworkHandler() == null ? null : mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        int index = playerInfo == null ? 0 : Math.max(0, playerInfo.getLatency());
        return MathHelper.clamp(4 + (index * 5 / 4 + 49) / 50, 4, 30);
    }

    public Vec3d renderVec() {
        if (!this.enable || !this.renderPozitsii.get() || this.level != mc.world || this.player != mc.player) {
            return null;
        } else if (this.blockTarget != null) {
            return this.resolveVecForTarget(this.blockTarget);
        } else if (this.blockPos != null) {
            return Vec3d.ofCenter(this.blockPos);
        } else {
            return System.currentTimeMillis() < this.elapsedMs ? this.lastVec3 : null;
        }
    }

    private void reconcile() {
        // Source: rotationController.refresh(this) + modeState.render() + clear box state.
        // Our RotationController owns arbitration; releasing here stops a stale
        // ownership from blocking the next rotation request.
        RotationController.getINSTANCE().refresh(this);
        this.currentVec3 = null;
        this.box = null;
        this.limit = -1;
        this.ticks = 0;
    }

    private AnchorAura.AnchorAuraState.TimingEntry resolveTimingEntry(PlayerEntity otherPlayer) {
        float delta = Math.max(0.0F, this.minDamageVragu.get().floatValue());
        return new AnchorAura.AnchorAuraState.TimingEntry(
            AnchorAura.AnchorAuraState.CrystalMode.CRYSTAL,
            AnchorAura.AnchorAuraState.CrystalExplodeMode.CRYSTAL_WAIT,
            delta,
            0.0F,
            Math.max(2.0F, this.interpolate()),
            delta >= otherPlayer.getHealth() + otherPlayer.getAbsorptionAmount(),
            true
        );
    }

    private boolean isReady() {
        return mc.player.getOffHandStack().isOf(Items.END_CRYSTAL) || this.selectItem(Items.END_CRYSTAL) >= 0;
    }

    public boolean checkCondition() {
        return this.enable && this.shouldApply() && this.bypassRw.get();
    }

    public boolean accepts() {
        return this.enable
            && this.shouldApply()
            && !this.bypassRw.get()
            && (this.bypassCherezWalls.is("ReallyWorld Half-Block") || this.bypassCherezWalls.is("ReallyWorld Scaffolding") && !this.enabled);
    }

    private boolean shouldApply() {
        return !matches();
    }

    private boolean matches() {
        return mode.is("LonyGrief");
    }

    private boolean isObsidianModeValid(ObsidianMode obsidianMode, BlockPos pos, NeighborEntry otherNeighborEntry, EndCrystalEntity endCrystal, BlockPos otherPos) {
        if (obsidianMode != ObsidianMode.ATTACK && otherNeighborEntry == null) {
            this.integerByKey.put(pos.toImmutable(), mc.player.age + 6);
            if (this.logi.get()) {
                this.updateText("no reachable face at " + pos.toShortString());
            }
            if (this.matches()) {
                this.updateRotation(true);
            } else {
                this.invoke();
            }
            return false;
        } else {
            if (obsidianMode != ObsidianMode.DIG) {
                this.refresh();
            }
            this.pending = false;
            this.blockTarget = new BlockTarget(obsidianMode, pos.toImmutable(), otherNeighborEntry, endCrystal, mc.player.age, otherPos);
            if (!this.selectBlockTarget(this.blockTarget)) {
                if (this.matches()) {
                    this.dispatch();
                    this.updateRotation(false);
                } else {
                    this.advance();
                }
                return false;
            } else {
                this.tickBlockTarget();
                return this.blockTarget != null;
            }
        }
    }

    private boolean isEndCrystalValid(EndCrystalEntity endCrystal) {
        if (endCrystal != null && endCrystal.isAlive()) {
            this.refresh();
            return this.isObsidianModeValid(ObsidianMode.ATTACK, endCrystal.getBlockPos(), null, endCrystal, null);
        } else {
            return false;
        }
    }

    public boolean isValidPos(BlockPos pos) {
        return this.enable && (this.matchesPos(pos.down()) || this.matchesPos(pos.down(2)));
    }

    private void trigger() {
        // Source trigger(): while we own the rotation, wait (max 14 ticks) for the
        // server rotation to converge on the aim (hypot(yawΔ,pitchΔ) < 4.5) and
        // validate the aim ray against the target box; only then reconcile.
        // The port had collapsed this to an unconditional reconcile.
        if (mc.player != null && RotationController.getINSTANCE().isValid(this)) {
            float serverYaw = AngleConnection.INSTANCE.getRotation().getYaw();
            float serverPitch = AngleConnection.INSTANCE.getRotation().getPitch();
            float delta = MathHelper.wrapDegrees(serverYaw - mc.player.getYaw());
            float alpha = serverPitch - mc.player.getPitch();
            if (!(Math.hypot(delta, alpha) < 4.5) && this.ticks < 14) {
                this.ticks++;
                Vec3d eye = mc.player.getEyePos();
                Vec3d look = Vec3d.fromPolar(serverPitch, serverYaw);
                Vec3d point = eye.add(look.multiply(4.0));
                Box box = new Box(point.x - 0.25, point.y - 0.25, point.z - 0.25,
                        point.x + 0.25, point.y + 0.25, point.z + 0.25);
                if (!this.isValidVec(point, box, 1.0F)) {
                    this.reconcile();
                }
            } else {
                this.reconcile();
            }
        } else {
            this.reconcile();
        }
    }

    private List<CrystalAuraPlayerEntry> resolveItems(List<PlayerEntity> playerList) {
        int index = this.predictTikov.get().intValue();
        ArrayList<PlayerEntity> list = new ArrayList<>(playerList);
        list.sort(Comparator.comparingDouble((java.util.function.ToDoubleFunction<PlayerEntity>) (PlayerEntity otherPlayer) -> CandidatesState.interpolateVec(mc.player.getEyePos(), otherPlayer.getBoundingBox())));
        ArrayList<CrystalAuraPlayerEntry> otherList = new ArrayList<>();
        int size = Math.min(list.size(), 6);
        for (int i = 0; i < size; i++) {
            PlayerEntity nextPlayer = list.get(i);
            Box otherBox = nextPlayer.getBoundingBox();
            if (index > 0 && !this.isBoxValid(otherBox)) {
                Box nextBox = AutoTrapState.resolveBounds(nextPlayer, index);
                if (nextBox != null && nextBox.getLengthX() >= 0.1 && nextBox.getLengthY() >= 0.1 && nextBox.getLengthZ() >= 0.1) {
                    otherBox = nextBox;
                }
            }
            otherList.add(new CrystalAuraPlayerEntry(nextPlayer, otherBox));
        }
        return otherList;
    }

    public boolean isValid() {
        return this.enable && this.blockPos != null;
    }

    private void tickBlockTarget() {
        if (this.blockTarget != null) {
            if (this.selectBlockTarget(this.blockTarget) && this.isVecValid(mc.player.getEyePos())) {
                Vec3d otherVec = this.blockTarget.kind() == ObsidianMode.ATTACK
                    ? CandidatesState.resolveVec(this.blockTarget.crystal(), mc.player.getEyePos(), this.rangeVzryva.get().floatValue())
                    : this.blockTarget.hit().hitVec();
                if (otherVec == null) {
                    this.processText("crystal is gone or out of range");
                } else {
                    boolean flag;
                    if (this.matches()) {
                        Box otherBox = this.resolveBounds(this.blockTarget, otherVec);
                        this.box = otherBox;
                        this.currentVec3 = otherVec;
                        this.limit = mc.player.age + 8;
                        this.ticks = 0;
                        flag = this.isValidVec(otherVec, otherBox, 1.0F);
                    } else {
                        flag = RotationController.getINSTANCE().isValidVec(this, otherVec);
                    }
                    if (!flag && !RotationController.getINSTANCE().isValid(this)) {
                        this.select();
                    } else {
                        if (this.isVisibleMode() && this.isBlockTargetValid(this.blockTarget) && !this.pending) {
                            int index = this.scanBlockTarget(this.blockTarget);
                            if (index >= 0) {
                                this.isCountValid(index, true);
                                this.pending = true;
                            }
                        }
                    }
                }
            } else {
                if (this.matches()) {
                    this.dispatch();
                    this.updateRotation(false);
                } else {
                    this.advance();
                }
            }
        }
    }

    private boolean matchesPlayer(PlayerEntity otherPlayer) {
        if (otherPlayer == null || mc.player == null || mc.world == null) {
            return false;
        } else if (!this.checkCondition() && this.bypassCherezWalls.is("ReallyWorld Scaffolding")) {
            return this.isPlayerValid(otherPlayer);
        } else if (!mc.player.canSee(otherPlayer)) {
            return true;
        } else if (!this.accepts() && !this.checkCondition()) {
            return false;
        } else {
            return !this.isBoxValid(otherPlayer.getBoundingBox()) && !this.isBoxValid(mc.player.getBoundingBox())
                ? this.isVecValid(mc.player.getEyePos(), otherPlayer.getBoundingBox().getCenter())
                : true;
        }
    }

    public boolean isValidPlayer(PlayerEntity otherPlayer) {
        if (mc.player == null || mc.world == null) {
            return true;
        }
        if (this.checkCondition()) {
            if (this.count == mc.player.age) {
                return false;
            } else if (CrystalAuraReallyWorldEntry.readCount() == 1 && this.matchesPlayer(otherPlayer)) {
                this.worldEntry.refresh();
                return !this.worldEntry.isValid();
            } else {
                return true;
            }
        } else {
            if (!this.accepts()) {
                return true;
            }
            if (this.count == mc.player.age) {
                return false;
            }
            if (!this.bypassCherezWalls.is("ReallyWorld Scaffolding") && this.matchesPlayer(otherPlayer)) {
                this.worldState.update(false);
            }
            return !this.worldState.isValid();
        }
    }

    private void sync() {
        this.mode.set("ReallyWorld");
        this.bypassCherezWalls.set("ReallyWorld Half-Block");
        this.radiusTargets.setValue(8.0);
        this.rangeUstanovki.setValue(4.5);
        this.rangeVzryva.setValue(3.0);
        this.minDamageVragu.setValue(6.0);
        this.maxDamageSelf.setValue(10.0);
        this.delay.setValue(10.0);
        this.predictTikov.setValue(2.0);
        this.placeObsidian.set(true);
        this.bypassMatrix.set(false);
        this.legitnyy.set(true);
        this.antiSuitsid.set(true);
        this.autoPodkop.set(true);
        this.renderPozitsii.set(true);
        this.logi.set(false);
        this.seyvitSebya.set(false);
    }

    private void render() {
        this.mode.set("LonyGrief");
        this.bypassRw.set(false);
        this.bypassCherezWalls.set("None");
        this.radiusTargets.setValue(10.5);
        this.rangeUstanovki.setValue(6.0);
        this.rangeVzryva.setValue(6.0);
        this.minDamageVragu.setValue(6.0);
        this.maxDamageSelf.setValue(13.5);
        this.delay.setValue(0.0);
        this.predictTikov.setValue(2.0);
        this.placeObsidian.set(true);
        this.bypassMatrix.set(false);
        this.legitnyy.set(true);
        this.antiSuitsid.set(true);
        this.autoPodkop.set(true);
        this.renderPozitsii.set(true);
        this.logi.set(false);
        this.seyvitSebya.set(false);
    }

    private void renderPos(BlockPos pos, BlockHitResult hit) {
        boolean flag = mc.interactionManager.isBreakingBlock()
            ? mc.interactionManager.updateBlockBreakingProgress(pos, hit.getSide())
            : mc.interactionManager.attackBlock(pos, hit.getSide());
        if (flag) {
            mc.player.swingHand(Hand.MAIN_HAND);
            PlayerEntity otherPlayer = CrystalAuraData.resolvePlayer();
            if (otherPlayer != null) {
                this.crystalAuraSpec.applyUuid(otherPlayer.getUuid(), otherPlayer.getBlockPos(), pos, mc.player.age);
            }
        }
        float delta = MathHelper.clamp(((ClientPlayerInteractionManagerAccessor) mc.interactionManager).getCurrentBreakingProgress(), 0.0F, 1.0F);
        if (delta > this.value + 1.0E-5F) {
            this.value = delta;
            this.duration = mc.player.age;
        }
        if (this.renderPozitsii.get()) {
            this.nextBlockPos = pos;
            this.amount = delta;
            this.lastTickMs = System.currentTimeMillis();
        }
        if (this.logi.get()) {
            this.updateText("dig " + pos.toShortString() + " progress=" + delta);
        }
    }

    public void prepare() {
        if (mc.player != null) {
            this.count = mc.player.age;
            this.worldState.update();
            this.worldEntry.tick();
            this.advance();
            this.value = 0.0F;
            this.duration = 0;
            this.stride = -1;
            this.timingEntry = null;
        }
    }

    public void refresh(int index) {
        this.total = index + 3;
    }

    private boolean isPosValid(BlockPos pos) {
        if (!this.integerTable.containsKey(pos) && CandidatesState.scanPos(pos)) {
            NeighborEntry otherNeighborEntry = this.matches()
                ? PendingPredictionState.computeNeighborEntry(pos, mc.player.getEyePos(), this.rangeUstanovki.get().floatValue(), this.neZhdatPodtverzhdenie.get(), this.vec)
                : PendingPredictionState.gatherNeighborEntry(pos, mc.player.getEyePos(), this.rangeUstanovki.get().floatValue(), this.neZhdatPodtverzhdenie.get());
            return this.isObsidianModeValid(ObsidianMode.CRYSTAL, pos, otherNeighborEntry, null, pos);
        } else {
            return false;
        }
    }

    private void apply() {
        this.currentVec3 = null;
        this.box = null;
        this.limit = -1;
        this.ticks = 0;
        this.vec = null;
        this.vec3 = null;
        this.timestamp = 0L;
    }

    private int selectItem(Item item) {
        if (mc.player == null) {
            return -1;
        }
        int index = mc.player.getInventory().getSelectedSlot();
        if (mc.player.getInventory().getStack(index).isOf(item)) {
            return index;
        }
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getStack(i).isOf(item)) {
                return i;
            }
        }
        return -1;
    }

    private boolean matchesPos(BlockPos pos) {
        return pos.equals(this.lastBlockPos)
            || this.integerTable.containsKey(pos)
            || this.integerRegistry.containsKey(pos)
            || this.blockTarget != null
                && (pos.equals(this.blockTarget.planBase())
                    || (this.blockTarget.kind() == ObsidianMode.CRYSTAL || this.blockTarget.kind() == ObsidianMode.OBSIDIAN)
                        && pos.equals(this.blockTarget.pos()));
    }

    private float calculate() {
        return this.antiSuitsid.get() ? Math.max(0.0F, mc.player.getHealth() + mc.player.getAbsorptionAmount() - 1.0F) : Float.MAX_VALUE;
    }

    private boolean isBlockTargetValid(BlockTarget otherBlockTarget) {
        return this.resolveInteractionHand(otherBlockTarget) == Hand.MAIN_HAND && (otherBlockTarget.kind() != ObsidianMode.ATTACK || this.legitnyy.get());
    }

    private boolean isBoxValid(Box otherBox) {
        int index = MathHelper.floor(otherBox.minX);
        int size = MathHelper.floor(otherBox.minY);
        int width = MathHelper.floor(otherBox.minZ);
        int height = MathHelper.floor(otherBox.maxX);
        int color = MathHelper.floor(otherBox.maxY);
        int slot = MathHelper.floor(otherBox.maxZ);
        for (BlockPos pos : BlockPos.iterate(index, size, width, height, color, slot)) {
            if (mc.world.getBlockState(pos).isOf(Blocks.COBWEB)) {
                return true;
            }
        }
        return false;
    }

    private AnchorAura.AnchorAuraState.TimingEntry computeTimingEntry(CrystalAuraPosTarget crystalAuraPosTarget, PlayerEntity otherPlayer, boolean flag) {
        float delta = this.delay.get() <= 0.0 ? 0.0F : (float) Math.ceil(this.delay.get() / 50.0);
        float alpha = Math.max(0.0F, crystalAuraPosTarget.estimatedBreakTicks());
        int index = crystalAuraPosTarget.needsObsidian() ? 3 : 2;
        alpha += index;
        alpha += delta * Math.max(0, index - 1);
        AnchorAura.AnchorAuraState.CrystalExplodeMode crystalExplodeMode = crystalAuraPosTarget.digPos() != null
            ? AnchorAura.AnchorAuraState.CrystalExplodeMode.CRYSTAL_DIG
            : (crystalAuraPosTarget.needsObsidian() ? AnchorAura.AnchorAuraState.CrystalExplodeMode.CRYSTAL_OBSIDIAN : AnchorAura.AnchorAuraState.CrystalExplodeMode.CRYSTAL_PLACE);
        float scale = otherPlayer.getHealth() + otherPlayer.getAbsorptionAmount();
        return new AnchorAura.AnchorAuraState.TimingEntry(
            AnchorAura.AnchorAuraState.CrystalMode.CRYSTAL, crystalExplodeMode, crystalAuraPosTarget.enemyDamage(), crystalAuraPosTarget.selfDamage(), alpha, crystalAuraPosTarget.enemyDamage() >= scale, flag
        );
    }

    private boolean isPlayerListValid(List<PlayerEntity> playerList, List<PlayerEntity> otherPlayerList, Vec3d otherVec) {
        if (this.blockTarget != null && !playerList.isEmpty() && this.selectBlockTarget(this.blockTarget)) {
            if (this.blockTarget.kind() == ObsidianMode.DIG && this.currentUuid != null) {
                return this.autoPodkop.get()
                    && playerList.stream().anyMatch(otherPlayer -> otherPlayer.getUuid().equals(this.currentUuid) && this.blockTarget.pos().equals(CandidatesState.scanPlayer(otherPlayer)))
                    && CandidatesState.measureVec(otherVec, this.blockTarget.pos()) <= Math.pow(PendingPredictionState.measure(this.rangeUstanovki.get().floatValue()), 2.0);
            }
            if (this.blockTarget.kind() == ObsidianMode.ATTACK) {
                return !this.crystalAuraConfig.isValid()
                    && CandidatesState.resolveVec(this.blockTarget.crystal(), otherVec, this.rangeVzryva.get().floatValue()) != null
                    && CandidatesState.isEndCrystalValid(this.blockTarget.crystal(), playerList, this.maxDamageSelf.get().floatValue(), this.minDamageVragu.get().floatValue(), this.calculate(), otherPlayerList);
            }
            if (this.blockTarget.planBase() == null) {
                return this.seyvitSebya.get()
                    && this.blockTarget.pos().equals(this.calculateList(playerList))
                    && !this.integerRegistry.containsKey(this.blockTarget.pos())
                    && !this.integerByKey.containsKey(this.blockTarget.pos())
                    && !CandidatesState.isPosValid(this.blockTarget.pos());
            }
            CrystalAuraPosTarget crystalAuraPosTarget = this.computeCrystalAuraPosTarget(this.blockTarget.planBase(), playerList, otherPlayerList, otherVec);
            if (crystalAuraPosTarget == null) {
                return false;
            }
            return switch (this.blockTarget.kind()) {
                case OBSIDIAN -> crystalAuraPosTarget.digPos() == null && crystalAuraPosTarget.needsObsidian();
                case CRYSTAL -> crystalAuraPosTarget.digPos() == null && !crystalAuraPosTarget.needsObsidian();
                default -> false;
                case DIG -> this.blockTarget.pos().equals(crystalAuraPosTarget.digPos());
            };
        } else {
            return false;
        }
    }

    private boolean isPlayerListValid(List<PlayerEntity> playerList) {
        if (this.seyvitSebya.get() && this.selectItem(Items.OBSIDIAN) != -1) {
            BlockPos pos = this.calculateList(playerList);
            return pos != null && !this.integerRegistry.containsKey(pos) && !this.integerByKey.containsKey(pos) ? this.isPosValid(pos, false) : false;
        } else {
            return false;
        }
    }

    private BlockPos calculateList(List<PlayerEntity> playerList) {
        PlayerEntity otherPlayer = null;
        double delta = Double.MAX_VALUE;
        for (PlayerEntity nextPlayer : playerList) {
            double alpha = mc.player.squaredDistanceTo(nextPlayer);
            if (alpha < delta) {
                delta = alpha;
                otherPlayer = nextPlayer;
            }
        }
        if (otherPlayer == null) {
            return null;
        } else {
            double scale = otherPlayer.getX() - mc.player.getX();
            double offset = otherPlayer.getZ() - mc.player.getZ();
            if (Math.sqrt(scale * scale + offset * offset) > this.rangeUstanovki.get() + 1.5) {
                return null;
            } else if (Math.abs(otherPlayer.getY() - mc.player.getY()) > 1.0) {
                return null;
            } else {
                Direction direction = Math.abs(scale) > Math.abs(offset)
                    ? (scale > 0.0 ? Direction.EAST : Direction.WEST)
                    : (offset > 0.0 ? Direction.SOUTH : Direction.NORTH);
                BlockPos pos = mc.player.getBlockPos().offset(direction);
                if (!mc.world.getBlockState(pos).isReplaceable()) {
                    return null;
                } else {
                    return CandidatesState.isPosValid(pos) ? null : pos;
                }
            }
        }
    }

    private List<PlayerEntity> findItems(float delta) {
        ArrayList<PlayerEntity> playerList = new ArrayList<>();
        if (mc.world != null && mc.player != null) {
            for (PlayerEntity otherPlayer : mc.world.getPlayers()) {
                if (otherPlayer != mc.player
                    && otherPlayer.isAlive()
                    && !otherPlayer.isSpectator()
                    && !(CandidatesState.interpolateVec(mc.player.getEyePos(), otherPlayer.getBoundingBox()) > delta * delta)
                    && !FriendStorage.isFriend(otherPlayer.getName().getString())
                    && (!realclient.module.impl.combat.aura.AntiBot.shouldIgnore(otherPlayer) || FakePlayer.isFakePlayer(otherPlayer))) {
                    playerList.add(otherPlayer);
                }
            }
            playerList.sort(Comparator.comparingDouble((java.util.function.ToDoubleFunction<PlayerEntity>) (PlayerEntity nextPlayer) -> CandidatesState.interpolateVec(mc.player.getEyePos(), nextPlayer.getBoundingBox())));
            return playerList;
        } else {
            return playerList;
        }
    }

    public AnchorAura.AnchorAuraState.TimingEntry computeTimingEntry(PlayerEntity otherPlayer) {
        if (this.enable
            && otherPlayer != null
            && mc.player != null
            && mc.world != null
            && mc.interactionManager != null
            && otherPlayer.isAlive()
            && !otherPlayer.isSpectator()) {
            int index = mc.player.age;
            UUID otherUuid = otherPlayer.getUuid();
            if (this.stride == index && otherUuid.equals(this.lastUuid)) {
                return this.timingEntry;
            }
            AnchorAura.AnchorAuraState.TimingEntry otherTimingEntry = null;
            Vec3d otherVec = mc.player.getEyePos();
            List<PlayerEntity> playerList = List.of(otherPlayer);
            List<PlayerEntity> otherPlayerList = this.buildItems(this.radiusTargets.get().floatValue() + 8.0F);
            if (this.blockTarget != null) {
                if (this.blockTarget.kind() == ObsidianMode.ATTACK && this.blockTarget.crystal() != null && this.blockTarget.crystal().isAlive()) {
                    float delta = DamageTrackerView.calculateVec(this.blockTarget.crystal().getEntityPos(), otherPlayer);
                    float alpha = DamageTrackerView.calculateVec(this.blockTarget.crystal().getEntityPos(), mc.player);
                    otherTimingEntry = new AnchorAura.AnchorAuraState.TimingEntry(
                        AnchorAura.AnchorAuraState.CrystalMode.CRYSTAL,
                        AnchorAura.AnchorAuraState.CrystalExplodeMode.CRYSTAL_EXPLODE,
                        delta, alpha, 1.0F,
                        delta >= otherPlayer.getHealth() + otherPlayer.getAbsorptionAmount(),
                        true
                    );
                } else if (this.blockTarget.planBase() != null) {
                    CrystalAuraPosTarget crystalAuraPosTarget = this.computeCrystalAuraPosTarget(this.blockTarget.planBase(), playerList, otherPlayerList, otherVec);
                    if (crystalAuraPosTarget != null) {
                        otherTimingEntry = this.computeTimingEntry(crystalAuraPosTarget, otherPlayer, this.blockTarget.kind() != ObsidianMode.DIG);
                    }
                }
                if (otherTimingEntry == null && this.blockTarget.kind() != ObsidianMode.DIG) {
                    otherTimingEntry = this.resolveTimingEntry(otherPlayer);
                }
            }
            if (otherTimingEntry == null && (!this.integerRegistry.isEmpty() || !this.integerTable.isEmpty() || this.crystalAuraConfig.isValid())) {
                otherTimingEntry = this.resolveTimingEntry(otherPlayer);
            }
            if (otherTimingEntry == null) {
                float scale = this.calculate();
                CrystalAuraEntry crystalAuraEntry = CandidatesState.computeCrystalAuraEntry(playerList, otherVec, this.rangeVzryva.get().floatValue(), this.maxDamageSelf.get().floatValue(), this.minDamageVragu.get().floatValue(), scale, otherPlayerList);
                if (crystalAuraEntry != null) {
                    otherTimingEntry = new AnchorAura.AnchorAuraState.TimingEntry(
                        AnchorAura.AnchorAuraState.CrystalMode.CRYSTAL,
                        AnchorAura.AnchorAuraState.CrystalExplodeMode.CRYSTAL_EXPLODE,
                        crystalAuraEntry.enemyDamage(),
                        crystalAuraEntry.selfDamage(),
                        1.0F,
                        crystalAuraEntry.enemyDamage() >= otherPlayer.getHealth() + otherPlayer.getAbsorptionAmount(),
                        false
                    );
                } else {
                    boolean flag = this.isReady() && !mc.player.getItemCooldownManager().isCoolingDown(Items.END_CRYSTAL.getDefaultStack());
                    if (flag) {
                        boolean active = this.placeObsidian.get() && this.selectItem(Items.OBSIDIAN) >= 0;
                        List<CrystalAuraPlayerEntry> list = this.resolveItems(playerList);
                        float offset = (float) PendingPredictionState.measure(this.rangeUstanovki.get().floatValue());
                        float factor = (float) Math.min(this.rangeVzryva.get().floatValue(), mc.player.getEntityInteractionRange());
                        BlockPos pos = this.lastBlockPos != null ? this.lastBlockPos : (this.currentBlockPos != null && index - this.elapsed <= 80 ? this.currentBlockPos : null);
                        ArrayList<BlockPos> otherList = new ArrayList<>(this.map.keySet());
                        otherList.addAll(this.integerByKey.keySet());
                        otherList.addAll(this.integerTable.keySet());
                        otherList.addAll(this.integerRegistry.keySet());
                        CrystalAuraPosTarget otherCrystalAuraPosTarget = CandidatesState.tickCrystalAuraPosTarget(
                            list, otherVec, offset, factor,
                            this.maxDamageSelf.get().floatValue(), this.minDamageVragu.get().floatValue(),
                            active, false, scale, otherPlayerList, null, 0.0F, pos, otherList,
                            this.neZhdatPodtverzhdenie.get());
                        if (otherCrystalAuraPosTarget == null && this.autoPodkop.get()) {
                            otherCrystalAuraPosTarget = CandidatesState.tickCrystalAuraPosTarget(
                                list, otherVec, offset, factor,
                                this.maxDamageSelf.get().floatValue(), this.minDamageVragu.get().floatValue(),
                                active, true, scale, otherPlayerList, this.blockPos, this.value, pos, otherList,
                                this.neZhdatPodtverzhdenie.get());
                        }
                        if (otherCrystalAuraPosTarget != null) {
                            otherTimingEntry = this.computeTimingEntry(otherCrystalAuraPosTarget, otherPlayer, false);
                        }
                    }
                }
            }
            this.stride = index;
            this.lastUuid = otherUuid;
            this.timingEntry = otherTimingEntry;
            return otherTimingEntry;
        } else {
            return null;
        }
    }

    private void processText(String otherText) {
        if (this.blockTarget != null) {
            if (this.logi.get()) {
                this.updateText(otherText + " at " + this.blockTarget.pos().toShortString());
            }
            if (this.blockTarget.kind() == ObsidianMode.DIG) {
                this.map.put(this.blockTarget.pos(), mc.player.age + 40);
                this.refresh();
            } else if (this.blockTarget.kind() != ObsidianMode.ATTACK) {
                this.integerByKey.put(this.blockTarget.pos(), mc.player.age + 3);
            }
            this.blockTarget = null;
            this.pending = false;
            this.select();
            if (!this.matches()) {
                this.reconcile();
            }
        }
    }

    private void handleText(String otherText) {
        if (this.logi.get() && !otherText.equals(this.text)) {
            this.updateText("paused: " + otherText);
        }
        this.text = otherText;
        this.advance();
    }

    private void rebuild() {
        PlayerEntity otherPlayer = CrystalAuraData.resolvePlayer();
        if (this.autoPodkop.get() && otherPlayer != null) {
            this.crystalAuraSpec.clearUuid(otherPlayer.getUuid(), otherPlayer.getBlockPos(), mc.player.age, this.verifyState());
        } else {
            this.crystalAuraSpec.clear();
        }
    }

    private void createPos(BlockPos pos, boolean flag) {
        if (this.renderPozitsii.get() && pos != null) {
            if (flag) {
                this.crystalAuraModelState.calculate(Vec3d.ofBottomCenter(pos));
            } else {
                long time = System.currentTimeMillis();
                long otherTime = time - 180L;
                for (int i = 0; i < this.crystalAuraPosTargetStates.size(); i++) {
                    CrystalAuraPosTargetState targetState = this.crystalAuraPosTargetStates.get(i);
                    if (targetState.crystal() == flag && targetState.pos().equals(pos)) {
                        this.crystalAuraPosTargetStates.set(i, new CrystalAuraPosTargetState(targetState.pos(), flag, Math.max(targetState.createdAt(), otherTime)));
                        return;
                    }
                }
                this.crystalAuraPosTargetStates.add(new CrystalAuraPosTargetState(pos.toImmutable(), flag, time));
            }
        }
    }

    private boolean supports() {
        if (!this.checkCondition() || mc.player == null || mc.world == null || !mc.player.isAlive()) {
            return false;
        }
        if (this.isAvailable()) {
            return true;
        }
        List<PlayerEntity> playerList = this.resolveItems();
        return !playerList.isEmpty() && this.isValidList(playerList);
    }

    private void refresh() {
        if (this.blockPos != null) {
            if (mc.interactionManager != null && mc.interactionManager.isBreakingBlock()) {
                mc.interactionManager.cancelBlockBreaking();
            }
            if (this.blockTarget != null && this.blockTarget.kind() == ObsidianMode.DIG) {
                this.blockTarget = null;
            }
            this.blockPos = null;
            this.currentUuid = null;
            this.neighborEntry = null;
        }
    }

    private boolean isEligible() {
        return mc.player != null && mc.player.age <= this.total;
    }

    private boolean isBlockTargetValid(BlockTarget otherBlockTarget, BlockHitResult hit) {
        if (mc.player.age - otherBlockTarget.tick() >= 12) {
            return true;
        }
        Vec3d otherVec = hit.getPos();
        BlockPos pos = hit.getBlockPos();
        Vec3d nextVec = otherVec.subtract(pos.getX(), pos.getY(), pos.getZ());
        boolean flag = switch (hit.getSide().getAxis()) {
            case Y -> Math.abs(nextVec.x - 0.5) < 0.12 && Math.abs(nextVec.z - 0.5) < 0.12;
            case Z -> Math.abs(nextVec.x - 0.5) < 0.12 && Math.abs(nextVec.y - 0.5) < 0.12;
            case X -> Math.abs(nextVec.z - 0.5) < 0.12 && Math.abs(nextVec.y - 0.5) < 0.12;
        };
        if (flag) {
            return false;
        } else {
            return this.vec != null && nextVec.squaredDistanceTo(this.vec) < 0.0256 ? false : otherVec.squaredDistanceTo(otherBlockTarget.hit().hitVec()) <= 0.1296;
        }
    }

    public boolean isAvailable() {
        if (this.enable && mc.player != null && mc.world != null && mc.player.isAlive()) {
            List<PlayerEntity> playerList = this.resolveItems();
            if (!this.accepts() && !this.checkCondition()) {
                return !playerList.isEmpty() && this.matchesPlayer(playerList.getFirst());
            }
            return playerList.stream().anyMatch(this::matchesPlayer);
        } else {
            return false;
        }
    }

    private int scanBlockTarget(BlockTarget otherBlockTarget) {
        return switch (otherBlockTarget.kind()) {
            case OBSIDIAN -> this.selectItem(Items.OBSIDIAN);
            case CRYSTAL -> this.resolveInteractionHand(otherBlockTarget) == Hand.OFF_HAND ? mc.player.getInventory().getSelectedSlot() : this.selectItem(Items.END_CRYSTAL);
            case ATTACK -> this.legitnyy.get() && this.resolveInteractionHand(otherBlockTarget) == Hand.MAIN_HAND
                ? this.selectItem(Items.END_CRYSTAL)
                : mc.player.getInventory().getSelectedSlot();
            case DIG -> {
                int index = InventoryUtilSelectBlockState(mc.world.getBlockState(otherBlockTarget.pos()));
                int size = mc.player.getInventory().getSelectedSlot();
                yield index >= 0
                        && !ItemStack.areEqual(mc.player.getInventory().getStack(index), mc.player.getInventory().getStack(size))
                    ? index
                    : size;
            }
        };
    }

    private int InventoryUtilSelectBlockState(BlockState state) {
        // InventoryTrackerView.select equivalent (hotbar by mining speed) — reused from AutoTool scoring.
        return DamageTrackerView.select(state);
    }

    private boolean isValidVec(Vec3d otherVec, EndCrystalEntity endCrystal) {
        if (endCrystal == null || !endCrystal.isAlive()) {
            return false;
        }
        if (this.isBoxValid(endCrystal.getBoundingBox())) {
            return true;
        }
        Vec3d nextVec = endCrystal.getBoundingBox().getCenter();
        return this.isVecValid(otherVec, nextVec)
            ? true
            : mc.world.raycast(new RaycastContext(otherVec, nextVec, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player)).getType() != HitResult.Type.MISS;
    }

    public boolean verifyState() {
        return this.blockTarget != null || !this.integerRegistry.isEmpty() || !this.integerTable.isEmpty() || this.crystalAuraConfig.isValid() || this.blockPos != null;
    }

    private void onPlayerTickEvent(EventUpdate event) {
        WallActionBypass bypass = realclient.RealClient.get == null || realclient.RealClient.get.manager == null
                ? null : realclient.RealClient.get.manager.get(WallActionBypass.class);
        if (!(bypass != null && bypass.isReady()) && (mc.player == null || this.count != mc.player.age)) {
            if (this.level != mc.world || this.player != mc.player || mc.player != null && mc.player.age < this.interval) {
                this.clear();
                this.level = mc.world;
                this.player = mc.player;
            }
            if (mc.player != null && mc.world != null && mc.interactionManager != null && mc.player.isAlive() && !mc.player.isSpectator()) {
                this.interval = mc.player.age;
                boolean flag = this.matches();
                if (this.dirty != flag) {
                    this.dirty = flag;
                    this.locked = false;
                    this.clear();
                }
                boolean active = this.shouldApply() && this.bypassRw.get();
                if (active && !this.visible) {
                    CrystalAuraReallyWorldEntry.read(true);
                }
                this.visible = active;
                boolean valid = this.shouldApply() && !active && this.bypassCherezWalls.is("ReallyWorld Scaffolding");
                List<PlayerEntity> list = valid ? this.resolveItems() : null;
                if (valid) {
                    PlayerEntity otherPlayer = list.isEmpty() ? null : list.getFirst();
                    UUID otherUuid = otherPlayer != null && !otherPlayer.isRemoved() && this.isPlayerValid(otherPlayer) ? otherPlayer.getUuid() : null;
                    if (!Objects.equals(this.uuid, otherUuid)) {
                        this.worldState.update();
                        this.uuid = otherUuid;
                        this.enabled = false;
                    }
                    this.worldState.update(otherUuid != null && !this.enabled, true);
                } else {
                    this.uuid = null;
                    this.enabled = false;
                    this.running = false;
                    this.worldState.update(this.accepts() && this.isAvailable(), false);
                }
                this.worldEntry.update(this.checkCondition() && this.supports());
                if (!this.worldState.isValid() && !this.worldEntry.hasTarget()) {
                    this.rebuild();
                    AimBot aimbot = realclient.RealClient.get == null || realclient.RealClient.get.manager == null
                            ? null : realclient.RealClient.get.manager.get(AimBot.class);
                    if (aimbot != null && aimbot.enable && mc.player.isUsingItem()) {
                        this.advance();
                    } else if (this.hasTarget()) {
                        this.handleText("Trap sequence is building");
                    } else {
                        this.flush();
                        this.handle();
                        if (this.neZhdatPodtverzhdenie.get()) {
                            this.crystalAuraConfig.clear();
                        } else {
                            this.crystalAuraConfig.clearIntPredicate(mc.player.age, index -> mc.world.getEntityById(index) instanceof EndCrystalEntity endCrystal && endCrystal.isAlive());
                        }
                        CandidatesState.enabled = this.logi.get();
                        if (list == null) {
                            list = this.resolveItems();
                        }
                        if (mc.player.isUsingItem()) {
                            this.advance();
                            this.lastBlockPos = null;
                        } else if (list.isEmpty()) {
                            this.lastBlockPos = null;
                            if (this.matches()) {
                                this.updateRotation(false);
                            } else {
                                this.advance();
                            }
                        } else {
                            this.text = "";
                            Vec3d otherVec = mc.player.getEyePos();
                            List<PlayerEntity> playerList = this.buildItems(this.radiusTargets.get().floatValue() + 8.0F);
                            if (this.blockTarget != null) {
                                int size = this.matches() ? 14 : 6;
                                if (mc.player.age - this.blockTarget.tick() > size) {
                                    this.processText("action timeout");
                                } else {
                                    if (this.isPlayerListValid(list, playerList, otherVec)) {
                                        PlayerEntity nextPlayer = list.getFirst();
                                        if (this.isPlayerValid(nextPlayer, this.computeTimingEntry(nextPlayer))) {
                                            this.advance();
                                            return;
                                        }
                                        this.tickBlockTarget();
                                        return;
                                    }
                                    if (this.matches()) {
                                        this.dispatch();
                                    } else {
                                        this.advance();
                                    }
                                }
                            }
                            long time = this.matches() ? this.timestamp : this.delay.get().longValue();
                            if (time > 0L && !this.stopWatchElapsed(time)) {
                                if (!this.scanVec(otherVec, list, playerList)) {
                                    if (this.matches()) {
                                        this.updateRotation(true);
                                    } else {
                                        this.invoke();
                                    }
                                }
                            } else if (this.crystalAuraConfig.isValid()) {
                                this.refresh();
                                if (this.matches()) {
                                    this.updateRotation(true);
                                } else {
                                    this.invoke();
                                }
                            } else {
                                float delta = this.calculate();
                                CrystalAuraEntry crystalAuraEntry = CandidatesState.computeCrystalAuraEntry(
                                    list, otherVec, this.rangeVzryva.get().floatValue(), this.maxDamageSelf.get().floatValue(), this.minDamageVragu.get().floatValue(), delta, playerList);
                                if (crystalAuraEntry != null) {
                                    PlayerEntity prevPlayer = list.getFirst();
                                    AnchorAura.AnchorAuraState.TimingEntry otherTimingEntry = new AnchorAura.AnchorAuraState.TimingEntry(
                                        AnchorAura.AnchorAuraState.CrystalMode.CRYSTAL,
                                        AnchorAura.AnchorAuraState.CrystalExplodeMode.CRYSTAL_EXPLODE,
                                        crystalAuraEntry.enemyDamage(),
                                        crystalAuraEntry.selfDamage(),
                                        1.0F,
                                        crystalAuraEntry.enemyDamage() >= prevPlayer.getHealth() + prevPlayer.getAbsorptionAmount(),
                                        false
                                    );
                                    if (this.isPlayerValid(prevPlayer, otherTimingEntry)) {
                                        this.advance();
                                        return;
                                    }
                                    if (this.isEndCrystalValid(crystalAuraEntry.crystal())) {
                                        return;
                                    }
                                }
                                if (!this.integerRegistry.isEmpty() || !this.integerTable.isEmpty()) {
                                    this.refresh();
                                    if (this.matches()) {
                                        this.updateRotation(true);
                                    } else {
                                        this.invoke();
                                    }
                                } else if (!this.isPlayerListValid(list)) {
                                    boolean ready = this.isReady() && !mc.player.getItemCooldownManager().isCoolingDown(Items.END_CRYSTAL.getDefaultStack());
                                    if (!this.autoPodkop.get() || !ready || !this.isPlayerListValid(list, otherVec)) {
                                        boolean found = this.placeObsidian.get() && this.selectItem(Items.OBSIDIAN) >= 0;
                                        List<CrystalAuraPlayerEntry> otherList = this.resolveItems(list);
                                        float alpha = (float) PendingPredictionState.measure(this.rangeUstanovki.get().floatValue());
                                        float scale = (float) Math.min(this.rangeVzryva.get().floatValue(), mc.player.getEntityInteractionRange());
                                        BlockPos pos = this.lastBlockPos != null
                                            ? this.lastBlockPos
                                            : (this.currentBlockPos != null && mc.player.age - this.elapsed <= 80 ? this.currentBlockPos : null);
                                        ArrayList<BlockPos> nextList = new ArrayList<>(this.map.keySet());
                                        nextList.addAll(this.integerByKey.keySet());
                                        nextList.addAll(this.integerTable.keySet());
                                        nextList.addAll(this.integerRegistry.keySet());
                                        CrystalAuraPosTarget crystalAuraPosTarget = ready
                                            ? CandidatesState.tickCrystalAuraPosTarget(
                                                otherList, otherVec, alpha, scale,
                                                this.maxDamageSelf.get().floatValue(), this.minDamageVragu.get().floatValue(),
                                                found, false, delta, playerList, null, 0.0F, pos, nextList,
                                                this.neZhdatPodtverzhdenie.get())
                                            : null;
                                        if (crystalAuraPosTarget != null) {
                                            PlayerEntity curPlayer = list.getFirst();
                                            if (this.isPlayerValid(curPlayer, this.computeTimingEntry(crystalAuraPosTarget, curPlayer, false))) {
                                                this.advance();
                                            } else {
                                                this.refresh();
                                                this.lastBlockPos = crystalAuraPosTarget.pos();
                                                if (crystalAuraPosTarget.needsObsidian()) {
                                                    this.isPosValid(crystalAuraPosTarget.pos(), true);
                                                } else {
                                                    this.isPosValid(crystalAuraPosTarget.pos());
                                                }
                                            }
                                        } else {
                                            if (!this.autoPodkop.get() || !ready) {
                                                this.refresh();
                                            }
                                            if (this.blockPos != null) {
                                                PlayerEntity tmpPlayer = list.getFirst();
                                                AnchorAura.AnchorAuraState.TimingEntry nextTimingEntry = this.computeTimingEntry(tmpPlayer);
                                                if (nextTimingEntry != null
                                                    && nextTimingEntry.kind() == AnchorAura.AnchorAuraState.CrystalExplodeMode.CRYSTAL_DIG
                                                    && this.isPlayerValid(tmpPlayer, nextTimingEntry)) {
                                                    this.refresh();
                                                    this.invoke();
                                                    return;
                                                }
                                            }
                                            if (!this.scanVec(otherVec, list, playerList)) {
                                                crystalAuraPosTarget = ready && this.autoPodkop.get()
                                                    ? CandidatesState.tickCrystalAuraPosTarget(
                                                        otherList, otherVec, alpha, scale,
                                                        this.maxDamageSelf.get().floatValue(), this.minDamageVragu.get().floatValue(),
                                                        found, true, delta, playerList, this.blockPos, this.value, pos, nextList,
                                                        this.neZhdatPodtverzhdenie.get())
                                                    : null;
                                                if (this.logi.get()) {
                                                    this.updateText(CandidatesState.text);
                                                }
                                                if (crystalAuraPosTarget == null) {
                                                    if (this.matches()) {
                                                        this.updateRotation(false);
                                                    } else {
                                                        this.invoke();
                                                    }
                                                } else {
                                                    PlayerEntity altPlayer = list.getFirst();
                                                    if (this.isPlayerValid(altPlayer, this.computeTimingEntry(crystalAuraPosTarget, altPlayer, false))) {
                                                        this.refresh();
                                                        this.invoke();
                                                    } else {
                                                        this.lastBlockPos = crystalAuraPosTarget.pos();
                                                        if (crystalAuraPosTarget.digPos() != null) {
                                                            this.handlePos(crystalAuraPosTarget.digPos());
                                                        } else if (crystalAuraPosTarget.needsObsidian()) {
                                                            this.isPosValid(crystalAuraPosTarget.pos(), true);
                                                        } else {
                                                            this.isPosValid(crystalAuraPosTarget.pos());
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
                } else {
                    this.advance();
                }
            } else {
                this.clear();
            }
        } else {
            this.worldState.update();
            this.worldEntry.tick();
        }
    }

    private boolean stopWatchElapsed(long time) {
        // Dimasik: stopWatch.isTimeValid(time) == (now - stopWatchStart > time).
        // The port had collapsed both into the `timestamp` field, making this gate
        // compare against epoch+duration and never open.
        return this.stopWatch.elapsedTime() > time;
    }

    private void select() {
        this.worldData.update(this);
        if (mc.player != null) {
            this.countCurrent = mc.player.getInventory().getSelectedSlot();
        } else {
            this.countCurrent = -1;
        }
    }

    private void handleMotionEventVal(float yaw) {
        this.progress = Math.abs(MathHelper.wrapDegrees(yaw - lastServerYaw));
    }

    private float lastServerYaw = Float.NaN;

    private EndCrystalEntity computeEndCrystal(BlockPos pos) {
        Box otherBox = new Box(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 2, pos.getZ() + 1);
        List<EndCrystalEntity> list = mc.world.getEntitiesByClass(EndCrystalEntity.class, otherBox, endCrystal -> endCrystal.isAlive() && endCrystal.getBlockPos().equals(pos));
        return list.isEmpty() ? null : list.getFirst();
    }

    private void dispatch() {
        this.blockTarget = null;
        this.pending = false;
        this.refresh();
        this.select();
    }

    private List<PlayerEntity> resolveItems() {
        List<PlayerEntity> playerList = this.findItems(this.radiusTargets.get().floatValue());
        PlayerEntity otherPlayer = null;
        if (otherPlayer == null) {
            otherPlayer = CrystalAuraData.resolvePlayer();
        }
        List<PlayerEntity> list = otherPlayer == null ? playerList : (playerList.contains(otherPlayer) ? List.of(otherPlayer) : List.of());
        AnchorAura anchorAuraModule = realclient.RealClient.get == null || realclient.RealClient.get.manager == null
                ? null : realclient.RealClient.get.manager.get(AnchorAura.class);
        if (anchorAuraModule != null && anchorAuraModule.enable && mc.player != null) {
            PlayerEntity nextPlayer = AnchorAura.AnchorAuraState.getINSTANCE().resolvePlayer(list, mc.player.age);
            return nextPlayer == null ? List.of() : List.of(nextPlayer);
        } else {
            return list;
        }
    }

    private Box resolveBounds(BlockTarget otherBlockTarget, Vec3d otherVec) {
        return otherBlockTarget.kind() == ObsidianMode.ATTACK && otherBlockTarget.crystal() != null
            ? otherBlockTarget.crystal().getBoundingBox()
            : new Box(otherVec.x - 0.15, otherVec.y - 0.11, otherVec.z - 0.15, otherVec.x + 0.15, otherVec.y + 0.11, otherVec.z + 0.15);
    }

    private boolean isVisibleMode() {
        return this.bypassMatrix.get();
    }

    private boolean canRun() {
        AimBot aimbot = realclient.RealClient.get == null || realclient.RealClient.get.manager == null
                ? null : realclient.RealClient.get.manager.get(AimBot.class);
        return mc.player == null
            || mc.world == null
            || mc.interactionManager == null
            || !mc.player.isAlive()
            || this.level != mc.world
            || this.player != mc.player
            || mc.player.isSpectator()
            || mc.player.isUsingItem()
            || (aimbot != null && aimbot.enable && mc.player.isUsingItem());
    }

    private boolean isPlayerValid(PlayerEntity otherPlayer) {
        Vec3d otherVec = mc.player.getEyePos();
        Vec3d nextVec = otherPlayer.getEntityPos().add(0.0, otherPlayer.getHeight() * 0.25, 0.0);
        return mc.world.raycast(new RaycastContext(otherVec, nextVec, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player)).getType() == HitResult.Type.BLOCK
            || !mc.player.canSee(otherPlayer);
    }

    private boolean isValidVec(Vec3d otherVec, Vec3d nextVec, BlockPos pos) {
        if (nextVec == null) {
            return false;
        }
        if (this.isVecValid(otherVec, nextVec)) {
            return true;
        }
        Vec3d prevVec = nextVec.subtract(otherVec);
        double delta = prevVec.length();
        if (delta < 1.0E-6) {
            return false;
        }
        BlockHitResult hit = mc.world.raycast(new RaycastContext(otherVec, otherVec.add(prevVec.multiply((delta + 0.002) / delta)), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
        return hit.getType() == HitResult.Type.BLOCK && (pos == null || !hit.getBlockPos().equals(pos));
    }

    private boolean isVecValid(Vec3d otherVec, Vec3d nextVec) {
        for (BlockPos pos : BlockPos.iterateOutwards(BlockPos.ofFloored(otherVec), MathHelper.floor(nextVec.x - otherVec.x), MathHelper.floor(nextVec.y - otherVec.y), MathHelper.floor(nextVec.z - otherVec.z))) {
            if (mc.world.getBlockState(pos).isOf(Blocks.COBWEB) && (new Box(pos).contains(otherVec) || new Box(pos).raycast(otherVec, nextVec).isPresent())) {
                return true;
            }
        }
        return false;
    }

    private List<PlayerEntity> buildItems(float delta) {
        ArrayList<PlayerEntity> playerList = new ArrayList<>();
        if (mc.world != null && mc.player != null) {
            for (PlayerEntity otherPlayer : mc.world.getPlayers()) {
                if (otherPlayer != mc.player
                    && otherPlayer.isAlive()
                    && !otherPlayer.isSpectator()
                    && !(CandidatesState.interpolateVec(mc.player.getEyePos(), otherPlayer.getBoundingBox()) > delta * delta)
                    && FriendStorage.isFriend(otherPlayer.getName().getString())) {
                    playerList.add(otherPlayer);
                }
            }
            return playerList;
        } else {
            return playerList;
        }
    }

    private boolean isCountValid(int index, boolean flag) {
        if (index == this.countCurrent
            && this.worldData.isValid(this)
            && mc.player.getInventory().getSelectedSlot() == index
            && this.worldData.isValid(this) && mc.player.getInventory().getSelectedSlot() == index) {
            return true;
        }
        boolean active = this.worldData.isValid(this, index, flag);
        if (active) {
            this.countCurrent = index;
        }
        return active;
    }

    private void handle() {
        if (this.neZhdatPodtverzhdenie.get()) {
            this.integerRegistry.clear();
            this.integerTable.clear();
        } else {
            int index = mc.player.age;
            Iterator<Entry<BlockPos, Integer>> iterator = this.integerRegistry.entrySet().iterator();
            while (iterator.hasNext()) {
                Entry<BlockPos, Integer> entry = iterator.next();
                BlockPos pos = entry.getKey();
                int size = index - entry.getValue();
                if (!PendingPredictionState.isPosValid(pos) && mc.world.getBlockState(pos).isOf(Blocks.OBSIDIAN)) {
                    this.currentBlockPos = pos;
                    this.elapsed = index;
                    iterator.remove();
                } else if (size > PendingPredictionState.interpolate() || size >= 2 && !PendingPredictionState.isPosValid(pos)) {
                    this.integerByKey.put(pos, index + 4);
                    if (this.logi.get()) {
                        this.updateText("obsidian not confirmed: " + pos.toShortString());
                    }
                    iterator.remove();
                }
            }
            Iterator<Entry<BlockPos, Integer>> otherIterator = this.integerTable.entrySet().iterator();
            while (otherIterator.hasNext()) {
                Entry<BlockPos, Integer> otherEntry = otherIterator.next();
                BlockPos otherPos = otherEntry.getKey();
                if (this.computeEndCrystal(otherPos.up()) != null) {
                    otherIterator.remove();
                } else if (index - otherEntry.getValue() > this.interpolate()) {
                    this.integerByKey.put(otherPos, index + 3);
                    if (this.logi.get()) {
                        this.updateText("crystal spawn not confirmed: " + otherPos.up().toShortString());
                    }
                    otherIterator.remove();
                }
            }
        }
    }

    @Override
    public void onEnable() {
        this.dirty = this.matches();
        this.locked = false;
        this.visible = this.shouldApply() && this.bypassRw.get();
        if (this.visible) {
            CrystalAuraReallyWorldEntry.read(true);
        }
        super.onEnable();
    }

    private void flush() {
        int index = mc.player.age;
        this.map.values().removeIf(otherCount -> index >= otherCount);
        this.integerByKey.values().removeIf(nextCount -> index >= nextCount);
    }

    private Hand resolveInteractionHand(BlockTarget otherBlockTarget) {
        return (otherBlockTarget.kind() == ObsidianMode.CRYSTAL || otherBlockTarget.kind() == ObsidianMode.ATTACK && this.legitnyy.get())
                && mc.player.getOffHandStack().isOf(Items.END_CRYSTAL)
            ? Hand.OFF_HAND
            : Hand.MAIN_HAND;
    }

    private void onMotionEvent(EventMotion motionEvent) {
        WallActionBypass bypass = realclient.RealClient.get == null || realclient.RealClient.get.manager == null
                ? null : realclient.RealClient.get.manager.get(WallActionBypass.class);
        if (!(bypass != null && bypass.isReady())) {
            if (mc.player == null || this.count != mc.player.age) {
                if (this.isEligible()) {
                    this.reconcile();
                } else if (this.canRun()) {
                    this.advance();
                } else if (this.blockTarget != null) {
                    if (this.hasTarget()) {
                        this.advance();
                    } else if (this.blockTarget != null) {
                        Vec3d otherVec = mc.player.getEyePos();
                        if (this.isVecValid(otherVec)
                            && (this.blockTarget.kind() != ObsidianMode.ATTACK
                                || CandidatesState.resolveVec(this.blockTarget.crystal(), otherVec, this.rangeVzryva.get().floatValue()) != null)) {
                            if (!this.isPlayerListValid(this.resolveItems(), this.buildItems(this.radiusTargets.get().floatValue() + 8.0F), otherVec)) {
                                if (this.matches()) {
                                    this.dispatch();
                                } else {
                                    this.advance();
                                }
                            } else {
                                BlockTarget otherBlockTarget = this.blockTarget;
                                if (otherBlockTarget.kind() == ObsidianMode.ATTACK) {
                                    EndCrystalEntity endCrystal = otherBlockTarget.crystal();
                                    if (CrystalAuraState.isBoxValid(
                                        endCrystal.getBoundingBox(), otherVec, mc.player.getYaw(), mc.player.getPitch(),
                                        Math.min(this.rangeVzryva.get().floatValue(), mc.player.getEntityInteractionRange()))) {
                                        if (!this.isBlockTargetValid(otherBlockTarget) || this.isCountValid(this.scanBlockTarget(otherBlockTarget), this.isVisibleMode())) {
                                            this.blockTarget = null;
                                            boolean flag = false;
                                            try {
                                                mc.interactionManager.attackEntity(mc.player, endCrystal);
                                                if (!this.neZhdatPodtverzhdenie.get()) {
                                                    this.crystalAuraConfig.update(endCrystal.getId(), mc.player.age, this.interpolate());
                                                }
                                                this.handleBlockTarget(otherBlockTarget);
                                                if (this.renderPozitsii.get()) {
                                                    this.crystalAuraModelState.calculateVec(endCrystal.getEntityPos());
                                                }
                                                mc.player.swingHand(Hand.MAIN_HAND);
                                                this.stopWatchUpdate();
                                                if (this.matches()) {
                                                    this.applyObsidianMode(ObsidianMode.ATTACK);
                                                }
                                                this.capacity = mc.player.age + 1;
                                                flag = true;
                                            } finally {
                                                if (!flag) {
                                                    this.select();
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    BlockHitResult hit = PendingPredictionState.computeHit(otherBlockTarget.hit(), this.rangeUstanovki.get().floatValue(), mc.player.getEyePos(), mc.player.getYaw(), mc.player.getPitch());
                                    if (hit != null) {
                                        if (otherBlockTarget.kind() == ObsidianMode.DIG) {
                                            if (!this.autoPodkop.get() || !CandidatesState.isStateValid(mc.world.getBlockState(otherBlockTarget.pos()))) {
                                                this.processText("mining no longer allowed");
                                            } else if (this.isCountValid(this.scanBlockTarget(otherBlockTarget), this.isVisibleMode())) {
                                                this.neighborEntry = otherBlockTarget.hit();
                                                this.blockTarget = null;
                                                this.renderPos(otherBlockTarget.pos(), hit);
                                                this.handleBlockTarget(otherBlockTarget);
                                            }
                                        } else {
                                            if (!this.matches()) {
                                                if (otherBlockTarget.kind() == ObsidianMode.CRYSTAL && !this.isBlockTargetValid(otherBlockTarget, hit)) {
                                                    return;
                                                }
                                            }
                                            hit = PendingPredictionState.computeHit(otherBlockTarget.hit(), this.rangeUstanovki.get().floatValue(), mc.player.getEyePos(), mc.player.getYaw(), mc.player.getPitch());
                                            if (hit == null) {
                                                return;
                                            }
                                            boolean active = otherBlockTarget.kind() == ObsidianMode.CRYSTAL
                                                ? !this.integerTable.containsKey(otherBlockTarget.pos()) && CandidatesState.scanPos(otherBlockTarget.pos())
                                                : PendingPredictionState.isValidPos(otherBlockTarget.pos(), hit, Items.OBSIDIAN.getDefaultStack())
                                                    && !CandidatesState.isPosValid(otherBlockTarget.pos());
                                            if (!active) {
                                                this.processText("placement invalidated");
                                            } else if (!this.isBlockTargetValid(otherBlockTarget) || this.isCountValid(this.scanBlockTarget(otherBlockTarget), this.isVisibleMode())) {
                                                Hand interactionHand = this.resolveInteractionHand(otherBlockTarget);
                                                this.blockTarget = null;
                                                boolean valid = false;
                                                try {
                                                    var interactionResult = mc.interactionManager.interactBlock(mc.player, interactionHand, hit);
                                                    if (this.logi.get()) {
                                                        this.updateText(
                                                            "place " + otherBlockTarget.kind()
                                                                + " target=" + otherBlockTarget.pos().toShortString()
                                                                + " support=" + hit.getBlockPos().toShortString()
                                                                + " face=" + hit.getSide()
                                                                + " cursor=" + hit.getPos().subtract(Vec3d.of(hit.getBlockPos()))
                                                                + " yaw=" + mc.player.getYaw()
                                                                + " pitch=" + mc.player.getPitch()
                                                                + " result=" + interactionResult);
                                                    }
                                                    valid = interactionResult.isAccepted()
                                                        && (otherBlockTarget.kind() == ObsidianMode.CRYSTAL
                                                            || mc.world.getBlockState(otherBlockTarget.pos()).isOf(Blocks.OBSIDIAN));
                                                    if (valid) {
                                                        this.handleBlockTarget(otherBlockTarget);
                                                        if (!this.matches()) {
                                                            this.handleMotionEventVal(mc.player.getYaw());
                                                        }
                                                        mc.player.swingHand(interactionHand);
                                                        this.stopWatchUpdate();
                                                        this.capacity = mc.player.age + 1;
                                                        if (this.matches()) {
                                                            BlockPos pos = hit.getBlockPos();
                                                            Vec3d nextVec = hit.getPos().subtract(pos.getX(), pos.getY(), pos.getZ());
                                                            if (otherBlockTarget.kind() == ObsidianMode.CRYSTAL) {
                                                                this.vec = nextVec;
                                                            } else {
                                                                this.vec3 = nextVec;
                                                            }
                                                            this.applyObsidianMode(otherBlockTarget.kind());
                                                        }
                                                        if (otherBlockTarget.kind() == ObsidianMode.CRYSTAL) {
                                                            if (!this.neZhdatPodtverzhdenie.get()) {
                                                                this.integerTable.putIfAbsent(otherBlockTarget.pos(), mc.player.age);
                                                            }
                                                            this.createPos(otherBlockTarget.pos().up(), true);
                                                        } else {
                                                            if (this.neZhdatPodtverzhdenie.get()) {
                                                                this.currentBlockPos = otherBlockTarget.pos();
                                                                this.elapsed = mc.player.age;
                                                            } else {
                                                                this.integerRegistry.putIfAbsent(otherBlockTarget.pos(), mc.player.age);
                                                            }
                                                            this.createPos(otherBlockTarget.pos(), false);
                                                        }
                                                    } else {
                                                        this.integerByKey.put(otherBlockTarget.pos(), mc.player.age + 3);
                                                        if (this.logi.get()) {
                                                            this.updateText("placement rejected locally: " + otherBlockTarget.pos().toShortString());
                                                        }
                                                    }
                                                } finally {
                                                    if (!valid) {
                                                        this.select();
                                                        if (!this.matches()) {
                                                            this.reconcile();
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            if (this.matches()) {
                                this.dispatch();
                            } else {
                                this.advance();
                            }
                        }
                    }
                }
            }
        }
    }

    private void stopWatchUpdate() {
        this.stopWatch.reset();
    }

    private boolean isVecValid(Vec3d otherVec) {
        BlockTarget otherBlockTarget = this.blockTarget;
        if (otherBlockTarget == null) {
            return false;
        }
        if (otherBlockTarget.kind() == ObsidianMode.ATTACK) {
            return true;
        }
        boolean flag = this.matches();
        NeighborEntry otherNeighborEntry = flag
            ? PendingPredictionState.calculateNeighborEntry(otherBlockTarget.hit(), otherVec, this.rangeUstanovki.get().floatValue(), this.neZhdatPodtverzhdenie.get())
            : PendingPredictionState.findNeighborEntry(otherBlockTarget.hit(), otherVec, this.rangeUstanovki.get().floatValue(), this.neZhdatPodtverzhdenie.get());
        if (otherNeighborEntry != null
            && otherBlockTarget.kind() == ObsidianMode.OBSIDIAN
            && !PendingPredictionState.isValidPos(otherBlockTarget.pos(), otherNeighborEntry, Items.OBSIDIAN.getDefaultStack())) {
            otherNeighborEntry = null;
        }
        if (otherNeighborEntry == null) {
            otherNeighborEntry = switch (otherBlockTarget.kind()) {
                case OBSIDIAN -> flag
                    ? PendingPredictionState.lookupNeighborEntry(
                        otherBlockTarget.pos(), otherVec, this.rangeUstanovki.get().floatValue(), Items.OBSIDIAN.getDefaultStack(), this.neZhdatPodtverzhdenie.get(), this.vec3)
                    : PendingPredictionState.loadNeighborEntry(otherBlockTarget.pos(), otherVec, this.rangeUstanovki.get().floatValue(), Items.OBSIDIAN.getDefaultStack(), this.neZhdatPodtverzhdenie.get());
                case CRYSTAL -> flag
                    ? PendingPredictionState.computeNeighborEntry(otherBlockTarget.pos(), otherVec, this.rangeUstanovki.get().floatValue(), this.neZhdatPodtverzhdenie.get(), this.vec)
                    : PendingPredictionState.gatherNeighborEntry(otherBlockTarget.pos(), otherVec, this.rangeUstanovki.get().floatValue(), this.neZhdatPodtverzhdenie.get());
                default -> PendingPredictionState.calculatePos(otherBlockTarget.pos(), otherVec, this.rangeUstanovki.get().floatValue(), this.neZhdatPodtverzhdenie.get());
            };
        }
        if (otherNeighborEntry == null) {
            return false;
        }
        this.blockTarget = new BlockTarget(otherBlockTarget.kind(), otherBlockTarget.pos(), otherNeighborEntry, otherBlockTarget.crystal(), otherBlockTarget.tick(), otherBlockTarget.planBase());
        return true;
    }

    private void advance() {
        this.blockTarget = null;
        this.pending = false;
        this.refresh();
        this.select();
        this.reconcile();
    }

    private boolean isPosValid(BlockPos pos, boolean flag) {
        if (!this.integerRegistry.containsKey(pos) && !this.integerByKey.containsKey(pos)) {
            NeighborEntry otherNeighborEntry = this.matches()
                ? PendingPredictionState.lookupNeighborEntry(
                    pos, mc.player.getEyePos(), this.rangeUstanovki.get().floatValue(), Items.OBSIDIAN.getDefaultStack(), this.neZhdatPodtverzhdenie.get(), this.vec3)
                : PendingPredictionState.loadNeighborEntry(
                    pos, mc.player.getEyePos(), this.rangeUstanovki.get().floatValue(), Items.OBSIDIAN.getDefaultStack(), this.neZhdatPodtverzhdenie.get());
            return this.isObsidianModeValid(ObsidianMode.OBSIDIAN, pos, otherNeighborEntry, null, flag ? pos : null);
        } else {
            return false;
        }
    }

    private void onRender3DEvent(EventRender3D obj) {
        if (mc.player != null && mc.world != null) {
            if (!this.renderPozitsii.get()) {
                this.crystalAuraPosTargetStates.clear();
                this.nextBlockPos = null;
                this.crystalAuraModelState.clear();
            } else {
                long time = System.currentTimeMillis();
                Iterator<CrystalAuraPosTargetState> iterator = this.crystalAuraPosTargetStates.iterator();
                while (iterator.hasNext()) {
                    CrystalAuraPosTargetState targetState = iterator.next();
                    float delta = (float) (time - targetState.createdAt()) / 900.0F;
                    if (delta >= 1.0F) {
                        iterator.remove();
                    } else {
                        float alpha = 0.4F + 0.6F * delta;
                        float scale = (1.0F - delta) * 0.39215687F;
                        this.renderPosBox(obj, targetState.pos(), alpha, 0xFF2D7DFF);
                    }
                }
                this.crystalAuraModelState.onRender3DEvent(obj);
                this.renderNextBox(obj, time);
            }
        }
    }

    private void renderNextBox(EventRender3D obj, long time) {
        if (this.nextBlockPos != null) {
            long otherTime = time - this.lastTickMs;
            if (otherTime >= 300L) {
                this.nextBlockPos = null;
            } else {
                float delta = otherTime <= 140L ? 1.0F : 1.0F - (float) (otherTime - 140L) / 160.0F;
                float alpha = 0.55F + 0.45F * this.amount;
                float scale = (0.45F + 0.4F * this.amount) * delta * 0.5F;
                this.renderPosBox(obj, this.nextBlockPos, alpha, 0xFFFF3737);
            }
        }
    }

    private void renderPosBox(EventRender3D obj, BlockPos pos, float delta, int index) {
        if (obj == null || pos == null) return;
        double alpha = pos.getX() + 0.5;
        double scale = pos.getY() + 0.5;
        double offset = pos.getZ() + 0.5;
        double factor = 0.5 * MathHelper.clamp(delta, 0.05F, 1.0F);
        // Source WorldRenderUtil.processPose (XrayRenderPipeline quads) -> ZWorldRender box, same geometry.
        realclient.zenith.ZWorldRender.queue(new Box(alpha - factor, scale - factor, offset - factor, alpha + factor, scale + factor, offset + factor), index);
    }

    private boolean hasTarget() {
        AutoTrap autoTrapModule = realclient.RealClient.get == null || realclient.RealClient.get.manager == null
                ? null : realclient.RealClient.get.manager.get(AutoTrap.class);
        return CrystalAuraData.isValid();
    }

    public boolean render(double delta, double alpha, double scale) {
        return this.enable && this.renderPozitsii.get() && this.crystalAuraModelState.isValid(delta, alpha, scale);
    }

    private void handleBlockTarget(BlockTarget otherBlockTarget) {
        Vec3d otherVec = this.resolveVecForTarget(otherBlockTarget);
        if (otherVec != null) {
            this.lastVec3 = otherVec;
            this.elapsedMs = System.currentTimeMillis() + 450L;
        }
    }

    private boolean isValidVec(Vec3d otherVec, Box otherBox, float delta) {
        return otherVec != null && otherBox != null && RotationController.getINSTANCE().isValidVec(this, otherVec);
    }

    private void clear() {
        this.worldState.update();
        this.worldEntry.tick();
        this.uuid = null;
        this.enabled = false;
        this.crystalAuraModelState.clear();
        this.lastVec3 = null;
        this.elapsedMs = 0L;
        this.crystalAuraSpec.clear();
        this.blockTarget = null;
        this.pending = false;
        this.countCurrent = -1;
        this.refresh();
        this.select();
        this.reconcile();
        this.integerRegistry.clear();
        this.integerTable.clear();
        this.crystalAuraConfig.clear();
        this.capacity = -1;
        this.currentBlockPos = null;
        this.lastBlockPos = null;
        this.map.clear();
        this.integerByKey.clear();
        this.crystalAuraPosTargetStates.clear();
        this.nextBlockPos = null;
        this.progress = Float.NaN;
        this.countLast = 1;
        this.stride = -1;
        this.lastUuid = null;
        this.timingEntry = null;
        this.apply();
    }

    private void handlePos(BlockPos pos) {
        this.scanPos(pos, null);
    }

    private boolean selectBlockTarget(BlockTarget otherBlockTarget) {
        int index = this.scanBlockTarget(otherBlockTarget);
        if (index < 0) {
            return false;
        } else if (otherBlockTarget.kind() != ObsidianMode.ATTACK && otherBlockTarget.kind() != ObsidianMode.DIG) {
            ItemStack stack = this.resolveInteractionHand(otherBlockTarget) == Hand.OFF_HAND ? mc.player.getOffHandStack() : mc.player.getInventory().getStack(index);
            return !stack.isEmpty() && !mc.player.getItemCooldownManager().isCoolingDown(stack);
        } else {
            return true;
        }
    }

    private void invoke() {
        if (mc.player == null || mc.player.age > this.capacity) {
            this.select();
        }
        this.reconcile();
    }

    private CrystalAuraPosTarget computeCrystalAuraPosTarget(BlockPos pos, List<PlayerEntity> playerList, List<PlayerEntity> otherPlayerList, Vec3d otherVec) {
        if (!this.isReady()) {
            return null;
        }
        ArrayList<BlockPos> list = new ArrayList<>(this.map.keySet());
        list.addAll(this.integerByKey.keySet());
        list.addAll(this.integerRegistry.keySet());
        list.addAll(this.integerTable.keySet());
        return CandidatesState.computeCrystalAuraPosTarget(
            pos,
            this.resolveItems(playerList),
            otherVec,
            (float) PendingPredictionState.measure(this.rangeUstanovki.get().floatValue()),
            (float) Math.min(this.rangeVzryva.get().floatValue(), mc.player.getEntityInteractionRange()),
            this.maxDamageSelf.get().floatValue(),
            this.minDamageVragu.get().floatValue(),
            this.placeObsidian.get() && this.selectItem(Items.OBSIDIAN) >= 0,
            this.autoPodkop.get(),
            this.calculate(),
            otherPlayerList,
            this.blockPos,
            this.value,
            list,
            this.neZhdatPodtverzhdenie.get()
        );
    }

    private void applyObsidianMode(ObsidianMode obsidianMode) {
        ThreadLocalRandom threadLocalRandom = ThreadLocalRandom.current();
        long time = this.delay.get().longValue();
        if (time > 0L) {
            double delta = 0.75 + 0.25 * (threadLocalRandom.nextDouble() + threadLocalRandom.nextDouble());
            long otherTime = Math.round(time * delta);
            if (obsidianMode == ObsidianMode.CRYSTAL && threadLocalRandom.nextDouble() < 0.12) {
                otherTime += threadLocalRandom.nextLong(20L, 55L);
            }
            this.timestamp = Math.max(0L, otherTime);
        } else {
            if (obsidianMode == ObsidianMode.CRYSTAL) {
                long nextTime = Math.round((threadLocalRandom.nextDouble() + threadLocalRandom.nextDouble()) * 32.0);
                if (threadLocalRandom.nextDouble() < 0.1) {
                    nextTime += threadLocalRandom.nextLong(35L, 80L);
                }
                this.timestamp = nextTime;
            } else if (obsidianMode == ObsidianMode.OBSIDIAN) {
                this.timestamp = Math.round((threadLocalRandom.nextDouble() + threadLocalRandom.nextDouble()) * 20.0);
            } else {
                this.timestamp = Math.round((threadLocalRandom.nextDouble() + threadLocalRandom.nextDouble()) * 22.0);
            }
        }
    }

    @Override
    public void onDisable() {
        this.running = false;
        this.locked = false;
        this.clear();
        this.crystalAuraModelState.clear();
        this.timingEntry = null;
        this.visible = false;
        super.onDisable();
    }

    private void scanPos(BlockPos pos, UUID otherUuid) {
        if (!this.map.containsKey(pos) && CandidatesState.isStateValid(mc.world.getBlockState(pos))) {
            NeighborEntry otherNeighborEntry = pos.equals(this.blockPos)
                ? (this.matches()
                    ? PendingPredictionState.calculateNeighborEntry(this.neighborEntry, mc.player.getEyePos(), this.rangeUstanovki.get().floatValue(), false)
                    : PendingPredictionState.computeNeighborEntry(this.neighborEntry, mc.player.getEyePos(), this.rangeUstanovki.get().floatValue()))
                : null;
            if (otherNeighborEntry == null) {
                otherNeighborEntry = PendingPredictionState.pickNeighborEntry(pos, mc.player.getEyePos(), this.rangeUstanovki.get().floatValue());
            }
            if (otherNeighborEntry == null) {
                this.map.put(pos.toImmutable(), mc.player.age + 10);
                this.refresh();
                if (this.matches()) {
                    this.updateRotation(true);
                } else {
                    this.invoke();
                }
            } else {
                if (!pos.equals(this.blockPos)) {
                    this.refresh();
                    this.blockPos = pos.toImmutable();
                    this.duration = mc.player.age;
                    this.value = 0.0F;
                }
                this.currentUuid = otherUuid;
                this.isObsidianModeValid(ObsidianMode.DIG, pos, otherNeighborEntry, null, otherUuid == null ? this.lastBlockPos : null);
            }
        } else {
            this.refresh();
            if (this.matches()) {
                this.updateRotation(true);
            } else {
                this.invoke();
            }
        }
    }

    private void updateText(String otherText) {
        System.out.println("[CrystalAura] " + otherText);
    }

    @EventInit
    public void onPlayerTick(EventUpdate event) {
        this.onPlayerTickEvent(event);
    }

    @EventInit
    public void onMotion(EventMotion event) {
        if (this.checkCondition()) {
            this.worldEntry.onMotionEvent(event);
            if (this.worldEntry.isVisible()) {
                return;
            }
        } else {
            this.worldEntry.tick();
        }
        if (this.accepts()) {
            this.worldState.onMotionEvent(event);
            if (this.worldState.isValid()) {
                return;
            }
        } else {
            this.worldState.update();
        }
        this.onMotionEvent(event);
    }

    @EventInit
    public void onPostMotion(EventPostMotion event) {
        if (this.checkCondition()) {
            this.worldEntry.scanPost(event);
        } else if (this.accepts()) {
            if (this.bypassCherezWalls.is("ReallyWorld Scaffolding")) {
                if (this.uuid == null || !this.worldState.isValid()) {
                    return;
                }
                PlayerEntity otherPlayer = mc.world.getPlayerByUuid(this.uuid);
                if (otherPlayer == null || !otherPlayer.isAlive() || otherPlayer.isRemoved() || !this.isPlayerValid(otherPlayer)) {
                    this.worldState.update();
                    this.uuid = null;
                    return;
                }
            }
            this.worldState.scanPost(event);
        }
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        this.onRender3DEvent(event);
    }

    @EventInit
    public void onPacketReceive(EventPacket event) {
        // confirmation tracking handled in tick via config maps
    }


    private void updateRotation(boolean flag) {
        if (mc.player == null || mc.player.age > this.capacity) {
            this.select();
        }
        if (!RotationController.getINSTANCE().isValid(this)) {
            this.box = null;
            this.currentVec3 = null;
            this.limit = -1;
            this.ticks = 0;
        } else if (flag && this.box != null && this.currentVec3 != null && mc.player.age <= this.limit) {
            this.ticks = 0;
            if (!this.isValidVec(this.currentVec3, this.box, 0.45F)) {
                this.reconcile();
            }
        } else {
            this.trigger();
        }
    }

    private Vec3d resolveVecForTarget(BlockTarget otherBlockTarget) {
        return switch (otherBlockTarget.kind()) {
            case OBSIDIAN, DIG -> Vec3d.ofCenter(otherBlockTarget.pos());
            case CRYSTAL -> Vec3d.ofBottomCenter(otherBlockTarget.pos().up()).add(0.0, 1.0, 0.0);
            case ATTACK -> otherBlockTarget.crystal() != null && otherBlockTarget.crystal().isAlive() ? otherBlockTarget.crystal().getEntityPos().add(0.0, 1.0, 0.0) : null;
        };
    }

    private boolean isValidList(List<PlayerEntity> playerList) {
        Vec3d otherVec = mc.player.getEyePos();
        if (this.blockTarget != null) {
            if (this.blockTarget.kind() == ObsidianMode.ATTACK && this.blockTarget.crystal() != null && this.blockTarget.crystal().isAlive()) {
                if (this.isValidVec(otherVec, this.blockTarget.crystal())) {
                    return true;
                }
            } else if (this.blockTarget.hit() != null && this.isValidVec(otherVec, this.blockTarget.hit().hitVec(), this.blockTarget.hit().neighbor())) {
                return true;
            }
        }
        List<PlayerEntity> otherPlayerList = this.buildItems(this.radiusTargets.get().floatValue() + 8.0F);
        CrystalAuraEntry crystalAuraEntry = CandidatesState.computeCrystalAuraEntry(playerList, otherVec, this.rangeVzryva.get().floatValue(), this.maxDamageSelf.get().floatValue(), this.minDamageVragu.get().floatValue(), this.calculate(), otherPlayerList);
        return crystalAuraEntry != null && this.isValidVec(otherVec, crystalAuraEntry.crystal());
    }

    private boolean isPlayerListValid(List<PlayerEntity> playerList, Vec3d otherVec) {
        for (PlayerEntity otherPlayer : playerList) {
            BlockPos pos = CandidatesState.scanPlayer(otherPlayer);
            if (pos != null
                && !this.map.containsKey(pos)
                && !(CandidatesState.measureVec(otherVec, pos) > Math.pow(PendingPredictionState.measure(this.rangeUstanovki.get().floatValue()), 2.0))
                && PendingPredictionState.pickNeighborEntry(pos, otherVec, this.rangeUstanovki.get().floatValue()) != null) {
                if (pos.equals(this.blockPos) && otherPlayer.getUuid().equals(this.currentUuid)) {
                    if (this.scanVec(otherVec, playerList, List.of())) {
                        return true;
                    }
                } else {
                    this.scanPos(pos, otherPlayer.getUuid());
                    if (this.blockTarget != null) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Compat for AnchorAura: whether a rotation/action target is currently held. */
    public boolean hasRotationTarget() {
        return this.enable && this.blockTarget != null;
    }

    /** Legacy hook from ClientPlayerEntityMixin (actions now run on EventMotion, as in source). */
    public static void onPreMotion() {
    }

    private record BlockTarget(ObsidianMode kind, BlockPos pos, NeighborEntry hit, EndCrystalEntity crystal, int tick, BlockPos planBase) {
    }

    private enum ObsidianMode {
        OBSIDIAN,
        CRYSTAL,
        ATTACK,
        DIG;
    }

}
