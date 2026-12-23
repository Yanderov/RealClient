package realclient.ui;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.session.Session;
import org.lwjgl.glfw.GLFW;
import realclient.hmi.script_wrappers.C;
import realclient.mixin.MinecraftClientAccessor;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.cfg.ConfigManager;
import realclient.utils.math.ScrollUtil;
import realclient.utils.nickname.NicknameGenerator;
import realclient.utils.render.BorderRadius;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.MonoColor;
import realclient.utils.render.math.animation.anim.util.Animation2;
import realclient.utils.render.math.animation.anim.util.Easings;
import realclient.utils.render.text.ColorFormat;
import realclient.utils.render.text.AnimatedTextField;
import realclient.utils.render.text.FontRegistry;
import realclient.utils.render.utils.ClipboardUtil;
import realclient.utils.render.utils.SoundUtil;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.*;

@Environment(EnvType.CLIENT)
public class AccountSwitcherWindow {

    private static final float PANEL_W_FRAC = 0.40f;
    private static final float PANEL_MIN_W  = 360f;
    private static final float PAD          = 28;
    private static final float CARD_H       = 70;
    private static final float CARD_GAP     = 10;
    private static final float AVATAR       = 38;
    private static final float CORNER       = 24;
    private static final float CARD_CORNER  = 10;
    private static final int UNDO_HISTORY_LIMIT = 20;

    private boolean windowOpen = false;
    private final Animation2 slideAnim = new Animation2();
    private float drawAlpha = 0f;
    private float slide = 0f;

    private boolean russian = false;

    public void setRussian(boolean russian) { this.russian = russian; }

    private String t(String ru, String eng) { return russian ? ru : eng; }

    private final Animation2 emptyAnim = new Animation2();

    private final List<AccountEntry> entries = new ArrayList<>();
    private final Deque<DeletedBatch> undoHistory = new ArrayDeque<>();
    private int selectedAccount = -1;

    private final StringBuilder nickInput   = new StringBuilder();
    private final StringBuilder serverInput = new StringBuilder();
    private int  focusedField = 0;
    private boolean selectAll = false;
    private long cursorStart  = 0;
    private final Object nickFieldAnimation = new Object();
    private final Object serverFieldAnimation = new Object();

    private final Animation2 closeHoverAnim  = new Animation2();
    private final Animation2 createHoverAnim = new Animation2();
    private final ScrollUtil scroll = new ScrollUtil();

    private float closeX, closeY, closeW, closeH;
    private float nickFieldX, nickFieldY, nickFieldW, nickFieldH;
    private float serverFieldX, serverFieldY, serverFieldW, serverFieldH;
    private float createX, createY, createW, createH;
    private float genX, genY, genW, genH;
    private final Animation2 genHoverAnim = new Animation2();
    private float clearX, clearY, clearW, clearH;
    private final Animation2 clearHoverAnim = new Animation2();
    private float undoX, undoY, undoW, undoH;
    private final Animation2 undoHoverAnim = new Animation2();
    private long undoNoticeTime = 0L;
    private String undoNoticeNick = "";
    private int undoNoticeCount = 0;
    private boolean undoNoticeRestored = false;
    private boolean clearArmed = false;
    private long clearArmedTime = 0L;
    private float panelLeftX;
    private static final java.security.SecureRandom RNG = new java.security.SecureRandom();
    private static final int ACCENT = MonoColor.getColor(154, 255, 160, 255);
    private float listX, listY, listW, listH;

    private static int accent(int a) { return MonoColor.getColor(154, 255, 160, a); }

    private static class AccountEntry {
        final String nick;
        final String server;
        final String addedDate;
        final Animation2 alphaAnim = new Animation2();
        final Animation2 xAnim = new Animation2();
        final Animation2 hoverAnim = new Animation2();
        final Animation2 delHoverAnim = new Animation2();
        float displayY = 0;
        boolean removing = false;

        AccountEntry(String nick, String server, String addedDate) {
            this.nick = nick;
            this.server = server;
            this.addedDate = addedDate;
        }
    }

    private static final class DeletedItem {
        final AccountEntry source;
        final int activeIndex;

        DeletedItem(AccountEntry source, int activeIndex) {
            this.source = source;
            this.activeIndex = activeIndex;
        }
    }

    private static final class DeletedBatch {
        final List<DeletedItem> items;
        final AccountEntry selectedBefore;

        DeletedBatch(List<DeletedItem> items, AccountEntry selectedBefore) {
            this.items = items;
            this.selectedBefore = selectedBefore;
        }
    }

    private static final String ACCOUNTS_FILE = "accounts.json";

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

