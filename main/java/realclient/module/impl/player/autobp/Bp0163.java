package realclient.module.impl.player.autobp;

import net.minecraft.client.MinecraftClient;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

public class Bp0163 {
    public static long f_7iXTEN3Y3f;
    public static long f_DuD2fFYwe8;
    public static Pattern f_OLECcyQms8 = Pattern.compile("([\\d][\\d\\s,  ]*)");
    public static long f_iLR4wrVffJ = -1L;
    public static Pattern f_jrY0nsPcoo = Pattern.compile("баланс\\s*[:\\-–—]?\\s*([\\d\\s,  ]+)", 66);
    public static long f_zpWzdauEpt;


    public static boolean a() {
        if (MinecraftClient.getInstance().player == null) {
            return false;
        }

        for (int var0 = 0; var0 < 36; var0++) {
            ItemStack var1 = MinecraftClient.getInstance().player.getInventory().getStack(var0);
            if (!var1.isEmpty() && var1.getItem() == Items.COAL) {
                return true;
            }
        }

        ItemStack var2 = MinecraftClient.getInstance().player.getOffHandStack();
        return !var2.isEmpty() && var2.getItem() == Items.COAL;
    }

    public static long a(String string) {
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

    public static long A() {
        long var0 = C();
        A(var0);
        if (var0 < 0L) {
            return f_zpWzdauEpt > 0L ? f_zpWzdauEpt : -1L;
        } else {
            return var0 + f_zpWzdauEpt;
        }
    }

    public static boolean a(ItemStack itemStack) {
        if (itemStack.isEmpty()) {
            return false;
        }

        Item var1 = itemStack.getItem();
        if (var1 == Items.COAL) {
            return true;
        }

        if (var1 != Items.COAL_ORE && var1 != Items.COAL_BLOCK && var1 != Items.CHARCOAL) {
            Identifier var2 = Registries.ITEM.getId(var1);
            if (var2 != null) {
                String var3 = var2.getPath();
                if ("coal".equals(var3)) {
                    return true;
                }

                if (var3.contains("coal_ore") || var3.contains("deepslate_coal")) {
                    return false;
                }
            }

            String var4 = A(itemStack).toLowerCase();
            if (var4.contains("minecraft:coal_ore") || var4.contains("coal_ore")) {
                return false;
            } else if (var4.contains("руда") || var4.contains("угольная") || var4.contains("ore")) {
                return false;
            } else {
                return !var4.contains("древесн") && !var4.contains("блок")
                    ? var4.contains("minecraft:coal") || var4.contains("уголь") && var4.contains("цена продажи")
                    : false;
            }
        } else {
            return false;
        }
    }

    public static void a(long l) {
        if (l > 0L) {
            long var2 = C();
            if (var2 >= 0L && f_iLR4wrVffJ >= 0L && var2 - f_iLR4wrVffJ >= l) {
                f_iLR4wrVffJ = var2;
            } else {
                A(var2);
                f_zpWzdauEpt += l;
                f_7iXTEN3Y3f = System.currentTimeMillis();
            }
        }
    }

    public static int b() {
        if (MinecraftClient.getInstance().player != null
            && MinecraftClient.getInstance().player.currentScreenHandler != null
            && !(MinecraftClient.getInstance().currentScreen instanceof InventoryScreen)) {
            ScreenHandler var0 = MinecraftClient.getInstance().player.currentScreenHandler;
            int var1 = Math.max(0, var0.slots.size() - 36);

            for (int var2 = 0; var2 < var1; var2++) {
                ItemStack var3 = var0.getSlot(var2).getStack();
                if (!var3.isEmpty() && var3.getItem() == Items.COAL) {
                    return var2;
                }
            }

            for (int var4 = 0; var4 < var1; var4++) {
                ItemStack var5 = var0.getSlot(var4).getStack();
                if (!var5.isEmpty() && a(var5)) {
                    return var4;
                }
            }

            return -1;
        } else {
            return -1;
        }
    }

    public static long A(String string) {
        if (string != null && !string.isEmpty()) {
            Matcher var1 = f_OLECcyQms8.matcher(string);
            return !var1.find() ? -1L : a(var1.group(1));
        } else {
            return -1L;
        }
    }

    public static void A(long l) {
        if (l >= 0L) {
            if (f_iLR4wrVffJ >= 0L && l > f_iLR4wrVffJ) {
                f_zpWzdauEpt = Math.max(0L, f_zpWzdauEpt - (l - f_iLR4wrVffJ));
            }

            f_iLR4wrVffJ = l;
            if (f_zpWzdauEpt > 0L && System.currentTimeMillis() - f_7iXTEN3Y3f > 30000L) {
                f_zpWzdauEpt = 0L;
            }
        }
    }

    public static long b(String string) {
        if (string != null && !string.isEmpty()) {
            String var1 = string.toLowerCase();
            if (!var1.contains("баланс")) {
                return -1L;
            }

            Matcher var2 = f_jrY0nsPcoo.matcher(var1);
            if (var2.find()) {
                return a(var2.group(1));
            }

            int var3 = var1.indexOf("баланс");
            return A(var1.substring(var3));
        } else {
            return -1L;
        }
    }

    public static boolean B() {
        return a() ? false : A() > 0L;
    }

    public static boolean c() {
        if (MinecraftClient.getInstance().player == null || MinecraftClient.getInstance().player.currentScreenHandler == null) {
            return false;
        }

        if (!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen)) {
            return false;
        }

        if (MinecraftClient.getInstance().currentScreen instanceof InventoryScreen) {
            return false;
        }

        if (MinecraftClient.getInstance().currentScreen instanceof GenericContainerScreen var0) {
            String var2 = B(var0.getTitle().getString()).toLowerCase();
            if (var2.contains("шахт") || var2.contains("скуп") || var2.contains("окуп") || var2.contains("mine") || var2.contains("sell")) {
                return true;
            }
        }

        return a(MinecraftClient.getInstance().player.currentScreenHandler);
    }

