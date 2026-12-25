package realclient.ui;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.session.Session;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import realclient.mixin.MinecraftClientAccessor;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.math.ScrollUtil;
import realclient.utils.nickname.NicknameGenerator;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.MonoColor;
import realclient.utils.render.math.animation.anim.util.Animation2;
import realclient.utils.render.math.animation.anim.util.Easings;
import realclient.utils.render.text.FontRegistry;
import realclient.utils.render.utils.ClipboardUtil;
import realclient.utils.render.utils.SoundUtil;
import net.minecraft.client.util.DefaultSkinHelper;

/**
 * Account switcher restyled after Dimasik CustomTitleImagesMicrosoftState + AccountsConfig:
 * centered 640x620 modal (Dimasik design space 1920x1080 scaled to framebuffer),
 * header card 608x90 with current account, 54px list rows (avatar 32, name 14,
 * License/Local + Now badge, Created date + servers right-aligned), search field,
 * nick field + Generate + MS buttons, primary Continue button, Old/New (classic/carousel)
 * layout toggle persisted in accounts.json ("layout": classic|carousel, lastUsedName),
 * favorites (star) and delete with undo. Carousel mode mirrors Dimasik new layout:
 * large centered avatar cards row. Session application keeps RealClient bot safety.
 */
@Environment(EnvType.CLIENT)
public class AccountSwitcherWindow {
    // Dimasik design space geometry (1920x1080), scaled at render.
    private static final float DESIGN_W = 1920f;
    private static final float DESIGN_H = 1080f;
    private static final float WIN_W = 640f;
    private static final float WIN_H = 620f;
    private static final float PAD = 16f;
    private static final float ROW_H = 54f;
    private static final float ROW_GAP = 6f;
    private static final float FIELD_H = 36f;

    private static final int COL_PANEL = 0xAC0E1418;
    private static final int COL_CARD = 0x24FFFFFF;
    private static final int COL_CARD_HOV = 0x3DFFFFFF;
    private static final int COL_TEXT = 0xFFFFFFFF;
    private static final int COL_MUTED = 0xB8FFFFFF;
    private static final int COL_FAINT = 0x80FFFFFF;
    private static final int COL_BADGE = 0x8C90E0B8;
    private static final int COL_BADGE_LOCAL = 0x8CFFFFFF;
    private static final int COL_NOW = 0xFF9BE15C;
    private static final int COL_STAR = 0xFFFFC93C;
    private static final int COL_ACCENT = 0xFF8FB8FF;

    private boolean windowOpen = false;
    private final Animation2 slideAnim = new Animation2();
    private float drawAlpha = 0f;
    private float slide = 0f;
    private boolean russian = false;

    public void setRussian(boolean russian) { this.russian = russian; }
    private String t(String ru, String eng) { return russian ? ru : eng; }

    private final List<AccountEntry> entries = new ArrayList<>();
    private int selectedAccount = -1;
    private boolean classicLayout = true;

    private final StringBuilder searchInput = new StringBuilder();
    private final StringBuilder nickInput = new StringBuilder();
    private int focusedField = 0; // 0 none, 1 search, 2 nick
    private boolean selectAll = false;
    private long cursorStart = 0;

    private final Animation2 hoverAnim = new Animation2();
    private final ScrollUtil scroll = new ScrollUtil();
    private String statusText = "";
    private final realclient.module.impl.misc.MicrosoftLoginState microsoftLogin = new realclient.module.impl.misc.MicrosoftLoginState();
    private long statusUntil = 0L;
    private boolean statusError = false;

    // hit rects (framebuffer px, recomputed each render)
    private float winX, winY, winW, winH;
    private float searchX, searchY, searchW;
    private float listX, listY, listW, listH;
    private float fieldX, fieldY, fieldW;
    private float genX, genY, genW;
    private float msX, msY, msW;
    private float contX, contY, contW;
    private float toggleX, toggleY;

    private static final java.security.SecureRandom RNG = new java.security.SecureRandom();

    private static class AccountEntry {
        final String nick;
        final String date;
        boolean favorite;
        boolean licensed;
        final List<String> servers = new ArrayList<>();
        final Animation2 alphaAnim = new Animation2();
        final Animation2 xAnim = new Animation2();
        final Animation2 hoverAnim = new Animation2();
        float displayY = 0;
        boolean removing = false;

        AccountEntry(String nick, String date, boolean favorite, boolean licensed) {
            this.nick = nick;
            this.date = date;
            this.favorite = favorite;
            this.licensed = licensed;
        }
    }

    public AccountSwitcherWindow() {
        cursorStart = System.currentTimeMillis();
        loadAccounts();
    }

    public boolean isOpen() { return windowOpen; }
    public float getSlide() { return slide; }

    public void open() {
        windowOpen = true;
        slideAnim.run(1.0, 0.55, Easings.EXPO_OUT);
        focusedField = 0;
        cursorStart = System.currentTimeMillis();
    }

    public void close() {
        windowOpen = false;
        slideAnim.run(0.0, 0.42, Easings.QUART_IN);
    }

    public String getSelectedAccount() {
        if (selectedAccount >= 0 && selectedAccount < entries.size()) {
            AccountEntry selected = entries.get(selectedAccount);
            if (!selected.removing) return selected.nick;
        }
        return null;
    }

    private String currentNick() {
        try {
            String n = MinecraftClient.getInstance().getSession().getUsername();
            return n == null || n.isBlank() ? "Player" : n;
        } catch (Throwable ignored) {
            return "Player";
        }
    }

    private void setStatus(String msg, boolean error) {
        this.statusText = msg;
        this.statusError = error;
        this.statusUntil = System.currentTimeMillis() + 2800L;
    }