    private int serverColor(String server) {
        if (server == null) return MonoColor.getColor(255, 255, 255, 255);
        String s = server.toLowerCase();
        if (s.contains("fun"))   return MonoColor.getColor(255, 95, 110, 255);
        if (s.contains("spooky")) return MonoColor.getColor(255, 120, 120, 255);
        if (s.contains("holy"))  return MonoColor.getColor(92, 200, 255, 255);
        if (s.contains("really")) return MonoColor.getColor(255, 171, 92, 255);
        if (s.contains("grim") || s.contains("green")) return MonoColor.getColor(120, 230, 140, 255);
        return MonoColor.getColor(124, 176, 255, 255);
    }

    public void render(Renderer2D r, int sw, int sh, float mx, float my) {
        slideAnim.update();
        slide = (float) slideAnim.get();
        drawAlpha = slide;
        if (drawAlpha <= 0.001f) {
            cleanupRemoved();
            return;
        }

        float panelW = Math.max(PANEL_MIN_W, sw * PANEL_W_FRAC);
        float baseX  = sw - panelW;
        float panelX = baseX + (1f - slide) * panelW;
        float panelY = 0;
        float panelH = sh;
        panelLeftX = panelX;

        r.pushAlpha(drawAlpha);

        r.blur(panelX, panelY - CORNER, panelW + CORNER, panelH + CORNER * 2, 25,
                0, drawAlpha);
        r.rect(panelX, panelY - CORNER, panelW + CORNER, panelH + CORNER * 2, 0, MonoColor.getColor(0, 0, 0, 145));

        float cx = panelX + PAD + 5;
        float headY = PAD + 10;
        int[] headGrad = new int[]{MonoColor.getColor(255, 255), accent(255)};
        r.text(FontRegistry.MONTSERRAT, cx, headY + 28, 60,
                t("Account manager", "All your accounts\nare saved here."), headGrad, 6);

        r.textRight(FontRegistry.MONTSERRAT, cx + panelW - PAD - 30, headY + 23, 50,
                t("Current: ", "Current: ") + MinecraftClient.getInstance().getSession().getUsername(), accent(100), -1.5f);

        closeW = 100; closeH = 30;
        closeX = panelX + panelW - closeW - PAD;
        closeY = PAD + 8;
        boolean closeHov = mx >= closeX && mx <= closeX + closeW && my >= closeY && my <= closeY + closeH;
        closeHoverAnim.update();
        closeHoverAnim.run(closeHov ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT);
        float chT = (float) closeHoverAnim.get();
        int closeBg = ColorUtil.overCol(MonoColor.getColor(120, 35, 45, 160), MonoColor.getColor(170, 45, 55, 210), chT);

        float bottomBlockH = 160;
        listX = cx;
        listY = headY + 55;
        listW = panelW - PAD * 2;
        listH = sh - listY - bottomBlockH - PAD;

        cleanupRemoved();
        renderAccountList(r, mx, my);
        renderBottomBlock(r, sw, sh, mx, my, panelX, panelW, bottomBlockH);

        r.popAlpha();
    }

    private void drawAvatar(Renderer2D r, float x, float y, float size, String fallbackLetter) {
        float round = size / 2f;
        r.rect(x, y, size, size, round, MonoColor.getColor(124, 176, 255, 55));
        r.textCenter(FontRegistry.MONTSERRAT, x + size / 2f, y + size / 2f + 8, 26,
                fallbackLetter == null || fallbackLetter.isEmpty() ? "?" : fallbackLetter.substring(0, 1).toUpperCase(),
                MonoColor.getColor(220, 235, 255, 255));
    }

