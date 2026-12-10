package vesence.ui.clickgui.component.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.renderengine.render.Renderer2D;
import vesence.ui.clickgui.GuiScreen;
import vesence.ui.clickgui.component.setting.ModeSettingAnimationState;
import vesence.ui.clickgui.folet.FoletSwordPreview;
import vesence.utils.render.ColorUtil;
import vesence.utils.render.math.animation.anim.util.Animation2;
import vesence.utils.render.math.animation.anim.util.Easings;
import vesence.utils.render.text.FontRegistry;

import java.util.HashMap;
import java.util.List;

@Environment(EnvType.CLIENT)
public class GuiRenderModePopup {
   private static final float POPUP_PADDING = 4;
   private static final float ITEM_H = 16;
   private static final float ITEM_GAP = 1;
   private static final float FONT_SIZE = 12;
   private static final String MODE_ANIMATION_SURFACE = "mode_popup";
   private static final HashMap<String, Animation2> popupHoverAnims = new HashMap<>();

   public static void renderModePopup(Renderer2D renderer2D, int mouseX, int mouseY, float mainAlpha) {
      ModeSetting modeSetting = GuiScreen.activeModeSetting;
      if (modeSetting == null) return;
      List<String> displayModes = modeSetting.getDisplayModes(true);

      vesence.module.impl.visuals.FoletSword foletSword = null;
      if (vesence.Vesence.get != null && vesence.Vesence.get.manager != null) {
         foletSword = vesence.Vesence.get.manager.get(vesence.module.impl.visuals.FoletSword.class);
      }
      boolean foletWeaponSetting = foletSword != null && foletSword.isSkinSetting(modeSetting);
      var optionFont = foletWeaponSetting ? FontRegistry.SF_SEMI : FontRegistry.SF_MEDIUM;

      modeSetting.openAnimation.update();
      modeSetting.openAnimation.run(modeSetting.opened ? 1.0 : 0.0, 0.25, Easings.CUBIC_OUT, true);
      float popAnim = (float) modeSetting.openAnimation.get();
      if (popAnim < 0.01f) return;

      float longestW = 0;
      for (String m : displayModes) {
         float mw = renderer2D.measureText(optionFont, m, FONT_SIZE).width;
         if (mw > longestW) longestW = mw;
      }

      int itemCount = displayModes.size();
      float popupW = longestW + 22;
      float popupH = POPUP_PADDING * 2 + itemCount * (ITEM_H + ITEM_GAP) - ITEM_GAP;

      popupW *= popAnim;
      popupH *= popAnim;

      float popupX = GuiScreen.modePopupX;
      float popupY = GuiScreen.modePopupY;

      popupX -= (popupW * (1 - popAnim)) / 2;
      popupY -= (popupH * (1 - popAnim)) / 2;

      renderer2D.pushAlpha(mainAlpha * popAnim);

      int bgCol = ColorUtil.replAlpha(-1, (int)(14 * 255));
      int borderCol = ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), (int)(25 * 255));
      renderer2D.rect(popupX, popupY, Math.max(1, popupW), Math.max(1, popupH), 5, bgCol);
      renderer2D.rectOutline(popupX, popupY, Math.max(1, popupW), Math.max(1, popupH), 5, borderCol, 1);

      renderer2D.pushClipRect(popupX, popupY, Math.max(1, popupW), Math.max(1, popupH));
      String hoveredSkyMode = null;
      String hoveredSwingMode = null;
      vesence.module.impl.visuals.CustomHand customHand =
            vesence.module.impl.visuals.CustomHand.INSTANCE;
      boolean customHandSwingSetting = customHand != null && customHand.isSwingTypeSetting(modeSetting);
      for (int mi = 0; mi < itemCount; mi++) {
         String mode = displayModes.get(mi);
         boolean isSelected = mode.equals(modeSetting.currentMode);
         float targetItemY = popupY + POPUP_PADDING + mi * (ITEM_H + ITEM_GAP);
         float[] itemPosition = ModeSettingAnimationState.position(
               MODE_ANIMATION_SURFACE, modeSetting, mode, popupX + 2, targetItemY, true);
         float itemX = itemPosition[0];
         float itemY = itemPosition[1];
         float favorite = ModeSettingAnimationState.favorite(
               MODE_ANIMATION_SURFACE, modeSetting, mode, true);

         float itemT = Math.min(1.0f, Math.max(0, (popAnim - mi * 0.06f) / 0.4f));
         float itemEase = itemT * itemT * (3 - 2 * itemT);
         if (itemEase < 0.01f) continue;

         boolean hovered = GuiRenderMain.isHovered(mouseX, mouseY, itemX, itemY, popupW - 4, ITEM_H);
         if (vesence.module.impl.visuals.Ambience.isSkyModeSetting(modeSetting) && hovered) {
            hoveredSkyMode = mode;
         }
         if (customHandSwingSetting && hovered) {
            hoveredSwingMode = mode;
         }

         String hoverKey = "pmh_" + System.identityHashCode(modeSetting) + "_" + mode;
         Animation2 hoverAnim = popupHoverAnims.computeIfAbsent(hoverKey, k -> new Animation2());
         hoverAnim.update();
         hoverAnim.run(hovered ? 1.0 : 0.0, 0.15, Easings.CUBIC_OUT, true);
         float hoverT = (float) hoverAnim.get();

         if (hoverT > 0.01f) {
            int hBg = ColorUtil.replAlpha(-1, (int)(12 * hoverT * 255));
            renderer2D.rect(itemX, itemY, popupW - 4, ITEM_H, 3, hBg);
         }

         float indicator = Math.max(isSelected ? 1.0f : 0.0f, favorite);
         if (indicator > 0.01f) {
            int indicatorColor = ColorUtil.overCol(
                  ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), (int) (itemEase * 200)),
                  ColorUtil.getColor(255, 205, 64, (int) (235 * itemEase)), favorite);
            renderer2D.rect(itemX, itemY + 2, 2 * indicator, ITEM_H - 4, 1, indicatorColor);
         }

         int normalTextColor;
         if (isSelected) {
            normalTextColor = ColorUtil.replAlpha(
                  Renderer2D.ColorUtil.getClientColor(), (int) (itemEase * 255));
         } else {
            int a = (int) (itemEase * (120 + (200 - 120) * hoverT));
            normalTextColor = ColorUtil.replAlpha(-1, a);
         }
         int textCol = ColorUtil.overCol(normalTextColor,
               ColorUtil.getColor(255, 205, 64, (int) (255 * itemEase)), favorite);

         float tx = itemX + (isSelected ? 7 : 5);
         float renderedFontSize = FONT_SIZE - 0.5f;
         if (foletWeaponSetting && vesence.module.impl.visuals.FoletSword.isKnownSkin(mode) && hovered) {
            FoletSwordPreview.requestFromScreen(
                  mode, itemX, itemY, popupW - 4, ITEM_H, 20
            );
         }
         renderer2D.text(optionFont, tx, itemY + 4, renderedFontSize, mode, textCol);

         if (isSelected) {
            renderer2D.text(FontRegistry.SF_MEDIUM, popupX + popupW - 10, itemY + 4, FONT_SIZE - 0.5f, "✓",
                  ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), (int)(itemEase * 200)));
         }
      }
      renderer2D.popClipRect();
      renderer2D.popAlpha();
      if (vesence.module.impl.visuals.Ambience.isSkyModeSetting(modeSetting)) {
         vesence.module.impl.visuals.Ambience.previewSkyMode(hoveredSkyMode);
      }
      if (customHandSwingSetting) {
         customHand.previewSwingType(hoveredSwingMode);
      }
   }

   public static boolean isHovered(int mouseX, int mouseY) {
      ModeSetting modeSetting = GuiScreen.activeModeSetting;
      if (modeSetting == null) return false;
      List<String> displayModes = modeSetting.getDisplayModes(true);
      float popAnim = (float) modeSetting.openAnimation.get();
      if (popAnim < 0.01f) return false;

      float longestW = 0;
      for (String m : displayModes) {
         float mw = 0;
         try {
            mw = net.minecraft.client.MinecraftClient.getInstance().textRenderer.getWidth(m);
         } catch (Exception e) {
            mw = m.length() * 7;
         }
         if (mw > longestW) longestW = mw;
      }
      longestW = Math.max(longestW, 30);

      float popupW = (longestW + 22) * popAnim;
      float popupH = (POPUP_PADDING * 2 + displayModes.size() * (ITEM_H + ITEM_GAP) - ITEM_GAP) * popAnim;

      float popupX = GuiScreen.modePopupX;
      float popupY = GuiScreen.modePopupY;
      popupX -= (popupW * (1 - popAnim)) / 2;
      popupY -= (popupH * (1 - popAnim)) / 2;

      return GuiRenderMain.isHovered(mouseX, mouseY, popupX, popupY, popupW, popupH);
   }

   public static int getHoveredIndex(int mouseX, int mouseY) {
      String mode = getHoveredMode(mouseX, mouseY);
      ModeSetting modeSetting = GuiScreen.activeModeSetting;
      return mode == null || modeSetting == null ? -1 : modeSetting.modes.indexOf(mode);
   }

   public static String getHoveredMode(int mouseX, int mouseY) {
      if (!isHovered(mouseX, mouseY)) return null;
      ModeSetting modeSetting = GuiScreen.activeModeSetting;
      if (modeSetting == null) return null;
      List<String> displayModes = modeSetting.getDisplayModes(true);
      float popAnim = (float) modeSetting.openAnimation.get();
      if (popAnim < 0.01f) return null;

      float popupY = GuiScreen.modePopupY;
      float popupH = (POPUP_PADDING * 2 + displayModes.size() * (ITEM_H + ITEM_GAP) - ITEM_GAP) * popAnim;
      popupY -= (popupH * (1 - popAnim)) / 2;

      for (int index = 0; index < displayModes.size(); index++) {
         String mode = displayModes.get(index);
         float targetItemY = popupY + POPUP_PADDING + index * (ITEM_H + ITEM_GAP);
         float[] itemPosition = ModeSettingAnimationState.position(
               MODE_ANIMATION_SURFACE, modeSetting, mode,
               GuiScreen.modePopupX + 2, targetItemY, false);
         if (mouseY >= itemPosition[1] && mouseY <= itemPosition[1] + ITEM_H) {
            return mode;
         }
      }
      return null;
   }
}
