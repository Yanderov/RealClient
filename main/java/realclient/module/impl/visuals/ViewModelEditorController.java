package realclient.module.impl.visuals;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;
import realclient.RealClient;
import realclient.renderengine.postfx.HeldItemEditorOverlay;
import realclient.utils.render.ColorUtil;

import java.util.EnumMap;
import java.util.Locale;

public final class ViewModelEditorController {
   private static final MinecraftClient MC = MinecraftClient.getInstance();
   private static final EnumMap<Hand, ProjectionSnapshot> PROJECTIONS = new EnumMap<>(Hand.class);
   private static final long PROJECTION_TTL_MS = 750L;
   private static final long SAVE_DEBOUNCE_MS = 350L;
   private static final float BASIS_EPSILON = 0.01F;

   private static Hand selectedHand;
   private static Hand hoveredHand;
   private static Item selectedItem;
   private static Gesture gesture = Gesture.NONE;
   private static double lastMouseX;
   private static double lastMouseY;
   private static double pressMouseX;
   private static double pressMouseY;
   private static double trackballCenterX;
   private static double trackballCenterY;
   private static double trackballRadius;
   private static boolean trackballFrameReady;
   private static boolean gestureActivated;
   private static long selectionStartedAt;
   private static long lastMutationAt;
   private static boolean dirty;
   private static boolean wasActive;
   private static boolean leftWasDown;
   private static boolean rightWasDown;
   private static boolean middleWasDown;

   private ViewModelEditorController() {
   }

   public static boolean isActive() {
      ViewModel model = ViewModel.INSTANCE;
      return model != null && model.isChatEditorEnabled()
              && MC.currentScreen instanceof ChatScreen
              && MC.player != null && MC.options.getPerspective().isFirstPerson();
   }

   public static void recordTransform(Hand hand, MatrixStack matrices, ItemStack stack) {
      if (!isActive() || hand == null || matrices == null || stack == null || stack.isEmpty()) return;
      int screenWidth = MC.getWindow().getScaledWidth();
      int screenHeight = MC.getWindow().getScaledHeight();
      if (screenWidth <= 0 || screenHeight <= 0) return;

      Matrix4f itemMatrix = new Matrix4f(matrices.peek().getPositionMatrix());
      Matrix4f viewItemMatrix = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(itemMatrix);
      ScreenPoint center = projectViewSpace(viewItemMatrix, 0.0F, 0.0F, 0.0F,
              screenWidth, screenHeight);
      Matrix4f shiftedX = new Matrix4f(viewItemMatrix);
      shiftedX.m30(shiftedX.m30() + BASIS_EPSILON);
      Matrix4f shiftedY = new Matrix4f(viewItemMatrix);
      shiftedY.m31(shiftedY.m31() + BASIS_EPSILON);
      ScreenPoint xPoint = projectViewSpace(shiftedX, 0.0F, 0.0F, 0.0F,
              screenWidth, screenHeight);
      ScreenPoint yPoint = projectViewSpace(shiftedY, 0.0F, 0.0F, 0.0F,
              screenWidth, screenHeight);
      ViewModelEditorMath.ProjectionBasis basis = null;
      if (center != null && xPoint != null && yPoint != null) {
         basis = new ViewModelEditorMath.ProjectionBasis(
                 (xPoint.x - center.x) / BASIS_EPSILON,
                 (xPoint.y - center.y) / BASIS_EPSILON,
                 (yPoint.x - center.x) / BASIS_EPSILON,
                 (yPoint.y - center.y) / BASIS_EPSILON);
      }
       ViewModelEditorMath.ScreenBounds bounds = projectItemBounds(itemMatrix, screenWidth, screenHeight);
       PROJECTIONS.put(hand, new ProjectionSnapshot(stack.getItem(), basis, bounds, center,
               System.currentTimeMillis()));
   }