    public void render(Renderer2D r, int sw, int sh, float mx, float my) {
        slideAnim.update();
        slide = (float) slideAnim.get();
        drawAlpha = slide;
        if (drawAlpha <= 0.001f) {
            cleanupRemoved();
            return;
        }
        float scale = Math.min(sw / DESIGN_W, sh / DESIGN_H);
        if (scale <= 0) scale = 1f;
        float dw = DESIGN_W * scale;
        float dh = DESIGN_H * scale;
        float ox = (sw - dw) * 0.5f;
        float oy = (sh - dh) * 0.5f;
        r.getTransformStack().pushTranslation(ox, oy);
        r.getTransformStack().pushScale(scale, 0f, 0f);
        float dmx = (mx - ox) / scale;
        float dmy = (my - oy) / scale;

        winW = WIN_W;
        winH = WIN_H;
        // Dimasik classic rect: x=640, y=230+delta (delta slides with open anim), w=640, h=620.
        float delta = (1f - slide) * 28f;
        winX = 640f;
        winY = 230f + delta;

        r.pushAlpha(drawAlpha);
        // panel card
        r.blur(winX, winY, winW, winH, 18, 16, drawAlpha);
        r.rect(winX, winY, winW, winH, 16, COL_PANEL);
        r.rectOutline(winX, winY, winW, winH, 16, 0x2EFFFFFF, 1);

        float cx = winX + PAD;
        float cy = winY + 14f;

        // header card 608x90: avatar + current name + badge + created/servers
        AccountEntry head = selectedEntry();
        r.rect(cx, cy, 608f, 90f, 14, COL_CARD);
        if (head != null) {
            drawHead(r, head, cx, cy);
            drawServerHistory(r, head, cx, cy);
        } else {
            r.textCenter(FontRegistry.MONTSERRAT, cx + 304f, cy + 52f, 30, t("Выбери аккаунт", "Choose an account"), COL_FAINT);
        }

        float listTop = cy + 102f;
        // toggle Old/New at top-right of panel (Dimasik 840,88 240x32)
        renderLayoutToggle(r, dmx, dmy);

        if (classicLayout) {
            renderClassic(r, dmx, dmy, listTop);
        } else {
            renderCarousel(r, dmx, dmy, listTop);
        }

        r.popAlpha();
        r.getTransformStack().pop();
        r.getTransformStack().pop();
    }

    private void renderLayoutToggle(Renderer2D r, float mx, float my) {
        toggleX = winX + 200f;
        toggleY = winY + 88f;
        float tw = 240f, th = 32f;
        r.rect(toggleX, toggleY, tw, th, 10, classicLayout ? COL_CARD : 0x18FFFFFF);
        // two halves
        float half = tw / 2f;
        if (classicLayout) {
            r.rect(toggleX + 3f, toggleY + 3f, half - 6f, th - 6f, 8, 0x2EFFFFFF);
        } else {
            r.rect(toggleX + half + 3f, toggleY + 3f, half - 6f, th - 6f, 8, 0x2EFFFFFF);
        }
        r.textCenter(FontRegistry.MONTSERRAT, toggleX + half / 2f, toggleY + 21f, 27, t("Старый", "Old"), classicLayout ? COL_TEXT : COL_MUTED);
        r.textCenter(FontRegistry.MONTSERRAT, toggleX + half + half / 2f, toggleY + 21f, 27, t("Новый", "New"), !classicLayout ? COL_TEXT : COL_MUTED);
    }

    private void drawHead(Renderer2D r, AccountEntry e, float cx, float cy) {
        drawAvatar(r, cx + 12f, cy + 21f, 48f, e.nick);
        float tx = cx + 70f;
        boolean current = e.nick.equalsIgnoreCase(currentNick());
        String type = e.licensed ? t("Лицензия", "License") : t("Локальный", "Local");
        float nameW = r.measureText(FontRegistry.MONTSERRAT, e.nick, 30).width;
        r.text(FontRegistry.MONTSERRAT, tx, cy + 38f, 30, e.nick, COL_TEXT);
        float bx = tx + nameW + 8f;
        bx = drawBadge(r, bx, cy + 27f, type, e.licensed);
        if (current) {
            drawBadge(r, bx + 6f, cy + 27f, t("Сейчас", "Now"), true);
        }
        r.text(FontRegistry.MONTSERRAT, tx, cy + 66f, 22, t("Создан ", "Created ") + e.date, COL_FAINT);
        if (e.favorite) {
            r.text(FontRegistry.MONTSERRAT, cx + 608f - 34f, cy + 24f, 30, "★", COL_STAR);
        }
        // fake hit rects for header actions handled in click via geometry constants
    }

    private float drawBadge(Renderer2D r, float x, float y, String text, boolean licensed) {
        float w = r.measureText(FontRegistry.MONTSERRAT, text, 22).width + 12f;
        r.rect(x, y, w, 16f, 5, licensed ? COL_BADGE : COL_BADGE_LOCAL);
        r.textCenter(FontRegistry.MONTSERRAT, x + w / 2f, y + 12f, 22, text, 0xE6FFFFFF);
        return x + w;
    }

    private void drawServerHistory(Renderer2D r, AccountEntry e, float cx, float cy) {
        float bx = cx + 16f;
        float by = cy + 38f;
        float bw = 608f;
        float bh = 52f;
        // Dimasik carousel history strip lives under header in classic mode bounds (x+16,y+38,608,52)
        // We render it as the header sub-strip right part instead to avoid overlap: keep simple text.
        String label = e.servers.isEmpty()
            ? t("Ещё не заходил на серверы", "No servers yet")
            : e.servers.size() + " " + pluralServers(e.servers.size()) + " · " + e.servers.get(0);
        float lw = r.measureText(FontRegistry.MONTSERRAT, label, 22).width;
        r.text(FontRegistry.MONTSERRAT, cx + 608f - 16f - lw, cy + 66f, 22, label, COL_FAINT);
    }