    private void renderAccountList(Renderer2D r, float mx, float my) {
        float totalH = entries.size() * (CARD_H + CARD_GAP) + 35;
        scroll.setMax(totalH, listH);
        scroll.setEnabled(totalH > listH);
        scroll.update();
        float sOff = scroll.getScroll();

        emptyAnim.update();
        emptyAnim.run(entries.isEmpty() ? 1.0 : 0.0, 0.35, Easings.CUBIC_OUT);
        float emptyA = (float) emptyAnim.get();
        if (emptyA > 0.01f) {
            r.pushAlpha(emptyA);
            r.textCenter(FontRegistry.MONTSERRAT, listX + listW / 2f, listY + listH / 2f - 65, 55,
                    ColorFormat.color(255, 255, 255) + t("No created accounts\nfound.", "No created accounts\nwere found."),
                    new int[]{accent(255), accent(120)});
            r.popAlpha();
        }

        r.pushClipRect(listX, listY, listW, listH - 40);
        r.getTransformStack().pushTranslation(0f, sOff);

        for (int i = 0; i < entries.size(); i++) {
            AccountEntry e = entries.get(i);
            e.alphaAnim.update();
            e.xAnim.update();
            float targetY = listY + i * (CARD_H + CARD_GAP);
            e.displayY += (targetY - e.displayY) * 0.2f;
            float eY = e.displayY;
            float ea = Math.max(0, Math.min(1, (float) e.alphaAnim.get()));
            float xOff = (float) e.xAnim.get();
            if (ea < 0.01f) continue;

            boolean hover = mx >= listX && mx <= listX + listW && my >= eY + sOff && my <= eY + sOff + CARD_H;
            boolean sel = i == selectedAccount;
            e.hoverAnim.update();
            e.hoverAnim.run(sel ? 1.0 : hover ? 0.55 : 0.0, 0.2, Easings.CUBIC_OUT);
            float blend = (float) e.hoverAnim.get();

            r.pushAlpha(ea);
            r.getTransformStack().pushTranslation(xOff, 0);

            float avS = AVATAR;
            float avX = listX;
            float avY = eY + (CARD_H - avS) / 2f;

            float blockX = avX;
            float blockW = listX + listW - blockX;
            int cardBg = ColorUtil.overCol(MonoColor.getColor(255, 255, 255, 9), MonoColor.getColor(255, 255, 255, 15), blend);
            int cardOutline = ColorUtil.overCol(MonoColor.getColor(255, 255, 255, 15), MonoColor.getColor(255, 255, 255, 19), blend);
            r.rect(blockX, eY, blockW, CARD_H, CARD_CORNER, cardBg);
            r.rectOutline(blockX, eY, blockW, CARD_H, CARD_CORNER, cardOutline, 1);

            float txX = blockX + 16;
            float nickY = eY + 34;
            r.pushClipRect(blockX, eY, blockW - 8, CARD_H);
            r.text(FontRegistry.MONTSERRAT, txX, nickY, 35, e.nick, MonoColor.getColor(245, 245, 248, 255));
            float nickW = r.measureText(FontRegistry.MONTSERRAT, e.nick, 35).width;
            if (e.server != null && !e.server.isEmpty()) {
                r.text(FontRegistry.MONTSERRAT, txX + nickW + 8, nickY, 30, e.server.toUpperCase(), serverColor(e.server));
            }
            r.text(FontRegistry.MONTSERRAT, txX, eY + 52, 29, e.addedDate, MonoColor.getColor(150, 150, 165, 190));
            r.popClipRect();

            float delS = 45;
            float delX = listX + listW - delS - 13;
            float delY = eY + 14;
            boolean delHov = mx >= delX && mx <= delX + delS && my >= delY + sOff && my <= delY + sOff + delS;
            e.delHoverAnim.update();
            e.delHoverAnim.run(delHov ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT);
            float dhT = (float) e.delHoverAnim.get();
            int delBg = ColorUtil.overCol(MonoColor.getColor(150, 45, 55, 45), MonoColor.getColor(195, 55, 65, 220), dhT);
            int delOut = ColorUtil.overCol(MonoColor.getColor(150, 45, 55, 65), MonoColor.getColor(195, 55, 65, 255), dhT);
            r.rect(delX, delY, delS, delS, CARD_CORNER, delBg);
            r.rectOutline(delX, delY, delS, delS, CARD_CORNER, delOut, 1);
            r.textCenter(FontRegistry.REALCLIENT, delX + delS / 2f + 0.5f, delY + delS / 2f + 5, 24, "X",
                    MonoColor.getColor(255, 225, 227, 255));

            r.popTransform();
            r.popAlpha();
        }

        r.getTransformStack().pop();
        r.popClipRect();
    }

    private void renderUndoHint(Renderer2D r, float mx, float my, float formX, float formY, float formW) {
        undoH = 28;
        undoW = Math.min(310, Math.max(175, formW * 0.55f));
        undoX = formX + formW - undoW - 12;
        undoY = formY + 4;

        boolean available = !undoHistory.isEmpty();
        boolean hover = available && mx >= undoX && mx <= undoX + undoW
                && my >= undoY && my <= undoY + undoH;
        undoHoverAnim.update();
        undoHoverAnim.run(hover ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT);
        float hT = (float) undoHoverAnim.get();

        boolean freshNotice = undoNoticeTime > 0L && System.currentTimeMillis() - undoNoticeTime < 5000L;
        String message;
        if (freshNotice) {
            if (undoNoticeRestored) {
                message = undoNoticeCount == 1
                        ? t("Возвращён: " + undoNoticeNick, "Restored: " + undoNoticeNick)
                        : t("Возвращено: " + undoNoticeCount, "Restored: " + undoNoticeCount);
            } else {
                message = undoNoticeCount == 1
                        ? t("Удалён: " + undoNoticeNick, "Deleted: " + undoNoticeNick)
                        : t("Удалено: " + undoNoticeCount, "Deleted: " + undoNoticeCount);
            }
        } else {
            message = t("Вернуть удалённый", "Restore deleted");
        }
        String hint = message + "  ·  CTRL + Z";
        int baseAlpha = available ? 205 : 145;
        int textColor = MonoColor.getColor(255, 255, 255,
                Math.round(baseAlpha + (255 - baseAlpha) * hT));
        r.pushClipRect(undoX, undoY, undoW, undoH);
        r.textRight(FontRegistry.MONTSERRAT, formX + formW - 14, undoY + 19, 23, hint, textColor);
        r.popClipRect();
    }

