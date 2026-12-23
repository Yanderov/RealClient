package realclient.utils.swap;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;

public class MovementBlocker {
   private boolean back;
   private static final MinecraftClient minecraftClient = MinecraftClient.getInstance();
   private boolean left;
   private boolean blocked;
   private boolean sprint;
   private boolean jump;
   private boolean saved = false;
   private boolean forward;
   private boolean right;

   public boolean isPlayerStopped(double var1) {
      if (minecraftClient.player == null) {
         return true;
      }

      double var3 = Math.abs(minecraftClient.player.getVelocity().x);
      double var5 = Math.abs(minecraftClient.player.getVelocity().z);
      return var3 < var1 && var5 < var1;
   }

   public void saveState() {
      if (minecraftClient.player != null) {
         this.forward = this.isKeyPressed(minecraftClient.options.forwardKey);
         this.back = this.isKeyPressed(minecraftClient.options.backKey);
         this.left = this.isKeyPressed(minecraftClient.options.leftKey);
         this.right = this.isKeyPressed(minecraftClient.options.rightKey);
         this.jump = this.isKeyPressed(minecraftClient.options.jumpKey);
         this.sprint = minecraftClient.player.isSprinting();
         this.saved = true;
      }
   }

   public void restoreFromCurrent() {
      minecraftClient.options.forwardKey.setPressed(this.isCurrentlyPressed(minecraftClient.options.forwardKey));
      minecraftClient.options.backKey.setPressed(this.isCurrentlyPressed(minecraftClient.options.backKey));
      minecraftClient.options.leftKey.setPressed(this.isCurrentlyPressed(minecraftClient.options.leftKey));
      minecraftClient.options.rightKey.setPressed(this.isCurrentlyPressed(minecraftClient.options.rightKey));
      minecraftClient.options.jumpKey.setPressed(this.isCurrentlyPressed(minecraftClient.options.jumpKey));
      this.blocked = false;
   }

   public void stopSprint() {
      if (minecraftClient.player != null && minecraftClient.player.isSprinting()) {
         minecraftClient.player.setSprinting(false);
      }
   }

   private boolean isCurrentlyPressed(KeyBinding var1) {
      return InputUtil.isKeyPressed(minecraftClient.getWindow(), InputUtil.fromTranslationKey(var1.getBoundKeyTranslationKey()).getCode());
   }

   public void restore() {
      if (this.saved) {
         minecraftClient.options.forwardKey.setPressed(this.forward && this.isCurrentlyPressed(minecraftClient.options.forwardKey));
         minecraftClient.options.backKey.setPressed(this.back && this.isCurrentlyPressed(minecraftClient.options.backKey));
         minecraftClient.options.leftKey.setPressed(this.left && this.isCurrentlyPressed(minecraftClient.options.leftKey));
         minecraftClient.options.rightKey.setPressed(this.right && this.isCurrentlyPressed(minecraftClient.options.rightKey));
         minecraftClient.options.jumpKey.setPressed(this.jump && this.isCurrentlyPressed(minecraftClient.options.jumpKey));
         this.blocked = false;
         this.saved = false;
      }
   }

   public void block() {
      if (minecraftClient.player != null) {
         minecraftClient.options.forwardKey.setPressed(false);
         minecraftClient.options.backKey.setPressed(false);
         minecraftClient.options.leftKey.setPressed(false);
         minecraftClient.options.rightKey.setPressed(false);
         minecraftClient.options.jumpKey.setPressed(false);
         this.blocked = true;
      }
   }

   public boolean isBlocked() {
      return this.blocked;
   }

   public void reset() {
      this.saved = false;
      this.blocked = false;
   }

   private boolean isKeyPressed(KeyBinding var1) {
      return var1.isPressed();
   }

   public MovementBlocker() {
      this.blocked = false;
   }
}