    private String pluralServers(int n) {
        if (!russian) return n == 1 ? "server" : "servers";
        int mod100 = n % 100;
        int mod10 = n % 10;
        if (mod100 > 10 && mod100 < 20) return "серверов";
        if (mod10 == 1) return "сервер";
        if (mod10 >= 2 && mod10 <= 4) return "сервера";
        return "серверов";
    }

    private void drawAvatar(Renderer2D r, float x, float y, float size, String nick) {
        Identifier head = null;
        try {
            head = DefaultSkinHelper.getSkinTextures(UUID.nameUUIDFromBytes(("OfflinePlayer:" + nick).getBytes(java.nio.charset.StandardCharsets.UTF_8))).body().texturePath();
        } catch (Throwable ignored) {
        }
        float round = size / 2f;
        if (head != null) {
            r.drawImage(head, x, y, size, size, -1, false, round);
        } else {
            r.rect(x, y, size, size, round, 0x558FB8FF);
            r.textCenter(FontRegistry.MONTSERRAT, x + size / 2f, y + size / 2f + 9f, 30,
                nick == null || nick.isEmpty() ? "?" : nick.substring(0, 1).toUpperCase(Locale.ROOT), COL_TEXT);
        }
    }

    private List<AccountEntry> visibleEntries() {
        String q = searchInput.toString().trim().toLowerCase(Locale.ROOT);
        List<AccountEntry> out = new ArrayList<>();
        for (AccountEntry e : entries) {
            if (e.removing) continue;
            if (q.isEmpty() || e.nick.toLowerCase(Locale.ROOT).contains(q)) out.add(e);
        }
        return out;
    }

    private void renderClassic(Renderer2D r, float mx, float my, float listTop) {
        float cx = winX + PAD;
        float cy = winY + 14f;
        // search field (608x36 at y+102..138 rel window? Dimasik: searchY = panelY+14+90+12)
        searchX = cx;
        searchY = cy + 102f;
        searchW = 608f;
        drawField(r, searchX, searchY, searchW, searchInput.toString(),
            t("Поиск аккаунтов...", "Search accounts..."), focusedField == 1, mx, my);

        listX = cx;
        listY = searchY + FIELD_H + 12f;
        listW = 608f;
        float bottomH = 48f + FIELD_H + 12f + FIELD_H + 50f;
        listH = winY + WIN_H - 16f - bottomH - listY;

        List<AccountEntry> vis = visibleEntries();
        float totalH = vis.size() * (ROW_H + ROW_GAP);
        scroll.setMax(totalH, listH);
        scroll.setEnabled(totalH > listH);
        scroll.update();
        float sOff = scroll.getScroll();

        if (vis.isEmpty()) {
            r.textCenter(FontRegistry.MONTSERRAT, listX + listW / 2f, listY + listH / 2f + 6f, 32,
                searchInput.length() == 0 ? t("Нет аккаунтов", "No accounts") : t("Ничего не найдено", "Nothing found"), COL_FAINT);
        } else {
            r.pushClipRect(listX, listY, listW, listH);
            r.getTransformStack().pushTranslation(0f, sOff);
            for (int i = 0; i < vis.size(); i++) {
                AccountEntry e = vis.get(i);
                float targetY = listY + i * (ROW_H + ROW_GAP) - sOff;
                // displayY stored in design coords relative to list top
                e.displayY += ((i * (ROW_H + ROW_GAP)) - e.displayY) * 0.2f;
                float eY = listY + e.displayY;
                boolean hoverRow = mx >= listX && mx <= listX + listW && my >= eY && my <= eY + ROW_H;
                boolean sel = e == selectedEntry();
                e.hoverAnim.update();
                e.hoverAnim.run(sel ? 1.0 : hoverRow ? 0.55 : 0.0, 0.2, Easings.CUBIC_OUT);
                float blend = (float) e.hoverAnim.get();
                int bg = ColorUtil.overCol(COL_CARD, COL_CARD_HOV, blend);
                r.rect(listX, eY, listW, ROW_H, 16, bg);
                drawAvatar(r, listX + 8f, eY + 11f, 32f, e.nick);
                boolean current = e.nick.equalsIgnoreCase(currentNick());
                String type = e.licensed ? t("Лицензия", "License") : t("Локальный", "Local");
                float tx = listX + 48f;
                float nameW = r.measureText(FontRegistry.MONTSERRAT, e.nick, 28).width;
                r.text(FontRegistry.MONTSERRAT, tx, eY + 26f, 28, e.nick, Colour.lerp(COL_TEXT, 0xFF0E1418, 0f));
                float bx = tx + nameW + 8f;
                bx = drawBadge(r, bx, eY + 10f, type, e.licensed);
                if (current) drawBadge(r, bx + 6f, eY + 10f, t("Сейчас", "Now"), true);
                r.text(FontRegistry.MONTSERRAT, tx, eY + 44f, 22, t("Создан ", "Created ") + e.date, COL_FAINT);
                String right = e.servers.isEmpty() ? t("без серверов", "no servers")
                    : e.servers.size() + " " + pluralServers(e.servers.size()) + " · " + e.servers.get(0);
                float rw = r.measureText(FontRegistry.MONTSERRAT, right, 22).width;
                r.text(FontRegistry.MONTSERRAT, listX + listW - 48f - rw, eY + 44f, 22, right, COL_FAINT);
                // favorite star (right side, click toggles)
                if (e.favorite) {
                    r.text(FontRegistry.MONTSERRAT, listX + listW - 40f, eY + 20f, 28, "★", COL_STAR);
                }
                // delete affordance on hover (right-click also deletes)
                if (hoverRow) {
                    r.text(FontRegistry.MONTSERRAT, listX + listW - 24f, eY + 20f, 26, "×", COL_MUTED);
                }
            }
            r.getTransformStack().pop();
            r.popClipRect();
        }
        renderBottom(r, mx, my);
    }

