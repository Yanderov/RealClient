package realclient.module.impl.movement;

import java.util.Optional;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.SlabBlock;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.fluid.FluidState;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.registry.tag.FluidTags;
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
import realclient.event.impl.EventUpdate;
import realclient.event.player.EventPostMotion;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.utils.silentrot.SilentRotation;

@IModule(name = "PearlHelper", description = "Кидает пёрку в щель у полублока или стола зачарований при полёте на элитрах", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public final class PearlHelper extends Module {
    private ClientPlayerEntity player;
    private BlockTarget blockTarget;
    private Snapshot bounds;
    private Vec3d vec = Vec3d.ZERO;

    public PearlHelper() {
        addSettings(new Setting[0]);
    }

    @Override
    public void onDisable() {
        player = null;
        blockTarget = null;
        bounds = null;
        vec = Vec3d.ZERO;
        super.onDisable();
    }

    private static boolean isBoxValid(Box box, Vec3d pos) {
        return pos.x > box.minX && pos.x < box.maxX && pos.z > box.minZ && pos.z < box.maxZ;
    }

    private BlockTarget calculateVec(Vec3d eye, Vec3d look, Vec3d velocity) {
        if (look.x * velocity.x + look.z * velocity.z <= 0.0) return null;
        Vec3d cur = eye.add(look.multiply(2.5));
        double clampY = MathHelper.clamp(-velocity.y, 0.35, 1.25);
        Box box = new Box(eye.x, eye.y, eye.z, cur.x, cur.y, cur.z).expand(0.0, clampY, 0.0);
        BlockTarget best = null;
        double bestDist = Double.POSITIVE_INFINITY;
        BlockPos min = BlockPos.ofFloored(box.minX, box.minY, box.minZ);
        BlockPos max = BlockPos.ofFloored(box.maxX, box.maxY, box.maxZ);
        for (BlockPos pos : BlockPos.iterate(min, max)) {
            BlockTarget candidate = scanPos(pos);
            if (candidate != null) {
                Box opening = candidate.opening();
                if (!isBoxValid(opening, eye)) {
                    Optional<Vec3d> opt = opening.expand(0.0, clampY, 0.0).raycast(eye, cur);
                    if (opt.isPresent()) {
                        double distSq = eye.squaredDistanceTo(opt.get());
                        if (distSq < bestDist) {
                            best = candidate;
                            bestDist = distSq;
                        }
                    }
                }
            }
        }
        return best;
    }

    private BlockTarget scanPos(BlockPos pos) {
        if (!mc.world.isChunkLoaded(pos)) return null;
        BlockState state = mc.world.getBlockState(pos);
        boolean slab = state.getBlock() instanceof SlabBlock;
        if ((slab || state.isOf(Blocks.ENCHANTING_TABLE)) && state.getFluidState().isEmpty()) {
            net.minecraft.block.enums.SlabType slabType = slab ? state.get(SlabBlock.TYPE) : net.minecraft.block.enums.SlabType.BOTTOM;
            if (slabType == net.minecraft.block.enums.SlabType.DOUBLE) return null;
            if (slabType == net.minecraft.block.enums.SlabType.TOP) return new BlockTarget(pos, 0.0, 0.5);
            BlockPos above = pos.up();
            if (!mc.world.getBlockState(above).isFullCube(mc.world, above)) return null;
            double value = state.getCollisionShape(mc.world, pos).getMax(Direction.Axis.Y);
            return value < 0.88 ? new BlockTarget(pos, value, 1.0) : null;
        }
        return null;
    }

    private boolean isPlayerValid(ClientPlayerEntity otherPlayer, float yaw, float pitch) {
        if (isPearl(otherPlayer, otherPlayer.getMainHandStack())) {
            return useWithRotation(otherPlayer, Hand.MAIN_HAND, yaw, pitch);
        }
        if (isPearl(otherPlayer, otherPlayer.getOffHandStack())) {
            return useWithRotation(otherPlayer, Hand.OFF_HAND, yaw, pitch);
        }
        for (int i = 0; i < 36; i++) {
            if (isPearl(otherPlayer, otherPlayer.getInventory().getStack(i))) {
                int selected = otherPlayer.getInventory().getSelectedSlot();
                if (i < 9) {
                    otherPlayer.getInventory().setSelectedSlot(i);
                    syncSlot(i);
                    try {
                        return useWithRotation(otherPlayer, Hand.MAIN_HAND, yaw, pitch);
                    } finally {
                        otherPlayer.getInventory().setSelectedSlot(selected);
                        syncSlot(selected);
                    }
                }
                mc.interactionManager.clickSlot(0, i, selected, SlotActionType.SWAP, otherPlayer);
                try {
                    return isPearl(otherPlayer, otherPlayer.getMainHandStack())
                            && useWithRotation(otherPlayer, Hand.MAIN_HAND, yaw, pitch);
                } finally {
                    mc.interactionManager.clickSlot(0, i, selected, SlotActionType.SWAP, otherPlayer);
                }
            }
        }
        return false;
    }

    private boolean useWithRotation(ClientPlayerEntity otherPlayer, Hand hand, float yaw, float pitch) {
        float oldYaw = otherPlayer.getYaw();
        float oldPitch = otherPlayer.getPitch();
        SilentRotation.use(this);
        SilentRotation.setRotation(yaw, pitch);
        try {
            otherPlayer.setYaw(yaw);
            otherPlayer.setPitch(pitch);
            return mc.interactionManager.interactItem(otherPlayer, hand).isAccepted();
        } finally {
            otherPlayer.setYaw(oldYaw);
            otherPlayer.setPitch(oldPitch);
        }
    }

    private boolean isPearl(ClientPlayerEntity otherPlayer, ItemStack stack) {
        return stack.isOf(Items.ENDER_PEARL) && !otherPlayer.getItemCooldownManager().isCoolingDown(stack);
    }

    private Vec3d resolveVec(Box box, Vec3d eye, Vec3d worldVelocity) {
        Vec3d prevVec = box.getCenter().subtract(eye);
        double value = 0.0;
        double delta = 0.0;
        double alpha = 1.0;
        double scale = 0.0;
        for (int i = 0; i < 6; i++) {
            alpha *= 0.99F;
            scale = (scale - 0.03) * 0.99F;
            double offset = scale / alpha;
            Vec3d curVec = prevVec.add(0.0, offset * value - delta, 0.0);
            Vec3d tmpVec = worldVelocity.add(0.0, offset, 0.0);
            double factor = curVec.lengthSquared();
            double ratio = curVec.dotProduct(tmpVec);
            double dist = tmpVec.lengthSquared() - 2.25;
            double coord = ratio * ratio - factor * dist;
            if (factor > 1.0E-9 && coord >= 0.0) {
                double amount = Math.sqrt(coord);
                for (int j = 1; j >= -1; j -= 2) {
                    double weight = (ratio + j * amount) / factor;
                    if (weight > 0.0) {
                        double x = 1.0 / weight;
                        if (x >= value && x <= value + alpha) {
                            Vec3d altVec = curVec.multiply(weight).subtract(tmpVec).normalize();
                            if (isBoxValid(box, eye, altVec, worldVelocity)) return altVec;
                        }
                    }
                }
            }
            value += alpha;
            delta += scale;
        }
        return null;
    }

    private boolean isBoxValid(Box box, Vec3d from, Vec3d direction, Vec3d worldVelocity) {
        Vec3d curVec = from;
        Vec3d tmpVec = direction.multiply(1.5).add(worldVelocity);
        boolean flag = false;
        for (int i = 0; i < 6; i++) {
            FluidState fluid = mc.world.getFluidState(BlockPos.ofFloored(curVec));
            boolean inWater = fluid.isIn(FluidTags.WATER);
            tmpVec = tmpVec.add(0.0, -0.03, 0.0).multiply(inWater ? 0.8F : 0.99F);
            Vec3d altVec = curVec.add(tmpVec);
            BlockHitResult hit = mc.world.raycast(new RaycastContext(curVec, altVec,
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
            Vec3d subVec = hit.getPos();
            if (!flag) {
                flag = box.raycast(curVec, subVec).filter(src -> !isBoxValid(box, src)).isPresent();
            }
            if (flag && box.raycast(subVec, curVec).filter(dst -> !isBoxValid(box, dst)).isPresent()) {
                return true;
            }
            if (hit.getType() != HitResult.Type.MISS) return false;
            curVec = altVec;
        }
        return false;
    }

    private void syncSlot(int slot) {
        if (mc.getNetworkHandler() != null) {
            mc.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket(slot));
        }
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        ClientPlayerEntity otherPlayer = mc.player;
        if (otherPlayer != player) {
            player = otherPlayer;
            blockTarget = null;
            bounds = null;
            vec = Vec3d.ZERO;
        }
        if (otherPlayer == null) return;
        Vec3d worldVelocity = bounds == null ? Vec3d.ZERO : vec;
        vec = Vec3d.ZERO;
        bounds = new Snapshot(otherPlayer.getX(), otherPlayer.getY(), otherPlayer.getZ(),
                otherPlayer.getYaw(), otherPlayer.getPitch(), otherPlayer.isOnGround(), otherPlayer.horizontalCollision);
        if (!otherPlayer.isGliding()) {
            blockTarget = null;
        } else if (!otherPlayer.isSpectator() && PearlHelperState.isValid() && mc.currentScreen == null && !otherPlayer.isUsingItem()) {
            Camera camera = mc.gameRenderer.getCamera();
            if (camera.isReady() && camera.getFocusedEntity() == otherPlayer) {
                Vec3d eye = otherPlayer.getEyePos();
                Vec3d look = Vec3d.fromPolar(camera.getPitch(), camera.getYaw());
                BlockTarget target = calculateVec(eye, look, otherPlayer.getVelocity());
                if (target != null && !target.equals(blockTarget)) {
                    Vec3d curVec = eye.add(0.0, -0.1, 0.0);
                    Box box = target.opening();
                    Vec3d dir = look;
                    if (!isBoxValid(box, curVec, dir, worldVelocity)) {
                        dir = resolveVec(box, curVec, worldVelocity);
                        if (dir == null) return;
                    }
                    float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
                    float pitch = (float) (-Math.toDegrees(Math.atan2(dir.y, dir.horizontalLength())));
                    if (isPlayerValid(otherPlayer, yaw, pitch)) {
                        blockTarget = target;
                    }
                }
            }
        }
        PearlHelperState.handle();
    }

    @EventInit
    public void onPostMotion(EventPostMotion event) {
        if (bounds != null && player == mc.player) {
            vec = new Vec3d(mc.player.getX() - bounds.x(), mc.player.isOnGround() ? 0.0 : mc.player.getY() - bounds.y(),
                    mc.player.getZ() - bounds.z());
        }
    }

    private record Snapshot(double x, double y, double z, float yaw, float pitch, boolean onGround, boolean horizontalCollision) {
    }

    private record BlockTarget(BlockPos block, double bottom, double top) {
        private Box opening() {
            return new Box(block.getX(), block.getY() + bottom + 0.06, block.getZ(),
                    block.getX() + 1, block.getY() + top - 0.06, block.getZ() + 1);
        }
    }

    private static final class PearlHelperState {
        private static int selectItem(net.minecraft.item.Item item, int count) {
            for (int i = 0; i < count; i++) {
                if (mc.player.getInventory().getStack(i).isOf(item)) return i;
            }
            return -1;
        }

        private static void handle() {
            if (isValid() && !mc.player.isUsingItem()) {
                int count = selectItem(Items.FIREWORK_ROCKET, 36);
                if (count >= 0) {
                    int index = mc.player.getInventory().getSelectedSlot();
                    int size = count < 9 ? count : (index + 1) % 9;
                    boolean swapped = count >= 9;
                    if (swapped) {
                        mc.interactionManager.clickSlot(0, count, size, SlotActionType.SWAP, mc.player);
                    }
                    try {
                        select(size);
                        mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                    } finally {
                        select(index);
                        if (swapped) {
                            mc.interactionManager.clickSlot(0, count, size, SlotActionType.SWAP, mc.player);
                        }
                    }
                }
            }
        }

        private static void select(int slot) {
            mc.player.getInventory().setSelectedSlot(slot);
            if (mc.getNetworkHandler() != null) {
                mc.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket(slot));
            }
        }

        private static boolean isValid() {
            return mc.player != null && mc.world != null && mc.interactionManager != null
                    && mc.player.playerScreenHandler == mc.player.currentScreenHandler
                    && mc.player.currentScreenHandler.getCursorStack().isEmpty();
        }

        private PearlHelperState() {
        }
    }
}