   public static void render(DrawContext context, int mouseX, int mouseY, boolean inputBlocked) {
      boolean active = isActive();
      if (!active) {
         if (wasActive) deactivate(true);
         wasActive = false;
         return;
      }

      if (!wasActive) {
         syncMouseButtons();
         wasActive = true;
      }

      HeldItemEditorOverlay overlay = HeldItemEditorOverlay.getInstance();
      validateSelection(overlay);
      pollMouseButtons(mouseX, mouseY, inputBlocked, overlay);
      updateGesture(mouseX, mouseY);
      hoveredHand = selectedHand == null ? overlay.pickHand(mouseX, mouseY, null) : selectedHand;
      if (dirty && gesture == Gesture.NONE
              && System.currentTimeMillis() - lastMutationAt >= SAVE_DEBOUNCE_MS) {
         saveNow();
      }
       ViewModel model = ViewModel.INSTANCE;
   }

   public static boolean mouseScrolled(double verticalAmount) {
      if (!isActive() || selectedHand == null || verticalAmount == 0.0) return false;
      if (currentItem(selectedHand, HeldItemEditorOverlay.getInstance()) == null) return false;
      boolean precise = keyDown(GLFW.GLFW_KEY_LEFT_CONTROL) || keyDown(GLFW.GLFW_KEY_RIGHT_CONTROL);
      ViewModel.INSTANCE.scaleFromEditor(selectedHand, verticalAmount, precise);
      markDirty();
      return true;
   }

   public static void screenClosed() {
      deactivate(true);
      wasActive = false;
   }

   public static Hand getHighlightedHand() {
      if (!isActive()) return null;
      return selectedHand != null ? selectedHand : hoveredHand;
   }

   public static Hand getSelectedHand() {
      return isActive() ? selectedHand : null;
   }

   public static Hand getHoveredHand() {
      return isActive() ? hoveredHand : null;
   }

   public static Hand pickProjectedHand(double screenX, double screenY, Hand preferred) {
      long now = System.currentTimeMillis();

      Hand[] order = {Hand.OFF_HAND, Hand.MAIN_HAND};
      ViewModelEditorMath.ScreenBounds[] candidates = new ViewModelEditorMath.ScreenBounds[order.length];
      int preferredIndex = -1;
      for (int index = 0; index < order.length; index++) {
         Hand hand = order[index];
         ProjectionSnapshot snapshot = PROJECTIONS.get(hand);
         if (isFresh(snapshot, now)) candidates[index] = snapshot.bounds;
         if (hand == preferred) preferredIndex = index;
      }
      int selectedIndex = ViewModelEditorMath.chooseProjectedBounds(
              screenX, screenY, candidates, preferredIndex, 8.0);
      if (selectedIndex >= 0) return order[selectedIndex];
      return pickScreenSideHand(screenX, screenY);
   }

   public static float getSelectionPulse() {
      if (selectedHand == null || selectionStartedAt <= 0L) return 1.0F;
      return Math.min(1.0F, (System.currentTimeMillis() - selectionStartedAt) / 520.0F);
   }

   private static void validateSelection(HeldItemEditorOverlay overlay) {
      if (selectedHand == null) return;
      Item rendered = currentItem(selectedHand, overlay);
      if (rendered == null || rendered != selectedItem) {
         clearSelection(true);
      }
   }

