package vesence.ui.clickgui.component.setting;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.utils.render.math.animation.anim.util.Animation2;
import vesence.utils.render.math.animation.anim.util.Easings;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

@Environment(EnvType.CLIENT)
public final class ModeSettingAnimationState {
   private static final Map<ModeSetting, Map<String, EntryState>> STATES = new WeakHashMap<>();

   private ModeSettingAnimationState() {
   }

   public static float[] position(String surface, ModeSetting setting, String mode,
                                  float targetX, float targetY, boolean update) {
      EntryState state = state(surface, setting, mode);
      if (!state.positionInitialized) {
         initialize(state.x, targetX);
         initialize(state.y, targetY);
         state.positionInitialized = true;
      } else if (update) {
         animate(state.x, targetX, 0.28);
         animate(state.y, targetY, 0.28);
      }
      return new float[]{state.x.get(), state.y.get()};
   }

   public static float favorite(String surface, ModeSetting setting, String mode, boolean update) {
      EntryState state = state(surface, setting, mode);
      float target = setting.isFavorite(mode) ? 1.0f : 0.0f;
      if (!state.favoriteInitialized) {
         initialize(state.favorite, target);
         state.favoriteInitialized = true;
      } else if (update) {
         animate(state.favorite, target, 0.24);
      }
      return state.favorite.get();
   }

   private static EntryState state(String surface, ModeSetting setting, String mode) {
      Map<String, EntryState> settingStates = STATES.computeIfAbsent(setting, ignored -> new HashMap<>());
      return settingStates.computeIfAbsent(surface + '\u0000' + mode, ignored -> new EntryState());
   }

   private static void initialize(Animation2 animation, float value) {
      animation.setValue(value)
            .setPrevValue(value)
            .setFromValue(value)
            .setToValue(value)
            .setDuration(0)
            .setStart(0);
   }

   private static void animate(Animation2 animation, float target, double duration) {
      animation.update();
      if (Math.abs(animation.getToValue() - target) > 0.0001) {
         animation.run(target, duration, Easings.CUBIC_OUT, false);
      }
   }

   private static final class EntryState {
      private final Animation2 x = new Animation2();
      private final Animation2 y = new Animation2();
      private final Animation2 favorite = new Animation2();
      private boolean positionInitialized;
      private boolean favoriteInitialized;
   }
}
