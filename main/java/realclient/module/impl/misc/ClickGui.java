package realclient.module.impl.misc;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.glfw.GLFW;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ButtonSetting;
import realclient.module.api.setting.impl.HueSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.api.setting.impl.TitleSetting;
import realclient.utils.render.utils.ClientSound;

@IModule(name = "ClickGui", description = "Открывает меню ClickGUI", category = Category.MISC, bind = GLFW.GLFW_KEY_RIGHT_SHIFT)
@Environment(EnvType.CLIENT)
public class ClickGui extends Module {
    /** Общие визуальные настройки ClickGUI. */
    public static final SliderSetting blurStrength = new SliderSetting("Сила размытия", 25, 1, 45, 1);
    public static final ModeSetting guiStyle = new ModeSetting("Стиль GUI", "Минимализм",
            "Минимализм", "Жидкое стекло");
    /** RealClient ClickGUI shader: Glass (default) or Blur, plus glass strength. */
    public static final ModeSetting shaderGUI = new ModeSetting("Шейдер", "Glass",
            "Glass", "Blur");
    public static final SliderSetting silaBlurs = new SliderSetting("Сила", 30.0, 0.1, 120.0, 0.1)
            .hidden(() -> !shaderGUI.is("Glass"));

    public static final TitleSetting generalTitle = new TitleSetting("Основные настройки");
    public static final ModeSetting appearancePreset = new ModeSetting("Пресет интерфейса", "Кастом",
            "Кастом", "Лёгкий", "Баланс", "Атмосфера");
    public static final SliderSetting interfaceRounding = new SliderSetting("Скругление интерфейса", 0.3, 0.0, 1.0, 0.05);
    public static final SliderSetting setupBlurStrength = new SliderSetting("Сила размытия (0.0–0.3)", 0.3, 0.0, 0.3, 0.01);

    public static final ModeSetting hudVariation = new ModeSetting(
            "Стиль HUD", "Удобный", "Удобный", "Простой", "Классический");
    public static final BooleanSetting blur = new BooleanSetting("Размытие HUD", true)
            .description("Размывает игровой мир только под панелями HUD.");
    public static final SliderSetting blurStrengthHud = new SliderSetting("Интенсивность размытия HUD", 25, 1, 45, 1)
            .hidden(() -> !blur.get());
    public static final SliderSetting hudAlpha = new SliderSetting("Прозрачность панелей HUD", 0.75, 0.0, 1.0, 0.05);
    public static final BooleanSetting hudShadow = new BooleanSetting("Тень панелей HUD", false)
            .description("Добавляет мягкую тень и отделяет HUD от игрового мира.");
    public static final SliderSetting hudShadowBlur = new SliderSetting("Мягкость тени HUD", 10, 1, 30, 1)
            .hidden(() -> !hudShadow.get());
    public static final SliderSetting hudShadowSpread = new SliderSetting("Размер тени HUD", 1.5, 0.0, 8.0, 0.5)
            .hidden(() -> !hudShadow.get());
    public static final SliderSetting hudShadowOpacity = new SliderSetting("Яркость тени HUD", 0.45, 0.05, 1.0, 0.05)
            .hidden(() -> !hudShadow.get());

    public static final TitleSetting hudEditorTitle = new TitleSetting("Редактор HUD");
    public static final BooleanSetting hudGrid = new BooleanSetting("Сетка", true);
    public static final SliderSetting hudGridDensity = new SliderSetting("Плотность сетки", 10, 4, 40, 1).hidden(() -> !hudGrid.get());
    public static final TitleSetting hudAlignmentTitle = new TitleSetting("Привязка и направляющие");
    public static final BooleanSetting hudGuides = new BooleanSetting("Направляющие", true);
    public static final ModeSetting hudGuideStyle = new ModeSetting("Стиль линий", "Сплошные", "Сплошные", "Пунктир").hidden(() -> !hudGuides.get());
    public static final SliderSetting hudGuideOpacity = new SliderSetting("Прозрачность линий", 0.6, 0.05, 1.0, 0.05).hidden(() -> !hudGuides.get());
    public static final BooleanSetting hudGuideClientColor = new BooleanSetting("Линии цветом клиента", true).hidden(() -> !hudGuides.get());
    public static final HueSetting hudGuideColor = new HueSetting("Цвет линий", 60f).hidden(() -> !hudGuides.get() || hudGuideClientColor.get());
    public static final BooleanSetting hudCoords = new BooleanSetting("Координаты", true);
    public static final BooleanSetting hudCenterSnap = new BooleanSetting("Привязка к центру", true);
    public static final BooleanSetting hudEdgeSnap = new BooleanSetting("Привязка к краям", true);
    public static final BooleanSetting hudElementSnap = new BooleanSetting("Привязка к элементам", true);
    public static final SliderSetting hudSnapStrength = new SliderSetting("Сила привязки", 6, 1, 20, 1);
    public static final BooleanSetting hudEditHints = new BooleanSetting("Подсказки редактора", true);

