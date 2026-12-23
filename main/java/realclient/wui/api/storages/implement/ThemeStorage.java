package realclient.wui.api.storages.implement;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import realclient.wui.Wonderful;
import realclient.wui.api.storages.implement.helpertstorages.Theme;
import realclient.wui.api.utils.color.ColorUtils;

import java.awt.*;
import java.util.Arrays;

@Getter
@Setter
public class ThemeStorage {

    private ObjectArrayList<Themes> themeList = new ObjectArrayList<>();
    private Themes themes;

    public ThemeStorage() {
        this.onInitialize();
    }

    private void onInitialize() {
        this.themeList.addAll(Arrays.asList(
                Themes.Purple,
                Themes.Red,
                Themes.Blue,
                Themes.Green,
                Themes.Pink,
                Themes.Orange,
                Themes.Blues,
                Themes.Yellows,
                Themes.Night,
                Themes.BlackWhite
        ));
        this.themes = this.themeList.get(0);
        try {
            java.io.File file = new java.io.File(realclient.utils.config.RealClientPaths.dataDirectory(), "gui_theme.txt");
            if (file.exists()) {
                String saved = java.nio.file.Files.readString(file.toPath()).trim();
                for (Themes theme : this.themeList) {
                    if (theme.name().equals(saved)) this.themes = theme;
                }
            }
        } catch (Exception ignored) {
        }
    }

    public void setThemes(Themes themes) {
        this.themes = themes;
        try {
            java.io.File file = new java.io.File(realclient.utils.config.RealClientPaths.dataDirectory(), "gui_theme.txt");
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            java.nio.file.Files.writeString(file.toPath(), themes.name());
        } catch (Exception ignored) {
        }
    }

    @RequiredArgsConstructor @Getter
    public enum Themes {
        Custom(new Theme("Rainbow", ColorUtils.rgba(255, 255, 255, 0))),
        Purple(new Theme("Lavender", ColorUtils.rgba(190, 143, 255, 255), ColorUtils.darken(ColorUtils.rgba(190, 143, 255, 255), 0.35F))),
        Red(new Theme("Blood", ColorUtils.rgba(230, 50, 57, 255), ColorUtils.darken(ColorUtils.rgba(230, 50, 57, 255), 0.35f))),
        Blue(new Theme("Ocean", ColorUtils.rgba(95, 113, 191, 255), ColorUtils.darken(ColorUtils.rgba(95, 113, 191, 255), 0.35f))),
        Green(new Theme("Emerald", ColorUtils.rgba(60, 220, 140, 255), ColorUtils.darken(ColorUtils.rgba(60, 220, 140, 255), 0.35f))),
        Pink(new Theme("Rose", ColorUtils.rgba(255, 120, 190, 255), ColorUtils.darken(ColorUtils.rgba(255, 120, 190, 255), 0.35f))),
        Orange(new Theme("Gold", ColorUtils.rgba(252, 192, 88, 255), ColorUtils.darken(ColorUtils.rgba(252, 192, 88, 255), 0.35f))),
        Blues(new Theme("Diamond", ColorUtils.rgba(125, 217, 250, 255), ColorUtils.darken(ColorUtils.rgba(125, 217, 250, 255), 0.35f))),
        Yellows(new Theme("Sun", ColorUtils.rgba(252, 231, 88, 255), ColorUtils.darken(ColorUtils.rgba(252, 231, 88, 255), 0.35f))),
        BlackWhite(new Theme("Black & White", ColorUtils.rgba(235, 235, 235, 255), ColorUtils.rgba(235, 235, 235, 255))),
        Night(new Theme("Night", ColorUtils.rgba(125, 110, 255, 255), ColorUtils.darken(ColorUtils.rgba(125, 110, 255, 255), 0.35f)));

        final Theme theme;
    }
}
