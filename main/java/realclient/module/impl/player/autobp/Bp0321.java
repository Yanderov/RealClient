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
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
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

public class Bp0321 {
    public int f_dRDGssoS7a;
    public int f_qSzCD4ToXC;
    public static int f_C0F1Bosegq;
    public Runnable f_nvj6gzleDk;
    public static int f_4vGOGWPeGP;
    public static Pattern f_fEuejSFxcY = Pattern.compile("(\\d[\\d\\s,]*)");
    public int f_vf38KJIT0k;
    public int f_V3Krblnlqi;
    public static int f_F0hKM6tZ38;
    public static int f_2PPgbqsHOs;
    public Runnable f_iKj6Wlsphx;
    public int f_eBs40FDq15;
    public boolean f_8n2xbz3atq;
    public int f_N6rMIUhTOG;
    public Bp0321.Kw_goto f_CfzYRME7fZ;
    public int f_s6UVTIAead;
    public IBaritone f_2NMLhlaAQn;
    public static int f_dOsu1h9xcs;
    public static int f_GlAdp9Zgeo;
    public int f_Qq2FCzLwoS;
    public int f_vskzTDEJdd;
    public static int f_26tPGVCb84;
    public static int[] f_nkKZJoqFIk = new int[]{1, 2, 3, 4, 6, 7, 8, 9};
    public int f_7BmbFGtL25;
    public int f_4DZVDtqu80;
    public static int f_JRFEsMiYJN = Bp0321.f_nkKZJoqFIk.length;
    public static int f_hjJ9U6Lv6V;
    public int f_Ri4vauovUv;
    public static int f_ftzdvH6skz;
    public Bp0271 f_V86XoYaqqa;
    public static int f_ms7Vpgw9qn;
    public static int f_KsanBmXVz9;
    public int f_nBNKxoSWVO;
    public boolean f_VPv60HyF2S;
    public int f_MzSJgnykK6;
    public long f_WwfRfYKSLE;
    public static int f_pPucHBg1Eq;
    public int f_xdk02FzTJX;
    public static int f_M8IcgvBYhd;
    public static int f_3vwcGs4OrN;
    public Bp0321.Kw_goto f_0lyOQ60JAV = Bp0321.Kw_goto.IDLE;
    public static int f_n6KzPgEjI2;
    public BlockPos f_5doYlL17we;
    public static int f_yWOQd8FsKX;
    public static int f_PYoLZ1jz6Y;
    public Bp0321.Kw_goto f_tLKt0E2Ygj;
    public int f_47rdsrzF24;
    public Bp0321.Kw_goto f_5z8NxSBUPh;
    public static Set f_Swv33HB8og = Arrays.stream(Bp0321.Kw_goto.values()).map(Enum::name).collect(Collectors.toSet());
    public static int f_quEkL3n32j;

    public boolean a() {
        return Bp0470.a(Items.GOLD_INGOT, f_JRFEsMiYJN);
    }

    public static boolean a(String string) {
        return string.contains("скрафтить") && string.contains("золот") && string.contains("яблок");
    }

    public void A() {
        this.i();
        this.f_VPv60HyF2S = false;
        this.f_dRDGssoS7a = 0;
        this.f_N6rMIUhTOG = 0;
        this.f_0lyOQ60JAV = this.k();
        this.f_7BmbFGtL25 = 2;
    }

    public boolean a(ItemStack itemStack) {
        return Bp0022.A(itemStack);
    }

    public void a(BlockPos blockPos) {
        Vec3d var2 = new Vec3d(blockPos.getX() + 0.5, blockPos.getY() + 0.5, blockPos.getZ() + 0.5);
        BlockHitResult var3 = new BlockHitResult(var2, Direction.UP, blockPos, false);
        MinecraftClient.getInstance().interactionManager.interactBlock(MinecraftClient.getInstance().player, Hand.MAIN_HAND, var3);
        MinecraftClient.getInstance().player.swingHand(Hand.MAIN_HAND);
    }

    public void b() {
        this.f_MzSJgnykK6 = 0;
        this.f_xdk02FzTJX = 0;
        this.f_vf38KJIT0k = -1;
    }

    public void B() {
        this.f_8n2xbz3atq = false;
        this.d();
        this.f_47rdsrzF24 = 0;
        Bp0405.b();
        this.f_0lyOQ60JAV = Bp0321.Kw_goto.CLEANUP;
        this.f_7BmbFGtL25 = 1;
    }

    public void c() {
        this.b("Нужен kit start или баланс");
    }

    public int a(Item item, String string) {
        ScreenHandler var3 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var4 = Math.max(0, var3.slots.size() - 36);
        String var5 = string == null ? "" : string.toLowerCase();
        int var6 = -1;
        int var7 = -1;

        for (int var8 = 0; var8 < var4; var8++) {
            ItemStack var9 = var3.getSlot(var8).getStack();
            if (!var9.isEmpty() && (item == null || var9.getItem() == item) && (item != Items.APPLE || var9.getItem() != Items.GOLDEN_APPLE)) {
                String var10 = this.b(var9).toLowerCase();
                if ((var5.isEmpty() || var10.contains(var5) || var9.getItem() == item) && this.a(var9)) {
                    if (item != Items.GOLD_INGOT) {
                        return var8;
                    }

                    int var11 = var9.getCount();
                    if (var11 > var7) {
                        var7 = var11;
                        var6 = var8;
                    }
                }
            }
        }

        return var6;
    }

    public boolean A(Item item, String string) {
        int var3 = this.a(item, string);
        if (var3 == -1) {
            return false;
        }

        this.a(var3, 0);
        this.f_vf38KJIT0k = var3;
        this.f_MzSJgnykK6++;
        return true;
    }

    public boolean C() {
        return Bp0470.a(Items.APPLE, 1);
    }

    public void d() {
        IBaritone var1 = this.l();
        if (var1 != null) {
            try {
                var1.getCustomGoalProcess().setGoal(null);
                var1.getPathingBehavior().cancelEverything();
            } catch (Exception var3) {
            }
        }
    }

