package vesence.ui.clickgui.setup;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;
import vesence.Vesence;
import vesence.module.Theme;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.module.impl.misc.ClickGui;
import vesence.module.impl.visuals.ThemeModule;
import vesence.module.impl.visuals.elements.MusicHudData;
import vesence.renderengine.render.Renderer2D;
import vesence.ui.clickgui.GuiScreen;
import vesence.ui.clickgui.compact.CompactGuiClick;
import vesence.ui.clickgui.compact.CompactGuiRender;
import vesence.ui.clickgui.compact.CompactGuiScreen;
import vesence.ui.clickgui.compact.setting.CompactGuiMouseClickedSetting;
import vesence.ui.clickgui.compact.setting.CompactGuiRenderSetting;
import vesence.ui.clickgui.component.render.ClickGuiSurface;
import vesence.utils.math.ScrollUtil;
import vesence.utils.render.ColorUtil;
import vesence.utils.render.math.animation.anim.util.Animation2;
import vesence.utils.render.math.animation.anim.util.Easings;
import vesence.utils.render.text.ColorFormat;
import vesence.utils.render.text.FontObject;
import vesence.utils.render.text.FontRegistry;

@Environment(EnvType.CLIENT)
public final class AppearanceSetupOverlay {
    public static final String SETUP_VERSION = "appearance-5";

    public static final float DESIGN_W = 400.0f;
    public static final float DESIGN_H = 265.0f;

    public static final float settingsX = 13.0f;
    public static final float settingsY = 90;
    public static final float settingsWidth = 141.0f;
    public static final float settingsHeight = 138;
    public static final float settingsClipPadding = 1.0f;
    public static final float settingGap = 3.5f;

    public static final float presetButtonX = 15.0f;
    public static final float presetButtonY = 62;
    public static final float presetButtonWidth = 67.0f;
    public static final float presetButtonHeight = 20.0f;

    public static final float customButtonX = 88.0f;
    public static final float customButtonY = 62;
    public static final float customButtonWidth = 66.0f;
    public static final float customButtonHeight = 20.0f;

    public static final float presetPopupX = 15.0f;
    public static final float presetPopupY = 94.0f;
    public static final float presetPopupWidth = 67.0f;
    public static final float presetPopupHeight = 48.0f;
    public static final float presetOptionHeight = 16.0f;

    public static final float dividerX = 167.0f;
    public static final float dividerY = 74.0f;
    public static final float dividerWidth = 1.6f;
    public static final float dividerHeight = 154.0f;

    public static final float musicControlX = 211.0f;
    public static final float musicControlY = 127.0f;
    public static final float musicControlWidth = 174.0f;
    public static final float musicControlHeight = 51.0f;
    public static final float musicTextX = 252.0f;
    public static final float musicHeaderY = 147.0f;
    public static final float musicTrackY = 160.0f;
    public static final float musicTrackFontSize = 15.0f;
    public static final float musicTrackAreaWidth = 124.0f;

    public static final float continueButtonX = ConfigurationSetupPage.continueButtonX;
    public static final float continueButtonY = ConfigurationSetupPage.continueButtonY;
    public static final float continueButtonWidth = ConfigurationSetupPage.continueButtonWidth;
    public static final float continueButtonHeight = ConfigurationSetupPage.continueButtonHeight;
    public static final float continueButtonTextRightPadding =
            ConfigurationSetupPage.continueButtonTextRightPadding;
    public static final float continueButtonTextOffsetY =
            ConfigurationSetupPage.continueButtonTextOffsetY;
    private static final Setting<?>[] SETTINGS = {
            ClickGui.guiAlpha,
            ClickGui.interfaceRounding,
            ClickGui.blur,
            ClickGui.blurGui,
            ClickGui.setupBlurStrength,
            ClickGui.shadowGUI,
            ClickGui.shadowStrength,
            ClickGui.shadowAlpha,
            ClickGui.hudShadow,
            ClickGui.guiScale,
            ClickGui.clientColor
    };

    private static final ScrollUtil settingsScroll = new ScrollUtil();
    private static final Animation2 pageIn = new Animation2();
    private static final Animation2 presetHover = new Animation2();
    private static final Animation2 customHover = new Animation2();
    private static final Animation2 continueHover = new Animation2();
    private static final Animation2 pageSlide = new Animation2();
    private static final Animation2[] pageReveals = {
            new Animation2(), new Animation2(), new Animation2()
    };
    private static final Animation2 presetSettingReveal = new Animation2();
    private static final Animation2 finishTransition = new Animation2();
    private static final float PAGE_TRANSITION_X = 58.0f;
    private static final String[] FOOTER_LABELS = {
            "1 - Внешний вид",
            "2 - Конфиг и настройка",
            "3 - Завершение настройки"
    };

    private static boolean active;
    private static boolean presetPopupOpen;
    private static boolean inputScaleFrozen;
    private static float frozenInputScale = 1.0f;
    private static String displayedTrackLine = "";
    private static long trackLineStartedAt;
    private static int currentPage;
    private static boolean closingToClickGui;

    private AppearanceSetupOverlay() {
    }

    public static void openIfNeeded() {
        active = Vesence.get == null || Vesence.get.guiManager == null
                || Vesence.get.guiManager.shouldShowSetup(SETUP_VERSION);
        if (active) initializePage();
    }

    public static void reopen() {
        active = true;
        initializePage();
    }

