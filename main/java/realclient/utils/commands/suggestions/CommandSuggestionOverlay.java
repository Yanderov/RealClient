package realclient.utils.commands.suggestions;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.util.math.MathHelper;
import realclient.module.impl.misc.ClickGui;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;

import java.util.List;
import java.util.Objects;

@Environment(EnvType.CLIENT)
public final class CommandSuggestionOverlay {
   private static final FontObject ROW_FONT = FontRegistry.SF_SEMI;

   private static final float ROW_SIZE = 15.5f;
   private static final int ROW_HEIGHT = 19;
   private static final int CONTENT_TOP_PADDING = 3;
   private static final int CONTENT_BOTTOM_PADDING = 3;
   private static final int HORIZONTAL_PADDING = 7;
   private static final int MIN_MARGIN = 4;
   private static final int MIN_CARD_WIDTH = 130;

   private static final int ALIAS_COLOR = 0xFFC8C7D7;

   private CommandSuggestionOverlay() {
   }

   public static Layout render(
      Renderer2D renderer,
      TextFieldWidget chatField,
      int screenWidth,
      List<CommandSuggestions.SuggestionEntry> entries,
      int selectionIndex,
      int scrollOffset,
      int maxVisible,
      int mouseX,
      int mouseY,
      float revealProgress,
      float animatedSelection,
      long contentAgeMillis
   ) {
      Objects.requireNonNull(renderer, "renderer");
      Objects.requireNonNull(chatField, "chatField");
      if (entries == null || entries.isEmpty()) {
         return null;
      }

      float reveal = easeOutCubic(MathHelper.clamp(revealProgress, 0.0f, 1.0f));
      int slideOffset = Math.round((1.0f - reveal) * 7.0f);
      Layout layout = calculateLayout(renderer, chatField, screenWidth, entries, scrollOffset, maxVisible, slideOffset);
      if (layout == null) {
         return null;
      }

      int themeColor = Renderer2D.ColorUtil.getClientColor();
      float corner = Math.max(4.0f, Math.min(8.0f, ClickGui.getGuiCorner()));
      float contentReveal = easeOutCubic(MathHelper.clamp(contentAgeMillis / 160.0f, 0.0f, 1.0f));
      float scaleX = (0.96f + 0.04f * reveal) * (0.985f + 0.015f * contentReveal);
      float scaleY = (0.88f + 0.12f * reveal) * (0.96f + 0.04f * contentReveal);

      renderer.pushAlpha(reveal);
      renderer.pushScale(scaleX, scaleY, layout.areaX(), layout.areaBottom());
      if (ClickGui.shadowGUI.get()) {
         renderer.shadow(layout.areaX(), layout.areaY(), layout.areaWidth(), layout.areaHeight(), corner,
            Math.min(10.0f, ClickGui.shadowStrength.get().floatValue()), 1.0f,
            ColorUtil.getColor(0, Math.min(120.0f, ClickGui.shadowAlpha.get().floatValue())));
      }
      if (ClickGui.blurGui.get()) {
         renderer.blur(layout.areaX(), layout.areaY(), layout.areaWidth(), layout.areaHeight(),
            Math.min(8.0f, ClickGui.blurStrengthGui.get().floatValue()), corner + 1.0f, 1.0f);
      }

      int panelAlpha = Math.max(135, Math.min(225, ClickGui.guiAlpha.get().intValue()));
      renderer.rect(layout.areaX(), layout.areaY(), layout.areaWidth(), layout.areaHeight(), corner,
         ColorUtil.getColor(10, 10, 13, panelAlpha));
      renderer.rectOutline(layout.areaX(), layout.areaY(), layout.areaWidth(), layout.areaHeight(), corner,
         ColorUtil.replAlpha(themeColor, 42), 0.55f);
      renderer.rect(layout.areaX() + 3.0f, layout.areaY() + 3.0f, layout.areaWidth() - 6.0f,
         layout.areaHeight() - 6.0f, Math.max(3.0f, corner - 2.0f), ColorUtil.getColor(255, 255, 255, 3));

      drawSelection(renderer, layout, animatedSelection, themeColor);

      for (int visibleIndex = 0; visibleIndex < layout.visibleCount(); visibleIndex++) {
         int entryIndex = layout.scrollOffset() + visibleIndex;
         if (entryIndex >= entries.size()) {
            break;
         }

         float rowReveal = easeOutCubic(MathHelper.clamp((contentAgeMillis - visibleIndex * 24L) / 170.0f, 0.0f, 1.0f));
         int rowY = layout.rowsY() + visibleIndex * layout.rowHeight();
         boolean selected = entryIndex == selectionIndex;
         boolean hovered = mouseX >= layout.areaX() && mouseX <= layout.areaRight()
            && mouseY >= rowY && mouseY < rowY + layout.rowHeight();

         renderer.pushAlpha(rowReveal);
         if (hovered && !selected) {
            renderer.rect(layout.areaX() + 3.0f, rowY + 1.0f, layout.areaWidth() - 6.0f,
               layout.rowHeight() - 2.0f, 3.5f, ColorUtil.getColor(255, 255, 255, 7));
         }
         drawEntry(renderer, layout, entries.get(entryIndex), rowY, selected, themeColor,
            (1.0f - rowReveal) * (6.0f + visibleIndex * 0.45f));
         renderer.popAlpha();
      }

      drawScrollIndicator(renderer, layout, entries.size(), themeColor);
      renderer.popScale();
      renderer.popAlpha();
      return layout;
   }

