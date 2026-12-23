package realclient.wui.client.modules.impl.render.base.implement;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;
import net.minecraft.scoreboard.number.NumberFormat;
import net.minecraft.scoreboard.number.StyledNumberFormat;
import net.minecraft.text.Text;
import realclient.wui.Wonderful;
import realclient.wui.api.events.implement.EventRender;
import realclient.wui.api.storages.implement.helpertstorages.enumvar.ModuleClass;
import realclient.wui.api.utils.SidebarEntry;
import realclient.wui.api.utils.color.ColorUtils;
import realclient.wui.api.utils.draggable.Draggable;
import realclient.wui.api.utils.render.RenderUtils;
import realclient.wui.api.utils.render.fonts.msdf.Font;
import realclient.wui.api.utils.render.fonts.msdf.Fonts;
import realclient.wui.client.modules.impl.misc.NameProtect;
import realclient.wui.client.modules.impl.render.base.InterfaceProcessing;

import java.util.Comparator;
import java.util.List;

public class ScoreboardHud extends InterfaceProcessing {

    public ScoreboardHud(Draggable draggable) {
        super(draggable);
    }

    private Font font() {
        return Fonts.getFont("suisse", 13);
    }

    private Text patchText(Text text) {
        NameProtect nameProtect = ModuleClass.INSTANCE != null ? ModuleClass.INSTANCE.nameProtect : null;
        if (nameProtect == null || !nameProtect.isEnable()) {
            return text;
        }
        return nameProtect.patchText(text);
    }

    private int accentColor() {
        if (!Wonderful.INSTANCE.themeStorage.getThemes().getTheme().getName().equals("Rainbow")) {
            return Wonderful.INSTANCE.themeStorage.getThemes().getTheme().color[0];
        }
        return ColorUtils.getThemeColor();
    }

    @Override
    public void onRender(EventRender.Default eventRender) {
        if (mc == null || mc.player == null) {
            return;
        }
        ScoreboardObjective objective = mc.world.getScoreboard().getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
        if (objective == null) {
            draggable.setWidth(1);
            draggable.setHeight(1);
            return;
        }
        Scoreboard scoreboard = objective.getScoreboard();
        NumberFormat numberFormat = objective.getNumberFormatOr(StyledNumberFormat.RED);

        List<SidebarEntry> lines = scoreboard.getScoreboardEntries(objective).stream()
                .filter(entry -> !entry.hidden())
                .sorted(Comparator.comparing(ScoreboardEntry::value).reversed()
                        .thenComparing(ScoreboardEntry::owner, String.CASE_INSENSITIVE_ORDER))
                .limit(15L)
                .map(entry -> {
                    Team team = scoreboard.getScoreHolderTeam(entry.owner());
                    Text name = patchText(Team.decorateName(team, entry.name()));
                    Text score = entry.formatted(numberFormat);
                    int scoreWidth = mc.textRenderer.getWidth(score);
                    return new SidebarEntry(name, score, scoreWidth);
                })
                .toList();

        Text title = patchText(objective.getDisplayName());
        int titleWidth = mc.textRenderer.getWidth(title);
        int maxWidth = titleWidth;
        int separatorWidth = mc.textRenderer.getWidth(": ");

        for (SidebarEntry line : lines) {
            maxWidth = Math.max(maxWidth, mc.textRenderer.getWidth(line.name) + (line.scoreWidth > 0 ? separatorWidth + line.scoreWidth : 0));
        }

        float x = draggable.getX();
        float y = draggable.getY();
        float lineHeight = 10f;
        float headerHeight = 13f;
        float padX = 5f;
        float width = maxWidth + padX * 2 + 2f;
        float height = headerHeight + lines.size() * lineHeight + 4f;

        MatrixStack matrices = eventRender.getContext().getMatrices();
        int accent = accentColor();
        int bg = ColorUtils.rgba(12, 14, 18, 185);
        RenderUtils.drawRoundedRect(matrices, x, y, width, height, 4f, bg);
        RenderUtils.drawGradientRect(matrices, x, y + headerHeight, width, 1f, 0,
                ColorUtils.setAlphaColor(accent, 160), ColorUtils.setAlphaColor(accent, 30));

        font().draw(matrices, title.getString(), x + padX + (maxWidth - titleWidth) / 2f, y + 2.5f, -1);

        float rowY = y + headerHeight + 3f;
        for (SidebarEntry line : lines) {
            font().draw(matrices, line.name.getString(), x + padX, rowY, -1);
            if (line.scoreWidth > 0) {
                font().draw(matrices, line.score.getString(), x + padX + maxWidth - line.scoreWidth, rowY,
                        ColorUtils.setAlphaColor(accent, 235));
            }
            rowY += lineHeight;
        }

        draggable.setWidth(width);
        draggable.setHeight(height);
        super.onRender(eventRender);
    }
}
