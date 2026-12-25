package realclient.module.impl.player;

import net.minecraft.client.MinecraftClient;
import realclient.event.Event;
import realclient.module.api.Category;
import realclient.module.api.Module;
import realclient.module.impl.player.autobp.*;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.StringSetting;

import com.mojang.authlib.GameProfile;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;

@realclient.module.api.IModule(name = "AutoDuel", description = "Automatically accepts duels and plays for money", category = realclient.module.api.Category.MISC, bind = -1)
public class AutoDuel extends Module {
    public Pattern f_zZObfTTKiA = Pattern.compile("^\\w{3,16}$");
    public double f_Bj4aY2dfW0;
    public boolean f_VVdrF8OZQ8;
    public double f_6TwVDm7wOk;
    public Bp0455 f_Dq1WJp6zAV;
    public Bp0455 f_fQb6sGQKZY;
    public Bp0455 f_8CAIv6fjgS;
    public double f_2w22Zj8oUN;
    public BigDecimal f_LpdhzLrFcR;
    public String f_pBZabziNUX;
    public Set f_dMsiJs7e20;
    public BooleanSetting f_nmjG8IcM3I;
    public Bp0455 f_I5OfP0XcdL;
    public ModeSetting f_eDLP3y4bLF = new ModeSetting("Mode", "Balls", "Balls", "Shield", "Thorns", "Netherite", "Totems", "Bow", "Classic", "Cheat Paradise", "No Debuff");
    public String f_p6w7rwyGbC;
    public int f_HxdeU2Wnb1;
    public Bp0455 f_zQYn5R8dCp;
    public StringSetting f_fgyz8855z0;
    public static Pattern f_njMNBcRxFQ = Pattern.compile(
        "^Баланс\\h*»\\h*Баланс\\h+([A-Za-z0-9_]{3,16})\\h*:\\h*([0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\\.([0-9]{1,2}))?\\h*[\\p{Sc}\\p{So}\\p{Co}]*\\h*$", 66
    );
    public BooleanSetting f_m5u402FZSu = new BooleanSetting("Play For Money", false);

    @Override
    public void onEnable() {
        super.onEnable();
        this.f_zQYn5R8dCp.b();
        this.f_fQb6sGQKZY.b();
        this.f_I5OfP0XcdL.b();
        this.f_8CAIv6fjgS.b();
        this.f_dMsiJs7e20.clear();
        this.d();
        this.f_pBZabziNUX = null;
        this.f_VVdrF8OZQ8 = false;
        this.f_HxdeU2Wnb1 = -1;
        if (MinecraftClient.getInstance().player != null) {
            this.f_6TwVDm7wOk = MinecraftClient.getInstance().player.getX();
            this.f_2w22Zj8oUN = MinecraftClient.getInstance().player.getY();
            this.f_Bj4aY2dfW0 = MinecraftClient.getInstance().player.getZ();
        }
    }

    public void A(String string, String string2) {
        MinecraftClient.getInstance().player.networkHandler.sendChatCommand("duel " + string + (string2 == null ? "" : " " + string2));
        this.f_pBZabziNUX = string;
        this.f_dMsiJs7e20.add(string);
        this.f_VVdrF8OZQ8 = true;
        this.f_zQYn5R8dCp.b();
        this.f_8CAIv6fjgS.b();
    }

