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
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public class Bp0242 {
    public int f_Y5SBpFDkKU;
    public int f_7rqFDfocj5;
    public int f_6LmsTtcCz1;
    public static int f_DX7RVdL37W;
    public static int f_IJS30Tuvo4;
    public static int f_QwAbv86Bx1;
    public static int f_LDbYTLWFaD;
    public boolean f_Cp3latflXF;
    public int f_wdJulaGyNO;
    public static int f_OIuN4ILaB1;
    public BlockPos f_z1s8G8kO2h;
    public static int f_P3lvqQoKZj;
    public int f_lGqICxqjzS;
    public Bp0242.Kw_goto f_J2eFHrJsWa;
    public int f_fnrxT1Ar1e;
    public int f_1kYT0Rcrnu;
    public static int f_pSGzrVqvjE;
    public static int f_h1dSRqD6mx;
    public int f_fpVNgBeGD7;
    public boolean f_O1c2adFgT4;
    public Bp0242.Kw_goto f_cQCEsjJzKE = Bp0242.Kw_goto.IDLE;
    public static int f_CuqTws95dS;
    public static int f_OwImmIo2zw;
    public static int f_twW7NWF6ED;
    public long f_ysz85nvZeR;
    public static int f_KpaWDSsmNQ;
    public Bp0242.Kw_goto f_hzJKNazAq6;
    public static int f_ouiQ5wfbfO;
    public IBaritone f_rYv8zpBb8Y;
    public int f_U9plr85zdJ;
    public int f_U3jIcmSU3a;
    public Runnable f_xadFG6bNur;
    public Bp0271 f_trPUCCBsiN;
    public Runnable f_XBWFOlCM5A;
    public int f_xqqlKdOgvI = -1;
    public static int f_lcPZ81DHh0;
    public int f_SlNNTT0GA8;
    public static int f_BJVgNh7h06;
    public static int f_3CJxAn0g7E;
    public static int[] f_GutYKIkNlb = new int[]{4, 5, 6};
    public int f_A1ci0zClgh;
    public int f_gc42ENM44g;
    public static Set f_CxV9RRPwco = Arrays.stream(Bp0242.Kw_goto.values()).map(Enum::name).collect(Collectors.toSet());
    public Bp0242.Kw_goto f_nGE59Bb7Gx;

    public boolean a() {
        ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;

        for (int var2 = 1; var2 <= 9; var2++) {
            if (!var1.getSlot(var2).getStack().isEmpty()) {
                this.a(var2, 0, SlotActionType.QUICK_MOVE);
            }
        }

        for (int var5 : f_GutYKIkNlb) {
            int var6 = this.a(Items.WHEAT);
            if (var6 == -1) {
                return false;
            }

            this.a(var6, 0);
            this.a(var5, 1);
            Bp0405.a(var1, Items.WHEAT);
        }

        return !var1.getSlot(0).getStack().isEmpty() || var1.getSlot(f_GutYKIkNlb[0]).getStack().getItem() == Items.WHEAT;
    }

    public void a(String string) {
        if (this.f()) {
            if (this.b(string)) {
                if (this.i()) {
                    this.f_O1c2adFgT4 = false;
                    this.I();
                }
            } else {
                if (string.contains("скрафтить") && string.contains("хлеб") && !string.contains("не выполнено") && !string.contains("выполнено")) {
                    this.f_Cp3latflXF = true;
                } else {
                    if (this.f_Cp3latflXF && string.contains("выполнено") && !string.contains("не выполнено")) {
                        this.f_Cp3latflXF = false;
                        if (!this.i()) {
                            return;
                        }

                        this.f_O1c2adFgT4 = false;
                        this.I();
                        return;
                    }

                    if (!string.contains("выполнено") && (!string.contains("скрафтить") || !string.contains("хлеб"))) {
                        this.f_Cp3latflXF = false;
                    }
                }

                if (this.f_trPUCCBsiN.G()) {
                    this.f_trPUCCBsiN.g(string);
                } else if (this.f_O1c2adFgT4) {
                    if (this.f_cQCEsjJzKE != Bp0242.Kw_goto.SELLMINE_WAIT_CHAT) {
                        if (this.f_cQCEsjJzKE == Bp0242.Kw_goto.WAIT_BUY_WHEAT) {
                            if (Bp0271.F(string)) {
                                this.a(Math.max(this.f_ysz85nvZeR, 1L), Bp0242.Kw_goto.SEARCH_WHEAT);
                                return;
                            }

                            if (Bp0022.a(string)) {
                                this.a(Bp0242.Kw_goto.SEARCH_WHEAT);
                                return;
                            }

                            if (string.contains("купили") && string.contains("предмет")) {
                                this.f_O1c2adFgT4 = false;
                                this.d();
                                this.l();
                                this.f_cQCEsjJzKE = this.G() ? Bp0242.Kw_goto.SPAWN : Bp0242.Kw_goto.SEARCH_WHEAT;
                                this.f_wdJulaGyNO = 2;
                            }
                        }
                    } else {
                        if (string.contains("подали предметов") || string.contains("опыт работы") || string.contains("уровень работы")) {
                            this.f_O1c2adFgT4 = false;
                            this.f_lGqICxqjzS = 0;
                            this.l();
                            this.f_cQCEsjJzKE = this.K();
                            this.f_wdJulaGyNO = 2;
                        }
                    }
                }
            }
        }
    }

    public void A() {
        this.C();
        this.f_Cp3latflXF = false;
        this.f_cQCEsjJzKE = Bp0242.Kw_goto.DONE;
        this.f_O1c2adFgT4 = false;
        if (this.f_XBWFOlCM5A != null) {
            this.f_XBWFOlCM5A.run();
        }

        this.f_cQCEsjJzKE = Bp0242.Kw_goto.IDLE;
    }

    public void a(BlockPos blockPos) {
        IBaritone var2 = this.F();
        if (var2 != null) {
            var2.getCustomGoalProcess().setGoalAndPath(new GoalGetToBlock(blockPos));
        }
    }

    public void b() {
        this.f_1kYT0Rcrnu = 0;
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

    public void B() {
        this.f_cQCEsjJzKE = this.f_J2eFHrJsWa;
        this.f_wdJulaGyNO = 2;
    }

    public void a(int i) {
        this.f_Y5SBpFDkKU = Math.max(1, i);
    }

    public void c() {
        if (this.f() && MinecraftClient.getInstance().player != null) {
            if (this.f_trPUCCBsiN.G()) {
                this.f_U3jIcmSU3a = 0;
                this.f_trPUCCBsiN.e();
            } else if (!this.k()) {
                if (this.f_wdJulaGyNO > 0) {
                    this.f_wdJulaGyNO--;
                } else {
                    switch (this.f_cQCEsjJzKE) {
                        case SELLMINE_OPEN:
                            if (!this.a(false)) {
                                this.E();
                                return;
                            }

                            if (this.f_6LmsTtcCz1 >= 6) {
                                if (!Bp0163.a()) {
                                    this.E();
                                } else {
                                    this.c("Не открылся /sellmine");
                                }

                                return;
                            }

                            this.f_lGqICxqjzS = 0;
                            if (MinecraftClient.getInstance().currentScreen != null) {
                                MinecraftClient.getInstance().player.closeHandledScreen();
                                this.f_wdJulaGyNO = 3;
                                return;
                            }

                            Bp0345.C("/sellmine");
                            this.f_6LmsTtcCz1++;
                            this.f_cQCEsjJzKE = Bp0242.Kw_goto.SELLMINE_CLICK_COAL;
                            this.f_wdJulaGyNO = 1;
                            break;
                        case SELLMINE_CLICK_COAL:
                            if (this.G()) {
                                this.E();
                                return;
                            }

                            if (!Bp0163.c()) {
                                this.f_lGqICxqjzS++;
                                if (this.f_lGqICxqjzS >= 100) {
                                    this.l();
                                    this.f_O1c2adFgT4 = false;
                                    this.f_lGqICxqjzS = 0;
                                    this.f_cQCEsjJzKE = Bp0242.Kw_goto.SELLMINE_OPEN;
                                    this.f_wdJulaGyNO = 2;
                                }

                                return;
                            }

                            if (!Bp0163.a()) {
                                this.E();
                                return;
                            }

                            int var1 = Bp0163.b();
                            if (var1 == -1) {
                                this.f_lGqICxqjzS++;
                                if (this.f_lGqICxqjzS >= 100) {
                                    this.l();
                                    this.f_O1c2adFgT4 = false;
                                    this.f_lGqICxqjzS = 0;
                                    this.f_cQCEsjJzKE = Bp0242.Kw_goto.SELLMINE_OPEN;
                                    this.f_wdJulaGyNO = 2;
                                }

                                return;
                            }

                            this.a(var1, 0);
                            this.l();
                            this.f_O1c2adFgT4 = true;
                            this.f_lGqICxqjzS = 0;
                            this.f_6LmsTtcCz1 = 0;
                            this.f_cQCEsjJzKE = Bp0242.Kw_goto.SELLMINE_WAIT_CHAT;
                            this.f_wdJulaGyNO = 2;
                            break;
                        case SELLMINE_WAIT_CHAT:
                            this.f_lGqICxqjzS++;
                            if (this.f_lGqICxqjzS >= 100) {
                                this.f_O1c2adFgT4 = false;
                                this.f_lGqICxqjzS = 0;
                                this.l();
                                if (Bp0163.a() && !Bp0163.B()) {
                                    this.f_cQCEsjJzKE = Bp0242.Kw_goto.SELLMINE_OPEN;
                                    this.f_wdJulaGyNO = 2;
                                } else {
                                    this.E();
                                }
                            }
                            break;
                        case SEARCH_WHEAT:
                            if (this.G()) {
                                this.f_cQCEsjJzKE = Bp0242.Kw_goto.SPAWN;
                                this.f_wdJulaGyNO = 3;
                                return;
                            }

                            if (!Bp0470.b()) {
                                this.A(Bp0242.Kw_goto.SEARCH_WHEAT);
                                return;
                            }

                            this.d();
                            this.b();
                            int var2 = this.D();
                            Bp0345.c("§7Пшеница §f" + Bp0470.A(Items.WHEAT) + "§7/§f3§7 — докуем §f" + var2);
                            Bp0345.C("/market search Пшеница");
                            this.f_cQCEsjJzKE = Bp0242.Kw_goto.CLICK_WHEAT;
                            this.f_wdJulaGyNO = 1;
                            break;
                        case ENSURE_BUY_SPACE:
                            if (Bp0470.a(Items.WHEAT, Items.BREAD)) {
                                this.f_wdJulaGyNO = 1;
                                return;
                            }

                            if (!Bp0470.b()) {
                                Bp0345.c("§cНет места в инвентаре для покупки");
                                this.c("Инвентарь полон");
                                return;
                            }

                            this.f_cQCEsjJzKE = this.f_nGE59Bb7Gx;
                            this.f_wdJulaGyNO = 3;
                            break;
                        case CLICK_WHEAT:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                                if (!this.g()) {
                                    this.b();
                                    this.f_cQCEsjJzKE = Bp0242.Kw_goto.SEARCH_WHEAT;
                                    this.f_wdJulaGyNO = 2;
                                } else {
                                    this.f_wdJulaGyNO = 2;
                                }

                                return;
                            }

                            int var3 = this.a(Items.WHEAT, "пшениц");
                            if (var3 == -1) {
                                if (!this.g()) {
                                    this.b();
                                    this.f_cQCEsjJzKE = Bp0242.Kw_goto.SEARCH_WHEAT;
                                    this.f_wdJulaGyNO = 2;
                                } else {
                                    this.f_wdJulaGyNO = 2;
                                }

                                return;
                            }

                            this.b();
                            this.a(var3, 0);
                            this.f_gc42ENM44g = Math.max(0, this.D() - 1);
                            this.f_cQCEsjJzKE = Bp0242.Kw_goto.BUY_MORE;
                            this.f_wdJulaGyNO = 1;
                            break;
                        case BUY_MORE:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                                this.f_wdJulaGyNO = 2;
                                return;
                            }

                            if (this.f_gc42ENM44g > 0) {
                                int var5 = this.e();
                                if (var5 == -1) {
                                    this.f_wdJulaGyNO = 3;
                                    return;
                                }

                                this.a(var5, 0);
                                this.f_gc42ENM44g--;
                                this.f_wdJulaGyNO = 0;
                                return;
                            }

                            this.d();
                            this.j();
                            this.f_cQCEsjJzKE = Bp0242.Kw_goto.CONFIRM_WHEAT;
                            this.f_wdJulaGyNO = 0;
                            break;
                        case CONFIRM_WHEAT:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                                if (!this.g()) {
                                    this.b();
                                    this.f_cQCEsjJzKE = Bp0242.Kw_goto.SEARCH_WHEAT;
                                    this.f_wdJulaGyNO = 2;
                                } else {
                                    this.f_wdJulaGyNO = 2;
                                }

                                return;
                            }

                            this.f_SlNNTT0GA8++;
                            if (this.a(Items.WHEAT, "пшениц", Bp0242.Kw_goto.SEARCH_WHEAT)) {
                                return;
                            }

                            if (!this.B(Items.WHEAT, "пшениц")) {
                                if (this.f_SlNNTT0GA8 >= 80) {
                                    this.j();
                                    this.l();
                                    this.f_cQCEsjJzKE = Bp0242.Kw_goto.SEARCH_WHEAT;
                                    this.f_wdJulaGyNO = 2;
                                    return;
                                }

                                this.f_wdJulaGyNO = 1;
                                return;
                            }

                            this.j();
                            this.b();
                            this.f_O1c2adFgT4 = true;
                            this.f_A1ci0zClgh = 0;
                            this.f_cQCEsjJzKE = Bp0242.Kw_goto.WAIT_BUY_WHEAT;
                            this.f_wdJulaGyNO = 2;
                            break;
                        case WAIT_BUY_WHEAT:
                            this.a(Items.WHEAT, "пшениц", Bp0242.Kw_goto.SEARCH_WHEAT, Bp0242.Kw_goto.CONFIRM_WHEAT);
                            break;
                        case SPAWN:
                            if (Bp0345.a(15.0F, Blocks.CRAFTING_TABLE) != null) {
                                this.f_cQCEsjJzKE = Bp0242.Kw_goto.FIND_TABLE;
                                this.f_wdJulaGyNO = 1;
                            } else {
                                Bp0345.C("/spawn");
                                this.f_cQCEsjJzKE = Bp0242.Kw_goto.FIND_TABLE;
                                this.f_wdJulaGyNO = 2;
                            }
                            break;
                        case FIND_TABLE:
                            this.f_z1s8G8kO2h = Bp0345.a(32.0F, Blocks.CRAFTING_TABLE);
                            if (this.f_z1s8G8kO2h == null) {
                                this.f_wdJulaGyNO = 20;
                                return;
                            }

                            this.f_cQCEsjJzKE = Bp0242.Kw_goto.PATH_TABLE;
                            this.f_wdJulaGyNO = 2;
                            break;
                        case PATH_TABLE:
                            if (this.f_z1s8G8kO2h == null) {
                                this.f_cQCEsjJzKE = Bp0242.Kw_goto.FIND_TABLE;
                                return;
                            }

                            if (Bp0345.a(this.f_z1s8G8kO2h, 4.0) != null) {
                                this.C();
                                this.f_cQCEsjJzKE = Bp0242.Kw_goto.OPEN_TABLE;
                                this.f_wdJulaGyNO = 2;
                                return;
                            }

                            this.a(this.f_z1s8G8kO2h);
                            this.f_wdJulaGyNO = 4;
                            break;
                        case OPEN_TABLE:
                            if (MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler) {
                                this.f_cQCEsjJzKE = Bp0242.Kw_goto.CRAFT_PLACE;
                                this.f_wdJulaGyNO = 3;
                                return;
                            }

                            if (this.f_z1s8G8kO2h == null) {
                                this.f_cQCEsjJzKE = Bp0242.Kw_goto.FIND_TABLE;
                                return;
                            }

                            int var4 = Bp0345.A(this.f_z1s8G8kO2h);
                            if (var4 < 0) {
                                this.f_cQCEsjJzKE = Bp0242.Kw_goto.PATH_TABLE;
                                this.f_wdJulaGyNO = 1;
                                return;
                            }

                            this.f_wdJulaGyNO = var4 == 1 ? 0 : 4;
                            break;
                        case CRAFT_PLACE:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_cQCEsjJzKE = Bp0242.Kw_goto.OPEN_TABLE;
                                this.f_wdJulaGyNO = 2;
                                return;
                            }

                            if (!this.a()) {
                                this.c("Нет пшеницы");
                                return;
                            }

                            Bp0405.c();
                            this.f_cQCEsjJzKE = Bp0242.Kw_goto.CRAFT_FILL;
                            this.f_wdJulaGyNO = 3;
                            break;
                        case CRAFT_FILL:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_cQCEsjJzKE = Bp0242.Kw_goto.OPEN_TABLE;
                                return;
                            }

                            if (Bp0405.a(Items.WHEAT, Items.BREAD)) {
                                this.f_wdJulaGyNO = 1;
                                return;
                            }

                            this.f_cQCEsjJzKE = Bp0242.Kw_goto.CRAFT_SPAM;
                            this.f_wdJulaGyNO = 0;
                            break;
                        case CRAFT_SPAM:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_cQCEsjJzKE = Bp0242.Kw_goto.OPEN_TABLE;
                                this.f_wdJulaGyNO = 2;
                                return;
                            }

                            if (!MinecraftClient.getInstance().player.currentScreenHandler.getSlot(0).getStack().isEmpty()
                                && !MinecraftClient.getInstance().player.currentScreenHandler.getSlot(f_GutYKIkNlb[0]).getStack().isEmpty()) {
                                if (!Bp0405.B()) {
                                    Bp0405.c();
                                    this.f_cQCEsjJzKE = Bp0242.Kw_goto.CRAFT_FILL;
                                    this.f_wdJulaGyNO = 1;
                                    return;
                                }

                                Bp0048.a(MinecraftClient.getInstance().player.currentScreenHandler, 0);
                                this.f_wdJulaGyNO = 0;
                                break;
                            }

                            if (!this.a()) {
                                this.f_wdJulaGyNO = 20;
                                return;
                            }

                            this.f_wdJulaGyNO = 2;
                            return;
                        case CLEANUP:
                            if (this.f_fpVNgBeGD7 == 0) {
                                Bp0405.b();
                                this.f_fpVNgBeGD7 = 1;
                            }

                            if (Bp0405.e()) {
                                if (Bp0405.a()) {
                                    this.f_wdJulaGyNO = 1;
                                    return;
                                }
                            } else if (Bp0405.d()) {
                                this.f_wdJulaGyNO = 1;
                                return;
                            }

                            Bp0405.b();
                            this.f_cQCEsjJzKE = Bp0242.Kw_goto.CLEANUP_CLOSE;
                            this.f_wdJulaGyNO = 1;
                            break;
                        case CLEANUP_CLOSE:
                            this.l();
                            if (MinecraftClient.getInstance().currentScreen != null) {
                                this.f_wdJulaGyNO = 2;
                                return;
                            }

                            this.A();
                    }
                }
            }
        }
    }

    public void a(Runnable runnable, Runnable runnable2) {
        this.a(runnable, runnable2, false);
    }

    public void a(Bp0242.Kw_goto kw_goto) {
        Bp0345.c("§7Лот купили раньше — ищем заново");
        this.f_O1c2adFgT4 = false;
        this.d();
        this.j();
        this.l();
        this.f_cQCEsjJzKE = kw_goto;
        this.f_wdJulaGyNO = 2;
    }

    public void C() {
        IBaritone var1 = this.F();
        if (var1 != null) {
            try {
                var1.getCustomGoalProcess().setGoal(null);
                var1.getPathingBehavior().cancelEverything();
            } catch (Exception var3) {
            }
        }
    }

    public void a(int i, int j, SlotActionType slotActionType) {
        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().player.currentScreenHandler != null) {
            Bp0048.a(MinecraftClient.getInstance().player.currentScreenHandler, i, j, slotActionType);
        }
    }

    public String A(String string) {
        String var2 = Formatting.strip(string);
        return var2 == null ? "" : var2.replaceAll("§[0-9a-fk-or]", "");
    }

    public boolean a(boolean bl) {
        if (this.G()) {
            return false;
        } else {
            return !bl && !Bp0163.B() ? Bp0163.a() : false;
        }
    }

    public void d() {
        this.f_fnrxT1Ar1e = 0;
        this.f_A1ci0zClgh = 0;
        this.f_xqqlKdOgvI = -1;
    }

    public int D() {
        return Math.max(0, 3 - Bp0470.A(Items.WHEAT));
    }

    public int e() {
        ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var2 = Math.max(0, var1.slots.size() - 36);

        for (int var3 = 0; var3 < var2; var3++) {
            ItemStack var4 = var1.getSlot(var3).getStack();
            if (!var4.isEmpty()) {
                String var5 = this.A(var4).toLowerCase();
                if (var5.contains("купить больше")) {
                    return var3;
                }
            }
        }

        return -1;
    }

    public void E() {
        this.l();
        this.f_O1c2adFgT4 = false;
        this.f_lGqICxqjzS = 0;
        this.f_6LmsTtcCz1 = 0;
        this.f_cQCEsjJzKE = this.K();
        this.f_wdJulaGyNO = 2;
    }

    public int a(Item item, String string) {
        ScreenHandler var3 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var4 = Math.max(0, var3.slots.size() - 36);
        String var5 = string == null ? "" : string.toLowerCase();

        for (int var6 = 0; var6 < var4; var6++) {
            ItemStack var7 = var3.getSlot(var6).getStack();
            if (!var7.isEmpty() && (item == null || var7.getItem() == item)) {
                String var8 = this.A(var7).toLowerCase();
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

    public boolean f() {
        return this.f_cQCEsjJzKE != Bp0242.Kw_goto.IDLE && this.f_cQCEsjJzKE != Bp0242.Kw_goto.DONE;
    }

    public Bp0242() {
        this.f_trPUCCBsiN = new Bp0271();
        this.f_J2eFHrJsWa = Bp0242.Kw_goto.SEARCH_WHEAT;
        this.f_nGE59Bb7Gx = Bp0242.Kw_goto.SEARCH_WHEAT;
        this.f_Y5SBpFDkKU = 1;
        this.f_U9plr85zdJ = 1;
    }

    public int A(Item item, String string) {
        ScreenHandler var3 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var4 = Math.max(0, var3.slots.size() - 36);
        String var5 = string == null ? "" : string.toLowerCase();
        int var6 = -1;
        int var7 = -1;

        for (int var8 = 0; var8 < var4; var8++) {
            ItemStack var9 = var3.getSlot(var8).getStack();
            if (!var9.isEmpty() && (item == null || var9.getItem() == item)) {
                String var10 = this.A(var9).toLowerCase();
                if ((var5.isEmpty() || var10.contains(var5) || var9.getItem() == item) && Bp0022.a(var9) && var9.getCount() > var7) {
                    var7 = var9.getCount();
                    var6 = var8;
                }
            }
        }

        return var6;
    }

    public IBaritone F() {
        if (this.f_rYv8zpBb8Y == null && MinecraftClient.getInstance().player != null) {
            this.f_rYv8zpBb8Y = BaritoneAPI.getProvider().getBaritoneForPlayer(MinecraftClient.getInstance().player);
        }

        return this.f_rYv8zpBb8Y;
    }

    public boolean g() {
        this.f_1kYT0Rcrnu++;
        return this.f_1kYT0Rcrnu < 100;
    }

    public int b(Item item, String string) {
        ScreenHandler var3 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var4 = Math.max(0, var3.slots.size() - 36);
        String var5 = string == null ? "" : string.toLowerCase();
        int var6 = -1;
        int var7 = -1;

        for (int var8 = 0; var8 < var4; var8++) {
            ItemStack var9 = var3.getSlot(var8).getStack();
            if (!var9.isEmpty() && (item == null || var9.getItem() == item)) {
                String var10 = this.A(var9).toLowerCase();
                if ((var5.isEmpty() || var10.contains(var5) || var9.getItem() == item) && this.a(var9) && var9.getCount() > var7) {
                    var7 = var9.getCount();
                    var6 = var8;
                }
            }
        }

        return var6;
    }

    public boolean G() {
        return Bp0470.a(Items.WHEAT, 3);
    }

    public void A(Bp0242.Kw_goto kw_goto) {
        this.l();
        this.f_O1c2adFgT4 = false;
        this.f_nGE59Bb7Gx = kw_goto;
        Bp0470.a();
        Bp0345.c("§7Инв полный — освобождаем слот");
        this.f_cQCEsjJzKE = Bp0242.Kw_goto.ENSURE_BUY_SPACE;
        this.f_wdJulaGyNO = 2;
    }

    public void h() {
        this.c("Нужен kit start или баланс");
    }

    public void a(Runnable runnable, Runnable runnable2, boolean bl) {
        this.J();
        this.f_XBWFOlCM5A = runnable;
        this.f_xadFG6bNur = runnable2;
        this.f_U9plr85zdJ = this.f_Y5SBpFDkKU;
        this.f_Y5SBpFDkKU = 1;
        this.f_cQCEsjJzKE = this.G() ? Bp0242.Kw_goto.SPAWN : Bp0242.Kw_goto.SEARCH_WHEAT;
        this.f_wdJulaGyNO = 2;
    }

    public void H() {
        this.C();
        this.f_trPUCCBsiN.g();
        this.f_cQCEsjJzKE = Bp0242.Kw_goto.IDLE;
        this.f_O1c2adFgT4 = false;
        this.f_Cp3latflXF = false;
    }

    public void a(int i, int j) {
        this.a(i, j, SlotActionType.PICKUP);
    }

    public void A(BlockPos blockPos) {
        Vec3d var2 = new Vec3d(blockPos.getX() + 0.5, blockPos.getY() + 0.5, blockPos.getZ() + 0.5);
        BlockHitResult var3 = new BlockHitResult(var2, Direction.UP, blockPos, false);
        MinecraftClient.getInstance().interactionManager.interactBlock(MinecraftClient.getInstance().player, Hand.MAIN_HAND, var3);
        MinecraftClient.getInstance().player.swingHand(Hand.MAIN_HAND);
    }

    public boolean a(Item item, String string, Bp0242.Kw_goto kw_goto) {
        int var4 = this.A(item, string);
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
            this.f_ysz85nvZeR = var8;
        }

        long var10 = Bp0163.A();
        Bp0345.c("§7Баланс §f" + var10 + "§7 < §f" + (var8 > 0L ? var8 : "?") + "§7 — продаём лишнее");
        this.a(Math.max(var6, Math.max(this.f_ysz85nvZeR, 1L)), kw_goto);
        return true;
    }

    public boolean a(int i, Item item, String string) {
        if (MinecraftClient.getInstance().player == null || MinecraftClient.getInstance().player.currentScreenHandler == null) {
            return false;
        }

        if (i >= 0 && i < MinecraftClient.getInstance().player.currentScreenHandler.slots.size()) {
            ItemStack var4 = MinecraftClient.getInstance().player.currentScreenHandler.getSlot(i).getStack();
            if (var4.isEmpty()) {
                return false;
            } else {
                return item != null && var4.getItem() != item ? false : this.a(var4);
            }
        } else {
            return false;
        }
    }


    public boolean i() {
        this.f_U9plr85zdJ--;
        if (this.f_U9plr85zdJ > 0) {
            Bp0345.c("§aКвест выполнен §7— Хлеб §8(ещё %d, продолжаем крафт)".formatted(this.f_U9plr85zdJ));
            return false;
        } else {
            Bp0345.c("§aКвест выполнен §7— Хлеб");
            return true;
        }
    }

    public void I() {
        this.f_Cp3latflXF = false;
        this.C();
        this.f_fpVNgBeGD7 = 0;
        Bp0405.b();
        this.f_cQCEsjJzKE = Bp0242.Kw_goto.CLEANUP;
        this.f_wdJulaGyNO = 1;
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

    public boolean B(Item item, String string) {
        int var3 = this.b(item, string);
        if (var3 == -1) {
            return false;
        }

        this.a(var3, 0);
        this.f_xqqlKdOgvI = var3;
        this.f_fnrxT1Ar1e++;
        return true;
    }

    public void a(Item item, String string, Bp0242.Kw_goto kw_goto, Bp0242.Kw_goto kw_goto2) {
        if (this.f_O1c2adFgT4) {
            this.f_A1ci0zClgh++;
            if (this.f_A1ci0zClgh >= 30) {
                if (this.f_fnrxT1Ar1e < 2 && MinecraftClient.getInstance().currentScreen instanceof HandledScreen) {
                    int var5 = this.f_xqqlKdOgvI;
                    if (var5 < 0 || !this.a(var5, item, string)) {
                        var5 = this.b(item, string);
                    }

                    if (var5 != -1) {
                        this.a(var5, 0);
                        this.f_xqqlKdOgvI = var5;
                        this.f_fnrxT1Ar1e++;
                        this.f_A1ci0zClgh = 0;
                        this.f_wdJulaGyNO = 2;
                    } else {
                        this.f_O1c2adFgT4 = false;
                        this.f_A1ci0zClgh = 0;
                        this.f_cQCEsjJzKE = kw_goto2;
                        this.f_wdJulaGyNO = 1;
                    }
                } else {
                    this.f_O1c2adFgT4 = false;
                    this.d();
                    this.l();
                    this.f_cQCEsjJzKE = kw_goto;
                    this.f_wdJulaGyNO = 2;
                }
            }
        }
    }

    public void j() {
        this.f_SlNNTT0GA8 = 0;
    }

    public boolean b(String string) {
        return !string.contains("не выполнено") && string.contains("выполнено") ? string.contains("хлеб") : false;
    }

    public boolean a(ItemStack itemStack) {
        return Bp0022.A(itemStack);
    }

    public static boolean B(String string) {
        return string.contains("скрафтить") && string.contains("хлеб");
    }

    public void J() {
        this.f_hzJKNazAq6 = null;
        this.f_U3jIcmSU3a = 0;
        this.f_7rqFDfocj5 = 0;
        this.C();
        this.f_trPUCCBsiN.d();
        Bp0405.c();
        this.f_cQCEsjJzKE = Bp0242.Kw_goto.IDLE;
        this.f_wdJulaGyNO = 0;
        this.f_gc42ENM44g = 0;
        this.f_z1s8G8kO2h = null;
        this.f_O1c2adFgT4 = false;
        this.f_Cp3latflXF = false;
        this.f_lGqICxqjzS = 0;
        this.f_6LmsTtcCz1 = 0;
        this.f_1kYT0Rcrnu = 0;
        this.f_SlNNTT0GA8 = 0;
        this.f_fpVNgBeGD7 = 0;
        this.f_J2eFHrJsWa = Bp0242.Kw_goto.SEARCH_WHEAT;
        this.f_nGE59Bb7Gx = Bp0242.Kw_goto.SEARCH_WHEAT;
        this.f_ysz85nvZeR = 0L;
        Bp0470.a();
        this.d();
    }

    public String A(ItemStack itemStack) {
        StringBuilder var2 = new StringBuilder();

        for (Text var4 : (Iterable<Text>)(Object)(Bp0345.a(itemStack))) {
            var2.append(this.A(var4.getString())).append(' ');
        }

        return var2.toString();
    }

    public void c(String string) {
        Bp0345.b(string);
        this.C();
        this.f_cQCEsjJzKE = Bp0242.Kw_goto.IDLE;
        this.f_O1c2adFgT4 = false;
        if (this.f_xadFG6bNur != null) {
            this.f_xadFG6bNur.run();
        }
    }

    public void a(long l, Bp0242.Kw_goto kw_goto) {
        this.f_O1c2adFgT4 = false;
        this.d();
        this.j();
        this.l();
        this.f_J2eFHrJsWa = kw_goto;
        this.f_ysz85nvZeR = Math.max(this.f_ysz85nvZeR, l);
        if (!Bp0271.D()) {
            this.c("Нужен kit start или баланс");
        } else {
            boolean var4 = this.f_trPUCCBsiN.a(l, this::B, this::h);
            if (!var4) {
                this.c("Нужен kit start или баланс");
            }
        }
    }

    public boolean k() {
        if (this.f_cQCEsjJzKE != this.f_hzJKNazAq6) {
            this.f_hzJKNazAq6 = this.f_cQCEsjJzKE;
            this.f_U3jIcmSU3a = 0;
            return false;
        } else if (++this.f_U3jIcmSU3a < 200) {
            return false;
        } else {
            this.f_U3jIcmSU3a = 0;
            String var1 = Bp0345.a(this.f_cQCEsjJzKE.name(), f_CxV9RRPwco);
            if (var1 == null) {
                return false;
            } else if (++this.f_7rqFDfocj5 > 5) {
                this.c("Завис — включите заново");
                return true;
            } else {
                Bp0345.c("§7Завис на шаге §f" + this.f_cQCEsjJzKE.name() + "§7 — закрываем меню и повторяем");
                this.f_O1c2adFgT4 = false;
                this.d();
                this.l();
                this.f_cQCEsjJzKE = Bp0242.Kw_goto.valueOf(var1);
                this.f_hzJKNazAq6 = this.f_cQCEsjJzKE;
                this.f_wdJulaGyNO = 4;
                return true;
            }
        }
    }

    public Bp0242.Kw_goto K() {
        return this.G() ? Bp0242.Kw_goto.SPAWN : Bp0242.Kw_goto.SEARCH_WHEAT;
    }

    public void l() {
        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().currentScreen != null) {
            MinecraftClient.getInstance().player.closeHandledScreen();
        }
    }

    public enum Kw_goto {
        IDLE,
        SELLMINE_OPEN,
        SELLMINE_CLICK_COAL,
        SELLMINE_WAIT_CHAT,
        SEARCH_WHEAT,
        ENSURE_BUY_SPACE,
        CLICK_WHEAT,
        BUY_MORE,
        CONFIRM_WHEAT,
        WAIT_BUY_WHEAT,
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

        public static Bp0242.Kw_goto[] a() {
            return new Bp0242.Kw_goto[]{
                IDLE,
                SELLMINE_OPEN,
                SELLMINE_CLICK_COAL,
                SELLMINE_WAIT_CHAT,
                SEARCH_WHEAT,
                ENSURE_BUY_SPACE,
                CLICK_WHEAT,
                BUY_MORE,
                CONFIRM_WHEAT,
                WAIT_BUY_WHEAT,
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