    private void renderCarousel(Renderer2D r, float mx, float my, float listTop) {
        // Dimasik new layout: centered large avatar row, selected scaled up, name below.
        float cx = winX + WIN_W / 2f;
        List<AccountEntry> vis = visibleEntries();
        float centerY = winY + 300f;
        float gain = selectedAccount < 0 ? 0 : selectedAccount;
        // smooth gain toward selected
        float target = gain;
        float cur = gain;
        // simple: place by index offset from selected visible index
        int selVis = -1;
        for (int i = 0; i < vis.size(); i++) if (vis.get(i) == selectedEntry()) selVis = i;
        if (selVis < 0) selVis = 0;
        float step = 140f;
        for (int i = -1; i < vis.size(); i++) {
            float off = (i - selVis) * step;
            float x = cx + off;
            if (x < winX + 80f || x > winX + WIN_W - 80f) continue;
            float scaleF = 1f - Math.min(1f, Math.abs((float) (i - selVis))) * 0.16f;
            float size = (76f + 36f * (i == selVis ? 1f : 0f)) * scaleF;
            if (i < 0) {
                r.rect(x - 38f, centerY - 38f, 76f, 76f, 38f, COL_CARD);
                r.textCenter(FontRegistry.MONTSERRAT, x, centerY + 10f, 30, "+", COL_MUTED);
                r.textCenter(FontRegistry.MONTSERRAT, x, centerY + 79f, 26, t("Добавить", "Add"), COL_FAINT);
                continue;
            }
            AccountEntry e = vis.get(i);
            float alpha = 1f - Math.min(1f, Math.abs((float)(i - selVis)) * 0.16f) * 0.5f;
            r.pushAlpha(alpha);
            drawAvatar(r, x - size / 2f, centerY - size / 2f, size, e.nick);
            if (e.favorite) {
                r.text(FontRegistry.MONTSERRAT, x + size / 2f - 18f, centerY - size / 2f + 18f, 26, "★", COL_STAR);
            }
            if (e.nick.equalsIgnoreCase(currentNick())) {
                float bx = x + size * 0.34f;
                float by = centerY + size * 0.34f;
                r.rect(bx - 11f, by - 11f, 22f, 22f, 11f, 0xFF151A1F);
                r.rect(bx - 8f, by - 8f, 16f, 16f, 8f, COL_NOW);
            }
            r.textCenter(FontRegistry.MONTSERRAT, x, centerY + 79f, 26, e.nick, i == selVis ? COL_TEXT : COL_FAINT);
            r.popAlpha();
        }
        AccountEntry sel = selectedEntry();
        opticsStatus(r);
        renderBottom(r, mx, my);
    }

    private void opticsStatus(Renderer2D r) {
        if (System.currentTimeMillis() < statusUntil && !statusText.isEmpty()) {
            r.textCenter(FontRegistry.MONTSERRAT, winX + WIN_W / 2f, winY + WIN_H - 150f, 24, statusText, statusError ? 0xFFFF8A8A : COL_MUTED);
        }
    }

    private void renderBottom(Renderer2D r, float mx, float my) {
        float cx = winX + PAD;
        float bottomY = winY + WIN_H - 16f;
        // primary continue button 608x38 (Dimasik buttonW x 38)
        contW = 608f;
        contH = 38f;
        contX = cx;
        contY = bottomY - FIELD_H - 12f - contH;
        boolean hov = mx >= contX && mx <= contX + contW && my >= contY && my <= contY + contH;
        hoverAnim.update();
        hoverAnim.run(hov ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT);
        float t = (float) hoverAnim.get();
        int bg = ColorUtil.overCol(0xFF3A4654, COL_ACCENT, t * 0.85f);
        r.rect(contX, contY, contW, contH, 14, bg);
        String label = nickInput.length() == 0
            ? t("Продолжить как ", "Continue as ") + currentNick()
            : t("Войти как ", "Login as ") + nickInput.toString();
        r.textCenter(FontRegistry.MONTSERRAT, contX + contW / 2f, contY + 25f, 28, label, COL_TEXT);

        // row above primary: nick field + Generate + MS (Dimasik field/gen/ms 36h)
        float rowY = contY - 12f - FIELD_H;
        float dist = 608f - 36f - 16f - 8f;
        fieldX = cx;
        fieldY = rowY;
        fieldW = Math.max(180f, dist);
        drawField(r, fieldX, fieldY, fieldW, nickInput.toString(), t("Введите ник...", "Type nick here..."), focusedField == 2, mx, my);
        genW = 132f;
        genX = fieldX + fieldW + 8f;
        genY = rowY;
        boolean genHov = mx >= genX && mx <= genX + genW && my >= genY && my <= genY + FIELD_H;
        r.rect(genX, genY, genW, FIELD_H, 12, genHov ? COL_CARD_HOV : COL_CARD);
        r.textCenter(FontRegistry.MONTSERRAT, genX + genW / 2f, genY + 24f, 26, t("Сгенерировать", "Generate"), COL_TEXT);
        msW = 36f;
        msX = genX + genW + 8f;
        msY = rowY;
        boolean msHov = mx >= msX && mx <= msX + msW && my >= msY && my <= msY + FIELD_H;
        r.rect(msX, msY, msW, FIELD_H, 12, msHov ? COL_CARD_HOV : COL_CARD);
        r.textCenter(FontRegistry.MONTSERRAT, msX + msW / 2f, msY + 24f, 26, "MS", COL_TEXT);

        // status line above fields
        if (System.currentTimeMillis() < statusUntil && !statusText.isEmpty()) {
            r.textCenter(FontRegistry.MONTSERRAT, cx + 304f, rowY - 8f, 24, statusText, statusError ? 0xFFFF8A8A : COL_MUTED);
        }
        // feedback hint bottom (Dimasik processRect feedbackY)
        r.textCenter(FontRegistry.MONTSERRAT, cx + 304f, bottomY - 4f, 22,
            (selectedAccount >= 0 ? (selectedAccount + 1) + " / " + entries.size() : t("Добавить аккаунт", "Add account"))
            + "     " + t("Колесико / ← → — выбрать    Enter — войти    Ctrl+F — поиск    Esc — назад",
                            "Scroll / ← → — select    Enter — login    Ctrl+F — search    Esc — back"), COL_FAINT);
    }

