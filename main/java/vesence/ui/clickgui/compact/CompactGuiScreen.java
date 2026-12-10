package vesence.ui.clickgui.compact;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import vesence.module.api.Category;
import vesence.module.api.Module;
import vesence.module.impl.misc.ClickGui;
import vesence.utils.math.ScrollUtil;
import vesence.utils.render.math.animation.anim.util.Animation2;
import vesence.utils.render.math.animation.anim.util.Easings;

import java.util.*;

@Environment(EnvType.CLIENT)
public class CompactGuiScreen {

    public static final float BASE_GUI_W = 430f;
    public static final float MAX_RESIZABLE_GUI_W = 760f;
    public static float GUI_W = BASE_GUI_W;
    public static final float GUI_H = 290;
    public static final float ROUNDING = 8;

    public static boolean remoteRender;

    public static final float LEFT_PANEL_W = 105;
    public static final float LEFT_PANEL_GAP = 4;
    public static final float LEFT_SEARCH_H = 20;
    public static final float LEFT_SEARCH_SECTION_GAP = 12.0f;
    public static final float LEFT_CATEGORY_H = 21.5F;
    public static final float LEFT_CATEGORY_GAP = 1f;
    public static final float LEFT_CATEGORY_SECTION_GAP = 14.0f;
    public static final float LEFT_CATEGORY_ICON_SIZE = 12;
    public static final float LEFT_CATEGORY_ICON_FONT = 12;
    public static final float LEFT_CATEGORY_NAME_FONT = 10;
    public static final float LEFT_PADDING = 3;

    public static float RIGHT_PANEL_W =
            GUI_W - LEFT_PANEL_W - LEFT_PANEL_GAP * 2;
    public static final float MODULE_COL_GAP = 4;
    public static final float MODULE_SETTINGS_GAP = 8;
    public static final float MODULE_SETTINGS_HEADER_H = 24;
    public static final float MODULE_ROW_GAP = 4;
    public static final float MODULE_CARD_MIN_H = 32;
    public static final float MODULE_CARD_PADDING = 5;
    public static final float MODULE_NAME_FONT = 13;
    public static final float MODULE_DESC_FONT = 12;
    public static final float MODULE_BIND_FONT = 9;
    public static final float MODULE_DIVIDER_GAP = 3;

    public static final float SEARCH_W = LEFT_PANEL_W - LEFT_PADDING * 2 + 12;
    public static final float SEARCH_FONT = 12;

    public static final float BRAND_H = 18;
    public static final float BRAND_FONT = 8;

    public static final float TOOLTIP_W = 140;
    public static final float TOOLTIP_MAX_H = 60;
    public static final float TOOLTIP_FONT_SIZE = 9;
    public static final float TOOLTIP_PAD = 4;

    public static float x, y;
    public static Category selectedCategory = Category.COMBAT;
    public static Module selectedModule = null;
    public static String searchText = "";
    public static boolean searchActive = false;

    public static boolean searchSelectAll = false;
    public static int currentMouseX, currentMouseY;

    public static double guiScale = 1.0;
    public static double guiScaleTarget = 1.0;
    public static final Animation2 guiScaleAnim = new Animation2();
    private static boolean guiScaleInit = false;
    private static final Animation2 guiWidthAnimation =
            new Animation2();
    private static boolean guiWidthInitialized;
    private static float resizableGuiWidth = BASE_GUI_W;
    private static boolean widthResizing;
    private static boolean blockedWidthResize;
    private static double widthResizeStartMouseX;
    private static float widthResizeStartWidth;
    private static float widthResizeAnchorRight;
    private static boolean widthResizeAnchorSettling;
    private static float horizontalOffset;
    private static long resizeWarningStartedAt;
    private static long resizeWarningLastAttemptAt;
    private static final float VIEWPORT_MARGIN = 6.0f;
    private static final float SURFACE_EFFECT_PADDING = 12.0f;

    public static double fitScaleToViewport(double requested, float viewportWidth, float viewportHeight) {
        double safeRequested = Math.max(0.0001, requested);
        float availableWidth = Math.max(1.0f, viewportWidth - VIEWPORT_MARGIN * 2.0f);
        float availableHeight = Math.max(1.0f, viewportHeight - VIEWPORT_MARGIN * 2.0f);
        float surfaceWidth = GUI_W + SURFACE_EFFECT_PADDING * 2.0f;
        float surfaceHeight = APPLE_WARP_HEIGHT + SURFACE_EFFECT_PADDING * 2.0f;
        double maxFit = Math.min(availableWidth / surfaceWidth, availableHeight / surfaceHeight);
        return Math.max(0.0001, Math.min(safeRequested, maxFit));
    }

    public static float getViewportSafeY(float viewportHeight, double scale) {
        float safeScale = (float) Math.max(0.0001, scale);
        float baseY = viewportHeight * 0.5f - GUI_H * 0.5f;
        float pivotY = baseY + GUI_H * 0.5f;
        float top = pivotY + (baseY - SURFACE_EFFECT_PADDING - pivotY) * safeScale;
        float bottom = pivotY
                + (baseY + APPLE_WARP_HEIGHT + SURFACE_EFFECT_PADDING - pivotY) * safeScale;
        float shift = 0.0f;
        float maxBottom = viewportHeight - VIEWPORT_MARGIN;
        if (bottom > maxBottom) {
            shift -= bottom - maxBottom;
        }
        if (top + shift < VIEWPORT_MARGIN) {
            shift += VIEWPORT_MARGIN - (top + shift);
        }
        return baseY + shift;
    }

    public static void setGuiScaleTarget(double target) {
        target = Math.max(0.0001, target);
        if (!guiScaleInit) {
            guiScaleInit = true;
            guiScaleTarget = target;
            guiScale = target;
            guiScaleAnim.set(target);
            return;
        }
        if (Math.abs(target - guiScaleTarget) > 1.0E-6) {
            guiScaleTarget = target;
            guiScaleAnim.run(target, 0.3, vesence.utils.render.math.animation.anim.util.Easings.CUBIC_OUT);
        }
        guiScaleAnim.update();
        guiScale = guiScaleAnim.get();
    }

    public static void snapGuiScale(double target) {
        target = Math.max(0.0001, target);
        guiScaleInit = true;
        guiScaleTarget = target;
        guiScale = target;
        guiScaleAnim.set(target);
    }

    public static vesence.module.api.setting.impl.SliderSetting scrollCapturedSlider = null;
    public static long scrollCaptureTime = 0L;
    public static final long SCROLL_CAPTURE_WINDOW_MS = 400L;

    private static boolean scaleFrozen = false;
    private static double frozenScale = 1.0;

    public static void freezeScale() {
        if (!scaleFrozen) {
            scaleFrozen = true;
            frozenScale = guiScale;
        }
    }

    public static void unfreezeScale() {
        scaleFrozen = false;
    }

    private static double activeScale() {
        return Math.max(0.0001, scaleFrozen ? frozenScale : guiScale);
    }

    public static float toGuiX(double rawX) {
        return toGuiX(rawX, y + GUI_H / 2f);
    }

    public static void updateGuiWidth() {
        float target = getTargetGuiWidth();
        if (!guiWidthInitialized) {
            guiWidthInitialized = true;
            GUI_W = target;
            guiWidthAnimation.set(target);
        } else {
            guiWidthAnimation.update();
            if (Math.abs(
                    guiWidthAnimation.getToValue()
                            - target) > 0.001) {
                guiWidthAnimation.run(
                        target, widthResizing ? 0.10 : 0.26,
                        Easings.CUBIC_OUT);
            }
            GUI_W = guiWidthAnimation.get();
        }
        RIGHT_PANEL_W =
                GUI_W - LEFT_PANEL_W
                        - LEFT_PANEL_GAP * 2f;
    }

