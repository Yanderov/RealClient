package realclient.module.impl.player.autobp;

import net.minecraft.client.MinecraftClient;
import realclient.module.impl.player.RwJoiner;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

public class Bp0145 {
    public boolean f_TEnFp5Onwj;
    public int f_TTKRJy9dm9;
    public static int[] f_i66K0kHiwl = new int[]{79, 149};
    public static int f_ZqmRvfijCU;
    public static int f_lnecIySOL2;
    public Bp0145.Kw_goto f_15eJziNOZf = Bp0145.Kw_goto.IDLE;
    public int f_9qtQONrhl9;
    public boolean f_l6OET2zmXT;
    public static Pattern f_KiH3HAogo8 = Pattern.compile("(\\d+)");
    public static int f_6uu1iLxWt0;
    public static int f_RjcZP0eR4g;
    public static int f_DYnZ4qhvsn;
    public List f_POxXuMboYy;
    public int f_givYJjFHPS;
    public List f_a7DZxd9r1r = new ArrayList();
    public static int f_Oss00SG18B;
    public static int f_D4IAfm98nv;
    public int f_cxHLWrpLwP;
    public Runnable f_mfRI5Zb8QS;

    public static boolean a() {
        return Bp0092.a(Items.COMPASS, false) != -1;
    }

    public boolean A() {
        return this.f_15eJziNOZf != Bp0145.Kw_goto.IDLE;
    }


    public void a(boolean bl, boolean bl2, Runnable runnable) {
        this.a(bl, bl2, false, runnable);
    }

    public static void a(String string) {
        if (MinecraftClient.getInstance().player != null) {
            MinecraftClient.getInstance().inGameHud.getChatHud().addMessage(net.minecraft.text.Text.literal(string));
        }
    }

    public void b() {
        this.f_givYJjFHPS++;
        this.f_TTKRJy9dm9 = this.f_givYJjFHPS < this.f_a7DZxd9r1r.size() ? (Integer)this.f_a7DZxd9r1r.get(this.f_givYJjFHPS) : -1;
        this.f_cxHLWrpLwP = 0;
        this.f_15eJziNOZf = Bp0145.Kw_goto.NEXT;
        this.f_9qtQONrhl9 = 0;
    }

    public void B() {
        RwJoiner var1 = C();
        if (this.f_15eJziNOZf == Bp0145.Kw_goto.WAIT_JOIN && var1 != null && var1.enable) {
            var1.d(false);
        }

        this.f_15eJziNOZf = Bp0145.Kw_goto.IDLE;
    }

    public static int a(ItemStack itemStack) {
        for (Text var2 : (Iterable<Text>)(Object)(Bp0345.a(itemStack))) {
            String var3 = Formatting.strip(var2.getString());
            if (var3 != null) {
                String var4 = var3.toLowerCase();
                if (var4.contains("цен") || var4.contains("стоим") || var4.contains("ромаш")) {
                    Matcher var5 = f_KiH3HAogo8.matcher(var3);

                    while (var5.find()) {
                        try {
                            int var6 = Integer.parseInt(var5.group(1));
                            if (var6 == f_i66K0kHiwl[0] || var6 == f_i66K0kHiwl[1]) {
                                return var6;
                            }
                        } catch (NumberFormatException var7) {
                        }
                    }
                }
            }
        }

        return -1;
    }