    public static long C() {
        if (MinecraftClient.getInstance().world == null) {
            return -1L;
        }

        Scoreboard var0 = MinecraftClient.getInstance().world.getScoreboard();
        ScoreboardObjective var1 = var0.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
        if (var1 == null) {
            return -1L;
        }

        long var2 = b(B(var1.getDisplayName().getString()));
        if (var2 >= 0L) {
            return var2;
        }

        for (ScoreboardEntry var5 : var0.getScoreboardEntries(var1)) {
            if (!var5.hidden()) {
                Team var6 = var0.getScoreHolderTeam(var5.owner());
                String var7 = "";
                String var8 = "";
                String var9;
                if (var6 != null) {
                    var7 = B(var6.getPrefix().getString());
                    var8 = B(var6.getSuffix().getString());
                    var9 = var7 + B(var5.name().getString()) + var8;
                } else {
                    var9 = B(var5.name().getString());
                }

                long var10 = b(var9);
                if (var10 >= 0L) {
                    return var10;
                }

                if (var7.toLowerCase().contains("баланс")) {
                    var10 = A(var8);
                    if (var10 >= 0L) {
                        return var10;
                    }
                }
            }
        }

        return -1L;
    }

    public static void d() {
        f_zpWzdauEpt = 0L;
        f_iLR4wrVffJ = -1L;
        f_7iXTEN3Y3f = 0L;
    }

    public static long D() {
        return f_zpWzdauEpt;
    }

    public static boolean a(ScreenHandler screenHandler) {
        int var1 = Math.max(0, screenHandler.slots.size() - 36);

        for (int var2 = 0; var2 < var1; var2++) {
            ItemStack var3 = screenHandler.getSlot(var2).getStack();
            if (!var3.isEmpty()) {
                if (a(var3)) {
                    return true;
                }

                String var4 = A(var3).toLowerCase();
                if (var4.contains("шахт") || var4.contains("скуп") || var4.contains("окуп") || var4.contains("sellmine") || var4.contains("продать")) {
                    return true;
                }
            }
        }

        return false;
    }

    public static String B(String string) {
        String var1 = Formatting.strip(string);
        return var1 == null ? "" : var1.replaceAll("§[0-9a-fk-or]", "");
    }

    public static String A(ItemStack itemStack) {
        StringBuilder var1 = new StringBuilder();

        for (Text var3 : (Iterable<Text>)(Object)(Bp0345.a(itemStack))) {
            String var4 = Formatting.strip(var3.getString());
            if (var4 != null) {
                var1.append(var4).append(' ');
            }
        }

        return var1.toString();
    }
}
