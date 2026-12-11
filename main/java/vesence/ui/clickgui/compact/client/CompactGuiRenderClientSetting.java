package vesence.ui.clickgui.compact.client;

import java.util.HashMap;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.Click;
import org.lwjgl.glfw.GLFW;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.MultiBooleanSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.module.impl.misc.ClickGui;
import vesence.renderengine.render.Renderer2D;
import vesence.ui.clickgui.GuiScreen;
import vesence.ui.clickgui.compact.CompactGuiScreen;
import vesence.ui.clickgui.compact.setting.CompactGuiMouseClickedSetting;
import vesence.ui.clickgui.compact.setting.CompactGuiRenderSetting;
import vesence.ui.clickgui.component.setting.ModeSettingAnimationState;
import vesence.ui.clickgui.folet.FoletSwordPreview;
import vesence.utils.render.ColorUtil;
import vesence.utils.render.math.animation.anim.util.Animation2;
import vesence.utils.render.math.animation.anim.util.Easings;
import vesence.utils.render.text.FontRegistry;
import vesence.utils.lang.Lang;

@Environment(EnvType.CLIENT)
public final class CompactGuiRenderClientSetting {

   private CompactGuiRenderClientSetting() {
   }

   private static final float ROW_H = 13;
   private static final float PAD = 3;
   private static final float DROPDOWN_TITLE_H = 14f;
   private static final float DROPDOWN_GAP = 2f;
   private static final float DROPDOWN_HEAD_H = 16;
   private static final float DROPDOWN_BASE_H = DROPDOWN_TITLE_H + DROPDOWN_GAP + DROPDOWN_HEAD_H;
   private static final float BOX_HPAD = 5;
   private static final float OPT_H = 13f;
   private static final float OPT_GAP = 1.5f;
   private static final float OPT_TOP_GAP = 2f;
   private static final float OPT_BOTTOM_GAP = 3f;
   private static final float DROPDOWN_LAYOUT_BOTTOM_PAD = 3f;
   private static final float OPT_COL_GAP = 4f;
   private static final float ARROW_W = 10f;
   private static final float NAME_FONT = 14;
   private static final float VALUE_FONT = 13;
   private static final float HEADER_TEXT_GAP = 6f;
   private static final float HEADER_ICON_SLOT_W = 14f;
   private static final float HEADER_MIN_NAME_WIDTH = 28f;
   private static final float HEADER_MIN_VALUE_WIDTH = 32f;
   private static final float OPT_FONT = 13.25f;
   private static final float LF = 13f;
   private static final int MAX_OPTION_ROWS = 7;
   private static final float SLIDER_W = 90f;
   private static final float SLIDER_H = 4f;
   private static final float SLIDER_VALUE_GAP = 6f;
   private static final String MODE_ANIMATION_SURFACE = "compact_dropdown";

   private static final Map<Object, Animation2> EXPAND_ANIMS = new HashMap<>();
   private static final Map<Object, Animation2> HEADER_HOVER_ANIMS = new HashMap<>();
   private static final Map<String, Animation2> OPT_HOVER_ANIMS = new HashMap<>();

   private static Animation2 expandAnim(Object key) {
      return EXPAND_ANIMS.computeIfAbsent(key, k -> new Animation2());
   }

   private static float dropdownProgress(Object key, boolean opened) {
      if (CompactGuiScreen.remoteRender) return opened ? 1.0f : 0.0f;
      Animation2 animation = expandAnim(key);
      animation.update();
      double target = opened ? 1.0 : 0.0;
      if (Math.abs(animation.getToValue() - target) > 0.0001) {
         animation.run(target, 0.3, Easings.SINE_OUT, false);
      }
      return Math.max(0.0f, Math.min(1.0f, animation.get()));
   }

   private static Animation2 headerHoverAnim(Object key) {
      return HEADER_HOVER_ANIMS.computeIfAbsent(key, k -> new Animation2());
   }

   private static Animation2 optHoverAnim(String key) {
      return OPT_HOVER_ANIMS.computeIfAbsent(key, k -> new Animation2());
   }

   private static boolean isHovered(float mx, float my, float x, float y, float w, float h) {
      return mx >= x && mx <= x + w && my >= y && my <= y + h;
   }

   private static java.util.List<String> modeOptions(ModeSetting ms) {
      return ms.getDisplayModes(true);
   }

   public static float getSettingHeight(Renderer2D renderer, Setting<?> setting, float width) {
      float visibility = setting.getVisibility();
      if (visibility <= 0.001f) return 0f;
      if (setting instanceof ModeSetting ms) {
         return dropdownHeight(renderer, ms, width) * visibility;
      }
      if (setting instanceof MultiBooleanSetting mbs) {
         return dropdownHeight(renderer, mbs, width) * visibility;
      }
      if (setting instanceof SliderSetting) return ROW_H * visibility;
      return CompactGuiRenderSetting.getSettingHeight(renderer, setting, width);
   }

