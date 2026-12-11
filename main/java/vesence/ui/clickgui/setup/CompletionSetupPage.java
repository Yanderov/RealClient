package vesence.ui.clickgui.setup;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.module.impl.misc.ClickGui;
import vesence.renderengine.render.Renderer2D;
import vesence.utils.render.ColorUtil;
import vesence.utils.render.GifTexture;
import vesence.utils.render.math.animation.anim.util.Animation2;
import vesence.utils.render.math.animation.anim.util.Easings;
import vesence.utils.render.text.ColorFormat;
import vesence.utils.render.text.FontRegistry;

import java.util.Locale;

@Environment(EnvType.CLIENT)
public final class CompletionSetupPage {
    public static final float leftX = 15.0f;

    public static final float summaryTitleY = 70.0f;
    public static final float summaryCardX = 15.0f;
    public static final float summaryCardY = 78.0f;
    public static final float summaryCardWidth = 141.0f;
    public static final float summaryCardHeight = 92;
    public static final float appearanceTitleY = 91.0f;
    public static final float appearanceLineY = 102;
    public static final float appearanceLineHeight = 9;
    public static final float configTitleY = 143.0f;
    public static final float configLineY = 154.0f;
    public static final float configLineHeight = 9.0f;

    public static final float restartButtonX = 15.0f;
    public static final float restartButtonY = 176.0f;
    public static final float restartButtonWidth = 67.0f;
    public static final float restartButtonHeight = 17;
    public static final float readyButtonX = 88.0f;
    public static final float readyButtonY = 176.0f;
    public static final float readyButtonWidth = 67.0f;
    public static final float readyButtonHeight = 17;

    public static final float rememberX = 15.0f;
    public static final float rememberY = 203.0f;
    public static final float rememberSize = 10.0f;
    public static final float rememberHitboxWidth = 141.0f;
    public static final float rememberHitboxHeight = 15.0f;

    public static final float backButtonX = 13.0f;
    public static final float backButtonY = 228.0f;
    public static final float backButtonTextSize = 13.0f;
    public static final float navigationHitboxPaddingX = 4.0f;
    public static final float navigationHitboxPaddingY = 3.0f;

    public static final float rightX = 188.0f;
    public static final float rightWidth = 197.0f;
    public static final float catSize = 104.0f;
    public static final float catY = 70.0f;
    public static final float catGlowScale = 1.25f;
    public static final float catGlowBlurRadius = 18.0f;
    public static final int catGlowAlpha = 82;
    public static final float catCaptionY = 199.0f;
    public static final float catCaptionLineHeight = 13.0f;
    public static final float catCaptionFontSize = 18.0f;
    public static final float catCaptionWaveAmplitude = 0.8f;
    public static final float catCaptionWaveSpeed = 3.2f;
    public static final float catCaptionWavePhase = 0.43f;

    private static final String CAT_GIF_PATH =
            "assets/vesence/textures/gui/2yeopeqamjo91.gif";
    private static final GifTexture CAT_GIF = GifTexture.of(CAT_GIF_PATH, 512);
    private static final String BACK_TEXT = "← Back";

    private static final Animation2 restartHover = new Animation2();
    private static final Animation2 readyHover = new Animation2();
    private static final Animation2 rememberAnimation = new Animation2();
    private static final Animation2 backHover = new Animation2();

    private static boolean doNotShowAgain = true;

    private CompletionSetupPage() {
    }

    public static void initialize() {
        doNotShowAgain = true;
        restartHover.set(0.0);
        readyHover.set(0.0);
        rememberAnimation.set(1.0);
        backHover.set(0.0);
    }

    public static void onShown() {
        CAT_GIF.restartPlayback();
    }

    public static Action mouseClicked(float mouseX, float mouseY, int button) {
        if (button != 0) return Action.NONE;
        if (contains(mouseX, mouseY, restartButtonX, restartButtonY,
                restartButtonWidth, restartButtonHeight)) {
            return Action.RESTART;
        }
        if (contains(mouseX, mouseY, readyButtonX, readyButtonY,
                readyButtonWidth, readyButtonHeight)) {
            return Action.FINISH;
        }
        if (contains(mouseX, mouseY, rememberX, rememberY,
                rememberHitboxWidth, rememberHitboxHeight)) {
            doNotShowAgain = !doNotShowAgain;
            return Action.REMEMBER_CHANGED;
        }

        Renderer2D renderer = vesence.Vesence.getRenderer();
        if (renderer != null && navigationBounds(renderer).contains(mouseX, mouseY)) {
            return Action.BACK;
        }
        return Action.NONE;
    }

