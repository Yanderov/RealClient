package realclient.module.impl.combat;

import java.util.ArrayDeque;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.math.Vec2f;
import realclient.event.EventInit;
import realclient.event.lifecycle.ClientTickEvent;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BindSettings;
import realclient.utils.chat.ClientChat;
import realclient.utils.friends.FriendStorage;
import realclient.module.impl.combat.aura.MathAngle;
import realclient.utils.rotation.impl.Rotation;
import realclient.utils.rotation.impl.URotations;
import realclient.utils.swap.InventoryUtils;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.block.BlockState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

@IModule(name = "WebTrap", description = "Traps the target in cobweb", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public class WebTrap extends Module {
   private final ArrayDeque<BlockPos> pendingPositions;
   private WebTrap.Placement placement;
   private PlayerEntity target;
   private final BindSettings webTrapBind = new BindSettings("WebTrap Bind", -1);
   private boolean bindWasPressed;
   private final realclient.module.api.setting.impl.ModeSetting trapMode = new realclient.module.api.setting.impl.ModeSetting(
         "Mode", "Multi (2 blocks)", "Single (under feet)", "Multi (2 blocks)");
   private final realclient.module.api.setting.impl.BooleanSetting fromInventory = new realclient.module.api.setting.impl.BooleanSetting(
         "Cobweb From Inventory", true).description("If no cobweb in hotbar, silently swaps it from inventory and swaps back");
   private int swappedInventorySlot = -1;
   private int swappedHotbarSlot = -1;
   private WebTrap.Stage stage;
   private int previousSlot;
   private Hand hand;

   /** True while a web trap is being built (CrystalAura yields to it). */
   public static boolean isRunning() {
      WebTrap trap = realclient.RealClient.get == null || realclient.RealClient.get.manager == null
              ? null : realclient.RealClient.get.manager.get(WebTrap.class);
      return trap != null && trap.enable && trap.stage != null && trap.stage != WebTrap.Stage.IDLE;
   }

   /** Alias used by CrystalAuraData handoff. */
   public static boolean isRunningStatic() {
      return isRunning();
   }

   /** Current trap target (handoff for CrystalAura). */
   public PlayerEntity targetPlayer() {
      return this.target;
   }

   private void prepareNextPlacement() {
      if (!this.isTargetValid()) {
         this.stage = WebTrap.Stage.RESTORE;
      } else {
         // Rebuild from the predicted hitbox every cycle: a running/jumping target leaves the
          // snapshot taken at bind time behind within a tick or two.
          this.pendingPositions.clear();
          this.pendingPositions.addAll(this.collectHitboxVolume(this.target));
          while (!this.pendingPositions.isEmpty()) {
            BlockPos var1 = this.pendingPositions.removeFirst();
            if (mc.world.getBlockState(var1).isReplaceable()) {
               this.placement = this.findPlacement(var1);
               if (this.placement != null) {
                  this.rotateTo(this.placement.hitVec());
                  this.stage = WebTrap.Stage.WAIT_ROTATION;
                  return;
               }
            }
         }

         this.stage = WebTrap.Stage.RESTORE;
      }
   }

   private void restoreAndClear() {
      if (this.swappedInventorySlot != -1 && mc.player != null && mc.interactionManager != null) {
         InventoryUtils.swapHotbar(this.swappedInventorySlot, this.swappedHotbarSlot);
      }
      this.swappedInventorySlot = -1;
      this.swappedHotbarSlot = -1;
      if (this.previousSlot != -1 && mc.player != null) {
         InventoryUtils.selectSlot(this.previousSlot);
      }

      this.clearState();
   }

   private Set<BlockPos> collectHitboxVolume(PlayerEntity var1) {
      var var2 = new LinkedHashSet(this.predictedFootprint(var1));

      if (!this.trapMode.is("Одиночный (под ноги)")) {
         for (BlockPos var9 : this.predictedFootprint(var1)) {
            var2.add(var9.up());
         }
      }

      return var2;
   }

   /** Where the target will be when the placement actually lands (rotation wait + place tick). */
   private Box predictedBox(PlayerEntity var1) {
      Vec3d vel = var1.getVelocity();
      return var1.getBoundingBox().offset(vel.x * 2.0, vel.y * 2.0, vel.z * 2.0);
   }

   private Set<BlockPos> predictedFootprint(PlayerEntity var1) {
      return this.collectFootprint(this.predictedBox(var1));
   }

   @EventInit
   public void onTick(ClientTickEvent var1) {
      boolean pressed = this.webTrapBind.isPressed();
      if (pressed && !this.bindWasPressed && mc.currentScreen == null
         && mc.player != null && mc.world != null && mc.interactionManager != null
         && this.stage == WebTrap.Stage.IDLE) {
         this.stage = WebTrap.Stage.REQUESTED;
      }
      this.bindWasPressed = pressed;

      if (this.stage != WebTrap.Stage.IDLE) {
         if (mc.player != null && mc.world != null && mc.interactionManager != null) {
            switch (this.stage) {
               case REQUESTED:
                  this.initializeTrap();
                  break;
               case PREPARE_PLACEMENT:
                  this.prepareNextPlacement();
                  break;
               case WAIT_ROTATION:
                  this.stage = WebTrap.Stage.READY_TO_PLACE;
                  break;
               case READY_TO_PLACE:
                  this.placePrepared();
                  break;
               case RESTORE:
                  this.restoreAndClear();
            }
         } else {
            this.restoreAndClear();
         }
      }
   }

   private WebTrap.Placement findPlacement(BlockPos var1) {
      for (Direction var5 : Direction.values()) {
         BlockPos var6 = var1.offset(var5);
         BlockState var7 = mc.world.getBlockState(var6);
         if (this.isUsableSupport(var7)) {
            Direction var8 = var5.getOpposite();
            Vec3d var9 = Vec3d.ofCenter(var6).add(Vec3d.of(var8.getVector()).multiply(0.5));
            if (this.isWithinReach(var9) && this.isFaceVisible(var6, var8)) {
               return new WebTrap.Placement(var1.toImmutable(), var6.toImmutable(), var9, new BlockHitResult(var9, var8, var6, false));
            }
         }
      }

      return null;
   }

   private void clearState() {
      this.stage = WebTrap.Stage.IDLE;
      this.target = null;
      this.placement = null;
      this.pendingPositions.clear();
      this.hand = Hand.MAIN_HAND;
      this.previousSlot = -1;
   }

   private PlayerEntity findNearestTarget() {
      return mc.world
         .getPlayers()
         .stream()
         .filter(var0 -> var0 != mc.player)
         .filter(LivingEntity::isAlive)
         .filter(var0 -> !FriendStorage.isFriend(var0.getName().getString()))
         .filter(var0 -> !realclient.module.impl.combat.aura.AntiBot.isBotEntity(var0))
         .filter(var0 -> mc.player.distanceTo(var0) <= 5.0)
         .min(Comparator.comparingDouble(mc.player::distanceTo))
         .orElse(null);
   }

   private void placePrepared() {
      if (this.placement != null && this.isTargetValid() && mc.player.getStackInHand(this.hand).isOf(Items.COBWEB)) {
         var var1 = this.collectHitboxVolume(this.target);
         if (!var1.contains(this.placement.placePos())) {
            this.placement = null;
            this.stage = WebTrap.Stage.PREPARE_PLACEMENT;
            this.prepareNextPlacement();
         } else {
            BlockState var2 = mc.world.getBlockState(this.placement.placePos());
            BlockState var3 = mc.world.getBlockState(this.placement.supportPos());
            if (var2.isReplaceable()
               && this.isUsableSupport(var3)
               && this.isWithinReach(this.placement.hitVec())
               && this.isFaceVisible(this.placement.supportPos(), this.placement.hitResult().getSide())) {
               mc.interactionManager.interactBlock(mc.player, this.hand, this.placement.hitResult());
               mc.player.swingHand(this.hand);
            }

            this.placement = null;
            this.stage = WebTrap.Stage.PREPARE_PLACEMENT;
            this.prepareNextPlacement();
         }
      } else {
         this.stage = WebTrap.Stage.RESTORE;
      }
   }

   public WebTrap() {
      
      this.pendingPositions = new ArrayDeque<>();
      this.stage = WebTrap.Stage.IDLE;
      this.hand = Hand.MAIN_HAND;
      this.previousSlot = -1;
      this.addSettings(new Setting[]{this.trapMode, this.fromInventory, this.webTrapBind});
   }

   private boolean isFaceVisible(BlockPos var1, Direction var2) {
      Vec3d var3 = mc.player.getEyePos();
      double var4 = 1.0E-4;

      return switch (var2) {
         case NORTH -> var3.z <= var1.getZ() + var4;
         case SOUTH -> var3.z >= var1.getZ() + 1.0 - var4;
         case WEST -> var3.x <= var1.getX() + var4;
         case EAST -> var3.x >= var1.getX() + 1.0 - var4;
         case DOWN -> var3.y <= var1.getY() + var4;
         case UP -> var3.y >= var1.getY() + 1.0 - var4;
      };
   }

   private boolean isWithinReach(Vec3d var1) {
      double var2 = mc.player.getBlockInteractionRange();
      return mc.player.getEyePos().squaredDistanceTo(var1) <= var2 * var2;
   }

   private boolean isTargetValid() {
      // The target may run or jump away from the bind-time snapshot; track the predicted
      // position instead of requiring the current footprint to stay inside the anchor one.
      return this.target != null && this.target.isAlive()
            && !(mc.player.distanceTo(this.target) > 6.0)
            && !this.predictedFootprint(this.target).isEmpty();
   }

   private void rotateTo(Vec3d var1) {
      var angle = MathAngle.fromTo(mc.player.getEyePos(), var1);
      URotations.update(new Rotation(angle.getYaw(), angle.getPitch()), 360, 360, 360, 360, 1, 2, false);
   }

   private Set<BlockPos> collectFootprint(PlayerEntity var1) {
      return this.collectFootprint(var1.getBoundingBox());
   }

   private Set<BlockPos> collectFootprint(Box var2) {
      int var3 = MathHelper.floor(var2.minX + 1.0E-5);
      int var4 = MathHelper.floor(var2.maxX - 1.0E-5);
      int var5 = MathHelper.floor(var2.minZ + 1.0E-5);
      int var6 = MathHelper.floor(var2.maxZ - 1.0E-5);
      int var7 = MathHelper.floor(var2.minY + 1.0E-5);
      var var8 = new LinkedHashSet();

      for (int var9 = var3; var9 <= var4; var9++) {
         for (int var10 = var5; var10 <= var6; var10++) {
            var8.add(new BlockPos(var9, var7, var10));
         }
      }

      return var8;
   }

   private void initializeTrap() {
      this.target = this.findNearestTarget();
      if (this.target == null) {
         ClientChat.info("WebTrap", "No target found for WebTrap");
         this.clearState();
      } else {
         this.pendingPositions.addAll(this.collectHitboxVolume(this.target));
         if (this.pendingPositions.isEmpty()) {
            ClientChat.info("WebTrap", "No free blocks for WebTrap");
            this.clearState();
         } else {
            if (mc.player.getOffHandStack().isOf(Items.COBWEB)) {
               this.hand = Hand.OFF_HAND;
            } else {
               int var1 = InventoryUtils.findItemInHotbar(Items.COBWEB);
               if (var1 == -1 && this.fromInventory.get()) {
                  int inventorySlot = InventoryUtils.findItemInInventory(Items.COBWEB);
                  if (inventorySlot != -1 && mc.player.currentScreenHandler.syncId == 0) {
                     var1 = mc.player.getInventory().getSelectedSlot();
                     InventoryUtils.swapHotbar(inventorySlot, var1);
                     this.swappedInventorySlot = inventorySlot;
                     this.swappedHotbarSlot = var1;
                  }
               }
               if (var1 == -1) {
                  ClientChat.info("WebTrap", "Cobweb not found in hotbar or inventory");
                  this.clearState();
                  return;
               }

               this.hand = Hand.MAIN_HAND;
               int var2 = mc.player.getInventory().getSelectedSlot();
               if (var2 != var1) {
                  this.previousSlot = var2;
                  InventoryUtils.selectSlot(var1);
               }
            }

            this.stage = WebTrap.Stage.PREPARE_PLACEMENT;
            this.prepareNextPlacement();
         }
      }
   }

   @Override
   public void onDisable() {
      this.restoreAndClear();
      super.onDisable();
   }

   private boolean isUsableSupport(BlockState var1) {
      return !var1.isAir() && var1.getFluidState().isEmpty() && !var1.isReplaceable();
   }

   public record Placement(BlockPos placePos, BlockPos supportPos, Vec3d hitVec, BlockHitResult hitResult) {
   }

   public enum Stage {
      IDLE,
      REQUESTED,
      PREPARE_PLACEMENT,
      WAIT_ROTATION,
      READY_TO_PLACE,
      RESTORE;
   }
}
