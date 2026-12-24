package realclient.module.impl.player.autobp;

import net.minecraft.client.MinecraftClient;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.CraftingScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;

public class Bp0405 {
    public static int f_0eOwlobIGZ;
    public static int f_vW3iMDMryh;
    public static boolean f_Thw4DiuS6O;
    public static int f_N5Kdm74Cha;
    public static int f_MtvOOrqdDp;
    public static int f_Ov1bo9fuyi;
    public static int f_qSPsLBK7WH;
    public static int f_8JH5CPAnjI = -1;
    public static boolean f_lCFa0ZEzVM;
    public static int f_OFs7rc5z0A = -1;
    public static int f_uahlP515BT;
    public static int f_o6k9Hafypw;
    public static int f_4AsILW87Kh;


    public static int a(ScreenHandler screenHandler, ItemStack itemStack, int i, int j) {
        if (itemStack.isEmpty()) {
            return -1;
        }

        int var4 = -1;
        int var5 = 0;

        for (int var6 = i; var6 <= j; var6++) {
            ItemStack var7 = screenHandler.getSlot(var6).getStack();
            if (!var7.isEmpty() && a(var7, itemStack) && var7.getCount() < var7.getMaxCount() && var7.getCount() >= var5) {
                var5 = var7.getCount();
                var4 = var6;
            }
        }

        return var4;
    }

    public static boolean a(ScreenHandler screenHandler, int i, int j) {
        if (MinecraftClient.getInstance().player != null && screenHandler != null) {
            ItemStack var3 = MinecraftClient.getInstance().player.currentScreenHandler.getCursorStack();
            if (f_Thw4DiuS6O && !var3.isEmpty()) {
                int var4 = f_8JH5CPAnjI;
                if (var4 < i || var4 > j || var4 >= screenHandler.slots.size() || !screenHandler.getSlot(var4).getStack().isEmpty()) {
                    var4 = A(screenHandler, i, j);
                }

                if (var4 != -1) {
                    a(screenHandler, var4, 0, SlotActionType.PICKUP_ALL);
                    f_8JH5CPAnjI = var4;
                    f_Thw4DiuS6O = false;
                    f_lCFa0ZEzVM = true;
                    return true;
                }

                f_Thw4DiuS6O = false;
                f_lCFa0ZEzVM = true;
            }

            if (f_lCFa0ZEzVM || !var3.isEmpty() && !f_Thw4DiuS6O) {
                var3 = MinecraftClient.getInstance().player.currentScreenHandler.getCursorStack();
                if (var3.isEmpty()) {
                    f_lCFa0ZEzVM = false;
                    f_8JH5CPAnjI = -1;
                    return b(screenHandler, i, j) != -1;
                }

                int var9 = f_8JH5CPAnjI;
                if (var9 >= i && var9 <= j && var9 < screenHandler.slots.size()) {
                    ItemStack var5 = screenHandler.getSlot(var9).getStack();
                    if (!var5.isEmpty() && !a(var5, var3)) {
                        var9 = -1;
                    }
                } else {
                    var9 = -1;
                }

                if (var9 == -1) {
                    var9 = a(screenHandler, var3, i, j);
                }

                if (var9 == -1) {
                    var9 = A(screenHandler, i, j);
                }

                if (var9 == -1) {
                    f_lCFa0ZEzVM = false;
                    f_8JH5CPAnjI = -1;
                    f_Thw4DiuS6O = false;
                    return false;
                }

                a(screenHandler, var9, 0, SlotActionType.PICKUP);
                if (!MinecraftClient.getInstance().player.currentScreenHandler.getCursorStack().isEmpty()) {
                    ItemStack var10 = MinecraftClient.getInstance().player.currentScreenHandler.getCursorStack();
                    ItemStack var6 = screenHandler.getSlot(var9).getStack();
                    if (!var6.isEmpty() && !a(var6, var10)) {
                        a(screenHandler, var9, 0, SlotActionType.PICKUP);
                        f_lCFa0ZEzVM = false;
                        f_8JH5CPAnjI = -1;
                        f_Thw4DiuS6O = false;
                        return false;
                    } else {
                        f_8JH5CPAnjI = var9;
                        f_lCFa0ZEzVM = true;
                        return true;
                    }
                } else {
                    f_lCFa0ZEzVM = false;
                    f_8JH5CPAnjI = -1;
                    return b(screenHandler, i, j) != -1;
                }
            } else {
                int var8 = b(screenHandler, i, j);
                if (var8 == -1) {
                    return false;
                } else {
                    f_8JH5CPAnjI = var8;
                    a(screenHandler, var8, 0, SlotActionType.PICKUP);
                    if (MinecraftClient.getInstance().player.currentScreenHandler.getCursorStack().isEmpty()) {
                        f_8JH5CPAnjI = -1;
                        return false;
                    } else {
                        f_Thw4DiuS6O = true;
                        return true;
                    }
                }
            }
        } else {
            return false;
        }
    }

