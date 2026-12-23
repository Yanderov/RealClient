package realclient.module;

import java.awt.Color;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.math.animation.Animation;
import realclient.utils.render.math.animation.impl.EaseInOutQuad;

@Environment(EnvType.CLIENT)
public enum Theme {

    White(Kind.SINGLE, rgb(245, 248, 255)),
    Blue(Kind.SINGLE, rgb(102, 118, 255)),
    Red(Kind.SINGLE, rgb(255, 91, 112)),
    Orange(Kind.SINGLE, rgb(255, 166, 76)),
    Green(Kind.SINGLE, rgb(86, 239, 133)),
    Purple(Kind.SINGLE, rgb(181, 106, 255)),
    Pink(Kind.SINGLE, rgb(255, 103, 190)),
    Cyan(Kind.SINGLE, rgb(65, 218, 255)),
    Yellow(Kind.SINGLE, rgb(255, 226, 87)),
    Lime(Kind.SINGLE, rgb(168, 244, 72)),
    Magenta(Kind.SINGLE, rgb(236, 91, 255)),
    Teal(Kind.SINGLE, rgb(48, 220, 196)),
    Lavender(Kind.SINGLE, rgb(183, 146, 255)),
    Peach(Kind.SINGLE, rgb(255, 174, 126)),
    Mint(Kind.SINGLE, rgb(89, 239, 191)),
    Rose(Kind.SINGLE, rgb(255, 103, 157)),
    Rose2(Kind.SINGLE, rgb(211, 91, 170)),
    Green2(Kind.SINGLE, rgb(75, 207, 101)),
    Sky(Kind.SINGLE, rgb(92, 164, 255)),
    Coral(Kind.SINGLE, rgb(255, 124, 106)),
    Aqua(Kind.SINGLE, rgb(70, 231, 222)),
    Violet(Kind.SINGLE, rgb(200, 101, 255)),

    GradientPurple(Kind.MULTI, rgb(210, 139, 255), rgb(112, 72, 235)),
    GradientBlue(Kind.MULTI, rgb(104, 126, 255), rgb(35, 218, 244)),
    GradientPink(Kind.MULTI, rgb(255, 103, 190), rgb(190, 111, 255), rgb(255, 190, 118)),
    GradientGreen(Kind.MULTI, rgb(38, 224, 157), rgb(65, 176, 255), rgb(116, 103, 255)),
    Crimson(Kind.MULTI, rgb(255, 44, 79), rgb(171, 18, 68)),
    Ember(Kind.MULTI, rgb(255, 174, 48), rgb(255, 65, 89), rgb(224, 48, 165)),
    Sunset(Kind.MULTI, rgb(255, 91, 119), rgb(255, 202, 102), rgb(255, 126, 73)),
    Aurora(Kind.MULTI, rgb(50, 241, 173), rgb(69, 185, 255), rgb(164, 91, 255)),
    Lagoon(Kind.MULTI, rgb(23, 225, 220), rgb(48, 112, 255), rgb(93, 76, 255)),
    Cosmic(Kind.MULTI, rgb(157, 83, 255), rgb(241, 72, 170), rgb(63, 206, 255)),
    Neon(Kind.MULTI, rgb(218, 255, 48), rgb(0, 225, 155)),
    Candy(Kind.MULTI, rgb(255, 95, 197), rgb(138, 87, 255), rgb(66, 207, 255)),
    Ice(Kind.MULTI, rgb(229, 247, 255), rgb(80, 202, 255), rgb(94, 118, 255)),
    Magma(Kind.MULTI, rgb(255, 57, 0), rgb(255, 197, 35), rgb(255, 91, 49)),
    Midnight(Kind.MULTI, rgb(49, 70, 156), rgb(119, 38, 190), rgb(225, 72, 172)),
    Prism(Kind.MULTI, rgb(255, 91, 125), rgb(255, 222, 79), rgb(39, 218, 240)),
    Nebula(Kind.MULTI, rgb(105, 74, 255), rgb(226, 72, 255), rgb(55, 218, 255)),
    Tropical(Kind.MULTI, rgb(22, 235, 178), rgb(56, 199, 255), rgb(255, 190, 72)),
    Electric(Kind.MULTI, rgb(92, 99, 255), rgb(32, 232, 255), rgb(202, 255, 52));

