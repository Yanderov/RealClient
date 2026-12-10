package vesence.module.impl.combat;

import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Blocks;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.world.World;
import vesence.event.EventInit;
import vesence.event.impl.EventPacketPostSend;
import vesence.event.impl.EventUpdate;
import vesence.event.player.ClickUseEvent;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.utils.combat.CombatUtil;
import vesence.utils.friends.FriendStorage;
import vesence.utils.phobia.setting.BooleanSetting;
import vesence.utils.phobia.setting.MultiSelectSetting;
import vesence.utils.rotation.impl.Rotation;
import vesence.utils.rotation.impl.URotations;
import vesence.zenith.RotationAngle;
import vesence.zenith.ZRotation;
import vesence.zenith.event.ZBlockUpdateEvent;

/** AutoExplosion ported from Phobia and adapted to the client's event and rotation APIs. */
@IModule(name = "AutoExplosion", description = "Автоматически ставит и взрывает кристаллы", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoExplosion extends Module {
    public int crystalSearchTicks;
    public int targetSlot;
    public BlockPos targetPos;
    public boolean needSync;
    public final BooleanSetting placeOnRightClick;
    public final BooleanSetting test = new BooleanSetting("Test", true);
    public final BooleanSetting spamOnLook = new BooleanSetting("Спам при взгляде на обсидиан", false);
    private int spamDelay;
    public boolean blocked;
    public Box crystalArea;
    public final MultiSelectSetting dontExplode;
    public static AutoExplosion INSTANCE;
    public int oldSlot;
    private int placeDelay;

    public AutoExplosion() {
        INSTANCE = this;
        this.placeOnRightClick = new BooleanSetting("Ставить по ПКМ", true);
        this.dontExplode = new MultiSelectSetting("Не взрывать", List.of("Друзей"), "Ресурсы", "Друзей");
        this.addSettings(new Setting[]{placeOnRightClick, test, spamOnLook, dontExplode});
    }

    public static boolean isProtectedCrystal(BlockPos pos) {
        AutoExplosion module = INSTANCE;
        return module != null && module.enable && module.shouldSkipExplosionAt(pos);
    }

    public static boolean isProtectedCrystal(EndCrystalEntity crystal) {
        AutoExplosion module = INSTANCE;
        return module != null && module.enable && module.shouldSkipExplosion(crystal);
    }

    public boolean shouldSkipExplosion(EndCrystalEntity crystal) {
        return crystal != null && shouldSkipExplosionBox(crystal.getBoundingBox().expand(6.0));
    }

    public boolean canTriggerRightClickPlacement(BlockPos pos) {
        ClientPlayerEntity player = mc.player;
        World world = mc.world;
        if (player == null || world == null || targetPos != null || needSync
                || crystalArea != null && crystalArea.intersects(new Box(pos.up()))
                || player.getItemCooldownManager().isCoolingDown(Items.END_CRYSTAL.getDefaultStack())
                || getCrystalHotbarSlot() == -1
                || !isAllowedTriggerItem(player.getMainHandStack())) {
            return false;
        }
        return canPlaceCrystalOn(pos) && !shouldSkipExplosionAt(pos);
    }

    public void rotateToCrystal(Entity entity) {
        if (entity == null || mc.player == null) return;
        Vec3d point = mc.player.getEyePos().add(getCrystalAimVector(entity));
        Vec2f angle = CombatUtil.getRotations(point);
        URotations.updateExact(new Rotation(angle.x, angle.y), 5, 6);
    }

    public void rotateToObsidian(Vec3d target) {
        if (mc.player == null || target == null) return;
        Vec2f angle = CombatUtil.getRotations(target);
        URotations.updateExact(new Rotation(angle.x, angle.y), 5, 6);
    }

    @Override
    public void onDisable() {
        if (needSync && mc.player != null) {
            if (mc.player.getInventory().getSelectedSlot() == targetSlot) {
                mc.player.getInventory().setSelectedSlot(oldSlot);
            }
            if (mc.interactionManager != null) mc.interactionManager.syncSelectedSlot();
        }
        targetPos = null;
        crystalArea = null;
        crystalSearchTicks = 0;
        blocked = false;
        needSync = false;
        placeDelay = 0;
        super.onDisable();
    }

    @EventInit
    public void onPlayerTick(EventUpdate event) {
        if (crystalArea != null && --crystalSearchTicks <= 0) crystalArea = null;

        if (needSync) {
            needSync = false;
            if (mc.player != null) {
                if (mc.player.getInventory().getSelectedSlot() == targetSlot) {
                    mc.player.getInventory().setSelectedSlot(oldSlot);
                }
                if (mc.interactionManager != null) mc.interactionManager.syncSelectedSlot();
            }
            explodeInArea();
            return;
        }

        ClientPlayerEntity player = mc.player;
        if (targetPos != null && player != null && mc.world != null && mc.interactionManager != null) {
            if (!canPlaceCrystalOn(targetPos)) {
                targetPos = null;
                placeDelay = 0;
            } else if (!blocked) {
                BlockPos pos = targetPos;
                Vec3d hitLocation = new Vec3d(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
                BlockHitResult hit = new BlockHitResult(hitLocation, Direction.UP, pos, false);
                if (!player.getInventory().getStack(targetSlot).isOf(Items.END_CRYSTAL)) {
                    targetPos = null;
                    placeDelay = 0;
                    return;
                }

                if (placeDelay == 0) {
                    // First tick: snap the look and select the crystal slot, then wait two
                    // ticks before interacting. Rotating/selecting and clicking in the same
                    // tick made the server reject the placement (not looking / wrong slot
                    // in its view), leaving phantom placements that never spawned.
                    rotateToObsidian(hit.getPos());
                    oldSlot = player.getInventory().getSelectedSlot();
                    if (oldSlot != targetSlot) {
                        player.getInventory().setSelectedSlot(targetSlot);
                        mc.interactionManager.syncSelectedSlot();
                    }
                    needSync = oldSlot != targetSlot;
                    placeDelay = 2;
                    return;
                }
                if (--placeDelay > 0) return;

                mc.interactionManager.interactBlock(player, Hand.MAIN_HAND, hit);
                player.swingHand(Hand.MAIN_HAND);
                scheduleCrystalExplosion(pos);
                targetPos = null;
                return;
            } else {
                blocked = false;
            }
        }
        explodeInArea();
        spamWhileLooking();
    }

    /** Looking at obsidian / bedrock is enough: put a crystal there, blow it up, repeat. No clicks needed. */
    private void spamWhileLooking() {
        if (!spamOnLook.get() || mc.player == null || mc.world == null || mc.interactionManager == null
                || mc.currentScreen != null || mc.player.isUsingItem()) return;
        if (spamDelay > 0) {
            spamDelay--;
            return;
        }
        if (mc.crosshairTarget instanceof net.minecraft.util.hit.EntityHitResult entityHit
                && entityHit.getEntity() instanceof EndCrystalEntity crystal) {
            BlockPos below = crystal.getBlockPos().down();
            if ((mc.world.getBlockState(below).isOf(Blocks.OBSIDIAN) || mc.world.getBlockState(below).isOf(Blocks.BEDROCK))
                    && !shouldSkipExplosion(crystal)) {
                mc.interactionManager.attackEntity(mc.player, crystal);
                mc.player.swingHand(Hand.MAIN_HAND);
                spamDelay = 1;
            }
            return;
        }
        if (targetPos != null || needSync || crystalArea != null
                || !(mc.crosshairTarget instanceof BlockHitResult hit)
                || hit.getType() != net.minecraft.util.hit.HitResult.Type.BLOCK) return;
        BlockPos pos = hit.getBlockPos();
        int slot = getCrystalHotbarSlot();
        if (slot == -1 || !canPlaceCrystalOn(pos) || shouldSkipExplosionAt(pos)
                || mc.player.getItemCooldownManager().isCoolingDown(Items.END_CRYSTAL.getDefaultStack())) return;
        targetPos = pos;
        targetSlot = slot;
        blocked = false;
        spamDelay = 1;
    }

    @EventInit
    public void onBlockPlace(ZBlockUpdateEvent event) {
        if (mc.player == null || !event.getState().isOf(Blocks.OBSIDIAN)) return;
        BlockPos pos = event.getPos();
        if (shouldSkipExplosionAt(pos)
                || mc.player.getItemCooldownManager().isCoolingDown(Items.END_CRYSTAL.getDefaultStack())) return;

        int slot = getCrystalHotbarSlot();
        if (slot != -1) {
            targetPos = pos;
            targetSlot = slot;
            blocked = true;
        }
    }

    /** The donor restored the local hotbar slot after the motion packet for this tick. */
    @EventInit
    public void onMotionPost(EventPacketPostSend event) {
        if (!needSync || !(event.getPacket() instanceof PlayerMoveC2SPacket) || mc.player == null) return;
        if (mc.player.getInventory().getSelectedSlot() == targetSlot) {
            mc.player.getInventory().setSelectedSlot(oldSlot);
        }
    }

    public boolean canPlaceCrystalOn(BlockPos pos) {
        World world = mc.world;
        if (world == null) return false;
        if (!world.getBlockState(pos).isOf(Blocks.OBSIDIAN)
                && !world.getBlockState(pos).isOf(Blocks.BEDROCK)) return false;

        BlockPos above = pos.up();
        if (!world.getBlockState(above).isAir()) return false;
        Box bounds = new Box(above.getX(), above.getY(), above.getZ(),
                above.getX() + 1.0, above.getY() + 2.0, above.getZ() + 1.0);
        return world.getOtherEntities(null, bounds, entity -> true).isEmpty();
    }

    public boolean isAllowedTriggerItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return true;
        if (stack.contains(DataComponentTypes.FOOD)) return false;
        Item item = stack.getItem();
        if (item instanceof BlockItem && item != Items.PLAYER_HEAD) return false;
        return item != Items.END_CRYSTAL
                && item != Items.POTION
                && item != Items.SPLASH_POTION
                && item != Items.LINGERING_POTION
                && item != Items.BOW
                && item != Items.CROSSBOW
                && item != Items.TRIDENT;
    }

    public boolean shouldSkipExplosionBox(Box bounds) {
        World world = mc.world;
        if (world == null) return false;

        if (dontExplode.isSelected("Друзей")) {
            for (PlayerEntity player : world.getPlayers()) {
                if (player != mc.player && player.isAlive()
                        && FriendStorage.isFriend(player.getGameProfile().name())
                        && bounds.intersects(player.getBoundingBox())) return true;
            }
        }

        if (dontExplode.isSelected("Ресурсы")) {
            for (ItemEntity item : world.getEntitiesByClass(ItemEntity.class, bounds, entity -> true)) {
                if (isProtectedResource(item.getStack())) return true;
            }
        }
        return false;
    }

    public boolean isProtectedResource(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        Item item = stack.getItem();
        String id = net.minecraft.registry.Registries.ITEM.getId(item).getPath();
        return item == Items.TOTEM_OF_UNDYING
                || item == Items.ENCHANTED_GOLDEN_APPLE
                || item == Items.NETHERITE_CHESTPLATE
                || item == Items.NETHERITE_HELMET
                || item == Items.NETHERITE_LEGGINGS
                || item == Items.NETHERITE_BOOTS
                || item == Items.DIAMOND_HELMET
                || item == Items.DIAMOND_CHESTPLATE
                || item == Items.DIAMOND_LEGGINGS
                || item == Items.DIAMOND_BOOTS
                || item == Items.NETHER_STAR
                || item == Items.ELYTRA
                || item == Items.NETHERITE_INGOT
                || item == Items.NETHERITE_SCRAP
                || item == Items.ANCIENT_DEBRIS
                || item == Items.PLAYER_HEAD
                || item == Items.NETHERITE_SWORD
                || item == Items.DIAMOND_SWORD
                || id.contains("shulker_box");
    }

    @EventInit
    public void onItemUse(ClickUseEvent event) {
        if (mc.player == null || mc.world == null || mc.crosshairTarget == null
                || !(mc.crosshairTarget instanceof BlockHitResult hit)) return;
        BlockPos pos = hit.getBlockPos();

        if (placeOnRightClick.get() && canTriggerRightClickPlacement(pos)) {
            int slot = getCrystalHotbarSlot();
            if (slot != -1) {
                targetPos = pos;
                targetSlot = slot;
                blocked = false;
                event.cancel();
                return;
            }
        }

        if (!test.get()) return;
        int slot = getCrystalHotbarSlot();
        if (slot != -1 && targetPos == null && !needSync) {
            Item main = mc.player.getMainHandStack().getItem();
            Item offhand = mc.player.getOffHandStack().getItem();
            if ((!(main instanceof BlockItem) || main == Items.PLAYER_HEAD)
                    && (!(offhand instanceof BlockItem) || offhand == Items.PLAYER_HEAD)
                    && main != Items.END_CRYSTAL
                    && offhand != Items.END_CRYSTAL
                    && canPlaceCrystalOn(pos)) {
                targetPos = pos;
                targetSlot = slot;
                blocked = false;
                event.cancel();
                return;
            }
        }

        if (!mc.player.getItemCooldownManager().isCoolingDown(Items.END_CRYSTAL.getDefaultStack())) {
            if (mc.world.getBlockState(pos).isOf(Blocks.OBSIDIAN)
                    || mc.world.getBlockState(pos).isOf(Blocks.BEDROCK)) {
                if (!shouldSkipExplosionAt(pos)) scheduleCrystalExplosion(pos);
            }
        }
    }

    public void explodeInArea() {
        if (crystalArea == null || mc.player == null || mc.world == null || mc.interactionManager == null) return;
        List<EndCrystalEntity> crystals = mc.world.getEntitiesByClass(
                EndCrystalEntity.class, crystalArea.expand(0.25), entity -> true);
        if (crystals.isEmpty()) return;

        EndCrystalEntity crystal = crystals.getFirst();
        if (shouldSkipExplosion(crystal)) {
            crystalArea = null;
            crystalSearchTicks = 0;
            return;
        }
        rotateToCrystal(crystal);
        mc.interactionManager.attackEntity(mc.player, crystal);
        mc.player.swingHand(Hand.MAIN_HAND);
        crystalArea = null;
        crystalSearchTicks = 0;
    }

    public boolean shouldSkipExplosionAt(BlockPos pos) {
        return shouldSkipExplosionBox(new Box(pos.up()).expand(6.0));
    }

    public int getCrystalHotbarSlot() {
        ClientPlayerEntity player = mc.player;
        if (player == null) return -1;
        for (int slot = 0; slot < 9; slot++) {
            if (player.getInventory().getStack(slot).isOf(Items.END_CRYSTAL)) return slot;
        }
        return -1;
    }

    public void scheduleCrystalExplosion(BlockPos pos) {
        crystalArea = new Box(pos.up()).expand(0.5);
        crystalSearchTicks = 7;
    }

    private Vec3d getCrystalAimVector(Entity entity) {
        ClientPlayerEntity player = mc.player;
        if (player == null) return Vec3d.ZERO;
        Vec3d eyes = player.getEyePos();
        Vec3d entityEyes = entity.getEntityPos().add(0.0, entity.getEyeHeight(entity.getPose()), 0.0);
        double lerp = MathHelper.clamp(eyes.distanceTo(entityEyes) / 3.0, 0.0, 1.0);
        Box box = entity.getBoundingBox();
        double y = MathHelper.lerp(lerp, box.minY, MathHelper.clamp(eyes.y, box.minY, box.maxY));
        Vec3d point = new Vec3d(entity.getX(), y, entity.getZ());
        return point.subtract(eyes).normalize().multiply(eyes.distanceTo(entity.getEyePos()));
    }
}
