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

@IModule(name = "ClickGui", description = "Opens the ClickGUI menu", category = Category.MISC, bind = GLFW.GLFW_KEY_RIGHT_SHIFT)
@Environment(EnvType.CLIENT)
public class ClickGui extends Module {
    /** Общие визуальные настройки ClickGUI. */
    public static final SliderSetting blurStrength = new SliderSetting("Blur Strength", 25, 1, 45, 1);
    public static final ModeSetting guiStyle = new ModeSetting("GUI Style", "Minimalism",
            "Minimalism", "Liquid Glass");
    /** RealClient ClickGUI shader: Glass (default) or Blur, plus glass strength. */
    public static final ModeSetting shaderGUI = new ModeSetting("Shader", "Glass",
            "Glass", "Blur");
    public static final SliderSetting silaBlurs = new SliderSetting("Strength", 30.0, 0.1, 120.0, 0.1)
            .hidden(() -> !shaderGUI.is("Glass"));

    public static final TitleSetting generalTitle = new TitleSetting("General Settings");
    public static final ModeSetting appearancePreset = new ModeSetting("Interface Preset", "Custom",
            "Custom", "Light", "Balanced", "Atmosphere");
    public static final SliderSetting interfaceRounding = new SliderSetting("Interface Corner Radius", 0.3, 0.0, 1.0, 0.05);
    public static final SliderSetting setupBlurStrength = new SliderSetting("Blur Strength (0.0–0.3)", 0.3, 0.0, 0.3, 0.01);

    public static final ModeSetting hudVariation = new ModeSetting(
            "HUD Style", "Comfortable", "Comfortable", "Simple", "Classic");
    public static final BooleanSetting blur = new BooleanSetting("HUD Blur", true)
            .description("Blurs the game world only under HUD panels.");
    public static final SliderSetting blurStrengthHud = new SliderSetting("HUD Blur Intensity", 25, 1, 45, 1)
            .hidden(() -> !blur.get());
    public static final SliderSetting hudAlpha = new SliderSetting("HUD Panel Opacity", 0.75, 0.0, 1.0, 0.05);
    public static final BooleanSetting hudShadow = new BooleanSetting("HUD Panel Shadow", false)
            .description("Adds a soft shadow separating HUD from the game world.");
    public static final SliderSetting hudShadowBlur = new SliderSetting("HUD Shadow Softness", 10, 1, 30, 1)
            .hidden(() -> !hudShadow.get());
    public static final SliderSetting hudShadowSpread = new SliderSetting("HUD Shadow Size", 1.5, 0.0, 8.0, 0.5)
            .hidden(() -> !hudShadow.get());
    public static final SliderSetting hudShadowOpacity = new SliderSetting("HUD Shadow Brightness", 0.45, 0.05, 1.0, 0.05)
            .hidden(() -> !hudShadow.get());

    public static final TitleSetting hudEditorTitle = new TitleSetting("HUD Editor");
    public static final BooleanSetting hudGrid = new BooleanSetting("Grid", true);
    public static final SliderSetting hudGridDensity = new SliderSetting("Grid Density", 10, 4, 40, 1).hidden(() -> !hudGrid.get());
    public static final TitleSetting hudAlignmentTitle = new TitleSetting("Snapping And Guides");
    public static final BooleanSetting hudGuides = new BooleanSetting("Guides", true);
    public static final ModeSetting hudGuideStyle = new ModeSetting("Line Style", "Core", "Core", "Dashed").hidden(() -> !hudGuides.get());
    public static final SliderSetting hudGuideOpacity = new SliderSetting("Line Opacity", 0.6, 0.05, 1.0, 0.05).hidden(() -> !hudGuides.get());
    public static final BooleanSetting hudGuideClientColor = new BooleanSetting("Lines In Client Color", true).hidden(() -> !hudGuides.get());
    public static final HueSetting hudGuideColor = new HueSetting("Line Color", 60f).hidden(() -> !hudGuides.get() || hudGuideClientColor.get());
    public static final BooleanSetting hudCoords = new BooleanSetting("Coordinates", true);
    public static final BooleanSetting hudCenterSnap = new BooleanSetting("Snap To Center", true);
    public static final BooleanSetting hudEdgeSnap = new BooleanSetting("Snap To Edges", true);
    public static final BooleanSetting hudElementSnap = new BooleanSetting("Snap To Elements", true);
    public static final SliderSetting hudSnapStrength = new SliderSetting("Snap Strength", 6, 1, 20, 1);
    public static final BooleanSetting hudEditHints = new BooleanSetting("Editor Hints", true);