    public static int A(ScreenHandler screenHandler, int i, int j) {
        for (int var3 = i; var3 <= j; var3++) {
            if (screenHandler.getSlot(var3).getStack().isEmpty()) {
                return var3;
            }
        }

        return -1;
    }

    public static boolean a(Item... items) {
        if (!e()) {
            c();
            return false;
        } else {
            return a(MinecraftClient.getInstance().player.currentScreenHandler, 10, 45, items);
        }
    }

    public static boolean a() {
        return !e() ? false : a(MinecraftClient.getInstance().player.currentScreenHandler, 1, 9, 10, 45);
    }

    public static void a(ScreenHandler screenHandler, int i, int j, SlotActionType slotActionType) {
        Bp0048.a(screenHandler, i, j, slotActionType);
    }

    public static boolean A() {
        return MinecraftClient.getInstance().player == null ? false : a(MinecraftClient.getInstance().player.currentScreenHandler, 1, 4, 9, 44);
    }

    public static void b() {
        f_uahlP515BT = 0;
        f_8JH5CPAnjI = -1;
        f_Thw4DiuS6O = false;
        f_lCFa0ZEzVM = false;
    }

    public static int A(ScreenHandler screenHandler, ItemStack itemStack, int i, int j) {
        if (f_OFs7rc5z0A >= i && f_OFs7rc5z0A <= j) {
            ItemStack var4 = screenHandler.getSlot(f_OFs7rc5z0A).getStack();
            if (var4.isEmpty() || a(var4, itemStack)) {
                return f_OFs7rc5z0A;
            }
        }

        int var5 = a(screenHandler, itemStack, i, j);
        return var5 != -1 ? var5 : A(screenHandler, i, j);
    }

    public static boolean B() {
        return !e() ? false : B(MinecraftClient.getInstance().player.currentScreenHandler, 10, 45);
    }

    public static boolean a(int i) {
        if (MinecraftClient.getInstance().player != null
            && MinecraftClient.getInstance().player.currentScreenHandler != null
            && MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler) {
            ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;
            if (i >= 0 && i <= 8) {
                int var3 = 1 + i;
                if (!var1.getSlot(var3).getStack().isEmpty()) {
                    a(var1, var3, 0, SlotActionType.QUICK_MOVE);
                }

                return true;
            } else if (i == 9) {
                if (!var1.getSlot(0).getStack().isEmpty()) {
                    a(var1, 0, 0, SlotActionType.QUICK_MOVE);
                }

                return true;
            } else if (i == 10) {
                if (!MinecraftClient.getInstance().player.currentScreenHandler.getCursorStack().isEmpty()) {
                    int var2 = a(var1, MinecraftClient.getInstance().player.currentScreenHandler.getCursorStack(), 10, 45);
                    if (var2 == -1) {
                        var2 = A(var1, 10, 45);
                    }

                    if (var2 != -1) {
                        a(var1, var2, 0, SlotActionType.PICKUP);
                        return true;
                    }
                }

                return false;
            } else {
                return false;
            }
        } else {
            return false;
        }
    }

    public static void a(ScreenHandler screenHandler, Item item, int i, int j) {
        if (MinecraftClient.getInstance().player != null && !MinecraftClient.getInstance().player.currentScreenHandler.getCursorStack().isEmpty()) {
            ItemStack var4 = MinecraftClient.getInstance().player.currentScreenHandler.getCursorStack();
            if (var4.getItem() == item) {
                int var5 = a(screenHandler, var4, i, j);
                if (var5 == -1) {
                    var5 = A(screenHandler, i, j);
                }

                if (var5 != -1) {
                    a(screenHandler, var5, 0, SlotActionType.PICKUP);
                }
            }
        }
    }

    public static void c() {
        f_OFs7rc5z0A = -1;
        f_N5Kdm74Cha = 0;
    }

    public static boolean C() {
        return MinecraftClient.getInstance().player == null ? false : B(MinecraftClient.getInstance().player.currentScreenHandler, 9, 44);
    }