    public static boolean isWidthResizeLocked() {
        if (!searchText.isEmpty()) return false;
        return isThemeVisuallySelected() || isClientVisuallySelected()
;
    }

    private static float getTargetGuiWidth() {
        return isWidthResizeLocked()
                ? BASE_GUI_W
                : resizableGuiWidth;
    }

    public static void beginWidthResize(double rawMouseX) {
        widthResizing = true;
        blockedWidthResize = false;
        widthResizeStartMouseX = rawMouseX;
        widthResizeStartWidth = GUI_W;
        resizableGuiWidth = GUI_W;
        widthResizeAnchorRight = x + GUI_W;
        widthResizeAnchorSettling = true;
        freezeScale();
    }

    public static void beginBlockedWidthResize() {
        blockedWidthResize = true;
        widthResizing = false;
        pulseResizeWarning();
        vesence.utils.render.utils.SoundUtil.playUi(
                "no-settings", 0.24f, 0.82f, 450L);
    }

    public static boolean updateWidthResize(double rawMouseX) {
        if (blockedWidthResize) {
            pulseResizeWarning();
            return true;
        }
        if (!widthResizing) return false;
        float viewportWidth = MinecraftClient.getInstance().getWindow().getScaledWidth();
        float maxWidth = Math.max(BASE_GUI_W,
                Math.min(MAX_RESIZABLE_GUI_W,
                        viewportWidth / (float) activeScale() - VIEWPORT_MARGIN * 2.0f));
        float delta = (float) ((widthResizeStartMouseX - rawMouseX) / activeScale());
        resizableGuiWidth = Math.max(BASE_GUI_W,
                Math.min(maxWidth, widthResizeStartWidth + delta));
        return true;
    }

    public static boolean endWidthResize() {
        boolean handled = widthResizing || blockedWidthResize;
        widthResizing = false;
        blockedWidthResize = false;
        unfreezeScale();
        return handled;
    }

    public static boolean isWidthResizeAnchored() {
        return widthResizing || widthResizeAnchorSettling;
    }

    public static float resolveGuiX(float centeredX) {
        if (isWidthResizeAnchored()) {
            float anchoredX = widthResizeAnchorRight - GUI_W;
            if (!widthResizing && Math.abs(GUI_W - getTargetGuiWidth()) < 0.35f) {
                horizontalOffset = anchoredX - centeredX;
                widthResizeAnchorSettling = false;
            }
            return anchoredX;
        }
        if (Math.abs(horizontalOffset) > 0.05f) {
            horizontalOffset *= 0.78f;
        } else {
            horizontalOffset = 0.0f;
        }
        return centeredX + horizontalOffset;
    }

    private static void pulseResizeWarning() {
        long now = System.currentTimeMillis();
        if (resizeWarningStartedAt == 0L || now - resizeWarningLastAttemptAt > 420L) {
            resizeWarningStartedAt = now;
        }
        resizeWarningLastAttemptAt = now;
    }

    public static float getResizeShakeOffset() {
        long now = System.currentTimeMillis();
        long sinceAttempt = now - resizeWarningLastAttemptAt;
        if (resizeWarningLastAttemptAt == 0L || sinceAttempt >= 620L) return 0.0f;
        float decay = 1.0f - Math.max(0.0f, sinceAttempt - 120.0f) / 500.0f;
        decay = Math.max(0.0f, Math.min(1.0f, decay));
        return (float) Math.sin((now - resizeWarningStartedAt) * 0.036) * 3.8f * decay;
    }

    public static float getResizeWarningProgress() {
        long sinceAttempt = System.currentTimeMillis() - resizeWarningLastAttemptAt;
        if (resizeWarningLastAttemptAt == 0L || sinceAttempt >= 620L) return 0.0f;
        if (sinceAttempt <= 100L) return 1.0f;
        return 1.0f - (sinceAttempt - 100.0f) / 520.0f;
    }

    public static float toGuiX(double rawX, double rawY) {
        float cx = x + GUI_W / 2f;
        float sourceX = (float) rawX;
        float sourceY = inverseWindowWarpY((float) rawY);
        if (isAppleWindowAnimationActive()) {
            float widthScale = getWindowWarpWidthScale(sourceY);
            sourceX = cx + ((float) rawX - cx) / Math.max(0.0001f, widthScale);
        }
        return cx + (sourceX - cx) / (float) activeScale();
    }

    public static float toGuiY(double rawY) {
        float cy = y + GUI_H / 2f;
        float sourceY = inverseWindowWarpY((float) rawY);
        return cy + (sourceY - cy) / (float) activeScale();
    }

    public static boolean themeSelected = false;
    public static final Animation2 themeHoverAnim = new Animation2();
    public static final Animation2 themeSelectAnim = new Animation2();
    public static final Map<vesence.module.Theme, Animation2> themeCellAnims = new HashMap<>();

    public static boolean clientSelected = false;
    public static final Animation2 clientHoverAnim = new Animation2();
    public static final Animation2 clientSelectAnim = new Animation2();
    public static final ScrollUtil clientScroll = new ScrollUtil().setAnimation(0.4, Easings.BACK_OUT);

    public enum UtilityTab { DISPLAY, THEME, CLIENT }
    public enum SidebarTab { }
    public enum MainView { MODULES }
    public enum BottomTab { DISPLAY, MODULES, THEME, SETTINGS }
    public static MainView mainView = MainView.MODULES;
    public static final Animation2 mainViewAnim = new Animation2();
    private static final boolean BOTTOM_TAB_TRANSITIONS_ENABLED = true;
    private static Category lastModuleCategory = Category.COMBAT;

    public static void selectMainView(MainView view) {
        if (view == null) return;
        double target = 0.0;
        if (view == mainView && Math.abs(mainViewAnim.getToValue() - target) < 1.0E-6) return;

        rememberVisibleProgress();
        rememberSettingsProgress();
        mainView = view;
        if (BOTTOM_TAB_TRANSITIONS_ENABLED) {
            mainViewAnim.update();
            mainViewAnim.run(target, 0.28, Easings.CUBIC_OUT);
        } else {
            mainViewAnim.set(target);
        }
    }

    public static BottomTab getActiveBottomTab() {
        if (searchActive || !searchText.isEmpty()) return BottomTab.MODULES;
        if (isThemeVisuallySelected()) return BottomTab.THEME;
        if (isClientVisuallySelected()) return BottomTab.SETTINGS;
        if (isCategoryVisuallySelected(Category.DISPLAY)) return BottomTab.DISPLAY;
        return BottomTab.MODULES;
    }

    public static void selectBottomTab(BottomTab tab) {
        if (tab == null) return;
        boolean transientSearch = searchActive || !searchText.isEmpty();
        if (tab == getActiveBottomTab() && !transientSearch) return;
        rememberVisibleProgress();
        rememberSettingsProgress();
        searchActive = false;
        searchSelectAll = false;
        searchText = "";

        pendingCategory = null;
        pendingThemeTab = false;
        pendingClientTab = false;
        pendingSidebarTab = null;
        moduleFadingOut = false;
        closeModuleSettingsImmediately();

        switch (tab) {
            case DISPLAY -> {
                animateMainView(MainView.MODULES);
                selectCategoryImmediately(Category.DISPLAY);
            }
            case MODULES -> {
                animateMainView(MainView.MODULES);
                selectCategoryImmediately(lastModuleCategory);
            }
            case THEME -> {
                animateMainView(MainView.MODULES);
                themeSelected = true;
                clientSelected = false;
                sidebarTabSelected = null;
                categoryIndicatorY.set(getThemeYOffset());
            }
            case SETTINGS -> {
                animateMainView(MainView.MODULES);
                clientSelected = true;
                themeSelected = false;
                sidebarTabSelected = null;
                categoryIndicatorY.set(getClientYOffset());
            }
        }
        restoreProgressForCurrentView();
        beginModuleListAppearance();
    }