    private static void initializePage() {
        GuiScreen.activeSliderSetting = null;
        inputScaleFrozen = false;
        presetPopupOpen = false;
        presetSettingReveal.set(0.0);
        ClickGui.appearancePreset.opened = false;
        ClickGui.clientColor.opened = false;
        CompactGuiScreen.unfreezeScale();
        pageIn.set(0.0);
        pageIn.run(1.0, 0.34, Easings.CUBIC_OUT, true);
        presetHover.set(0.0);
        customHover.set(0.0);
        continueHover.set(0.0);
        finishTransition.set(0.0);
        closingToClickGui = false;
        currentPage = 0;
        pageSlide.set(0.0);
        for (Animation2 pageReveal : pageReveals) pageReveal.set(0.0);
        pageReveals[0].run(1.0, 0.95, Easings.SINE_BOTH, false);
        ConfigurationSetupPage.initialize();
        CompletionSetupPage.initialize();
        displayedTrackLine = "";
        trackLineStartedAt = System.currentTimeMillis();
        settingsScroll.reset();
        settingsScroll.setSpeed(18.0f);
        syncColorSettingFromTheme();
        syncLegacyBlur();
    }

    public static boolean isActive() {
        return active;
    }

    public static float getRenderX() {
        return layout().x;
    }

    public static float getRenderY() {
        return layout().y;
    }

    public static float getRenderWidth() {
        return DESIGN_W * layout().scale;
    }

    public static float getRenderHeight() {
        return DESIGN_H * layout().scale;
    }

    public static boolean mouseClicked(double rawMouseX, double rawMouseY, int button) {
        if (!active) return false;
        if (closingToClickGui) return true;
        if (button != 0 && button != 1) return true;
        Layout layout = layout();
        float mouseX = layout.toLocalX(rawMouseX);
        float mouseY = layout.toLocalY(rawMouseY);

        if (pageSlide.isAlive()) return true;
        if (currentPage == 2) {
            CompletionSetupPage.Action action = CompletionSetupPage.mouseClicked(mouseX, mouseY, button);
            if (action == CompletionSetupPage.Action.BACK) {
                showPage(1);
            } else if (action == CompletionSetupPage.Action.RESTART) {
                showPage(0);
            } else if (action == CompletionSetupPage.Action.FINISH) {
                finish(CompletionSetupPage.shouldRememberCompletion());
            }
            return true;
        }
        if (currentPage == 1) {
            ConfigurationSetupPage.Action action = ConfigurationSetupPage.mouseClicked(mouseX, mouseY, button);
            if (action == ConfigurationSetupPage.Action.BACK) {
                showPage(0);
            } else if (action == ConfigurationSetupPage.Action.NEXT) {
                showPage(2);
            }
            return true;
        }

        Renderer2D renderer = Vesence.getRenderer();
        float presetReveal = clamp01(presetSettingReveal.get());
        if (renderer != null && presetReveal > 0.92f) {
            float presetY = settingsY + settingsScroll.getScroll();
            float presetHeight = CompactGuiRenderSetting.getSettingHeight(
                    renderer, ClickGui.appearancePreset, settingsWidth);
            if (contains(mouseX, mouseY, settingsX, settingsY, settingsWidth, settingsHeight)
                    && contains(mouseX, mouseY, settingsX, presetY, settingsWidth, presetHeight)) {
                String before = ClickGui.appearancePreset.currentMode;
                CompactGuiMouseClickedSetting.handleSettingClick(
                        renderer, ClickGui.appearancePreset,
                        settingsX, presetY, settingsWidth,
                        Math.round(mouseX), Math.round(mouseY), button);
                if (!before.equals(ClickGui.appearancePreset.currentMode)) {
                    int presetIndex = ClickGui.appearancePreset.index;
                    if (presetIndex > 0) applyPreset(presetIndex);
                    saveSettings();
                }
                updateSettingsScrollBounds(renderer);
                return true;
            }
        }
        if (button == 0 && contains(mouseX, mouseY,
                presetButtonX, presetButtonY, presetButtonWidth, presetButtonHeight)) {
            setPresetSettingOpen(!presetPopupOpen);
            ClickGui.clientColor.opened = false;
            return true;
        }
        if (button == 0 && contains(mouseX, mouseY,
                customButtonX, customButtonY, customButtonWidth, customButtonHeight)) {
            setPresetSettingOpen(false);
            ClickGui.clientColor.opened = false;
            setMode(ClickGui.appearancePreset, "Кастом");
            saveSettings();
            return true;
        }
        if (button == 0 && contains(mouseX, mouseY,
                continueButtonX, continueButtonY, continueButtonWidth, continueButtonHeight)) {
            setPresetSettingOpen(false);
            showPage(1);
            return true;
        }
        if (button == 0 && contains(mouseX, mouseY,
                musicControlX, musicControlY, musicControlWidth, musicControlHeight)) {
            setPresetSettingOpen(false);
            MusicHudData.Snapshot song = MusicHudData.get();
            if (song.available()) MusicHudData.playPause();
            return true;
        }

        float presetOffset = 0.0f;
        if (renderer != null && presetReveal > 0.001f) {
            presetOffset = (CompactGuiRenderSetting.getSettingHeight(
                    renderer, ClickGui.appearancePreset, settingsWidth) + settingGap) * presetReveal;
        }
        setPresetSettingOpen(false);
        if (renderer == null) return true;
        float cursor = settingsY + settingsScroll.getScroll() + presetOffset;
        for (int i = 0; i < SETTINGS.length; i++) {
            Setting<?> setting = SETTINGS[i];
            float height = CompactGuiRenderSetting.getSettingHeight(
                    renderer, setting, settingsWidth);
            if (contains(mouseX, mouseY, settingsX, settingsY, settingsWidth, settingsHeight)
                    && contains(mouseX, mouseY, settingsX, cursor, settingsWidth, height)) {
                Object before = settingValue(setting);
                CompactGuiMouseClickedSetting.handleSettingClick(
                        renderer, setting, settingsX, cursor, settingsWidth,
                        Math.round(mouseX), Math.round(mouseY), button);
                if (GuiScreen.activeSliderSetting == setting) {
                    inputScaleFrozen = true;
                    frozenInputScale = layout.scale;
                }
                if (settingValueChanged(setting, before)) onSettingChanged(setting);
                updateSettingsScrollBounds(renderer);
                return true;
            }
            cursor += height + setting.getLayoutGap(settingGap);
        }
        return true;
    }