   public static float renderSetting(
         Renderer2D renderer,
         Setting<?> setting,
         float x, float y, float width,
         int mouseX, int mouseY,
         float alpha
   ) {
      if (setting instanceof ModeSetting || setting instanceof MultiBooleanSetting
            || setting instanceof SliderSetting) {
         float visibility = setting.getVisibility();
         if (visibility <= 0.001f) return 0f;
         float rawHeight;
         if (setting instanceof ModeSetting ms) rawHeight = dropdownHeight(renderer, ms, width);
         else if (setting instanceof MultiBooleanSetting mbs) rawHeight = dropdownHeight(renderer, mbs, width);
         else rawHeight = ROW_H;
         float drawY = y + (1f - visibility) * Math.min(5f, rawHeight * 0.25f);
         float padding = 8f;
         renderer.drawBlurredLayer(x - padding, drawY - padding,
               width + padding * 2f, rawHeight + padding * 2f,
               8f * (1f - visibility), visibility, () -> {
                  if (setting instanceof ModeSetting ms) {
                     renderMode(renderer, ms, x, drawY, width, mouseX, mouseY, alpha);
                  } else if (setting instanceof MultiBooleanSetting mbs) {
                     renderMulti(renderer, mbs, x, drawY, width, mouseX, mouseY, alpha);
                  } else if (setting instanceof SliderSetting ss) {
                     renderSlider(renderer, ss, x, drawY, width, alpha);
                  }
               });
         return rawHeight * visibility;
      }
      int outlineColor = ColorUtil.replAlpha(Renderer2D.ColorUtil.getOutLineColor(1, 1), (int) (15 * alpha));
      int mainColor    = ColorUtil.replAlpha(Renderer2D.ColorUtil.getMainColor(1, 1), (int) (255 * alpha));
      int mainColor6   = ColorUtil.replAlpha(Renderer2D.ColorUtil.getMainColor(1, 1), (int) (12 * alpha));
      int mainColor40  = ColorUtil.replAlpha(Renderer2D.ColorUtil.getMainColor(1, 1), (int) (80 * alpha));
      int textColor    = ColorUtil.replAlpha(Renderer2D.ColorUtil.getTextColor(1, 1), (int) (255 * alpha));

      return CompactGuiRenderSetting.renderSetting(
            renderer, setting,
            x, y, width,
            mouseX, mouseY,
            outlineColor, mainColor, mainColor6, mainColor40,
            textColor, alpha
      );
   }

   private static float collapsedBoxW(Renderer2D r, String value) {
      float vw = r.measureText(FontRegistry.SF_MEDIUM, Lang.tr(value), VALUE_FONT).width;
      return vw + BOX_HPAD * 2 + ARROW_W;
   }

   private static float dropdownBoxWidth(float width) {
      return Math.max(1f, width - PAD * 2f);
   }

   private static void renderDropdownHeader(Renderer2D r, String keyBase,
                                             String name, String value,
                                             float x, float y, float width, float alpha) {
      float areaX = x + PAD;
      float areaW = Math.max(1f, width - PAD * 2f);
      float areaRight = areaX + areaW;
      float nameX = Math.min(areaRight, areaX + HEADER_ICON_SLOT_W);
      float textAreaW = Math.max(1f, areaRight - nameX);
      float gap = Math.min(HEADER_TEXT_GAP, textAreaW * 0.08f);
      float nameTextW = r.measureText(FontRegistry.SU_MEDIUM, name, NAME_FONT).width;
      float valueTextW = r.measureText(FontRegistry.SU_MEDIUM, value, NAME_FONT).width;
      float baselineY = y + DROPDOWN_TITLE_H / 2f + 3.25f;
      boolean fitsNaturally = nameTextW + gap + valueTextW <= textAreaW;

      float valueAreaW;
      float nameAreaW;
      if (fitsNaturally) {
         valueAreaW = Math.max(1f, valueTextW);
         nameAreaW = Math.max(1f, textAreaW - gap - valueAreaW);
      } else {
         float minimumName = Math.min(HEADER_MIN_NAME_WIDTH, textAreaW * 0.42f);
         float maximumValue = Math.max(1f, textAreaW - gap - minimumName);
         float minimumValue = Math.min(HEADER_MIN_VALUE_WIDTH, maximumValue);
         valueAreaW = Math.max(minimumValue, Math.min(valueTextW, maximumValue));
         nameAreaW = Math.max(1f, textAreaW - gap - valueAreaW);
      }
      float valueAreaX = areaRight - valueAreaW;

      r.text(FontRegistry.SETTINGS, areaX, baselineY, 19, "C",
              ColorUtil.theme((int) (255 * alpha)));
      CompactGuiRenderSetting.renderScrollingText(
            r, FontRegistry.SU_MEDIUM, keyBase + "_name", name,
            nameX, baselineY, NAME_FONT,
            ColorUtil.replAlpha(-1, (int) (255 * alpha)),
            nameX, nameAreaW, NAME_FONT + 4f);

      String valueScrollKey = keyBase + "_value";
      boolean animateValue = containsLetters(value);
      boolean valueOverflows = valueTextW > valueAreaW + 0.5f;
      if (animateValue && valueOverflows) {
         CompactGuiRenderSetting.renderAnimatedScrollingText(r, FontRegistry.SU_MEDIUM,
               valueScrollKey, value,
               valueAreaX, baselineY, NAME_FONT,
               ColorUtil.theme((int) (255 * alpha)),
               valueAreaX, valueAreaW, NAME_FONT + 4f);
      } else if (animateValue) {
         CompactGuiRenderSetting.clearScrollState(valueScrollKey);
         r.pushClipRect(valueAreaX, baselineY - NAME_FONT + 2f,
               valueAreaW, NAME_FONT + 4f);
         r.animatedString(FontRegistry.SU_MEDIUM, valueScrollKey + "_animated",
               areaRight, baselineY, NAME_FONT, value,
               ColorUtil.theme((int) (255 * alpha)),
               valueAreaX, baselineY - NAME_FONT + 2f,
               valueAreaW, NAME_FONT + 4f, 8f, "r");
         r.popClipRect();
      } else {
         CompactGuiRenderSetting.resetAnimatedScrollingText(valueScrollKey);
         if (valueOverflows) {
            CompactGuiRenderSetting.renderScrollingText(r, FontRegistry.SU_MEDIUM,
                  valueScrollKey, value, valueAreaX, baselineY, NAME_FONT,
                  ColorUtil.theme((int) (255 * alpha)),
                  valueAreaX, valueAreaW, NAME_FONT + 4f);
         } else {
            CompactGuiRenderSetting.clearScrollState(valueScrollKey);
            r.textRight(FontRegistry.SU_MEDIUM, areaRight, baselineY, NAME_FONT, value,
                  ColorUtil.theme((int) (255 * alpha)));
         }
      }
   }

