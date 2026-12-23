package realclient.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.ChatHudLine;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import realclient.mixin.ChatHudAccessor;
import realclient.renderengine.render.Renderer2D;

/**
 * Client-styled chat history window: every received message, search, smooth scrolling,
 * click a message to copy it.
 */
@Environment(EnvType.CLIENT)
public final class ChatHistoryScreen extends Screen {
    private static final Identifier PANEL = Identifier.of("realclient", "beautify/panel");
    private static final Identifier INSET = Identifier.of("realclient", "beautify/inset");
    private static final int LINE_H = 10;

    private record Line(OrderedText text, int messageIndex) {
    }

    private TextFieldWidget search;
    private final List<Line> lines = new ArrayList<>();
    private final List<String> messagePlain = new ArrayList<>();
    private String builtFor = null;
    private int builtCount = -1;
    private double scroll;
    private double scrollTarget;
    private long openedAt;
    private int copiedIndex = -1;
    private long copiedAt;

    public ChatHistoryScreen() {
        super(Text.literal("Chat history"));
    }

    private int panelW() {
        return Math.min(460, this.width - 40);
    }

    private int panelH() {
        return this.height - 50;
    }

    private int panelX() {
        return (this.width - panelW()) / 2;
    }

    private int panelY() {
        return 25;
    }

    @Override
    protected void init() {
        openedAt = System.currentTimeMillis();
        search = new TextFieldWidget(this.textRenderer, panelX() + 10, panelY() + 22, panelW() - 20, 14, Text.empty());
        search.setPlaceholder(Text.literal("Search..."));
        search.setDrawsBackground(false);
        search.setMaxLength(100);
        this.addDrawableChild(search);
        this.setInitialFocus(search);
        builtFor = null;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private void rebuild() {
        List<ChatHudLine> messages = ((ChatHudAccessor) this.client.inGameHud.getChatHud()).realclient$getMessages();
        String query = search.getText().trim().toLowerCase(Locale.ROOT);
        if (query.equals(builtFor) && messages.size() == builtCount) return;
        boolean stickToBottom = scrollTarget >= maxScroll() - 2;
        builtFor = query;
        builtCount = messages.size();
        lines.clear();
        messagePlain.clear();
        int wrapW = panelW() - 30;
        // messages are stored newest first; show oldest at the top
        for (int i = messages.size() - 1; i >= 0; i--) {
            Text content = messages.get(i).content();
            String plain = content.getString();
            if (!query.isEmpty() && !plain.toLowerCase(Locale.ROOT).contains(query)) continue;
            int index = messagePlain.size();
            messagePlain.add(plain);
            for (OrderedText line : this.textRenderer.wrapLines(content, wrapW)) {
                lines.add(new Line(line, index));
            }
        }
        if (stickToBottom || scrollTarget > maxScroll()) {
            scrollTarget = maxScroll();
            scroll = scrollTarget;
        }
    }

    private int listTop() {
        return panelY() + 42;
    }

    private int listHeight() {
        return panelH() - 52;
    }

    private double maxScroll() {
        return Math.max(0, lines.size() * LINE_H - listHeight());
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        context.fill(0, 0, this.width, this.height, 0x66000000);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        rebuild();
        float appear = Math.min(1f, (System.currentTimeMillis() - openedAt) / 160f);
        appear = 1f - (1f - appear) * (1f - appear) * (1f - appear);
        int alpha = (int) (255 * appear);
        int white = (alpha << 24) | 0xFFFFFF;
        int theme = Renderer2D.ColorUtil.getClientColor() & 0xFFFFFF;

        scroll += (scrollTarget - scroll) * 0.35;
        int px = panelX();
        int py = panelY() + (int) ((1f - appear) * 10);
        int pw = panelW();
        int ph = panelH();

        context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, PANEL, px, py, pw, ph, white);
        context.drawText(this.textRenderer, this.title, px + 10, py + 8, (alpha << 24) | 0xE8E8EE, false);
        String count = messagePlain.size() + "";
        context.drawText(this.textRenderer, count, px + pw - 10 - this.textRenderer.getWidth(count), py + 8,
                (alpha << 24) | theme, false);
        context.fill(px + 10, py + 18, px + 50, py + 19, ((int) (200 * appear) << 24) | theme);
        context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, INSET, px + 6, py + 20, pw - 12, 16, white);
        search.setY(py + 24);

        int top = listTop() + (py - panelY());
        int height = listHeight();
        context.enableScissor(px + 6, top, px + pw - 6, top + height);
        int hoveredMessage = -1;
        int firstLine = (int) (scroll / LINE_H);
        for (int i = Math.max(0, firstLine - 1); i < lines.size(); i++) {
            int ly = top + i * LINE_H - (int) Math.round(scroll);
            if (ly > top + height) break;
            Line line = lines.get(i);
            boolean hovered = mouseX >= px + 8 && mouseX <= px + pw - 14 && mouseY >= ly && mouseY < ly + LINE_H
                    && mouseY >= top && mouseY <= top + height;
            if (hovered) hoveredMessage = line.messageIndex();
            if (line.messageIndex() == hoveredMessage || line.messageIndex() == copiedIndex && System.currentTimeMillis() - copiedAt < 700) {
                context.fill(px + 8, ly, px + pw - 14, ly + LINE_H, line.messageIndex() == copiedIndex ? (70 << 24) | theme : 0x18FFFFFF);
            }
            context.drawText(this.textRenderer, line.text(), px + 12, ly + 1, white, false);
        }
        context.disableScissor();
        hoveredLine = hoveredMessage;

        // scrollbar
        double max = maxScroll();
        if (max > 0) {
            int barH = Math.max(14, (int) (height * (height / (double) (lines.size() * LINE_H))));
            int barY = top + (int) ((height - barH) * (scroll / max));
            context.fill(px + pw - 10, barY, px + pw - 8, barY + barH, ((int) (200 * appear) << 24) | theme);
        }
        if (lines.isEmpty()) {
            Text empty = Text.literal(search.getText().isBlank() ? "Chat is empty" : "Nothing found");
            context.drawCenteredTextWithShadow(this.textRenderer, empty, px + pw / 2, top + height / 2, 0xFF9A9AA2);
        }
        super.render(context, mouseX, mouseY, delta);
    }

    private int hoveredLine = -1;

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget - verticalAmount * LINE_H * 3));
        return true;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() == 0 && hoveredLine >= 0 && hoveredLine < messagePlain.size()) {
            this.client.keyboard.setClipboard(messagePlain.get(hoveredLine));
            copiedIndex = hoveredLine;
            copiedAt = System.currentTimeMillis();
            realclient.utils.render.utils.SoundUtil.playUi("typing", 0.3F);
            return true;
        }
        return super.mouseClicked(click, doubled);
    }
}