    private static void animateMainView(MainView view) {
        double target = 0.0;
        mainView = view;
        mainViewAnim.update();
        if (BOTTOM_TAB_TRANSITIONS_ENABLED) {
            mainViewAnim.run(target, 0.24, Easings.CUBIC_OUT);
        } else {
            mainViewAnim.set(target);
        }
    }

    private static void selectCategoryImmediately(Category category) {
        if (category == null) return;
        selectedCategory = category;
        if (category != Category.DISPLAY) {
            lastModuleCategory = category;
        }
        themeSelected = false;
        clientSelected = false;
        sidebarTabSelected = null;
        categoryIndicatorY.set(getCategoryYOffset(category));
    }

    private static void closeModuleSettingsImmediately() {
        selectedModule = null;
        vesence.ui.clickgui.GuiScreen.selectedModule = null;
        settingsDisplayModule = null;
        pendingSettingsModule = null;
        settingsSwitchPhase = 0;
        settingsContentAnim.set(0.0);
        settingsHeaderLineAnim.set(0.0);
        settingsScroll.reset();
    }

    private static final List<Category> mainCategoryOrder = new ArrayList<>();
    private static final List<UtilityTab> utilityTabOrder = new ArrayList<>();
    private static final Map<Category, Animation2> categoryNavYAnimations = new EnumMap<>(Category.class);
    private static final Map<UtilityTab, Animation2> utilityNavYAnimations = new EnumMap<>(UtilityTab.class);
    private static final Map<SidebarTab, Animation2> sidebarNavYAnimations =
            new EnumMap<>(SidebarTab.class);
    private static final Map<SidebarTab, Animation2> sidebarHoverAnimations =
            new EnumMap<>(SidebarTab.class);
    private static final Map<SidebarTab, Animation2> sidebarSelectAnimations =
            new EnumMap<>(SidebarTab.class);
    private static SidebarTab sidebarTabSelected;
    private static SidebarTab pendingSidebarTab;
    private static Category draggedCategory;
    private static UtilityTab draggedUtilityTab;
    private static float navDragPointerY;
    private static float navDragGrabOffset;

    static {
        for (Category category : Category.values()) {
            if (category != Category.DISPLAY) mainCategoryOrder.add(category);
        }
        utilityTabOrder.add(UtilityTab.DISPLAY);
        utilityTabOrder.add(UtilityTab.THEME);
        utilityTabOrder.add(UtilityTab.CLIENT);
    }

    public static Animation2 getThemeCellAnim(vesence.module.Theme t) {
        return themeCellAnims.computeIfAbsent(t, k -> new Animation2());
    }

    public static float getThemeYOffset() {
        return getUtilityYOffset(UtilityTab.THEME);
    }

    public static float getClientYOffset() {
        return getUtilityYOffset(UtilityTab.CLIENT);
    }

    public static List<Category> getMainCategoryOrder() {
        return Collections.unmodifiableList(mainCategoryOrder);
    }

    public static List<UtilityTab> getUtilityTabOrder() {
        return Collections.unmodifiableList(utilityTabOrder);
    }

    public static List<String> getMainCategoryOrderIds() {
        return mainCategoryOrder.stream().map(Enum::name).toList();
    }

    public static List<String> getUtilityTabOrderIds() {
        return utilityTabOrder.stream().map(Enum::name).toList();
    }

    public static float getSidebarSectionYOffset() {
        return utilityBaseYOffset();
    }

    public static float getRenderedSidebarYOffset(SidebarTab tab) {
        float target = utilityBaseYOffset() + tab.ordinal() * navStep();
        Animation2 animation = sidebarNavYAnimations.computeIfAbsent(
                tab, ignored -> {
                    Animation2 value = new Animation2();
                    value.set(target);
                    return value;
                });
        animation.update();
        if (Math.abs(animation.getToValue() - target) > 1.0E-4) {
            animation.run(target, 0.20, Easings.CUBIC_OUT);
        }
        return animation.get();
    }

    public static Animation2 getSidebarHoverAnimation(SidebarTab tab) {
        return sidebarHoverAnimations.computeIfAbsent(
                tab, ignored -> new Animation2());
    }

    public static Animation2 getSidebarSelectAnimation(SidebarTab tab) {
        return sidebarSelectAnimations.computeIfAbsent(
                tab, ignored -> new Animation2());
    }

    public static boolean isSidebarTabVisuallySelected(SidebarTab tab) {
        if (pendingSidebarTab != null) return pendingSidebarTab == tab;
        return sidebarTabSelected == tab;
    }

    public static boolean isSidebarPlaceholderSelected() {
        return pendingSidebarTab != null || sidebarTabSelected != null;
    }

    public static boolean isSidebarPlaceholderContentSelected() {
        return sidebarTabSelected != null && pendingSidebarTab == null;
    }

    public static boolean isSidebarTabContentSelected(SidebarTab tab) {
        return tab != null && sidebarTabSelected == tab
                && pendingSidebarTab == null;
    }

    public static void selectSidebarTab(SidebarTab tab) {
        if (tab == null || isSidebarTabVisuallySelected(tab)) return;
        selectMainView(MainView.MODULES);
        rememberVisibleProgress();
        searchActive = false;
        searchSelectAll = false;
        searchText = "";
        sidebarTabSelected = tab;
        pendingSidebarTab = null;
        pendingThemeTab = false;
        pendingClientTab = false;
        pendingCategory = null;
        themeSelected = false;
        clientSelected = false;
        closeModuleSettingsImmediately();
        restoreProgressForCurrentView();
        beginModuleListAppearance();
    }

    public static void loadNavigationOrder(List<String> mainOrderIds, List<String> utilityOrderIds) {
        List<Category> loadedMain = new ArrayList<>();
        for (String id : mainOrderIds) {
            try {
                Category category = Category.valueOf(id);
                if (category != Category.DISPLAY && !loadedMain.contains(category)) loadedMain.add(category);
            } catch (IllegalArgumentException ignored) {
            }
        }
        for (Category category : Category.values()) {
            if (category != Category.DISPLAY && !loadedMain.contains(category)) loadedMain.add(category);
        }
        mainCategoryOrder.clear();
        mainCategoryOrder.addAll(loadedMain);

        List<UtilityTab> loadedUtilities = new ArrayList<>();
        for (String id : utilityOrderIds) {
            try {
                UtilityTab tab = UtilityTab.valueOf(id);
                if (!loadedUtilities.contains(tab)) loadedUtilities.add(tab);
            } catch (IllegalArgumentException ignored) {
            }
        }
        for (UtilityTab tab : UtilityTab.values()) {
            if (!loadedUtilities.contains(tab)) loadedUtilities.add(tab);
        }
        utilityTabOrder.clear();
        utilityTabOrder.addAll(loadedUtilities);
        categoryNavYAnimations.clear();
        utilityNavYAnimations.clear();
        sidebarNavYAnimations.clear();
    }

    public static void selectThemeTab() {
        if (themeSelected && pendingCategory == null && !pendingThemeTab && !pendingClientTab) return;
        rememberVisibleProgress();
        categoryIndicatorY.run(getThemeYOffset(), 0.25, Easings.CUBIC_OUT);
        themeSelected = true;
        clientSelected = false;
        sidebarTabSelected = null;
        pendingThemeTab = false;
        pendingClientTab = false;
        pendingSidebarTab = null;
        pendingCategory = null;
        closeModuleSettingsImmediately();
        restoreProgressForCurrentView();
        beginModuleListAppearance();
    }

