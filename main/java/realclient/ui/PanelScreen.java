package realclient.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import realclient.RealClient;
import realclient.renderengine.MainFramebufferBridge;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.render.Renderer2D;
import realclient.renderengine.render.pipeline.FrameBlurCache;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;

/**
 * A centred panel in the client's style with buttons, text fields and item icons. All coordinates are GUI pixels
 * of the panel's design; a smaller window shrinks the whole panel.
 */
@Environment(EnvType.CLIENT)
public abstract class PanelScreen extends Screen {
    protected static final class Field {
        public final StringBuilder value = new StringBuilder();
        private final int limit;
        private final IntPredicate allowed;
        private final String placeholder;
        private final Runnable changed;

        public Field(String placeholder, int limit, IntPredicate allowed, Runnable changed) {
            this.placeholder = placeholder;
            this.limit = limit;
            this.allowed = allowed;
            this.changed = changed;
        }

        public void set(String text) {
            this.value.setLength(0);
            append(text);
        }

        private void append(String text) {
            text.codePoints().forEach(c -> {
                if (this.value.length() < this.limit && this.allowed.test(c)) this.value.appendCodePoint(c);
            });
        }
    }

    private record Hit(float x, float y, float w, float h, Runnable action) {
    }

    private static final FontObject FONT = FontRegistry.OUT_MED;
    protected static final int WHITE = argb(255, 255, 255, 255);
    protected static final int GRAY = argb(140, 140, 150, 255);
    protected static final int DIM = argb(105, 105, 115, 255);
    protected static final int SOFT = argb(255, 255, 255, 8);

    protected Field focused;
    private final List<Hit> hits = new ArrayList<>();
    private final List<Runnable> items = new ArrayList<>();
    private final List<Runnable> unscaled = new ArrayList<>();
    private Renderer2D r;
    private DrawContext context;
    private float zoom = 1.0F;
    private float k = 1.0F;
    private float clipTop = Float.NEGATIVE_INFINITY;
    private float clipBottom = Float.POSITIVE_INFINITY;

    protected PanelScreen(String title) {
        super(Text.literal(title));
    }

    protected abstract float panelWidth();

    protected abstract float panelHeight();

    protected abstract void draw(float x, float y, int mx, int my);

