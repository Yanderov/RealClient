package realclient.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.ClientTickEndC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.utils.silentrot.SilentRotation;
import realclient.utils.swap.InventoryUtils;

/**
 * Faithful port of com.dimasik AutoExplosionModule (168 lines). Triggers:
 * outgoing obsidian interact packet stands in for BlockPlaceEvent, player-use
 * of an end crystal on obsidian/bedrock stands in for RightClickBlockEvent,
 * and EntitySpawnS2CPacket / rendered-entity scan stands in for EntitySpawnEvent.
 * SmoothRotationMode (75° yaw / 45° pitch per-tick clamp, GCD snapping) is
 * applied via SilentRotation.
 */
@IModule(name = "AutoExplosion", description = "Автоматически устанавливает и взрывает кристал", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public class AutoExplosion extends Module {
    private BlockPos pos;
    private int count;
    private boolean enabled;
    private int total;
    private boolean active;
    private int limit = -1;
    private boolean running;
    private Box box;
    private float smoothYaw;
    private float smoothPitch;

    private final BooleanSetting neVzryvatSebya = new BooleanSetting("Не взрывать себя", true);
    private final BooleanSetting ostavlyatKristalV = new BooleanSetting("Оставлять кристал в руке", true);

    public AutoExplosion() {
        addSettings(neVzryvatSebya, ostavlyatKristalV);
    }

    @Override
    public void onDisable() {
        this.pos = null;
        this.box = null;
        this.active = false;
        this.running = false;
        super.onDisable();
    }

    private boolean crystalCooling() {
        return mc.player == null
                || mc.player.getItemCooldownManager().isCoolingDown(Items.END_CRYSTAL.getDefaultStack());
    }

    public int selectItem(Item item, boolean flag) {
        int index = flag ? 9 : 36;
        int size = -1;
        for (int i = 0; i < index; i++) {
            if (mc.player.getInventory().getStack(i).getItem() == item) {
                size = i;
            }
        }
        return size;
    }

    private boolean isEntityValid(Entity entity) {
        if (this.box != null && entity instanceof EndCrystalEntity && entity.isAlive() && this.box.contains(entity.getEntityPos())) {
            this.box = null;
            if (neVzryvatSebya.get() && Math.abs(mc.player.getY() - entity.getY()) < 1.0) {
                return true;
            }
            mc.interactionManager.attackEntity(mc.player, entity);
            mc.player.swingHand(Hand.MAIN_HAND);
            return true;
        }
        return false;
    }

    private void onPlayerTickEvent() {
        if (this.box != null) {
            for (Entity entity : mc.world.getEntities()) {
                if (this.isEntityValid(entity)) {
                    return;
                }
            }
        }
    }

    private void calculatePlayerTickEvent() {
        if (this.active) {
            this.active = false;
            if (!ostavlyatKristalV.get()) {
                mc.player.getInventory().setSelectedSlot(this.total);
                InventoryUtils.selectSlotSilent(this.total);
            }
        } else if (this.pos != null) {
            if (mc.world.getBlockState(this.pos).isAir() || mc.player.age - this.limit > 8) {
                this.pos = null;
                return;
            }

            if (this.running) {
                return;
            }

            Vec3d vec = mc.player.getEyePos();
            NeighborEntry neighborEntry = PendingPredictionState.buildNeighborEntry(this.pos, vec, mc.player.getBlockInteractionRange());
            if (neighborEntry == null || neighborEntry.side() != Direction.UP) {
                return;
            }

            Vec3d otherVec = neighborEntry.hitVec().subtract(vec);
            float yaw = (float) MathHelper.wrapDegrees(Math.toDegrees(Math.atan2(otherVec.z, otherVec.x)) - 90.0);
            float pitch = (float) (-Math.toDegrees(Math.atan2(otherVec.y, Math.hypot(otherVec.x, otherVec.z))));
            float[] stepped = stepSmooth(yaw, pitch);
            SilentRotation.use(this);
            SilentRotation.setRotation(stepped[0], stepped[1]);

            this.total = mc.player.getInventory().getSelectedSlot();
            mc.player.getInventory().setSelectedSlot(this.count);
            InventoryUtils.selectSlotSilent(this.count);
            ActionResult result = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, neighborEntry.toHitResult());
            if (result.isAccepted()) {
                mc.player.swingHand(Hand.MAIN_HAND);
            }
            this.active = true;
            if (this.enabled) {
                this.count = this.total;
                this.enabled = false;
            } else {
                this.pos = null;
            }
        }
    }

    /** SmoothRotationMode step: clamp yaw ±75 / pitch ±45 with GCD snapping from current player angles. */
    private float[] stepSmooth(float targetYaw, float targetPitch) {
        float curYaw = mc.player.getYaw();
        float curPitch = mc.player.getPitch();
        float dyaw = MathHelper.clamp(MathHelper.wrapDegrees(targetYaw - curYaw), -75.0F, 75.0F);
        float dpitch = MathHelper.clamp(targetPitch - curPitch, -45.0F, 45.0F);
        float newYaw = curYaw + realclient.module.impl.combat.aura.util.SensitivityGcd.calculate(dyaw);
        float newPitch = MathHelper.clamp(curPitch + realclient.module.impl.combat.aura.util.SensitivityGcd.calculate(dpitch), -90.0F, 90.0F);
        this.smoothYaw = newYaw;
        this.smoothPitch = newPitch;
        return new float[]{newYaw, newPitch};
    }

    public float getSmoothYaw() {
        return this.smoothYaw;
    }

    public float getSmoothPitch() {
        return this.smoothPitch;
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (mc.player == null || mc.world == null) {
            return;
        }
        var packet = event.getPacket();
        if (event.isSend() && packet instanceof ClientTickEndC2SPacket) {
            this.running = false;
        }
        if (event.isReceive() && packet instanceof EntitySpawnS2CPacket spawn
                && spawn.getEntityType() == net.minecraft.entity.EntityType.END_CRYSTAL) {
            Entity entity = mc.world.getEntityById(spawn.getEntityId());
            if (entity != null && mc.interactionManager != null) {
                this.isEntityValid(entity);
            }
        }
        if (event.isSend() && packet instanceof PlayerInteractBlockC2SPacket interact) {
            BlockHitResult hit = interact.getBlockHitResult();
            if (hit != null && hit.getType() == HitResult.Type.BLOCK) {
                if (mc.player.getMainHandStack().isOf(Items.OBSIDIAN)) {
                    this.onBlockPlace(hit);
                }
                if (mc.player.getMainHandStack().isOf(Items.END_CRYSTAL)) {
                    this.onRightClickBlock(hit);
                }
            }
        }
    }

    private void onBlockPlace(BlockHitResult hit) {
        if (crystalCooling()) {
            return;
        }
        int index = this.selectItem(Items.END_CRYSTAL, true);
        if (index != -1) {
            BlockPos placed = mc.world.getBlockState(hit.getBlockPos()).isReplaceable()
                    ? hit.getBlockPos() : hit.getBlockPos().offset(hit.getSide());
            this.pos = placed.toImmutable();
            this.count = index;
            this.limit = mc.player.age;
            this.running = true;
        }
    }

    private void onRightClickBlock(BlockHitResult hit) {
        if (!crystalCooling()) {
            var block = mc.world.getBlockState(hit.getBlockPos()).getBlock();
            if (block == Blocks.OBSIDIAN || block == Blocks.BEDROCK) {
                this.box = new Box(hit.getBlockPos().up()).expand(0.1);
            }
        }
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player != null && mc.world != null && mc.interactionManager != null) {
            this.onPlayerTickEvent();
            this.calculatePlayerTickEvent();
        }
    }
}
