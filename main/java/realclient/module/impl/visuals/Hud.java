package realclient.module.impl.visuals;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import org.lwjgl.glfw.GLFW;
import realclient.RealClient;
import realclient.event.EventInit;
import realclient.event.render.EventScreen;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.*;
import realclient.module.impl.misc.ClickGui;
import realclient.module.impl.visuals.elements.*;
import realclient.module.impl.visuals.elements.simple.*;
import realclient.utils.notifications.Notifications;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.FastFpsCounter;
import realclient.utils.render.math.animation.anim.util.Animation2;
import realclient.utils.render.math.animation.anim.util.Easings;
import realclient.utils.render.text.FontObject;
import realclient.utils.notifications.NotificationPreset;
import realclient.utils.render.text.FontRegistry;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@IModule(name = "Interface", description = "Выводит разную информацию на экран", category = Category.VISUALS, bind = 0)
public class Hud extends Module {

    public final SliderSetting globalScale = new SliderSetting(
            "\u041e\u0431\u0449\u0438\u0439 \u0440\u0430\u0437\u043c\u0435\u0440 HUD", 1.0, 0.5, 2.0, 0.05);
    /** RealClient HUD shader type: blur / distortion / glass / plain rect backgrounds. */
    public final ModeSetting hudShader = new ModeSetting("Тип шейдера", "Размытие",
            "Размытие", "Искажение", "Glass", "Рект");
    public final MultiBooleanSetting elements = new MultiBooleanSetting("Элементы",
            new BooleanSetting("Watermark", false),
            new BooleanSetting("Informations", false),
            new BooleanSetting("Keybinds", false),
            new BooleanSetting("Macros", false),
            new BooleanSetting("Target Hud", false),
            new BooleanSetting("RealClient Target Info", false),
            new BooleanSetting("Potions List", false),
            new BooleanSetting("Cooldowns", false),
            new BooleanSetting("Armor HUD", false),
            new BooleanSetting("Music", false),
            new BooleanSetting("Staff List", false),
            new BooleanSetting("Inventory", false),
            new BooleanSetting("Notifications", false),
            new BooleanSetting("Scoreboard", false),
            new BooleanSetting("Events", false)
    );

    /** Elements removed via the editor popup stay hidden in the editor too (until re-enabled), instead of reappearing as examples. */
    private final Set<String> editorHiddenElements = new HashSet<>();

    private final BooleanSetting armorWarnings = new BooleanSetting("Оповещения о броне", true);
    private final SliderSetting warningVolume = new SliderSetting("Громкость оповещений", 0.5, 0.1, 1.0, 0.1, false)
            .hidden(() -> !armorWarnings.get());
    private final BooleanSetting mentionAlert = Notifications.mentionAlert;
    private final TitleSetting notificationTitle = new TitleSetting("Уведомления");
    public static final BooleanSetting contour = new BooleanSetting("Контур", false);

    private final List<HudElement> simpleElements = new ArrayList<>();
    private final List<HudElement> allHudElements = new ArrayList<>();
    private final List<HudElement> activeHudElements = new ArrayList<>();
    private final Map<String, List<HudElement>> variantsByName = new HashMap<>();
    private final List<HudElement> snapTargets = new ArrayList<>();
    private boolean activeHudElementsDirty = true;
    private String cachedHudVariation = "";
    private final double[] cursorX = new double[1];
    private final double[] cursorY = new double[1];
    private boolean prevLeftDown  = false;
    private boolean prevRightDown = false;

    private final Animation2 gridAnim = new Animation2();

    private final boolean[] prevArrow = new boolean[4];
    private final long[] arrowRepeatAt = new long[4];
    private boolean nudgeDirty = false;
    private HudElement lastInteracted = null;

    private float resetBtnX, resetBtnY, resetBtnW, resetBtnH;
    private boolean resetBtnVisible = false;
    private final Animation2 resetBtnHover = new Animation2();

    private boolean elementsMenuOpen;
    private float elementsMenuX, elementsMenuY;
    private final Animation2 elementsMenuAnim = new Animation2();
    private List<String> elementNamesCache;
    private static final float ELEMENTS_MENU_W = 260f;
    private static final float ELEMENTS_MENU_HEADER = 32f;
    private static final float ELEMENTS_MENU_ROW = 26f;
    private static final float ELEMENTS_MENU_PAD = 10f;

    private float panelAnimX = Float.NaN;
    private float panelAnimY = Float.NaN;
    private int panelAnchorIndex = 0;
    private long panelLastTime = 0L;

    private boolean switchInit = false;
    private String lastHudVariation = "";
    private long switchStart = 0L;
    private static final float SWITCH_DURATION = 0.4f;
    private static final float SWITCH_STAGGER = 0.05f;

