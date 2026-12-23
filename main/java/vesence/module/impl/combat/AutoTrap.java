package vesence.module.impl.combat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector2f;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.utils.phobia.PhobiaRotation;
import vesence.utils.swap.InventoryUtils;

/**
 * AutoTrap ported from ExoWare's SelfTrap: traps your own legs with any blocks
 * from the hotbar — builds the four blocks around your feet one by one with a
 * random tick delay, silent rotation to each placement, then restores the slot.
 */
@IModule(name = "AutoTrap", description = "Застраивает ноги любыми блоками", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoTrap extends Module {

    public final Vector2f rotate = new Vector2f(0f, 0f);

    private final BlockPos[] baseOffsets = new BlockPos[]{
            BlockPos.ORIGIN.north(),
            BlockPos.ORIGIN.south(),
            BlockPos.ORIGIN.east(),
            BlockPos.ORIGIN.west()
    };

    private final List<BlockPos> targets = new ArrayList<>();
    private int index = 0;

    private int originalSlot = -1;
    public boolean active = false;

    private int tickDelay = 0;
    private final Random rnd = new Random();

    // ExoWare's SelfTrap has no settings UI — its delay is hardcoded as
    // 1 + rnd.nextInt(3). Exposed here with that exact behavior as the default.
    private final BooleanSetting randomDelay = new BooleanSetting("Случайная задержка", true)
            .description("Задержка между блоками как в оригинале: случайно 1-3 тика");
    private final SliderSetting delay = new SliderSetting("Задержка", 0.0, 0.0, 10.0, 1.0)
            .hidden(() -> randomDelay.get());

    public AutoTrap() {
        addSettings(new Setting[]{randomDelay, delay});
    }

    @Override
    public void onEnable() {
        super.onEnable();
        if (mc.player == null || mc.world == null) {
            active = false;
            setState(false);
            return;
        }

        targets.clear();
        BlockPos base = mc.player.getBlockPos();
        for (BlockPos off : baseOffsets) {
            targets.add(base.add(off));
        }

        originalSlot = mc.player.getInventory().getSelectedSlot();
        index = 0;
        active = true;
        tickDelay = 0;
    }

    @Override
    public void onDisable() {
        if (mc.player != null && originalSlot != -1)
            InventoryUtils.selectSlot(originalSlot);
        targets.clear();
        index = 0;
        active = false;
        tickDelay = 0;
        super.onDisable();
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (!active || mc.player == null || mc.world == null || mc.interactionManager == null) return;

        if (tickDelay > 0) {
            tickDelay--;
            return;
        }

        if (index >= targets.size()) {
            finish();
            return;
        }

        BlockPos target = targets.get(index);
        if (!mc.world.getBlockState(target).isAir() || isEntityBlocking(target)) {
            index++;
            return;
        }

        Direction placeSide = findPlaceableSide(target);
        if (placeSide != null) {
            BlockPos neighbor = target.offset(placeSide);
            Vec3d hitVec = Vec3d.ofCenter(neighbor).add(Vec3d.of(placeSide.getVector()).multiply(0.5));
            int blockSlot = findAnyBlockInHotbar();
            if (blockSlot == -1) {
                finish();
                return;
            }

            InventoryUtils.selectSlot(blockSlot);

            BlockHitResult hit = new BlockHitResult(hitVec, placeSide.getOpposite(), neighbor, false);
            rotateTo(hit.getBlockPos());
            // ExoWare applies this rotation through EventMotion; ours is the silent pipeline.
            PhobiaRotation.use(this);
            PhobiaRotation.setRotation(rotate.x, rotate.y);
            mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
            mc.player.swingHand(Hand.MAIN_HAND);

            tickDelay = randomDelay.get() ? 1 + rnd.nextInt(3) : (int) delay.get().doubleValue();
            index++;
            return;
        }

        index++;
    }

    private void finish() {
        active = false;
        if (mc.player != null && originalSlot != -1)
            InventoryUtils.selectSlot(originalSlot);
    }

    private int findAnyBlockInHotbar() {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.getItem() instanceof BlockItem blockItem) {
                if (blockItem.getBlock() != net.minecraft.block.Blocks.AIR) return i;
            }
        }
        return -1;
    }

    private boolean isEntityBlocking(BlockPos pos) {
        Box box = new Box(pos);
        for (Entity e : mc.world.getOtherEntities(null, box)) {
            if (e != mc.player) return true;
        }
        return false;
    }

    private Direction findPlaceableSide(BlockPos pos) {
        for (Direction dir : Direction.values()) {
            BlockPos neighbor = pos.offset(dir);
            BlockState state = mc.world.getBlockState(neighbor);
            if (!state.isAir() && state.getFluidState().isEmpty() && !state.isReplaceable()) {
                return dir;
            }
        }
        return null;
    }

    private void rotateTo(BlockPos pos) {
        if (mc.player == null) return;
        double dx = pos.getX() + 0.5 - mc.player.getX();
        double dy = pos.getY() + 0.5 - (mc.player.getY() + mc.player.getEyeHeight(mc.player.getPose()));
        double dz = pos.getZ() + 0.5 - mc.player.getZ();

        double distXZ = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f;
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, distXZ));

        rotate.x = yaw;
        rotate.y = pitch;
    }
}