    public static boolean mouseDragged(double rawMouseX, double rawMouseY, int button) {
        if (!active) return false;
        if (currentPage != 0 || pageSlide.isAlive()) return true;
        if (button == 0 && GuiScreen.activeSliderSetting != null) {
            SliderSetting setting = GuiScreen.activeSliderSetting;
            double before = setting.current;
            float mouseX = layout().toLocalX(rawMouseX);
            float progress = clamp01((mouseX - GuiScreen.sliderX) / GuiScreen.sliderWidth);
            double raw = setting.minimum + (setting.maximum - setting.minimum) * progress;
            double step = Math.max(0.000001, setting.increment);
            setting.current = Math.round((raw - setting.minimum) / step) * step + setting.minimum;
            setting.current = Math.max(setting.minimum, Math.min(setting.maximum, setting.current));
            if (setting.current != before) {
                vesence.utils.render.utils.SoundUtil.playUi("slider", 0.12F, 45L);
                onSettingChanged(setting);
            }
        }
        return true;
    }

    public static void mouseReleased() {
        if (GuiScreen.activeSliderSetting != null) saveSettings();
        vesence.ui.clickgui.component.main.GuiMouseReleased.mouseReleased();
        inputScaleFrozen = false;
    }

    public static boolean mouseScrolled(double rawMouseX, double rawMouseY, double amount) {
        if (!active) return false;
        if (currentPage != 0 || pageSlide.isAlive()) return true;
        Layout layout = layout();
        float mouseX = layout.toLocalX(rawMouseX);
        float mouseY = layout.toLocalY(rawMouseY);
        if (contains(mouseX, mouseY, settingsX, settingsY, settingsWidth, settingsHeight)) {
            settingsScroll.handleScroll(amount);
        }
        return true;
    }

    public static boolean keyPressed(int key, int scancode, int modifiers) {
        if (!active) return false;
        if (GuiScreen.editingSliderSetting != null) {
            return CompactGuiClick.keyPressed(key, scancode, modifiers);
        }
        return true;
    }

    public static boolean charTyped(char character, int modifiers) {
        if (!active) return false;
        if (GuiScreen.editingSliderSetting != null) {
            return CompactGuiClick.charTyped(character, modifiers);
        }
        return true;
    }

    public static void render(Renderer2D renderer, int rawMouseX, int rawMouseY, float alpha) {
        if (!active) return;
        Layout layout = layout();
        pageIn.update();
        pageSlide.update();
        for (Animation2 pageReveal : pageReveals) pageReveal.update();
        presetSettingReveal.update();
        finishTransition.update();
        float reveal = clamp01(pageIn.get());
        float finish = closingToClickGui ? clamp01(finishTransition.get()) : 0.0f;

        if (reveal <= 0.001f) return;

        float mouseX = layout.toLocalX(rawMouseX);
        float mouseY = layout.toLocalY(rawMouseY);
        renderer.pushScale(layout.scale);
        float setupExit = closingToClickGui
                ? smoothStep(clamp01(finish / 0.62f)) : 0.0f;
        float setupOffsetY = 48.0f * setupExit;
        float exitScale = 1.0f - 0.012f * setupExit;
        float setupVisibility = closingToClickGui
                ? 1.0f - setupExit
                : 1.0f;
        renderer.pushTranslation(0.0f, setupOffsetY);
        renderer.pushScale(exitScale,
                layout.logicalX() + DESIGN_W / 2.0f,
                layout.logicalY() + DESIGN_H / 2.0f);
        renderer.pushAlpha(clamp01(alpha * reveal * setupVisibility));
        ClickGuiSurface.render(renderer, layout.logicalX(), layout.logicalY(), DESIGN_W, DESIGN_H);
        renderer.pushTranslation(layout.logicalX(), layout.logicalY());
        renderer.pushClipRect(0.0f, 0.0f, DESIGN_W, DESIGN_H);

        float slide = Math.max(0.0f, Math.min(2.0f, pageSlide.get()));
        float appearancePresence = clamp01(pageReveals[0].get());
        float configurationPresence = clamp01(pageReveals[1].get());
        float completionPresence = clamp01(pageReveals[2].get());
        float appearanceProgress = Math.min(reveal, appearancePresence);
        float appearanceOffsetX = PAGE_TRANSITION_X * (0.0f - slide);
        renderer.pushTranslation(appearanceOffsetX, 0.0f);
        renderer.pushAlpha((float) Math.sqrt(appearancePresence));
        renderHeader(renderer, appearanceProgress);
        pushContentElement(renderer, appearanceProgress, 0);
        renderPresetControls(renderer, mouseX - appearanceOffsetX, mouseY, appearanceProgress);
        popContentElement(renderer);
        pushContentElement(renderer, appearanceProgress, 1);
        renderSettings(renderer, mouseX - appearanceOffsetX, mouseY, appearanceProgress);
        popContentElement(renderer);
        pushContentElement(renderer, appearanceProgress, 2);
        renderRightSide(renderer, appearanceProgress);
        popContentElement(renderer);
        renderer.popAlpha();
        renderer.popTransform();

        float configurationOffsetX = PAGE_TRANSITION_X * (1.0f - slide);
        renderer.pushTranslation(configurationOffsetX, 0.0f);
        renderer.pushAlpha((float) Math.sqrt(configurationPresence));
        ConfigurationSetupPage.render(renderer, mouseX - configurationOffsetX, mouseY,
                configurationPresence);
        renderer.popAlpha();
        renderer.popTransform();

        float completionOffsetX = PAGE_TRANSITION_X * (2.0f - slide);
        renderer.pushTranslation(completionOffsetX, 0.0f);
        renderer.pushAlpha((float) Math.sqrt(completionPresence));
        CompletionSetupPage.render(renderer, mouseX - completionOffsetX, mouseY,
                completionPresence);
        renderer.popAlpha();
        renderer.popTransform();

        renderFixedFooter(renderer, mouseX, mouseY);

        renderer.popClipRect();
        renderer.popTransform();
        renderer.popAlpha();
        renderer.popTransform();
        renderer.popTransform();
        renderer.popTransform();

        if (closingToClickGui) {
            float clickGuiReveal = smoothStep(clamp01((finish - 0.24f) / 0.76f));
            float clickGuiOffsetY = 42.0f * (1.0f - clickGuiReveal);
            renderer.pushTranslation(0.0f, clickGuiOffsetY);
            CompactGuiRender.render(renderer, rawMouseX, rawMouseY, alpha * clickGuiReveal);
            renderer.popTransform();
            if (finish >= 0.999f) {
                completeFinishTransition();
            }
        }
    }

