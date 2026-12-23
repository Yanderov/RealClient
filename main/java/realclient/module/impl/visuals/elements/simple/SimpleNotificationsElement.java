package realclient.module.impl.visuals.elements.simple;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.impl.visuals.HudElement;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.notifications.Notifications;
import realclient.utils.render.text.FontObject;

@Environment(EnvType.CLIENT)
public class SimpleNotificationsElement extends HudElement {

    private static final float DEFAULT_X = 810f;
    private static final float DEFAULT_Y = 570f;
    private static final float FALLBACK_WIDTH = 230f;
    private static final float FALLBACK_HEIGHT = 42f;

    private final BooleanSetting blurSetting = new BooleanSetting("Размытие", true);
    private final ModeSetting backgroundEffect = new ModeSetting("Фон", "Размытие",
            "Размытие", "Жидкое стекло");
    private final SimpleHudSettingsPopup settingsPopup = new SimpleHudSettingsPopup();

    private float boundsW = FALLBACK_WIDTH;
    private float boundsH = FALLBACK_HEIGHT;

    public SimpleNotificationsElement() {
        super("Notifications", DEFAULT_X, DEFAULT_Y);
        addSetting(blurSetting);
        addModeSetting(backgroundEffect);
        addSliderSetting(scaleSetting);
        addMultiBooleanSetting(Notifications.notificationTypes);
        addSetting(Notifications.mentionAlert);
        addSetting(Notifications.potionAlert);
    }

    @Override
    public boolean usesLiquidGlass() {
        return backgroundEffect.is("Жидкое стекло") || realclient.module.impl.misc.ClickGui.isGlassStyle();
    }

    @Override
    public void render(Renderer2D renderer, FontObject font, int screenWidth, int screenHeight, DrawContext ctx) {
        float widthForAlignment = Math.max(FALLBACK_WIDTH, boundsW);
        Notifications.StackAlignment alignment = Notifications.alignmentFor(
                x + widthForAlignment * 0.5f, screenWidth);

        Notifications.renderSimple(renderer, ctx, x, y, 1f, alignment,
                blurSetting.get(), usesLiquidGlass());

        float renderedWidth = Notifications.simpleBoundsWidth();
        float renderedHeight = Notifications.simpleBoundsHeight();
        // Dynamic bounds: fall back when the stack is empty instead of keeping the
        // last (possibly huge) notification stack size forever.
        boundsW = renderedWidth > 1f ? renderedWidth : FALLBACK_WIDTH;
        boundsH = renderedHeight > 1f ? renderedHeight : FALLBACK_HEIGHT;

        // HUD editor preview: with chat open and no live notifications, draw a placeholder
        // pill so the element is visible and grabbable instead of an invisible box.
        if (renderedHeight <= 1f
                && net.minecraft.client.MinecraftClient.getInstance().currentScreen
                        instanceof net.minecraft.client.gui.screen.ChatScreen) {
            int pill = realclient.utils.render.ColorUtil.multDark(
                    realclient.utils.render.ColorUtil.theme(135), 0.15f);
            renderer.rect(x, y, FALLBACK_WIDTH, FALLBACK_HEIGHT, 11, pill);
            renderer.textCenter(realclient.utils.render.text.FontRegistry.OUT_MED,
                    x + FALLBACK_WIDTH * 0.5f, y + FALLBACK_HEIGHT * 0.5f + 11f, 33.5f,
                    "Notifications", realclient.utils.render.ColorUtil.replAlpha(-1, 220));
        }
    }

    @Override
    public float getEffectiveWidth(Renderer2D renderer, FontObject font) {
        return Math.max(FALLBACK_WIDTH, boundsW);
    }

    @Override
    public float getWidth(Renderer2D renderer, FontObject font) {
        return getEffectiveWidth(renderer, font);
    }

    @Override
    public float getHeight(Renderer2D renderer, FontObject font) {
        return Math.max(FALLBACK_HEIGHT, boundsH);
    }

    @Override
    public boolean onEditorMousePress(double mouseX, double mouseY, int button,
                                      Renderer2D renderer, FontObject font, int screenWidth, int screenHeight) {
        return settingsPopup.onMousePress(this, mouseX, mouseY, button,
                renderer, font, screenWidth, screenHeight);
    }

    @Override
    public void updateEditorOverlay(double mouseX, double mouseY, boolean leftDown,
                                    int screenWidth, int screenHeight) {
        settingsPopup.update(mouseX, mouseY, leftDown, screenWidth, screenHeight, this);
    }

    @Override
    public void renderEditorOverlay(Renderer2D renderer, FontObject font, int screenWidth, int screenHeight,
                                    DrawContext context, double mouseX, double mouseY) {
        settingsPopup.render(renderer, this);
    }

    @Override
    public boolean hasEditorOverlay() {
        return settingsPopup.hasOverlay();
    }

    @Override
    public void closeEditorOverlay() {
        settingsPopup.close();
    }
}
