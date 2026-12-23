package realclient.utils.render.ttf;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;
import realclient.renderengine.render.Renderer2D;

import java.awt.Font;
import java.util.HashMap;
import java.util.Map;

@Environment(EnvType.CLIENT)
public final class TtfFontFamily {

   private static final String NAMESPACE = "realclient";
   private static final float HIGH_QUALITY_SCALE = 4.0f;
   private static final float FITTED_GLYPH_RASTER_SIZE = 48.0f;

   private final String fileName;
   private final String systemFamily;
   private final int systemStyle;
   private final Map<Float, TtfFont> sizeCache = new HashMap<>();

   public TtfFontFamily(String fileName) {
      this.fileName = fileName;
      this.systemFamily = null;
      this.systemStyle = Font.PLAIN;
   }

   private TtfFontFamily(String systemFamily, int systemStyle) {
      this.fileName = null;
      this.systemFamily = systemFamily;
      this.systemStyle = systemStyle;
   }

   public static TtfFontFamily system(String family, int style) {
      return new TtfFontFamily(family, style);
   }

   public String getFileName() {
      return fileName != null ? fileName : systemFamily;
   }

   public synchronized TtfFont size(float size) {
      TtfFont cached = sizeCache.get(size);
      if (cached != null) return cached;
      Font awt = fileName != null
              ? TtfFontUtil.load(Identifier.of(NAMESPACE, "fonts/ttf/" + fileName), size)
              : new Font(systemFamily, systemStyle, Math.max(1, Math.round(size))).deriveFont(size);
      if (awt == null) {
         awt = new Font("Arial", Font.PLAIN, Math.max(1, Math.round(size)));
      }
      TtfFont font = new TtfFont(awt);
      sizeCache.put(size, font);
      return font;
   }

   synchronized void prewarm(ResourceManager resourceManager, float size) {
      if (sizeCache.containsKey(size)) return;
      Font awt = fileName != null
              ? TtfFontUtil.load(resourceManager,
                    Identifier.of(NAMESPACE, "fonts/ttf/" + fileName), size)
              : new Font(systemFamily, systemStyle,
                    Math.max(1, Math.round(size))).deriveFont(size);
      // Do not cache the fallback here. A missing resource during reload must
      // not permanently replace the intended family used by visible frames.
      if (awt == null) return;
      sizeCache.put(size, new TtfFont(awt));
   }

   public float drawString(Renderer2D r, String text, float x, float y, float size, int color) {
      return size(size).drawString(r, text, x, y, color);
   }

   public float drawStringWithGlow(Renderer2D r, String text, float x, float y, float size, int color) {
      return size(size).drawStringWithGlow(r, text, x, y, color);
   }

   public float drawStringWithGlow(Renderer2D r, String text, float x, float y, float size, int color, float intensity) {
      return size(size).drawStringWithGlow(r, text, x, y, color, intensity);
   }

   public void drawGlow(Renderer2D r, String text, float x, float y, float size, int color) {
      size(size).drawGlow(r, text, x, y, color);
   }

   public float drawCenteredString(Renderer2D r, String text, float cx, float y, float size, int color) {
      return size(size).drawCenteredString(r, text, cx, y, color);
   }

   public float drawHighQualityString(Renderer2D r, String text, float x, float y, float size, int color) {
      TtfFont font = size(size * HIGH_QUALITY_SCALE);
      return font.drawStringScaled(r, text, x, y, color, 1.0f / HIGH_QUALITY_SCALE);
   }

   public float drawHighQualityCenteredString(Renderer2D r, String text, float cx, float y,
                                              float size, int color) {
      TtfFont font = size(size * HIGH_QUALITY_SCALE);
      return font.drawCenteredStringScaled(r, text, cx, y, color, 1.0f / HIGH_QUALITY_SCALE);
   }

   public void drawGlyphInRect(Renderer2D r, String glyph, float x, float y,
                               float width, float height, int color) {
      size(FITTED_GLYPH_RASTER_SIZE).drawGlyphInRect(r, glyph, x, y, width, height, color);
   }

   public float drawCenteredStringWithGlow(Renderer2D r, String text, float cx, float y, float size, int color) {
      return size(size).drawCenteredStringWithGlow(r, text, cx, y, color);
   }

   public float drawRightString(Renderer2D r, String text, float cx, float y, float size, int color) {
      return size(size).drawRightString(r, text, cx, y, color);
   }

   public float getStringWidth(String text, float size) {
      return size(size).getStringWidth(text);
   }

   public float getHeight(float size) {
      return size(size).getHeight();
   }

   public float getHighQualityHeight(float size) {
      return size(size * HIGH_QUALITY_SCALE).getHeight() / HIGH_QUALITY_SCALE;
   }
}