   private static boolean containsLetters(String value) {
      if (value == null || value.isEmpty()) return false;
      for (int index = 0; index < value.length(); index++) {
         if (Character.isLetter(value.charAt(index))) return true;
      }
      return false;
   }

   private static float expandedBoxW(Renderer2D r, String value, java.util.List<String> options) {
      float max = collapsedBoxW(r, value);
      for (String o : options) {
         float ow = r.measureText(FontRegistry.SF_MEDIUM, Lang.tr(o), OPT_FONT).width + BOX_HPAD * 2;
         if (ow > max) max = ow;
      }
      return max;
   }

   private static int optionColumnCount(int count) {

      return Math.max(1, (int) Math.ceil(count / (float) MAX_OPTION_ROWS));
   }

   private static int optionRowCount(int count, int cols) {
      return Math.max(1, (int) Math.ceil(count / (float) cols));
   }

   private static float optionGridHeight(int count, int cols) {
      if (count <= 0 || cols <= 0) return 0f;
      int rows = optionRowCount(count, cols);
      return rows * OPT_H + Math.max(0, rows - 1) * OPT_GAP;
   }

   private static float optionGridWidth(float colWidth, int cols) {
      if (cols <= 0) return colWidth;
      return cols * colWidth + Math.max(0, cols - 1) * OPT_COL_GAP;
   }

   private static float optionGridOuterWidth(float colWidth, int cols) {
      return optionGridWidth(colWidth, cols) + 4f;
   }

   private static int fitOptionColumns(int count, float colWidth, float maxWidth) {
      int preferred = Math.min(optionColumnCount(count), Math.max(1, count));
      for (int cols = preferred; cols >= 1; cols--) {
         if (optionGridOuterWidth(colWidth, cols) <= maxWidth) {
            return cols;
         }
      }
      return 1;
   }

   private static int modeOptionColumns(ModeSetting setting, int count,
                                        float colWidth, float maxWidth) {
      if (setting.getPreferredColumns() > 0) {
         return Math.max(1, Math.min(setting.getPreferredColumns(), count));
      }
      return fitOptionColumns(count, colWidth, maxWidth);
   }

   private static int optionIndex(int row, int col, int rows) {
      return col * rows + row;
   }