    public void c() {
        if (this.A() && MinecraftClient.getInstance().player != null) {
            this.f_9qtQONrhl9++;
            switch (this.f_15eJziNOZf) {
                case NEXT:
                    if (this.f_givYJjFHPS >= this.f_a7DZxd9r1r.size()) {
                        this.D();
                        return;
                    }

                    if (Bp0345.B() == this.f_TTKRJy9dm9 && !a()) {
                        this.f_15eJziNOZf = Bp0145.Kw_goto.SETTLE;
                    } else {
                        if (a()) {
                            this.e();
                            return;
                        }

                        if (MinecraftClient.getInstance().currentScreen != null) {
                            MinecraftClient.getInstance().player.closeHandledScreen();
                        }

                        Bp0345.C("/hub");
                        this.f_15eJziNOZf = Bp0145.Kw_goto.WAIT_HUB;
                    }

                    this.f_9qtQONrhl9 = 0;
                    break;
                case WAIT_HUB:
                    if (this.f_9qtQONrhl9 > 20 && a()) {
                        this.e();
                    } else if (this.f_9qtQONrhl9 > 400) {
                        this.f_15eJziNOZf = Bp0145.Kw_goto.NEXT;
                        this.f_9qtQONrhl9 = 0;
                    }
                    break;
                case WAIT_JOIN:
                    RwJoiner var3 = C();
                    if (Bp0345.B() == this.f_TTKRJy9dm9 && !a()) {
                        if (var3 != null && var3.enable) {
                            var3.d(false);
                        }

                        this.f_15eJziNOZf = Bp0145.Kw_goto.SETTLE;
                        this.f_9qtQONrhl9 = 0;
                        return;
                    }

                    if (var3 != null && !var3.enable && var3.f_lFy6gIXYrl) {
                        a("§fГриф #" + this.f_TTKRJy9dm9 + " §7— переполнен, пропуск");
                        this.b();
                        return;
                    }

                    boolean var4 = var3 == null || !var3.enable && a() && this.f_9qtQONrhl9 > 100;
                    if (var4 || this.f_9qtQONrhl9 > 1200) {
                        if (var3 != null && var3.enable) {
                            var3.d(false);
                        }

                        if (++this.f_cxHLWrpLwP >= 3) {
                            a("§fГриф #" + this.f_TTKRJy9dm9 + " §7— не удалось зайти, пропуск");
                            this.b();
                        } else {
                            this.f_15eJziNOZf = Bp0145.Kw_goto.NEXT;
                            this.f_9qtQONrhl9 = 0;
                        }
                    }
                    break;
                case SETTLE:
                    if (this.f_9qtQONrhl9 >= 20) {
                        this.f_15eJziNOZf = Bp0145.Kw_goto.OPEN_SHOP;
                        this.f_9qtQONrhl9 = 0;
                    }
                    break;
                case OPEN_SHOP:
                    if (MinecraftClient.getInstance().currentScreen != null) {
                        MinecraftClient.getInstance().player.closeHandledScreen();
                    }

                    Bp0345.C("/eventshop");
                    this.f_15eJziNOZf = Bp0145.Kw_goto.WAIT_SHOP;
                    this.f_9qtQONrhl9 = 0;
                    break;
                case WAIT_SHOP:
                    if (MinecraftClient.getInstance().currentScreen instanceof HandledScreen
                        && MinecraftClient.getInstance().player.currentScreenHandler instanceof GenericContainerScreenHandler var1
                        && this.f_9qtQONrhl9 > 3
                        && a((ScreenHandler)var1)) {
                        this.a(var1);
                        return;
                    }

                    if (this.f_9qtQONrhl9 > 120) {
                        a("§fГриф #" + this.f_TTKRJy9dm9 + " §7— /eventshop не открылся");
                        this.b();
                    }
            }
        }
    }

    public static RwJoiner C() {
        return RwJoiner.INSTANCE;
    }

    public void a(GenericContainerScreenHandler genericContainerScreenHandler) {
        ItemStack[] var2 = A(genericContainerScreenHandler);
        a("§fГриф #" + this.f_TTKRJy9dm9);
        boolean var3 = false;

        for (int var4 = 0; var4 < var2.length; var4++) {
            ItemStack var5 = var2[var4];
            String var6 = var5 != null && !var5.isEmpty() ? A(var5) : "—";
            a("§7" + var6);
            if (var5 != null && var5.getItem() == Items.PLAYER_HEAD) {
                this.f_POxXuMboYy.add("Гриф #" + this.f_TTKRJy9dm9 + " " + var6 + " - " + f_i66K0kHiwl[var4]);
                var3 = true;
            }
        }

        MinecraftClient.getInstance().player.closeHandledScreen();
        if (var3 && this.f_l6OET2zmXT) {
            Bp0345.b("Шар на грифе #" + this.f_TTKRJy9dm9);
            this.D();
        } else {
            this.b();
        }
    }

