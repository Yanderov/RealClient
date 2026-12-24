package realclient.module.impl.player.autobp;

import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.registry.Registries;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

public class Bp0271 {
    public int f_4Am8jvJOC5;
    public static Pattern f_BFfuq6VNun = Pattern.compile("вы получили[:\\s]*([\\d\\s,  ]+)", 66);
    public static volatile boolean f_wN6t88PHjC;
    public int f_MugvCkJAbG;
    public static int f_ODErYb7ULu;
    public static Pattern f_hz4Ib5PAxK = Pattern.compile("(\\d[\\d\\s,]*)");
    public int f_vJtfBCrU6E;
    public static volatile boolean f_sd1Rm1KITs;
    public long f_9WhuNhiLET;
    public Set f_RZ9AFrps7W;
    public static Pattern f_Imc2K8Y4Fl = Pattern.compile("на сумму[:\\s]*([\\d\\s,  ]+)", 66);
    public static int f_WbjIafpNY9;
    public Set f_lv2HG3P9Kb;
    public boolean f_vcSrIQIEvA;
    public Item f_HZDhgQh4YG;
    public Bp0271.Kw_case f_a5GAjenear = Bp0271.Kw_case.IDLE;
    public static int f_HXtcZsgahZ;
    public long f_H6JxQXumw8;
    public long f_viPABZ2FMw;
    public static int f_IDQn4vNeqI;
    public int f_tWcVbaRyxC;
    public static int f_KgEu04iuBm;
    public int f_owu7OsMxWl;
    public static int f_lxe4q6chTy;
    public Runnable f_G9d0y4D3yd;
    public static int f_4XhRcJsDmB;
    public static int f_AVWxVe8IFg;
    public static Pattern f_d5uOSBqeR3 = Pattern.compile("общая стоимость[:\\s]*([\\d\\s,  ]+)", 66);
    public int f_Q1BvcY7vE7;
    public Runnable f_I6Ln2InQTx;
    public boolean f_sAGepC1Vyk;
    public static volatile boolean f_y27aDnm1nT;
    public int f_YxNhFgu1ar;
    public static Map f_Rceh9l9lfy = new ConcurrentHashMap();
    public int f_WiP81gO91p = -1;
    public static Pattern f_pA2W82fb72 = Pattern.compile("максимум[:\\s]*([\\d\\s,  ]+)", 66);
    public static int f_exjOvaXypV;
    public static int f_75tZQCLXFR;
    public int f_HOZUpOh8fJ;
    public int f_KGUTjSgYBB;
    public Bp0271.Kw_goto f_bcfZo5QAGd;
    public static int f_2RJngfyFoK;
    public static int f_uOcchlfHKZ;
    public int f_nUgDtaOqos;
    public static volatile boolean f_dtiM2PoCfI;

    public static boolean a(String string) {
        return string != null
            && (
                string.contains("лимит")
                    || string.contains("максимальное количество")
                    || string.contains("слишком много лот")
                    || string.contains("больше нельзя выставить")
            );
    }

    public boolean a(Item item) {
        int var2 = B(item);
        if (var2 == -1) {
            return false;
        }

        if (var2 < 9) {
            MinecraftClient.getInstance().player.getInventory().setSelectedSlot(var2);
            if (MinecraftClient.getInstance().player.networkHandler != null) {
                MinecraftClient.getInstance().player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(var2));
            }

            return true;
        } else {
            int var3 = var2;
            int var4 = MinecraftClient.getInstance().player.getInventory().getSelectedSlot();
            MinecraftClient.getInstance().interactionManager.clickSlot(0, var3, var4, SlotActionType.SWAP, MinecraftClient.getInstance().player);
            MinecraftClient.getInstance().player.getInventory().setSelectedSlot(var4);
            if (MinecraftClient.getInstance().player.networkHandler != null) {
                MinecraftClient.getInstance().player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(var4));
            }

