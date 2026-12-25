package realclient.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import realclient.module.api.setting.impl.BindSettings;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.utils.KeyUtil;

/**
 * RWHelper binds menu, adapted from Dimasik's BindMenuScreen layout/behavior:
 * 820x500 centered panel, sidebar with the assigned counter, search (Ctrl+F),
 * assigned-only filter, two-column item cards. Click a card, then press a key
 * or mouse button to assign; Esc cancels, Del/Backspace clears.
 */
@Environment(EnvType.CLIENT)
public final class RWBindMenuScreen extends Screen {

    public record Entry(String label, ItemStack icon, BindSettings bind) {
    }

    private static final float W = 820f;
    private static final float H = 500f;
    private static final int CARD_H = 72;
    private static final int ROW_STEP = 84;
    private static final int COLS = 2;

    private final Screen parent;
    private final List<Entry> entries;
    private final List<Entry> visible = new ArrayList<>();
    private TextFieldWidget search;
    private Entry capturing;
    private boolean assignedOnly;
    private double scroll;
    private double scrollTarget;
    private float ox;
    private float oy;
    private float scale = 1f;

    public RWBindMenuScreen(Screen parent, List<Entry> entries) {
        super(Text.literal("ReallyWorld · Bind Menu"));
        this.parent = parent;
        this.entries = List.copyOf(entries);
    }

    public static void open(List<Entry> entries) {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        mc.setScreen(new RWBindMenuScreen(mc.currentScreen, entries));
    }

    private void layout() {
        scale = Math.max(0.5f, Math.min((width - 24) / W, (height - 24) / H));
        ox = (width - W * scale) * 0.5f;
        oy = (height - H * scale) * 0.5f;
    }

    private int X(float designX) {
        return Math.round(ox + designX * scale);
    }

    private int Y(float designY) {
        return Math.round(oy + designY * scale);
    }

    private int SX(float designSize) {
        return Math.max(1, Math.round(designSize * scale));
    }

    @Override
    protected void init() {
        search = new TextFieldWidget(this.textRenderer, X(560), Y(24), SX(232), SX(22), Text.empty());
        search.setPlaceholder(Text.literal("Search items..."));
        search.setDrawsBackground(false);
        search.setMaxLength(64);
        this.addDrawableChild(search);
        layout();
        search.setX(X(560));
        search.setY(Y(24));
        search.setWidth(SX(232));
        search.setHeight(SX(22));
        filter();
    }

    private void filter() {
        visible.clear();
        String query = search == null ? "" : search.getText().trim().toLowerCase(Locale.ROOT);
        for (Entry entry : entries) {
            if (assignedOnly && entry.bind().key < 0) {
                continue;
            }
            if (!query.isEmpty()
                    && !entry.label().toLowerCase(Locale.ROOT).contains(query)
                    && !entry.bind().name.toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }
            visible.add(entry);
        }
        scrollTarget = 0;
        scroll = 0;
    }

    private int contentHeight() {
        int rows = (visible.size() + COLS - 1) / COLS;
        return Math.max(0, rows * ROW_STEP - 12);
    }

    private double maxScroll() {
        return Math.max(0, contentHeight() - SX(304));
    }

    private float cardX(int index) {
        return 188f + index % COLS * 312f;
    }

    private float cardY(int index) {
        return 132f + index / COLS * ROW_STEP - (float) scroll;
    }

    private boolean inside(double mx, double my, float designX, float designY, float designW, float designH) {
        double dx = (mx - ox) / scale;
        double dy = (my - oy) / scale;
        return dx >= designX && dx < designX + designW && dy >= designY && dy < designY + designH;
    }

    private static String keyName(int key) {
        return KeyUtil.getKey(key);
    }

