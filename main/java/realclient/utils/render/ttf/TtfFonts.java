package realclient.utils.render.ttf;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.awt.Font;

@Environment(EnvType.CLIENT)
public final class TtfFonts {

   private TtfFonts() {
   }

   public static final TtfFontFamily LOGO = new TtfFontFamily("logo.ttf");
   public static final TtfFontFamily UI_SEMIBOLD =
           TtfFontFamily.system("Segoe UI Semibold", Font.PLAIN);
   public static final TtfFontFamily RELAKE = new TtfFontFamily("relake.ttf");
   public static final TtfFontFamily ESSENCE = new TtfFontFamily("essence.ttf");

   public static final TtfFontFamily DIVINE = new TtfFontFamily("divine.ttf");
   public static final TtfFontFamily LOX = new TtfFontFamily("lox.ttf");

   public static final TtfFontFamily ICON = new TtfFontFamily("icon.ttf");
   public static final TtfFontFamily ICONNEW = new TtfFontFamily("iconnew.ttf");
}