    private static void renderHeader(Renderer2D renderer, float progress) {
        int accent = Renderer2D.ColorUtil.getClientColor();
        MinecraftClient client = MinecraftClient.getInstance();
        String username = System.getProperty("user.name");

        pushHeaderElement(renderer, progress, 0);
        renderer.text(FontRegistry.MON, settingsX, 20.25f, 15, "e", ColorUtil.getColor(255, 65));
        popHeaderElement(renderer);
        pushHeaderElement(renderer, progress, 1);
        renderer.text(FontRegistry.SF_SEMI, 23, 20, 17,
                fitText(renderer, FontRegistry.SF_SEMI, username, 8.0f, 76.0f), ColorUtil.getColor(255, 65));
        popHeaderElement(renderer);

        pushHeaderElement(renderer, progress, 4);
        renderer.text(FontRegistry.SU_MEDIUM, settingsX, 37, 24,
                "Welcome to", ColorUtil.getColor(255, 247));
        popHeaderElement(renderer);
        pushHeaderElement(renderer, progress, 6);
        renderer.text(FontRegistry.UNBOUNDED, settingsX, 52, 21,
                "Real" + ColorFormat.color(-1) + "Client!", new int[] {ColorUtil.theme(255), ColorUtil.theme(125),ColorUtil.theme(255), ColorUtil.theme(125)}, 3);
        popHeaderElement(renderer);

        pushHeaderElement(renderer, progress, 2);
        renderer.textRight(FontRegistry.SF_SEMI, DESIGN_W - settingsX - 11, 20, 17,
                "Personalization and color", ColorUtil.getColor(255, 65));
        popHeaderElement(renderer);
        pushHeaderElement(renderer, progress, 3);
        renderer.textRight(FontRegistry.NUC, DESIGN_W - settingsX, 20.5f, 15, "g", ColorUtil.getColor(255, 65));
        popHeaderElement(renderer);
        pushHeaderElement(renderer, progress, 5);
        renderer.textRight(FontRegistry.SU_MEDIUM, DESIGN_W - settingsX, 37, 24,
                "Let's set everything up", ColorUtil.getColor(255, 248));
        popHeaderElement(renderer);
        pushHeaderElement(renderer, progress, 7);
        renderer.textRight(FontRegistry.SU_MEDIUM, DESIGN_W - settingsX, 52, 24,
                "to your taste.", ColorUtil.getColor(255, 248));
        popHeaderElement(renderer);
    }

