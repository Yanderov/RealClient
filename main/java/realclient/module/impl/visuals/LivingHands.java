package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.glfw.GLFW;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;

@IModule(name = "Living Hands", description = "Живые анимации рук", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class LivingHands extends Module {

   public static LivingHands INSTANCE;

   private static volatile boolean lastAttackCrit = false;

   private final ModeSetting animationType = new ModeSetting("Тип анимации", "Дефолт", "Дефолт", "Новый");

   private final SliderSetting mainX = new SliderSetting("Основная рука X", 0.0, -1.0, 1.0, 0.01);
   private final SliderSetting mainY = new SliderSetting("Основная рука Y", 0.0, -1.0, 1.0, 0.01);
   private final SliderSetting mainZ = new SliderSetting("Основная рука Z", 0.0, -1.0, 1.0, 0.01);
   private final SliderSetting offX = new SliderSetting("Второстепенная рука X", 0.0, -1.0, 1.0, 0.01);
   private final SliderSetting offY = new SliderSetting("Второстепенная рука Y", 0.0, -1.0, 1.0, 0.01);
   private final SliderSetting offZ = new SliderSetting("Второстепенная рука Z", 0.0, -1.0, 1.0, 0.01);

   // В покое (нет удара/смены предмета/использования) скрипты рук пересчитываются не чаще этой частоты, между
   // пересчётами применяется последний результат. 240 = каждый кадр (без ограничения). Анимации ударов всегда полные.
   private final SliderSetting scriptHz = new SliderSetting("Частота анимации в покое (Гц)", 60.0, 20.0, 240.0, 5.0);

   private final BindSettings inspectKey = new BindSettings("Клавиша осмотра", GLFW.GLFW_KEY_C);

   public LivingHands() {
      INSTANCE = this;
      this.addSettings(new Setting[]{animationType, mainX, mainY, mainZ, offX, offY, offZ, scriptHz, inspectKey});
   }

   public static boolean isEnabled() {
      return INSTANCE != null && INSTANCE.enable;
   }

   public static int getSwingStyle() {
      return 0;
   }

   public static int getAnimationMode() {
      return (INSTANCE != null && INSTANCE.animationType.is("Новый")) ? 1 : 0;
   }

   public static void notifyAttackCrit(boolean crit) {
      lastAttackCrit = crit;
   }

   public static double getCrit() {
      return lastAttackCrit ? 1.0 : 0.0;
   }

   public static double getMainX() { return INSTANCE == null ? 0.0 : INSTANCE.mainX.get(); }
   public static double getMainY() { return INSTANCE == null ? 0.0 : INSTANCE.mainY.get(); }
   public static double getMainZ() { return INSTANCE == null ? 0.0 : INSTANCE.mainZ.get(); }
   public static double getOffX() { return INSTANCE == null ? 0.0 : INSTANCE.offX.get(); }
   public static double getOffY() { return INSTANCE == null ? 0.0 : INSTANCE.offY.get(); }
   public static double getOffZ() { return INSTANCE == null ? 0.0 : INSTANCE.offZ.get(); }

   public static float getScriptHz() {
      return INSTANCE == null ? 240.0F : INSTANCE.scriptHz.get().floatValue();
   }

   public static int getInspectKey() {
      return INSTANCE == null ? GLFW.GLFW_KEY_C : INSTANCE.inspectKey.key;
   }
}
