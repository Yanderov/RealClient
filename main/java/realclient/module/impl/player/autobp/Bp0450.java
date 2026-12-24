package realclient.module.impl.player.autobp;

import net.minecraft.client.MinecraftClient;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.pathing.goals.GoalGetToBlock;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.block.Blocks;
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

public class Bp0450 {
    public static Set f_nCVH9OiFxH = Arrays.stream(Bp0450.Kw_goto.values()).map(Enum::name).collect(Collectors.toSet());
    public int f_4n5OZTW0Rg;
    public boolean f_RPhlYlcM6G;
    public static int f_wBoXJzhhNf;
    public Runnable f_fMXAxei0IO;
    public Bp0450.Kw_goto f_C9xqIzgzGv;
    public static int[] f_MoTCU6V81N = new int[]{1, 2, 3, 4, 6, 7, 9};
    public Bp0450.Kw_goto f_fc54m9DedH = Bp0450.Kw_goto.IDLE;
    public static int f_KzybCMuz2j;
    public static int f_5QiDPttwRq;
    public static int f_3rYP2oKWj2;
    public int f_grzsIZBFqg = 1;
    public static int f_gg97I5CkhU;
    public static int f_2S9dEcGG6K;
    public static int f_yoTvu65tqX;
    public int f_iDwlXKTg65 = 1;
    public Runnable f_FGOYmTOynW;
    public int f_0cGIMKpXWt;
    public int f_hnpExylEJA;
    public BlockPos f_AbRQwBzza8;
    public static int f_X4soJM7GDc;
    public int f_cHxwR6WEqT;
    public IBaritone f_x8vvmHj8EI;

    public boolean a(String string) {
        return !string.contains("не выполнено") && string.contains("выполнено") ? string.contains("кристалл") && string.contains("энд") : false;
    }

    public boolean a() {
        ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;
        boolean var2 = false;

        for (int var3 = 1; var3 <= 9; var3++) {
            if (!var1.getSlot(var3).getStack().isEmpty()) {
                this.a(var3, 0, SlotActionType.QUICK_MOVE);
                var2 = true;
            }
        }

        return var2;
    }

    public void A(String string) {
        Bp0345.b(string);
        this.B();
        this.f_fc54m9DedH = Bp0450.Kw_goto.IDLE;
        if (this.f_FGOYmTOynW != null) {
            this.f_FGOYmTOynW.run();
        }
    }

    public void A() {
        this.f_RPhlYlcM6G = false;
        this.B();
        this.f_cHxwR6WEqT = 0;
        Bp0405.b();
        this.f_fc54m9DedH = Bp0450.Kw_goto.CLEANUP;
        this.f_0cGIMKpXWt = 1;
    }

    public boolean b() {
        if (this.f_fc54m9DedH != this.f_C9xqIzgzGv) {
            this.f_C9xqIzgzGv = this.f_fc54m9DedH;
            this.f_4n5OZTW0Rg = 0;
            return false;
        } else if (++this.f_4n5OZTW0Rg < 200) {
            return false;
        } else {
            this.f_4n5OZTW0Rg = 0;
            String var1 = Bp0345.a(this.f_fc54m9DedH.name(), f_nCVH9OiFxH);
            if (var1 == null) {
                return false;
            } else if (++this.f_hnpExylEJA > 5) {
                this.A("Завис — включите заново");
                return true;
            } else {
                Bp0345.c("§7Завис на шаге §f" + this.f_fc54m9DedH.name() + "§7 — закрываем меню и повторяем");
                this.G();
                this.f_fc54m9DedH = Bp0450.Kw_goto.valueOf(var1);
                this.f_C9xqIzgzGv = this.f_fc54m9DedH;
                this.f_0cGIMKpXWt = 4;
                return true;
            }
        }
    }