    private static void renderPresetControls(Renderer2D renderer, float mouseX, float mouseY,
                                             float progress) {
        int accent = Renderer2D.ColorUtil.getClientColor();
        boolean presetSelected = !ClickGui.appearancePreset.is("Кастом");
        boolean presetHovered = contains(mouseX, mouseY,
                presetButtonX, presetButtonY, presetButtonWidth, presetButtonHeight);
        boolean customHovered = contains(mouseX, mouseY,
                customButtonX, customButtonY, customButtonWidth, customButtonHeight);
        presetHover.update();
        customHover.update();
        presetHover.run(presetHovered ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT, true);
        customHover.run(customHovered ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT, true);

        pushBodyElement(renderer, progress, 0);
        renderer.rect(presetButtonX, presetButtonY, presetButtonWidth, presetButtonHeight, 5.0f,
                presetSelected ? ColorUtil.replAlpha(accent, 225)
                        : ColorUtil.getColor(255, 255, 255, (int) (8 + presetHover.get() * 8)));
        renderer.rectOutline(presetButtonX, presetButtonY, presetButtonWidth, presetButtonHeight, 5.0f,
                ColorUtil.getColor(255, 255, 255, presetSelected ? 22 : 7), 0.5f);
        renderer.text(FontRegistry.NUC, presetButtonX + 13.5f, presetButtonY + 13.5f, 14, "h",
                ColorUtil.getColor(255, presetSelected ? 236 : 95));
        renderer.textCenter(FontRegistry.SU_MEDIUM, presetButtonX + presetButtonWidth / 2f + 3, presetButtonY + 13.5f, 14,
                "Preset", ColorUtil.getColor(255, presetSelected ? 240 : 95));
        popBodyElement(renderer);

        boolean customSelected = !presetSelected;
        pushBodyElement(renderer, progress, 1);
        renderer.rect(customButtonX, customButtonY, customButtonWidth, customButtonHeight, 5.0f,
                customSelected ? ColorUtil.replAlpha(accent, 235)
                        : ColorUtil.getColor(255, 255, 255, (int) (8 + customHover.get() * 8)));
        renderer.rectOutline(customButtonX, customButtonY, customButtonWidth, customButtonHeight, 5.0f,
                ColorUtil.getColor(255, 255, 255, customSelected ? 22 : 7), 0.5f);
        renderer.text(FontRegistry.MON, customButtonX + 13.5f, customButtonY + 14, 14, "h",
                ColorUtil.getColor(255, customSelected ? 236 : 95));
        renderer.textCenter(FontRegistry.SU_MEDIUM, customButtonX + customButtonWidth / 2f + 3, customButtonY + 13.5f, 14,
                "Custom", ColorUtil.getColor(255, customSelected ? 236 : 95));
        popBodyElement(renderer);

    }

    private static void renderSettings(Renderer2D renderer, float mouseX, float mouseY,
                                       float progress) {
        int accent = Renderer2D.ColorUtil.getClientColor();
        renderer.rect(dividerX, dividerY, dividerWidth, dividerHeight,
                dividerWidth / 2.0f, ColorUtil.replAlpha(accent, 235));
        settingsScroll.update();
        updateSettingsScrollBounds(renderer);

        renderer.pushClipRect(settingsX - settingsClipPadding, settingsY,
                settingsWidth + settingsClipPadding * 2.0f, settingsHeight);
        float cursor = settingsY + settingsScroll.getScroll();
        float presetReveal = clamp01(presetSettingReveal.get());
        if (presetReveal > 0.001f) {
            float presetHeight = CompactGuiRenderSetting.getSettingHeight(
                    renderer, ClickGui.appearancePreset, settingsWidth);
            renderer.pushTranslation(0.0f, (1.0f - presetReveal) * 10.0f);
            renderer.pushAlpha(presetReveal);
            pushBodyElement(renderer, progress, 0);
            CompactGuiRenderSetting.renderSetting(
                    renderer, ClickGui.appearancePreset,
                    settingsX, cursor, settingsWidth,
                    Math.round(mouseX), Math.round(mouseY), 0, 0, 0, 0, 0, 1.0f);
            popBodyElement(renderer);
            renderer.popAlpha();
            renderer.popTransform();
            cursor += (presetHeight + settingGap) * presetReveal;
        }
        int settingOrder = 1;
        for (int i = 0; i < SETTINGS.length; i++) {
            Setting<?> setting = SETTINGS[i];
            float height = CompactGuiRenderSetting.getSettingHeight(
                    renderer, setting, settingsWidth);
            if (cursor + height >= settingsY && cursor <= settingsY + settingsHeight) {
                pushBodyElement(renderer, progress, settingOrder);
                CompactGuiRenderSetting.renderSetting(
                        renderer, setting,
                        settingsX, cursor, settingsWidth,
                         Math.round(mouseX), Math.round(mouseY), 0,0,0,0,0, 1.0f);
                popBodyElement(renderer);
            }
            cursor += height + setting.getLayoutGap(settingGap);
            settingOrder++;
        }
        renderer.popClipRect();
    }

    private static void renderRightSide(Renderer2D renderer, float progress) {
        MusicHudData.Snapshot song = MusicHudData.get();
        int accent = Renderer2D.ColorUtil.getClientColor();
        pushBodyElement(renderer, progress, 0);
        renderWaveform(renderer, 283.0f, 109.0f, accent, song.playing());
        popBodyElement(renderer);

        float artX = 212.5f;
        float artY = 135.0f;
        float artSize = 29.0f;
        pushBodyElement(renderer, progress, 1);
        renderer.rect(artX - 2.5f, artY - 2.5f, artSize + 5.0f, artSize + 5.0f, 6.5f,
                ColorUtil.getColor(255, 255, 255, 7));
        Identifier artwork = song.artwork();
        if (artwork != null) {
            renderer.drawImage(artwork, artX, artY, artSize, artSize, -1, false, 5.0f);
        } else {
            renderer.gradient(artX, artY, artSize, artSize, 5.0f,
                    ColorUtil.replAlpha(accent, 86), ColorUtil.replAlpha(accent, 34),
                    ColorUtil.replAlpha(accent, 20), ColorUtil.replAlpha(accent, 60));
            renderer.textCenter(FontRegistry.MON, artX + artSize / 2.0f, artY + 19.5f,
                    12.0f, "♫", ColorUtil.getColor(255, 225));
        }
        renderer.rectOutline(artX, artY, artSize, artSize, 5.0f,
                ColorUtil.getColor(255, 255, 255, 18), 0.55f);
        popBodyElement(renderer);

        String title = song.available() ? song.title() : "nyan.mp3 – Этой весной";
        String artist = song.available() && song.artist() != null && !song.artist().isBlank()
                ? song.artist() : "";
        pushBodyElement(renderer, progress, 2);
        renderer.text(FontRegistry.SU_MEDIUM, musicTextX, musicHeaderY, 19,
                "Now playing:", ColorUtil.getColor(255, 248));
        popBodyElement(renderer);
        String trackLine = artist.isEmpty() ? title : title + " – " + artist;
        pushBodyElement(renderer, progress, 3);
        renderScrollingTrackLine(renderer, trackLine, ColorUtil.replAlpha(accent, 246));
        popBodyElement(renderer);
    }