    public static final TitleSetting gui = new TitleSetting("ClickGUI");
    public static final TitleSetting guiAppearanceTitle = new TitleSetting("Стиль и фон");
    public static final ModeSetting guiAnimation = new ModeSetting(
            "Анимация ClickGUI", "Анимация по размеру", "Анимация по размеру", "Анимация окон MacOS");
    public static final BooleanSetting blurGui = new BooleanSetting("Размытие ClickGUI", true)
            .description("Размывает игровой мир за меню и его всплывающими окнами.");
    public static final SliderSetting blurStrengthGui = new SliderSetting("Сила размытия ClickGUI", 25, 1, 45, 1)
            .hidden(() -> !blurGui.get());

    public static final TitleSetting guiEffectsTitle = new TitleSetting("Анимация и эффекты");
    public static final BooleanSetting motionBlurGui = new BooleanSetting("Размытие движения", true)
            .description("Оставляет мягкий шлейф за движущимися элементами ClickGUI.");
    public static final SliderSetting motionBlurStrength = new SliderSetting("Интенсивность шлейфа", 0.55, 0.05, 1.0, 0.05)
            .hidden(() -> !motionBlurGui.get());
    public static final SliderSetting motionBlurTrail = new SliderSetting("Длина шлейфа", 6, 1, 10, 1)
            .hidden(() -> !motionBlurGui.get());
    public static final SliderSetting motionBlurSoftness = new SliderSetting("Мягкость шлейфа", 5, 1, 10, 1)
            .hidden(() -> !motionBlurGui.get());
    public static final BooleanSetting waterRippleGui = new BooleanSetting("Эффект волны при клике", true)
            .description("Создаёт расходящуюся волну в точке нажатия внутри ClickGUI.");
    public static final SliderSetting cornerGui = new SliderSetting("Скругление окна ClickGUI", 10, 0, 25, 1);
    public static final BooleanSetting squircleGui = new BooleanSetting(
            "Плавное скругление ClickGUI", true)
            .description("Использует плавную форму скругления окна и нижней панели.");
    public static final SliderSetting squircleCornerGui = new SliderSetting(
            "Плавность скругления ClickGUI", 6, 4, 12, 1)
            .hidden(() -> !squircleGui.get());
    public static final BooleanSetting paintGui = new BooleanSetting(
            "Окрашивать ClickGUI", true)
            .description("Окрашивает фон основного окна и нижней панели цветами выбранной темы.");
    public static final SliderSetting guiAlpha = new SliderSetting("Прозрачность фона ClickGUI", 0.7, 0.0, 1.0, 0.05);
    public static final SliderSetting guiScale = new SliderSetting("Масштаб ClickGUI", 2.0, 0.5, 2.0, 0.05);
    public static final ModeSetting sort = new ModeSetting("Сортировка модулей", "По алфавиту", "По алфавиту", "По длине");
    public static final TitleSetting guiAdvancedTitle = new TitleSetting("Прозрачность и контур");
    public static final BooleanSetting shadowGUI = new BooleanSetting("Тень ClickGUI", false)
            .description("Добавляет чёрную тень вокруг основного окна ClickGUI.");
    public static final SliderSetting shadowStrength = new SliderSetting("Мягкость тени", 9, 1, 12, 1)
            .hidden(() -> !shadowGUI.get());
    public static final SliderSetting shadowAlpha = new SliderSetting("Прозрачность тени", 0.6f, 0.1f, 1, 0.1f)
            .hidden(() -> !shadowGUI.get());
    public static final BooleanSetting animatedGuiOutline = new BooleanSetting(
            "Анимированная обводка ClickGUI", false);
    public static final SliderSetting animatedGuiOutlineSpeed = new SliderSetting(
            "Скорость обводки", 1.0, 0.2, 3.0, 0.1)
            .hidden(() -> !animatedGuiOutline.get());
    public static final SliderSetting animatedGuiOutlineAlpha = new SliderSetting(
            "Яркость обводки", 0.42, 0.05, 1.0, 0.05)
            .hidden(() -> !animatedGuiOutline.get());

