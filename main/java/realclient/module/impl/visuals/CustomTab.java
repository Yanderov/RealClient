package realclient.module.impl.visuals;

import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.hud.PlayerListHud;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import realclient.event.EventInit;
import realclient.event.render.EventScreen;
import realclient.mixin.PlayerListHudAccessor;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.text.ColorFormat;
import realclient.utils.render.text.FontRegistry;
import realclient.utils.render.text.TextColors;

/**
 * Client-styled player list: rounded panel, player heads, colored ping, header/footer from the server,
 * with a slide-and-fade open animation and staggered rows.
 */
@IModule(name = "Custom Tab", description = "Красивый таб в стиле клиента с анимацией", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class CustomTab extends Module {
    private static CustomTab instance;
    private static volatile long lastShownNanos;
    private static volatile PlayerListHud shownHud;

    public static final BooleanSetting showPing = new BooleanSetting("Пинг в табе", true);
    public static final BooleanSetting showHeads = new BooleanSetting("Головы в табе", true);
    private static final int MAX_ROWS = 12;

    private float progress;
    private long lastFrameNanos;
    private long openedAtNanos;
    private boolean wasShown;
    private boolean openSecondsOverride;

    private PlayerListHud cachedHud;
    private List<PlayerListEntry> cachedEntries = new ArrayList<>();
    private final List<String> cachedNames = new ArrayList<>();
    private List<String> cachedHeader = new ArrayList<>();
    private List<String> cachedFooter = new ArrayList<>();
    private float cachedMaxName;
    private long cachedAtNanos;
    private double cachedScale;

    public CustomTab() {
        instance = this;
        this.defaultEnabled = true;
        this.hiddenFromGui = true;
    }

    public static boolean isActive() {
        CustomTab module = instance;
        return module != null && module.enable && Beautify.tab();
    }

    /** Called by the PlayerListHud mixin every frame the vanilla tab would be drawn. */
    public static void markShown(PlayerListHud hud) {
        shownHud = hud;
        lastShownNanos = System.nanoTime();
    }

    @EventInit
    public void onScreen(EventScreen event) {
        if (mc.player == null || mc.getNetworkHandler() == null || mc.getWindow() == null) return;
        long now = System.nanoTime();
        boolean shown = now - lastShownNanos < 120_000_000L && shownHud != null;
        float dt = lastFrameNanos == 0L ? 0f : Math.min(0.1f, (now - lastFrameNanos) / 1.0E9f);
        lastFrameNanos = now;
        if (shown && !wasShown) openedAtNanos = now;
        wasShown = shown;
        float speed = shown ? 7.5f : 11f;
        if (Beautify.animateTab()) {
            progress += ((shown ? 1f : 0f) - progress) * (1f - (float) Math.exp(-speed * dt));
        } else {
            progress = shown ? 1f : 0f;
            openSecondsOverride = true;
        }
        if (!shown && progress < 0.01f) {
            progress = 0f;
            return;
        }
        if (shownHud == null) return;
        float openSeconds = openSecondsOverride ? 10f : (now - openedAtNanos) / 1.0E9f;
        openSecondsOverride = false;
        draw(event.renderer(), shownHud, easeOutCubic(progress), openSeconds, shown);
    }

    private static float easeOutCubic(float t) {
        float inv = 1f - Math.max(0f, Math.min(1f, t));
        return 1f - inv * inv * inv;
    }

    private void draw(Renderer2D r, PlayerListHud hud, float p, float openSeconds, boolean opening) {
        PlayerListHudAccessor access = (PlayerListHudAccessor) hud;
        // Collecting, sorting, colour-converting and measuring 80 names every frame froze the game while TAB
        // was held; the list is rebuilt a few times a second instead.
        long builtNow = System.nanoTime();
        if (cachedHud != hud || builtNow - cachedAtNanos > 250_000_000L || cachedScale != mc.getWindow().getScaleFactor()) {
            try {
                cachedEntries = access.realclient$collectPlayerEntries();
            } catch (RuntimeException e) {
                return;
            }
            cachedHud = hud;
            cachedAtNanos = builtNow;
            cachedScale = mc.getWindow().getScaleFactor();
            float size = 12f * (float) cachedScale;
            cachedNames.clear();
            cachedMaxName = 0f;
            for (PlayerListEntry entry : cachedEntries) {
                String name = TextColors.toColored(hud.getPlayerName(entry), 0xFFFFFF);
                cachedNames.add(name);
                cachedMaxName = Math.max(cachedMaxName, r.measureText(FontRegistry.OUT_MED, ColorFormat.strip(name), size).width);
            }
            cachedHeader = lines(access.realclient$getHeader());
            cachedFooter = lines(access.realclient$getFooter());
        }
        List<PlayerListEntry> entries = cachedEntries;
        float sf = (float) mc.getWindow().getScaleFactor();
        float screenW = mc.getWindow().getFramebufferWidth();
        int theme = Renderer2D.ColorUtil.getClientColor();

        float nameSize = 12f * sf;
        float headerSize = 10f * sf;
        float cellH = 15f * sf;
        float head = showHeads.get() ? 12f * sf : 0f;
        float pad = 6f * sf;
        float colGap = 8f * sf;
        float pingW = showPing.get() ? 34f * sf : 0f;

        List<String> names = cachedNames;
        float maxName = cachedMaxName;

        int count = entries.size();
        int rows = count;
        int columns = 1;
        while (rows > MAX_ROWS) {
            columns++;
            rows = (count + columns - 1) / columns;
        }
        float colW = (head > 0 ? head + 4f * sf : 0f) + maxName + (pingW > 0 ? 6f * sf + pingW : 0f);
        float listW = columns * colW + (columns - 1) * colGap;

        List<String> headerLines = cachedHeader;
        List<String> footerLines = cachedFooter;
        float textW = 0f;
        for (String line : headerLines) textW = Math.max(textW, r.measureText(FontRegistry.OUT_MED, ColorFormat.strip(line), headerSize).width);
        for (String line : footerLines) textW = Math.max(textW, r.measureText(FontRegistry.OUT_MED, ColorFormat.strip(line), nameSize).width);

        float panelW = Math.max(listW, textW) + pad * 2f;
        float lineH = 12f * sf;
        float headerH = headerLines.isEmpty() ? 0f : headerLines.size() * lineH + 5f * sf;
        float footerH = footerLines.isEmpty() ? 0f : footerLines.size() * lineH + 5f * sf;
        float panelH = pad + headerH + rows * cellH + footerH + pad;

        float x = (screenW - panelW) / 2f;
        float y = 10f * sf - (1f - p) * 14f * sf;
        float alpha = p;

        r.pushScale(0.94f + 0.06f * p, x + panelW / 2f, y);
        // same look as the HUD pills: glass or blur per Beautify shader, tinted with the theme, no outline
        float radius = 7f * sf;
        if (Beautify.isGlass()) {
            r.glass(x, y, panelW, panelH, radius, ColorUtil.glassTint(), alpha,
                    realclient.module.impl.misc.ClickGui.silaBlurs.get().floatValue(), 2f, 1.0f, 0.2f, 18f, true);
            r.rect(x, y, panelW, panelH, radius, ColorUtil.multDark(ColorUtil.theme((int) (90 * alpha)), 0.30f));
        } else {
            r.blur(x, y, panelW, panelH, 10f, radius, alpha);
            r.rect(x, y, panelW, panelH, radius, ColorUtil.multDark(ColorUtil.theme((int) (150 * alpha)), 0.30f));
        }

        float cy = y + pad;
        for (String line : headerLines) {
            r.textCenter(FontRegistry.OUT_MED, x + panelW / 2f, cy + lineH * 0.8f, headerSize, line,
                    ColorUtil.replAlpha(-1, (int) (255 * alpha)));
            cy += lineH;
        }
        if (!headerLines.isEmpty()) {
            cy += 1f * sf;
            float lineW = Math.min(panelW - pad * 2f, 90f * sf);
            r.rect(x + (panelW - lineW) / 2f, cy, lineW, 1f * sf, 0.5f * sf, ColorUtil.replAlpha(theme, (int) (200 * alpha)));
            cy += 4f * sf;
        }

        float listX = x + (panelW - listW) / 2f;
        for (int i = 0; i < count; i++) {
            int col = i / rows;
            int row = i % rows;
            // rows appear one after another while the tab opens
            float rowP = opening ? Math.max(0f, Math.min(1f, (openSeconds - i * 0.006f) / 0.18f)) : 1f;
            float ra = alpha * easeOutCubic(rowP);
            if (ra < 0.01f) continue;
            float cx = listX + col * (colW + colGap) + (1f - easeOutCubic(rowP)) * 8f * sf;
            float ry = cy + row * cellH;
            PlayerListEntry entry = entries.get(i);
            if (row % 2 == 0) {
                r.rect(cx - 2f * sf, ry, colW + 4f * sf, cellH - 1f * sf, 4f * sf, ColorUtil.multDark(ColorUtil.theme((int) (70 * ra)), 0.28f));
            }
            float tx = cx;
            if (head > 0) {
                drawHead(r, entry, cx, ry + (cellH - 1f * sf - head) / 2f, head, ra);
                tx += head + 4f * sf;
            }
            r.text(FontRegistry.OUT_MED, tx, ry + cellH * 0.72f, nameSize, names.get(i),
                    ColorUtil.replAlpha(-1, (int) (255 * ra)));
            if (pingW > 0) {
                int latency = entry.getLatency();
                int pingColor = latency < 0 ? ColorUtil.getColor(150, 150, 150)
                        : latency < 80 ? ColorUtil.getColor(110, 230, 140)
                        : latency < 160 ? ColorUtil.getColor(240, 210, 90)
                        : latency < 300 ? ColorUtil.getColor(245, 150, 70)
                        : ColorUtil.getColor(240, 80, 80);
                r.textRight(FontRegistry.OUT_MED, cx + colW, ry + cellH * 0.72f, nameSize * 0.85f,
                        Math.max(0, latency) + "ms", ColorUtil.replAlpha(pingColor, (int) (255 * ra)));
            }
        }
        cy += rows * cellH;

        if (!footerLines.isEmpty()) {
            cy += 3f * sf;
            float lineW = Math.min(panelW - pad * 2f, 90f * sf);
            r.rect(x + (panelW - lineW) / 2f, cy, lineW, 1f * sf, 0.5f * sf, ColorUtil.replAlpha(theme, (int) (120 * alpha)));
            cy += 2f * sf;
            for (String line : footerLines) {
                r.textCenter(FontRegistry.OUT_MED, x + panelW / 2f, cy + lineH * 0.8f, nameSize, line,
                        ColorUtil.replAlpha(-1, (int) (220 * alpha)));
                cy += lineH;
            }
        }
        r.popScale();
    }

    private static List<String> lines(Text text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        String colored = TextColors.toColored(text, 0xFFFFFF);
        if (ColorFormat.strip(colored).isBlank()) return out;
        for (String line : colored.split("\n", -1)) out.add(line);
        // trim empty edge lines that servers often add
        while (!out.isEmpty() && ColorFormat.strip(out.get(0)).isBlank()) out.remove(0);
        while (!out.isEmpty() && ColorFormat.strip(out.get(out.size() - 1)).isBlank()) out.remove(out.size() - 1);
        return out;
    }

    private void drawHead(Renderer2D r, PlayerListEntry entry, float px, float py, float size, float alpha) {
        int glId = skinGlId(entry);
        r.pushAlpha(alpha);
        if (glId != 0) {
            r.drawRgbaTextureWithUVRoundedNearest(glId, px, py, size, size, 8f / 64f, 8f / 64f, 16f / 64f, 16f / 64f, size * 0.22f);
            r.drawRgbaTextureWithUVRoundedNearest(glId, px, py, size, size, 40f / 64f, 8f / 64f, 48f / 64f, 16f / 64f, size * 0.22f);
        } else {
            r.rect(px, py, size, size, size * 0.22f, ColorUtil.getColor(255, 255, 255, 40));
        }
        r.popAlpha();
    }

    private int skinGlId(PlayerListEntry entry) {
        try {
            SkinTextures textures = entry.getSkinTextures();
            if (textures == null) return 0;
            Identifier skinId = textures.body().texturePath();
            AbstractTexture texture = mc.getTextureManager().getTexture(skinId);
            if (texture == null) return 0;
            GpuTextureView view = texture.getGlTextureView();
            if (view == null) return 0;
            GpuTexture gpu = view.texture();
            if (gpu instanceof GlTexture gl) return gl.getGlId();
        } catch (Exception ignored) {
        }
        return 0;
    }
}