    private float contH = 38f;

    private void drawField(Renderer2D r, float x, float y, float w, String text, String placeholder, boolean focused, float mx, float my) {
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + FIELD_H;
        r.rect(x, y, w, FIELD_H, 12, hov || focused ? COL_CARD_HOV : COL_CARD);
        if (focused) {
            r.rectOutline(x, y, w, FIELD_H, 12, 0x66FFFFFF, 1);
            // caret blink 500ms (Dimasik canRun)
            if (System.currentTimeMillis() / 500L % 2L == 0L) {
                float tw = text.isEmpty() ? 0 : r.measureText(FontRegistry.MONTSERRAT, text, 30).width;
                r.rect(x + 16f + tw + 2f, y + 9f, 1.2f, 18f, 0, COL_TEXT);
            }
        }
        String shown = text.isEmpty() ? placeholder : text;
        int col = text.isEmpty() ? 0x73FFFFFF : COL_TEXT;
        r.text(FontRegistry.MONTSERRAT, x + 16f, y + 24f, 30, shown, col);
    }

    private AccountEntry selectedEntry() {
        if (selectedAccount >= 0 && selectedAccount < entries.size()) {
            AccountEntry e = entries.get(selectedAccount);
            return e.removing ? null : e;
        }
        return null;
    }

    private static String loadText(String otherText) {
        if (otherText == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < otherText.length() && sb.length() < 16; i++) {
            char ch = otherText.charAt(i);
            if (ch < 128 && (Character.isLetterOrDigit(ch) || ch == '_')) sb.append(ch);
        }
        return sb.toString();
    }

    private static boolean isTextValid(String otherText) {
        return otherText.length() >= 3 && otherText.length() <= 16 && otherText.matches("[A-Za-z0-9_]+");
    }

    private static final class Colour {
        static int lerp(int a, int b, float t) { return ColorUtil.overCol(a, b, t); }
    }

    private void cleanupRemoved() {
        AccountEntry selected = selectedEntry();
        entries.removeIf(e -> e.removing && (float) e.alphaAnim.get() < 0.01f);
        selectedAccount = selected == null ? -1 : entries.indexOf(selected);
    }

