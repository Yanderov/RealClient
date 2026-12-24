package realclient.module.impl.player.autobp;

import net.minecraft.client.MinecraftClient;

import java.util.function.Consumer;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;

public class Bp0194 {
    public int f_fZs1VyvbJy;
    public Consumer f_94GKLtFRJn;
    public String f_OneMDA2b2m;
    public long f_KehjFMu2DX;
    public Item f_gMqLIjRne9;
    public static int f_fDEbINy5eZ;
    public String f_IdL4oXZ8an;
    public Runnable f_7YtFg6Dngs;
    public int f_WZaFMg7zxD;
    public static int f_Fw6a3cmJbw;
    public static int f_gfPytPAUer;
    public static int f_TF9xq1juk4;
    public Bp0194.Kw_goto f_8jWbH6UJRP = Bp0194.Kw_goto.IDLE;
    public int f_kJ2oRHA1wn;
    public static int f_cQUSLcVcIf;

    public void a(String string) {
        this.f_8jWbH6UJRP = Bp0194.Kw_goto.IDLE;
        if (this.f_94GKLtFRJn != null) {
            this.f_94GKLtFRJn.accept(string);
        }
    }

    public void a() {
        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().currentScreen != null) {
            MinecraftClient.getInstance().player.closeHandledScreen();
        }
    }

    public boolean A() {
        return this.f_8jWbH6UJRP != Bp0194.Kw_goto.IDLE;
    }

    public void b() {
        if (this.A() && MinecraftClient.getInstance().player != null) {
            if (this.f_WZaFMg7zxD > 0) {
                this.f_WZaFMg7zxD--;
            } else {
                switch (this.f_8jWbH6UJRP) {
                    case CLICK_LOT:
                        if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                            if (++this.f_fZs1VyvbJy > 40) {
                                this.C();
                            } else {
                                this.f_WZaFMg7zxD = 1;
                            }

                            return;
                        }

                        int var2 = this.e();
                        if (var2 == -1) {
                            if (++this.f_fZs1VyvbJy > 40) {
                                this.a();
                                this.a("nolot");
                            } else {
                                this.f_WZaFMg7zxD = 1;
                            }

                            return;
                        }

                        Bp0048.a(MinecraftClient.getInstance().player.currentScreenHandler, var2, 0, SlotActionType.PICKUP);
                        this.f_8jWbH6UJRP = Bp0194.Kw_goto.CONFIRM;
                        this.f_fZs1VyvbJy = 0;
                        this.f_WZaFMg7zxD = 3;
                        break;
                    case CONFIRM:
                        if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                            this.C();
                            return;
                        }

                        int var1 = this.c();
                        if (var1 != -1) {
                            Bp0048.a(MinecraftClient.getInstance().player.currentScreenHandler, var1, 0, SlotActionType.PICKUP);
                            this.f_8jWbH6UJRP = Bp0194.Kw_goto.WAIT;
                            this.f_fZs1VyvbJy = 0;
                            this.f_WZaFMg7zxD = 1;
                            return;
                        }

                        if (this.d()) {
                            this.a();
                            this.a("money");
                            return;
                        }

                        if (++this.f_fZs1VyvbJy > 40) {
                            this.C();
                        } else {
                            this.f_WZaFMg7zxD = 1;
                        }
                        break;
                    case WAIT:
                        if (++this.f_fZs1VyvbJy > 60) {
                            this.C();
                        }
                }
            }
        }
    }

    public void B() {
        this.f_8jWbH6UJRP = Bp0194.Kw_goto.IDLE;
    }

    public int c() {
        ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var2 = Math.max(0, var1.slots.size() - 36);

        for (int var3 = 0; var3 < var2; var3++) {
            ItemStack var4 = var1.getSlot(var3).getStack();
            if (!var4.isEmpty() && var4.getItem() == this.f_gMqLIjRne9 && Bp0022.A(var4)) {
                return var3;
            }
        }

        return -1;
    }

    public Bp0194() {
        this.f_KehjFMu2DX = -1L;
    }

    public void A(String string) {
        if (this.f_8jWbH6UJRP == Bp0194.Kw_goto.WAIT || this.f_8jWbH6UJRP == Bp0194.Kw_goto.CONFIRM) {
            if (Bp0271.F(string)) {
                this.a("money");
            } else if (Bp0022.a(string)) {
                this.C();
            } else {
                if (string.contains("купили") && string.contains("предмет")) {
                    this.a();
                    this.f_8jWbH6UJRP = Bp0194.Kw_goto.IDLE;
                    Bp0345.c("§aКуплено: §f" + this.f_IdL4oXZ8an);
                    if (this.f_7YtFg6Dngs != null) {
                        this.f_7YtFg6Dngs.run();
                    }
                }
            }
        }
    }

    public void C() {
        if (++this.f_kJ2oRHA1wn > 3) {
            this.a("error");
        } else {
            this.a();
            Bp0345.c("§7Ищем на маркете: §f" + this.f_IdL4oXZ8an + " §7(баланс §f" + Bp0163.A() + "§7)");
            Bp0345.C("/market search " + this.f_OneMDA2b2m);
            this.f_8jWbH6UJRP = Bp0194.Kw_goto.CLICK_LOT;
            this.f_fZs1VyvbJy = 0;
            this.f_WZaFMg7zxD = 3;
        }
    }

    public boolean d() {
        ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var2 = Math.max(0, var1.slots.size() - 36);

        for (int var3 = 0; var3 < var2; var3++) {
            ItemStack var4 = var1.getSlot(var3).getStack();
            if (!var4.isEmpty() && var4.getItem() == this.f_gMqLIjRne9 && Bp0271.B(var4)) {
                this.f_KehjFMu2DX = Bp0271.a(var4);
                return true;
            }
        }

        return false;
    }

    public void a(Item item, String string, String string2, Runnable runnable, Consumer consumer) {
        this.f_gMqLIjRne9 = item;
        this.f_OneMDA2b2m = string;
        this.f_IdL4oXZ8an = string2;
        this.f_7YtFg6Dngs = runnable;
        this.f_94GKLtFRJn = consumer;
        this.f_kJ2oRHA1wn = 0;
        this.f_KehjFMu2DX = -1L;
        this.C();
    }

    public long D() {
        return this.f_KehjFMu2DX;
    }

    public int e() {
        ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var2 = Math.max(0, var1.slots.size() - 36);

        for (int var3 = 0; var3 < var2; var3++) {
            ItemStack var4 = var1.getSlot(var3).getStack();
            if (!var4.isEmpty() && var4.getItem() == this.f_gMqLIjRne9 && !Bp0022.b(var4)) {
                return var3;
            }
        }

        return -1;
    }


    private enum Kw_goto {
        IDLE,
        SEARCH,
        CLICK_LOT,
        CONFIRM,
        WAIT;

        public static Bp0194.Kw_goto[] a() {
            return new Bp0194.Kw_goto[]{IDLE, SEARCH, CLICK_LOT, CONFIRM, WAIT};
        }
    }
}