   private static void drawSelection(Renderer2D renderer, Layout layout, float animatedSelection, int themeColor) {
      float visibleRow = animatedSelection - layout.scrollOffset();
      if (visibleRow <= -1.0f || visibleRow >= layout.visibleCount()) {
         return;
      }
      float y = layout.rowsY() + visibleRow * layout.rowHeight();
      float pulse = 0.5f + 0.5f * (float)Math.sin(System.currentTimeMillis() / 240.0);
      renderer.rect(layout.areaX() + 3.0f, y + 1.0f, layout.areaWidth() - 6.0f,
         layout.rowHeight() - 2.0f, 4.0f, ColorUtil.replAlpha(themeColor, (int)(25 + pulse * 10)));
      renderer.rectOutline(layout.areaX() + 3.0f, y + 1.0f, layout.areaWidth() - 6.0f,
         layout.rowHeight() - 2.0f, 4.0f, ColorUtil.replAlpha(themeColor, (int)(42 + pulse * 16)), 0.5f);
      renderer.rect(layout.areaX() + 3.0f, y + 4.0f, 1.5f, layout.rowHeight() - 8.0f,
         0.75f, ColorUtil.replAlpha(themeColor, 225));
   }

   private static void drawEntry(
      Renderer2D renderer,
      Layout layout,
      CommandSuggestions.SuggestionEntry entry,
      int rowY,
      boolean selected,
      int themeColor,
      float slideX
   ) {
      float x = layout.contentX() + slideX + (selected ? 1.0f : 0.0f);
      int color = selected ? themeColor : ALIAS_COLOR;
      renderer.text(ROW_FONT, x, rowY + 13.6f, ROW_SIZE, displayText(entry), color);
   }

   private static void drawScrollIndicator(Renderer2D renderer, Layout layout, int totalEntries, int themeColor) {
      if (totalEntries <= layout.visibleCount()) {
         return;
      }
      float trackY = layout.rowsY() + 2.0f;
      float trackHeight = layout.visibleCount() * layout.rowHeight() - 4.0f;
      float thumbHeight = Math.max(8.0f, trackHeight * layout.visibleCount() / totalEntries);
      int maxOffset = Math.max(1, totalEntries - layout.visibleCount());
      float thumbY = trackY + (trackHeight - thumbHeight) * layout.scrollOffset() / maxOffset;
      renderer.rect(layout.areaRight() - 2.0f, trackY, 0.75f, trackHeight, 0.4f,
         ColorUtil.getColor(255, 255, 255, 16));
      renderer.rect(layout.areaRight() - 2.0f, thumbY, 0.75f, thumbHeight, 0.4f,
         ColorUtil.replAlpha(themeColor, 190));
   }

