package realclient.module.impl.player.autobp;

import net.minecraft.client.MinecraftClient;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.pathing.goals.GoalGetToBlock;
import java.util.Arrays;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.block.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.screen.CraftingScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public class Bp0222 {
    public Bp0222.Kw_goto f_Z7umFsEc70 = Bp0222.Kw_goto.IDLE;
    public Runnable f_1Bk3EDGHbR;
    public static int f_xYelvSjXxO;
    public int f_XLwhHNONxZ;
    public int f_V1vCz6NhXn;
    public static int f_zr589jh7uB;
    public Runnable f_U3KPhhUPPi;
    public Bp0222.Kw_goto f_d11MBWdVCE;
    public static int f_ssQhdL2YAl;
    public static int f_We4v2g4eGy;
    public IBaritone f_xYb7ZUpFOa;
    public static int f_L48uok7d9R;
    public boolean f_cgegdUuTkO;
    public int f_IJVBLnR9uk;
    public int f_AjZq7Dkqeu;
    public int f_qgQMzZZY8P;
    public int f_pgXY7EBh0w;
    public int f_k7P0cS39X7 = 1;
    public static int f_wQfYAec0d0;
    public static int f_eDaTCPpy3V;
    public BlockPos f_7MM5MWzpHl;
    public static int f_oVPDz5LlLz;
    public static int f_zeDkK8iAhD;
    public static int[] f_X6XYIfkgZ7 = new int[]{1, 3, 4, 5, 6, 8};
    public static Set f_GQH2SMtxKA = Arrays.stream(Bp0222.Kw_goto.values()).map(Enum::name).collect(Collectors.toSet());

    public IBaritone a() {
        if (this.f_xYb7ZUpFOa == null && MinecraftClient.getInstance().player != null) {
            this.f_xYb7ZUpFOa = BaritoneAPI.getProvider().getBaritoneForPlayer(MinecraftClient.getInstance().player);
        }

        return this.f_xYb7ZUpFOa;
    }


    public boolean A() {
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

    public void b() {
        IBaritone var1 = this.a();
        if (var1 != null) {
            try {
                var1.getCustomGoalProcess().setGoal(null);
                var1.getPathingBehavior().cancelEverything();
            } catch (Exception var3) {
            }
        }
    }

    public boolean B() {
        ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;
        boolean var2 = false;

        for (int var3 = 1; var3 <= 9; var3++) {
            ItemStack var4 = var1.getSlot(var3).getStack();
            if (!var4.isEmpty()) {
                if (!B(var4.getItem())) {
                    return false;
                }

                var2 = true;
            }
        }

        return var2;
    }

    public void a(Runnable runnable, Runnable runnable2) {
        this.f();
        this.f_1Bk3EDGHbR = runnable;
        this.f_U3KPhhUPPi = runnable2;
        this.f_XLwhHNONxZ = this.f_k7P0cS39X7;
        this.f_k7P0cS39X7 = 1;
        this.f_Z7umFsEc70 = Bp0222.Kw_goto.SPAWN;
        this.f_qgQMzZZY8P = 2;
    }

    public boolean c() {
        this.f_XLwhHNONxZ--;
        if (this.f_XLwhHNONxZ > 0) {
            Bp0345.c("§aКвест выполнен §7— Щиты §8(ещё %d, продолжаем крафт)".formatted(this.f_XLwhHNONxZ));
            return false;
        } else {
            Bp0345.c("§aКвест выполнен §7— Щиты");
            return true;
        }
    }

    public static boolean a(String string) {
        return string.contains("скрафтить") && string.contains("щит");
    }

    public void a(BlockPos blockPos) {
        Vec3d var2 = new Vec3d(blockPos.getX() + 0.5, blockPos.getY() + 0.5, blockPos.getZ() + 0.5);
        BlockHitResult var3 = new BlockHitResult(var2, Direction.UP, blockPos, false);
        MinecraftClient.getInstance().interactionManager.interactBlock(MinecraftClient.getInstance().player, Hand.MAIN_HAND, var3);
        MinecraftClient.getInstance().player.swingHand(Hand.MAIN_HAND);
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

    public void A(String string) {
        Bp0345.b(string);
        this.b();
        this.f_Z7umFsEc70 = Bp0222.Kw_goto.IDLE;
        if (this.f_U3KPhhUPPi != null) {
            this.f_U3KPhhUPPi.run();
        }
    }

    public boolean C() {
        return this.f_Z7umFsEc70 != Bp0222.Kw_goto.IDLE && this.f_Z7umFsEc70 != Bp0222.Kw_goto.DONE;
    }

    public void b(String string) {
        if (this.C()) {
            if (this.B(string)) {
                if (this.c()) {
                    this.h();
                }
            } else {
                if (string.contains("скрафтить") && string.contains("щит") && !string.contains("не выполнено") && !string.contains("выполнено")) {
                    this.f_cgegdUuTkO = true;
                } else if (this.f_cgegdUuTkO && string.contains("выполнено") && !string.contains("не выполнено")) {
                    this.f_cgegdUuTkO = false;
                    if (!this.c()) {
                        return;
                    }

                    this.h();
                } else if (!string.contains("выполнено") && (!string.contains("скрафтить") || !string.contains("щит"))) {
                    this.f_cgegdUuTkO = false;
                }
            }
        }
    }

    public int d() {
        ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var2 = 0;

        for (int var3 = 10; var3 <= 45; var3++) {
            ItemStack var4 = var1.getSlot(var3).getStack();
            if (!var4.isEmpty() && b(var4.getItem())) {
                var2 += var4.getCount();
            }
        }

        return var2;
    }

    public void D() {
        if (this.C() && MinecraftClient.getInstance().player != null) {
            if (!this.E()) {
                if (this.f_qgQMzZZY8P > 0) {
                    this.f_qgQMzZZY8P--;
                } else {
                    switch (this.f_Z7umFsEc70) {
                        case SPAWN:
                            if (Bp0345.a(15.0F, Blocks.CRAFTING_TABLE) != null) {
                                this.f_Z7umFsEc70 = Bp0222.Kw_goto.FIND_TABLE;
                                this.f_qgQMzZZY8P = 1;
                            } else {
                                Bp0345.C("/spawn");
                                this.f_Z7umFsEc70 = Bp0222.Kw_goto.FIND_TABLE;
                                this.f_qgQMzZZY8P = 2;
                            }
                            break;
                        case FIND_TABLE:
                            this.f_7MM5MWzpHl = Bp0345.a(32.0F, Blocks.CRAFTING_TABLE);
                            if (this.f_7MM5MWzpHl == null) {
                                this.f_qgQMzZZY8P = 20;
                                return;
                            }

                            this.f_Z7umFsEc70 = Bp0222.Kw_goto.PATH_TABLE;
                            this.f_qgQMzZZY8P = 2;
                            break;
                        case PATH_TABLE:
                            if (this.f_7MM5MWzpHl == null) {
                                this.f_Z7umFsEc70 = Bp0222.Kw_goto.FIND_TABLE;
                                return;
                            }

                            if (Bp0345.a(this.f_7MM5MWzpHl, 4.0) != null) {
                                this.b();
                                this.f_Z7umFsEc70 = Bp0222.Kw_goto.OPEN_TABLE;
                                this.f_qgQMzZZY8P = 2;
                                return;
                            }

                            this.A(this.f_7MM5MWzpHl);
                            this.f_qgQMzZZY8P = 4;
                            break;
                        case OPEN_TABLE:
                            if (MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler) {
                                this.f_Z7umFsEc70 = Bp0222.Kw_goto.CRAFT_PLANKS;
                                this.f_qgQMzZZY8P = 3;
                                return;
                            }

                            if (this.f_7MM5MWzpHl == null) {
                                this.f_Z7umFsEc70 = Bp0222.Kw_goto.FIND_TABLE;
                                return;
                            }

                            int var1 = Bp0345.A(this.f_7MM5MWzpHl);
                            if (var1 < 0) {
                                this.f_Z7umFsEc70 = Bp0222.Kw_goto.PATH_TABLE;
                                this.f_qgQMzZZY8P = 1;
                                return;
                            }

                            this.f_qgQMzZZY8P = var1 == 1 ? 0 : 4;
                            break;
                        case CRAFT_PLANKS:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_Z7umFsEc70 = Bp0222.Kw_goto.OPEN_TABLE;
                                this.f_qgQMzZZY8P = 2;
                                return;
                            }

                            if (this.d() >= 6) {
                                this.f_Z7umFsEc70 = Bp0222.Kw_goto.PLACE_SHIELD;
                                this.f_qgQMzZZY8P = 1;
                                return;
                            }

                            if (this.B()) {
                                this.f_AjZq7Dkqeu = 0;
                                this.f_Z7umFsEc70 = Bp0222.Kw_goto.TAKE_PLANKS;
                                this.f_qgQMzZZY8P = 1;
                                return;
                            }

                            if (this.A()) {
                                this.f_qgQMzZZY8P = 1;
                                return;
                            }

                            ScreenHandler var6 = MinecraftClient.getInstance().player.currentScreenHandler;
                            int var7 = this.a((_p1 -> Bp0222.B((net.minecraft.item.Item) _p1)));
                            if (var7 == -1) {
                                this.A("Нет брёвен для досок");
                                return;
                            }

                            Item var4 = var6.getSlot(var7).getStack().getItem();
                            this.a(var7, 0);
                            this.a(1, 1);
                            this.a(1, 1);
                            Bp0405.a(var6, var4, 10, 45);
                            this.f_AjZq7Dkqeu = 0;
                            this.f_Z7umFsEc70 = Bp0222.Kw_goto.TAKE_PLANKS;
                            this.f_qgQMzZZY8P = 1;
                            break;
                        case TAKE_PLANKS:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_Z7umFsEc70 = Bp0222.Kw_goto.OPEN_TABLE;
                                this.f_qgQMzZZY8P = 2;
                                return;
                            }

                            ItemStack var5 = MinecraftClient.getInstance().player.currentScreenHandler.getSlot(0).getStack();
                            if (!var5.isEmpty() && b(var5.getItem())) {
                                this.a(0, 0, SlotActionType.QUICK_MOVE);
                                this.f_AjZq7Dkqeu = 0;
                                this.f_Z7umFsEc70 = Bp0222.Kw_goto.CRAFT_PLANKS;
                                this.f_qgQMzZZY8P = 3;
                                break;
                            }

                            if (this.B() && ++this.f_AjZq7Dkqeu < 20) {
                                return;
                            }

                            this.f_Z7umFsEc70 = Bp0222.Kw_goto.CRAFT_PLANKS;
                            this.f_qgQMzZZY8P = 1;
                            return;
                        case PLACE_SHIELD:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_Z7umFsEc70 = Bp0222.Kw_goto.OPEN_TABLE;
                                this.f_qgQMzZZY8P = 2;
                                return;
                            }

                            if (this.A()) {
                                this.f_qgQMzZZY8P = 1;
                                return;
                            }

                            if (!this.g()) {
                                if (this.d() < 6 && this.a((_p1 -> Bp0222.B((net.minecraft.item.Item) _p1))) != -1) {
                                    this.f_Z7umFsEc70 = Bp0222.Kw_goto.CRAFT_PLANKS;
                                    this.f_qgQMzZZY8P = 1;
                                    return;
                                }

                                this.A("Нет досок или железа");
                                return;
                            }

                            Bp0405.c();
                            this.f_Z7umFsEc70 = Bp0222.Kw_goto.FILL_INV;
                            this.f_qgQMzZZY8P = 1;
                            break;
                        case FILL_INV:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_Z7umFsEc70 = Bp0222.Kw_goto.OPEN_TABLE;
                                return;
                            }

                            if (Bp0405.a(Items.OAK_PLANKS, Items.IRON_INGOT, Items.OAK_LOG, Items.SHIELD)) {
                                this.f_qgQMzZZY8P = 1;
                                return;
                            }

                            this.f_Z7umFsEc70 = Bp0222.Kw_goto.CRAFT_SPAM;
                            this.f_qgQMzZZY8P = 0;
                            break;
                        case CRAFT_SPAM:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_Z7umFsEc70 = Bp0222.Kw_goto.OPEN_TABLE;
                                this.f_qgQMzZZY8P = 2;
                                return;
                            }

                            if (!MinecraftClient.getInstance().player.currentScreenHandler.getSlot(0).getStack().isEmpty()
                                && !MinecraftClient.getInstance().player.currentScreenHandler.getSlot(2).getStack().isEmpty()) {
                                if (!Bp0405.B()) {
                                    Bp0405.c();
                                    this.f_Z7umFsEc70 = Bp0222.Kw_goto.FILL_INV;
                                    this.f_qgQMzZZY8P = 1;
                                    return;
                                }

                                Bp0048.a(MinecraftClient.getInstance().player.currentScreenHandler, 0);
                                this.f_qgQMzZZY8P = 0;
                                break;
                            }

                            boolean var2 = this.a(Items.IRON_INGOT) != -1;
                            boolean var3 = this.d() >= 6 || this.a((_p1 -> Bp0222.B((net.minecraft.item.Item) _p1))) != -1;
                            if (var2 && var3) {
                                this.f_Z7umFsEc70 = Bp0222.Kw_goto.PLACE_SHIELD;
                                this.f_qgQMzZZY8P = 1;
                                return;
                            }

                            this.f_qgQMzZZY8P = 20;
                            return;
                        case CLEANUP:
                            if (this.f_V1vCz6NhXn == 0) {
                                Bp0405.b();
                                this.f_V1vCz6NhXn = 1;
                            }

                            if (Bp0405.e()) {
                                if (Bp0405.a()) {
                                    this.f_qgQMzZZY8P = 1;
                                    return;
                                }
                            } else if (Bp0405.d()) {
                                this.f_qgQMzZZY8P = 1;
                                return;
                            }

                            Bp0405.b();
                            this.f_Z7umFsEc70 = Bp0222.Kw_goto.CLEANUP_CLOSE;
                            this.f_qgQMzZZY8P = 1;
                            break;
                        case CLEANUP_CLOSE:
                            this.e();
                            if (MinecraftClient.getInstance().currentScreen != null) {
                                this.f_qgQMzZZY8P = 2;
                                return;
                            }

                            this.F();
                    }
                }
            }
        }
    }

    public void e() {
        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().currentScreen != null) {
            MinecraftClient.getInstance().player.closeHandledScreen();
        }
    }

    public boolean E() {
        if (this.f_Z7umFsEc70 != this.f_d11MBWdVCE) {
            this.f_d11MBWdVCE = this.f_Z7umFsEc70;
            this.f_IJVBLnR9uk = 0;
            return false;
        } else if (++this.f_IJVBLnR9uk < 200) {
            return false;
        } else {
            this.f_IJVBLnR9uk = 0;
            String var1 = Bp0345.a(this.f_Z7umFsEc70.name(), f_GQH2SMtxKA);
            if (var1 == null) {
                return false;
            } else if (++this.f_pgXY7EBh0w > 5) {
                this.A("Завис — включите заново");
                return true;
            } else {
                Bp0345.c("§7Завис на шаге §f" + this.f_Z7umFsEc70.name() + "§7 — закрываем меню и повторяем");
                this.e();
                this.f_Z7umFsEc70 = Bp0222.Kw_goto.valueOf(var1);
                this.f_d11MBWdVCE = this.f_Z7umFsEc70;
                this.f_qgQMzZZY8P = 4;
                return true;
            }
        }
    }

    public void f() {
        this.f_d11MBWdVCE = null;
        this.f_IJVBLnR9uk = 0;
        this.f_pgXY7EBh0w = 0;
        this.b();
        Bp0405.c();
        this.f_Z7umFsEc70 = Bp0222.Kw_goto.IDLE;
        this.f_qgQMzZZY8P = 0;
        this.f_V1vCz6NhXn = 0;
        this.f_7MM5MWzpHl = null;
        this.f_cgegdUuTkO = false;
    }

    public boolean B(String string) {
        return !string.contains("не выполнено") && string.contains("выполнено") ? string.contains("щит") : false;
    }

    public void A(BlockPos blockPos) {
        IBaritone var2 = this.a();
        if (var2 != null) {
            var2.getCustomGoalProcess().setGoalAndPath(new GoalGetToBlock(blockPos));
        }
    }

    public void F() {
        this.b();
        this.f_cgegdUuTkO = false;
        this.f_Z7umFsEc70 = Bp0222.Kw_goto.DONE;
        if (this.f_1Bk3EDGHbR != null) {
            this.f_1Bk3EDGHbR.run();
        }

        this.f_Z7umFsEc70 = Bp0222.Kw_goto.IDLE;
    }

    public boolean g() {
        ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;
        if (this.a(Items.IRON_INGOT) != -1 && this.d() >= 6) {
            for (int var5 : f_X6XYIfkgZ7) {
                int var6 = this.a((_p1 -> Bp0222.b((net.minecraft.item.Item) _p1)));
                if (var6 == -1) {
                    return false;
                }

                Item var7 = var1.getSlot(var6).getStack().getItem();
                this.a(var6, 0);
                this.a(var5, 1);
                Bp0405.a(var1, var7, 10, 45);
            }

            int var8 = this.a(Items.IRON_INGOT);
            if (var8 == -1) {
                return false;
            }

            this.a(var8, 0);
            this.a(2, 1);
            Bp0405.a(var1, Items.IRON_INGOT, 10, 45);
            return var1.getSlot(2).getStack().getItem() == Items.IRON_INGOT;
        } else {
            return false;
        }
    }

    public void G() {
        this.b();
        this.f_Z7umFsEc70 = Bp0222.Kw_goto.IDLE;
        this.f_cgegdUuTkO = false;
    }

    public void h() {
        this.f_cgegdUuTkO = false;
        this.b();
        this.f_V1vCz6NhXn = 0;
        Bp0405.b();
        this.f_Z7umFsEc70 = Bp0222.Kw_goto.CLEANUP;
        this.f_qgQMzZZY8P = 1;
    }

    public int A(Item item) {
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

    public void a(int i, int j, SlotActionType slotActionType) {
        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().player.currentScreenHandler != null) {
            Bp0048.a(MinecraftClient.getInstance().player.currentScreenHandler, i, j, slotActionType);
        }
    }

    public static boolean b(Item item) {
        return Registries.ITEM.getId(item).getPath().endsWith("_planks");
    }

    public void a(int i, int j) {
        this.a(i, j, SlotActionType.PICKUP);
    }

    public static boolean B(Item item) {
        String var1 = Registries.ITEM.getId(item).getPath();
        return var1.endsWith("_log") || var1.endsWith("_stem") || var1.endsWith("_wood") || var1.endsWith("_hyphae");
    }

    public void a(int i) {
        this.f_k7P0cS39X7 = Math.max(1, i);
    }

    public int a(Predicate predicate) {
        ScreenHandler var2 = MinecraftClient.getInstance().player.currentScreenHandler;

        for (int var3 = 10; var3 <= 45; var3++) {
            ItemStack var4 = var2.getSlot(var3).getStack();
            if (!var4.isEmpty() && predicate.test(var4.getItem())) {
                return var3;
            }
        }

        return -1;
    }

    public Bp0222() {
        this.f_XLwhHNONxZ = 1;
    }

    public enum Kw_goto {
        IDLE,
        SPAWN,
        FIND_TABLE,
        PATH_TABLE,
        OPEN_TABLE,
        CRAFT_PLANKS,
        TAKE_PLANKS,
        PLACE_SHIELD,
        FILL_INV,
        CRAFT_SPAM,
        CLEANUP,
        CLEANUP_CLOSE,
        DONE;

        public static Bp0222.Kw_goto[] a() {
            return new Bp0222.Kw_goto[]{
                IDLE, SPAWN, FIND_TABLE, PATH_TABLE, OPEN_TABLE, CRAFT_PLANKS, TAKE_PLANKS, PLACE_SHIELD, FILL_INV, CRAFT_SPAM, CLEANUP, CLEANUP_CLOSE, DONE
            };
        }
    }
}