    public static final TitleSetting gui = new TitleSetting("ClickGUI");
    public static final TitleSetting guiAppearanceTitle = new TitleSetting("Style And Background");
    public static final ModeSetting guiAnimation = new ModeSetting(
            "ClickGUI Animation", "Size Animation", "Size Animation", "MacOS Window Animation");
    public static final BooleanSetting blurGui = new BooleanSetting("ClickGUI Blur", true)
            .description("Blurs the game world behind the menu and its popups.");
    public static final SliderSetting blurStrengthGui = new SliderSetting("ClickGUI Blur Strength", 25, 1, 45, 1)
            .hidden(() -> !blurGui.get());

    public static final TitleSetting guiEffectsTitle = new TitleSetting("Animation And Effects");
    public static final BooleanSetting motionBlurGui = new BooleanSetting("Motion Blur", true)
            .description("Leaves a soft trail behind moving ClickGUI elements.");
    public static final SliderSetting motionBlurStrength = new SliderSetting("Trail Intensity", 0.55, 0.05, 1.0, 0.05)
            .hidden(() -> !motionBlurGui.get());
    public static final SliderSetting motionBlurTrail = new SliderSetting("Trail Length", 6, 1, 10, 1)
            .hidden(() -> !motionBlurGui.get());
    public static final SliderSetting motionBlurSoftness = new SliderSetting("Trail Softness", 5, 1, 10, 1)
            .hidden(() -> !motionBlurGui.get());
    public static final BooleanSetting waterRippleGui = new BooleanSetting("Click Wave Effect", true)
            .description("Creates a ripple wave at the click point inside ClickGUI.");
    public static final SliderSetting cornerGui = new SliderSetting("ClickGUI Corner Radius", 10, 0, 25, 1);
    public static final BooleanSetting squircleGui = new BooleanSetting(
            "Smooth ClickGUI Corners", true)
            .description("Uses smooth corner rounding for the window and bottom panel.");
    public static final SliderSetting squircleCornerGui = new SliderSetting(
            "ClickGUI Corner Smoothness", 6, 4, 12, 1)
            .hidden(() -> !squircleGui.get());
    public static final BooleanSetting paintGui = new BooleanSetting(
            "Tint ClickGUI", true)
            .description("Tints the main window and bottom panel background with theme colors.");
    public static final SliderSetting guiAlpha = new SliderSetting("ClickGUI Background Opacity", 0.7, 0.0, 1.0, 0.05);
    public static final SliderSetting guiScale = new SliderSetting("ClickGUI Scale", 2.0, 0.5, 2.0, 0.05);
    public static final ModeSetting sort = new ModeSetting("Module Sort", "Alphabetical", "Alphabetical", "By Length");
    public static final TitleSetting guiAdvancedTitle = new TitleSetting("Opacity And Outline");
    public static final BooleanSetting shadowGUI = new BooleanSetting("ClickGUI Shadow", false)
            .description("Adds a black shadow around the main ClickGUI window.");
    public static final SliderSetting shadowStrength = new SliderSetting("Shadow Softness", 9, 1, 12, 1)
            .hidden(() -> !shadowGUI.get());
    public static final SliderSetting shadowAlpha = new SliderSetting("Shadow Opacity", 0.6f, 0.1f, 1, 0.1f)
            .hidden(() -> !shadowGUI.get());
    public static final BooleanSetting animatedGuiOutline = new BooleanSetting(
            "Animated ClickGUI Outline", false);
    public static final SliderSetting animatedGuiOutlineSpeed = new SliderSetting(
            "Outline Speed", 1.0, 0.2, 3.0, 0.1)
            .hidden(() -> !animatedGuiOutline.get());
    public static final SliderSetting animatedGuiOutlineAlpha = new SliderSetting(
            "Outline Brightness", 0.42, 0.05, 1.0, 0.05)
            .hidden(() -> !animatedGuiOutline.get());

