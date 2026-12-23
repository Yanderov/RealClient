package realclient.module.impl.visuals;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Hand;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import realclient.event.EventInit;
import realclient.event.render.HandOffsetEvent;
import realclient.event.render.ItemTransformEvent;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.utils.other.Mathf;

import java.util.EnumMap;

@IModule(name = "ViewModel", description = "Положение и размер рук", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class ViewModel extends Module {

   public static ViewModel INSTANCE;

   private final SliderSetting mainHandX = new SliderSetting("Правая рука X", 0.0, -2.0, 2.0, 0.01);
   private final SliderSetting mainHandY = new SliderSetting("Правая рука Y", 0.0, -2.0, 2.0, 0.01);
   private final SliderSetting mainHandZ = new SliderSetting("Правая рука Z", 0.0, -2.0, 2.0, 0.01);
   private final SliderSetting offHandX = new SliderSetting("Левая рука X", 0.0, -2.0, 2.0, 0.01);
   private final SliderSetting offHandY = new SliderSetting("Левая рука Y", 0.0, -2.0, 2.0, 0.01);
   private final SliderSetting offHandZ = new SliderSetting("Левая рука Z", 0.0, -2.0, 2.0, 0.01);

   private final SliderSetting mainHandRotX = new SliderSetting("Правая рука Rot X", 0.0, -180.0, 180.0, 1.0);
   private final SliderSetting mainHandRotY = new SliderSetting("Правая рука Rot Y", 0.0, -180.0, 180.0, 1.0);
   private final SliderSetting mainHandRotZ = new SliderSetting("Правая рука Rot Z", 0.0, -180.0, 180.0, 1.0);
   private final SliderSetting offHandRotX = new SliderSetting("Левая рука Rot X", 0.0, -180.0, 180.0, 1.0);
   private final SliderSetting offHandRotY = new SliderSetting("Левая рука Rot Y", 0.0, -180.0, 180.0, 1.0);
   private final SliderSetting offHandRotZ = new SliderSetting("Левая рука Rot Z", 0.0, -180.0, 180.0, 1.0);

   private final SliderSetting mainHandScale = new SliderSetting("Правая рука Scale", 1.0, 0.15, 4.0, 0.01);
   private final SliderSetting offHandScale = new SliderSetting("Левая рука Scale", 1.0, 0.15, 4.0, 0.01);
   private final SliderSetting mainItemX = new SliderSetting("Предмет основной руки X", 0.0, -3.0, 3.0, 0.01);
   private final SliderSetting mainItemY = new SliderSetting("Предмет основной руки Y", 0.0, -3.0, 3.0, 0.01);
   private final SliderSetting offItemX = new SliderSetting("Предмет второй руки X", 0.0, -3.0, 3.0, 0.01);
   private final SliderSetting offItemY = new SliderSetting("Предмет второй руки Y", 0.0, -3.0, 3.0, 0.01);

   private final BooleanSetting onlyItems = new BooleanSetting("Только на предметы", false);
   private final BooleanSetting chatEditor = new BooleanSetting("Редактор предметов в чате", true)
           .description("Зажмите предмет в открытом чате: вращайте, перемещайте и меняйте масштаб мышью.");
   private final BooleanSetting editorHints = new BooleanSetting("Подсказки редактора", true)
           .description("Показывает управление и текущие значения рядом с выбранным предметом.")
           .hidden(() -> !chatEditor.get());

   private final EnumMap<Hand, Quaternionf> editorRotations = new EnumMap<>(Hand.class);
   private final EnumMap<Hand, RotationSnapshot> editorRotationSnapshots = new EnumMap<>(Hand.class);

   public ViewModel() {
      INSTANCE = this;
      this.addSettings(new Setting[]{
         mainHandX, mainHandY, mainHandZ,
         offHandX, offHandY, offHandZ,
         mainHandRotX, mainHandRotY, mainHandRotZ,
         offHandRotX, offHandRotY, offHandRotZ,
         mainHandScale, offHandScale,
         mainItemX, mainItemY, offItemX, offItemY,
         onlyItems,
         chatEditor, editorHints
      });
   }

   @EventInit
   public void onHandOffset(HandOffsetEvent e) {
      if (!this.enable) {
         return;
      }
      if (this.onlyItems.get() && e.getStack().isEmpty()) {
         return;
      }
      boolean main = e.getHand().equals(Hand.MAIN_HAND);
      MatrixStack matrix = e.getMatrices();

      if (main) {
         matrix.translate(this.mainHandX.get(), this.mainHandY.get(), this.mainHandZ.get());
      } else {
         matrix.translate(this.offHandX.get(), this.offHandY.get(), this.offHandZ.get());
      }

   }

   @EventInit
   public void onItemTransform(ItemTransformEvent e) {
      applyItemTransform(e.getHand(), e.getMatrices(), e.getStack());
   }

   public void applyItemTransform(Hand hand, MatrixStack matrix, net.minecraft.item.ItemStack stack) {
      if (!this.enable) {
         return;
      }
      if (stack == null || stack.isEmpty()) {
         return;
      }
      boolean main = hand == Hand.MAIN_HAND;

      double itemX = main ? this.mainItemX.get() : this.offItemX.get();
      double itemY = main ? this.mainItemY.get() : this.offItemY.get();
      Quaternionf editorRotation = getEditorRotation(hand);
      applyCameraTransform(matrix, (float) itemX, (float) itemY, editorRotation);

      float scale = (float) (main ? this.mainHandScale.get() : this.offHandScale.get()).doubleValue();
      if (scale != 1.0F) {
         matrix.scale(scale, scale, scale);
      }

      ViewModelEditorController.recordTransform(hand, matrix, stack);
   }

   private static void applyCameraTransform(MatrixStack matrices, float screenX, float screenY,
                                            Quaternionf rotation) {
      Matrix4f position = matrices.peek().getPositionMatrix();
      Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix());
      float determinant = modelView.determinant();
      if (!Float.isFinite(determinant) || Math.abs(determinant) < 1.0E-7F) {

         position.m30(position.m30() + screenX);
         position.m31(position.m31() + screenY);
         position.rotate(rotation);
         return;
      }

      Matrix4f viewSpace = modelView.mul(position, new Matrix4f());
      viewSpace.m30(viewSpace.m30() + screenX);
      viewSpace.m31(viewSpace.m31() + screenY);

      float pivotX = viewSpace.m30();
      float pivotY = viewSpace.m31();
      float pivotZ = viewSpace.m32();
      Matrix4f rotatedViewSpace = new Matrix4f().rotation(rotation).mul(viewSpace);
      viewSpace.set(rotatedViewSpace);

      viewSpace.m30(pivotX);
      viewSpace.m31(pivotY);
      viewSpace.m32(pivotZ);
      new Matrix4f(modelView).invert().mul(viewSpace, position);
   }

   public boolean isChatEditorEnabled() {
      return this.enable && this.chatEditor.get();
   }

   public boolean areEditorHintsEnabled() {
      return this.editorHints.get();
   }

   public double getEditorScale(Hand hand) {
      return (hand == Hand.MAIN_HAND ? this.mainHandScale : this.offHandScale).get();
   }

   public double getEditorOffsetX(Hand hand) {
      return (hand == Hand.MAIN_HAND ? this.mainItemX : this.offItemX).get();
   }

   public double getEditorOffsetY(Hand hand) {
      return (hand == Hand.MAIN_HAND ? this.mainItemY : this.offItemY).get();
   }

   public double getEditorRotationX(Hand hand) {
      return (hand == Hand.MAIN_HAND ? this.mainHandRotX : this.offHandRotX).get();
   }

   public double getEditorRotationY(Hand hand) {
      return (hand == Hand.MAIN_HAND ? this.mainHandRotY : this.offHandRotY).get();
   }

   public double getEditorRotationZ(Hand hand) {
      return (hand == Hand.MAIN_HAND ? this.mainHandRotZ : this.offHandRotZ).get();
   }

   public void moveFromEditor(Hand hand, double offsetDeltaX, double offsetDeltaY) {
      SliderSetting x = hand == Hand.MAIN_HAND ? this.mainItemX : this.offItemX;
      SliderSetting y = hand == Hand.MAIN_HAND ? this.mainItemY : this.offItemY;
      setSnapped(x, x.get() + offsetDeltaX);
      setSnapped(y, y.get() + offsetDeltaY);
   }

   public void rotateArcballFromEditor(Hand hand, ViewModelEditorMath.ArcballDelta delta,
                                       boolean precise) {
      if (delta == null) return;
      double angle = delta.angleDegrees();
      if (!Double.isFinite(angle) || angle < 1.0E-6) return;
      double multiplier = 1.0 / angle;
      Quaternionf deltaRotation = new Quaternionf().fromAxisAngleRad(
              (float) (delta.xDegrees() * multiplier),
              (float) (delta.yDegrees() * multiplier),
              (float) (delta.zDegrees() * multiplier),
              (float) Math.toRadians(angle * (precise ? 0.55 : 1.0)));
      Quaternionf combined = deltaRotation.mul(getEditorRotation(hand), new Quaternionf()).normalize();
      storeEditorRotation(hand, combined);
   }

   public void scaleFromEditor(Hand hand, double wheelAmount, boolean precise) {
      SliderSetting scale = hand == Hand.MAIN_HAND ? this.mainHandScale : this.offHandScale;
      double factor = Math.pow(precise ? 1.015 : 1.07, wheelAmount);
      setSnapped(scale, scale.get() * factor);
   }

   public void resetEditorTransform(Hand hand) {
      boolean main = hand == Hand.MAIN_HAND;
      setSnapped(main ? this.mainHandX : this.offHandX, 0.0);
      setSnapped(main ? this.mainHandY : this.offHandY, 0.0);
      setSnapped(main ? this.mainHandZ : this.offHandZ, 0.0);
      setSnapped(main ? this.mainHandRotX : this.offHandRotX, 0.0);
      setSnapped(main ? this.mainHandRotY : this.offHandRotY, 0.0);
      setSnapped(main ? this.mainHandRotZ : this.offHandRotZ, 0.0);
      setSnapped(main ? this.mainHandScale : this.offHandScale, 1.0);
      setSnapped(main ? this.mainItemX : this.offItemX, 0.0);
      setSnapped(main ? this.mainItemY : this.offItemY, 0.0);
      editorRotations.put(hand, new Quaternionf());
      editorRotationSnapshots.put(hand, rotationSnapshot(hand));
   }

   private Quaternionf getEditorRotation(Hand hand) {
      RotationSnapshot current = rotationSnapshot(hand);
      Quaternionf cached = editorRotations.get(hand);
      if (cached == null || !current.equals(editorRotationSnapshots.get(hand))) {
         cached = new Quaternionf().rotationXYZ(
                 (float) Math.toRadians(current.x),
                 (float) Math.toRadians(current.y),
                 (float) Math.toRadians(current.z));
         editorRotations.put(hand, cached);
         editorRotationSnapshots.put(hand, current);
      }
      return new Quaternionf(cached);
   }

   private void storeEditorRotation(Hand hand, Quaternionf rotation) {
      Vector3f euler = rotation.getEulerAnglesXYZ(new Vector3f());
      SliderSetting x = hand == Hand.MAIN_HAND ? this.mainHandRotX : this.offHandRotX;
      SliderSetting y = hand == Hand.MAIN_HAND ? this.mainHandRotY : this.offHandRotY;
      SliderSetting z = hand == Hand.MAIN_HAND ? this.mainHandRotZ : this.offHandRotZ;
      setWrapped(x, Math.toDegrees(euler.x));
      setWrapped(y, Math.toDegrees(euler.y));
      setWrapped(z, Math.toDegrees(euler.z));
      editorRotations.put(hand, new Quaternionf(rotation));
      editorRotationSnapshots.put(hand, rotationSnapshot(hand));
   }

   private RotationSnapshot rotationSnapshot(Hand hand) {
      return new RotationSnapshot(
              getEditorRotationX(hand), getEditorRotationY(hand), getEditorRotationZ(hand));
   }

   private static void setSnapped(SliderSetting setting, double value) {
      double clamped = Mathf.clamp(setting.getMin(), setting.getMax(), value);
      double step = Math.max(1.0E-6, setting.getStep());
      setting.setValue(Math.round(clamped / step) * step);
   }

   private static void setWrapped(SliderSetting setting, double value) {
      setSnapped(setting, ViewModelEditorMath.wrapDegrees(value));
   }

   private record RotationSnapshot(double x, double y, double z) {
   }
}
