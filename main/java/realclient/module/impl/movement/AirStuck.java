package realclient.module.impl.movement;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Items;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.TeleportConfirmC2SPacket;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.ClientTickEndC2SPacket;
import net.minecraft.network.packet.c2s.play.HandSwingC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInputC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventPacketPostSend;
import realclient.event.impl.EventUpdate;
import realclient.event.player.EventInput;
import realclient.event.player.EventMotion;
import realclient.event.player.EventPreMotion;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.combat.CrystalAura;
import realclient.module.impl.movement.guimove.InventoryPacketHolder;
import realclient.utils.swap.InventoryUtils;

/**
 * Dimasik AirStuck port: freezes the local player model in air on ReallyWorld —
 * movement/action packets are queued in AirStuckState and replayed with correct
 * rotations when an action packet is due. Modes Обычный/ReallyWorld/RwTest.
 * Compat API kept: onMove/interceptOutgoing/isFrozen/frozenPosition/auraDistance.
 */
@IModule(name = "AirStuck", description = "Freezes the player model in the air", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public class AirStuck extends Module {

    /** AirStuckState port: queued packets with the yaw/pitch they were captured at. */
    static final class AirStuckQueue {
        private record Rotation(Packet<?> packet, float yaw, float pitch) {
        }

        record Angles(float yaw, float pitch) {
        }

        private static final List<Rotation> ROTATION_LIST = new ArrayList<>();
        private static Object obj;
        private static Object object;
        private static Object currentObject;
        private static int count = -1;

        static boolean isValidPacket(Packet<?> packet) {
            if (packet instanceof PlayerActionC2SPacket actionPacket) {
                return actionPacket.getAction() == PlayerActionC2SPacket.Action.START_DESTROY_BLOCK
                    || actionPacket.getAction() == PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK;
            } else {
                return packet instanceof PlayerInteractEntityC2SPacket || packet instanceof PlayerInteractBlockC2SPacket;
            }
        }

        private static boolean isPacketValid(Packet<?> packet) {
            return isValidPacket(packet)
                || packet instanceof PlayerActionC2SPacket actionPacket
                    && (actionPacket.getAction() == PlayerActionC2SPacket.Action.DROP_ITEM
                        || actionPacket.getAction() == PlayerActionC2SPacket.Action.DROP_ALL_ITEMS);
        }

        private static void update(Object otherObj, Object nextObj, Object prevObj, int index) {
            if (obj != otherObj || object != nextObj || currentObject != prevObj || index < count) {
                clear();
            }
            obj = otherObj;
            object = nextObj;
            currentObject = prevObj;
            count = index;
        }

        static synchronized Angles computeAngles() {
            for (Rotation rotation : ROTATION_LIST) {
                if (isPacketValid(rotation.packet)) {
                    return new Angles(rotation.yaw, rotation.pitch);
                }
            }
            return null;
        }

        static synchronized boolean isValid() {
            return !ROTATION_LIST.isEmpty();
        }

        static synchronized boolean matchesPacket(Object otherObj, Object nextObj, Object prevObj, int index, Packet<?> packet, float value, float delta) {
            update(otherObj, nextObj, prevObj, index);
            if (ROTATION_LIST.size() >= 128) {
                return false;
            }
            ROTATION_LIST.add(new Rotation(packet, value, delta));
            return true;
        }

        static synchronized List<Packet<?>> clearPacketList(Object otherObj, Object nextObj, Object prevObj, int index, float value, float delta, boolean flag, boolean active) {
            update(otherObj, nextObj, prevObj, index);
            ArrayList<Packet<?>> list = new ArrayList<>();
            int size = 0;
            for (Rotation rotation : ROTATION_LIST) {
                if (isPacketValid(rotation.packet)
                    && (!Float.isFinite(value) || !Float.isFinite(delta)
                        || Math.abs(MathHelper.wrapDegrees(rotation.yaw - value)) > 0.001F
                        || Math.abs(rotation.pitch - delta) > 0.001F)) {
                    break;
                }
                list.add(rotation.packet);
                size++;
            }
            ROTATION_LIST.subList(0, size).clear();
            return list;
        }

        static synchronized List<Packet<?>> resolveItems(Object otherObj, Object nextObj, Object prevObj, int index, float value, float delta, boolean flag, boolean active, BooleanSupplier booleanSupplier) {
            update(otherObj, nextObj, prevObj, index);
            ArrayList<Packet<?>> list = new ArrayList<>();
            for (Rotation rotation : ROTATION_LIST) {
                boolean valid = rotation.packet instanceof PlayerActionC2SPacket actionPacket
                    && (actionPacket.getAction() == PlayerActionC2SPacket.Action.DROP_ITEM
                        || actionPacket.getAction() == PlayerActionC2SPacket.Action.DROP_ALL_ITEMS);
                boolean ready = (isValidPacket(rotation.packet) || valid) && booleanSupplier.getAsBoolean();
                if (ready
                    && (!Float.isFinite(value) || !Float.isFinite(delta)
                        || Math.abs(MathHelper.wrapDegrees(rotation.yaw - value)) > 0.001F
                        || Math.abs(rotation.pitch - delta) > 0.001F)) {
                    list.add(new PlayerMoveC2SPacket.LookAndOnGround(rotation.yaw, rotation.pitch, flag, active));
                    value = rotation.yaw;
                    delta = rotation.pitch;
                }
                list.add(rotation.packet);
            }
            ROTATION_LIST.clear();
            return list;
        }

        static synchronized void clear() {
            ROTATION_LIST.clear();
            currentObject = null;
            object = null;
            obj = null;
            count = -1;
        }
    }

    private static final String TEXT = "Chestplate Swap";
    private static final int OO_ = Integer.MIN_VALUE;
    private static final float VALUE = 0.001F;
    private static final int COUNT = Integer.MIN_VALUE;

    private static AirStuck instance;

    private final ModeSetting mode = new ModeSetting("Mode", "Normal", "Normal", "ReallyWorld", "RwTest");
    private final BooleanSetting testFood = new BooleanSetting("Test Food", false)
            .hidden(() -> mode.is("ReallyWorld"));
    private final BooleanSetting air360 = new BooleanSetting("360 AirStuck", false);
    private final BooleanSetting currentBooleanSetting;
    private final BooleanSetting lastBooleanSetting;
    private final SliderSetting currentSliderSetting;
    private Vec3d vec;
    private ClientPlayerEntity player;
    private ClientPlayerEntity localPlayer;
    private Object obj;
    private Object object;
    private Vec3d vec3;
    private Vec3d currentVec3;
    private boolean enabled;
    private boolean running;
    private boolean ready;
    private float value;
    private float amount;
    private int count;
    private Packet<?> packet;
    private int total;
    private int limit;
    private boolean visible;
    private boolean dirty;
    private boolean locked;
    private int ticks;
    private boolean pending;
    private boolean initialized;
    private boolean valid;
    private boolean enabledCurrent;
    private boolean enabledLast;
    private int delay;
    private boolean paused;
    private boolean muted;

    public AirStuck() {
        instance = this;
        this.currentBooleanSetting = new BooleanSetting(TEXT, false);
        this.lastBooleanSetting = new BooleanSetting("Extra Distance", false);
        this.currentSliderSetting = new SliderSetting("Distance", 6.0, 1.0, 6.0, 0.1)
                .hidden(() -> !lastBooleanSetting.get());
        this.vec = Vec3d.ZERO;
        this.total = -1;
        this.limit = -1;
        this.ticks = OO_;
        this.addSettings(mode, air360, testFood, currentBooleanSetting, lastBooleanSetting, currentSliderSetting);
    }

    public static AirStuck getInstance() {
        return instance;
    }

    public boolean canRun() {
        return (this.enable || this.paused) && this.shouldApply() && !this.initialized && this.isReady();
    }

    private boolean shouldApply() {
        return this.mode.is("ReallyWorld") || this.mode.is("RwTest") || this.mode.is("Normal");
    }

    /** Normal mode: soft lag — packets accumulate, player can move/use freely,
     *  server rubber-bands back on disable. No input zeroing / position pinning. */
    private boolean isSoftLag() {
        return this.mode.is("Normal");
    }

    private void sendPacket(Packet<?> otherPacket) {
        Packet<?> nextPacket = this.packet;
        this.packet = otherPacket;
        try {
            if (mc.getNetworkHandler() != null) {
                mc.getNetworkHandler().sendPacket(otherPacket);
            }
            if (otherPacket instanceof ClientTickEndC2SPacket) {
                this.running = false;
                this.ready = true;
            }
        } finally {
            this.packet = nextPacket;
        }
    }

    private void prepare() {
        if (this.isReady()) {
            List<Packet<?>> list = AirStuckQueue.resolveItems(
                mc.player, mc.world, mc.getNetworkHandler(), mc.player.age,
                this.value, this.amount, this.enabled, mc.player.horizontalCollision,
                () -> instance != null && instance.enable);
            for (Packet<?> otherPacket : list) {
                this.sendPacket(otherPacket);
            }
            if (!list.isEmpty()) {
                this.sendPacket(new ClientTickEndC2SPacket());
            }
            Vec3d otherVec = this.currentVec3 == null ? this.vec3 : this.currentVec3;
            mc.player.setPosition(otherVec.x, otherVec.y, otherVec.z);
            mc.player.setVelocity(this.vec);
            // Recompute onGround from the world instead of the frozen flag: a stuck
            // `enabled` (ground state captured at freeze start) left the player
            // permanently "on ground" mid-air, which broke item pickup entirely
            // (drops still worked). Fall distance must also reset with the velocity.
            mc.player.setOnGround(!mc.world.isSpaceEmpty(mc.player, mc.player.getBoundingBox().offset(0.0, -0.05, 0.0)));
            mc.player.fallDistance = 0.0F;
            this.sendPacket(new PlayerInputC2SPacket(mc.player.input.playerInput));
            boolean flag = sprintingState();
            if (flag != mc.player.isSprinting()) {
                this.sendPacket(new ClientCommandC2SPacket(mc.player, mc.player.isSprinting()
                        ? ClientCommandC2SPacket.Mode.START_SPRINTING : ClientCommandC2SPacket.Mode.STOP_SPRINTING));
            }
        }
        if (this.count > 0) {
            dispatchChat("Серверных откатов " + this.count);
        }
        this.vec3 = this.currentVec3 = null;
        this.localPlayer = null;
        this.obj = this.object = null;
        this.packet = null;
        this.muted = false;
        AirStuckQueue.clear();
        this.running = this.ready = false;
    }

    private void dispatchChat(String text) {
        if (mc.player != null) {
            mc.player.sendMessage(net.minecraft.text.Text.literal(text), false);
        }
    }

    private boolean sprintingState() {
        return mc.player != null && mc.player.isSprinting();
    }

    private void clear() {
        this.vec3 = this.currentVec3 = null;
        this.localPlayer = null;
        this.obj = this.object = null;
        this.count = 0;
        this.packet = null;
        this.muted = false;
        AirStuckQueue.clear();
        this.running = this.ready = false;
        if (mc.player != null && mc.world != null && mc.getNetworkHandler() != null) {
            this.localPlayer = mc.player;
            this.obj = mc.world;
            this.object = mc.getNetworkHandler();
            this.vec3 = mc.player.getEntityPos();
            this.vec = mc.player.getVelocity();
            this.enabled = mc.player.isOnGround();
            this.value = mc.player.getYaw();
            this.amount = mc.player.getPitch();
            this.sendPacket(new PlayerInputC2SPacket(net.minecraft.util.PlayerInput.DEFAULT));
            if (sprintingState()) {
                this.sendPacket(new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.STOP_SPRINTING));
            }
        }
    }

    private boolean isValidProtocol() {
        return true;
    }

    private org.joml.Vector2f findVector2f() {
        CrystalAura crystalAura = realclient.RealClient.get == null || realclient.RealClient.get.manager == null
                ? null : realclient.RealClient.get.manager.get(CrystalAura.class);
        if (crystalAura != null && crystalAura.enable) {
            return new org.joml.Vector2f(mc.player.getYaw(), mc.player.getPitch());
        }
        return null;
    }

    @EventInit
    public void onTick(EventUpdate event) {
        this.ready = false;
        if (this.initialized && (!this.isReady() || !this.mode.is("RwTest") || !mc.player.isAlive())) {
            if (this.isReady() && mc.player.isAlive()) {
                this.update(false, mc.player.getYaw(), mc.player.getPitch());
            } else {
                this.handle();
            }
            if (this.initialized && !this.mode.is("RwTest")) {
                this.handle();
            }
        }
        if (this.locked != this.shouldApply()) {
            if (this.locked) {
                this.tickPending();
                this.prepare();
            }
            this.locked = this.shouldApply();
            if (this.locked) {
                this.clear();
            } else {
                this.vec = mc.player == null ? Vec3d.ZERO : mc.player.getVelocity();
            }
        }
        if (this.shouldApply()) {
            if (!this.isReady()) {
                if (this.localPlayer != null && this.localPlayer != mc.player) {
                    this.ticks = Integer.MIN_VALUE;
                }
                if (mc.player != null && mc.player.age <= this.ticks) {
                    return;
                }
                this.ticks = Integer.MIN_VALUE;
                this.apply();
                this.clear();
                this.tickPending();
            }
            if (!this.isReady() || !mc.player.isAlive()) {
                return;
            }
            if (!this.initialized && this.isSoftLag()) {
                if (this.vec3 == null) {
                    this.vec3 = mc.player.getEntityPos();
                    this.vec = mc.player.getVelocity();
                    this.enabled = mc.player.isOnGround();
                    this.value = mc.player.getYaw();
                    this.amount = mc.player.getPitch();
                }
            } else if (!this.initialized) {
                this.dispatch();
            }
            if (this.currentBooleanSetting.get() && this.total < 0 && !this.visible && !this.dirty
                    && mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) {
                this.total = findElytraSlot();
            }
        }
        this.select();
    }

    private void tickPending() {
        this.pending = false;
    }

    private void handle() {
        this.initialized = false;
        this.valid = false;
        this.enabledCurrent = this.enabledLast = false;
        AirStuckQueue.clear();
        this.tickPending();
    }

    private void rebuild() {
        this.visible = false;
        this.total = -1;
    }

    private void apply() {
        this.rebuild();
        this.limit = -1;
        if (!this.enable) {
            this.player = null;
        }
    }

    private void select() {
        if (this.total >= 0 || this.visible || this.dirty) {
            if (mc.player == null || mc.player != this.player || mc.world == null || mc.interactionManager == null || !mc.player.isAlive()) {
                this.apply();
            } else if (!this.dirty && !this.currentBooleanSetting.get()) {
                this.rebuild();
            } else if (mc.currentScreen == null && mc.player.currentScreenHandler == mc.player.playerScreenHandler) {
                if (!this.visible) {
                    if (this.dirty) {
                        if (mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA) || this.calculate() < 0) {
                            this.apply();
                            return;
                        }
                    } else {
                        if (!mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) {
                            this.rebuild();
                            return;
                        }
                        this.total = findElytraSlot();
                        if (this.total < 0) {
                            return;
                        }
                    }
                }
                this.reconcile();
                if (this.dirty) {
                    this.apply();
                }
            } else {
                if (this.visible) {
                    this.rebuild();
                }
            }
        }
    }

    @Override
    public void onEnable() {
        this.handle();
        this.ticks = COUNT;
        this.tickPending();
        this.rebuild();
        this.player = mc.player;
        this.vec = mc.player == null ? Vec3d.ZERO : mc.player.getVelocity();
        this.locked = this.shouldApply();
        if (this.locked) {
            this.clear();
        }
        if (this.currentBooleanSetting.get() && mc.player != null && mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) {
            this.total = findElytraSlot();
            this.select();
        }
        super.onEnable();
    }

    @Override
    public void onDisable() {
        if (this.initialized && this.isReady()) {
            this.update(false, mc.player.getYaw(), mc.player.getPitch());
        }
        this.handle();
        this.ticks = Integer.MIN_VALUE;
        this.tickPending();
        this.rebuild();
        if (this.locked) {
            this.prepare();
        } else if (mc.player != null && mc.player == this.player) {
            mc.player.setVelocity(this.vec);
        }
        this.locked = false;
        this.vec = Vec3d.ZERO;
        if (this.limit >= 0 && mc.player != null && mc.player == this.player) {
            this.dirty = true;
            this.select();
        } else {
            this.apply();
        }
        super.onDisable();
    }

    private void update(boolean flag, float delta, float alpha) {
        if (this.initialized && this.isReady() && !this.muted) {
            double scale = this.vec3.y;
            if (!this.enabledCurrent) {
                AirStuckQueue.Angles angles = AirStuckQueue.computeAngles();
                if (angles != null) {
                    delta = angles.yaw();
                    alpha = angles.pitch();
                }
                this.sendPacket(new PlayerMoveC2SPacket.Full(
                        mc.player.getX(), mc.player.getY(), mc.player.getZ(), delta, alpha, mc.player.isOnGround(), mc.player.horizontalCollision));
                this.enabledCurrent = true;
            }
            List<Packet<?>> list = AirStuckQueue.clearPacketList(
                mc.player, mc.world, mc.getNetworkHandler(), mc.player.age,
                Float.NaN, Float.NaN, mc.player.isOnGround(), mc.player.horizontalCollision);
            for (Packet<?> otherPacket : list) {
                this.sendPacket(otherPacket);
            }
            this.sendPacket(new ClientTickEndC2SPacket());
            if (AirStuckQueue.isValid()) {
                this.valid = this.enabledCurrent = false;
                this.delay = mc.player.age;
            } else {
                this.initialized = false;
                this.valid = false;
                this.enabledCurrent = this.enabledLast = false;
                // Freeze just ended (queue drained): restore the pre-freeze velocity
                // and a world-derived onGround instead of staying at Vec3d.ZERO with
                // the frozen ground flag — that left pickup dead until relog/ground.
                Vec3d savedVec = this.vec;
                Vec3d savedPos = this.vec3;
                this.clear();
                // dispatch() zeroes velocity + pins position (freeze visual); it must
                // run BEFORE restoring velocity/onGround, not after.
                this.dispatch();
                if (mc.player != null) {
                    if (savedPos != null) {
                        mc.player.setPosition(savedPos.x, savedPos.y, savedPos.z);
                    }
                    mc.player.setVelocity(savedVec);
                    mc.player.setOnGround(mc.world != null
                            && !mc.world.isSpaceEmpty(mc.player, mc.player.getBoundingBox().offset(0.0, -0.05, 0.0)));
                    mc.player.fallDistance = 0.0F;
                }
                this.tickPending();
            }
        }
    }

    @EventInit
    public void onMotionEvent(EventMotion motionEvent) {
        if (this.initialized) {
            AirStuckQueue.Angles angles = AirStuckQueue.computeAngles();
            if (angles != null) {
                motionEvent.setYaw(angles.yaw());
                motionEvent.setPitch(angles.pitch());
            }
        }
    }

    @EventInit
    public void onPreMotion(EventPreMotion event) {
        if (!this.initialized && this.canRun() && !this.muted) {
            List<Packet<?>> list = AirStuckQueue.resolveItems(
                mc.player, mc.world, mc.getNetworkHandler(), mc.player.age,
                this.value, this.amount, this.enabled, mc.player.horizontalCollision,
                () -> instance != null && instance.enable);
            boolean flag = mc.player.isUsingItem();
            if (!list.isEmpty() || flag) {
                for (Packet<?> otherPacket : list) {
                    this.sendPacket(otherPacket);
                    if (otherPacket instanceof PlayerMoveC2SPacket playerPacket) {
                        this.value = playerPacket.getYaw(this.value);
                        this.amount = playerPacket.getPitch(this.amount);
                    }
                }
                if (flag) {
                    this.sendPacket(new PlayerMoveC2SPacket.OnGroundOnly(this.enabled, mc.player.horizontalCollision));
                }
                this.sendPacket(new ClientTickEndC2SPacket());
            }
        }
    }

    @EventInit
    public void onInput(EventInput event) {
        if (this.isSoftLag() && this.enable) {
            return;
        }
        if (this.initialized && this.isReady()) {
            if (!this.muted && !this.valid) {
                this.valid = true;
            } else {
                event.setForward(0.0F);
                event.setStrafe(0.0F);
                event.setJump(false);
            }
        } else {
            if (this.shouldApply() && !this.initialized && this.isReady()) {
                event.setForward(0.0F);
                event.setStrafe(0.0F);
                event.setJump(false);
                this.dispatch();
            }
        }
    }

    private boolean isPacketListValid(Packet<?> otherPacket) {
        boolean flag = otherPacket instanceof PlayerInteractEntityC2SPacket
            || otherPacket instanceof PlayerInteractItemC2SPacket
            || otherPacket instanceof PlayerInteractBlockC2SPacket
            || otherPacket instanceof PlayerActionC2SPacket
            || otherPacket instanceof HandSwingC2SPacket
            || otherPacket instanceof UpdateSelectedSlotC2SPacket
            || otherPacket instanceof net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
        if (!flag) {
            return false;
        }
        org.joml.Vector2f otherVec = otherPacket instanceof PlayerInteractEntityC2SPacket
                ? resolveVector2f() : new org.joml.Vector2f(mc.player.getYaw(), mc.player.getPitch());
        org.joml.Vector2f nextVec = this.findVector2f();
        if (nextVec != null && (otherPacket instanceof PlayerInteractEntityC2SPacket || otherPacket instanceof PlayerInteractBlockC2SPacket)) {
            otherVec = nextVec;
        }
        if (!AirStuckQueue.matchesPacket(mc.player, mc.world, mc.getNetworkHandler(), mc.player.age, otherPacket, otherVec.x, otherVec.y)) {
            this.update(false, mc.player.getYaw(), mc.player.getPitch());
            return false;
        } else {
            return true;
        }
    }

    private org.joml.Vector2f resolveVector2f() {
        realclient.module.impl.combat.aura.AttackAura aura = realclient.module.impl.combat.aura.AttackAura.getInstance();
        return aura != null && aura.enable && aura.getTarget() != null
            ? new org.joml.Vector2f(mc.player.getYaw(), mc.player.getPitch())
            : new org.joml.Vector2f(mc.player.getYaw(), mc.player.getPitch());
    }

    public boolean sync() {
        if (!this.paused) {
            this.mode.set("ReallyWorld");
            this.paused = true;
            this.onEnable();
            return true;
        }
        return false;
    }

    public void flush() {
        if (this.paused) {
            this.onDisable();
            this.paused = false;
        }
    }

    public boolean isVisible() {
        return this.enable && this.lastBooleanSetting.get();
    }

    /** Compat: extra attack distance while frozen-extra is on (used by AttackAura). */
    public static float auraDistance() {
        AirStuck stuck = instance;
        return stuck != null && stuck.enable && stuck.lastBooleanSetting.get() ? stuck.currentSliderSetting.get().floatValue() : 0.0F;
    }

    public boolean usesExtraAttackDistance() {
        return this.enable && this.lastBooleanSetting.get();
    }

    public float extraAttackDistance() {
        return auraDistance();
    }

    /** Compat: freeze state queries used by StrikeManager/mixins. */
    public boolean isFrozen() {
        return this.enable && this.initialized && this.isReady();
    }

    public boolean isFreezing() {
        return this.enable && this.initialized;
    }

    public Vec3d frozenPosition() {
        return this.vec3;
    }

    public Vec3d frozenCameraPosition() {
        return this.vec3;
    }

    public boolean shouldSuppressVanillaPosition() {
        return isFrozen();
    }

    public boolean isPausingSwap() {
        return this.paused;
    }

    public Vec3d onMove(ClientPlayerEntity player, Vec3d velocity) {
        return velocity;
    }

    public boolean interceptOutgoing(Packet<?> packet) {
        boolean result = matchesPacket(packet);
        return !result;
    }

    private boolean isReady() {
        return this.vec3 != null && mc.player == this.localPlayer && mc.world == this.obj && mc.getNetworkHandler() == this.object;
    }

    private void advance() {
        this.initialized = true;
        this.valid = false;
        this.enabledCurrent = this.enabledLast = false;
        this.delay = mc.player.age;
        this.pending = true;
        // Same pickup fix as in prepare(): restore real position/velocity/onGround.
        if (this.vec3 != null) {
            mc.player.setPosition(this.vec3.x, this.vec3.y, this.vec3.z);
        }
        mc.player.setVelocity(this.vec);
        mc.player.setOnGround(!mc.world.isSpaceEmpty(mc.player, mc.player.getBoundingBox().offset(0.0, -0.05, 0.0)));
        mc.player.fallDistance = 0.0F;
        this.sendPacket(new PlayerInputC2SPacket(mc.player.input.playerInput));
    }

    private void dispatch() {
        if (this.isReady()) {
            mc.player.setVelocity(Vec3d.ZERO);
            mc.player.setPosition(this.vec3.x, this.vec3.y, this.vec3.z);
        }
    }

    private int calculate() {
        return this.limit >= 0 && mc.player.playerScreenHandler.getSlot(this.limit).getStack().isOf(Items.ELYTRA)
            ? this.limit
            : findElytraSlot();
    }

    private int findElytraSlot() {
        for (int i = 0; i < 36; i++) {
            if (mc.player.getInventory().getStack(i).isOf(Items.ELYTRA)) {
                return i;
            }
        }
        return -1;
    }

    private void reconcile() {
        this.total = -1;
        boolean flag = mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA);
        if (this.dirty != flag) {
            int index = this.dirty ? this.calculate() : findElytraSlot();
            if (index >= 0) {
                if (index >= 0 && index < 9) {
                    InventoryUtils.click(index, 6, net.minecraft.screen.slot.SlotActionType.SWAP);
                } else {
                    InventoryUtils.click(index, 8, net.minecraft.screen.slot.SlotActionType.SWAP);
                    InventoryUtils.click(6, 8, net.minecraft.screen.slot.SlotActionType.SWAP);
                    InventoryUtils.click(index, 8, net.minecraft.screen.slot.SlotActionType.SWAP);
                }
                if (!this.dirty) {
                    this.limit = index;
                }
            }
        }
    }

    @EventInit
    public void onPacketSend(EventPacket event) {
        if (!event.isSend()) {
            return;
        }
        Packet<?> otherPacket = event.getPacket();
        if (otherPacket == this.packet) {
            return;
        }
        if (this.initialized) {
            if (!this.isReady()) {
                event.cancel();
                return;
            }
            if (otherPacket instanceof ClientTickEndC2SPacket) {
                return;
            }
            if (otherPacket instanceof PlayerMoveC2SPacket playerPacket) {
                if (this.enabledLast) {
                    this.enabledLast = false;
                    event.cancel();
                } else if (this.valid && !this.enabledCurrent && !this.muted) {
                    AirStuckQueue.Angles angles = AirStuckQueue.computeAngles();
                    float delta = angles == null ? playerPacket.getYaw(mc.player.getYaw()) : angles.yaw();
                    float alpha = angles == null ? playerPacket.getPitch(mc.player.getPitch()) : angles.pitch();
                    this.enabledCurrent = true;
                    this.sendPacket(new PlayerMoveC2SPacket.Full(
                            playerPacket.getX(mc.player.getX()),
                            playerPacket.getY(mc.player.getY()),
                            playerPacket.getZ(mc.player.getZ()),
                            delta, alpha, playerPacket.isOnGround(), mc.player.horizontalCollision));
                    event.cancel();
                }
            } else {
                if (!this.isPacketListValid(otherPacket)) {
                    event.cancel();
                }
            }
        } else {
            if (this.isSoftLag() && this.enable && this.isReady()) {
                if (otherPacket instanceof PlayerMoveC2SPacket
                        || otherPacket instanceof PlayerInputC2SPacket
                        || otherPacket instanceof ClientCommandC2SPacket
                        || otherPacket instanceof ClientTickEndC2SPacket) {
                    // Soft lag: let movement packets go (client walks freely);
                    // the server position diverges and rubber-bands on disable.
                    return;
                }
                if (isValidActionPacket(otherPacket)) {
                    org.joml.Vector2f v = new org.joml.Vector2f(mc.player.getYaw(), mc.player.getPitch());
                    AirStuckQueue.matchesPacket(mc.player, mc.world, mc.getNetworkHandler(),
                            mc.player.age, otherPacket, v.x, v.y);
                    event.cancel();
                }
                return;
            }
            if (!this.canRun() || otherPacket == this.packet) {
                return;
            }
            if (this.mode.is("RwTest") && isValidActionPacket(otherPacket)) {
                this.advance();
                if (!this.isPacketListValid(otherPacket)) {
                    event.cancel();
                }
                return;
            }
            if (isValidActionPacket(otherPacket)) {
                this.ticks = mc.player.age;
                this.prepare();
                event.cancel();
            } else {
                if (otherPacket instanceof PlayerMoveC2SPacket && this.muted) {
                    this.muted = false;
                    event.cancel();
                    return;
                }
                if (!(otherPacket instanceof PlayerInteractEntityC2SPacket)
                    && !(otherPacket instanceof PlayerInteractItemC2SPacket)
                    && !(otherPacket instanceof PlayerInteractBlockC2SPacket)
                    && !(otherPacket instanceof HandSwingC2SPacket)
                    && !(otherPacket instanceof UpdateSelectedSlotC2SPacket)
                    && !(otherPacket instanceof PlayerActionC2SPacket)) {
                    if (otherPacket instanceof PlayerMoveC2SPacket
                        || otherPacket instanceof PlayerInputC2SPacket
                        || otherPacket instanceof ClientCommandC2SPacket
                        || otherPacket instanceof ClientTickEndC2SPacket) {
                        return;
                    }
                    event.cancel();
                    return;
                }
                org.joml.Vector2f otherVec = otherPacket instanceof PlayerInteractEntityC2SPacket
                        ? this.resolveVector2f() : new org.joml.Vector2f(mc.player.getYaw(), mc.player.getPitch());
                org.joml.Vector2f nextVec = this.findVector2f();
                if (nextVec != null && (otherPacket instanceof PlayerInteractEntityC2SPacket || otherPacket instanceof PlayerInteractBlockC2SPacket)) {
                    otherVec = nextVec;
                }
                if (!AirStuckQueue.matchesPacket(mc.player, mc.world, mc.getNetworkHandler(), mc.player.age, otherPacket, otherVec.x, otherVec.y)) {
                    event.cancel();
                }
            }
        }
    }

    @EventInit
    public void onPacketPostSend(EventPacketPostSend event) {
        if (this.canRun() || this.initialized && this.isReady()) {
            // trace hook: no-op in port
        }
        if (this.initialized && event.getPacket() instanceof TeleportConfirmC2SPacket) {
            this.muted = false;
        } else {
            if (this.canRun() && event.getPacket() instanceof TeleportConfirmC2SPacket) {
                mc.execute(this::dispatch);
            }
        }
    }

    private static boolean isValidActionPacket(Packet<?> otherPacket) {
        return otherPacket instanceof PlayerActionC2SPacket actionPacket
            ? actionPacket.getAction() == PlayerActionC2SPacket.Action.DROP_ITEM
                || actionPacket.getAction() == PlayerActionC2SPacket.Action.DROP_ALL_ITEMS
            : otherPacket instanceof PlayerInteractEntityC2SPacket
                || otherPacket instanceof PlayerInteractItemC2SPacket
                || otherPacket instanceof PlayerInteractBlockC2SPacket;
    }

    public boolean matchesPacket(Packet<?> otherPacket) {
        if (otherPacket == this.packet) {
            return false;
        }
        if (this.initialized) {
            if (!this.isReady()) {
                return false;
            }
            if (otherPacket instanceof ClientTickEndC2SPacket) {
                return true;
            }
            if (otherPacket instanceof PlayerMoveC2SPacket playerPacket) {
                if (this.enabledLast) {
                    this.enabledLast = false;
                    return false;
                } else if (this.valid && !this.enabledCurrent && !this.muted) {
                    AirStuckQueue.Angles angles = AirStuckQueue.computeAngles();
                    float delta = angles == null ? playerPacket.getYaw(mc.player.getYaw()) : angles.yaw();
                    float alpha = angles == null ? playerPacket.getPitch(mc.player.getPitch()) : angles.pitch();
                    this.enabledCurrent = true;
                    this.sendPacket(new PlayerMoveC2SPacket.Full(
                            playerPacket.getX(mc.player.getX()),
                            playerPacket.getY(mc.player.getY()),
                            playerPacket.getZ(mc.player.getZ()),
                            delta, alpha, playerPacket.isOnGround(), mc.player.horizontalCollision));
                    return false;
                } else {
                    return true;
                }
            } else {
                return this.isPacketListValid(otherPacket);
            }
        } else {
            if (!this.canRun() || otherPacket == this.packet) {
                return false;
            }
            if (this.mode.is("RwTest") && isValidActionPacket(otherPacket)) {
                this.advance();
                return this.isPacketListValid(otherPacket);
            }
            if (isValidActionPacket(otherPacket)) {
                this.ticks = mc.player.age;
                this.prepare();
                return false;
            } else {
                if (otherPacket instanceof PlayerMoveC2SPacket && this.muted) {
                    this.muted = false;
                    return false;
                }
                if (!(otherPacket instanceof PlayerInteractEntityC2SPacket)
                    && !(otherPacket instanceof PlayerInteractItemC2SPacket)
                    && !(otherPacket instanceof PlayerInteractBlockC2SPacket)
                    && !(otherPacket instanceof HandSwingC2SPacket)
                    && !(otherPacket instanceof UpdateSelectedSlotC2SPacket)
                    && !(otherPacket instanceof PlayerActionC2SPacket)) {
                    return otherPacket instanceof PlayerMoveC2SPacket
                        || otherPacket instanceof PlayerInputC2SPacket
                        || otherPacket instanceof ClientCommandC2SPacket
                        || otherPacket instanceof ClientTickEndC2SPacket;
                }
                org.joml.Vector2f otherVec = otherPacket instanceof PlayerInteractEntityC2SPacket
                        ? this.resolveVector2f() : new org.joml.Vector2f(mc.player.getYaw(), mc.player.getPitch());
                org.joml.Vector2f nextVec = this.findVector2f();
                if (nextVec != null && (otherPacket instanceof PlayerInteractEntityC2SPacket || otherPacket instanceof PlayerInteractBlockC2SPacket)) {
                    otherVec = nextVec;
                }
                return AirStuckQueue.matchesPacket(mc.player, mc.world, mc.getNetworkHandler(), mc.player.age, otherPacket, otherVec.x, otherVec.y);
            }
        }
    }

    public Boolean handleValue(boolean flag) {
        if (!this.mode.is("RwTest")
            || !this.canRun()
            || this.muted
            || mc.interactionManager == null
            || !mc.player.isAlive()
            || mc.player.currentScreenHandler != mc.player.playerScreenHandler
            || !mc.player.currentScreenHandler.getCursorStack().isEmpty()) {
            return null;
        }
        if (mc.player.getMainHandStack().isEmpty()) {
            return false;
        }
        int index = mc.player.getInventory().getSelectedSlot();
        boolean active = true;
        if (active) {
            this.advance();
            mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, 36 + index, flag ? 1 : 0, SlotActionType.THROW, mc.player);
            return true;
        }
        mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, 36 + index, flag ? 1 : 0, SlotActionType.THROW, mc.player);
        return true;
    }

    public void clearPositionMoveRotation(Vec3d position, Vec3d deltaMovement, java.util.Set<net.minecraft.network.packet.s2c.play.PositionFlag> flags) {
        // Caller passes the absolute corrected position (Mojang PositionMoveRotation.calculateAbsolute equivalent).
        if (this.canRun() || this.initialized && this.isReady()) {
            Vec3d otherPos = position;
            this.currentVec3 = otherPos;
            this.vec3 = this.currentVec3;
            this.vec = deltaMovement;
            this.count++;
            this.muted = true;
            if (this.initialized) {
                this.delay = mc.player.age;
                this.valid = false;
                this.enabledCurrent = false;
                this.enabledLast = true;
            } else {
                AirStuckQueue.clear();
            }
        }
    }
}