    public static void selectClientTab() {
        if (clientSelected && pendingCategory == null && !pendingThemeTab && !pendingClientTab) return;
        rememberVisibleProgress();
        categoryIndicatorY.run(getClientYOffset(), 0.25, Easings.CUBIC_OUT);
        clientSelected = true;
        themeSelected = false;
        sidebarTabSelected = null;
        pendingClientTab = false;
        pendingThemeTab = false;
        pendingSidebarTab = null;
        pendingCategory = null;
        closeModuleSettingsImmediately();
        restoreProgressForCurrentView();
        beginModuleListAppearance();
    }

    public static final Animation2 openAnim = new Animation2();
    public static final Animation2 openAnimY = new Animation2();
    public static final long APPLE_ANIMATION_DURATION_MS = 410L;
    /** Close animation is shorter than the open one so it ends together with the (sped-up) close sound. */
    public static final long APPLE_CLOSE_DURATION_MS = 290L;
    public static final float APPLE_WARP_HEIGHT = GUI_H + 54f;
    private static final float APPLE_DOCK_TOP_SCALE = 0.62f;
    private static final float APPLE_DOCK_BOTTOM_SCALE = 0.05f;
    private static final float APPLE_DOCK_VERTICAL_SCALE = 0.06f;
    private static final float APPLE_DOCK_BOTTOM_MARGIN = 16f;
    private static boolean appleWindowAnimation;
    private static boolean appleWindowClosing;
    private static long appleWindowAnimationStartedAt;
    public static final Animation2 categorySwitchAnim = new Animation2();
    public static final Animation2 moduleListAnim = new Animation2();
    public static final Animation2 searchAnim = new Animation2();

    public static final Animation2 categoryIndicatorY = new Animation2();

    public static final Map<Category, Animation2> categoryHoverAnims = new HashMap<>();
    public static final Map<Category, Animation2> categorySelectAnims = new HashMap<>();

    public static final Map<Module, Animation2> moduleEnableAnims = new HashMap<>();
    public static final Map<Module, Animation2> moduleHoverAnims = new HashMap<>();
    public static final ScrollUtil moduleScroll = new ScrollUtil().setAnimation(0.4, Easings.BACK_OUT);
    public static final ScrollUtil settingsScroll = new ScrollUtil().setAnimation(0.4, Easings.BACK_OUT);
    private static final Map<Category, Float> rememberedCategoryScrolls =
            new EnumMap<>(Category.class);
    private static final Map<String, Float> rememberedSettingsScrolls =
            new HashMap<>();
    private static float rememberedThemeScroll;
    private static float rememberedClientScroll;
    public static final Animation2 settingsContentAnim = new Animation2();
    public static final Animation2 settingsHeaderLineAnim = new Animation2();
    public static Module settingsDisplayModule = null;
    private static Module pendingSettingsModule = null;
    private static int settingsSwitchPhase = 0;
    private static float settingsSwitchDirection = 1.0f;

    public static Module hoveredModule = null;
    public static final Animation2 tooltipAnim = new Animation2();
    public static float tooltipDelay = 0f;
    public static final float TOOLTIP_DELAY_SEC = 0.4f;

    public static final Animation2 scrollBarAlpha = new Animation2();

    public static long moduleStaggerStart = 0;
    public static boolean moduleStaggerActive = false;

    public static final Animation2 moduleListAlpha = new Animation2();
    private static boolean moduleFadingOut = false;
    private static Category pendingCategory = null;

    private static boolean pendingThemeTab = false;
    private static boolean pendingClientTab = false;

    public static int getCategoryIndex(Category cat) {
        return cat == Category.DISPLAY
                ? mainCategoryOrder.size() + utilityTabOrder.indexOf(UtilityTab.DISPLAY)
                : Math.max(0, mainCategoryOrder.indexOf(cat));
    }

    public static float getCategoryYOffset(int index) {
        if (index < mainCategoryOrder.size()) return index * navStep();
        return utilityBaseYOffset() + (index - mainCategoryOrder.size()) * navStep();
    }

    public static float getCategoryYOffset(Category category) {
        return category == Category.DISPLAY
                ? getUtilityYOffset(UtilityTab.DISPLAY)
                : Math.max(0, mainCategoryOrder.indexOf(category)) * navStep();
    }

    public static float getUtilityYOffset(UtilityTab tab) {
        return utilityBaseYOffset() + Math.max(0, utilityTabOrder.indexOf(tab)) * navStep();
    }

    public static float getUtilitySectionYOffset() {
        return utilityBaseYOffset();
    }

    public static float getRenderedCategoryYOffset(Category category) {
        float target = getCategoryYOffset(category);
        if (draggedCategory == category) return navDragPointerY - navDragGrabOffset;
        Animation2 animation = categoryNavYAnimations.computeIfAbsent(category, ignored -> {
            Animation2 value = new Animation2();
            value.set(target);
            return value;
        });
        animation.update();
        animation.run(target, 0.20, Easings.CUBIC_OUT, true);
        return (float) animation.getValue();
    }

    public static float getRenderedUtilityYOffset(UtilityTab tab) {
        float target = getUtilityYOffset(tab);
        if (draggedUtilityTab == tab) return navDragPointerY - navDragGrabOffset;
        Animation2 animation = utilityNavYAnimations.computeIfAbsent(tab, ignored -> {
            Animation2 value = new Animation2();
            value.set(target);
            return value;
        });
        animation.update();
        animation.run(target, 0.20, Easings.CUBIC_OUT, true);
        return (float) animation.getValue();
    }

    public static void beginCategoryNavDrag(Category category, float pointerNavY) {
        if (category == Category.DISPLAY) {
            beginUtilityNavDrag(UtilityTab.DISPLAY, pointerNavY);
            return;
        }
        draggedCategory = category;
        draggedUtilityTab = null;
        navDragPointerY = pointerNavY;
        navDragGrabOffset = pointerNavY - getCategoryYOffset(category);
    }

    public static void beginUtilityNavDrag(UtilityTab tab, float pointerNavY) {
        draggedUtilityTab = tab;
        draggedCategory = null;
        navDragPointerY = pointerNavY;
        navDragGrabOffset = pointerNavY - getUtilityYOffset(tab);
    }

    public static boolean isNavigationDragging() {
        return draggedCategory != null || draggedUtilityTab != null;
    }

    public static void updateNavigationDrag(float pointerNavY) {
        if (!isNavigationDragging()) return;
        if (draggedCategory != null) {
            float minTop = 0.0f;
            float maxTop = (mainCategoryOrder.size() - 1) * navStep();
            float draggedTop = clamp(pointerNavY - navDragGrabOffset, minTop, maxTop);
            navDragPointerY = draggedTop + navDragGrabOffset;
            int from = mainCategoryOrder.indexOf(draggedCategory);
            int to = Math.max(0, Math.min(mainCategoryOrder.size() - 1, Math.round(draggedTop / navStep())));
            if (from != to) {
                mainCategoryOrder.remove(from);
                mainCategoryOrder.add(to, draggedCategory);
            }
        } else if (draggedUtilityTab != null) {
            float minTop = utilityBaseYOffset();
            float maxTop = minTop + (utilityTabOrder.size() - 1) * navStep();
            float draggedTop = clamp(pointerNavY - navDragGrabOffset, minTop, maxTop);
            navDragPointerY = draggedTop + navDragGrabOffset;
            int from = utilityTabOrder.indexOf(draggedUtilityTab);
            int to = Math.max(0, Math.min(utilityTabOrder.size() - 1,
                    Math.round((draggedTop - utilityBaseYOffset()) / navStep())));
            if (from != to) {
                utilityTabOrder.remove(from);
                utilityTabOrder.add(to, draggedUtilityTab);
            }
        }
    }

