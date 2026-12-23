package realclient.module.impl.player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ConsumableComponent;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import realclient.event.EventInit;
import realclient.event.lifecycle.ClientTickEvent;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.utils.inventory.ItemCooldownTracker;
import realclient.module.impl.movement.guimove.GuiKeys;
import realclient.utils.player.InventoryActionUtil;
import realclient.utils.player.ServerAssistUseGuard;

/**
 * Eats when health is low (ported from Silent's AutoEat).
 * {@link #isEatingNow()} / {@link #shouldPauseAutomation()} let TriggerBot/Aura stand still while eating.
 *
 * <p>Start is phased like the other inventory actions: switching the selected slot (or swapping
 * food in from the main inventory) happens one tick, the use itself on a later tick. Doing both
 * in one tick got the use rolled back, and the retry loop used to clear the use binding every
 * tick, which killed even manual hold-to-eat: a physically held right mouse button does not
 * re-fire a press event, so once cleared it stayed cleared until re-pressed.
 */
@IModule(name = "AutoEat", description = "Ест при низком здоровье или голоде", category = Category.PVE, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoEat extends Module {
   private static AutoEat instance;
   private static volatile boolean eatingNow;

   private final SliderSetting healthThreshold = new SliderSetting("Здоровье", 12.0, 1.0, 20.0, 1.0, false);
   /** Kept from the previous AutoEat: eat whenever the hunger bar drops to this level. */
   public static final SliderSetting hungerLevel = new SliderSetting("Уровень голода", 14.0, 1.0, 20.0, 1.0, false);

   private Hand eatingHand;
   private boolean eating;
   private int previousSlot = -1;
   private int eatingTicks;
   /**
    * Live eating state belongs to stateOwner; other sessions park theirs in savedStates.
    * Foreground and background bots tick this module alternately: one shared state that
    * resets on every identity flip cancelled eating on both sides (food stopped eating
    * right after switching to a bot).
    */
   private Object stateOwner;
   private final java.util.Map<Object, EatSnapshot> savedStates = new java.util.IdentityHashMap<>();

   private record EatSnapshot(boolean eating, boolean pendingInteract, FoodChoice pendingChoice,
                              int previousSlot, int eatingTicks, int swapBackInvSlot,
                              int swapBackTempSlot, int retryCooldown, Hand eatingHand) {
   }

   private EatSnapshot snapshot() {
      return new EatSnapshot(eating, pendingInteract, pendingChoice, previousSlot, eatingTicks,
              swapBackInvSlot, swapBackTempSlot, retryCooldown, eatingHand);
   }

   private void applySnapshot(EatSnapshot s) {
      eating = s != null && s.eating();
      pendingInteract = s != null && s.pendingInteract();
      pendingChoice = s != null ? s.pendingChoice() : null;
      previousSlot = s != null ? s.previousSlot() : -1;
      eatingTicks = s != null ? s.eatingTicks() : 0;
      swapBackInvSlot = s != null ? s.swapBackInvSlot() : -1;
      swapBackTempSlot = s != null ? s.swapBackTempSlot() : -1;
      retryCooldown = s != null ? s.retryCooldown() : 0;
      eatingHand = s != null ? s.eatingHand() : null;
   }

   private void swapSessionState() {
      Object player = mc.player;
      if (player == null || player == stateOwner) return;
      if (stateOwner != null) {
         boolean wasActive = eating || pendingInteract;
         savedStates.put(stateOwner, snapshot());
         if (wasActive) restoreUseKeyPhysical();
      }
      applySnapshot(savedStates.get(player));
      stateOwner = player;
      eatingNow = false;
   }
   /** Slot was switched (or food swapped in) a tick ago; the use itself is due now. */
   private boolean pendingInteract;
   private FoodChoice pendingChoice;
   /** Main-inventory food currently swapped into a hotbar slot and due to go back. */
   private int swapBackInvSlot = -1;
   private int swapBackTempSlot = -1;
   /** Ticks to wait before retrying after a rejected use start. */
   private int retryCooldown;

   public AutoEat() {
      instance = this;
      addSettings(new Setting[]{healthThreshold, hungerLevel});
   }

   public static AutoEat getInstance() {
      return instance;
   }

   /** True while an eating action is in progress. */
   public static boolean isEatingNow() {
      return eatingNow;
   }

   /** True when other automation should wait: eating, or about to start eating. */
   public static boolean shouldPauseAutomation() {
      AutoEat module = instance;
      return eatingNow || module != null && module.enable
            && (module.pendingInteract || module.shouldStartEating());
   }

   @Override
   public void onEnable() {
      resetState(false);
      super.onEnable();
   }

   @Override
   public void onDisable() {
      resetState(true);
      super.onDisable();
   }

   @EventInit
   public void onTick(ClientTickEvent event) {
      swapSessionState();
      if (mc.player == null || mc.world == null || mc.interactionManager == null
              || mc.getNetworkHandler() == null || mc.options == null) {
         eatingNow = false;
         return;
      }
      if (retryCooldown > 0) retryCooldown--;
      if (eating) {
         continueEating();
      } else if (pendingInteract) {
         doPendingInteract();
      } else {
         eatingNow = false;
         if (retryCooldown <= 0 && shouldStartEating()) startEating();
      }
   }

   private void startEating() {
      FoodChoice choice = bestFood();
      if (choice == null) return;
      if (mc.currentScreen != null) return;

      boolean switched = false;
      int selected = mc.player.getInventory().getSelectedSlot();
      if (choice.inventorySlot() >= 0) {
         int tempSlot = InventoryActionUtil.findBestTemporaryHotbarSlot();
         if (tempSlot < 0) return;
         previousSlot = selected;
         if (!InventoryActionUtil.swapWithHotbar(choice.inventorySlot(), tempSlot)) {
            previousSlot = -1;
            return;
         }
         swapBackInvSlot = choice.inventorySlot();
         swapBackTempSlot = tempSlot;
         InventoryActionUtil.selectSlot(tempSlot);
         switched = true;
      } else if (choice.hotbarSlot() >= 0 && selected != choice.hotbarSlot()) {
         previousSlot = selected;
         InventoryActionUtil.selectSlot(choice.hotbarSlot());
         switched = true;
      }

      if (switched) {
         // Slot change first, use on the next tick (same-tick switch+use was rolled back).
         pendingChoice = choice;
         pendingInteract = true;
         return;
      }
      doInteract(choice);
   }

   private void doPendingInteract() {
      FoodChoice choice = pendingChoice;
      if (choice == null || mc.currentScreen != null
            || mc.player.getHungerManager().getFoodLevel() >= 20
            || !isSafeFood(mc.player.getStackInHand(choice.hand()))) {
         cancelPending();
         return;
      }
      doInteract(choice);
   }

   private void doInteract(FoodChoice choice) {
      pendingInteract = false;
      pendingChoice = null;
      // Hold the use binding before the use call, like a physical right mouse button would:
      // vanilla stops the item use on the next tick if the binding reads released.
      mc.options.useKey.setPressed(true);
      ActionResult result;
      try (ServerAssistUseGuard.Scope ignored = ServerAssistUseGuard.enter()) {
         result = mc.interactionManager.interactItem(mc.player, choice.hand());
      }
      if (!result.isAccepted()) {
         // Never leave the binding forced: hand it back to the physical key state instead of
         // clearing it, so a manually held right mouse button keeps working.
         restoreUseKeyPhysical();
         retryCooldown = 3;
         cleanupAfterStart();
         return;
      }
      eating = true;
      eatingNow = true;
      eatingHand = choice.hand();
      eatingTicks = 0;
   }

   private void continueEating() {
      eatingNow = true;
      eatingTicks++;
      mc.options.useKey.setPressed(true);
      if (mc.player.isUsingItem()) {
         ItemStack active = mc.player.getActiveItem();
         if (isSafeFood(active) && (eatingHand == null || mc.player.getActiveHand() == eatingHand)) {
            return;
         }
      } else if (eatingTicks <= 3) {
         return;
      }
      finishEating();
   }

   private void finishEating() {
      eating = false;
      eatingNow = false;
      eatingHand = null;
      eatingTicks = 0;
      cleanupAfterStart();
      restoreUseKeyPhysical();
   }

   private void cancelPending() {
      pendingInteract = false;
      pendingChoice = null;
      retryCooldown = 3;
      cleanupAfterStart();
   }

   /** Swaps main-inventory food back and restores the previously selected hotbar slot. */
   private void cleanupAfterStart() {
      if (swapBackInvSlot >= 0 && swapBackTempSlot >= 0) {
         InventoryActionUtil.swapWithHotbar(swapBackInvSlot, swapBackTempSlot);
         swapBackInvSlot = -1;
         swapBackTempSlot = -1;
      }
      restoreSlot();
   }

   private void resetState(boolean stopUsing) {
      swapSessionState();
      boolean wasActive = eating || pendingInteract;
      if (stopUsing && eating && mc.player != null && mc.interactionManager != null) {
         mc.interactionManager.stopUsingItem(mc.player);
      }
      if (wasActive) {
         cleanupAfterStart();
         restoreUseKeyPhysical();
      } else {
         restoreSlot();
      }
      eating = false;
      eatingNow = false;
      eatingHand = null;
      eatingTicks = 0;
      pendingInteract = false;
      pendingChoice = null;
      retryCooldown = 0;
      if (stateOwner != null) savedStates.put(stateOwner, snapshot());
   }

   /** Hands the use binding back to whatever the physical key/mouse button is doing. */
   private void restoreUseKeyPhysical() {
      if (mc.options == null || mc.options.useKey == null) return;
      try {
         mc.options.useKey.setPressed(GuiKeys.isHeld(mc.options.useKey));
      } catch (Throwable ignored) {
         mc.options.useKey.setPressed(false);
      }
   }

   private boolean shouldStartEating() {
      return mc.player != null
              && !mc.player.isDead()
              && !mc.player.isUsingItem()
              && retryCooldown <= 0
              && mc.player.getHungerManager().getFoodLevel() < 20
              && (mc.player.getHealth() <= healthThreshold.get().floatValue()
                  || mc.player.getHungerManager().getFoodLevel() <= hungerLevel.get().intValue())
              && bestFood() != null;
   }

   private FoodChoice bestFood() {
      int missing = 20 - mc.player.getHungerManager().getFoodLevel();
      List<FoodChoice> choices = new ArrayList<>();
      addChoice(choices, Hand.OFF_HAND, -1, -1, mc.player.getOffHandStack(), missing, -0.35F);
      int selected = mc.player.getInventory().getSelectedSlot();
      addChoice(choices, Hand.MAIN_HAND, selected, -1, mc.player.getMainHandStack(), missing, -0.2F);
      for (int slot = 0; slot < 9; slot++) {
         if (slot != selected) {
            addChoice(choices, Hand.MAIN_HAND, slot, -1, mc.player.getInventory().getStack(slot), missing, 0.0F);
         }
      }
      for (int slot = 9; slot < 36; slot++) {
         addChoice(choices, Hand.MAIN_HAND, -1, slot, mc.player.getInventory().getStack(slot), missing, 5.0F);
      }
      return choices.stream().min(Comparator.comparingDouble(FoodChoice::score)).orElse(null);
   }

   private void addChoice(List<FoodChoice> choices, Hand hand, int hotbarSlot, int inventorySlot,
                          ItemStack stack, int missing, float bias) {
      if (!isSafeFood(stack)) return;
      FoodComponent food = stack.get(DataComponentTypes.FOOD);
      ConsumableComponent consumable = stack.get(DataComponentTypes.CONSUMABLE);
      if (food == null || consumable == null || !consumable.canConsume(mc.player, stack)) return;
      // The interact prediction refuses items on cooldown, so offering one only spins the
      // retry loop (and used to clear the use binding while doing so).
      if (mc.player.getItemCooldownManager().isCoolingDown(stack)
            || ItemCooldownTracker.isServerCooldownActive(stack)) return;
      int wasted = Math.max(0, food.nutrition() - missing);
      float score = wasted * 100.0F - food.saturation() * 10.0F - food.nutrition() + bias;
      choices.add(new FoodChoice(hand, hotbarSlot, inventorySlot, stack, food, score));
   }

   private boolean isSafeFood(ItemStack stack) {
      if (stack == null || stack.isEmpty()
              || stack.get(DataComponentTypes.FOOD) == null || stack.get(DataComponentTypes.CONSUMABLE) == null) {
         return false;
      }
      return !stack.isOf(Items.ROTTEN_FLESH)
              && !stack.isOf(Items.SPIDER_EYE)
              && !stack.isOf(Items.POISONOUS_POTATO)
              && !stack.isOf(Items.PUFFERFISH)
              && !stack.isOf(Items.CHORUS_FRUIT);
   }

   private void restoreSlot() {
      if (previousSlot >= 0 && previousSlot <= 8 && mc.player != null && mc.getNetworkHandler() != null) {
         mc.player.getInventory().setSelectedSlot(previousSlot);
         mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(previousSlot));
      }
      previousSlot = -1;
   }

   private record FoodChoice(Hand hand, int hotbarSlot, int inventorySlot, ItemStack stack, FoodComponent food, float score) {
   }
}
