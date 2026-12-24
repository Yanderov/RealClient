package realclient.bots.ui;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntPredicate;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import org.lwjgl.glfw.GLFW;
import realclient.RealClient;
import realclient.bots.BotManager;
import realclient.bots.BotSession;
import realclient.bots.BotState;
import realclient.renderengine.MainFramebufferBridge;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.render.Renderer2D;
import realclient.renderengine.render.pipeline.FrameBlurCache;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;

/** SantaClient's bot menu: the account list, one account's state, inventory, screen and chat, and a message line. */
@Environment(EnvType.CLIENT)
public final class BotsScreen extends Screen {
    public static final BotsScreen INSTANCE = new BotsScreen();

    private enum View { INVENTORY, SCREEN, CHAT }

    private enum Edit { IP, PASSWORD }

    private static final class Field {
        private final StringBuilder value = new StringBuilder();
        private final int limit;
        private final IntPredicate allowed;
        private String placeholder;
        private boolean masked;

        private Field(String placeholder, int limit, IntPredicate allowed, boolean masked) {
            this.placeholder = placeholder;
            this.limit = limit;
            this.allowed = allowed;
            this.masked = masked;
        }

        private void type(String text) {
            text.codePoints().forEach(c -> {
                if (value.length() < limit && allowed.test(c)) value.appendCodePoint(c);
            });
        }

        private void backspace() {
            if (!value.isEmpty()) value.deleteCharAt(value.length() - 1);
        }

        private void set(String text) {
            value.setLength(0);
            type(text);
        }

        private String shown() {
            return masked ? "*".repeat(value.length()) : value.toString();
        }
    }

    private record Hit(float x, float y, float w, float h, Runnable action, int button) {
    }

    private static final String[] NAMES = {"Shadow", "Night", "Cyber", "Swift", "Ghost", "Frost", "Storm", "Pixel", "Toxic", "Lucky"};
    private static final FontObject FONT = FontRegistry.OUT_MED;
    private static final int WHITE = argb(255, 255, 255, 255);
    private static final int GRAY = argb(140, 140, 150, 255);
    private static final int DIM = argb(105, 105, 115, 255);
    private static final int GREEN = argb(52, 196, 92, 255);
    private static final int ORANGE = argb(230, 138, 16, 255);
    private static final int RED = argb(235, 80, 80, 255);

    /** The selected GUI theme color, like every other themed panel screen. */
    private int accent() {
        return Renderer2D.ColorUtil.getClientColor();
    }

    private int accent(int alpha) {
        return Renderer2D.ColorUtil.replAlpha(accent(), alpha);
    }

    private final Field name = new Field("Nickname", 16, c -> Character.isLetterOrDigit(c) && c < 128 || c == '_', false);
    private final Field ip = new Field("Server IP", 64, c -> c > 32 && c != 127, false);
    private final Field password = new Field("Password (auto /login)", 32, c -> c > 32 && c != 127, true);
    private final Field message = new Field("Type a message", 256, c -> c >= 32 && c != 127, false);
    private final Field edit = new Field("", 64, c -> c > 32 && c != 127, false);
    private BotSession editing;
    private Edit editKind;
    private BotSession selected;
    private boolean adding;
    private View view = View.INVENTORY;
    private boolean fromAll;
    private Field focused;
    /** Mouse button of the click currently being dispatched to a Hit (0 left, 1 right). */
    private int clickButton;
    private String status;
    private boolean statusError;
    private long statusAt;
    private float scroll;
    private float shownScroll;
    private float minScroll;
    private float listX;
    private float listY;
    private float listW;
    private float listH;
    private final List<Hit> hits = new ArrayList<>();
    private final List<Runnable> vanilla = new ArrayList<>();
    private final Map<BotSession, BotMinimap> maps = new IdentityHashMap<>();
    private float clipTop = Float.NEGATIVE_INFINITY;
    private float clipBottom = Float.POSITIVE_INFINITY;
    private Renderer2D r;
    private DrawContext context;
    private float k = 1.0F;
    /** The layout is made for 620×400; smaller windows shrink it as a whole. */
    private float zoom = 1.0F;
    private final List<Runnable> models = new ArrayList<>();

    private BotsScreen() {
        super(Text.literal("Bots"));
    }

    @Override
    protected void init() {
        fillCurrentServer();
        closeEdit();
        this.focused = null;
        this.adding = false;
    }

    private void fillCurrentServer() {
        if (!this.ip.value.isEmpty()) return;
        ServerInfo server = MinecraftClient.getInstance().getCurrentServerEntry();
        if (server != null && server.address != null) this.ip.set(server.address);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
    }

