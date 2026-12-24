package realclient.module.impl.player.autobp;


import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.GenericContainerScreenHandler;

public class Bp0312 {
    public static volatile boolean f_q26NrdCLgH;
    public static volatile long f_lkw9GSpNaI;

    public static void a() {
        f_q26NrdCLgH = false;
        f_lkw9GSpNaI = 0L;
    }

    public static void A() {
        f_lkw9GSpNaI = System.currentTimeMillis() + 500L;
    }

    public static boolean a(Screen screen) {
        boolean var1 = f_q26NrdCLgH || System.currentTimeMillis() < f_lkw9GSpNaI;
        return var1 && screen instanceof HandledScreen var2 && var2.getScreenHandler() instanceof GenericContainerScreenHandler;
    }

}
