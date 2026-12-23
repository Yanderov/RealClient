package realclient.utils.render.text;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

@Environment(EnvType.CLIENT)
public final class FrameFont {

    private static final int BASE_PX = 64;

    private static final AtomicInteger COUNTER = new AtomicInteger(0);

    public static final class Glyph {
        public final int texId;
        public final int imgW;
        public final int imgH;
        public final int advance;

        Glyph(int texId, int imgW, int imgH, int advance) {
            this.texId = texId;
            this.imgW = imgW;
            this.imgH = imgH;
            this.advance = advance;
        }
    }

    private static Font font;
    private static FontMetrics metrics;
    private static int ascent = 0;
    private static int cellH = 0;
    private static boolean initFailed = false;

    private static final Map<Character, Glyph> CACHE = new HashMap<>();
    private static final Map<Character, Boolean> MISSING = new HashMap<>();

    private FrameFont() {}

    private static void ensureFont() {
        if (font != null || initFailed) return;
        try {
            font = new Font("Arial", Font.PLAIN, BASE_PX);
            BufferedImage probe = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = probe.createGraphics();
            g.setFont(font);
            metrics = g.getFontMetrics();
            ascent = metrics.getAscent();
            cellH = metrics.getAscent() + metrics.getDescent();
            if (cellH <= 0) cellH = BASE_PX;
            g.dispose();
        } catch (Throwable t) {
            initFailed = true;
            font = null;
        }
    }

    public static int cellHeight() {
        ensureFont();
        return cellH > 0 ? cellH : BASE_PX;
    }

    public static int advanceOf(char c) {
        ensureFont();
        if (font == null || metrics == null || !font.canDisplay(c)) return 0;
        return Math.max(1, metrics.charWidth(c));
    }

    public static Glyph getGlyph(char c) {
        ensureFont();
        if (font == null) return null;
        Glyph g = CACHE.get(c);
        if (g != null) return g;
        if (Boolean.TRUE.equals(MISSING.get(c))) return null;
        if (!font.canDisplay(c)) {
            MISSING.put(c, Boolean.TRUE);
            return null;
        }
        try {
            int advance = Math.max(1, metrics.charWidth(c));
            int w = advance;
            int h = cellH;
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2 = img.createGraphics();
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            g2.setFont(font);
            g2.setColor(Color.WHITE);

            g2.drawString(String.valueOf(c), 0, ascent);
            g2.dispose();

            int texId = uploadGlyph(img, w, h);
            if (texId <= 0) {
                MISSING.put(c, Boolean.TRUE);
                return null;
            }
            g = new Glyph(texId, w, h, advance);
            CACHE.put(c, g);
            return g;
        } catch (Throwable t) {
            MISSING.put(c, Boolean.TRUE);
            return null;
        }
    }

    private static int uploadGlyph(BufferedImage img, int w, int h) {
        NativeImage nativeImage = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                nativeImage.setColorArgb(x, y, img.getRGB(x, y));
            }
        }

        String name = "frameglyph_" + COUNTER.incrementAndGet();
        final String nameFinal = name;
        Supplier<String> nameSupplier = () -> nameFinal;
        NativeImageBackedTexture tex = new NativeImageBackedTexture(nameSupplier, nativeImage);
        tex.upload();
        Identifier id = Identifier.of("realclient", "frameglyph/" + name);
        MinecraftClient.getInstance().getTextureManager().registerTexture(id, tex);

        if (tex.getGlTexture() instanceof GlTexture glTex) {
            return glTex.getGlId();
        }
        return 0;
    }
}
