package realclient.utils.render;

/** Same call shapes as ColorUtil.getColor, but the result is the grey of the same brightness (menus are black and white). */
public final class MonoColor {
   private MonoColor() {
   }

   /** Grey of the same brightness, tinted a little by the theme picked in the ClickGUI (a black/white theme stays grey). */
   public static int mono(int c) {
      int r = c >> 16 & 0xFF, g = c >> 8 & 0xFF, b = c & 0xFF;
      int l = (r * 299 + g * 587 + b * 114) / 1000;
      int tint;
      try {
         tint = realclient.renderengine.render.Renderer2D.ColorUtil.getClientColor();
      } catch (Throwable t) {
         tint = 0xFFE0E0E0;
      }
      // Bright (near-white) menu colors take the theme much more strongly than greys.
      float k = l > 200 ? 0.65F : 0.30F;
      float f = l / 255.0F;
      int tr = Math.round(l * (1 - k) + (tint >> 16 & 0xFF) * f * k);
      int tg = Math.round(l * (1 - k) + (tint >> 8 & 0xFF) * f * k);
      int tb = Math.round(l * (1 - k) + (tint & 0xFF) * f * k);
      return c & 0xFF000000 | Math.min(255, tr) << 16 | Math.min(255, tg) << 8 | Math.min(255, tb);
   }

   public static int getColor(int r, int g, int b, int a) { return mono(ColorUtil.getColor(r, g, b, a)); }
   public static int getColor(int r, int g, int b) { return mono(ColorUtil.getColor(r, g, b)); }
   public static int getColor(int r, int g, int b, float a) { return mono(ColorUtil.getColor(r, g, b, a)); }
   public static int getColor(float r, float g, float b, float a) { return mono(ColorUtil.getColor(r, g, b, a)); }
   public static int getColor(float r, float g, float b) { return mono(ColorUtil.getColor(r, g, b)); }
   public static int getColor(int brightness, int alpha) { return mono(ColorUtil.getColor(brightness, alpha)); }
   public static int getColor(int brightness, float alpha) { return mono(ColorUtil.getColor(brightness, alpha)); }
   public static int getColor(int brightness) { return mono(ColorUtil.getColor(brightness)); }
}
