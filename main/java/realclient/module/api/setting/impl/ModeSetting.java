package realclient.module.api.setting.impl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.module.api.setting.Setting;
import realclient.utils.render.math.animation.Animation;
import realclient.utils.render.math.animation.impl.EaseInOutQuad;
import realclient.utils.render.math.animation.anim.util.Animation2;

@Environment(EnvType.CLIENT)
public class ModeSetting extends Setting {
   public final List<String> modes;
   public String currentMode;
   private final String defaultMode;
   public String description;
   public Animation animation = new EaseInOutQuad(300, 1.0);
   public int index;
   public boolean opened;
   public Animation2 openAnimation = new Animation2();
   private int preferredColumns;
   private final Set<String> favoriteModes = new LinkedHashSet<>();

   public ModeSetting(String name, String currentMode, String... options) {
      this.name = name;
      List<String> normalizedModes = new ArrayList<>();
      if (options != null) {
         for (String option : options) {
            if (option != null && !option.isBlank() && !normalizedModes.contains(option)) {
               normalizedModes.add(option);
            }
         }
      }

      String requestedMode = currentMode == null ? "" : currentMode.trim();
      if (normalizedModes.isEmpty()) {
         normalizedModes.add(requestedMode.isEmpty() ? "По умолчанию" : requestedMode);
      }

      int resolvedIndex = -1;
      for (int i = 0; i < normalizedModes.size(); i++) {
         if (normalizedModes.get(i).equalsIgnoreCase(requestedMode)) {
            resolvedIndex = i;
            break;
         }
      }
      if (resolvedIndex < 0) {
         String fallbackMode = requestedMode.isEmpty() ? normalizedModes.get(0) : requestedMode;
         normalizedModes.add(0, fallbackMode);
         resolvedIndex = 0;
         System.err.println("[RealClient] ModeSetting '" + name
                 + "' had a default mode missing from its options: '" + fallbackMode
                 + "'. The value was added automatically.");
      }

      this.modes = Collections.unmodifiableList(normalizedModes);
      this.index = resolvedIndex;
      this.currentMode = this.modes.get(resolvedIndex);
      this.defaultMode = this.currentMode;
   }

   public String getDefault() {
      return this.defaultMode;
   }

   public String get() {
      return this.currentMode;
   }

   public boolean is(String mode) {
      return this.currentMode.equalsIgnoreCase(mode);
   }

   public void set(String mode) {
      if (mode != null && this.modes.contains(mode)) {
         this.currentMode = mode;
         this.index = this.modes.indexOf(mode);
      }
   }

   public boolean isFavorite(String mode) {
      if (mode == null) return false;
      for (String favorite : this.favoriteModes) {
         if (favorite.equalsIgnoreCase(mode)) return true;
      }
      return false;
   }

   public boolean toggleFavorite(String mode) {
      if (mode == null || !this.modes.contains(mode)) return false;
      String existing = null;
      for (String favorite : this.favoriteModes) {
         if (favorite.equalsIgnoreCase(mode)) {
            existing = favorite;
            break;
         }
      }
      if (existing != null) {
         this.favoriteModes.remove(existing);
         return false;
      }
      this.favoriteModes.add(mode);
      return true;
   }

   public List<String> getDisplayModes(boolean includeCurrent) {
      List<String> result = new ArrayList<>(this.modes.size());
      for (String mode : this.modes) {
         if (includeCurrent || !this.is(mode)) result.add(mode);
      }
      return result;
   }

   public List<String> getFavoriteModes() {
      return Collections.unmodifiableList(new ArrayList<>(this.favoriteModes));
   }

   public int getPreferredColumns() {
      return this.preferredColumns;
   }

   public ModeSetting columns(int columns) {
      this.preferredColumns = Math.max(0, columns);
      return this;
   }

   public void setFavoriteModes(Iterable<String> modes) {
      this.favoriteModes.clear();
      if (modes == null) return;
      for (String mode : modes) {
         if (mode != null && this.modes.contains(mode)) this.favoriteModes.add(mode);
      }
   }

   public ModeSetting hidden(Supplier<Boolean> hidden) {
      this.hidden = hidden;
      return this;
   }
}