   public static float renderMode(Renderer2D r, ModeSetting ms, float x, float y, float w,
                                   int mouseX, int mouseY, float alpha) {
      float ev = dropdownProgress(ms, ms.opened);

      String value = ms.get();
      java.util.List<String> options = modeOptions(ms);

      float optionColW = expandedBoxW(r, value, options);
      float boxW = dropdownBoxWidth(w);
      int cols = modeOptionColumns(ms, options.size(), optionColW, boxW);
      float headH = DROPDOWN_HEAD_H;
      float optionsH = optionGridHeight(options.size(), cols);
      float boxH = headH + (OPT_TOP_GAP + optionsH + OPT_BOTTOM_GAP) * ev;
      float boxX = x + PAD;
      float boxY = y + DROPDOWN_TITLE_H + DROPDOWN_GAP;

      boolean foletWeaponSetting = false;
      vesence.module.impl.visuals.FoletSword foletSword = null;
      vesence.module.impl.visuals.CustomHand customHand =
            vesence.module.impl.visuals.CustomHand.INSTANCE;
      boolean customHandSwingSetting = customHand != null && customHand.isSwingTypeSetting(ms);
      if (vesence.Vesence.get != null && vesence.Vesence.get.manager != null) {
         foletSword = vesence.Vesence.get.manager.get(vesence.module.impl.visuals.FoletSword.class);
         foletWeaponSetting = foletSword != null && foletSword.isSkinSetting(ms);
      }

      renderDropdownHeader(r, "client_mode_" + System.identityHashCode(ms),
            Lang.tr(ms.name), Lang.tr(ms.currentMode), x, y, w, alpha);
      if (foletWeaponSetting && vesence.module.impl.visuals.FoletSword.isKnownSkin(value)
            && isHovered(mouseX, mouseY, boxX, boxY, boxW, headH)) {
         FoletSwordPreview.requestFromGui(value, boxX, boxY, boxW, headH, 10);
      }

      int boxBg = ColorUtil.overCol(
            ColorUtil.replAlpha(-1, (int) (3 * alpha)),
            ColorUtil.replAlpha(-1, (int) (5 * alpha)), ev);
      r.rect(boxX, boxY, boxW, boxH, 4, boxBg);
      r.rectOutline(boxX, boxY, boxW, boxH, 4, ColorUtil.replAlpha(-1, (int) (13 * alpha)), 0.25f);

      Animation2 headerHover = headerHoverAnim(ms);
      if (CompactGuiScreen.remoteRender) {
         headerHover.set(0.0);
      } else {
         headerHover.update();
         headerHover.run(isHovered(mouseX, mouseY, boxX, boxY, boxW, headH)
               ? 1.0 : 0.0, 0.2, Easings.CUBIC_OUT);
      }
      float currentFavorite = ModeSettingAnimationState.favorite(
            MODE_ANIMATION_SURFACE, ms, value, true);
      int favoriteYellow = ColorUtil.getColor(255, 205, 64, (int) (255 * alpha));
      int headerGrey = ColorUtil.overCol(
            ColorUtil.replAlpha(-1, (int) (150 * alpha)), favoriteYellow, currentFavorite);
      int headerWhite = ColorUtil.overCol(
            ColorUtil.replAlpha(-1, (int) (255 * alpha)), favoriteYellow, currentFavorite);
      int valCol = ColorUtil.overCol(headerGrey, headerWhite, headerHover.get());
      String arrowIcon = "l";
      float arrowSize = 15f;
      float arrowRight = boxX + boxW - 4f;
      float arrowW = r.measureText(FontRegistry.MON, arrowIcon, arrowSize).width;
      float arrowCenterX = arrowRight - arrowW / 2f;
      float arrowCenterY = boxY + headH / 2f;
      float valueRight = arrowRight - arrowW - 3f;
      float valueLeft = boxX + BOX_HPAD;
      CompactGuiRenderSetting.renderAnimatedScrollingText(r, FontRegistry.SU_MEDIUM,
            "client_mode_box_value_" + System.identityHashCode(ms), value,
            valueLeft, boxY + headH / 2f + 3f, VALUE_FONT, valCol,
            valueLeft, Math.max(1f, valueRight - valueLeft), VALUE_FONT + 4f);
      r.pushRotationAround(90f + 90f * ev, arrowCenterX, arrowCenterY + 0.5f);
      r.textRight(FontRegistry.MON, arrowRight, boxY + headH / 2f + 3.25f,
            arrowSize, arrowIcon, valCol);
      r.popRotation();

      if (ev > 0.001f) {
         float listAlpha = alpha * ev;
         float oy = boxY + headH + OPT_TOP_GAP;
         r.rect(boxX, oy - OPT_TOP_GAP / 2f, boxW, 0.5f, ColorUtil.replAlpha(-1, (int) (4 * listAlpha)));
         int rows = optionRowCount(options.size(), cols);
         float innerX = boxX + 2f;
         float innerW = boxW - 4f;
         float colW = (innerW - Math.max(0, cols - 1) * OPT_COL_GAP) / cols;
         String hoveredSkyMode = null;
         String hoveredSwingMode = null;
         float visibleListHeight = (OPT_TOP_GAP + optionsH + OPT_BOTTOM_GAP) * ev;
         r.pushClipRect(boxX + 1f, boxY + headH, boxW - 2f,
               Math.max(0.01f, visibleListHeight));
         for (int col = 0; col < cols; col++) {
            float ox = innerX + col * (colW + OPT_COL_GAP);
            for (int row = 0; row < rows; row++) {
               int index = optionIndex(row, col, rows);
               if (index >= options.size()) continue;
               String mode = options.get(index);
               float targetLocalX = ox - boxX;
               float targetLocalY = row * (OPT_H + OPT_GAP);
               float[] optionPosition = CompactGuiScreen.remoteRender
                     ? new float[]{targetLocalX, targetLocalY}
                     : ModeSettingAnimationState.position(
                           MODE_ANIMATION_SURFACE, ms, mode, targetLocalX, targetLocalY, true);
               float optionX = boxX + optionPosition[0];
               float rowY = oy + optionPosition[1];

               String hk = System.identityHashCode(ms) + "_m_" + mode;
               Animation2 hov = optHoverAnim(hk);
               if (!CompactGuiScreen.remoteRender) hov.update();
               var optionFont = foletWeaponSetting ? FontRegistry.SF_SEMI : FontRegistry.SU_MEDIUM;
               boolean isHov = ms.opened && isHovered(mouseX, mouseY, optionX, rowY, colW, OPT_H);
               if (vesence.module.impl.visuals.Ambience.isSkyModeSetting(ms) && isHov) {
                  hoveredSkyMode = mode;
               }
               if (customHandSwingSetting && isHov) {
                  hoveredSwingMode = mode;
               }
               if (CompactGuiScreen.remoteRender) hov.set(0.0);
               else hov.run(isHov ? 1.0 : 0.0, 0.2, Easings.QUAD_OUT);
               float hv = CompactGuiScreen.remoteRender ? 0.0f : hov.get();
               float optionTextX = ox + BOX_HPAD - 1 + hv * 5;
               if (foletWeaponSetting && vesence.module.impl.visuals.FoletSword.isKnownSkin(mode) && isHov
                     && mouseY >= CompactGuiScreen.y && mouseY <= CompactGuiScreen.y + CompactGuiScreen.GUI_H) {
                  FoletSwordPreview.requestFromGui(mode, optionX, rowY, colW, OPT_H, 20);
               }

               float favorite = ModeSettingAnimationState.favorite(
                     MODE_ANIMATION_SURFACE, ms, mode, true);
               int normalOptionColor = ColorUtil.overCol(
                     ColorUtil.replAlpha(-1, (int) (75 * listAlpha)),
                     ColorUtil.replAlpha(-1, (int) (255 * listAlpha)), hv);
               int favoriteOptionColor = ColorUtil.overCol(
                     ColorUtil.getColor(255, 205, 64, (int) (215 * listAlpha)),
                     ColorUtil.getColor(255, 222, 105, (int) (255 * listAlpha)), hv);
               int optCol = ColorUtil.overCol(normalOptionColor, favoriteOptionColor, favorite);

               r.pushClipRect(optionX + 4, rowY, colW, OPT_H);
               float markerWidth = 1.5f * Math.max(hv, favorite);
               int markerColor = ColorUtil.overCol(
                     ColorUtil.theme((int) (255 * alpha)),
                     ColorUtil.getColor(255, 205, 64, (int) (255 * listAlpha)), favorite);
               r.rect(optionX + BOX_HPAD - 1 + hv * 4 - 4, rowY + OPT_H / 2f - 2,
                     markerWidth, 5.5f, 1, markerColor);
               int optionIconColor = ColorUtil.overCol(
                     ColorUtil.theme((int) (255 * alpha)),
                     ColorUtil.getColor(255, 205, 64, (int) (255 * listAlpha)), favorite);
               r.text(optionFont, optionX + BOX_HPAD - 1 + hv * 5,
                     rowY + OPT_H / 2f + 3f, OPT_FONT, Lang.tr(mode), optCol);
               r.popClipRect();
            }
         }
         r.popClipRect();
         if (vesence.module.impl.visuals.Ambience.isSkyModeSetting(ms)) {
            vesence.module.impl.visuals.Ambience.previewSkyMode(hoveredSkyMode);
         }
         if (customHandSwingSetting) {
            customHand.previewSwingType(hoveredSwingMode);
         }
      } else if (vesence.module.impl.visuals.Ambience.isSkyModeSetting(ms)) {
         vesence.module.impl.visuals.Ambience.previewSkyMode(null);
      } else if (customHandSwingSetting) {
         customHand.previewSwingType(null);
      }

      float extra = OPT_TOP_GAP + optionsH + OPT_BOTTOM_GAP;
      return DROPDOWN_BASE_H + extra * ev + DROPDOWN_LAYOUT_BOTTOM_PAD;
   }