    public static final TitleSetting colorTitle = new TitleSetting("Редактор темы");
    public static final ModeSetting colorMode = new ModeSetting("Цвет", "Тема", "Тема", "Свой", "Свой градиент");
    public static final HueSetting customColor = new HueSetting("Основной цвет", 40f)
            .hidden(() -> colorMode.is("Тема"));
    public static final HueSetting customColor2 = new HueSetting("Второй цвет", 200f)
            .hidden(() -> !colorMode.is("Свой градиент"));
    public static final SliderSetting gradientSpeed = new SliderSetting("Скорость переливания", 1.0, 0.0, 4.0, 0.1)
            .hidden(() -> !colorMode.is("Свой градиент"));


    public static final BooleanSetting shineHud = new BooleanSetting(
            "Движущийся блик HUD", true)
            .description("Проводит мягкий диагональный блик по фону панелей HUD.");
    public static final BooleanSetting shineGui = new BooleanSetting(
            "Движущийся блик ClickGUI", true)
            .description("Проводит мягкий диагональный блик по фону окна ClickGUI.");



    public ClickGui() {
        this.hiddenFromGui = true;
        this.addSettings(
            appearancePreset, setupBlurStrength,
            hudEditorTitle, hudGrid, hudGridDensity, hudGuides, hudGuideStyle, hudGuideOpacity,
            hudGuideClientColor, hudGuideColor, hudCenterSnap, hudEdgeSnap,
            hudElementSnap, hudSnapStrength, hudCoords, hudEditHints,
                gui, guiAnimation, blurGui, blurStrength, guiStyle, shaderGUI, silaBlurs,
                motionBlurGui, motionBlurStrength, motionBlurTrail,
                motionBlurSoftness, waterRippleGui, shineGui,
                guiAlpha, guiScale, shadowGUI, shadowStrength, shadowAlpha,
            animatedGuiOutline, animatedGuiOutlineSpeed, animatedGuiOutlineAlpha,
            colorTitle, colorMode, customColor, customColor2, gradientSpeed
        );
    }

    @Override
    public void load(JsonObject object) {
        JsonObject migrated = object == null ? null : object.deepCopy();
        if (migrated != null && migrated.has("Settings")
                && migrated.get("Settings").isJsonObject()) {
            migrateLegacySettings(migrated.getAsJsonObject("Settings"));
        }
        super.load(migrated);
    }

