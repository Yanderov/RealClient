package realclient.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.utils.combat.ServerActionCoordinator;
import realclient.utils.rotation.impl.MoveComponent;
import realclient.utils.swap.InventoryUtils;

/**
 * Free movement in cobwebs plus an automatic water-bucket escape:
 * the moment the player enters a cobweb, the client equips a water bucket (hotbar
 * select or inventory swap), looks down, places the water with a legit item use,
 * picks the water back up into the now-empty bucket, then restores the previous
 * hotbar slot and pitch. The whole flow runs on the same legit sequence as
 * ElytraSwap's firework use: take the server-action lock, stop movement for a tick,
 * equip, wait for the rotation packet, use, verify, restore under the same lock.
 * The flow triggers once per cobweb entry and never touches the inventory while
 * the player is not trapped.
 */
@IModule(name = "NoWeb", description = "Свободное движение в паутине и авто-ведро воды", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public final class NoWeb extends Module {
    private enum Phase { IDLE, EQUIP, AIM, PLACE, RETRIEVE, RESTORE }

    private static final String LOCK_OWNER = "NoWeb";
    private static final long LOCK_TIMEOUT_MS = 1500L;

    private final ModeSetting mode = new ModeSetting("Мод", "ReallyWorld", "ReallyWorld", "Custom");
    private final SliderSetting speed = (SliderSetting) new SliderSetting("Скорость", 0.21, 0.1, 1.0, 0.01)
            .hidden(() -> !mode.is("Custom"));
    private final SliderSetting speedY = (SliderSetting) new SliderSetting("Скорость по Y", 0.9, 0.1, 2.0, 0.01)
            .hidden(() -> !mode.is("Custom"));
    private final BooleanSetting autoBucket = new BooleanSetting("Авто-ведро воды", true);

    private boolean wasInWeb;
    private Phase phase = Phase.IDLE;
    private long phaseAt;
    private long lockStartTime;
    private boolean lockHeld;
    private boolean lockApplied;
    private int prevSelected = -1;
    private float prevPitch;
    private int bucketHotbarSlot = -1;
    private int bucketInvSlot = -1;
    private boolean bucketInOffhand;
    private boolean attemptedThisWeb;

    public NoWeb() {
        addSettings(new Setting[]{mode, speed, speedY, autoBucket});
    }

    @Override
    public void onDisable() {
        releaseLock();
        restoreAfterFlow(false);
        this.phase = Phase.IDLE;
        this.wasInWeb = false;
        this.attemptedThisWeb = false;
        super.onDisable();
    }

    @EventInit
    public void onTick(EventUpdate event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) {
            this.wasInWeb = false;
            this.phase = Phase.IDLE;
            releaseLock();
            return;
        }

        boolean inWeb = findCobweb() != null;
        if (!inWeb) {
            this.wasInWeb = false;
            this.attemptedThisWeb = false;
            if (this.phase != Phase.IDLE) {
                abortFlow();
            }
            return;
        }

        boolean entered = !this.wasInWeb;
        this.wasInWeb = true;

        if (this.phase != Phase.IDLE) {
            tickBucketFlow();
            return;
        }

        // Automatic escape: exactly once per cobweb entry, only with the setting on.
        if (entered && autoBucket.get() && !this.attemptedThisWeb) {
            this.attemptedThisWeb = true;
            startBucketFlow();
            if (this.phase != Phase.IDLE) return;
        }

        applyFreeMovement();
    }

    // ---- automatic water bucket flow (ElytraSwap firework pattern) ----

    private void startBucketFlow() {
        ItemStack offhand = mc.player.getOffHandStack();
        this.prevSelected = mc.player.getInventory().getSelectedSlot();
        this.prevPitch = mc.player.getPitch();
        if (offhand.isOf(Items.WATER_BUCKET)) {
            this.bucketInOffhand = true;
            this.bucketHotbarSlot = -1;
            this.bucketInvSlot = -1;
            this.phase = Phase.AIM;
            this.phaseAt = System.currentTimeMillis();
            return;
        }
        int hotbar = InventoryUtils.findItemInHotbar(Items.WATER_BUCKET);
        if (hotbar != -1) {
            this.bucketInOffhand = false;
            this.bucketHotbarSlot = hotbar;
            this.bucketInvSlot = -1;
        } else {
            int invSlot = -1;
            for (int slot = 9; slot < 36; slot++) {
                if (mc.player.getInventory().getStack(slot).isOf(Items.WATER_BUCKET)) {
                    invSlot = slot;
                    break;
                }
            }
            if (invSlot == -1) return; // no bucket anywhere: free movement remains the fallback
            this.bucketInOffhand = false;
            this.bucketHotbarSlot = -1;
            this.bucketInvSlot = invSlot;
        }
        this.phase = Phase.EQUIP;
        this.phaseAt = System.currentTimeMillis();
        this.lockStartTime = this.phaseAt;
    }

    private void tickBucketFlow() {
        long now = System.currentTimeMillis();
        if (now - this.phaseAt > LOCK_TIMEOUT_MS && this.phase != Phase.IDLE) {
            abortFlow();
            return;
        }
        switch (this.phase) {
            case EQUIP -> {
                if (!acquireLockTick(now)) return;
                if (mc.currentScreen != null) {
                    abortFlow();
                    return;
                }
                if (this.bucketHotbarSlot >= 0) {
                    InventoryUtils.selectSlot(this.bucketHotbarSlot);
                } else if (this.bucketInvSlot >= 0) {
                    InventoryUtils.swapHotbar(this.bucketInvSlot, this.prevSelected);
                }
                this.phase = Phase.AIM;
                this.phaseAt = now;
            }
            case AIM -> {
                // Look straight down and wait a tick so the rotation packet reaches the
                // server before the bucket use (placement raycasts from the server rotation).
                mc.player.setPitch(90.0F);
                if (now - this.phaseAt >= 50L) {
                    this.phase = Phase.PLACE;
                    this.phaseAt = now;
                }
            }
            case PLACE -> {
                Hand hand = this.bucketInOffhand ? Hand.OFF_HAND : Hand.MAIN_HAND;
                mc.interactionManager.interactItem(mc.player, hand);
                mc.player.swingHand(hand);
                this.phase = Phase.RETRIEVE;
                this.phaseAt = now;
            }
            case RETRIEVE -> {
                // Give the placed water a tick to exist as a source block, then pick it
                // back up with the same (now empty) bucket, still looking down.
                if (now - this.phaseAt < 100L) return;
                mc.player.setPitch(90.0F);
                Hand hand = this.bucketInOffhand ? Hand.OFF_HAND : Hand.MAIN_HAND;
                mc.interactionManager.interactItem(mc.player, hand);
                mc.player.swingHand(hand);
                this.phase = Phase.RESTORE;
                this.phaseAt = now;
            }
            case RESTORE -> {
                if (now - this.phaseAt < 50L) return;
                restoreAfterFlow(true);
                releaseLock();
                this.phase = Phase.IDLE;
            }
            default -> this.phase = Phase.IDLE;
        }
    }

    /** One tick of the legit lock flow: acquire, stop movement, wait a tick for the stop. */
    private boolean acquireLockTick(long now) {
        if (this.lockHeld && !ServerActionCoordinator.isOwnedBy(LOCK_OWNER)) {
            clearLockState();
            return false;
        }
        if (!this.lockHeld) {
            if (!ServerActionCoordinator.tryAcquire(LOCK_OWNER, 5)) return false;
            MoveComponent.acquireStop(LOCK_OWNER);
            this.lockHeld = true;
            this.lockApplied = false;
            this.lockStartTime = now;
            return false;
        }
        if (!ServerActionCoordinator.refresh(LOCK_OWNER, 5)) {
            clearLockState();
            return false;
        }
        if (!this.lockApplied) {
            this.lockApplied = true;
            return false;
        }
        return true;
    }

    private void abortFlow() {
        restoreAfterFlow(false);
        releaseLock();
        this.phase = Phase.IDLE;
    }

    /** Puts the swapped bucket back and restores the previous slot/pitch. Safe when nothing was equipped. */
    private void restoreAfterFlow(boolean verifyBucketBack) {
        if (mc.player == null) return;
        try {
            if (!this.bucketInOffhand && this.bucketInvSlot >= 0 && this.prevSelected >= 0) {
                ItemStack nowHeld = mc.player.getInventory().getStack(this.prevSelected);
                if (nowHeld.isOf(Items.WATER_BUCKET) || nowHeld.isOf(Items.BUCKET)) {
                    InventoryUtils.swapHotbar(this.bucketInvSlot, this.prevSelected);
                }
            }
            if (!this.bucketInOffhand && this.prevSelected >= 0) {
                InventoryUtils.selectSlot(this.prevSelected);
            }
            mc.player.setPitch(this.prevPitch);
        } catch (Throwable ignored) {
        }
        this.bucketInvSlot = -1;
        this.bucketHotbarSlot = -1;
        this.bucketInOffhand = false;
    }

    private void clearLockState() {
        this.lockHeld = false;
        this.lockApplied = false;
    }

    private void releaseLock() {
        if (this.lockHeld) {
            MoveComponent.releaseStop(LOCK_OWNER);
            this.lockHeld = false;
            this.lockApplied = false;
        }
        if (ServerActionCoordinator.isOwnedBy(LOCK_OWNER)) {
            ServerActionCoordinator.release(LOCK_OWNER, 2);
        }
    }

    // ---- free movement (unchanged ReallyWorld/Custom behaviour) ----

    private void applyFreeMovement() {
        double ySpeed = mode.is("Custom") ? speedY.get().doubleValue() : 0.9;
        double y = 0.0;
        if (mc.options.jumpKey.isPressed()) y = ySpeed;
        else if (mc.options.sneakKey.isPressed()) y = -ySpeed;

        double moveSpeed = mode.is("Custom") ? speed.get().doubleValue() : 0.21;
        Vec3d velocity = mc.player.getVelocity();
        Vec2f input = mc.player.input.getMovementInput();
        if (input.length() > 0.01F) {
            double yawRad = Math.toRadians(mc.player.getYaw());
            double forwardX = -Math.sin(yawRad);
            double forwardZ = Math.cos(yawRad);
            double leftX = forwardZ;
            double leftZ = -forwardX;
            double wishX = forwardX * input.y + leftX * input.x;
            double wishZ = forwardZ * input.y + leftZ * input.x;
            double length = Math.hypot(wishX, wishZ);
            if (length > 1.0E-4) {
                mc.player.setVelocity(wishX / length * moveSpeed, y, wishZ / length * moveSpeed);
                return;
            }
        }
        mc.player.setVelocity(velocity.x, y, velocity.z);
    }

    private BlockPos findCobweb() {
        var box = mc.player.getBoundingBox();
        BlockPos min = BlockPos.ofFloored(box.minX, box.minY, box.minZ);
        BlockPos max = BlockPos.ofFloored(box.maxX, box.maxY, box.maxZ);
        for (BlockPos pos : BlockPos.iterate(min, max)) {
            if (mc.world.getBlockState(pos).isOf(Blocks.COBWEB)) return pos.toImmutable();
        }
        return null;
    }
}
