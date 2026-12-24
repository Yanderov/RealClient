package realclient.module.impl.player;

import net.minecraft.client.MinecraftClient;
import realclient.event.Event;
import realclient.module.api.Category;
import realclient.module.api.Module;
import realclient.module.impl.player.autobp.*;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.pathing.goals.GoalNear;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ButtonBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.FenceGateBlock;
import net.minecraft.block.LeverBlock;
import net.minecraft.block.NoteBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult.Type;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.BlockPos.Mutable;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.RaycastContext.FluidHandling;
import net.minecraft.world.RaycastContext.ShapeType;

@realclient.module.api.IModule(name = "AutoBp", description = "Completes server quests automatically (Battle Pass)", category = realclient.module.api.Category.PVE, bind = -1)
public class AutoBp extends Module {
    public boolean f_rxRxV4XGYI;
    public int f_9hLVZiaad7;
    public int f_CpZfNCjk1C;
    public Vec2f f_rUe2pkiY0U;
    public static String f_UP2HR2RUDb = "200";
    public static String f_nAsbvDnfSR = "награда";
    public int f_PChGzoi6k4;
    public static int f_i4EDFGWTzy;
    public static String f_W8DPY1k9T5 = "/rtpdefault";
    public static String f_3ZXUmqvSjr = "скрафтить 30000";
    public int f_i3GHQLTtar;
    public int f_BiCkR0rHSm;
    public int f_Ydk2gchf2K;
    public static int f_Y68DGe9P9o;
    public static int f_1HKgabB7vN;
    public static int f_SGyiWCgTQx;
    public int f_rNhiHDCtut;
    public boolean f_jdbtXkAsuF;
    public BlockPos f_rTpY3AFMle;
    public static String f_QGK1rXXYD3 = "сломать 200 предметов выполнено";
    public boolean f_R5H6K4MeGm;
    public int f_iCqtygGh1A;
    public int f_L3kdCMPDrV;
    public int f_YVpxygMpLh;
    public ArrayDeque f_Ng00qK1Jr6;
    public int f_1yingScmZE;
    public boolean f_TvrDQ8nMbr;
    public boolean f_DKNJFuKyWU;
    public long f_ShoamX4Dnz;
    public ModeSetting f_Dtzd7G7eQB = new ModeSetting("Режим", "Выполнить квесты", "Проверить награды", "Выполнить квесты");
    public boolean f_d33JyvZMZg;
    public static int f_8YctamR2nm;
    public static String f_WmScbESRl4 = "Выполнить квесты";
    public boolean f_FT2NrvjY4a;
    public boolean f_p9ElR835HZ;
    public static String f_oqg3y7HCBv = "Проверить награды";
    public boolean f_hrSHYwuWA5;
    public int f_yyWh3B86IS;
    public int f_QhPaUuuvPa;
    public static int f_XDWC6MPLfF;
    public BlockPos f_sl6ICVFeJp;
    public static String f_hj7bw1xddw = "/warp farm";
    public int f_nT09vSqIPT;
    public int f_mLzLooB3A5;
    public int f_tepMoFgN8g;
    public Bp0321 f_bg7xbTDh4n;
    public static int f_P5Jdd3Y0yy;
    public static Pattern f_ZE4cTXMwop = Pattern.compile("(\\d+)");
    public static int f_22QZLviU2o;
    public BooleanSetting f_CCV9nz7Y8L;
    public SliderSetting f_griefFrom;
    public SliderSetting f_griefTo;
    public static String f_GUKGRXFu71 = "что угодно";
    public int f_VKGT0qpPRb;
    public static String f_v379oaxIzy = "предмет";
    public String f_Ecb1E3LP9E;
    public Bp0450 f_ck76aL2aK2;
    public static String f_iVWSYQgB7B = "30000";
    public static String f_XTUUiKUKhS = "скрафтить";
    public static int f_rXLmAOZkKs;
    public int f_ewHl62fdOX;
    public int f_yaMnJQADW8;
    public static int f_o4wVP37hhu;
    public boolean f_gWQHmzpV6a;
    public int f_KfzkbM55dg;
    public boolean f_3pHMkL1pFb;
    public int f_ZhqtGMKw0O;
    public AutoBp.Kw_false f_zYPcG2LSqM;
    public long f_8UJgHuZ133;
    public boolean f_ihhU2e5hwP;
    public int f_rglDKxFmZw;
    public Bp0145 f_lwpCjCHGNv;
    public static int f_t4mi8BYXVZ;
    public int f_ysja7r9ABL;
    public Bp0194 f_VGuukSaUs4;
    public IBaritone f_sUhStiiiVg;
    public Runnable f_j6yvyVNTEn;
    public int f_JouCVeMqYc;
    public static long f_eWWwYaxgb7;
    public BooleanSetting f_LaamoPNndA;
    public int f_vG9p65KMxK;
    public int f_LBsXAnvJ6h;
    public static int f_0QoEsyIS79;
    public static String f_HSgAltSZfh = "квест выпалнен";
    public boolean f_kPee0T4ClG;
    public static String f_lxoe9Dv406 = "сломать";
    public Vec3d f_7nycotql0D;
    public Bp0242 f_YDjuoNROuL;
    public Bp0173 f_TanhK74CxB;
    public static int f_hzobNpu2bs;
    public BlockPos f_TBKdcXLTHu;
    public int f_3gPUqy5lt0;
    public Bp0222 f_wfsrbh6wSM;
    public static String f_NGtgt7D4Ud = "/bp";
    public static int f_DXfAGXcH4Q;
    public int f_fcexzGrqat;
    public int f_rKCYfPLLmE;
    public Bp0176 f_ddPkuXt9bR;
    public Set f_86N0HIi46a;
    public static int f_TMSvutrguV;
    public static double f_FBDwq16twh;
    public Bp0271 f_V6NXz6DerX;
    public static double f_O4hpzESbMq;
    public boolean f_1XpcXfsUbR;
    public int f_kquA90XJou;
    public BlockPos f_QtSl7fnfTl;
    public AutoBp.Kw_false f_N6xSCUtSCZ;
    public static int f_jxJiReNR8r;
    public AutoBp.Kw_goto f_5tlOAqfsi1;
    public boolean f_aclyYbrBcG;
    public static int f_v6hzUFrNvq;
    public Vec3d f_h9NWTsOmEo;
    public static int f_3h3uLK3KQk;
    public ModeSetting f_4ew31L1Im4 = new ModeSetting("Кол-во ромашек", "79E", "79E", "149E").hidden(() -> !(this.f_Dtzd7G7eQB.is("Выполнить квесты")));
    public int f_wUy1oqABVd;
    public static int f_eCwPkwm5SD;
    public Runnable f_t6fg6P5sdR;
    public static int f_ouMIlXhNvZ;
    public Set f_3Ktgay6JjS;
    public int f_vqlM6tYazQ;
    public static int f_yP3jsgzGuC;
    public boolean f_VkzxqGXGGT;
    public static String f_jhv7SDcQhc = "квест выполнен";
    public static int f_uNuLvDCxgw;
    public int f_4Tif4KOgJa;
    public ArrayDeque f_mT1Zdbn0cX;
    public static int f_bzNaTx8d5N;
    public static int f_OVRY1szhNB;
    public int f_0yQaMsL4fO;
    public int f_EzVByzPI9m;
    public static int f_yCOf4CAvSl;
    public static String f_bWQWtyXP9j = "выполнено";
    public static int f_i5GpDHQWG1;
    public BooleanSetting f_khMrBQJaQ3 = new BooleanSetting("Скипать полные грифы", true).hidden(() -> !this.f_Dtzd7G7eQB.is("Проверить награды"));
    public static int f_BSDUxleMsk;
    public BooleanSetting f_0CecHcKdfe = new BooleanSetting("Остановить когда найдёт шар", false).hidden(() -> !this.f_Dtzd7G7eQB.is("Проверить награды"));
    public static int f_uzQH8uh1Q4;
    public int f_gv7KDlhnFH;
    public int f_2ikVNiSQxh;
    public boolean f_dR9hOMbKol;
    public int f_djy4dhQIsd;

    public void a(BlockPos blockPos) {
        ThreadLocalRandom var2 = ThreadLocalRandom.current();
        double var3 = blockPos.getX() + 0.3 + var2.nextDouble() * 0.4;
        double var5 = blockPos.getZ() + 0.3 + var2.nextDouble() * 0.4;
        this.A(var3, blockPos.getY() + 0.03, var5);
        this.H(blockPos);
        this.f_rKCYfPLLmE = 0;
    }

    public boolean A(BlockPos blockPos) {
        return this.a(blockPos, false) != null;
    }

    public boolean b(BlockPos blockPos) {
        if (MinecraftClient.getInstance().world != null && MinecraftClient.getInstance().player != null) {
            BlockState var2 = MinecraftClient.getInstance().world.getBlockState(blockPos);
            if (!a(var2)) {
                return false;
            }

            Direction var3 = Direction.UP;
            this.A(blockPos.getX() + 0.5, blockPos.getY() + 0.35, blockPos.getZ() + 0.5);
            if (MinecraftClient.getInstance().interactionManager.attackBlock(blockPos, var3)) {
                MinecraftClient.getInstance().player.swingHand(Hand.MAIN_HAND);
            }

            MinecraftClient.getInstance().interactionManager.updateBlockBreakingProgress(blockPos, var3);
            return true;
        } else {
            return false;
        }
    }

    public void a() {
        if (!(MinecraftClient.getInstance().currentScreen instanceof InventoryScreen) || MinecraftClient.getInstance().player.currentScreenHandler == null) {
            this.f_Ng00qK1Jr6.clear();
            this.f_zYPcG2LSqM = AutoBp.Kw_false.OPEN_INVENTORY;
            this.f_VKGT0qpPRb = 1;
        } else if (this.G()) {
            this.f_QhPaUuuvPa++;
            if (this.f_QhPaUuuvPa >= 600) {
                this.b();
            } else {
                ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;
                if (var1.getSlot(2).getStack().isEmpty()) {
                    int var2 = this.a(var1);
                    if (var2 == -1) {
                        Bp0345.b("Закончились брёвна");
                        this.setState(false);
                    } else {
                        this.a(var2, 0, SlotActionType.PICKUP);
                        this.a(2, 0, SlotActionType.PICKUP);
                        this.a(var2, 0, SlotActionType.PICKUP);
                    }
                } else if (!this.c(var1)) {
                    this.f_zYPcG2LSqM = AutoBp.Kw_false.SETUP_FILL;
                    Bp0405.c();
                    this.f_VKGT0qpPRb = 0;
                } else if (!var1.getSlot(0).getStack().isEmpty()) {
                    Bp0048.a(var1, 0);
                }
            }
        }
    }

    public boolean a(List list) {
        return Bp0173.c(this.A(list));
    }

    public boolean a(Item item) {
        Identifier var2 = Registries.ITEM.getId(item);
        if (var2 == null) {
            return false;
        }

        String var3 = var2.getPath();
        return var3.endsWith("_log") || var3.endsWith("_stem") || var3.endsWith("_wood") || var3.endsWith("_hyphae");
    }

    public void b() {
        this.f_Ng00qK1Jr6.clear();
        this.f_ewHl62fdOX = 0;
        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().currentScreen != null) {
            MinecraftClient.getInstance().player.closeHandledScreen();
        }

