package vesence.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Util;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import vesence.event.EventInit;
import vesence.event.impl.EventPacket;
import vesence.event.impl.EventUpdate;
import vesence.event.player.EventInput;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BindSettings;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.module.impl.combat.newreleon.aura.NEWAngleConnection;
import vesence.module.impl.combat.newreleon.aura.NEWTargetFollow;
import vesence.utils.phobia.PhobiaRotation;
import vesence.utils.swap.InventoryUtils;

/**
 * AutoExplosion ported from ExoWare: when obsidian is placed (manually or by bind),
 * a crystal is placed on it after the configured delay and attacked as soon as it
 * exists, with a clamped silent rotation toward it and movement correction.
 * ExoWare's EventObsidianPlace is reproduced by watching outgoing block-interact
 * packets with obsidian in hand; its scheduler is replaced by tick timestamps.
 */
@IModule(name = "AutoExplosion", description = "Автоматически ставит кристалл при ставке обсидиана", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoExplosion extends Module {

    private final BooleanSetting correction = new BooleanSetting("Коррекция движения", true);
    private final SliderSetting delay = new SliderSetting("Задержка", 100.0, 50.0, 300.0, 1.0);
    private final BooleanSetting byBind = new BooleanSetting("Ставить по бинду", false);
    private final BindSettings bind = new BindSettings("Кнопка", -1).hidden(() -> !byBind.get());

    private BlockPos crystalPos;
    private Entity crystalEntity;
    private int previousSlot = -1;
    private float serverYaw;
    private float serverPitch;
    private boolean rotating;
    private boolean hasServerRot;
    private long crystalPlaceAt;
    private BlockPos pendingCrystalPos;
    private boolean bindWasDown;

    public AutoExplosion() {
        addSettings(new Setting[]{correction, delay, byBind, bind});
    }

    @Override
    public void onDisable() {
        reset();
        super.onDisable();
    }

    public boolean check() {
        return correction.get() && crystalEntity != null && crystalPos != null && hasServerRot && enable;
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (!event.isSend() || mc.player == null || mc.world == null) return;
        if (event.getPacket() instanceof PlayerInteractBlockC2SPacket interact
                && mc.player.getMainHandStack().isOf(Items.OBSIDIAN)) {
            BlockHitResult hit = interact.getBlockHitResult();
            if (hit != null && hit.getBlockPos() != null) {
                scheduleCrystalPlace(hit.getBlockPos().toImmutable());
            }
        }
    }

    @EventInit
    public void onInput(EventInput event) {
        if (check()) {
            float forward = event.getForward();
            float strafe = event.getStrafe();
            if (forward == 0.0F && strafe == 0.0F) return;
            float heading = mc.player.getYaw() - (float) Math.toDegrees(Math.atan2(strafe, forward));
            boolean[] keys = NEWTargetFollow.keys(heading, this.serverYaw);
            event.setForward((keys[0] ? 1.0F : 0.0F) - (keys[1] ? 1.0F : 0.0F));
            event.setStrafe((keys[2] ? 1.0F : 0.0F) - (keys[3] ? 1.0F : 0.0F));
        }
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) {
            reset();
            this.bindWasDown = false;
            return;
        }
        boolean down = byBind.get() && bind.isPressed() && mc.currentScreen == null;
        if (down && !bindWasDown) schedulePlaceSequence();
        bindWasDown = down;

        if (pendingCrystalPos != null && Util.getMeasuringTimeMs() >= crystalPlaceAt) {
            BlockPos pos = pendingCrystalPos;
            pendingCrystalPos = null;
            placeCrystal(pos);
        }
        updateLogic();
        if (crystalEntity != null) handleRotation();
    }

    private void schedulePlaceSequence() {
        BlockPos pos = getLookingBlockPos();
        if (pos == null) return;
        int obsidianSlot = findObsidianSlot();
        if (obsidianSlot == -1) return;

        previousSlot = mc.player.getInventory().getSelectedSlot();
        mc.player.getInventory().setSelectedSlot(obsidianSlot);
        placeBlock(pos);
        mc.player.getInventory().setSelectedSlot(previousSlot);
        scheduleCrystalPlace(pos);
    }

    private void placeBlock(BlockPos pos) {
        BlockHitResult hit = new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false);
        ActionResult result = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
        if (result == ActionResult.SUCCESS) mc.player.swingHand(Hand.MAIN_HAND);
    }

    private void scheduleCrystalPlace(BlockPos pos) {
        if (findCrystalSlot() == -1 || !canPlaceCrystal(pos)) return;
        pendingCrystalPos = pos.toImmutable();
        crystalPlaceAt = Util.getMeasuringTimeMs() + delay.get().longValue();
    }

    private void placeCrystal(BlockPos pos) {
        int crystalSlot = findCrystalSlot();
        if (crystalSlot == -1 || !canPlaceCrystal(pos)) return;
        previousSlot = mc.player.getInventory().getSelectedSlot();
        InventoryUtils.selectSlot(crystalSlot);
        BlockHitResult hit = new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false);
        ActionResult result = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
        if (result == ActionResult.SUCCESS) {
            mc.player.swingHand(Hand.MAIN_HAND);
            crystalPos = pos.toImmutable();
        }
        InventoryUtils.selectSlot(previousSlot);
    }

    private boolean canPlaceCrystal(BlockPos pos) {
        return mc.world.getBlockState(pos.up()).isAir();
    }

    private void updateLogic() {
        if (crystalPos == null) return;
        if (mc.player.getEntityPos().distanceTo(Vec3d.ofCenter(crystalPos)) > 6.0) {
            reset();
            return;
        }
        Entity found = null;
        for (Entity entity : mc.world.getOtherEntities(null, new Box(crystalPos).expand(1.0))) {
            if (entity instanceof EndCrystalEntity) {
                found = entity;
                break;
            }
        }
        if (found != null) {
            crystalEntity = found;
            tryAttack(crystalEntity);
        }
    }

    private void handleRotation() {
        float[] target = rotationToEntity(crystalEntity);
        if (!hasServerRot) {
            serverYaw = target[0];
            serverPitch = target[1];
            hasServerRot = true;
        }
        serverYaw += clampRotation(wrapDelta(target[0] - serverYaw), 10.0F);
        serverPitch += clampRotation(target[1] - serverPitch, 10.0F);
        serverPitch = Math.max(-90.0F, Math.min(90.0F, serverPitch));
        PhobiaRotation.use(this);
        PhobiaRotation.setRotation(serverYaw, serverPitch);
        rotating = true;
    }

    private static float wrapDelta(float delta) {
        float wrapped = delta % 360.0F;
        if (wrapped > 180.0F) wrapped -= 360.0F;
        if (wrapped < -180.0F) wrapped += 360.0F;
        return wrapped;
    }

    private float clampRotation(float value, float maxStep) {
        if (value > maxStep) return maxStep;
        if (value < -maxStep) return -maxStep;
        return value;
    }

    private void tryAttack(Entity entity) {
        if (entity == null || mc.player.getAttackCooldownProgress(0.0F) < 1.0F) return;
        mc.interactionManager.attackEntity(mc.player, entity);
        mc.player.swingHand(Hand.MAIN_HAND);
        reset();
    }

    private int findCrystalSlot() {
        return findHotbar(Items.END_CRYSTAL);
    }

    private int findObsidianSlot() {
        return findHotbar(Items.OBSIDIAN);
    }

    private int findHotbar(net.minecraft.item.Item item) {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getStack(i).isOf(item)) return i;
        }
        return -1;
    }

    private BlockPos getLookingBlockPos() {
        Vec3d eyes = mc.player.getEyePos();
        Vec3d look = mc.player.getRotationVec(1.0F).multiply(4.0);
        BlockHitResult hit = mc.world.raycast(new RaycastContext(
                eyes, eyes.add(look), RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, mc.player));
        if (hit == null || hit.getBlockPos() == null || hit.getType() == net.minecraft.util.hit.HitResult.Type.MISS) return null;
        return hit.getBlockPos().toImmutable();
    }

    private void reset() {
        crystalEntity = null;
        crystalPos = null;
        hasServerRot = false;
        rotating = false;
        previousSlot = -1;
        pendingCrystalPos = null;
    }

    public static float[] rotationToEntity(Entity entity) {
        Vec3d diff = entity.getEntityPos().subtract(mc.player.getEntityPos());
        double flatDist = Math.hypot(diff.x, diff.z);
        float yaw = (float) Math.toDegrees(Math.atan2(diff.z, diff.x)) - 90.0F;
        float pitch = (float) -Math.toDegrees(Math.atan2(diff.y, flatDist));
        return new float[]{yaw, pitch};
    }
}