            return MinecraftClient.getInstance().player.getMainHandStack().getItem() == item;
        }
    }

    public void A(String string) {
        Runnable var2 = this.f_G9d0y4D3yd;
        this.d();
        Bp0345.c("§c" + string);
        if (var2 != null) {
            var2.run();
        }
    }

    public static boolean b(String string) {
        if (string == null) {
            return false;
        } else {
            return f(string)
                ? false
                : string.contains("не удалось выставить")
                    || string.contains("нельзя выставить")
                    || string.contains("ошибка при выставлении")
                    || string.contains("недостаточно") && string.contains("предмет")
                    || string.contains("пусто в руке");
        }
    }

    public long a() {
        long var1 = Bp0163.A();
        return var1 < 0L ? this.f_H6JxQXumw8 : var1;
    }

    public static void a(boolean bl) {
        f_Rceh9l9lfy.clear();
        if (bl) {
            f_Rceh9l9lfy.put(Items.GLASS, 7);
            f_Rceh9l9lfy.put(Items.ENDER_EYE, 1);
            f_Rceh9l9lfy.put(Items.GHAST_TEAR, 1);
        }
    }

    public void A() {
        this.f_a5GAjenear = Bp0271.Kw_case.WAIT;
        this.f_KGUTjSgYBB = 0;
        this.f_4Am8jvJOC5 = 0;
        this.f_HOZUpOh8fJ = 2;
    }

    public Bp0271.Kw_goto A(boolean bl) {
        List var2 = F();

        for (Bp0271.Kw_goto var4 : (Iterable<Bp0271.Kw_goto>)(Object)(var2)) {
            if (!this.f_lv2HG3P9Kb.contains(var4.f_ASJyzhM1bj) && !this.f_RZ9AFrps7W.contains(var4.f_ASJyzhM1bj)) {
                return var4;
            }
        }

        if (bl) {
            return null;
        }

        for (Bp0271.Kw_goto var6 : (Iterable<Bp0271.Kw_goto>)(Object)(var2)) {
            if (!this.f_lv2HG3P9Kb.contains(var6.f_ASJyzhM1bj)) {
                return var6;
            }
        }

        return null;
    }

    public void b() {
        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().currentScreen != null) {
            MinecraftClient.getInstance().player.closeHandledScreen();
        }
    }

    public boolean B() {
        if (this.f_9WhuNhiLET > 0L && !this.C()) {
            this.A();
            return true;
        } else {
            this.f_bcfZo5QAGd = this.f_sAGepC1Vyk ? null : this.A(false);
            if (this.f_bcfZo5QAGd == null && this.f_9WhuNhiLET > 0L) {
                this.A();
                return true;
            } else if (this.f_bcfZo5QAGd != null) {
                this.f_WiP81gO91p = -1;
                this.f_owu7OsMxWl = 0;
                this.f_KGUTjSgYBB = 0;
                this.f_vcSrIQIEvA = false;
                this.f_a5GAjenear = Bp0271.Kw_case.HOLD;
                this.f_HOZUpOh8fJ = 2;
                return true;
            } else if (Bp0163.a()) {
                this.f_bcfZo5QAGd = null;
                this.f_vJtfBCrU6E = 0;
                this.f_a5GAjenear = Bp0271.Kw_case.SELLMINE_OPEN;
                this.f_HOZUpOh8fJ = 2;
                return true;
            } else {
                return false;
            }
        }
    }

    public static String A(Item item) {
        Identifier var1 = Registries.ITEM.getId(item);
        return var1 == null ? "" : var1.getPath();
    }

    public void c() {
        long var1 = this.a();
        boolean var3 = this.f_viPABZ2FMw > 0L && var1 < this.f_viPABZ2FMw;
        if (var3) {
            long var6 = this.f_viPABZ2FMw - var1;
            if (this.f_9WhuNhiLET > 0L && !this.C()) {
                Bp0345.c("§7Ждём покупки выставленного лота §f" + var1 + "§7/§f" + this.f_viPABZ2FMw);
                this.f_a5GAjenear = Bp0271.Kw_case.WAIT;
                this.f_KGUTjSgYBB = 0;
                this.f_4Am8jvJOC5 = 0;
                this.f_HOZUpOh8fJ = 4;
            } else {
                Bp0345.c("§7Ещё мало монет §f" + var1 + "§7/§f" + this.f_viPABZ2FMw + "§7 — ещё продажа");
                if (!this.B()) {
                    this.A("Мало монет §f" + var1 + "§7/§f" + this.f_viPABZ2FMw + "§7 и нечего продать");
                }
            }
        } else {
            Runnable var4 = this.f_I6Ln2InQTx;
            this.d();
            if (var4 != null) {
                var4.run();
            }
        }
    }

    public boolean C() {
        if (!this.f_sAGepC1Vyk && this.f_tWcVbaRyxC < 16) {
            long var1 = this.a();
            long var3 = Math.max(0L, this.f_viPABZ2FMw - var1);
            if (this.f_viPABZ2FMw <= 0L) {
                return this.f_tWcVbaRyxC == 0;
            } else if (var3 <= 0L) {
                return false;
            } else if (this.f_RZ9AFrps7W.size() < 8 && this.A(true) != null) {
                return true;
            } else {
                return this.f_9WhuNhiLET >= var3 * 2L ? false : this.A(false) != null;
            }
        } else {
            return false;
        }
    }

    public static int B(String string) {
        if (string == null) {
            return -1;
        }

        Matcher var1 = f_pA2W82fb72.matcher(string);
        if (!var1.find()) {
            return -1;
        }

        long var2 = e(var1.group(1));
        return var2 > 0L && var2 <= 2147483647L ? (int)var2 : -1;
    }

    public static void a(boolean bl, boolean bl2, boolean bl3, boolean bl4) {
        f_sd1Rm1KITs = bl;
        f_wN6t88PHjC = bl2;
        f_y27aDnm1nT = bl3;
        f_dtiM2PoCfI = bl4;
    }

    public Bp0271() {
        this.f_RZ9AFrps7W = new HashSet();
        this.f_lv2HG3P9Kb = new HashSet();
        this.f_Q1BvcY7vE7 = -1;
    }

    public static String c(String string) {
        String var1 = Formatting.strip(string);
        return var1 == null ? "" : var1.replaceAll("§[0-9a-fk-or]", "");
    }

    public int a(Item item, String string) {
        ScreenHandler var3 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var4 = Math.max(0, var3.slots.size() - 36);
        String var5 = string == null ? "" : string.toLowerCase();

        for (int var6 = 0; var6 < var4; var6++) {
            ItemStack var7 = var3.getSlot(var6).getStack();
            if (!var7.isEmpty() && (item == null || var7.getItem() == item)) {
                String var8 = Bp0022.B(var7).toLowerCase();
                if (!Bp0022.b(var7)
                    && (var5.isEmpty() || var8.contains(var5) || var7.getItem() == item)
                    && (
                        var8.contains("минимальная цена")
                            || var8.contains("количество предметов на маркете")
                            || Bp0022.A(var7)
                            || var8.contains("товар по")
                            || var8.contains("итого")
                            || var7.getItem() == item
                    )) {
                    return var6;
                }
            }
        }

        for (int var9 = 0; var9 < var4; var9++) {
            ItemStack var10 = var3.getSlot(var9).getStack();
            if (!var10.isEmpty() && var10.getItem() == item && !Bp0022.b(var10)) {
                return var9;
            }
        }

        return -1;
    }


    public void d() {
        this.f_a5GAjenear = Bp0271.Kw_case.IDLE;
        this.f_HOZUpOh8fJ = 0;
        this.f_owu7OsMxWl = 0;
        this.f_KGUTjSgYBB = 0;
        this.f_4Am8jvJOC5 = 0;
        this.f_vJtfBCrU6E = 0;
        this.f_nUgDtaOqos = 0;
        this.f_WiP81gO91p = -1;
        this.f_viPABZ2FMw = 0L;
        this.f_H6JxQXumw8 = 0L;
        this.f_9WhuNhiLET = 0L;
        this.f_vcSrIQIEvA = false;
        this.f_tWcVbaRyxC = 0;
        this.f_MugvCkJAbG = 0;
        this.f_sAGepC1Vyk = false;
        this.f_YxNhFgu1ar = 0;
        this.f_RZ9AFrps7W.clear();
        this.f_lv2HG3P9Kb.clear();
        this.f_HZDhgQh4YG = null;
        this.f_Q1BvcY7vE7 = -1;
        this.f_bcfZo5QAGd = null;
        this.f_I6Ln2InQTx = null;
        this.f_G9d0y4D3yd = null;
    }

    public static long C(String string) {
        if (string != null && string.contains("общая стоимость")) {
            Matcher var1 = f_d5uOSBqeR3.matcher(string);
            return !var1.find() ? -1L : e(var1.group(1));
        } else {
            return -1L;
        }
    }

    public static void d(String string) {
        if (string != null) {
            if (!string.contains("вы получили") || !string.contains("маркет") && !string.contains("монет")) {
                if (string.contains("на сумму") && !string.contains("выстав") && !string.contains("маркет")) {
                    long var3 = E(string);
                    if (var3 > 0L) {
                        Bp0163.a(var3);
                    }
                }
            } else {
                long var1 = D(string);
                if (var1 <= 0L) {
                    var1 = E(string);
                }

                if (var1 > 0L) {
                    Bp0163.a(var1);
                    Bp0345.c("§7Продажа §a+" + var1 + "§7, баланс с учётом чата: §f" + Bp0163.A());
                }
            }
        }
    }

    public static long a(ItemStack itemStack) {
        if (itemStack != null && !itemStack.isEmpty()) {
            long var1 = -1L;

            for (Text var4 : (Iterable<Text>)(Object)(Bp0345.a(itemStack))) {
                String var5 = c(var4.getString()).toLowerCase().trim();
                if (!var5.isEmpty()) {
                    boolean var6 = var5.contains("итого")
                        || var5.contains("стоимость")
                        || var5.contains("цена")
                        || var5.contains("товар по")
                        || var5.contains("монет");
                    if (var6) {
                        Matcher var7 = f_hz4Ib5PAxK.matcher(var5);
                        if (var7.find()) {
                            try {
                                long var8 = Long.parseLong(var7.group(1).replaceAll("[^0-9]", ""));
                                if (var8 > var1) {
                                    var1 = var8;
                                }
                            } catch (NumberFormatException var10) {
                            }
                        }
                    }
                }
            }

            return var1;
        } else {
            return -1L;
        }
    }

    public static boolean D() {
        return f() != null || Bp0163.a();
    }

    public static long D(String string) {
        if (string != null && string.contains("вы получили")) {
            Matcher var1 = f_BFfuq6VNun.matcher(string);
            if (var1.find()) {
                return e(var1.group(1));
            }

            Matcher var2 = f_hz4Ib5PAxK.matcher(string);
            return var2.find() ? e(var2.group(1)) : -1L;
        } else {
            return -1L;
        }
    }

    public int A(ItemStack itemStack) {
        int var2 = -1;

        for (Text var4 : (Iterable<Text>)(Object)(Bp0345.a(itemStack))) {
            String var5 = c(var4.getString()).toLowerCase();
            boolean var6 = var5.contains("минимальная цена")
                || var5.contains("мин. цена")
                || var5.contains("мин цена")
                || var5.contains("цена от")
                || var5.contains("цена") && var5.contains("минимал");
            if (var6) {
                Matcher var7 = f_hz4Ib5PAxK.matcher(var5);
                if (var7.find()) {
                    try {
                        int var8 = Integer.parseInt(var7.group(1).replaceAll("[^0-9]", ""));
                        if (var8 > var2) {
                            var2 = var8;
                        }
                    } catch (NumberFormatException var9) {
                    }
                }
            }
        }

        return var2;
    }

    public static long e(String string) {
        if (string == null) {
            return -1L;
        }

        String var1 = string.replaceAll("[^0-9]", "");
        if (var1.isEmpty()) {
            return -1L;
        }

        try {
            return Long.parseLong(var1);
        } catch (NumberFormatException var3) {
            return -1L;
        }
    }

    public static long b(ItemStack itemStack) {
        if (itemStack != null && !itemStack.isEmpty()) {
            long var1 = a(itemStack);
            boolean var3 = B(itemStack);
            if (var3 || var1 > 0L && !a(var1)) {
                return var1 > 0L ? var1 : 1L;
            } else {
                return -1L;
            }
        } else {
            return -1L;
        }
    }

    public static long E(String string) {
        if (string == null) {
            return -1L;
        }

        Matcher var1 = f_Imc2K8Y4Fl.matcher(string);
        return !var1.find() ? -1L : e(var1.group(1));
    }

    public void e() {
        if (this.G() && MinecraftClient.getInstance().player != null) {
            if (this.f_a5GAjenear == Bp0271.Kw_case.SEARCH || this.f_a5GAjenear == Bp0271.Kw_case.READ) {
                Bp0312.A();
            }

            if (this.f_HOZUpOh8fJ > 0) {
                this.f_HOZUpOh8fJ--;
            } else {
                switch (this.f_a5GAjenear) {
                    case HOLD:
                        if (!this.a(this.f_bcfZo5QAGd.f_ASJyzhM1bj)) {
                            if (!this.B()) {
                                this.A("Нет предмета для продажи (" + this.f_bcfZo5QAGd.f_DZ6TCSNpiU + ")");
                            }

                            return;
                        }

                        this.f_owu7OsMxWl = 0;
                        if (this.f_HZDhgQh4YG == this.f_bcfZo5QAGd.f_ASJyzhM1bj && this.f_Q1BvcY7vE7 > 1) {
                            this.f_WiP81gO91p = this.f_Q1BvcY7vE7;
                            this.f_a5GAjenear = Bp0271.Kw_case.SELL;
                            this.f_HOZUpOh8fJ = 2;
                        } else {
                            Bp0345.C("/market search " + this.f_bcfZo5QAGd.f_A1WKSjFMje);
                            this.f_a5GAjenear = Bp0271.Kw_case.SEARCH;
                            this.f_HOZUpOh8fJ = 3;
                        }
                        break;
                    case SEARCH:
                        this.f_a5GAjenear = Bp0271.Kw_case.READ;
                        this.f_HOZUpOh8fJ = 1;
                        break;
                    case READ:
                        if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                            if (++this.f_owu7OsMxWl >= 100) {
                                this.f_owu7OsMxWl = 0;
                                this.f_a5GAjenear = Bp0271.Kw_case.HOLD;
                                this.f_HOZUpOh8fJ = 2;
                            } else {
                                this.f_HOZUpOh8fJ = 2;
                            }

                            return;
                        }

                        int var1 = this.a(this.f_bcfZo5QAGd.f_ASJyzhM1bj, this.f_bcfZo5QAGd.f_VyXCbYxbuZ);
                        if (var1 == -1) {
                            if (++this.f_owu7OsMxWl >= 6) {
                                Bp0345.c("§7Нет лотов: §f" + this.f_bcfZo5QAGd.f_DZ6TCSNpiU + "§7 — дальше");
                                this.f_lv2HG3P9Kb.add(this.f_bcfZo5QAGd.f_ASJyzhM1bj);
                                this.b();
                                if (!this.B() && this.f_9WhuNhiLET <= 0L) {
                                    this.A("Нечего выставить на маркет");
                                }
                            } else {
                                this.f_HOZUpOh8fJ = 2;
                            }

                            return;
                        }

                        ItemStack var2 = MinecraftClient.getInstance().player.currentScreenHandler.slots.get(var1).getStack();
                        if (Bp0022.b(var2)) {
                            if (++this.f_owu7OsMxWl >= 100) {
                                this.f_owu7OsMxWl = 0;
                                this.b();
                                this.f_a5GAjenear = Bp0271.Kw_case.HOLD;
                                this.f_HOZUpOh8fJ = 2;
                            } else {
                                this.f_HOZUpOh8fJ = 2;
                            }

                            return;
                        }

                        this.f_owu7OsMxWl = 0;
                        this.f_WiP81gO91p = this.A(var2);
                        if (this.f_WiP81gO91p <= 1) {
                            Bp0345.c("§7Не прочитали цену: §f" + this.f_bcfZo5QAGd.f_DZ6TCSNpiU + "§7 — дальше");
                            this.f_lv2HG3P9Kb.add(this.f_bcfZo5QAGd.f_ASJyzhM1bj);
                            this.b();
                            if (!this.B()) {
                                this.A("Не удалось прочитать цену и нечего продать");
                            }

                            return;
                        }

                        this.f_HZDhgQh4YG = this.f_bcfZo5QAGd.f_ASJyzhM1bj;
                        this.f_Q1BvcY7vE7 = this.f_WiP81gO91p;
                        this.b();
                        this.f_a5GAjenear = Bp0271.Kw_case.SELL;
                        this.f_HOZUpOh8fJ = 3;
                        break;
                    case SELL:
                        if (!this.a(this.f_bcfZo5QAGd.f_ASJyzhM1bj)) {
                            if (!this.B()) {
                                this.A("Нет предмета для продажи (" + this.f_bcfZo5QAGd.f_DZ6TCSNpiU + ")");
                            }

                            return;
                        }

                        this.a(Math.max(1, this.f_WiP81gO91p - 1));
                        break;
                    case WAIT:
                        this.f_KGUTjSgYBB++;
                        this.f_4Am8jvJOC5++;
                        long var8 = this.a();
                        if (this.f_viPABZ2FMw > 0L && var8 >= this.f_viPABZ2FMw) {
                            this.b();
                            this.h();
                        } else {
                            long var5 = Math.max(0L, this.f_viPABZ2FMw - var8);
                            if (this.f_KGUTjSgYBB >= 4 && this.C()) {
                                this.B();
                            } else {
                                boolean var7 = this.f_9WhuNhiLET > 0L && this.f_9WhuNhiLET >= var5;
                                if (this.f_4Am8jvJOC5 >= 300) {
                                    this.f_4Am8jvJOC5 = 0;
                                    Bp0345.c(
                                        "§7Ждём покупки лота §f"
                                            + var8
                                            + "§7/§f"
                                            + this.f_viPABZ2FMw
                                            + (this.f_9WhuNhiLET > 0L ? " §8(выставлено ~" + this.f_9WhuNhiLET + ")" : "")
                                    );
                                }

                                if (this.f_KGUTjSgYBB >= 6000) {
                                    if (!var7 && !this.f_vcSrIQIEvA) {
                                        Bp0345.c("§7Лот не подтвердился — пробуем другое");
                                        this.f_9WhuNhiLET = 0L;
                                        if (!this.B()) {
                                            this.A("Не удалось выставить лот и нечего продать");
                                        }
                                    } else {
                                        this.A("Лот не купили за 5 мин (§f" + var8 + "§7/§f" + this.f_viPABZ2FMw + "§7)");
                                    }
                                }
                            }
                        }
                        break;
                    case SELLMINE_OPEN:
                        if (!Bp0163.a()) {
                            this.c();
                            return;
                        }

                        if (this.f_nUgDtaOqos >= 4) {
                            this.A("Не удалось открыть /sellmine");
                            return;
                        }

                        if (MinecraftClient.getInstance().currentScreen != null) {
                            MinecraftClient.getInstance().player.closeHandledScreen();
                            this.f_HOZUpOh8fJ = 3;
                            return;
                        }

                        Bp0345.c("§7Добор монет §7— /sellmine");
                        Bp0345.C("/sellmine");
                        this.f_nUgDtaOqos++;
                        this.f_vJtfBCrU6E = 0;
                        this.f_a5GAjenear = Bp0271.Kw_case.SELLMINE_CLICK;
                        this.f_HOZUpOh8fJ = 3;
                        break;
                    case SELLMINE_CLICK:
                        if (!Bp0163.c()) {
                            this.f_vJtfBCrU6E++;
                            if (this.f_vJtfBCrU6E >= 100) {
                                this.b();
                                this.f_a5GAjenear = Bp0271.Kw_case.SELLMINE_OPEN;
                                this.f_HOZUpOh8fJ = 2;
                            }

                            return;
                        }

                        int var3 = Bp0163.b();
                        if (var3 == -1) {
                            this.b();
                            this.c();
                            return;
                        }

                        Bp0048.a(MinecraftClient.getInstance().player.currentScreenHandler, var3, 0, SlotActionType.PICKUP);
                        this.b();
                        this.f_vJtfBCrU6E = 0;
                        this.f_a5GAjenear = Bp0271.Kw_case.SELLMINE_WAIT;
                        this.f_HOZUpOh8fJ = 2;
                        break;
                    case SELLMINE_WAIT:
                        this.f_vJtfBCrU6E++;
                        if (this.f_vJtfBCrU6E >= 100) {
                            this.b();
                            this.h();
                        }
                        break;
                    case BALANCE_SYNC:
                        this.c();
                }
            }
        }
    }

    public void E() {
        if (!this.f_vcSrIQIEvA) {
            this.f_9WhuNhiLET = Math.max(0L, this.f_9WhuNhiLET - this.f_MugvCkJAbG);
            this.f_tWcVbaRyxC = Math.max(0, this.f_tWcVbaRyxC - 1);
        }

        this.f_vcSrIQIEvA = false;
    }

    public static boolean f(String string) {
        return string != null && string.contains("слишком высок") && string.contains("максимум");
    }

    public static Bp0271.Kw_goto f() {
        List var0 = F();
        return var0.isEmpty() ? null : (Bp0271.Kw_goto)var0.get(0);
    }

    public static boolean b(Item item) {
        String var1 = A(item);
        return var1.endsWith("_log") || var1.endsWith("_stem") || var1.endsWith("_wood") || var1.endsWith("_hyphae");
    }

    public void a(int i) {
        int var2 = Math.max(1, MinecraftClient.getInstance().player.getMainHandStack().getCount());
        this.f_MugvCkJAbG = i * var2;
        this.f_RZ9AFrps7W.add(this.f_bcfZo5QAGd.f_ASJyzhM1bj);
        this.f_9WhuNhiLET = this.f_9WhuNhiLET + this.f_MugvCkJAbG;
        this.f_tWcVbaRyxC++;
        this.f_vcSrIQIEvA = false;
        Bp0345.c(
            "§7Продаём §f"
                + var2
                + "x "
                + this.f_bcfZo5QAGd.f_DZ6TCSNpiU
                + " §7по §f"
                + i
                + "§7 (лот §f"
                + this.f_tWcVbaRyxC
                + "§7, на маркете ~§f"
                + this.f_9WhuNhiLET
                + "§7)"
        );
        Bp0345.C("/market sell " + i);
        this.f_Q1BvcY7vE7 = i + 1;
        this.A();
    }

    public boolean a(long l, Runnable runnable, Runnable runnable2) {
        this.d();
        this.f_viPABZ2FMw = Math.max(0L, l);
        this.f_I6Ln2InQTx = runnable;
        this.f_G9d0y4D3yd = runnable2;
        long var5 = Bp0163.A();
        this.f_H6JxQXumw8 = Math.max(0L, var5);
        this.f_9WhuNhiLET = 0L;
        this.f_vcSrIQIEvA = false;
        return this.B();
    }

    public static List F() {
        ArrayList var0 = new ArrayList();
        HashSet var1 = new HashSet();
        Bp0271.Kw_goto[] var2 = new Bp0271.Kw_goto[]{
            new Bp0271.Kw_goto(Items.COBWEB, "паутина", "паутин", "паутина"),
            new Bp0271.Kw_goto(Items.GLASS, "стекло", "стекло", "стекло"),
            new Bp0271.Kw_goto(Items.EGG, "яйцо", "яйц", "яйцо"),
            new Bp0271.Kw_goto(Items.CRAFTING_TABLE, "верстак", "верстак", "верстак"),
            new Bp0271.Kw_goto(Items.FURNACE, "печь", "печь", "печь"),
            new Bp0271.Kw_goto(Items.FLETCHING_TABLE, "стол лучника", "лучник", "стол лучника"),
            new Bp0271.Kw_goto(Items.CARTOGRAPHY_TABLE, "стол картографа", "картограф", "стол картографа"),
            new Bp0271.Kw_goto(Items.SMITHING_TABLE, "кузнечный стол", "кузнеч", "кузнечный стол"),
            new Bp0271.Kw_goto(Items.LOOM, "ткацкий станок", "ткацк", "ткацкий станок"),
            new Bp0271.Kw_goto(Items.CHEST, "сундук", "сундук", "сундук"),
            new Bp0271.Kw_goto(Items.IRON_INGOT, "железный слиток", "железн", "железный слиток"),
            new Bp0271.Kw_goto(Items.STRING, "нить", "нит", "нить"),
            new Bp0271.Kw_goto(Items.GUNPOWDER, "порох", "порох", "порох"),
            new Bp0271.Kw_goto(Items.BONE, "кость", "кост", "кость"),
            new Bp0271.Kw_goto(Items.LEATHER, "кожа", "кож", "кожа"),
            new Bp0271.Kw_goto(Items.FEATHER, "перо", "пер", "перо"),
            new Bp0271.Kw_goto(Items.PAPER, "бумага", "бумаг", "бумага"),
            new Bp0271.Kw_goto(Items.COOKED_MUTTON, "жареная баранина", "баран", "жареная баранина"),
            new Bp0271.Kw_goto(Items.COOKED_BEEF, "жареная говядина", "говяд", "жареная говядина"),
            new Bp0271.Kw_goto(Items.COOKED_PORKCHOP, "жареная свинина", "свинин", "жареная свинина"),
            new Bp0271.Kw_goto(Items.COOKED_CHICKEN, "жареная курица", "куриц", "жареная курица"),
            new Bp0271.Kw_goto(Items.COOKED_RABBIT, "жареный кролик", "кролик", "жареный кролик"),
            new Bp0271.Kw_goto(Items.COOKED_SALMON, "жареный лосось", "лосос", "жареный лосось"),
            new Bp0271.Kw_goto(Items.COOKED_COD, "жареная треска", "треск", "жареная треска"),
            new Bp0271.Kw_goto(Items.MUTTON, "сырая баранина", "баран", "сырая баранина"),
            new Bp0271.Kw_goto(Items.BEEF, "сырая говядина", "говяд", "сырая говядина"),
            new Bp0271.Kw_goto(Items.PORKCHOP, "сырая свинина", "свинин", "сырая свинина"),
            new Bp0271.Kw_goto(Items.CHICKEN, "сырая курица", "куриц", "сырая курица"),
            new Bp0271.Kw_goto(Items.ROTTEN_FLESH, "гнилая плоть", "плоть", "гнилая плоть"),
            new Bp0271.Kw_goto(Items.COBBLESTONE, "булыжник", "булыжн", "булыжник"),
            new Bp0271.Kw_goto(Items.SAND, "песок", "песок", "песок"),
            new Bp0271.Kw_goto(Items.STICK, "палка", "палк", "палка")
        };

        for (Bp0271.Kw_goto var6 : var2) {
            if (!c(var6.f_ASJyzhM1bj) && B(var6.f_ASJyzhM1bj) != -1 && var1.add(var6.f_ASJyzhM1bj)) {
                var0.add(var6);
            }
        }

        if (!f_sd1Rm1KITs && MinecraftClient.getInstance().player != null) {
            for (int var7 = 0; var7 < 36; var7++) {
                ItemStack var8 = MinecraftClient.getInstance().player.getInventory().getStack(var7);
                if (!var8.isEmpty() && b(var8.getItem()) && var1.add(var8.getItem())) {
                    String var9 = A(var8.getItem());
                    if (var8.getItem() == Items.OAK_LOG) {
                        var0.add(new Bp0271.Kw_goto(Items.OAK_LOG, "дубовое бревно", "дубов", "дубовые брёвна"));
                    } else {
                        var0.add(new Bp0271.Kw_goto(var8.getItem(), var9.replace('_', ' '), var9.split("_")[0], var9));
                    }
                }
            }
        }

        return var0;
    }

    public void g() {
        this.d();
    }

    public static boolean B(ItemStack itemStack) {
        return itemStack != null && !itemStack.isEmpty() ? F(Bp0022.B(itemStack).toLowerCase()) : false;
    }

    public static boolean F(String string) {
        return string != null
            && (
                string.contains("недостаточно средств")
                    || string.contains("не хватает") && string.contains("монет")
                    || string.contains("мало денег")
                    || string.contains("недостаточно монет")
            );
    }

    public void g(String string) {
        boolean var2 = this.f_a5GAjenear == Bp0271.Kw_case.HOLD
            || this.f_a5GAjenear == Bp0271.Kw_case.SEARCH
            || this.f_a5GAjenear == Bp0271.Kw_case.READ
            || this.f_a5GAjenear == Bp0271.Kw_case.SELL
            || this.f_a5GAjenear == Bp0271.Kw_case.WAIT
            || this.f_a5GAjenear == Bp0271.Kw_case.BALANCE_SYNC;
        if (var2) {
            if (!string.contains("вы получили") || !string.contains("маркет") && !string.contains("монет")) {
                long var6 = C(string);
                if (var6 > 0L) {
                    this.f_vcSrIQIEvA = true;
                    Bp0345.c("§7Лот выставлен на §f" + var6 + "§7 (лотов: §f" + this.f_tWcVbaRyxC + "§7, на маркете ~§f" + this.f_9WhuNhiLET + "§7)");
                } else {
                    if (f(string)) {
                        int var5 = B(string);
                        if (var5 > 0 && this.f_bcfZo5QAGd != null) {
                            this.E();
                            this.f_WiP81gO91p = var5 + 1;
                            this.f_Q1BvcY7vE7 = var5 + 1;
                            this.f_HZDhgQh4YG = this.f_bcfZo5QAGd.f_ASJyzhM1bj;
                            Bp0345.c("§7Лимит цены §f" + this.f_bcfZo5QAGd.f_DZ6TCSNpiU + "§7 — выставляем по §f" + var5);
                            this.f_a5GAjenear = Bp0271.Kw_case.SELL;
                            this.f_HOZUpOh8fJ = 1;
                            this.f_KGUTjSgYBB = 0;
                            return;
                        }
                    }

                    if (a(string)) {
                        this.f_sAGepC1Vyk = true;
                        this.f_9WhuNhiLET = Math.max(0L, this.f_9WhuNhiLET - this.f_MugvCkJAbG);
                        this.f_tWcVbaRyxC = Math.max(0, this.f_tWcVbaRyxC - 1);
                        Bp0345.c("§7Лимит лотов на маркете — ждём покупок");
                        if (this.f_9WhuNhiLET > 0L) {
                            this.A();
                        } else {
                            this.A("Лимит лотов на маркете, а выставленного нет");
                        }
                    } else if (this.f_a5GAjenear == Bp0271.Kw_case.WAIT && b(string)) {
                        Bp0345.c("§7Не выставилось — пробуем другое");
                        if (++this.f_YxNhFgu1ar >= 3) {
                            this.f_sAGepC1Vyk = true;
                        }

                        this.f_9WhuNhiLET = Math.max(0L, this.f_9WhuNhiLET - this.f_MugvCkJAbG);
                        this.f_tWcVbaRyxC = Math.max(0, this.f_tWcVbaRyxC - 1);
                        if (this.f_HZDhgQh4YG != null && this.f_bcfZo5QAGd != null && this.f_bcfZo5QAGd.f_ASJyzhM1bj == this.f_HZDhgQh4YG) {
                            this.f_HZDhgQh4YG = null;
                            this.f_Q1BvcY7vE7 = -1;
                        }

                        if (!this.B() && this.f_9WhuNhiLET <= 0L) {
                            this.A("Не удалось выставить лот и нечего продать");
                        }
                    }
                }
            } else {
                long var3 = D(string);
                if (var3 <= 0L) {
                    var3 = E(string);
                }

                if (var3 > 0L) {
                    this.f_9WhuNhiLET = Math.max(0L, this.f_9WhuNhiLET - var3);
                } else {
                    this.f_9WhuNhiLET = 0L;
                }

                if (this.f_a5GAjenear == Bp0271.Kw_case.WAIT) {
                    this.b();
                    this.h();
                }
            }
        } else {
            if (this.f_a5GAjenear == Bp0271.Kw_case.SELLMINE_WAIT
                && (string.contains("подали предметов") || string.contains("опыт работы") || string.contains("уровень работы") || string.contains("на сумму"))) {
                this.b();
                this.h();
            }
        }
    }

    public static int B(Item item) {
        if (MinecraftClient.getInstance().player == null) {
            return -1;
        }

        int var1 = (Integer)(f_Rceh9l9lfy.getOrDefault(item, 0));
        int var2 = Bp0470.A(item);
        int var3 = -1;
        int var4 = 0;

        for (int var5 = 0; var5 < 36; var5++) {
            ItemStack var6 = MinecraftClient.getInstance().player.getInventory().getStack(var5);
            if (!var6.isEmpty() && var6.getItem() == item && var2 - var6.getCount() >= var1 && var6.getCount() > var4) {
                var3 = var5;
                var4 = var6.getCount();
            }
        }

        return var3;
    }

    public boolean G() {
        return this.f_a5GAjenear != Bp0271.Kw_case.IDLE;
    }

    public static boolean c(Item item) {
        if (item == null) {
            return false;
        } else if (f_sd1Rm1KITs && b(item)) {
            return true;
        } else if (f_wN6t88PHjC && item == Items.IRON_INGOT) {
            return true;
        } else {
            return f_y27aDnm1nT && item == Items.COBBLESTONE ? true : f_dtiM2PoCfI && item == Items.WHEAT;
        }
    }

    public static boolean a(long l) {
        if (l <= 0L) {
            return true;
        }

        long var2 = Bp0163.A();
        return var2 < 0L || var2 >= l;
    }

    public void h() {
        this.f_a5GAjenear = Bp0271.Kw_case.BALANCE_SYNC;
        this.f_HOZUpOh8fJ = 6;
    }

    public enum Kw_case {
        IDLE,
        HOLD,
        SEARCH,
        READ,
        SELL,
        WAIT,
        SELLMINE_OPEN,
        SELLMINE_CLICK,
        SELLMINE_WAIT,
        BALANCE_SYNC;

        public static Bp0271.Kw_case[] a() {
            return new Bp0271.Kw_case[]{IDLE, HOLD, SEARCH, READ, SELL, WAIT, SELLMINE_OPEN, SELLMINE_CLICK, SELLMINE_WAIT, BALANCE_SYNC};
        }
    }

    public static final class Kw_goto {
        public String f_VyXCbYxbuZ;
        public String f_DZ6TCSNpiU;
        public Item f_ASJyzhM1bj;
        public String f_A1WKSjFMje;

        public Kw_goto(Item item, String string, String string2, String string3) {
            this.f_ASJyzhM1bj = item;
            this.f_A1WKSjFMje = string;
            this.f_VyXCbYxbuZ = string2;
            this.f_DZ6TCSNpiU = string3;
        }
    }
}