    public void D() {
        this.d();
        this.f_8n2xbz3atq = false;
        this.f_0lyOQ60JAV = Bp0321.Kw_goto.DONE;
        this.f_VPv60HyF2S = false;
        if (this.f_iKj6Wlsphx != null) {
            this.f_iKj6Wlsphx.run();
        }

        this.f_0lyOQ60JAV = Bp0321.Kw_goto.IDLE;
    }

    public void e() {
        this.d();
        this.f_V86XoYaqqa.g();
        this.f_0lyOQ60JAV = Bp0321.Kw_goto.IDLE;
        this.f_VPv60HyF2S = false;
        this.f_8n2xbz3atq = false;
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


    public void A(BlockPos blockPos) {
        IBaritone var2 = this.l();
        if (var2 != null) {
            var2.getCustomGoalProcess().setGoalAndPath(new GoalGetToBlock(blockPos));
        }
    }

    public int E() {
        return Math.max(0, f_JRFEsMiYJN - Bp0470.A(Items.GOLD_INGOT));
    }

    public void a(int i) {
        this.f_V3Krblnlqi = Math.max(1, i);
    }

    public boolean a(Item item, String string, Bp0321.Kw_goto kw_goto) {
        int var4 = this.b(item, string);
        return var4 == -1 ? false : this.a(MinecraftClient.getInstance().player.currentScreenHandler.getSlot(var4).getStack(), kw_goto);
    }

    public int A(ItemStack itemStack) {
        for (Text var3 : (Iterable<Text>)(Object)(Bp0345.a(itemStack))) {
            String var4 = this.c(var3.getString()).toLowerCase();
            if (var4.contains("минимальная цена")) {
                Matcher var5 = f_fEuejSFxcY.matcher(var4);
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

    public void a(int i, int j, SlotActionType slotActionType) {
        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().player.currentScreenHandler != null) {
            Bp0048.a(MinecraftClient.getInstance().player.currentScreenHandler, i, j, slotActionType);
        }
    }

    public boolean f() {
        ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;

        for (int var2 = 1; var2 <= 9; var2++) {
            if (!var1.getSlot(var2).getStack().isEmpty()) {
                this.a(var2, 0, SlotActionType.QUICK_MOVE);
            }
        }

        int var8 = this.A(Items.APPLE);
        if (var8 == -1) {
            return false;
        }

        this.a(var8, 0);
        this.a(5, 1);
        Bp0405.a(var1, Items.APPLE);

        for (int var6 : f_nkKZJoqFIk) {
            int var7 = this.A(Items.GOLD_INGOT);
            if (var7 == -1) {
                return false;
            }

            this.a(var7, 0);
            this.a(var6, 1);
            Bp0405.a(var1, Items.GOLD_INGOT);
        }

        return !var1.getSlot(0).getStack().isEmpty() || var1.getSlot(5).getStack().getItem() == Items.APPLE;
    }

    public void a(Item item, String string, Bp0321.Kw_goto kw_goto, Bp0321.Kw_goto kw_goto2) {
        if (this.f_VPv60HyF2S) {
            this.f_xdk02FzTJX++;
            if (this.f_xdk02FzTJX >= 30) {
                if (this.f_MzSJgnykK6 < 2 && MinecraftClient.getInstance().currentScreen instanceof HandledScreen) {
                    int var5 = this.f_vf38KJIT0k;
                    if (var5 < 0 || !this.a(var5, item, string)) {
                        var5 = this.a(item, string);
                    }

                    if (var5 != -1) {
                        this.a(var5, 0);
                        this.f_vf38KJIT0k = var5;
                        this.f_MzSJgnykK6++;
                        this.f_xdk02FzTJX = 0;
                        this.f_7BmbFGtL25 = 2;
                    } else {
                        this.f_VPv60HyF2S = false;
                        this.f_xdk02FzTJX = 0;
                        this.f_0lyOQ60JAV = kw_goto2;
                        this.f_7BmbFGtL25 = 1;
                    }
                } else {
                    this.f_VPv60HyF2S = false;
                    this.b();
                    this.i();
                    this.f_0lyOQ60JAV = kw_goto;
                    this.f_7BmbFGtL25 = 2;
                }
            }
        }
    }

    public void a(Runnable runnable, Runnable runnable2) {
        this.a(runnable, runnable2, false);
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

    public void a(int i, int j) {
        this.a(i, j, SlotActionType.PICKUP);
    }

    public void a(Bp0321.Kw_goto kw_goto) {
        this.i();
        this.f_VPv60HyF2S = false;
        this.f_CfzYRME7fZ = kw_goto;
        Bp0470.a();
        Bp0345.c("§7Инв полный — освобождаем слот");
        this.f_0lyOQ60JAV = Bp0321.Kw_goto.ENSURE_BUY_SPACE;
        this.f_7BmbFGtL25 = 2;
    }

    public boolean F() {
        this.f_eBs40FDq15++;
        return this.f_eBs40FDq15 < 100;
    }

    public boolean A(String string) {
        if (string.contains("не выполнено")) {
            return false;
        } else {
            return !string.contains("выполнено")
                ? false
                : string.contains("золот") && string.contains("яблок") || string.contains("скрафтить") && string.contains("яблок");
        }
    }

    public void g() {
        this.f_vskzTDEJdd = 0;
    }

    public boolean G() {
        this.f_nBNKxoSWVO--;
        if (this.f_nBNKxoSWVO > 0) {
            Bp0345.c("§aКвест выполнен §7— Золотые яблоки §8(ещё %d, продолжаем крафт)".formatted(this.f_nBNKxoSWVO));
            return false;
        } else {
            Bp0345.c("§aКвест выполнен §7— Золотые яблоки");
            return true;
        }
    }

    public void h() {
        this.f_0lyOQ60JAV = this.f_tLKt0E2Ygj;
        this.f_7BmbFGtL25 = 2;
    }

    public int H() {
        ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var2 = Math.max(0, var1.slots.size() - 36);

        for (int var3 = 0; var3 < var2; var3++) {
            ItemStack var4 = var1.getSlot(var3).getStack();
            if (!var4.isEmpty()) {
                String var5 = this.b(var4).toLowerCase();
                if (var5.contains("купить больше")) {
                    return var3;
                }
            }
        }

        return -1;
    }

    public int b(Item item, String string) {
        ScreenHandler var3 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var4 = Math.max(0, var3.slots.size() - 36);
        String var5 = string == null ? "" : string.toLowerCase();
        int var6 = -1;
        int var7 = -1;

        for (int var8 = 0; var8 < var4; var8++) {
            ItemStack var9 = var3.getSlot(var8).getStack();
            if (!var9.isEmpty() && (item == null || var9.getItem() == item) && (item != Items.APPLE || var9.getItem() != Items.GOLDEN_APPLE)) {
                String var10 = this.b(var9).toLowerCase();
                if ((var5.isEmpty() || var10.contains(var5) || var9.getItem() == item) && Bp0022.a(var9)) {
                    if (item != Items.GOLD_INGOT) {
                        return var8;
                    }

                    int var11 = var9.getCount();
                    if (var11 > var7) {
                        var7 = var11;
                        var6 = var8;
                    }
                }
            }
        }

        return var6;
    }

    public void i() {
        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().currentScreen != null) {
            MinecraftClient.getInstance().player.closeHandledScreen();
        }
    }

    public Bp0321() {
        this.f_4DZVDtqu80 = -1;
        this.f_vf38KJIT0k = -1;
        this.f_V86XoYaqqa = new Bp0271();
        this.f_tLKt0E2Ygj = Bp0321.Kw_goto.SEARCH_APPLE;
        this.f_CfzYRME7fZ = Bp0321.Kw_goto.SEARCH_GOLD;
        this.f_V3Krblnlqi = 1;
        this.f_nBNKxoSWVO = 1;
    }

    public String b(ItemStack itemStack) {
        StringBuilder var2 = new StringBuilder();

        for (Text var4 : (Iterable<Text>)(Object)(Bp0345.a(itemStack))) {
            var2.append(this.c(var4.getString())).append(' ');
        }

        return var2.toString();
    }

    public void b(String string) {
        Bp0345.b(string);
        this.d();
        this.f_0lyOQ60JAV = Bp0321.Kw_goto.IDLE;
        this.f_VPv60HyF2S = false;
        if (this.f_nvj6gzleDk != null) {
            this.f_nvj6gzleDk.run();
        }
    }

    public void a(long l, Bp0321.Kw_goto kw_goto) {
        this.f_VPv60HyF2S = false;
        this.b();
        this.g();
        this.i();
        this.f_tLKt0E2Ygj = kw_goto;
        this.f_WwfRfYKSLE = Math.max(this.f_WwfRfYKSLE, l);
        if (!Bp0271.D()) {
            this.b("Нужен kit start или баланс");
        } else {
            boolean var4 = this.f_V86XoYaqqa.a(l, this::h, this::c);
            if (!var4) {
                this.b("Нужен kit start или баланс");
            }
        }
    }

    public void B(String string) {
        if (this.K()) {
            if (this.A(string)) {
                if (this.G()) {
                    this.f_VPv60HyF2S = false;
                    this.B();
                }
            } else {
                if (string.contains("скрафтить")
                    && string.contains("золот")
                    && string.contains("яблок")
                    && !string.contains("не выполнено")
                    && !string.contains("выполнено")) {
                    this.f_8n2xbz3atq = true;
                } else {
                    if (this.f_8n2xbz3atq && string.contains("выполнено") && !string.contains("не выполнено")) {
                        this.f_8n2xbz3atq = false;
                        if (!this.G()) {
                            return;
                        }

                        this.f_VPv60HyF2S = false;
                        this.B();
                        return;
                    }

                    if (!string.contains("выполнено") && (!string.contains("скрафтить") || !string.contains("яблок"))) {
                        this.f_8n2xbz3atq = false;
                    }
                }

                if (this.f_V86XoYaqqa.G()) {
                    this.f_V86XoYaqqa.g(string);
                } else if (this.f_VPv60HyF2S) {
                    if (this.f_0lyOQ60JAV == Bp0321.Kw_goto.SELLMINE_WAIT_CHAT) {
                        if (string.contains("подали предметов") || string.contains("опыт работы") || string.contains("уровень работы")) {
                            this.f_VPv60HyF2S = false;
                            this.f_dRDGssoS7a = 0;
                            this.i();
                            this.f_0lyOQ60JAV = this.k();
                            this.f_7BmbFGtL25 = 2;
                        }
                    } else if (this.f_0lyOQ60JAV == Bp0321.Kw_goto.WAIT_BUY_APPLE) {
                        if (Bp0271.F(string)) {
                            this.a(Math.max(this.f_WwfRfYKSLE, 1L), Bp0321.Kw_goto.SEARCH_APPLE);
                        } else if (Bp0022.a(string)) {
                            this.A(Bp0321.Kw_goto.SEARCH_APPLE);
                        } else {
                            if (string.contains("купили") && string.contains("предмет")) {
                                this.f_VPv60HyF2S = false;
                                this.b();
                                this.i();
                                this.f_0lyOQ60JAV = this.J();
                                this.f_7BmbFGtL25 = 2;
                            }
                        }
                    } else if (this.f_0lyOQ60JAV == Bp0321.Kw_goto.WAIT_SELL_GLASS) {
                        if (Bp0271.f(string)) {
                            int var2 = Bp0271.B(string);
                            if (var2 > 0) {
                                this.f_4DZVDtqu80 = var2 + 1;
                                Bp0345.c("§7Лимит цены стекла — выставляем по §f" + var2);
                                this.f_0lyOQ60JAV = Bp0321.Kw_goto.SELL_GLASS;
                                this.f_7BmbFGtL25 = 1;
                                this.f_Qq2FCzLwoS = 0;
                                return;
                            }
                        }

                        if (string.contains("общая стоимость") || string.contains("вы получили") && string.contains("маркет")) {
                            this.f_VPv60HyF2S = false;
                            this.f_0lyOQ60JAV = this.a() ? Bp0321.Kw_goto.SPAWN : Bp0321.Kw_goto.SEARCH_GOLD;
                            this.f_7BmbFGtL25 = 2;
                        }
                    } else {
                        if (this.f_0lyOQ60JAV == Bp0321.Kw_goto.WAIT_BUY_GOLD) {
                            if (Bp0271.F(string)) {
                                this.a(Math.max(this.f_WwfRfYKSLE, 1L), Bp0321.Kw_goto.SEARCH_GOLD);
                                return;
                            }

                            if (Bp0022.a(string)) {
                                this.A(Bp0321.Kw_goto.SEARCH_GOLD);
                                return;
                            }

                            if (string.contains("купили") && string.contains("предмет")) {
                                this.f_VPv60HyF2S = false;
                                this.b();
                                this.i();
                                this.f_0lyOQ60JAV = this.a() ? Bp0321.Kw_goto.SPAWN : Bp0321.Kw_goto.SEARCH_GOLD;
                                this.f_7BmbFGtL25 = 2;
                            }
                        }
                    }
                }
            }
        }
    }

    public void a(Runnable runnable, Runnable runnable2, boolean bl) {
        this.j();
        this.f_iKj6Wlsphx = runnable;
        this.f_nvj6gzleDk = runnable2;
        this.f_nBNKxoSWVO = this.f_V3Krblnlqi;
        this.f_V3Krblnlqi = 1;
        if (this.C() && this.a()) {
            this.f_0lyOQ60JAV = Bp0321.Kw_goto.SPAWN;
        } else if (this.C()) {
            this.f_0lyOQ60JAV = this.J();
        } else {
            this.f_0lyOQ60JAV = Bp0321.Kw_goto.SEARCH_APPLE;
        }

        this.f_7BmbFGtL25 = 2;
    }

    public boolean a(ItemStack itemStack, Bp0321.Kw_goto kw_goto) {
        long var3 = Bp0271.b(itemStack);
        if (var3 < 0L) {
            return false;
        }

        long var5 = Bp0271.a(itemStack);
        if (var5 > 0L) {
            this.f_WwfRfYKSLE = var5;
        }

        long var7 = Bp0163.A();
        Bp0345.c("§7Баланс §f" + var7 + "§7 < §f" + (var5 > 0L ? var5 : "?") + "§7 — продаём лишнее");
        this.a(Math.max(var3, Math.max(this.f_WwfRfYKSLE, 1L)), kw_goto);
        return true;
    }

    public boolean a(boolean bl) {
        if (this.C()) {
            return false;
        } else {
            return !bl && !Bp0163.B() ? Bp0163.a() : false;
        }
    }

    public boolean I() {
        if (this.f_0lyOQ60JAV != this.f_5z8NxSBUPh) {
            this.f_5z8NxSBUPh = this.f_0lyOQ60JAV;
            this.f_s6UVTIAead = 0;
            return false;
        } else if (++this.f_s6UVTIAead < 200) {
            return false;
        } else {
            this.f_s6UVTIAead = 0;
            String var1 = Bp0345.a(this.f_0lyOQ60JAV.name(), f_Swv33HB8og);
            if (var1 == null) {
                return false;
            } else if (++this.f_Ri4vauovUv > 5) {
                this.b("Завис — включите заново");
                return true;
            } else {
                Bp0345.c("§7Завис на шаге §f" + this.f_0lyOQ60JAV.name() + "§7 — закрываем меню и повторяем");
                this.f_VPv60HyF2S = false;
                this.b();
                this.i();
                this.f_0lyOQ60JAV = Bp0321.Kw_goto.valueOf(var1);
                this.f_5z8NxSBUPh = this.f_0lyOQ60JAV;
                this.f_7BmbFGtL25 = 4;
                return true;
            }
        }
    }

    public void j() {
        this.f_5z8NxSBUPh = null;
        this.f_s6UVTIAead = 0;
        this.f_Ri4vauovUv = 0;
        this.d();
        this.f_V86XoYaqqa.d();
        Bp0405.c();
        Bp0405.b();
        this.f_0lyOQ60JAV = Bp0321.Kw_goto.IDLE;
        this.f_7BmbFGtL25 = 0;
        this.f_qSzCD4ToXC = 0;
        this.f_4DZVDtqu80 = -1;
        this.f_5doYlL17we = null;
        this.f_VPv60HyF2S = false;
        this.f_8n2xbz3atq = false;
        this.f_dRDGssoS7a = 0;
        this.f_N6rMIUhTOG = 0;
        this.f_Qq2FCzLwoS = 0;
        this.f_eBs40FDq15 = 0;
        this.f_vskzTDEJdd = 0;
        this.f_47rdsrzF24 = 0;
        this.f_tLKt0E2Ygj = Bp0321.Kw_goto.SEARCH_APPLE;
        this.f_CfzYRME7fZ = Bp0321.Kw_goto.SEARCH_GOLD;
        this.f_WwfRfYKSLE = 0L;
        Bp0470.a();
        this.b();
    }

    public Bp0321.Kw_goto J() {
        return this.a() ? Bp0321.Kw_goto.SPAWN : Bp0321.Kw_goto.SEARCH_GOLD;
    }

    public Bp0321.Kw_goto k() {
        return !this.C() ? Bp0321.Kw_goto.SEARCH_APPLE : this.J();
    }

    public boolean K() {
        return this.f_0lyOQ60JAV != Bp0321.Kw_goto.IDLE && this.f_0lyOQ60JAV != Bp0321.Kw_goto.DONE;
    }

    public String c(String string) {
        String var2 = Formatting.strip(string);
        return var2 == null ? "" : var2.replaceAll("§[0-9a-fk-or]", "");
    }

    public void A(Bp0321.Kw_goto kw_goto) {
        Bp0345.c("§7Лот купили раньше — ищем заново");
        this.f_VPv60HyF2S = false;
        this.b();
        this.g();
        this.i();
        this.f_0lyOQ60JAV = kw_goto;
        this.f_7BmbFGtL25 = 2;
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

            if (item == Items.APPLE && var4.getItem() == Items.GOLDEN_APPLE) {
                return false;
            }

            String var5 = this.b(var4).toLowerCase();
            return string == null || string.isEmpty() || var5.contains(string.toLowerCase()) || item != null && var4.getItem() == item ? this.a(var4) : false;
        } else {
            return false;
        }
    }

    public int B(Item item, String string) {
        ScreenHandler var3 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var4 = Math.max(0, var3.slots.size() - 36);
        String var5 = string == null ? "" : string.toLowerCase();

        for (int var6 = 0; var6 < var4; var6++) {
            ItemStack var7 = var3.getSlot(var6).getStack();
            if (!var7.isEmpty() && (item == null || var7.getItem() == item) && (item != Items.APPLE || var7.getItem() != Items.GOLDEN_APPLE)) {
                String var8 = this.b(var7).toLowerCase();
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

        return this.a(item);
    }

    public IBaritone l() {
        if (this.f_2NMLhlaAQn == null && MinecraftClient.getInstance().player != null) {
            this.f_2NMLhlaAQn = BaritoneAPI.getProvider().getBaritoneForPlayer(MinecraftClient.getInstance().player);
        }

        return this.f_2NMLhlaAQn;
    }

    public void L() {
        this.f_eBs40FDq15 = 0;
    }

    public void m() {
        if (this.K() && MinecraftClient.getInstance().player != null) {
            if (this.f_0lyOQ60JAV == Bp0321.Kw_goto.SEARCH_GLASS || this.f_0lyOQ60JAV == Bp0321.Kw_goto.READ_GLASS_PRICE) {
                Bp0312.A();
            }

            if (this.f_V86XoYaqqa.G()) {
                this.f_s6UVTIAead = 0;
                this.f_V86XoYaqqa.e();
            } else if (!this.I()) {
                if (this.f_7BmbFGtL25 > 0) {
                    this.f_7BmbFGtL25--;
                } else {
                    switch (this.f_0lyOQ60JAV) {
                        case SELLMINE_OPEN:
                            if (!this.a(false)) {
                                this.A();
                                return;
                            }

                            if (this.f_N6rMIUhTOG >= 6) {
                                if (!Bp0163.a()) {
                                    this.A();
                                } else {
                                    this.b("Не открылся /sellmine");
                                }

                                return;
                            }

                            this.f_dRDGssoS7a = 0;
                            if (MinecraftClient.getInstance().currentScreen != null) {
                                MinecraftClient.getInstance().player.closeHandledScreen();
                                this.f_7BmbFGtL25 = 3;
                                return;
                            }

                            Bp0345.C("/sellmine");
                            this.f_N6rMIUhTOG++;
                            this.f_0lyOQ60JAV = Bp0321.Kw_goto.SELLMINE_CLICK_COAL;
                            this.f_7BmbFGtL25 = 1;
                            break;
                        case SELLMINE_CLICK_COAL:
                            if (this.C()) {
                                this.A();
                                return;
                            }

                            if (!Bp0163.c()) {
                                this.f_dRDGssoS7a++;
                                if (this.f_dRDGssoS7a >= 100) {
                                    this.i();
                                    this.f_VPv60HyF2S = false;
                                    this.f_dRDGssoS7a = 0;
                                    this.f_0lyOQ60JAV = Bp0321.Kw_goto.SELLMINE_OPEN;
                                    this.f_7BmbFGtL25 = 2;
                                }

                                return;
                            }

                            if (!Bp0163.a()) {
                                this.A();
                                return;
                            }

                            int var1 = Bp0163.b();
                            if (var1 == -1) {
                                this.f_dRDGssoS7a++;
                                if (this.f_dRDGssoS7a >= 100) {
                                    this.i();
                                    this.f_VPv60HyF2S = false;
                                    this.f_dRDGssoS7a = 0;
                                    this.f_0lyOQ60JAV = Bp0321.Kw_goto.SELLMINE_OPEN;
                                    this.f_7BmbFGtL25 = 2;
                                }

                                return;
                            }

                            this.a(var1, 0);
                            this.i();
                            this.f_VPv60HyF2S = true;
                            this.f_dRDGssoS7a = 0;
                            this.f_N6rMIUhTOG = 0;
                            this.f_0lyOQ60JAV = Bp0321.Kw_goto.SELLMINE_WAIT_CHAT;
                            this.f_7BmbFGtL25 = 2;
                            break;
                        case SELLMINE_WAIT_CHAT:
                            this.f_dRDGssoS7a++;
                            if (this.f_dRDGssoS7a >= 100) {
                                this.f_VPv60HyF2S = false;
                                this.f_dRDGssoS7a = 0;
                                this.i();
                                if (Bp0163.a() && !Bp0163.B()) {
                                    this.f_0lyOQ60JAV = Bp0321.Kw_goto.SELLMINE_OPEN;
                                    this.f_7BmbFGtL25 = 2;
                                } else {
                                    this.A();
                                }
                            }
                            break;
                        case SEARCH_APPLE:
                            if (this.C()) {
                                this.f_0lyOQ60JAV = this.J();
                                this.f_7BmbFGtL25 = 3;
                                return;
                            }

                            if (!Bp0470.b()) {
                                this.a(Bp0321.Kw_goto.SEARCH_APPLE);
                                return;
                            }

                            this.b();
                            this.L();
                            Bp0345.C("/market search Яблоко");
                            this.f_0lyOQ60JAV = Bp0321.Kw_goto.BUY_APPLE;
                            this.f_7BmbFGtL25 = 1;
                            break;
                        case BUY_APPLE:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                                if (!this.F()) {
                                    this.L();
                                    this.f_0lyOQ60JAV = Bp0321.Kw_goto.SEARCH_APPLE;
                                    this.f_7BmbFGtL25 = 2;
                                } else {
                                    this.f_7BmbFGtL25 = 2;
                                }

                                return;
                            }

                            int var2 = this.B(Items.APPLE, "яблоко");
                            if (var2 == -1) {
                                if (!this.F()) {
                                    this.L();
                                    this.f_0lyOQ60JAV = Bp0321.Kw_goto.SEARCH_APPLE;
                                    this.f_7BmbFGtL25 = 2;
                                } else {
                                    this.f_7BmbFGtL25 = 2;
                                }

                                return;
                            }

                            ItemStack var3 = MinecraftClient.getInstance().player.currentScreenHandler.slots.get(var2).getStack();
                            if (!Bp0022.b(var3) && this.a(var3, Bp0321.Kw_goto.SEARCH_APPLE)) {
                                return;
                            }

                            this.L();
                            this.a(var2, 0);
                            this.b();
                            this.g();
                            this.f_0lyOQ60JAV = Bp0321.Kw_goto.CONFIRM_APPLE;
                            this.f_7BmbFGtL25 = 1;
                            break;
                        case CONFIRM_APPLE:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                                if (!this.F()) {
                                    this.L();
                                    this.f_0lyOQ60JAV = Bp0321.Kw_goto.SEARCH_APPLE;
                                    this.f_7BmbFGtL25 = 2;
                                } else {
                                    this.f_7BmbFGtL25 = 2;
                                }

                                return;
                            }

                            this.f_vskzTDEJdd++;
                            if (this.a(Items.APPLE, "яблоко", Bp0321.Kw_goto.SEARCH_APPLE)) {
                                return;
                            }

                            if (!this.A(Items.APPLE, "яблоко")) {
                                if (this.f_vskzTDEJdd >= 80) {
                                    this.g();
                                    this.i();
                                    this.f_0lyOQ60JAV = Bp0321.Kw_goto.SEARCH_APPLE;
                                    this.f_7BmbFGtL25 = 2;
                                    return;
                                }

                                this.f_7BmbFGtL25 = 1;
                                return;
                            }

                            this.g();
                            this.L();
                            this.f_VPv60HyF2S = true;
                            this.f_xdk02FzTJX = 0;
                            this.f_0lyOQ60JAV = Bp0321.Kw_goto.WAIT_BUY_APPLE;
                            this.f_7BmbFGtL25 = 2;
                            break;
                        case WAIT_BUY_APPLE:
                            this.a(Items.APPLE, "яблоко", Bp0321.Kw_goto.SEARCH_APPLE, Bp0321.Kw_goto.CONFIRM_APPLE);
                            break;
                        case HOLD_GLASS:
                            this.f_0lyOQ60JAV = this.a() ? Bp0321.Kw_goto.SPAWN : Bp0321.Kw_goto.SEARCH_GOLD;
                            this.f_7BmbFGtL25 = 3;
                            break;
                        case SEARCH_GLASS:
                            this.L();
                            Bp0345.C("/market search стекло");
                            this.f_0lyOQ60JAV = Bp0321.Kw_goto.READ_GLASS_PRICE;
                            this.f_7BmbFGtL25 = 1;
                            break;
                        case READ_GLASS_PRICE:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                                if (!this.F()) {
                                    this.L();
                                    this.f_0lyOQ60JAV = Bp0321.Kw_goto.SEARCH_GLASS;
                                    this.f_7BmbFGtL25 = 2;
                                } else {
                                    this.f_7BmbFGtL25 = 2;
                                }

                                return;
                            }

                            int var4 = this.a(Items.GLASS, "стекло", false);
                            if (var4 == -1) {
                                if (!this.F()) {
                                    this.L();
                                    this.f_0lyOQ60JAV = Bp0321.Kw_goto.SEARCH_GLASS;
                                    this.f_7BmbFGtL25 = 2;
                                } else {
                                    this.f_7BmbFGtL25 = 2;
                                }

                                return;
                            }

                            if (Bp0022.b(MinecraftClient.getInstance().player.currentScreenHandler.slots.get(var4).getStack())) {
                                if (!this.F()) {
                                    this.L();
                                    this.f_0lyOQ60JAV = Bp0321.Kw_goto.SEARCH_GLASS;
                                    this.f_7BmbFGtL25 = 2;
                                } else {
                                    this.f_7BmbFGtL25 = 1;
                                }

                                return;
                            }

                            this.L();
                            this.f_4DZVDtqu80 = this.A(MinecraftClient.getInstance().player.currentScreenHandler.slots.get(var4).getStack());
                            if (this.f_4DZVDtqu80 <= 1) {
                                this.b("Не прочитал цену стекла");
                                return;
                            }

                            this.i();
                            this.f_0lyOQ60JAV = Bp0321.Kw_goto.SELL_GLASS;
                            this.f_7BmbFGtL25 = 3;
                            break;
                        case SELL_GLASS:
                            if (!this.b(Items.GLASS)) {
                                this.b("Нет стекла");
                                return;
                            }

                            int var5 = this.f_4DZVDtqu80 - 1;
                            Bp0345.C("/market sell " + var5);
                            this.f_VPv60HyF2S = true;
                            this.f_Qq2FCzLwoS = 0;
                            this.f_0lyOQ60JAV = Bp0321.Kw_goto.WAIT_SELL_GLASS;
                            this.f_7BmbFGtL25 = 2;
                            break;
                        case WAIT_SELL_GLASS:
                            this.f_Qq2FCzLwoS++;
                            if (this.f_Qq2FCzLwoS >= 100) {
                                this.f_VPv60HyF2S = false;
                                this.f_Qq2FCzLwoS = 0;
                                this.i();
                                this.f_0lyOQ60JAV = Bp0321.Kw_goto.SEARCH_GOLD;
                                this.f_7BmbFGtL25 = 2;
                            }
                            break;
                        case SEARCH_GOLD:
                            if (this.a()) {
                                this.f_0lyOQ60JAV = Bp0321.Kw_goto.SPAWN;
                                this.f_7BmbFGtL25 = 3;
                                return;
                            }

                            if (!Bp0470.b()) {
                                this.a(Bp0321.Kw_goto.SEARCH_GOLD);
                                return;
                            }

                            this.b();
                            this.L();
                            int var6 = this.E();
                            Bp0345.c("§7Золото §f" + Bp0470.A(Items.GOLD_INGOT) + "§7/§f" + f_JRFEsMiYJN + "§7 — докуем §f" + var6);
                            Bp0345.C("/market search золотой слиток");
                            this.f_0lyOQ60JAV = Bp0321.Kw_goto.CLICK_GOLD;
                            this.f_7BmbFGtL25 = 1;
                            break;
                        case ENSURE_BUY_SPACE:
                            if (Bp0470.a(Items.APPLE, Items.GOLD_INGOT, Items.GOLDEN_APPLE)) {
                                this.f_7BmbFGtL25 = 1;
                                return;
                            }

                            if (!Bp0470.b()) {
                                Bp0345.c("§cНет места в инвентаре для покупки");
                                this.b("Инвентарь полон");
                                return;
                            }

                            this.f_0lyOQ60JAV = this.f_CfzYRME7fZ;
                            this.f_7BmbFGtL25 = 3;
                            break;
                        case CLICK_GOLD:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                                if (!this.F()) {
                                    this.L();
                                    this.f_0lyOQ60JAV = Bp0321.Kw_goto.SEARCH_GOLD;
                                    this.f_7BmbFGtL25 = 2;
                                } else {
                                    this.f_7BmbFGtL25 = 2;
                                }

                                return;
                            }

                            int var7 = this.B(Items.GOLD_INGOT, "золот");
                            if (var7 == -1) {
                                if (!this.F()) {
                                    this.L();
                                    this.f_0lyOQ60JAV = Bp0321.Kw_goto.SEARCH_GOLD;
                                    this.f_7BmbFGtL25 = 2;
                                } else {
                                    this.f_7BmbFGtL25 = 2;
                                }

                                return;
                            }

                            this.L();
                            this.a(var7, 0);
                            this.f_qSzCD4ToXC = Math.max(0, this.E() - 1);
                            this.f_0lyOQ60JAV = Bp0321.Kw_goto.BUY_MORE;
                            this.f_7BmbFGtL25 = 1;
                            break;
                        case BUY_MORE:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                                this.f_7BmbFGtL25 = 2;
                                return;
                            }

                            if (this.f_qSzCD4ToXC > 0) {
                                int var10 = this.H();
                                if (var10 == -1) {
                                    this.f_7BmbFGtL25 = 3;
                                    return;
                                }

                                this.a(var10, 0);
                                this.f_qSzCD4ToXC--;
                                this.f_7BmbFGtL25 = 0;
                                return;
                            }

                            this.b();
                            this.g();
                            this.f_0lyOQ60JAV = Bp0321.Kw_goto.CONFIRM_GOLD;
                            this.f_7BmbFGtL25 = 0;
                            break;
                        case CONFIRM_GOLD:
                            if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
                                if (!this.F()) {
                                    this.L();
                                    this.f_0lyOQ60JAV = Bp0321.Kw_goto.SEARCH_GOLD;
                                    this.f_7BmbFGtL25 = 2;
                                } else {
                                    this.f_7BmbFGtL25 = 2;
                                }

                                return;
                            }

                            this.f_vskzTDEJdd++;
                            if (this.a(Items.GOLD_INGOT, "золот", Bp0321.Kw_goto.SEARCH_GOLD)) {
                                return;
                            }

                            if (!this.A(Items.GOLD_INGOT, "золот")) {
                                if (this.f_vskzTDEJdd >= 80) {
                                    this.g();
                                    this.i();
                                    this.f_0lyOQ60JAV = Bp0321.Kw_goto.SEARCH_GOLD;
                                    this.f_7BmbFGtL25 = 2;
                                    return;
                                }

                                this.f_7BmbFGtL25 = 1;
                                return;
                            }

                            this.g();
                            this.L();
                            this.f_VPv60HyF2S = true;
                            this.f_xdk02FzTJX = 0;
                            this.f_0lyOQ60JAV = Bp0321.Kw_goto.WAIT_BUY_GOLD;
                            this.f_7BmbFGtL25 = 2;
                            break;
                        case WAIT_BUY_GOLD:
                            this.a(Items.GOLD_INGOT, "золот", Bp0321.Kw_goto.SEARCH_GOLD, Bp0321.Kw_goto.CONFIRM_GOLD);
                            break;
                        case SPAWN:
                            if (Bp0345.a(15.0F, Blocks.CRAFTING_TABLE) != null) {
                                this.f_0lyOQ60JAV = Bp0321.Kw_goto.FIND_TABLE;
                                this.f_7BmbFGtL25 = 1;
                            } else {
                                Bp0345.C("/spawn");
                                this.f_0lyOQ60JAV = Bp0321.Kw_goto.FIND_TABLE;
                                this.f_7BmbFGtL25 = 2;
                            }
                            break;
                        case FIND_TABLE:
                            this.f_5doYlL17we = Bp0345.a(32.0F, Blocks.CRAFTING_TABLE);
                            if (this.f_5doYlL17we == null) {
                                this.f_7BmbFGtL25 = 2;
                                return;
                            }

                            this.f_0lyOQ60JAV = Bp0321.Kw_goto.PATH_TABLE;
                            this.f_7BmbFGtL25 = 2;
                            break;
                        case PATH_TABLE:
                            if (this.f_5doYlL17we == null) {
                                this.f_0lyOQ60JAV = Bp0321.Kw_goto.FIND_TABLE;
                                return;
                            }

                            if (Bp0345.a(this.f_5doYlL17we, 4.0) != null) {
                                this.d();
                                this.f_0lyOQ60JAV = Bp0321.Kw_goto.OPEN_TABLE;
                                this.f_7BmbFGtL25 = 2;
                                return;
                            }

                            this.A(this.f_5doYlL17we);
                            this.f_7BmbFGtL25 = 4;
                            break;
                        case OPEN_TABLE:
                            if (MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler) {
                                this.f_0lyOQ60JAV = Bp0321.Kw_goto.DROP_GOLDEN_APPLES;
                                this.f_7BmbFGtL25 = 2;
                                return;
                            }

                            if (this.f_5doYlL17we == null) {
                                this.f_0lyOQ60JAV = Bp0321.Kw_goto.FIND_TABLE;
                                return;
                            }

                            int var8 = Bp0345.A(this.f_5doYlL17we);
                            if (var8 < 0) {
                                this.f_0lyOQ60JAV = Bp0321.Kw_goto.PATH_TABLE;
                                this.f_7BmbFGtL25 = 1;
                                return;
                            }

                            this.f_7BmbFGtL25 = var8 == 1 ? 0 : 4;
                            break;
                        case DROP_GOLDEN_APPLES:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_0lyOQ60JAV = Bp0321.Kw_goto.OPEN_TABLE;
                                this.f_7BmbFGtL25 = 2;
                                return;
                            }

                            int var9 = this.A(Items.GOLDEN_APPLE);
                            if (var9 != -1) {
                                this.a(var9, 1, SlotActionType.THROW);
                                this.f_7BmbFGtL25 = 1;
                                return;
                            }

                            this.f_0lyOQ60JAV = Bp0321.Kw_goto.CRAFT_PLACE;
                            this.f_7BmbFGtL25 = 2;
                            break;
                        case CRAFT_PLACE:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_0lyOQ60JAV = Bp0321.Kw_goto.OPEN_TABLE;
                                this.f_7BmbFGtL25 = 2;
                                return;
                            }

                            if (!this.f()) {
                                this.b("Нет яблок или золота");
                                return;
                            }

                            Bp0405.c();
                            this.f_0lyOQ60JAV = Bp0321.Kw_goto.CRAFT_FILL;
                            this.f_7BmbFGtL25 = 3;
                            break;
                        case CRAFT_FILL:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_0lyOQ60JAV = Bp0321.Kw_goto.OPEN_TABLE;
                                return;
                            }

