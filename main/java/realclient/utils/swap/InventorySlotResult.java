package realclient.utils.swap;

import net.minecraft.item.ItemStack;

public record InventorySlotResult(int slot, boolean found, ItemStack stack) {
   private static final InventorySlotResult NOT_FOUND = new InventorySlotResult(-1, false, ItemStack.EMPTY);

   public boolean isHotbar() {
      return this.slot >= 0 && this.slot < 9;
   }

   public int toScreenSlot() {
      return this.slot < 9 ? this.slot + 36 : this.slot;
   }

   public static InventorySlotResult notFound() {
      return NOT_FOUND;
   }

   public static InventorySlotResult of(int var0, ItemStack var1) {
      return new InventorySlotResult(var0, true, var1);
   }
}
