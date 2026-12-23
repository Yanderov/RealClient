package realclient.module.impl.misc;
import realclient.utils.inventory.ItemCooldownTracker;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.hud.BossBarHud;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket.Mode;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.mixin.BossBarHudAccessor;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.utils.combat.ServerActionCoordinator;
import realclient.utils.player.InventoryActionUtil;
import realclient.utils.player.ServerAssistUseGuard;
import realclient.utils.rotation.impl.MoveComponent;
import realclient.utils.swap.InventoryUtils;

@IModule(name = "ElytraSwap", description = "Свап элитр и фейерверк по бинду", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public class ElytraSwap extends Module {
   private static final String MOVEMENT_OWNER = "ElytraSwap";

   private static final Set<net.minecraft.item.Item> CHESTPLATES = Set.of(
         Items.NETHERITE_CHESTPLATE, Items.DIAMOND_CHESTPLATE, Items.IRON_CHESTPLATE,
         Items.GOLDEN_CHESTPLATE, Items.CHAINMAIL_CHESTPLATE, Items.LEATHER_CHESTPLATE);

   private final BindSettings elytraBind      = new BindSettings("Бинд элитры", -1);
   private final BindSettings fireworkBind    = new BindSettings("Бинд фейерверка", -1);
   private final BooleanSetting autofly        = new BooleanSetting("Авто-взлёт", false);
   private final BooleanSetting bypassgrim     = new BooleanSetting("Обходить Grim", true);
   private final BooleanSetting bypassGround   = new BooleanSetting("Обходить Граунд", true);
   private final BooleanSetting syncInventoryWalk = new BooleanSetting("Sync InventoryWalk", true);
   private final BooleanSetting checkBossBar   = new BooleanSetting("Проверка BossBar", true);

   private boolean swapElytraQueued;
   private boolean useFirework;
   private int fwPhase;
   private int fwTicks;
   private int fwInvSlot = -1;
   private int fwHotbarSlot = -1;
   private int fwPrevSelected = -1;
   private boolean fwLockHeld;
   private boolean fwLockApplied;
   // Phased chestplate/elytra swap: one inventory click per tick under the server lock.
   // 0 = idle (bypassTicks may still be settling), 1 = target -> temp hotbar,
   // 2 = chest <-> temp hotbar, 3 = temp hotbar -> target slot (restore).
   private int swapPhase;
   private int swapTargetSlot = -1;
   private int swapTempHotbar = -1;
   private boolean swapDirectHotbar;
   private boolean swapClicked;
   private int bypassTicks;
   private int swapCooldown;
   private boolean sprintStopped;
   private boolean moveBlocked;
   private boolean wasElytraPressed;
   private boolean wasFireworkPressed;

   public ElytraSwap() {
      this.defaultEnabled = true;
      this.addSettings(this.elytraBind, this.fireworkBind, this.bypassgrim,
            this.bypassGround, this.syncInventoryWalk, this.checkBossBar);
   }

   @Override
   public void onEnable() {
      this.resetState();
      super.onEnable();
   }

   @Override
   public void onDisable() {
      this.resetState();
      super.onDisable();
   }

   private void resetState() {
      this.swapElytraQueued = false;
      this.useFirework = false;
      this.fwPhase = 0;
      this.fwTicks = 0;
      this.fwInvSlot = -1;
      this.fwHotbarSlot = -1;
      this.releaseFireworkLock();
      this.resetSwapPhases();
      this.swapCooldown = 0;
      this.wasElytraPressed = false;
      this.wasFireworkPressed = false;
      // Releases the movement stop + server lock and clears bypassTicks too.
      this.endBypassCleanup();
   }

   @EventInit
   public void onUpdate(EventUpdate event) {
      if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) {
         this.resetState();
         return;
      }

      this.checkBinds();
      if (this.swapCooldown > 0) {
         this.swapCooldown--;
      }

      if (this.bypassTicks > 0 || this.swapPhase > 0) {
         this.tickSwapPhases();
      } else {
         if (this.swapElytraQueued && this.swapCooldown <= 0) {
            if (!this.canPerformInventorySwap()) return;
            // Eating/drinking/bow charge in progress: an inventory click now cancels the
            // use on the server (the food never finishes) and desyncs the held stack.
            // Keep the swap queued and retry once the use ends.
            if (mc.player.isUsingItem()) return;
            if (ServerActionCoordinator.isCombatBlocked()
                  && !ServerActionCoordinator.isOwnedBy(ServerActionCoordinator.ELYTRA_SWAP)) {
               return;
            }
            if (!ServerActionCoordinator.tryAcquire(ServerActionCoordinator.ELYTRA_SWAP, 6)) return;
            if (this.bypassgrim.get()) {
               this.disableSprint();
               MoveComponent.acquireStop(MOVEMENT_OWNER);
               this.moveBlocked = true;
               this.bypassTicks = 2;
            } else {
               this.bypassTicks = 1;
            }

            this.swapElytraQueued = false;
         }

         if (this.useFirework) {
            if (!mc.player.isUsingItem()
                  && (mc.player.isGliding() || mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA))) {
               if (this.fwPhase == 0 && !this.startFirework()) {
                  this.sendError("No fireworks!");
               }
            }

            this.useFirework = false;
         }
         if (this.fwPhase > 0) {
            this.tickFirework();
         }

         if (false && this.autofly.get() && this.bypassTicks == 0) { // auto takeoff removed
            ItemStack chestStack = mc.player.getEquippedStack(EquipmentSlot.CHEST);
            if (chestStack.isOf(Items.ELYTRA)
                  && !mc.player.isTouchingWater()
                  && !mc.player.isInLava()
                  && mc.player.isOnGround()
                  && !mc.options.jumpKey.isPressed()) {
               mc.player.jump();
            } else if (chestStack.isOf(Items.ELYTRA) && this.isElytraUsable(chestStack)
                  && !mc.player.isGliding() && !mc.player.isOnGround()) {
               mc.player.startGliding();
               mc.player.networkHandler.sendPacket(new ClientCommandC2SPacket(mc.player, Mode.START_FALL_FLYING));
            }
         }
      }
   }

   private void checkBinds() {

      if (mc.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen) return;

      boolean elytraPressed = this.elytraBind.key != -1 && this.elytraBind.isPressed();
      if (elytraPressed && !this.wasElytraPressed) {
         this.swapElytraQueued = true;
      }
      this.wasElytraPressed = elytraPressed;

      boolean fireworkPressed = this.fireworkBind.key != -1 && this.fireworkBind.isPressed();
      if (fireworkPressed && !this.wasFireworkPressed) {
         this.useFirework = true;
      }
      this.wasFireworkPressed = fireworkPressed;

   }

   public void abortForEmergencyAction() {
      this.resetState();
   }

   private boolean canPerformInventorySwap() {
      return mc.player != null && mc.interactionManager != null
            && mc.getNetworkHandler() != null
            && mc.player.currentScreenHandler != null
            && mc.player.currentScreenHandler.syncId == 0;
   }

   /**
    * Picks the item to wear and arms the phased swap. For an item in the main inventory the
    * clicks are spread over three ticks (target -> temp hotbar -> chest -> restore) instead of
    * firing all three in one tick through hotbar slot 0: the single-tick chain was rolled back
    * by the server (same failure the firework path below already had to be split for), and using
    * slot 0 as the buffer shuffled whatever the player held there, eating included.
    */
   private boolean beginSwapPhases() {
      int slotElytra = this.findBestElytraSlot();
      int chestSlot = this.findBestChestplateSlot();
      boolean wearingElytra = mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA);
      boolean wearingChest = CHESTPLATES.contains(mc.player.getEquippedStack(EquipmentSlot.CHEST).getItem());

      boolean needChestplate = wearingElytra || !wearingChest;

      if (this.hasBossBar() && !wearingChest) {
         needChestplate = true;
      }

      int slot = needChestplate ? chestSlot : slotElytra;
      if (slot == -1) {
         this.sendError(needChestplate ? "No chestplate!" : "No elytra!");
         return false;
      }

      this.swapTargetSlot = slot;
      this.swapClicked = false;
      if (slot >= 0 && slot < 9) {
         this.swapDirectHotbar = true;
         this.swapTempHotbar = slot;
         this.swapPhase = 2;
      } else {
         this.swapDirectHotbar = false;
         this.swapTempHotbar = InventoryActionUtil.findBestTemporaryHotbarSlot();
         if (this.swapTempHotbar < 0) {
            this.swapTempHotbar = mc.player.getInventory().getSelectedSlot();
         }
         this.swapPhase = 1;
      }
      return true;
   }

   private void tickSwapPhases() {
      if (!ServerActionCoordinator.refresh(ServerActionCoordinator.ELYTRA_SWAP, 6)) {
         this.abortSwapPhases();
         return;
      }
      if (!this.canPerformInventorySwap()) {
         this.abortSwapPhases();
         return;
      }
      if (this.bypassgrim.get()) {
         MoveComponent.acquireStop(MOVEMENT_OWNER);
         this.moveBlocked = true;
      }
      mc.player.setSprinting(false);

      if (this.bypassTicks > 0) {
         this.bypassTicks--;
         if (this.bypassTicks == 0 && !this.beginSwapPhases()) {
            this.abortSwapPhases();
         }
         return;
      }

      switch (this.swapPhase) {
         case 1 -> {
            if (mc.player.isUsingItem()) {
               this.abortSwapPhases();
               return;
            }
            this.syncInventoryWalk();
            mc.interactionManager.clickSlot(0, this.swapTargetSlot, this.swapTempHotbar, SlotActionType.SWAP, mc.player);
            this.swapClicked = true;
            this.swapPhase = 2;
         }
         case 2 -> {
            if (!this.swapClicked && mc.player.isUsingItem()) {
               this.abortSwapPhases();
               return;
            }
            this.syncInventoryWalk();
            mc.interactionManager.clickSlot(0, 6, this.swapTempHotbar, SlotActionType.SWAP, mc.player);
            this.swapClicked = true;
            if (this.swapDirectHotbar) {
               this.finishSwapPhases();
            } else {
               this.swapPhase = 3;
            }
         }
         case 3 -> {
            this.syncInventoryWalk();
            mc.interactionManager.clickSlot(0, this.swapTargetSlot, this.swapTempHotbar, SlotActionType.SWAP, mc.player);
            this.finishSwapPhases();
         }
         default -> this.abortSwapPhases();
      }
   }

   private void finishSwapPhases() {
      if (mc.currentScreen == null && mc.getNetworkHandler() != null) {
         mc.getNetworkHandler().sendPacket(new CloseHandledScreenC2SPacket(0));
      }
      this.resetSwapPhases();
      this.swapCooldown = 1;
      this.endBypassCleanup();
   }

   private void abortSwapPhases() {
      // Mid-chain abort (item already in the temp hotbar slot): swap it back so the chest
      // slot and the temp hotbar slot end up as they were. Phase 3 abort only completes the
      // temp-slot restore; the chest slot already holds the new item either way.
      if (this.swapClicked && !this.swapDirectHotbar && this.swapPhase >= 2 && this.canPerformInventorySwap()) {
         this.syncInventoryWalk();
         mc.interactionManager.clickSlot(0, this.swapTargetSlot, this.swapTempHotbar, SlotActionType.SWAP, mc.player);
      }
      this.resetSwapPhases();
      this.endBypassCleanup();
   }

   private void resetSwapPhases() {
      this.swapPhase = 0;
      this.swapTargetSlot = -1;
      this.swapTempHotbar = -1;
      this.swapDirectHotbar = false;
      this.swapClicked = false;
   }

   private boolean hasBossBar() {
      if (!this.checkBossBar.get()) return false;
      try {
         BossBarHud bossBarHud = mc.inGameHud.getBossBarHud();
         Map<UUID, BossBar> bars = ((BossBarHudAccessor) (Object) bossBarHud).getBossBars();
         return bars != null && !bars.isEmpty();
      } catch (Exception ignored) {
         return false;
      }
   }

   private void syncInventoryWalk() {
      // ReallyWorld-style antikits cancel inventory clicks while the player is moving or
      // sprinting; tell the server about the stopped input right before each click.
      if (this.syncInventoryWalk.get()) {
         InventoryUtils.standStill();
      }
   }

   private void disableSprint() {
      if (this.sprintStopped) return;
      if (mc.player == null) return;
      mc.player.setSprinting(false);
      if (mc.options != null && mc.options.sprintKey != null) {
         mc.options.sprintKey.setPressed(false);
      }
      this.sprintStopped = true;
   }

   /**
    * Firework by bind, on the same legit flow as the elytra swap: take the ELYTRA_SWAP
    * server lock, stop movement, equip (select/swap), use on the next tick, restore under
    * the same lock. The old path did swap+use+swapback in a single tick, which the server
    * rolled back (firework in the main inventory never fired at all).
    */
   private boolean startFirework() {
      if (mc.player == null || mc.world == null || mc.interactionManager == null
            || mc.getNetworkHandler() == null || mc.currentScreen != null
            || !this.canPerformInventorySwap()) {
         return false;
      }

      if (this.bypassGround.get()) {
         mc.player.setSprinting(false);
         if (mc.options != null && mc.options.sprintKey != null) {
            mc.options.sprintKey.setPressed(false);
         }
      }

      if (this.isUsableFirework(mc.player.getOffHandStack())) {
         this.sendRawUse(Hand.OFF_HAND);
         return true;
      }
      this.fwPrevSelected = mc.player.getInventory().getSelectedSlot();
      int hotbar = realclient.utils.swap.InventoryUtils.findItemInHotbar(Items.FIREWORK_ROCKET);
      if (hotbar != -1 && this.isUsableFirework(mc.player.getInventory().getStack(hotbar))) {
         this.fwHotbarSlot = hotbar;
         this.fwInvSlot = -1;
      } else {
         int inventorySlot = -1;
         for (int slot = 9; slot < 36; slot++) {
            if (this.isUsableFirework(mc.player.getInventory().getStack(slot))) {
               inventorySlot = slot;
               break;
            }
         }
         if (inventorySlot == -1) return false;
         this.fwInvSlot = inventorySlot;
         this.fwHotbarSlot = -1;
      }
      this.fwPhase = 1;
      this.fwTicks = 0;
      return true;
   }

   private void tickFirework() {
      switch (this.fwPhase) {
         case 1 -> {
            // Acquire the lock + movement stop, wait a tick for the stop to apply, equip.
            if (this.fwLockHeld && !ServerActionCoordinator.isOwnedBy(ServerActionCoordinator.ELYTRA_SWAP)) {
               this.releaseFireworkLock();
               this.fwPhase = 0;
               return;
            }
            if (!this.fwLockHeld) {
               if (!ServerActionCoordinator.tryAcquire(ServerActionCoordinator.ELYTRA_SWAP, 5)) return;
               MoveComponent.acquireStop(MOVEMENT_OWNER);
               this.fwLockHeld = true;
               this.fwLockApplied = false;
               return;
            }
            if (!ServerActionCoordinator.refresh(ServerActionCoordinator.ELYTRA_SWAP, 5)) {
               this.releaseFireworkLock();
               this.fwPhase = 0;
               return;
            }
            if (!this.fwLockApplied) {
               this.fwLockApplied = true;
               return;
            }
            if (mc.currentScreen != null) {
               // Opening a screen must not hold the lock + movement stop forever (the lease
               // was refreshed every tick while waiting). Abort; nothing is equipped yet.
               this.releaseFireworkLock();
               this.fwPhase = 0;
               return;
            }
            if (this.fwHotbarSlot >= 0) {
               realclient.utils.swap.InventoryUtils.selectSlot(this.fwHotbarSlot);
            } else {
               realclient.utils.swap.InventoryUtils.swapHotbar(this.fwInvSlot, this.fwPrevSelected);
            }
            this.fwPhase = 2;
            this.fwTicks = 0;
         }
         case 2 -> {
            if (++this.fwTicks >= 1) {
               this.sendRawUse(Hand.MAIN_HAND);
               this.fwPhase = 3;
               this.fwTicks = 0;
            }
         }
         case 3 -> {
            if (++this.fwTicks >= 1) {
               if (this.fwHotbarSlot >= 0) {
                  realclient.utils.swap.InventoryUtils.selectSlot(this.fwPrevSelected);
               } else {
                  realclient.utils.swap.InventoryUtils.swapHotbar(this.fwInvSlot, this.fwPrevSelected);
                  realclient.utils.swap.InventoryUtils.selectSlot(this.fwPrevSelected);
               }
               this.releaseFireworkLock();
               this.fwPhase = 0;
               this.fwInvSlot = -1;
               this.fwHotbarSlot = -1;
            }
         }
         default -> this.fwPhase = 0;
      }
   }

   private void releaseFireworkLock() {
      if (this.fwLockHeld) {
         MoveComponent.releaseStop(MOVEMENT_OWNER);
         this.fwLockHeld = false;
         this.fwLockApplied = false;
      }
      if (ServerActionCoordinator.isOwnedBy(ServerActionCoordinator.ELYTRA_SWAP)) {
         ServerActionCoordinator.release(ServerActionCoordinator.ELYTRA_SWAP, 2);
      }
   }

   private void sendRawUse(Hand hand) {
      try (net.minecraft.client.network.PendingUpdateManager pending =
                   mc.world.getPendingUpdateManager().incrementSequence()) {
         mc.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket(
               hand, pending.getSequence(), mc.player.getYaw(), mc.player.getPitch()));
      }
      mc.player.swingHand(hand);
   }

   private int findUsableFireworkSlot() {
      for (int slot = 0; slot <= 35; slot++) {
         if (this.isUsableFirework(mc.player.getInventory().getStack(slot))) return slot;
      }
      return -1;
   }

   private boolean isUsableFirework(ItemStack stack) {
      return stack != null && stack.isOf(Items.FIREWORK_ROCKET)
            && !mc.player.getItemCooldownManager().isCoolingDown(stack)
            && !ItemCooldownTracker.isServerCooldownActive(stack);
   }

   private boolean interactFirework(Hand hand) {
      ActionResult result;
      try (ServerAssistUseGuard.Scope ignored = ServerAssistUseGuard.enter()) {
         result = mc.interactionManager.interactItem(mc.player, hand);
      }
      return result != ActionResult.FAIL;
   }

   private void restoreSprint() {
      if (!this.sprintStopped) return;
      this.sprintStopped = false;
      // disableSprint() forced the sprint binding off; re-sync it with the physical key so a
      // still-held sprint key works again instead of staying dead until re-pressed.
      try {
         if (mc.options != null && mc.options.sprintKey != null && mc.getWindow() != null) {
            int code = InputUtil.fromTranslationKey(mc.options.sprintKey.getBoundKeyTranslationKey()).getCode();
            mc.options.sprintKey.setPressed(InputUtil.isKeyPressed(mc.getWindow(), code));
         }
      } catch (Throwable ignored) {
      }
   }

   private void endBypassCleanup() {
      this.bypassTicks = 0;
      this.restoreSprint();
      if (this.moveBlocked) {
         MoveComponent.releaseStop(MOVEMENT_OWNER);
         this.moveBlocked = false;
      }
      if (ServerActionCoordinator.isOwnedBy(ServerActionCoordinator.ELYTRA_SWAP)) {
         ServerActionCoordinator.release(ServerActionCoordinator.ELYTRA_SWAP, 2);
      }
   }

   private boolean isElytraUsable(ItemStack stack) {
      return stack.getDamage() < stack.getMaxDamage() - 1;
   }

   private void sendError(String message) {
      realclient.utils.chat.ClientChat.error("ElytraSwap", message);
   }

   private int findBestElytraSlot() {
      if (mc.player == null) return -1;
      int bestSlot = -1;
      double bestScore = -1.0;
      for (int slot = 0; slot < 36; slot++) {
         ItemStack stack = mc.player.getInventory().getStack(slot);
         if (stack.getItem() == Items.ELYTRA && this.isElytraUsable(stack)) {
            int protection = getEnchantmentLevel(stack, Enchantments.PROTECTION);
            int unbreaking = getEnchantmentLevel(stack, Enchantments.UNBREAKING);
            int mending = getEnchantmentLevel(stack, Enchantments.MENDING);
            int maxDurability = stack.getMaxDamage();
            int currentDamage = stack.getDamage();
            double durabilityRatio = maxDurability == 0 ? 1.0 : (double) (maxDurability - currentDamage) / maxDurability;
            double score = protection * 100 + unbreaking * 10 + (mending > 0 ? 1 : 0) + durabilityRatio * 10.0;
            if (score > bestScore) {
               bestScore = score;
               bestSlot = slot;
            }
         }
      }
      return bestSlot;
   }

   private int findBestChestplateSlot() {
      if (mc.player == null) return -1;
      int bestSlot = -1;
      double bestScore = -1.0;
      for (int slot = 0; slot < 36; slot++) {
         ItemStack stack = mc.player.getInventory().getStack(slot);
         int priority = getChestplatePriority(stack.getItem());
         if (priority <= 0) continue;
         int protection = getEnchantmentLevel(stack, Enchantments.PROTECTION);
         int unbreaking = getEnchantmentLevel(stack, Enchantments.UNBREAKING);
         int mending = getEnchantmentLevel(stack, Enchantments.MENDING);
         int maxDamage = stack.getMaxDamage();
         int damage = stack.getDamage();
         double durabilityRatio = maxDamage == 0 ? 1.0 : (double) (maxDamage - damage) / maxDamage;
         double score = priority * 10000.0 + protection * 100.0 + unbreaking * 10.0 + (mending > 0 ? 1 : 0) + durabilityRatio * 10.0;
         if (score > bestScore) {
            bestScore = score;
            bestSlot = slot;
         }
      }
      return bestSlot;
   }

   private static int getChestplatePriority(net.minecraft.item.Item item) {
      if (item == Items.NETHERITE_CHESTPLATE) return 5;
      if (item == Items.DIAMOND_CHESTPLATE) return 4;
      if (item == Items.IRON_CHESTPLATE) return 3;
      if (item == Items.GOLDEN_CHESTPLATE) return 2;
      if (item == Items.CHAINMAIL_CHESTPLATE) return 2;
      if (item == Items.LEATHER_CHESTPLATE) return 1;
      return 0;
   }

   private static int getEnchantmentLevel(ItemStack stack, RegistryKey<Enchantment> enchantmentKey) {
      ItemEnchantmentsComponent enchantments = stack.getOrDefault(DataComponentTypes.ENCHANTMENTS, ItemEnchantmentsComponent.DEFAULT);
      for (RegistryEntry<Enchantment> enchantment : enchantments.getEnchantments()) {
         if (enchantment.matchesKey(enchantmentKey)) {
            return enchantments.getLevel(enchantment);
         }
      }
      return 0;
   }
}
