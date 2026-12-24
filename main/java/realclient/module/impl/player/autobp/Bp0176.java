package realclient.module.impl.player.autobp;

import net.minecraft.client.MinecraftClient;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.pathing.goals.GoalGetToBlock;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.block.Blocks;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.CraftingScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public class Bp0176 {
    public int f_IqtieWrtPn;
    public static int f_96z22IK3uc;
    public int f_UjECqHr5lE;
    public BlockPos f_yKrFY3k0EJ;
    public static int f_jr7hF3DAID;
    public int f_B8LtLnWy23;
    public Bp0176.Kw_goto f_HhLwrdnXKp;
    public Bp0176.Kw_goto f_pYscq3H6SN;
    public boolean f_qbXLCrhV83;
    public Bp0176.Kw_goto f_ha9CYR8dIE;
    public static int f_Xk1jcrNJ58;
    public Runnable f_glEkd4AB8w;
    public Bp0271 f_8XibFTUARU;
    public static int f_EH1JgUBhsk;
    public static int f_4veWR1EJ4u;
    public long f_Epm81iEmKq;
    public Runnable f_UMkd2ln9Ie;
    public static Set f_Ko6h8DBk0a = Arrays.stream(Bp0176.Kw_goto.values()).map(Enum::name).collect(Collectors.toSet());
    public int f_SI2YaVOKDf;
    public static int f_xiUo6JbCgK;
    public static int f_iJcYmFHD9O;
    public static int f_vHDLVPyPBf;
    public int f_f6eFD9X7tK;
    public static int f_1PzCO5dOVB;
    public static int f_bnEOlVLTji;
    public int f_4oOPdkUBUq;
    public int f_l6VRUOfMKy;
    public static int f_wTKMcjZDCa;
    public int f_dXaYJRZGp2;
    public IBaritone f_P5sqLfzJBd;
    public static int f_A0NJjxlgJf;
    public static int f_UXHCknLmez;
    public Bp0176.Kw_goto f_ifs0eldhtD = Bp0176.Kw_goto.IDLE;
    public boolean f_z4ty0xKypt;
    public int f_I26MySuK7g;
    public static int f_GjHCYGdQbB;
    public int f_0N223V26Jg;
    public static int f_isJDZ92pGm;
    public static int f_foMb4MoE0b;
    public static int f_IHDX6LPPZU;
    public static int[] f_0diqlVrAe4 = new int[]{7, 8, 9};
    public int f_cGDF6TB4EJ;
    public int f_4m4jMipFXh;
    public int f_zv77tZXbGF = -1;
    public int f_xsEAeVbwaO;
    public static int f_PHCqeGvw06;

    public boolean a() {
        return this.f_ifs0eldhtD != Bp0176.Kw_goto.IDLE && this.f_ifs0eldhtD != Bp0176.Kw_goto.DONE;
    }

    public IBaritone A() {
        if (this.f_P5sqLfzJBd == null && MinecraftClient.getInstance().player != null) {
            this.f_P5sqLfzJBd = BaritoneAPI.getProvider().getBaritoneForPlayer(MinecraftClient.getInstance().player);
        }

        return this.f_P5sqLfzJBd;
    }

    public void a(long l, Bp0176.Kw_goto kw_goto) {
        this.f_z4ty0xKypt = false;
        this.c();
        this.l();
        this.L();
        this.f_HhLwrdnXKp = kw_goto;
        this.f_Epm81iEmKq = Math.max(this.f_Epm81iEmKq, l);
        if (!Bp0271.D()) {
            this.B("Нужен kit start или баланс");
        } else {
            boolean var4 = this.f_8XibFTUARU.a(l, this::b, this::j);
            if (!var4) {
                this.B("Нужен kit start или баланс");
            }
        }
    }

    public void a(Bp0176.Kw_goto kw_goto) {
        this.L();
        this.f_z4ty0xKypt = false;
        this.f_pYscq3H6SN = kw_goto;
        Bp0470.a();
        Bp0345.c("§7Инв полный — освобождаем слот");
        this.f_ifs0eldhtD = Bp0176.Kw_goto.ENSURE_BUY_SPACE;
        this.f_SI2YaVOKDf = 2;
    }

    public void a(String string) {
        if (this.a()) {
            if (this.A(string)) {
                if (this.E()) {
                    this.f_z4ty0xKypt = false;
                    this.m();
                }
            } else {
                if (string.contains("скрафтить")
                    && (string.contains("зельевар") || string.contains("зельеварок"))
                    && !string.contains("не выполнено")
                    && !string.contains("выполнено")) {
                    this.f_qbXLCrhV83 = true;
                } else {
                    if (this.f_qbXLCrhV83 && string.contains("выполнено") && !string.contains("не выполнено")) {
                        this.f_qbXLCrhV83 = false;
                        if (!this.E()) {
                            return;
                        }

                        this.f_z4ty0xKypt = false;
                        this.m();
                        return;
                    }

                    if (!string.contains("выполнено") && (!string.contains("скрафтить") || !string.contains("зельевар"))) {
                        this.f_qbXLCrhV83 = false;
                    }
                }

                if (this.f_8XibFTUARU.G()) {
                    this.f_8XibFTUARU.g(string);
                } else if (this.f_z4ty0xKypt) {
                    if (this.f_ifs0eldhtD != Bp0176.Kw_goto.SELLMINE_WAIT_CHAT) {
                        if (this.f_ifs0eldhtD == Bp0176.Kw_goto.WAIT_BUY_BLAZE) {
                            if (Bp0271.F(string)) {
                                this.a(Math.max(this.f_Epm81iEmKq, 1L), Bp0176.Kw_goto.SEARCH_BLAZE);
                            } else if (Bp0022.a(string)) {
                                this.A(Bp0176.Kw_goto.SEARCH_BLAZE);
                            } else {
                                if (string.contains("купили") && string.contains("предмет")) {
                                    this.f_z4ty0xKypt = false;
                                    this.c();
                                    this.L();
                                    if (!this.C()) {
                                        this.f_ifs0eldhtD = Bp0176.Kw_goto.SEARCH_BLAZE;
                                    } else {
                                        this.f_ifs0eldhtD = this.B() ? Bp0176.Kw_goto.SPAWN : Bp0176.Kw_goto.SEARCH_COBBLE;
                                    }

                                    this.f_SI2YaVOKDf = 2;
                                }
                            }
                        } else {
                            if (this.f_ifs0eldhtD == Bp0176.Kw_goto.WAIT_BUY_COBBLE) {
                                if (Bp0271.F(string)) {
                                    this.a(Math.max(this.f_Epm81iEmKq, 1L), Bp0176.Kw_goto.SEARCH_COBBLE);
                                    return;
                                }

                                if (Bp0022.a(string)) {
                                    this.A(Bp0176.Kw_goto.SEARCH_COBBLE);
                                    return;
                                }

                                if (string.contains("купили") && string.contains("предмет")) {
                                    this.f_z4ty0xKypt = false;
                                    this.c();
                                    this.L();
                                    this.f_ifs0eldhtD = this.B() ? Bp0176.Kw_goto.SPAWN : Bp0176.Kw_goto.SEARCH_COBBLE;
                                    this.f_SI2YaVOKDf = 2;
                                }
                            }
                        }
                    } else {
                        if (string.contains("подали предметов") || string.contains("опыт работы") || string.contains("уровень работы")) {
                            this.f_z4ty0xKypt = false;
                            this.f_IqtieWrtPn = 0;
                            this.L();
                            this.f_ifs0eldhtD = this.e();
                            this.f_SI2YaVOKDf = 2;
                        }
                    }
                }
            }
        }
    }

    public void b() {
        this.f_ifs0eldhtD = this.f_HhLwrdnXKp;
        this.f_SI2YaVOKDf = 2;
    }

    public boolean B() {
        return Bp0470.a(Items.COBBLESTONE, 3);
    }

    public Bp0176() {
        this.f_8XibFTUARU = new Bp0271();
        this.f_HhLwrdnXKp = Bp0176.Kw_goto.SEARCH_BLAZE;
        this.f_pYscq3H6SN = Bp0176.Kw_goto.SEARCH_BLAZE;
        this.f_f6eFD9X7tK = 1;
        this.f_0N223V26Jg = 1;
    }

    public void c() {
        this.f_UjECqHr5lE = 0;
        this.f_4m4jMipFXh = 0;
        this.f_zv77tZXbGF = -1;
    }

    public boolean C() {
        return Bp0470.a(Items.BLAZE_ROD, 1);
    }

    public boolean a(boolean bl) {
        if (this.C() && this.B()) {
            return false;
        } else {
            return !bl && !Bp0163.B() ? Bp0163.a() : false;
        }
    }

    public boolean d() {
        ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;

        for (int var2 = 1; var2 <= 9; var2++) {
            if (!var1.getSlot(var2).getStack().isEmpty()) {
                this.a(var2, 0, SlotActionType.QUICK_MOVE);
            }
        }

        int var8 = this.a(Items.BLAZE_ROD);
        if (var8 == -1) {
            return false;
        }

        this.a(var8, 0);
        this.a(5, 1);
        Bp0405.a(var1, Items.BLAZE_ROD);

        for (int var6 : f_0diqlVrAe4) {
            int var7 = this.a(Items.COBBLESTONE);
            if (var7 == -1) {
                return false;
            }

            this.a(var7, 0);
            this.a(var6, 1);
            Bp0405.a(var1, Items.COBBLESTONE);
        }

        return !var1.getSlot(0).getStack().isEmpty() || var1.getSlot(5).getStack().getItem() == Items.BLAZE_ROD;
    }

    public void D() {
        this.L();
        this.f_z4ty0xKypt = false;
        this.f_IqtieWrtPn = 0;
        this.f_4oOPdkUBUq = 0;
        this.f_ifs0eldhtD = this.e();
        this.f_SI2YaVOKDf = 2;
    }

    public void a(int i, int j) {
        this.a(i, j, SlotActionType.PICKUP);
    }

    public boolean A(String string) {
        return !string.contains("не выполнено") && string.contains("выполнено") ? string.contains("зельевар") : false;
    }

    public Bp0176.Kw_goto e() {
        if (!this.C()) {
            return Bp0176.Kw_goto.SEARCH_BLAZE;
        } else {
            return !this.B() ? Bp0176.Kw_goto.SEARCH_COBBLE : Bp0176.Kw_goto.SPAWN;
        }
    }

    public boolean E() {
        this.f_0N223V26Jg--;
        if (this.f_0N223V26Jg > 0) {
            Bp0345.c("§aКвест выполнен §7— Зельеварки §8(ещё %d, продолжаем крафт)".formatted(this.f_0N223V26Jg));
            return false;
        } else {
            Bp0345.c("§aКвест выполнен §7— Зельеварки");
            return true;
        }
    }

    public int a(Item item, String string) {
        ScreenHandler var3 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var4 = Math.max(0, var3.slots.size() - 36);
        String var5 = string == null ? "" : string.toLowerCase();

        for (int var6 = 0; var6 < var4; var6++) {
            ItemStack var7 = var3.getSlot(var6).getStack();
            if (!var7.isEmpty() && (item == null || var7.getItem() == item)) {
                String var8 = Bp0022.B(var7).toLowerCase();
                if ((var5.isEmpty() || var8.contains(var5) || var7.getItem() == item) && Bp0022.a(var7)) {
                    return var6;
                }
            }
        }

        return -1;
    }

    public static boolean b(String string) {
        return string.contains("скрафтить") && (string.contains("зельевар") || string.contains("зельеварок"));
    }

    public int a(Item item) {
        ScreenHandler var2 = MinecraftClient.getInstance().player.currentScreenHandler;

        for (int var3 = 10; var3 <= 45; var3++) {
            ItemStack var4 = var2.getSlot(var3).getStack();
            if (!var4.isEmpty() && var4.getItem() == item) {
                return var3;
            }
        }

        return -1;
    }

    public boolean a(int i, Item item, String string) {
        if (MinecraftClient.getInstance().player == null || MinecraftClient.getInstance().player.currentScreenHandler == null) {
            return false;
        }

        if (i >= 0 && i < MinecraftClient.getInstance().player.currentScreenHandler.slots.size()) {
            ItemStack var4 = MinecraftClient.getInstance().player.currentScreenHandler.getSlot(i).getStack();
            if (var4.isEmpty()) {
                return false;
            }

            if (item != null && var4.getItem() != item) {
                return false;
            }

            String var5 = Bp0022.B(var4).toLowerCase();
            return string == null || string.isEmpty() || var5.contains(string.toLowerCase()) || item != null && var4.getItem() == item
                ? Bp0022.A(var4)
                : false;
        } else {
            return false;
        }
    }

    public boolean a(Item item, String string, Bp0176.Kw_goto kw_goto) {
        int var4 = this.a(item, string);
        if (var4 == -1) {
            return false;
        }

        ItemStack var5 = MinecraftClient.getInstance().player.currentScreenHandler.getSlot(var4).getStack();
        long var6 = Bp0271.b(var5);
        if (var6 < 0L) {
            return false;
        }

        long var8 = Bp0271.a(var5);
        if (var8 > 0L) {
            this.f_Epm81iEmKq = var8;
        }

        long var10 = Bp0163.A();
        Bp0345.c("§7Баланс §f" + var10 + "§7 < §f" + (var8 > 0L ? var8 : "?") + "§7 — продаём лишнее");
        this.a(Math.max(var6, Math.max(this.f_Epm81iEmKq, 1L)), kw_goto);
        return true;
    }

    public void a(Runnable runnable, Runnable runnable2) {
        this.a(runnable, runnable2, false);
    }

    public void a(Runnable runnable, Runnable runnable2, boolean bl) {
        this.f();
        this.f_UMkd2ln9Ie = runnable;
        this.f_glEkd4AB8w = runnable2;
        this.f_0N223V26Jg = this.f_f6eFD9X7tK;
        this.f_f6eFD9X7tK = 1;
        if (this.C() && this.B()) {
            this.f_ifs0eldhtD = Bp0176.Kw_goto.SPAWN;
        } else if (this.C()) {
            this.f_ifs0eldhtD = Bp0176.Kw_goto.SEARCH_COBBLE;
        } else {
            this.f_ifs0eldhtD = Bp0176.Kw_goto.SEARCH_BLAZE;
        }

        this.f_SI2YaVOKDf = 2;
    }

    public void f() {
        this.f_ha9CYR8dIE = null;
        this.f_dXaYJRZGp2 = 0;
        this.f_B8LtLnWy23 = 0;
        this.F();
        this.f_8XibFTUARU.d();
        Bp0405.c();
        this.f_ifs0eldhtD = Bp0176.Kw_goto.IDLE;
        this.f_SI2YaVOKDf = 0;
        this.f_xsEAeVbwaO = 0;
        this.f_yKrFY3k0EJ = null;
        this.f_z4ty0xKypt = false;
        this.f_qbXLCrhV83 = false;
        this.f_IqtieWrtPn = 0;
        this.f_4oOPdkUBUq = 0;
        this.f_l6VRUOfMKy = 0;
        this.f_cGDF6TB4EJ = 0;
        this.f_I26MySuK7g = 0;
        this.f_HhLwrdnXKp = Bp0176.Kw_goto.SEARCH_BLAZE;
        this.f_pYscq3H6SN = Bp0176.Kw_goto.SEARCH_BLAZE;
        this.f_Epm81iEmKq = 0L;
        Bp0470.a();
        this.c();
    }

    public void a(BlockPos blockPos) {
        Vec3d var2 = new Vec3d(blockPos.getX() + 0.5, blockPos.getY() + 0.5, blockPos.getZ() + 0.5);
        BlockHitResult var3 = new BlockHitResult(var2, Direction.UP, blockPos, false);
        MinecraftClient.getInstance().interactionManager.interactBlock(MinecraftClient.getInstance().player, Hand.MAIN_HAND, var3);
        MinecraftClient.getInstance().player.swingHand(Hand.MAIN_HAND);
    }

    public void a(int i) {
        this.f_f6eFD9X7tK = Math.max(1, i);
    }

    public void F() {
        IBaritone var1 = this.A();
        if (var1 != null) {
            try {
                var1.getCustomGoalProcess().setGoal(null);
                var1.getPathingBehavior().cancelEverything();
            } catch (Exception var3) {
            }
        }
    }

    public int g() {
        return Math.max(0, 3 - Bp0470.A(Items.COBBLESTONE));
    }

    public boolean G() {
        if (this.f_ifs0eldhtD != this.f_ha9CYR8dIE) {
            this.f_ha9CYR8dIE = this.f_ifs0eldhtD;
            this.f_dXaYJRZGp2 = 0;
            return false;
        } else if (++this.f_dXaYJRZGp2 < 200) {
            return false;
        } else {
            this.f_dXaYJRZGp2 = 0;
            String var1 = Bp0345.a(this.f_ifs0eldhtD.name(), f_Ko6h8DBk0a);
            if (var1 == null) {
                return false;
            } else if (++this.f_B8LtLnWy23 > 5) {
                this.B("Завис — включите заново");
                return true;
            } else {
                Bp0345.c("§7Завис на шаге §f" + this.f_ifs0eldhtD.name() + "§7 — закрываем меню и повторяем");
                this.f_z4ty0xKypt = false;
                this.c();
                this.L();
                this.f_ifs0eldhtD = Bp0176.Kw_goto.valueOf(var1);
                this.f_ha9CYR8dIE = this.f_ifs0eldhtD;
                this.f_SI2YaVOKDf = 4;
                return true;
            }
        }
    }

    public int A(Item item) {
        ScreenHandler var2 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var3 = Math.max(0, var2.slots.size() - 36);

        for (int var4 = 0; var4 < var3; var4++) {
            ItemStack var5 = var2.getSlot(var4).getStack();
            if (!var5.isEmpty() && var5.getItem() == item) {
                return var4;
            }
        }

        return -1;
    }

    public void h() {
        if (this.a() && MinecraftClient.getInstance().player != null) {
            if (this.f_8XibFTUARU.G()) {
                this.f_dXaYJRZGp2 = 0;
                this.f_8XibFTUARU.e();
            } else if (!this.G()) {
                if (this.f_SI2YaVOKDf > 0) {
                    this.f_SI2YaVOKDf--;
                } else {
                    switch (this.f_ifs0eldhtD) {
                        case SELLMINE_OPEN:
                            if (!this.a(false)) {
                                this.D();
                                return;
                            }

                            if (this.f_4oOPdkUBUq >= 6) {
                                if (!Bp0163.a()) {
                                    this.D();
                                } else {
                                    this.B("Не открылся /sellmine");
                                }

                                return;
                            }

                            this.f_IqtieWrtPn = 0;
                            if (MinecraftClient.getInstance().currentScreen != null) {
                                MinecraftClient.getInstance().player.closeHandledScreen();
                                this.f_SI2YaVOKDf = 3;
                                return;
                            }

                            Bp0345.C("/sellmine");
                            this.f_4oOPdkUBUq++;
                            this.f_ifs0eldhtD = Bp0176.Kw_goto.SELLMINE_CLICK_COAL;
                            this.f_SI2YaVOKDf = 1;
                            break;
                        case SELLMINE_CLICK_COAL:
                            if (this.C() && this.B()) {
                                this.D();
                                return;
                            }

                            if (!Bp0163.c()) {
                                this.f_IqtieWrtPn++;
                                if (this.f_IqtieWrtPn >= 100) {
                                    this.L();
                                    this.f_z4ty0xKypt = false;
                                    this.f_IqtieWrtPn = 0;
                                    this.f_ifs0eldhtD = Bp0176.Kw_goto.SELLMINE_OPEN;
                                    this.f_SI2YaVOKDf = 2;
                                }

                                return;
                            }

                            if (!Bp0163.a()) {
                                this.D();
                                return;
                            }

                            int var1 = Bp0163.b();
                            if (var1 == -1) {
                                this.f_IqtieWrtPn++;
                                if (this.f_IqtieWrtPn >= 100) {
                                    this.L();
                                    this.f_z4ty0xKypt = false;
                                    this.f_IqtieWrtPn = 0;
                                    this.f_ifs0eldhtD = Bp0176.Kw_goto.SELLMINE_OPEN;
                                    this.f_SI2YaVOKDf = 2;
                                }

                                return;
                            }

                            this.a(var1, 0);
                            this.L();
                            this.f_z4ty0xKypt = true;
                            this.f_IqtieWrtPn = 0;
                            this.f_4oOPdkUBUq = 0;
                            this.f_ifs0eldhtD = Bp0176.Kw_goto.SELLMINE_WAIT_CHAT;
                            this.f_SI2YaVOKDf = 2;
                            break;
                        case SELLMINE_WAIT_CHAT:
                            this.f_IqtieWrtPn++;
                            if (this.f_IqtieWrtPn >= 100) {
                                this.f_z4ty0xKypt = false;
                                this.f_IqtieWrtPn = 0;
                                this.L();
                                if (Bp0163.a() && !Bp0163.B()) {
                                    this.f_ifs0eldhtD = Bp0176.Kw_goto.SELLMINE_OPEN;
                                    this.f_SI2YaVOKDf = 2;
                                } else {
                                    this.D();
                                }
                            }
                            break;
                        case SEARCH_BLAZE:
                            if (this.C()) {
                                this.f_ifs0eldhtD = this.B() ? Bp0176.Kw_goto.SPAWN : Bp0176.Kw_goto.SEARCH_COBBLE;
                                this.f_SI2YaVOKDf = 3;
                                return;
                            }

                            if (!Bp0470.b()) {
                                this.a(Bp0176.Kw_goto.SEARCH_BLAZE);
                                return;
                            }

                            this.c();
                            this.K();
                            Bp0345.c("§7Стержень §f" + Bp0470.A(Items.BLAZE_ROD) + "§7/§f1§7 — докуем §f" + this.k());
                            Bp0345.C("/market search огненный стержень");
                            this.f_ifs0eldhtD = Bp0176.Kw_goto.BUY_BLAZE;
                            this.f_SI2YaVOKDf = 1;
                            break;
                        case ENSURE_BUY_SPACE:
                            if (Bp0470.a(Items.BLAZE_ROD, Items.COBBLESTONE, Items.BREWING_STAND)) {
                                this.f_SI2YaVOKDf = 1;
                                return;
                            }

                            if (!Bp0470.b()) {
                                Bp0345.c("§cНет места в инвентаре для покупки");
                                this.B("Инвентарь полон");
                                return;
                            }

                            this.f_ifs0eldhtD = this.f_pYscq3H6SN;
                            this.f_SI2YaVOKDf = 3;
                            break;
                        case BUY_BLAZE:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                                if (!this.H()) {
                                    this.K();
                                    this.f_ifs0eldhtD = Bp0176.Kw_goto.SEARCH_BLAZE;
                                    this.f_SI2YaVOKDf = 2;
                                } else {
                                    this.f_SI2YaVOKDf = 2;
                                }

                                return;
                            }

                            int var2 = this.A(Items.BLAZE_ROD, "огненн");
                            if (var2 == -1) {
                                var2 = this.A(Items.BLAZE_ROD, "стерж");
                            }

                            if (var2 == -1) {
                                var2 = this.A(Items.BLAZE_ROD, "ифрит");
                            }

                            if (var2 == -1) {
                                if (!this.H()) {
                                    this.K();
                                    this.f_ifs0eldhtD = Bp0176.Kw_goto.SEARCH_BLAZE;
                                    this.f_SI2YaVOKDf = 2;
                                } else {
                                    this.f_SI2YaVOKDf = 2;
                                }

                                return;
                            }

                            this.K();
                            this.a(var2, 0);
                            this.c();
                            this.l();
                            this.f_ifs0eldhtD = Bp0176.Kw_goto.CONFIRM_BLAZE;
                            this.f_SI2YaVOKDf = 1;
                            break;
                        case CONFIRM_BLAZE:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                                if (!this.H()) {
                                    this.K();
                                    this.f_ifs0eldhtD = Bp0176.Kw_goto.SEARCH_BLAZE;
                                    this.f_SI2YaVOKDf = 2;
                                } else {
                                    this.f_SI2YaVOKDf = 2;
                                }

                                return;
                            }

                            this.f_cGDF6TB4EJ++;
                            if (this.a(Items.BLAZE_ROD, "огненн", Bp0176.Kw_goto.SEARCH_BLAZE)
                                || this.a(Items.BLAZE_ROD, "стерж", Bp0176.Kw_goto.SEARCH_BLAZE)
                                || this.a(Items.BLAZE_ROD, "ифрит", Bp0176.Kw_goto.SEARCH_BLAZE)) {
                                return;
                            }

                            if (!this.b(Items.BLAZE_ROD, "огненн") && !this.b(Items.BLAZE_ROD, "стерж") && !this.b(Items.BLAZE_ROD, "ифрит")) {
                                if (this.f_cGDF6TB4EJ >= 80) {
                                    this.l();
                                    this.L();
                                    this.f_ifs0eldhtD = Bp0176.Kw_goto.SEARCH_BLAZE;
                                    this.f_SI2YaVOKDf = 2;
                                    return;
                                }

                                this.f_SI2YaVOKDf = 1;
                                return;
                            }

                            this.l();
                            this.K();
                            this.f_z4ty0xKypt = true;
                            this.f_4m4jMipFXh = 0;
                            this.f_ifs0eldhtD = Bp0176.Kw_goto.WAIT_BUY_BLAZE;
                            this.f_SI2YaVOKDf = 2;
                            break;
                        case WAIT_BUY_BLAZE:
                            this.a(Items.BLAZE_ROD, "огненн", Bp0176.Kw_goto.SEARCH_BLAZE, Bp0176.Kw_goto.CONFIRM_BLAZE);
                            break;
                        case SEARCH_COBBLE:
                            if (this.B()) {
                                this.f_ifs0eldhtD = Bp0176.Kw_goto.SPAWN;
                                this.f_SI2YaVOKDf = 3;
                                return;
                            }

                            if (!Bp0470.b()) {
                                this.a(Bp0176.Kw_goto.SEARCH_COBBLE);
                                return;
                            }

                            this.c();
                            this.K();
                            int var3 = this.g();
                            Bp0345.c("§7Булыжник §f" + Bp0470.A(Items.COBBLESTONE) + "§7/§f3§7 — докуем §f" + var3);
                            Bp0345.C("/market search булыжник");
                            this.f_ifs0eldhtD = Bp0176.Kw_goto.CLICK_COBBLE;
                            this.f_SI2YaVOKDf = 1;
                            break;
                        case CLICK_COBBLE:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                                if (!this.H()) {
                                    this.K();
                                    this.f_ifs0eldhtD = Bp0176.Kw_goto.SEARCH_COBBLE;
                                    this.f_SI2YaVOKDf = 2;
                                } else {
                                    this.f_SI2YaVOKDf = 2;
                                }

                                return;
                            }

                            int var4 = this.A(Items.COBBLESTONE, "булыж");
                            if (var4 == -1) {
                                if (!this.H()) {
                                    this.K();
                                    this.f_ifs0eldhtD = Bp0176.Kw_goto.SEARCH_COBBLE;
                                    this.f_SI2YaVOKDf = 2;
                                } else {
                                    this.f_SI2YaVOKDf = 2;
                                }

                                return;
                            }

                            this.K();
                            this.a(var4, 0);
                            this.f_xsEAeVbwaO = Math.max(0, this.g() - 1);
                            this.f_ifs0eldhtD = Bp0176.Kw_goto.BUY_MORE_COBBLE;
                            this.f_SI2YaVOKDf = 1;
                            break;
                        case BUY_MORE_COBBLE:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                                this.f_SI2YaVOKDf = 2;
                                return;
                            }

                            if (this.f_xsEAeVbwaO > 0) {
                                int var6 = this.i();
                                if (var6 == -1) {
                                    this.f_SI2YaVOKDf = 3;
                                    return;
                                }

                                this.a(var6, 0);
                                this.f_xsEAeVbwaO--;
                                this.f_SI2YaVOKDf = 0;
                                return;
                            }

                            this.c();
                            this.l();
                            this.f_ifs0eldhtD = Bp0176.Kw_goto.CONFIRM_COBBLE;
                            this.f_SI2YaVOKDf = 0;
                            break;
                        case CONFIRM_COBBLE:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                                if (!this.H()) {
                                    this.K();
                                    this.f_ifs0eldhtD = Bp0176.Kw_goto.SEARCH_COBBLE;
                                    this.f_SI2YaVOKDf = 2;
                                } else {
                                    this.f_SI2YaVOKDf = 2;
                                }

                                return;
                            }

                            this.f_cGDF6TB4EJ++;
                            if (this.a(Items.COBBLESTONE, "булыж", Bp0176.Kw_goto.SEARCH_COBBLE)) {
                                return;
                            }

                            if (!this.b(Items.COBBLESTONE, "булыж")) {
                                if (this.f_cGDF6TB4EJ >= 80) {
                                    this.l();
                                    this.L();
                                    this.f_ifs0eldhtD = Bp0176.Kw_goto.SEARCH_COBBLE;
                                    this.f_SI2YaVOKDf = 2;
                                    return;
                                }

                                this.f_SI2YaVOKDf = 1;
                                return;
                            }

                            this.l();
                            this.K();
                            this.f_z4ty0xKypt = true;
                            this.f_4m4jMipFXh = 0;
                            this.f_ifs0eldhtD = Bp0176.Kw_goto.WAIT_BUY_COBBLE;
                            this.f_SI2YaVOKDf = 2;
                            break;
                        case WAIT_BUY_COBBLE:
                            this.a(Items.COBBLESTONE, "булыж", Bp0176.Kw_goto.SEARCH_COBBLE, Bp0176.Kw_goto.CONFIRM_COBBLE);
                            break;
                        case SPAWN:
                            if (Bp0345.a(15.0F, Blocks.CRAFTING_TABLE) != null) {
                                this.f_ifs0eldhtD = Bp0176.Kw_goto.FIND_TABLE;
                                this.f_SI2YaVOKDf = 1;
                            } else {
                                Bp0345.C("/spawn");
                                this.f_ifs0eldhtD = Bp0176.Kw_goto.FIND_TABLE;
                                this.f_SI2YaVOKDf = 2;
                            }
                            break;
                        case FIND_TABLE:
                            this.f_yKrFY3k0EJ = Bp0345.a(32.0F, Blocks.CRAFTING_TABLE);
                            if (this.f_yKrFY3k0EJ == null) {
                                this.f_SI2YaVOKDf = 20;
                                return;
                            }

                            this.f_ifs0eldhtD = Bp0176.Kw_goto.PATH_TABLE;
                            this.f_SI2YaVOKDf = 2;
                            break;
                        case PATH_TABLE:
                            if (this.f_yKrFY3k0EJ == null) {
                                this.f_ifs0eldhtD = Bp0176.Kw_goto.FIND_TABLE;
                                return;
                            }

                            if (Bp0345.a(this.f_yKrFY3k0EJ, 4.0) != null) {
                                this.F();
                                this.f_ifs0eldhtD = Bp0176.Kw_goto.OPEN_TABLE;
                                this.f_SI2YaVOKDf = 2;
                                return;
                            }

                            this.A(this.f_yKrFY3k0EJ);
                            this.f_SI2YaVOKDf = 4;
                            break;
                        case OPEN_TABLE:
                            if (MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler) {
                                this.f_ifs0eldhtD = Bp0176.Kw_goto.CRAFT_PLACE;
                                this.f_SI2YaVOKDf = 3;
                                return;
                            }

                            if (this.f_yKrFY3k0EJ == null) {
                                this.f_ifs0eldhtD = Bp0176.Kw_goto.FIND_TABLE;
                                return;
                            }

                            int var5 = Bp0345.A(this.f_yKrFY3k0EJ);
                            if (var5 < 0) {
                                this.f_ifs0eldhtD = Bp0176.Kw_goto.PATH_TABLE;
                                this.f_SI2YaVOKDf = 1;
                                return;
                            }

                            this.f_SI2YaVOKDf = var5 == 1 ? 0 : 4;
                            break;
                        case CRAFT_PLACE:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_ifs0eldhtD = Bp0176.Kw_goto.OPEN_TABLE;
                                this.f_SI2YaVOKDf = 2;
                                return;
                            }

                            if (!this.d()) {
                                this.B("Нет стержня или булыжника");
                                return;
                            }

                            Bp0405.c();
                            this.f_ifs0eldhtD = Bp0176.Kw_goto.CRAFT_FILL;
                            this.f_SI2YaVOKDf = 3;
                            break;
                        case CRAFT_FILL:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_ifs0eldhtD = Bp0176.Kw_goto.OPEN_TABLE;
                                return;
                            }

                            if (Bp0405.a(Items.BLAZE_ROD, Items.COBBLESTONE, Items.BREWING_STAND)) {
                                this.f_SI2YaVOKDf = 1;
                                return;
                            }

                            this.f_ifs0eldhtD = Bp0176.Kw_goto.CRAFT_SPAM;
                            this.f_SI2YaVOKDf = 0;
                            break;
                        case CRAFT_SPAM:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_ifs0eldhtD = Bp0176.Kw_goto.OPEN_TABLE;
                                this.f_SI2YaVOKDf = 2;
                                return;
                            }

                            if (!MinecraftClient.getInstance().player.currentScreenHandler.getSlot(5).getStack().isEmpty()
                                && !MinecraftClient.getInstance().player.currentScreenHandler.getSlot(0).getStack().isEmpty()) {
                                if (!Bp0405.B()) {
                                    Bp0405.c();
                                    this.f_ifs0eldhtD = Bp0176.Kw_goto.CRAFT_FILL;
                                    this.f_SI2YaVOKDf = 1;
                                    return;
                                }

                                Bp0048.a(MinecraftClient.getInstance().player.currentScreenHandler, 0);
                                this.f_SI2YaVOKDf = 0;
                                break;
                            }

                            if (!this.d()) {
                                this.f_SI2YaVOKDf = 20;
                                return;
                            }

                            this.f_SI2YaVOKDf = 2;
                            return;
                        case CLEANUP:
                            if (this.f_I26MySuK7g == 0) {
                                Bp0405.b();
                                this.f_I26MySuK7g = 1;
                            }

                            if (Bp0405.e()) {
                                if (Bp0405.a()) {
                                    this.f_SI2YaVOKDf = 1;
                                    return;
                                }
                            } else if (Bp0405.d()) {
                                this.f_SI2YaVOKDf = 1;
                                return;
                            }

                            Bp0405.b();
                            this.f_ifs0eldhtD = Bp0176.Kw_goto.CLEANUP_CLOSE;
                            this.f_SI2YaVOKDf = 1;
                            break;
                        case CLEANUP_CLOSE:
                            this.L();
                            if (MinecraftClient.getInstance().currentScreen != null) {
                                this.f_SI2YaVOKDf = 2;
                                return;
                            }

                            this.I();
                    }
                }
            }
        }
    }

    public void B(String string) {
        Bp0345.b(string);
        this.F();
        this.f_8XibFTUARU.g();
        this.f_ifs0eldhtD = Bp0176.Kw_goto.IDLE;
        this.f_z4ty0xKypt = false;
        if (this.f_glEkd4AB8w != null) {
            this.f_glEkd4AB8w.run();
        }
    }

    public boolean H() {
        this.f_l6VRUOfMKy++;
        return this.f_l6VRUOfMKy < 100;
    }

    public int i() {
        ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var2 = Math.max(0, var1.slots.size() - 36);

        for (int var3 = 0; var3 < var2; var3++) {
            ItemStack var4 = var1.getSlot(var3).getStack();
            if (!var4.isEmpty()) {
                String var5 = Bp0022.B(var4).toLowerCase();
                if (var5.contains("купить больше")) {
                    return var3;
                }
            }
        }

        return -1;
    }

    public int A(Item item, String string) {
        ScreenHandler var3 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var4 = Math.max(0, var3.slots.size() - 36);
        String var5 = string == null ? "" : string.toLowerCase();

        for (int var6 = 0; var6 < var4; var6++) {
            ItemStack var7 = var3.getSlot(var6).getStack();
            if (!var7.isEmpty() && (item == null || var7.getItem() == item)) {
                String var8 = Bp0022.B(var7).toLowerCase();
                if (!Bp0022.A(var7) && !var8.contains("минимальная цена")) {
                    if (!var5.isEmpty() && var8.contains(var5)) {
                        return var6;
                    }

                    if (item != null && var7.getItem() == item) {
                        return var6;
                    }
                }
            }
        }

        return this.A(item);
    }

    public void I() {
        this.F();
        this.f_qbXLCrhV83 = false;
        this.f_ifs0eldhtD = Bp0176.Kw_goto.DONE;
        this.f_z4ty0xKypt = false;
        if (this.f_UMkd2ln9Ie != null) {
            this.f_UMkd2ln9Ie.run();
        }

        this.f_ifs0eldhtD = Bp0176.Kw_goto.IDLE;
    }

    public void j() {
        this.B("Нужен kit start или баланс");
    }

    public void A(BlockPos blockPos) {
        IBaritone var2 = this.A();
        if (var2 != null) {
            var2.getCustomGoalProcess().setGoalAndPath(new GoalGetToBlock(blockPos));
        }
    }

    public void J() {
        this.F();
        this.f_8XibFTUARU.g();
        this.f_ifs0eldhtD = Bp0176.Kw_goto.IDLE;
        this.f_z4ty0xKypt = false;
        this.f_qbXLCrhV83 = false;
    }

    public void a(int i, int j, SlotActionType slotActionType) {
        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().player.currentScreenHandler != null) {
            Bp0048.a(MinecraftClient.getInstance().player.currentScreenHandler, i, j, slotActionType);
        }
    }

    public int k() {
        return Math.max(0, 1 - Bp0470.A(Items.BLAZE_ROD));
    }

    public void K() {
        this.f_l6VRUOfMKy = 0;
    }

    public boolean b(Item item, String string) {
        int var3 = this.B(item, string);
        if (var3 == -1) {
            return false;
        }

        this.a(var3, 0);
        this.f_zv77tZXbGF = var3;
        this.f_UjECqHr5lE++;
        return true;
    }

    public void l() {
        this.f_cGDF6TB4EJ = 0;
    }

    public void A(Bp0176.Kw_goto kw_goto) {
        Bp0345.c("§7Лот купили раньше — ищем заново");
        this.f_z4ty0xKypt = false;
        this.c();
        this.l();
        this.L();
        this.f_ifs0eldhtD = kw_goto;
        this.f_SI2YaVOKDf = 2;
    }

    public int B(Item item, String string) {
        ScreenHandler var3 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var4 = Math.max(0, var3.slots.size() - 36);
        String var5 = string == null ? "" : string.toLowerCase();

        for (int var6 = 0; var6 < var4; var6++) {
            ItemStack var7 = var3.getSlot(var6).getStack();
            if (!var7.isEmpty() && (item == null || var7.getItem() == item)) {
                String var8 = Bp0022.B(var7).toLowerCase();
                if ((var5.isEmpty() || var8.contains(var5) || var7.getItem() == item) && Bp0022.A(var7)) {
                    return var6;
                }
            }
        }

        return -1;
    }

    public void a(Item item, String string, Bp0176.Kw_goto kw_goto, Bp0176.Kw_goto kw_goto2) {
        if (this.f_z4ty0xKypt) {
            this.f_4m4jMipFXh++;
            if (this.f_4m4jMipFXh >= 30) {
                if (this.f_UjECqHr5lE < 2 && MinecraftClient.getInstance().currentScreen instanceof HandledScreen) {
                    int var5 = this.f_zv77tZXbGF;
                    if (var5 < 0 || !this.a(var5, item, string)) {
                        var5 = this.B(item, string);
                    }

                    if (var5 != -1) {
                        this.a(var5, 0);
                        this.f_zv77tZXbGF = var5;
                        this.f_UjECqHr5lE++;
                        this.f_4m4jMipFXh = 0;
                        this.f_SI2YaVOKDf = 2;
                    } else {
                        this.f_z4ty0xKypt = false;
                        this.f_4m4jMipFXh = 0;
                        this.f_ifs0eldhtD = kw_goto2;
                        this.f_SI2YaVOKDf = 1;
                    }
                } else {
                    this.f_z4ty0xKypt = false;
                    this.c();
                    this.L();
                    this.f_ifs0eldhtD = kw_goto;
                    this.f_SI2YaVOKDf = 2;
                }
            }
        }
    }


    public void L() {
        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().currentScreen != null) {
            MinecraftClient.getInstance().player.closeHandledScreen();
        }
    }

    public void m() {
        this.f_qbXLCrhV83 = false;
        this.F();
        this.f_I26MySuK7g = 0;
        Bp0405.b();
        this.f_ifs0eldhtD = Bp0176.Kw_goto.CLEANUP;
        this.f_SI2YaVOKDf = 1;
    }

    public enum Kw_goto {
        IDLE,
        SELLMINE_OPEN,
        SELLMINE_CLICK_COAL,
        SELLMINE_WAIT_CHAT,
        SEARCH_BLAZE,
        ENSURE_BUY_SPACE,
        BUY_BLAZE,
        CONFIRM_BLAZE,
        WAIT_BUY_BLAZE,
        SEARCH_COBBLE,
        CLICK_COBBLE,
        BUY_MORE_COBBLE,
        CONFIRM_COBBLE,
        WAIT_BUY_COBBLE,
        SPAWN,
        FIND_TABLE,
        PATH_TABLE,
        OPEN_TABLE,
        CRAFT_PLACE,
        CRAFT_FILL,
        CRAFT_SPAM,
        CLEANUP,
        CLEANUP_CLOSE,
        DONE;

        public static Bp0176.Kw_goto[] a() {
            return new Bp0176.Kw_goto[]{
                IDLE,
                SELLMINE_OPEN,
                SELLMINE_CLICK_COAL,
                SELLMINE_WAIT_CHAT,
                SEARCH_BLAZE,
                ENSURE_BUY_SPACE,
                BUY_BLAZE,
                CONFIRM_BLAZE,
                WAIT_BUY_BLAZE,
                SEARCH_COBBLE,
                CLICK_COBBLE,
                BUY_MORE_COBBLE,
                CONFIRM_COBBLE,
                WAIT_BUY_COBBLE,
                SPAWN,
                FIND_TABLE,
                PATH_TABLE,
                OPEN_TABLE,
                CRAFT_PLACE,
                CRAFT_FILL,
                CRAFT_SPAM,
                CLEANUP,
                CLEANUP_CLOSE,
                DONE
            };
        }
    }
}
