package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import realclient.event.EventInit;
import realclient.event.render.HandAnimationEvent;
import realclient.event.render.SwingDurationEvent;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;

@IModule(name = "Custom Hand", description = "Анимация и эффекты руки", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class CustomHand extends Module {

   public static CustomHand INSTANCE;
   private static final long PREVIEW_TIMEOUT_MS = 250L;

   private final BooleanSetting swingEnabled = new BooleanSetting("Анимация взмаха", true);
   private final ModeSetting swingType = new ModeSetting("Тип взмаха", "Рубящий",
      "Выкл", "Рубящий", "Размашистый", "Плавный", "Плавный II", "Круговой", "Апперкот", "Укол",
      "Мельница", "Катана", "Обычный", "Блок", "За спину", "Маятник", "Наклон", "Боньк", "Вращение 360°")
      .hidden(() -> !swingEnabled.get());
   private final SliderSetting hitStrength = new SliderSetting("Сила взмаха", 1, 0.5, 3, 0.01, false)
      .hidden(() -> !swingEnabled.get() || this.usesSourcePreset(this.swingType.get()));
   private final SliderSetting dropDownCorner = new SliderSetting("Угол DropDown", 12, 1, 360, 1, false)
      .hidden(() -> !swingEnabled.get() || !swingType.is("DropDown"));
   private final SliderSetting dropDownSlant = new SliderSetting("Наклон DropDown", 12, 1, 360, 1, false)
      .hidden(() -> !swingEnabled.get() || !swingType.is("DropDown"));
   private final SliderSetting swingSpeed = new SliderSetting("Длительность взмаха", 1, 0.5, 4, 0.01, false)
      .hidden(() -> !swingEnabled.get() || this.usesSourcePreset(this.swingType.get()));
   private final BooleanSetting onlySwing = new BooleanSetting("Только при взмахе", false)
      .hidden(() -> !swingEnabled.get()).description("Анимация на меч будет работать только при ударе/взмахе");
   private final BooleanSetting hideVanilla = new BooleanSetting("Скрыть ванильную анимацию", false).description("Убирает сдвиг предмета вниз при ударе или взмахе")
      .hidden(() -> !swingEnabled.get());

   private float spinAngle;
   private float spinBackTimer;
   private boolean wasSwinging;
   private String previewSwingType;
   private long previewStartedAt;
   private long previewUpdatedAt;

   public CustomHand() {
      INSTANCE = this;
      this.addSettings(new Setting[]{
         swingEnabled, swingType, hitStrength, dropDownCorner, dropDownSlant, swingSpeed, onlySwing, hideVanilla
      });
   }

   public boolean isHideVanilla() {
      return this.enable && this.swingEnabled.get() && !this.swingType.is("Выкл") && this.hideVanilla.get();
   }

   public boolean isSwingTypeSetting(ModeSetting setting) {
      return setting == this.swingType;
   }

   public void previewSwingType(String modeName) {
      if (modeName == null || !this.swingType.modes.contains(modeName)) {
         this.previewSwingType = null;
         return;
      }

      long now = System.currentTimeMillis();
      if (!modeName.equals(this.previewSwingType)) {
         this.previewSwingType = modeName;
         this.previewStartedAt = now;
      }
      this.previewUpdatedAt = now;
   }

   private boolean isPreviewActive() {
      return this.previewSwingType != null
         && System.currentTimeMillis() - this.previewUpdatedAt < PREVIEW_TIMEOUT_MS;
   }

   private float getPreviewSwingProgress() {
      String previewMode = this.previewSwingType == null ? this.swingType.get() : this.previewSwingType;
      long durationMs = Math.max(150L, Math.round(this.getSwingDurationMultiplier(previewMode) * 300.0));
      return (float) ((System.currentTimeMillis() - this.previewStartedAt) % durationMs) / durationMs;
   }

   public boolean willHandleSwing(Hand hand) {
      if (!this.enable || !this.swingEnabled.get() || mc.player == null || hand != Hand.MAIN_HAND) {
         return false;
      }
      if (this.isPreviewActive()) {
         return !this.previewSwingType.equalsIgnoreCase("Выкл");
      }
      if (this.swingType.is("Выкл")) return false;
      return !this.onlySwing.get() || mc.player.handSwingTicks != 0;
   }

   @EventInit
   public void onSwingDuration(SwingDurationEvent e) {
      if (this.willHandleSwing(Hand.MAIN_HAND)) {
         e.setAnimation(this.getSwingDurationMultiplier(this.swingType.get()));
         e.cancel();
      }
   }

   private boolean usesSourcePreset(String swingType) {
      return CustomHandSwingPresetMath.isSourcePreset(swingType);
   }

   private float getSwingDurationMultiplier(String swingType) {
      return this.usesSourcePreset(swingType) ? 2.0F : this.swingSpeed.get().floatValue();
   }

   @EventInit
   public void onHandAnimation(HandAnimationEvent e) {
      if (!this.willHandleSwing(e.getHand())) return;
      boolean preview = this.isPreviewActive();
      this.applyCustomAnimation(
         e,
         preview ? this.previewSwingType : this.swingType.get(),
         preview ? this.getPreviewSwingProgress() : e.getSwingProgress()
      );
      e.cancel();
   }

   private void applyCustomAnimation(HandAnimationEvent e, String swingType, float swingProgress) {
      MatrixStack matrix = e.getMatrices();
      int i = mc.player.getMainArm().equals(Arm.RIGHT) ? 1 : -1;
      float sin1 = MathHelper.sin(swingProgress * swingProgress * (float) Math.PI);
      float sin2 = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
      float sinSmooth = (float) (Math.sin(swingProgress * Math.PI) * 0.5F);
      float strength = this.hitStrength.get().floatValue();

      switch (swingType) {
         case "Рубящий" -> {
            matrix.translate(0.56F * i, -0.44F, -0.72F);
            matrix.translate(0.0F, 0.33F * -0.6F, 0.0F);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(45.0F * i));
            float f2 = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
            matrix.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(f2 * -20.0F * i * strength));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(f2 * -80.0F * strength));
            matrix.translate(0.4F, 0.2F, 0.2F);
            matrix.translate(-0.5F, 0.08F, 0.0F);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(20.0F));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-80.0F));
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(20.0F));
         }
         case "Twist" -> {
            matrix.translate(i * 0.56F, -0.36F, -0.72F);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(80 * i));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -90 * strength));
            matrix.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((sin1 - sin2) * 60 * i * strength));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-30));
            matrix.translate(0, -0.1F, 0.05F);
         }
         case "Размашистый" -> {
            matrix.translate(0.56F * i, -0.32F, -0.72F);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(70 * i));
            matrix.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-20 * i));
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((sin2 * sin1) * -5 * strength));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees((sin2 * sin1) * -120 * strength));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-70));
         }
         case "Обычный" -> {
            matrix.translate(i * 0.56F, -0.52F - (sin2 * 0.5F * strength), -0.72F);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(45 * i));
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-45 * i));
         }
         case "Down" -> {
            matrix.translate(i * 0.56F, -0.32F, -0.72F);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(76 * i));
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(sin2 * -5 * strength));
            matrix.multiply(RotationAxis.NEGATIVE_X.rotationDegrees(sin2 * -100 * strength));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -155 * strength));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-100));
         }
         case "Плавный" -> {
            matrix.translate(i * 0.56F, -0.42F, -0.72F);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) i * (45.0F + sin1 * -20.0F * strength)));
            matrix.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) i * sin2 * -20.0F * strength));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -80.0F * strength));
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) i * -45.0F));
            matrix.translate(0, -0.1, 0);
         }
         case "Плавный II" -> {
            matrix.translate(i * 0.56F, -0.42F, -0.72F);
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -80.0F * strength));
            matrix.translate(0, -0.1, 0);
         }
         case "Power" -> {
            matrix.translate(i * 0.56F, -0.32F, -0.72F);
            matrix.translate((-sinSmooth * sinSmooth * sin1) * i * strength, 0, 0);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(61 * i));
            matrix.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(sin2 * strength));
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((sin2 * sin1) * -5 * strength));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees((sin2 * sin1) * -30 * strength));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-60));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sinSmooth * -60 * strength));
         }
         case "Круговой" -> {
            matrix.translate(i * 0.56F, -0.32F, -0.72F);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(30 * i));
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(sin2 * 75 * i * strength));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -45 * strength));
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(30 * i));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-80));
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(35 * i));
         }
         case "Spin" -> {
            matrix.translate(0.56F * i, -0.52F, -0.72F);
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -60.0F * strength));
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(sin2 * -30.0F * strength));
         }
         case "Апперкот" -> {
            matrix.translate(0.56F * i, -0.5F, -0.7F);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(45.0F * i));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -85.0F * strength));
            matrix.translate(-0.1F, 0.28F, 0.2F);
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-85.0F));
         }
         case "Укол" -> {
            matrix.translate(i * 0.56F, -0.52F, -0.72F);
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(50.0F));
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-60.0F * i));
            matrix.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(110.0F + 20.0F * sin2 * strength));
         }
         case "Мельница" -> {
            matrix.translate(i * 0.56F, -0.52F, -0.72F);
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(50.0F));
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-30.0F * (1.0F - sin2) - 30.0F));
            matrix.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(110.0F));
         }
         case "Катана" -> {
            float anim = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
            matrix.scale(0.6F, 0.5F, 0.4F);
            matrix.translate(i * 0.56F, -0.52F, -0.72F);
            matrix.translate(0.2F * anim * i, 0.0F, -0.5F);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(90.0F * anim * strength));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-140.0F * anim * strength));
         }
         case "Spin 2" -> {
            float smoothAnim = sin1;
            float fastAnim = sinSmooth;
            float anim = MathHelper.sin(swingProgress * (float) Math.PI);
            matrix.translate(i * 0.18F, 0.12F - 0.08F * smoothAnim, -0.42F + 0.08F * anim);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(55.0F + strength * 8.0F * fastAnim));
            matrix.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-28.0F - strength * 7.0F * smoothAnim));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-82.0F - strength * 13.0F * anim));
         }
         case "Боньк" -> {
            float progress = CustomHandSwingPresetMath.bonkProgress(swingProgress);
            matrix.translate(0.0F, -0.4F, -0.65000004F);
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-45.0F * progress));
            matrix.translate(0.0F, 0.4F, 0.65000004F);
            matrix.translate(i * 0.56F, -0.52F, -0.72F);
         }
         case "Вращение 360°" -> {
            float progress = CustomHandSwingPresetMath.rotate360Progress(swingProgress);
            matrix.translate(0.0F, -0.4F, -0.65000004F);
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-360.0F * progress));
            matrix.translate(0.0F, 0.4F, 0.65000004F);
            matrix.translate(i * 0.56F, -0.52F, -0.72F);
         }
         case "Static" -> {
            matrix.translate(i * 0.56F, -0.42F, -0.72F);
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -60.0F * strength));
            matrix.translate(0.0F, -0.1F, 0.0F);
         }
         case "Poke" -> {
            float anim = (float) Math.sin(swingProgress * (Math.PI / 2) * 2.0);
            float tilt = strength / 3.0F;
            matrix.translate(i * 0.56F, -0.52F, -0.72F);
            matrix.translate(0.0F, 0.0F, tilt * -anim);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(75.0F * i));
            matrix.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((-75.0F * (strength / 4.0F) * anim - 60.0F) * i));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-75.0F));
         }
         case "Akrien" -> {
            matrix.translate(i * 0.65F, -0.32F, -0.72F);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(76 * i));
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(sin2 * -5.0F * strength));
            matrix.multiply(RotationAxis.NEGATIVE_X.rotationDegrees(sin2 * -100.0F * strength));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * -155.0F * strength));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-100.0F));
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(sin2 * 25.0F * strength));
            matrix.multiply(RotationAxis.NEGATIVE_X.rotationDegrees(sin2 * -25.0F * strength));
            matrix.multiply(RotationAxis.NEGATIVE_X.rotationDegrees(sin1 * 15.0F * strength));
            matrix.translate(sin2 * 0.18F * strength, sin2 * 0.59F * strength, 0.0F);
         }
         case "Блок" -> {
            float gx = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
            matrix.translate(0.56F * i, -0.5F, -0.7F);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(45 * i));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(gx * -85.0F * strength));
            matrix.translate(-0.1F * i, 0.28F, 0.2F);
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-85.0F));
         }
         case "За спину" -> {
            float g = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
            matrix.translate(0.65F * i, -0.45F, -0.9F);
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(50.0F));
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((-30.0F * (1.0F - g * strength) - 30.0F) * i));
            matrix.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(110.0F * i));
         }
         case "SelfBack" -> {
            float anim = (float) Math.sin(swingProgress * (Math.PI / 2) * 2.0);
            matrix.translate(0.65F * i, -0.3F, -0.8F);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(90 * i));
            matrix.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-70 * i));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-100.0F - 60.0F * strength * anim));
         }
         case "Break" -> {
            matrix.translate(0.66F * i, -0.3F, -0.38F);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(270 * i));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sin2 * 10.0F * strength));
            matrix.scale(0.5F, 0.5F, 0.5F);
            matrix.translate(-0.1F * i, 0.2F, 0.0F);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-10.0F * i));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90.0F));
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-105.0F * i));
         }
         case "DropDown" -> {
            float anim = (float) Math.sin(swingProgress * (Math.PI / 2) * 2.0);
            matrix.translate(i * 0.56F, -0.52F, -0.72F);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(80.0F));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(this.dropDownCorner.get().floatValue()));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-this.dropDownSlant.get().floatValue() * anim * strength));
         }
         case "Маятник" -> {
            float panderAnim = MathHelper.sin(swingProgress * (float) Math.PI);
            matrix.translate(i * 0.56F, -0.52F, -0.72F);
            matrix.translate((0.3F - panderAnim * 0.15F) * i, 0.2F, -0.15F - panderAnim * 0.13F);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((76.0F - 10.0F * panderAnim) * i));
            matrix.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((-16.0F - 8.0F * panderAnim) * i));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-83.0F - 26.0F * panderAnim));
         }
         case "Наклон" -> {
            float anim = (float) Math.sin(swingProgress * (Math.PI / 2) * 2.0);
            float rotate = 35.0F * strength;
            matrix.translate(i * 0.56F, -0.52F, -0.72F);
            matrix.translate(0.0F, 0.0F, -0.3F * anim * strength);
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(anim * -rotate));
            matrix.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(anim * rotate));
         }
         case "Overhead" -> {
            matrix.translate(i * 0.45F, -0.42F, -0.72F);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(35.0F * i));
            float overheadArc = 60.0F - sin2 * 150.0F * strength;
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(overheadArc));
            matrix.translate(0.0F, 0.0F, sin1 * -0.10F * strength);
         }
         case "Slice" -> {
            matrix.translate(i * 0.56F, -0.42F, -0.72F);
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90.0F));
            matrix.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((-60.0F + sin2 * 130.0F * strength) * i));
            matrix.translate(0.0F, 0.0F, sin1 * -0.08F * strength);
         }
         case "Stab 2" -> {
            matrix.translate(i * 0.40F, -0.45F, -0.72F);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(35.0F * i));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-78.0F));
            matrix.translate(0.0F, 0.0F, sin2 * -0.42F * strength);
         }
         case "Stinger" -> {
            float thrustEnd = 0.3F;
            float thrust;
            if (swingProgress < thrustEnd) {
               float p = swingProgress / thrustEnd;
               thrust = MathHelper.sin(p * (float) Math.PI * 0.5F);
            } else {
               float p = (swingProgress - thrustEnd) / (1.0F - thrustEnd);
               thrust = MathHelper.cos(p * (float) Math.PI * 0.5F);
            }
            matrix.translate(i * 0.50F, -0.40F, -0.72F);
            matrix.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(50.0F * i));
            matrix.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-85.0F));
            matrix.translate(0.0F, 0.0F, thrust * -0.32F * strength);
            matrix.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(thrust * -8.0F * strength * i));
         }
         default -> matrix.translate(i * 0.56F, -0.52F, -0.72F);
      }
   }
}