        this.f_p9ElR835HZ = false;
        this.f_L3kdCMPDrV = 0;
        this.f_FT2NrvjY4a = false;
        this.N();
        this.f_zYPcG2LSqM = AutoBp.Kw_false.RECHECK_BP;
        this.f_QhPaUuuvPa = 0;
    }

    public void B() {
        this.setState(false);
    }

    public static boolean A(Item item) {
        return item == Items.LEATHER_HELMET || item == Items.LEATHER_CHESTPLATE || item == Items.LEATHER_LEGGINGS || item == Items.LEATHER_BOOTS;
    }

    public void c() {
        Bp0345.c("§aСтарт §7— Щиты");
        this.f_wfsrbh6wSM.a(this.f_rNhiHDCtut);
        this.f_wfsrbh6wSM.a(this::m, this::B);
    }

    public void C() {
        Bp0345.c("§7Нет кита старт — §f/kit start");
        Bp0345.C("/kit start");
        this.f_zYPcG2LSqM = AutoBp.Kw_false.KIT_WAIT;
        this.f_0yQaMsL4fO = 0;
    }

    public void d() {
        this.f_TvrDQ8nMbr = false;
        this.a(this.a((ToIntFunction<AutoBp.Kw_goto>)(kw_goto -> kw_goto.f_bISROV8P8l)), "Глаза эндера");
        this.f_VkzxqGXGGT = true;
        this.y();
    }

    public int a(ToIntFunction<AutoBp.Kw_goto> toIntFunction) {
        return this.f_5tlOAqfsi1 == null ? 0 : toIntFunction.applyAsInt(this.f_5tlOAqfsi1);
    }

    public boolean a(int i) {
        if (this.f_rTpY3AFMle != null && !this.a(this.f_rTpY3AFMle, this.f_7nycotql0D)) {
            this.kw_catch();
        }

        if (this.f_rTpY3AFMle == null) {
            BlockPos var2 = this.r();
            if (var2 == null) {
                return false;
            }

            this.f_rTpY3AFMle = var2;
            this.f_7nycotql0D = this.B(var2);
            if (this.f_7nycotql0D == null) {
                this.f_rTpY3AFMle = null;
                return false;
            }
        }

        BlockPos var5 = this.I(this.f_rTpY3AFMle);
        BlockPos var3 = this.g(var5);
        this.f_7nycotql0D = this.B(this.f_rTpY3AFMle);
        if (this.f_7nycotql0D == null) {
            this.kw_catch();
            return true;
        }

        this.A(this.f_7nycotql0D.x, this.f_7nycotql0D.y, this.f_7nycotql0D.z);
        if (this.b(var5)) {
            return true;
        }

        if (MinecraftClient.getInstance().world.getBlockState(var5).getBlock() instanceof AbstractFireBlock) {
            this.H(var5);
        }

        if (!this.f_3pHMkL1pFb && i - this.f_vqlM6tYazQ <= 1) {
            return true;
        }

        if (this.d(var5) && this.A(var3)) {
            this.f_TBKdcXLTHu = this.f_rTpY3AFMle.toImmutable();
            BlockHitResult var4 = new BlockHitResult(this.f_7nycotql0D, Direction.UP, var3.toImmutable(), false);
            if (MinecraftClient.getInstance().interactionManager.interactBlock(MinecraftClient.getInstance().player, Hand.MAIN_HAND, var4).isAccepted()) {
                MinecraftClient.getInstance().player.swingHand(Hand.MAIN_HAND);
                this.f_vqlM6tYazQ++;
                this.f_1yingScmZE = 0;
            }

            if (!this.f_3pHMkL1pFb) {
                this.f_2ikVNiSQxh++;
            }

            return true;
        } else {
            this.kw_catch();
            return true;
        }
    }

    public static boolean D() {
        return Bp0470.a(Items.GHAST_TEAR, 1);
    }

    public String A(List list) {
        StringBuilder var2 = new StringBuilder();

        for (Text var4 : (Iterable<Text>)(Object)(list)) {
            var2.append(this.A(var4.getString()).toLowerCase()).append(' ');
        }

        return var2.toString();
    }

    public int e() {
        int var1 = -1;
        int var2 = 1;

        for (int var3 = 0; var3 < 36; var3++) {
            ItemStack var4 = MinecraftClient.getInstance().player.getInventory().getStack(var3);
            if (!var4.isEmpty() && var4.getItem() == Items.FLINT_AND_STEEL) {
                int var5 = this.a(var4);
                if (var5 > var2) {
                    var2 = var5;
                    var1 = var3;
                }
            }
        }

        return var1;
    }

    public int a(ItemStack itemStack) {
        return !itemStack.isEmpty() && itemStack.isDamageable() ? itemStack.getMaxDamage() - itemStack.getDamage() : 0;
    }

    public Vec3d B(BlockPos blockPos) {
        BlockPos var2 = this.I(blockPos);
        BlockPos var3 = this.g(var2);
        if (a(MinecraftClient.getInstance().world.getBlockState(var2))) {
            return new Vec3d(var2.getX() + 0.5, var2.getY() + 0.25, var2.getZ() + 0.5);
        }

        Vec3d var4 = this.a(var3, true);
        if (var4 == null) {
            var4 = this.a(var3, false);
        }

        return var4;
    }

    public void a(int i, String string) {
        this.f_kquA90XJou += i;
        if (i > 0) {
            Bp0345.c("§7+" + i + " ромашек за «" + string + "» → §f" + this.kw_while() + "§7/§f" + this.f_tepMoFgN8g);
        }
    }

    public boolean E() {
        boolean var1 = this.f_zYPcG2LSqM == AutoBp.Kw_false.OPEN_INVENTORY
            || this.f_zYPcG2LSqM == AutoBp.Kw_false.SETUP_DROP_PLANKS
            || this.f_zYPcG2LSqM == AutoBp.Kw_false.SETUP_CRAFT
            || this.f_zYPcG2LSqM == AutoBp.Kw_false.SETUP_FILL;
        if (var1 && this.f_zYPcG2LSqM == this.f_N6xSCUtSCZ) {
            if (++this.f_YVpxygMpLh < 200) {
                return false;
            }

            this.f_YVpxygMpLh = 0;
            if (++this.f_rglDKxFmZw > 5) {
                Bp0345.b("Завис — включите заново");
                this.setState(false);
                return true;
            }

            Bp0345.c("§7Завис на шаге §f" + this.f_zYPcG2LSqM.name() + "§7 — закрываем меню и повторяем");
            this.f_Ng00qK1Jr6.clear();
            this.f_ewHl62fdOX = 0;
            if (MinecraftClient.getInstance().currentScreen != null) {
                MinecraftClient.getInstance().player.closeHandledScreen();
            }

            this.f_zYPcG2LSqM = AutoBp.Kw_false.OPEN_INVENTORY;
            this.f_N6xSCUtSCZ = this.f_zYPcG2LSqM;
            this.f_VKGT0qpPRb = 10;
            return true;
        } else {
            this.f_N6xSCUtSCZ = this.f_zYPcG2LSqM;
            this.f_YVpxygMpLh = 0;
            return false;
        }
    }

    public boolean b(List list) {
        String var2 = this.A(list);
        if (var2.contains("не выполнено")) {
            return false;
        }

        if (var2.contains("статус") && var2.contains("выполнено")) {
            return true;
        }

        for (Text var4 : (Iterable<Text>)(Object)(list)) {
            String var5 = (this.A(var4.getString()).toLowerCase().trim());
            if (var5.contains("не выполнено")) {
                return false;
            }

            if (var5.equals("выполнено") || var5.contains("статус: выполнено")) {
                return true;
            }
        }

        return false;
    }

    public static boolean g() {
        return Bp0470.a(Items.ENDER_EYE, 1) || Bp0470.a(Items.ENDER_PEARL, 1);
    }

    public boolean G() {
        if (this.f_Ng00qK1Jr6.isEmpty()) {
            return true;
        }

        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().player.currentScreenHandler != null) {
            Bp0048.a();
            ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;
            int var2 = 0;

            while (var2 < 64 && !this.f_Ng00qK1Jr6.isEmpty()) {
                AutoBp.Kw_while_in var3 = (AutoBp.Kw_while_in)this.f_Ng00qK1Jr6.peekFirst();
                if (var3 == null) {
                    break;
                }

                SlotActionType var4 = var3.f_rBSQg3u1qG;
                int var5 = 0;

                while (true) {
                    if (var5 < 36) {
                        AutoBp.Kw_while_in var6 = (AutoBp.Kw_while_in)this.f_Ng00qK1Jr6.peekFirst();
                        if (var6 != null && Bp0048.a(var4, var6.f_rBSQg3u1qG)) {
                            this.f_Ng00qK1Jr6.pollFirst();
                            Bp0048.A(var1, var6.f_U0Iwaxx7h7, var6.f_2hb5o8T68Q, var6.f_rBSQg3u1qG);
                            var5++;
                            var2++;
                            continue;
                        }
                    }

                    if (var5 == 0) {
                        return this.f_Ng00qK1Jr6.isEmpty();
                    }
                    break;
                }
            }

            return this.f_Ng00qK1Jr6.isEmpty();
        } else {
            this.f_Ng00qK1Jr6.clear();
            return true;
        }
    }

    public boolean A(int i) {
        for (int var2 = 0; var2 < 36; var2++) {
            ItemStack var3 = MinecraftClient.getInstance().player.getInventory().getStack(var2);
            if (!var3.isEmpty() && var3.getItem() == Items.FLINT_AND_STEEL && this.a(var3) == i) {
                return true;
            }
        }

        return false;
    }

    public BlockPos h() {
        BlockPos var1 = MinecraftClient.getInstance().player.getBlockPos();
        byte var2 = 9;
        int var3 = var2 * var2 * var2;

        for (int var4 = 0; var4 < var3; var4++) {
            int var5 = (this.f_Ydk2gchf2K + var4) % var3;
            int var6 = var5 % var2 - 4;
            int var7 = var5 / var2 % var2 - 4;
            int var8 = var5 / (var2 * var2) - 4;
            BlockPos var9 = var1.add(var6, var7, var8);
            if (this.j(var9)) {
                this.f_Ydk2gchf2K = (var5 + 1) % var3;
                return var9;
            }
        }

        this.f_Ydk2gchf2K = (this.f_Ydk2gchf2K + 1) % Math.max(1, var3);
        return null;
    }

    public void b(int i) {
        if (i != this.f_ysja7r9ABL) {
            if (this.f_ysja7r9ABL > 0 && i < this.f_ysja7r9ABL) {
                this.f_vqlM6tYazQ = Math.max(0, this.f_vqlM6tYazQ - (this.f_ysja7r9ABL - i));
                this.f_2ikVNiSQxh = 0;
                this.f_JouCVeMqYc = 0;
                this.f_iCqtygGh1A = 0;
                this.f_rxRxV4XGYI = false;
            } else {
                this.f_vqlM6tYazQ = 0;
                this.f_2ikVNiSQxh = 0;
                this.f_iCqtygGh1A = 0;
            }

            this.f_ysja7r9ABL = i;
            this.f_1yingScmZE = 0;
        } else if (this.f_vqlM6tYazQ > 0 && ++this.f_1yingScmZE > 4) {
            this.f_vqlM6tYazQ = 0;
            this.f_1yingScmZE = 0;
        }
    }

    public void H() {
        this.a(
            "Кристаллы энда",
            this::kw_final,
            new AutoBp.Kw_case(Items.GLASS, "стекло", "стекло", AutoBp::n),
            new AutoBp.Kw_case(
                Items.ENDER_EYE,
                "эндер",
                "око эндера",
                AutoBp::w,
                new AutoBp.Kw_case(Items.ENDER_PEARL, "эндер", "жемчуг эндера", AutoBp::g),
                new AutoBp.Kw_case(
                    Items.BLAZE_POWDER,
                    "огненный порошок",
                    "огненный порошок",
                    AutoBp::kw_throw,
                    new AutoBp.Kw_case(Items.BLAZE_ROD, "огненный стержень", "огненный стержень", AutoBp::t)
                )
            ),
            new AutoBp.Kw_case(Items.GHAST_TEAR, "слеза гаста", "слеза гаста", AutoBp::D)
        );
    }

    public int B(List list) {
        boolean var2 = false;
        int var3 = 0;

        for (Text var5 : (Iterable<Text>)(Object)(list)) {
            String var6 = (this.A(var5.getString()).trim());
            String var7 = var6.toLowerCase();
            if (var7.contains("награда")) {
                var2 = true;
                var3 = 0;
            } else if (var2 && !var6.isEmpty()) {
                if (var7.contains("прогресс")
                    || var7.contains("статус")
                    || var7.contains("ежедневн")
                    || var7.contains("еженедельн")
                    || var7.contains("обновляется")) {
                    break;
                }

                Matcher var8 = f_ZE4cTXMwop.matcher(var6);
                if (var8.find()) {
                    if (++var3 == 2) {
                        try {
                            return Integer.parseInt(var8.group(1));
                        } catch (NumberFormatException var10) {
                            return 0;
                        }
                    }
                }
            }
        }

        return 0;
    }

    public boolean c(BlockPos blockPos) {
        if (!this.F(blockPos)) {
            return false;
        }

        double var2 = MinecraftClient.getInstance().player.getStandingEyeHeight();
        double var4 = blockPos.getY() + 1.0;

        for (int var6 = -3; var6 <= 3; var6++) {
            for (int var7 = -3; var7 <= 3; var7++) {
                if (var6 != 0 || var7 != 0) {
                    for (int var8 = 0; var8 <= 2; var8++) {
                        BlockPos var9 = blockPos.add(var6, var8, var7);
                        if (!(var9.getY() + var2 <= var4 + 0.05)
                            && Bp0345.a(var9.down())
                            && MinecraftClient.getInstance().world.getBlockState(var9).getCollisionShape(MinecraftClient.getInstance().world, var9).isEmpty()
                            && MinecraftClient.getInstance().world.getBlockState(var9.up()).getCollisionShape(MinecraftClient.getInstance().world, var9.up()).isEmpty()) {
                            Vec3d var10 = new Vec3d(var9.getX() + 0.5, var9.getY() + var2, var9.getZ() + 0.5);
                            if (this.a(var10, blockPos, blockPos.getX() + 0.5, blockPos.getZ() + 0.5)) {
                                return true;
                            }
                        }
                    }
                }
            }
        }

        return false;
    }

    public void i() {
        if (++this.f_yyWh3B86IS >= 20) {
            this.C();
        }
    }

    public void I() {
        if (this.f_VKGT0qpPRb > 0) {
            this.f_VKGT0qpPRb--;
        } else {
            Bp0048.a();
            if (!(MinecraftClient.getInstance().currentScreen instanceof InventoryScreen)) {
                MinecraftClient.getInstance().setScreen(new InventoryScreen(MinecraftClient.getInstance().player));
                this.f_VKGT0qpPRb = 1;
            } else {
                this.f_zYPcG2LSqM = AutoBp.Kw_false.SETUP_DROP_PLANKS;
                this.f_VKGT0qpPRb = 0;
            }
        }
    }

    public BlockPos j() {
        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().world != null) {
            BlockPos var1 = MinecraftClient.getInstance().player.getBlockPos();
            BlockPos var2 = null;
            double var3 = Double.MAX_VALUE;

            for (int var5 = -4; var5 <= 4; var5++) {
                for (int var6 = -1; var6 <= 4; var6++) {
                    for (int var7 = -4; var7 <= 4; var7++) {
                        BlockPos var8 = var1.add(var5, var6, var7);
                        if (MinecraftClient.getInstance().world.getBlockState(var8).getBlock() == Blocks.FIRE && this.E(var8)) {
                            double var9 = MinecraftClient.getInstance().player.squaredDistanceTo(var8.getX() + 0.5, var8.getY() + 0.5, var8.getZ() + 0.5);
                            if (var9 < var3) {
                                var3 = var9;
                                var2 = var8;
                            }
                        }
                    }
                }
            }

            return var2;
        } else {
            return null;
        }
    }

    public void J() {
        if (this.f_h9NWTsOmEo != null && MinecraftClient.getInstance().player != null) {
            if (MinecraftClient.getInstance().player.getEntityPos().squaredDistanceTo(this.f_h9NWTsOmEo) > 64.0) {
                this.f_VKGT0qpPRb = Math.min(this.f_VKGT0qpPRb, 4);
                this.f_h9NWTsOmEo = null;
            }
        }
    }

    public void k() {
        Bp0345.c("§aСтарт §7— Глаза эндера");
        this.f_TanhK74CxB.a(this.f_yaMnJQADW8);
        this.f_TanhK74CxB.a(this::d, this::B, this.f_VkzxqGXGGT);
    }

    public void a(double d, double e, double f) {
        this.f_rUe2pkiY0U = Bp0345.a(new Vec3d(d, e, f));
    }

    public void K() {
        Bp0345.c("§aСтарт §7— Зельеварки");
        this.f_ddPkuXt9bR.a(this.f_4Tif4KOgJa);
        this.f_ddPkuXt9bR.a(this::v, this::B, this.f_VkzxqGXGGT);
    }

    public boolean c(List list) {
        return Bp0222.a(this.A(list));
    }

    public void l() {
        this.f_ihhU2e5hwP = false;
        this.a(this.a((ToIntFunction<AutoBp.Kw_goto>)(kw_goto -> kw_goto.f_DnpoTjAjcv)), "Кристаллы энда");
        this.kw_interface();
        this.y();
    }

    public void L() {
        this.setState(false);
    }

    public void m() {
        this.f_kPee0T4ClG = false;
        this.a(this.a((ToIntFunction<AutoBp.Kw_goto>)(kw_goto -> kw_goto.f_e2Lm9QngMZ)), "Щиты");
        this.kw_interface();
        this.y();
    }

    public static boolean a(BlockState blockState) {
        return blockState.isOf(Blocks.SNOW) || blockState.isOf(Blocks.POWDER_SNOW);
    }

    public void M() {
        this.o();
        this.u();
        if (!this.f_gWQHmzpV6a) {
            Bp0345.C("/warp farm");
            this.V();
            Bp0345.c("§7Огниво на 1 — телепорт на farm");
            this.f_gWQHmzpV6a = true;
        }

        this.f_3pHMkL1pFb = true;
        this.f_zYPcG2LSqM = AutoBp.Kw_false.BREAK_WAIT_FLINT;
        this.f_VKGT0qpPRb = 40;
    }

    public static boolean n() {
        return Bp0470.a(Items.GLASS, 7);
    }

    public boolean C(BlockPos blockPos) {
        if (this.f_86N0HIi46a.contains(blockPos)) {
            return true;
        }

        if (MinecraftClient.getInstance().world == null) {
            return false;
        }

        BlockPos var2 = this.I(blockPos);
        return this.f_86N0HIi46a.contains(var2) ? true : this.f_86N0HIi46a.contains(this.g(var2));
    }

    public boolean d(BlockPos blockPos) {
        if (MinecraftClient.getInstance().world != null && MinecraftClient.getInstance().player != null) {
            BlockState var2 = MinecraftClient.getInstance().world.getBlockState(blockPos);
            if (var2.getBlock() instanceof AbstractFireBlock) {
                return !this.D(blockPos);
            } else if (!var2.isAir() && !a(var2)) {
                return false;
            } else if (this.D(blockPos)) {
                return false;
            } else {
                BlockPos var3 = this.g(blockPos);
                Block var4 = MinecraftClient.getInstance().world.getBlockState(var3).getBlock();
                if (a(var4) || !Bp0345.a(var3)) {
                    return false;
                } else {
                    return var2.isAir() ? AbstractFireBlock.canPlaceAt(MinecraftClient.getInstance().world, blockPos, Direction.UP) : a(var2);
                }
            }
        } else {
            return false;
        }
    }

    public void N() {
        if (MinecraftClient.getInstance().player != null) {
            Bp0345.C("/bp");
            this.f_FT2NrvjY4a = true;
            this.f_L3kdCMPDrV = 0;
            this.f_p9ElR835HZ = false;
        }
    }

    public boolean D(BlockPos blockPos) {
        BlockPos var2 = MinecraftClient.getInstance().player.getBlockPos();
        int var3 = Math.abs(blockPos.getX() - var2.getX());
        int var4 = Math.abs(blockPos.getZ() - var2.getZ());
        int var5 = blockPos.getY() - var2.getY();
        if (var3 <= 1 && var4 <= 1 && var5 >= -1 && var5 <= 2) {
            if (var3 == 0 && var4 == 0) {
                return true;
            }

            if (var5 > 0) {
                return true;
            }
        }

        Box var6 = new Box(blockPos).expand(0.15);
        return MinecraftClient.getInstance().player.getBoundingBox().expand(0.4, 0.15, 0.4).intersects(var6);
    }

    public void e(BlockPos blockPos) {
        IBaritone var2 = this.O();
        if (var2 == null) {
            Bp0345.c("§cBaritone не найден");
        } else {
            this.o();
            if (this.f_QtSl7fnfTl == null || !this.f_QtSl7fnfTl.equals(blockPos)) {
                this.f_QtSl7fnfTl = blockPos.toImmutable();
                this.f_PChGzoi6k4 = 0;
                var2.getCustomGoalProcess().setGoalAndPath(new GoalNear(blockPos, 2));
            }
        }
    }

    public boolean E(BlockPos blockPos) {
        Vec3d var2 = MinecraftClient.getInstance().player.getEyePos();
        Vec3d var3 = new Vec3d(blockPos.getX() + 0.5, blockPos.getY() + 0.03, blockPos.getZ() + 0.5);
        if (var2.squaredDistanceTo(var3) > 15.209999999999999) {
            return false;
        } else {
            BlockHitResult var4 = MinecraftClient.getInstance().world.raycast(new RaycastContext(var2, var3, ShapeType.COLLIDER, FluidHandling.NONE, MinecraftClient.getInstance().player));
            if (var4.getType() == Type.MISS) {
                return true;
            } else {
                return !(var4 instanceof BlockHitResult var5) ? false : var5.getBlockPos().equals(blockPos) || var5.getBlockPos().equals(blockPos.down());
            }
        }
    }

    public void o() {
        this.kw_catch();
        this.f_sl6ICVFeJp = null;
        this.f_1XpcXfsUbR = false;
        this.f_ZhqtGMKw0O = 0;
        this.f_rUe2pkiY0U = null;
    }

    public IBaritone O() {
        if (this.f_sUhStiiiVg == null && MinecraftClient.getInstance().player != null) {
            this.f_sUhStiiiVg = BaritoneAPI.getProvider().getBaritoneForPlayer(MinecraftClient.getInstance().player);
        }

        return this.f_sUhStiiiVg;
    }

    public void p() {
        if (!(MinecraftClient.getInstance().currentScreen instanceof InventoryScreen) || MinecraftClient.getInstance().player.currentScreenHandler == null) {
            this.f_Ng00qK1Jr6.clear();
            this.f_zYPcG2LSqM = AutoBp.Kw_false.OPEN_INVENTORY;
            this.f_VKGT0qpPRb = 1;
        } else if (this.f_VKGT0qpPRb > 0) {
            this.f_VKGT0qpPRb--;
        } else if (this.G()) {
            ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;
            if (!var1.getSlot(2).getStack().isEmpty()) {
                this.f_zYPcG2LSqM = AutoBp.Kw_false.SETUP_FILL;
                Bp0405.c();
                this.f_VKGT0qpPRb = 0;
            } else {
                this.B(var1);
                int var2 = this.a(var1);
                if (var2 == -1) {
                    Bp0345.b("Нет брёвен");
                    this.setState(false);
                } else {
                    this.a(var2, 0, SlotActionType.PICKUP);
                    this.a(2, 0, SlotActionType.PICKUP);
                    this.a(var2, 0, SlotActionType.PICKUP);
                }
            }
        }
    }

    public void f(BlockPos blockPos) {
        if (this.j(blockPos)) {
            Vec3d var2 = this.a(blockPos, true);
            if (var2 != null) {
                double var3 = var2.x;
                double var5 = blockPos.getY() + 1.0;
                double var7 = var2.z;
                this.A(var3, var5, var7);
                Vec3d var9 = new Vec3d(var3, var5, var7);
                BlockHitResult var10 = new BlockHitResult(var9, Direction.UP, blockPos.toImmutable(), false);
                if (MinecraftClient.getInstance().interactionManager.interactBlock(MinecraftClient.getInstance().player, Hand.MAIN_HAND, var10).isAccepted()) {
                    MinecraftClient.getInstance().player.swingHand(Hand.MAIN_HAND);
                    this.f_vqlM6tYazQ++;
                    this.f_1yingScmZE = 0;
                }

                if (!this.f_3pHMkL1pFb) {
                    this.f_2ikVNiSQxh++;
                }

                this.f_rKCYfPLLmE = 0;
            }
        }
    }

    public boolean C(List list) {
        String var2 = this.A(list);
        return var2.contains("сломать") && var2.contains("200") && var2.contains("предмет");
    }

    public boolean d(List list) {
        return Bp0242.B(this.A(list));
    }

    public boolean P() {
        for (int var1 = 0; var1 < 36; var1++) {
            ItemStack var2 = MinecraftClient.getInstance().player.getInventory().getStack(var1);
            if (!var2.isEmpty() && this.a(var2.getItem())) {
                return true;
            }
        }

        return false;
    }

    public void B(int i) {
        BlockPos var2 = this.f_sl6ICVFeJp;
        this.f_sl6ICVFeJp = null;
        if (var2 != null && MinecraftClient.getInstance().world != null) {
            if (this.j(var2) && this.A(var2)) {
                this.G(var2);
                this.f_rKCYfPLLmE = this.d(Math.max(i, 1));
            } else {
                this.f_rKCYfPLLmE = 1;
            }
        }
    }

    public void Q() {
        if (MinecraftClient.getInstance().currentScreen instanceof HandledScreen && MinecraftClient.getInstance().player.currentScreenHandler != null) {
            if (!(MinecraftClient.getInstance().currentScreen instanceof InventoryScreen)) {
                this.f_L3kdCMPDrV++;
                if (this.f_L3kdCMPDrV >= 1) {
                    AutoBp.Kw_goto var1 = this.b(MinecraftClient.getInstance().player.currentScreenHandler);
                    MinecraftClient.getInstance().player.closeHandledScreen();
                    if (!var1.f_UeS7rN4k0R && var1.f_4yu8VM7vUU) {
                        this.f_zYPcG2LSqM = AutoBp.Kw_false.OPEN_INVENTORY;
                        this.f_VKGT0qpPRb = 1;
                        this.f_QhPaUuuvPa = 0;
                    } else {
                        Bp0345.c("§aКвест выполнен §7— Скрафтить 30000");
                        if (this.f_jdbtXkAsuF) {
                            this.a(this.a((ToIntFunction<AutoBp.Kw_goto>)(kw_goto -> kw_goto.f_0TqDUX2ba8)), "Скрафтить 30000");
                        }

                        this.kw_switch();
                    }
                }
            }
        } else {
            if (this.f_FT2NrvjY4a && this.f_L3kdCMPDrV >= 60) {
                this.f_zYPcG2LSqM = AutoBp.Kw_false.OPEN_INVENTORY;
                this.f_VKGT0qpPRb = 1;
            }

            this.f_L3kdCMPDrV++;
        }
    }

    public BlockPos r() {
        BlockPos var1 = MinecraftClient.getInstance().player.getBlockPos();
        Vec3d var2 = MinecraftClient.getInstance().player.getEyePos();
        BlockPos var3 = null;
        double var4 = Double.MAX_VALUE;

        for (int var6 = -4; var6 <= 4; var6++) {
            for (int var7 = -4; var7 <= 1; var7++) {
                for (int var8 = -4; var8 <= 4; var8++) {
                    BlockPos var9 = var1.add(var6, var7, var8);
                    if (!this.C(var9) && this.a(var9, null) && this.B(var9) != null) {
                        BlockPos var10 = this.I(var9);
                        double var11 = var2.squaredDistanceTo(var10.getX() + 0.5, var10.getY() + 0.5, var10.getZ() + 0.5);
                        if (MinecraftClient.getInstance().world.getBlockState(var10).getBlock() instanceof AbstractFireBlock) {
                            var11 -= 4.0;
                        }

                        if (a(MinecraftClient.getInstance().world.getBlockState(var10))) {
                            var11 -= 1.5;
                        }

                        if (var11 < var4) {
                            var4 = var11;
                            var3 = var9;
                        }
                    }
                }
            }
        }

        return var3;
    }

    public void R() {
        BlockPos var1 = this.f_rTpY3AFMle != null ? this.f_rTpY3AFMle : this.f_TBKdcXLTHu;
        if (var1 != null) {
            this.i(var1);
        }

        this.kw_catch();
        this.f_TBKdcXLTHu = null;
        this.f_vqlM6tYazQ = Math.max(0, this.f_vqlM6tYazQ - 1);
        this.f_2ikVNiSQxh = 0;
        this.f_JouCVeMqYc++;
        Bp0345.c("§7Регион — другой блок" + (this.f_JouCVeMqYc >= 3 ? " §8→ /rtpdefault" : ""));
        if (this.r() == null || this.f_JouCVeMqYc >= 3) {
            this.b("Защищённый регион");
        }
    }

    public void s() {
        this.f_N6xSCUtSCZ = null;
        this.f_YVpxygMpLh = 0;
        this.f_rglDKxFmZw = 0;
        this.f_j6yvyVNTEn = null;
        this.f_0yQaMsL4fO = 0;
        this.f_nT09vSqIPT = -1;
        this.f_yyWh3B86IS = 0;
        this.f_i3GHQLTtar = 0;
        this.f_hrSHYwuWA5 = false;
        this.f_VGuukSaUs4.B();
        this.f_V6NXz6DerX.g();
        this.f_mT1Zdbn0cX.clear();
        this.f_t6fg6P5sdR = null;
        this.f_Ecb1E3LP9E = null;
        this.f_vG9p65KMxK = 0;
        this.f_djy4dhQIsd = 0;
        this.f_zYPcG2LSqM = AutoBp.Kw_false.WAITING_BP;
        this.f_FT2NrvjY4a = false;
        this.f_p9ElR835HZ = false;
        this.f_wUy1oqABVd = 0;
        this.f_L3kdCMPDrV = 0;
        this.f_VKGT0qpPRb = 0;
        this.f_QhPaUuuvPa = 0;
        this.f_ewHl62fdOX = 0;
        this.f_Ng00qK1Jr6.clear();
        this.f_aclyYbrBcG = false;
        this.f_DKNJFuKyWU = false;
        this.f_kPee0T4ClG = false;
        this.f_ihhU2e5hwP = false;
        this.f_9hLVZiaad7 = 0;
        this.f_R5H6K4MeGm = false;
        this.f_d33JyvZMZg = false;
        this.f_TvrDQ8nMbr = false;
        this.f_VkzxqGXGGT = false;
        this.f_mLzLooB3A5 = 0;
        this.f_rNhiHDCtut = 0;
        this.f_BiCkR0rHSm = 0;
        this.f_4Tif4KOgJa = 0;
        this.f_yaMnJQADW8 = 0;
        this.f_kquA90XJou = 0;
        this.f_tepMoFgN8g = 0;
        this.f_5tlOAqfsi1 = null;
        this.f_jdbtXkAsuF = false;
        Bp0271.a(false, false, false, false);
        Bp0271.a(false);
        Bp0163.d();
        this.f_bg7xbTDh4n.j();
        this.f_wfsrbh6wSM.f();
        this.f_ck76aL2aK2.e();
        this.f_YDjuoNROuL.J();
        this.f_ddPkuXt9bR.f();
        this.f_TanhK74CxB.i();
        this.f_3gPUqy5lt0 = -1;
        this.f_Ydk2gchf2K = 0;
        this.f_rKCYfPLLmE = 0;
        this.f_KfzkbM55dg = 0;
        this.f_rUe2pkiY0U = null;
        this.f_sl6ICVFeJp = null;
        this.f_1XpcXfsUbR = false;
        this.f_ZhqtGMKw0O = 0;
        this.f_sUhStiiiVg = null;
        this.f_QtSl7fnfTl = null;
        this.f_PChGzoi6k4 = 0;
        this.f_gWQHmzpV6a = false;
        this.f_3pHMkL1pFb = false;
        this.f_vqlM6tYazQ = 0;
        this.f_ysja7r9ABL = -1;
        this.f_1yingScmZE = 0;
        this.f_2ikVNiSQxh = 0;
        this.f_iCqtygGh1A = 0;
        this.f_fcexzGrqat = -1;
        this.f_h9NWTsOmEo = null;
        this.f_rxRxV4XGYI = false;
        this.f_rTpY3AFMle = null;
        this.f_7nycotql0D = null;
        this.f_LBsXAnvJ6h = 0;
        this.f_EzVByzPI9m = 0;
        this.f_CpZfNCjk1C = 0;
        this.f_3Ktgay6JjS.clear();
        this.f_86N0HIi46a.clear();
        this.f_JouCVeMqYc = 0;
        this.f_dR9hOMbKol = false;
        this.f_ShoamX4Dnz = 0L;
        this.f_TBKdcXLTHu = null;
        this.f_gv7KDlhnFH = 0;
    }

    public void S() {
        this.a("Сломать 200", this::kw_case, new AutoBp.Kw_case(Items.FLINT_AND_STEEL, "огниво", "огниво", this::X));
    }

    public static boolean t() {
        return Bp0470.a(Items.ENDER_EYE, 1) || Bp0470.a(Items.BLAZE_POWDER, 1) || Bp0470.a(Items.BLAZE_ROD, 1);
    }

    public boolean T() {
        return this.f_zYPcG2LSqM == AutoBp.Kw_false.BREAK_WORK
            || this.f_zYPcG2LSqM == AutoBp.Kw_false.BREAK_WAIT_FLINT
            || this.f_zYPcG2LSqM == AutoBp.Kw_false.BREAK_EQUIP
            || this.f_zYPcG2LSqM == AutoBp.Kw_false.BREAK_RTP;
    }

    public boolean D(List list) {
        return Bp0176.b(this.A(list));
    }

    public void u() {
        this.f_QtSl7fnfTl = null;
        this.f_PChGzoi6k4 = 0;
        IBaritone var1 = this.O();
        if (var1 != null) {
            try {
                var1.getCustomGoalProcess().setGoal(null);
                var1.getPathingBehavior().cancelEverything();
            } catch (Exception var3) {
            }
        }
    }

    public BlockPos c(int i) {
        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().world != null) {
            BlockPos var2 = MinecraftClient.getInstance().player.getBlockPos();
            BlockPos var3 = null;
            double var4 = Double.MAX_VALUE;
            Mutable var6 = new Mutable();

            for (int var7 = 1; var7 <= i && !(var7 * var7 >= var4); var7++) {
                for (int var8 = -var7; var8 <= var7; var8++) {
                    for (int var9 = -var7; var9 <= var7; var9++) {
                        if (Math.abs(var8) == var7 || Math.abs(var9) == var7) {
                            double var10 = var8 * var8 + var9 * var9;
                            if (!(var10 >= var4)) {
                                for (int var12 = -8; var12 <= 8; var12++) {
                                    var6.set(var2.getX() + var8, var2.getY() + var12, var2.getZ() + var9);
                                    if (!this.f_3Ktgay6JjS.contains(var6) && this.c(var6)) {
                                        double var13 = MinecraftClient.getInstance().player.squaredDistanceTo(var6.getX() + 0.5, var6.getY() + 0.5, var6.getZ() + 0.5);
                                        if (var13 < var4) {
                                            var4 = var13;
                                            var3 = var6.toImmutable();
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (var3 != null && var4 <= 144.0) {
                    break;
                }
            }

            return var3;
        } else {
            return null;
        }
    }

    public boolean U() {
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

    public static boolean a(String string) {
        if (string == null) {
            return false;
        } else {
            return !string.contains("can't place fire") && !string.contains("cannot place fire")
                ? string.contains("place fire here") || string.contains("огон") && string.contains("нельзя") && string.contains("став")
                : true;
        }
    }

    public int a(ScreenHandler screenHandler) {
        int var2 = -1;
        int var3 = 0;

        for (int var4 = 9; var4 <= 44; var4++) {
            ItemStack var5 = screenHandler.getSlot(var4).getStack();
            if (!var5.isEmpty() && this.a(var5.getItem()) && var5.getCount() > var3) {
                var3 = var5.getCount();
                var2 = var4;
            }
        }

        return var2;
    }

    public void C(int i) {
        if (i >= 0 && i <= 8) {
            MinecraftClient.getInstance().player.getInventory().setSelectedSlot(i);
            if (MinecraftClient.getInstance().player.networkHandler != null) {
                MinecraftClient.getInstance().player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(i));
            }
        }
    }

    public void v() {
        this.f_d33JyvZMZg = false;
        this.a(this.a((ToIntFunction<AutoBp.Kw_goto>)(kw_goto -> kw_goto.f_u7J57acsUQ)), "Зельеварки");
        this.kw_interface();
        this.f_VkzxqGXGGT = true;
        this.y();
    }

    public int a(Predicate<Item> predicate) {
        int var2 = 0;

        for (int var3 = 0; var3 < 36; var3++) {
            ItemStack var4 = MinecraftClient.getInstance().player.getInventory().getStack(var3);
            if (!var4.isEmpty() && predicate.test(var4.getItem())) {
                var2 += var4.getCount();
            }
        }

        return var2;
    }

    public boolean F(BlockPos blockPos) {
        if (MinecraftClient.getInstance().world != null && MinecraftClient.getInstance().player != null) {
            BlockState var2 = MinecraftClient.getInstance().world.getBlockState(blockPos);
            if (a(var2)) {
                if (!Bp0345.a(blockPos.down())) {
                    return false;
                }
            } else if (a(var2.getBlock()) || !Bp0345.a(blockPos)) {
                return false;
            }

            BlockPos var3 = this.I(blockPos);
            return this.d(var3);
        } else {
            return false;
        }
    }

    public void V() {
        this.f_h9NWTsOmEo = MinecraftClient.getInstance().player != null ? MinecraftClient.getInstance().player.getEntityPos() : null;
    }

    public static boolean w() {
        return Bp0470.a(Items.ENDER_EYE, 1);
    }

    public BlockPos g(BlockPos blockPos) {
        return blockPos.down();
    }

    public void W() {
        if (!this.kw_break()) {
            this.f_Ng00qK1Jr6.clear();
            this.f_ewHl62fdOX = 0;
            if (this.f_kPee0T4ClG) {
                this.aa();
            } else if (this.f_R5H6K4MeGm) {
                this.kw_do();
            } else if (this.f_d33JyvZMZg) {
                this.K();
            } else if (this.f_DKNJFuKyWU) {
                this.kw_class();
            } else if (this.f_TvrDQ8nMbr) {
                this.k();
            } else if (this.f_ihhU2e5hwP) {
                this.H();
            } else {
                this.kw_enum();
            }
        }
    }

    public boolean x() {
        return this.f_zYPcG2LSqM == AutoBp.Kw_false.SPAMMING
            || this.f_zYPcG2LSqM == AutoBp.Kw_false.SETUP_FILL
            || this.f_zYPcG2LSqM == AutoBp.Kw_false.SETUP_CRAFT
            || this.f_zYPcG2LSqM == AutoBp.Kw_false.OPEN_INVENTORY
            || this.f_zYPcG2LSqM == AutoBp.Kw_false.RECHECK_BP;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        Bp0416.c().restore();
        Bp0312.a();
        this.f_lwpCjCHGNv.B();
        this.f_bg7xbTDh4n.e();
        this.f_wfsrbh6wSM.G();
        this.f_ck76aL2aK2.C();
        this.f_YDjuoNROuL.H();
        this.f_ddPkuXt9bR.J();
        this.f_TanhK74CxB.J();
        this.u();
        Bp0345.c();
        this.s();
    }

    public boolean X() {
        return this.e() != -1;
    }

    public void y() {
        if (!this.kw_break()) {
            if (this.f_kPee0T4ClG) {
                this.aa();
            } else if (this.f_R5H6K4MeGm) {
                this.kw_do();
            } else if (this.f_d33JyvZMZg) {
                this.K();
            } else if (this.f_DKNJFuKyWU) {
                this.kw_class();
            } else if (this.f_TvrDQ8nMbr) {
                this.k();
            } else if (this.f_ihhU2e5hwP) {
                this.H();
            } else if (this.f_aclyYbrBcG) {
                this.kw_enum();
            } else {
                Bp0345.b("Все квесты выполнены");
                this.setState(false);
            }
        }
    }

    public int d(int i) {
        return 1;
    }

    public void Y() {
        this.f_yyWh3B86IS++;
        if (this.f_yyWh3B86IS > 20 && this.kw_package()) {
            RwJoiner var1 = RwJoiner.INSTANCE;
            if (var1 == null) {
                Bp0345.b("Нет ServerJoiner");
                this.setState(false);
            } else {
                Bp0345.c("§7Хаб — заходим на §fгриф #" + this.f_nT09vSqIPT);
                var1.b(this.f_nT09vSqIPT);
                this.f_zYPcG2LSqM = AutoBp.Kw_false.REJOIN_JOIN;
                this.f_yyWh3B86IS = 0;
            }
        } else {
            if (this.f_yyWh3B86IS > 400) {
                Bp0345.b("Не удалось зайти в хаб");
                this.setState(false);
            }
        }
    }

    public void z() {
        this.f_R5H6K4MeGm = false;
        this.a(this.a((ToIntFunction<AutoBp.Kw_goto>)(kw_goto -> kw_goto.f_4rOtBDoZqa)), "Хлеб");
        this.kw_interface();
        this.f_VkzxqGXGGT = true;
        this.y();
    }

    public void Z() {
        if (!(MinecraftClient.getInstance().currentScreen instanceof InventoryScreen) || MinecraftClient.getInstance().player.currentScreenHandler == null) {
            this.f_Ng00qK1Jr6.clear();
            this.f_zYPcG2LSqM = AutoBp.Kw_false.OPEN_INVENTORY;
            this.f_VKGT0qpPRb = 1;
        } else if (this.f_VKGT0qpPRb > 0) {
            this.f_VKGT0qpPRb--;
        } else {
            ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;
            if (!var1.getSlot(0).getStack().isEmpty()) {
                Item var2 = var1.getSlot(2).getStack().getItem();
                if (!Bp0405.a(var1, 9, 44, var2) && (this.c(var1) || !Bp0405.a(var1, 9, 44, new net.minecraft.item.Item[0]))) {
                    if (!this.c(var1)) {
                        Bp0345.b("Нечем заполнить инвентарь");
                        this.setState(false);
                    } else if (MinecraftClient.getInstance().player.currentScreenHandler.getCursorStack().isEmpty()) {
                        this.f_zYPcG2LSqM = AutoBp.Kw_false.SPAMMING;
                    }
                }
            }
        }
    }

    public static boolean a(Block block) {
        return !(block instanceof TrapdoorBlock)
                && !(block instanceof NoteBlock)
                && !(block instanceof DoorBlock)
                && !(block instanceof FenceGateBlock)
                && !(block instanceof ButtonBlock)
                && !(block instanceof LeverBlock)
            ? Bp0345.a(block, BlockTags.TRAPDOORS)
                || Bp0345.a(block, BlockTags.DOORS)
                || Bp0345.a(block, BlockTags.BUTTONS)
                || Bp0345.a(block, BlockTags.FENCE_GATES)
                || Bp0345.a(block, BlockTags.BEDS)
            : true;
    }

    public boolean b(Item item) {
        Identifier var2 = Registries.ITEM.getId(item);
        return var2 == null ? false : var2.getPath().endsWith("_planks");
    }

    public boolean kw_true() {
        return this.a((Predicate<Item>)Bp0222::B) >= 2 || this.a((Predicate<Item>)Bp0222::b) >= 6;
    }

    public int A(ScreenHandler screenHandler) {
        for (int var2 = 0; var2 <= 4; var2++) {
            ItemStack var3 = screenHandler.getSlot(var2).getStack();
            if (!var3.isEmpty() && this.b(var3.getItem())) {
                return var2;
            }
        }

        for (int var4 = 9; var4 <= 44; var4++) {
            ItemStack var5 = screenHandler.getSlot(var4).getStack();
            if (!var5.isEmpty() && this.b(var5.getItem())) {
                return var4;
            }
        }

        return -1;
    }

    public void a(int i, int j, SlotActionType slotActionType) {
        this.f_Ng00qK1Jr6.addLast(new AutoBp.Kw_while_in(i, j, slotActionType));
    }

    public void kw_false() {
        if (MinecraftClient.getInstance().currentScreen instanceof HandledScreen && MinecraftClient.getInstance().player.currentScreenHandler != null) {
            if (!(MinecraftClient.getInstance().currentScreen instanceof InventoryScreen)) {
                this.f_L3kdCMPDrV++;
                if (!this.f_p9ElR835HZ && this.f_L3kdCMPDrV >= 1) {
                    this.f_p9ElR835HZ = true;
                    AutoBp.Kw_goto var1 = this.b(MinecraftClient.getInstance().player.currentScreenHandler);
                    this.f_aclyYbrBcG = var1.f_naoCSkXsZL;
                    this.f_DKNJFuKyWU = var1.f_KYzGt7hs2c;
                    this.f_kPee0T4ClG = var1.f_9kUFaCMQyQ;
                    this.f_ihhU2e5hwP = var1.f_BR7CTBfLrZ;
                    this.f_9hLVZiaad7 = var1.f_U3LiiOpiF3;
                    this.f_R5H6K4MeGm = var1.f_ccySnhif0T;
                    this.f_d33JyvZMZg = var1.f_7NeXk4TkdA;
                    this.f_TvrDQ8nMbr = var1.f_qdg4lA8zmq;
                    this.f_mLzLooB3A5 = var1.f_aJ4lfYo3ni;
                    this.f_rNhiHDCtut = var1.f_m0dNsH65KN;
                    this.f_BiCkR0rHSm = var1.f_Dec8MJWlrn;
                    this.f_4Tif4KOgJa = var1.f_S9D9IhRxwl;
                    this.f_yaMnJQADW8 = var1.f_8o8k9KYd5h;
                    this.f_jdbtXkAsuF = var1.f_4yu8VM7vUU;
                    this.kw_interface();
                    int var2 = Integer.parseInt(this.f_4ew31L1Im4.get().replaceAll("\\D", ""));
                    long var3 = Bp0345.A("ромашк");
                    int var5 = (int)Math.max(var3, var1.f_Mo12pa4Ept);
                    int var6 = var1.a();
                    int var7 = var5 + var6;
                    this.f_LBsXAnvJ6h = var5;
                    this.f_tepMoFgN8g = var2;
                    this.f_kquA90XJou = 0;
                    this.f_5tlOAqfsi1 = var1;
                    MinecraftClient.getInstance().player.closeHandledScreen();
                    if (var1.f_UeS7rN4k0R && !var1.f_4yu8VM7vUU && var7 >= var2) {
                        Bp0345.c("§7Скрафтить 30000 уже выполнен — дальше");
                        this.a(this::W);
                    } else if (var5 >= var2) {
                        Bp0345.b("Ромашки собраны (" + var5 + "/" + var2 + ")");
                        this.setState(false);
                    } else {
                        if (var7 >= var2) {
                            Bp0345.c("§7Ромашки: есть §f" + var5 + "§7 + в квестах §f" + var6 + "§7 = §f" + var7 + "§7/§f" + var2);
                            if (var1.f_4yu8VM7vUU) {
                                this.a(this::kw_if);
                            } else if (this.d(var1)) {
                                Bp0345.c("§7Квест на 30000 не найден — дальше");
                                this.a(this::W);
                            } else {
                                Bp0345.b("Ромашки собраны (" + var5 + "/" + var2 + ")");
                                this.setState(false);
                            }
                        } else if (var1.f_CuHEsYQNl3 > 0) {
                            Bp0345.b("Не хватает квестов: " + var7 + "/" + var2 + " ромашек — создайте новый аккаунт");
                            this.setState(false);
                        } else {
                            Bp0345.b("Нет подходящих квестов в БП — создайте новый аккаунт");
                            this.setState(false);
                        }
                    }
                }
            }
        } else {
            if (this.f_FT2NrvjY4a && this.f_wUy1oqABVd >= 60) {
                Bp0345.b("Меню БП не открылось");
                this.setState(false);
            }
        }
    }

    public int kw_while() {
        long var1 = Bp0345.A("ромашк");
        return (int)Math.max(var1, this.f_LBsXAnvJ6h + this.f_kquA90XJou);
    }

    public boolean a(BlockPos blockPos, Vec3d vec3d) {
        if (MinecraftClient.getInstance().world != null && MinecraftClient.getInstance().player != null) {
            BlockState var3 = MinecraftClient.getInstance().world.getBlockState(blockPos);
            if (a(var3)) {
                BlockPos var4 = blockPos.down();
                if (!Bp0345.a(var4) || a(MinecraftClient.getInstance().world.getBlockState(var4).getBlock())) {
                    return false;
                }
            } else if (a(var3.getBlock()) || !Bp0345.a(blockPos)) {
                return false;
            }

            BlockPos var9 = this.I(blockPos);
            BlockState var5 = MinecraftClient.getInstance().world.getBlockState(var9);
            boolean var6 = var5.getBlock() instanceof AbstractFireBlock;
            if (!var6 && !this.d(var9)) {
                return false;
            }

            if (this.D(var9)) {
                return false;
            }

            if (vec3d == null) {
                return true;
            }

            Vec3d var7 = MinecraftClient.getInstance().player.getEyePos();
            BlockPos var8 = this.g(var9);
            return var6 ? var7.squaredDistanceTo(vec3d) <= 15.209999999999999 : this.a(var7, var8, vec3d.x, vec3d.z);
        } else {
            return false;
        }
    }

    public static boolean kw_throw() {
        return Bp0470.a(Items.ENDER_EYE, 1) || Bp0470.a(Items.BLAZE_POWDER, 1) || Bp0470.a(Items.BLAZE_ROD, 1);
    }

    public void G(BlockPos blockPos) {
        Vec3d var2 = new Vec3d(blockPos.getX() + 0.5, blockPos.getY() + 1.0, blockPos.getZ() + 0.5);
        BlockHitResult var3 = new BlockHitResult(var2, Direction.UP, blockPos, false);
        if (MinecraftClient.getInstance().interactionManager.interactBlock(MinecraftClient.getInstance().player, Hand.MAIN_HAND, var3).isAccepted()) {
            MinecraftClient.getInstance().player.swingHand(Hand.MAIN_HAND);
        }
    }

    public void h(BlockPos blockPos) {
        this.f_sl6ICVFeJp = blockPos.toImmutable();
        this.f_1XpcXfsUbR = true;
        this.f_ZhqtGMKw0O = 0;
        this.a(blockPos.getX() + 0.5, blockPos.getY() + 1.0, blockPos.getZ() + 0.5);
    }

    public void kw_else() {
        this.J();
        if (this.f_dR9hOMbKol && !this.f_3pHMkL1pFb && System.currentTimeMillis() >= this.f_ShoamX4Dnz) {
            this.f_dR9hOMbKol = false;
            this.f_86N0HIi46a.clear();
            this.f_zYPcG2LSqM = AutoBp.Kw_false.BREAK_RTP;
            this.f_VKGT0qpPRb = 1;
        } else if (this.f_VKGT0qpPRb > 0) {
            this.f_VKGT0qpPRb--;
        } else if (this.f_rKCYfPLLmE > 0) {
            this.f_rKCYfPLLmE--;
        } else if (!this.kw_super()) {
            if (this.f_fcexzGrqat >= 0) {
                this.C(this.f_fcexzGrqat);
                this.f_fcexzGrqat = -1;
                this.f_rKCYfPLLmE = 0;
            } else if (!this.f_3pHMkL1pFb && this.f_2ikVNiSQxh >= 8) {
                this.f_2ikVNiSQxh = 0;
                this.f_vqlM6tYazQ = 0;
                this.o();
                if (this.f_iCqtygGh1A == 0) {
                    this.f_iCqtygGh1A = 1;
                    int var9 = MinecraftClient.getInstance().player.getInventory().getSelectedSlot();
                    Bp0345.c("§7Огниво не тратится — свапаем слот");
                    this.C((var9 + 1) % 9);
                    this.f_fcexzGrqat = var9;
                    this.f_rKCYfPLLmE = 0;
                } else {
                    long var8 = System.currentTimeMillis() - this.f_8UJgHuZ133;
                    if (this.f_8UJgHuZ133 > 0L && var8 < 16000L) {
                        if (!this.f_rxRxV4XGYI) {
                            long var10 = (16000L - var8 + 999L) / 1000L;
                            Bp0345.c("§7КД /rtpdefault (§f" + var10 + "§7 сек) — пока пробуем ломать дальше");
                            this.f_rxRxV4XGYI = true;
                        }
                    } else {
                        this.f_rxRxV4XGYI = false;
                        this.f_iCqtygGh1A = 0;
                        this.u();
                        Bp0345.c("§7Огниво всё ещё не тратится — снова /rtpdefault");
                        this.f_zYPcG2LSqM = AutoBp.Kw_false.BREAK_RTP;
                        this.f_VKGT0qpPRb = 1;
                    }
                }
            } else {
                if (!this.f_3pHMkL1pFb) {
                    ItemStack var1 = MinecraftClient.getInstance().player.getMainHandStack();
                    if (var1.getItem() == Items.FLINT_AND_STEEL && this.a(var1) <= 1) {
                        this.M();
                        return;
                    }
                }

                if (!this.a(this.f_3pHMkL1pFb)) {
                    this.o();
                    this.u();
                    this.f_zYPcG2LSqM = AutoBp.Kw_false.BREAK_WAIT_FLINT;
                } else {
                    ItemStack var7 = MinecraftClient.getInstance().player.getMainHandStack();
                    int var2 = this.a(var7);
                    this.b(var2);
                    if (!this.f_3pHMkL1pFb && var2 <= 1) {
                        this.M();
                    } else if (this.f_sl6ICVFeJp != null) {
                        if (this.f_ZhqtGMKw0O > 0) {
                            this.f_ZhqtGMKw0O--;
                        } else {
                            if (this.f_1XpcXfsUbR) {
                                this.B(var2);
                            } else {
                                this.kw_new();
                            }
                        }
                    } else if (this.a(var2)) {
                        this.f_gv7KDlhnFH = 0;
                        this.f_3Ktgay6JjS.clear();
                        if (this.f_QtSl7fnfTl != null) {
                            this.u();
                        }
                    } else {
                        BlockPos var3 = this.j();
                        if (var3 != null) {
                            this.f_gv7KDlhnFH = 0;
                            if (this.f_QtSl7fnfTl != null) {
                                this.u();
                            }

                            this.a(var3);
                        } else {
                            if (this.f_QtSl7fnfTl != null) {
                                this.f_PChGzoi6k4++;
                                IBaritone var4 = this.O();
                                boolean var5 = var4 != null && var4.getPathingBehavior().isPathing();
                                boolean var6 = MinecraftClient.getInstance()
                                        .player
                                        .squaredDistanceTo(this.f_QtSl7fnfTl.getX() + 0.5, this.f_QtSl7fnfTl.getY() + 0.5, this.f_QtSl7fnfTl.getZ() + 0.5)
                                    <= 9.0;
                                if ((var5 || this.f_PChGzoi6k4 <= 6) && !var6 && this.f_PChGzoi6k4 <= 120) {
                                    this.o();
                                    return;
                                }

                                this.f_3Ktgay6JjS.add(this.f_QtSl7fnfTl);
                                this.u();
                            }

                            if (this.f_CpZfNCjk1C > 0) {
                                this.f_CpZfNCjk1C--;
                                this.o();
                            } else {
                                BlockPos var11 = this.c(48);
                                if (var11 != null) {
                                    this.f_gv7KDlhnFH = 0;
                                    this.e(var11);
                                } else {
                                    if (!this.f_3Ktgay6JjS.isEmpty()) {
                                        this.f_3Ktgay6JjS.clear();
                                    }

                                    this.f_CpZfNCjk1C = 5;
                                    if (!this.f_3pHMkL1pFb && ++this.f_gv7KDlhnFH >= 40) {
                                        long var12 = System.currentTimeMillis() - this.f_8UJgHuZ133;
                                        if (this.f_8UJgHuZ133 <= 0L || var12 >= 16000L) {
                                            this.f_gv7KDlhnFH = 0;
                                            this.f_zYPcG2LSqM = AutoBp.Kw_false.BREAK_RTP;
                                            this.f_VKGT0qpPRb = 1;
                                            return;
                                        }
                                    }

                                    this.o();
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    public String A(String string) {
        String var2 = Formatting.strip(string);
        return var2 == null ? "" : var2.replaceAll("§[0-9a-fk-or]", "");
    }

    public void a(BpPacketEvent kw_goto) {
        if (kw_goto.a() && kw_goto.A() instanceof GameMessageS2CPacket) {
            GameMessageS2CPacket var2 = (GameMessageS2CPacket)kw_goto.A();
            String var3 = Formatting.strip(var2.content().getString());
            if (var3 != null) {
                String var4 = var3.toLowerCase();
                MinecraftClient.getInstance().execute(() -> {
                    if (this.enable) {
                        Bp0345.a(var4);
                    }

                    if (this.enable && MinecraftClient.getInstance().player != null && !this.f_lwpCjCHGNv.A()) {
                        this.B(var4);
                    }
                });
            }
        }
    }

    public boolean e(List list) {
        return this.a(list, "скрафтить");
    }

    public AutoBp.Kw_goto b(ScreenHandler screenHandler) {
        AutoBp.Kw_goto var2 = new AutoBp.Kw_goto();
        int var3 = Math.max(0, screenHandler.slots.size() - 36);

        for (int var4 = 0; var4 < var3; var4++) {
            Slot var5 = screenHandler.slots.get(var4);
            if (var5 != null) {
                ItemStack var6 = var5.getStack();
                if (!var6.isEmpty() && var6.getItem() == Items.SUNFLOWER) {
                    List var7 = Bp0345.a(var6);
                    boolean var8 = this.e(var7);
                    boolean var9 = this.C(var7);
                    if (var8 || var9) {
                        boolean var10 = this.b(var7);
                        if (var8) {
                            boolean var11 = this.F(var7);
                            if (var11) {
                                if (var10) {
                                    var2.f_UeS7rN4k0R = true;
                                } else {
                                    var2.f_4yu8VM7vUU = true;
                                }
                            }

                            if (!var10 && this.f(var7)) {
                                var2.f_KYzGt7hs2c = true;
                                var2.f_aJ4lfYo3ni++;
                            }

                            if (!var10 && this.c(var7)) {
                                var2.f_9kUFaCMQyQ = true;
                                var2.f_m0dNsH65KN++;
                            }

                            if (!var10 && this.E(var7)) {
                                var2.f_BR7CTBfLrZ = true;
                                var2.f_U3LiiOpiF3++;
                            }

                            if (!var10 && this.d(var7)) {
                                var2.f_ccySnhif0T = true;
                                var2.f_Dec8MJWlrn++;
                            }

                            if (!var10 && this.D(var7)) {
                                var2.f_7NeXk4TkdA = true;
                                var2.f_S9D9IhRxwl++;
                            }

                            if (!var10 && this.a(var7)) {
                                var2.f_qdg4lA8zmq = true;
                                var2.f_8o8k9KYd5h++;
                            }
                        }

                        if (var9 && !var10) {
                            var2.f_naoCSkXsZL = true;
                        }

                        int var12 = this.B(var7);
                        if (var12 > 0) {
                            if (var10) {
                                var2.f_Mo12pa4Ept += var12;
                            } else {
                                var2.f_CuHEsYQNl3 += var12;
                                if (var9) {
                                    var2.f_RlzgrbK1AJ += var12;
                                } else if (var8) {
                                    if (this.F(var7)) {
                                        var2.f_0TqDUX2ba8 += var12;
                                    } else if (this.f(var7)) {
                                        var2.f_KKcNCbPUHx += var12;
                                    } else if (this.c(var7)) {
                                        var2.f_e2Lm9QngMZ += var12;
                                    } else if (this.E(var7)) {
                                        var2.f_DnpoTjAjcv += var12;
                                    } else if (this.d(var7)) {
                                        var2.f_4rOtBDoZqa += var12;
                                    } else if (this.D(var7)) {
                                        var2.f_u7J57acsUQ += var12;
                                    } else if (this.a(var7)) {
                                        var2.f_bISROV8P8l += var12;
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        return var2;
    }

    public void kw_switch() {
        this.f_jdbtXkAsuF = false;
        this.kw_interface();
        this.f_Ng00qK1Jr6.clear();
        this.f_ewHl62fdOX = 0;
        if (this.U()) {
            Bp0405.b();
            this.f_EzVByzPI9m = 0;
            this.f_zYPcG2LSqM = AutoBp.Kw_false.CLEANUP_INV;
            this.f_VKGT0qpPRb = 1;
        } else {
            if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().currentScreen != null) {
                MinecraftClient.getInstance().player.closeHandledScreen();
            }

            this.W();
        }
    }

    public void kw_for() {
        if (this.f_VKGT0qpPRb > 0) {
            this.f_VKGT0qpPRb--;
        } else if (++this.f_EzVByzPI9m > 200) {
            Bp0345.c("§7Не удалось убрать сетку крафта — дальше");
            this.kw_this();
        } else if (!(MinecraftClient.getInstance().currentScreen instanceof InventoryScreen)) {
            if (MinecraftClient.getInstance().currentScreen != null) {
                MinecraftClient.getInstance().player.closeHandledScreen();
                this.f_VKGT0qpPRb = 2;
            } else {
                Bp0048.a();
                MinecraftClient.getInstance().setScreen(new InventoryScreen(MinecraftClient.getInstance().player));
                this.f_VKGT0qpPRb = 2;
            }
        } else {
            ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;
            if (Bp0405.A()) {
                this.f_VKGT0qpPRb = 1;
            } else {
                this.kw_this();
            }
        }
    }

    public void kw_if() {
        this.a("Скрафтить 30000", () -> {
            Bp0345.c("§aСтарт §7— Скрафтить 30000");
            this.f_zYPcG2LSqM = AutoBp.Kw_false.OPEN_INVENTORY;
            this.f_VKGT0qpPRb = 1;
        }, new AutoBp.Kw_case(Items.OAK_LOG, "дубовое бревно", "брёвна", this::P));
    }

    public boolean a(List list, String string) {
        for (Text var4 : (Iterable<Text>)(Object)(list)) {
            if (this.A(var4.getString()).toLowerCase().contains(string)) {
                return true;
            }
        }

        return false;
    }

    public AutoBp() {
        this.f_CCV9nz7Y8L = new BooleanSetting("Рандомный гриф", false).hidden(() -> !this.f_Dtzd7G7eQB.is("Проверить награды"));
        this.f_griefFrom = new SliderSetting("Гриф с", 1.0, 1.0, 88.0, 1.0).hidden(() -> !this.f_Dtzd7G7eQB.is("Проверить награды"));
        this.f_griefTo = new SliderSetting("Гриф по", 88.0, 1.0, 88.0, 1.0).hidden(() -> !this.f_Dtzd7G7eQB.is("Проверить награды"));
        this.f_lwpCjCHGNv = new Bp0145();
        this.f_LaamoPNndA = new BooleanSetting("Уведомление на компьютер", false);
        this.f_Ng00qK1Jr6 = new ArrayDeque();
        this.f_zYPcG2LSqM = AutoBp.Kw_false.WAITING_BP;
        this.f_nT09vSqIPT = -1;
        this.f_VGuukSaUs4 = new Bp0194();
        this.f_V6NXz6DerX = new Bp0271();
        this.f_mT1Zdbn0cX = new ArrayDeque();
        this.f_bg7xbTDh4n = new Bp0321();
        this.f_wfsrbh6wSM = new Bp0222();
        this.f_ck76aL2aK2 = new Bp0450();
        this.f_YDjuoNROuL = new Bp0242();
        this.f_ddPkuXt9bR = new Bp0176();
        this.f_TanhK74CxB = new Bp0173();
        this.f_3gPUqy5lt0 = -1;
        this.f_3Ktgay6JjS = new HashSet();
        this.f_86N0HIi46a = new HashSet();
        this.f_ysja7r9ABL = -1;
        this.f_fcexzGrqat = -1;
        addSettings(this.f_Dtzd7G7eQB, this.f_4ew31L1Im4, this.f_khMrBQJaQ3, this.f_0CecHcKdfe, this.f_CCV9nz7Y8L, this.f_griefFrom, this.f_griefTo, this.f_LaamoPNndA);
    }

    public void kw_do() {
        Bp0345.c("§aСтарт §7— Хлеб");
        this.f_YDjuoNROuL.a(this.f_BiCkR0rHSm);
        this.f_YDjuoNROuL.a(this::z, this::B, this.f_VkzxqGXGGT);
    }

    public void b(String string) {
        this.f_JouCVeMqYc = 0;
        this.o();
        this.u();
        if (this.f_3pHMkL1pFb) {
            Bp0345.c("§7" + string + " на farm — пробуем дальше");
        } else {
            long var2 = System.currentTimeMillis() - this.f_8UJgHuZ133;
            if (this.f_8UJgHuZ133 > 0L && var2 < 16000L) {
                this.f_dR9hOMbKol = true;
                this.f_ShoamX4Dnz = this.f_8UJgHuZ133 + 16000L;
                long var4 = (16000L - var2 + 999L) / 1000L;
                Bp0345.c("§7" + string + " — ждём /rtpdefault §f" + var4 + "§7 сек");
                this.f_86N0HIi46a.clear();
            } else {
                this.f_dR9hOMbKol = false;
                this.f_86N0HIi46a.clear();
                Bp0345.c("§7" + string + " — §f/rtpdefault");
                this.f_zYPcG2LSqM = AutoBp.Kw_false.BREAK_RTP;
                this.f_VKGT0qpPRb = 1;
            }
        }
    }

    public boolean E(List list) {
        return Bp0450.B(this.A(list));
    }

    public void kw_catch() {
        this.f_rTpY3AFMle = null;
        this.f_7nycotql0D = null;
    }

    public void kw_case() {
        this.f_zYPcG2LSqM = AutoBp.Kw_false.BREAK_EQUIP;
        this.f_VKGT0qpPRb = 5;
    }

    public void B(String string) {
        if (this.f_zYPcG2LSqM == AutoBp.Kw_false.KIT_WAIT && string.contains("перезайдите на сервер")) {
            this.kw_assert();
        } else if (this.f_zYPcG2LSqM == AutoBp.Kw_false.KIT_WAIT && string.contains("подождите") && string.contains("набор")) {
            this.f_hrSHYwuWA5 = true;
            Bp0345.c("§7Кит старт на КД — делаем квесты без него, недостающее купим на маркете");
            Runnable var4 = this.f_j6yvyVNTEn;
            this.f_j6yvyVNTEn = null;
            if (var4 != null) {
                var4.run();
            }
        } else {
            if (this.f_zYPcG2LSqM == AutoBp.Kw_false.BUY_MATERIALS) {
                if (this.f_V6NXz6DerX.G()) {
                    this.f_V6NXz6DerX.g(string);
                } else if (this.f_VGuukSaUs4.A()) {
                    this.f_VGuukSaUs4.A(string);
                }
            }

            Bp0271.d(string);
            this.f_bg7xbTDh4n.B(string);
            this.f_wfsrbh6wSM.b(string);
            this.f_ck76aL2aK2.b(string);
            this.f_YDjuoNROuL.a(string);
            this.f_ddPkuXt9bR.a(string);
            this.f_TanhK74CxB.b(string);
            boolean var2 = string.contains("сломать 200 предметов выполнено")
                || string.contains("сломать 200") && string.contains("предмет") && string.contains("выполнено") && !string.contains("не выполнено");
            if (var2 && this.T()) {
                Bp0345.b("Квест «Сломать 200» выполнен");
                this.o();
                this.u();
                this.setState(false);
            } else if (this.T() && a(string)) {
                this.R();
            } else {
                boolean var3 = !string.contains("не выполнено")
                    && string.contains("выполнено")
                    && (
                        string.contains("скрафтить 30000")
                            || string.contains("скрафтить") && string.contains("30000") && string.contains("что угодно")
                            || string.contains("квест выполнен")
                            || string.contains("квест выпалнен")
                    );
                if (var3 && this.x()) {
                    Bp0345.c("§aКвест выполнен §7— Скрафтить 30000");
                    if (this.f_jdbtXkAsuF) {
                        this.a(this.a((ToIntFunction<AutoBp.Kw_goto>)(kw_goto -> kw_goto.f_0TqDUX2ba8)), "Скрафтить 30000");
                    }

                    this.kw_switch();
                }
            }
        }
    }

    public boolean kw_break() {
        if (this.f_tepMoFgN8g <= 0) {
            return false;
        } else {
            int var1 = this.kw_while();
            if (var1 >= this.f_tepMoFgN8g) {
                Bp0345.b("Ромашки собраны (" + var1 + "/" + this.f_tepMoFgN8g + ")");
                this.u();
                this.setState(false);
                return true;
            } else {
                return false;
            }
        }
    }

    public void kw_class() {
        Bp0345.c("§aСтарт §7— Золотые яблоки");
        this.f_bg7xbTDh4n.a(this.f_mLzLooB3A5);
        this.f_bg7xbTDh4n.a(this::kw_public, this::B, this.f_VkzxqGXGGT);
    }

    public boolean a(Vec3d vec3d, BlockPos blockPos, double d, double e) {
        Vec3d var7 = new Vec3d(d, blockPos.getY() + 1.0, e);
        if (vec3d.squaredDistanceTo(var7) > 15.209999999999999) {
            return false;
        } else {
            Vec3d var8 = var7.add(var7.subtract(vec3d).normalize().multiply(0.05));
            BlockHitResult var9 = MinecraftClient.getInstance().world.raycast(new RaycastContext(vec3d, var8, ShapeType.OUTLINE, FluidHandling.NONE, MinecraftClient.getInstance().player));
            if (var9 instanceof BlockHitResult && var9.getType() == Type.BLOCK) {
                BlockHitResult var10 = var9;
                return var10.getBlockPos().equals(blockPos) && var10.getSide() == Direction.UP;
            } else {
                return false;
            }
        }
    }

    public void kw_enum() {
        if (!this.f_aclyYbrBcG) {
            Bp0345.b("Квесты кончились — создайте новый аккаунт");
            this.setState(false);
        } else {
            Bp0345.c("§aСтарт §7— Сломать 200");
            this.f_3gPUqy5lt0 = -1;
            this.f_Ydk2gchf2K = 0;
            this.f_3pHMkL1pFb = false;
            this.f_gWQHmzpV6a = false;
            this.f_zYPcG2LSqM = AutoBp.Kw_false.BREAK_EQUIP;
            this.f_VKGT0qpPRb = 2;
        }
    }


    @realclient.event.EventInit
    public void bpOnTick(realclient.event.lifecycle.ClientTickEvent event) {
        a(new BpEvent8());
    }

    @realclient.event.EventInit
    public void bpOnWorld(realclient.event.impl.EventChangeWorld event) {
        a(new BpEvent25());
    }

    @realclient.event.EventInit
    public void bpOnPacket(realclient.event.impl.EventPacket event) {
        if (event.isReceive()) {
            a(new BpPacketEvent(event.getPacket(), true));
        }
    }


    @realclient.event.EventInit
    public void bpPreMotion(realclient.event.player.EventPreMotion event) {
        Bp0416.c().applyForPacket();
    }

    @realclient.event.EventInit
    public void bpPostMotion(realclient.event.player.EventPostMotion event) {
        Bp0416.c().restore();
    }

    public void a(Event kw_goto) {
        if (kw_goto instanceof BpEvent25) {
            Bp0312.f_q26NrdCLgH = false;
            this.o();
            this.u();
            if (!this.enable) {
                Bp0345.c();
                this.s();
            } else {
                this.f_3Ktgay6JjS.clear();
                this.f_86N0HIi46a.clear();
                this.f_JouCVeMqYc = 0;
                this.f_dR9hOMbKol = false;
                this.f_CpZfNCjk1C = 0;
                this.f_gv7KDlhnFH = 0;
                if (this.f_h9NWTsOmEo != null) {
                    this.f_VKGT0qpPRb = Math.min(this.f_VKGT0qpPRb, 4);
                    this.f_h9NWTsOmEo = null;
                }
            }
        } else {
            Bp0345.f_UVU1jvSocZ = this.f_LaamoPNndA.get();
            Bp0312.f_q26NrdCLgH = this.enable
                && !this.f_lwpCjCHGNv.A()
                && (this.f_zYPcG2LSqM == AutoBp.Kw_false.WAITING_BP || this.f_zYPcG2LSqM == AutoBp.Kw_false.RECHECK_BP);
            if (this.enable && MinecraftClient.getInstance().player != null) {
                if (kw_goto instanceof BpPacketEvent) {
                    this.a((BpPacketEvent)kw_goto);
                } else if (kw_goto instanceof BpEvent8) {
                    Bp0345.D();
                    if (!Bp0345.a()) {
                        if (this.f_lwpCjCHGNv.A()) {
                            this.f_lwpCjCHGNv.c();
                        } else {
                            if (this.f_rUe2pkiY0U != null && Bp0416.c() != null) {
                                Bp0416.c().C(this.f_rUe2pkiY0U.x, this.f_rUe2pkiY0U.y);
                            }

                            this.f_wUy1oqABVd++;
                            if (this.f_bg7xbTDh4n.K()) {
                                this.f_bg7xbTDh4n.m();
                            } else if (this.f_wfsrbh6wSM.C()) {
                                this.f_wfsrbh6wSM.D();
                            } else if (this.f_ck76aL2aK2.f()) {
                                this.f_ck76aL2aK2.D();
                            } else if (this.f_YDjuoNROuL.f()) {
                                this.f_YDjuoNROuL.c();
                            } else if (this.f_ddPkuXt9bR.a()) {
                                this.f_ddPkuXt9bR.h();
                            } else if (this.f_TanhK74CxB.D()) {
                                this.f_TanhK74CxB.K();
                            } else if (!this.E()) {
                                switch (this.f_zYPcG2LSqM) {
                                    case WAITING_BP:
                                        this.kw_false();
                                        break;
                                    case OPEN_INVENTORY:
                                        this.I();
                                        break;
                                    case SETUP_DROP_PLANKS:
                                        this.kw_transient();
                                        break;
                                    case SETUP_CRAFT:
                                        this.p();
                                        break;
                                    case SETUP_FILL:
                                        this.Z();
                                        break;
                                    case SPAMMING:
                                        this.a();
                                        break;
                                    case RECHECK_BP:
                                        this.Q();
                                        break;
                                    case BREAK_EQUIP:
                                        this.kw_volatile();
                                        break;
                                    case BREAK_RTP:
                                        this.kw_strictfp();
                                        break;
                                    case BREAK_WORK:
                                        this.kw_else();
                                        break;
                                    case BREAK_WAIT_FLINT:
                                        this.kw_private();
                                        break;
                                    case CLEANUP_INV:
                                        this.kw_for();
                                        break;
                                    case KIT_WAIT:
                                        this.kw_default();
                                        break;
                                    case REJOIN_HUB:
                                        this.Y();
                                        break;
                                    case REJOIN_JOIN:
                                        this.kw_return();
                                        break;
                                    case REJOIN_ARRIVE:
                                        this.i();
                                        break;
                                    case BUY_MATERIALS:
                                        if (this.f_V6NXz6DerX.G()) {
                                            this.f_V6NXz6DerX.e();
                                        } else {
                                            this.f_VGuukSaUs4.b();
                                        }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    public void kw_public() {
        this.f_DKNJFuKyWU = false;
        this.a(this.a((ToIntFunction<AutoBp.Kw_goto>)(kw_goto -> kw_goto.f_KKcNCbPUHx)), "Золотые яблоки");
        this.kw_interface();
        this.f_VkzxqGXGGT = true;
        this.y();
    }

    public void kw_private() {
        this.J();
        if (this.f_KfzkbM55dg > 0) {
            this.f_KfzkbM55dg--;
        } else if (this.f_VKGT0qpPRb > 0) {
            this.f_VKGT0qpPRb--;
        } else if (!this.kw_super()) {
            int var1 = this.f_3pHMkL1pFb ? this.kw_abstract() : this.e();
            if (var1 != -1) {
                this.f_gWQHmzpV6a = false;
                if (var1 < 9) {
                    this.C(var1);
                    this.f_3gPUqy5lt0 = var1;
                    this.f_zYPcG2LSqM = AutoBp.Kw_false.BREAK_WORK;
                    this.f_VKGT0qpPRb = 2;
                    this.f_Ydk2gchf2K = 0;
                } else {
                    int var2 = this.f_3gPUqy5lt0 >= 0 ? this.f_3gPUqy5lt0 : this.kw_static();
                    if (true) {
                        int var3 = false ? 0 : 0;
                        Runnable var4 = () -> {
                            if (false) {
                                Bp0048.A(MinecraftClient.getInstance().player.playerScreenHandler, var1, var2, SlotActionType.SWAP);
                            } else {
                                Bp0048.a(var1, var2, SlotActionType.SWAP);
                            }

                            this.C(var2);
                            this.f_3gPUqy5lt0 = var2;
                            this.f_zYPcG2LSqM = AutoBp.Kw_false.BREAK_WORK;
                            this.f_VKGT0qpPRb = 2;
                            this.f_Ydk2gchf2K = 0;
                        };
                        if (var3 <= 0) {
                            var4.run();
                        } else {
                            var4.run();
                            this.f_KfzkbM55dg = var3 + 1;
                        }
                    }
                }
            }
        }
    }

    public int kw_static() {
        for (int var1 = 0; var1 < 9; var1++) {
            if (MinecraftClient.getInstance().player.getInventory().getStack(var1).isEmpty()) {
                return var1;
            }
        }

        return MinecraftClient.getInstance().player.getInventory().getSelectedSlot();
    }

    public boolean d(AutoBp.Kw_goto kw_goto) {
        return kw_goto.f_4yu8VM7vUU
            || kw_goto.f_9kUFaCMQyQ
            || kw_goto.f_BR7CTBfLrZ
            || kw_goto.f_ccySnhif0T
            || kw_goto.f_7NeXk4TkdA
            || kw_goto.f_KYzGt7hs2c
            || kw_goto.f_qdg4lA8zmq
            || kw_goto.f_naoCSkXsZL;
    }

    public void kw_final() {
        Bp0345.c("§aСтарт §7— Кристаллы энда");
        this.f_ck76aL2aK2.a(this.f_9hLVZiaad7);
        this.f_ck76aL2aK2.a(this::l, this::B);
    }

    public void A(AutoBp.Kw_case kw_case, String string) {
        if (!"money".equals(string) && kw_case.alternatives() != null && kw_case.alternatives().length > 0) {
            Bp0345.c("§7" + kw_case.label() + " не купить — берём ингредиенты для крафта");
            this.f_mT1Zdbn0cX.remove(kw_case);
            AutoBp.Kw_case[] var7 = kw_case.alternatives();

            for (int var8 = var7.length - 1; var8 >= 0; var8--) {
                this.f_mT1Zdbn0cX.addFirst(var7[var8]);
            }

            this.kw_import();
        } else {
            if ("money".equals(string) && this.f_djy4dhQIsd < 2 && Bp0271.D()) {
                this.f_djy4dhQIsd++;
                long var3 = Math.max(1L, this.f_VGuukSaUs4.D());
                Bp0345.c("§7Мало монет на §f" + kw_case.label() + "§7 — продаём лишнее");
                boolean var5 = this.f_V6NXz6DerX.a(var3, this::kw_import, () -> {
                    this.c("мало монет на " + kw_case.label() + " и нечего продать");
                    this.setState(false);
                });
                if (var5) {
                    return;
                }
            }
            String var6 = switch (string) {
                case "money" -> "мало монет на " + kw_case.label() + " и нечего продать";
                case "nolot" -> kw_case.label() + " нет на маркете";
                default -> "не удалось купить " + kw_case.label();
            };
            if ("nolot".equals(string)) {
                Bp0345.b("Нет на маркете: " + kw_case.label());
            } else {
                this.c(var6);
            }

            this.setState(false);
        }
    }

    public void H(BlockPos blockPos) {
        if (MinecraftClient.getInstance().interactionManager.attackBlock(blockPos, Direction.UP)) {
            MinecraftClient.getInstance().player.swingHand(Hand.MAIN_HAND);
        }
    }

    public boolean a(boolean bl) {
        ItemStack var2 = MinecraftClient.getInstance().player.getMainHandStack();
        if (var2.getItem() == Items.FLINT_AND_STEEL) {
            int var3 = this.a(var2);
            if (bl || var3 > 1) {
                return true;
            }
        }

        int var5 = bl ? this.kw_abstract() : this.e();
        if (var5 == -1) {
            return false;
        } else if (var5 < 9) {
            this.C(var5);
            this.f_3gPUqy5lt0 = var5;
            return true;
        } else {
            int var4 = this.f_3gPUqy5lt0 >= 0 ? this.f_3gPUqy5lt0 : this.kw_static();
            Bp0048.a(var5, var4, SlotActionType.SWAP);
            this.C(var4);
            this.f_3gPUqy5lt0 = var4;
            return MinecraftClient.getInstance().player.getMainHandStack().getItem() == Items.FLINT_AND_STEEL;
        }
    }

    public void c(String string) {
        Bp0345.b("Нужен kit start или баланс");
    }

    public void a(String string, Runnable runnable, AutoBp.Kw_case... kw_cases) {
        this.f_mT1Zdbn0cX.clear();

        for (AutoBp.Kw_case var7 : kw_cases) {
            if (!var7.satisfied().getAsBoolean()) {
                this.f_mT1Zdbn0cX.add(var7);
            }
        }

        if (this.f_mT1Zdbn0cX.isEmpty()) {
            runnable.run();
        } else {
            this.f_t6fg6P5sdR = runnable;
            this.f_Ecb1E3LP9E = string;
            this.f_vG9p65KMxK = 0;
            this.f_djy4dhQIsd = 0;
            this.f_zYPcG2LSqM = AutoBp.Kw_false.BUY_MATERIALS;
            this.kw_import();
        }
    }

    public static boolean kw_extends() {
        return Bp0470.a(Items.IRON_INGOT, 1);
    }

    public void B(ScreenHandler screenHandler) {
        for (int var2 = 1; var2 <= 4; var2++) {
            if (!screenHandler.getSlot(var2).getStack().isEmpty()) {
                this.a(var2, 0, SlotActionType.QUICK_MOVE);
            }
        }
    }

    public boolean kw_implements() {
        for (int var1 = 0; var1 < 36; var1++) {
            ItemStack var2 = MinecraftClient.getInstance().player.getInventory().getStack(var1);
            if (!var2.isEmpty() && A(var2.getItem())) {
                return true;
            }
        }

        ItemStack var4 = MinecraftClient.getInstance().player.getOffHandStack();
        if (!var4.isEmpty() && A(var4.getItem())) {
            return true;
        }

        for (ItemStack var3 : (Iterable<ItemStack>)(Object)(Bp0345.C())) {
            if (var3 != null && !var3.isEmpty() && A(var3.getItem())) {
                return true;
            }
        }

        return false;
    }

    public boolean f(List list) {
        return Bp0321.a(this.A(list));
    }

    public void kw_return() {
        this.f_yyWh3B86IS++;
        RwJoiner var1 = RwJoiner.INSTANCE;
        if (Bp0345.B() == this.f_nT09vSqIPT && Bp0092.a(Items.COMPASS, false) == -1) {
            if (var1 != null && var1.enable) {
                var1.d(false);
            }

            Bp0345.c("§aСнова на грифе #" + this.f_nT09vSqIPT);
            this.f_zYPcG2LSqM = AutoBp.Kw_false.REJOIN_ARRIVE;
            this.f_yyWh3B86IS = 0;
        } else {
            if (var1 != null && !var1.enable && this.kw_package() && this.f_yyWh3B86IS % 100 == 0) {
                var1.b(this.f_nT09vSqIPT);
            }

            if (this.f_yyWh3B86IS > 1800) {
                if (var1 != null && var1.enable) {
                    var1.d(false);
                }

                Bp0345.b("Не удалось зайти на гриф #" + this.f_nT09vSqIPT);
                this.setState(false);
            }
        }
    }

    public boolean c(ScreenHandler screenHandler) {
        for (int var2 = 9; var2 <= 44; var2++) {
            if (screenHandler.getSlot(var2).getStack().isEmpty()) {
                return false;
            }
        }

        return true;
    }

    public void kw_new() {
        BlockPos var1 = this.f_sl6ICVFeJp;
        this.f_sl6ICVFeJp = null;
        if (var1 != null && MinecraftClient.getInstance().world != null) {
            if (MinecraftClient.getInstance().world.getBlockState(var1).getBlock() == Blocks.FIRE && this.E(var1)) {
                this.H(var1);
                this.f_rKCYfPLLmE = 1;
            } else {
                this.f_rKCYfPLLmE = 1;
            }
        }
    }

    public void kw_this() {
        Bp0405.b();
        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().currentScreen != null) {
            MinecraftClient.getInstance().player.closeHandledScreen();
        }

        this.W();
    }

    public void i(BlockPos blockPos) {
        this.f_86N0HIi46a.add(blockPos.toImmutable());
        BlockPos var2 = this.I(blockPos);
        this.f_86N0HIi46a.add(var2.toImmutable());
        this.f_86N0HIi46a.add(this.g(var2).toImmutable());
        if (this.f_86N0HIi46a.size() > 128) {
            this.f_86N0HIi46a.clear();
            this.f_86N0HIi46a.add(blockPos.toImmutable());
        }
    }


    public BlockPos I(BlockPos blockPos) {
        if (MinecraftClient.getInstance().world == null) {
            return blockPos.up();
        }

        BlockState var2 = MinecraftClient.getInstance().world.getBlockState(blockPos);
        if (a(var2)) {
            return blockPos;
        }

        BlockPos var3 = blockPos.up();
        return a(MinecraftClient.getInstance().world.getBlockState(var3)) ? var3 : var3;
    }

    public boolean kw_super() {
        if (MinecraftClient.getInstance().currentScreen instanceof HandledScreen) {
            MinecraftClient.getInstance().player.closeHandledScreen();
            return true;
        } else {
            return false;
        }
    }

    public void kw_default() {
        this.f_0yQaMsL4fO++;
        if (this.kw_implements()) {
            Bp0345.c("§aКит старт получен");
            Runnable var1 = this.f_j6yvyVNTEn;
            this.f_j6yvyVNTEn = null;
            this.f_i3GHQLTtar = 0;
            if (var1 != null) {
                var1.run();
            }
        } else {
            if (this.f_0yQaMsL4fO > 100) {
                Bp0345.b("Не выдали /kit start");
                this.setState(false);
            }
        }
    }

    public void A(double d, double e, double f) {
        this.a(d, e, f);
        if (this.f_rUe2pkiY0U != null && Bp0416.c() != null) {
            Bp0416.c().C(this.f_rUe2pkiY0U.x, this.f_rUe2pkiY0U.y);
        }
    }

    public void kw_assert() {
        if (this.f_i3GHQLTtar >= 2) {
            Bp0345.b("Не выдали /kit start");
            this.setState(false);
        } else {
            int var1 = Bp0345.B();
            if (var1 <= 0) {
                Bp0345.b("Не найден номер грифа");
                this.setState(false);
            } else {
                this.f_i3GHQLTtar++;
                this.f_nT09vSqIPT = var1;
                this.f_yyWh3B86IS = 0;
                Bp0345.c("§7Перезаход на §fгриф #" + var1 + "§7 — /hub");
                if (MinecraftClient.getInstance().currentScreen != null) {
                    MinecraftClient.getInstance().player.closeHandledScreen();
                }

                Bp0345.C("/hub");
                this.f_zYPcG2LSqM = AutoBp.Kw_false.REJOIN_HUB;
            }
        }
    }

    public boolean kw_package() {
        return Bp0092.a(Items.COMPASS, false) != -1 && Bp0345.B() != this.f_nT09vSqIPT;
    }

    public void kw_import() {
        while (!this.f_mT1Zdbn0cX.isEmpty() && ((AutoBp.Kw_case)this.f_mT1Zdbn0cX.peek()).satisfied().getAsBoolean()) {
            this.f_mT1Zdbn0cX.poll();
        }

        if (this.f_mT1Zdbn0cX.isEmpty()) {
            Runnable var2 = this.f_t6fg6P5sdR;
            this.f_t6fg6P5sdR = null;
            if (var2 != null) {
                var2.run();
            }
        } else if (++this.f_vG9p65KMxK > 12) {
            this.c("не докупили материалы для «" + this.f_Ecb1E3LP9E + "»");
            this.setState(false);
        } else {
            AutoBp.Kw_case var1 = (AutoBp.Kw_case)this.f_mT1Zdbn0cX.peek();
            this.f_VGuukSaUs4.a(var1.item(), var1.query(), var1.label(), this::kw_import, string -> this.A(var1, (String)string));
        }
    }

    public void kw_volatile() {
        if (this.f_KfzkbM55dg > 0) {
            this.f_KfzkbM55dg--;
        } else if (this.f_VKGT0qpPRb > 0) {
            this.f_VKGT0qpPRb--;
        } else if (!this.kw_super()) {
            ItemStack var1 = MinecraftClient.getInstance().player.getMainHandStack();
            if (var1.getItem() == Items.FLINT_AND_STEEL && this.a(var1) > 1) {
                this.f_3gPUqy5lt0 = MinecraftClient.getInstance().player.getInventory().getSelectedSlot();
                this.f_zYPcG2LSqM = AutoBp.Kw_false.BREAK_RTP;
                this.f_VKGT0qpPRb = 1;
            } else {
                int var2 = this.e();
                if (var2 == -1) {
                    if (this.A(1)) {
                        this.M();
                    } else if (!this.f_3pHMkL1pFb) {
                        this.S();
                    } else {
                        this.f_zYPcG2LSqM = AutoBp.Kw_false.BREAK_WAIT_FLINT;
                        this.f_VKGT0qpPRb = 10;
                    }
                } else if (var2 < 9) {
                    this.C(var2);
                    this.f_3gPUqy5lt0 = var2;
                    this.f_zYPcG2LSqM = AutoBp.Kw_false.BREAK_RTP;
                    this.f_VKGT0qpPRb = 1;
                } else {
                    int var3 = this.kw_static();
                    int var4 = var2;
                    if (true) {
                        int var5 = false ? 0 : 0;
                        Runnable var6 = () -> {
                            if (false) {
                                Bp0048.A(MinecraftClient.getInstance().player.playerScreenHandler, var4, var3, SlotActionType.SWAP);
                            } else {
                                Bp0048.a(var4, var3, SlotActionType.SWAP);
                            }

                            this.C(var3);
                            this.f_3gPUqy5lt0 = var3;
                            this.f_zYPcG2LSqM = AutoBp.Kw_false.BREAK_RTP;
                            this.f_VKGT0qpPRb = 1;
                        };
                        if (var5 <= 0) {
                            var6.run();
                        } else {
                            var6.run();
                            this.f_KfzkbM55dg = var5 + 1;
                        }
                    }
                }
            }
        }
    }

    public void kw_transient() {
        if (!(MinecraftClient.getInstance().currentScreen instanceof InventoryScreen) || MinecraftClient.getInstance().player.currentScreenHandler == null) {
            this.f_Ng00qK1Jr6.clear();
            this.f_zYPcG2LSqM = AutoBp.Kw_false.OPEN_INVENTORY;
            this.f_VKGT0qpPRb = 1;
        } else if (this.f_VKGT0qpPRb > 0) {
            this.f_VKGT0qpPRb--;
        } else if (this.G()) {
            ScreenHandler var1 = MinecraftClient.getInstance().player.currentScreenHandler;
            int var2 = this.A(var1);
            if (var2 != -1) {
                this.a(var2, 1, SlotActionType.THROW);
            } else {
                this.f_zYPcG2LSqM = AutoBp.Kw_false.SETUP_CRAFT;
                this.f_VKGT0qpPRb = 0;
            }
        }
    }

    public boolean j(BlockPos blockPos) {
        if (MinecraftClient.getInstance().world != null && MinecraftClient.getInstance().player != null) {
            BlockPos var2 = this.I(blockPos);
            BlockPos var3 = this.g(var2);
            return !this.d(var2) ? false : this.A(var3);
        } else {
            return false;
        }
    }

    public void kw_strictfp() {
        if (this.f_VKGT0qpPRb > 0) {
            this.f_VKGT0qpPRb--;
        } else if (!this.kw_super()) {
            this.a(false);
            long var1 = System.currentTimeMillis() - this.f_8UJgHuZ133;
            if (this.f_8UJgHuZ133 > 0L && var1 < 16000L) {
                long var3 = (16000L - var1 + 999L) / 1000L;
                if (!this.f_rxRxV4XGYI) {
                    Bp0345.c("§7КД /rtpdefault — ждём §f" + var3 + "§7 сек");
                    this.f_rxRxV4XGYI = true;
                }

                this.f_VKGT0qpPRb = 10;
            } else {
                this.f_rxRxV4XGYI = false;
                this.f_8UJgHuZ133 = System.currentTimeMillis();
                Bp0345.C("/rtpdefault");
                this.V();
                this.f_2ikVNiSQxh = 0;
                this.f_iCqtygGh1A = 0;
                this.f_zYPcG2LSqM = AutoBp.Kw_false.BREAK_WORK;
                this.f_VKGT0qpPRb = 40;
                this.f_Ydk2gchf2K = 0;
            }
        }
    }

    public void J(BlockPos blockPos) {
        this.f_sl6ICVFeJp = blockPos.toImmutable();
        this.f_1XpcXfsUbR = false;
        this.f_ZhqtGMKw0O = 0;
        this.a(blockPos.getX() + 0.5, blockPos.getY() + 0.5, blockPos.getZ() + 0.5);
    }

    public Vec3d a(BlockPos blockPos, boolean bl) {
        Vec3d var3 = MinecraftClient.getInstance().player.getEyePos();
        double var4 = blockPos.getY() + 1.0;
        if (var3.y <= var4) {
            return null;
        }

        if (bl) {
            ThreadLocalRandom var6 = ThreadLocalRandom.current();

            for (int var7 = 0; var7 < 6; var7++) {
                double var8 = blockPos.getX() + 0.15 + var6.nextDouble() * 0.7;
                double var10 = blockPos.getZ() + 0.15 + var6.nextDouble() * 0.7;
                if (this.a(var3, blockPos, var8, var10)) {
                    return new Vec3d(var8, var4, var10);
                }
            }
        }

        double[] var21 = new double[]{0.5, 0.2, 0.8};

        for (double var24 : var21) {
            for (double var15 : var21) {
                double var17 = blockPos.getX() + var24;
                double var19 = blockPos.getZ() + var15;
                if (this.a(var3, blockPos, var17, var19)) {
                    return new Vec3d(var17, var4, var19);
                }
            }
        }

        return null;
    }

    public int kw_abstract() {
        int var1 = -1;
        int var2 = -1;

        for (int var3 = 0; var3 < 36; var3++) {
            ItemStack var4 = MinecraftClient.getInstance().player.getInventory().getStack(var3);
            if (!var4.isEmpty() && var4.getItem() == Items.FLINT_AND_STEEL) {
                int var5 = this.a(var4);
                if (var5 > var2) {
                    var2 = var5;
                    var1 = var3;
                }
            }
        }

        return var1;
    }

    public void a(Runnable runnable) {
        if (this.kw_implements()) {
            runnable.run();
        } else {
            this.f_j6yvyVNTEn = runnable;
            this.C();
        }
    }

    public void kw_interface() {
        Bp0271.a(this.f_jdbtXkAsuF || this.f_kPee0T4ClG, this.f_kPee0T4ClG, this.f_d33JyvZMZg, this.f_R5H6K4MeGm);
        Bp0271.a(this.f_ihhU2e5hwP);
    }

    public void aa() {
        this.a(
            "Щиты",
            this::c,
            new AutoBp.Kw_case(Items.IRON_INGOT, "железный слиток", "железный слиток", AutoBp::kw_extends),
            new AutoBp.Kw_case(Items.OAK_LOG, "дубовое бревно", "дубовые брёвна", this::kw_true)
        );
    }

    @Override
    public void onEnable() {
        super.onEnable();
        Bp0345.f_UVU1jvSocZ = this.f_LaamoPNndA.get();
        this.s();
        if (MinecraftClient.getInstance().player == null) {
            this.setState(false);
        } else {
            if (MinecraftClient.getInstance().currentScreen != null) {
                MinecraftClient.getInstance().player.closeHandledScreen();
            }

            if (this.f_Dtzd7G7eQB.is("Проверить награды")) {
                this.f_lwpCjCHGNv.a(this.f_khMrBQJaQ3.get(), this.f_0CecHcKdfe.get(), this.f_CCV9nz7Y8L.get(),
                        (int) this.f_griefFrom.get().doubleValue(), (int) this.f_griefTo.get().doubleValue(), this::L);
            } else {
                this.N();
                this.f_zYPcG2LSqM = AutoBp.Kw_false.WAITING_BP;
            }
        }
    }

    public boolean F(List list) {
        String var2 = this.A(list);
        return var2.contains("скрафтить") && var2.contains("30000") && var2.contains("что угодно");
    }

    private static final class Kw_case {
        public AutoBp.Kw_case[] f_6YA2eGs1D4;
        public String f_gkq4ZsKK0c;
        public String f_xHDPF9tOv5;
        public Item f_qsqOkqYwNi;
        public BooleanSupplier f_0oY4ebLcQI;

        public AutoBp.Kw_case[] alternatives() {
            return this.f_6YA2eGs1D4;
        }

        public BooleanSupplier satisfied() {
            return this.f_0oY4ebLcQI;
        }

        public String query() {
            return this.f_xHDPF9tOv5;
        }

        public Item item() {
            return this.f_qsqOkqYwNi;
        }

        public String label() {
            return this.f_gkq4ZsKK0c;
        }

        public Kw_case(Item item, String string, String string2, BooleanSupplier booleanSupplier, AutoBp.Kw_case... kw_cases) {
            this.f_qsqOkqYwNi = item;
            this.f_xHDPF9tOv5 = string;
            this.f_gkq4ZsKK0c = string2;
            this.f_0oY4ebLcQI = booleanSupplier;
            this.f_6YA2eGs1D4 = kw_cases;
        }
    }

    private enum Kw_false {
        WAITING_BP,
        OPEN_INVENTORY,
        SETUP_DROP_PLANKS,
        SETUP_CRAFT,
        SETUP_FILL,
        SPAMMING,
        RECHECK_BP,
        BREAK_EQUIP,
        BREAK_RTP,
        BREAK_WORK,
        BREAK_WAIT_FLINT,
        CLEANUP_INV,
        KIT_WAIT,
        REJOIN_HUB,
        REJOIN_JOIN,
        REJOIN_ARRIVE,
        BUY_MATERIALS;

        public static AutoBp.Kw_false[] a() {
            return new AutoBp.Kw_false[]{
                WAITING_BP,
                OPEN_INVENTORY,
                SETUP_DROP_PLANKS,
                SETUP_CRAFT,
                SETUP_FILL,
                SPAMMING,
                RECHECK_BP,
                BREAK_EQUIP,
                BREAK_RTP,
                BREAK_WORK,
                BREAK_WAIT_FLINT,
                CLEANUP_INV,
                KIT_WAIT,
                REJOIN_HUB,
                REJOIN_JOIN,
                REJOIN_ARRIVE,
                BUY_MATERIALS
            };
        }
    }

    private static class Kw_goto {
        public int f_CuHEsYQNl3;
        public int f_U3LiiOpiF3;
        public boolean f_qdg4lA8zmq;
        public int f_aJ4lfYo3ni;
        public int f_e2Lm9QngMZ;
        public int f_DnpoTjAjcv;
        public int f_8o8k9KYd5h;
        public int f_4rOtBDoZqa;
        public int f_Mo12pa4Ept;
        public boolean f_7NeXk4TkdA;
        public int f_S9D9IhRxwl;
        public int f_0TqDUX2ba8;
        public int f_Dec8MJWlrn;
        public int f_m0dNsH65KN;
        public boolean f_KYzGt7hs2c;
        public int f_u7J57acsUQ;
        public int f_KKcNCbPUHx;
        public boolean f_BR7CTBfLrZ;
        public boolean f_4yu8VM7vUU;
        public boolean f_ccySnhif0T;
        public int f_RlzgrbK1AJ;
        public boolean f_naoCSkXsZL;
        public int f_bISROV8P8l;
        public boolean f_UeS7rN4k0R;
        public boolean f_9kUFaCMQyQ;

        public int a() {
            return this.f_0TqDUX2ba8
                + this.f_e2Lm9QngMZ
                + this.f_4rOtBDoZqa
                + this.f_u7J57acsUQ
                + this.f_KKcNCbPUHx
                + this.f_bISROV8P8l
                + this.f_RlzgrbK1AJ
                + this.f_DnpoTjAjcv;
        }

        public Kw_goto() {
        }
    }

    private static class Kw_while_in {
        public int f_2hb5o8T68Q;
        public SlotActionType f_rBSQg3u1qG;
        public int f_U0Iwaxx7h7;

        public Kw_while_in(int i, int j, SlotActionType slotActionType) {
            this.f_U0Iwaxx7h7 = i;
            this.f_2hb5o8T68Q = j;
            this.f_rBSQg3u1qG = slotActionType;
        }
    }
}
