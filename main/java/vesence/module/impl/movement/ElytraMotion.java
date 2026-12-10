package vesence.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import vesence.event.EventInit;
import vesence.event.lifecycle.ClientTickEvent;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.module.impl.combat.newreleon.NEWAttackAura;
import vesence.utils.swap.InventoryUtils;
import vesence.utils.swap.MovementBlocker;

/** Stops the elytra flight next to the aura target and optionally fires rockets (Phobia ElytraMotion). */
@IModule(name = "ElytraMotion", description = "Останавливает элитры возле цели", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public final class ElytraMotion extends Module {
   private final MovementBlocker movementController = new MovementBlocker();
   private final SliderSetting attackDistance = new SliderSetting("Дистанция работы", 3.0, 0.1, 5.0, 0.1, false);
   private final BooleanSetting autoFirework = new BooleanSetting("Автоматический фейерверк", false)
         .description("Использовать фейерверк при преследовании цели");
   private long lastFireworkAt;
   private boolean frozen;

   public ElytraMotion() {
      addSettings(new Setting[]{attackDistance, autoFirework});
   }

   private void releaseMovement() {
      if (frozen) movementController.restoreFromCurrent();
      frozen = false;
   }

   private boolean useFirework() {
      int hotbar = InventoryUtils.findItemInHotbar(Items.FIREWORK_ROCKET);
      int selected = mc.player.getInventory().getSelectedSlot();
      if (hotbar >= 0) {
         InventoryUtils.selectSlotSilent(hotbar);
         InventoryUtils.sendUsePacket(Hand.MAIN_HAND);
         InventoryUtils.selectSlotSilent(selected);
         return true;
      }
      int inventory = InventoryUtils.findItemInInventory(Items.FIREWORK_ROCKET);
      if (inventory < 0) return false;
      InventoryUtils.swapHotbar(inventory, selected);
      InventoryUtils.sendUsePacket(Hand.MAIN_HAND);
      InventoryUtils.swapHotbar(inventory, selected);
      return true;
   }

   @EventInit
   public void onTick(ClientTickEvent event) {
      if (mc.player == null || mc.world == null || !mc.player.isGliding()) {
         releaseMovement();
         return;
      }
      NEWAttackAura aura = NEWAttackAura.getInstance();
      LivingEntity target = aura == null ? null : aura.getTarget();
      boolean near = target != null && target.isAlive() && !target.isGliding()
            && mc.player.distanceTo(target) < attackDistance.get();
      if (near) {
         if (!frozen) movementController.saveState();
         mc.options.forwardKey.setPressed(false);
         mc.player.setVelocity(0.0, 0.0, 0.0);
         frozen = true;
      } else {
         releaseMovement();
      }

      if (autoFirework.get() && target != null
            && System.nanoTime() - lastFireworkAt >= 500_000_000L && useFirework()) {
         lastFireworkAt = System.nanoTime();
      }
   }

   @Override
   public void onDisable() {
      releaseMovement();
      super.onDisable();
   }
}