    public void b(String string) {
        if (this.f()) {
            if (this.a(string)) {
                if (this.F()) {
                    this.A();
                }
            } else {
                if (string.contains("скрафтить") && string.contains("кристалл") && !string.contains("не выполнено") && !string.contains("выполнено")) {
                    this.f_RPhlYlcM6G = true;
                } else if (this.f_RPhlYlcM6G && string.contains("выполнено") && !string.contains("не выполнено")) {
                    this.f_RPhlYlcM6G = false;
                    if (!this.F()) {
                        return;
                    }

                    this.A();
                } else if (!string.contains("выполнено") && (!string.contains("скрафтить") || !string.contains("кристалл"))) {
                    this.f_RPhlYlcM6G = false;
                }
            }
        }
    }

    public void B() {
        IBaritone var1 = this.d();
        if (var1 != null) {
            try {
                var1.getCustomGoalProcess().setGoal(null);
                var1.getPathingBehavior().cancelEverything();
            } catch (Exception var3) {
            }
        }
    }

    public void a(BlockPos blockPos) {
        Vec3d var2 = new Vec3d(blockPos.getX() + 0.5, blockPos.getY() + 0.5, blockPos.getZ() + 0.5);
        BlockHitResult var3 = new BlockHitResult(var2, Direction.UP, blockPos, false);
        MinecraftClient.getInstance().interactionManager.interactBlock(MinecraftClient.getInstance().player, Hand.MAIN_HAND, var3);
        MinecraftClient.getInstance().player.swingHand(Hand.MAIN_HAND);
    }

    public int a(Item item) {
        ScreenHandler var2 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var3 = 0;

        for (int var4 = 10; var4 <= 45; var4++) {
            ItemStack var5 = var2.getSlot(var4).getStack();
            if (!var5.isEmpty() && var5.getItem() == item) {
                var3 += var5.getCount();
            }
        }

        return var3;
    }

    public int A(Item item) {
        ScreenHandler var2 = MinecraftClient.getInstance().player.currentScreenHandler;

        for (int var3 = 10; var3 <= 45; var3++) {
            ItemStack var4 = var2.getSlot(var3).getStack();
            if (!var4.isEmpty() && var4.getItem() == item) {
                return var3;
            }
        }

        return -1;
    }

    public static boolean B(String string) {
        return string.contains("скрафтить") && string.contains("кристалл") && string.contains("энд");
    }

    public void a(int i, int j) {
        this.a(i, j, SlotActionType.PICKUP);
    }

    public void c() {
        this.B();
        this.f_RPhlYlcM6G = false;
        this.f_fc54m9DedH = Bp0450.Kw_goto.DONE;
        if (this.f_fMXAxei0IO != null) {
            this.f_fMXAxei0IO.run();
        }

        this.f_fc54m9DedH = Bp0450.Kw_goto.IDLE;
    }

    public void a(int i) {
        this.f_grzsIZBFqg = Math.max(1, i);
    }

    public void C() {
        this.B();
        this.f_fc54m9DedH = Bp0450.Kw_goto.IDLE;
        this.f_RPhlYlcM6G = false;
    }

    public IBaritone d() {
        if (this.f_x8vvmHj8EI == null && MinecraftClient.getInstance().player != null) {
            this.f_x8vvmHj8EI = BaritoneAPI.getProvider().getBaritoneForPlayer(MinecraftClient.getInstance().player);
        }

        return this.f_x8vvmHj8EI;
    }

