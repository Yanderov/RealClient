package realclient.module.impl.player;

import realclient.event.Event;
import realclient.module.api.Category;
import realclient.module.api.Module;
import realclient.module.impl.player.autobp.*;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.mixin.PlayerListHudAccessor;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.Item.TooltipContext;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.network.packet.s2c.play.CloseScreenS2CPacket;
import net.minecraft.network.packet.s2c.play.GameJoinS2CPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.InventoryS2CPacket;
import net.minecraft.network.packet.s2c.play.OpenScreenS2CPacket;
import net.minecraft.network.packet.s2c.play.OverlayMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRespawnS2CPacket;
import net.minecraft.network.packet.s2c.play.ScreenHandlerSlotUpdateS2CPacket;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.screen.sync.ItemStackHash;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;

@realclient.module.api.IModule(name = "RwJoiner", description = "Auto-joins ReallyWorld grief servers via the compass menu", category = realclient.module.api.Category.MISC, bind = -1)
public class RwJoiner extends Module {
    public static RwJoiner INSTANCE;
    public Bp0350 f_vEd8FRDgTY;
    public Bp0350 f_G3jz8Rsq3d;
    public Bp0350 f_iP0G5Ab7A7;
    public static Pattern f_PcNYKYR7E0 = Pattern.compile("(\\d+)\\s*/\\s*(\\d+)");
    public Bp0350 f_gFDWKjDOai;
    public volatile boolean f_lFy6gIXYrl;
    public int f_qQsKDC8XyM;
    public ModeSetting f_YZxkfEcEur = new ModeSetting("Режим", "ReallyWorld", "ReallyWorld", "Spooky Duel");
    public SliderSetting f_pfiXUkcpK3 = new SliderSetting("Гриферский мир", 1.0, 1.0, 88.0, 1.0).hidden(() -> !this.g());
    public float f_NwGwSzVkmu;
    public boolean f_fwFdVFMfJK;
    public static Pattern f_gaPIRKD1ox = Pattern.compile("(?iu)гриф[\\s#№\\-]*(\\d+)");
    public int f_Xiw1jpqEhS;
    public String f_jz72fdrXaS;
    public ItemStack[] f_hp4jB8XfkG;
    public static long f_LDmCvl1B6C;
    public static long f_5HlRPCCuTb;
    public Text f_XcPfq42Jc4;
    public int f_SiaMA0wi2N;
    public boolean f_mlD8AX9KIx;
    public static Pattern f_oeV0KjBuey = Pattern.compile("(?iu)онлайн\\D*(\\d+)\\s*/\\s*(\\d+)");
    public boolean f_tW1xZMWAVp;
    public static Pattern f_RJxbr7hTZc = Pattern.compile("(?iu)grief[\\s#№\\-]*(\\d+)");
    public static long f_7wsbZfB1Tz;
    public Text f_4NLwInetS5;
    public static long f_jreLvwdqX0;
    public Bp0350 f_UWOj3sWpIz;

    public boolean a() {
        if (MinecraftClient.getInstance().inGameHud == null) {
            return true;
        }

        try {
            PlayerListHudAccessor var1 = (PlayerListHudAccessor)MinecraftClient.getInstance().inGameHud.getPlayerListHud();
            return a(var1.realclient$getHeader()).isBlank() && a(var1.realclient$getFooter()).isBlank();
        } catch (Exception var2) {
            return true;
        }
    }