   private static float multiExpandedBoxW(Renderer2D r, MultiBooleanSetting mbs, String value) {
      float max = collapsedBoxW(r, value);
      for (BooleanSetting bs : mbs.settings) {
         float ow = r.measureText(FontRegistry.SF_MEDIUM, bs.name, OPT_FONT).width + BOX_HPAD * 2;
         if (ow > max) max = ow;
      }
      return max;
   }

   public static float renderMulti(Renderer2D r, MultiBooleanSetting mbs, float x, float y, float w,
                                    int mouseX, int mouseY, float alpha) {
      float ev = dropdownProgress(mbs, mbs.opened);

      int accent = Renderer2D.ColorUtil.getClientColor();
      int enabledCount = 0;
      for (BooleanSetting bs : mbs.settings) if (bs.get()) enabledCount++;
      String value = enabledCount + "/" + mbs.settings.size();
      // minimal: header shows only the count, the box shows the first choice and "+N" for the rest
      String firstEnabled = null;
      for (BooleanSetting bs : mbs.settings) {
         if (bs.get()) {
            firstEnabled = bs.name;
            break;
         }
      }
      String displayValue = firstEnabled == null
            ? "Not selected"
            : enabledCount > 1 ? firstEnabled + "  +" + (enabledCount - 1) : firstEnabled;

      float optionColW = multiExpandedBoxW(r, mbs, value);
      float boxW = dropdownBoxWidth(w);
      int cols = fitOptionColumns(mbs.settings.size(), optionColW, boxW);
      float headH = DROPDOWN_HEAD_H;
      float optionsH = optionGridHeight(mbs.settings.size(), cols);
      float boxH = headH + (OPT_TOP_GAP + optionsH + OPT_BOTTOM_GAP) * ev;
      float boxX = x + PAD;
      float boxY = y + DROPDOWN_TITLE_H + DROPDOWN_GAP;

      renderDropdownHeader(r, "client_multi_" + System.identityHashCode(mbs),
            mbs.name, value, x, y, w, alpha);

      int boxBg = ColorUtil.overCol(
            ColorUtil.replAlpha(-1, (int) (3 * alpha)),
            ColorUtil.replAlpha(-1, (int) (5 * alpha)), ev);
      r.rect(boxX, boxY, boxW, boxH, 4, boxBg);
      r.rectOutline(boxX, boxY, boxW, boxH, 4,
            ColorUtil.replAlpha(-1, (int) (13 * alpha)), 0.25f);

      Animation2 headerHover = headerHoverAnim(mbs);
      if (CompactGuiScreen.remoteRender) {
         headerHover.set(0.0);
      } else {
         headerHover.update();
         headerHover.run(isHovered(mouseX, mouseY, boxX, boxY, boxW, headH)
               ? 1.0 : 0.0, 0.2, Easings.CUBIC_OUT);
      }
      int headerGrey = ColorUtil.replAlpha(-1, (int) (150 * alpha));
      int headerWhite = ColorUtil.replAlpha(-1, (int) (255 * alpha));
      int valCol = ColorUtil.overCol(headerGrey, headerWhite, headerHover.get());
      String arrowIcon = "l";
      float arrowSize = 15f;
      float arrowRight = boxX + boxW - 4f;
      float arrowBaselineY = boxY + headH / 2f + 3.25f;
      float arrowW = r.measureText(FontRegistry.MON, arrowIcon, arrowSize).width;
      float arrowCenterX = arrowRight - arrowW / 2f;
      float arrowCenterY = boxY + headH / 2f;

      float valueRight = arrowRight - arrowW - 3f;
      float valueLeft = boxX + BOX_HPAD;
      String multiValueKey = "client_multi_box_value_" + System.identityHashCode(mbs);
      if (containsLetters(displayValue)) {
         CompactGuiRenderSetting.renderAnimatedScrollingText(r, FontRegistry.SU_MEDIUM,
               multiValueKey, displayValue, valueLeft, boxY + headH / 2f + 3f,
               VALUE_FONT, valCol, valueLeft, Math.max(1f, valueRight - valueLeft),
               VALUE_FONT + 4f);
      } else {
         CompactGuiRenderSetting.resetAnimatedScrollingText(multiValueKey);
         CompactGuiRenderSetting.renderScrollingText(r, FontRegistry.SU_MEDIUM,
               multiValueKey, displayValue, valueLeft, boxY + headH / 2f + 3f,
               VALUE_FONT, valCol, valueLeft, Math.max(1f, valueRight - valueLeft),
               VALUE_FONT + 4f);
      }

      r.pushRotationAround(90f + 90f * ev, arrowCenterX, arrowCenterY + 0.5f);
      r.textRight(FontRegistry.MON, arrowRight, arrowBaselineY, arrowSize, arrowIcon, valCol);
      r.popRotation();

      if (ev > 0.001f) {
         float listAlpha = alpha * ev;
         float oy = boxY + headH + OPT_TOP_GAP;
         r.rect(boxX, oy - OPT_TOP_GAP / 2f, boxW, 0.5f,
               ColorUtil.replAlpha(-1, (int) (4 * listAlpha)));
         int rows = optionRowCount(mbs.settings.size(), cols);
         float innerX = boxX + 2f;
         float innerW = boxW - 4f;
         float colW = (innerW - Math.max(0, cols - 1) * OPT_COL_GAP) / cols;
         float visibleListHeight = (OPT_TOP_GAP + optionsH + OPT_BOTTOM_GAP) * ev;
         r.pushClipRect(boxX + 1f, boxY + headH, boxW - 2f,
               Math.max(0.01f, visibleListHeight));
         for (int col = 0; col < cols; col++) {
            float ox = innerX + col * (colW + OPT_COL_GAP);
            for (int row = 0; row < rows; row++) {
               int index = optionIndex(row, col, rows);
               if (index >= mbs.settings.size()) continue;
               BooleanSetting bs = mbs.settings.get(index);
               boolean on = bs.get();
               float rowY = oy + row * (OPT_H + OPT_GAP);

               String hk = System.identityHashCode(mbs) + "_b_" + index;
               Animation2 hov = optHoverAnim(hk);
               if (!CompactGuiScreen.remoteRender) hov.update();
               boolean isHov = mbs.opened && isHovered(mouseX, mouseY, ox, rowY, colW, OPT_H);
               if (CompactGuiScreen.remoteRender) hov.set(0.0);
               else hov.run(isHov ? 1.0 : 0.0, 0.2, Easings.QUAD_OUT);
               float hv = CompactGuiScreen.remoteRender ? 0.0f : hov.get();

               Animation2 enAnim = optHoverAnim(hk + "_en");
               if (CompactGuiScreen.remoteRender) enAnim.set(on ? 1.0 : 0.0);
               else {
                  enAnim.update();
                  enAnim.run(on ? 1.0 : 0.0, 0.2, Easings.CUBIC_OUT);
               }
               float env = CompactGuiScreen.remoteRender ? (on ? 1.0f : 0.0f) : enAnim.get();

               int offCol = ColorUtil.overCol(
                      ColorUtil.replAlpha(-1, (int) (75 * listAlpha)),
                      ColorUtil.replAlpha(-1, (int) (255 * listAlpha)), hv);
               int optCol = ColorUtil.overCol(offCol, ColorUtil.replAlpha(accent, (int) (255 * listAlpha)), env);
               int optCol2 = ColorUtil.overCol(offCol, ColorUtil.replAlpha(accent, (int) (195 * listAlpha)), env);

               r.pushClipRect(ox + 4, rowY, colW, OPT_H);
               r.rect(ox + BOX_HPAD - 1 + hv * 4 - 4, rowY + OPT_H / 2f - 2,
                     1.5f * hv, 5.5f, 1, ColorUtil.theme((int) (255 * alpha)));

               r.text(FontRegistry.SU_MEDIUM, ox + BOX_HPAD - 1 + hv * 5,
                     rowY + OPT_H / 2f + 3f, OPT_FONT, Lang.tr(bs.name),
                     new int[] {optCol, optCol2});
               r.popClipRect();
            }
         }
         r.popClipRect();
      }

      float extra = OPT_TOP_GAP + optionsH + OPT_BOTTOM_GAP;
      return DROPDOWN_BASE_H + extra * ev + DROPDOWN_LAYOUT_BOTTOM_PAD;
   }