   private static void pollMouseButtons(double mouseX, double mouseY, boolean inputBlocked,
                                        HeldItemEditorOverlay overlay) {
      boolean leftDown = mouseDown(GLFW.GLFW_MOUSE_BUTTON_LEFT);
      boolean rightDown = mouseDown(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
      boolean middleDown = mouseDown(GLFW.GLFW_MOUSE_BUTTON_MIDDLE);
      boolean leftPressed = leftDown && !leftWasDown;
      boolean rightPressed = rightDown && !rightWasDown;
      boolean middlePressed = middleDown && !middleWasDown;

      if (gesture == Gesture.NONE && !inputBlocked) {
         Hand hit = overlay.pickHand(mouseX, mouseY, selectedHand);
         if (middlePressed) {
            resetSelectedOrHit(hit, overlay);
         } else if (rightPressed && !leftDown) {
            beginGesture(hit, Gesture.ROTATE, mouseX, mouseY, overlay);
         } else if (leftPressed && !rightDown) {
            if (!beginGesture(hit, Gesture.MOVE, mouseX, mouseY, overlay)
                    && selectedHand != null) {
               clearSelection(true);
            }
         } else if ((leftPressed && rightDown) || (rightPressed && leftDown)) {
         }
      }

      leftWasDown = leftDown;
      rightWasDown = rightDown;
      middleWasDown = middleDown;
   }

   private static boolean beginGesture(Hand hit, Gesture requested, double mouseX, double mouseY,
                                       HeldItemEditorOverlay overlay) {
      if (hit == null) return false;
      Item item = currentItem(hit, overlay);
      if (item == null) return false;
      select(hit, item);
      gesture = requested;
      lastMouseX = mouseX;
      lastMouseY = mouseY;
      pressMouseX = mouseX;
      pressMouseY = mouseY;
      gestureActivated = false;
      trackballFrameReady = requested == Gesture.ROTATE && captureTrackballFrame(hit);
      return true;
   }

   private static void resetSelectedOrHit(Hand hit, HeldItemEditorOverlay overlay) {
      Hand resetHand = selectedHand != null ? selectedHand : hit;
      if (resetHand == null || currentItem(resetHand, overlay) == null) return;
      select(resetHand, currentItem(resetHand, overlay));
      ViewModel.INSTANCE.resetEditorTransform(resetHand);
      markDirty();
      saveNow();
   }

   private static Hand pickScreenSideHand(double screenX, double screenY) {
      if (MC.player == null) return null;
      int width = MC.getWindow().getScaledWidth();
      int height = MC.getWindow().getScaledHeight();
      if (width <= 0 || height <= 0 || screenX < 0.0 || screenX >= width
              || screenY < height * 0.22 || screenY >= height) return null;

      boolean rightSide = screenX >= width * 0.5;
      boolean mainOnRight = MC.player.getMainArm() == Arm.RIGHT;
      Hand sideHand = rightSide == mainOnRight ? Hand.MAIN_HAND : Hand.OFF_HAND;
      if (heldItem(sideHand) != null) return sideHand;
      Hand other = sideHand == Hand.MAIN_HAND ? Hand.OFF_HAND : Hand.MAIN_HAND;
      return heldItem(other) != null ? other : null;
   }

   private static Item currentItem(Hand hand, HeldItemEditorOverlay overlay) {
      if (hand == null) return null;
      Item held = heldItem(hand);
      if (held != null) return held;
      Item rendered = overlay.getRenderedItem(hand);
      return rendered;
   }

   private static Item heldItem(Hand hand) {
      if (MC.player == null || hand == null) return null;
      ItemStack stack = MC.player.getStackInHand(hand);
      return stack == null || stack.isEmpty() ? null : stack.getItem();
   }

   private static void select(Hand hand, Item item) {
      if (hand == null || item == null) return;
      if (selectedHand != hand || selectedItem != item) {
         saveNow();
         selectedHand = hand;
         selectedItem = item;
         selectionStartedAt = System.currentTimeMillis();
      }
   }

   private static void updateGesture(double mouseX, double mouseY) {
      if (gesture == Gesture.NONE || selectedHand == null) return;
      int requiredButton = gesture == Gesture.MOVE
              ? GLFW.GLFW_MOUSE_BUTTON_LEFT : GLFW.GLFW_MOUSE_BUTTON_RIGHT;
      if (!mouseDown(requiredButton)) {
         gesture = Gesture.NONE;
         gestureActivated = false;
         trackballFrameReady = false;
         saveNow();
         return;
      }

      if (!gestureActivated) {
         if (Math.hypot(mouseX - pressMouseX, mouseY - pressMouseY) < 3.0) return;
         gestureActivated = true;

         lastMouseX = mouseX;
         lastMouseY = mouseY;
         return;
      }

      double dx = mouseX - lastMouseX;
      double dy = mouseY - lastMouseY;
      double previousMouseX = lastMouseX;
      double previousMouseY = lastMouseY;
      lastMouseX = mouseX;
      lastMouseY = mouseY;
      if (dx == 0.0 && dy == 0.0) return;

      boolean precise = keyDown(GLFW.GLFW_KEY_LEFT_CONTROL) || keyDown(GLFW.GLFW_KEY_RIGHT_CONTROL);
      ViewModel model = ViewModel.INSTANCE;
      if (gesture == Gesture.MOVE) {
         ProjectionSnapshot projection = freshProjection(selectedHand);

         ViewModelEditorMath.OffsetDelta offset = ViewModelEditorMath.solveDrag(
                 dx, dy, projection == null ? null : projection.basis,
                 MC.getWindow().getScaledHeight(), precise ? 0.045 : 0.16);
         model.moveFromEditor(selectedHand, offset.x(), offset.y());
      } else {
         ProjectionSnapshot projection = freshProjection(selectedHand);
         ViewModelEditorMath.ArcballDelta rotation;
         if (!trackballFrameReady && projection != null && projection.bounds != null) {
            trackballFrameReady = captureTrackballFrame(selectedHand);
         }
         if (trackballFrameReady) {
            rotation = ViewModelEditorMath.solveArcball(
                    previousMouseX, previousMouseY, mouseX, mouseY,
                    trackballCenterX, trackballCenterY, trackballRadius,
                    precise ? 3.0 : 10.0);
         } else {

            double sensitivity = precise ? 0.08 : 0.28;
            rotation = new ViewModelEditorMath.ArcballDelta(
                    dy * sensitivity, dx * sensitivity, 0.0);
         }
         model.rotateArcballFromEditor(selectedHand, rotation, precise);
      }
      markDirty();
   }

   private static boolean captureTrackballFrame(Hand hand) {
      ProjectionSnapshot projection = freshProjection(hand);
      if (projection == null || projection.bounds == null) return false;
      trackballCenterX = projection.bounds.centerX();
      trackballCenterY = projection.bounds.centerY();
      trackballRadius = projection.bounds.trackballRadius();
      return Double.isFinite(trackballCenterX) && Double.isFinite(trackballCenterY)
              && Double.isFinite(trackballRadius) && trackballRadius >= 24.0;
   }

   private static ProjectionSnapshot freshProjection(Hand hand) {
       ProjectionSnapshot snapshot = PROJECTIONS.get(hand);
       if (!isFresh(snapshot, System.currentTimeMillis()) || snapshot.item != selectedItem) return null;
       return snapshot;
   }

   private static boolean isFresh(ProjectionSnapshot snapshot, long now) {
      return snapshot != null && now - snapshot.updatedAt <= PROJECTION_TTL_MS;
   }

   private static ScreenPoint project(Matrix4f itemMatrix, int width, int height) {
      return project(itemMatrix, 0.0F, 0.0F, 0.0F, width, height);
   }

   private static ScreenPoint project(Matrix4f itemMatrix, float localX, float localY, float localZ,
                                      int width, int height) {
      Matrix4f viewItemMatrix = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(itemMatrix);
      return projectViewSpace(viewItemMatrix, localX, localY, localZ, width, height);
   }

   private static ScreenPoint projectViewSpace(Matrix4f viewItemMatrix,
                                               float localX, float localY, float localZ,
                                               int width, int height) {
      float fov = 70.0F;
      try {
         fov = Math.max(30.0F, MC.options.getFov().getValue().floatValue());
      } catch (RuntimeException ignored) {
      }
      Matrix4f clip = new Matrix4f(MC.gameRenderer.getBasicProjectionMatrix(fov))
              .mul(viewItemMatrix);
       Vector4f point = new Vector4f(localX, localY, localZ, 1.0F);
       clip.transform(point);
       if (!Float.isFinite(point.w) || point.w <= 1.0E-5F) return null;
      double x = (point.x / point.w * 0.5 + 0.5) * width;
      double y = (0.5 - point.y / point.w * 0.5) * height;
       return Double.isFinite(x) && Double.isFinite(y) ? new ScreenPoint(x, y) : null;
   }

   private static ViewModelEditorMath.ScreenBounds projectItemBounds(Matrix4f itemMatrix,
                                                                      int width, int height) {
      double minX = Double.POSITIVE_INFINITY;
      double minY = Double.POSITIVE_INFINITY;
      double maxX = Double.NEGATIVE_INFINITY;
      double maxY = Double.NEGATIVE_INFINITY;

      float[] coordinates = {-1.0F, 1.0F};
      for (float x : coordinates) {
         for (float y : coordinates) {
            for (float z : coordinates) {
               ScreenPoint point = project(itemMatrix, x, y, z, width, height);
               if (point == null) continue;
               minX = Math.min(minX, point.x);
               minY = Math.min(minY, point.y);
               maxX = Math.max(maxX, point.x);
               maxY = Math.max(maxY, point.y);
            }
         }
      }
      ScreenPoint center = project(itemMatrix, width, height);
      if (center != null) {
         minX = Math.min(minX, center.x);
         minY = Math.min(minY, center.y);
         maxX = Math.max(maxX, center.x);
         maxY = Math.max(maxY, center.y);
      }
      if (!Double.isFinite(minX) || !Double.isFinite(minY)
              || !Double.isFinite(maxX) || !Double.isFinite(maxY)) return null;

      double centerX = (minX + maxX) * 0.5;
      double centerY = (minY + maxY) * 0.5;
      double halfWidth = Math.max(18.0, (maxX - minX) * 0.5);
      double halfHeight = Math.max(18.0, (maxY - minY) * 0.5);
      return new ViewModelEditorMath.ScreenBounds(centerX - halfWidth, centerY - halfHeight,
              centerX + halfWidth, centerY + halfHeight);
   }

   

   

   

   private static void markDirty() {
      dirty = true;
      lastMutationAt = System.currentTimeMillis();
   }

   private static void clearSelection(boolean save) {
      if (save) saveNow();
      selectedHand = null;
      selectedItem = null;
      hoveredHand = null;
      gesture = Gesture.NONE;
      gestureActivated = false;
      trackballFrameReady = false;
      selectionStartedAt = 0L;
   }

   private static void deactivate(boolean save) {
      if (save) saveNow();
      selectedHand = null;
      selectedItem = null;
      hoveredHand = null;
      gesture = Gesture.NONE;
      gestureActivated = false;
      trackballFrameReady = false;
      selectionStartedAt = 0L;
      PROJECTIONS.clear();
      leftWasDown = false;
      rightWasDown = false;
      middleWasDown = false;
      HeldItemEditorOverlay.getInstance().invalidate();
   }

   private static void syncMouseButtons() {
      leftWasDown = mouseDown(GLFW.GLFW_MOUSE_BUTTON_LEFT);
      rightWasDown = mouseDown(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
      middleWasDown = mouseDown(GLFW.GLFW_MOUSE_BUTTON_MIDDLE);
   }

   private static void saveNow() {
      if (!dirty) return;
      dirty = false;
      if (RealClient.get != null && RealClient.get.configManager != null) {
         RealClient.get.configManager.autoSave();
      }
   }

   private static boolean mouseDown(int button) {
      return GLFW.glfwGetMouseButton(MC.getWindow().getHandle(), button) == GLFW.GLFW_PRESS;
   }

   private static boolean keyDown(int key) {
      return GLFW.glfwGetKey(MC.getWindow().getHandle(), key) == GLFW.GLFW_PRESS;
   }

   private enum Gesture {
      NONE, MOVE, ROTATE
   }

   private record ScreenPoint(double x, double y) {
   }

   private record ProjectionSnapshot(Item item, ViewModelEditorMath.ProjectionBasis basis,
                                     ViewModelEditorMath.ScreenBounds bounds, ScreenPoint center,
                                     long updatedAt) {
   }
}