    public enum Kind {
        SINGLE,
        MULTI
    }

    private final Kind kind;
    private final Color[] colors;
    private final Color mixedColor;
    private final Color secondaryColor;
    private final float[] hues;
    private final float[] saturations;
    private final float[] brightnesses;
    private final float mixedHue;
    private final float mixedSaturation;
    private final float mixedBrightness;

    public Animation animation = new EaseInOutQuad(300, 1.0);

    Theme(Kind kind, Color... colors) {
        this.kind = kind;
        this.colors = colors.clone();
        this.mixedColor = mixPalette(this.colors);
        this.secondaryColor = shade(this.mixedColor, 0.78f);
        this.hues = new float[this.colors.length];
        this.saturations = new float[this.colors.length];
        this.brightnesses = new float[this.colors.length];
        for (int i = 0; i < this.colors.length; i++) {
            Color color = this.colors[i];
            float[] hsb = Color.RGBtoHSB(color.getRed(), color.getGreen(), color.getBlue(), null);
            this.hues[i] = hsb[0];
            this.saturations[i] = hsb[1];
            this.brightnesses[i] = hsb[2];
        }
        float[] mixedHsb = Color.RGBtoHSB(
                this.mixedColor.getRed(), this.mixedColor.getGreen(), this.mixedColor.getBlue(), null);
        this.mixedHue = mixedHsb[0];
        this.mixedSaturation = mixedHsb[1];
        this.mixedBrightness = mixedHsb[2];
    }

    public Kind getKind() { return kind; }
    public boolean isSingleColor() { return kind == Kind.SINGLE; }
    public int getColorCount() { return colors.length; }
    public Color[] getColors() { return colors.clone(); }
    /** Every client color comes from the theme picked in the ClickGUI (black / white / grey). */
    private static Color guiColor() {
        try {
            return new Color(realclient.wui.Wonderful.INSTANCE.themeStorage.getThemes().getTheme().color[0] | 0xFF000000, true);
        } catch (Throwable t) {
            return new Color(0xFFF5F5F5, true);
        }
    }

    public Color getMixedColor() { return guiColor(); }
    public Color getMain() { return guiColor(); }
    public Color getMain2() { return guiColor(); }
    public Color getMain3() { return guiColor(); }
    public Color getBg() { return getMain(); }
    public Color getBg2() { return getMain2(); }
    public Color getOutline() { return getMain(); }
    public Color getText() { return getMain(); }
    public Color getText2() { return getMain2(); }
    public Animation getAnimation() { return animation; }
    public String getName() { return name(); }

    public int sample(float phase) {
        if (true) return guiColor().getRGB();
        phase = phase - (float) Math.floor(phase);
        if (!isSingleColor() && colors.length > 1) {
            float palettePosition = phase * colors.length;
            int firstIndex = Math.min(colors.length - 1, (int) Math.floor(palettePosition));
            int secondIndex = (firstIndex + 1) % colors.length;
            float blend = smoothStep(palettePosition - firstIndex);
            return vividMix(firstIndex, secondIndex, blend);
        }

        float wave = 0.5f + 0.5f * (float) Math.sin(phase * Math.PI * 2.0);
        float saturation = clamp01(mixedSaturation * (0.96f + wave * 0.055f));
        float brightness = clamp01(mixedBrightness * (0.88f + wave * 0.12f));
        int rgb = Color.HSBtoRGB(mixedHue, saturation, brightness);
        return 0xFF000000 | (rgb & 0xFFFFFF);
    }

    public static Theme[] byKind(Kind kind) {
        return java.util.Arrays.stream(values())
                .filter(theme -> theme.kind == kind)
                .toArray(Theme[]::new);
    }

    private static Color rgb(int red, int green, int blue) {
        return new Color(ColorUtil.getColor(red, green, blue));
    }

