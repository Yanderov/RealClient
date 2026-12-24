package realclient.module.impl.player.autobp;

import net.minecraft.client.MinecraftClient;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;

public class Bp0470 {
    public static int f_0ZI4FjOKIC = -1;
    public static boolean f_0HoqjKt2sU;
    public static boolean f_pN0tFnwZF8;

    public static int a(Set set) {
        int var1 = -1;

        for (int var2 = 0; var2 < 36; var2++) {
            ItemStack var3 = MinecraftClient.getInstance().player.getInventory().getStack(var2);
            if (!var3.isEmpty() && !set.contains(var3.getItem()) && var3.isStackable() && var3.getCount() == 1) {
                if (a(var3.getItem())) {
                    return var2;
                }

                if (var1 < 0) {
                    var1 = var2;
                }
            }
        }

        if (var1 >= 0) {
            return var1;
        }

        int var6 = -1;
        int var7 = -1;

        for (int var4 = 0; var4 < 36; var4++) {
            ItemStack var5 = MinecraftClient.getInstance().player.getInventory().getStack(var4);
            if (!var5.isEmpty() && !set.contains(var5.getItem()) && var5.isStackable()) {
                if (a(var5.getItem())) {
                    return var4;
                }

                if (var5.getCount() > var7) {
                    var7 = var5.getCount();
                    var6 = var4;
                }
            }
        }

        return var6;
    }

    public static void a() {
        f_0ZI4FjOKIC = -1;
        f_0HoqjKt2sU = false;
        f_pN0tFnwZF8 = false;
    }

    public static int A() {
        if (MinecraftClient.getInstance().player == null) {
            return 0;
        }

        int var0 = 0;

        for (int var1 = 0; var1 < 36; var1++) {
            if (MinecraftClient.getInstance().player.getInventory().getStack(var1).isEmpty()) {
                var0++;
            }
        }

        return var0;
    }

    public static int a(ItemStack itemStack) {
        if (itemStack.isEmpty()) {
            return -1;
        }

        int var1 = -1;
        int var2 = -1;

        for (int var3 = 0; var3 < 36; var3++) {
            ItemStack var4 = MinecraftClient.getInstance().player.getInventory().getStack(var3);
            if (!var4.isEmpty() && ItemStack.areItemsEqual(var4, itemStack) && ItemStack.areItemsAndComponentsEqual(var4, itemStack) && var4.getCount() > var2) {
                var2 = var4.getCount();
                var1 = var3;
            }
        }

        return var1;
    }


    public static boolean a(Item item) {
        return item == Items.ARROW
            || item == Items.COBBLESTONE
            || item == Items.DIRT
            || item == Items.NETHERRACK
            || item == Items.WHEAT_SEEDS
            || item == Items.MELON_SEEDS
            || item == Items.PUMPKIN_SEEDS
            || item == Items.BEETROOT_SEEDS
            || item == Items.BONE_MEAL
            || item == Items.ANDESITE
            || item == Items.GRANITE
            || item == Items.DIORITE
            || item == Items.STONE;
    }

    public static boolean b() {
        return A() > 0;
    }

    public static boolean a(Item item, int i) {
        return A(item) >= i;
    }

