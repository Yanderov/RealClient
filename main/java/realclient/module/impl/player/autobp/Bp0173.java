package realclient.module.impl.player.autobp;

import net.minecraft.client.MinecraftClient;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.pathing.goals.GoalGetToBlock;
import java.util.Arrays;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.minecraft.block.Blocks;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.screen.CraftingScreenHandler;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public class Bp0173 {
    public static int f_vC2wtNY4oo;
    public static String f_Oezp0tPUjg = "нажмите, чтобы купить";
    public boolean f_f71tv1nkkw;
    public boolean f_7F4bC2nvzO;
    public static int f_e5blir85FB;
    public static int f_BQVqjf7TaC;
    public int f_Qt1HLNEQAL;
    public Runnable f_6DtmVY9DH5;
    public static int f_UiID7aMKJr;
    public BlockPos f_e6weDIXzxQ;
    public static int f_l5xFS4yIRW;
    public int f_H6fJt6kYBg;
    public static int f_mytCrlnaF7;
    public Bp0173.Kw_goto f_QOWm0Sy1E6 = Bp0173.Kw_goto.IDLE;
    public static int f_o0kg2VDZXO;
    public static int f_mzGlcdSEfN;
    public IBaritone f_P112QPNfX8;
    public int f_EEhVcHjFMD;
    public int f_G6jQKi4ycJ;
    public static int f_RILgQcc0rc;
    public static int f_8mNFB4WCWQ;
    public Bp0173.Kw_goto f_FDlaz9QX37;
    public static Set f_VgQgtIwQr3 = Arrays.stream(Bp0173.Kw_goto.values()).map(Enum::name).collect(Collectors.toSet());
    public static String f_Sr8sh0JDTt = "загрузка";
    public int f_hBw7dyg8AO;
    public int f_1QA0FQzR5B;
    public Bp0173.Kw_goto f_8HQvF7zX6z;
    public Item f_0zebnoIBd4;
    public Bp0173.Kw_goto f_wYJ21B4VRi;
    public static int f_sIWk0M63OS;
    public static int f_v82KFLDJC5;
    public Bp0173.Kw_goto f_UDgE2hv1R8;
    public int f_nmaFWvKuGz;
    public static int f_oStvUq8LXV;
    public int f_G2PCeWGLQY;
    public static Pattern f_hYa5hhPOk4 = Pattern.compile("(\\d[\\d\\s,]*)");
    public int f_UUVzlHkY5s;
    public static int f_FkAs9nE4Ey;
    public int f_VAH8RLcoKb;
    public String f_28lfSxa6Gg;
    public static int f_tNWzDvLAiX;
    public int f_ouSsVjCRNh;
    public int f_UwwsxpUUl1 = -1;
    public boolean f_TspwPHutFe;
    public Runnable f_Gp9HIUZlEV;
    public static int f_93CuW98bZ2;
    public static int f_jr0iROaeE2;
    public Bp0271 f_BcAz81Bebi;
    public static int f_QtMRn6KLAd;
    public int f_UJNKlgYT2j;
    public static int f_kzcliIpUEC;
    public static int f_Qvq2zWocO2;
    public static int f_I0HNW6ytm9;

    public int a() {
        return Math.max(0, 1 - Bp0470.A(Items.ENDER_PEARL));
    }

    public int a(Item item) {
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

    public String A() {
        return this.f_f71tv1nkkw ? "стерж" : "порошок";
    }

    public boolean a(Item item, String string) {
        int var3 = this.A(item, string);
        if (var3 == -1) {
            return false;
        }

        this.a(var3, 0);
        this.f_EEhVcHjFMD = var3;
        this.f_G6jQKi4ycJ++;
        return true;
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
                String var10 = this.a(var9).toLowerCase();
                if ((var5.isEmpty() || var10.contains(var5) || var9.getItem() == item) && this.b(var9) && var9.getCount() > var7) {
                    var7 = var9.getCount();
                    var6 = var8;
                }
            }
        }

        return var6;
    }

    public boolean b() {
        return Bp0470.a(Items.BLAZE_POWDER, 1);
    }

    public int B() {
        ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var2 = Math.max(0, var1.slots.size() - 36);

        for (int var3 = 0; var3 < var2; var3++) {
            ItemStack var4 = var1.getSlot(var3).getStack();
            if (!var4.isEmpty() && this.a(var4).toLowerCase().contains("купить больше")) {
                return var3;
            }
        }

        return -1;
    }


    public String a(ItemStack itemStack) {
        StringBuilder var2 = new StringBuilder();

        for (Text var4 : (Iterable<Text>)(Object)(Bp0345.a(itemStack))) {
            var2.append(this.A(var4.getString())).append(' ');
        }

        return var2.toString();
    }

    public void c() {
        this.f_G6jQKi4ycJ = 0;
        this.f_G2PCeWGLQY = 0;
        this.f_EEhVcHjFMD = -1;
    }

    public void a(long l, Bp0173.Kw_goto kw_goto) {
        this.f_7F4bC2nvzO = false;
        this.c();
        this.G();
        if (!Bp0271.D()) {
            this.a("Нужен kit start или баланс");
        } else {
            boolean var4 = this.f_BcAz81Bebi.a(l, () -> {
                this.f_QOWm0Sy1E6 = kw_goto;
                this.f_Qt1HLNEQAL = 2;
            }, this::k);
            if (!var4) {
                this.a("Нужен kit start или баланс");
            }
        }
    }

    public boolean C() {
        if (MinecraftClient.getInstance().player == null) {
            return false;
        }

        PlayerScreenHandler var1 = MinecraftClient.getInstance().player.playerScreenHandler;

        for (int var2 = 1; var2 <= 4; var2++) {
            if (!var1.getSlot(var2).getStack().isEmpty()) {
                return true;
            }
        }

        return !var1.getCursorStack().isEmpty();
    }

    public Item d() {
        return this.f_f71tv1nkkw ? Items.BLAZE_ROD : Items.BLAZE_POWDER;
    }

    public void a(String string) {
        Bp0345.b(string);
        this.g();
        this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.IDLE;
        this.f_7F4bC2nvzO = false;
        if (this.f_6DtmVY9DH5 != null) {
            this.f_6DtmVY9DH5.run();
        }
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

    public boolean a(int i, Item item, String string) {
        if (MinecraftClient.getInstance().player == null || MinecraftClient.getInstance().player.currentScreenHandler == null) {
            return false;
        }

        if (i >= 0 && i < MinecraftClient.getInstance().player.currentScreenHandler.slots.size()) {
            ItemStack var4 = MinecraftClient.getInstance().player.currentScreenHandler.getSlot(i).getStack();
            if (var4.isEmpty()) {
                return false;
            } else {
                return item != null && var4.getItem() != item ? false : this.b(var4);
            }
        } else {
            return false;
        }
    }

    public boolean D() {
        return this.f_QOWm0Sy1E6 != Bp0173.Kw_goto.IDLE && this.f_QOWm0Sy1E6 != Bp0173.Kw_goto.DONE;
    }

    public boolean e() {
        if (this.f_QOWm0Sy1E6 != this.f_FDlaz9QX37) {
            this.f_FDlaz9QX37 = this.f_QOWm0Sy1E6;
            this.f_ouSsVjCRNh = 0;
            return false;
        } else if (++this.f_ouSsVjCRNh < 200) {
            return false;
        } else {
            this.f_ouSsVjCRNh = 0;
            String var1 = Bp0345.a(this.f_QOWm0Sy1E6.name(), f_VgQgtIwQr3);
            if (var1 == null) {
                return false;
            } else if (++this.f_UJNKlgYT2j > 5) {
                this.a("Завис — включите заново");
                return true;
            } else {
                Bp0345.c("§7Завис на шаге §f" + this.f_QOWm0Sy1E6.name() + "§7 — закрываем меню и повторяем");
                this.f_7F4bC2nvzO = false;
                this.c();
                this.G();
                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.valueOf(var1);
                this.f_FDlaz9QX37 = this.f_QOWm0Sy1E6;
                this.f_Qt1HLNEQAL = 4;
                return true;
            }
        }
    }

    public void a(Item item, String string, Bp0173.Kw_goto kw_goto, Bp0173.Kw_goto kw_goto2) {
        if (this.f_7F4bC2nvzO) {
            this.f_G2PCeWGLQY++;
            if (this.f_G2PCeWGLQY >= 30) {
                if (this.f_G6jQKi4ycJ < 2 && MinecraftClient.getInstance().currentScreen instanceof HandledScreen) {
                    int var5 = this.f_EEhVcHjFMD;
                    if (var5 < 0 || !this.a(var5, item, string)) {
                        var5 = this.A(item, string);
                    }

                    if (var5 != -1) {
                        this.a(var5, 0);
                        this.f_EEhVcHjFMD = var5;
                        this.f_G6jQKi4ycJ++;
                        this.f_G2PCeWGLQY = 0;
                        this.f_Qt1HLNEQAL = 2;
                    } else {
                        this.f_7F4bC2nvzO = false;
                        this.f_G2PCeWGLQY = 0;
                        this.f_QOWm0Sy1E6 = kw_goto2;
                        this.f_Qt1HLNEQAL = 1;
                    }
                } else {
                    this.f_7F4bC2nvzO = false;
                    this.c();
                    this.G();
                    this.f_QOWm0Sy1E6 = kw_goto;
                    this.f_Qt1HLNEQAL = 2;
                }
            }
        }
    }

    public int b(Item item, String string) {
        ScreenHandler var3 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var4 = Math.max(0, var3.slots.size() - 36);
        String var5 = string == null ? "" : string.toLowerCase();

        for (int var6 = 0; var6 < var4; var6++) {
            ItemStack var7 = var3.getSlot(var6).getStack();
            if (!var7.isEmpty()
                && (item == null || var7.getItem() == item)
                && (item != Items.ENDER_PEARL || var7.getItem() != Items.ENDER_EYE)
                && (item != Items.BLAZE_POWDER || var7.getItem() != Items.BLAZE_ROD)) {
                String var8 = this.a(var7).toLowerCase();
                if (!var8.contains("нажмите, чтобы купить") && !var8.contains("минимальная цена")) {
                    if (!var5.isEmpty() && var8.contains(var5)) {
                        return var6;
                    }

                    if (item != null && var7.getItem() == item) {
                        return var6;
                    }
                }
            }
        }

        return this.a(item);
    }

    public void E() {
        this.f_7F4bC2nvzO = false;
        this.f_TspwPHutFe = false;
        this.g();
        Bp0405.b();
        if (!this.C() && !(MinecraftClient.getInstance().currentScreen instanceof InventoryScreen)) {
            this.G();
            this.F();
        } else {
            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.INV_CLEANUP;
            this.f_Qt1HLNEQAL = 1;
        }
    }

    public boolean a(Item item, int i) {
        ScreenHandler var3 = MinecraftClient.getInstance().player.currentScreenHandler;
        if (!var3.getSlot(i).getStack().isEmpty()) {
            this.a(i, 0, SlotActionType.QUICK_MOVE);
        }

        int var4 = -1;

        for (int var5 = 9; var5 <= 44; var5++) {
            if (var3.getSlot(var5).getStack().isOf(item)) {
                var4 = var5;
                break;
            }
        }

        if (var4 == -1) {
            return false;
        }

        this.a(var4, 0);
        this.a(i, 1);
        if (!var3.getCursorStack().isEmpty()) {
            this.a(var4, 0);
        }

        return true;
    }

    public boolean A(ItemStack itemStack) {
        return itemStack != null && !itemStack.isEmpty() ? this.a(itemStack).toLowerCase().contains("загрузка") : true;
    }

    public boolean b(ItemStack itemStack) {
        if (itemStack != null && !itemStack.isEmpty()) {
            String var2 = this.a(itemStack).toLowerCase();
            return var2.contains("загрузка") ? false : var2.contains("нажмите, чтобы купить");
        } else {
            return false;
        }
    }

    public IBaritone f() {
        if (this.f_P112QPNfX8 == null && MinecraftClient.getInstance().player != null) {
            this.f_P112QPNfX8 = BaritoneAPI.getProvider().getBaritoneForPlayer(MinecraftClient.getInstance().player);
        }

        return this.f_P112QPNfX8;
    }

    public boolean b(Item item) {
        for (int var2 = 0; var2 < 9; var2++) {
            if (MinecraftClient.getInstance().player.getInventory().getStack(var2).getItem() == item) {
                MinecraftClient.getInstance().player.getInventory().setSelectedSlot(var2);
                if (MinecraftClient.getInstance().player.networkHandler != null) {
                    MinecraftClient.getInstance().player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(var2));
                }

                return true;
            }
        }

        for (int var4 = 9; var4 < 36; var4++) {
            if (MinecraftClient.getInstance().player.getInventory().getStack(var4).getItem() == item) {
                int var3 = MinecraftClient.getInstance().player.getInventory().getSelectedSlot();
                MinecraftClient.getInstance().interactionManager.clickSlot(0, var4, var3, SlotActionType.SWAP, MinecraftClient.getInstance().player);
                MinecraftClient.getInstance().player.getInventory().setSelectedSlot(var3);
                if (MinecraftClient.getInstance().player.networkHandler != null) {
                    MinecraftClient.getInstance().player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(var3));
                }

                return MinecraftClient.getInstance().player.getMainHandStack().getItem() == item;
            }
        }

        return false;
    }

    public void F() {
        this.g();
        this.f_TspwPHutFe = false;
        this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.DONE;
        this.f_7F4bC2nvzO = false;
        if (this.f_Gp9HIUZlEV != null) {
            this.f_Gp9HIUZlEV.run();
        }

        this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.IDLE;
    }

    public void g() {
        IBaritone var1 = this.f();
        if (var1 != null) {
            try {
                var1.getCustomGoalProcess().setGoal(null);
                var1.getPathingBehavior().cancelEverything();
            } catch (Exception var3) {
            }
        }
    }

    public boolean a(Item item, Bp0173.Kw_goto kw_goto) {
        if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
            return false;
        }

        ScreenHandler var3 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var4 = Math.max(0, var3.slots.size() - 36);

        for (int var5 = 0; var5 < var4; var5++) {
            ItemStack var6 = var3.getSlot(var5).getStack();
            if (!var6.isEmpty() && var6.getItem() == item) {
                long var7 = Bp0271.b(var6);
                if (var7 >= 0L) {
                    long var9 = Bp0271.a(var6);
                    Bp0345.c("§7Баланс §f" + Bp0163.A() + "§7 < §f" + (var9 > 0L ? var9 : "?") + "§7 — продаём лишнее");
                    this.a(Math.max(var7, 1L), kw_goto);
                    return true;
                }
            }
        }

        return false;
    }

    public void G() {
        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().currentScreen != null) {
            MinecraftClient.getInstance().player.closeHandledScreen();
        }
    }

    public void a(Runnable runnable, Runnable runnable2, boolean bl) {
        this.i();
        this.f_Gp9HIUZlEV = runnable;
        this.f_6DtmVY9DH5 = runnable2;
        this.f_H6fJt6kYBg = this.f_nmaFWvKuGz;
        this.f_nmaFWvKuGz = 1;
        if (this.H() && this.b()) {
            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.SPAWN;
        } else if (this.H()) {
            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.SEARCH_POWDER;
        } else {
            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.SEARCH_PEARL;
        }

        this.f_Qt1HLNEQAL = 2;
    }

    public int h() {
        return Math.max(0, 1 - Bp0470.A(Items.BLAZE_POWDER));
    }

    public boolean H() {
        return Bp0470.a(Items.ENDER_PEARL, 1);
    }

    public void i() {
        this.f_FDlaz9QX37 = null;
        this.f_ouSsVjCRNh = 0;
        this.f_UJNKlgYT2j = 0;
        this.f_BcAz81Bebi.d();
        this.g();
        Bp0405.c();
        this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.IDLE;
        this.f_Qt1HLNEQAL = 0;
        this.f_VAH8RLcoKb = 0;
        this.f_UwwsxpUUl1 = -1;
        this.f_e6weDIXzxQ = null;
        this.f_7F4bC2nvzO = false;
        this.f_TspwPHutFe = false;
        this.f_hBw7dyg8AO = 0;
        this.f_8HQvF7zX6z = Bp0173.Kw_goto.SEARCH_PEARL;
        this.f_f71tv1nkkw = false;
        this.f_UUVzlHkY5s = 0;
        this.f_1QA0FQzR5B = 0;
        Bp0470.a();
        this.c();
    }

    public String A(String string) {
        String var2 = Formatting.strip(string);
        return var2 == null ? "" : var2.replaceAll("§[0-9a-fk-or]", "");
    }

    public boolean I() {
        ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;
        boolean var2 = var1.getSlot(1).getStack().isOf(Items.ENDER_PEARL);
        boolean var3 = var1.getSlot(2).getStack().isOf(Items.BLAZE_POWDER);
        if (var2 && var3) {
            return true;
        } else {
            return !var2 && !this.a(Items.ENDER_PEARL, 1) ? false : var3 || this.a(Items.BLAZE_POWDER, 2);
        }
    }

    public void b(String string) {
        if (this.D()) {
            if (this.B(string)) {
                if (this.l()) {
                    this.E();
                }
            } else {
                if (string.contains("скрафтить")
                    && string.contains("глаз")
                    && string.contains("эндер")
                    && !string.contains("не выполнено")
                    && !string.contains("выполнено")) {
                    this.f_TspwPHutFe = true;
                } else {
                    if (this.f_TspwPHutFe && string.contains("выполнено") && !string.contains("не выполнено")) {
                        this.f_TspwPHutFe = false;
                        if (!this.l()) {
                            return;
                        }

                        this.E();
                        return;
                    }

                    if (!string.contains("выполнено") && (!string.contains("скрафтить") || !string.contains("глаз"))) {
                        this.f_TspwPHutFe = false;
                    }
                }

                if (this.f_BcAz81Bebi.G()) {
                    this.f_BcAz81Bebi.g(string);
                } else if (this.f_7F4bC2nvzO) {
                    if (this.f_QOWm0Sy1E6 == Bp0173.Kw_goto.SELLMINE_WAIT_CHAT) {
                        if (string.contains("подали предметов") || string.contains("опыт работы") || string.contains("уровень работы")) {
                            this.f_7F4bC2nvzO = false;
                            this.f_hBw7dyg8AO = 0;
                            this.G();
                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.HOLD_GLASS;
                            this.f_Qt1HLNEQAL = 2;
                        }
                    } else if (this.f_QOWm0Sy1E6 == Bp0173.Kw_goto.WAIT_SELL_GLASS) {
                        if (Bp0271.f(string)) {
                            int var2 = Bp0271.B(string);
                            if (var2 > 0) {
                                this.f_UwwsxpUUl1 = var2 + 1;
                                Bp0345.c("§7Лимит цены стекла — выставляем по §f" + var2);
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.SELL_GLASS;
                                this.f_Qt1HLNEQAL = 1;
                                return;
                            }
                        }

                        if (string.contains("общая стоимость") || string.contains("вы получили") && string.contains("маркет")) {
                            this.f_7F4bC2nvzO = false;
                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.SEARCH_PEARL;
                            this.f_Qt1HLNEQAL = 2;
                        }
                    } else if ((this.f_QOWm0Sy1E6 == Bp0173.Kw_goto.WAIT_BUY_PEARL || this.f_QOWm0Sy1E6 == Bp0173.Kw_goto.WAIT_BUY_POWDER)
                        && Bp0271.F(string)) {
                        this.a(
                            1L,
                            this.f_QOWm0Sy1E6 == Bp0173.Kw_goto.WAIT_BUY_PEARL
                                ? Bp0173.Kw_goto.SEARCH_PEARL
                                : Bp0173.Kw_goto.SEARCH_POWDER
                        );
                    } else if (this.f_QOWm0Sy1E6 == Bp0173.Kw_goto.WAIT_BUY_PEARL) {
                        if (Bp0022.a(string)) {
                            Bp0345.c("§7Лот купили раньше — ищем заново");
                            this.f_7F4bC2nvzO = false;
                            this.c();
                            this.G();
                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.SEARCH_PEARL;
                            this.f_Qt1HLNEQAL = 2;
                        } else {
                            if (string.contains("купили") && string.contains("предмет")) {
                                this.f_7F4bC2nvzO = false;
                                this.c();
                                this.G();
                                if (!this.H()) {
                                    this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.SEARCH_PEARL;
                                } else {
                                    this.f_QOWm0Sy1E6 = this.b() ? Bp0173.Kw_goto.SPAWN : Bp0173.Kw_goto.SEARCH_POWDER;
                                }

                                this.f_Qt1HLNEQAL = 2;
                            }
                        }
                    } else {
                        if (this.f_QOWm0Sy1E6 == Bp0173.Kw_goto.WAIT_BUY_POWDER) {
                            if (Bp0022.a(string)) {
                                Bp0345.c("§7Лот купили раньше — ищем заново");
                                this.f_7F4bC2nvzO = false;
                                this.c();
                                this.G();
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.SEARCH_POWDER;
                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            if (string.contains("купили") && string.contains("предмет")) {
                                this.f_7F4bC2nvzO = false;
                                this.c();
                                this.G();
                                this.f_QOWm0Sy1E6 = this.b() ? Bp0173.Kw_goto.SPAWN : Bp0173.Kw_goto.SEARCH_POWDER;
                                this.f_Qt1HLNEQAL = 2;
                            }
                        }
                    }
                }
            }
        }
    }

    public boolean B(String string) {
        return !string.contains("не выполнено") && string.contains("выполнено") ? string.contains("глаз") && string.contains("эндер") : false;
    }

    public Bp0173() {
        this.f_EEhVcHjFMD = -1;
        this.f_0zebnoIBd4 = Items.ENDER_PEARL;
        this.f_28lfSxa6Gg = "эндер";
        this.f_UDgE2hv1R8 = Bp0173.Kw_goto.SEARCH_PEARL;
        this.f_wYJ21B4VRi = Bp0173.Kw_goto.CONFIRM_PEARL;
        this.f_8HQvF7zX6z = Bp0173.Kw_goto.SEARCH_PEARL;
        this.f_BcAz81Bebi = new Bp0271();
        this.f_nmaFWvKuGz = 1;
        this.f_H6fJt6kYBg = 1;
    }

    public boolean j() {
        ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;

        for (int var2 = 1; var2 <= 9; var2++) {
            if (!var1.getSlot(var2).getStack().isEmpty()) {
                this.a(var2, 0, SlotActionType.QUICK_MOVE);
            }
        }

        int var4 = this.A(Items.ENDER_PEARL);
        int var3 = this.A(Items.BLAZE_POWDER);
        if (var4 != -1 && var3 != -1) {
            this.a(var4, 0);
            this.a(1, 1);
            if (!MinecraftClient.getInstance().player.currentScreenHandler.getCursorStack().isEmpty()) {
                this.a(var4, 0);
            }

            var3 = this.A(Items.BLAZE_POWDER);
            if (var3 == -1) {
                return false;
            }

            this.a(var3, 0);
            this.a(2, 1);
            if (!MinecraftClient.getInstance().player.currentScreenHandler.getCursorStack().isEmpty()) {
                this.a(var3, 0);
            }

            return !var1.getSlot(0).getStack().isEmpty() || var1.getSlot(1).getStack().getItem() == Items.ENDER_PEARL;
        } else {
            return false;
        }
    }

    public void a(BlockPos blockPos) {
        IBaritone var2 = this.f();
        if (var2 != null) {
            var2.getCustomGoalProcess().setGoalAndPath(new GoalGetToBlock(blockPos));
        }
    }

    public void a(int i, int j) {
        this.a(i, j, SlotActionType.PICKUP);
    }

    public void J() {
        this.f_BcAz81Bebi.g();
        this.g();
        this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.IDLE;
        this.f_7F4bC2nvzO = false;
        this.f_TspwPHutFe = false;
    }

    public void A(BlockPos blockPos) {
        Vec3d var2 = new Vec3d(blockPos.getX() + 0.5, blockPos.getY() + 0.5, blockPos.getZ() + 0.5);
        BlockHitResult var3 = new BlockHitResult(var2, Direction.UP, blockPos, false);
        MinecraftClient.getInstance().interactionManager.interactBlock(MinecraftClient.getInstance().player, Hand.MAIN_HAND, var3);
        MinecraftClient.getInstance().player.swingHand(Hand.MAIN_HAND);
    }

    public static boolean c(String string) {
        return string.contains("скрафтить") && string.contains("глаз") && string.contains("эндер");
    }

    public void A(Bp0173.Kw_goto kw_goto) {
        this.G();
        this.f_7F4bC2nvzO = false;
        this.f_8HQvF7zX6z = kw_goto;
        Bp0470.a();
        Bp0345.c("§7Инв полный — освобождаем слот");
        this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.ENSURE_BUY_SPACE;
        this.f_Qt1HLNEQAL = 2;
    }

    public void a(int i) {
        this.f_nmaFWvKuGz = Math.max(1, i);
    }

    public void a(Runnable runnable, Runnable runnable2) {
        this.a(runnable, runnable2, false);
    }

    public int B(Item item, String string) {
        ScreenHandler var3 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var4 = Math.max(0, var3.slots.size() - 36);
        String var5 = string.toLowerCase();

        for (int var6 = 0; var6 < var4; var6++) {
            ItemStack var7 = var3.getSlot(var6).getStack();
            if (!var7.isEmpty() && (item == null || var7.getItem() == item)) {
                String var8 = this.a(var7).toLowerCase();
                if (!var8.contains("загрузка")
                    && (var8.contains(var5) || var7.getItem() == item)
                    && (
                        var8.contains("минимальная цена")
                            || var8.contains("нажмите, чтобы купить")
                            || var8.contains("товар по")
                            || var8.contains("итого")
                            || var7.getItem() == item
                    )) {
                    return var6;
                }
            }
        }

        return this.a(item);
    }

    public int B(ItemStack itemStack) {
        for (Text var3 : (Iterable<Text>)(Object)(Bp0345.a(itemStack))) {
            String var4 = this.A(var3.getString()).toLowerCase();
            if (var4.contains("минимальная цена")) {
                Matcher var5 = f_hYa5hhPOk4.matcher(var4);
                if (var5.find()) {
                    try {
                        return Integer.parseInt(var5.group(1).replaceAll("[^0-9]", ""));
                    } catch (NumberFormatException var7) {
                    }
                }
            }
        }

        return -1;
    }

    public void k() {
        this.a("Нужен kit start или баланс");
    }

    public void K() {
        if (this.D() && MinecraftClient.getInstance().player != null) {
            if (this.f_QOWm0Sy1E6 == Bp0173.Kw_goto.SEARCH_GLASS || this.f_QOWm0Sy1E6 == Bp0173.Kw_goto.READ_GLASS_PRICE) {
                Bp0312.A();
            }

            if (this.f_BcAz81Bebi.G()) {
                this.f_ouSsVjCRNh = 0;
                this.f_BcAz81Bebi.e();
            } else if (!this.e()) {
                if (this.f_Qt1HLNEQAL > 0) {
                    this.f_Qt1HLNEQAL--;
                } else {
                    switch (this.f_QOWm0Sy1E6) {
                        case SELLMINE_OPEN:
                            if (Bp0163.B()) {
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.HOLD_GLASS;
                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            this.f_hBw7dyg8AO = 0;
                            if (MinecraftClient.getInstance().currentScreen != null) {
                                MinecraftClient.getInstance().player.closeHandledScreen();
                                this.f_Qt1HLNEQAL = 3;
                                return;
                            }

                            Bp0345.C("/sellmine");
                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.SELLMINE_CLICK_COAL;
                            this.f_Qt1HLNEQAL = 1;
                            break;
                        case SELLMINE_CLICK_COAL:
                            if (!Bp0163.c()) {
                                this.f_hBw7dyg8AO++;
                                if (this.f_hBw7dyg8AO >= 100) {
                                    this.G();
                                    this.f_7F4bC2nvzO = false;
                                    this.f_hBw7dyg8AO = 0;
                                    this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.SELLMINE_OPEN;
                                    this.f_Qt1HLNEQAL = 2;
                                }

                                return;
                            }

                            int var1 = Bp0163.b();
                            if (var1 == -1) {
                                this.f_hBw7dyg8AO++;
                                if (this.f_hBw7dyg8AO >= 100) {
                                    this.G();
                                    this.f_7F4bC2nvzO = false;
                                    this.f_hBw7dyg8AO = 0;
                                    this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.SELLMINE_OPEN;
                                    this.f_Qt1HLNEQAL = 2;
                                }

                                return;
                            }

                            this.a(var1, 0);
                            this.G();
                            this.f_7F4bC2nvzO = true;
                            this.f_hBw7dyg8AO = 0;
                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.SELLMINE_WAIT_CHAT;
                            this.f_Qt1HLNEQAL = 2;
                            break;
                        case SELLMINE_WAIT_CHAT:
                            this.f_hBw7dyg8AO++;
                            if (this.f_hBw7dyg8AO >= 100) {
                                this.f_7F4bC2nvzO = false;
                                this.f_hBw7dyg8AO = 0;
                                this.G();
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.SELLMINE_OPEN;
                                this.f_Qt1HLNEQAL = 2;
                            }
                            break;
                        case HOLD_GLASS:
                            if (!this.b(Items.GLASS)) {
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.SEARCH_PEARL;
                                this.f_Qt1HLNEQAL = 3;
                                return;
                            }

                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.SEARCH_GLASS;
                            this.f_Qt1HLNEQAL = 3;
                            break;
                        case SEARCH_GLASS:
                            Bp0345.C("/market search стекло");
                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.READ_GLASS_PRICE;
                            this.f_Qt1HLNEQAL = 1;
                            break;
                        case READ_GLASS_PRICE:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            int var2 = this.B(Items.GLASS, "стекло");
                            if (var2 == -1) {
                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            if (this.A(MinecraftClient.getInstance().player.currentScreenHandler.slots.get(var2).getStack())) {
                                this.f_Qt1HLNEQAL = 1;
                                return;
                            }

                            this.f_UwwsxpUUl1 = this.B(MinecraftClient.getInstance().player.currentScreenHandler.slots.get(var2).getStack());
                            if (this.f_UwwsxpUUl1 <= 1) {
                                this.a("Не прочитал цену стекла");
                                return;
                            }

                            this.G();
                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.SELL_GLASS;
                            this.f_Qt1HLNEQAL = 3;
                            break;
                        case SELL_GLASS:
                            if (!this.b(Items.GLASS)) {
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.SEARCH_PEARL;
                                this.f_Qt1HLNEQAL = 3;
                                return;
                            }

                            Bp0345.C("/market sell " + (this.f_UwwsxpUUl1 - 1));
                            this.f_7F4bC2nvzO = true;
                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.WAIT_SELL_GLASS;
                            this.f_Qt1HLNEQAL = 2;
                        case WAIT_SELL_GLASS:
                        default:
                            break;
                        case SEARCH_PEARL:
                            if (this.H()) {
                                this.f_QOWm0Sy1E6 = this.b() ? Bp0173.Kw_goto.SPAWN : Bp0173.Kw_goto.SEARCH_POWDER;
                                this.f_Qt1HLNEQAL = 3;
                                return;
                            }

                            if (!Bp0470.b()) {
                                this.A(Bp0173.Kw_goto.SEARCH_PEARL);
                                return;
                            }

                            this.c();
                            Bp0345.c("§7Жемчуг §f" + Bp0470.A(Items.ENDER_PEARL) + "§7/§f1§7 — докуем §f" + this.a());
                            Bp0345.C("/market search эндер");
                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.CLICK_PEARL;
                            this.f_Qt1HLNEQAL = 1;
                            break;
                        case ENSURE_BUY_SPACE:
                            if (Bp0470.a(Items.ENDER_PEARL, Items.BLAZE_POWDER, Items.BLAZE_ROD, Items.ENDER_EYE)) {
                                this.f_Qt1HLNEQAL = 1;
                                return;
                            }

                            if (!Bp0470.b()) {
                                Bp0345.c("§cНет места в инвентаре для покупки");
                                this.a("Инвентарь полон");
                                return;
                            }

                            this.f_QOWm0Sy1E6 = this.f_8HQvF7zX6z;
                            this.f_Qt1HLNEQAL = 3;
                            break;
                        case CLICK_PEARL:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            int var3 = this.b(Items.ENDER_PEARL, "эндер");
                            if (var3 == -1) {
                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            this.a(var3, 0);
                            this.f_VAH8RLcoKb = Math.max(0, this.a() - 1);
                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.BUY_MORE_PEARL;
                            this.f_Qt1HLNEQAL = 1;
                            break;
                        case BUY_MORE_PEARL:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            if (this.f_VAH8RLcoKb > 0) {
                                int var6 = this.B();
                                if (var6 == -1) {
                                    this.f_Qt1HLNEQAL = 3;
                                    return;
                                }

                                this.a(var6, 0);
                                this.f_VAH8RLcoKb--;
                                this.f_Qt1HLNEQAL = 0;
                                return;
                            }

                            this.c();
                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.CONFIRM_PEARL;
                            this.f_Qt1HLNEQAL = 0;
                            break;
                        case CONFIRM_PEARL:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            if (!this.a(Items.ENDER_PEARL, "эндер")) {
                                if (this.a(Items.ENDER_PEARL, Bp0173.Kw_goto.SEARCH_PEARL)) {
                                    return;
                                }

                                this.f_Qt1HLNEQAL = 1;
                                return;
                            }

                            this.f_0zebnoIBd4 = Items.ENDER_PEARL;
                            this.f_28lfSxa6Gg = "эндер";
                            this.f_UDgE2hv1R8 = Bp0173.Kw_goto.SEARCH_PEARL;
                            this.f_wYJ21B4VRi = Bp0173.Kw_goto.CONFIRM_PEARL;
                            this.f_7F4bC2nvzO = true;
                            this.f_G2PCeWGLQY = 0;
                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.WAIT_BUY_PEARL;
                            this.f_Qt1HLNEQAL = 2;
                            break;
                        case WAIT_BUY_PEARL:
                            this.a(this.f_0zebnoIBd4, this.f_28lfSxa6Gg, this.f_UDgE2hv1R8, this.f_wYJ21B4VRi);
                            break;
                        case SEARCH_POWDER:
                            if (this.b()) {
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.SPAWN;
                                this.f_Qt1HLNEQAL = 3;
                                return;
                            }

                            if (!Bp0470.b()) {
                                this.A(Bp0173.Kw_goto.SEARCH_POWDER);
                                return;
                            }

                            if (Bp0470.a(Items.BLAZE_ROD, 1)) {
                                Bp0345.c("§7Крафтим порошок из огненного стержня");
                                this.f_1QA0FQzR5B = 0;
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.CRAFT_POWDER_OPEN;
                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            this.c();
                            this.f_UUVzlHkY5s = 0;
                            if (this.f_f71tv1nkkw) {
                                Bp0345.c("§7Покупаем огненный стержень на порошок");
                                Bp0345.C("/market search огненный стержень");
                            } else {
                                Bp0345.c("§7Порошок §f" + Bp0470.A(Items.BLAZE_POWDER) + "§7/§f1§7 — докуем §f" + this.h());
                                Bp0345.C("/market search огненный порошок");
                            }

                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.CLICK_POWDER;
                            this.f_Qt1HLNEQAL = 1;
                            break;
                        case CLICK_POWDER:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            int var4 = this.b(this.d(), this.A());
                            if (var4 == -1) {
                                if (++this.f_UUVzlHkY5s >= 8) {
                                    this.G();
                                    if (!this.f_f71tv1nkkw) {
                                        Bp0345.c("§7Порошка нет на маркете — берём огненный стержень");
                                        this.f_f71tv1nkkw = true;
                                        this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.SEARCH_POWDER;
                                        this.f_Qt1HLNEQAL = 2;
                                    } else {
                                        this.a("Нет порошка на маркете");
                                    }

                                    return;
                                }

                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            this.a(var4, 0);
                            this.f_VAH8RLcoKb = this.f_f71tv1nkkw ? 0 : Math.max(0, this.h() - 1);
                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.BUY_MORE_POWDER;
                            this.f_Qt1HLNEQAL = 1;
                            break;
                        case BUY_MORE_POWDER:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            if (this.f_VAH8RLcoKb > 0) {
                                int var8 = this.B();
                                if (var8 == -1) {
                                    this.f_Qt1HLNEQAL = 3;
                                    return;
                                }

                                this.a(var8, 0);
                                this.f_VAH8RLcoKb--;
                                this.f_Qt1HLNEQAL = 0;
                                return;
                            }

                            this.c();
                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.CONFIRM_POWDER;
                            this.f_Qt1HLNEQAL = 0;
                            break;
                        case CONFIRM_POWDER:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            if (!this.a(this.d(), this.A())) {
                                if (this.a(this.d(), Bp0173.Kw_goto.SEARCH_POWDER)) {
                                    return;
                                }

                                this.f_Qt1HLNEQAL = 1;
                                return;
                            }

                            this.f_0zebnoIBd4 = this.d();
                            this.f_28lfSxa6Gg = this.A();
                            this.f_UDgE2hv1R8 = Bp0173.Kw_goto.SEARCH_POWDER;
                            this.f_wYJ21B4VRi = Bp0173.Kw_goto.CONFIRM_POWDER;
                            this.f_7F4bC2nvzO = true;
                            this.f_G2PCeWGLQY = 0;
                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.WAIT_BUY_POWDER;
                            this.f_Qt1HLNEQAL = 2;
                            break;
                        case WAIT_BUY_POWDER:
                            this.a(this.f_0zebnoIBd4, this.f_28lfSxa6Gg, this.f_UDgE2hv1R8, this.f_wYJ21B4VRi);
                            break;
                        case SPAWN:
                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.INV_OPEN;
                            this.f_Qt1HLNEQAL = 2;
                            break;
                        case FIND_TABLE:
                            this.f_e6weDIXzxQ = Bp0345.a(32.0F, Blocks.CRAFTING_TABLE);
                            if (this.f_e6weDIXzxQ == null) {
                                this.f_Qt1HLNEQAL = 20;
                                return;
                            }

                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.PATH_TABLE;
                            this.f_Qt1HLNEQAL = 2;
                            break;
                        case PATH_TABLE:
                            if (this.f_e6weDIXzxQ == null) {
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.FIND_TABLE;
                                return;
                            }

                            if (Bp0345.a(this.f_e6weDIXzxQ, 4.0) != null) {
                                this.g();
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.OPEN_TABLE;
                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            this.a(this.f_e6weDIXzxQ);
                            this.f_Qt1HLNEQAL = 4;
                            break;
                        case OPEN_TABLE:
                            if (MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler) {
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.CRAFT_PLACE;
                                this.f_Qt1HLNEQAL = 3;
                                return;
                            }

                            if (this.f_e6weDIXzxQ == null) {
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.FIND_TABLE;
                                return;
                            }

                            int var7 = Bp0345.A(this.f_e6weDIXzxQ);
                            if (var7 < 0) {
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.PATH_TABLE;
                                this.f_Qt1HLNEQAL = 1;
                                return;
                            }

                            this.f_Qt1HLNEQAL = var7 == 1 ? 0 : 4;
                            break;
                        case CRAFT_PLACE:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.OPEN_TABLE;
                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            if (!this.j()) {
                                this.a("Нет жемчуга или порошка");
                                return;
                            }

                            Bp0405.c();
                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.CRAFT_FILL;
                            this.f_Qt1HLNEQAL = 3;
                            break;
                        case CRAFT_FILL:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.OPEN_TABLE;
                                return;
                            }

                            if (Bp0405.a(Items.ENDER_PEARL, Items.BLAZE_POWDER, Items.ENDER_EYE)) {
                                this.f_Qt1HLNEQAL = 1;
                                return;
                            }

                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.CRAFT_SPAM;
                            this.f_Qt1HLNEQAL = 0;
                            break;
                        case CRAFT_SPAM:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.OPEN_TABLE;
                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            if (!MinecraftClient.getInstance().player.currentScreenHandler.getSlot(0).getStack().isEmpty()
                                && !MinecraftClient.getInstance().player.currentScreenHandler.getSlot(1).getStack().isEmpty()) {
                                if (!Bp0405.B()) {
                                    Bp0405.c();
                                    this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.CRAFT_FILL;
                                    this.f_Qt1HLNEQAL = 1;
                                    return;
                                }

                                Bp0048.a(MinecraftClient.getInstance().player.currentScreenHandler, 0);
                                this.f_Qt1HLNEQAL = 0;
                                break;
                            }

                            if (!this.j()) {
                                this.f_Qt1HLNEQAL = 20;
                                return;
                            }

                            this.f_Qt1HLNEQAL = 2;
                            return;
                        case INV_OPEN:
                            if (MinecraftClient.getInstance().currentScreen instanceof InventoryScreen) {
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.INV_PLACE;
                                this.f_Qt1HLNEQAL = 2;
                            } else {
                                if (MinecraftClient.getInstance().currentScreen != null) {
                                    this.G();
                                    this.f_Qt1HLNEQAL = 3;
                                    return;
                                }

                                Bp0048.a();
                                MinecraftClient.getInstance().setScreen(new InventoryScreen(MinecraftClient.getInstance().player));
                                this.f_Qt1HLNEQAL = 3;
                            }
                            break;
                        case INV_PLACE:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof InventoryScreen)) {
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.INV_OPEN;
                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            if (!this.I()) {
                                this.a("Нет жемчуга или порошка");
                                return;
                            }

                            Bp0405.c();
                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.INV_FILL;
                            this.f_Qt1HLNEQAL = 3;
                            break;
                        case INV_FILL:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof InventoryScreen)) {
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.INV_OPEN;
                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            if (Bp0405.a(MinecraftClient.getInstance().player.currentScreenHandler, 9, 44, Items.ENDER_PEARL, Items.BLAZE_POWDER, Items.ENDER_EYE)
                                )
                             {
                                this.f_Qt1HLNEQAL = 1;
                                return;
                            }

                            this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.INV_SPAM;
                            this.f_Qt1HLNEQAL = 3;
                            break;
                        case INV_SPAM:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof InventoryScreen)) {
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.INV_OPEN;
                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            if (MinecraftClient.getInstance().player.currentScreenHandler.getSlot(0).getStack().isEmpty()) {
                                if (!this.I()) {
                                    this.f_Qt1HLNEQAL = 20;
                                    return;
                                }

                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            if (!Bp0405.C()) {
                                Bp0405.c();
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.INV_FILL;
                                this.f_Qt1HLNEQAL = 1;
                                return;
                            }

                            Bp0048.a(MinecraftClient.getInstance().player.currentScreenHandler, 0);
                            this.f_Qt1HLNEQAL = 0;
                            break;
                        case INV_CLEANUP:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof InventoryScreen)) {
                                if (!this.C()) {
                                    this.G();
                                    this.F();
                                    return;
                                }

                                if (MinecraftClient.getInstance().currentScreen != null) {
                                    this.G();
                                    this.f_Qt1HLNEQAL = 3;
                                    return;
                                }

                                Bp0048.a();
                                MinecraftClient.getInstance().setScreen(new InventoryScreen(MinecraftClient.getInstance().player));
                                this.f_Qt1HLNEQAL = 3;
                                return;
                            }

                            if (Bp0405.A()) {
                                this.f_Qt1HLNEQAL = 1;
                                return;
                            }

                            Bp0405.b();
                            this.G();
                            this.F();
                            break;
                        case CRAFT_POWDER_OPEN:
                            if (MinecraftClient.getInstance().currentScreen instanceof InventoryScreen) {
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.CRAFT_POWDER;
                                this.f_Qt1HLNEQAL = 2;
                            } else {
                                if (MinecraftClient.getInstance().currentScreen != null) {
                                    this.G();
                                    this.f_Qt1HLNEQAL = 3;
                                    return;
                                }

                                Bp0048.a();
                                MinecraftClient.getInstance().setScreen(new InventoryScreen(MinecraftClient.getInstance().player));
                                this.f_Qt1HLNEQAL = 3;
                            }
                            break;
                        case CRAFT_POWDER:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof InventoryScreen)) {
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.CRAFT_POWDER_OPEN;
                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            if (this.b()) {
                                this.f_QOWm0Sy1E6 = Bp0173.Kw_goto.SPAWN;
                                this.f_Qt1HLNEQAL = 2;
                                return;
                            }

                            if (++this.f_1QA0FQzR5B > 60) {
                                this.a("Не скрафтился порошок");
                                return;
                            }

                            ScreenHandler var5 = MinecraftClient.getInstance().player.currentScreenHandler;
                            if (var5.getSlot(0).getStack().isOf(Items.BLAZE_POWDER)) {
                                this.a(0, 0, SlotActionType.QUICK_MOVE);
                                this.f_Qt1HLNEQAL = 3;
                                return;
                            }

                            if (!var5.getSlot(1).getStack().isOf(Items.BLAZE_ROD) && !this.a(Items.BLAZE_ROD, 1)) {
                                this.a("Нет огненного стержня");
                                return;
                            }

                            this.f_Qt1HLNEQAL = 2;
                    }
                }
            }
        }
    }

    public void a(int i, int j, SlotActionType slotActionType) {
        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().player.currentScreenHandler != null) {
            Bp0048.a(MinecraftClient.getInstance().player.currentScreenHandler, i, j, slotActionType);
        }
    }

    public boolean l() {
        this.f_H6fJt6kYBg--;
        if (this.f_H6fJt6kYBg > 0) {
            Bp0345.c("§aКвест выполнен §7— Глаза эндера §8(ещё " + this.f_H6fJt6kYBg + ", продолжаем крафт)");
            return false;
        } else {
            Bp0345.c("§aКвест выполнен §7— Глаза эндера");
            return true;
        }
    }

    public enum Kw_goto {
        IDLE,
        SELLMINE_OPEN,
        SELLMINE_CLICK_COAL,
        SELLMINE_WAIT_CHAT,
        HOLD_GLASS,
        SEARCH_GLASS,
        READ_GLASS_PRICE,
        SELL_GLASS,
        WAIT_SELL_GLASS,
        SEARCH_PEARL,
        ENSURE_BUY_SPACE,
        CLICK_PEARL,
        BUY_MORE_PEARL,
        CONFIRM_PEARL,
        WAIT_BUY_PEARL,
        SEARCH_POWDER,
        CLICK_POWDER,
        BUY_MORE_POWDER,
        CONFIRM_POWDER,
        WAIT_BUY_POWDER,
        SPAWN,
        FIND_TABLE,
        PATH_TABLE,
        OPEN_TABLE,
        CRAFT_PLACE,
        CRAFT_FILL,
        CRAFT_SPAM,
        INV_OPEN,
        INV_PLACE,
        INV_FILL,
        INV_SPAM,
        INV_CLEANUP,
        CRAFT_POWDER_OPEN,
        CRAFT_POWDER,
        DONE;

        public static Bp0173.Kw_goto[] a() {
            return new Bp0173.Kw_goto[]{
                IDLE,
                SELLMINE_OPEN,
                SELLMINE_CLICK_COAL,
                SELLMINE_WAIT_CHAT,
                HOLD_GLASS,
                SEARCH_GLASS,
                READ_GLASS_PRICE,
                SELL_GLASS,
                WAIT_SELL_GLASS,
                SEARCH_PEARL,
                ENSURE_BUY_SPACE,
                CLICK_PEARL,
                BUY_MORE_PEARL,
                CONFIRM_PEARL,
                WAIT_BUY_PEARL,
                SEARCH_POWDER,
                CLICK_POWDER,
                BUY_MORE_POWDER,
                CONFIRM_POWDER,
                WAIT_BUY_POWDER,
                SPAWN,
                FIND_TABLE,
                PATH_TABLE,
                OPEN_TABLE,
                CRAFT_PLACE,
                CRAFT_FILL,
                CRAFT_SPAM,
                INV_OPEN,
                INV_PLACE,
                INV_FILL,
                INV_SPAM,
                INV_CLEANUP,
                CRAFT_POWDER_OPEN,
                CRAFT_POWDER,
                DONE
            };
        }
    }
}