    public static boolean endNavigationDrag() {
        if (!isNavigationDragging()) return false;
        float draggedTop = navDragPointerY - navDragGrabOffset;
        if (draggedCategory != null) {
            categoryNavYAnimations.computeIfAbsent(draggedCategory, ignored -> new Animation2()).set(draggedTop);
        } else if (draggedUtilityTab != null) {
            utilityNavYAnimations.computeIfAbsent(draggedUtilityTab, ignored -> new Animation2()).set(draggedTop);
        }
        draggedCategory = null;
        draggedUtilityTab = null;
        if (vesence.Vesence.get != null && vesence.Vesence.get.configManager != null) {
            vesence.Vesence.get.configManager.autoSave();
        }
        return true;
    }

    private static float navStep() {
        return LEFT_CATEGORY_H + LEFT_CATEGORY_GAP;
    }

    private static float utilityBaseYOffset() {
        return mainCategoryOrder.size() * navStep() - LEFT_CATEGORY_GAP + LEFT_CATEGORY_SECTION_GAP;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    public static void animateCategoryIndicator(Category cat) {
        categoryIndicatorY.run(getCategoryYOffset(cat), 0.25, Easings.CUBIC_OUT);
    }

    public static boolean isCategoryVisuallySelected(Category cat) {
        if (pendingThemeTab || pendingClientTab || pendingSidebarTab != null) return false;
        if (pendingCategory != null) return cat == pendingCategory;
        if (themeSelected || clientSelected || sidebarTabSelected != null) return false;
        return cat == selectedCategory;
    }

    public static boolean isThemeVisuallySelected() {
        if (pendingThemeTab) return true;
        if (pendingClientTab || pendingSidebarTab != null
                || pendingCategory != null) return false;
        return themeSelected && !clientSelected && sidebarTabSelected == null;
    }

    public static boolean isClientVisuallySelected() {
        if (pendingClientTab) return true;
        if (pendingThemeTab || pendingSidebarTab != null
                || pendingCategory != null) return false;
        return clientSelected && sidebarTabSelected == null;
    }

    public static Animation2 getCategoryHoverAnim(Category cat) {
        return categoryHoverAnims.computeIfAbsent(cat, k -> new Animation2());
    }

    public static Animation2 getCategorySelectAnim(Category cat) {
        return categorySelectAnims.computeIfAbsent(cat, k -> {
            Animation2 a = new Animation2();
            if (cat == selectedCategory) a.set(1.0);
            return a;
        });
    }

    public static Animation2 getModuleEnableAnim(Module mod) {
        return moduleEnableAnims.computeIfAbsent(mod, k -> {
            Animation2 a = new Animation2();
            a.set(mod.enable ? 1.0 : 0.0);
            return a;
        });
    }

    public static Animation2 getModuleHoverAnim(Module mod) {
        return moduleHoverAnims.computeIfAbsent(mod, k -> new Animation2());
    }

    public static void restorePersistentState(
            Category category,
            String view,
            Module module,
            Map<Category, Float> categoryScrolls,
            float savedThemeScroll,
            float savedClientScroll,
            float moduleSettingsScroll) {
        Category moduleCategory = category != null && category != Category.DISPLAY
                ? category : lastModuleCategory;
        restorePersistentState(
                category, moduleCategory, view, module, categoryScrolls,
                savedThemeScroll, savedClientScroll, moduleSettingsScroll);
    }

    public static void restorePersistentState(
            Category category,
            Category savedLastModuleCategory,
            String view,
            Module module,
            Map<Category, Float> categoryScrolls,
            float savedThemeScroll,
            float savedClientScroll,
            float moduleSettingsScroll) {
        selectedCategory = category == null ? Category.COMBAT : category;
        if (savedLastModuleCategory != null
                && savedLastModuleCategory != Category.DISPLAY) {
            lastModuleCategory = savedLastModuleCategory;
        } else if (selectedCategory != Category.DISPLAY) {
            lastModuleCategory = selectedCategory;
        } else {
            lastModuleCategory = Category.COMBAT;
        }

        rememberedCategoryScrolls.clear();
        for (Category value : Category.values()) {
            rememberedCategoryScrolls.put(
                    value,
                    categoryScrolls == null
                            ? 0.0f
                            : categoryScrolls.getOrDefault(value, 0.0f));
        }
        rememberedThemeScroll = savedThemeScroll;
        rememberedClientScroll = savedClientScroll;
        rememberedSettingsScrolls.clear();

        pendingCategory = null;
        pendingThemeTab = false;
        pendingClientTab = false;
        pendingSidebarTab = null;
        moduleFadingOut = false;
        sidebarTabSelected = null;
        themeSelected = false;
        clientSelected = false;
        mainView = MainView.MODULES;

        String restoredView = view == null ? "category" : view;
        switch (restoredView) {
            case "theme" -> themeSelected = true;
            case "client" -> clientSelected = true;
            default -> restoredView = "category";
        }

        selectedModule = "category".equals(restoredView) ? module : null;
        vesence.ui.clickgui.GuiScreen.selectedModule = selectedModule;
        if (selectedModule != null) {
            rememberedSettingsScrolls.put(selectedModule.name, moduleSettingsScroll);
        }

        moduleScroll.setScroll(themeSelected
                ? rememberedThemeScroll
                : rememberedCategoryScrolls.getOrDefault(selectedCategory, 0.0f));
        clientScroll.setScroll(rememberedClientScroll);
        settingsScroll.setScroll(selectedModule == null ? 0.0f : moduleSettingsScroll);
    }

    public static void captureCurrentProgress() {
        rememberVisibleProgress();
        rememberSettingsProgress();
    }

    public static Category getPersistentCategory() {
        return pendingCategory != null ? pendingCategory : selectedCategory;
    }

    public static Category getPersistentLastModuleCategory() {
        Category category = pendingCategory != null
                && pendingCategory != Category.DISPLAY
                ? pendingCategory : lastModuleCategory;
        return category == null || category == Category.DISPLAY
                ? Category.COMBAT : category;
    }

    public static String getPersistentView() {
        if (pendingSidebarTab != null) return sidebarViewName(pendingSidebarTab);
        if (pendingThemeTab) return "theme";
        if (pendingClientTab) return "client";
        if (pendingCategory != null) return "category";
        if (sidebarTabSelected != null) return sidebarViewName(sidebarTabSelected);
        if (themeSelected) return "theme";
        if (clientSelected) return "client";
        return "category";
    }

    public static Module getPersistentModule() {
        if (!"category".equals(getPersistentView())
                || pendingCategory != null
                || selectedModule == null) {
            return null;
        }
        return selectedModule.category == getPersistentCategory()
                ? selectedModule : null;
    }

    public static float getRememberedCategoryScroll(Category category) {
        return rememberedCategoryScrolls.getOrDefault(category, 0.0f);
    }

    public static float getRememberedThemeScroll() {
        return rememberedThemeScroll;
    }

    public static float getRememberedClientScroll() {
        return rememberedClientScroll;
    }

    public static float getPersistentSettingsScroll() {
        Module module = getPersistentModule();
        if (module == null) return 0.0f;
        if (settingsDisplayModule == module) {
            return settingsScroll.getScroll();
        }
        return rememberedSettingsScrolls.getOrDefault(module.name, 0.0f);
    }

    private static String sidebarViewName(SidebarTab tab) {
        return tab.name().toLowerCase(java.util.Locale.ROOT);
    }

    private static void rememberVisibleProgress() {
        if (clientSelected) {
            rememberedClientScroll = clientScroll.getScroll();
        } else if (themeSelected) {
            rememberedThemeScroll = moduleScroll.getScroll();
        } else if (sidebarTabSelected == null && selectedCategory != null) {
            rememberedCategoryScrolls.put(selectedCategory, moduleScroll.getScroll());
        }
    }

    private static void rememberSettingsProgress() {
        if (settingsDisplayModule != null) {
            rememberedSettingsScrolls.put(
                    settingsDisplayModule.name, settingsScroll.getScroll());
        }
    }

    private static void restoreProgressForCurrentView() {
        if (clientSelected) {
            clientScroll.setScroll(rememberedClientScroll);
        } else if (themeSelected) {
            moduleScroll.setScroll(rememberedThemeScroll);
        } else if (sidebarTabSelected == null && selectedCategory != null) {
            moduleScroll.setScroll(
                    rememberedCategoryScrolls.getOrDefault(selectedCategory, 0.0f));
        }
    }

    private static float rememberedSettingsScroll(Module module) {
        return module == null
                ? 0.0f
                : rememberedSettingsScrolls.getOrDefault(module.name, 0.0f);
    }

    public static void init() {
        appleWindowAnimation = ClickGui.isAppleGuiAnimation();
        appleWindowClosing = false;
        appleWindowAnimationStartedAt = System.currentTimeMillis();
        if (appleWindowAnimation) {

            openAnim.set(1.0);
            openAnimY.set(1.0);
        } else {
            openAnim.set(0.0);
            openAnim.run(1.0, 0.25, Easings.SINE_OUT);
            openAnimY.set(0.0);
            openAnimY.run(1.0, 0.35, Easings.QUAD_OUT);
        }
        categorySwitchAnim.set(1.0);
        float indicatorY = themeSelected
                ? getThemeYOffset()
                : (clientSelected
                        ? getClientYOffset()
                        : (sidebarTabSelected != null
                                ? utilityBaseYOffset() + sidebarTabSelected.ordinal() * navStep()
                                : getCategoryYOffset(selectedCategory)));
        categoryIndicatorY.set(indicatorY);
        moduleListAnim.set(1.0);
        searchAnim.set(searchActive ? 1.0 : 0.0);
        moduleStaggerStart = System.currentTimeMillis();
        moduleStaggerActive = true;
        moduleListAlpha.set(1.0);
        settingsDisplayModule = selectedModule;
        pendingSettingsModule = null;
        settingsSwitchPhase = 0;
        settingsContentAnim.set(selectedModule == null ? 0.0 : 1.0);
        settingsHeaderLineAnim.set(selectedModule == null ? 0.0 : 1.0);
        settingsScroll.setScroll(rememberedSettingsScroll(selectedModule));
        mainViewAnim.set(0.0);
        resetTransientPresentationState();
    }

    public static void synchronizeRemotePresentation(
            boolean initialize, boolean contentChanged) {
        if (initialize) {
            init();
            return;
        }

        openAnim.set(1.0);
        openAnimY.set(1.0);
        if (!contentChanged) return;

        float indicatorY = themeSelected
                ? getThemeYOffset()
                : (clientSelected
                        ? getClientYOffset()
                        : (sidebarTabSelected != null
                                ? utilityBaseYOffset() + sidebarTabSelected.ordinal() * navStep()
                                : getCategoryYOffset(selectedCategory)));
        categoryIndicatorY.run(indicatorY, 0.16, Easings.CUBIC_OUT);
        categorySwitchAnim.set(0.45);
        categorySwitchAnim.run(1.0, 0.16, Easings.CUBIC_OUT);

        moduleListAlpha.set(0.82);
        moduleListAlpha.run(1.0, 0.16, Easings.CUBIC_OUT);
        moduleFadingOut = false;
        moduleStaggerStart = System.currentTimeMillis() - 90L;
        moduleStaggerActive = true;
        CompactGuiRender.resetModulePresentationState();

        settingsDisplayModule = selectedModule;
        pendingSettingsModule = null;
        settingsSwitchPhase = 0;
        settingsContentAnim.set(selectedModule == null ? 0.0 : 0.72);
        if (selectedModule != null) {
            settingsContentAnim.run(1.0, 0.16, Easings.CUBIC_OUT);
        }
        settingsHeaderLineAnim.set(selectedModule == null ? 0.0 : 1.0);
        mainViewAnim.run(0.0, 0.18, Easings.CUBIC_OUT);
    }

    public static void stabilizeRemotePresentation() {

        appleWindowAnimation = false;
        appleWindowClosing = false;
        appleWindowAnimationStartedAt = 0L;

        float stableWidth = isWidthResizeLocked()
                ? BASE_GUI_W
                : resizableGuiWidth;
        guiWidthInitialized = true;
        GUI_W = stableWidth;
        guiWidthAnimation.set(stableWidth);
        RIGHT_PANEL_W = GUI_W - LEFT_PANEL_W - LEFT_PANEL_GAP * 2.0f;

        openAnim.set(1.0);
        openAnimY.set(1.0);
        categorySwitchAnim.set(1.0);
        moduleListAnim.set(1.0);
        moduleListAlpha.set(1.0);
        moduleFadingOut = false;
        moduleStaggerActive = false;
        mainViewAnim.set(0.0);

        float indicatorY = themeSelected
                ? getThemeYOffset()
                : (clientSelected
                        ? getClientYOffset()
                        : (sidebarTabSelected != null
                                ? utilityBaseYOffset() + sidebarTabSelected.ordinal() * navStep()
                                : getCategoryYOffset(selectedCategory)));
        categoryIndicatorY.set(indicatorY);

        settingsDisplayModule = selectedModule;
        pendingSettingsModule = null;
        settingsSwitchPhase = 0;
        settingsContentAnim.set(selectedModule == null ? 0.0 : 1.0);
        settingsHeaderLineAnim.set(selectedModule == null ? 0.0 : 1.0);
    }

    private static void resetTransientPresentationState() {
        categoryHoverAnims.clear();
        categorySelectAnims.clear();
        themeHoverAnim.set(0.0);
        themeSelectAnim.set(themeSelected ? 1.0 : 0.0);
        clientHoverAnim.set(0.0);
        clientSelectAnim.set(clientSelected ? 1.0 : 0.0);
        themeCellAnims.clear();
        moduleEnableAnims.clear();
        moduleHoverAnims.clear();
        sidebarHoverAnimations.clear();
        sidebarSelectAnimations.clear();
        hoveredModule = null;
        tooltipDelay = 0.0f;
        tooltipAnim.set(0.0);
        scrollBarAlpha.set(0.0);
        CompactGuiRender.resetModulePresentationState();
        CompactViewSwitcher.resetViewSwitcherAnimationState();
    }

    public static boolean beginWindowCloseAnimation() {
        if (!ClickGui.isAppleGuiAnimation()) {
            appleWindowAnimation = false;
            appleWindowClosing = false;
            return false;
        }
        appleWindowAnimation = true;
        appleWindowClosing = true;
        appleWindowAnimationStartedAt = System.currentTimeMillis();
        return true;
    }

    public static boolean isAppleWindowAnimationActive() {
        return appleWindowAnimation && getAppleWindowRawProgress() < 1f;
    }

    public static float getWindowWarpTopScale() {
        return appleWindowAnimation
                ? lerp(APPLE_DOCK_TOP_SCALE, 1f, getAppleWindowProgress())
                : 1f;
    }

    public static float getWindowWarpBottomScale() {
        if (!appleWindowAnimation) return 1f;

        float shapeProgress = smoothStep(getAppleWindowProgress());
        return lerp(APPLE_DOCK_BOTTOM_SCALE, 1f, shapeProgress);
    }

    public static float getWindowWarpVerticalScale() {
        return appleWindowAnimation
                ? lerp(APPLE_DOCK_VERTICAL_SCALE, 1f, getAppleWindowProgress())
                : 1f;
    }

    public static float getWindowWarpOffsetY() {
        return appleWindowAnimation
                ? lerp(getAppleDockOffsetY(), 0f, getAppleWindowProgress())
                : 0f;
    }

    private static float getAppleDockOffsetY() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) return 0f;