    public static boolean a(Item... items) {
        if (MinecraftClient.getInstance().player == null) {
            return false;
        }

        if (b() && MinecraftClient.getInstance().player.currentScreenHandler.getCursorStack().isEmpty() && !f_0HoqjKt2sU && !f_pN0tFnwZF8) {
            a();
            return false;
        }

        if (MinecraftClient.getInstance().currentScreen != null) {
            MinecraftClient.getInstance().player.closeHandledScreen();
            return true;
        }

        HashSet var1 = new HashSet<>(Arrays.asList(items));
        A(var1);
        ItemStack var2 = MinecraftClient.getInstance().player.currentScreenHandler.getCursorStack();
        if (f_0HoqjKt2sU && !var2.isEmpty()) {
            int var3 = f_0ZI4FjOKIC;
            if (var3 < 0 || var3 > 35 || !MinecraftClient.getInstance().player.getInventory().getStack(var3).isEmpty()) {
                var3 = B();
            }

            if (var3 >= 0) {
                Bp0048.a(a(var3), 0, SlotActionType.PICKUP_ALL);
                f_0ZI4FjOKIC = var3;
                f_0HoqjKt2sU = false;
                f_pN0tFnwZF8 = true;
                return true;
            }

            f_0HoqjKt2sU = false;
            f_pN0tFnwZF8 = true;
        }

        if (f_pN0tFnwZF8 || !var2.isEmpty() && !f_0HoqjKt2sU) {
            var2 = MinecraftClient.getInstance().player.currentScreenHandler.getCursorStack();
            if (var2.isEmpty()) {
                a();
                return !b();
            }

            int var7 = f_0ZI4FjOKIC;
            if (var7 >= 0 && var7 <= 35) {
                ItemStack var8 = MinecraftClient.getInstance().player.getInventory().getStack(var7);
                if (!var8.isEmpty() && !a(var2, var7)) {
                    var7 = -1;
                }
            } else {
                var7 = -1;
            }

            if (var7 < 0) {
                var7 = a(var2);
            }

            if (var7 < 0) {
                var7 = B();
            }

            if (var7 < 0) {
                int var9 = a(Math.max(0, f_0ZI4FjOKIC));
                Bp0048.a(var9 >= 0 ? var9 : 36, 1, SlotActionType.THROW);
                a();
                return true;
            }

            Bp0048.a(a(var7), 0, SlotActionType.PICKUP);
            if (MinecraftClient.getInstance().player.currentScreenHandler.getCursorStack().isEmpty()) {
                a();
            } else {
                f_0ZI4FjOKIC = var7;
                f_pN0tFnwZF8 = true;
            }

            return true;
        } else {
            int var6 = b(var1);
            if (var6 >= 0) {
                f_0ZI4FjOKIC = var6;
                Bp0048.a(a(var6), 0, SlotActionType.PICKUP);
                if (MinecraftClient.getInstance().player.currentScreenHandler.getCursorStack().isEmpty()) {
                    a();
                    return true;
                } else {
                    f_0HoqjKt2sU = true;
                    return true;
                }
            } else {
                if (!b()) {
                    int var4 = a(var1);
                    if (var4 >= 0) {
                        Bp0048.a(a(var4), 1, SlotActionType.THROW);
                        return true;
                    }
                }

                a();
                return false;
            }
        }
    }

    public static int A(Item item) {
        if (MinecraftClient.getInstance().player != null && item != null) {
            int var1 = 0;

            for (int var2 = 0; var2 < 36; var2++) {
                ItemStack var3 = MinecraftClient.getInstance().player.getInventory().getStack(var2);
                if (!var3.isEmpty() && var3.getItem() == item) {
                    var1 += var3.getCount();
                }
            }

            ItemStack var4 = MinecraftClient.getInstance().player.getOffHandStack();
            if (!var4.isEmpty() && var4.getItem() == item) {
                var1 += var4.getCount();
            }

            return var1;
        } else {
            return 0;
        }
    }

    public static void A(Set set) {
        set.add(Items.IRON_SWORD);
        set.add(Items.LEATHER_HELMET);
        set.add(Items.LEATHER_CHESTPLATE);
        set.add(Items.LEATHER_LEGGINGS);
        set.add(Items.LEATHER_BOOTS);
        set.add(Items.FLINT_AND_STEEL);
        set.add(Items.BOW);
        set.add(Items.SHIELD);
        set.add(Items.FURNACE);
        set.add(Items.FLETCHING_TABLE);
        set.add(Items.CARTOGRAPHY_TABLE);
        set.add(Items.IRON_INGOT);
    }

    public static int b(Set set) {
        for (int var1 = 0; var1 < 36; var1++) {
            ItemStack var2 = MinecraftClient.getInstance().player.getInventory().getStack(var1);
            if (!var2.isEmpty() && var2.isStackable()) {
                for (int var3 = 0; var3 < 36; var3++) {
                    if (var1 != var3) {
                        ItemStack var4 = MinecraftClient.getInstance().player.getInventory().getStack(var3);
                        if (!var4.isEmpty() && ItemStack.areItemsEqual(var2, var4) && ItemStack.areItemsAndComponentsEqual(var2, var4)) {
                            return var2.getCount() >= var4.getCount() ? var1 : var3;
                        }
                    }
                }
            }
        }

        return -1;
    }

    public static boolean a(ItemStack itemStack, int i) {
        if (!itemStack.isEmpty() && i >= 0 && i <= 35) {
            ItemStack var2 = MinecraftClient.getInstance().player.getInventory().getStack(i);
            return !var2.isEmpty() && ItemStack.areItemsEqual(var2, itemStack) && ItemStack.areItemsAndComponentsEqual(var2, itemStack);
        } else {
            return false;
        }
    }

    public static int B() {
        for (int var0 = 0; var0 < 36; var0++) {
            if (MinecraftClient.getInstance().player.getInventory().getStack(var0).isEmpty()) {
                return var0;
            }
        }

        return -1;
    }

    public static int a(int i) {
        if (i < 0) {
            return -1;
        } else {
            return i < 9 ? 36 + i : i;
        }
    }
}
