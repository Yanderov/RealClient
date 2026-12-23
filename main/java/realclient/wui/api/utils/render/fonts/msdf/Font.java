package realclient.wui.api.utils.render.fonts.msdf;

import net.minecraft.client.util.math.MatrixStack;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.text.FontObject;
import realclient.wui.api.utils.render.WRender;

/**
 * Wonderful msdf text with the exact wonderful glyph placement (glyph boxes packed by plane width, baseline
 * offset of the original shader path), drawn glyph by glyph through the client's msdf renderer.
 */
public class Font {
    private static final char FORMATTING_CODE_PREFIX = '§';
    private static final String[] CHAR_STRINGS = new String[0x800];

    private final MsdfFont font;
    private final float size;

    public Font(MsdfFont font, float size) {
        this.font = font;
        this.size = size;
    }

    public void drawString(MatrixStack matrixStack, String text, double x, double y, int color) {
        draw(matrixStack, text, (float) x, (float) y, color);
    }

    public void drawString(MatrixStack matrixStack, String text, float x, float y, int color) {
        draw(matrixStack, text, x, y, color);
    }

    public void drawString(String text, float x, float y, int color) {
        draw(new MatrixStack(), text, x, y, color);
    }

    public void drawCenteredString(MatrixStack matrixStack, String text, double x, double y, int color) {
        draw(matrixStack, text, (float) (x - getStringWidth(text) / 2.0), (float) y, color);
    }

    public void drawCenteredString(MatrixStack matrixStack, String text, float x, float y, int color) {
        draw(matrixStack, text, x - getStringWidth(text) / 2f, y, color);
    }

    public void drawRight(MatrixStack matrixStack, String text, double x, double y, int color) {
        draw(matrixStack, text, (float) (x - getStringWidth(text)), (float) y, color);
    }

    public void drawRight(MatrixStack matrixStack, String text, float x, float y, int color) {
        draw(matrixStack, text, x - getStringWidth(text), y, color);
    }

    public void draw(MatrixStack stack, String text, double x, double y, int color) {
        draw(stack, text, (float) x, (float) y, color);
    }

    public void draw(MatrixStack stack, String text, float x, float y, int color) {
        if (text == null || text.isEmpty() || WRender.invisible(color)) return;
        Renderer2D r = WRender.apply(stack);
        if (r == null) return;
        FontObject handle = font.handle();
        if (handle == null) return;
        drawGlyphs(r, handle, MsdfFont.replaceSymbols(text), x, y, color, -1);
    }

