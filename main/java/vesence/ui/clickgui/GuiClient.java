package vesence.ui.clickgui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.text.Text;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.glfw.GLFW;
import vesence.event.EventInit;
import vesence.event.EventManager;
import vesence.event.render.RenderEvent;
import vesence.module.api.Category;
import vesence.ui.clickgui.component.main.GuiCharTyped;
import vesence.ui.clickgui.component.main.GuiInit;
import vesence.ui.clickgui.component.main.GuiKeyPressed;
import vesence.ui.clickgui.component.main.GuiMouseDragged;
import vesence.ui.clickgui.component.main.GuiMouseReleased;
import vesence.ui.clickgui.component.main.GuiMouseScrolled;
import vesence.ui.clickgui.component.main.GuiShouldCloseOnEsc;
import vesence.ui.clickgui.component.mouse.GuiMouseClicked;
import vesence.ui.clickgui.component.render.ClickRippleEffect;
import vesence.ui.clickgui.component.render.GuiRender;
import vesence.ui.clickgui.component.render.GuiMotionBlur;
import vesence.utils.player.MovementManager;
import vesence.Vesence;
import vesence.renderengine.render.Renderer2D;
import vesence.ui.clickgui.compact.CompactGuiClick;
import vesence.ui.clickgui.compact.CompactGuiScreen;
import vesence.ui.clickgui.folet.FoletSwordPreview;
import vesence.ui.clickgui.setup.AppearanceSetupOverlay;
import vesence.utils.render.utils.SoundUtil;
import vesence.remote.ClickGuiPresenceService;

import java.util.EnumMap;
import java.util.Map;

@Environment(EnvType.CLIENT)
public class GuiClient extends Screen {
   public MinecraftClient mc = MinecraftClient.getInstance();
   private final Screen parentScreen;
   private static volatile boolean eventsRegistered = false;
   private static volatile boolean animatedCloseRequested = false;
   private boolean openSoundPlayed;
   private static volatile boolean closeSoundPlayedThisCycle;

   public GuiClient() {
      this(null);
   }

   public GuiClient(Screen parentScreen) {
      super(Text.literal("Gui"));
      this.parentScreen = parentScreen;
   }

   public static void registerEventHandlers() {
      if (!eventsRegistered) {
         eventsRegistered = true;
         EventManager.register(new Object() {
            @EventInit
            public void onRender(RenderEvent event) {
               MinecraftClient client = event.client();
               boolean guiOpen = client != null && client.currentScreen instanceof GuiClient;
               boolean finishingClose = client != null && GuiScreen.exit
                       && (float) GuiScreen.alphaPC.getValue() > 0.01f;
               if (guiOpen || finishingClose) {
                  double[] mouseX = new double[1];
                  double[] mouseY = new double[1];
                  if (client.getWindow() != null) {
                     GLFW.glfwGetCursorPos(client.getWindow().getHandle(), mouseX, mouseY);
                     if (guiOpen && !GuiScreen.exit && client.mouse != null) {
                        client.mouse.unlockCursor();
                     }
                  }

                  int mouseXInt = (int)mouseX[0];
                  int mouseYInt = (int)mouseY[0];
                  DrawContext drawContext = null;
                  GuiRender.render(event.renderer(), drawContext, mouseXInt, mouseYInt, client.getRenderTickCounter().getDynamicDeltaTicks());
                  FoletSwordPreview.renderDecoration(event.renderer());
                  if (finishingClose && (float) GuiScreen.alphaPC.getValue() <= 0.01f) {
                     GuiScreen.exit = false;
                  }
               } else {
                  GuiMotionBlur.resetHistory();
                  ClickRippleEffect.clear();
               }
            }
         });
      }
   }

   public static boolean needsRenderPass(MinecraftClient client) {
      if (client == null) return false;
      return client.currentScreen instanceof GuiClient
              || client.currentScreen instanceof vesence.wui.client.ui.MenuPanel
              || GuiScreen.exit && (float) GuiScreen.alphaPC.getValue() > 0.01f;
   }

