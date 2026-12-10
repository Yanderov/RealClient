package vesence.ui.clickgui.component.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import vesence.Vesence;
import vesence.module.api.Category;
import vesence.module.api.Module;
import vesence.renderengine.render.Renderer2D;
import vesence.ui.clickgui.GuiScreen;
import vesence.ui.clickgui.compact.CompactViewSwitcher;
import vesence.ui.clickgui.compact.CompactGuiRender;
import vesence.ui.clickgui.compact.CompactGuiScreen;
import vesence.ui.clickgui.setup.AppearanceSetupOverlay;
import vesence.utils.render.math.ScaleHelper;

@Environment(EnvType.CLIENT)
public class GuiRender extends GuiScreen {
   public static void render(Renderer2D renderer2D, DrawContext p_281549_, int p_281550_, int p_282878_, float p_282465_) {
      MinecraftClient client = MinecraftClient.getInstance();
      if (client != null && client.getWindow() != null) {
         int viewportWidth = client.getWindow().getFramebufferWidth();
         int viewportHeight = client.getWindow().getFramebufferHeight();
         if (viewportWidth > 0 && viewportHeight > 0) {
            float actualScale = ScaleHelper.getScale();
            int mouseX = (int)(p_281550_ / actualScale);
            int mouseY = (int)(p_282878_ / actualScale);

            CompactGuiScreen.x = client.getWindow().getScaledWidth() / 2f
                    - CompactGuiScreen.GUI_W / 2f;
            CompactGuiScreen.y = client.getWindow().getScaledHeight() / 2f
                    - CompactGuiScreen.GUI_H / 2f;
            CompactGuiScreen.currentMouseX = (int) CompactGuiScreen.toGuiX(mouseX, mouseY);
            CompactGuiScreen.currentMouseY = (int) CompactGuiScreen.toGuiY(mouseY);
            GuiScreen.currentMouseX = mouseX;
            GuiScreen.currentMouseY = mouseY;

            GuiScreen.alphaPC.update();
            GuiScreen.settingPC.update();
            GuiScreen.alphaPC2.update();
            GuiScreen.alphaPC3.update();
            if (GuiScreen.categories != null) {
               for (Category cat : GuiScreen.categories) {
                  GuiScreen.getPanelScaleAnimation(cat).update();
                  for (Module module : Vesence.get.manager.getTypeView(cat)) {
                     GuiScreen.getModuleSettingsAnimation(module).update();
                     GuiScreen.getModuleSettingsAlphaAnimation(module).update();
                     GuiScreen.getModuleBindAnimation(module).update();
                  }
               }
            }

            GuiScreen.alpha.run(1.0);
            float mainAlpha = (float)GuiScreen.alphaPC.getValue();
            if (mainAlpha > 0.001F) {
               float scale = (float)client.getWindow().getFramebufferWidth() / client.getWindow().getScaledWidth();
               boolean setupActive = AppearanceSetupOverlay.isActive();
               renderer2D.pushScale(scale);
               try {
                  float guiAlpha = mainAlpha * (float)categoryAnimation.getOutput();
                  if (setupActive) {
                     AppearanceSetupOverlay.render(renderer2D, mouseX, mouseY, guiAlpha);
                  } else {
                     if (CompactGuiScreen.isAppleWindowAnimationActive()) {
                        ClickGuiWarpLayer.render(
                                renderer2D,
                                CompactGuiScreen.x,
                                CompactGuiScreen.y,
                                CompactGuiScreen.GUI_W,
                                CompactGuiScreen.APPLE_WARP_HEIGHT,
                                CompactGuiScreen.getWindowWarpTopScale(),
                                CompactGuiScreen.getWindowWarpBottomScale(),
                                CompactGuiScreen.getWindowWarpVerticalScale(),
                                CompactGuiScreen.getWindowWarpOffsetY(),
                                () -> CompactGuiRender.render(
                                        renderer2D, mouseX, mouseY, guiAlpha));
                     } else {
                        CompactGuiRender.render(renderer2D, mouseX, mouseY, guiAlpha);
                     }
                  }
               } finally {
                  renderer2D.popTransform();
               }

               if (vesence.module.impl.misc.ClickGui.motionBlurGui.get()
                       && !setupActive
                       && !CompactGuiScreen.isAppleWindowAnimationActive()) {
                  float userScale = (float) Math.max(0.0001, CompactGuiScreen.guiScale);
                  float combinedScaleX = userScale
                          * CompactGuiScreen.getWindowWarpTopScale();
                  float combinedScaleY = userScale
                          * CompactGuiScreen.getWindowWarpVerticalScale();
                  float guiCenterX = CompactGuiScreen.x + CompactGuiScreen.GUI_W * 0.5f;
                  float warpedHeight = CompactGuiScreen.APPLE_WARP_HEIGHT * combinedScaleY;
                  float warpedBottom = CompactGuiScreen.y + CompactGuiScreen.APPLE_WARP_HEIGHT
                          + CompactGuiScreen.getWindowWarpOffsetY();
                  float guiX = guiCenterX - CompactGuiScreen.GUI_W * combinedScaleX * 0.5f;
                  float guiY = warpedBottom - warpedHeight;
                  GuiMotionBlur.apply(
                          renderer2D,
                          guiX * scale,
                          guiY * scale,
                          CompactGuiScreen.GUI_W * combinedScaleX * scale,
                          warpedHeight * scale,
                          vesence.module.impl.misc.ClickGui.motionBlurStrength.get().floatValue()
                                  * CompactGuiScreen.getWindowEffectAlpha(),
                          vesence.module.impl.misc.ClickGui.motionBlurTrail.get().floatValue(),
                          vesence.module.impl.misc.ClickGui.motionBlurSoftness.get().floatValue()
                  );
               } else {
                  GuiMotionBlur.resetHistory();
               }

               if (vesence.module.impl.misc.ClickGui.waterRippleGui.get()) {
                  ClickRippleEffect.render(renderer2D, scale);
               } else {
                  ClickRippleEffect.clear();
               }
            }
         }
      }
   }

