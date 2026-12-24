package realclient.module.impl.visuals;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import realclient.RealClient;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.renderengine.MainFramebufferBridge;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.render.Renderer2D;
import realclient.renderengine.render.pipeline.FrameBlurCache;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;

/** Marks manager screen (Bots-style): site account, sync toggles, site friends and server marks. */
@Environment(EnvType.CLIENT)
public final class MarksScreen extends Screen {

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
            if (text != null) type(text);
        }

        private String shown() {
            return masked ? "*".repeat(value.length()) : value.toString();
        }
    }

    private record Hit(float x, float y, float w, float h, Runnable action) {
    }

    private static final FontObject FONT = FontRegistry.OUT_MED;
    private static final int WHITE = argb(255, 255, 255, 255);
    private static final int GRAY = argb(140, 140, 150, 255);
    private static final int DIM = argb(105, 105, 115, 255);
    private static final int GREEN = argb(52, 196, 92, 255);
    private static final int RED = argb(235, 80, 80, 255);

    private int accent() {
        return Renderer2D.ColorUtil.getClientColor();
    }

    private int accent(int alpha) {
        return Renderer2D.ColorUtil.replAlpha(accent(), alpha);
    }

    private final Marks module;
    private final Field url = new Field("https://yanderov.lol", 64, c -> c > 32 && c != 127, false);
    private final Field user = new Field("Username", 24, c -> Character.isLetterOrDigit(c) && c < 128 || c == '_', false);
    private final Field pass = new Field("Password", 128, c -> c > 32 && c != 127, true);
    private final Field friend = new Field("Friend username", 24, c -> Character.isLetterOrDigit(c) && c < 128 || c == '_', false);
    private Field focused;
    private volatile String status;
    private volatile boolean statusError;
    private volatile long statusAt;
    private float friendsScroll;
    private float friendsShownScroll;
    private float friendsMinScroll;
    private float marksScroll;
    private float marksShownScroll;
    private float marksMinScroll;
    private float accountScroll;
    private float accountShownScroll;
    private float accountMinScroll;
    private float accountPanelX, accountPanelY, accountPanelW, accountPanelH;
    private boolean capturingBind;
    private float friendsListX, friendsListY, friendsListW, friendsListH;
    private float marksListX, marksListY, marksListW, marksListH;
    private final List<Hit> hits = new ArrayList<>();
    private float clipTop = Float.NEGATIVE_INFINITY;
    private float clipBottom = Float.POSITIVE_INFINITY;
    private Renderer2D r;
    private float k = 1.0F;
    private float zoom = 1.0F;

    public MarksScreen(Marks module) {
        super(Text.literal("Marks"));
        this.module = module;
    }

    @Override
    protected void init() {
        this.focused = null;
        this.url.set(module.serverUrl.get());
        this.user.set(module.accountUser.get());
        this.pass.set(module.accountPass.get());
        if (module.isSignedIn()) {
            module.marksFetchAll(message -> say(message, !looksOk(message)));
        }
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
        this.capturingBind = false;
        saveFields();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.getWindow() == null || !RealClient.isModInitialized()) return;
        int fbWidth = mc.getWindow().getFramebufferWidth();
        int fbHeight = mc.getWindow().getFramebufferHeight();
        if (fbWidth <= 0 || fbHeight <= 0 || this.width <= 0) return;
        this.zoom = Math.min(1.0F, Math.min((this.width - 20) / 620.0F, (this.height - 20) / 400.0F));
        this.k = (float) fbWidth / this.width * this.zoom;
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
    }

    private void draw(int mouseX, int mouseY) {
        float screenWidth = this.width / this.zoom;
        float screenHeight = this.height / this.zoom;
        float w = 620.0F;
        float h = 400.0F;
        float x = (screenWidth - w) / 2.0F;
        float y = (screenHeight - h) / 2.0F;
        rect(0, 0, screenWidth, screenHeight, 0, argb(0, 0, 0, 60));
        boolean glass = Beautify.menuGlass();
        if (glass) {
            this.r.glass(x * k, y * k, w * k, h * k, 8 * k, ColorUtil.glassTint(), 1.0F,
                    realclient.module.impl.misc.ClickGui.silaBlurs.get().floatValue(), 2f, 1.0f, 0.2f, 35f, true);
            rect(x, y, w, h, 8, ColorUtil.multAlpha(ColorUtil.multDark(accent(), 0.16f), 0.45f));
        } else {
            this.r.blur(x * k, y * k, w * k, h * k, 10, 8 * k, 1.0F);
            rect(x, y, w, h, 8, ColorUtil.multAlpha(ColorUtil.multDark(accent(), 0.16f), 0.80f));
            outline(x, y, w, h, 8, accent(85));
        }
        text("Marks", x + 12, y + 11, 10, WHITE);
        String account = module.isSignedIn()
                ? String.valueOf(module.accountUser.get())
                : "not signed in";
        text(account, x + w - 12 - textWidth(account, 8), y + 12, 8, module.isSignedIn() ? GREEN : RED);
        if (this.status != null && System.currentTimeMillis() - this.statusAt < 5000L) {
            float from = x + 24 + textWidth("Marks", 10);
            float room = x + w - 30 - textWidth(account, 8) - from;
            if (room > 30) text(fit(this.status, 7.5F, room), from, y + 12.5F, 7.5F, this.statusError ? RED : GREEN);
        }

        float top = y + 30;
        float leftW = 190.0F;
        drawAccount(x + 10, top, leftW, h - 30 - 10, mouseX, mouseY);
        float rightX = x + 10 + leftW + 8;
        float rightW = x + w - 10 - rightX;
        drawMarksPanel(rightX, top, rightW, h - 30 - 10, mouseX, mouseY);
    }

    private void drawAccount(float x, float top, float w, float panelH, int mx, int my) {
        rect(x, top, w, panelH, 6, accent(20));
        float cx = x + 10;
        float cw = w - 20;
        this.accountPanelX = x;
        this.accountPanelY = top;
        this.accountPanelW = w;
        this.accountPanelH = panelH - 34;
        this.accountShownScroll += (this.accountScroll - this.accountShownScroll) * 0.3F;
        float viewY = top + 4;
        float viewH = panelH - 40;
        this.r.pushClipRect(x * k, viewY * k, w * k, viewH * k);
        this.clipTop = viewY;
        this.clipBottom = viewY + viewH;
        float contentTop = top + 9;
        float cy = contentTop + this.accountShownScroll;
        text("Server URL", cx, cy, 7, DIM);
        cy += 11;
        field(this.url, cx, cy, cw, 18, mx, my);
        cy += 24;
        text("Username", cx, cy, 7, DIM);
        cy += 11;
        field(this.user, cx, cy, cw, 18, mx, my);
        cy += 24;
        text("Password", cx, cy, 7, DIM);
        cy += 11;
        field(this.pass, cx, cy, cw, 18, mx, my);
        cy += 24;
        button(cx, cy, cw - 66, 18, "Login / Register", 0, true, mx, my, this::login);
        button(cx + cw - 60, cy, 60, 18, "Logout", 0, module.isSignedIn(), mx, my, this::logout);
        cy += 24;
        String state = module.isSignedIn() ? "Signed in as " + module.accountUser.get() : "Not signed in";
        text(fit(state, 7.5F, cw), cx, cy, 7.5F, module.isSignedIn() ? GREEN : RED);
        cy += 16;
        rect(cx, cy, cw, 1, 0.5F, accent(40));
        cy += 8;

        text("Sync", cx, cy, 7, DIM);
        cy += 12;
        cy = toggleRow(cx, cy, cw, "Sync (website)", module.syncEnabled, mx, my);
        cy = toggleRow(cx, cy, cw, "Only friends", module.onlyFriends, mx, my);
        cy = toggleRow(cx, cy, cw, "Own marks from site", module.showOwnMarks, mx, my);
        cy = toggleRow(cx, cy, cw, "Sync notifications", module.notifySync, mx, my);
        cy += 6;

        cy = stepperRow(cx, cy, cw, "Sync interval (s)", module.syncInterval, mx, my);
        cy = stepperRow(cx, cy, cw, "Mark distance (0=inf)", module.maxDistance, mx, my);
        cy += 4;
        rect(cx, cy, cw, 1, 0.5F, accent(40));
        cy += 8;

        text("Mark", cx, cy, 7, DIM);
        cy += 12;
        cy = bindRow(cx, cy, cw, mx, my);
        cy = modeRow(cx, cy, cw, mx, my);
        cy = toggleRow(cx, cy, cw, "Sound", module.sound, mx, my);
        cy = toggleRow(cx, cy, cw, "Show coords", module.showCoords, mx, my);
        cy = stepperRow(cx, cy, cw, "Lifetime (s)", module.lifetime, mx, my);
        cy = stepperRow(cx, cy, cw, "Icon size", module.size, mx, my);
        cy = stepperRow(cx, cy, cw, "Range", module.maxRange, mx, my);
        cy = stepperRow(cx, cy, cw, "Volume", module.volume, mx, my);

        float total = (cy - contentTop) - this.accountShownScroll;
        this.accountMinScroll = Math.min(viewH - total, 0.0F);
        this.accountScroll = MathHelper.clamp(this.accountScroll, this.accountMinScroll, 0.0F);
        this.r.popClipRect();
        this.clipTop = Float.NEGATIVE_INFINITY;
        this.clipBottom = Float.POSITIVE_INFINITY;

        button(cx, top + panelH - 28, cw, 18, "Sync now", 0, module.isSignedIn(), mx, my,
                () -> {
                    saveFields();
                    module.marksFetchAll(message -> say(message, !looksOk(message)));
                });
    }

    private float bindRow(float x, float y, float w, int mx, int my) {
        boolean hover = inside(mx, my, x, y, w, 14);
        rect(x, y, w, 14, 4, accent(this.capturingBind ? 40 : hover ? 18 : 10));
        outline(x, y, w, 14, 4, accent(this.capturingBind ? 200 : 40));
        text("Mark key (click, press a key)", x + 6, y + 3.25F, 7.5F, WHITE);
        String value = this.capturingBind ? "..." : module.key.label();
        text(fit(value, 7.5F, 70), x + w - 6 - textWidth(fit(value, 7.5F, 70), 7.5F), y + 3.25F, 7.5F,
                this.capturingBind ? GREEN : DIM);
        hit(x, y, w, 14, () -> this.capturingBind = true);
        return y + 17;
    }

    private float modeRow(float x, float y, float w, int mx, int my) {
        text("Mode", x, y + 4.5F, 7.5F, WHITE);
        String[] labels = {"Circle", "Simple"};
        float bw = 62.0F;
        float bx = x + w - bw * 2 - 4;
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            boolean selected = module.mode.get() != null && module.mode.get().equals(module.mode.modes.get(i));
            button(bx + i * (bw + 4), y, bw, 16, labels[i],
                    selected ? ColorUtil.multDark(accent(), 0.35f) : 0, true, mx, my, () -> {
                module.mode.currentMode = module.mode.modes.get(index);
                module.mode.index = index;
                autosave();
            });
        }
        return y + 20;
    }

    private float toggleRow(float x, float y, float w, String label, BooleanSetting setting, int mx, int my) {
        boolean on = setting.get();
        boolean hover = inside(mx, my, x, y, w, 14);
        rect(x, y, w, 14, 4, accent(on ? 30 : hover ? 18 : 10));
        rect(x + 4, y + 2.5F, 9, 9, 2, on ? accent(230) : accent(40));
        outline(x + 4, y + 2.5F, 9, 9, 2, accent(on ? 200 : 90));
        text(fit(label, 7.5F, w - 18 - textWidth(on ? "ON" : "OFF", 7.5F) - 10), x + 18, y + 2.5F, 7.5F, WHITE);
        text(on ? "ON" : "OFF", x + w - 6 - textWidth(on ? "ON" : "OFF", 7.5F), y + 2.5F, 7.5F, on ? GREEN : DIM);
        hit(x, y, w, 14, () -> {
            setting.set(!setting.get());
            autosave();
        });
        return y + 17;
    }

    private float stepperRow(float x, float y, float w, String label, SliderSetting setting, int mx, int my) {
        String value = formatStepValue(setting);
        float vw = textWidth(value, 8.5F);
        float plusX = x + w - 18;
        float minusX = plusX - vw - 44;
        text(fit(label, 7.5F, Math.max(30.0F, minusX - x - 6)), x, y + 2.5F, 7.5F, WHITE);
        text(value, minusX + 20 + (22 - vw) / 2.0F, y + 1.5F, 8.5F, WHITE);
        button(minusX, y, 18, 16, "-", 0, true, mx, my, () -> step(setting, -1));
        button(plusX, y, 18, 16, "+", 0, true, mx, my, () -> step(setting, 1));
        return y + 21;
    }

    private static String formatStepValue(SliderSetting setting) {
        double v = setting.get();
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format(java.util.Locale.ROOT, "%.1f", v);
    }

    private void step(SliderSetting setting, int dir) {
        double next = MathHelper.clamp(setting.get() + dir * setting.increment, setting.minimum, setting.maximum);
        setting.current = next;
        autosave();
    }

    private void drawMarksPanel(float x, float top, float w, float panelH, int mx, int my) {
        rect(x, top, w, panelH, 6, accent(20));
        float cx = x + 10;
        float cw = w - 20;
        float cy = top + 9;

        String friendsHeader = "Friends (" + module.serverFriends.size() + ")";
        text(friendsHeader, cx, cy, 8.5F, WHITE);
        text("friend must have an account too", x + w - 10 - textWidth("friend must have an account too", 7), cy + 1.5F, 7, DIM);
        cy += 16;
        field(this.friend, cx, cy, cw - 64, 18, mx, my);
        button(cx + cw - 58, cy, 58, 18, "Add", 0, true, mx, my, this::addFriend);
        cy += 24;

        float friendsTop = cy;
        float friendsH = 104;
        this.friendsListX = cx;
        this.friendsListY = friendsTop;
        this.friendsListW = cw;
        this.friendsListH = friendsH;
        drawFriendList(cx, friendsTop, cw, friendsH, mx, my);
        cy = friendsTop + friendsH + 10;

        String marksHeader = "Server marks (" + module.serverMarks.size() + ")";
        text(marksHeader, cx, cy, 8.5F, WHITE);
        button(cx + cw - 58, cy - 3, 58, 16, "Refresh", 0, module.isSignedIn(), mx, my,
                () -> module.marksFetchAll(message -> say(message, !looksOk(message))));
        cy += 20;

        float marksTop = cy;
        float marksH = top + panelH - 10 - marksTop;
        this.marksListX = cx;
        this.marksListY = marksTop;
        this.marksListW = cw;
        this.marksListH = marksH;
        drawServerMarkList(cx, marksTop, cw, marksH, mx, my);
    }

    private void drawFriendList(float x, float y, float w, float h, int mx, int my) {
        rect(x, y, w, h, 5, accent(12));
        this.friendsShownScroll += (this.friendsScroll - this.friendsShownScroll) * 0.3F;
        this.clipTop = y;
        this.clipBottom = y + h;
        this.r.pushClipRect(x * k, y * k, w * k, h * k);
        try {
            List<String> friends = module.serverFriends;
            if (friends.isEmpty()) {
                textCenter("No friends yet — add by username above", x + w / 2, y + h / 2 - 4, 7.5F, DIM);
            }
            for (int i = 0; i < friends.size(); i++) {
                String name = friends.get(i);
                float rowY = y + 3 + this.friendsShownScroll + i * 22.0F;
                if (rowY + 19 < y || rowY > y + h) continue;
                boolean hover = inside(mx, my, x + 3, rowY, w - 6, 19);
                if (hover) rect(x + 3, rowY, w - 6, 19, 4, accent(18));
                textHover(name, x + 9, rowY + 5, 8, w - 76, WHITE, hover);
                button(x + w - 62, rowY + 2.5F, 54, 14, "Remove", 0, true, mx, my,
                        () -> module.marksRemoveFriend(name, message -> say(message, !looksOk(message))));
            }
            float total = friends.size() * 22.0F - 3.0F;
            this.friendsMinScroll = Math.min(h - total, 0.0F);
            this.friendsScroll = MathHelper.clamp(this.friendsScroll, this.friendsMinScroll, 0.0F);
        } finally {
            this.r.popClipRect();
            this.clipTop = Float.NEGATIVE_INFINITY;
            this.clipBottom = Float.POSITIVE_INFINITY;
        }
    }

    private void drawServerMarkList(float x, float y, float w, float h, int mx, int my) {
        rect(x, y, w, h, 5, accent(12));
        this.marksShownScroll += (this.marksScroll - this.marksShownScroll) * 0.3F;
        this.clipTop = y;
        this.clipBottom = y + h;
        this.r.pushClipRect(x * k, y * k, w * k, h * k);
        try {
            List<Marks.ServerMark> marks = module.serverMarks;
            if (marks.isEmpty()) {
                textCenter(module.isSignedIn() ? "No server marks yet" : "Sign in to load server marks",
                        x + w / 2, y + h / 2 - 4, 7.5F, DIM);
            }
            String myAccount = module.accountUser.get() == null ? "" : module.accountUser.get().trim();
            for (int i = 0; i < marks.size(); i++) {
                Marks.ServerMark mark = marks.get(i);
                float rowY = y + 3 + this.marksShownScroll + i * 26.0F;
                if (rowY + 23 < y || rowY > y + h) continue;
                boolean hover = inside(mx, my, x + 3, rowY, w - 6, 23);
                if (hover) rect(x + 3, rowY, w - 6, 23, 4, accent(18));
                boolean own = mark.owner() != null && mark.owner().equalsIgnoreCase(myAccount);
                String line1 = mark.owner() + (own ? " (you)" : "") + " · " + mark.label();
                String line2 = String.format(java.util.Locale.ROOT, "%.0f %.0f %.0f · %s",
                        mark.x(), mark.y(), mark.z(), shortDim(mark.dim()));
                textHover(line1, x + 9, rowY + 2.5F, 8, w - (own ? 76 : 24), WHITE, hover);
                textHover(line2, x + 9, rowY + 13.5F, 7, w - (own ? 76 : 24), GRAY, hover);
                if (own) {
                    button(x + w - 62, rowY + 4, 54, 15, "Delete", 0, true, mx, my,
                            () -> module.marksDeleteMark(mark.id(), message -> say(message, !looksOk(message))));
                }
            }
            float total = marks.size() * 26.0F - 3.0F;
            this.marksMinScroll = Math.min(h - total, 0.0F);
            this.marksScroll = MathHelper.clamp(this.marksScroll, this.marksMinScroll, 0.0F);
        } finally {
            this.r.popClipRect();
            this.clipTop = Float.NEGATIVE_INFINITY;
            this.clipBottom = Float.POSITIVE_INFINITY;
        }
    }

    private static String shortDim(String dim) {
        if (dim == null || dim.isEmpty()) return "?";
        if (dim.contains("nether")) return "Nether";
        if (dim.contains("end")) return "End";
        return "World";
    }

    private void saveFields() {
        module.serverUrl.set(this.url.value.toString().trim());
        module.accountUser.set(this.user.value.toString().trim());
        module.accountPass.set(this.pass.value.toString());
        autosave();
    }

    private void autosave() {
        if (RealClient.get != null && RealClient.get.configManager != null) {
            RealClient.get.configManager.autoSave();
        }
    }

    private void login() {
        saveFields();
        String name = this.user.value.toString().trim();
        String password = this.pass.value.toString();
        if (name.isBlank() || password.isBlank()) {
            say("Enter username and password", true);
            this.focused = this.user;
            return;
        }
        say("Signing in...", false);
        module.marksLogin(name, password, message -> say(message, !looksOk(message)));
    }

    private void logout() {
        module.marksLogout();
        say("Signed out", false);
    }

    private void addFriend() {
        String name = this.friend.value.toString().trim();
        if (name.isBlank()) {
            say("Enter a username to add", true);
            this.focused = this.friend;
            return;
        }
        if (!module.isSignedIn()) {
            say("Sign in first", true);
            return;
        }
        module.marksAddFriend(name, message -> {
            say(message, !looksOk(message));
            if (looksOk(message)) this.friend.set("");
        });
    }

    private static boolean looksOk(String message) {
        return message != null && (message.startsWith("Signed in")
                || message.startsWith("Friend added") || message.startsWith("Friend removed")
                || message.startsWith("Mark deleted") || message.startsWith("Synced")
                || message.startsWith("Friends:"));
    }

    private void say(String text, boolean error) {
        this.status = text;
        this.statusError = error;
        this.statusAt = System.currentTimeMillis();
    }

    private void button(float x, float y, float w, float h, String label, int color, boolean enabled, int mx, int my, Runnable action) {
        boolean hover = enabled && inside(mx, my, x, y, w, h) && my >= this.clipTop && my <= this.clipBottom;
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
        if (bottom > top) this.hits.add(new Hit(x, top, w, bottom - top, action));
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double x = click.x() / this.zoom;
        double y = click.y() / this.zoom;
        if (this.capturingBind && click.button() != 0) {
            module.key.set(-100 - click.button());
            this.capturingBind = false;
            autosave();
            return true;
        }
        for (int i = this.hits.size() - 1; i >= 0; i--) {
            Hit hit = this.hits.get(i);
            if (click.button() != 0) continue;
            if (inside(x, y, hit.x(), hit.y(), hit.w(), hit.h())) {
                this.focused = null;
                hit.action().run();
                return true;
            }
        }
        this.focused = null;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        double x = mx / this.zoom;
        double y = my / this.zoom;
        if (inside(x, y, this.accountPanelX, this.accountPanelY, this.accountPanelW, this.accountPanelH)) {
            this.accountScroll = MathHelper.clamp(this.accountScroll + (float) (vertical * 30.0), this.accountMinScroll, 0.0F);
        } else if (inside(x, y, this.friendsListX, this.friendsListY, this.friendsListW, this.friendsListH)) {
            this.friendsScroll = MathHelper.clamp(this.friendsScroll + (float) (vertical * 30.0), this.friendsMinScroll, 0.0F);
        } else if (inside(x, y, this.marksListX, this.marksListY, this.marksListW, this.marksListH)) {
            this.marksScroll = MathHelper.clamp(this.marksScroll + (float) (vertical * 30.0), this.marksMinScroll, 0.0F);
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        boolean control = (input.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0;
        if (this.capturingBind) {
            module.key.set(key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_BACKSPACE ? -1 : key);
            this.capturingBind = false;
            autosave();
            return true;
        }
        if (this.focused != null) {
            switch (key) {
                case GLFW.GLFW_KEY_V -> {
                    if (control) this.focused.type(MinecraftClient.getInstance().keyboard.getClipboard().trim());
                }
                case GLFW.GLFW_KEY_ESCAPE -> this.focused = null;
                case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                    if (this.focused == this.url) {
                        saveFields();
                        module.marksFetchAll(message -> say(message, !looksOk(message)));
                    } else if (this.focused == this.friend) {
                        addFriend();
                    } else {
                        login();
                    }
                }
                case GLFW.GLFW_KEY_TAB -> {
                    if (this.focused == this.url) this.focused = this.user;
                    else if (this.focused == this.user) this.focused = this.pass;
                    else if (this.focused == this.pass) this.focused = this.friend;
                    else this.focused = this.url;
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
            close();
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
