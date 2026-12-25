package realclient.module.impl.combat;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.event.player.EventInput;
import realclient.event.player.EventPreMotion;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.impl.combat.aura.TargetFollow;
import realclient.utils.player.InventoryActionUtil;
import realclient.utils.silentrot.SilentRotation;
import realclient.utils.swap.InventoryUtils;

/**
 * AutoTrap ported from RealClient (decompiled): boxes in feet (and optionally one
 * layer up) around yourself or the last player you attacked, with any hotbar
 * block, silent snap rotation per placement, optional cobweb finisher on the
 * enemy, movement correction and auto-disable when built.
 */
@IModule(name = "AutoTrap", description = "Traps yourself or the enemy with blocks", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoTrap extends Module {

    private final ModeSetting mode = new ModeSetting("Trap Mode", "Legs", "Legs", "Legs and Body");
    private final BooleanSetting movementCorrection = new BooleanSetting("Movement Correction", true);
    private final BooleanSetting autoDisable = new BooleanSetting("Auto Disable After Trap", true);
    private final BooleanSetting trapEnemy = new BooleanSetting("Trap Enemy", false);
    private final BooleanSetting trapSelf = new BooleanSetting("Trap Self", false);
    private final BooleanSetting placeWeb = new BooleanSetting("Place Web On Enemy", true)
            .hidden(() -> !trapEnemy.get());

    private final List<BlockPos> placements = new ArrayList<>();
    private int placeIndex = 0;
    private int savedSelectedSlot = -1;
    public boolean active = false;
    private LivingEntity lastAttacked;
    private boolean trappingEnemy;
    private BlockHitResult pendingHit;
    private int pendingSlot = -1;
    private int pendingWebInvSlot = -1;
    private boolean pendingPlace;
    private float rotYaw;
    private boolean correctionActive;

    public static AutoTrap INSTANCE;

    public AutoTrap() {
        INSTANCE = this;
        addSettings(new Setting[]{mode, movementCorrection, autoDisable, trapEnemy, trapSelf, placeWeb});
    }

    /** Called on every landed player attack (RealClient's EventAttack equivalent). */
    /** Handoff for CrystalAura: true while a trap placement sequence is in progress. */
    public boolean isValid() {
        return this.enable && (this.placeIndex < this.placements.size() || this.lastAttacked != null);
    }

    public LivingEntity resolvePlayer() {
        return this.lastAttacked;
    }

    public boolean isReady() {
        return this.isValid();
    }

    public PlayerEntity findPlayer() {
        return this.lastAttacked instanceof PlayerEntity player ? player : null;
    }

    public void noteAttacked(LivingEntity target) {
        if (target != null && target != mc.player) {
            lastAttacked = target;
            if (active && trapEnemy.get() && !trappingEnemy) {
                buildPlacements();
            }
        }
    }

    @Override
    public void onEnable() {
        super.onEnable();
        if (mc.player == null || mc.world == null) {
            active = false;
            setState(false);
            return;
        }
        savedSelectedSlot = mc.player.getInventory().getSelectedSlot();
        placeIndex = 0;
        active = true;
        trappingEnemy = false;
        pendingHit = null;
        pendingSlot = -1;
        pendingPlace = false;
        buildPlacements();
    }

    @Override
    public void onDisable() {
        restoreSavedSlot();
        placements.clear();
        placeIndex = 0;
        active = false;
        trappingEnemy = false;
        pendingHit = null;
        pendingSlot = -1;
        pendingPlace = false;
        correctionActive = false;
        super.onDisable();
    }

    @EventInit
    public void onInput(EventInput event) {
        if (!correctionActive || !movementCorrection.get() || mc.player == null) return;
        float forward = event.getForward();
        float strafe = event.getStrafe();
        if (forward == 0.0F && strafe == 0.0F) return;
        float heading = mc.player.getYaw() - (float) Math.toDegrees(Math.atan2(strafe, forward));
        boolean[] keys = TargetFollow.keys(heading, rotYaw);
        event.setForward((keys[0] ? 1.0F : 0.0F) - (keys[1] ? 1.0F : 0.0F));
        event.setStrafe((keys[2] ? 1.0F : 0.0F) - (keys[3] ? 1.0F : 0.0F));
    }

    @EventInit
    public void onPreMotion(EventPreMotion event) {
        if (!active || !pendingPlace) return;
        placePending();
        pendingPlace = false;
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (!active || mc.player == null || mc.world == null || mc.interactionManager == null) return;
        correctionActive = false;
        stepPlacing();
    }

    private LivingEntity getTarget() {
        if (mc.player == null) return null;
        if (trapEnemy.get() && lastAttacked != null && lastAttacked.isAlive()
                && lastAttacked.getEntityWorld() == mc.player.getEntityWorld()
                && canPlaceSomewhereFor(lastAttacked)) {
            return lastAttacked;
        }
        return trapSelf.get() ? mc.player : null;
    }

    private void buildPlacements() {
        placements.clear();
        LivingEntity target = getTarget();
        trappingEnemy = target != null && target == lastAttacked;
        if (target != null) {
            LinkedHashSet<BlockPos> set = new LinkedHashSet<>();
            int layers = mode.modes.indexOf(mode.get());
            for (int layer = 0; layer <= layers; layer++) {
                set.addAll(layerPlacements(target, layer));
            }
            placements.addAll(set);
        }
        placeIndex = 0;
    }

    private void stepPlacing() {
        while (placeIndex < placements.size() && !isReplaceableOrWeb(placements.get(placeIndex))) {
            placeIndex++;
        }
        if (placeIndex < placements.size()) {
            for (int i = placeIndex; i < placements.size(); i++) {
                BlockPos pos = placements.get(i);
                if (!isReplaceableOrWeb(pos)) continue;
                if (entityBlocking(pos)) continue;
                Direction dir = findSupportDirection(pos);
                if (dir == null) continue;
                int slot = findBlockSlot();
                if (slot == -1) {
                    if (autoDisable.get()) {
                        finishAndRestore();
                        setState(false);
                    }
                    return;
                }
                BlockPos supportPos = pos.offset(dir);
                Vec3d hitVec = faceCenter(supportPos, dir.getOpposite());
                if (!reachOk(hitVec)) continue;
                float[] rot = rotations(hitVec);
                rotYaw = rot[0];
                SilentRotation.use(this);
                SilentRotation.setRotation(rot[0], rot[1]);
                correctionActive = movementCorrection.get();
                pendingHit = new BlockHitResult(hitVec, dir.getOpposite(), supportPos, false);
                pendingSlot = slot;
                pendingPlace = true;
                placeIndex = i + 1;
                return;
            }
            placeIndex = placements.size();
        } else if (!(trappingEnemy && placeWeb.get() && tryPlaceWeb())) {
            if (trapEnemy.get() && !trappingEnemy && lastAttacked == null) {
                return; // waiting for the first hit to trap
            }
            if (autoDisable.get()) {
                finishAndRestore();
                setState(false);
            } else {
                buildPlacements();
            }
        }
    }

    private void placePending() {
        if (mc.player == null || mc.interactionManager == null || pendingHit == null || pendingSlot < 0) return;
        int prev = mc.player.getInventory().getSelectedSlot();
        InventoryUtils.selectSlot(pendingSlot);
        var result = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, pendingHit);
        if (result.isAccepted()) {
            mc.player.swingHand(Hand.MAIN_HAND);
        }
        InventoryUtils.selectSlot(prev);
        if (pendingWebInvSlot >= 0) {
            InventoryActionUtil.swapWithHotbar(pendingWebInvSlot, pendingSlot);
            pendingWebInvSlot = -1;
        }
        pendingHit = null;
        pendingSlot = -1;
    }

    private boolean tryPlaceWeb() {
        if (mc.player == null || mc.world == null || lastAttacked == null || !lastAttacked.isAlive()
                || lastAttacked.getEntityWorld() != mc.player.getEntityWorld()) {
            return false;
        }
        int slot = findWebSlot();
        if (slot == -1) return false;
        int invSlot = -1;
        if (slot >= 9) {
            invSlot = slot;
            slot = mc.player.getInventory().getSelectedSlot();
            if (!InventoryActionUtil.swapWithHotbar(invSlot, slot)) return false;
        }
        BlockPos[] cells = new BlockPos[]{lastAttacked.getBlockPos(), lastAttacked.getBlockPos().up()};
        for (BlockPos pos : cells) {
            if (!mc.world.getBlockState(pos).isAir()) continue;
            Direction dir = findSupportDirection(pos);
            if (dir == null) continue;
            BlockPos supportPos = pos.offset(dir);
            Vec3d hitVec = faceCenter(supportPos, dir.getOpposite());
            if (!reachOk(hitVec)) continue;
            float[] rot = rotations(hitVec);
            rotYaw = rot[0];
            SilentRotation.use(this);
            SilentRotation.setRotation(rot[0], rot[1]);
            correctionActive = movementCorrection.get();
            pendingHit = new BlockHitResult(hitVec, dir.getOpposite(), supportPos, false);
            pendingSlot = slot;
            pendingWebInvSlot = invSlot;
            pendingPlace = true;
            return true;
        }
        if (invSlot >= 0) {
            InventoryActionUtil.swapWithHotbar(invSlot, slot);
        }
        return false;
    }

    private void finishAndRestore() {
        active = false;
        pendingHit = null;
        pendingSlot = -1;
        pendingPlace = false;
        correctionActive = false;
        restoreSavedSlot();
    }

    private void restoreSavedSlot() {
        if (mc.player != null && savedSelectedSlot >= 0 && savedSelectedSlot <= 8) {
            mc.player.getInventory().setSelectedSlot(savedSelectedSlot);
        }
    }

    private boolean canPlaceSomewhereFor(LivingEntity target) {
        int layers = mode.modes.indexOf(mode.get());
        for (int layer = 0; layer <= layers; layer++) {
            for (BlockPos pos : layerPlacements(target, layer)) {
                if (!isReplaceableOrWeb(pos) || entityBlocking(pos)) continue;
                Direction dir = findSupportDirection(pos);
                if (dir == null) continue;
                if (reachOk(faceCenter(pos.offset(dir), dir.getOpposite()))) return true;
            }
        }
        return false;
    }

    private boolean isReplaceableOrWeb(BlockPos pos) {
        BlockState state = mc.world.getBlockState(pos);
        return state.isReplaceable() || (trappingEnemy && state.isOf(Blocks.COBWEB));
    }

    private boolean entityBlocking(BlockPos pos) {
        Box box = new Box(pos);
        for (Entity e : mc.world.getOtherEntities(null, box)) {
            if (e == mc.player) continue;
            if (trappingEnemy && e == lastAttacked) continue;
            if (e.isAlive() && !e.isSpectator()) return true;
        }
        return false;
    }

    private Direction findSupportDirection(BlockPos pos) {
        for (Direction dir : Direction.values()) {
            BlockPos support = pos.offset(dir);
            BlockState state = mc.world.getBlockState(support);
            if (!state.isReplaceable() && state.isSolidBlock(mc.world, support)) {
                return dir;
            }
        }
        return null;
    }

    private static Vec3d faceCenter(BlockPos supportPos, Direction side) {
        return Vec3d.ofCenter(supportPos).add(Vec3d.of(side.getVector()).multiply(0.5));
    }

    private boolean reachOk(Vec3d hitVec) {
        return mc.player != null && mc.player.getEyePos().squaredDistanceTo(hitVec) <= 20.25;
    }

    private int findBlockSlot() {
        for (int i = 0; i < 9; i++) {
            var stack = mc.player.getInventory().getStack(i);
            if (stack.getItem() instanceof BlockItem blockItem
                    && blockItem.getBlock() != Blocks.AIR && blockItem.getBlock() != Blocks.COBWEB) {
                return i;
            }
        }
        return -1;
    }

    private int findWebSlot() {
        for (int i = 0; i < 36; i++) {
            var stack = mc.player.getInventory().getStack(i);
            if (stack.getItem() instanceof BlockItem blockItem && blockItem.getBlock() == Blocks.COBWEB) {
                return i;
            }
        }
        return -1;
    }

    private List<BlockPos> layerPlacements(LivingEntity target, int layer) {
        Set<BlockPos> occupied = occupiedFeetCells(target);
        LinkedHashSet<BlockPos> result = new LinkedHashSet<>();
        Direction[] sides = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
        for (BlockPos cell : occupied) {
            for (Direction side : sides) {
                BlockPos neighbour = cell.offset(side).withY(cell.getY() + layer);
                if (!occupied.contains(neighbour.down(layer))) {
                    result.add(neighbour);
                }
            }
        }
        return new ArrayList<>(result);
    }

    private static Set<BlockPos> occupiedFeetCells(LivingEntity target) {
        Box box = target.getBoundingBox();
        int minX = MathHelper.floor(box.minX + 0.0001);
        int maxX = MathHelper.floor(box.maxX - 0.0001);
        int minZ = MathHelper.floor(box.minZ + 0.0001);
        int maxZ = MathHelper.floor(box.maxZ - 0.0001);
        int y = MathHelper.floor(box.minY + 0.0001);
        LinkedHashSet<BlockPos> cells = new LinkedHashSet<>();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                cells.add(new BlockPos(x, y, z));
            }
        }
        if (cells.isEmpty()) cells.add(target.getBlockPos());
        return cells;
    }

    public static float[] rotations(Vec3d vec) {
        double dx = vec.x - mc.player.getX();
        double dy = vec.y - (mc.player.getY() + mc.player.getEyeHeight(mc.player.getPose()));
        double dz = vec.z - mc.player.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, dist));
        return new float[]{yaw, pitch};
    }
}