    private void renderBottomBlock(Renderer2D r, int sw, int sh, float mx, float my,
                                   float panelX, float panelW, float blockH) {
        float bx = panelX + PAD;
        float bw = panelW - PAD * 2;

        float createH = 38;
        float createGap = 10;
        float formH = blockH - createH - createGap;
        float formY = sh - PAD - createH - createGap - formH - 15;

        r.blurSquircle(bx, formY, bw, formH, 15, 7, BorderRadius.all(CARD_CORNER), 1f);
        r.rect(bx, formY, bw, formH, CARD_CORNER, MonoColor.getColor(255, 255, 255, 9));
        r.rectOutline(bx, formY, bw, formH, CARD_CORNER, MonoColor.getColor(255, 255, 255, 15), 1);

        r.text(FontRegistry.MONTSERRAT, bx + 16, formY + 33, 35, t("About your account...", "About your account..."), MonoColor.getColor(255, 255, 255, 255));
        renderUndoHint(r, mx, my, bx, formY, bw);

        float lineX = bx + 16;
        float lineW = bw - 32;
        float nickLineY = formY + 38 + 9;
        float serverLineY = formY + 38 + 26 + 9;
        nickFieldX = lineX; nickFieldY = nickLineY; nickFieldW = lineW; nickFieldH = 26;
        serverFieldX = lineX; serverFieldY = serverLineY; serverFieldW = lineW; serverFieldH = 26;

        drawFieldText(r, nickFieldAnimation, lineX, nickLineY, lineW, nickInput.toString(),
                t("Введите ник...", "Type nick here."), focusedField == 1);
        drawFieldText(r, serverFieldAnimation, lineX, serverLineY, lineW, serverInput.toString(),
                t("Введите сервер...", "Type server here."), focusedField == 2);

        float btnH = createH + 10;
        float rowY = sh - PAD - createH - 5;
        float gap = 8;
        float thirdW = (bw - gap * 2) / 3f;

        genX = bx; genY = rowY; genW = thirdW; genH = btnH;
        boolean genHov = mx >= genX && mx <= genX + genW && my >= genY && my <= genY + genH;
        genHoverAnim.update();
        genHoverAnim.run(genHov ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT);
        float gT = (float) genHoverAnim.get();
        r.rect(genX, genY, genW, genH, CARD_CORNER,
                MonoColor.getColor(255, 255, 255, 9));
        r.rectOutline(genX, genY, genW, genH, CARD_CORNER,
                MonoColor.getColor(255, 255, 255, 15), 1);
        int color0 = MonoColor.getColor(0,0);
        int colorGen = ColorUtil.overCol(color0, accent(45), gT);
        r.gradient(genX, genY, genW, genH, CARD_CORNER, color0, color0, colorGen, colorGen);
        r.textCenter(FontRegistry.MONTSERRAT, genX + genW / 2f, genY + genH / 2f + 7.25f, 28.5f, t("Random account", "Generate"),
                ColorUtil.overCol(MonoColor.getColor(255, 255, 255, 125), accent(255), gT));

        createX = bx + thirdW + gap; createY = rowY; createW = thirdW; this.createH = btnH;
        boolean createHov = mx >= createX && mx <= createX + createW && my >= createY && my <= createY + btnH;
        createHoverAnim.update();
        createHoverAnim.run(createHov ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT);
        float crT = (float) createHoverAnim.get();
        int color1 = MonoColor.getColor(0,0);
        int colorPlus = ColorUtil.overCol(color0, accent(45), crT);
        r.rect(createX, createY, createW, btnH, CARD_CORNER,
                MonoColor.getColor(255, 255, 255, 9));
        r.gradient(createX, createY, createW, btnH, CARD_CORNER, color1, color1, colorPlus, colorPlus);
        r.rectOutline(createX, createY, createW, btnH, CARD_CORNER,
                MonoColor.getColor(255, 255, 255, 15), 1);
        r.textCenter(FontRegistry.MONTSERRAT, createX + createW / 2f, createY + btnH / 2f + 7.25f, 28.5f, t("Create", "Create"),
                ColorUtil.overCol(MonoColor.getColor(255, 255, 255, 125), MonoColor.getColor(255, 255, 255, 255), crT));

        if (clearArmed && System.currentTimeMillis() - clearArmedTime > 2600L) clearArmed = false;
        clearX = bx + (thirdW + gap) * 2; clearY = rowY; clearW = thirdW; clearH = btnH;
        boolean clearHov = mx >= clearX && mx <= clearX + clearW && my >= clearY && my <= clearY + clearH;
        clearHoverAnim.update();
        clearHoverAnim.run(clearHov ? 1.0 : 0.0, 0.18, Easings.CUBIC_OUT);
        float clT = (float) clearHoverAnim.get();
        int clBaseBg = clearArmed ? MonoColor.getColor(200, 55, 60, 120) : MonoColor.getColor(255, 255, 255, 14);
        int clHovBg  = clearArmed ? MonoColor.getColor(220, 60, 65, 195) : MonoColor.getColor(210, 70, 75, 90);
        int color2 = MonoColor.getColor(0,0);
        int colorClear = ColorUtil.overCol(color0, MonoColor.getColor(255,125,125, 45), clT);
        r.rect(clearX, clearY, clearW, clearH, CARD_CORNER, MonoColor.getColor(255, 9));
        r.gradient(clearX, clearY, clearW, clearH, CARD_CORNER, color2, color2, colorClear, colorClear);
        r.rectOutline(clearX, clearY, clearW, clearH, CARD_CORNER, MonoColor.getColor(255, 255, 255, 15), 1);
        String clLabel = clearArmed ? t("Точно?", "Sure?") : t("Очистить", "Clear");
        int clText = clearArmed
                ? MonoColor.getColor(255, 225, 227, 255)
                : ColorUtil.overCol(MonoColor.getColor(255, 255, 255, 125), MonoColor.getColor(255, 120, 125, 255), clT);
        r.textCenter(FontRegistry.MONTSERRAT, clearX + clearW / 2f, clearY + clearH / 2f + 7.25f, 28.5f, clLabel, clText);
    }

