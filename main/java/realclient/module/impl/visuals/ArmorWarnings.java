package realclient.module.impl.visuals;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import realclient.utils.lang.Lang;
import realclient.utils.notifications.Notifications;

/** Armor durability warnings ported from Astralix' EquipmentWarningsHud: low / critical / about to break / broken. */
public final class ArmorWarnings {
   private enum Level { NONE, LOW, CRITICAL, IMMINENT }

   private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
   private static final Map<EquipmentSlot, Level> LEVELS = new EnumMap<>(EquipmentSlot.class);
   private static final Map<EquipmentSlot, ItemStack> LAST = new EnumMap<>(EquipmentSlot.class);
   private static Object lastWorld;

   private ArmorWarnings() {
   }

   public static void tick(boolean enabled, float volume) {
      MinecraftClient mc = MinecraftClient.getInstance();
      if (mc.player == null || mc.world == null) {
         LEVELS.clear();
         LAST.clear();
         lastWorld = null;
         return;
      }
      if (lastWorld != mc.world) {
         LEVELS.clear();
         LAST.clear();
         lastWorld = mc.world;
      }
      if (!enabled) {
         LEVELS.clear();
         LAST.clear();
         return;
      }
      for (EquipmentSlot slot : SLOTS) {
         ItemStack stack = mc.player.getEquippedStack(slot);
         ItemStack previous = LAST.get(slot);
         if (stack.isEmpty()) {
            if (previous != null && !previous.isEmpty() && previous.isDamageable() && percent(previous) <= 30) {
               Notifications.add(previous.copy(), name(slot) + Lang.t(" сломан", " broke"), 6.0);
               beep(volume, 1.05F);
            }
            LEVELS.remove(slot);
            LAST.remove(slot);
            continue;
         }
         if (stack.isDamageable() && stack.getMaxDamage() > 0) {
            int percent = percent(stack);
            Level level = levelOf(percent);
            Level old = LEVELS.getOrDefault(slot, Level.NONE);
            if (level.ordinal() > old.ordinal()) {
               String text = switch (level) {
                  case LOW -> name(slot) + Lang.t(": осталось ", ": ") + percent + Lang.t("%", "% left");
                  case CRITICAL -> name(slot) + Lang.t(" почти сломан", " is almost broken");
                  case IMMINENT -> name(slot) + Lang.t(" вот-вот сломается", " is about to break");
                  default -> "";
               };
               Notifications.add(stack.copy(), text, level == Level.IMMINENT ? 5.5 : 4.0);
               if (level == Level.IMMINENT) beep(volume, 1.15F);
            }
            LEVELS.put(slot, level);
         } else {
            LEVELS.remove(slot);
         }
         if (previous == null || previous.getCount() != stack.getCount()
               || !ItemStack.areItemsAndComponentsEqual(previous, stack)) {
            LAST.put(slot, stack.copy());
         }
      }
   }

   private static void beep(float volume, float pitch) {
      MinecraftClient mc = MinecraftClient.getInstance();
      if (mc.player != null) {
         mc.player.playSound(SoundEvents.ENTITY_ITEM_BREAK.value(), MathHelper.clamp(volume * 0.65F, 0.08F, 0.65F), pitch);
      }
   }

   private static int percent(ItemStack stack) {
      float ratio = 1.0F - (float) stack.getDamage() / stack.getMaxDamage();
      return Math.round(MathHelper.clamp(ratio, 0.0F, 1.0F) * 100.0F);
   }

   private static Level levelOf(int percent) {
      if (percent <= 5) return Level.IMMINENT;
      if (percent <= 15) return Level.CRITICAL;
      return percent <= 30 ? Level.LOW : Level.NONE;
   }

   private static String name(EquipmentSlot slot) {
      return switch (slot) {
         case HEAD -> Lang.t("Helmet", "Helmet");
         case CHEST -> Lang.t("Chestplate", "Chestplate");
         case LEGS -> Lang.t("Leggings", "Leggings");
         case FEET -> Lang.t("Boots", "Boots");
         default -> Lang.t("Armor", "Armor");
      };
   }
}