    private static void renderScrollingTrackLine(Renderer2D renderer, String text, int color) {
        String safeText = text == null ? "" : text;
        long now = System.currentTimeMillis();
        if (!safeText.equals(displayedTrackLine)) {
            displayedTrackLine = safeText;
            trackLineStartedAt = now;
        }

        float textWidth = renderer.measureText(
                FontRegistry.SU_MEDIUM, safeText, musicTrackFontSize).width;
        float overflow = Math.max(0.0f, textWidth - musicTrackAreaWidth);
        float offset = marqueeOffset(overflow, now - trackLineStartedAt);
        renderer.pushClipRect(
                musicTextX, musicTrackY - musicTrackFontSize - 2.0f,
                musicTrackAreaWidth, musicTrackFontSize + 6.0f);
        renderer.text(FontRegistry.SU_MEDIUM,
                musicTextX - offset, musicTrackY, musicTrackFontSize, safeText, color);
        renderer.popClipRect();
    }

    private static float marqueeOffset(float overflow, long elapsedMs) {
        if (overflow <= 0.0f || elapsedMs < 800L) return 0.0f;
        float travelMs = Math.max(1.0f, overflow / 24.0f * 1000.0f);
        float phase = (elapsedMs - 800L) % (travelMs * 2.0f + 1600.0f);
        if (phase < travelMs) return overflow * phase / travelMs;
        if (phase < travelMs + 800.0f) return overflow;
        if (phase < travelMs * 2.0f + 800.0f) {
            return overflow * (1.0f - (phase - travelMs - 800.0f) / travelMs);
        }
        return 0.0f;
    }

    private static void renderWaveform(Renderer2D renderer, float centerX, float centerY,
                                       int accent, boolean playing) {
        float[] baseHeights = {3.5f, 8.0f, 14.0f, 22.0f, 28.0f, 22.0f, 14.0f, 8.0f, 3.5f};
        float gap = 1.7f;
        float barW = 2.4f;
        float totalW = baseHeights.length * barW + (baseHeights.length - 1) * gap;
        double time = System.currentTimeMillis() / 240.0;
        for (int i = 0; i < baseHeights.length; i++) {
            float pulse = playing ? 0.82f + (float) Math.abs(Math.sin(time + i * 0.71)) * 0.18f : 0.92f;
            float height = baseHeights[i] * pulse;
            float x = centerX - totalW / 2.0f + i * (barW + gap);
            renderer.rect(x, centerY - height / 2.0f, barW, height, 1.2f,
                    ColorUtil.replAlpha(accent, 245));
        }
    }

    private static void renderFooter(Renderer2D renderer, float mouseX, float mouseY) {
        boolean hovered = contains(mouseX, mouseY,
                continueButtonX, continueButtonY, continueButtonWidth, continueButtonHeight);
        continueHover.update();
        continueHover.run(hovered ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT, true);
        int nextAlpha = (int) (65 + continueHover.get() * 95);
        renderer.textRight(FontRegistry.SF_MEDIUM,
                continueButtonX + continueButtonWidth - continueButtonTextRightPadding,
                continueButtonY + continueButtonTextOffsetY, 14,
                "Continue →", ColorUtil.getColor(255, nextAlpha));
    }

    private static void renderFixedFooter(Renderer2D renderer, float mouseX, float mouseY) {
        int accent = Renderer2D.ColorUtil.getClientColor();
        float slide = Math.max(0.0f, Math.min(2.0f, (float) pageSlide.get()));

        for (int i = 0; i < 3; i++) {
            renderer.rect(16.0f + i * 128.0f, 250.0f, 120.0f, 3.0f, 1.1f,
                    ColorUtil.getColor(255, 255, 255, 7));
        }

        float activeBarX = 16.0f + slide * 128.0f;
        renderer.shadow(activeBarX, 250.0f, 120.0f, 3.0f, 3, 15, 0.5f,
                ColorUtil.replAlpha(accent, 35));
        renderer.rect(activeBarX, 250.0f, 120.0f, 3.0f, 1.1f,
                ColorUtil.replAlpha(accent, 245));

        for (int i = 0; i < FOOTER_LABELS.length; i++) {
            float presence = pagePresence(slide, i);
            renderer.pushTranslation(0.0f, (i - slide) * 7.0f);
            renderer.pushAlpha(presence);
            renderer.text(FontRegistry.SU_MEDIUM, 16.0f, 242.0f, 16.0f,
                    FOOTER_LABELS[i], ColorUtil.getColor(255, 248));
            renderer.popAlpha();
            renderer.popTransform();
        }

        for (int page = 0; page < 3; page++) {
            float navigationPresence = pagePresence(slide, page);
            if (navigationPresence <= 0.001f) continue;
            float navigationEase = 1.0f - (float) Math.pow(1.0f - navigationPresence, 3.0f);
            renderer.pushTranslation(0.0f, (1.0f - navigationEase) * 8.0f);
            renderer.pushAlpha(navigationPresence);
            if (page == 2) {
                CompletionSetupPage.renderFooter(renderer, mouseX, mouseY);
            } else if (page == 1) {
                ConfigurationSetupPage.renderFooter(renderer, mouseX, mouseY);
            } else {
                renderFooter(renderer, mouseX, mouseY);
            }
            renderer.popAlpha();
            renderer.popTransform();
        }
    }

