package vesence.ui.clickgui.setup;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Identifier;
import vesence.Vesence;
import vesence.renderengine.render.Renderer2D;
import vesence.utils.cfg.BuiltinServerConfigs;
import vesence.utils.render.ColorUtil;
import vesence.utils.render.math.animation.anim.util.Animation2;
import vesence.utils.render.math.animation.anim.util.Easings;
import vesence.utils.render.text.ColorFormat;
import vesence.utils.render.text.FontRegistry;

@Environment(EnvType.CLIENT)
public final class ConfigurationSetupPage {
    public static final float leftX = 15.0f;
    public static final float leftWidth = 141.0f;
    public static final float promptY = 70.0f;

    public static final float firstColumnX = 15.0f;
    public static final float secondColumnX = 88.0f;
    public static final float profileButtonWidth = 67.0f;
    public static final float profileButtonHeight = 20.0f;
    public static final float firstRowY = 80.0f;
    public static final float secondRowY = 105.0f;
    public static final float serverIconWidth = 15.0f;
    public static final float serverIconHeight = 15.0f;
    public static final float serverIconRightPadding = 2.5f;

    public static final float advancedButtonX = 15.0f;
    public static final float advancedButtonY = 130.0f;
    public static final float advancedButtonWidth = 140.0f;
    public static final float advancedButtonHeight = 20.0f;

    public static final float selectedLabelX = 40.0f;
    public static final float selectedLabelWidth = 91.0f;
    public static final float selectedLabelY = 162.0f;
    public static final float backButtonX = 13.0f;
    public static final float backButtonY = 208.0f;
    public static final float backButtonTextOffsetY = 19.0f;
    public static final float backButtonTextSize = 15.0f;

    public static final float rightX = 188.0f;
    public static final float rightWidth = 197.0f;
    public static final float factTitleY = 98.0f;
    public static final float factTextY = 123.0f;
    public static final float factLineHeight = 11;
    public static final float siteY = 194.0f;

    public static final float continueButtonX = 318.0f;
    public static final float continueButtonY = 222.0f;
    public static final float continueButtonWidth = 74.0f;
    public static final float continueButtonHeight = 22.0f;
    public static final float continueButtonTextRightPadding = 2.0f;
    public static final float continueButtonTextOffsetY = 17.0f;
    public static final float continueButtonTextSize = 14.0f;
    public static final float navigationHitboxPaddingX = 4.0f;
    public static final float navigationHitboxPaddingY = 3.0f;

    private static final String BACK_TEXT = "← Вернуться обратно";
    private static final String CONTINUE_TEXT = "Перейти дальше →";

    private static final Profile[] PROFILES = {
            new Profile("ReallyWorld", firstColumnX, firstRowY, serverIcon("rw.png")),
            new Profile("Я опытный пользователь", advancedButtonX, advancedButtonY, null)
    };

    private static final Animation2[] hoverAnimations = createAnimations(PROFILES.length);
    private static final Animation2[] selectionAnimations = createAnimations(PROFILES.length);
    private static final Animation2 backHover = new Animation2();
    private static final Animation2 continueHover = new Animation2();
    private static int selectedProfile;

    private ConfigurationSetupPage() {
    }

    public static void initialize() {
        String saved = Vesence.get != null && Vesence.get.guiManager != null
                ? Vesence.get.guiManager.getSetupServerProfile() : "F*nTime";
        selectedProfile = findProfile(saved);
        for (int i = 0; i < PROFILES.length; i++) {
            hoverAnimations[i].set(0.0);
            selectionAnimations[i].set(i == selectedProfile ? 1.0 : 0.0);
        }
        backHover.set(0.0);
        continueHover.set(0.0);
    }