    protected abstract void scrolled(double mx, double my, double amount);

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.getWindow() == null || !RealClient.isModInitialized()) return;
        int fbWidth = mc.getWindow().getFramebufferWidth();
        int fbHeight = mc.getWindow().getFramebufferHeight();
        if (fbWidth <= 0 || fbHeight <= 0 || this.width <= 0) return;
        this.context = context;
        this.zoom = Math.min(1.0F, Math.min((this.width - 20) / panelWidth(), (this.height - 20) / panelHeight()));
        this.k = (float) fbWidth / this.width * this.zoom;
        this.items.clear();
        this.unscaled.clear();
        GlState.Snapshot snapshot = GlState.push();
        try {
            MainFramebufferBridge.bind(mc);
            RealClient.ensureRendererInitialized();
            this.r = RealClient.getRenderer();
            if (this.r == null) return;
            this.r.begin(fbWidth, fbHeight);
            try {
                FrameBlurCache.invalidateSourceSnapshot();
                this.hits.clear();
                float screenWidth = this.width / this.zoom;
                float screenHeight = this.height / this.zoom;
                float x = (screenWidth - panelWidth()) / 2.0F;
                float y = (screenHeight - panelHeight()) / 2.0F;
                rect(0, 0, screenWidth, screenHeight, 0, argb(0, 0, 0, 60));
boolean glass = realclient.module.impl.visuals.Beautify.menuGlass();
                if (glass) {
                    this.r.glass(x * k, y * k, panelWidth() * k, panelHeight() * k, 8 * k, ColorUtil.glassTint(), 1.0F,
                            realclient.module.impl.misc.ClickGui.silaBlurs.get().floatValue(), 2f, 1.0f, 0.2f, 35f, true);
                    rect(x, y, panelWidth(), panelHeight(), 8, ColorUtil.multAlpha(ColorUtil.multDark(accent(), 0.16f), 0.45f));
                } else {
                    this.r.blur(x * k, y * k, panelWidth() * k, panelHeight() * k, 10, 8 * k, 1.0F);
                    rect(x, y, panelWidth(), panelHeight(), 8, ColorUtil.multAlpha(ColorUtil.multDark(accent(), 0.16f), 0.80f));
                    outline(x, y, panelWidth(), panelHeight(), 8, accent(85));
                }
                draw(x, y, Math.round(mouseX / this.zoom), Math.round(mouseY / this.zoom));
            } finally {
                this.r.end();
            }
        } finally {
            GlState.pop(snapshot);
        }
        // item icons go through the vanilla GUI layer, above the panel
        context.getMatrices().pushMatrix();
        context.getMatrices().scale(this.zoom, this.zoom);
        for (Runnable item : this.items) item.run();
        context.getMatrices().popMatrix();
        for (Runnable action : this.unscaled) action.run();
    }

    /** Draws and clicks inside the rectangle only, until {@link #endClip()}. */
    protected void beginClip(float x, float y, float w, float h) {
        this.clipTop = y;
        this.clipBottom = y + h;
        this.r.pushClipRect(x * k, y * k, w * k, h * k);
    }

    protected void endClip() {
        this.r.popClipRect();
        this.clipTop = Float.NEGATIVE_INFINITY;
        this.clipBottom = Float.POSITIVE_INFINITY;
    }

    protected void rect(float x, float y, float w, float h, float radius, int color) {
        this.r.rect(x * k, y * k, w * k, h * k, radius * k, color);
    }

    protected void outline(float x, float y, float w, float h, float radius, int color) {
        this.r.rectOutline(x * k, y * k, w * k, h * k, radius * k, color, k);
    }

    /** Text with its top at {@code y} (the renderer takes twice the em size). */
    protected void text(String text, float x, float y, float size, int color) {
        if (text == null || text.isEmpty()) return;
        float pixels = size * 2.0F * k;
        this.r.text(FONT, x * k, (y + size * 0.5F) * k + pixels * 0.18F, pixels,
                printable(realclient.utils.lang.Lang.tr(text)), color);
    }

    protected float textWidth(String text, float size) {
        return text == null || text.isEmpty() ? 0.0F
                : this.r.measureText(FONT, printable(realclient.utils.lang.Lang.tr(text)), size * 2.0F * k).width / k;
    }

    /** The menu font has no apostrophe; the grave accent looks the part. */
    private static String printable(String text) {
        return text.replace((char) 39, (char) 96);
    }

    protected String fit(String text, float size, float width) {
        if (text == null) return "";
        String translated = realclient.utils.lang.Lang.tr(text);
        if (textWidth(translated, size) <= width) return translated;
        String cut = translated;
        while (cut.length() > 1 && textWidth(cut + "..", size) > width) cut = cut.substring(0, cut.length() - 1);
        return cut + "..";
    }

    /** Ping-pong scroll offset (panel px) for overflowing text, same easing as the ClickGUI marquee. */
    protected static float marqueeOffset(String key, float overflow) {
        float speed = 14f;
        float pause = 1.1f;
        float travel = overflow / speed;
        float cycle = (travel + pause) * 2f;
        float shift = (Math.abs(key.hashCode()) % 1000) / 1000f * 0.6f;
        float t = (float) ((System.nanoTime() / 1_000_000_000.0 + shift) % cycle);
        float p;
        if (t < pause) p = 0f;
        else if (t < pause + travel) p = (t - pause) / travel;
        else if (t < pause * 2f + travel) p = 1f;
        else p = 1f - (t - pause * 2f - travel) / travel;
        float eased = p * p * (3f - 2f * p);
        return overflow * eased;
    }

    /** Left-aligned text: truncated normally, animatedly slides to the full text on hover. */
    protected void textHover(String label, float x, float y, float size, float maxWidth, int color, boolean hovered) {
        float tw = textWidth(label, size);
        if (tw <= maxWidth) {
            text(label, x, y, size, color);
        } else if (!hovered) {
            text(fit(label, size, maxWidth), x, y, size, color);
        } else {
            this.r.pushClipRect(x * k, (y - 2f) * k, maxWidth * k, (size + 4f) * k);
            try {
                text(label, x - marqueeOffset(label, tw - maxWidth), y, size, color);
            } finally {
                this.r.popClipRect();
            }
        }
    }

    /** Centered variant of {@link #textHover}. */
    protected void textCenterHover(String label, float centerX, float y, float size, float maxWidth, int color, boolean hovered) {
        float tw = textWidth(label, size);
        if (tw <= maxWidth) {
            text(label, centerX - tw / 2f, y, size, color);
        } else if (!hovered) {
            String shown = fit(label, size, maxWidth);
            text(shown, centerX - textWidth(shown, size) / 2f, y, size, color);
        } else {
            float x = centerX - maxWidth / 2f;
            this.r.pushClipRect(x * k, (y - 2f) * k, maxWidth * k, (size + 4f) * k);
            try {
                text(label, x - marqueeOffset(label, tw - maxWidth), y, size, color);
            } finally {
                this.r.popClipRect();
            }
        }
    }

    /** A 16×16 item icon; skipped when it would stick out of the current clip. */
    protected void item(ItemStack stack, float x, float y) {
        if (stack.isEmpty() || y < this.clipTop || y + 16 > this.clipBottom) return;
        DrawContext target = this.context;
        int left = Math.round(x);
        int top = Math.round(y);
        this.items.add(() -> target.drawItem(stack, left, top));
    }

    /** A square picture from the resources; skipped when it would stick out of the current clip. */
    protected void picture(Identifier texture, float x, float y, float size, int pixels) {
        if (y < this.clipTop || y + size > this.clipBottom) return;
        DrawContext target = this.context;
        int left = Math.round(x);
        int top = Math.round(y);
        int side = Math.round(size);
        this.items.add(() -> target.drawTexture(RenderPipelines.GUI_TEXTURED, texture, left, top, 0.0F, 0.0F,
                side, side, pixels, pixels, pixels, pixels));
    }

    /** Something drawn with the vanilla context after the panel, in screen coordinates (not the panel's). */
    protected void overlay(java.util.function.BiConsumer<DrawContext, Float> action) {
        DrawContext target = this.context;
        float factor = this.zoom;
        this.unscaled.add(() -> action.accept(target, factor));
    }

    /** The left button is held and moved by {@code dx} panel pixels, starting at the given point. */
    protected void dragged(double mx, double my, double dx) {
    }

    @Override
    public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        dragged(click.x() / this.zoom, click.y() / this.zoom, offsetX / this.zoom);
        return true;
    }

    protected boolean hovered(int mx, int my, float x, float y, float w, float h) {
        return inside(mx, my, x, y, w, h) && my >= this.clipTop && my <= this.clipBottom;
    }

    protected void hit(float x, float y, float w, float h, Runnable action) {
        float top = Math.max(y, this.clipTop);
        float bottom = Math.min(y + h, this.clipBottom);
        if (bottom > top) this.hits.add(new Hit(x, top, w, bottom - top, action));
    }

    protected void button(float x, float y, float w, float h, String label, int mx, int my, Runnable action) {
        boolean hover = hovered(mx, my, x, y, w, h);
        // Same pill look as the ClickGUI rows: theme-tinted fill (not black), thin accent outline, brightens on hover.
        rect(x, y, w, h, 4, hover
                ? ColorUtil.multAlpha(ColorUtil.multDark(accent(), 0.55f), 0.75f)
                : ColorUtil.multAlpha(ColorUtil.multDark(accent(), 0.45f), 0.55f));
        outline(x, y, w, h, 4, accent(hover ? 190 : 85));
        textCenterHover(label, x + w / 2, y + (h - 7.5F) / 2 + 0.5F, 7.5F, w - 6, WHITE, hover);
        hit(x, y, w, h, action);
    }

    protected void field(Field field, float x, float y, float w, float h, int mx, int my) {
        boolean active = this.focused == field;
        rect(x, y, w, h, 4, active ? accent(36) : accent(hovered(mx, my, x, y, w, h) ? 22 : 14));
        if (active) outline(x, y, w, h, 4, accent(140));
        boolean empty = field.value.isEmpty();
        String shown = empty ? (active ? "" : field.placeholder) : field.value.toString();
        while (!shown.isEmpty() && textWidth(shown, 9.5F) > w - 12) shown = shown.substring(1);
        text(shown, x + 6, y + (h - 9.5F) / 2, 9.5F, empty ? DIM : WHITE);
        if (active) {
            float caret = empty ? 0 : textWidth(shown, 9.5F);
            int alpha = (int) ((Math.sin(System.currentTimeMillis() / 250.0) + 1) / 2 * 255);
            rect(x + 7 + caret, y + 3, 1, h - 6, 0.5F, accent(alpha));
        }
        hit(x, y, w, h, () -> this.focused = field);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() != 0) return true;
        double x = click.x() / this.zoom;
        double y = click.y() / this.zoom;
        this.focused = null;
        for (int i = this.hits.size() - 1; i >= 0; i--) {
            Hit hit = this.hits.get(i);
            if (inside(x, y, hit.x(), hit.y(), hit.w(), hit.h())) {
                hit.action().run();
                break;
            }
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        scrolled(mx / this.zoom, my / this.zoom, vertical);
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (this.focused == null) return super.keyPressed(input);
        int key = input.key();
        boolean control = (input.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0;
        Field field = this.focused;
        if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER
                || key == GLFW.GLFW_KEY_TAB) {
            this.focused = null;
        } else if (key == GLFW.GLFW_KEY_BACKSPACE && !field.value.isEmpty()) {
            if (control) field.value.setLength(0);
            else field.value.setLength(field.value.offsetByCodePoints(field.value.length(), -1));
            field.changed.run();
        } else if (key == GLFW.GLFW_KEY_V && control) {
            field.append(MinecraftClient.getInstance().keyboard.getClipboard().trim());
            field.changed.run();
        }
        return true;
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (this.focused == null) return super.charTyped(input);
        this.focused.append(Character.toString(input.codepoint()));
        this.focused.changed.run();
        return true;
    }

    protected static boolean inside(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    protected static int argb(int red, int green, int blue, int alpha) {
        return ColorUtil.getColor(red, green, blue, alpha / 255.0F);
    }

    /** The selected theme's main color (same source the ClickGUI accents use). */
    protected int accent() {
        return Renderer2D.ColorUtil.getClientColor();
    }

    protected int accent(int alpha) {
        return Renderer2D.ColorUtil.replAlpha(accent(), alpha);
    }
}