    public static int a(ScreenHandler screenHandler, int i, int j, Set set) {
        int var4 = -1;
        int var5 = 0;

        for (int var6 = i; var6 <= j; var6++) {
            ItemStack var7 = screenHandler.getSlot(var6).getStack();
            if (!var7.isEmpty() && var7.isStackable() && !set.contains(var7.getItem()) && var7.getCount() > var5) {
                var5 = var7.getCount();
                var4 = var6;
            }
        }

        return var4;
    }

    public static int b(ScreenHandler screenHandler, int i, int j) {
        for (int var3 = i; var3 <= j; var3++) {
            ItemStack var4 = screenHandler.getSlot(var3).getStack();
            if (!var4.isEmpty() && var4.isStackable()) {
                for (int var5 = i; var5 <= j; var5++) {
                    if (var3 != var5) {
                        ItemStack var6 = screenHandler.getSlot(var5).getStack();
                        if (!var6.isEmpty() && ItemStack.areItemsEqual(var4, var6) && ItemStack.areItemsAndComponentsEqual(var4, var6)) {
                            return var4.getCount() >= var6.getCount() ? var3 : var5;
                        }
                    }
                }
            }
        }

        return -1;
    }

    public static boolean B(ScreenHandler screenHandler, int i, int j) {
        for (int var3 = i; var3 <= j; var3++) {
            if (screenHandler.getSlot(var3).getStack().isEmpty()) {
                return false;
            }
        }

        return true;
    }

    public static boolean d() {
        return MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().player.currentScreenHandler != null
            ? a(MinecraftClient.getInstance().player.currentScreenHandler, 9, 44)
            : false;
    }

    public static boolean a(ScreenHandler screenHandler, int i, int j, Item... items) {
        if (screenHandler != null && MinecraftClient.getInstance().player != null) {
            HashSet var4 = new HashSet<>(Arrays.asList(items));
            ItemStack var5 = screenHandler.getCursorStack();
            if (!B(screenHandler, i, j)) {
                f_N5Kdm74Cha = 0;
                if (var5.isEmpty()) {
                    int var9 = a(screenHandler, i, j, var4);
                    if (var9 == -1) {
                        c();
                        return false;
                    } else {
                        f_OFs7rc5z0A = var9;
                        a(screenHandler, var9, 0, SlotActionType.PICKUP);
                        return true;
                    }
                } else {
                    for (int var8 = 0; var8 < 18 && !screenHandler.getCursorStack().isEmpty(); var8++) {
                        int var7 = A(screenHandler, i, j);
                        if (var7 == -1) {
                            break;
                        }

                        a(screenHandler, var7, 1, SlotActionType.PICKUP);
                    }

                    return true;
                }
            } else if (!var5.isEmpty()) {
                int var6 = A(screenHandler, var5, i, j);
                if (var6 != -1) {
                    a(screenHandler, var6, 0, SlotActionType.PICKUP);
                } else {
                    a(screenHandler, -999, 0, SlotActionType.PICKUP);
                }

                f_N5Kdm74Cha = 0;
                return true;
            } else {
                f_N5Kdm74Cha++;
                if (f_N5Kdm74Cha < 2) {
                    return true;
                }

                c();
                return false;
            }
        } else {
            c();
            return false;
        }
    }

    public static boolean D() {
        return !e() ? false : a(MinecraftClient.getInstance().player.currentScreenHandler, 10, 45);
    }

    public static boolean a(ScreenHandler screenHandler, int i, int j, int k, int l) {
        if (screenHandler != null && ++f_uahlP515BT <= 300) {
            if (a(screenHandler, k, l)) {
                return true;
            }

            for (int var5 = i; var5 <= j; var5++) {
                if (!screenHandler.getSlot(var5).getStack().isEmpty()) {
                    a(screenHandler, var5, 0, SlotActionType.QUICK_MOVE);
                    return true;
                }
            }

            ItemStack var7 = screenHandler.getCursorStack();
            if (!var7.isEmpty()) {
                int var6 = a(screenHandler, var7, k, l);
                if (var6 == -1) {
                    var6 = A(screenHandler, k, l);
                }

                if (var6 != -1) {
                    a(screenHandler, var6, 0, SlotActionType.PICKUP);
                    return true;
                }
            }

            return false;
        } else {
            return false;
        }
    }

    public static boolean a(ItemStack itemStack, ItemStack itemStack2) {
        return ItemStack.areItemsEqual(itemStack, itemStack2)
            && ItemStack.areItemsAndComponentsEqual(itemStack, itemStack2)
            && itemStack.isStackable()
            && itemStack.getCount() < itemStack.getMaxCount();
    }

    public static void a(ScreenHandler screenHandler, Item item) {
        a(screenHandler, item, 10, 45);
    }

    public static boolean e() {
        return MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler;
    }
}