    public static Action mouseClicked(float mouseX, float mouseY, int button) {
        if (button != 0) return Action.NONE;
        for (int i = 0; i < PROFILES.length; i++) {
            Profile profile = PROFILES[i];
            float width = i == PROFILES.length - 1 ? advancedButtonWidth : profileButtonWidth;
            float height = i == PROFILES.length - 1 ? advancedButtonHeight : profileButtonHeight;
            if (contains(mouseX, mouseY, profile.x, profile.y, width, height)) {
                selectProfile(i);
                return Action.PROFILE_CHANGED;
            }
        }
        if (contains(mouseX, mouseY, continueButtonX, continueButtonY,
                continueButtonWidth, continueButtonHeight)) {
            return Action.NEXT;
        }
        Renderer2D renderer = Vesence.getRenderer();
        if (renderer == null) return Action.NONE;
        if (navigationBounds(renderer, BACK_TEXT,
                backButtonX, backButtonY + backButtonTextOffsetY,
                backButtonTextSize, false).contains(mouseX, mouseY)) {
            return Action.BACK;
        }
        return Action.NONE;
    }

    public static void render(Renderer2D renderer, float mouseX, float mouseY, float progress) {
        renderHeader(renderer, progress);
        AppearanceSetupOverlay.pushContentElement(renderer, progress, 0);
        renderer.text(FontRegistry.SU_MEDIUM, leftX, promptY, 15.5f,
                "So, you play on?", ColorUtil.getColor(255, 38));
        AppearanceSetupOverlay.popContentElement(renderer);
        AppearanceSetupOverlay.pushContentElement(renderer, progress, 1);
        renderProfiles(renderer, mouseX, mouseY, progress);
        AppearanceSetupOverlay.popContentElement(renderer);
        AppearanceSetupOverlay.pushContentElement(renderer, progress, 2);
        renderFact(renderer, progress);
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
                        ColorUtil.theme(255), ColorUtil.theme(125)}, 3);
        AppearanceSetupOverlay.popHeaderElement(renderer);

        AppearanceSetupOverlay.pushHeaderElement(renderer, progress, 2);
        renderer.textRight(FontRegistry.SF_SEMI,
                AppearanceSetupOverlay.DESIGN_W - leftX - 11.0f, 20.0f, 17.0f,
                "Bypasses, configs, setup", ColorUtil.getColor(255, 65));
        AppearanceSetupOverlay.popHeaderElement(renderer);
        AppearanceSetupOverlay.pushHeaderElement(renderer, progress, 3);
        renderer.textRight(FontRegistry.NUC,
                AppearanceSetupOverlay.DESIGN_W - leftX, 20.5f, 15.0f,
                "h", ColorUtil.getColor(255, 65));
        AppearanceSetupOverlay.popHeaderElement(renderer);
        AppearanceSetupOverlay.pushHeaderElement(renderer, progress, 5);
        renderer.textRight(FontRegistry.SU_MEDIUM,
                AppearanceSetupOverlay.DESIGN_W - leftX, 37.0f, 24.0f,
                "Pick settings for", ColorUtil.getColor(255, 248));
        AppearanceSetupOverlay.popHeaderElement(renderer);
        AppearanceSetupOverlay.pushHeaderElement(renderer, progress, 7);
        renderer.textRight(FontRegistry.SU_MEDIUM,
                AppearanceSetupOverlay.DESIGN_W - leftX, 52.0f, 24.0f,
                "popular servers!", ColorUtil.getColor(255, 248));
        AppearanceSetupOverlay.popHeaderElement(renderer);

    }

    private static void renderProfiles(Renderer2D renderer, float mouseX, float mouseY,
                                       float progress) {
        int accent = Renderer2D.ColorUtil.getClientColor();
        for (int i = 0; i < PROFILES.length; i++) {
            Profile profile = PROFILES[i];
            boolean advanced = i == PROFILES.length - 1;
            float width = advanced ? advancedButtonWidth : profileButtonWidth;
            float height = advanced ? advancedButtonHeight : profileButtonHeight;
            boolean hovered = contains(mouseX, mouseY, profile.x, profile.y, width, height);

            hoverAnimations[i].update();
            selectionAnimations[i].update();
            hoverAnimations[i].run(hovered ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT, true);
            selectionAnimations[i].run(i == selectedProfile ? 1.0 : 0.0,
                    0.24, Easings.CUBIC_OUT, true);

            float selected = selectionAnimations[i].get();
            int idleAlpha = (int) (8.0f + hoverAnimations[i].get() * 9.0f);
            int background = selected > 0.001f
                    ? ColorUtil.overCol(ColorUtil.getColor(255, 255, 255, idleAlpha),
                    ColorUtil.replAlpha(accent, 235), selected)
                    : ColorUtil.getColor(255, 255, 255, idleAlpha);
            AppearanceSetupOverlay.pushBodyElement(renderer, progress, i);
            renderer.rect(profile.x, profile.y, width, height, 5.0f, background);
            renderer.rectOutline(profile.x, profile.y, width, height, 5.0f,
                    ColorUtil.getColor(255, 255, 255, (int) (7 + selected * 18)), 0.5f);

            int textAlpha = (int) (115 + hoverAnimations[i].get() * 65 + selected * 155);
            if (advanced) {
                renderer.textCenter(FontRegistry.SU_MEDIUM,
                        profile.x + width / 2.0f, profile.y + 13, 13,
                        profile.name, ColorUtil.getColor(255, textAlpha));
            } else {
                renderer.text(FontRegistry.SU_MEDIUM,
                        profile.x + 5.5f, profile.y + 13.25f, 12.5f,
                        profile.name, ColorUtil.getColor(255, textAlpha));
                renderProfileIcon(renderer, profile);
            }
            AppearanceSetupOverlay.popBodyElement(renderer);
        }

        String selectedName = PROFILES[selectedProfile].name;
        AppearanceSetupOverlay.pushBodyElement(renderer, progress, PROFILES.length);
        renderer.text(FontRegistry.SU_MEDIUM,
                leftX + 14, selectedLabelY + 2, 13.5f,
                "Selected: " + selectedName, ColorUtil.getColor(255, 75));
        AppearanceSetupOverlay.popBodyElement(renderer);
        AppearanceSetupOverlay.pushBodyElement(renderer, progress, PROFILES.length + 1);
        renderer.text(FontRegistry.MON,
                leftX + 2, selectedLabelY + 3, 16,
                "i", ColorUtil.getColor(255, 75));
        AppearanceSetupOverlay.popBodyElement(renderer);

    }

    private static void renderProfileIcon(Renderer2D renderer, Profile profile) {
        if (profile.icon == null) return;
        float x = profile.x + profileButtonWidth - serverIconWidth - serverIconRightPadding;
        float y = profile.y + (profileButtonHeight - serverIconHeight) / 2.0f;
        renderer.drawImage(
                profile.icon, x, y, serverIconWidth, serverIconHeight, -1, false, 4);
    }

    private static void renderFact(Renderer2D renderer, float progress) {
        int accent = Renderer2D.ColorUtil.getClientColor();
        float centerX = rightX + rightWidth / 2.0f;
        AppearanceSetupOverlay.pushBodyElement(renderer, progress, 0);
        renderer.textCenter(FontRegistry.NUC, centerX - (renderer.measureText(FontRegistry.SU_MEDIUM, "Fun fact:", 18).width / 2f) - 9, factTitleY + 0.75f, 19,
                "f", ColorUtil.replAlpha(accent, 245));
        AppearanceSetupOverlay.popBodyElement(renderer);
        AppearanceSetupOverlay.pushBodyElement(renderer, progress, 1);
        renderer.textCenter(FontRegistry.SU_MEDIUM, centerX + 3, factTitleY,
                19.0f, "Fun fact:", ColorUtil.getColor(255, 245));
        AppearanceSetupOverlay.popBodyElement(renderer);
        renderer.rect(centerX - 135 / 2f, factTextY - 14, 135, 1, ColorUtil.replAlpha(-1, 15));
        String[] lines = {
                "В этот проект вложены не только силы",
                "и время, но и душа.",
                "Каждая деталь продумана и выполнена",
                "с вниманием и заботой, чтобы результат был",
                "качественным, приносил пользу и",
                "радовал тех, для кого он создан."
        };
        for (int i = 0; i < lines.length; i++) {
            AppearanceSetupOverlay.pushBodyElement(renderer, progress, i + 2);
            renderer.textCenter(FontRegistry.SU_MEDIUM, centerX,
                    factTextY + i * factLineHeight, 16,
                    lines[i], ColorUtil.replAlpha(accent, 170));
            AppearanceSetupOverlay.popBodyElement(renderer);
        }
        AppearanceSetupOverlay.pushBodyElement(renderer, progress, lines.length + 2);
        renderer.textCenter(FontRegistry.SU_MEDIUM, centerX, siteY + 2, 18,
                "RealClient", ColorUtil.getColor(255, 175));
        AppearanceSetupOverlay.popBodyElement(renderer);
    }

    static void renderFooter(Renderer2D renderer, float mouseX, float mouseY) {
        TextHitbox backBounds = navigationBounds(renderer, BACK_TEXT,
                backButtonX, backButtonY + backButtonTextOffsetY,
                backButtonTextSize, false);
        boolean backHovered = backBounds.contains(mouseX, mouseY);
        backHover.update();
        backHover.run(backHovered ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT, true);
        int backAlpha = (int) (65 + backHover.get() * 100);
        renderer.text(FontRegistry.SF_MEDIUM,
                backButtonX, backButtonY + backButtonTextOffsetY,
                backButtonTextSize, BACK_TEXT, ColorUtil.getColor(255, backAlpha));

        boolean continueHovered = contains(mouseX, mouseY,
                continueButtonX, continueButtonY,
                continueButtonWidth, continueButtonHeight);
        continueHover.update();
        continueHover.run(continueHovered ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT, true);
        int nextAlpha = (int) (65 + continueHover.get() * 95);
        renderer.textRight(FontRegistry.SF_MEDIUM,
                continueButtonX + continueButtonWidth - continueButtonTextRightPadding,
                continueButtonY + continueButtonTextOffsetY,
                continueButtonTextSize,
                CONTINUE_TEXT, ColorUtil.getColor(255, nextAlpha));
    }

    private static void selectProfile(int index) {
        selectedProfile = Math.max(0, Math.min(PROFILES.length - 1, index));
        if (selectedProfile < PROFILES.length - 1) {
            BuiltinServerConfigs.applyForProfile(PROFILES[selectedProfile].name);
        }
        if (Vesence.get != null && Vesence.get.guiManager != null) {
            Vesence.get.guiManager.setSetupServerProfile(PROFILES[selectedProfile].name);
        }
        if (Vesence.get != null && Vesence.get.configManager != null) {
            Vesence.get.configManager.autoSave();
        }
    }

    public static String getSelectedProfileName() {
        return PROFILES[Math.max(0, Math.min(PROFILES.length - 1, selectedProfile))].name;
    }

    public static boolean isAdvancedProfile() {
        return selectedProfile == PROFILES.length - 1;
    }

    private static int findProfile(String name) {
        for (int i = 0; i < PROFILES.length; i++) {
            if (PROFILES[i].name.equalsIgnoreCase(name)) return i;
        }
        return 0;
    }

    private static Animation2[] createAnimations(int count) {
        Animation2[] animations = new Animation2[count];
        for (int i = 0; i < count; i++) animations[i] = new Animation2();
        return animations;
    }

    private static TextHitbox navigationBounds(Renderer2D renderer, String text,
                                               float anchorX, float baselineY,
                                               float size, boolean rightAligned) {
        var metrics = renderer.measureText(FontRegistry.SF_MEDIUM, text, size);
        float width = Math.max(1.0f, metrics.width);
        float height = Math.max(1.0f, metrics.height);
        float left = rightAligned ? anchorX - width : anchorX;
        return new TextHitbox(
                left - navigationHitboxPaddingX,
                baselineY - height - navigationHitboxPaddingY,
                width + navigationHitboxPaddingX * 2.0f,
                height + navigationHitboxPaddingY * 2.0f
        );
    }

    private static Identifier serverIcon(String fileName) {
        return Identifier.of("vesence", "textures/gui/servers/" + fileName);
    }

    private static boolean contains(float mouseX, float mouseY,
                                    float x, float y, float width, float height) {
        return mouseX >= x && mouseX <= x + width
                && mouseY >= y && mouseY <= y + height;
    }

    public enum Action {
        NONE,
        PROFILE_CHANGED,
        BACK,
        NEXT
    }

    private record Profile(String name, float x, float y, Identifier icon) {
    }

    private record TextHitbox(float x, float y, float width, float height) {
        private boolean contains(float mouseX, float mouseY) {
            return ConfigurationSetupPage.contains(mouseX, mouseY, x, y, width, height);
        }
    }
}