    public static int a(int i, int j) {
        return Math.max(1, (i - 1) / 32 + 1);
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

    public void a(Event kw_goto) {
        if (this.g() || this.b()) {
            if (kw_goto instanceof BpEvent25) {
                if (this.b()) {
                    this.G();
                }
            } else {
                if (kw_goto instanceof BpEvent8) {
                    this.d();
                }

                if (kw_goto instanceof BpPacketEvent var2 && this.b() && (var2.A() instanceof GameJoinS2CPacket || var2.A() instanceof PlayerRespawnS2CPacket)) {
                    this.G();
                }
            }
        }
    }

    public int a(int i) {
        for (int var2 = 0; var2 < i; var2++) {
            ItemStack var3 = this.f_hp4jB8XfkG[var2];
            if (var3 != null && !var3.isEmpty() && var3.getItem() == Items.NETHERITE_SWORD) {
                String var4 = A(var3).toLowerCase(Locale.ROOT);
                if (var4.contains("дуэл") || var4.contains("duel")) {
                    return var2;
                }
            }
        }

        for (int var5 = 0; var5 < i; var5++) {
            ItemStack var6 = this.f_hp4jB8XfkG[var5];
            if (var6 != null && !var6.isEmpty() && var6.getItem() == Items.NETHERITE_SWORD) {
                return var5;
            }
        }

        return -1;
    }

    public static int b(String string) {
        String var1 = string.replace(' ', ' ').trim();
        Matcher var2 = f_gaPIRKD1ox.matcher(var1);
        if (var2.find()) {
            try {
                return Integer.parseInt(var2.group(1));
            } catch (NumberFormatException var5) {
            }
        }

        var2 = f_RJxbr7hTZc.matcher(var1);
        if (var2.find()) {
            try {
                return Integer.parseInt(var2.group(1));
            } catch (NumberFormatException var4) {
            }
        }

        return -1;
    }

    public void d(boolean bl) {
        this.setState(bl);
    }

    public void a(int i, boolean bl) {
        this.f_mlD8AX9KIx = bl;
        this.f_lFy6gIXYrl = false;
        this.f_YZxkfEcEur.set("ReallyWorld");
        this.f_pfiXUkcpK3.setValue(i);
        if (this.enable) {
            this.setState(false);
        }

        this.setState(true);
    }

    public boolean b() {
        return this.f_YZxkfEcEur.is("Spooky Duel");
    }

    public int B() {
        return this.f_pfiXUkcpK3.get().intValue();
    }


    public boolean B(String string) {
        return this.b() ? d(string) : D(string) || C(string);
    }

    public void c() {
        if (this.enable) {
            this.e();
        }
    }

    public void a(int i, ItemStack itemStack) {
        int var3 = this.f_qQsKDC8XyM;
        Int2ObjectOpenHashMap var4 = new Int2ObjectOpenHashMap();
        ItemStackHash var5 = ItemStackHash.EMPTY;
        if (itemStack != null && !itemStack.isEmpty() && MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().player.networkHandler != null) {
            var5 = ItemStackHash.fromItemStack(itemStack, MinecraftClient.getInstance().player.networkHandler.getComponentHasher());
        }

        MinecraftClient.getInstance().player.networkHandler.sendPacket(new ClickSlotC2SPacket(this.f_Xiw1jpqEhS, var3, (short)i, (byte)0, SlotActionType.PICKUP, var4, var5));
    }

    @Override
    public void onEnable() {
        this.f_Xiw1jpqEhS = -1;
        this.f_qQsKDC8XyM = 1;
        this.f_jz72fdrXaS = "";
        this.f_hp4jB8XfkG = new ItemStack[0];
        this.f_4NLwInetS5 = null;
        this.f_XcPfq42Jc4 = null;
        this.f_NwGwSzVkmu = 0.0F;
        this.f_vEd8FRDgTY.b();
        this.f_UWOj3sWpIz.b();
        this.f_iP0G5Ab7A7.b();
        this.f_G3jz8Rsq3d.b();
        this.f_gFDWKjDOai.b();
        this.f_fwFdVFMfJK = false;
        this.f_SiaMA0wi2N = -1;
        this.f_tW1xZMWAVp = this.b();
        if (this.g() || this.b()) {
            this.C();
        }

        super.onEnable();
    }

    public void a(ItemStack itemStack, String string) {
        if (itemStack != null && !itemStack.isEmpty()) {
            Text var3 = itemStack.getName();
            Text var4 = null;

            try {
                for (Text var7 : itemStack.getTooltip(TooltipContext.DEFAULT, MinecraftClient.getInstance().player, TooltipType.BASIC)) {
                    String var8 = var7.getString();
                    if (var8.contains(string)) {
                        var4 = var7;
                        break;
                    }
                }
            } catch (Exception var9) {
            }

            this.f_4NLwInetS5 = var3;
            this.f_XcPfq42Jc4 = var4;
        }
    }

    public void c(String string) {
        if (string != null
            && (string.contains("сервер переполнен") || string.contains("большой поток игроков"))
            && this.f_Xiw1jpqEhS != -1
            && C(this.f_jz72fdrXaS)) {
            this.f_gFDWKjDOai.b();
        } else if (string == null || !string.contains("перед повторным подключением") && !string.contains("Подождите несколько секунд")) {
            if (string != null
                && (
                    string.contains("Технические работы")
                        || string.contains("К сожалению сервер переполнен")
                        || string.contains("Подождите 20 секунд!")
                        || string.contains("большой поток игроков")
                )) {
                this.f_Xiw1jpqEhS = -1;
                this.f_jz72fdrXaS = "";
                this.f_hp4jB8XfkG = new ItemStack[0];
                if (this.b()) {
                    this.f_tW1xZMWAVp = true;
                    this.f_iP0G5Ab7A7.b();
                    this.f_UWOj3sWpIz.b();
                }

                this.C();
            }
        } else if (this.f_Xiw1jpqEhS != -1 && C(this.f_jz72fdrXaS)) {
            this.f_gFDWKjDOai.b();
        } else {
            this.f_Xiw1jpqEhS = -1;
            this.f_jz72fdrXaS = "";
            this.f_hp4jB8XfkG = new ItemStack[0];
            this.f_iP0G5Ab7A7.b();
        }
    }

    public int A(int i) {
        int var2 = -1;
        int var3 = -1;
        int var4 = -1;

        for (int var5 = 0; var5 < i; var5++) {
            ItemStack var6 = this.f_hp4jB8XfkG[var5];
            if (var6 != null && !var6.isEmpty()) {
                String var7 = A(var6).toLowerCase(Locale.ROOT);
                if (!var7.contains("мега") && !var7.contains("mega")) {
                    boolean var8 = var7.contains("1.21") || var7.contains("гриф") || var7.contains("выживан");
                    if (var6.getItem() == Items.CRAFTING_TABLE) {
                        if (var8) {
                            return var5;
                        }

                        if (var2 == -1) {
                            var2 = var5;
                        }
                    } else if (var6.getItem() == Items.TNT) {
                        if (var8) {
                            return var5;
                        }

                        if (var3 == -1) {
                            var3 = var5;
                        }
                    } else if (var8 && var4 == -1) {
                        var4 = var5;
                    }
                }
            }
        }

        if (var2 != -1) {
            return var2;
        } else {
            return var3 != -1 ? var3 : var4;
        }
    }

    public static boolean a(String string, int i) {
        int var2 = b(string);
        if (var2 == i) {
            return true;
        }

        String var3 = string.replace(' ', ' ').trim();
        return var3.contains("ГРИФ #" + i + " (1.21+)") || var3.contains("ГРИФ #" + i + " (1.21.4+)") || var3.contains("ГРИФ #" + i + " (1.21.11+)");
    }

    public void C() {
        MinecraftClient var1 = MinecraftClient.getInstance();
        if (var1.player != null && var1.player.networkHandler != null && var1.interactionManager != null && var1.world != null) {
            int var3 = var1.player.getInventory().getSelectedSlot();

            int var4 = -1;
            if (var1.player.getInventory().getStack(var3).getItem() == Items.COMPASS) {
                var4 = var3;
            } else {
                for (int var5 = 0; var5 < 9; var5++) {
                    if (var1.player.getInventory().getStack(var5).getItem() == Items.COMPASS) {
                        var4 = var5;
                        break;
                    }
                }
            }

            if (var4 != -1) {
                if (var4 != var3) {
                    var1.player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(var4));
                }

                var1.interactionManager.interactItem(var1.player, Hand.MAIN_HAND);
                if (var4 != var3) {
                    var1.player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(var3));
                }
            } else {
                int var7 = -1;

                for (int var6 = 9; var6 < 36; var6++) {
                    if (var1.player.getInventory().getStack(var6).getItem() == Items.COMPASS) {
                        var7 = var6;
                        break;
                    }
                }

                if (var7 != -1) {
                    int var8 = var1.player.playerScreenHandler.syncId;
                    var1.interactionManager.clickSlot(var8, var7, var3, SlotActionType.SWAP, var1.player);
                    var1.interactionManager.interactItem(var1.player, Hand.MAIN_HAND);
                    var1.interactionManager.clickSlot(var8, var7, var3, SlotActionType.SWAP, var1.player);
                }
            }
        }
    }

    public static boolean a(ItemStack itemStack) {
        try {
            for (Text var2 : itemStack.getTooltip(TooltipContext.DEFAULT, MinecraftClient.getInstance().player, TooltipType.BASIC)) {
                String var3 = Formatting.strip(var2.getString());
                if (var3 != null && var3.toLowerCase(Locale.ROOT).contains("переполнен")) {
                    return true;
                }

                if (var3 != null) {
                    Matcher var4 = f_oeV0KjBuey.matcher(var3);
                    if (var4.find() && Integer.parseInt(var4.group(1)) >= Integer.parseInt(var4.group(2))) {
                        return true;
                    }
                }
            }
        } catch (Exception var5) {
        }

        return false;
    }

    public void d() {
        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().player.networkHandler != null) {
            if (this.b()) {
                if (!this.a() && !this.f()) {
                    if (this.f_G3jz8Rsq3d.A(500L)) {
                        this.toggle();
                        return;
                    }
                } else {
                    this.f_G3jz8Rsq3d.b();
                }
            } else if (Bp0092.a(Items.COMPASS, false) != -1) {
                this.f_UWOj3sWpIz.b();
            } else if (this.f_UWOj3sWpIz.A(3000L)) {
                this.toggle();
                return;
            }

            if (this.b() && this.f_Xiw1jpqEhS != -1) {
                this.f_tW1xZMWAVp = false;
            }

            this.h();
            if (this.f_Xiw1jpqEhS != -1 && this.f_gFDWKjDOai.A(3000L)) {
                MinecraftClient.getInstance().player.networkHandler.sendPacket(new CloseHandledScreenC2SPacket(this.f_Xiw1jpqEhS));
                this.f_Xiw1jpqEhS = -1;
                this.f_jz72fdrXaS = "";
                this.f_hp4jB8XfkG = new ItemStack[0];
                this.f_fwFdVFMfJK = false;
                this.f_iP0G5Ab7A7.b();
                this.f_gFDWKjDOai.b();
                this.C();
            } else {
                if (this.f_Xiw1jpqEhS == -1) {
                    if (this.b()) {
                        if (MinecraftClient.getInstance().currentScreen == null && (this.f_tW1xZMWAVp || MinecraftClient.getInstance().player.age < 40) && this.f_iP0G5Ab7A7.A(400L)) {
                            this.C();
                            this.f_iP0G5Ab7A7.b();
                        }
                    } else if (MinecraftClient.getInstance().currentScreen == null && (MinecraftClient.getInstance().player.age < 3 || this.f_iP0G5Ab7A7.A(600L))) {
                        this.C();
                        this.f_iP0G5Ab7A7.b();
                    }
                } else {
                    this.e();
                }
            }
        }
    }

    public void D() {
        if (this.enable) {
            this.e();
        }
    }

    public static String A(ItemStack itemStack) {
        String var1 = itemStack.getName().getString();
        String var2 = Formatting.strip(var1);
        return var2 == null ? var1 : var2;
    }

    public void b(int i) {
        this.a(i, false);
    }

    public boolean a(Packet packet) {
        if (this.enable && (this.g() || this.b())) {
            if (packet instanceof OpenScreenS2CPacket var2) {
                String var7 = Formatting.strip(var2.getName().getString());
                if (var7 != null && this.B(var7)) {
                    this.f_Xiw1jpqEhS = var2.getSyncId();
                    this.f_jz72fdrXaS = var7;
                    this.f_iP0G5Ab7A7.b();
                    this.f_gFDWKjDOai.b();
                    this.f_fwFdVFMfJK = false;
                    this.f_SiaMA0wi2N = -1;
                    this.f_hp4jB8XfkG = new ItemStack[0];
                    return true;
                }
            } else if (packet instanceof InventoryS2CPacket var3) {
                if (var3.syncId() == this.f_Xiw1jpqEhS) {
                    List var8 = var3.contents();
                    this.f_hp4jB8XfkG = (ItemStack[])var8.toArray(new ItemStack[0]);
                    this.f_qQsKDC8XyM = var3.revision();
                    this.f_gFDWKjDOai.b();
                    MinecraftClient.getInstance().execute(this::D);
                    return true;
                }
            } else if (packet instanceof ScreenHandlerSlotUpdateS2CPacket var4) {
                if (var4.getSyncId() == this.f_Xiw1jpqEhS) {
                    if (var4.getSlot() >= 0 && var4.getSlot() < this.f_hp4jB8XfkG.length) {
                        this.f_hp4jB8XfkG[var4.getSlot()] = var4.getStack().copy();
                    }

                    this.f_qQsKDC8XyM = var4.getRevision();
                    this.f_gFDWKjDOai.b();
                    MinecraftClient.getInstance().execute(this::c);
                    return true;
                }
            } else if (packet instanceof CloseScreenS2CPacket) {
                this.f_fwFdVFMfJK = false;
                this.f_iP0G5Ab7A7.b();
                this.f_Xiw1jpqEhS = -1;
                this.f_jz72fdrXaS = "";
                this.f_hp4jB8XfkG = new ItemStack[0];
            } else if (packet instanceof GameMessageS2CPacket var5) {
                String var9 = Formatting.strip(var5.content().getString());
                MinecraftClient.getInstance().execute(() -> {
                    if (this.enable) {
                        this.c(var9);
                    }
                });
            } else if (packet instanceof OverlayMessageS2CPacket var6) {
                String var10 = Formatting.strip(var6.text().getString());
                MinecraftClient.getInstance().execute(() -> {
                    if (this.enable) {
                        this.c(var10);
                    }
                });
            }

            return false;
        } else {
            return false;
        }
    }

    public void e() {
        if (this.f_Xiw1jpqEhS != -1 && MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().player.networkHandler != null) {
            try {
                if (this.f_hp4jB8XfkG == null || this.f_hp4jB8XfkG.length == 0) {
                    return;
                }

                int var1 = this.E();
                String var2 = this.f_jz72fdrXaS;
                if (this.b()) {
                    if (d(var2) && this.f_vEd8FRDgTY.A(1L) && var1 > 0) {
                        int var15 = this.a(var1);
                        if (var15 >= 0) {
                            ItemStack var19 = this.f_hp4jB8XfkG[var15];
                            this.a(var15, var19 != null && !var19.isEmpty() ? var19 : ItemStack.EMPTY);
                            this.a(var19, "Онлайн режима");
                            this.f_vEd8FRDgTY.b();
                        }
                    }

                    return;
                }

                for (int var3 = 0; var3 < var1; var3++) {
                    ItemStack var4 = this.f_hp4jB8XfkG[var3];
                    if (var4 != null && !var4.isEmpty() && var4.getItem() == Items.COMPASS) {
                        String var5 = A(var4);
                        if (var5.contains("Телепорты")) {
                            this.toggle();
                            return;
                        }
                    }
                }

                if (D(var2)) {
                    if ((!this.f_fwFdVFMfJK || this.f_vEd8FRDgTY.A(700L)) && var1 > 0) {
                        int var14 = this.A(var1);
                        if (var14 >= 0) {
                            ItemStack var18 = this.f_hp4jB8XfkG[var14];
                            this.a(var14, var18 != null && !var18.isEmpty() ? var18 : ItemStack.EMPTY);
                            this.f_vEd8FRDgTY.b();
                            this.f_fwFdVFMfJK = true;
                        }
                    }

                    return;
                }

                if (C(var2)) {
                    int var13 = this.B();

                    for (int var16 = 0; var16 < var1; var16++) {
                        ItemStack var20 = this.f_hp4jB8XfkG[var16];
                        if (var20 != null && !var20.isEmpty() && a(A(var20), var13)) {
                            if (this.f_mlD8AX9KIx && a(var20)) {
                                this.f_lFy6gIXYrl = true;
                                MinecraftClient.getInstance().player.networkHandler.sendPacket(new CloseHandledScreenC2SPacket(this.f_Xiw1jpqEhS));
                                this.f_Xiw1jpqEhS = -1;
                                this.toggle();
                                return;
                            }

                            if (!this.f_fwFdVFMfJK || this.f_vEd8FRDgTY.A(50L)) {
                                this.a(var16, var20);
                                this.a(var20, "Онлайн");
                                this.f_vEd8FRDgTY.b();
                                this.f_fwFdVFMfJK = true;
                            }

                            return;
                        }
                    }

                    int var17 = this.A(var2, var1);
                    int var21 = a(var13, var1);
                    if (var17 != var21 && (var17 != this.f_SiaMA0wi2N || this.f_vEd8FRDgTY.A(700L))) {
                        this.f_SiaMA0wi2N = var17;

                        for (int var6 = 0; var6 < var1; var6++) {
                            ItemStack var7 = this.f_hp4jB8XfkG[var6];
                            if (var7 != null && !var7.isEmpty()) {
                                String var8 = A(var7);
                                String var9 = var8.toLowerCase(Locale.ROOT);
                                boolean var10 = (
                                        var9.contains("следующая страница")
                                            || var9.contains("следующая")
                                            || var9.contains("вперед")
                                            || var9.contains("далее")
                                            || var9.contains("next")
                                            || var8.contains("→")
                                            || var8.contains(">>")
                                    )
                                    && var21 > var17;
                                boolean var11 = (
                                        var9.contains("предыдущая страница")
                                            || var9.contains("предыдущая")
                                            || var9.contains("назад")
                                            || var9.contains("prev")
                                            || var8.contains("←")
                                            || var8.contains("<<")
                                    )
                                    && var21 < var17;
                                if (var10 || var11) {
                                    this.a(var6, var7);
                                    this.f_vEd8FRDgTY.b();
                                    return;
                                }
                            }
                        }

                        if (var1 >= 9 && var1 % 9 == 0) {
                            int var22 = -1;
                            if (var21 > var17) {
                                var22 = var1 - 1;
                            } else if (var21 < var17) {
                                var22 = var1 - 9;
                            }

                            if (var22 >= 0 && var22 < var1) {
                                ItemStack var23 = this.f_hp4jB8XfkG[var22];
                                if (var23 != null && !var23.isEmpty()) {
                                    this.a(var22, var23);
                                    this.f_vEd8FRDgTY.b();
                                    return;
                                }
                            }
                        }
                    }
                }
            } catch (Exception var12) {
            }
        }
    }

    public static boolean C(String string) {
        String var1 = string.toLowerCase(Locale.ROOT);
        return var1.contains("выбор мира грифа") || var1.contains("grief") && var1.contains("мир") || var1.contains("гриферск");
    }

    public RwJoiner() {
        INSTANCE = this;
        this.f_vEd8FRDgTY = new Bp0350();
        this.f_UWOj3sWpIz = new Bp0350();
        this.f_iP0G5Ab7A7 = new Bp0350();
        this.f_G3jz8Rsq3d = new Bp0350();
        this.f_gFDWKjDOai = new Bp0350();
        this.f_SiaMA0wi2N = -1;
        this.f_Xiw1jpqEhS = -1;
        this.f_qQsKDC8XyM = 1;
        this.f_jz72fdrXaS = "";
        this.f_hp4jB8XfkG = new ItemStack[0];
        this.f_4NLwInetS5 = null;
        this.f_XcPfq42Jc4 = null;
        this.f_NwGwSzVkmu = 0.0F;
        addSettings(this.f_YZxkfEcEur, this.f_pfiXUkcpK3);
    }

    public static boolean d(String string) {
        String var1 = string.toLowerCase(Locale.ROOT);
        return var1.contains("выберите режим") || var1.contains("выберіть режим") || var1.contains("select mode");
    }

    public int E() {
        int var1 = this.f_hp4jB8XfkG.length;
        if (var1 > 54 && var1 % 9 == 0) {
            int var2 = var1 - 36;
            if (var2 >= 9 && var2 <= 54 && var2 % 9 == 0) {
                return var2;
            }
        }

        return var1;
    }

    public boolean f() {
        if (MinecraftClient.getInstance().inGameHud == null) {
            return false;
        }

        try {
            PlayerListHudAccessor var1 = (PlayerListHudAccessor)MinecraftClient.getInstance().inGameHud.getPlayerListHud();
            String var2 = a(var1.realclient$getHeader()) + "\n" + a(var1.realclient$getFooter());
            return var2.contains("Режим: Хаб") || var2.contains("Режим:Хаб");
        } catch (Exception var3) {
            return false;
        }
    }

    public int A(String string, int i) {
        Matcher var3 = f_PcNYKYR7E0.matcher(string);
        if (var3.find()) {
            try {
                return Integer.parseInt(var3.group(1));
            } catch (NumberFormatException var7) {
            }
        }

        if (string.contains("2/3") || string.contains("2/2") || string.contains("2 из") || string.contains("стр. 2") || string.contains("страница 2")) {
            return 2;
        }

        if (!string.contains("3/3") && !string.contains("3 из") && !string.contains("стр. 3") && !string.contains("страница 3")) {
            if (!string.contains("1/3") && !string.contains("1/2") && !string.contains("1 из") && !string.contains("стр. 1") && !string.contains("страница 1")) {
                for (int var4 = 0; var4 < i; var4++) {
                    ItemStack var5 = this.f_hp4jB8XfkG[var4];
                    if (var5 != null && !var5.isEmpty()) {
                        int var6 = b(A(var5));
                        if (var6 > 0) {
                            return Math.max(1, (var6 - 1) / 32 + 1);
                        }
                    }
                }

                return 1;
            } else {
                return 1;
            }
        } else {
            return 3;
        }
    }

    public static boolean D(String string) {
        String var1 = string.toLowerCase(Locale.ROOT);
        return var1.contains("выбор сервера") || var1.contains("select server");
    }

    public static String a(Text text) {
        if (text == null) {
            return "";
        } else {
            String var1 = text.getString();
            if (var1 != null && !var1.isEmpty()) {
                String var2 = Formatting.strip(var1);
                return var2 == null ? var1 : var2;
            } else {
                return "";
            }
        }
    }


    @Override
    public void onDisable() {
        if (this.f_Xiw1jpqEhS != -1 && MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().player.networkHandler != null) {
            MinecraftClient.getInstance().player.networkHandler.sendPacket(new CloseHandledScreenC2SPacket(this.f_Xiw1jpqEhS));
        }

        this.f_Xiw1jpqEhS = -1;
        this.f_hp4jB8XfkG = new ItemStack[0];
        this.f_4NLwInetS5 = null;
        this.f_XcPfq42Jc4 = null;
        super.onDisable();
    }

    public boolean g() {
        return this.f_YZxkfEcEur.is("ReallyWorld");
    }

    public void G() {
        this.f_Xiw1jpqEhS = -1;
        this.f_qQsKDC8XyM = 1;
        this.f_jz72fdrXaS = "";
        this.f_hp4jB8XfkG = new ItemStack[0];
        this.f_tW1xZMWAVp = true;
        this.f_iP0G5Ab7A7.b();
        this.f_UWOj3sWpIz.b();
        this.f_G3jz8Rsq3d.b();
    }

    public void h() {
        MinecraftClient var1 = MinecraftClient.getInstance();
        if (var1.currentScreen instanceof HandledScreen var2 && var1.player != null) {
            String var5 = Formatting.strip(var2.getTitle().getString());
            if (var5 != null && this.B(var5)) {
                ScreenHandler var4 = var2.getScreenHandler();
                this.f_Xiw1jpqEhS = var4.syncId;
                this.f_jz72fdrXaS = var5;
                this.f_qQsKDC8XyM = var4.getRevision();
                this.f_hp4jB8XfkG = var4.getStacks().stream().map(ItemStack::copy).toArray(ItemStack[]::new);
                this.f_fwFdVFMfJK = false;
                this.f_gFDWKjDOai.b();
                var1.setScreen(null);
                var1.player.currentScreenHandler = var1.player.playerScreenHandler;
            }
        }
    }
}