    private static Color shade(Color color, float brightnessScale) {
        float[] hsb = Color.RGBtoHSB(color.getRed(), color.getGreen(), color.getBlue(), null);
        return Color.getHSBColor(hsb[0], clamp01(hsb[1] * 1.04f), clamp01(hsb[2] * brightnessScale));
    }

    private int vividMix(int firstIndex, int secondIndex, float amount) {
        float firstHue = hues[firstIndex];
        float secondHue = hues[secondIndex];
        float firstSaturation = saturations[firstIndex];
        float secondSaturation = saturations[secondIndex];
        if (firstSaturation < 0.035f) firstHue = secondHue;
        if (secondSaturation < 0.035f) secondHue = firstHue;

        float hueDelta = secondHue - firstHue;
        if (hueDelta > 0.5f) hueDelta -= 1.0f;
        if (hueDelta < -0.5f) hueDelta += 1.0f;

        float hue = firstHue + hueDelta * amount;
        hue -= (float) Math.floor(hue);
        float saturation = firstSaturation + (secondSaturation - firstSaturation) * amount;
        float brightness = brightnesses[firstIndex]
                + (brightnesses[secondIndex] - brightnesses[firstIndex]) * amount;
        Color first = colors[firstIndex];
        Color second = colors[secondIndex];
        int alpha = Math.round(first.getAlpha() + (second.getAlpha() - first.getAlpha()) * amount);
        int rgb = Color.HSBtoRGB(hue, clamp01(saturation), clamp01(brightness));
        return alpha << 24 | rgb & 0x00FFFFFF;
    }

    private static float smoothStep(float value) {
        value = clamp01(value);
        return value * value * (3.0f - 2.0f * value);
    }

    private static Color mixPalette(Color[] palette) {
        if (palette.length == 1) return palette[0];

        double linearRed = 0.0;
        double linearGreen = 0.0;
        double linearBlue = 0.0;
        double hueX = 0.0;
        double hueY = 0.0;
        float saturationTotal = 0f;
        float brightnessTotal = 0f;

        for (Color color : palette) {
            linearRed += Math.pow(color.getRed() / 255.0, 2.2);
            linearGreen += Math.pow(color.getGreen() / 255.0, 2.2);
            linearBlue += Math.pow(color.getBlue() / 255.0, 2.2);
            float[] hsb = Color.RGBtoHSB(color.getRed(), color.getGreen(), color.getBlue(), null);
            double hueAngle = hsb[0] * Math.PI * 2.0;
            hueX += Math.cos(hueAngle) * hsb[1];
            hueY += Math.sin(hueAngle) * hsb[1];
            saturationTotal += hsb[1];
            brightnessTotal += hsb[2];
        }

        double count = palette.length;
        Color gammaAverage = new Color(
                clamp255((float) (Math.pow(linearRed / count, 1.0 / 2.2) * 255.0)),
                clamp255((float) (Math.pow(linearGreen / count, 1.0 / 2.2) * 255.0)),
                clamp255((float) (Math.pow(linearBlue / count, 1.0 / 2.2) * 255.0)));
        float[] hsb = Color.RGBtoHSB(gammaAverage.getRed(), gammaAverage.getGreen(), gammaAverage.getBlue(), null);
        float hue = hsb[0];
        if (Math.hypot(hueX, hueY) > 0.08) {
            hue = (float) (Math.atan2(hueY, hueX) / (Math.PI * 2.0));
            if (hue < 0f) hue += 1f;
        }
        float averageSaturation = saturationTotal / palette.length;
        float averageBrightness = brightnessTotal / palette.length;
        float saturation = clamp01(Math.max(hsb[1], averageSaturation * 0.78f));
        float brightness = clamp01(Math.max(hsb[2], averageBrightness * 0.98f) * 1.035f);
        return new Color(Color.HSBtoRGB(hue, saturation, brightness), true);
    }

    private static int clamp255(float value) {
        return Math.max(0, Math.min(255, Math.round(value)));
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