    private static void migrateLegacySettings(JsonObject settings) {
        migrateSetting(settings, "Вариация интерфейса", "Стиль HUD");
        migrateModeValue(settings, "Стиль HUD", "Default", "Классический");
        migrateModeValue(settings, "Стиль HUD", "Modern", "Удобный");
        migrateSetting(settings, "Размытие", "Размытие HUD");
        migrateSetting(settings, "Размытие#2", "Размытие ClickGUI");
        if (!settings.has("Размытие ClickGUI") && settings.has("Размытие")) {
            settings.add("Размытие ClickGUI", settings.get("Размытие").deepCopy());
        }
        migrateSetting(settings, "Сила размытия", "Интенсивность размытия HUD");
        migrateSetting(settings, "Сила размытия#2", "Сила размытия ClickGUI");
        migrateSetting(settings, "Прозрачность", "Прозрачность панелей HUD");
        migrateSetting(settings, "Прозрачность#2", "Прозрачность фона ClickGUI");
        migrateSetting(settings, "Тень HUD", "Тень панелей HUD");
        migrateSetting(settings, "Мягкость тени", "Мягкость тени HUD");
        migrateSetting(settings, "Размер тени", "Размер тени HUD");
        migrateSetting(settings, "Прозрачность тени", "Яркость тени HUD");
        migrateSetting(settings, "Motion Blur Click GUI", "Размытие движения");
        migrateSetting(settings, "Сила Motion Blur", "Интенсивность шлейфа");
        migrateSetting(settings, "Размытие шлейфа", "Мягкость шлейфа");
        migrateSetting(settings, "Ripple Effect", "Эффект волны при клике");
        migrateSetting(settings, "Скругление углов", "Скругление окна ClickGUI");
        migrateSetting(settings, "Масштаб GUI", "Масштаб ClickGUI");
        migrateSetting(settings, "Сортировка", "Сортировка модулей");
        migrateSetting(settings, "Свечение Click GUI", "Тень ClickGUI");
        migrateSetting(settings, "Сила свечения", "Мягкость тени");
        migrateSetting(settings, "Прозрачность свечения", "Прозрачность тени");
        migrateSetting(settings, "Режим цвета", "Источник цвета");
        migrateSetting(settings, "Свой цвет", "Пользовательский цвет");

        JsonElement modeElement = settings.get("Источник цвета");
        if (modeElement != null) {
            if (modeElement.isJsonPrimitive()) {
                settings.addProperty("Источник цвета",
                        migrateLegacyColorMode(modeElement.getAsString()));
            } else if (modeElement.isJsonObject()) {
                JsonObject modeObject = modeElement.getAsJsonObject();
                if (modeObject.has("value")) {
                    modeObject.addProperty("value",
                            migrateLegacyColorMode(modeObject.get("value").getAsString()));
                }
            }
        }

        if (!settings.has("Пользовательский цвет") && settings.has("Цвет 1")) {
            settings.add("Пользовательский цвет", settings.get("Цвет 1").deepCopy());
        }
    }

    private static void migrateSetting(JsonObject settings, String oldName, String newName) {
        if (!settings.has(newName) && settings.has(oldName)) {
            settings.add(newName, settings.get(oldName).deepCopy());
        }
    }

    private static void migrateModeValue(JsonObject settings, String settingName,
                                         String oldValue, String newValue) {
        JsonElement element = settings.get(settingName);
        if (element == null) return;
        if (element.isJsonPrimitive() && oldValue.equalsIgnoreCase(element.getAsString())) {
            settings.addProperty(settingName, newValue);
        } else if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            if (object.has("value") && oldValue.equalsIgnoreCase(object.get("value").getAsString())) {
                object.addProperty("value", newValue);
            }
        }
    }

    private static String migrateLegacyColorMode(String mode) {
        if ("Двух-Цветный".equalsIgnoreCase(mode)) return "Свой";
        if ("Установки".equalsIgnoreCase(mode)) return "Тема";
        return mode;
    }

    public static boolean isCustomColor() {
        return colorMode.is("Свой") || colorMode.is("Свой градиент");
    }

    public static boolean isCustomGradient() {
        return colorMode.is("Свой градиент");
    }

    public static void useThemeColors() {
        colorMode.index = colorMode.modes.indexOf("Тема");
        colorMode.currentMode = "Тема";
    }

    public static int getGuideColor(int alpha) {
        int a = Math.max(0, Math.min(255, alpha));
        if (hudGuideClientColor.get()) {
            return realclient.utils.render.ColorUtil.replAlpha(
                    realclient.renderengine.render.Renderer2D.ColorUtil.getClientColor(), a);
        }
        java.awt.Color c = hudGuideColor.getColor();
        return realclient.utils.render.ColorUtil.getColor(c.getRed(), c.getGreen(), c.getBlue(), a);
    }

    public static float getGuiCorner() {
        return (float) cornerGui.current;
    }

    public static float getGuiSquirt() {
        return squircleGui.get() ? squircleCornerGui.get().floatValue() : 0f;
    }

    public static boolean isGuiSquircle() {
        return squircleGui.get();
    }

    public static boolean isAppleGuiAnimation() {
        return guiAnimation.is("Анимация окон MacOS");
    }

    public static boolean isGlassStyle() {
        // Glass lives on the HUD only (Hud shader type); ClickGUI and menus always use blur/flat surfaces.
        return false;
    }

    public static boolean isGuiLiquidGlass() {
        return false;
    }

    public static float getHudAlpha() {
        return (float) hudAlpha.current;
    }

    public static boolean isSimpleHud() {
        return hudVariation.is("Простой");
    }

    public static boolean isLegacyHud() {
        return hudVariation.is("Классический");
    }
}