    private static void applyPreset(int preset) {
        switch (preset) {
            case 1 -> applyAppearance(0.84, 0.20, false, 0.06, false, 1.0, "Белый");
            case 2 -> applyAppearance(0.70, 0.30, true, 0.30, true, 1.0, "Лаванда");
            case 3 -> applyAppearance(0.58, 0.75, true, 0.26, true, 1.05, "Розовый");
            default -> {
            }
        }
    }

    private static void applyAppearance(double alpha, double rounding, boolean blur, double blurStrength,
                                        boolean shadow, double scale, String color) {
        ClickGui.guiAlpha.setValue(alpha);
        ClickGui.hudAlpha.setValue(alpha);
        ClickGui.interfaceRounding.setValue(rounding);
        ClickGui.blur.set(blur);
        ClickGui.blurGui.set(blur);
        ClickGui.setupBlurStrength.setValue(blurStrength);
        ClickGui.shadowGUI.set(shadow);
        ClickGui.hudShadow.set(shadow);
        ClickGui.guiScale.setValue(scale);
        setMode(ClickGui.clientColor, color);
        applyClientColor(color);
        syncLegacyBlur();
    }

    private static void syncLegacyBlur() {
        double engineStrength = ClickGui.setupBlurStrength.get() / 0.3 * 45.0;
        ClickGui.blurStrengthGui.setValue(engineStrength);
        ClickGui.blurStrengthHud.setValue(engineStrength);
    }

    private static void selectCustomPreset() {
        if (!ClickGui.appearancePreset.is("Кастом")) setMode(ClickGui.appearancePreset, "Кастом");
    }

    private static void applyClientColor(String color) {
        ClickGui.useThemeColors();
        Theme theme = switch (color) {
            case "Синий" -> Theme.Blue;
            case "Красный" -> Theme.Red;
            case "Зелёный" -> Theme.Green;
            case "Розовый" -> Theme.Pink;
            case "Белый" -> Theme.White;
            default -> Theme.Lavender;
        };
        try {
            if (Vesence.get != null && Vesence.get.manager != null) {
                ThemeModule module = (ThemeModule) Vesence.get.manager.get(ThemeModule.class);
                if (module != null && module.theme != null) module.theme.set(theme);
            }
            if (Vesence.get != null && Vesence.get.guiManager != null) Vesence.get.guiManager.setGuiTheme(theme);
        } catch (Throwable ignored) {
        }
    }

    private static void syncColorSettingFromTheme() {
        Theme theme = ThemeModule.getCurrentTheme();
        String color = switch (theme) {
            case Blue, Sky, GradientBlue -> "Синий";
            case Red, Crimson -> "Красный";
            case Green, Green2, GradientGreen -> "Зелёный";
            case Pink, Rose, Rose2, GradientPink -> "Розовый";
            case White, Ice -> "Белый";
            default -> "Лаванда";
        };
        setMode(ClickGui.clientColor, color);
    }

    private static void setMode(ModeSetting setting, String value) {
        int index = setting.modes.indexOf(value);
        if (index < 0) return;
        setting.index = index;
        setting.currentMode = setting.modes.get(index);
    }

    private static void showPage(int page) {
        int targetPage = Math.max(0, Math.min(2, page));
        if (targetPage == currentPage) return;
        int previousPage = currentPage;
        pageReveals[previousPage].update();
        pageReveals[targetPage].update();
        pageReveals[previousPage].run(0.0, 0.72, Easings.SINE_BOTH, false);
        pageReveals[targetPage].run(1.0, 1.02, Easings.SINE_BOTH, false);
        currentPage = targetPage;
        setPresetSettingOpen(false);
        ClickGui.clientColor.opened = false;
        if (GuiScreen.editingSliderSetting != null) {
            CompactGuiMouseClickedSetting.commitSliderEdit(GuiScreen.editingSliderSetting);
        }
        mouseReleased();
        if (targetPage == 2) CompletionSetupPage.onShown();

        pageSlide.run(targetPage, 1.06, Easings.SINE_BOTH, false);
    }

    private static void setPresetSettingOpen(boolean open) {
        float target = open ? 1.0f : 0.0f;
        if (presetPopupOpen == open
                && Math.abs(presetSettingReveal.getToValue() - target) < 0.0001) return;
        presetSettingReveal.update();
        presetPopupOpen = open;
        ClickGui.appearancePreset.opened = open;
        presetSettingReveal.run(target, open ? 0.42 : 0.30, Easings.SINE_BOTH, false);
    }

    private static void finish(boolean rememberCompletion) {
        if (closingToClickGui) return;
        if (GuiScreen.editingSliderSetting != null) {
            CompactGuiMouseClickedSetting.commitSliderEdit(GuiScreen.editingSliderSetting);
        }
        mouseReleased();
        saveSettings();
        if (Vesence.get != null && Vesence.get.guiManager != null) {
            Vesence.get.guiManager.markSetupCompleted(rememberCompletion ? SETUP_VERSION : "");
        }
        closingToClickGui = true;
        CompactGuiScreen.snapGuiScale(ClickGui.guiScale.get());
        finishTransition.set(0.0);
        finishTransition.run(1.0, 0.78, Easings.CUBIC_BOTH, false);
    }

    private static void completeFinishTransition() {
        active = false;
        closingToClickGui = false;
    }

    private static void saveSettings() {
        if (Vesence.get != null && Vesence.get.configManager != null) Vesence.get.configManager.autoSave();
    }

