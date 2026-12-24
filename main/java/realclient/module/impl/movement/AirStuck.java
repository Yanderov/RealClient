package realclient.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EntityPosition;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInputC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventChangeWorld;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventUpdate;
import realclient.event.player.EventPreMotion;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.utils.network.NetworkUtils;

/**
 * Skycore AirStuck port (gc + rt runtime): freezes the player model in the air.
 * With "Ловить момент" the freeze triggers at the jump peak when descent
 * starts; otherwise it freezes immediately once airborne. In ReallyWorld
 * (network) mode outgoing movement/input packets are intercepted while frozen
 * and silent empty-input / stop-sprint packets are sent instead; server
 * corrections are folded into the anchor and re-held. Optionally swaps the
 * elytra for a chestplate from the inventory at freeze time.
 */
@IModule(name = "AirStuck", description = "Замораживает модель игрока в воздухе", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public class AirStuck extends Module {

    public static final String NORMAL = "Обычный";
    public static final String REALLY_WORLD = "ReallyWorld";

    private static AirStuck instance;

    private final ModeSetting mode = new ModeSetting("Режим", NORMAL, NORMAL, REALLY_WORLD);
    private final BooleanSetting swapChestplate = new BooleanSetting("Свап нагрудника", false);
    private final BooleanSetting catchMoment = new BooleanSetting("Ловить момент", true);
    private final BooleanSetting extraDistance = new BooleanSetting("Доп. дистанция", false);
    private final SliderSetting attackDistance = new SliderSetting("Дистанция атаки", 3.0, 3.0, 6.0, 0.1)
            .hidden(() -> !extraDistance.get());

    private boolean frozen;
    private Vec3d anchor;
    private Vec3d storedMotion = Vec3d.ZERO;
    private Vec3d serverPosition;
    private float serverYaw;
    private float serverPitch;
    private float eyeHeight;
    private ClientPlayerEntity owner;
    private ClientWorld levelIdentity;
    private ClientPlayNetworkHandler connectionIdentity;
    private double peakY = Double.NEGATIVE_INFINITY;
    private boolean correctionPending;
    private boolean swapped;
    private int swappedScreenSlot = -1;

    public AirStuck() {
        instance = this;
        addSettings(mode, swapChestplate, catchMoment, extraDistance, attackDistance);
    }

    public static AirStuck getInstance() {
        return instance;
    }

    private boolean isNetworkMode() {
        return mode.is(REALLY_WORLD);
    }

    @Override
    public void onEnable() {
        clearState();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        restoreMotion(mc.player);
        clearState();
        super.onDisable();
    }

    private void clearState() {
        frozen = false;
        anchor = null;
        storedMotion = Vec3d.ZERO;
        serverPosition = null;
        owner = null;
        levelIdentity = null;
        connectionIdentity = null;
        peakY = Double.NEGATIVE_INFINITY;
        correctionPending = false;
        swapped = false;
        swappedScreenSlot = -1;
    }

    private boolean validFor(ClientPlayerEntity player) {
        if (anchor == null || player == null) return false;
        if (player != owner) return false;
        if (mc.world != levelIdentity) return false;
        return mc.getNetworkHandler() == connectionIdentity;
    }

    private boolean validToFreeze(ClientPlayerEntity player) {
        return player != null && player.isAlive()
                && !player.isOnGround()
                && !player.isGliding()
                && !player.isTouchingWater()
                && !player.getAbilities().flying;
    }

    private void rearm(ClientPlayerEntity player) {
        if (player != null && player.isOnGround()) {
            peakY = Double.NEGATIVE_INFINITY;
        }
    }

    private boolean reachedDescent(ClientPlayerEntity player) {
        if (player.getVelocity().y > 0.001) {
            peakY = Math.max(peakY, player.getY());
            return false;
        }
        return peakY != Double.NEGATIVE_INFINITY
                && player.getVelocity().y < 0.0
                && player.getY() <= peakY + 1.0E-9;
    }

    @EventInit
    public void onTick(EventUpdate event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null || mc.getNetworkHandler() == null) {
            if (frozen) {
                clearState();
            }
            return;
        }

        if (correctionPending) {
            correctionPending = false;
            restoreAfterServerCorrection(player);
        }

        if (!frozen) {
            if (!validToFreeze(player)) {
                rearm(player);
                return;
            }
            if (catchMoment.get() && !isNetworkMode()) {
                if (reachedDescent(player)) {
                    freeze(player);
                }
                return;
            }
            freeze(player);
            return;
        }

        if (!validFor(player)) {
            restoreMotion(player);
            clearState();
            return;
        }
        if (swapChestplate.get() && !swapped && wearingElytra(player)) {
            startChestSwap(player);
        }
        hold(player);
    }

    /** Skycore gc post-tick hook (bi event): re-hold the anchor right before movement packets. */
    @EventInit
    public void onPreMotion(EventPreMotion event) {
        if (!enable || mc.player == null || !frozen) return;
        hold(mc.player);
    }

    @EventInit
    public void onWorldChange(EventChangeWorld event) {
        clearState();
    }

    private void freeze(ClientPlayerEntity player) {
        owner = player;
        levelIdentity = mc.world;
        connectionIdentity = mc.getNetworkHandler();
        anchor = player.getEntityPos();
        eyeHeight = player.getStandingEyeHeight();
        storedMotion = player.getVelocity();
        serverPosition = null;
        serverYaw = player.getYaw();
        serverPitch = player.getPitch();
        frozen = true;

        if (isNetworkMode()) {
            NetworkUtils.sendSilentPacket(new PlayerInputC2SPacket(PlayerInput.DEFAULT));
            if (player.isSprinting()) {
                NetworkUtils.sendSilentPacket(
                        new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.STOP_SPRINTING));
            }
            hold(player);
        } else if (catchMoment.get()) {
            hold(player);
        }

        if (swapChestplate.get() && wearingElytra(player)) {
            startChestSwap(player);
        }
    }

    private void hold(ClientPlayerEntity player) {
        if (!frozen || anchor == null || player == null) return;
        player.setVelocity(Vec3d.ZERO);
        player.setPos(anchor.x, anchor.y, anchor.z);
        player.lastX = anchor.x;
        player.lastY = anchor.y;
        player.lastZ = anchor.z;
        player.fallDistance = 0.0;
    }

    private void restoreMotion(ClientPlayerEntity player) {
        if (!frozen || player == null) return;
        swapChestBack(player);
        player.setVelocity(storedMotion);
        PlayerInput input = player.input != null ? player.input.playerInput : PlayerInput.DEFAULT;
        NetworkUtils.sendSilentPacket(new PlayerInputC2SPacket(input));
        NetworkUtils.sendSilentPacket(new ClientCommandC2SPacket(player,
                player.isSprinting() ? ClientCommandC2SPacket.Mode.START_SPRINTING
                        : ClientCommandC2SPacket.Mode.STOP_SPRINTING));
    }

    /** Skycore rt.move(): frozen players do not move. */
    public Vec3d onMove(ClientPlayerEntity player, Vec3d velocity) {
        if (!frozen || !validFor(player)) return velocity;
        hold(player);
        return Vec3d.ZERO;
    }

    public boolean interceptOutgoing(Packet<?> packet) {
        if (!enable || !frozen || !isNetworkMode()) return false;
        if (mc.player == null || !validFor(mc.player)) return false;
        return packet instanceof PlayerMoveC2SPacket || packet instanceof PlayerInputC2SPacket;
    }

    public void beforeServerCorrection(PlayerPositionLookS2CPacket packet) {
        if (!frozen || mc.player == null) return;
        try {
            serverPosition = EntityPosition.apply(
                    EntityPosition.fromEntity(mc.player), packet.change(), packet.relatives()).position();
            anchor = serverPosition;
            correctionPending = true;
        } catch (Throwable ignored) {
        }
    }

    public void restoreAfterServerCorrection(ClientPlayerEntity player) {
        if (player != null && frozen) {
            hold(player);
        }
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (event.isSend()) {
            if (interceptOutgoing(event.getPacket())) {
                event.cancel();
            }
        } else if (event.getPacket() instanceof PlayerPositionLookS2CPacket correction) {
            beforeServerCorrection(correction);
        }
    }

    public boolean isFrozen() {
        return enable && frozen && mc.player != null && validFor(mc.player);
    }

    public Vec3d frozenPosition() {
        return frozen ? anchor : null;
    }

    public Vec3d frozenCameraPosition() {
        if (!frozen || anchor == null) return null;
        return anchor.add(0.0, eyeHeight, 0.0);
    }

    public boolean shouldSuppressVanillaPosition() {
        return frozen && isNetworkMode();
    }

    public boolean isPausingSwap() {
        return frozen;
    }

    /** Compat for aura distance overrides: extra attack distance while frozen, else 0. */
    public static float auraDistance() {
        AirStuck instance = getInstance();
        return instance != null && instance.usesExtraAttackDistance()
                ? (float) instance.extraAttackDistance() : 0.0F;
    }

    public boolean usesExtraAttackDistance() {
        return enable && extraDistance.get() && isFrozen();
    }

    public double extraAttackDistance() {
        return attackDistance.get();
    }

    private boolean wearingElytra(ClientPlayerEntity player) {
        ItemStack chest = player.getInventory().getStack(38);
        return chest != null && chest.isOf(Items.ELYTRA);
    }

    private void startChestSwap(ClientPlayerEntity player) {
        if (mc.interactionManager == null || player.currentScreenHandler == null
                || player.currentScreenHandler.syncId != 0) {
            return;
        }
        Item[] chestplates = {
                Items.NETHERITE_CHESTPLATE, Items.DIAMOND_CHESTPLATE, Items.IRON_CHESTPLATE,
                Items.GOLDEN_CHESTPLATE, Items.CHAINMAIL_CHESTPLATE, Items.LEATHER_CHESTPLATE
        };
        int foundScreenSlot = -1;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isEmpty()) continue;
            for (Item chestplate : chestplates) {
                if (stack.isOf(chestplate)) {
                    foundScreenSlot = toScreenSlot(slot);
                    break;
                }
            }
            if (foundScreenSlot != -1) break;
        }
        if (foundScreenSlot == -1) return;

        int syncId = player.currentScreenHandler.syncId;
        // Pick the chestplate up, put it into the chest slot (6), drop the elytra back.
        mc.interactionManager.clickSlot(syncId, foundScreenSlot, 0, SlotActionType.PICKUP, player);
        mc.interactionManager.clickSlot(syncId, 6, 0, SlotActionType.PICKUP, player);
        mc.interactionManager.clickSlot(syncId, foundScreenSlot, 0, SlotActionType.PICKUP, player);
        swapped = true;
        swappedScreenSlot = foundScreenSlot;
    }

    /** Symmetric swap-back on release: elytra from the inventory slot into the chest slot again. */
    private void swapChestBack(ClientPlayerEntity player) {
        if (!swapped || swappedScreenSlot < 0) return;
        swapped = false;
        if (mc.interactionManager == null || player.currentScreenHandler == null
                || player.currentScreenHandler.syncId != 0) {
            swappedScreenSlot = -1;
            return;
        }
        ItemStack chest = player.getInventory().getStack(38);
        if (chest != null && chest.isOf(Items.ELYTRA)) {
            swappedScreenSlot = -1;
            return;
        }
        int syncId = player.currentScreenHandler.syncId;
        mc.interactionManager.clickSlot(syncId, swappedScreenSlot, 0, SlotActionType.PICKUP, player);
        mc.interactionManager.clickSlot(syncId, 6, 0, SlotActionType.PICKUP, player);
        mc.interactionManager.clickSlot(syncId, swappedScreenSlot, 0, SlotActionType.PICKUP, player);
        swappedScreenSlot = -1;
    }

    private static int toScreenSlot(int inventorySlot) {
        if (inventorySlot >= 0 && inventorySlot <= 8) return inventorySlot + 36;
        return inventorySlot;
    }
}