    public void a() {
        if (this.f_p6w7rwyGbC != null) {
            this.d();
        } else if (this.f_pBZabziNUX != null) {
            this.f_dMsiJs7e20.remove(this.f_pBZabziNUX);
        }

        this.f_VVdrF8OZQ8 = false;
        this.f_I5OfP0XcdL.b();
        this.f_zQYn5R8dCp.b();
        if (MinecraftClient.getInstance().currentScreen != null && MinecraftClient.getInstance().player != null) {
            MinecraftClient.getInstance().player.closeHandledScreen();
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

    public void a(Event kw_goto) {
        if (kw_goto instanceof BpEvent25) {
            this.d();
            this.f_dMsiJs7e20.clear();
        }

        if (kw_goto instanceof BpEvent8) {
            this.c();
        }

        if (kw_goto instanceof BpPacketEvent var2) {
            this.a(var2);
        }
    }

    public void a(BpPacketEvent kw_goto) {
        if (kw_goto.a() && kw_goto.A() instanceof GameMessageS2CPacket var3) {
            String var4 = var3.content().getString();
            String var5 = var4.replaceAll("§.", "").strip();
            Matcher var6 = f_njMNBcRxFQ.matcher(var5);
            if (var6.matches() && !var3.overlay()) {
                String var10 = var6.group(1);
                String var8 = var6.group(2).replace(",", "");
                BigDecimal var9 = new BigDecimal(var8 + (var6.group(3) == null ? "" : "." + var6.group(3)));
                MinecraftClient.getInstance().execute(() -> {
                    if (this.enable && var10.equalsIgnoreCase(this.f_p6w7rwyGbC) && !this.f_Dq1WJp6zAV.a(3000L)) {
                        this.f_LpdhzLrFcR = var9;
                    }
                });
                return;
            }

            String var7 = var5.toLowerCase();
            if (var7.contains("не спамь") || var7.contains("не флуди") || var7.contains("подождите")) {
                MinecraftClient.getInstance().execute(this::a);
                return;
            }

            if (var7.contains("запрос на дуэль успешно отправлен")
                || var7.contains("вы уже отправили запрос")
                || var7.contains("уже на дуэли")
                || var7.contains("этот игрок не найден")
                || var7.contains("невозможно вызвать на поединок")
                || var7.contains("не принимает запросы")) {
                this.f_VVdrF8OZQ8 = false;
            }

            if (var7.contains("начало") && var7.contains("через") && var7.contains("секунд")
                || var7.contains("начался матч против")
                || var7.contains("во время поединка запрещено")
                || var7.contains("недостаточно денег")
                || var7.contains("недоступны в pvp")) {
                MinecraftClient.getInstance().execute(this::C);
                return;
            }
        }
    }

    public List b() {
        return MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().player.networkHandler != null
            ? MinecraftClient.getInstance()
                .player
                .networkHandler
                .getPlayerList()
                .stream()
                .map(PlayerListEntry::getProfile)
                .<String>map(GameProfile::name)
                .filter(this::a)
                .collect(Collectors.toList())
            : Collections.emptyList();
    }


    public AutoDuel() {
        this.f_nmjG8IcM3I = new BooleanSetting("Check Player Balance", false).hidden(() -> !this.f_m5u402FZSu.get());
        this.f_Dq1WJp6zAV = Bp0455.A();
        this.f_fgyz8855z0 = new StringSetting("Coins", "10000", 64).hidden(() -> !(this.f_m5u402FZSu.get()));
        this.f_zQYn5R8dCp = Bp0455.A();
        this.f_fQb6sGQKZY = Bp0455.A();
        this.f_I5OfP0XcdL = Bp0455.A();
        this.f_8CAIv6fjgS = Bp0455.A();
        this.f_dMsiJs7e20 = ConcurrentHashMap.newKeySet();
        this.f_HxdeU2Wnb1 = -1;
        addSettings(this.f_eDLP3y4bLF, this.f_m5u402FZSu, this.f_fgyz8855z0, this.f_nmjG8IcM3I);
    }

    public void c() {
        if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().world != null) {
            boolean var1 = this.f_m5u402FZSu.get() && this.f_nmjG8IcM3I.get();
            if (!var1) {
                this.d();
            }

            double var2 = MinecraftClient.getInstance().player.getX();
            double var4 = MinecraftClient.getInstance().player.getY();
            double var6 = MinecraftClient.getInstance().player.getZ();
            double var8 = (this.f_6TwVDm7wOk - var2) * (this.f_6TwVDm7wOk - var2)
                + (this.f_2w22Zj8oUN - var4) * (this.f_2w22Zj8oUN - var4)
                + (this.f_Bj4aY2dfW0 - var6) * (this.f_Bj4aY2dfW0 - var6);
            if (var8 > 2500.0) {
                this.toggle();
            } else {
                this.f_6TwVDm7wOk = var2;
                this.f_2w22Zj8oUN = var4;
                this.f_Bj4aY2dfW0 = var6;
                if (MinecraftClient.getInstance().currentScreen != null && MinecraftClient.getInstance().player.currentScreenHandler instanceof ScreenHandler var14) {
                    String var17 = MinecraftClient.getInstance().currentScreen.getTitle().getString();
                    if (var17.contains("Выбор набора")) {
                        this.f_VVdrF8OZQ8 = false;
                        if (var14.syncId != this.f_HxdeU2Wnb1) {
                            int var20 = this.D();
                            if (var20 >= 0) {
                                MinecraftClient.getInstance().interactionManager.clickSlot(var14.syncId, var20, 0, SlotActionType.PICKUP, MinecraftClient.getInstance().player);
                                this.f_HxdeU2Wnb1 = var14.syncId;
                                this.f_8CAIv6fjgS.b();
                            }
                        }
                    } else if (var17.contains("Настройка поединка")) {
                        this.f_VVdrF8OZQ8 = false;
                        if (var14.syncId != this.f_HxdeU2Wnb1) {
                            MinecraftClient.getInstance().interactionManager.clickSlot(var14.syncId, 0, 0, SlotActionType.PICKUP, MinecraftClient.getInstance().player);
                            this.f_HxdeU2Wnb1 = var14.syncId;
                            this.f_8CAIv6fjgS.b();
                        }

                        if (this.f_8CAIv6fjgS.a(300L)) {
                            MinecraftClient.getInstance().player.closeHandledScreen();
                        }
                    }
                } else {
                    this.f_HxdeU2Wnb1 = -1;
                    if (this.f_VVdrF8OZQ8 && this.f_zQYn5R8dCp.a(450L)) {
                        this.f_VVdrF8OZQ8 = false;
                    }

                    if (!this.f_VVdrF8OZQ8 && this.f_I5OfP0XcdL.a(750L) && this.f_zQYn5R8dCp.a(600L)) {
                        String var10 = null;
                        if (this.f_m5u402FZSu.get()) {
                            String var15 = this.f_fgyz8855z0.get();
                            String var12 = var15 == null ? "" : var15.strip();
                            if (!var12.matches("0*[1-9][0-9]*")) {
                                this.d();
                                return;
                            }

                            var10 = var12.replaceFirst("^0+", "");
                        }

                        List var16 = this.b();
                        if (var1 && this.f_p6w7rwyGbC != null) {
                            String var19 = this.f_p6w7rwyGbC;
                            if (this.f_LpdhzLrFcR != null) {
                                boolean var21 = this.f_LpdhzLrFcR.compareTo(new BigDecimal(var10)) >= 0;
                                this.d();
                                if (var21 && var16.contains(var19)) {
                                    this.A(var19, var10);
                                }
                            } else if (this.f_Dq1WJp6zAV.a(3000L) || !var16.contains(var19)) {
                                this.d();
                            }
                        } else if (!var16.isEmpty()) {
                            if (!var1 && this.f_fQb6sGQKZY.a(600L * Math.max(1, var16.size()))) {
                                this.f_dMsiJs7e20.clear();
                                this.f_fQb6sGQKZY.b();
                            }

                            String var18 = MinecraftClient.getInstance().player.getGameProfile().name();
                            String var13 = (String)var16.stream()
                                .filter(_p1 -> { java.lang.String string2 = (java.lang.String) _p1; return !string2.equalsIgnoreCase(var18) && !this.f_dMsiJs7e20.contains(string2); })
                                .findFirst()
                                .orElse(null);
                            if (var13 == null) {
                                this.f_dMsiJs7e20.clear();
                            } else if (var1) {
                                this.f_p6w7rwyGbC = var13;
                                this.f_LpdhzLrFcR = null;
                                this.f_dMsiJs7e20.add(var13);
                                this.f_Dq1WJp6zAV.b();
                                this.f_zQYn5R8dCp.b();
                                MinecraftClient.getInstance().player.networkHandler.sendChatCommand("bal " + var13);
                            } else {
                                this.A(var13, var10);
                            }
                        }
                    }
                }
            }
        }
    }

    public boolean a(String string) {
        return this.f_zZObfTTKiA.matcher(string).matches();
    }

    public void C() {
        if (this.enable) {
            this.toggle();
        }
    }

    public void d() {
        this.f_p6w7rwyGbC = null;
        this.f_LpdhzLrFcR = null;
    }

    public int D() {
        if (this.f_eDLP3y4bLF.is("Shield")) {
            return 0;
        } else if (this.f_eDLP3y4bLF.is("Thorns") || this.f_eDLP3y4bLF.is("Шипы 3")) {
            return 1;
        } else if (this.f_eDLP3y4bLF.is("Bow")) {
            return 2;
        } else if (this.f_eDLP3y4bLF.is("Totems")) {
            return 3;
        } else if (this.f_eDLP3y4bLF.is("No Debuff")) {
            return 4;
        } else if (this.f_eDLP3y4bLF.is("Balls")) {
            return 5;
        } else if (this.f_eDLP3y4bLF.is("Classic")) {
            return 6;
        } else if (this.f_eDLP3y4bLF.is("Cheat Paradise")) {
            return 7;
        } else {
            return !this.f_eDLP3y4bLF.is("Netherite") && !this.f_eDLP3y4bLF.is("Незерка") ? 5 : 8;
        }
    }
}
