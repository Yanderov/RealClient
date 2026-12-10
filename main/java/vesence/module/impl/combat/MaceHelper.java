package vesence.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BindSettings;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.utils.notifications.Notifications;

/** MaceHelper ported from Astralix: throws a wind charge down, jumps and switches to the mace. */
@IModule(name = "MaceHelper", description = "Автоматическое использование булавы и заряда ветра", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public class MaceHelper extends Module {
   private enum Stage { IDLE, THROW, JUMP, MACE }

   private final BindSettings windChargeBind = new BindSettings("Бинд заряда ветра", -1);
   private final BooleanSetting autoSelectMace = new BooleanSetting("Автоматически брать булаву", true);
   private final SliderSetting jumpDelay = new SliderSetting("Задержка прыжка", 1.0, 0.0, 3.0, 1.0, false);

   private final BooleanSetting autoHit = new BooleanSetting("Авто-удар булавой", false);
   private final SliderSetting hitRange = (SliderSetting) new SliderSetting("Дистанция удара", 3.0, 2.0, 6.0, 0.1)
         .hidden(() -> !this.autoHit.get());
   private final SliderSetting minFall = (SliderSetting) new SliderSetting("Мин. высота падения", 2.0, 0.0, 10.0, 0.5)
         .hidden(() -> !this.autoHit.get());

   private final vesence.module.impl.combat.newreleon.aura.rotations.NEWSmoothAngle smooth =
         new vesence.module.impl.combat.newreleon.aura.rotations.NEWSmoothAngle();
   private boolean rotating;
   private boolean hitThisFall;

   private Stage stage = Stage.IDLE;
   private int timer;
   private int previousSlot = -1;
   private boolean keyWasDown;

   public MaceHelper() {
      this.addSettings(new Setting[]{windChargeBind, autoSelectMace, jumpDelay, autoHit, hitRange, minFall});
   }

   @Override
   public void onDisable() {
      stage = Stage.IDLE;
      keyWasDown = false;
      stopRotating();
      super.onDisable();
   }

   @EventInit
   public void onUpdate(EventUpdate event) {
      if (mc.player == null || mc.world == null || mc.interactionManager == null) {
         stage = Stage.IDLE;
         return;
      }

      boolean down = mc.currentScreen == null && windChargeBind.get() != -1 && windChargeBind.isPressed();
      if (down && !keyWasDown && stage == Stage.IDLE) {
         start();
      }
      keyWasDown = down;

      updateAutoHit();

      switch (stage) {
         case THROW -> {
            if (--timer > 0) return;
            throwCharge();
         }
         case JUMP -> {
            if (--timer > 0) return;
            if (mc.player.isOnGround()) mc.player.jump();
            stage = autoSelectMace.get() ? Stage.MACE : Stage.IDLE;
            timer = 1;
         }
         case MACE -> {
            if (--timer > 0) return;
            int mace = hotbarSlot(Items.MACE);
            if (mace != -1) mc.player.getInventory().setSelectedSlot(mace);
            stage = Stage.IDLE;
         }
         default -> { }
      }
   }

   /** While falling far enough: smooth silent aim at the nearest player in range and one mace hit per fall. */
   private void updateAutoHit() {
      if (mc.player.isOnGround() || mc.player.isTouchingWater()) hitThisFall = false;
      if (!autoHit.get() || hitThisFall || mc.currentScreen != null || mc.player.isUsingItem()
            || mc.player.getVelocity().y >= 0.0 || mc.player.fallDistance < minFall.get()) {
         stopRotating();
         return;
      }
      boolean holdingMace = mc.player.getMainHandStack().isOf(Items.MACE);
      int mace = holdingMace ? -1 : hotbarSlot(Items.MACE);
      if (!holdingMace && (mace == -1 || !autoSelectMace.get())) {
         stopRotating();
         return;
      }
      net.minecraft.entity.player.PlayerEntity target = null;
      double best = hitRange.get() + 2.0;
      net.minecraft.util.math.Vec3d eyes = mc.player.getEyePos();
      for (net.minecraft.entity.player.PlayerEntity other : mc.world.getPlayers()) {
         if (other == mc.player || !other.isAlive() || other.isSpectator()
               || vesence.utils.friends.FriendStorage.isFriend(other.getGameProfile().name())) continue;
         double distance = distanceTo(eyes, other.getBoundingBox());
         if (distance < best) {
            best = distance;
            target = other;
         }
      }
      if (target == null) {
         stopRotating();
         return;
      }
      if (!holdingMace) mc.player.getInventory().setSelectedSlot(mace);

      net.minecraft.util.math.Vec3d point = target.getBoundingBox().getCenter().subtract(eyes);
      var connection = vesence.module.impl.combat.newreleon.aura.NEWAngleConnection.INSTANCE;
      float yaw = (float) Math.toDegrees(Math.atan2(point.z, point.x)) - 90.0F;
      float pitch = (float) -Math.toDegrees(Math.atan2(point.y, Math.hypot(point.x, point.z)));
      float continuous = connection.getRotation().getYaw()
            + net.minecraft.util.math.MathHelper.wrapDegrees(yaw - connection.getRotation().getYaw());
      connection.rotateTo(new vesence.module.impl.combat.newreleon.aura.NEWAngle(continuous, pitch), 1,
            new vesence.module.impl.combat.newreleon.aura.NEWAngleConfig(smooth, true, true),
            vesence.module.impl.combat.newreleon.aura.util.NEWTaskPriority.MODULE_OVERRIDE, this);
      rotating = true;

      // the hit is checked with the angle the server already has
      net.minecraft.util.math.Vec3d look = connection.getServerAngle().toVector();
      boolean onTarget = target.getBoundingBox().expand(0.05)
            .raycast(eyes, eyes.add(look.multiply(hitRange.get()))).isPresent();
      if (onTarget && best <= hitRange.get() && mc.player.getMainHandStack().isOf(Items.MACE)) {
         mc.interactionManager.attackEntity(mc.player, target);
         mc.player.swingHand(Hand.MAIN_HAND);
         hitThisFall = true;
      }
   }

   private static double distanceTo(net.minecraft.util.math.Vec3d point, net.minecraft.util.math.Box box) {
      double x = Math.max(Math.max(box.minX - point.x, 0.0), point.x - box.maxX);
      double y = Math.max(Math.max(box.minY - point.y, 0.0), point.y - box.maxY);
      double z = Math.max(Math.max(box.minZ - point.z, 0.0), point.z - box.maxZ);
      return Math.sqrt(x * x + y * y + z * z);
   }

   private void stopRotating() {
      if (!rotating) return;
      rotating = false;
      vesence.module.impl.combat.newreleon.aura.NEWAngleConnection.INSTANCE.startReturning();
   }

   /** Movement keys relative to the silent yaw, so walking keeps the camera direction. */
   @EventInit(6)
   public void onInput(vesence.event.player.EventInput event) {
      if (!rotating || mc.player == null) return;
      float forward = event.getForward();
      float strafe = event.getStrafe();
      if (forward == 0.0F && strafe == 0.0F) return;
      float heading = mc.player.getYaw() - (float) Math.toDegrees(Math.atan2(strafe, forward));
      boolean[] keys = vesence.module.impl.combat.newreleon.aura.NEWTargetFollow.keys(heading,
            vesence.module.impl.combat.newreleon.aura.NEWAngleConnection.INSTANCE.getRotation().getYaw());
      event.setForward((keys[0] ? 1.0F : 0.0F) - (keys[1] ? 1.0F : 0.0F));
      event.setStrafe((keys[2] ? 1.0F : 0.0F) - (keys[3] ? 1.0F : 0.0F));
   }

   private void start() {
      int slot = hotbarSlot(Items.WIND_CHARGE);
      if (slot == -1) {
         Notifications.add("Заряд ветра не найден!", false);
         return;
      }
      ItemStack charge = mc.player.getInventory().getStack(slot);
      if (mc.player.getItemCooldownManager().isCoolingDown(charge)) {
         Notifications.add("Заряд ветра в кулдауне", false);
         return;
      }
      previousSlot = mc.player.getInventory().getSelectedSlot();
      mc.player.getInventory().setSelectedSlot(slot);
      stage = Stage.THROW;
      timer = 1;
   }

   private void throwCharge() {
      float pitch = mc.player.getPitch();
      mc.player.setPitch(90.0F);
      mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
      mc.player.swingHand(Hand.MAIN_HAND);
      mc.player.setPitch(pitch);
      Notifications.add("Заряд ветра успешно использован!", true);
      stage = Stage.JUMP;
      timer = Math.max(1, jumpDelay.get().intValue());
   }

   private int hotbarSlot(Item item) {
      for (int i = 0; i < 9; i++) {
         if (mc.player.getInventory().getStack(i).isOf(item)) return i;
      }
      return -1;
   }
}