    @Override
    public void removed() {
        this.focused = null;
        closeEdit();
        BotManager.get().save();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.getWindow() == null || !RealClient.isModInitialized()) return;
        int fbWidth = mc.getWindow().getFramebufferWidth();
        int fbHeight = mc.getWindow().getFramebufferHeight();
        if (fbWidth <= 0 || fbHeight <= 0 || this.width <= 0) return;
        this.context = context;
        this.zoom = Math.min(1.0F, Math.min((this.width - 20) / 620.0F, (this.height - 20) / 400.0F));
        this.k = (float) fbWidth / this.width * this.zoom;
        this.vanilla.clear();
        this.models.clear();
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
                draw(Math.round(mouseX / this.zoom), Math.round(mouseY / this.zoom));
            } finally {
                this.r.end();
            }
        } finally {
            GlState.pop(snapshot);
        }
        // items, the bot's model and its map go through the vanilla GUI layer, above the panel
        context.getMatrices().pushMatrix();
        context.getMatrices().scale(this.zoom, this.zoom);
        for (Runnable action : this.vanilla) action.run();
        context.getMatrices().popMatrix();
        for (Runnable action : this.models) action.run();
    }

    private final java.util.List<BotSession> sessionsBuffer = new java.util.ArrayList<>();

    private void draw(int mouseX, int mouseY) {
        BotManager manager = BotManager.get();
        float screenWidth = this.width / this.zoom;
        float screenHeight = this.height / this.zoom;
        float w = 620.0F;
        float h = 400.0F;
        float x = (screenWidth - w) / 2.0F;
        float y = (screenHeight - h) / 2.0F;
        rect(0, 0, screenWidth, screenHeight, 0, argb(0, 0, 0, 60));
        boolean glass = realclient.module.impl.visuals.Beautify.menuGlass();
        if (glass) {
            this.r.glass(x * k, y * k, w * k, h * k, 8 * k, ColorUtil.glassTint(), 1.0F,
                    realclient.module.impl.misc.ClickGui.silaBlurs.get().floatValue(), 2f, 1.0f, 0.2f, 35f, true);
            rect(x, y, w, h, 8, ColorUtil.multAlpha(ColorUtil.multDark(accent(), 0.16f), 0.45f));
        } else {
            this.r.blur(x * k, y * k, w * k, h * k, 10, 8 * k, 1.0F);
            rect(x, y, w, h, 8, ColorUtil.multAlpha(ColorUtil.multDark(accent(), 0.16f), 0.80f));
            outline(x, y, w, h, 8, accent(85));
        }
        text("Bots", x + 12, y + 11, 10, WHITE);
        String counter = manager.onlineCount() + " / " + manager.maxBots();
        text(counter, x + w - 12 - textWidth(counter, 8), y + 12, 8, GRAY);
        if (this.status != null && System.currentTimeMillis() - this.statusAt < 4000L) {
            float from = x + 24 + textWidth("Bots", 10);
            float room = x + w - 30 - textWidth(counter, 8) - from;
            text(fit(this.status, 7.5F, room), from, y + 12.5F, 7.5F, this.statusError ? RED : GREEN);
        }

        List<BotSession> sessions = this.sessionsBuffer;
        sessions.clear();
        sessions.add(manager.main());
        sessions.addAll(manager.bots());
        this.maps.keySet().removeIf(session -> {
            if (sessions.contains(session)) return false;
            this.maps.get(session).close();
            return true;
        });
        if (this.selected == null || !sessions.contains(this.selected)) this.selected = manager.view();
        if (this.editing != null && this.editing != this.selected) closeEdit();

        float top = y + 30;
        float barHeight = 20;
        float contentHeight = h - 30 - 10 - barHeight - 8;
        float leftWidth = Math.min(170.0F, w * 0.3F);
        drawList(sessions, x + 10, top, leftWidth, contentHeight, mouseX, mouseY);
        float rightX = x + 10 + leftWidth + 8;
        float rightWidth = x + w - 10 - rightX;
        rect(rightX, top, rightWidth, contentHeight, 6, accent(20));
        if (this.adding) drawAddForm(rightX, top, rightWidth, mouseX, mouseY);
        else drawDetails(this.selected, rightX, top, rightWidth, contentHeight, mouseX, mouseY);
        drawMessageBar(x + 10, top + contentHeight + 8, w - 20, barHeight, mouseX, mouseY);
    }

    private void drawList(List<BotSession> sessions, float x, float y, float w, float h, int mx, int my) {
        BotManager manager = BotManager.get();
        rect(x, y, w, h, 6, accent(20));
        this.listX = x;
        this.listY = y + 5;
        this.listW = w;
        this.listH = h - 5 - 16 - 12;
        this.shownScroll += (this.scroll - this.shownScroll) * 0.3F;
        this.clipTop = this.listY;
        this.clipBottom = this.listY + this.listH;
        this.r.pushClipRect(this.listX * k, this.listY * k, this.listW * k, this.listH * k);
        try {
            for (int i = 0; i < sessions.size(); i++) {
                BotSession session = sessions.get(i);
                float rowY = this.listY + this.shownScroll + i * 37.0F;
                if (rowY + 34 < this.listY || rowY > this.listY + this.listH) continue;
                boolean chosen = session == this.selected && !this.adding;
                boolean hover = inside(mx, my, x + 5, rowY, w - 10, 34) && my >= this.clipTop && my <= this.clipBottom;
                if (chosen || hover) rect(x + 5, rowY, w - 10, 34, 5, accent(chosen ? 44 : 20));
                rect(x + 12, rowY + 10.5F, 4, 4, 2, statusColor(session));
                textHover(displayName(session), x + 21, rowY + 8, 8.5F, w - 32, WHITE, hover);
                textHover(subtitle(session), x + 21, rowY + 19.5F, 7, w - 32, manager.isForeground(session) ? GRAY : DIM, hover);
                hit(x + 5, rowY, w - 10, 34, () -> {
                    this.selected = session;
                    this.adding = false;
                    closeEdit();
                });
            }
        } finally {
            this.r.popClipRect();
            this.clipTop = Float.NEGATIVE_INFINITY;
            this.clipBottom = Float.POSITIVE_INFINITY;
        }
        float total = sessions.size() * 37.0F - 3.0F;
        this.minScroll = Math.min(this.listH - total, 0.0F);
        this.scroll = MathHelper.clamp(this.scroll, this.minScroll, 0.0F);
        float buttonY = y + h - 22;
        float buttonWidth = (w - 14) / 2.0F;
        boolean full = manager.bots().size() >= manager.maxBots();
        button(x + 5, buttonY, buttonWidth, 16, full ? "Limit " + manager.maxBots() : "+ add",
                this.adding ? GREEN : 0, !full, mx, my, this::toggleAddForm);
        BotSession chosen = this.selected;
        button(x + 9 + buttonWidth, buttonY, buttonWidth, 16, "Delete", 0,
                !this.adding && chosen != null && chosen != manager.main(), mx, my, () -> removeBot(chosen));
    }

    private void drawDetails(BotSession session, float panelX, float top, float panelWidth, float panelHeight, int mx, int my) {
        BotManager manager = BotManager.get();
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean viewing = manager.isForeground(session);
        ClientPlayerEntity player = viewing ? mc.player : session.player();
        ClientWorld world = viewing ? mc.world : session.world();
        if (world == null) player = null;

        float x = panelX + 10;
        float w = panelWidth - 20;
        float y = top + 9;
        textHover(displayName(session), x, y, 10, w - 90, WHITE, inside(mx, my, x, y, Math.max(w - 90, 1f), 14));
        String state = viewing ? "On screen" : stateText(session);
        text(state, x + w - textWidth(state, 7.5F), y + 1.5F, 7.5F, DIM);
        y += 17;

        float health = player != null ? player.getHealth() : 0.0F;
        float maxHealth = player != null ? Math.max(1.0F, player.getMaxHealth()) : 20.0F;
        String healthText = player != null ? Math.round(health) + " / " + Math.round(maxHealth) : "- / -";
        text(healthText, x, y, 7.5F, GRAY);
        float barX = x + textWidth(healthText, 7.5F) + 8;
        float barWidth = x + w - barX;
        rect(barX, y + 2.5F, barWidth, 3, 1.5F, accent(20));
        if (player != null) {
            float part = MathHelper.clamp(health / maxHealth, 0.0F, 1.0F);
            rect(barX, y + 2.5F, barWidth * part, 3, 1.5F, health <= 6.0F ? RED : GREEN);
        }
        y += 13;

        String position = "-";
        String ping = "-";
        if (player != null) {
            String dimension = world.getRegistryKey() == World.NETHER ? "Nether"
                    : world.getRegistryKey() == World.END ? "The End" : "World";
            position = dimension + " " + player.getBlockX() + " " + player.getBlockY() + " " + player.getBlockZ();
            PlayerListEntry entry = player.networkHandler.getPlayerListEntry(player.getUuid());
            ping = (entry != null ? entry.getLatency() : 0) + " ms";
        }
        float tile = (w - 10) / 3.0F;
        tile(x, y, tile, "Server", serverText(session));
        tile(x + tile + 5, y, tile, "Position", position);
        tile(x + (tile + 5) * 2, y, tile, "Ping", ping);

        y += 32;

        float buttonsY = top + panelHeight - 9 - 79;
        text(switch (this.view) {
            case INVENTORY -> "Inventory";
            case SCREEN -> "Bot screen";
            case CHAT -> "Bot chat";
        }, x, y, 7, DIM);
        float viewY = y + 11;
        float viewHeight = buttonsY - 8 - viewY;
        switch (this.view) {
            case INVENTORY -> drawInventory(session, player, x, viewY, w, viewHeight, y, mx, my);
            case SCREEN -> drawBotScreen(session, player, world, x, viewY, w, viewHeight, mx, my);
            case CHAT -> drawChat(session, x, viewY, w, viewHeight);
        }
        drawActions(session, x, buttonsY, w, mx, my);
    }

    private void tile(float x, float y, float w, String label, String value) {
        rect(x, y, w, 25, 4, accent(22));
        textCenter(label, x + w / 2, y + 4.5F, 6.5F, DIM);
        textCenter(fit(value, 7.5F, w - 8), x + w / 2, y + 13.5F, 7.5F, WHITE);
    }

    private void drawInventory(BotSession session, ClientPlayerEntity player, float x, float y, float w, float h, float labelY, int mx, int my) {
        float size = Math.min((w - 24) / 9.0F, (h - 16) / 5.0F);
        size = Math.max(12.0F, Math.min(size, 34.0F));
        float left = x + (w - (size * 9 + 24)) / 2.0F;
        ItemStack hovered = ItemStack.EMPTY;
        EquipmentSlot[] armor = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < armor.length; i++) {
            ItemStack stack = player != null ? player.getEquippedStack(armor[i]) : ItemStack.EMPTY;
            if (slot(session, stack, 5 + i, left + i * (size + 3), y, size, false, mx, my)) hovered = stack;
        }
        ItemStack offhand = player != null ? player.getEquippedStack(EquipmentSlot.OFFHAND) : ItemStack.EMPTY;
        if (slot(session, offhand, 45, left + 8 * (size + 3), y, size, false, mx, my)) hovered = offhand;
        float mainY = y + size + 8;
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                ItemStack stack = player != null ? player.getInventory().getStack(9 + row * 9 + column) : ItemStack.EMPTY;
                if (slot(session, stack, 9 + row * 9 + column, left + column * (size + 3), mainY + row * (size + 3), size, false, mx, my)) hovered = stack;
            }
        }
        float hotbarY = mainY + 3 * (size + 3) + 5;
        int selectedSlot = player != null ? player.getInventory().getSelectedSlot() : -1;
        for (int column = 0; column < 9; column++) {
            ItemStack stack = player != null ? player.getInventory().getStack(column) : ItemStack.EMPTY;
            if (slot(session, stack, 36 + column, left + column * (size + 3), hotbarY, size, column == selectedSlot, mx, my)) hovered = stack;
        }
        // Item held on the cursor follows the mouse.
        ItemStack cursor = player != null ? player.currentScreenHandler.getCursorStack() : ItemStack.EMPTY;
        if (cursor != null && !cursor.isEmpty()) {
            int cursorX = mx + 6;
            int cursorY = my + 6;
            DrawContext target = this.context;
            this.vanilla.add(() -> {
                target.drawItem(cursor, cursorX, cursorY);
                target.drawStackOverlay(MinecraftClient.getInstance().textRenderer, cursor, cursorX, cursorY);
            });
        }
        String label = !hovered.isEmpty() ? hovered.getName().getString() : player == null ? "no data" : null;
        if (label != null) {
            label = fit(label, 7, w - 70);
            text(label, x + w - textWidth(label, 7), labelY, 7, hovered.isEmpty() ? DIM : WHITE);
        }
    }

    private boolean slot(BotSession session, ItemStack stack, int handlerSlot, float x, float y, float size, boolean chosen, int mx, int my) {
        boolean hover = inside(mx, my, x, y, size, size) && !stack.isEmpty();
        if (session != null && session.player() != null) {
            hitAny(x, y, size, size, () -> clickBotSlot(session, handlerSlot));
        }
        rect(x, y, size, size, 3.5F, chosen ? accent(44) : hover ? accent(24) : accent(14));
        if (chosen) outline(x, y, size, size, 3.5F, accent());
        if (!stack.isEmpty()) {
            int itemX = Math.round(x + (size - 16) / 2.0F);
            int itemY = Math.round(y + (size - 16) / 2.0F);
            DrawContext target = this.context;
            this.vanilla.add(() -> {
                target.drawItem(stack, itemX, itemY);
                target.drawStackOverlay(MinecraftClient.getInstance().textRenderer, stack, itemX, itemY);
            });
        }
        return hover;
    }

    private void drawChat(BotSession session, float x, float y, float w, float h) {
        rect(x, y, w, h, 4, accent(18));
        List<String> lines = session.lastChat(Math.max(1, (int) ((h - 8) / 10)));
        if (lines.isEmpty()) {
            textCenter("Chat is empty", x + w / 2, y + h / 2 - 4, 8, DIM);
            return;
        }
        float lineY = y + h - 5 - lines.size() * 10;
        for (String line : lines) {
            text(fit(line, 7.5F, w - 12), x + 6, lineY + 1, 7.5F, argb(225, 225, 230, 255));
            lineY += 10;
        }
    }

    private void drawBotScreen(BotSession session, ClientPlayerEntity player, ClientWorld world,
                               float x, float y, float w, float h, int mx, int my) {
        BotManager manager = BotManager.get();
        rect(x, y, w, h, 4, ColorUtil.multDark(accent(), 0.10f));
        if (world == null || player == null) {
            int color = GRAY;
            String title = switch (session.state()) {
                case CONNECTING -> "Connecting...";
                case CONNECTED -> "Loading world...";
                case ERROR -> "Error";
                default -> "Offline";
            };
            if (session.state() == BotState.ERROR) color = RED;
            if (session == manager.main()) title = "Not in game";
            textCenter(title, x + w / 2, y + h / 2 - 10, 10, color);
            if (session.error() != null && session.state() != BotState.CONNECTING) {
                textCenter(fit(session.error(), 7.5F, w - 12), x + w / 2, y + h / 2 + 4, 7.5F, DIM);
            }
            long wait = manager.reconnectIn(session);
            if (wait >= 0) textCenter("Reconnect in " + (wait / 1000 + 1) + "s", x + w / 2, y + h / 2 + 15, 7.5F, ORANGE);
            return;
        }
        Identifier map = this.maps.computeIfAbsent(session, key -> new BotMinimap()).update(world, player);
        DrawContext target = this.context;
        List<String> lines = new ArrayList<>(session.lastChat(3));
        String actionBar = session.actionBar() != null && System.currentTimeMillis() - session.actionBarAt() < 3000L
                ? session.actionBar() : null;
        ClientPlayerEntity bot = player;
        ClientWorld botWorld = world;
        float modelRight = x + w - 4;
        float fit = this.zoom;
        if (bot.isAlive()) {
            this.models.add(() -> InventoryScreen.drawEntity(target,
                    (int) ((modelRight - h * 0.45F) * fit), (int) ((y + 6) * fit),
                    (int) (modelRight * fit), (int) ((y + h - 2) * fit),
                    Math.max(4, (int) (h * 0.2F * fit)), 0.0625F, mx * fit, my * fit, bot));
        }
        this.vanilla.add(() -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            float ratio = Math.min(1.0F, h / w);
            float v = (1.0F - ratio) / 2.0F * BotMinimap.SIZE;
            int left = Math.round(x);
            int top = Math.round(y);
            int width = Math.round(w);
            int height = Math.round(h);
            target.drawTexture(RenderPipelines.GUI_TEXTURED, map, left, top, 0.0F, v, width, height,
                    BotMinimap.SIZE, Math.round(BotMinimap.SIZE * ratio), BotMinimap.SIZE, BotMinimap.SIZE);
            target.fill(left, top, left + width, top + height, 0x28000000);
            float scale = w / BotMinimap.SIZE;
            float centerX = x + w / 2;
            float centerY = y + h / 2;
            for (Entity entity : botWorld.getEntities()) {
                if (entity == bot) continue;
                boolean isPlayer = entity instanceof PlayerEntity;
                if (!isPlayer && !(entity instanceof Monster)) continue;
                float dx = (float) (entity.getX() - bot.getX()) * scale;
                float dz = (float) (entity.getZ() - bot.getZ()) * scale;
                if (Math.abs(dx) > w / 2 - 2 || Math.abs(dz) > h / 2 - 2) continue;
                dot(target, centerX + dx, centerY + dz, 3, isPlayer ? 0xFFFF4646 : 0xFFFFAA28);
            }
            float yaw = (float) Math.toRadians(bot.getYaw());
            for (int i = 1; i <= 3; i++) {
                float distance = i * 2.6F;
                dot(target, centerX - MathHelper.sin(yaw) * distance, centerY + MathHelper.cos(yaw) * distance, 2,
                        (230 - i * 50) << 24 | 0xFFFFFF);
            }
            dot(target, centerX, centerY, 5, 0xFFFFFFFF);
            int right = (int) (x + w - 4);
            int modelLeft = (int) (right - h * 0.45F);
            if (!bot.isAlive()) {
                target.drawCenteredTextWithShadow(mc.textRenderer, "DEAD", (int) centerX, (int) centerY - 18, 0xFFEB5050);
            }
            int room = (int) (w - (right - modelLeft) - 14);
            int lineY = (int) (y + h - 4 - lines.size() * 9);
            if (actionBar != null) {
                target.drawTextWithShadow(mc.textRenderer, mc.textRenderer.trimToWidth(actionBar, room),
                        (int) x + 6, lineY - 11, 0xFFFFE678);
            }
            for (String line : lines) {
                String shown = mc.textRenderer.trimToWidth(line, room);
                target.fill((int) x + 4, lineY - 1, (int) x + 10 + mc.textRenderer.getWidth(shown), lineY + 8, 0x78000000);
                target.drawTextWithShadow(mc.textRenderer, shown, (int) x + 7, lineY, 0xFFEBEBEB);
                lineY += 9;
            }
        });
    }

    private static void dot(DrawContext context, float x, float y, int size, int color) {
        int left = Math.round(x - size / 2.0F);
        int top = Math.round(y - size / 2.0F);
        context.fill(left, top, left + size, top + size, color);
    }

    private void drawActions(BotSession session, float x, float y, float w, int mx, int my) {
        BotManager manager = BotManager.get();
        boolean isMain = session == manager.main();
        boolean viewing = manager.isForeground(session);
        boolean online = isMain ? mainOnline() : session.isConnected();
        float third = (w - 10) / 3.0F;
        button(x, y, third, 16, viewing ? "On screen" : "Play", 0, !viewing && (isMain || session.isInWorld()), mx, my, () -> {
            if (isMain) manager.switchToMain();
            else manager.switchTo(session);
        });
        button(x + third + 5, y, third, 16, "Go to /hub", ORANGE, online, mx, my, () -> {
            manager.send(session, "/hub");
            say(displayName(session) + ": /hub", false);
        });
        boolean active = session.state() == BotState.CONNECTED || session.state() == BotState.CONNECTING;
        button(x + (third + 5) * 2, y, third, 16, !active && !isMain ? "Connect" : "Disconnect", 0, !isMain, mx, my, () -> {
            if (active) {
                manager.disconnect(session);
                say("Bot " + session.name() + " disabled", false);
            } else {
                manager.reconnect(session);
                say("Bot " + session.name() + " joining " + session.ip(), false);
            }
        });
        float second = y + 21;
        if (this.editing == session) {
            field(this.edit, x, second, w - 64, 16, mx, my);
            button(x + w - 60, second, 40, 16, "OK", GREEN, true, mx, my, this::applyEdit);
            button(x + w - 16, second, 16, 16, "X", 0, true, mx, my, this::closeEdit);
        } else {
            boolean hasPassword = !isMain && session.password() != null && !session.password().isBlank();
            button(x, second, third, 16, "Reconnect", !isMain && session.autoReconnect() ? GREEN : 0, !isMain, mx, my,
                    () -> manager.update(session, null, null, !session.autoReconnect()));
            button(x + third + 5, second, third, 16, "Auto-login", hasPassword ? GREEN : 0, !isMain, mx, my,
                    () -> openEdit(session, Edit.PASSWORD));
            button(x + (third + 5) * 2, second, third, 16, "Change IP", 0, !isMain, mx, my,
                    () -> openEdit(session, Edit.IP));
        }
        float lastRow = y + 42;
        float half = (w - 5) / 2.0F;
        button(x, lastRow, half, 16, "Bot screen", this.view == View.SCREEN ? GREEN : 0, true, mx, my,
                () -> this.view = this.view == View.SCREEN ? View.INVENTORY : View.SCREEN);
        button(x + half + 5, lastRow, half, 16, "Bot chat", this.view == View.CHAT ? GREEN : 0, true, mx, my,
                () -> this.view = this.view == View.CHAT ? View.INVENTORY : View.CHAT);
        float configRow = y + 63;
        // Opens the bot itself: its config is edited in the ClickGUI while it is on screen
        // (autosave then writes into the bot's own profile instead of the main one).
        button(x, configRow, half, 16, isMain ? "Config: global" : "Config: " + session.name(),
                0, !isMain && session.isInWorld(), mx, my, () -> {
                    if (manager.switchTo(session)) {
                        say("Editing " + session.name() + " config", false);
                    }
                });
        button(x + half + 5, configRow, half, 16, "Reset bot config", 0, !isMain, mx, my, () -> {
            manager.resetProfile(session);
            say("Config of " + session.name() + " reset to empty", false);
        });
    }

    private void drawAddForm(float panelX, float top, float panelWidth, int mx, int my) {
        BotManager manager = BotManager.get();
        float w = Math.min(panelWidth - 20, 300);
        float x = panelX + (panelWidth - w) / 2.0F;
        float y = top + 9;
        float h = 18;
        text("New bot", x, y, 10, WHITE);
        button(panelX + panelWidth - 26, y - 3, 16, 16, "X", 0, true, mx, my, () -> this.adding = false);
        y += 24;
        text("Nickname", x, y, 7, DIM);
        y += 10;
        field(this.name, x, y, w - h - 4, h, mx, my);
        button(x + w - h, y, h, h, "?", 0, true, mx, my, this::randomName);
        y += h + 9;
        text("Server IP", x, y, 7, DIM);
        y += 10;
        field(this.ip, x, y, w, h, mx, my);
        y += h + 9;
        text("Password for auto /login - optional", x, y, 7, DIM);
        y += 10;
        field(this.password, x, y, w, h, mx, my);
        y += h + 12;
        boolean full = manager.bots().size() >= manager.maxBots();
        button(x + (w - 110) / 2.0F, y, 110, h, full ? "Limit " + manager.maxBots() : "+ Add", GREEN, !full, mx, my, this::addBot);
        textCenter("Enter - add   ·   Tab - next field", x + w / 2.0F, y + h + 6, 7, DIM);
    }

    private void drawMessageBar(float x, float y, float w, float h, int mx, int my) {
        float allWidth = 92;
        float sendWidth = 24;
        field(this.message, x, y, w - allWidth - sendWidth - 8, h, mx, my);
        button(x + w - allWidth - sendWidth - 4, y, sendWidth, h, ">", 0, !this.message.value.isEmpty(), mx, my, this::sendMessage);
        button(x + w - allWidth, y, allWidth, h, "All bots", this.fromAll ? GREEN : 0, true, mx, my,
                () -> this.fromAll = !this.fromAll);
    }

    private void button(float x, float y, float w, float h, String label, int color, boolean enabled, int mx, int my, Runnable action) {
        boolean hover = enabled && inside(mx, my, x, y, w, h) && my >= this.clipTop && my <= this.clipBottom;
        // Unified glass button (PanelScreen recipe): dark translucent fill + thin accent
        // outline. Explicitly colored buttons keep their tint but get the same outline.
        int fill;
        if (!enabled) fill = ColorUtil.multAlpha(ColorUtil.multDark(accent(), 0.35f), 0.40f);
        else if (color != 0) fill = hover ? brighter(color) : color;
        else fill = hover
                ? ColorUtil.multAlpha(ColorUtil.multDark(accent(), 0.55f), 0.75f)
                : ColorUtil.multAlpha(ColorUtil.multDark(accent(), 0.45f), 0.55f);
        rect(x, y, w, h, 4, fill);
        outline(x, y, w, h, 4, enabled ? accent(hover ? 190 : 85) : accent(30));
        float size = h >= 18 ? 8 : 7.5F;
        textCenterHover(label, x + w / 2, y + (h - size) / 2 + 0.5F, size, w - 6, enabled ? WHITE : DIM, hover);
        if (enabled) hit(x, y, w, h, action);
    }

    private void field(Field field, float x, float y, float w, float h, int mx, int my) {
        boolean active = this.focused == field;
        boolean hover = inside(mx, my, x, y, w, h);
        rect(x, y, w, h, 4, accent(active ? 36 : hover ? 22 : 14));
        if (active) outline(x, y, w, h, 4, accent(120));
        float size = h >= 18 ? 10 : 9.0F;
        boolean empty = field.value.isEmpty();
        String shown = empty ? (active ? "" : field.placeholder) : field.shown();
        while (!shown.isEmpty() && textWidth(shown, size) > w - 12) shown = shown.substring(1);
        text(shown, x + 6, y + (h - size) / 2, size, empty ? DIM : WHITE);
        if (active) {
            float caret = empty ? 0 : textWidth(shown, size);
            int alpha = (int) ((Math.sin(System.currentTimeMillis() / 250.0) + 1) / 2 * 255);
            rect(x + 7 + caret, y + 3, 1, h - 6, 0.5F, accent(alpha));
        }
        hit(x, y, w, h, () -> this.focused = field);
    }

    private void hit(float x, float y, float w, float h, Runnable action) {
        float top = Math.max(y, this.clipTop);
        float bottom = Math.min(y + h, this.clipBottom);
        if (bottom > top) this.hits.add(new Hit(x, top, w, bottom - top, action, 0));
    }

    /** Like {@link #hit} but fires for any mouse button (inventory slots: left pick/place, right half). */
    private void hitAny(float x, float y, float w, float h, Runnable action) {
        float top = Math.max(y, this.clipTop);
        float bottom = Math.min(y + h, this.clipBottom);
        if (bottom > top) this.hits.add(new Hit(x, top, w, bottom - top, action, -1));
    }

    /** Moves items in a bot's inventory: runs inside that bot's own session. */
    private void clickBotSlot(BotSession session, int handlerSlot) {
        int button = this.clickButton;
        BotManager.get().run(session, () -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player == null || mc.interactionManager == null) {
                say("Click failed: no player/context", true);
                return;
            }
            mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, handlerSlot, button,
                    SlotActionType.PICKUP, mc.player);
        });
    }

    private void toggleAddForm() {
        this.adding = !this.adding;
        closeEdit();
        if (this.adding) {
            fillCurrentServer();
            this.focused = this.name;
        }
    }

    private void addBot() {
        BotManager manager = BotManager.get();
        String nick = this.name.value.toString().trim();
        String address = this.ip.value.toString().trim();
        if (!BotManager.validName(nick)) {
            say("Nickname: 3–16 chars, letters, digits and _", true);
            this.focused = this.name;
        } else if (address.isEmpty()) {
            say("Specify the server IP", true);
            this.focused = this.ip;
        } else if (manager.find(nick) != null) {
            say("Bot " + nick + " already exists", true);
        } else if (manager.bots().size() >= manager.maxBots()) {
            say("Bot limit reached (" + manager.maxBots() + ") - enable it in the module settings", true);
        } else if (manager.add(nick, address, this.password.value.toString(), false)) {
            say("Bot " + nick + " joining " + address, false);
            this.name.set("");
            this.focused = null;
            this.adding = false;
            this.selected = manager.find(nick);
        } else {
            say("Failed to create bot", true);
        }
    }

    private void removeBot(BotSession session) {
        BotManager manager = BotManager.get();
        if (session == null || session == manager.main()) return;
        manager.remove(session.name());
        if (this.editing == session) closeEdit();
        this.selected = null;
        say("Bot " + session.name() + " removed", false);
    }

    private void randomName() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        this.name.set(NAMES[random.nextInt(NAMES.length)] + "_" + random.nextInt(100, 9999));
        this.focused = this.name;
    }

    private void sendMessage() {
        BotManager manager = BotManager.get();
        String text = this.message.value.toString().trim();
        this.focused = this.message;
        if (text.isEmpty()) return;
        if (this.fromAll) {
            int sent = 0;
            for (BotSession session : manager.bots()) {
                if (session.isConnected()) {
                    manager.send(session, text);
                    sent++;
                }
            }
            if (sent == 0) {
                say("No bots online", true);
                return;
            }
            say("Sent from " + sent + " bots", false);
        } else {
            BotSession target = this.selected;
            boolean online = target == manager.main() ? mainOnline() : target != null && target.isConnected();
            if (!online) {
                say(target == null ? "No bot selected" : displayName(target) + " offline", true);
                return;
            }
            manager.send(target, text);
        }
        this.message.set("");
    }

    private static boolean mainOnline() {
        BotManager manager = BotManager.get();
        return manager.isForeground(manager.main())
                ? MinecraftClient.getInstance().getNetworkHandler() != null
                : manager.main().isConnected();
    }

    private void openEdit(BotSession session, Edit kind) {
        this.editing = session;
        this.editKind = kind;
        if (kind == Edit.IP) {
            this.edit.placeholder = "Server IP";
            this.edit.masked = false;
            this.edit.set(session.ip() == null ? "" : session.ip());
        } else {
            this.edit.placeholder = "Password (empty - no auto-login)";
            this.edit.masked = true;
            this.edit.set(session.password() == null ? "" : session.password());
        }
        this.focused = this.edit;
    }

    private void closeEdit() {
        if (this.focused == this.edit) this.focused = null;
        this.editing = null;
        this.editKind = null;
        this.edit.set("");
    }

    private void applyEdit() {
        BotSession session = this.editing;
        if (session == null) return;
        BotManager manager = BotManager.get();
        String value = this.edit.value.toString().trim();
        if (this.editKind == Edit.IP) {
            if (value.isEmpty() || value.contains(" ")) {
                say("Invalid IP", true);
                this.focused = this.edit;
                return;
            }
            manager.update(session, value, null, session.autoReconnect());
            say("Bot IP " + session.name() + ": " + value + " (applies on next join)", false);
        } else {
            manager.update(session, null, value, session.autoReconnect());
            say(value.isEmpty() ? "Auto-login is off" : "Password saved", false);
        }
        closeEdit();
    }

    private void say(String text, boolean error) {
        this.status = text;
        this.statusError = error;
        this.statusAt = System.currentTimeMillis();
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double x = click.x() / this.zoom;
        double y = click.y() / this.zoom;
        for (int i = this.hits.size() - 1; i >= 0; i--) {
            Hit hit = this.hits.get(i);
            if (hit.button() != -1 && hit.button() != click.button()) continue;
            if (inside(x, y, hit.x(), hit.y(), hit.w(), hit.h())) {
                this.focused = null;
                this.clickButton = click.button();
                hit.action().run();
                return true;
            }
        }
        this.focused = null;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (inside(mx / this.zoom, my / this.zoom, this.listX, this.listY, this.listW, this.listH)) {
            this.scroll = MathHelper.clamp(this.scroll + (float) (vertical * 30.0), this.minScroll, 0.0F);
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        boolean control = (input.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0;
        if (this.focused != null) {
            switch (key) {
                case GLFW.GLFW_KEY_V -> {
                    if (control) this.focused.type(MinecraftClient.getInstance().keyboard.getClipboard().trim());
                }
                case GLFW.GLFW_KEY_ESCAPE -> {
                    if (this.focused == this.edit) closeEdit();
                    this.focused = null;
                }
                case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                    if (this.focused == this.edit) applyEdit();
                    else if (this.focused == this.message) sendMessage();
                    else addBot();
                }
                case GLFW.GLFW_KEY_TAB -> {
                    if (this.focused == this.name) this.focused = this.ip;
                    else if (this.focused == this.ip) this.focused = this.password;
                    else if (this.focused == this.password) this.focused = this.name;
                }
                case GLFW.GLFW_KEY_BACKSPACE -> {
                    if (control) this.focused.set("");
                    else this.focused.backspace();
                }
                default -> { }
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (this.adding) this.adding = false;
            else close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (this.focused == null) return super.charTyped(input);
        this.focused.type(Character.toString(input.codepoint()));
        return true;
    }

    private static String displayName(BotSession session) {
        return session == BotManager.get().main()
                ? MinecraftClient.getInstance().getSession().getUsername() : session.name();
    }

    private static String subtitle(BotSession session) {
        BotManager manager = BotManager.get();
        if (manager.isForeground(session)) return "You are playing as";
        return session == manager.main() ? "main account" : stateText(session);
    }

    private static String serverText(BotSession session) {
        BotManager manager = BotManager.get();
        if (session != manager.main()) {
            String address = session.ip();
            return address != null && !address.isBlank() ? address : "-";
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        ServerInfo server = mc.getCurrentServerEntry();
        if (server != null && manager.isForeground(session)) return server.address;
        return mc.isInSingleplayer() ? "singleplayer world" : "-";
    }

    private static int statusColor(BotSession session) {
        BotManager manager = BotManager.get();
        if (session == manager.main()) return mainOnline() || MinecraftClient.getInstance().world != null ? GREEN : DIM;
        return switch (session.state()) {
            case CONNECTING -> argb(255, 200, 70, 255);
            case CONNECTED -> GREEN;
            case ERROR -> RED;
            default -> DIM;
        };
    }

    private static String stateText(BotSession session) {
        return switch (session.state()) {
            case CONNECTING -> "connecting";
            case CONNECTED -> session.isInWorld() ? "online " + duration(session.onlineMillis()) : "loading";
            case ERROR -> "error";
            default -> "offline";
        };
    }

    private static String duration(long millis) {
        long seconds = millis / 1000;
        long hours = seconds / 3600;
        long minutes = seconds / 60 % 60;
        return hours > 0 ? String.format("%d:%02d:%02d", hours, minutes, seconds % 60)
                : String.format("%d:%02d", minutes, seconds % 60);
    }

    private static int argb(int red, int green, int blue, int alpha) {
        return ColorUtil.getColor(red, green, blue, alpha / 255.0F);
    }

    private static int brighter(int color) {
        int red = Math.min(255, (color >> 16 & 0xFF) + 22);
        int green = Math.min(255, (color >> 8 & 0xFF) + 22);
        int blue = Math.min(255, (color & 0xFF) + 22);
        return color & 0xFF000000 | red << 16 | green << 8 | blue;
    }

    private void rect(float x, float y, float w, float h, float radius, int color) {
        this.r.rect(x * k, y * k, w * k, h * k, radius * k, color);
    }

    private void outline(float x, float y, float w, float h, float radius, int color) {
        this.r.rectOutline(x * k, y * k, w * k, h * k, radius * k, color, k);
    }

    /** Text with its top at {@code y}; all values are GUI pixels (the renderer takes twice the em size). */
    private void text(String text, float x, float y, float size, int color) {
        if (text == null || text.isEmpty()) return;
        float pixels = size * 2.0F * k;
        this.r.text(FONT, x * k, (y + size * 0.5F) * k + pixels * 0.18F, pixels, text, color);
    }

    private void textCenter(String text, float center, float y, float size, int color) {
        text(text, center - textWidth(text, size) / 2.0F, y, size, color);
    }

    private float textWidth(String text, float size) {
        return text == null || text.isEmpty() ? 0.0F : this.r.measureText(FONT, text, size * 2.0F * k).width / k;
    }

    private String fit(String text, float size, float width) {
        if (text == null) return "";
        if (textWidth(text, size) <= width) return text;
        String cut = text;
        while (cut.length() > 1 && textWidth(cut + "...", size) > width) cut = cut.substring(0, cut.length() - 1);
        return cut + "...";
    }

    /** Ping-pong scroll offset (panel px) for overflowing text, same easing as the ClickGUI marquee. */
    private static float marqueeOffset(String key, float overflow) {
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
    private void textHover(String label, float x, float y, float size, float maxWidth, int color, boolean hovered) {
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
    private void textCenterHover(String label, float centerX, float y, float size, float maxWidth, int color, boolean hovered) {
        float tw = textWidth(label, size);
        if (tw <= maxWidth) {
            textCenter(label, centerX, y, size, color);
        } else if (!hovered) {
            textCenter(fit(label, size, maxWidth), centerX, y, size, color);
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

    private static boolean inside(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