    private static Object settingValue(Setting<?> setting) {
        if (setting instanceof BooleanSetting booleanSetting) return booleanSetting.get();
        if (setting instanceof SliderSetting sliderSetting) return sliderSetting.current;
        if (setting instanceof ModeSetting modeSetting) return modeSetting.currentMode;
        return null;
    }

    private static boolean settingValueChanged(Setting<?> setting, Object before) {
        Object after = settingValue(setting);
        return before == null ? after != null : !before.equals(after);
    }

    private static void onSettingChanged(Setting<?> setting) {
        if (setting == ClickGui.setupBlurStrength) syncLegacyBlur();
        if (setting == ClickGui.clientColor) applyClientColor(ClickGui.clientColor.currentMode);
        selectCustomPreset();
        saveSettings();
    }

    private static float contentHeight(Renderer2D renderer) {
        float result = 0.0f;
        float presetReveal = clamp01(presetSettingReveal.get());
        if (presetReveal > 0.001f) {
            result += (CompactGuiRenderSetting.getSettingHeight(
                    renderer, ClickGui.appearancePreset, settingsWidth) + settingGap) * presetReveal;
        }
        for (int i = 0; i < SETTINGS.length; i++) {
            Setting<?> setting = SETTINGS[i];
            result += CompactGuiRenderSetting.getSettingHeight(
                    renderer, setting, settingsWidth)
                    + setting.getLayoutGap(settingGap);
        }
        return result + (SETTINGS.length > 0 ? 4.5f : 0.0f);
    }

    private static void updateSettingsScrollBounds(Renderer2D renderer) {
        float height = contentHeight(renderer);
        settingsScroll.setMax(height, settingsHeight);
        settingsScroll.setEnabled(height > settingsHeight);
    }

    static String fitText(Renderer2D renderer, FontObject font, String text, float size, float width) {
        if (text == null || text.isEmpty()) return "";
        if (renderer.measureText(font, text, size).width <= width) return text;
        int low = 0;
        int high = text.length();
        while (low < high) {
            int middle = (low + high + 1) >>> 1;
            String candidate = text.substring(0, middle).stripTrailing() + "…";
            if (renderer.measureText(font, candidate, size).width <= width) low = middle;
            else high = middle - 1;
        }
        return text.substring(0, low).stripTrailing() + "…";
    }

    private static Layout layout() {
        MinecraftClient client = MinecraftClient.getInstance();
        float screenW = client != null && client.getWindow() != null
                ? client.getWindow().getScaledWidth() : DESIGN_W + 12.0f;
        float screenH = client != null && client.getWindow() != null
                ? client.getWindow().getScaledHeight() : DESIGN_H + 12.0f;
        float requestedScale = inputScaleFrozen ? frozenInputScale : ClickGui.guiScale.get().floatValue();
        float maxFitScale = Math.min((screenW - 12.0f) / DESIGN_W, (screenH - 12.0f) / DESIGN_H);
        float scale = Math.max(0.35f, Math.min(requestedScale, maxFitScale));
        float width = DESIGN_W * scale;
        float height = DESIGN_H * scale;
        return new Layout((screenW - width) / 2.0f, (screenH - height) / 2.0f, scale);
    }

    private static float clamp01(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    private static float smoothStep(float value) {
        float t = clamp01(value);
        return t * t * (3.0f - 2.0f * t);
    }

    static float pagePresence(float slide, int page) {
        float linear = clamp01(1.0f - Math.abs(slide - page));
        return linear * linear * (3.0f - 2.0f * linear);
    }

    static void pushHeaderElement(Renderer2D renderer, float progress, int order) {
        float delayed = clamp01((progress - order * 0.065f) / 0.50f);
        float eased = delayed * delayed * (3.0f - 2.0f * delayed);
        renderer.pushTranslation(0.0f, -(1.0f - eased) * 22.0f);
        renderer.pushAlpha(eased);
    }

    static void popHeaderElement(Renderer2D renderer) {
        renderer.popAlpha();
        renderer.popTransform();
    }

    static void pushContentElement(Renderer2D renderer, float progress, int order) {
        float delayed = clamp01((progress - order * 0.14f) / 0.72f);
        float eased = delayed * delayed * (3.0f - 2.0f * delayed);
        renderer.pushTranslation(0.0f, (1.0f - eased) * 22.0f);
        renderer.pushAlpha(eased);
    }

    static void popContentElement(Renderer2D renderer) {
        renderer.popAlpha();
        renderer.popTransform();
    }

    static void pushBodyElement(Renderer2D renderer, float progress, int order) {
        float delayed = clamp01((progress - order * 0.045f) / 0.44f);
        float eased = delayed * delayed * (3.0f - 2.0f * delayed);
        renderer.pushTranslation(0.0f, (1.0f - eased) * 18.0f);
        renderer.pushAlpha(eased);
    }

    static void popBodyElement(Renderer2D renderer) {
        renderer.popAlpha();
        renderer.popTransform();
    }

    private static boolean contains(float mouseX, float mouseY, float x, float y,
                                    float width, float height) {
        return mouseX >= x && mouseX <= x + width
                && mouseY >= y && mouseY <= y + height;
    }
    private record Layout(float x, float y, float scale) {
        private float logicalX() {
            return x / scale;
        }

        private float logicalY() {
            return y / scale;
        }

        private float toLocalX(double rawX) {
            return (float) ((rawX - x) / Math.max(0.0001f, scale));
        }

        private float toLocalY(double rawY) {
            return (float) ((rawY - y) / Math.max(0.0001f, scale));
        }
    }

}