   private static Layout calculateLayout(
      Renderer2D renderer,
      TextFieldWidget chatField,
      int screenWidth,
      List<CommandSuggestions.SuggestionEntry> entries,
      int scrollOffset,
      int maxVisible,
      int slideOffset
   ) {
      int availableWidth = Math.max(0, screenWidth - MIN_MARGIN * 2);
      if (availableWidth <= 0) {
         return null;
      }
      int cardWidth = Math.min(availableWidth,
         Math.max(MIN_CARD_WIDTH, HORIZONTAL_PADDING * 2 + maxAliasWidth(renderer, entries)));

      int availableRowsHeight = Math.max(ROW_HEIGHT,
         chatField.getY() - MIN_MARGIN * 2 - CONTENT_TOP_PADDING - CONTENT_BOTTOM_PADDING);
      int effectiveMaxVisible = Math.max(1, Math.min(maxVisible, availableRowsHeight / ROW_HEIGHT));
      int clampedOffset = MathHelper.clamp(scrollOffset, 0, Math.max(entries.size() - effectiveMaxVisible, 0));
      int visibleCount = Math.min(entries.size() - clampedOffset, effectiveMaxVisible);
      if (visibleCount <= 0) {
         return null;
      }

      int areaHeight = CONTENT_TOP_PADDING + visibleCount * ROW_HEIGHT + CONTENT_BOTTOM_PADDING;
      int areaX = MathHelper.clamp(chatField.getX(), MIN_MARGIN,
         Math.max(MIN_MARGIN, screenWidth - cardWidth - MIN_MARGIN));
      int areaY = Math.max(MIN_MARGIN, chatField.getY() - MIN_MARGIN - areaHeight) + slideOffset;
      return new Layout(areaX, areaY, cardWidth, areaHeight, CONTENT_TOP_PADDING, ROW_HEIGHT,
         visibleCount, areaX + HORIZONTAL_PADDING, clampedOffset);
   }

   private static int maxAliasWidth(Renderer2D renderer, List<CommandSuggestions.SuggestionEntry> entries) {
      float maximum = 0.0f;
      for (CommandSuggestions.SuggestionEntry entry : entries) {
         maximum = Math.max(maximum, renderer.measureText(ROW_FONT, displayText(entry), ROW_SIZE).width);
      }
      return Math.max(0, Math.round(maximum));
   }

   private static String displayText(CommandSuggestions.SuggestionEntry entry) {
      String syntax = entry.syntax()
         .replace("[", "")
         .replace("]", "")
         .replace("<", "")
         .replace(">", "")
         .trim();
      return syntax.isEmpty() ? entry.primaryText() : entry.primaryText() + " " + syntax;
   }

   private static float easeOutCubic(float value) {
      float inverse = 1.0f - value;
      return 1.0f - inverse * inverse * inverse;
   }

   @Environment(EnvType.CLIENT)
   public record Layout(
      int areaX,
      int areaY,
      int areaWidth,
      int areaHeight,
      int headerHeight,
      int rowHeight,
      int visibleCount,
      int contentX,
      int scrollOffset
   ) {
      public int areaRight() {
         return areaX + areaWidth;
      }

      public int rowsY() {
         return areaY + headerHeight;
      }

      public int areaBottom() {
         return areaY + areaHeight;
      }

      public boolean contains(double mouseX, double mouseY) {
         return mouseX >= areaX && mouseX <= areaRight() && mouseY >= areaY && mouseY < areaBottom();
      }

      public int entryIndexAt(double mouseX, double mouseY) {
         if (!contains(mouseX, mouseY) || mouseY < rowsY()
            || mouseY >= rowsY() + visibleCount * rowHeight || visibleCount == 0) {
            return -1;
         }
         int relative = MathHelper.clamp((int)((mouseY - rowsY()) / rowHeight), 0, visibleCount - 1);
         return scrollOffset + relative;
      }
   }
}
