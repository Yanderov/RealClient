package realclient.module.impl.visuals;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.awt.Color;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import realclient.event.EventInit;
import realclient.event.render.GlassHandsRenderEvent;
import realclient.event.render.HandShadowRenderEvent;
import realclient.event.player.AttackEvent;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.HueSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.renderengine.postfx.GlassHandsRenderer;
import realclient.renderengine.postfx.HandShaderRenderer;
import realclient.renderengine.postfx.HandShadowTrailRenderer;
import realclient.renderengine.postfx.RelevantHandFireRenderer;
import realclient.renderengine.postfx.ShaderHandsOverlayRenderer;
import realclient.renderengine.itemfill.ItemFillPipeline;
import realclient.renderengine.render.Renderer2D;
import realclient.renderengine.render.pipeline.MaskDiffPipeline;

@IModule(name = "Shader Hands", description = "Шейдерный эффект на руках", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class ShaderHands extends Module {
    private static final String FILL = "Заливка";
    private static final String WAVES = "Волны";
    private static final String OUTLINE = "Обводка";
    private static final String BLOCK_SHADER = "Пушичка ваще";
    private static final String HAND_SHADER = "Окрашивание";
    private static final String FIRE_TRAIL = "Огненный след";

    public static ShaderHands INSTANCE;
    private static boolean renderingItemFill;
    private final int[] rainbowPalette = new int[3];
    private final int[] customPalette = new int[1];
    private final int[] themePalette1 = new int[1];
    private final int[] themePalette2 = new int[2];
    private final int[] themePalette3 = new int[3];
    public final BooleanSetting shadowTrail = new BooleanSetting("След тени", true)
        .hidden(() -> !isOutlineMode());

    public final MultiBooleanSetting fillEffects = new MultiBooleanSetting("Режим заливки",
        new BooleanSetting(FILL, true),
        new BooleanSetting(WAVES, false),
        new BooleanSetting(OUTLINE, false),
        new BooleanSetting(BLOCK_SHADER, false),
        new BooleanSetting(HAND_SHADER, false),
        new BooleanSetting(FIRE_TRAIL, false));
    public final ModeSetting colorMode = new ModeSetting("Цвет", "Тема", "Радужный", "Тема", "Свой")
        .hidden(() -> !hasColorEffect());

    public final HueSetting customColor = (HueSetting) new HueSetting("Цвет свой", 68.5F, 0.459F, 1.0F)
        .hidden(() -> !hasColorEffect() || !colorMode.is("Свой"));
    public final SliderSetting alpha = new SliderSetting("Прозрачность эффекта", 0.19, 0.0, 1.0, 0.01)
        .hidden(() -> !isFillMode() && !isWaveMode());
    public final ModeSetting silentrotFillType = new ModeSetting(
        "Тип заливки", "Glass", "Glass", "Solid", "Plasma", "Aurora"
    ).hidden(() -> !isFillMode());
    public final SliderSetting silentrotFillSpeed = new SliderSetting("Скорость заливки", 1.0, 0.1, 5.0, 0.1)
        .hidden(() -> !isFillMode() || !(silentrotFillType.is("Plasma") || silentrotFillType.is("Aurora")));
    public final BooleanSetting silentrotBothHands = new BooleanSetting("Обе руки", true);
    public final SliderSetting silentrotGlassBlur = new SliderSetting("Glass Blur", 19.0, 0.0, 60.0, 1.0)
        .hidden(() -> !isFillMode() || !silentrotFillType.is("Glass"));
    public final BooleanSetting silentrotGlassMirror = new BooleanSetting("Mirror", true)
        .hidden(() -> !isFillMode() || !silentrotFillType.is("Glass"));
    public final BooleanSetting silentrotGlowEnabled = new BooleanSetting("Silent Glow", true);
    public final MultiBooleanSetting outlineEffects = new MultiBooleanSetting("Режим",
        new BooleanSetting("Обводка", true),
        new BooleanSetting("Свечение", true),
        new BooleanSetting("Анимация", false))
        .hidden(() -> !isOutlineMode());
    public final SliderSetting outlineWidth = new SliderSetting("Толщина обводки", 2.0, 1.0, 5.0, 0.5)
        .hidden(() -> !isOutlineMode() || !outlineEffects.get("Обводка"));
    public final SliderSetting glowStrength = new SliderSetting("Сила свечения", 6.0, 3.0, 10.0, 1.0)
        .hidden(() -> !isOutlineMode() || !outlineEffects.get("Свечение") || this.silentrotGlowType.is("Electric"));
    public final SliderSetting silentrotGlowStrength = new SliderSetting("Glow Strength", 1.0, 0.0, 1.0, 0.01)
        .hidden(() -> !hasSilentGlow() || this.silentrotGlowType.is("Electric"));
    public final SliderSetting classicGlowRadius = new SliderSetting("Glow Radius", 18.0, 1.0, 50.0, 1.0)
        .hidden(() -> !hasSilentGlow() || this.silentrotGlowType.is("Electric"));
    public final BooleanSetting classicGlowFlame = new BooleanSetting("Flame", true)
        .hidden(() -> !hasSilentGlow() || this.silentrotGlowType.is("Electric"));
    public final SliderSetting classicFlameSpeed = new SliderSetting("Flame Speed", 1.1, 0.1, 5.0, 0.1)
        .hidden(() -> !hasClassicGlowFlame());
    public final SliderSetting classicFlameTrail = new SliderSetting("Flame Trail", 1.0, 0.0, 1.0, 0.01)
        .hidden(() -> !hasClassicGlowFlame());
    public final SliderSetting animationSpeed = new SliderSetting("Скорость анимации", 0.5, 0.3, 1.5, 0.1)
        .hidden(() -> !isOutlineMode() || !outlineEffects.get("Анимация"));
    public final ModeSetting silentrotGlowType = new ModeSetting(
        "Тип свечения", "Classic", "Classic", "Electric"
    ).hidden(() -> !hasSilentGlow());
    public final SliderSetting electricGlowStrength = new SliderSetting("Сила Electric", 0.65, 0.0, 1.0, 0.05)
        .hidden(() -> !isElectricGlow());
    public final SliderSetting electricGlowSpeed = new SliderSetting("Скорость Electric", 0.7, 0.1, 2.0, 0.05)
        .hidden(() -> !isElectricGlow());
    public final SliderSetting electricGlowRadius = new SliderSetting("Радиус Electric", 18.0, 3.0, 24.0, 1.0)
        .hidden(() -> !isElectricGlow());
    public final BooleanSetting electricGlowTrail = new BooleanSetting("След Electric", true)
        .hidden(() -> !isElectricGlow());

    public final ModeSetting blockHandsShader = new ModeSetting(
        "Шейдер рук", "Cloud", "Default", "Cloud", "Rainbow", "Water", "Ocean"
    ).hidden(() -> !isBlockHighlightHandsMode());
    public final BooleanSetting blockHandsCustomSettings = new BooleanSetting(
        "Настраивать шейдер", false
    ).hidden(() -> !isBlockHighlightHandsMode());
    public final SliderSetting blockHandsAlpha = new SliderSetting(
        "Прозрачность", 0.75, 0.05, 1.0, 0.05
    ).hidden(() -> !isBlockHighlightHandsMode() || !blockHandsCustomSettings.get());
    public final SliderSetting blockHandsSpeed = new SliderSetting(
        "Скорость", 1.0, 0.0, 3.0, 0.05
    ).hidden(() -> !isBlockHighlightHandsMode() || !blockHandsCustomSettings.get());
    public final SliderSetting blockHandsScale = new SliderSetting(
        "Размер узора", 1.0, 0.25, 3.0, 0.05
    ).hidden(() -> !isBlockHighlightHandsMode() || !blockHandsCustomSettings.get());
    public final SliderSetting blockHandsBrightness = new SliderSetting(
        "Яркость узора", 1.0, 0.2, 2.0, 0.05
    ).hidden(() -> !isBlockHighlightHandsMode() || !blockHandsCustomSettings.get());
    public final SliderSetting blockHandsSaturation = new SliderSetting(
        "Насыщенность", 1.0, 0.0, 2.0, 0.05
    ).hidden(() -> !isBlockHighlightHandsMode() || !blockHandsCustomSettings.get());
    public final SliderSetting blockHandsContrast = new SliderSetting(
        "Контраст", 1.0, 0.25, 2.0, 0.05
    ).hidden(() -> !isBlockHighlightHandsMode() || !blockHandsCustomSettings.get());
    public final SliderSetting blockHandsDistortion = new SliderSetting(
        "Искажение узора", 1.0, 0.0, 2.0, 0.05
    ).hidden(() -> !isBlockHighlightHandsMode() || !blockHandsCustomSettings.get());
    public final SliderSetting blockHandsDetail = new SliderSetting(
        "Детализация", 1.0, 0.5, 2.5, 0.05
    ).hidden(() -> !isBlockHighlightHandsMode() || !blockHandsCustomSettings.get());
    public final BooleanSetting blockHandsUseTheme = new BooleanSetting(
        "Красить в цвет темы", false
    ).hidden(() -> !isBlockHighlightHandsMode() || !blockHandsCustomSettings.get());
    public final SliderSetting blockHandsThemeStrength = new SliderSetting(
        "Сила цвета темы", 0.65, 0.0, 1.0, 0.01
    ).hidden(() -> !isBlockHighlightHandsMode() || !blockHandsCustomSettings.get() || !blockHandsUseTheme.get());
    public final SliderSetting blockHandsPulse = new SliderSetting(
        "Пульсация", 0.0, 0.0, 1.0, 0.01
    ).hidden(() -> !isBlockHighlightHandsMode() || !blockHandsCustomSettings.get());
    public final SliderSetting blockHandsEdgeSoftness = new SliderSetting(
        "Мягкость краёв", 0.0, 0.0, 3.0, 0.1
    ).hidden(() -> !isBlockHighlightHandsMode() || !blockHandsCustomSettings.get());
    public final BooleanSetting blockHandsEdgeGlow = new BooleanSetting(
        "Свечение краёв", false
    ).hidden(() -> !isBlockHighlightHandsMode() || !blockHandsCustomSettings.get());
    public final SliderSetting blockHandsEdgeGlowStrength = new SliderSetting(
        "Сила свечения краёв", 0.5, 0.0, 2.0, 0.05
    ).hidden(() -> !isBlockHighlightHandsMode() || !blockHandsCustomSettings.get() || !blockHandsEdgeGlow.get());

    public final SliderSetting handShaderIntensity = new SliderSetting("Интенсивность окрашивания", 1.5, 0.1, 1.5, 0.05)
        .hidden(() -> !isHandShaderMode());
    public final SliderSetting handShaderSpeed = new SliderSetting("Скорость окрашивания", 3.0, 0.2, 3.0, 0.05)
        .hidden(() -> !isHandShaderMode());
    public final SliderSetting handShaderLength = new SliderSetting("Длина эффекта", 1.0, 0.1, 1.0, 0.05)
        .hidden(() -> !isHandShaderMode());
    public final SliderSetting handShaderTrailFade = new SliderSetting("Затухание следа", 0.9, 0.55, 0.96, 0.01)
        .hidden(() -> !isHandShaderMode());
    public final SliderSetting handShaderTrailSoftness = new SliderSetting("Мягкость следа", 2.5, 0.45, 2.5, 0.05)
        .hidden(() -> !isHandShaderMode());
    public final SliderSetting handShaderTrailBlur = new SliderSetting("Размытие следа", 3.0, 0.2, 3.0, 0.05)
        .hidden(() -> !isHandShaderMode());
    public final SliderSetting handShaderHandFade = new SliderSetting("Затухание руки", 0.9, 0.45, 0.9, 0.01)
        .hidden(() -> !isHandShaderMode());
    public final SliderSetting handShaderHandSoftness = new SliderSetting("Мягкость руки", 2.5, 0.45, 2.5, 0.05)
        .hidden(() -> !isHandShaderMode());
    public final SliderSetting handShaderHandBlur = new SliderSetting("Размытие руки", 0.2, 0.2, 3.0, 0.05)
        .hidden(() -> !isHandShaderMode());
    public final SliderSetting handShaderSmoke = new SliderSetting("Количество дыма", 0.8, 0.0, 0.8, 0.05)
        .hidden(() -> !isHandShaderMode());
    public final BooleanSetting handShaderItemColor = new BooleanSetting("Цвет окрашивания от предмета", true)
        .hidden(() -> !isHandShaderMode());
    public final BooleanSetting handShaderThemeColor = new BooleanSetting("Цвет темы", false)
        .hidden(() -> !isHandShaderMode() || handShaderItemColor.get());

    public final BooleanSetting itemFillEnabled = new BooleanSetting("Призрачный гул", false);
    public final ModeSetting itemFillShaderMode = new ModeSetting(
        "Режим шейдера", "Туманность", "Стекло", "Плазма", "Цветение"
    ).hidden(() -> !itemFillEnabled.get());
    public final ModeSetting itemFillBlendMode = new ModeSetting(
        "Режим смешивания", "Прозрачный", "Свечение"
    ).hidden(() -> !itemFillEnabled.get());
    public final SliderSetting itemFillSpeed = new SliderSetting(
        "Скорость шейдера", 1.0, 0.1, 5.0, 0.1
    ).hidden(() -> !itemFillEnabled.get());
    public final SliderSetting itemFillScale = new SliderSetting(
        "Масштаб шейдера", 5.0, 1.0, 20.0, 0.1
    ).hidden(() -> !itemFillEnabled.get());
    public final SliderSetting itemFillIntensity = new SliderSetting(
        "Интенсивность шейдера", 0.01, 0.001, 0.05, 0.001
    ).hidden(() -> !itemFillEnabled.get());
    public final SliderSetting itemFillAlpha = new SliderSetting(
        "Прозрачность заливки", 1.0, 0.1, 1.0, 0.05
    ).hidden(() -> !itemFillEnabled.get());
    public final BooleanSetting itemFillCustomColorEnabled = new BooleanSetting(
        "Свой цвет", false
    ).hidden(() -> !itemFillEnabled.get());
    public final HueSetting itemFillCustomColor = (HueSetting) new HueSetting(
        "Цвет заливки", 56.8F, 1.0F, 1.0F
    ).hidden(() -> !itemFillEnabled.get() || !itemFillCustomColorEnabled.get());

    public final BooleanSetting relevantFireTintFromItem = new BooleanSetting("Цвет огня от предмета", true)
        .hidden(() -> !isRelevantHandFireMode());
    public final SliderSetting relevantFireBrightness = new SliderSetting("Яркость огня", 2.0, 0.0, 2.0, 0.01)
        .hidden(() -> !isRelevantHandFireMode());
    public final SliderSetting relevantFirePersistence = new SliderSetting("Сохранение следа", 0.931, 0.80, 0.995, 0.001)
        .hidden(() -> !isRelevantHandFireMode());
    public final SliderSetting relevantFireBlur = new SliderSetting("Размытие огня", 6.0, 0.0, 40.0, 1.0)
        .hidden(() -> !isRelevantHandFireMode());
    public final SliderSetting relevantFireHeight = new SliderSetting("Высота огня", 1.0, 0.0, 1.0, 0.01)
        .hidden(() -> !isRelevantHandFireMode());
    public final SliderSetting relevantFireSharpness = new SliderSetting("Резкость огня", 0.92, 0.0, 1.0, 0.01)
        .hidden(() -> !isRelevantHandFireMode());
    public final SliderSetting relevantFireSmearStrength = new SliderSetting("Сила смазывания", 1.0, 0.0, 1.0, 0.01)
        .hidden(() -> !isRelevantHandFireMode());
    public final SliderSetting relevantFireInnerFill = new SliderSetting("Внутреннее заполнение", 1.0, 0.0, 1.0, 0.01)
        .hidden(() -> !isRelevantHandFireMode());
    public final SliderSetting relevantFireThemeStrength = new SliderSetting("Сила цвета темы огня", 1.0, 0.0, 1.0, 0.01)
        .hidden(() -> !isRelevantHandFireMode());
    public final SliderSetting relevantFireDistortion = new SliderSetting("Искажение огня", 0.13, 0.0, 1.0, 0.01)
        .hidden(() -> !isRelevantHandFireMode());
    public final SliderSetting relevantFireLift = new SliderSetting("Подъём огня", 0.21, 0.0, 1.0, 0.01)
        .hidden(() -> !isRelevantHandFireMode());
    public final SliderSetting relevantFireWaves = new SliderSetting("Волны огня", 0.08, 0.0, 1.0, 0.01)
        .hidden(() -> !isRelevantHandFireMode());
    public final SliderSetting relevantFireOpacity = new SliderSetting("Прозрачность огня", 1.0, 0.0, 1.0, 0.01)
        .hidden(() -> !isRelevantHandFireMode());
    public final BooleanSetting relevantFireAdditive = new BooleanSetting("Аддитивное смешивание", true)
        .hidden(() -> !isRelevantHandFireMode());
    public final BooleanSetting relevantFireDrawHand = new BooleanSetting("Рисовать руку", true)
        .hidden(() -> !isRelevantHandFireMode());
    public final BooleanSetting relevantFireSmearHand = new BooleanSetting("Смазывать руку", false)
        .hidden(() -> !isRelevantHandFireMode());

    public final BooleanSetting glass = new BooleanSetting("Стекло", false);
    public final SliderSetting glassBlurRadius = new SliderSetting("Сила размытия", 2.5, 1.0, 5.0, 0.05)
        .hidden(() -> !isGlassRendererActive());
    public final SliderSetting glassBlurIterations = new SliderSetting("Качество стекла", 3.0, 1.0, 5.0, 1.0)
        .hidden(() -> !isGlassRendererActive());
    public final SliderSetting glassSaturation = new SliderSetting("Насыщенность стекла", 0.0, 0.0, 2.0, 0.05)
        .hidden(() -> !isGlassRendererActive());
    public final BooleanSetting glassReflect = new BooleanSetting("Отражение", true)
        .hidden(() -> !isGlassRendererActive());
    public final BooleanSetting glassTint = new BooleanSetting("Оттенок темы", false)
        .hidden(() -> !isGlassRendererActive());
    public final SliderSetting glassTintIntensity = new SliderSetting("Сила оттенка", 0.2, 0.0, 0.5, 0.01)
        .hidden(() -> !isGlassRendererActive() || !glassTint.get());
    public final BooleanSetting glassEdgeGlow = new BooleanSetting("Свечение краёв", true)
        .hidden(() -> !isGlassRendererActive());
    public final SliderSetting glassEdgeGlowIntensity = new SliderSetting("Сила края", 0.2, 0.0, 1.0, 0.01)
        .hidden(() -> !isGlassRendererActive() || !glassEdgeGlow.get());

    public ShaderHands() {
        INSTANCE = this;
        ItemFillPipeline.initialize();
        addSettings(new Setting[] { fillEffects, colorMode, customColor, silentrotBothHands, alpha, silentrotFillType, silentrotFillSpeed,
            silentrotGlassBlur, silentrotGlassMirror, silentrotGlowEnabled, outlineEffects,
            outlineWidth, glowStrength, silentrotGlowStrength, classicGlowRadius, classicGlowFlame,
            classicFlameSpeed, classicFlameTrail,
            animationSpeed, silentrotGlowType, electricGlowStrength,
            electricGlowSpeed, electricGlowRadius, electricGlowTrail, shadowTrail,
            blockHandsShader, blockHandsCustomSettings,
            blockHandsAlpha, blockHandsSpeed, blockHandsScale,
            blockHandsBrightness, blockHandsSaturation, blockHandsContrast,
            blockHandsDistortion, blockHandsDetail, blockHandsUseTheme,
            blockHandsThemeStrength, blockHandsPulse,
            blockHandsEdgeSoftness, blockHandsEdgeGlow, blockHandsEdgeGlowStrength,
            handShaderIntensity, handShaderSpeed, handShaderLength, handShaderTrailFade,
            handShaderTrailSoftness, handShaderTrailBlur, handShaderHandFade,
            handShaderHandSoftness, handShaderHandBlur, handShaderSmoke, handShaderItemColor,
            handShaderThemeColor,
            itemFillEnabled, itemFillShaderMode,
            itemFillBlendMode, itemFillSpeed, itemFillScale, itemFillIntensity,
            itemFillAlpha, itemFillCustomColorEnabled, itemFillCustomColor,
            relevantFireTintFromItem, relevantFireBrightness, relevantFirePersistence,
            relevantFireBlur, relevantFireHeight, relevantFireSharpness,
            relevantFireSmearStrength, relevantFireInnerFill, relevantFireThemeStrength,
            relevantFireDistortion, relevantFireLift, relevantFireWaves, relevantFireOpacity,
            relevantFireAdditive, relevantFireDrawHand, relevantFireSmearHand,
            glass, glassBlurRadius, glassBlurIterations,
            glassSaturation, glassReflect, glassTint, glassTintIntensity, glassEdgeGlow, glassEdgeGlowIntensity });
    }

    public static boolean shouldRender() {
        if (INSTANCE == null || !INSTANCE.enable) return false;
        if (!INSTANCE.isHandShaderMode()) {
            HandShaderRenderer.getInstance().setEnabled(false);
        }
        if (!INSTANCE.isRelevantHandFireMode() && !INSTANCE.hasClassicGlowFlame()) {
            RelevantHandFireRenderer.getInstance().setEnabled(false);
        }
        return INSTANCE.hasAnyEffect();
    }

    public static boolean isItemFillActive() {
        return INSTANCE != null && INSTANCE.enable && INSTANCE.itemFillEnabled.get();
    }

    public static boolean isRenderingItemFill() {
        return renderingItemFill;
    }

    public static void setRenderingItemFill(boolean rendering) {
        renderingItemFill = rendering;
    }

    public void updateItemFillUniforms() {
        int rgb = resolveItemFillColor();
        ItemFillPipeline.updateUniforms(
            itemFillAlpha.get().floatValue(),
            itemFillSpeed.get().floatValue(),
            itemFillScale.get().floatValue(),
            itemFillIntensity.get().floatValue(),
            rgb
        );
    }

    public static int getItemFillTint() {
        if (INSTANCE == null) return 0xFFFFFFFF;
        int alphaValue = Math.max(1, Math.min(255,
            Math.round(INSTANCE.itemFillAlpha.get().floatValue() * 255.0F)));
        return (alphaValue << 24) | (INSTANCE.resolveItemFillColor() & 0x00FFFFFF);
    }

    public static RenderLayer getItemFillLayer(Identifier texture) {
        if (INSTANCE == null) return null;
        return ItemFillPipeline.getLayer(
            INSTANCE.itemFillShaderMode.get(),
            INSTANCE.itemFillBlendMode.get(),
            texture
        );
    }

    @EventInit
    public void onAttack(AttackEvent event) {
        if (enable && isHandShaderMode()) {
            HandShaderRenderer.getInstance().pulseAttack();
        }
    }

    private boolean hasAnyEffect() {
        return isHandShaderMode() || hasOverlayEffect() || glass.get() || hasSilentGlow();
    }

    private boolean needsSharedHandCapture() {
        return isHandShaderMode() || hasOverlayEffect() || hasSilentGlow();
    }

    private boolean hasOverlayEffect() {
        if (isRelevantHandFireMode()) return true;
        if (isBlockHighlightHandsMode() && blockHandsAlpha.get().floatValue() > 0.0F) return true;
        if (isOutlineMode()) {
            if (outlineEffects.get("Обводка") || outlineEffects.get("Свечение")) return true;
        }
        if (hasSilentGlow()) return true;
        return (isFillMode() || isWaveMode()) && alpha.get().floatValue() > 0.0F;
    }

    private int resolveColor() {
        if (colorMode.is("Радужный")) {
            return Color.HSBtoRGB((System.currentTimeMillis() % 3000L) / 3000.0F, 1.0F, 1.0F) | 0xFF000000;
        }
        if (colorMode.is("Свой")) {
            return customColor.getRGBAWithAlpha() | 0xFF000000;
        }
        return Renderer2D.ColorUtil.getClientColor() | 0xFF000000;
    }

    private int[] resolvePalette() {
        if (colorMode.is("Радужный")) {
            float hue = (System.currentTimeMillis() % 3000L) / 3000.0F;
            rainbowPalette[0] = Color.HSBtoRGB(hue, 1.0F, 1.0F) | 0xFF000000;
            rainbowPalette[1] = Color.HSBtoRGB((hue + 1.0F / 3.0F) % 1.0F, 1.0F, 1.0F) | 0xFF000000;
            rainbowPalette[2] = Color.HSBtoRGB((hue + 2.0F / 3.0F) % 1.0F, 1.0F, 1.0F) | 0xFF000000;
            return rainbowPalette;
        }
        if (colorMode.is("Свой")) {
            customPalette[0] = customColor.getRGBAWithAlpha() | 0xFF000000;
            return customPalette;
        }
        return resolveThemePalette();
    }

    private int[] resolveThemePalette() {
        int count = Renderer2D.ColorUtil.fillClientPalette(255, themePalette3);
        if (count <= 1) {
            themePalette1[0] = themePalette3[0];
            return themePalette1;
        }
        if (count == 2) {
            themePalette2[0] = themePalette3[0];
            themePalette2[1] = themePalette3[1];
            return themePalette2;
        }
        return themePalette3;
    }

    @Override
    public void onDisable() {
        renderingItemFill = false;
        MaskDiffPipeline.setHandSelection(true, false);
        ShaderHandsOverlayRenderer.getInstance().invalidate();
        HandShadowTrailRenderer.getInstance().invalidate();
        GlassHandsRenderer.getInstance().invalidate();
        HandShaderRenderer.getInstance().invalidate();
        RelevantHandFireRenderer.getInstance().invalidate();
        super.onDisable();
    }

    @EventInit
    public void onHandsRender(GlassHandsRenderEvent event) {
        if (!enable || !hasAnyEffect()) return;
        if (event.getPhase() == GlassHandsRenderEvent.Phase.PRE) {
            boolean mainHandLeft = mc.player != null && mc.player.getMainArm() == net.minecraft.util.Arm.LEFT;
            MaskDiffPipeline.setHandSelection(silentrotBothHands.get(), mainHandLeft);
            if (isHandShaderMode()) {
                configureHandShader();
            } else HandShaderRenderer.getInstance().setEnabled(false);

            if (isRelevantHandFireMode() || hasClassicGlowFlame()) configureRelevantHandFire();
            else RelevantHandFireRenderer.getInstance().setEnabled(false);

            if (needsSharedHandCapture()) {
                ShaderHandsOverlayRenderer.getInstance().captureBefore();
            } else {
                ShaderHandsOverlayRenderer.getInstance().deactivate();
            }
            if (hasOutlineTrail()) {
                configureOutlineTrail().captureSceneBefore();
            } else {
                HandShadowTrailRenderer.getInstance().setEnabled(false);
            }
            if (glass.get() || isGlassFill()) {
                configureGlass().captureSceneBeforeHands();
            } else {
                GlassHandsRenderer.getInstance().setEnabled(false);
            }
        } else {
            if (needsSharedHandCapture()) ShaderHandsOverlayRenderer.getInstance().captureAfter();
            if (hasOutlineTrail()) {
                HandShadowTrailRenderer.getInstance().captureSceneAfter();
            }
            if (glass.get() || isGlassFill()) {
                GlassHandsRenderer.getInstance().captureSceneAfterHands();
            }
        }
    }

    @EventInit
    public void onHandsComposite(HandShadowRenderEvent event) {
        if (!enable || event.getPhase() != HandShadowRenderEvent.Phase.POST) return;

        ShaderHandsOverlayRenderer overlay = ShaderHandsOverlayRenderer.getInstance();
        int[] effectPalette = hasColorEffect() ? resolvePalette() : null;
        try {

            if (isRelevantHandFireMode()) {
                overlay.renderRelevantFire(RelevantHandFireRenderer.getInstance());
            }
            if (glass.get() || isGlassFill()) GlassHandsRenderer.getInstance().renderGlassEffect();
            if (isFillMode() && !silentrotFillType.is("Glass")) {
                int effect = silentrotFillType.is("Plasma") ? 1 : silentrotFillType.is("Aurora") ? 2 : 0;
                float time = effect == 0 ? 0.0F
                    : (System.nanoTime() / 1_000_000_000.0F) * silentrotFillSpeed.get().floatValue();
                overlay.renderSilentEffect(resolveColor(), effect, alpha.get().floatValue(),
                    0.0F, 1.0F, time, 0.0F);
            }

            if (isBlockHighlightHandsMode()) {
                boolean custom = blockHandsCustomSettings.get();
                float materialAlpha = custom
                    ? blockHandsAlpha.get().floatValue()
                    : (blockHandsShader.is("Default") ? 1.0F : 0.6375F);
                overlay.renderBlockHighlightHands(
                    blockHandsShader.get(), materialAlpha,
                    resolveThemePalette(),
                    custom ? blockHandsSpeed.get().floatValue() : 1.0F,
                    custom ? blockHandsScale.get().floatValue() : 1.0F,
                    custom ? blockHandsBrightness.get().floatValue() : 1.0F,
                    custom ? blockHandsSaturation.get().floatValue() : 1.0F,
                    custom ? blockHandsContrast.get().floatValue() : 1.0F,
                    custom ? blockHandsDistortion.get().floatValue() : 1.0F,
                    custom ? blockHandsDetail.get().floatValue() : 1.0F,
                    custom ? blockHandsThemeStrength.get().floatValue() : 0.0F,
                    custom ? blockHandsEdgeSoftness.get().floatValue() : 0.0F,
                    custom && blockHandsEdgeGlow.get() ? blockHandsEdgeGlowStrength.get().floatValue() : 0.0F,
                    custom ? blockHandsPulse.get().floatValue() : 0.0F,
                    custom && blockHandsUseTheme.get()
                );
            }

            if (isWaveMode()) overlay.renderWave(effectPalette, alpha.get().floatValue());
            if (isHandShaderMode()) {
                overlay.renderHandShader(HandShaderRenderer.getInstance());
            }
            boolean glowEnabled = hasSilentGlow();
            boolean outlineEnabled = isOutlineMode() && outlineEffects.get("Обводка");
            if (outlineEnabled) {
                overlay.renderSilentEffect(resolveColor(), 3, 1.0F,
                    outlineWidth.get().floatValue(), 1.0F, 0.0F, 0.0F);
            }
            if (glowEnabled && isElectricGlow()) {
                overlay.renderOutline(
                    effectPalette,
                    false, resolvedElectricOutlineWidth(),
                    true, resolvedElectricGlowStrength(),
                    outlineEffects.get("Анимация") || isElectricGlow(), resolvedElectricGlowSpeed(),
                    resolvedElectricGlowRadius()
                );
            } else if (glowEnabled && hasClassicGlowFlame()) {
                overlay.renderRelevantFire(RelevantHandFireRenderer.getInstance());
            } else if (glowEnabled) {
                float strength = isOutlineMode() && outlineEffects.get("Свечение")
                    ? glowStrength.get().floatValue() / 10.0F : silentrotGlowStrength.get().floatValue();
                overlay.renderSilentEffect(resolveColor(), 4, 1.0F, 0.0F, strength,
                    0.0F, classicGlowRadius.get().floatValue());
            }
            if (hasOutlineTrail()) {
                HandShadowTrailRenderer.getInstance().render();
            }
        } finally {
            overlay.finishComposite();
            MaskDiffPipeline.setHandSelection(true, false);
        }
    }

    private GlassHandsRenderer configureGlass() {
        GlassHandsRenderer renderer = GlassHandsRenderer.getInstance();
        renderer.setEnabled(true);
        boolean donorGlass = isGlassFill();
        renderer.setBlurRadius(donorGlass ? silentrotGlassBlur.get().floatValue() / 18.0f
            : glassBlurRadius.get().floatValue());
        renderer.setBlurIterations(donorGlass
            ? Math.max(1, Math.min(4, (int) Math.ceil(silentrotGlassBlur.get().floatValue() / 16.0f)))
            : glassBlurIterations.get().intValue());
        renderer.setSaturation(donorGlass ? 1.0F : glassSaturation.get().floatValue());
        renderer.setReflect(donorGlass ? silentrotGlassMirror.get() : glassReflect.get());
        renderer.setSilentMirror(donorGlass);
        renderer.setTintColor(donorGlass ? resolveColor() : Renderer2D.ColorUtil.getClientColor() | 0xFF000000);
        renderer.setTintIntensity(donorGlass ? alpha.get().floatValue() * 0.5F
            : (glassTint.get() ? glassTintIntensity.get().floatValue() : 0.0F));
        renderer.setEdgeGlowIntensity(donorGlass ? 0.0F
            : (glassEdgeGlow.get() ? glassEdgeGlowIntensity.get().floatValue() : 0.0F));
        return renderer;
    }

    private HandShaderRenderer configureHandShader() {
        HandShaderRenderer renderer = HandShaderRenderer.getInstance();
        renderer.setEnabled(true);
        renderer.setIntensity(handShaderIntensity.get().floatValue());
        renderer.setRadius(0.35f);
        renderer.setSpeed(handShaderSpeed.get().floatValue());
        renderer.setFlameHeight(handShaderLength.get().floatValue());
        renderer.setTrailFade(handShaderTrailFade.get().floatValue());
        renderer.setTrailSoftness(handShaderTrailSoftness.get().floatValue());
        renderer.setTrailBlurRadius(handShaderTrailBlur.get().floatValue());
        renderer.setHandFade(handShaderHandFade.get().floatValue());
        renderer.setHandSoftness(handShaderHandSoftness.get().floatValue());
        renderer.setHandBlurRadius(handShaderHandBlur.get().floatValue());
        renderer.setSmoke(handShaderSmoke.get().floatValue());

        int color = resolveHandEffectColor();
        renderer.setColor(
            ((color >>> 16) & 0xFF) / 255.0f,
            ((color >>> 8) & 0xFF) / 255.0f,
            (color & 0xFF) / 255.0f,
            1.0f
        );
        return renderer;
    }

    private RelevantHandFireRenderer configureRelevantHandFire() {
        RelevantHandFireRenderer renderer = RelevantHandFireRenderer.getInstance();
        renderer.setEnabled(true);
        if (hasClassicGlowFlame() && !isRelevantHandFireMode()) {
            renderer.setAnimationSpeed(classicFlameSpeed.get().floatValue());
            renderer.setThemeColor(resolveColor());
            renderer.setTintFromItem(false);
            renderer.setBrightness(1.6f);
            renderer.setPersistence(0.90f + classicFlameTrail.get().floatValue() * 0.095f);
            renderer.setBlur(classicGlowRadius.get().floatValue());
            renderer.setHeight(0.55f);
            renderer.setSharpness(0.92f);
            renderer.setSmearStrength(0.75f);
            renderer.setInnerFill(0.25f);
            renderer.setThemeStrength(0.85f);
            renderer.setDistortion(0.15f);
            renderer.setLift(0.22f);
            renderer.setWaves(0.12f);
            renderer.setOpacity(isOutlineMode() && outlineEffects.get("Свечение")
                ? glowStrength.get().floatValue() / 10.0f : silentrotGlowStrength.get().floatValue());
            renderer.setAdditive(true);
            renderer.setDrawHand(false);
            renderer.setSmearHand(false);
            return renderer;
        }
        renderer.setAnimationSpeed(1.0f);

        renderer.setThemeColor(resolveThemeBlend());
        renderer.setTintFromItem(relevantFireTintFromItem.get());
        renderer.setBrightness(relevantFireBrightness.get().floatValue());
        renderer.setPersistence(relevantFirePersistence.get().floatValue());
        renderer.setBlur(relevantFireBlur.get().floatValue());
        renderer.setHeight(relevantFireHeight.get().floatValue());
        renderer.setSharpness(relevantFireSharpness.get().floatValue());
        renderer.setSmearStrength(relevantFireSmearStrength.get().floatValue());
        renderer.setInnerFill(relevantFireInnerFill.get().floatValue());
        renderer.setThemeStrength(relevantFireThemeStrength.get().floatValue());
        renderer.setDistortion(relevantFireDistortion.get().floatValue());
        renderer.setLift(relevantFireLift.get().floatValue());
        renderer.setWaves(relevantFireWaves.get().floatValue());
        renderer.setOpacity(relevantFireOpacity.get().floatValue());
        renderer.setAdditive(relevantFireAdditive.get());
        renderer.setDrawHand(relevantFireDrawHand.get());
        renderer.setSmearHand(relevantFireSmearHand.get());
        return renderer;
    }

    private int resolveThemePrimary() {
        return Renderer2D.ColorUtil.getClientColor1() | 0xFF000000;
    }

    private int resolveThemeBlend() {
        return Renderer2D.ColorUtil.getClientColorMain() | 0xFF000000;
    }

    private int getHeldItemColorRgb() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return 0xFFFFFF;

        ItemStack stack = client.player.getMainHandStack();
        if (stack.isEmpty()) stack = client.player.getOffHandStack();
        if (stack.isEmpty()) return 0xFFFFFF;

        String path = Registries.ITEM.getId(stack.getItem()).getPath();
        if (path.contains("diamond")) return 0x55DDE0;
        if (path.contains("netherite")) return 0x5B4A67;
        if (path.contains("gold")) return 0xFFD45A;
        if (path.contains("iron")) return 0xD8DEE8;
        if (path.contains("emerald")) return 0x35D06F;
        if (path.contains("redstone")) return 0xE23B3B;
        if (path.contains("lapis")) return 0x3156D4;
        return 0xE6E6E6;
    }

    private int resolveHandEffectColor() {
        if (handShaderItemColor.get()) return getHeldItemColorRgb();
        if (handShaderThemeColor.get()) return Renderer2D.ColorUtil.getClientColor() & 0x00FFFFFF;
        return 0x6633FF;
    }

    private int resolveItemFillColor() {
        if (itemFillCustomColorEnabled.get()) return itemFillCustomColor.getRGB() & 0x00FFFFFF;
        return Renderer2D.ColorUtil.getClientColor() & 0x00FFFFFF;
    }

    private HandShadowTrailRenderer configureOutlineTrail() {
        HandShadowTrailRenderer renderer = HandShadowTrailRenderer.getInstance();
        renderer.setEnabled(true);
        renderer.setShadowColor(resolveColor());
        renderer.setShadowOpacity(outlineEffects.get("Свечение") ? 0.42f : 0.30f);
        renderer.setShadowSoftness(1.35f + glowStrength.get().floatValue() * 0.08f);
        renderer.setTrailDecay(0.90f);
        renderer.setTrailIntensity(outlineEffects.get("Свечение") ? 0.72f : 0.55f);
        renderer.setBlurIterations(2);
        renderer.setItemBlurAmount(0.0f);
        renderer.setFireShape(0.10f, 0.55f, 0.0f, 0.72f, 0.12f, 0.0f, 0.0f);
        renderer.setFireFlags(true, false, false);
        return renderer;
    }

    @Override
    public void load(JsonObject object) {
        super.load(object);
        if (object == null || !object.has("Settings")) return;
        JsonObject settings = object.getAsJsonObject("Settings");
        if (settings == null) return;
        loadRenamedSettings(settings);
        if (!settings.has(fillEffects.name)) return;
        JsonElement legacy = settings.get(fillEffects.name);
        if (legacy == null || !legacy.isJsonPrimitive() || !legacy.getAsJsonPrimitive().isString()) return;

        String migrated = normalizeLegacyEffect(legacy.getAsString());
        for (BooleanSetting effect : fillEffects.settings) {
            effect.set(effect.name.equals(migrated));
        }
    }

    private void loadRenamedSettings(JsonObject settings) {
        loadRenamedBoolean(settings, itemFillEnabled, "Fill Item/Hand");
        loadRenamedSlider(settings, handShaderIntensity, "Intensity");
        loadRenamedSlider(settings, handShaderSpeed, "Speed");
        loadRenamedSlider(settings, handShaderLength, "Length");
        loadRenamedSlider(settings, handShaderTrailFade, "Trail Fade");
        loadRenamedSlider(settings, handShaderTrailSoftness, "Trail Softness");
        loadRenamedSlider(settings, handShaderTrailBlur, "Trail Blur");
        loadRenamedSlider(settings, handShaderHandFade, "Hand Fade");
        loadRenamedSlider(settings, handShaderHandSoftness, "Hand Softness");
        loadRenamedSlider(settings, handShaderHandBlur, "Hand Blur");
        loadRenamedSlider(settings, handShaderSmoke, "Smoke");
        loadRenamedBoolean(settings, handShaderItemColor, "Item Color");

        loadRenamedBoolean(settings, relevantFireTintFromItem, "Красить предметом");
        loadRenamedSlider(settings, relevantFireBrightness, "Яркость");
        loadRenamedSlider(settings, relevantFirePersistence, "Память");
        loadRenamedSlider(settings, relevantFireBlur, "Блюр");
        loadRenamedSlider(settings, relevantFireHeight, "Высота");
        loadRenamedSlider(settings, relevantFireSharpness, "Острота");
        loadRenamedSlider(settings, relevantFireSmearStrength, "Сила смаза");
        loadRenamedSlider(settings, relevantFireInnerFill, "Внутри");
        loadRenamedSlider(settings, relevantFireThemeStrength, "Цвет темы");
        loadRenamedSlider(settings, relevantFireDistortion, "Искажение");
        loadRenamedSlider(settings, relevantFireLift, "Подъём");
        loadRenamedBoolean(settings, relevantFireAdditive, "Аддитив");
    }

    private static void loadRenamedSlider(JsonObject settings, SliderSetting target, String oldName) {
        if (settings.has(target.name) || !settings.has(oldName)) return;
        JsonElement value = settings.get(oldName);
        if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
            target.setValue(value.getAsDouble());
        }
    }

    private static void loadRenamedBoolean(JsonObject settings, BooleanSetting target, String oldName) {
        if (settings.has(target.name) || !settings.has(oldName)) return;
        JsonElement value = settings.get(oldName);
        if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()) {
            target.set(value.getAsBoolean());
        }
    }

    private String normalizeLegacyEffect(String mode) {
        if (mode == null) return FILL;
        if (mode.equalsIgnoreCase("Static")) return FILL;
        if (mode.equalsIgnoreCase("Wave")) return WAVES;
        if (mode.equalsIgnoreCase("Outline")) return OUTLINE;
        if (mode.equalsIgnoreCase("HandShader") || mode.equalsIgnoreCase("Hand Shader")) return HAND_SHADER;
        if (mode.equalsIgnoreCase("Hand Fire") || mode.equalsIgnoreCase("HandFire")
                || mode.equalsIgnoreCase("Fire")) return FIRE_TRAIL;
        if (mode.equalsIgnoreCase("Неоновая волна") || mode.equalsIgnoreCase("Красивый")
                || mode.equalsIgnoreCase("Pretty")) return BLOCK_SHADER;
        for (BooleanSetting effect : fillEffects.settings) {
            if (effect.name.equalsIgnoreCase(mode)) return effect.name;
        }
        return FILL;
    }

    private boolean hasColorEffect() {
        return isFillMode() || isWaveMode() || isOutlineMode() || hasSilentGlow();
    }

    private boolean hasOutlineEffect() {
        return hasSilentGlow() || (isOutlineMode()
            && (outlineEffects.get("Обводка") || outlineEffects.get("Свечение")));
    }

    private boolean isGlassFill() {
        return isFillMode() && silentrotFillType.is("Glass");
    }

    private boolean isGlassRendererActive() {
        return glass.get() || isGlassFill();
    }

    private boolean isElectricGlow() {
        return hasSilentGlow() && silentrotGlowType.is("Electric");
    }

    private boolean hasOutlineTrail() {
        return hasOutlineEffect() && (isElectricGlow()
            ? electricGlowTrail.get()
            : isOutlineMode() && shadowTrail.get());
    }

    private float resolvedElectricOutlineWidth() {
        return outlineWidth.get().floatValue();
    }

    private float resolvedElectricGlowStrength() {
        return isElectricGlow()
            ? electricGlowStrength.get().floatValue() * 10.0F
            : (isOutlineMode() && outlineEffects.get("Свечение")
                ? glowStrength.get().floatValue()
                : silentrotGlowStrength.get().floatValue() * 10.0F);
    }

    private float resolvedElectricGlowSpeed() {
        return isElectricGlow()
            ? electricGlowSpeed.get().floatValue()
            : animationSpeed.get().floatValue();
    }

    private float resolvedElectricGlowRadius() {
        return isElectricGlow() ? electricGlowRadius.get().floatValue() : classicGlowRadius.get().floatValue();
    }

    private boolean hasClassicGlowFlame() {
        return hasSilentGlow() && !silentrotGlowType.is("Electric")
            && classicGlowFlame.get();
    }

    private boolean hasSilentGlow() {
        return silentrotGlowEnabled.get() || (isOutlineMode() && outlineEffects.get("Свечение"));
    }

    private boolean isFillMode() { return fillEffects.get(FILL); }
    private boolean isWaveMode() { return fillEffects.get(WAVES); }
    private boolean isOutlineMode() { return fillEffects.get(OUTLINE); }
    private boolean isBlockHighlightHandsMode() { return fillEffects.get(BLOCK_SHADER); }
    private boolean isHandShaderMode() { return fillEffects.get(HAND_SHADER); }
    private boolean isRelevantHandFireMode() { return fillEffects.get(FIRE_TRAIL); }
}