                            if (Bp0405.a(Items.APPLE, Items.GOLD_INGOT, Items.GOLDEN_APPLE)) {
                                this.f_7BmbFGtL25 = 1;
                                return;
                            }

                            this.f_0lyOQ60JAV = Bp0321.Kw_goto.CRAFT_SPAM;
                            this.f_7BmbFGtL25 = 0;
                            break;
                        case CRAFT_SPAM:
                            if (!(MinecraftClient.getInstance().player.currentScreenHandler instanceof CraftingScreenHandler)) {
                                this.f_0lyOQ60JAV = Bp0321.Kw_goto.OPEN_TABLE;
                                this.f_7BmbFGtL25 = 2;
                                return;
                            }

                            if (!MinecraftClient.getInstance().player.currentScreenHandler.getSlot(5).getStack().isEmpty()
                                && !MinecraftClient.getInstance().player.currentScreenHandler.getSlot(0).getStack().isEmpty()) {
                                if (!Bp0405.B()) {
                                    Bp0405.c();
                                    this.f_0lyOQ60JAV = Bp0321.Kw_goto.CRAFT_FILL;
                                    this.f_7BmbFGtL25 = 1;
                                    return;
                                }

                                Bp0048.a(MinecraftClient.getInstance().player.currentScreenHandler, 0);
                                this.f_7BmbFGtL25 = 0;
                                break;
                            }