    private void startMicrosoftLogin() {
        if (microsoftLogin.readEnabled()) {
            microsoftLogin.update();
            setStatus(t("Вход через Microsoft отменён", "Microsoft login cancelled"), true);
            return;
        }
        setStatus(t("Открываю microsoft.com/link ...", "Opening microsoft.com/link ..."), false);
        microsoftLogin.handleConsumer(
            session -> {
                try {
                    String nick = session.getUsername();
                    AccountEntry existing = null;
                    for (AccountEntry e : entries) if (e.nick.equalsIgnoreCase(nick) && !e.removing) { existing = e; break; }
                    if (existing == null) {
                        existing = new AccountEntry(nick, java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy")), false, true);
                        existing.alphaAnim.set(0.0);
                        existing.alphaAnim.run(1.0, 0.3, Easings.CUBIC_OUT);
                        entries.add(existing);
                    } else {
                        existing.licensed = true;
                    }
                    selectedAccount = entries.indexOf(existing);
                    ((MinecraftClientAccessor) MinecraftClient.getInstance()).setSession(session);
                    saveAccounts();
                    setStatus(t("Вошли как ", "Logged in as ") + nick, false);
                    if (MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().world != null) {
                        MinecraftClient.getInstance().disconnectWithProgressScreen(true);
                    }
                } catch (Throwable ignored) {
                }
            },
            err -> {
                String msg = switch (err == null ? "" : err) {
                    case "cancel" -> t("Вход через Microsoft отменён", "Microsoft login cancelled");
                    case "nogame" -> t("Нет лицензии Minecraft", "No Minecraft license");
                    case "noxbox" -> t("У этого Microsoft нет Xbox", "This Microsoft account has no Xbox");
                    case "child" -> t("Детский аккаунт Microsoft", "Child Microsoft account");
                    default -> t("Не удалось войти через Microsoft", "Failed to login via Microsoft");
                };
                setStatus(msg, true);
            },
            (code, url) -> {
                try {
                    MinecraftClient.getInstance().keyboard.setClipboard(code);
                } catch (Throwable ignored) {
                }
                setStatus(code + "  ·  microsoft.com/link", false);
                try {
                    java.net.URI uri = java.net.URI.create(url);
                    net.minecraft.util.Util.getOperatingSystem().open(uri);
                } catch (Throwable ignored) {
                }
            }
        );
    }

    private void applySession(boolean playSound) {
        String nick = getSelectedAccount();
        if (nick == null) return;
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            try {
                realclient.bots.BotManager botManager = realclient.bots.BotManager.peek();
                if (botManager != null && botManager.hasNonMainForeground()) botManager.switchToMain();
            } catch (Throwable ignored) {
            }
            AccountEntry entry = selectedEntry();
            boolean licensed = entry != null && entry.licensed;
            UUID uuid = licensed && mc.getSession() != null && mc.getSession().getUsername().equalsIgnoreCase(nick)
                ? mc.getSession().getUuidOrNull() : UUID.nameUUIDFromBytes(("OfflinePlayer:" + nick).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            if (uuid == null) uuid = UUID.randomUUID();
            Session session = new Session(nick, uuid, "", java.util.Optional.empty(), java.util.Optional.empty());
            ((MinecraftClientAccessor) mc).setSession(session);
            saveAccounts();
            if (mc.player != null && mc.world != null) {
                try {
                    realclient.utils.chat.ClientChat.info("Account", t("Вход: ", "Login: ") + nick);
                } catch (Throwable ignored2) {
                }
                mc.disconnectWithProgressScreen(true);
            }
            setStatus(t("Вошли как ", "Logged in as ") + nick, false);
            if (playSound) SoundUtil.playUi("accountswitch", 0.8F, 120L);
        } catch (Throwable ignored) {
        }
    }

    private void addOrLoginFromNick() {
        String raw = nickInput.toString();
        if (raw.isEmpty()) {
            applySession(true);
            return;
        }
        String nick = loadText(raw);
        if (!isTextValid(nick)) {
            setStatus(t("Используй 3–16 букв, цифр или _", "Use 3-16 letters, digits or _"), true);
            return;
        }
        AccountEntry existing = null;
        for (AccountEntry e : entries) {
            if (e.nick.equalsIgnoreCase(nick) && !e.removing) { existing = e; break; }
        }
        if (existing != null) {
            selectedAccount = entries.indexOf(existing);
            nickInput.setLength(0);
            focusedField = 0;
            applySession(true);
            return;
        }
        AccountEntry entry = new AccountEntry(nick, LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy")), false, false);
        entry.alphaAnim.set(0.0);
        entry.alphaAnim.run(1.0, 0.3, Easings.CUBIC_OUT);
        entry.xAnim.set(40.0);
        entry.xAnim.run(0.0, 0.3, Easings.CUBIC_OUT);
        entries.add(entry);
        selectedAccount = entries.size() - 1;
        nickInput.setLength(0);
        searchInput.setLength(0);
        focusedField = 0;
        saveAccounts();
        applySession(true);
        setStatus(t("Аккаунт добавлен", "Account added"), false);
    }

    private void generateNick() {
        Set<String> existing = new HashSet<>();
        for (AccountEntry e : entries) if (!e.removing) existing.add(e.nick.toLowerCase(Locale.ROOT));
        existing.add(currentNick().toLowerCase(Locale.ROOT));
        String nick = NicknameGenerator.generateUnique(RNG, existing);
        nickInput.setLength(0);
        nickInput.append(nick);
        focusedField = 2;
    }

    private void deleteSelected() {
        AccountEntry e = selectedEntry();
        if (e == null) return;
        e.removing = true;
        e.alphaAnim.run(0.0, 0.25, Easings.CUBIC_OUT);
        e.xAnim.run(40.0, 0.25, Easings.CUBIC_OUT);
        selectedAccount = -1;
        saveAccounts();
        setStatus(t("Удалён ", "Deleted ") + e.nick, false);
    }

    private void toggleFavorite(AccountEntry e) {
        e.favorite = !e.favorite;
        saveAccounts();
    }

    public boolean click(float mx, float my, int sw, int sh) {
        if (!windowOpen) return false;
        float scale = Math.min(sw / DESIGN_W, sh / DESIGN_H);
        if (scale <= 0) scale = 1f;
        float ox = (sw - DESIGN_W * scale) * 0.5f;
        float oy = (sh - DESIGN_H * scale) * 0.5f;
        float dx = (mx - ox) / scale;
        float dy = (my - oy) / scale;
        if (drawAlpha < 0.9f) return true;
        if (dx < winX || dx > winX + winW || dy < winY || dy > winY + winH) {
            close();
            return true;
        }
        // layout toggle
        if (dx >= toggleX && dx <= toggleX + 240f && dy >= toggleY && dy <= toggleY + 32f) {
            classicLayout = dx < toggleX + 120f;
            focusedField = 0;
            saveAccounts();
            return true;
        }
        // search / nick fields
        if (dx >= searchX && dx <= searchX + searchW && dy >= searchY && dy <= searchY + FIELD_H) {
            focusedField = 1; selectAll = false; cursorStart = System.currentTimeMillis(); return true;
        }
        if (dx >= fieldX && dx <= fieldX + fieldW && dy >= fieldY && dy <= fieldY + FIELD_H) {
            focusedField = 2; selectAll = false; cursorStart = System.currentTimeMillis(); return true;
        }
        if (dx >= genX && dx <= genX + genW && dy >= genY && dy <= genY + FIELD_H) {
            generateNick(); return true;
        }
        if (dx >= msX && dx <= msX + msW && dy >= msY && dy <= msY + FIELD_H) {
            startMicrosoftLogin();
            return true;
        }
        if (dx >= contX && dx <= contX + contW && dy >= contY && dy <= contY + contH) {
            addOrLoginFromNick();
            return true;
        }
        // list rows (classic)
        if (classicLayout && dx >= listX && dx <= listX + listW && dy >= listY && dy <= listY + listH) {
            float localY = dy - listY + scroll.getScroll();
            int idx = (int) (localY / (ROW_H + ROW_GAP));
            List<AccountEntry> vis = visibleEntries();
            if (idx >= 0 && idx < vis.size()) {
                AccountEntry e = vis.get(idx);
                float rowY = listY + e.displayY - scroll.getScroll();
                // favorite star zone
                if (dx >= listX + listW - 48f && dy >= rowY && dy <= rowY + ROW_H) {
                    toggleFavorite(e);
                    return true;
                }
                selectedAccount = entries.indexOf(e);
                focusedField = 0;
                nickInput.setLength(0);
            }
            return true;
        }
        if (!classicLayout) {
            // carousel: click avatar selects, double-click-ish second click logs in via primary button semantics:
            // keep simple: clicking visible avatar selects it.
            List<AccountEntry> vis = visibleEntries();
            float cx = winX + WIN_W / 2f;
            float centerY = winY + 300f;
            int selVis = 0;
            for (int i = 0; i < vis.size(); i++) if (vis.get(i) == selectedEntry()) selVis = i;
            for (int i = -1; i < vis.size(); i++) {
                float x = cx + (i - selVis) * 140f;
                if (dx >= x - 60f && dx <= x + 60f && dy >= centerY - 70f && dy <= centerY + 70f) {
                    if (i < 0) {
                        focusedField = 2;
                    } else {
                        selectedAccount = entries.indexOf(vis.get(i));
                    }
                    return true;
                }
            }
            return true;
        }
        focusedField = 0;
        selectAll = false;
        return true;
    }

    public boolean rightClick(float mx, float my, int sw, int sh) {
        if (!windowOpen) return false;
        float scale = Math.min(sw / DESIGN_W, sh / DESIGN_H);
        if (scale <= 0) scale = 1f;
        float ox = (sw - DESIGN_W * scale) * 0.5f;
        float oy = (sh - DESIGN_H * scale) * 0.5f;
        float dx = (mx - ox) / scale;
        float dy = (my - oy) / scale;
        if (classicLayout && dx >= listX && dx <= listX + listW && dy >= listY && dy <= listY + listH) {
            float localY = dy - listY + scroll.getScroll();
            int idx = (int) (localY / (ROW_H + ROW_GAP));
            List<AccountEntry> vis = visibleEntries();
            if (idx >= 0 && idx < vis.size()) {
                selectedAccount = entries.indexOf(vis.get(idx));
                deleteSelected();
            }
            return true;
        }
        return true;
    }

    public void release() {}

    public boolean keyPressed(int key) {
        if (!windowOpen) return false;
        boolean ctrl = MinecraftClient.getInstance().isCtrlPressed();
        // Ctrl+F search (Dimasik), arrows/enter/esc handled in all modes
        if (ctrl && key == GLFW.GLFW_KEY_F) {
            focusedField = 1;
            return true;
        }
        if (focusedField != 0) {
            StringBuilder buf = focusedField == 1 ? searchInput : nickInput;
            boolean isSearch = focusedField == 1;
            if (ctrl && key == GLFW.GLFW_KEY_A) {
                selectAll = buf.length() > 0;
                return true;
            }
            if (ctrl && key == GLFW.GLFW_KEY_C) {
                if (buf.length() > 0) ClipboardUtil.set(buf.toString());
                return true;
            }
            if (ctrl && key == GLFW.GLFW_KEY_X) {
                if (buf.length() > 0) { ClipboardUtil.set(buf.toString()); buf.setLength(0); }
                selectAll = false;
                return true;
            }
            if (ctrl && key == GLFW.GLFW_KEY_V) {
                String base = selectAll ? "" : buf.toString();
                String res = ClipboardUtil.appendFiltered(base, ClipboardUtil.get(), isSearch ? 24 : 16, ClipboardUtil.MODE_ASCII);
                buf.setLength(0); buf.append(res);
                selectAll = false; cursorStart = System.currentTimeMillis();
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                selectAll = false;
                if (isSearch) {
                    if (!visibleEntries().isEmpty()) {
                        selectedAccount = entries.indexOf(visibleEntries().get(0));
                    }
                    focusedField = 0;
                } else {
                    addOrLoginFromNick();
                }
                return true;
            }
            if (key == GLFW.GLFW_KEY_TAB) {
                focusedField = focusedField == 1 ? 2 : 1;
                return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                if (selectAll) buf.setLength(0);
                else if (buf.length() > 0) {
                    if (ctrl) buf.setLength(0);
                    else buf.deleteCharAt(buf.length() - 1);
                }
                selectAll = false;
                cursorStart = System.currentTimeMillis();
                return true;
            }
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                if (isSearch && searchInput.length() > 0) {
                    searchInput.setLength(0);
                } else {
                    focusedField = 0;
                }
                return true;
            }
            return true;
        }
        // no-field keys
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT) {
            moveSelection(key == GLFW.GLFW_KEY_LEFT ? -1 : 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (classicLayout) {
                addOrLoginFromNick();
            } else {
                applySession(true);
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        if (key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) {
            deleteSelected();
            return true;
        }
        return false;
    }

    private void moveSelection(int delta) {
        List<AccountEntry> vis = visibleEntries();
        if (vis.isEmpty()) return;
        int cur = -1;
        for (int i = 0; i < vis.size(); i++) if (vis.get(i) == selectedEntry()) cur = i;
        int next = Math.max(0, Math.min(vis.size() - 1, (cur < 0 ? 0 : cur) + delta));
        selectedAccount = entries.indexOf(vis.get(next));
    }

    public boolean charTyped(CharInput input) {
        if (!windowOpen || focusedField == 0) return false;
        StringBuilder buf = focusedField == 1 ? searchInput : nickInput;
        boolean isSearch = focusedField == 1;
        int maxLen = isSearch ? 24 : 16;
        int cp = input.codepoint();
        if (cp >= 32 && cp < 127) {
            if (!isSearch && !(Character.isLetterOrDigit((char) cp) || cp == '_')) {
                return true;
            }
            if (selectAll) { buf.setLength(0); selectAll = false; }
            if (buf.length() < maxLen) {
                buf.append((char) cp);
                cursorStart = System.currentTimeMillis();
                SoundUtil.playUi("typing", 0.25F, 35L);
            }
            return true;
        }
        return false;
    }

    public boolean shouldCloseOnEsc() {
        if (windowOpen) { close(); return false; }
        return true;
    }

    public void scroll(double delta) {
        if (!windowOpen) return;
        if (!classicLayout) {
            moveSelection(delta > 0 ? -1 : 1);
            return;
        }
        scroll.handleScroll(delta * 2.5);
    }

    private void saveAccounts() {
        try {
            JsonArray arr = new JsonArray();
            for (AccountEntry entry : entries) {
                if (entry.removing) continue;
                JsonObject obj = new JsonObject();
                obj.addProperty("name", entry.nick);
                obj.addProperty("date", entry.date);
                obj.addProperty("favorite", entry.favorite);
                obj.addProperty("licensed", entry.licensed);
                JsonArray servers = new JsonArray();
                for (String s : entry.servers) {
                    JsonObject so = new JsonObject();
                    so.addProperty("name", s);
                    so.addProperty("address", "");
                    servers.add(so);
                }
                obj.add("servers", servers);
                // legacy fields for older saves
                obj.addProperty("nick", entry.nick);
                obj.addProperty("purpose", entry.servers.isEmpty() ? "" : entry.servers.get(0));
                arr.add(obj);
            }
            JsonObject root = new JsonObject();
            AccountEntry sel = selectedEntry();
            root.addProperty("lastUsedName", sel == null ? "" : sel.nick);
            root.addProperty("layout", classicLayout ? "classic" : "carousel");
            root.add("accounts", arr);
            root.addProperty("selected", sel == null ? -1 : entries.indexOf(sel));
            File f = realclient.utils.config.RealClientPaths.accountsFile();
            f.getParentFile().mkdirs();
            try (FileWriter w = new FileWriter(f)) {
                w.write(new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root));
            }
        } catch (Throwable ignored) {}
    }

    private void loadAccounts() {
        try {
            File f = realclient.utils.config.RealClientPaths.accountsFile();
            if (!f.exists()) return;
            try (FileReader reader = new FileReader(f)) {
                JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                classicLayout = !"carousel".equals(root.has("layout") ? root.get("layout").getAsString() : "");
                String lastUsed = root.has("lastUsedName") ? root.get("lastUsedName").getAsString() : "";
                if (root.has("accounts")) {
                    for (JsonElement el : root.getAsJsonArray("accounts")) {
                        if (!el.isJsonObject()) continue;
                        JsonObject o = el.getAsJsonObject();
                        String nick = o.has("name") ? o.get("name").getAsString()
                            : o.has("nick") ? o.get("nick").getAsString() : "";
                        if (nick.isBlank()) continue;
                        String date = o.has("date") ? o.get("date").getAsString() : "";
                        boolean fav = o.has("favorite") && o.get("favorite").getAsBoolean();
                        boolean lic = o.has("licensed") && o.get("licensed").getAsBoolean();
                        AccountEntry entry = new AccountEntry(nick, date, fav, lic);
                        if (o.has("purpose") && !o.get("purpose").getAsString().isBlank()) {
                            // keep legacy server in servers list only if no servers array
                        }
                        if (o.has("servers") && o.get("servers").isJsonArray()) {
                            for (JsonElement sj : o.getAsJsonArray("servers")) {
                                if (sj.isJsonPrimitive()) {
                                    entry.servers.add(sj.getAsString());
                                } else if (sj.isJsonObject()) {
                                    JsonObject so = sj.getAsJsonObject();
                                    String title = so.has("name") ? so.get("name").getAsString() : "";
                                    String addr = so.has("address") ? so.get("address").getAsString() : "";
                                    entry.servers.add(!addr.isBlank() ? addr : title);
                                }
                            }
                        } else if (o.has("purpose") && !o.get("purpose").getAsString().isBlank()) {
                            entry.servers.add(o.get("purpose").getAsString());
                        }
                        if (entry.servers.size() > 12) {
                            entry.servers.subList(12, entry.servers.size()).clear();
                        }
                        entry.alphaAnim.set(1.0);
                        entry.xAnim.set(0.0);
                        entries.add(entry);
                    }
                }
                if (root.has("selected")) {
                    selectedAccount = root.get("selected").getAsInt();
                }
                if (selectedAccount < 0 && lastUsed != null && !lastUsed.isBlank()) {
                    for (int i = 0; i < entries.size(); i++) {
                        if (entries.get(i).nick.equalsIgnoreCase(lastUsed)) { selectedAccount = i; break; }
                    }
                }
                if (selectedAccount >= 0 && selectedAccount < entries.size()) {
                    // restore last used silently (Dimasik constructor behavior)
                    String nick = entries.get(selectedAccount).nick;
                    AccountEntry e = entries.get(selectedAccount);
                    boolean licensed = e.licensed;
                    try {
                        MinecraftClient mc = MinecraftClient.getInstance();
                        if (mc != null && mc.getSession() != null && !mc.getSession().getUsername().equalsIgnoreCase(nick)) {
                            UUID uuid = licensed ? mc.getSession().getUuidOrNull()
                                : UUID.nameUUIDFromBytes(("OfflinePlayer:" + nick).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                            if (uuid == null) uuid = UUID.randomUUID();
                            ((MinecraftClientAccessor) mc).setSession(new Session(nick, uuid, "", java.util.Optional.empty(), java.util.Optional.empty()));
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {}
    }
}