    /** Draws glyphs with the wonderful pen advance. defaultColorOverride < 0 keeps one color; otherwise § codes recolor. */
    private float drawGlyphs(Renderer2D r, FontObject handle, String text, float x, float y, int color, int paragraph) {
        float localSize = size * 0.5f;
        float baseline = y - 1.5f + font.getBaselineHeight() * localSize - 1f;
        int current = color;
        int alpha = (color >>> 24) & 0xFF;
        float pen = x;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == FORMATTING_CODE_PREFIX && i + 1 < text.length()) {
                if (paragraph >= 0) {
                    current = colorFromCode(text.charAt(i + 1), color, alpha);
                }
                i++;
                continue;
            }
            MsdfFont.Glyph glyph = font.glyph(c);
            if (glyph == null) continue;
            if (glyph.width > 0 && !WRender.invisible(current)) {
                r.text(handle, pen - glyph.planeLeft * localSize, baseline, size, charString(c), WRender.mono(current));
            }
            pen += glyph.step(localSize);
        }
        return pen;
    }

    private static String charString(char c) {
        if (c < CHAR_STRINGS.length) {
            String s = CHAR_STRINGS[c];
            if (s == null) {
                s = String.valueOf(c);
                CHAR_STRINGS[c] = s;
            }
            return s;
        }
        return String.valueOf(c);
    }

    public void drawGradientStringHorizontal(String text, float x, float y, int leftColor, int rightColor) {
        drawGradientStringHorizontal(new MatrixStack(), text, x, y, leftColor, rightColor);
    }

    public void drawGradientStringHorizontal(MatrixStack stack, String text, float x, float y, int leftColor, int rightColor) {
        if (text == null || text.isEmpty()) return;
        float totalWidth = getStringWidth(text);
        float currentX = x;
        for (int i = 0; i < text.length(); i++) {
            String charStr = charString(text.charAt(i));
            float charWidth = getStringWidth(charStr);
            float progress = totalWidth > 0 ? (currentX - x) / totalWidth : 0;
            draw(stack, charStr, currentX, y, interpolateColor(leftColor, rightColor, progress));
            currentX += charWidth;
        }
    }

    public void drawGradientStringHorizontal(MatrixStack stack, String text, float x, float y, int topLeftColor, int topRightColor, int bottomLeftColor, int bottomRightColor) {
        if (text == null || text.isEmpty()) return;
        float totalWidth = getStringWidth(text);
        float currentX = x;
        for (int i = 0; i < text.length(); i++) {
            String charStr = charString(text.charAt(i));
            float charWidth = getStringWidth(charStr);
            float progress = totalWidth > 0 ? (currentX - x) / totalWidth : 0;
            int topColor = interpolateColor(topLeftColor, topRightColor, progress);
            int bottomColor = interpolateColor(bottomLeftColor, bottomRightColor, progress);
            draw(stack, charStr, currentX, y, interpolateColor(topColor, bottomColor, 0.5f));
            currentX += charWidth;
        }
    }

    public void drawGradientStringVertical(MatrixStack stack, String text, float x, float y, int topColor, int bottomColor) {
        if (text == null || text.isEmpty()) return;
        draw(stack, text, x, y, interpolateColor(topColor, bottomColor, 0.5f));
    }

    public void drawStringWithFade(MatrixStack stack, String text, float x, float y, float maxWidth, int color) {
        if (text == null || text.isEmpty()) return;
        if (maxWidth <= 1f) return;
        int originalAlpha = (color >>> 24) & 0xFF;
        if (originalAlpha <= 4) return;

        float currentX = x;
        float fadeZoneWidth = 25f;
        float fadeStartX = x + maxWidth - fadeZoneWidth;
        for (int i = 0; i < text.length(); i++) {
            String charStr = charString(text.charAt(i));
            float charWidth = getStringWidth(charStr);
            if (currentX > x + maxWidth && i > 0) {
                break;
            }
            int finalColor = color;
            if (currentX > fadeStartX) {
                float progressIntoFade = Math.max(0.0f, Math.min(1.0f, (currentX - fadeStartX) / fadeZoneWidth));
                float fadeFactor = (float) Math.cos(progressIntoFade * Math.PI / 2.0);
                int newAlpha = (int) (originalAlpha * fadeFactor);
                finalColor = (color & 0x00FFFFFF) | (newAlpha << 24);
            }
            if (((finalColor >>> 24) & 0xFF) > 4) {
                draw(stack, charStr, currentX, y, finalColor);
            }
            currentX += charWidth;
        }
    }

    public void drawAnimatedGradientStringHorizontal(String text, float x, float y, int leftColor, int rightColor, float speed) {
        drawAnimatedGradientStringHorizontal(new MatrixStack(), text, x, y, leftColor, rightColor, speed, 1.15f);
    }

    public void drawAnimatedGradientStringHorizontal(MatrixStack stack, String text, float x, float y, int leftColor, int rightColor, float speed) {
        drawAnimatedGradientStringHorizontal(stack, text, x, y, leftColor, rightColor, speed, 1.15f);
    }

    public void drawAnimatedGradientStringHorizontal(String text, float x, float y, int leftColor, int rightColor, float speed, float waveScale) {
        drawAnimatedGradientStringHorizontal(new MatrixStack(), text, x, y, leftColor, rightColor, speed, waveScale);
    }

    public void drawAnimatedGradientStringHorizontal(MatrixStack stack, String text, float x, float y, int leftColor, int rightColor, float speed, float waveScale) {
        if (text == null || text.isEmpty()) return;
        float totalWidth = getStringWidth(text);
        float currentX = x;
        double timeOffset = (System.currentTimeMillis() * 0.001d * Math.max(0.01f, speed)) % 2.0d;
        float safeWaveScale = Math.max(0.01f, waveScale);
        for (int i = 0; i < text.length(); i++) {
            String charStr = charString(text.charAt(i));
            float charWidth = getStringWidth(charStr);
            float baseProgress = totalWidth > 0 ? (currentX - x) / totalWidth : 0f;
            float animatedProgress = pingPong01(baseProgress * safeWaveScale + (float) timeOffset);
            draw(stack, charStr, currentX, y, interpolateColor(leftColor, rightColor, animatedProgress));
            currentX += charWidth;
        }
    }

    public void drawStringWithOutline(MatrixStack stack, String text, float x, float y, int color, int outlineColor) {
        if (text == null || text.isEmpty()) return;
        draw(stack, text, x - 1, y, outlineColor);
        draw(stack, text, x + 1, y, outlineColor);
        draw(stack, text, x, y - 1, outlineColor);
        draw(stack, text, x, y + 1, outlineColor);
        draw(stack, text, x, y, color);
    }

    public void drawStringWithShadow(MatrixStack stack, String text, float x, float y, int color) {
        if (text == null || text.isEmpty()) return;
        draw(stack, text, x + 1, y + 1, 0x55000000);
        draw(stack, text, x, y, color);
    }

    public void drawParagraph(MatrixStack stack, String text, double x, double y, int defaultColor) {
        drawParagraph(stack, text, (float) x, (float) y, defaultColor);
    }

    public void drawParagraph(MatrixStack stack, String text, float x, float y, int defaultColor) {
        if (text == null || text.isEmpty() || WRender.invisible(defaultColor)) return;
        Renderer2D r = WRender.apply(stack);
        if (r == null) return;
        FontObject handle = font.handle();
        if (handle == null) return;
        drawGlyphs(r, handle, MsdfFont.replaceSymbols(text), x, y, defaultColor, 0);
    }

    /** Formatting colors collapse to greys: the UI is black and white only. */
    private static int colorFromCode(char code, int defaultColor, int alpha) {
        int rgb;
        switch (Character.toLowerCase(code)) {
            case '0': rgb = 0x000000; break;
            case '1': case '4': case '5': rgb = 0x555555; break;
            case '2': case '3': case '6': case '8': rgb = 0x808080; break;
            case '7': case '9': case 'a': case 'b': case 'c': case 'd': case 'e': rgb = 0xBBBBBB; break;
            case 'f': rgb = 0xFFFFFF; break;
            case 'r': return defaultColor;
            default: return defaultColor;
        }
        return (alpha << 24) | rgb;
    }

    public static int interpolateColor(int color1, int color2, float progress) {
        progress = Math.max(0f, Math.min(1f, progress));
        int a1 = (color1 >>> 24) & 0xFF, r1 = (color1 >> 16) & 0xFF, g1 = (color1 >> 8) & 0xFF, b1 = color1 & 0xFF;
        int a2 = (color2 >>> 24) & 0xFF, r2 = (color2 >> 16) & 0xFF, g2 = (color2 >> 8) & 0xFF, b2 = color2 & 0xFF;
        int a = (int) (a1 + (a2 - a1) * progress);
        int r = (int) (r1 + (r2 - r1) * progress);
        int g = (int) (g1 + (g2 - g1) * progress);
        int b = (int) (b1 + (b2 - b1) * progress);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static float pingPong01(float value) {
        float wrapped = value % 2.0f;
        if (wrapped < 0.0f) wrapped += 2.0f;
        return wrapped > 1.0f ? 2.0f - wrapped : wrapped;
    }

    /** Widths of the same HUD strings are asked for every frame; keep a bounded cache. */
    private final java.util.Map<String, Float> widthCache =
            new java.util.LinkedHashMap<>(64, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, Float> eldest) {
                    return size() > 512;
                }
            };

    public float getStringWidth(String text) {
        if (text == null) return 0;
        Float cached = widthCache.get(text);
        if (cached != null) return cached;
        // Same pen advance as drawGlyphs (step at size * 0.5). The old step(size) / 2 added half a glyph width
        // per character, so carets and selections drifted further right the longer the text was.
        float width = font.getWidth(stripFormattingCodes(text), size * 0.5f);
        widthCache.put(text, width);
        return width;
    }

    public float getWidth(String text) {
        return getStringWidth(text);
    }

    public float getHeight() {
        return size;
    }

    public float getFontHeight() {
        return size;
    }

    public MsdfFont getFont() {
        return font;
    }

    public float getSize() {
        return size;
    }

    private String stripFormattingCodes(String text) {
        if (text == null || text.indexOf(FORMATTING_CODE_PREFIX) < 0) {
            return text;
        }
        StringBuilder clean = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char current = text.charAt(i);
            if (current == FORMATTING_CODE_PREFIX && i + 1 < text.length()) {
                i++;
                continue;
            }
            clean.append(current);
        }
        return clean.toString();
    }
}