    public void D() {
        if (this.f() && MinecraftClient.getInstance().player != null) {
            if (!this.b()) {
                if (this.f_0cGIMKpXWt > 0) {
                    this.f_0cGIMKpXWt--;
                } else {
                    switch (this.f_fc54m9DedH) {
                        case SPAWN:
                            if (Bp0345.a(15.0F, Blocks.CRAFTING_TABLE) != null) {
                                this.f_fc54m9DedH = Bp0450.Kw_goto.FIND_TABLE;
                                this.f_0cGIMKpXWt = 1;
                            } else {
                                Bp0345.C("/spawn");
                                this.f_fc54m9DedH = Bp0450.Kw_goto.FIND_TABLE;
                                this.f_0cGIMKpXWt = 2;
                            }
                            break;
                        case FIND_TABLE:
                            this.f_AbRQwBzza8 = Bp0345.a(32.0F, Blocks.CRAFTING_TABLE);
                            if (this.f_AbRQwBzza8 == null) {
                                this.f_0cGIMKpXWt = 20;
                                return;
                            }

                            this.f_fc54m9DedH = Bp0450.Kw_goto.PATH_TABLE;
                            this.f_0cGIMKpXWt = 2;
                            break;
                        case PATH_TABLE:
                            if (this.f_AbRQwBzza8 == null) {
                                this.f_fc54m9DedH = Bp0450.Kw_goto.FIND_TABLE;
                                return;
                            }

                            if (Bp0345.a(this.f_AbRQwBzza8, 4.0) != null) {
                                this.B();
                                this.f_fc54m9DedH = Bp0450.Kw_goto.OPEN_TABLE;
                                this.f_0cGIMKpXWt = 2;
                                return;
                            }

                            this.A(this.f_AbRQwBzza8);
                            this.f_0cGIMKpXWt = 4;
                            break;
                        case OPEN_TABLE:
                            if (MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler) {
                                this.f_fc54m9DedH = Bp0450.Kw_goto.CLEAR_GRID;
                                this.f_0cGIMKpXWt = 3;
                                return;
                            }

                            if (this.f_AbRQwBzza8 == null) {
                                this.f_fc54m9DedH = Bp0450.Kw_goto.FIND_TABLE;
                                return;
                            }

                            int var1 = Bp0345.A(this.f_AbRQwBzza8);
                            if (var1 < 0) {
                                this.f_fc54m9DedH = Bp0450.Kw_goto.PATH_TABLE;
                                this.f_0cGIMKpXWt = 1;
                                return;
                            }

                            this.f_0cGIMKpXWt = var1 == 1 ? 0 : 4;
                            break;
                        case CLEAR_GRID:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_fc54m9DedH = Bp0450.Kw_goto.OPEN_TABLE;
                                this.f_0cGIMKpXWt = 2;
                                return;
                            }

                            if (this.a()) {
                                this.f_0cGIMKpXWt = 1;
                                return;
                            }

                            this.f_fc54m9DedH = this.A(Items.ENDER_EYE) == -1 ? Bp0450.Kw_goto.CRAFT_EYE : Bp0450.Kw_goto.PLACE_RECIPE;
                            this.f_0cGIMKpXWt = 1;
                            break;
                        case CRAFT_EYE:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_fc54m9DedH = Bp0450.Kw_goto.OPEN_TABLE;
                                this.f_0cGIMKpXWt = 2;
                                return;
                            }

                            ScreenHandler var2 = MinecraftClient.getInstance().player.currentScreenHandler;
                            if (this.A(Items.ENDER_EYE) != -1) {
                                this.f_fc54m9DedH = Bp0450.Kw_goto.PLACE_RECIPE;
                                this.f_0cGIMKpXWt = 1;
                                return;
                            }

                            if (this.A(Items.BLAZE_POWDER) == -1) {
                                if (!this.a(var2, Items.BLAZE_ROD, 1)) {
                                    this.A("Нет ока эндера");
                                    return;
                                }

                                Bp0345.c("§7Крафтим огненный порошок из стержня");
                            } else {
                                if (!this.a(var2, Items.ENDER_PEARL, 1) || !this.a(var2, Items.BLAZE_POWDER, 2)) {
                                    this.A("Нет ока эндера");
                                    return;
                                }

                                Bp0345.c("§7Крафтим око эндера");
                            }

                            this.f_fc54m9DedH = Bp0450.Kw_goto.TAKE_RESULT;
                            this.f_0cGIMKpXWt = 1;
                            break;
                        case TAKE_RESULT:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_fc54m9DedH = Bp0450.Kw_goto.OPEN_TABLE;
                                this.f_0cGIMKpXWt = 2;
                                return;
                            }

                            if (!MinecraftClient.getInstance().player.currentScreenHandler.getSlot(0).getStack().isEmpty()) {
                                this.a(0, 0, SlotActionType.QUICK_MOVE);
                            }

                            this.f_fc54m9DedH = Bp0450.Kw_goto.CLEAR_GRID;
                            this.f_0cGIMKpXWt = 1;
                            break;
                        case PLACE_RECIPE:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_fc54m9DedH = Bp0450.Kw_goto.OPEN_TABLE;
                                this.f_0cGIMKpXWt = 2;
                                return;
                            }

                            if (!this.E()) {
                                this.A("Нет материалов для кристалла");
                                return;
                            }

                            Bp0405.c();
                            this.f_fc54m9DedH = Bp0450.Kw_goto.FILL_INV;
                            this.f_0cGIMKpXWt = 2;
                            break;
                        case FILL_INV:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_fc54m9DedH = Bp0450.Kw_goto.OPEN_TABLE;
                                return;
                            }