    public static boolean shouldRememberCompletion() {
        return doNotShowAgain;
    }

    public static void render(Renderer2D renderer, float mouseX, float mouseY, float progress) {
        renderHeader(renderer, progress);
        AppearanceSetupOverlay.pushContentElement(renderer, progress, 0);
        renderSummary(renderer, progress);
        AppearanceSetupOverlay.popContentElement(renderer);
        AppearanceSetupOverlay.pushContentElement(renderer, progress, 1);
        renderActions(renderer, mouseX, mouseY, progress);
        AppearanceSetupOverlay.popContentElement(renderer);
        AppearanceSetupOverlay.pushContentElement(renderer, progress, 2);
        renderRightSide(renderer, progress);
        AppearanceSetupOverlay.popContentElement(renderer);
    }

    private static void renderHeader(Renderer2D renderer, float progress) {
        String username = System.getProperty("user.name", "Player");
        AppearanceSetupOverlay.pushHeaderElement(renderer, progress, 0);
        renderer.text(FontRegistry.MON, leftX, 20.25f, 15.0f,
                "e", ColorUtil.getColor(255, 65));
        AppearanceSetupOverlay.popHeaderElement(renderer);
        AppearanceSetupOverlay.pushHeaderElement(renderer, progress, 1);
        renderer.text(FontRegistry.SF_SEMI, 23.0f, 20.0f, 17.0f,
                AppearanceSetupOverlay.fitText(renderer, FontRegistry.SF_SEMI,
                        username, 8.0f, 76.0f), ColorUtil.getColor(255, 65));
        AppearanceSetupOverlay.popHeaderElement(renderer);

        AppearanceSetupOverlay.pushHeaderElement(renderer, progress, 4);
        renderer.text(FontRegistry.SU_MEDIUM, leftX, 37.0f, 24.0f,
                "Welcome to", ColorUtil.getColor(255, 247));
        AppearanceSetupOverlay.popHeaderElement(renderer);
        AppearanceSetupOverlay.pushHeaderElement(renderer, progress, 6);
        renderer.text(FontRegistry.UNBOUNDED, leftX, 52.0f, 21.0f,
                "Real" + ColorFormat.color(-1) + "Client!",
                new int[]{ColorUtil.theme(255), ColorUtil.theme(125),
                        ColorUtil.theme(255), ColorUtil.theme(125)}, 3.0f);
        AppearanceSetupOverlay.popHeaderElement(renderer);

        AppearanceSetupOverlay.pushHeaderElement(renderer, progress, 2);
        renderer.textRight(FontRegistry.SF_SEMI,
                AppearanceSetupOverlay.DESIGN_W - leftX - 11.0f, 20.0f, 17.0f,
                "Finish and confirm", ColorUtil.getColor(255, 65));
        AppearanceSetupOverlay.popHeaderElement(renderer);
        AppearanceSetupOverlay.pushHeaderElement(renderer, progress, 3);
        renderer.textRight(FontRegistry.SF_MEDIUM,
                AppearanceSetupOverlay.DESIGN_W - leftX, 20.5f, 15.0f,
                "×", ColorUtil.getColor(255, 65));
        AppearanceSetupOverlay.popHeaderElement(renderer);
        AppearanceSetupOverlay.pushHeaderElement(renderer, progress, 5);
        renderer.textRight(FontRegistry.SU_MEDIUM,
                AppearanceSetupOverlay.DESIGN_W - leftX, 37.0f, 24.0f,
                "Let's confirm everything", ColorUtil.getColor(255, 248));
        AppearanceSetupOverlay.popHeaderElement(renderer);
        AppearanceSetupOverlay.pushHeaderElement(renderer, progress, 7);
        renderer.textRight(FontRegistry.SU_MEDIUM,
                AppearanceSetupOverlay.DESIGN_W - leftX, 52.0f, 24.0f,
                "and finish setup.", ColorUtil.getColor(255, 248));
        AppearanceSetupOverlay.popHeaderElement(renderer);
    }