    private void drawFieldText(Renderer2D r, Object animationKey, float x, float y, float width,
                               String text, String placeholder, boolean focused) {
        AnimatedTextField.render(r, animationKey, text, placeholder, focused, focused && selectAll,
                x, y, width, 26f,
                new AnimatedTextField.Style()
                        .font(FontRegistry.MONTSERRAT)
                        .fontSize(30f)
                        .letterSpacing(0f)
                        .padding(6f, 6f)
                        .baselineOffset(19f)
                        .textColor(MonoColor.getColor(255, 255, 255, 190))
                        .placeholderColor(MonoColor.getColor(255, 255, 255, 105))
                        .caretColor(MonoColor.getColor(255, 255, 255, 255))
                        .selectionColor(accent(52))
                        .caret(0.75f, 13f, 1.5f)
                        .caretGlow(false)
                        .enterAnimation(4f, 190f)
                        .motion(22f, 18f));
    }

    public boolean click(float mx, float my, int sw, int sh) {
        if (!windowOpen) return false;
        if (drawAlpha < 0.9f) return true;

        if (mx < panelLeftX) {
            close();
            return true;
        }

        if (mx >= closeX && mx <= closeX + closeW && my >= closeY && my <= closeY + closeH) {
            close();
            return true;
        }
        if (mx >= undoX && mx <= undoX + undoW && my >= undoY && my <= undoY + undoH) {
            undoLastDeletion();
            return true;
        }
        if (mx >= nickFieldX && mx <= nickFieldX + nickFieldW && my >= nickFieldY && my <= nickFieldY + nickFieldH) {
            focusedField = 1; selectAll = false; cursorStart = System.currentTimeMillis(); return true;
        }
        if (mx >= serverFieldX && mx <= serverFieldX + serverFieldW && my >= serverFieldY && my <= serverFieldY + serverFieldH) {
            focusedField = 2; selectAll = false; cursorStart = System.currentTimeMillis(); return true;
        }
        if (mx >= genX && mx <= genX + genW && my >= genY && my <= genY + genH) {
            generateAccount(); return true;
        }
        if (mx >= createX && mx <= createX + createW && my >= createY && my <= createY + createH) {
            addAccount(); return true;
        }
        if (mx >= clearX && mx <= clearX + clearW && my >= clearY && my <= clearY + clearH) {
            if (clearArmed) {
                clearAllAccounts();
                clearArmed = false;
            } else {
                clearArmed = true;
                clearArmedTime = System.currentTimeMillis();
            }
            return true;
        }

        if (mx >= listX && mx <= listX + listW && my >= listY && my <= listY + listH) {
            float sOff = scroll.getScroll();
            for (int i = 0; i < entries.size(); i++) {
                AccountEntry e = entries.get(i);
                if (e.removing) continue;
                float eY = e.displayY + sOff;

                float delS = 45;
                float delX = listX + listW - delS - 13;
                float delY = eY + 14;
                if (mx >= delX && mx <= delX + delS && my >= delY && my <= delY + delS) {
                    removeEntry(i);
                    return true;
                }
                if (my >= eY && my <= eY + CARD_H) {
                    selectedAccount = i; saveAccounts(); applySession(true); return true;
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
        if (drawAlpha < 0.9f) return true;
        if (mx >= listX && mx <= listX + listW && my >= listY && my <= listY + listH) {
            float sOff = scroll.getScroll();
            for (int i = 0; i < entries.size(); i++) {
                AccountEntry e = entries.get(i);
                if (e.removing) continue;
                float eY = e.displayY + sOff;
                if (my >= eY && my <= eY + CARD_H) {
                    removeEntry(i);
                    return true;
                }
            }
        }
        return true;
    }

    private void removeEntry(int idx) {
        if (idx < 0 || idx >= entries.size()) return;
        AccountEntry e = entries.get(idx);
        if (e.removing) return;
        AccountEntry selectedBefore = selectedEntry();
        pushUndo(new DeletedBatch(
                Collections.singletonList(new DeletedItem(e, activeIndexOf(e))),
                selectedBefore
        ));
        showUndoNotice(e.nick, 1);
        e.removing = true;
        e.alphaAnim.run(0.0, 0.25, Easings.CUBIC_OUT);
        e.xAnim.run(40.0, 0.25, Easings.CUBIC_OUT);
        if (selectedBefore == e) selectedAccount = -1;
        scroll.reset();
        saveAccounts();
    }

    public void release() {}

    public boolean keyPressed(int key) {
        if (!windowOpen) return false;
        boolean ctrl = MinecraftClient.getInstance().isCtrlPressed();
        if (ctrl && key == GLFW.GLFW_KEY_Z) {
            undoLastDeletion();
            return true;
        }
        if (focusedField == 0) return false;
        StringBuilder buf = focusedField == 1 ? nickInput : serverInput;
        int maxLen = focusedField == 1 ? 24 : 40;
        if (ctrl && key == GLFW.GLFW_KEY_A) {
            selectAll = buf.length() > 0;
            return true;
        }
        if (ctrl && key == GLFW.GLFW_KEY_C) {
            if (buf.length() > 0) ClipboardUtil.set(buf.toString());
            return true;
        }
        if (ctrl && key == GLFW.GLFW_KEY_X) {
            if (buf.length() > 0) { ClipboardUtil.set(buf.toString()); buf.setLength(0); cursorStart = System.currentTimeMillis(); }
            selectAll = false;
            return true;
        }
        if (ctrl && key == GLFW.GLFW_KEY_V) {
            String base = selectAll ? "" : buf.toString();
            String res = ClipboardUtil.appendFiltered(base, ClipboardUtil.get(), maxLen, ClipboardUtil.MODE_ASCII);
            buf.setLength(0); buf.append(res);
            selectAll = false; cursorStart = System.currentTimeMillis();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            selectAll = false;
            if (focusedField == 1 && !nickInput.toString().trim().isEmpty()) {
                focusedField = 2; cursorStart = System.currentTimeMillis();
            } else { addAccount(); }
            return true;
        }
        if (key == GLFW.GLFW_KEY_TAB) {
            selectAll = false;
            focusedField = focusedField == 1 ? 2 : 1; cursorStart = System.currentTimeMillis(); return true;
        }
        if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if (selectAll) { buf.setLength(0); selectAll = false; cursorStart = System.currentTimeMillis(); }
            else if (buf.length() > 0) {
                if (ctrl) buf.setLength(0); else buf.deleteCharAt(buf.length() - 1);
                cursorStart = System.currentTimeMillis();
            }
            return true;
        }
        return false;
    }

    public boolean charTyped(CharInput input) {
        if (!windowOpen || focusedField == 0) return false;
        StringBuilder buf = focusedField == 1 ? nickInput : serverInput;
        int maxLen = focusedField == 1 ? 24 : 40;
        int cp = input.codepoint();
        if (cp >= 32 && cp < 127) {
            if (selectAll) { buf.setLength(0); selectAll = false; }
            if (buf.length() < maxLen) {
                buf.append((char) cp); cursorStart = System.currentTimeMillis();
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
        scroll.handleScroll(delta * 2.5);
    }

    private void addAccount() {
        String nick = nickInput.toString().trim();
        if (nick.isEmpty()) return;
        boolean exists = false;
        for (AccountEntry e : entries) {
            if (e.nick.equals(nick) && !e.removing) { exists = true; break; }
        }
        if (!exists) {
            AccountEntry entry = new AccountEntry(nick, serverInput.toString().trim(),
                    new SimpleDateFormat("dd.MM.yy - HH:mm").format(new Date()));
            entry.alphaAnim.set(0.0);
            entry.alphaAnim.run(1.0, 0.3, Easings.CUBIC_OUT);
            entry.xAnim.set(40.0);
            entry.xAnim.run(0.0, 0.3, Easings.CUBIC_OUT);
            entry.displayY = entries.size() * (CARD_H + CARD_GAP);
            entries.add(entry);
            selectedAccount = entries.size() - 1;
            saveAccounts();
            applySession(true);
        }
        nickInput.setLength(0);
        serverInput.setLength(0);
        focusedField = 1;
        cursorStart = System.currentTimeMillis();
    }

    private void clearAllAccounts() {
        cleanupRemoved();
        List<DeletedItem> deleted = new ArrayList<>();
        int activeIndex = 0;
        for (AccountEntry e : entries) {
            if (!e.removing) deleted.add(new DeletedItem(e, activeIndex++));
        }
        if (deleted.isEmpty()) return;
        pushUndo(new DeletedBatch(deleted, selectedEntry()));
        showUndoNotice("", deleted.size());
        for (AccountEntry e : entries) {
            if (e.removing) continue;
            e.removing = true;
            e.alphaAnim.run(0.0, 0.25, Easings.CUBIC_OUT);
            e.xAnim.run(40.0, 0.25, Easings.CUBIC_OUT);
        }
        selectedAccount = -1;
        saveAccounts();
    }

    private void pushUndo(DeletedBatch batch) {
        undoHistory.addFirst(batch);
        while (undoHistory.size() > UNDO_HISTORY_LIMIT) undoHistory.removeLast();
    }

    private void showUndoNotice(String nick, int count) {
        undoNoticeNick = nick == null ? "" : nick;
        undoNoticeCount = count;
        undoNoticeTime = System.currentTimeMillis();
        undoNoticeRestored = false;
    }

    private void undoLastDeletion() {
        DeletedBatch batch = undoHistory.pollFirst();
        if (batch == null) return;

        List<DeletedItem> ordered = new ArrayList<>(batch.items);
        ordered.sort(Comparator.comparingInt(item -> item.activeIndex));
        Map<AccountEntry, AccountEntry> restoredEntries = new IdentityHashMap<>();

        for (DeletedItem item : ordered) {
            AccountEntry restored = item.source;
            if (entries.contains(restored)) {
                restored.removing = false;
            } else {
                restored = copyEntry(item.source, item.activeIndex);
                entries.add(rawInsertionIndex(item.activeIndex), restored);
            }
            restored.alphaAnim.run(1.0, 0.3, Easings.CUBIC_OUT);
            restored.xAnim.run(0.0, 0.3, Easings.CUBIC_OUT);
            restoredEntries.put(item.source, restored);
        }

        AccountEntry selected = restoredEntries.getOrDefault(batch.selectedBefore, batch.selectedBefore);
        selectedAccount = selected == null ? -1 : entries.indexOf(selected);
        undoNoticeTime = System.currentTimeMillis();
        undoNoticeCount = batch.items.size();
        undoNoticeNick = batch.items.size() == 1 ? batch.items.get(0).source.nick : "";
        undoNoticeRestored = true;
        scroll.reset();
        saveAccounts();
    }

    private AccountEntry copyEntry(AccountEntry source, int activeIndex) {
        AccountEntry copy = new AccountEntry(source.nick, source.server, source.addedDate);
        copy.alphaAnim.set(0.0);
        copy.xAnim.set(40.0);
        copy.displayY = listY + Math.max(0, activeIndex) * (CARD_H + CARD_GAP);
        return copy;
    }

    private AccountEntry selectedEntry() {
        if (selectedAccount < 0 || selectedAccount >= entries.size()) return null;
        AccountEntry selected = entries.get(selectedAccount);
        return selected.removing ? null : selected;
    }

    private int activeIndexOf(AccountEntry target) {
        int activeIndex = 0;
        for (AccountEntry entry : entries) {
            if (entry == target) return activeIndex;
            if (!entry.removing) activeIndex++;
        }
        return activeIndex;
    }

    private int rawInsertionIndex(int activeIndex) {
        int active = 0;
        for (int i = 0; i < entries.size(); i++) {
            AccountEntry entry = entries.get(i);
            if (entry.removing) continue;
            if (active++ >= activeIndex) return i;
        }
        return entries.size();
    }

    private void generateAccount() {
        Set<String> existing = new HashSet<>();
        for (AccountEntry entry : entries) {
            if (!entry.removing) {
                existing.add(entry.nick.toLowerCase(Locale.ROOT));
            }
        }
        String nick = NicknameGenerator.generateUnique(RNG, existing);
        AccountEntry entry = new AccountEntry(nick, "",
                new SimpleDateFormat("dd.MM.yy - HH:mm").format(new Date()));
        entry.alphaAnim.set(0.0);
        entry.alphaAnim.run(1.0, 0.3, Easings.CUBIC_OUT);
        entry.xAnim.set(40.0);
        entry.xAnim.run(0.0, 0.3, Easings.CUBIC_OUT);
        entry.displayY = entries.size() * (CARD_H + CARD_GAP);
        entries.add(entry);
        saveAccounts();
    }

    private void saveAccounts() {
        try {
            JsonArray arr = new JsonArray();
            AccountEntry selected = selectedEntry();
            int persistedSelected = -1;
            int activeIndex = 0;
            for (AccountEntry entry : entries) {
                if (entry.removing) continue;
                if (entry == selected) persistedSelected = activeIndex;
                JsonObject obj = new JsonObject();
                obj.addProperty("nick", entry.nick);
                obj.addProperty("purpose", entry.server);
                obj.addProperty("date", entry.addedDate);
                arr.add(obj);
                activeIndex++;
            }
            JsonObject root = new JsonObject();
            root.add("accounts", arr);
            root.addProperty("selected", persistedSelected);
            File f = realclient.utils.config.RealClientPaths.accountsFile();
            f.getParentFile().mkdirs();
            try (FileWriter w = new FileWriter(f)) {
                w.write(new GsonBuilder().setPrettyPrinting().create().toJson(root));
            }
        } catch (Exception ignored) {}
    }

    private void loadAccounts() {
        try {
            File f = realclient.utils.config.RealClientPaths.accountsFile();
            if (!f.exists()) return;
            try (FileReader reader = new FileReader(f)) {
                JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                if (root.has("accounts")) {
                    for (JsonElement el : root.getAsJsonArray("accounts")) {
                        String nick = "", server = "", date = "";
                        if (el.isJsonObject()) {
                            JsonObject o = el.getAsJsonObject();
                            nick   = o.has("nick")    ? o.get("nick").getAsString()    : "";
                            server = o.has("purpose") ? o.get("purpose").getAsString() : "";
                            date   = o.has("date")    ? o.get("date").getAsString()    : "";
                        } else {
                            nick = el.getAsString();
                        }
                        AccountEntry entry = new AccountEntry(nick, server, date);
                        entry.alphaAnim.set(1.0);
                        entry.xAnim.set(0.0);
                        entry.displayY = entries.size() * (CARD_H + CARD_GAP);
                        entries.add(entry);
                    }
                }
                if (root.has("selected")) {
                    selectedAccount = root.get("selected").getAsInt();
                    applySession(false);
                }
            }
        } catch (Exception ignored) {}
    }

    private void cleanupRemoved() {
        AccountEntry selected = selectedEntry();
        entries.removeIf(e -> e.removing && (float) e.alphaAnim.get() < 0.01f);
        selectedAccount = selected == null ? -1 : entries.indexOf(selected);
    }

    private void applySession(boolean playSound) {
        String nick = getSelectedAccount();
        if (nick == null || nick.isEmpty()) return;
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            // A bot on screen keeps owning mc.player: put the main account back first,
            // otherwise every action keeps going to that bot after the switch.
            try {
                realclient.bots.BotManager botManager = realclient.bots.BotManager.peek();
                if (botManager != null && botManager.hasNonMainForeground()) botManager.switchToMain();
            } catch (Throwable ignored) {
            }
            Session session = new Session(nick, UUID.randomUUID(), "", java.util.Optional.empty(), java.util.Optional.empty());
            ((MinecraftClientAccessor) mc).setSession(session);
            // The live connection still belongs to the previous account: eating/using
            // items would act on it while the client shows the new name. Disconnect
            // so the next login uses the new session (same when a bot was foreground).
            if (mc.player != null && mc.world != null) {
                try {
                    realclient.utils.chat.ClientChat.info("Account", "Account switched: reconnect to the server with the new account");
                } catch (Throwable ignored2) {
                }
                mc.disconnectWithProgressScreen(true);
            }
            if (playSound) {
                SoundUtil.playUi("accountswitch", 0.8F, 120L);
            }
        } catch (Exception ignored) {}
    }
}