                            if (!this.f()) {
                                this.f_7BmbFGtL25 = 20;
                                return;
                            }

                            this.f_7BmbFGtL25 = 2;
                            return;
                        case CLEANUP:
                            if (this.f_47rdsrzF24 == 0) {
                                Bp0405.b();
                                this.f_47rdsrzF24 = 1;
                            }

                            if (Bp0405.e()) {
                                if (Bp0405.a()) {
                                    this.f_7BmbFGtL25 = 1;
                                    return;
                                }
                            } else if (Bp0405.d()) {
                                this.f_7BmbFGtL25 = 1;
                                return;
                            }

                            Bp0405.b();
                            this.f_0lyOQ60JAV = Bp0321.Kw_goto.CLEANUP_CLOSE;
                            this.f_7BmbFGtL25 = 1;
                            break;
                        case CLEANUP_CLOSE:
                            this.i();
                            if (MinecraftClient.getInstance().currentScreen != null) {
                                this.f_7BmbFGtL25 = 2;
                                return;
                            }

                            this.D();
                    }
                }
            }
        }
    }

    public int a(Item item, String string, boolean bl) {
        ScreenHandler var4 = MinecraftClient.getInstance().player.currentScreenHandler;
        int var5 = Math.max(0, var4.slots.size() - 36);
        String var6 = string.toLowerCase();

        for (int var7 = 0; var7 < var5; var7++) {
            ItemStack var8 = var4.getSlot(var7).getStack();
            if (!var8.isEmpty() && (item == null || var8.getItem() == item) && (item != Items.APPLE || var8.getItem() != Items.GOLDEN_APPLE)) {
                String var9 = this.b(var8).toLowerCase();
                if (!Bp0022.b(var8)
                    && (var9.contains(var6) || item != null && var8.getItem() == item)
                    && (!bl || var9.contains("купить") || var9.contains("товар") || Bp0022.A(var8))
                    && (
                        var9.contains("минимальная цена")
                            || var9.contains("количество предметов на маркете")
                            || Bp0022.A(var8)
                            || var9.contains("товар по")
                            || var9.contains("итого")
                            || var8.getItem() == item
                    )) {
                    return var7;
                }
            }
        }

        for (int var10 = 0; var10 < var5; var10++) {
            ItemStack var11 = var4.getSlot(var10).getStack();
            if (!var11.isEmpty() && var11.getItem() == item && !Bp0022.b(var11)) {
                return var10;
            }
        }

        return -1;
    }

    public enum Kw_goto {
        IDLE,
        SELLMINE_OPEN,
        SELLMINE_CLICK_COAL,
        SELLMINE_WAIT_CHAT,
        SEARCH_APPLE,
        BUY_APPLE,
        CONFIRM_APPLE,
        WAIT_BUY_APPLE,
        HOLD_GLASS,
        SEARCH_GLASS,
        READ_GLASS_PRICE,
        SELL_GLASS,
        WAIT_SELL_GLASS,
        SEARCH_GOLD,
        ENSURE_BUY_SPACE,
        CLICK_GOLD,
        BUY_MORE,
        CONFIRM_GOLD,
        WAIT_BUY_GOLD,
        SPAWN,
        FIND_TABLE,
        PATH_TABLE,
        OPEN_TABLE,
        DROP_GOLDEN_APPLES,
        CRAFT_PLACE,
        CRAFT_FILL,
        CRAFT_SPAM,
        CLEANUP,
        CLEANUP_CLOSE,
        DONE;

        public static Bp0321.Kw_goto[] a() {
            return new Bp0321.Kw_goto[]{
                IDLE,
                SELLMINE_OPEN,
                SELLMINE_CLICK_COAL,
                SELLMINE_WAIT_CHAT,
                SEARCH_APPLE,
                BUY_APPLE,
                CONFIRM_APPLE,
                WAIT_BUY_APPLE,
                HOLD_GLASS,
                SEARCH_GLASS,
                READ_GLASS_PRICE,
                SELL_GLASS,
                WAIT_SELL_GLASS,
                SEARCH_GOLD,
                ENSURE_BUY_SPACE,
                CLICK_GOLD,
                BUY_MORE,
                CONFIRM_GOLD,
                WAIT_BUY_GOLD,
                SPAWN,
                FIND_TABLE,
                PATH_TABLE,
                OPEN_TABLE,
                DROP_GOLDEN_APPLES,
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