    public static ItemStack[] A(GenericContainerScreenHandler genericContainerScreenHandler) {
        int var1 = genericContainerScreenHandler.getRows() * 9;
        ItemStack[] var2 = new ItemStack[f_i66K0kHiwl.length];
        int var3 = var1 - 9;
        ArrayList var4 = new ArrayList();

        for (int var5 = var3; var5 < var1; var5++) {
            ItemStack var6 = genericContainerScreenHandler.getSlot(var5).getStack();
            if (!var6.isEmpty()) {
                var4.add(var6);
                int var7 = a(var6);

                for (int var8 = 0; var8 < f_i66K0kHiwl.length; var8++) {
                    if (var7 == f_i66K0kHiwl[var8] && var2[var8] == null) {
                        var2[var8] = var6;
                    }
                }
            }
        }

        if (var2[0] == null && !var4.isEmpty()) {
            var2[0] = (ItemStack)var4.get(0);
        }

        if (var2[1] == null && var4.size() > 1) {
            var2[1] = (ItemStack)var4.get(1);
        }

        if (var2[0] == null) {
            var2[0] = genericContainerScreenHandler.getSlot(var3 + 1).getStack();
        }

        if (var2[1] == null) {
            var2[1] = genericContainerScreenHandler.getSlot(var3 + 5).getStack();
        }

        return var2;
    }

    public static String A(ItemStack itemStack) {
        String var1 = Formatting.strip(itemStack.getName().getString());
        return var1 == null ? "" : var1.trim();
    }

    public boolean d() {
        return this.f_15eJziNOZf == Bp0145.Kw_goto.WAIT_SHOP;
    }

    public void D() {
        a("§fИтоги проверки:");
        if (this.f_POxXuMboYy.isEmpty()) {
            a("§7Голов игрока не найдено");
        } else {
            for (String var2 : (Iterable<String>)(Object)(this.f_POxXuMboYy)) {
                a("§f" + var2);
            }
        }

        this.f_15eJziNOZf = Bp0145.Kw_goto.IDLE;
        if (this.f_mfRI5Zb8QS != null) {
            this.f_mfRI5Zb8QS.run();
        }
    }

    public Bp0145() {
        this.f_POxXuMboYy = new ArrayList();
    }

    public void e() {
        RwJoiner var1 = C();
        if (var1 == null) {
            Bp0345.b("Нет ServerJoiner");
            this.f_15eJziNOZf = Bp0145.Kw_goto.IDLE;
            if (this.f_mfRI5Zb8QS != null) {
                this.f_mfRI5Zb8QS.run();
            }
        } else {
            var1.a(this.f_TTKRJy9dm9, this.f_TEnFp5Onwj);
            this.f_15eJziNOZf = Bp0145.Kw_goto.WAIT_JOIN;
            this.f_9qtQONrhl9 = 0;
        }
    }

    public void a(boolean bl, boolean bl2, boolean bl3, Runnable runnable) {
        this.a(bl, bl2, bl3, 1, 88, runnable);
    }

    public void a(boolean bl, boolean bl2, boolean bl3, int from, int to, Runnable runnable) {
        this.f_TEnFp5Onwj = bl;
        this.f_l6OET2zmXT = bl2;
        this.f_mfRI5Zb8QS = runnable;
        this.f_POxXuMboYy.clear();
        this.f_a7DZxd9r1r.clear();

        int lo = Math.max(1, Math.min(from, to));
        int hi = Math.min(88, Math.max(from, to));
        for (int var5 = lo; var5 <= hi; var5++) {
            this.f_a7DZxd9r1r.add(var5);
        }

        if (bl3) {
            Collections.shuffle(this.f_a7DZxd9r1r);
        }

        this.f_givYJjFHPS = 0;
        this.f_TTKRJy9dm9 = (Integer)this.f_a7DZxd9r1r.get(0);
        this.f_cxHLWrpLwP = 0;
        this.f_15eJziNOZf = Bp0145.Kw_goto.NEXT;
        this.f_9qtQONrhl9 = 0;
        a("§fПроверка наград §7— грифы §f#" + lo + "–#" + hi + (bl3 ? "§7 в случайном порядке" : ""));
    }

    public static boolean a(ScreenHandler screenHandler) {
        int var1 = screenHandler.slots.size() - 36;

        for (int var2 = 0; var2 < var1; var2++) {
            if (!screenHandler.getSlot(var2).getStack().isEmpty()) {
                return true;
            }
        }

        return false;
    }

    private enum Kw_goto {
        IDLE,
        NEXT,
        WAIT_HUB,
        WAIT_JOIN,
        SETTLE,
        OPEN_SHOP,
        WAIT_SHOP;

        public static Bp0145.Kw_goto[] a() {
            return new Bp0145.Kw_goto[]{IDLE, NEXT, WAIT_HUB, WAIT_JOIN, SETTLE, OPEN_SHOP, WAIT_SHOP};
        }
    }
}