   private static String formatSlider(SliderSetting ss) {
      if (ss.editing && GuiScreen.editingSliderSetting == ss) {
         boolean blink = System.currentTimeMillis() / 500L % 2L == 0L;
         return ss.editBuffer + (blink ? "_" : "");
      }
      if (ss.percent) return String.format("%.0f%%", ss.current);
      if (ss.increment >= 1.0) return String.valueOf((int) Math.round(ss.current));
      int decimals = Math.max(1, (int) Math.ceil(-Math.log10(ss.increment)));
      return String.format("%." + decimals + "f", ss.current);
   }

   private static float compactSliderWidth(float width) {
      return Math.min(SLIDER_W, Math.max(44f, width * 0.48f));
   }

   private static float renderSlider(Renderer2D r, SliderSetting ss, float x, float y,
                                     float w, float alpha) {
      float sw = compactSliderWidth(w);
      float sx = x + w - sw - PAD;
      float sy = y + ROW_H / 2f - SLIDER_H / 2f;

      Animation2 sliderAnimation = GuiScreen.getSliderAnimation(ss);
      float targetProgress = (float) ((ss.current - ss.minimum) / (ss.maximum - ss.minimum));
      if (CompactGuiScreen.remoteRender) sliderAnimation.set(targetProgress);
      else {
         sliderAnimation.update();
         sliderAnimation.run(targetProgress, 0.4, Easings.BACK_OUT, true);
      }
      float progress = CompactGuiScreen.remoteRender
            ? Math.max(0f, Math.min(1f, targetProgress))
            : Math.max(0f, Math.min(1f, (float) sliderAnimation.getValue()));
      float progressWidth = sw * progress;

      boolean dragging = GuiScreen.activeSliderSetting == ss;
      Animation2 holdAnimation = GuiScreen.getSliderHoldAnimation(ss);
      holdAnimation.update();
      holdAnimation.run(dragging ? 1.0 : 0.0, 0.14, Easings.CUBIC_OUT, true);
      float hold = Math.max(0f, Math.min(1f, holdAnimation.get()));

      r.rect(sx, sy, sw, SLIDER_H, SLIDER_H * 0.5f,
            ColorUtil.replAlpha(-1, (int) (15 * alpha)));
      r.gradient(sx + 0.5f, sy + 0.3f, Math.max(0f, progressWidth - 1f),
            SLIDER_H - 0.6f, SLIDER_H * 0.5f,
            ColorUtil.theme((int) (255 * alpha)), ColorUtil.theme((int) (45 * alpha)),
            ColorUtil.theme((int) (45 * alpha)), ColorUtil.theme((int) (255 * alpha)));

      float headW = 9f + 2f * hold;
      float headH = 8f + hold;
      float headY = sy - 2f - 0.5f * hold;
      float headX = sx + Math.max(0f,
            Math.min(sw - headW, progressWidth - headW * 0.5f) - 2f);
      r.rect(headX, headY, headW + 4f, headH,
            SLIDER_H * 0.85f + hold,
            ColorUtil.replAlpha(-1, (int) (255 * alpha)));

      String value = formatSlider(ss);
      float valueW = r.measureText(FontRegistry.SF_BOLD, value, LF).width;
      float valueRight = sx - SLIDER_VALUE_GAP;
      float titleX = x + PAD;
      float titleW = Math.max(0f, valueRight - valueW - 5f - titleX);
      CompactGuiRenderSetting.renderScrollingText(r, FontRegistry.SF_MEDIUM,
            "client_slider_" + System.identityHashCode(ss), Lang.tr(ss.name),
            titleX, y + ROW_H / 2f + 3, NAME_FONT ,
            ColorUtil.replAlpha(-1, alpha), titleX, titleW, NAME_FONT + 4f);

      int valueColor = ColorUtil.theme((int) (255 * alpha));
      if (ss.editing && GuiScreen.editingSliderSetting == ss) {
         r.text(FontRegistry.SF_BOLD, valueRight - valueW,
               y + ROW_H / 2f + 3.25f, LF, value, valueColor);
      } else {
         vesence.utils.render.text.AnimatedText.draw(r, FontRegistry.SF_BOLD,
               "client_slider_value_" + System.identityHashCode(ss), value,
               valueRight, y + ROW_H / 2f + 3.25f, LF, valueColor,
               vesence.utils.render.text.AnimatedText.ALIGN_RIGHT);
      }
      return ROW_H;
   }