    public Hud() {
        this.defaultEnabled = true;
        this.elementsMenuAnim.set(0.0);

        simpleElements.add(new SimpleWatermarkElement());
        simpleElements.add(new SimpleCoordsElement());
        simpleElements.add(new SimpleKeybindsElement());
        simpleElements.add(new realclient.module.impl.visuals.elements.simple.SimpleMacroListElement());
        simpleElements.add(new SimpleTargetHudElement());
        simpleElements.add(new TargetInfoElement());
        simpleElements.add(new SimplePotionsElement());
        simpleElements.add(new SimpleCooldownsElement());
        simpleElements.add(new SimpleArmorHudElement());
        simpleElements.add(new SimpleMusicHudElement());
        simpleElements.add(new SimpleStaffListElement());
        simpleElements.add(new SimpleInventoryElement());
        simpleElements.add(new SimpleNotificationsElement());
        simpleElements.add(new SimpleScoreboardElement());
        simpleElements.add(new SimpleEventsElement());

        initializeLayers(simpleElements);
        initializeSimpleScale();
        initializeElementCaches();

        // Elements are added/removed from the chat editor (empty-space menu and
        // the per-element popup); keep the toggle storage registered but hidden
        // here so configs keep persisting it without showing the selection list.
        elements.hidden = () -> true;
        this.addSettings(
                globalScale, elements,
                notificationTitle, Notifications.styleSetting,
                Notifications.notificationTypes,
                Notifications.mentionAlert, Notifications.potionAlert,
                armorWarnings, warningVolume);
        addInterfaceSettings();

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!this.enable || !mentionAlert.get() || mc.player == null) return;
            String text = message.getString();
            String myName = mc.player.getName().getString();
            if (text.contains(myName)) {
                Notifications.addMention();
            }
        });
    }

    /**
     * Interface module settings stay minimal: style + blur/glass + panel look.
     * Editor options (grid, guides, snaps) live in the ClickGui module, and every
     * element's own settings open from the right-click popup in the chat editor
     * (T -> right-click an element), so nothing per-element is listed here.
     * Element settings persist via DraggableManager element states, not module settings.
     */
    private void addInterfaceSettings() {
        this.addSettings(
                hudShader, ClickGui.shaderGUI, ClickGui.silaBlurs,
                ClickGui.hudVariation, ClickGui.blur, ClickGui.blurStrengthHud, ClickGui.hudAlpha,
                ClickGui.hudShadow, ClickGui.hudShadowBlur, ClickGui.hudShadowSpread, ClickGui.hudShadowOpacity);
    }

    private void initializeSimpleScale() {
        for (HudElement element : simpleElements) {
            element.scaleSetting.setValue(0.8);
            element.scaleAnim.set(0.8);
        }
    }

    private void initializeLayers(List<HudElement> list) {
        for (int i = 0; i < list.size(); i++) {
            HudElement element = list.get(i);
            element.layer = i;
            element.defaultLayer = i;
        }
    }

    private void initializeElementCaches() {
        allHudElements.addAll(simpleElements);
        for (HudElement element : allHudElements) {
            variantsByName.computeIfAbsent(element.name, ignored -> new ArrayList<>(3)).add(element);
        }
    }

    private void bringToFront(String elementName) {
        int topLayer = getAllHudElements().stream().mapToInt(element -> element.layer).max().orElse(0) + 1;
        for (HudElement element : getAllHudElements()) {
            if (element.name.equals(elementName)) {
                element.layer = topLayer;
            }
        }
        sortLayers();
    }

    public void sortLayers() {
        Comparator<HudElement> byLayer = Comparator.comparingInt(element -> element.layer);
        simpleElements.sort(byLayer);
        activeHudElementsDirty = true;
    }

    public void resetLayerOrder() {
        for (HudElement element : getAllHudElements()) {
            element.layer = element.defaultLayer;
        }
        sortLayers();
    }

    public List<HudElement> getHudElements() {
        MusicHudData.setPollingEnabled(this.enable && elements.get("Music"));
        String hudVariation = ClickGui.hudVariation.get();
        if (!activeHudElementsDirty
                && hudVariation.equals(cachedHudVariation)) {
            return activeHudElements;
        }

        List<HudElement> base = simpleElements;
        activeHudElements.clear();
        activeHudElements.addAll(base);
        activeHudElements.sort(Comparator.comparingInt(element -> element.layer));
        cachedHudVariation = hudVariation;
        activeHudElementsDirty = false;
        return activeHudElements;
    }

    @Override
    public void onDisable() {
        MusicHudData.setPollingEnabled(false);
        super.onDisable();
    }

    public List<HudElement> getAllHudElements() {
        return allHudElements;
    }

    /** Accepts raw GLFW cursor coordinates from the global mouse hook. */
    public static boolean handleEditorScroll(double mouseX, double mouseY, double amount) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!(client.currentScreen instanceof ChatScreen) || client.getWindow() == null) return false;
        double scaledX = mouseX * client.getWindow().getScaledWidth() / client.getWindow().getWidth();
        double scaledY = mouseY * client.getWindow().getScaledHeight() / client.getWindow().getHeight();
        return handleEditorScrollScaled(scaledX, scaledY, amount);
    }

    /** Accepts GUI-scaled coordinates from ChatScreen itself. */
    public static boolean handleEditorScrollScaled(double mouseX, double mouseY, double amount) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!(client.currentScreen instanceof ChatScreen)) return false;
        if (SimpleHudSettingsPopup.scrollOpen(mouseX, mouseY, amount)) return true;
        HudElement target = editorHovered;
        if (target == null || amount == 0.0) return false;
        double next = target.scaleSetting.get() + (amount > 0 ? 0.05 : -0.05);
        next = Math.max(target.scaleSetting.getMin(), Math.min(target.scaleSetting.getMax(), next));
        next = Math.round(next * 100.0) / 100.0;
        target.scaleSetting.setValue(next);
        if (RealClient.get != null && RealClient.get.configManager != null) {
            RealClient.get.configManager.autoSave();
        }
        return true;
    }

    private static volatile HudElement editorHovered;
    private static volatile boolean editorDragging;

    /** True while the cursor is over a HUD element or one is being dragged (chat open). */
    public static boolean isEditorInteractionActive() {
        return editorHovered != null || editorDragging;
    }

    /** Persist HUD geometry and popup settings through the active client config. */
    public void savePersistentState() {
        if (RealClient.get != null && RealClient.get.configManager != null) {
            RealClient.get.configManager.autoSave();
        }
    }

    /** The active config has already restored element state; refresh derived HUD caches. */
    public void loadPersistentState() {
        sortLayers();
        activeHudElementsDirty = true;
    }

    public void syncInactivePositions() {
        List<HudElement> active = getHudElements();
        for (HudElement source : active) {
            List<HudElement> variants = variantsByName.get(source.name);
            if (variants == null) continue;
            for (HudElement target : variants) {
                if (target != source) target.copyPositionStateFrom(source);
            }
        }
    }

    /** With the chat open (T) every element is shown as an example so it can be placed — except ones removed in this editor session. */
    private boolean shown(String name, boolean chatOpen) {
        return elements.get(name) || (chatOpen && !this.editorHiddenElements.contains(name));
    }

    public boolean isElementEnabled(String name) {
        return elements.get(name);
    }

    public void setElementEnabled(String name, boolean enabled) {
        if (enabled) {
            this.editorHiddenElements.remove(name);
        }
        for (BooleanSetting bs : elements.settings) {
            if (bs.name.equals(name)) {
                bs.set(enabled);
                return;
            }
        }
    }

    /** Popup "Remove element": disable the element and hide it in the editor right away. */
    public void removeElement(String name) {
        this.editorHiddenElements.add(name);
        this.setElementEnabled(name, false);
        this.editorHiddenElements.add(name);
    }

    public List<String> getElementNames() {
        if (this.elementNamesCache != null) {
            return this.elementNamesCache;
        }
        List<String> names = new ArrayList<>();
        for (BooleanSetting bs : elements.settings) {
            names.add(bs.name);
        }
        this.elementNamesCache = names;
        return names;
    }

    @EventInit
    public void onRender(EventScreen event) {
        boolean previous = Renderer2D.suppressShadows;
        Renderer2D.suppressShadows = true;
        try {
            renderHud(event);
        } finally {
            Renderer2D.suppressShadows = previous;
        }
    }

    private void renderHud(EventScreen event) {
        if (!this.enable) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return;
        FastFpsCounter.onHudFrame();
        ArmorWarnings.tick(armorWarnings.get(), warningVolume.get().floatValue());

        boolean isGuiOpen  = mc.currentScreen != null;
        boolean isChatOpen = mc.currentScreen instanceof ChatScreen;

        double mouseX = 0, mouseY = 0;
        boolean leftDown  = false;
        boolean rightDown = false;
        boolean altDown   = false;
        boolean shiftDown = false;

        if (isGuiOpen) {
            long handle = mc.getWindow().getHandle();
            GLFW.glfwGetCursorPos(handle, cursorX, cursorY);
            leftDown  = GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_LEFT)  == GLFW.GLFW_PRESS;
            rightDown = GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
            altDown   = GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_LEFT_ALT)   == GLFW.GLFW_PRESS
                    || GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_RIGHT_ALT)  == GLFW.GLFW_PRESS;
            shiftDown = GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                    || GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_RIGHT_SHIFT)== GLFW.GLFW_PRESS;

            double ratioX = (double) event.viewportWidth()  / mc.getWindow().getWidth();
            double ratioY = (double) event.viewportHeight() / mc.getWindow().getHeight();
            mouseX = cursorX[0] * ratioX;
            mouseY = cursorY[0] * ratioY;
        }

        Renderer2D renderer = event.renderer();
        FontObject  font    = event.defaultFont();

        String variationNow = ClickGui.hudVariation.get();
        if (!switchInit) {
            switchInit = true;
            lastHudVariation = variationNow;
        } else if (!variationNow.equals(lastHudVariation)) {
            String previousVariation = lastHudVariation;
            lastHudVariation = variationNow;
            switchStart = System.currentTimeMillis();
            Notifications.show(NotificationPreset.HUD_STYLE,
                    previousVariation + " → " + variationNow);
        }
        float switchElapsed = (System.currentTimeMillis() - switchStart) / 1000f;

        int screenW = event.viewportWidth();
        int screenH = event.viewportHeight();
        // the HUD scales with the window, so a smaller windowed game does not get a relatively huge HUD
        float windowScale = 1.0f;

        gridAnim.update();
        gridAnim.run(isChatOpen ? 1.0 : 0.0, 0.2, Easings.CUBIC_OUT);
        float gridT = (float) gridAnim.get();
        if (gridT < 0.005f) {
            panelAnimX = Float.NaN;
            panelAnimY = Float.NaN;
            panelLastTime = 0L;
        }

        resetBtnVisible = false;

        boolean leftJustPressed  = leftDown  && !prevLeftDown;
        boolean rightJustPressed = rightDown && !prevRightDown;

        boolean anyElementDragging = false;
        for (HudElement element : getHudElements()) {
            if (element.isDragging()) {
                anyElementDragging = true;
                break;
            }
        }

        if (isChatOpen && elements.get("Notifications")) {
            Notifications.showExample();
        } else {
            Notifications.hideExample();
        }

        HudElement hovered = null;
        if (isChatOpen) {
            List<HudElement> list = getHudElements();
            for (int i = list.size() - 1; i >= 0; i--) {
                HudElement element = list.get(i);
                if (!shown(element.name, isChatOpen)) continue;
                if (element.isHovered(mouseX, mouseY, renderer, font)) {
                    hovered = element;
                    break;
                }
            }
        }

        editorHovered = isChatOpen ? hovered : null;
        editorDragging = isChatOpen && anyElementDragging;

        boolean consumedClick = false;

        if (isChatOpen && (leftJustPressed || rightJustPressed)) {
            int button = leftJustPressed ? GLFW.GLFW_MOUSE_BUTTON_LEFT : GLFW.GLFW_MOUSE_BUTTON_RIGHT;
            List<HudElement> list = getHudElements();

            for (int i = list.size() - 1; i >= 0 && !consumedClick; i--) {
                HudElement element = list.get(i);
                if (!shown(element.name, isChatOpen) || !element.hasEditorOverlay()) continue;
                consumedClick = element.onEditorMousePress(
                        mouseX, mouseY, button, renderer, font, screenW, screenH);
            }

            if (!consumedClick && rightJustPressed && hovered != null) {
                consumedClick = hovered.onEditorMousePress(
                        mouseX, mouseY, button, renderer, font, screenW, screenH);
            }
        }

        if (isChatOpen && leftJustPressed && !consumedClick && resetBtnVisible
                && mouseX >= resetBtnX && mouseX <= resetBtnX + resetBtnW
                && mouseY >= resetBtnY && mouseY <= resetBtnY + resetBtnH) {
            resetAllPositions();
            realclient.utils.render.utils.SoundUtil.playUi("typing", 0.45f, 60L);
            consumedClick = true;
        }

        if (isChatOpen && leftDown && leftJustPressed && !anyElementDragging && !consumedClick) {
            List<HudElement> list = getHudElements();
            for (int i = list.size() - 1; i >= 0; i--) {
                HudElement element = list.get(i);
                if (!shown(element.name, isChatOpen)) continue;
                if (element.scaleSetting.sliding || element.isDragging()) continue;
                if (element.isHovered(mouseX, mouseY, renderer, font)) {
                    element.onMousePress(mouseX, mouseY, renderer, font);
                    if (element.isDragging()) {
                        anyElementDragging = true;
                        lastInteracted = element;
                        bringToFront(element.name);
                    }
                    break;
                }
            }
        }

        if (isChatOpen && leftJustPressed && !consumedClick && elementsMenuOpen) {
            float[] menuPos = elementsMenuPos(screenW, screenH);
            if (mouseX >= menuPos[0] && mouseX <= menuPos[0] + ELEMENTS_MENU_W
                    && mouseY >= menuPos[1] && mouseY <= menuPos[1] + menuPos[2]) {
                int row = (int) ((mouseY - (menuPos[1] + ELEMENTS_MENU_HEADER + ELEMENTS_MENU_PAD))
                        / ELEMENTS_MENU_ROW);
                java.util.List<String> names = getElementNames();
                if (row >= 0 && row < names.size()) {
                    String name = names.get(row);
                    setElementEnabled(name, !elements.get(name));
                    autoSaveConfig();
                }
                consumedClick = true;
            }
        }

        // Right-clicking empty editor space toggles the interface-elements menu;
        // left-clicking empty space while it is open closes it.
        if (isChatOpen && rightJustPressed && !consumedClick && hovered == null
                && !anyElementDragging && !anyEditorPopupOpen()) {
            elementsMenuOpen = !elementsMenuOpen;
            if (elementsMenuOpen) {
                elementsMenuX = (float) mouseX;
                elementsMenuY = (float) mouseY;
            }
            consumedClick = true;
        } else if (isChatOpen && leftJustPressed && !consumedClick && elementsMenuOpen
                && hovered == null && !anyElementDragging && !anyEditorPopupOpen()) {
            elementsMenuOpen = false;
            consumedClick = true;
        }

        if (isChatOpen) {
            handleArrowNudge(hovered, shiftDown, screenW, screenH, renderer, font);
        }

        List<HudElement> renderList = getHudElements();

        snapTargets.clear();
        for (HudElement element : renderList) {
            if (shown(element.name, isChatOpen)) snapTargets.add(element);
        }

        if (isChatOpen) {
            for (HudElement element : renderList) {
                if (!shown(element.name, isChatOpen) && element.hasEditorOverlay()) {
                    element.closeEditorOverlay();
                }
                if (!leftDown) {
                    element.onMouseRelease();
                }
                element.snapSiblings  = snapTargets;
                element.dragAltHeld   = altDown;
                element.dragShiftHeld = shiftDown;
                element.onMouseMove(mouseX, mouseY, renderer, font, screenW, screenH);
                element.updateEditorOverlay(mouseX, mouseY, leftDown, screenW, screenH);
            }
        } else {
            for (HudElement element : renderList) {
                if (element.isDragging()) {
                    element.onMouseRelease();
                }
                element.snapSiblings  = snapTargets;
                element.dragAltHeld   = false;
                element.dragShiftHeld = false;
                element.onMouseMove(mouseX, mouseY, renderer, font, screenW, screenH);
                element.closeEditorOverlay();
            }
            elementsMenuOpen = false;
        }

        for (HudElement element : renderList) {
            element.guideAnim.update();
            element.guideAnim.run((isChatOpen && element.isDragging()) ? 1.0 : 0.0, 0.15, Easings.CUBIC_OUT);
            float guideProgress = (float) element.guideAnim.get();
            if (isChatOpen && guideProgress > 0.01f) {
                renderDragGuides(renderer, font, element, screenW, screenH, guideProgress);
            }
        }

        for (int idx = 0; idx < renderList.size(); idx++) {
            HudElement element = renderList.get(idx);
            boolean enabled = shown(element.name, isChatOpen);

            element.alphaAnim.update();
            element.alphaAnim.run(enabled ? 1.0 : 0.0, 0.2, Easings.CUBIC_OUT);
            float elemAlpha = (float) element.alphaAnim.get();
            if (elemAlpha < 0.005f) continue;

            float switchProg = Math.max(0f, Math.min(1f,
                    (switchElapsed - idx * SWITCH_STAGGER) / SWITCH_DURATION));
            float switchFade = 1f - (float) Math.pow(1f - switchProg, 3f);
            float switchScale = 0.55f + 0.45f * easeOutBack(switchProg);
            float switchSlide = (1f - switchFade) * 26f;
            float switchTilt = (1f - switchFade) * ((idx & 1) == 0 ? 7f : -7f);
            float rawScale = element.scaleSetting.get().floatValue() * globalScale.get().floatValue() * windowScale;
            float scale;
            if (element.scaleSetting.sliding || globalScale.sliding) {
                element.scaleAnim.set(rawScale);
                scale = rawScale;
            } else {
                element.scaleAnim.update();
                element.scaleAnim.run(rawScale, 0.25, Easings.SINE_OUT, true);
                scale = (float) element.scaleAnim.get();
            }

            element.applyScreenAnchors(screenW, screenH, renderer, font);
            float baseY = element.y;
            element.y = baseY + switchSlide;

            boolean pushedOuterScale = false;
            boolean pushedAlpha = false;
            boolean pushedInnerScale = false;
            boolean pushedRotation = false;
            long elementMeasurement = realclient.utils.debug.FreezeWatchdog.measureEnter();

            try {
                renderer.pushScale(scale, element.x, element.y);
                pushedOuterScale = true;
                renderer.pushAlpha(elemAlpha * switchFade);
                pushedAlpha = true;

                element.updateInteraction(mouseX, mouseY, renderer, font, element.isDragging());
                float expand = element.getExpand() * switchScale;
                boolean transforming = Math.abs(expand - 1f) > 0.0005f
                        || Math.abs(switchTilt) > 0.02f;

                float elementWidth = element.getEffectiveWidth(renderer, font);
                float elementHeight = element.getHeight(renderer, font);
                float centerX = element.getRenderX(renderer, font) + elementWidth / 2f;
                float centerY = element.getRenderY(renderer, font) + elementHeight / 2f;

                if (transforming) {
                    renderer.pushScale(expand, expand, centerX, centerY);
                    pushedInnerScale = true;

                    if (Math.abs(switchTilt) > 0.02f) {
                        renderer.pushRotationAround(switchTilt, centerX, centerY);
                        pushedRotation = true;
                    }
                }

                element.render(renderer, font, event.viewportWidth(), event.viewportHeight(), event.drawContext());
            } catch (Exception e) {
                System.err.println("[RealClient] HUD element render error (" + element.name + " / " + element.getClass().getSimpleName() + "): " + e.getMessage());
                e.printStackTrace();
            } finally {
                if (pushedRotation) {
                    renderer.popRotation();
                }
                if (pushedInnerScale) {
                    renderer.popScale();
                }
                if (pushedAlpha) {
                    renderer.popAlpha();
                }
                if (pushedOuterScale) {
                    renderer.popScale();
                }
                element.y = baseY;
                if (elementMeasurement != 0L) {
                    realclient.utils.debug.FreezeWatchdog.measureExit(
                            "hud.element." + element.getClass().getSimpleName(), elementMeasurement);
                }
            }
        }

        if (isChatOpen) {
            for (HudElement element : renderList) {
                if (!shown(element.name, isChatOpen) || !element.hasEditorOverlay()) continue;
                try {
                    element.renderEditorOverlay(renderer, font, screenW, screenH,
                            event.drawContext(), mouseX, mouseY);
                } catch (Exception error) {
                    System.err.println("[RealClient] HUD editor overlay error (" + element.name + "): "
                            + error.getMessage());
                    error.printStackTrace();
                }
            }
        }

        if (isChatOpen) {
            this.elementsMenuAnim.update();
            this.elementsMenuAnim.run(elementsMenuOpen ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT, true);
            if (elementsMenuOpen || this.elementsMenuAnim.get() > 0.005) {
                renderElementsMenu(renderer, font, screenW, screenH, mouseX, mouseY);
            }
        }

        if (isGuiOpen) {
            prevLeftDown  = leftDown;
            prevRightDown = rightDown;
        }

        // Positions can only change while the editor is open; copying variants every frame
        // was pure overhead during normal play.
        if (isChatOpen) syncInactivePositions();
    }

    private float elementsMenuHeight() {
        return ELEMENTS_MENU_HEADER + ELEMENTS_MENU_PAD * 2.0F
                + getElementNames().size() * ELEMENTS_MENU_ROW;
    }

    private float[] elementsMenuPos(int screenW, int screenH) {
        float h = elementsMenuHeight();
        float x = Math.max(4.0F, Math.min(elementsMenuX, screenW - ELEMENTS_MENU_W - 4.0F));
        float y = Math.max(4.0F, Math.min(elementsMenuY, screenH - h - 4.0F));
        return new float[]{x, y, h};
    }

    private boolean anyEditorPopupOpen() {
        for (HudElement element : getHudElements()) {
            if (element.hasEditorOverlay()) return true;
        }
        return false;
    }

    private void renderElementsMenu(Renderer2D renderer, FontObject font,
                                    int screenW, int screenH, double mouseX, double mouseY) {
        float progress = Math.max(0f, Math.min(1f, (float) this.elementsMenuAnim.get()));
        if (progress < 0.005f) return;
        float[] pos = elementsMenuPos(screenW, screenH);
        float x0 = pos[0];
        float y0 = pos[1];
        float h = pos[2];
        float w = ELEMENTS_MENU_W;
        renderer.pushAlpha(progress);
        renderer.pushScale(0.88f + progress * 0.12f, x0, y0);
        try {
            HudElement.drawHudShadow(renderer, x0, y0, w, h, 10f, progress);
            int tint = ColorUtil.multAlpha(ColorUtil.multDark(ColorUtil.theme(145), 0.15f), progress);
            if (HudElement.isGlobalGlass()) {
                renderer.glass(x0, y0, w, h, 10f, ColorUtil.glassTint(), progress,
                        ClickGui.silaBlurs.get().floatValue(), 2f, 1.0f, 0.2f, 18f, true);
                renderer.rect(x0, y0, w, h, 10f, tint);
            } else if (HudElement.isBlurEnabled()) {
                renderer.blur(x0, y0, w, h, 16f, 10f, progress);
                renderer.rect(x0, y0, w, h, 10f, tint);
            } else {
                renderer.rect(x0, y0, w, h, 10f, tint);
            }
            renderer.text(font, x0 + 12, y0 + 23, 24f, "Interface elements",
                    ColorUtil.replAlpha(-1, Math.round(255f * progress)));
            java.util.List<String> names = getElementNames();
            for (int i = 0; i < names.size(); i++) {
                String name = names.get(i);
                float ry = y0 + ELEMENTS_MENU_HEADER + ELEMENTS_MENU_PAD + i * ELEMENTS_MENU_ROW;
                boolean on = elements.get(name);
                boolean hover = mouseX >= x0 + 4 && mouseX <= x0 + w - 4
                        && mouseY >= ry && mouseY <= ry + ELEMENTS_MENU_ROW - 2;
                float rowP = Math.max(0f, Math.min(1f, progress * 1.5f - i * 0.04f));
                float eased = rowP * rowP * (3.0f - 2.0f * rowP);
                float slideX = (1.0f - eased) * 12f;
                if (hover) {
                    renderer.rect(x0 + 4, ry, w - 8, ELEMENTS_MENU_ROW - 2, 5f,
                            ColorUtil.getColor(255, 255, 255, Math.round(18f * progress)));
                }
                renderer.text(font, x0 + 12 + slideX, ry + 17, 22f, name,
                        ColorUtil.replAlpha(-1, Math.round((on ? 255f : 140f) * eased)));
                String state = on ? "ON" : "OFF";
                float tw = renderer.measureText(font, state, 22f).width;
                renderer.text(font, x0 + w - 12 - tw + slideX, ry + 17, 22f, state,
                        on ? ColorUtil.getColor(80, 220, 120, Math.round(255f * eased))
                           : ColorUtil.getColor(160, 160, 170, Math.round(255f * eased)));
            }
        } finally {
            renderer.popScale();
            renderer.popAlpha();
        }
    }

    public static void renderMusicOverlay(Renderer2D renderer, FontObject font,
                                          int screenWidth, int screenHeight, DrawContext context) {
        if (!isMusicOverlayEnabled()) return;
        Hud hud = realclient.RealClient.get.manager.get(Hud.class);

        HudElement music = null;
        for (HudElement element : hud.getHudElements()) {
            if ("Music".equals(element.name)) {
                music = element;
                break;
            }
        }
        if (music == null) return;

        music.alphaAnim.update();
        music.alphaAnim.run(1.0, 0.2, Easings.CUBIC_OUT);
        float alpha = (float) music.alphaAnim.get();
        if (alpha < 0.005f) return;

        float rawScale = music.scaleSetting.get().floatValue() * hud.globalScale.get().floatValue();
        if (music.scaleSetting.sliding || hud.globalScale.sliding) {
            music.scaleAnim.set(rawScale);
        } else {
            music.scaleAnim.update();
            music.scaleAnim.run(rawScale, 0.25, Easings.SINE_OUT, true);
        }
        float scale = (float) music.scaleAnim.get();

        music.applyScreenAnchors(screenWidth, screenHeight, renderer, font);

        renderer.pushScale(scale, music.x, music.y);
        renderer.pushAlpha(alpha);
        try {
            music.render(renderer, font, screenWidth, screenHeight, context);
        } finally {
            renderer.popAlpha();
            renderer.popScale();
        }
    }

    public static boolean isMusicOverlayEnabled() {
        if (true) return false; // the player is part of the HUD now, not an overlay over every screen
        if (!realclient.RealClient.isModInitialized() || realclient.RealClient.get == null
                || realclient.RealClient.get.manager == null) return false;
        Hud hud = realclient.RealClient.get.manager.get(Hud.class);
        return hud != null && hud.enable && hud.elements.get("Music");
    }

    private static float easeOutBack(float t) {
        float c1 = 1.70158f;
        float c3 = c1 + 1f;
        float u = t - 1f;
        return 1f + c3 * u * u * u + c1 * u * u;
    }

    private void renderGrid(Renderer2D renderer, int screenW, int screenH, float animation) {
        float gridSize = (float) ClickGui.hudGridDensity.current;
        if (gridSize < 2f) gridSize = 2f;

        int minorColor = ColorUtil.getColor(255, 255, 255, (int) (13 * animation));
        int majorColor = ColorUtil.getColor(255, 255, 255, (int) (28 * animation));
        float thickness = 0.5f;

        int column = 0;
        for (float gridX = 0; gridX <= screenW; gridX += gridSize, column++) {
            renderer.rect(gridX, 0, thickness, screenH,
                    (column % 5 == 0) ? majorColor : minorColor);
        }

        int row = 0;
        for (float gridY = 0; gridY <= screenH; gridY += gridSize, row++) {
            renderer.rect(0, gridY, screenW, thickness,
                    (row % 5 == 0) ? majorColor : minorColor);
        }
    }

    private void drawGuideSegment(Renderer2D renderer, boolean vertical, float pos,
                                  float start, float end, float thickness, int color, boolean dashed) {
        if (end < start) { float t = start; start = end; end = t; }
        float length = end - start;
        if (length <= 0f) return;

        if (!dashed) {
            if (vertical) renderer.rect(pos - thickness / 2f, start, thickness, length, color);
            else          renderer.rect(start, pos - thickness / 2f, length, thickness, color);
            return;
        }

        float dash = 6f, gap = 5f;
        for (float p = start; p < end; p += dash + gap) {
            float seg = Math.min(dash, end - p);
            if (vertical) renderer.rect(pos - thickness / 2f, p, thickness, seg, color);
            else          renderer.rect(p, pos - thickness / 2f, seg, thickness, color);
        }
    }

    private void renderDragGuides(Renderer2D renderer, FontObject font, HudElement el,
                                  int screenW, int screenH, float alpha) {
        if (!ClickGui.hudGuides.get() || alpha <= 0.005f) return;

        float scale = el.getScale();
        float ew = el.getEffectiveWidth(renderer, font) * scale;
        float eh = el.getHeight(renderer, font) * scale;
        float renderOffsetX = (el.getRenderX(renderer, font) - el.x) * scale;
        float renderOffsetY = (el.getRenderY(renderer, font) - el.y) * scale;
        float elementX = el.x + renderOffsetX;
        float elementY = el.y + renderOffsetY;
        float corner = Math.min(12f, Math.min(ew, eh) / 3f);

        float opacity = Math.max(0f, Math.min(1f, alpha));
        int color = ColorUtil.getColor(255, 255, 255, Math.round(255f * opacity));
        float outside = 1.5f;
        boolean dashed = ClickGui.hudGuideStyle.index == 1;
        renderer.rectOutline(elementX - outside, elementY - outside,
                ew + outside * 2f, eh + outside * 2f,
                corner + outside, color, 1f);

        for (HudElement.GuideLine line : el.guideLines) {
            drawGuideOutsideElement(renderer, line, elementX, elementY, ew, eh,
                    outside, color, dashed);
        }
    }

    private void drawGuideOutsideElement(Renderer2D renderer, HudElement.GuideLine line,
                                         float elementX, float elementY, float elementW, float elementH,
                                         float outside, int color, boolean dashed) {
        float thickness = 1f;
        if (line.vertical) {
            float top = elementY - outside;
            float bottom = elementY + elementH + outside;
            float upperEnd = Math.min(line.end, top);
            float lowerStart = Math.max(line.start, bottom);
            if (upperEnd > line.start) {
                drawGuideSegment(renderer, true, line.pos, line.start, upperEnd,
                        thickness, color, dashed);
            }
            if (line.end > lowerStart) {
                drawGuideSegment(renderer, true, line.pos, lowerStart, line.end,
                        thickness, color, dashed);
            }
        } else {
            float left = elementX - outside;
            float right = elementX + elementW + outside;
            float leftEnd = Math.min(line.end, left);
            float rightStart = Math.max(line.start, right);
            if (leftEnd > line.start) {
                drawGuideSegment(renderer, false, line.pos, line.start, leftEnd,
                        thickness, color, dashed);
            }
            if (line.end > rightStart) {
                drawGuideSegment(renderer, false, line.pos, rightStart, line.end,
                        thickness, color, dashed);
            }
        }
    }

    private void drawAnimatedDashedLine(Renderer2D renderer, float x1, float y1, float x2, float y2,
                                        float time) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float) Math.hypot(dx, dy);
        if (length < 1f) return;

        float angle = (float) Math.toDegrees(Math.atan2(dy, dx));
        float dash = 7f;
        float gap = 6f;
        float flow = (time * 20f) % (dash + gap);
        int gradientStart = ColorUtil.getColor(255, 255, 255, 255);
        int gradientEnd = ColorUtil.getColor(255, 255, 255, 0);
        int glowStart = ColorUtil.getColor(255, 255, 255, 76);
        int glowEnd = ColorUtil.getColor(255, 255, 255, 0);

        for (float p = -flow; p < length; p += dash + gap) {
            float start = Math.max(0f, p);
            float end = Math.min(length, p + dash);
            if (end <= start) continue;

            float progress = (start + end) * 0.5f / length;
            float centerX = x1 + dx * ((start + end) * 0.5f / length);
            float centerY = y1 + dy * ((start + end) * 0.5f / length);

            renderer.pushRotationAround(angle, centerX, centerY);
            renderer.animatedGradientBar(centerX - (end - start) / 2f, centerY - 1.9f, end - start, 3.8f,
                    glowStart, glowEnd, 5.6f, progress * 7f);
            renderer.animatedGradientBar(centerX - (end - start) / 2f, centerY - 0.8f, end - start, 1.6f,
                    gradientStart, gradientEnd, 5.6f, progress * 7f);
            renderer.popRotation();
        }
    }

    private void renderDragReadout(Renderer2D renderer, FontObject font, HudElement el,
                                   int screenW, int screenH, float alpha) {
        float scale = el.getScale();
        float ew = el.getEffectiveWidth(renderer, font) * scale;
        float eh = el.getHeight(renderer, font) * scale;
        float renderOffsetX = (el.getRenderX(renderer, font) - el.x) * scale;
        float renderOffsetY = (el.getRenderY(renderer, font) - el.y) * scale;
        float readX = (el.isDragging() ? el.getDragPreviewX() : el.x) + renderOffsetX;
        float readY = (el.isDragging() ? el.getDragPreviewY() : el.y) + renderOffsetY;
        float cx = readX + ew / 2f;

        int theme  = Renderer2D.ColorUtil.getClientColor();
        int semi   = ColorUtil.getColor(255, 255, 255, (int) (255 * alpha));
        int accent = ColorUtil.replAlpha(theme, (int) (255 * alpha));

        float fs = 25;
        String lblX = "x";
        String valX = String.valueOf(Math.round(readX));
        String lblY = "  y";
        String valY = String.valueOf(Math.round(readY));

        float wLX = renderer.measureText(font, lblX, fs).width;
        float wVX = renderer.measureText(font, valX, fs).width;
        float wLY = renderer.measureText(font, lblY, fs).width;
        float wVY = renderer.measureText(font, valY, fs).width;
        float th  = renderer.measureText(font, lblX, fs).height;
        float total = wLX + wVX + wLY + wVY;

        float padX = 9f, padY = 5f;
        float boxW = total + padX * 2f;
        float boxH = th + padY * 2f;
        float boxX = cx - boxW / 2f;
        float boxY = readY - boxH - 8f;
        if (boxY < 3f) boxY = readY + eh + 8f;
        boxX = Math.max(3f, Math.min(boxX, screenW - boxW - 3f));

        float corner = 5;

        if (HudElement.isBlurEnabled()) {
            renderer.blur(boxX, boxY, boxW, boxH, ClickGui.blurStrengthHud.get().floatValue(), corner, alpha);
        }
        renderer.rect(boxX, boxY, boxW, boxH, corner, ColorUtil.getColor(0, 0, 0, (int) (155 * alpha)));

        float tx = boxX + padX;
        float ty = boxY + boxH / 2f + th / 2f - 1f;
        renderer.text(font, tx, ty, fs, lblX, semi);   tx += wLX;
        renderer.text(font, tx, ty, fs, valX, accent); tx += wVX;
        renderer.text(font, tx, ty, fs, lblY, semi);   tx += wLY;
        renderer.text(font, tx, ty, fs, valY, accent);
    }

    private void handleArrowNudge(HudElement hovered, boolean shift, int screenW, int screenH,
                                  Renderer2D renderer, FontObject font) {
        HudElement target = hovered;
        if (target == null && lastInteracted != null && isElementEnabled(lastInteracted.name)) {
            target = lastInteracted;
        }
        long handle = MinecraftClient.getInstance().getWindow().getHandle();
        int[] keys = {GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN};
        float[] dxs = {-1f, 1f, 0f, 0f};
        float[] dys = {0f, 0f, -1f, 1f};
        float step = shift ? 10f : 1f;
        long now = System.currentTimeMillis();
        boolean anyDown = false;
        for (int i = 0; i < 4; i++) {
            boolean down = GLFW.glfwGetKey(handle, keys[i]) == GLFW.GLFW_PRESS;
            boolean fire = false;
            if (down) {
                anyDown = true;
                if (!prevArrow[i]) {
                    fire = true;
                    arrowRepeatAt[i] = now + 300L;
                } else if (now >= arrowRepeatAt[i]) {
                    fire = true;
                    arrowRepeatAt[i] = now + 40L;
                }
            }
            prevArrow[i] = down;
            if (fire && target != null) {
                target.nudge(dxs[i] * step, dys[i] * step, screenW, screenH, renderer, font);
                lastInteracted = target;
                nudgeDirty = true;
            }
        }
        if (!anyDown && nudgeDirty) {
            nudgeDirty = false;
            autoSaveConfig();
        }
    }
    private void resetAllPositions() {
        for (HudElement el : getAllHudElements()) {
            el.resetPosition();
        }
        autoSaveConfig();
    }

    private void autoSaveConfig() {
        if (realclient.RealClient.get != null && realclient.RealClient.get.configManager != null) {
            realclient.RealClient.get.configManager.autoSave();
        }
    }

    public boolean onKeyTyped(char c) {
        return false;
    }
}