    private static void renderSummary(Renderer2D renderer, float progress) {
        int accent = Renderer2D.ColorUtil.getClientColor();
        AppearanceSetupOverlay.pushBodyElement(renderer, progress, 0);
        renderer.text(FontRegistry.SU_MEDIUM, leftX, summaryTitleY, 15.5f,
                "We made it!", ColorUtil.getColor(255, 38));
        AppearanceSetupOverlay.popBodyElement(renderer);

        renderer.rect(summaryCardX, summaryCardY, summaryCardWidth, summaryCardHeight,
                5.0f, ColorUtil.getColor(255, 255, 255, 6));
        renderer.rectOutline(summaryCardX, summaryCardY, summaryCardWidth, summaryCardHeight,
                5.0f, ColorUtil.getColor(255, 255, 255, 6), 0.5f);

        AppearanceSetupOverlay.pushBodyElement(renderer, progress, 1);
        renderer.text(FontRegistry.SU_MEDIUM, summaryCardX + 17,
                appearanceTitleY, 14, "Appearance:", ColorUtil.getColor(255, 225));
        AppearanceSetupOverlay.popBodyElement(renderer);
        AppearanceSetupOverlay.pushBodyElement(renderer, progress, 2);
        renderer.text(FontRegistry.NUC, summaryCardX + 7,
                appearanceTitleY + 0.25f, 13, "g", ColorUtil.replAlpha(accent, 235));
        AppearanceSetupOverlay.popBodyElement(renderer);

        String[] appearanceLines = {
                "Прозрачность Click GUI: " + oneDecimal(ClickGui.guiAlpha.get()),
                "Interface rounding: " + oneDecimal(ClickGui.interfaceRounding.get()),
                "Размытие HUD / ClickGUI: " + enabled(ClickGui.blur.get())
                        + " / " + enabled(ClickGui.blurGui.get()),
                "Blur strength (Fast): " + oneDecimal(ClickGui.setupBlurStrength.get())
        };
        for (int i = 0; i < appearanceLines.length; i++) {
            AppearanceSetupOverlay.pushBodyElement(renderer, progress, i + 3);
            renderer.text(FontRegistry.SU_MEDIUM, summaryCardX + 7,
                    appearanceLineY + i * appearanceLineHeight, 13.5f,
                    appearanceLines[i], ColorUtil.getColor(255, 74));
            AppearanceSetupOverlay.popBodyElement(renderer);
        }

        AppearanceSetupOverlay.pushBodyElement(renderer, progress, 7);
        renderer.text(FontRegistry.SU_MEDIUM, summaryCardX + 17,
                configTitleY, 14, "Config and setup", ColorUtil.getColor(255, 225));
        AppearanceSetupOverlay.popBodyElement(renderer);
        AppearanceSetupOverlay.pushBodyElement(renderer, progress, 8);
        renderer.text(FontRegistry.NUC, summaryCardX + 7,
                configTitleY + 0.25f, 13, "h", ColorUtil.replAlpha(accent, 235));
        AppearanceSetupOverlay.popBodyElement(renderer);
        AppearanceSetupOverlay.pushBodyElement(renderer, progress, 9);
        renderer.text(FontRegistry.SU_MEDIUM, summaryCardX + 7,
                configLineY, 13.5f,
                "Config: " + ConfigurationSetupPage.getSelectedProfileName(),
                ColorUtil.getColor(255, 74));
        AppearanceSetupOverlay.popBodyElement(renderer);
        AppearanceSetupOverlay.pushBodyElement(renderer, progress, 10);
        renderer.text(FontRegistry.SU_MEDIUM, summaryCardX + 7,
                configLineY + configLineHeight, 13.5f,
                "Later. I will set it up myself: " + enabled(ConfigurationSetupPage.isAdvancedProfile()),
                ColorUtil.getColor(255, 74));
        AppearanceSetupOverlay.popBodyElement(renderer);
    }