   public static boolean handleClick(Renderer2D r, Setting<?> setting, float x, float y, float w,
                                     int mouseX, int mouseY, int button) {
      if ((boolean) setting.hidden.get()) return false;

      if (setting instanceof ModeSetting ms) {
         String value = ms.get();
         java.util.List<String> options = modeOptions(ms);
         float optionColW = expandedBoxW(r, value, options);
         float boxW = dropdownBoxWidth(w);
         int cols = modeOptionColumns(ms, options.size(), optionColW, boxW);
         boolean opened = ms.opened;
         float headH = DROPDOWN_HEAD_H;
         float boxX = x + PAD;
         float boxY = y + DROPDOWN_TITLE_H + DROPDOWN_GAP;

         if (isHovered(mouseX, mouseY, boxX, boxY, boxW, headH)) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
               ms.toggleFavorite(ms.currentMode);
               saveConfig();
            } else if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
               ms.opened = !ms.opened;
            }
            return true;
         }
         if (opened) {
            float oy = boxY + headH + OPT_TOP_GAP;
            int rows = optionRowCount(options.size(), cols);
            float innerX = boxX + 2f;
            float innerW = boxW - 4f;
            float colW = (innerW - Math.max(0, cols - 1) * OPT_COL_GAP) / cols;
            for (int col = 0; col < cols; col++) {
               float ox = innerX + col * (colW + OPT_COL_GAP);
               for (int row = 0; row < rows; row++) {
                  int index = optionIndex(row, col, rows);
                  if (index >= options.size()) continue;
                  String clickedMode = options.get(index);
                  float targetLocalX = ox - boxX;
                  float targetLocalY = row * (OPT_H + OPT_GAP);
                  float[] optionPosition = ModeSettingAnimationState.position(
                        MODE_ANIMATION_SURFACE, ms, clickedMode,
                        targetLocalX, targetLocalY, false);
                  float optionX = boxX + optionPosition[0];
                  float optionY = oy + optionPosition[1];
                  if (isHovered(mouseX, mouseY, optionX, optionY, colW, OPT_H)) {
                      if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                         ms.toggleFavorite(clickedMode);
                      } else if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                         ms.currentMode = clickedMode;
                         ms.index = ms.modes.indexOf(ms.currentMode);
                         ms.opened = false;
                        if (vesence.module.impl.visuals.Ambience.isSkyModeSetting(ms)) {
                           vesence.module.impl.visuals.Ambience.previewSkyMode(null);
                        }
                     } else {
                        return true;
                     }
                     saveConfig();
                     return true;
                  }
               }
            }

         }
         return true;
      }

      if (setting instanceof MultiBooleanSetting mbs) {
         int enabledCount = 0;
         for (BooleanSetting bs : mbs.settings) if (bs.get()) enabledCount++;
         String value = enabledCount + "/" + mbs.settings.size();
         float optionColW = multiExpandedBoxW(r, mbs, value);
         float boxW = dropdownBoxWidth(w);
         int cols = fitOptionColumns(mbs.settings.size(), optionColW, boxW);
         boolean opened = mbs.opened;
         float headH = DROPDOWN_HEAD_H;
         float boxX = x + PAD;
         float boxY = y + DROPDOWN_TITLE_H + DROPDOWN_GAP;

         if (isHovered(mouseX, mouseY, boxX, boxY, boxW, headH)) {
            mbs.opened = !mbs.opened;
            return true;
         }
         if (opened) {
            float oy = boxY + headH + OPT_TOP_GAP;
            int rows = optionRowCount(mbs.settings.size(), cols);
            float innerX = boxX + 2f;
            float innerW = boxW - 4f;
            float colW = (innerW - Math.max(0, cols - 1) * OPT_COL_GAP) / cols;
            for (int col = 0; col < cols; col++) {
               float ox = innerX + col * (colW + OPT_COL_GAP);
               for (int row = 0; row < rows; row++) {
                  int index = optionIndex(row, col, rows);
                  if (index >= mbs.settings.size()) continue;
                  float rowY = oy + row * (OPT_H + OPT_GAP);
                  if (isHovered(mouseX, mouseY, ox, rowY, colW, OPT_H)) {
                     BooleanSetting bs = mbs.settings.get(index);
                     mbs.toggle(bs);
                     saveConfig();
                     return true;
                  }
               }
            }
         }
         return true;
      }

      if (setting instanceof SliderSetting ss) {
         float sw = compactSliderWidth(w);
         float trackX = x + w - sw - PAD;
         float trackY = y + ROW_H / 2f - SLIDER_H / 2f;
         String value = formatSlider(ss);
         float valueW = r.measureText(FontRegistry.SF_BOLD, value, LF).width;
         float valueRight = trackX - SLIDER_VALUE_GAP;

         if (isHovered(mouseX, mouseY, valueRight - valueW - 3f,
               y, valueW + 6f, ROW_H)) {
            if (button == 1) {
               ss.current = ss.getDefault();
               saveConfig();
               return true;
            }
            if (button == 0) {
               CompactGuiMouseClickedSetting.beginSliderEdit(ss);
               return true;
            }
         }

         if (button == 0 && isHovered(mouseX, mouseY,
               trackX - 3f, trackY - 4f, sw + 6f, SLIDER_H + 8f)) {
            if (ss.editing) CompactGuiMouseClickedSetting.commitSliderEdit(ss);
            CompactGuiScreen.freezeScale();
            GuiScreen.activeSliderSetting = ss;
            GuiScreen.sliderX = trackX;
            GuiScreen.sliderY = trackY;
            GuiScreen.sliderWidth = sw;
            float progress = Math.max(0f, Math.min(1f, (mouseX - trackX) / sw));
            double raw = ss.minimum + (ss.maximum - ss.minimum) * progress;
            ss.current = Math.round((raw - ss.minimum) / ss.increment) * ss.increment + ss.minimum;
            ss.current = Math.max(ss.minimum, Math.min(ss.maximum, ss.current));
            saveConfig();
            return true;
         }
         return true;
      }

      return vesence.ui.clickgui.compact.setting.CompactGuiMouseClickedSetting
            .handleSettingClick(r, setting, x, y, w, mouseX, mouseY, button);
   }

   public static float dropdownHeight(Renderer2D renderer, Setting<?> setting) {
      return dropdownHeight(renderer, setting, 135f);
   }

   public static float dropdownHeight(Renderer2D renderer, Setting<?> setting, float width) {
      if (setting instanceof ModeSetting ms) {
         int optCount = modeOptions(ms).size();
         String value = ms.get();
         float optionColW = expandedBoxW(renderer, value, modeOptions(ms));
         int cols = modeOptionColumns(ms, optCount, optionColW, dropdownBoxWidth(width));
         float extra = OPT_TOP_GAP + optionGridHeight(optCount, cols) + OPT_BOTTOM_GAP;
         return DROPDOWN_BASE_H + extra * dropdownProgress(ms, ms.opened)
               + DROPDOWN_LAYOUT_BOTTOM_PAD;
      }
      if (setting instanceof MultiBooleanSetting mbs) {
         int enabledCount = 0;
         for (BooleanSetting bs : mbs.settings) if (bs.get()) enabledCount++;
         String value = enabledCount + "/" + mbs.settings.size();
         float optionColW = multiExpandedBoxW(renderer, mbs, value);
         int cols = fitOptionColumns(mbs.settings.size(), optionColW, dropdownBoxWidth(width));
         float extra = OPT_TOP_GAP + optionGridHeight(mbs.settings.size(), cols) + OPT_BOTTOM_GAP;
         return DROPDOWN_BASE_H + extra * dropdownProgress(mbs, mbs.opened)
               + DROPDOWN_LAYOUT_BOTTOM_PAD;
      }
      return 0;
   }

   public static float renderDropdown(Renderer2D renderer, Setting<?> setting,
                                      float x, float y, float width,
                                      int mouseX, int mouseY, float alpha) {
      if (setting instanceof ModeSetting ms) {
         return renderMode(renderer, ms, x, y, width, mouseX, mouseY, alpha);
      }
      if (setting instanceof MultiBooleanSetting mbs) {
         return renderMulti(renderer, mbs, x, y, width, mouseX, mouseY, alpha);
      }
      return 0;
   }

   public static boolean handleDropdownClick(Renderer2D renderer, Setting<?> setting,
                                             float x, float y, float width,
                                             int mouseX, int mouseY, int button) {
      if (setting instanceof ModeSetting || setting instanceof MultiBooleanSetting) {
         return handleClick(renderer, setting, x, y, width, mouseX, mouseY, button);
      }
      return false;
   }

   private static void saveConfig() {
      if (vesence.Vesence.get != null && vesence.Vesence.get.configManager != null) {
         vesence.Vesence.get.configManager.autoSave();
      }
   }

   public static void scrollSlider(SliderSetting ss, double dir) {
      double step = ss.increment * (dir > 0 ? 1 : -1);
      double v = ss.current + step;
      v = Math.round((v - ss.minimum) / ss.increment) * ss.increment + ss.minimum;
      v = Math.max(ss.minimum, Math.min(ss.maximum, v));
      if (v != ss.current) {
         ss.current = v;
         vesence.utils.render.utils.SoundUtil.playUi("slider", 0.12F, 45L);
         saveConfig();
      }
   }

   public static boolean handleScroll(Renderer2D r, Setting<?> setting, float x, float y, float w,
                                      int mouseX, int mouseY, double amount) {
      if ((boolean) setting.hidden.get()) return false;
      if (!(setting instanceof SliderSetting ss)) return false;
      if (isHovered(mouseX, mouseY, x, y, w, ROW_H)) {
         scrollSlider(ss, amount);
         return true;
      }
      return false;
   }
}