                            if (Bp0405.a(Items.GLASS, Items.ENDER_EYE, Items.GHAST_TEAR, Items.END_CRYSTAL)) {
                                this.f_0cGIMKpXWt = 1;
                                return;
                            }

                            this.f_fc54m9DedH = Bp0450.Kw_goto.CRAFT_SPAM;
                            this.f_0cGIMKpXWt = 0;
                            break;
                        case CRAFT_SPAM:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_fc54m9DedH = Bp0450.Kw_goto.OPEN_TABLE;
                                this.f_0cGIMKpXWt = 2;
                                return;
                            }

                            if (MinecraftClient.getInstance().player.currentScreenHandler.getSlot(0).getStack().isEmpty()) {
                                if (this.g()) {
                                    this.f_fc54m9DedH = Bp0450.Kw_goto.CLEAR_GRID;
                                    this.f_0cGIMKpXWt = 2;
                                    return;
                                }

                                this.f_0cGIMKpXWt = 20;
                                return;
                            }

                            if (!Bp0405.B()) {
                                Bp0405.c();
                                this.f_fc54m9DedH = Bp0450.Kw_goto.FILL_INV;
                                this.f_0cGIMKpXWt = 1;
                                return;
                            }

                            Bp0048.a(MinecraftClient.getInstance().player.currentScreenHandler, 0);
                            this.f_0cGIMKpXWt = 0;
                            break;
                        case CLEANUP:
                            if (this.f_cHxwR6WEqT == 0) {
                                Bp0405.b();
                                this.f_cHxwR6WEqT = 1;
                            }

                            if (Bp0405.e()) {
                                if (Bp0405.a()) {
                                    this.f_0cGIMKpXWt = 1;
                                    return;
                                }
                            } else if (Bp0405.d()) {
                                this.f_0cGIMKpXWt = 1;
                                return;
                            }

                            Bp0405.b();
                            this.f_fc54m9DedH = Bp0450.Kw_goto.CLEANUP_CLOSE;
                            this.f_0cGIMKpXWt = 1;
                            break;
                        case CLEANUP_CLOSE:
                            this.G();
                            if (MinecraftClient.getInstance().currentScreen != null) {
                                this.f_0cGIMKpXWt = 2;
                                return;
                            }

                            this.c();
                    }
                }
            }
        }
    }

    public void e() {
        this.f_C9xqIzgzGv = null;
        this.f_4n5OZTW0Rg = 0;
        this.f_hnpExylEJA = 0;
        this.B();
        Bp0405.c();
        this.f_fc54m9DedH = Bp0450.Kw_goto.IDLE;
        this.f_0cGIMKpXWt = 0;
        this.f_cHxwR6WEqT = 0;
        this.f_AbRQwBzza8 = null;
        this.f_RPhlYlcM6G = false;
    }

    public boolean a(ScreenHandler screenHandler, Item item, int i) {
        if (!screenHandler.getSlot(i).getStack().isEmpty()) {
            return screenHandler.getSlot(i).getStack().getItem() == item;
        }

        int var4 = this.A(item);
        if (var4 == -1) {
            return false;
        }

        this.a(var4, 0);
        this.a(i, 1);
        Bp0405.a(screenHandler, item, 10, 45);
        return true;
    }

    public boolean E() {
        ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;
        if (!this.g()) {
            return false;
        }

        for (int var5 : f_MoTCU6V81N) {
            if (!this.a(var1, Items.GLASS, var5)) {
                return false;
            }
        }

        return this.a(var1, Items.ENDER_EYE, 5) && this.a(var1, Items.GHAST_TEAR, 8)
            ? var1.getSlot(5).getStack().getItem() == Items.ENDER_EYE && var1.getSlot(8).getStack().getItem() == Items.GHAST_TEAR
            : false;
    }

    public void A(BlockPos blockPos) {
        IBaritone var2 = this.d();
        if (var2 != null) {
            var2.getCustomGoalProcess().setGoalAndPath(new GoalGetToBlock(blockPos));
        }
    }

    public void a(int i, int j, SlotActionType slotActionType) {
        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().player.currentScreenHandler != null) {
            Bp0048.a(MinecraftClient.getInstance().player.currentScreenHandler, i, j, slotActionType);
        }
    }

    public boolean f() {
        return this.f_fc54m9DedH != Bp0450.Kw_goto.IDLE && this.f_fc54m9DedH != Bp0450.Kw_goto.DONE;
    }

    public boolean F() {
        this.f_iDwlXKTg65--;
        if (this.f_iDwlXKTg65 > 0) {
            Bp0345.c("§aКвест выполнен §7— Кристаллы энда §8(ещё %d, продолжаем крафт)".formatted(this.f_iDwlXKTg65));
            return false;
        } else {
            Bp0345.c("§aКвест выполнен §7— Кристаллы энда");
            return true;
        }
    }

    public void a(Runnable runnable, Runnable runnable2) {
        this.e();
        this.f_fMXAxei0IO = runnable;
        this.f_FGOYmTOynW = runnable2;
        this.f_iDwlXKTg65 = this.f_grzsIZBFqg;
        this.f_grzsIZBFqg = 1;
        this.f_fc54m9DedH = Bp0450.Kw_goto.SPAWN;
        this.f_0cGIMKpXWt = 2;
    }


    public boolean g() {
        return this.a(Items.GLASS) >= f_MoTCU6V81N.length && this.A(Items.ENDER_EYE) != -1 && this.A(Items.GHAST_TEAR) != -1;
    }

    public void G() {
        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().currentScreen != null) {
            MinecraftClient.getInstance().player.closeHandledScreen();
        }
    }

    public enum Kw_goto {
        IDLE,
        SPAWN,
        FIND_TABLE,
        PATH_TABLE,
        OPEN_TABLE,
        CLEAR_GRID,
        CRAFT_EYE,
        TAKE_RESULT,
        PLACE_RECIPE,
        FILL_INV,
        CRAFT_SPAM,
        CLEANUP,
        CLEANUP_CLOSE,
        DONE;

        public static Bp0450.Kw_goto[] a() {
            return new Bp0450.Kw_goto[]{
                IDLE,
                SPAWN,
                FIND_TABLE,
                PATH_TABLE,
                OPEN_TABLE,
                CLEAR_GRID,
                CRAFT_EYE,
                TAKE_RESULT,
                PLACE_RECIPE,
                FILL_INV,
                CRAFT_SPAM,
                CLEANUP,
                CLEANUP_CLOSE,
                DONE
            };
        }
    }
}