    private static void renderActions(Renderer2D renderer, float mouseX, float mouseY,
                                      float progress) {
        int accent = Renderer2D.ColorUtil.getClientColor();
        boolean restartHovered = contains(mouseX, mouseY, restartButtonX, restartButtonY,
                restartButtonWidth, restartButtonHeight);
        boolean readyHovered = contains(mouseX, mouseY, readyButtonX, readyButtonY,
                readyButtonWidth, readyButtonHeight);

        restartHover.update();
        readyHover.update();
        rememberAnimation.update();
        restartHover.run(restartHovered ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT, true);
        readyHover.run(readyHovered ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT, true);
        rememberAnimation.run(doNotShowAgain ? 1.0 : 0.0, 0.20, Easings.CUBIC_OUT, true);

        renderActionButton(renderer, restartButtonX, restartButtonY,
                restartButtonWidth, restartButtonHeight, "p", "Restart", restartHover.get(), accent,
                progress, 0);
        renderActionButton(renderer, readyButtonX, readyButtonY,
                readyButtonWidth, readyButtonHeight, "i", "Done", readyHover.get(), accent,
                progress, 1);

        float checked = (float) rememberAnimation.get();
        AppearanceSetupOverlay.pushBodyElement(renderer, progress, 2);
        renderer.rect(rememberX, rememberY, rememberSize, rememberSize, 2.5f,
                ColorUtil.overCol(ColorUtil.getColor(255, 255, 255, 9),
                        ColorUtil.replAlpha(accent, 100), checked));
        renderer.rectOutline(rememberX, rememberY, rememberSize, rememberSize, 2.5f,
                ColorUtil.getColor(255, 255, 255, (int) (11 + checked * 20)), 0.5f);
        renderer.pushAlpha(checked);
        renderer.textCenter(FontRegistry.MON,
                rememberX + rememberSize / 2.0f,
                rememberY + 7.75f, 10.5f, "i", ColorUtil.getColor(255, 255));
        renderer.popAlpha();
        AppearanceSetupOverlay.popBodyElement(renderer);
        AppearanceSetupOverlay.pushBodyElement(renderer, progress, 3);
        renderer.text(FontRegistry.SU_MEDIUM,
                rememberX + rememberSize + 6.0f, rememberY + 8.5f, 14,
                "Don't show again", ColorUtil.overCol(ColorUtil.getColor(255, 115),
                        ColorUtil.getColor(255, 255), checked));
        AppearanceSetupOverlay.popBodyElement(renderer);
    }

    private static void renderActionButton(Renderer2D renderer,
                                           float x, float y, float width, float height,
                                           String icon, String text, double hover, int accent,
                                           float progress, int order) {
        AppearanceSetupOverlay.pushBodyElement(renderer, progress, order);
        renderer.rect(x, y, width, height, 5.0f,
                ColorUtil.getColor(255, 255, 255, (int) (8 + hover * 10)));
        renderer.rectOutline(x, y, width, height, 5.0f,
                ColorUtil.getColor(255, 255, 255, (int) (6 + hover * 10)), 0.5f);
        int iconColor = ColorUtil.overCol(ColorUtil.replAlpha(accent, 205),
                ColorUtil.replAlpha(accent, 255), (float) hover);
        renderer.text(FontRegistry.MON, x + 5, y + 12.25f, 15,
                icon, iconColor);
        renderer.text(FontRegistry.SU_MEDIUM, x + 16,
                y + 11.75f, 14, text,
                ColorUtil.getColor(255, (int) (125 + hover * 100)));
        AppearanceSetupOverlay.popBodyElement(renderer);
    }