    public static final TitleSetting colorTitle = new TitleSetting("Theme Editor");
    public static final ModeSetting colorMode = new ModeSetting("Color", "Theme", "Theme", "Custom", "Custom Gradient");
    public static final HueSetting customColor = new HueSetting("Primary Color", 40f)
            .hidden(() -> colorMode.is("Theme"));
    public static final HueSetting customColor2 = new HueSetting("Second Color", 200f)
            .hidden(() -> !colorMode.is("Custom Gradient"));
    public static final SliderSetting gradientSpeed = new SliderSetting("Gradient Speed", 1.0, 0.0, 4.0, 0.1)
            .hidden(() -> !colorMode.is("Custom Gradient"));


    public static final BooleanSetting shineHud = new BooleanSetting(
            "Moving HUD Glare", true)
            .description("Sweeps a soft diagonal glare across HUD panel backgrounds.");
    public static final BooleanSetting shineGui = new BooleanSetting(
            "Moving ClickGUI Glare", true)
            .description("Sweeps a soft diagonal glare across the ClickGUI window background.");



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
        migrateSetting(settings, "Interface Variation", "HUD Style");
        migrateModeValue(settings, "HUD Style", "Default", "Classic");
        migrateModeValue(settings, "HUD Style", "Modern", "Comfortable");
        migrateSetting(settings, "Blur", "HUD Blur");
        migrateSetting(settings, "Blur #2", "ClickGUI Blur");
        if (!settings.has("ClickGUI Blur") && settings.has("Blur")) {
            settings.add("ClickGUI Blur", settings.get("Blur").deepCopy());
        }
        migrateSetting(settings, "Blur Strength", "HUD Blur Intensity");
        migrateSetting(settings, "Blur Strength #2", "ClickGUI Blur Strength");
        migrateSetting(settings, "Opacity", "HUD Panel Opacity");
        migrateSetting(settings, "Opacity #2", "ClickGUI Background Opacity");
        migrateSetting(settings, "HUD Shadow", "HUD Panel Shadow");
        migrateSetting(settings, "Shadow Softness", "HUD Shadow Softness");
        migrateSetting(settings, "Shadow Size", "HUD Shadow Size");
        migrateSetting(settings, "Shadow Opacity", "HUD Shadow Brightness");
        migrateSetting(settings, "Motion Blur Click GUI", "Motion Blur");
        migrateSetting(settings, "Motion Blur Strength", "Trail Intensity");
        migrateSetting(settings, "Trail Blur", "Trail Softness");
        migrateSetting(settings, "Ripple Effect", "Click Wave Effect");
        migrateSetting(settings, "Corner Radius", "ClickGUI Corner Radius");
        migrateSetting(settings, "GUI Scale", "ClickGUI Scale");
        migrateSetting(settings, "Sorting", "Module Sort");
        migrateSetting(settings, "ClickGUI Glow", "ClickGUI Shadow");
        migrateSetting(settings, "Glow Strength", "Shadow Softness");
        migrateSetting(settings, "Glow Opacity", "Shadow Opacity");
        migrateSetting(settings, "Color Mode", "Color Source");
        migrateSetting(settings, "Custom Color", "Custom Color");

        JsonElement modeElement = settings.get("Color Source");
        if (modeElement != null) {
            if (modeElement.isJsonPrimitive()) {
                settings.addProperty("Color Source",
                        migrateLegacyColorMode(modeElement.getAsString()));
            } else if (modeElement.isJsonObject()) {
                JsonObject modeObject = modeElement.getAsJsonObject();
                if (modeObject.has("value")) {
                    modeObject.addProperty("value",
                            migrateLegacyColorMode(modeObject.get("value").getAsString()));
                }
            }
        }

        if (!settings.has("Custom Color") && settings.has("Color 1")) {
            settings.add("Custom Color", settings.get("Color 1").deepCopy());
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
        if ("Двух-Цветный".equalsIgnoreCase(mode)) return "Custom";
        if ("Установки".equalsIgnoreCase(mode)) return "Theme";
        return mode;
    }

    public static boolean isCustomColor() {
        return colorMode.is("Custom") || colorMode.is("Custom Gradient");
    }

    public static boolean isCustomGradient() {
        return colorMode.is("Custom Gradient");
    }

    public static void useThemeColors() {
        colorMode.index = colorMode.modes.indexOf("Theme");
        colorMode.currentMode = "Theme";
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
        return guiAnimation.is("MacOS Window Animation");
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
        return hudVariation.is("Simple");
    }

    public static boolean isLegacyHud() {
        return hudVariation.is("Classic");
    }
}