   @Override
   public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
      FoletSwordPreview.render(context, mouseX, mouseY);
   }

   @Override
   public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {

   }

   @Override
   public boolean mouseClicked(Click click, boolean bl) {
      if (click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
         vesence.remote.ClickGuiPresenceService.getInstance()
                 .notePointerPressed(click.x(), click.y());
      }
      if (AppearanceSetupOverlay.isActive()) {
         return AppearanceSetupOverlay.mouseClicked(click.x(), click.y(), click.button());
      }
      Renderer2D renderer = Vesence.getRenderer();
      if (renderer != null) {
         int scaledX = (int) click.x();
         int scaledY = (int) click.y();
         if (CompactGuiClick.mouseClicked(renderer, scaledX, scaledY, click.button())) {
            return true;
         }
      }
      return super.mouseClicked(click, bl);
   }

   @Override
   public boolean mouseReleased(Click click) {
      if (AppearanceSetupOverlay.isActive()) {
         AppearanceSetupOverlay.mouseReleased();
         return true;
      }
      boolean navigationDragFinished = vesence.ui.clickgui.compact.CompactGuiClick.mouseReleased();
      GuiMouseReleased.mouseReleased();
      vesence.ui.clickgui.compact.CompactModuleWindow.onRelease();
      if (Vesence.get != null && Vesence.get.configManager != null) {
         Vesence.get.configManager.autoSave();
      }
      if (navigationDragFinished) {
         return true;
      }
      return super.mouseReleased(click);
   }

   @Override
   public boolean mouseDragged(Click click, double pDragX, double pDragY) {
      if (AppearanceSetupOverlay.isActive()) {
         return AppearanceSetupOverlay.mouseDragged(click.x(), click.y(), click.button());
      }
      if (vesence.ui.clickgui.compact.CompactGuiClick.mouseDragged(click.x(), click.y(), click.button())) {
         return true;
      }
      if (GuiMouseDragged.mouseDragged(click.x(), click.y(), click.button(), pDragX, pDragY)) {
         return true;
      }
      return super.mouseDragged(click, pDragX, pDragY);
   }

   @Override
   public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
      if (AppearanceSetupOverlay.isActive()) {
         return AppearanceSetupOverlay.mouseScrolled(mouseX, mouseY, verticalAmount);
      }
      if (CompactGuiClick.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount)) {
         return true;
      }
      return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
   }

   @Override
   public boolean keyPressed(KeyInput input) {
      if (AppearanceSetupOverlay.isActive()) {
         return AppearanceSetupOverlay.keyPressed(input.key(), input.scancode(), input.modifiers());
      }
      if (CompactGuiClick.keyPressed(input.key(), input.scancode(), input.modifiers())) {
         return true;
      }
      if (GuiKeyPressed.keyPressed(input.key(), input.scancode(), input.modifiers())) {
         return true;
      }
      if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
         GuiShouldCloseOnEsc.shouldCloseOnEsc();
         return true;
      }
      return super.keyPressed(input);
   }

   @Override
   public boolean charTyped(CharInput input) {
      if (AppearanceSetupOverlay.isActive()) {
         return AppearanceSetupOverlay.charTyped((char) input.codepoint(), input.modifiers());
      }
      if (CompactGuiClick.charTyped((char)input.codepoint(), input.modifiers())) {
         return true;
      }
      if (GuiCharTyped.charTyped((char)input.codepoint(), input.modifiers())) {
         return true;
      }
      return super.charTyped(input);
   }

   @Override
   public boolean shouldCloseOnEsc() {
      if (AppearanceSetupOverlay.isActive()) {
         return false;
      }
      return GuiShouldCloseOnEsc.shouldCloseOnEsc();
   }

   @Override
   public void close() {
      releaseInputState();
      this.saveGuiState();
      if (this.parentScreen != null && this.mc != null && this.mc.world == null) {
         this.mc.setScreen(this.parentScreen);
      } else {
         super.close();
      }
   }

   public static void releaseInputState() {
      MovementManager.getInstance().unlockMovement("Search");
      MovementManager.getInstance().unlockMovement("StringSetting");
      GuiScreen.activeSearch = false;
      GuiScreen.searchText = "";
      GuiScreen.textSelectAll = false;
      CompactGuiScreen.searchActive = false;
      CompactGuiScreen.searchText = "";
      CompactGuiScreen.searchSelectAll = false;
      if (GuiScreen.activeHueSetting != null) {
         GuiScreen.activeHueSetting.draggingBar = -1;
         GuiScreen.activeHueSetting = null;
      }
      if (GuiScreen.activeStringSetting != null) {
         GuiScreen.activeStringSetting.active = false;
         GuiScreen.activeStringSetting = null;
      }
      if (GuiScreen.editingSliderSetting != null) {
         vesence.ui.clickgui.compact.setting.CompactGuiMouseClickedSetting.commitSliderEdit(GuiScreen.editingSliderSetting);
      }
      MovementManager.getInstance().unlockMovement("SliderEdit");
      vesence.ui.clickgui.compact.CompactGuiScreen.unfreezeScale();
   }

   public static void requestAnimatedClose() {
      animatedCloseRequested = true;
   }

   @Override
   public void removed() {
      ClickGuiPresenceService.getInstance().announceClosed();
      this.saveGuiState();
      playCloseSound();
      super.removed();
   }

   /** Plays the close sound once per open/close cycle (as early as the close starts). */
   public static void playCloseSound() {
      if (closeSoundPlayedThisCycle) return;
      closeSoundPlayedThisCycle = true;
   }

   private void saveGuiState() {
      if (Vesence.get.guiManager == null) {
         return;
      }
      CompactGuiScreen.captureCurrentProgress();
      vesence.module.api.Module persistentModule =
              CompactGuiScreen.getPersistentModule();
      Category currentCategory = persistentModule != null
              ? persistentModule.category
              : CompactGuiScreen.getPersistentCategory();
      Map<Category, Float> savedScrolls = new EnumMap<>(Category.class);
      for (Category category : Category.values()) {
         savedScrolls.put(
                 category,
                 CompactGuiScreen.getRememberedCategoryScroll(category));
      }
      String openModule = persistentModule == null ? "" : persistentModule.name;
      String view = CompactGuiScreen.getPersistentView();
      Vesence.get.guiManager.saveGuiState(
              currentCategory,
              CompactGuiScreen.getPersistentLastModuleCategory(),
              openModule,
              savedScrolls,
              view,
              CompactGuiScreen.getRememberedThemeScroll(),
              CompactGuiScreen.getRememberedClientScroll(),
              CompactGuiScreen.getPersistentSettingsScroll());
      if (Vesence.get.configManager != null) {
         Vesence.get.configManager.autoSave();
      }
   }

   @Override
   public void tick() {
      super.tick();
      ClickGuiPresenceService.getInstance().tickOpenGui();
      if (animatedCloseRequested) {
         animatedCloseRequested = false;
         releaseInputState();
         this.saveGuiState();
         MinecraftClient client = MinecraftClient.getInstance();
         if (client != null) {
            boolean returnToMenu = this.parentScreen != null && client.world == null;
            client.setScreen(returnToMenu ? this.parentScreen : null);
            if (client.mouse != null) {
               if (returnToMenu) client.mouse.unlockCursor();
               else client.mouse.lockCursor();
            }
         }
         return;
      }
      if (GuiScreen.exit && (float)GuiScreen.alphaPC.getValue() <= 0.01F) {
         this.close();
         GuiScreen.exit = false;
      }
   }

   @Override
   public boolean shouldPause() {
      return false;
   }

   @Override
   public void init() {
      super.init();
      GuiInit.init();
      if (!this.openSoundPlayed) {
         this.openSoundPlayed = true;
         closeSoundPlayedThisCycle = false;
      }
      MinecraftClient client = MinecraftClient.getInstance();
      if (client != null && client.mouse != null) {
         client.mouse.unlockCursor();
      }

      java.util.List<Category> mainCats = new java.util.ArrayList<>();
      for (Category c : Category.values()) {
         if (c.isMain()) mainCats.add(c);
      }
      GuiScreen.categories = mainCats.toArray(new Category[0]);
      GuiScreen.width = GuiScreen.categories.length * GuiScreen.panelWidth + (GuiScreen.categories.length - 1) * GuiScreen.panelGap;
      GuiScreen.height = GuiScreen.panelHeight;
      GuiScreen.x = client.getWindow().getScaledWidth() / 2.0F - GuiScreen.width / 2.0F;
      GuiScreen.y = client.getWindow().getScaledHeight() / 2.0F - GuiScreen.height / 2.0F;
      GuiScreen.mainAnimation.reset();

      if (Vesence.get.guiManager != null) {
         GuiScreen.selectedCategories = Vesence.get.guiManager.getCurrentCategory();
      } else {
         GuiScreen.selectedCategories = Category.COMBAT;
      }

      for (Category category : Category.values()) {
         GuiScreen.getPanelScrollUtil(category).setScroll(
                 Vesence.get.guiManager != null ? Vesence.get.guiManager.getCategoryScroll(category) : 0.0F
         );
      }

      String savedView = Vesence.get.guiManager != null ? Vesence.get.guiManager.getCurrentView() : "category";
      vesence.module.api.Module restoredModule = null;
      GuiScreen.selectedModule = null;
      vesence.ui.clickgui.compact.setting.CompactGuiRenderSetting.clearScrollState();
      vesence.ui.clickgui.component.setting.GuiRenderSetting.clearScrollState();
      vesence.ui.clickgui.compact.CompactModuleWindow.closeAll();

      if ("category".equals(savedView)
              && Vesence.get.guiManager != null && Vesence.get.manager != null) {
         String savedModule = Vesence.get.guiManager.getCurrentModule();
         if (savedModule != null && !savedModule.isEmpty()) {
            for (vesence.module.api.Module m : Vesence.get.manager.getTypeView(GuiScreen.selectedCategories)) {
               if (m.name.equals(savedModule)) {
                  restoredModule = m;
                  break;
               }
            }
         }
      }

      Map<Category, Float> restoredScrolls = new EnumMap<>(Category.class);
      for (Category category : Category.values()) {
         restoredScrolls.put(
                 category,
                 Vesence.get.guiManager != null
                         ? Vesence.get.guiManager.getCategoryScroll(category)
                         : 0.0f);
      }
      CompactGuiScreen.restorePersistentState(
              GuiScreen.selectedCategories,
              Vesence.get.guiManager != null
                      ? Vesence.get.guiManager.getLastModuleCategory()
                      : Category.COMBAT,
              savedView,
              restoredModule,
              restoredScrolls,
              Vesence.get.guiManager != null
                      ? Vesence.get.guiManager.getThemeScroll() : 0.0f,
              Vesence.get.guiManager != null
                      ? Vesence.get.guiManager.getClientScroll() : 0.0f,
              Vesence.get.guiManager != null
                      ? Vesence.get.guiManager.getSettingsScroll() : 0.0f);

      if (Vesence.get.manager != null) {
         GuiScreen.modules = Vesence.get.manager.getType(GuiScreen.selectedCategories);
      }

      CompactGuiScreen.init();
      GuiMotionBlur.resetHistory();
      ClickRippleEffect.clear();
      AppearanceSetupOverlay.openIfNeeded();
   }
}