    private static void renderRightSide(Renderer2D renderer, float progress) {
        int accent = Renderer2D.ColorUtil.getClientColor();
        float centerX = rightX + rightWidth / 2.0f;
        float catX = centerX - catSize / 2.0f;
        float glowSize = catSize * catGlowScale;
        float glowX = centerX - glowSize / 2.0f;
        float glowY = catY - (glowSize - catSize) / 2.0f;
        AppearanceSetupOverlay.pushBodyElement(renderer, progress, 0);
        CAT_GIF.drawBlurred(renderer, glowX, glowY, glowSize, glowSize,
                45, ColorUtil.getColor(255, 255, 255, catGlowAlpha));
        CAT_GIF.drawHighQuality(renderer, catX, catY, catSize, catSize);
        AppearanceSetupOverlay.popBodyElement(renderer);

        String firstLine = "How much longer do I have to wait,";
        String secondLine = "while you finish setting everything up?";
        int captionColor = ColorUtil.replAlpha(-1, 68);
        AppearanceSetupOverlay.pushBodyElement(renderer, progress, 1);
        renderWaveText(renderer, firstLine, centerX, catCaptionY,
                catCaptionFontSize, captionColor, 0);
        AppearanceSetupOverlay.popBodyElement(renderer);
        AppearanceSetupOverlay.pushBodyElement(renderer, progress, 2);
        renderWaveText(renderer, secondLine, centerX,
                catCaptionY + catCaptionLineHeight,
                catCaptionFontSize, captionColor, 0);
        AppearanceSetupOverlay.popBodyElement(renderer);
    }

    public static void renderWaveText(Renderer2D renderer, String text,
                                      float centerX, float baselineY, float size,
                                      int color, int characterOffset) {
        if (text == null || text.isEmpty()) return;

        float[] symbolWidths = new float[text.length()];
        float totalWidth = 0.0f;
        for (int i = 0; i < text.length(); i++) {
            String symbol = String.valueOf(text.charAt(i));
            symbolWidths[i] = renderer.measureText(FontRegistry.SU_MEDIUM, symbol, size).width;
            totalWidth += symbolWidths[i];
        }

        float cursorX = centerX - totalWidth / 2.0f;
        double time = System.currentTimeMillis() / 1000.0 * catCaptionWaveSpeed;
        for (int i = 0; i < text.length(); i++) {
            String symbol = String.valueOf(text.charAt(i));
            double symbolPhase = (i + characterOffset) * catCaptionWavePhase;
            float mainWave = (float) Math.sin(time - symbolPhase);
            float softEcho = (float) Math.sin(time * 0.58 - symbolPhase * 1.7 + 1.2);
            float breathing = 0.86f + (float) Math.sin(time * 0.35) * 0.14f;
            float waveY = (mainWave * 0.78f + softEcho * 0.22f)
                    * catCaptionWaveAmplitude * breathing;
            float waveX = (float) Math.cos(time * 0.72 - symbolPhase * 0.55) * 0.10f;
            renderer.text(FontRegistry.SU_MEDIUM, cursorX + waveX, baselineY + waveY,
                    size, symbol, color);
            cursorX += symbolWidths[i];
        }
    }

    static void renderFooter(Renderer2D renderer, float mouseX, float mouseY) {
        TextHitbox backBounds = navigationBounds(renderer);
        boolean hovered = backBounds.contains(mouseX, mouseY);
        backHover.update();
        backHover.run(hovered ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT, true);
        renderer.text(FontRegistry.SF_MEDIUM, backButtonX, backButtonY,
                backButtonTextSize, BACK_TEXT,
                ColorUtil.getColor(255, (int) (65 + backHover.get() * 100)));
    }

    private static TextHitbox navigationBounds(Renderer2D renderer) {
        var metrics = renderer.measureText(FontRegistry.SF_MEDIUM, BACK_TEXT, backButtonTextSize);
        float width = Math.max(1.0f, metrics.width);
        float height = Math.max(1.0f, metrics.height);
        return new TextHitbox(
                backButtonX - navigationHitboxPaddingX,
                backButtonY - height - navigationHitboxPaddingY,
                width + navigationHitboxPaddingX * 2.0f,
                height + navigationHitboxPaddingY * 2.0f
        );
    }

    private static String oneDecimal(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String enabled(boolean value) {
        return value ? "On" : "Off";
    }

    private static boolean contains(float mouseX, float mouseY,
                                    float x, float y, float width, float height) {
        return mouseX >= x && mouseX <= x + width
                && mouseY >= y && mouseY <= y + height;
    }

    public enum Action {
        NONE,
        RESTART,
        FINISH,
        REMEMBER_CHANGED,
        BACK
    }

    private record TextHitbox(float x, float y, float width, float height) {
        private boolean contains(float mouseX, float mouseY) {
            return CompletionSetupPage.contains(mouseX, mouseY, x, y, width, height);
        }
    }
}