    private void assign(Entry entry, int key) {
        entry.bind().set(key);
        if (realclient.RealClient.get != null && realclient.RealClient.get.configManager != null) {
            realclient.RealClient.get.configManager.autoSave();
        }
        capturing = null;
        if (assignedOnly && key < 0) {
            filter();
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (capturing != null) {
            return true;
        }
        if (!inside(mouseX, mouseY, 188, 132, 612, 304)) {
            return false;
        }
        scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget - verticalAmount * 42));
        return true;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        layout();
        double mx = click.x();
        double my = click.y();
        if (capturing != null) {
            assign(capturing, -100 - click.button());
            return true;
        }
        if (click.button() == 0 && inside(mx, my, 16, 450, 136, 32)) {
            this.close();
            return true;
        }
        if (click.button() == 0 && inside(mx, my, 654, 88, 146, 28)) {
            assignedOnly = !assignedOnly;
            filter();
            return true;
        }
        if (click.button() == 0 && inside(mx, my, 188, 132, 612, 304)) {
            for (int i = 0; i < visible.size(); i++) {
                if (inside(mx, my, cardX(i), cardY(i), 300, CARD_H)) {
                    capturing = visible.get(i);
                    return true;
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (capturing != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                capturing = null;
            } else if (key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) {
                assign(capturing, -1);
            } else if (key >= 0) {
                assign(capturing, key);
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            this.close();
            return true;
        }
        if (key == GLFW.GLFW_KEY_F && (input.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {
            this.setFocused(search);
            search.setFocused(true);
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (capturing != null) {
            return true;
        }
        boolean handled = super.charTyped(input);
        filter();
        return handled;
    }

    @Override
    public void close() {
        this.client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private void fillRect(DrawContext context, float designX, float designY, float designW, float designH, int color) {
        context.fill(X(designX), Y(designY), X(designX + designW), Y(designY + designH), color);
    }

    private void text(DrawContext context, String value, float designX, float designY, int color) {
        context.drawText(this.textRenderer, value, X(designX), Y(designY), color, false);
    }

    private void rightText(DrawContext context, String value, float designRightX, float designY, int color) {
        text(context, value, designRightX - this.textRenderer.getWidth(value) / scale, designY, color);
    }

    private String fit(String value, int maxWidth) {
        return this.textRenderer.trimToWidth(value, maxWidth);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        context.fill(0, 0, this.width, this.height, 0x80000000);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        layout();
        scroll += (scrollTarget - scroll) * 0.25;
        int theme = Renderer2D.ColorUtil.getClientColor();
        int bg = 0xFF121418;
        int line = 0xFF2A2E36;
        int textColor = 0xFFE8E8EE;
        int subText = 0xFF9A9AA6;
        int activeText = 0xFFFFFFFF;

        fillRect(context, 0, 0, W, H, bg);
        fillRect(context, 0, 0, W, 1.5f, theme);
        fillRect(context, 168, 16, 1, 468, line);
        fillRect(context, 180, 66, 628, 1, line);

        // sidebar
        text(context, "P", 72, 22, theme);
        fillRect(context, 16, 66, 136, 1, line);
        text(context, "CATEGORIES", 22, 84, subText);
        long assigned = entries.stream().filter(e -> e.bind().key >= 0).count();
        text(context, "ASSIGNED", 22, 300, subText);
        text(context, String.valueOf(assigned), 22, 318, theme);
        text(context, "/ " + entries.size(), 24 + this.textRenderer.getWidth(String.valueOf(assigned)) / scale + 6, 330, subText);
        fillRect(context, 22, 382, 124, 3, line);
        if (assigned > 0) {
            fillRect(context, 22, 382, 124f * assigned / Math.max(1, entries.size()), 3, theme);
        }
        text(context, "ReallyWorld", 22, 401, textColor);
        text(context, "Items and macros", 22, 419, subText);
        boolean backHover = inside(mouseX, mouseY, 16, 450, 136, 32);
        fillRect(context, 16, 450, 136, 32, backHover ? 0xFF2C3038 : 0xFF1C1F26);
        text(context, "< Back", 28, 460, activeText);
        rightText(context, "ESC", 143, 462, subText);

        // header
        text(context, "Bind Menu", 218, 24, activeText);
        text(context, "Client / ReallyWorld", 218, 42, subText);
        fillRect(context, 552, 20, 248, 30, 0xFF1A1D23);
        fillRect(context, 552, 20, 248, 1, line);
        rightText(context, "CTRL F", 792, 30, subText);
        search.setX(X(560));
        search.setY(Y(24));
        search.setWidth(SX(232));
        search.setHeight(SX(22));
        text(context, "Items", 199, 90, activeText);
        text(context, "Choose an item and assign a key", 199, 107, subText);

        // assigned-only filter
        boolean filterHover = inside(mouseX, mouseY, 654, 88, 146, 28);
        fillRect(context, 654, 88, 146, 28, filterHover ? 0xFF2C3038 : 0xFF1C1F26);
        fillRect(context, 663, 96, 13, 13, assignedOnly ? theme : 0xFF23262E);
        text(context, "Assigned only", 685, 95, assignedOnly ? activeText : textColor);

        // cards
        context.enableScissor(X(188), Y(132), X(800), Y(436));
        if (visible.isEmpty()) {
            String empty = search.getText().isBlank() ? "No items found" : "Nothing found";
            context.drawCenteredTextWithShadow(this.textRenderer, Text.literal(empty),
                    X(494), Y(275), subText);
        }
        for (int i = 0; i < visible.size(); i++) {
            Entry entry = visible.get(i);
            float cx = cardX(i);
            float cy = cardY(i);
            if (cy + CARD_H < 132 || cy > 436) {
                continue;
            }
            boolean hovered = inside(mouseX, mouseY, cx, cy, 300, CARD_H);
            boolean active = capturing == entry;
            int cardBg = active ? 0xFF32363F : hovered ? 0xFF22252D : 0xFF1A1C21;
            fillRect(context, cx, cy, 300, CARD_H, cardBg);
            fillRect(context, cx, cy, 300, 1, active ? theme : line);
            if (entry.icon() != null && !entry.icon().isEmpty()) {
                context.drawItem(entry.icon(), X(cx + 19), Y(cy + 24));
            }
            text(context, fit(entry.label(), SX(210)), cx + 64, cy + 16, activeText);
            int key = entry.bind().key;
            String status = active ? "Press a key" : key < 0 ? "Unassigned" : "Assigned";
            text(context, status, cx + 64, cy + 38, key < 0 && !active ? subText : theme);
            String chip = active ? "..." : keyName(key);
            int chipW = this.textRenderer.getWidth(chip) + 18;
            float chipDesignW = chipW / scale;
            float chipX = cx + 300 - 12 - chipDesignW;
            fillRect(context, chipX, cy + 24, chipDesignW, 24, active ? theme : 0xFF23262E);
            text(context, chip, chipX + 9 / scale, cy + 32, active ? 0xFF101216 : textColor);
        }
        context.disableScissor();

        // scrollbar
        double max = maxScroll();
        if (max > 0) {
            float thumb = Math.max(30f, 304f * SX(304) / Math.max(1, contentHeight()));
            float thumbY = 132f + (304f - thumb) * (float) (scroll / max);
            fillRect(context, 809, 132, 2, 304, line);
            fillRect(context, 809, thumbY, 2, thumb, theme);
        }

        // footer
        fillRect(context, 188, 449, 612, 1, line);
        String hint = capturing != null ? capturing.label() : "Click an item to assign a bind";
        text(context, fit(hint, SX(340)), 211, 462, textColor);
        text(context, capturing != null ? "Press a key or mouse button" : "Keyboard and mouse buttons", 211, 479, subText);
        rightText(context, capturing != null ? "DEL  Clear    ESC  Cancel" : visible.size() + " / " + entries.size(), 800, 470, subText);

        super.render(context, mouseX, mouseY, delta);
    }
}