        float dockY = client.getWindow().getScaledHeight() - APPLE_DOCK_BOTTOM_MARGIN;
        float sourceBottom = y + APPLE_WARP_HEIGHT;
        return Math.max(0f, dockY - sourceBottom);
    }

    public static float getWindowBackdropBlurAlpha() {
        return getWindowEffectAlpha();
    }

    public static float applyWindowWarpX(float sourceX, float sourceY) {
        if (!isAppleWindowAnimationActive()) return sourceX;
        float centerX = x + GUI_W / 2f;
        return centerX + (sourceX - centerX) * getWindowWarpWidthScale(sourceY);
    }

    public static float applyWindowWarpY(float sourceY) {
        if (!isAppleWindowAnimationActive()) return sourceY;
        float normalizedY = (sourceY - y) / APPLE_WARP_HEIGHT;
        float targetBottom = y + APPLE_WARP_HEIGHT + getWindowWarpOffsetY();
        return targetBottom - APPLE_WARP_HEIGHT * getWindowWarpVerticalScale()
                + normalizedY * APPLE_WARP_HEIGHT * getWindowWarpVerticalScale();
    }

    public static float getWindowWarpWidthScale(float sourceY) {
        float normalizedY = clamp01((sourceY - y) / APPLE_WARP_HEIGHT);
        return lerp(getWindowWarpTopScale(), getWindowWarpBottomScale(), normalizedY);
    }

    private static float inverseWindowWarpY(float targetY) {
        if (!isAppleWindowAnimationActive()) return targetY;
        float verticalScale = Math.max(0.0001f, getWindowWarpVerticalScale());
        float targetBottom = y + APPLE_WARP_HEIGHT + getWindowWarpOffsetY();
        float targetTop = targetBottom - APPLE_WARP_HEIGHT * verticalScale;
        float normalizedY = (targetY - targetTop) / (APPLE_WARP_HEIGHT * verticalScale);
        return y + normalizedY * APPLE_WARP_HEIGHT;
    }

    public static float getAnimatedCorner(float normalCorner) {
        if (!appleWindowAnimation) return normalCorner;
        float startCorner = Math.max(28f, normalCorner + 14f);
        return lerp(startCorner, normalCorner, smoothStep(getAppleWindowProgress()));
    }

    public static float getWindowBlurAlpha() {
        return getWindowEffectAlpha();
    }

    public static float getWindowEffectAlpha() {
        if (!appleWindowAnimation) return 1f;
        float raw = getAppleWindowRawProgress();
        float visibility = appleWindowClosing ? 1f - raw : raw;
        return smoothStep(visibility);
    }

    private static float getAppleWindowProgress() {
        float raw = getAppleWindowRawProgress();

        float timeline = appleWindowClosing ? 1f - raw : raw;

        double damping = 6.8d;
        double follow = 4.4d;
        double value = 1d - (1d + follow * timeline) * Math.exp(-damping * timeline);
        double end = 1d - (1d + follow) * Math.exp(-damping);
        return clamp01((float) (value / end));
    }

    private static float getAppleWindowRawProgress() {
        long elapsed = Math.max(0L, System.currentTimeMillis() - appleWindowAnimationStartedAt);
        long duration = appleWindowClosing ? APPLE_CLOSE_DURATION_MS : APPLE_ANIMATION_DURATION_MS;
        return clamp01(elapsed / (float) duration);
    }

    private static float lerp(float from, float to, float progress) {
        return from + (to - from) * progress;
    }

    private static float smoothStep(float value) {
        float clamped = clamp01(value);
        return clamped * clamped * (3f - 2f * clamped);
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    public static void selectCategory(Category cat) {
        if (cat == null) return;
        if (cat == selectedCategory && isCategoryVisuallySelected(cat)) return;
        rememberVisibleProgress();
        if (cat != Category.DISPLAY) {
            lastModuleCategory = cat;
        }
        animateCategoryIndicator(cat);
        selectedCategory = cat;
        themeSelected = false;
        clientSelected = false;
        sidebarTabSelected = null;
        pendingCategory = null;
        pendingThemeTab = false;
        pendingClientTab = false;
        pendingSidebarTab = null;
        closeModuleSettingsImmediately();
        restoreProgressForCurrentView();
        beginModuleListAppearance();
    }

    public static void updateModuleListTransition() {
        moduleListAlpha.update();
        if (moduleFadingOut && (float) moduleListAlpha.getValue() < 0.02) {
            moduleFadingOut = false;
            if (pendingSidebarTab != null) {
                sidebarTabSelected = pendingSidebarTab;
                pendingSidebarTab = null;
                themeSelected = false;
                clientSelected = false;
            } else if (pendingThemeTab) {
                themeSelected = true;
                clientSelected = false;
                sidebarTabSelected = null;
                pendingThemeTab = false;
            } else if (pendingClientTab) {
                clientSelected = true;
                themeSelected = false;
                sidebarTabSelected = null;
                pendingClientTab = false;
            } else if (pendingCategory != null) {
                themeSelected = false;
                clientSelected = false;
                sidebarTabSelected = null;
                selectedCategory = pendingCategory;
            }
            pendingCategory = null;
            closeModuleSettings();
            restoreProgressForCurrentView();
            moduleListAlpha.set(0.0);
            moduleListAlpha.run(1.0, 0.25, Easings.BACK_OUT, true);
            moduleStaggerStart = System.currentTimeMillis();
            moduleStaggerActive = true;
        }
    }

    private static void beginModuleListFadeOut() {
        moduleFadingOut = true;
        if (Math.abs(moduleListAlpha.getToValue()) > 1.0E-4) {
            moduleListAlpha.run(0.0, 0.25, Easings.BACK_OUT, true);
        }
    }

    private static void beginModuleListAppearance() {
        moduleFadingOut = false;
        moduleListAlpha.set(0.0);
        moduleListAlpha.run(1.0, 0.24, Easings.CUBIC_OUT);
        categorySwitchAnim.set(0.0);
        categorySwitchAnim.run(1.0, 0.24, Easings.CUBIC_OUT);
        moduleStaggerStart = System.currentTimeMillis();
        moduleStaggerActive = true;
        CompactGuiRender.resetModulePresentationState();
    }

    public static boolean isModuleFadingOut() {
        return moduleFadingOut;
    }

    public static void selectModule(Module mod) {
        if (selectedModule != mod && vesence.ui.clickgui.GuiScreen.activeStringSetting != null) {
            vesence.ui.clickgui.GuiScreen.activeStringSetting.active = false;
            vesence.ui.clickgui.GuiScreen.activeStringSetting = null;
            vesence.ui.clickgui.GuiScreen.textSelectAll = false;
            vesence.utils.player.MovementManager.getInstance().unlockMovement("StringSetting");
        }
        rememberSettingsProgress();
        if (mod == selectedModule) {
            closeModuleSettings();
            return;
        }

        selectedModule = mod;
        vesence.ui.clickgui.GuiScreen.selectedModule = mod;
        settingsContentAnim.update();
        if (settingsDisplayModule == mod) {
            if (settingsSwitchPhase == 1) {
                settingsSwitchDirection = -settingsSwitchDirection;
            }
            pendingSettingsModule = null;
            settingsSwitchPhase = 2;
            retargetSettingsContent(1.0, 0.24, Easings.CUBIC_OUT);
        } else if (settingsDisplayModule == null || settingsContentAnim.get() <= 0.02f) {
            settingsDisplayModule = mod;
            pendingSettingsModule = null;
            settingsSwitchPhase = 2;
            settingsContentAnim.set(0.0);
            settingsScroll.setScroll(rememberedSettingsScroll(mod));
            settingsContentAnim.run(1.0, 0.28, Easings.CUBIC_OUT);
        } else {
            float nextDirection = resolveSettingsSwitchDirection(
                    settingsDisplayModule, mod);
            if (settingsSwitchPhase != 1 || settingsContentAnim.get() > 0.82f) {
                settingsSwitchDirection = nextDirection;
            }
            pendingSettingsModule = mod;
            settingsSwitchPhase = 1;
            retargetSettingsContent(0.0, 0.18, Easings.CUBIC_OUT);
        }
    }

    public static void updateSettingsTransition() {
        settingsContentAnim.update();
        settingsHeaderLineAnim.update();
        double lineTarget = selectedModule == null ? 0.0 : 1.0;
        if (Math.abs(settingsHeaderLineAnim.getToValue() - lineTarget) > 1.0E-4) {
            settingsHeaderLineAnim.run(lineTarget,
                    selectedModule == null ? 0.22 : 0.30, Easings.CUBIC_OUT);
        }

        float progress = settingsContentAnim.get();
        if (settingsSwitchPhase == 1 && progress <= 0.02f) {
            if (pendingSettingsModule == null) {
                settingsDisplayModule = null;
                settingsSwitchPhase = 0;
                settingsContentAnim.set(0.0);
                settingsScroll.reset();
            } else {
                settingsDisplayModule = pendingSettingsModule;
                pendingSettingsModule = null;
                settingsSwitchPhase = 2;
                settingsScroll.setScroll(rememberedSettingsScroll(settingsDisplayModule));
                settingsContentAnim.set(0.0);
                settingsContentAnim.run(1.0, 0.24, Easings.CUBIC_OUT);
            }
        } else if (settingsSwitchPhase == 2 && progress >= 0.995f) {
            settingsSwitchPhase = 0;
        }

        if (settingsSwitchPhase == 0 && selectedModule == null && settingsContentAnim.get() <= 0.01f) {
            settingsDisplayModule = null;
            settingsScroll.reset();
        }
    }

    public static boolean isSettingsModuleSwitching() {
        return settingsSwitchPhase != 0;
    }

    public static boolean isSettingsContentExiting() {
        return settingsSwitchPhase == 1;
    }

    public static float getSettingsSwitchDirection() {
        return settingsSwitchDirection;
    }

    /**
     * While searching, the settings of a module that is not in the results must not stay open
     * (they were drawn over the search results).
     */
    public static void onSearchChanged() {
        if (selectedModule == null || searchText == null || searchText.isBlank()) return;
        String query = searchText.trim().toLowerCase(java.util.Locale.ROOT);
        String name = selectedModule.name == null ? "" : selectedModule.name.toLowerCase(java.util.Locale.ROOT);
        String shown = selectedModule.displayName == null ? "" : selectedModule.displayName.toLowerCase(java.util.Locale.ROOT);
        if (!name.contains(query) && !shown.contains(query)) closeModuleSettings();
    }

    private static void closeModuleSettings() {
        rememberSettingsProgress();
        selectedModule = null;
        vesence.ui.clickgui.GuiScreen.selectedModule = null;
        pendingSettingsModule = null;
        settingsContentAnim.update();
        if (settingsDisplayModule != null && settingsContentAnim.get() > 0.01f) {
            settingsSwitchPhase = 1;
            retargetSettingsContent(0.0, 0.20, Easings.CUBIC_OUT);
        } else {
            settingsSwitchPhase = 0;
            settingsDisplayModule = null;
            settingsContentAnim.set(0.0);
        }
        settingsScroll.reset();
    }

    private static void retargetSettingsContent(
            double target, double duration,
            vesence.utils.render.math.animation.anim.util.Easing easing) {
        if (Math.abs(settingsContentAnim.getToValue() - target) > 1.0E-4) {
            settingsContentAnim.run(target, duration, easing);
        }
    }

    private static float resolveSettingsSwitchDirection(Module from, Module to) {
        if (from == null || to == null || from == to) return 1.0f;
        List<Module> modules = searchText.isEmpty()
                ? getModulesForCategory(selectedCategory)
                : getAllModulesForSearch();
        int fromIndex = modules.indexOf(from);
        int toIndex = modules.indexOf(to);
        if (fromIndex >= 0 && toIndex >= 0 && fromIndex != toIndex) {
            return toIndex > fromIndex ? 1.0f : -1.0f;
        }
        return to.name.compareToIgnoreCase(from.name) >= 0 ? 1.0f : -1.0f;
    }

    /** Per-item delay is capped so long module lists do not take seconds to appear. */
    private static final long STAGGER_STEP_MS = 16L;
    private static final long STAGGER_MAX_DELAY_MS = 160L;
    private static final long STAGGER_ITEM_MS = 170L;

    public static float computeStaggerOffset(int index, float maxOffset, long startTime) {

        long delay = Math.min(index * STAGGER_STEP_MS, STAGGER_MAX_DELAY_MS);
        long elapsed = System.currentTimeMillis() - startTime - delay;
        if (elapsed < 0) return maxOffset;
        float progress = Math.min(1.0f, (float) elapsed / STAGGER_ITEM_MS);
        float eased = 1.0f - (1.0f - progress) * (1.0f - progress);
        return maxOffset * (1.0f - eased);
    }

    public static float computeStaggerAlpha(int index, long startTime) {
        long delay = Math.min(index * STAGGER_STEP_MS, STAGGER_MAX_DELAY_MS);
        long elapsed = System.currentTimeMillis() - startTime - delay;
        if (elapsed < 0) return 0.0f;
        float progress = Math.min(1.0f, (float) elapsed / STAGGER_ITEM_MS);
        float eased = 1.0f - (1.0f - progress) * (1.0f - progress);
        return eased;
    }

    public static List<Module> getModulesForCategory(Category cat) {
        List<Module> list = new ArrayList<>(vesence.Vesence.get.manager.getTypeView(cat));

        list.removeIf(m -> m.hiddenFromGui);
        list.removeIf(m -> m instanceof vesence.module.impl.visuals.Hud);
        list.removeIf(m -> m instanceof vesence.module.impl.visuals.ThemeModule);
        if (!searchText.isEmpty()) {
            String lower = searchText.toLowerCase();
            list.removeIf(m -> !m.name.toLowerCase().contains(lower));
        }
        sortModules(list);
        return list;
    }

    public static List<Module> getAllModulesForSearch() {
        List<Module> all = new ArrayList<>();
        for (Category cat : Category.values()) {
            all.addAll(vesence.Vesence.get.manager.getTypeView(cat));
        }

        all.removeIf(m -> m.hiddenFromGui);
        all.removeIf(m -> m instanceof vesence.module.impl.visuals.Hud);
        all.removeIf(m -> m instanceof vesence.module.impl.visuals.ThemeModule);
        if (!searchText.isEmpty()) {
            String lower = searchText.toLowerCase();
            all.removeIf(m -> !m.name.toLowerCase().contains(lower));
        }
        sortModules(all);
        return all;
    }

    private static void sortModules(List<Module> list) {
        if (vesence.module.impl.misc.ClickGui.sort.is("По длине")) {
            list.sort(Comparator.comparingInt((Module m) -> m.name.length()).thenComparing(m -> m.name));
        } else {
            list.sort(Comparator.comparing((Module m) -> m.name, String.CASE_INSENSITIVE_ORDER));
        }
    }
}
