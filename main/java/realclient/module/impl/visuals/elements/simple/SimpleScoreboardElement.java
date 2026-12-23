package realclient.module.impl.visuals.elements.simple;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import realclient.RealClient;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.impl.misc.NameProtect;
import realclient.module.impl.visuals.Hud;
import realclient.module.impl.visuals.HudElement;
import realclient.module.impl.visuals.NoRender;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;

/** Standalone Simple scoreboard; it no longer inherits a legacy HUD variant. */
@Environment(EnvType.CLIENT)
public final class SimpleScoreboardElement extends HudElement {
    private static final int MAX_LINES = 15;
    private static final float PAD_X = 10f;
    private static final float PAD_Y = 8f;
    private static final float TITLE_SIZE = 28f;
    private static final float LINE_SIZE = 25f;
    private static final float LINE_ADVANCE = 18f;
    private static final Comparator<ScoreboardEntry> ENTRY_COMPARATOR =
            Comparator.comparingInt(ScoreboardEntry::value).reversed().thenComparing(ScoreboardEntry::owner, String::compareToIgnoreCase);

    public static final BooleanSetting showTitle = new BooleanSetting("\u0417\u0430\u0433\u043e\u043b\u043e\u0432\u043e\u043a", true);
    public static final BooleanSetting showBackground = new BooleanSetting("\u0424\u043e\u043d", true);
    private final List<ScoreboardEntry> entries = new ArrayList<>();
    private final List<String> lines = new ArrayList<>();
    private float width;
    private float height;

    public SimpleScoreboardElement() {
        super("Scoreboard", 10f, 200f);
        addSetting(showTitle);
        addSetting(showBackground);
        addSliderSetting(scaleSetting);
    }

    public static boolean shouldSuppressVanilla() {
        try {
            Hud hud = RealClient.get == null ? null : RealClient.get.manager.get(Hud.class);
            return hud != null && hud.enable && hud.isElementEnabled("Scoreboard");
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    @Override
    public void render(Renderer2D renderer, FontObject font, int screenWidth, int screenHeight, DrawContext context) {
        ScoreboardObjective objective = objective();
        if (objective == null || NoRender.isElementActive("\u0422\u0430\u0431\u043b\u0438\u0446\u0430")) {
            width = height = 0f;
            return;
        }
        lines.clear();
        entries.clear();
        Scoreboard scoreboard = objective.getScoreboard();
        for (ScoreboardEntry entry : scoreboard.getScoreboardEntries(objective)) {
            if (entry != null && !entry.hidden()) entries.add(entry);
        }
        entries.sort(ENTRY_COMPARATOR);
        for (int i = 0; i < Math.min(MAX_LINES, entries.size()); i++) {
            String value = clean(displayName(scoreboard, entries.get(i)).getString());
            if (!value.isBlank()) lines.add(value);
        }
        if (lines.isEmpty()) {
            width = height = 0f;
            return;
        }

        String title = clean(objective.getDisplayName().getString());
        float contentW = showTitle.get() ? renderer.measureText(FontRegistry.SF_MEDIUM, title, TITLE_SIZE, -0.1f).width : 0f;
        for (String line : lines) contentW = Math.max(contentW, renderer.measureText(FontRegistry.SF_MEDIUM, line, LINE_SIZE, -0.1f).width);
        width = contentW + PAD_X * 2f;
        height = PAD_Y * 2f + lines.size() * LINE_ADVANCE + (showTitle.get() ? 23f : 0f);
        if (showBackground.get()) drawHudPanel(renderer, x, y, width, height, 1f);

        renderer.pushRoundedClipRect(x, y, width, height, 8f, 8f, 8f, 8f);
        try {
            float rowY = y + PAD_Y;
            if (showTitle.get()) {
                renderer.textCenter(FontRegistry.SF_SEMI, x + width * .5f, rowY + 17f, TITLE_SIZE, title,
                        Renderer2D.ColorUtil.getClientColor(), -0.1f);
                rowY += 23f;
            }
            for (String line : lines) {
                renderer.text(FontRegistry.SF_MEDIUM, x + PAD_X, rowY + 15f, LINE_SIZE, line, -1, -0.1f);
                rowY += LINE_ADVANCE;
            }
        } finally {
            renderer.popClipRect();
        }
    }

    private static Text displayName(Scoreboard scoreboard, ScoreboardEntry entry) {
        Text base = entry.name() == null ? Text.empty() : entry.name();
        Team team = scoreboard.getScoreHolderTeam(entry.owner());
        return Team.decorateName(team, base);
    }

    /** Cleaned lines repeat every frame; the regex pair used to run for every line, every frame. */
    private static final java.util.Map<String, String> CLEAN_CACHE =
            new java.util.LinkedHashMap<>(64, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, String> eldest) {
                    return size() > 128;
                }
            };

    private static String clean(String text) {
        if (text == null) return "";
        NameProtect protect = NameProtect.getInstance();
        if (protect != null && protect.enable) text = protect.patch(text);
        String cached = CLEAN_CACHE.get(text);
        if (cached != null) return cached;
        StringBuilder out = new StringBuilder(text.length());
        boolean space = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\u00a7') {
                i++; // skip the colour code
                continue;
            }
            if (Character.isWhitespace(c)) {
                if (!space) out.append(' ');
                space = true;
            } else {
                out.append(c);
                space = false;
            }
        }
        String result = out.toString().strip();
        CLEAN_CACHE.put(text, result);
        return result;
    }

    private static ScoreboardObjective objective() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) return null;
        Scoreboard scoreboard = client.world.getScoreboard();
        ScoreboardObjective sidebar = scoreboard.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
        if (client.player == null) return sidebar;
        Team team = scoreboard.getScoreHolderTeam(client.player.getName().getString());
        if (team != null && team.getColor() != Formatting.RESET) {
            ScoreboardDisplaySlot teamSlot = ScoreboardDisplaySlot.fromFormatting(team.getColor());
            if (teamSlot != null) {
                ScoreboardObjective teamObjective = scoreboard.getObjectiveForSlot(teamSlot);
                if (teamObjective != null) return teamObjective;
            }
        }
        return sidebar;
    }

    @Override public float getWidth(Renderer2D renderer, FontObject font) { return width; }
    @Override public float getHeight(Renderer2D renderer, FontObject font) { return height; }
}
