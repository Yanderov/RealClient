package realclient.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventUpdate;
import realclient.event.player.EventInput;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.combat.newreleon.aura.NEWTargetFollow;
import realclient.utils.silentrot.SilentRotation;
import realclient.utils.swap.InventoryUtils;

/**
 * AutoExplosion ported from RealClient (decompiled): when obsidian is placed
 * (by hand or by the bind flow), a crystal is placed on it after the configured
 * delay once the silent rotation ray matches the stored hit, then attacked on
 * a later tick once the rotation ray touches the spawned crystal. Self-protection
 * refuses to break crystals point-blank. Trigger watches outgoing obsidian
 * interact packets (RealClient uses a Block.onPlaced mixin event).
 */
@IModule(name = "AutoExplosion", description = "Автоматически ставит кристалл при установке обсидиана", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoExplosion extends Module {

    private final BooleanSetting movementCorrection = new BooleanSetting("Коррекция движения", true);
    private final BooleanSetting dontHurtSelf = new BooleanSetting("Не взрывать себя", true);
    private final SliderSetting delay = new SliderSetting("Задержка", 100.0, 0.0, 300.0, 1.0);
    private final BooleanSetting placeByBind = new BooleanSetting("Ставить по бинду", false);
    private final BindSettings bindKey = new BindSettings("Кнопка", -1)
            .hidden(() -> !placeByBind.get());

    private BlockPos expectedCrystalBasePos;
    private BlockPos bindPlacePos;
    private BlockHitResult bindHit;
    private Vec3d bindHitVec;
    private int bindSlot = -1;
    private int prevSelectedSlot = -1;
    private BlockPos pendingBasePos;
    private long placeAt;
    private long expireAt;
    private BlockHitResult pendingHit;
    private Vec3d pendingHitVec;
    private int pendingSlot = -1;
    private EndCrystalEntity crystal;
    private int pendingCrystalId = -1;
    private float currentRotYaw;
    private float currentRotPitch;
    private boolean rotationOwned;
    private boolean bindWasDown;

    public AutoExplosion() {
        addSettings(new Setting[]{movementCorrection, dontHurtSelf, delay, placeByBind, bindKey});
    }

    public boolean check() {
        return movementCorrection.get() && enable && rotationOwned;
    }

    @Override
    public void onDisable() {
        crystal = null;
        pendingCrystalId = -1;
        expectedCrystalBasePos = null;
        clearBindPending();
        clearObsidianPending();
        rotationOwned = false;
        restorePrevSlot();
        super.onDisable();
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (mc.player == null || mc.world == null) return;
        var packet = event.getPacket();
        if (event.isSend() && packet instanceof PlayerInteractBlockC2SPacket interact
                && mc.player.getMainHandStack().isOf(Items.OBSIDIAN)) {
            BlockHitResult hit = interact.getBlockHitResult();
            if (hit != null) {
                BlockPos placed = mc.world.getBlockState(hit.getBlockPos()).isReplaceable()
                        ? hit.getBlockPos() : hit.getBlockPos().offset(hit.getSide());
                onObsidianPlaced(placed);
            }
            return;
        }
        if (event.isReceive() && packet instanceof EntitySpawnS2CPacket spawn
                && spawn.getEntityType() == net.minecraft.entity.EntityType.END_CRYSTAL
                && expectedCrystalBasePos != null) {
            BlockPos crystalBase = BlockPos.ofFloored(spawn.getX(), spawn.getY(), spawn.getZ()).down();
            if (crystalBase.equals(expectedCrystalBasePos)) {
                pendingCrystalId = spawn.getEntityId();
            }
        }
    }

    @EventInit
    public void onInput(EventInput event) {
        if (!check() || mc.player == null) return;
        float forward = event.getForward();
        float strafe = event.getStrafe();
        if (forward == 0.0F && strafe == 0.0F) return;
        float heading = mc.player.getYaw() - (float) Math.toDegrees(Math.atan2(strafe, forward));
        boolean[] keys = NEWTargetFollow.keys(heading, currentRotYaw);
        event.setForward((keys[0] ? 1.0F : 0.0F) - (keys[1] ? 1.0F : 0.0F));
        event.setStrafe((keys[2] ? 1.0F : 0.0F) - (keys[3] ? 1.0F : 0.0F));
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
        if (crystal == null && pendingCrystalId != -1) {
            Entity e = mc.world.getEntityById(pendingCrystalId);
            if (e instanceof EndCrystalEntity found) {
                crystal = found;
                pendingCrystalId = -1;
                expectedCrystalBasePos = null;
            }
        }
        boolean bindPressed = bindKey.isPressed();
        if (bindPressed && !bindWasDown && placeByBind.get() && mc.currentScreen == null) {
            initiateBindPlace();
        }
        bindWasDown = bindPressed;
        bindPlaceAttempt();
        scanPending();
        placeCrystalFromPending();
        breakCrystal();
        aim();
    }

    private void onObsidianPlaced(BlockPos pos) {
        pendingBasePos = pos.toImmutable();
        placeAt = System.currentTimeMillis() + delay.get().longValue();
        expireAt = placeAt + 500L;
        pendingHit = null;
        pendingHitVec = null;
        pendingSlot = -1;
    }

    // ------------------------------------------------------------------ bind flow

    private void initiateBindPlace() {
        if (!(mc.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        int slot = findObsidianSlot();
        if (slot == -1) return;
        BlockPos placePos = mc.world.getBlockState(hit.getBlockPos()).isReplaceable()
                ? hit.getBlockPos() : hit.getBlockPos().offset(hit.getSide());
        if (!isSpotFree(placePos)) return;
        if (mc.player.getEyePos().squaredDistanceTo(hit.getPos()) > 20.25) return;
        bindPlacePos = placePos.toImmutable();
        bindHit = hit;
        bindHitVec = hit.getPos();
        bindSlot = slot;
        prevSelectedSlot = mc.player.getInventory().getSelectedSlot();
        crystal = null;
        pendingCrystalId = -1;
        expectedCrystalBasePos = null;
        clearObsidianPending();
    }

    private void bindPlaceAttempt() {
        if (bindHit == null || bindPlacePos == null) return;
        if (!isBindValid()) {
            clearBindPending();
            return;
        }
        if (rotationOwned && rayMatches(bindHit)) {
            InventoryUtils.selectSlot(bindSlot);
            var result = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, bindHit);
            InventoryUtils.selectSlot(prevSelectedSlot >= 0 ? prevSelectedSlot : bindSlot);
            if (result.isAccepted()) {
                mc.player.swingHand(Hand.MAIN_HAND);
                onObsidianPlaced(bindPlacePos);
            }
        }
        clearBindPending();
    }

    private boolean isBindValid() {
        return bindPlacePos != null && bindHit != null && bindHitVec != null && bindSlot >= 0
                && isSpotFree(bindPlacePos)
                && mc.player.getEyePos().squaredDistanceTo(bindHitVec) <= 20.25
                && mc.player.getInventory().getStack(bindSlot).isOf(Items.OBSIDIAN);
    }

    private void clearBindPending() {
        bindPlacePos = null;
        bindHit = null;
        bindHitVec = null;
        bindSlot = -1;
    }

    private boolean isSpotFree(BlockPos pos) {
        return mc.world.isChunkLoaded(pos)
                && mc.world.getBlockState(pos).isReplaceable()
                && mc.world.getOtherEntities(null, new Box(pos)).isEmpty();
    }

    // ------------------------------------------------------------------ pending placement

    private void scanPending() {
        if (pendingBasePos == null) return;
        long now = System.currentTimeMillis();
        if (now > expireAt) {
            clearObsidianPending();
            restorePrevSlot();
            return;
        }
        if (now >= placeAt && pendingHit == null) {
            int slot = findCrystalSlot();
            if (slot == -1) return;
            if (!isValidBase(pendingBasePos)) return;
            BlockHitResult hit = findHitForPos(pendingBasePos);
            if (hit == null) return;
            pendingHit = hit;
            pendingHitVec = hit.getPos();
            pendingSlot = slot;
        }
    }

    private void placeCrystalFromPending() {
        if (pendingHit == null || pendingBasePos == null) return;
        if (!isPendingValid()) {
            clearObsidianPending();
            return;
        }
        if (!rotationOwned || !rayMatches(pendingHit)) return;
        prevSelectedSlot = mc.player.getInventory().getSelectedSlot();
        InventoryUtils.selectSlot(pendingSlot);
        var result = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, pendingHit);
        if (result.isAccepted()) {
            mc.player.swingHand(Hand.MAIN_HAND);
            expectedCrystalBasePos = pendingBasePos;
        }
        InventoryUtils.selectSlot(prevSelectedSlot);
        clearObsidianPending();
    }

    private boolean isPendingValid() {
        return pendingBasePos != null && pendingHit != null && pendingHitVec != null && pendingSlot >= 0
                && isValidBase(pendingBasePos)
                && mc.player.getInventory().getStack(pendingSlot).isOf(Items.END_CRYSTAL);
    }

    private void clearObsidianPending() {
        pendingBasePos = null;
        pendingHit = null;
        pendingHitVec = null;
        pendingSlot = -1;
    }

    private boolean isValidBase(BlockPos pos) {
        var block = mc.world.getBlockState(pos).getBlock();
        if (block != Blocks.OBSIDIAN && block != Blocks.BEDROCK) return false;
        if (!mc.world.getBlockState(pos.up()).isAir()) return false;
        for (Entity e : mc.world.getOtherEntities(null, new Box(pos.up()))) {
            if (e instanceof EndCrystalEntity) return false;
        }
        return true;
    }

    private BlockHitResult findHitForPos(BlockPos pos) {
        Vec3d eye = mc.player.getEyePos();
        for (Direction dir : Direction.values()) {
            Vec3d point = new Vec3d(
                    pos.getX() + 0.5 + dir.getVector().getX() * 0.5,
                    pos.getY() + 0.5 + dir.getVector().getY() * 0.5,
                    pos.getZ() + 0.5 + dir.getVector().getZ() * 0.5);
            var hit = mc.world.raycast(new RaycastContext(eye, point,
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
            if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos)) {
                return (BlockHitResult) hit;
            }
        }
        return new BlockHitResult(Vec3d.ofCenter(pos).add(0, 0.5, 0), Direction.UP, pos, false);
    }

    // ------------------------------------------------------------------ break & aim

    private void breakCrystal() {
        if (bindHit != null && !isBindValid()) {
            clearBindPending();
        }
        if (crystal == null) return;
        if (!isCrystalValid(crystal)) {
            crystal = null;
            rotationOwned = false;
            restorePrevSlot();
            return;
        }
        if (dontHurtSelf.get()) {
            double dy = Math.abs(mc.player.getY() - crystal.getY());
            double dx = crystal.getX() - mc.player.getX();
            double dz = crystal.getZ() - mc.player.getZ();
            double horiz = Math.sqrt(dx * dx + dz * dz);
            if (dy < 1.0 && horiz < 4.5) return;
        }
        if (!rayHitsCrystal(crystal)) return;
        mc.interactionManager.attackEntity(mc.player, crystal);
        mc.player.swingHand(Hand.MAIN_HAND);
        crystal = null;
        rotationOwned = false;
        restorePrevSlot();
    }

    private void aim() {
        if (bindHitVec != null) {
            if (isBindValid()) {
                setRotationTo(bindHitVec);
                return;
            }
            clearBindPending();
        }
        if (pendingHitVec != null) {
            if (isPendingValid()) {
                setRotationTo(pendingHitVec);
                return;
            }
            clearObsidianPending();
        }
        if (crystal != null) {
            if (isCrystalValid(crystal)) {
                setRotationTo(crystal.getEntityPos().add(0, crystal.getHeight() / 2.0, 0));
                return;
            }
            crystal = null;
        }
        if (rotationOwned && mc.player != null) {
            SilentRotation.use(this);
            SilentRotation.setRotation(mc.player.getYaw(), mc.player.getPitch());
        }
        rotationOwned = false;
    }

    private void setRotationTo(Vec3d vec) {
        float[] rot = rotations(vec);
        currentRotYaw = rot[0];
        currentRotPitch = rot[1];
        SilentRotation.use(this);
        SilentRotation.setRotation(rot[0], rot[1]);
        rotationOwned = true;
    }

    private boolean rayMatches(BlockHitResult stored) {
        Vec3d eye = mc.player.getEyePos();
        Vec3d dir = Vec3d.fromPolar(currentRotPitch, currentRotYaw);
        var hit = mc.world.raycast(new RaycastContext(eye, eye.add(dir.multiply(4.5)),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
        return hit.getType() == HitResult.Type.BLOCK
                && hit.getBlockPos().equals(stored.getBlockPos())
                && ((BlockHitResult) hit).getSide() == stored.getSide();
    }

    private boolean rayHitsCrystal(EndCrystalEntity target) {
        Vec3d eye = mc.player.getEyePos();
        Vec3d dir = Vec3d.fromPolar(currentRotPitch, currentRotYaw);
        Vec3d end = eye.add(dir.multiply(4.5));
        var hit = net.minecraft.entity.projectile.ProjectileUtil.getEntityCollision(
                mc.world, mc.player, eye, end, new Box(eye, end).expand(1.0),
                e -> e == target && !e.isSpectator() && e.isAlive(), 0.3F);
        return hit != null && hit.getEntity() == target;
    }

    private boolean isCrystalValid(EndCrystalEntity entity) {
        return entity != null && entity.isAlive() && !entity.isRemoved()
                && mc.world.getEntityById(entity.getId()) == entity
                && mc.player.getEntityPos().squaredDistanceTo(entity.getEntityPos()) <= 4.0;
    }

    // ------------------------------------------------------------------ helpers

    private void restorePrevSlot() {
        if (mc.player != null && prevSelectedSlot >= 0 && prevSelectedSlot <= 8) {
            mc.player.getInventory().setSelectedSlot(prevSelectedSlot);
        }
        prevSelectedSlot = -1;
    }

    private int findCrystalSlot() {
        return findHotbarSlot(Items.END_CRYSTAL);
    }

    private int findObsidianSlot() {
        return findHotbarSlot(Items.OBSIDIAN);
    }

    private int findHotbarSlot(net.minecraft.item.Item item) {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getStack(i).isOf(item)) return i;
        }
        return -1;
    }

    public static float[] rotations(Vec3d vec) {
        double dx = vec.x - mc.player.getX();
        double dy = vec.y - (mc.player.getY() + mc.player.getEyeHeight(mc.player.getPose()));
        double dz = vec.z - mc.player.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, dist));
        return new float[]{yaw, MathHelper.clamp(pitch, -89.9F, 89.9F)};
    }
}