   private static void renderAppleSwitcherBlur(
           Renderer2D renderer, float blurAlpha) {
      float[] bounds = CompactViewSwitcher.switcherBounds();
      float userScale = (float) Math.max(0.0001, CompactGuiScreen.guiScale);
      float guiCenterX = CompactGuiScreen.x + CompactGuiScreen.GUI_W * 0.5f;
      float guiCenterY = CompactGuiScreen.y + CompactGuiScreen.GUI_H * 0.5f;

      float sourceX = guiCenterX + (bounds[0] - guiCenterX) * userScale;
      float sourceY = guiCenterY + (bounds[1] - guiCenterY) * userScale;
      float sourceW = bounds[2] * userScale;
      float sourceH = bounds[3] * userScale;
      float sourceCenterY = sourceY + sourceH * 0.5f;

      float widthScale = CompactGuiScreen.getWindowWarpWidthScale(sourceCenterY);
      float verticalScale = CompactGuiScreen.getWindowWarpVerticalScale();
      float warpedCenterX = CompactGuiScreen.applyWindowWarpX(
              sourceX + sourceW * 0.5f, sourceCenterY);
      float warpedY = CompactGuiScreen.applyWindowWarpY(sourceY);
      float warpedW = sourceW * widthScale;
      float warpedH = sourceH * verticalScale;
      float cornerScale = Math.min(widthScale, verticalScale) * userScale;
      float corner = Math.min(
              CompactGuiScreen.getAnimatedCorner(
                      vesence.module.impl.misc.ClickGui.getGuiCorner()) * cornerScale,
              warpedH * 0.5f);

      if (vesence.module.impl.misc.ClickGui.isGuiSquircle()) {
         renderer.blurSquircle(
                 warpedCenterX - warpedW * 0.5f,
                 warpedY,
                 warpedW,
                 warpedH,
                 vesence.module.impl.misc.ClickGui.blurStrengthGui.get().floatValue(),
                 vesence.module.impl.misc.ClickGui.getGuiSquirt(),
                 vesence.utils.render.BorderRadius.all(corner),
                 blurAlpha);
      } else {
         renderer.blur(
                 warpedCenterX - warpedW * 0.5f,
                 warpedY,
                 warpedW,
                 warpedH,
                 vesence.module.impl.misc.ClickGui.blurStrengthGui.get().floatValue(),
                 corner + 1f,
                 blurAlpha);
      }
   }
}
