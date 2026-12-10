package vesence.module.impl.player;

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
import vesence.event.EventInit;
import vesence.event.lifecycle.ClientTickEvent;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.SliderSetting;

/**
 * Eats when health is low (ported from Phobia's AutoEat).
 * {@link #isEatingNow()} / {@link #shouldPauseAutomation()} let TriggerBot/Aura stand still while eating.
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
   /** Session the eating state belongs to; a bot/world switch discards it. */
   private Object activePlayer;
   private Object activeWorld;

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
      return eatingNow || module != null && module.enable && module.shouldStartEating();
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
      if (mc.player != activePlayer || mc.world != activeWorld) {
         // Another account/world is shown: drop the old state without touching its slot.
         activePlayer = mc.player;
         activeWorld = mc.world;
         eating = false;
         eatingNow = false;
         eatingHand = null;
         eatingTicks = 0;
         previousSlot = -1;
         if (mc.options != null) mc.options.useKey.setPressed(false);
      }
      if (mc.player == null || mc.world == null || mc.interactionManager == null
              || mc.getNetworkHandler() == null || mc.options == null) {
         eatingNow = false;
         return;
      }
      if (eating) {
         continueEating();
      } else {
         eatingNow = false;
         if (shouldStartEating()) startEating();
      }
   }

   private void startEating() {
      FoodChoice choice = bestFood();
      if (choice == null) return;
      if (choice.hotbarSlot() >= 0) {
         int selected = mc.player.getInventory().getSelectedSlot();
         if (selected != choice.hotbarSlot()) {
            previousSlot = selected;
            mc.player.getInventory().setSelectedSlot(choice.hotbarSlot());
            mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(choice.hotbarSlot()));
         }
      }
      ActionResult result = mc.interactionManager.interactItem(mc.player, choice.hand());
      if (!result.isAccepted()) {
         // Do not leave the use key held: it kept the player "using" an item and kept other
         // automation (TriggerBot) paused for no reason.
         mc.options.useKey.setPressed(false);
         restoreSlot();
         return;
      }
      eating = true;
      eatingNow = true;
      eatingHand = choice.hand();
      eatingTicks = 0;
      mc.options.useKey.setPressed(true);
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
      mc.options.useKey.setPressed(false);
      eating = false;
      eatingNow = false;
      eatingHand = null;
      eatingTicks = 0;
      restoreSlot();
   }

   private void resetState(boolean stopUsing) {
      if (mc.options != null) mc.options.useKey.setPressed(false);
      if (stopUsing && eating && mc.player != null && mc.interactionManager != null) {
         mc.interactionManager.stopUsingItem(mc.player);
      }
      restoreSlot();
      eating = false;
      eatingNow = false;
      eatingHand = null;
      eatingTicks = 0;
   }

   private boolean shouldStartEating() {
      return mc.player != null
              && !mc.player.isDead()
              && !mc.player.isUsingItem()
              && mc.player.getHungerManager().getFoodLevel() < 20
              && (mc.player.getHealth() <= healthThreshold.get().floatValue()
                  || mc.player.getHungerManager().getFoodLevel() <= hungerLevel.get().intValue())
              && bestFood() != null;
   }

   private FoodChoice bestFood() {
      int missing = 20 - mc.player.getHungerManager().getFoodLevel();
      List<FoodChoice> choices = new ArrayList<>();
      addChoice(choices, Hand.OFF_HAND, -1, mc.player.getOffHandStack(), missing, -0.35F);
      int selected = mc.player.getInventory().getSelectedSlot();
      addChoice(choices, Hand.MAIN_HAND, selected, mc.player.getMainHandStack(), missing, -0.2F);
      for (int slot = 0; slot < 9; slot++) {
         if (slot != selected) {
            addChoice(choices, Hand.MAIN_HAND, slot, mc.player.getInventory().getStack(slot), missing, 0.0F);
         }
      }
      return choices.stream().min(Comparator.comparingDouble(FoodChoice::score)).orElse(null);
   }

   private void addChoice(List<FoodChoice> choices, Hand hand, int slot, ItemStack stack, int missing, float bias) {
      if (!isSafeFood(stack)) return;
      FoodComponent food = stack.get(DataComponentTypes.FOOD);
      ConsumableComponent consumable = stack.get(DataComponentTypes.CONSUMABLE);
      if (food == null || consumable == null || !consumable.canConsume(mc.player, stack)) return;
      int wasted = Math.max(0, food.nutrition() - missing);
      float score = wasted * 100.0F - food.saturation() * 10.0F - food.nutrition() + bias;
      choices.add(new FoodChoice(hand, slot, stack, food, score));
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

   private record FoodChoice(Hand hand, int hotbarSlot, ItemStack stack, FoodComponent food, float score) {
   }
}
