package realclient.module.impl.visuals;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.Camera;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.block.enums.CameraSubmersionType;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.event.player.AttackEvent;
import realclient.event.player.EventMotion;
import realclient.event.render.EventRender3D;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.api.setting.impl.HueSetting;
import net.minecraft.util.math.MathHelper;
import realclient.module.impl.visuals.world.CubesEngine;
import realclient.module.impl.visuals.world.AtmosphericFogController;
import realclient.module.impl.visuals.world.AtmosphericFogEnvironment;
import realclient.renderengine.render.Renderer2D;
import realclient.renderengine.render.SkyShaderRenderer;
import realclient.renderengine.render.pipeline.AtmosphericFogPipeline;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

@IModule(name = "Custom World", description = "Время, туман и эффекты мира", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class Ambience extends Module {

    private static final double DAY_LENGTH = 24000.0;
    private static final double TIME_SMOOTHING_SECONDS = 0.18;
    private static double animatedTime = Double.NaN;
    private static long animatedTimeUpdatedAt;
    private static String skyPreviewMode;
    private static long skyPreviewUpdatedAt;
    private static final String WORLD_SKIES_CONFIG_KEY = "WorldSkyOverrides";
    private static final Map<String, String> worldSkyOverrides = new ConcurrentHashMap<>();
    private static String syncedWorldKey;
    private static boolean syncedOverrideEnabled;
    private static String syncedWorldSkyMode;
    private static int adaptiveAtmosphericQuality = 3;
    private static long adaptiveQualityUpdatedAt;
    private static long adaptiveQualityChangedAt;
    private static int adaptiveLowFpsSamples;
    private static int adaptiveHighFpsSamples;

    private static final String DEFAULT_SKY_MODE = "Космос";
    private static final String[] SKY_MODES = {
            "Космос", "Лето", "Облака", "Закат", "Сияние",
            "Галактика", "Рассвет", "Гроза", "Туманность", "Неон",
            "Метеоры", "Инферно", "Психоделика", "Радуга", "Луна",
            "Затмение", "Сумерки", "Кристалл", "Океан", "Вулкан",
            "Зима", "Лава", "Призма", "Матрица", "Звездопад",
            "Пастель", "Ледник", "Плазма", "Сакура", "Бездна",
            "Спектр", "Кровавая луна", "Изумруд",
            "Разряд", "Туманность 2", "Плазма 2", "Свечение", "Берсерк"
    };

    private static final Map<String, String> LEGACY_SKY_MODE_NAMES = Map.ofEntries(
            Map.entry("Космическая глубина", "Космос"),
            Map.entry("Ясное лето", "Лето"),
            Map.entry("Облачный фронт", "Облака"),
            Map.entry("Огненный закат", "Закат"),
            Map.entry("Полярное сияние", "Сияние"),
            Map.entry("Спиральная галактика", "Галактика"),
            Map.entry("Золотой рассвет", "Рассвет"),
            Map.entry("Грозовой шторм", "Гроза"),
            Map.entry("Звёздная туманность", "Туманность"),
            Map.entry("Неоновый горизонт", "Неон"),
            Map.entry("Метеоритный дождь", "Метеоры"),
            Map.entry("Багровое пекло", "Инферно"),
            Map.entry("Психоделический вихрь", "Психоделика"),
            Map.entry("Радужное небо", "Радуга"),
            Map.entry("Лунная ночь", "Луна"),
            Map.entry("Солнечное затмение", "Затмение"),
            Map.entry("Фиолетовые сумерки", "Сумерки"),
            Map.entry("Хрустальные грани", "Кристалл"),
            Map.entry("Океанские волны", "Океан"),
            Map.entry("Вулканический пепел", "Вулкан"),
            Map.entry("Снежная зима", "Зима"),
            Map.entry("Лавовый поток", "Лава"),
            Map.entry("Световая призма", "Призма"),
            Map.entry("Цифровая матрица", "Матрица"),
            Map.entry("Звёздный дождь", "Звездопад"),
            Map.entry("Пастельные облака", "Пастель"),
            Map.entry("Ледяной разлом", "Ледник"),
            Map.entry("Плазменный поток", "Плазма"),
            Map.entry("Цветущая сакура", "Сакура"),
            Map.entry("Дыхание бездны", "Бездна"),
            Map.entry("Цветовой спектр", "Спектр"),
            Map.entry("Изумрудное сияние", "Изумруд"),
            Map.entry("Грозовой разряд", "Разряд"),
            Map.entry("Эфирная туманность", "Туманность 2"),
            Map.entry("Живая плазма", "Плазма 2"),
            Map.entry("Световые ленты", "Свечение")
    );

    public static final String FOG_DO_NOTHING = "Ничего не делать";
    public static final String FOG_CLEAR = "Очистить";
    public static final String FOG_OVERRIDE = "Переопределить";
    public static final String FOG_TYPE_NORMAL = "Обычный";
    public static final String FOG_TYPE_ATMOSPHERIC = "Атмосферный";
    public static final String FOG_TYPE_SKY = "Небесный";

    public static final String WEATHER_UNCHANGED = "Не менять";
    public static final String WEATHER_CLEAR = "Ясно";
    public static final String WEATHER_RAIN = "Дождь";
    public static final String WEATHER_THUNDER = "Гроза";

    public static ModeSetting mode = new ModeSetting("Время игры", "День", "День", "Ночь", "Вечер", "Закат", "Рассвет", "Кастом");
    public static SliderSetting customTime = new SliderSetting("Ваше время", 6000, 0, 24000, 100, false)
            .hidden(() -> !mode.is("Кастом"));

    public static ModeSetting weather = new ModeSetting(
            "Погода",
            WEATHER_UNCHANGED,
            WEATHER_UNCHANGED,
            WEATHER_CLEAR,
            WEATHER_RAIN,
            WEATHER_THUNDER
    );

    public static ModeSetting fog = new ModeSetting("Туман", FOG_DO_NOTHING, FOG_DO_NOTHING, FOG_CLEAR, FOG_OVERRIDE);
    public static ModeSetting fogType = new ModeSetting(
            "Тип тумана",
            FOG_TYPE_NORMAL,
            FOG_TYPE_NORMAL,
            FOG_TYPE_ATMOSPHERIC,
            FOG_TYPE_SKY
    ).hidden(() -> !fog.is(FOG_OVERRIDE));
    public static SliderSetting fogStart = (SliderSetting) new SliderSetting("Начало тумана", 0.5F, 0.05F, 1.5F, 0.05F, false)
            .hidden(() -> !isNormalTypeSelected());
    public static SliderSetting fogEnd = (SliderSetting) new SliderSetting("Конец тумана", 1.0F, 0.1F, 3.0F, 0.05F, false)
            .hidden(() -> !isNormalTypeSelected());
    public static BooleanSetting fogInLiquids = (BooleanSetting) new BooleanSetting("Туман в жидкостях", false)
            .description("Применяет настройки тумана также под водой, в лаве и рыхлом снегу")
            .hidden(() -> !isVolumetricTypeSelected());

    public static ModeSetting fogColorMode = new ModeSetting("Цвет тумана", "Тема", "Тема", "Свой")
            .hidden(() -> !fog.is(FOG_OVERRIDE) || !fogType.is(FOG_TYPE_NORMAL));
    public static HueSetting fogColor = (HueSetting) new HueSetting("Свой цвет тумана", 40.0F)
            .hidden(() -> !fog.is(FOG_OVERRIDE) || !fogType.is(FOG_TYPE_NORMAL) || !fogColorMode.is("Свой"));

    public static SliderSetting atmosphericDensity = (SliderSetting) new SliderSetting(
            "Плотность", 0.15F, 0.02F, 0.80F, 0.01F, false
    ).hidden(() -> !isVolumetricTypeSelected());
    public static SliderSetting atmosphericNearDistance = (SliderSetting) new SliderSetting(
            "Чистая зона рядом", 12.0F, 0.0F, 48.0F, 1.0F, false
    ).hidden(() -> !isVolumetricTypeSelected());
    public static SliderSetting atmosphericFarDistance = (SliderSetting) new SliderSetting(
            "Дальность тумана", 160.0F, 32.0F, 320.0F, 8.0F, false
    ).hidden(() -> !isVolumetricTypeSelected());
    public static ModeSetting atmosphericColorMode = new ModeSetting(
            "Режим цвета", "Лавандовый", "Небо", "Тема", "Лавандовый", "Серый"
    ).hidden(() -> !isVolumetricTypeSelected());
    public static SliderSetting atmosphericScatteringHeight = (SliderSetting) new SliderSetting(
            "Высота рассеивания", 103.0F, -32.0F, 320.0F, 1.0F, false
    ).hidden(() -> !isAtmosphericTypeSelected());
    public static SliderSetting atmosphericLightRays = (SliderSetting) new SliderSetting(
            "Лучи света", 0.36F, 0.0F, 1.0F, 0.01F, false
    ).hidden(() -> !isAtmosphericTypeSelected());
    public static SliderSetting atmosphericSoftness = (SliderSetting) new SliderSetting(
            "Мягкость", 0.10F, 0.0F, 1.0F, 0.01F, false
    ).hidden(() -> !isVolumetricTypeSelected());
    public static BooleanSetting atmosphericRainbow = (BooleanSetting) new BooleanSetting(
            "Радуга", false
    ).hidden(() -> !isAtmosphericTypeSelected());
    public static BooleanSetting atmosphericExpert = (BooleanSetting) new BooleanSetting(
            "Экспертные настройки тумана", false
    ).hidden(() -> !isAtmosphericTypeSelected());
    public static SliderSetting atmosphericLayerHeight = (SliderSetting) new SliderSetting(
            "Высота среднего слоя", 30.0F, 8.0F, 96.0F, 2.0F, false
    ).hidden(() -> !isAtmosphericTypeSelected() || !atmosphericExpert.get());
    public static SliderSetting atmosphericCoverage = (SliderSetting) new SliderSetting(
            "Количество дымовых банков", 0.56F, 0.15F, 0.90F, 0.05F, false
    ).hidden(() -> !isVolumetricTypeSelected() || !atmosphericExpert.get());
    public static SliderSetting atmosphericScale = (SliderSetting) new SliderSetting(
            "Размер дымовых облаков", 1.0F, 0.35F, 2.5F, 0.05F, false
    ).hidden(() -> !isVolumetricTypeSelected() || !atmosphericExpert.get());
    public static SliderSetting atmosphericSpeed = (SliderSetting) new SliderSetting(
            "Активность тумана", 0.68F, 0.05F, 2.0F, 0.05F, false
    ).hidden(() -> !isVolumetricTypeSelected());
    public static ModeSetting atmosphericQuality = new ModeSetting(
            "Качество объёмного тумана", "Высокое", "Низкое", "Среднее", "Высокое"
    ).hidden(() -> !isVolumetricTypeSelected());
    public static BooleanSetting atmosphericAdaptiveQuality = (BooleanSetting) new BooleanSetting(
            "Автооптимизация тумана", true
    ).description("Снижает число шагов и внутреннее разрешение при падении FPS")
            .hidden(() -> !isVolumetricTypeSelected());
    public static BooleanSetting atmosphericDepthMap = (BooleanSetting) new BooleanSetting(
            "Показать Depth Map", false
    ).description("Показывает реальную линейную карту глубины сцены")
            .hidden(() -> !isVolumetricTypeSelected());
    public static SliderSetting atmosphericGroundWeight = (SliderSetting) new SliderSetting(
            "Сила приземного слоя", 0.80F, 0.0F, 1.50F, 0.05F, false
    ).hidden(() -> !isAtmosphericTypeSelected() || !atmosphericExpert.get());
    public static SliderSetting atmosphericGroundThickness = (SliderSetting) new SliderSetting(
            "Толщина приземного слоя", 14.0F, 4.0F, 40.0F, 1.0F, false
    ).hidden(() -> !isAtmosphericTypeSelected() || !atmosphericExpert.get());
    public static SliderSetting atmosphericMiddleWeight = (SliderSetting) new SliderSetting(
            "Сила среднего слоя", 1.0F, 0.0F, 1.50F, 0.05F, false
    ).hidden(() -> !isAtmosphericTypeSelected() || !atmosphericExpert.get());
    public static SliderSetting atmosphericMiddleThickness = (SliderSetting) new SliderSetting(
            "Толщина среднего слоя", 34.0F, 8.0F, 80.0F, 2.0F, false
    ).hidden(() -> !isAtmosphericTypeSelected() || !atmosphericExpert.get());
    public static SliderSetting atmosphericUpperWeight = (SliderSetting) new SliderSetting(
            "Сила верхнего фронта", 0.46F, 0.0F, 1.50F, 0.05F, false
    ).hidden(() -> !isAtmosphericTypeSelected() || !atmosphericExpert.get());
    public static SliderSetting atmosphericUpperHeight = (SliderSetting) new SliderSetting(
            "Высота верхнего фронта", 72.0F, 28.0F, 160.0F, 2.0F, false
    ).hidden(() -> !isAtmosphericTypeSelected() || !atmosphericExpert.get());
    public static SliderSetting atmosphericUpperThickness = (SliderSetting) new SliderSetting(
            "Толщина верхнего фронта", 54.0F, 12.0F, 120.0F, 2.0F, false
    ).hidden(() -> !isAtmosphericTypeSelected() || !atmosphericExpert.get());
    public static SliderSetting atmosphericScattering = (SliderSetting) new SliderSetting(
            "Рассеивание света", 0.62F, 0.0F, 1.0F, 0.05F, false
    ).hidden(() -> !isVolumetricTypeSelected() || !atmosphericExpert.get());
    public static SliderSetting atmosphericWind = (SliderSetting) new SliderSetting(
            "Сила ветра", 0.82F, 0.0F, 2.0F, 0.05F, false
    ).hidden(() -> !isVolumetricTypeSelected() || !atmosphericExpert.get());
    public static SliderSetting atmosphericEventStrength = (SliderSetting) new SliderSetting(
            "Сила погодных событий", 0.70F, 0.0F, 1.50F, 0.05F, false
    ).hidden(() -> !isAtmosphericTypeSelected() || !atmosphericExpert.get());
    public static SliderSetting atmosphericTemporalStability = (SliderSetting) new SliderSetting(
            "Стабильность Temporal", 0.80F, 0.0F, 0.96F, 0.02F, false
    ).hidden(() -> !isVolumetricTypeSelected() || !atmosphericExpert.get());
    public static BooleanSetting atmosphericHurricanes = (BooleanSetting) new BooleanSetting(
            "Редкие ураганы", true
    ).description("Редко формирует непрерывный объёмный вихрь без частиц")
            .hidden(() -> !isAtmosphericTypeSelected() || !atmosphericExpert.get());
    public static ModeSetting atmosphericHurricaneRarity = new ModeSetting(
            "Редкость ураганов", "Редко", "Очень редко", "Редко", "Иногда"
    ).hidden(() -> !isAtmosphericTypeSelected() || !atmosphericExpert.get() || !atmosphericHurricanes.get());
    public static SliderSetting atmosphericHurricaneStrength = (SliderSetting) new SliderSetting(
            "Сила урагана", 1.0F, 0.35F, 2.0F, 0.05F, false
    ).hidden(() -> !isAtmosphericTypeSelected() || !atmosphericExpert.get() || !atmosphericHurricanes.get());

    public static BooleanSetting blurWorld = new BooleanSetting("Размытие мира", false).description("Добавляет красивое плавное размытие на туман игры");
    public static SliderSetting blurStrength = (SliderSetting) new SliderSetting("Сила размытия", 3.0F, 1.0F, 20.0F, 0.5F, false)
            .hidden(() -> !blurWorld.get());
    public static SliderSetting blurFogDistance = (SliderSetting) new SliderSetting("Дистанция тумана", 80.0F, 0.0F, 200.0F, 1.0F, false)
            .hidden(() -> !blurWorld.get());
    public static BooleanSetting blurLinear = new BooleanSetting("Линейная выборка", true)
            .hidden(() -> !blurWorld.get());
    public static BooleanSetting blurRgbPuke = new BooleanSetting("Fog RGB Puke", false)
            .hidden(() -> !blurWorld.get());
    public static SliderSetting blurRgbOpacity = (SliderSetting) new SliderSetting("RGB прозрачность", 15.0F, 1.0F, 100.0F, 1.0F, false)
            .hidden(() -> !blurWorld.get() || !blurRgbPuke.get());
    public static SliderSetting blurRgbSaturation = (SliderSetting) new SliderSetting("RGB насыщенность", 70.0F, 0.0F, 100.0F, 1.0F, false)
            .hidden(() -> !blurWorld.get() || !blurRgbPuke.get());
    public static SliderSetting blurRgbBrightness = (SliderSetting) new SliderSetting("RGB яркость", 100.0F, 0.0F, 100.0F, 1.0F, false)
            .hidden(() -> !blurWorld.get() || !blurRgbPuke.get());

    public static BooleanSetting skyShader = new BooleanSetting("Шейдер для неба", false).description("Добавляет красивый шейдер на небо, у которого очень много видов");
    public static ModeSetting skyShaderMode = new ModeSetting("Общее небо", DEFAULT_SKY_MODE, SKY_MODES)
            .hidden(() -> !skyShader.get());
    public static BooleanSetting worldSkyOverride = new BooleanSetting("Отдельное небо для текущего мира", false)
            .hidden(() -> !skyShader.get());
    public static ModeSetting worldSkyMode = new ModeSetting("Небо текущего мира", DEFAULT_SKY_MODE, SKY_MODES)
            .hidden(() -> !skyShader.get() || !worldSkyOverride.get());
    public static SliderSetting skySpeed = (SliderSetting) new SliderSetting("Скорость неба", 1.0F, 0.1F, 5.0F, 0.1F, false)
            .hidden(() -> !skyShader.get());
    public static SliderSetting skyIntensity = (SliderSetting) new SliderSetting("Яркость неба", 1.0F, 0.2F, 2.0F, 0.05F, false)
            .hidden(() -> !skyShader.get());
    public static BooleanSetting changeSaturation = new BooleanSetting("Изменить насыщенность игры", false).description("Изменяет насыщенность игры, и делает мир красивым");
    public static SliderSetting saturationLevel = (SliderSetting) new SliderSetting("Уровень насыщенности", 1.0F, 0.0F, 2.0F, 0.05F, false).hidden(() -> !changeSaturation.get());

    public static BooleanSetting wetWorld = (BooleanSetting) new BooleanSetting("WetWorld / отражения", false)
            .description("Добавляет экранные отражения на горизонтальные поверхности мира");
    public static SliderSetting wetWorldReflection = (SliderSetting) new SliderSetting(
            "Отражение", 70.0F, 0.0F, 100.0F, 5.0F, false
    ).hidden(() -> !wetWorld.get());
    public static SliderSetting wetWorldMoisture = (SliderSetting) new SliderSetting(
            "Количество влаги", 60.0F, 0.0F, 100.0F, 5.0F, false
    ).hidden(() -> !wetWorld.get());
    public static ModeSetting wetWorldQuality = (ModeSetting) new ModeSetting(
            "Качество влаги", "Среднее", "Низкое", "Среднее", "Высокое"
    ).hidden(() -> !wetWorld.get());

    public static BooleanSetting winterSnowfall = (BooleanSetting) new BooleanSetting("Снегопад Silent", false)
            .description("Объёмный снег с перспективой, кристаллами и коллизией по глубине мира");
    public static BooleanSetting winterFrost = (BooleanSetting) new BooleanSetting("Иней на блоках", false)
            .description("Иней покрывает открытые верхние грани и кромки поверхности");
    public static SliderSetting winterFrostAmount = (SliderSetting) new SliderSetting(
            "Сила инея", 0.7F, 0.1F, 1.0F, 0.05F, false
    ).hidden(() -> !winterFrost.get());
    public static SliderSetting winterSnowDensity = (SliderSetting) new SliderSetting(
            "Плотность снега", 1.0F, 0.2F, 2.5F, 0.1F, false
    ).hidden(() -> !winterSnowfall.get());
    public static SliderSetting winterSnowSize = (SliderSetting) new SliderSetting(
            "Размер снежинок", 1.2F, 0.4F, 3.0F, 0.05F, false
    ).hidden(() -> !winterSnowfall.get());
    public static SliderSetting winterSnowSpeed = (SliderSetting) new SliderSetting(
            "Скорость снега", 1.0F, 0.2F, 2.5F, 0.1F, false
    ).hidden(() -> !winterSnowfall.get());
    public static SliderSetting winterSnowWind = (SliderSetting) new SliderSetting(
            "Сила ветра снега", 0.9F, 0.0F, 4.0F, 0.1F, false
    ).hidden(() -> !winterSnowfall.get());
    public static SliderSetting winterSnowWindDirection = (SliderSetting) new SliderSetting(
            "Направление ветра снега", 25.0F, 0.0F, 360.0F, 5.0F, false
    ).hidden(() -> !winterSnowfall.get());
    public static SliderSetting winterSnowGusts = (SliderSetting) new SliderSetting(
            "Порывы ветра", 45.0F, 0.0F, 100.0F, 5.0F, false
    ).hidden(() -> !winterSnowfall.get());
    public static SliderSetting winterSnowFlutter = (SliderSetting) new SliderSetting(
            "Покачивание снежинок", 50.0F, 0.0F, 100.0F, 5.0F, false
    ).hidden(() -> !winterSnowfall.get());
    public static SliderSetting winterSnowRotation = (SliderSetting) new SliderSetting(
            "Вращение снежинок", 0.7F, 0.0F, 3.0F, 0.1F, false
    ).hidden(() -> !winterSnowfall.get());
    public static SliderSetting winterSnowSoftness = (SliderSetting) new SliderSetting(
            "Мягкость снежинок", 20.0F, 0.0F, 100.0F, 5.0F, false
    ).hidden(() -> !winterSnowfall.get());
    public static SliderSetting winterSnowNearBlur = (SliderSetting) new SliderSetting(
            "Размытие снега вблизи", 20.0F, 0.0F, 100.0F, 5.0F, false
    ).hidden(() -> !winterSnowfall.get());
    public static SliderSetting winterSnowDistance = (SliderSetting) new SliderSetting(
            "Дальность снегопада", 28.0F, 8.0F, 48.0F, 2.0F, false
    ).hidden(() -> !winterSnowfall.get());
    public static ModeSetting winterSnowStyle = (ModeSetting) new ModeSetting(
            "Форма снежинок", "Смешанные", "Смешанные", "Кристаллы", "Хлопья"
    ).hidden(() -> !winterSnowfall.get());
    public static ModeSetting winterSnowQuality = (ModeSetting) new ModeSetting(
            "Качество снега", "Сбалансированное", "Экономное", "Сбалансированное", "Высокое"
    ).hidden(() -> !winterSnowfall.get());
    public static HueSetting winterSnowColor = (HueSetting) new HueSetting(
            "Цвет снежинок", 66.0F, 0.08F, 1.0F
    ).hidden(() -> !winterSnowfall.get());

    private final BooleanSetting cubesEnabled = new BooleanSetting("Кубы", false).description("Добаляет красивые кубы со свечением по миру, и не только кубы");
    private final CubesEngine cubes = new CubesEngine();
    private final AtmosphericFogController atmosphericFog = new AtmosphericFogController();
    private final AtmosphericFogEnvironment atmosphericEnvironment = new AtmosphericFogEnvironment();
    private final Vector3f atmosphericLightDirection = new Vector3f();
    private AtmosphericFogPipeline atmosphericFogPipeline;
    private realclient.renderengine.render.pipeline.WetWorldPipeline wetWorldPipeline;
    private realclient.renderengine.render.pipeline.AmbienceSnowPipeline ambienceSnowPipeline;
    private realclient.renderengine.render.pipeline.AmbienceFrostPipeline ambienceFrostPipeline;
    private final BooleanSetting fallingThingsEnabled = new BooleanSetting("Падающие штуки", false);
    private FlyingBeetle fallingThings;

    private static Ambience instance;

    public Ambience() {
        this.addSettings(this.buildSettings());
        instance = this;
    }

    public void attachFlyingBeetle(FlyingBeetle fallingThings) {
        this.fallingThings = fallingThings;
        this.addSetting(this.fallingThingsEnabled);
        for (Setting<?> setting : fallingThings.getSettings()) {
            Supplier<Boolean> originalHidden = setting.hidden;
            setting.hidden = () -> !this.fallingThingsEnabled.get() || Boolean.TRUE.equals(originalHidden.get());
            this.addSetting(setting);
        }
    }

    @Override
    public void onEnable() {
        super.onEnable();
        synchronizeFlyingBeetle();
    }

    @EventInit
    public void onFlyingBeetleUpdate(EventUpdate event) {
        synchronizeFlyingBeetle();
    }

    public void synchronizeFlyingBeetle() {
        if (this.fallingThings == null) return;
        boolean targetState = this.enable && this.fallingThingsEnabled.get();
        if (this.fallingThings.enable != targetState) {
            this.fallingThings.setState(targetState);
        }
    }

    private Setting[] buildSettings() {
        List<Setting> list = new ArrayList<>();
        list.add(mode);
        list.add(customTime);
        list.add(weather);
        list.add(fog);
        list.add(fogType);
        list.add(fogStart);
        list.add(fogEnd);
        list.add(fogInLiquids);
        list.add(fogColorMode);
        list.add(fogColor);
        list.add(atmosphericDensity);
        list.add(atmosphericNearDistance);
        list.add(atmosphericFarDistance);
        list.add(atmosphericColorMode);
        list.add(atmosphericScatteringHeight);
        list.add(atmosphericLightRays);
        list.add(atmosphericSoftness);
        list.add(atmosphericRainbow);
        list.add(atmosphericQuality);
        list.add(atmosphericAdaptiveQuality);
        list.add(atmosphericDepthMap);
        list.add(atmosphericSpeed);
        list.add(atmosphericExpert);
        list.add(atmosphericGroundWeight);
        list.add(atmosphericGroundThickness);
        list.add(atmosphericMiddleWeight);
        list.add(atmosphericLayerHeight);
        list.add(atmosphericMiddleThickness);
        list.add(atmosphericUpperWeight);
        list.add(atmosphericUpperHeight);
        list.add(atmosphericUpperThickness);
        list.add(atmosphericCoverage);
        list.add(atmosphericScale);
        list.add(atmosphericScattering);
        list.add(atmosphericWind);
        list.add(atmosphericEventStrength);
        list.add(atmosphericTemporalStability);
        list.add(atmosphericHurricanes);
        list.add(atmosphericHurricaneRarity);
        list.add(atmosphericHurricaneStrength);
        list.add(blurWorld);
        list.add(blurStrength);
        list.add(blurFogDistance);
        list.add(blurLinear);
        list.add(blurRgbPuke);
        list.add(blurRgbOpacity);
        list.add(blurRgbSaturation);
        list.add(blurRgbBrightness);
        list.add(skyShader);
        list.add(skyShaderMode);
        list.add(worldSkyOverride);
        list.add(worldSkyMode);
        list.add(skySpeed);
        list.add(skyIntensity);
        list.add(changeSaturation);
        list.add(saturationLevel);
        list.add(wetWorld);
        list.add(wetWorldReflection);
        list.add(wetWorldMoisture);
        list.add(wetWorldQuality);
        list.add(winterSnowfall);
        list.add(winterFrost);
        list.add(winterFrostAmount);
        list.add(winterSnowDensity);
        list.add(winterSnowSize);
        list.add(winterSnowSpeed);
        list.add(winterSnowWind);
        list.add(winterSnowWindDirection);
        list.add(winterSnowGusts);
        list.add(winterSnowFlutter);
        list.add(winterSnowRotation);
        list.add(winterSnowSoftness);
        list.add(winterSnowNearBlur);
        list.add(winterSnowDistance);
        list.add(winterSnowStyle);
        list.add(winterSnowQuality);
        list.add(winterSnowColor);

        list.add(this.cubesEnabled);
        for (Setting s : this.cubes.settings()) {
            list.add(this.gate(s, this.cubesEnabled));
        }
        return list.toArray(new Setting[0]);
    }

    private Setting gate(Setting setting, BooleanSetting toggle) {
        java.util.function.Supplier<Boolean> previous = setting.hidden;
        setting.hidden = () -> !toggle.get() || (previous != null && previous.get());
        return setting;
    }

    public static long getVisualTime(long realTime) {
        if (instance == null || !instance.enable) {
            animatedTime = Double.NaN;
            animatedTimeUpdatedAt = 0L;
            return realTime;
        }

        double target = getTargetVisualTime(realTime);
        long now = System.nanoTime();
        if (Double.isNaN(animatedTime) || animatedTimeUpdatedAt == 0L) {
            animatedTime = target;
        } else {
            double deltaSeconds = Math.min(0.1, (now - animatedTimeUpdatedAt) / 1_000_000_000.0);
            double difference = shortestDayDifference(animatedTime, target);
            double blend = 1.0 - Math.exp(-deltaSeconds / TIME_SMOOTHING_SECONDS);
            animatedTime = wrapDayTime(animatedTime + difference * blend);
            if (Math.abs(difference) < 0.5) animatedTime = wrapDayTime(target);
        }
        animatedTimeUpdatedAt = now;
        return (long) animatedTime;
    }

    private static double getTargetVisualTime(long realTime) {
        if (mode.is("День")) return 6000.0;
        if (mode.is("Ночь")) return 18000.0;
        if (mode.is("Вечер")) return 13000.0;
        if (mode.is("Закат")) return 12000.0;
        if (mode.is("Рассвет")) return 23000.0;
        if (mode.is("Кастом")) return customTime.current;
        return wrapDayTime(realTime);
    }

    private static double shortestDayDifference(double from, double to) {
        double difference = (to - from) % DAY_LENGTH;
        if (difference > DAY_LENGTH / 2.0) difference -= DAY_LENGTH;
        if (difference < -DAY_LENGTH / 2.0) difference += DAY_LENGTH;
        return difference;
    }

    private static double wrapDayTime(double time) {
        double wrapped = time % DAY_LENGTH;
        return wrapped < 0.0 ? wrapped + DAY_LENGTH : wrapped;
    }

    public static void previewSkyMode(String modeName) {
        skyPreviewMode = modeName;
        skyPreviewUpdatedAt = System.currentTimeMillis();
    }

    public static String getSkyRenderMode() {
        syncWorldSkySettings();
        if (skyPreviewMode != null && System.currentTimeMillis() - skyPreviewUpdatedAt < 500L) {
            return skyPreviewMode;
        }
        String override = syncedWorldKey == null ? null : worldSkyOverrides.get(syncedWorldKey);
        return override != null ? override : skyShaderMode.currentMode;
    }

    public static boolean isSkyModeSetting(ModeSetting setting) {
        return setting == skyShaderMode || setting == worldSkyMode;
    }

    private static void syncWorldSkySettings() {
        String worldKey = currentWorldKey();
        if (worldKey == null) {
            syncedWorldKey = null;
            return;
        }

        if (!worldKey.equals(syncedWorldKey)) {
            syncedWorldKey = worldKey;
            String override = worldSkyOverrides.get(worldKey);
            syncedOverrideEnabled = override != null;
            worldSkyOverride.set(syncedOverrideEnabled);
            setSkyMode(worldSkyMode, override != null ? override : skyShaderMode.currentMode);
            syncedWorldSkyMode = worldSkyMode.currentMode;
            skyPreviewMode = null;
            return;
        }

        boolean changed = false;
        boolean overrideEnabled = worldSkyOverride.get();
        if (overrideEnabled != syncedOverrideEnabled) {
            syncedOverrideEnabled = overrideEnabled;
            if (overrideEnabled) {
                setSkyMode(worldSkyMode, isKnownSkyMode(worldSkyMode.currentMode)
                        ? worldSkyMode.currentMode : skyShaderMode.currentMode);
                worldSkyOverrides.put(worldKey, worldSkyMode.currentMode);
            } else {
                worldSkyOverrides.remove(worldKey);
                setSkyMode(worldSkyMode, skyShaderMode.currentMode);
            }
            syncedWorldSkyMode = worldSkyMode.currentMode;
            skyPreviewMode = null;
            changed = true;
        } else if (overrideEnabled && !worldSkyMode.currentMode.equals(syncedWorldSkyMode)) {
            worldSkyOverrides.put(worldKey, worldSkyMode.currentMode);
            syncedWorldSkyMode = worldSkyMode.currentMode;
            changed = true;
        } else if (!overrideEnabled && !worldSkyMode.currentMode.equals(skyShaderMode.currentMode)) {
            setSkyMode(worldSkyMode, skyShaderMode.currentMode);
            syncedWorldSkyMode = worldSkyMode.currentMode;
        }

        if (changed && realclient.RealClient.get != null && realclient.RealClient.get.configManager != null) {
            realclient.RealClient.get.configManager.autoSave();
        }
    }

    private static String currentWorldKey() {
        if (mc == null || mc.world == null) return null;
        String worldId;
        if (mc.getCurrentServerEntry() != null && mc.getCurrentServerEntry().address != null) {
            worldId = "server:" + normalizeServerAddress(mc.getCurrentServerEntry().address);
        } else if (mc.getServer() != null && mc.getServer().getSaveProperties() != null) {
            worldId = "singleplayer:" + mc.getServer().getSaveProperties().getLevelName().trim().toLowerCase(Locale.ROOT);
        } else {
            // Unknown world (no server entry, no integrated server): do not share one
            // override key across unrelated worlds - per-world skies simply do not apply.
            return null;
        }
        String dimension = mc.world.getRegistryKey().getValue().toString();
        return (worldId + "|" + dimension).trim().toLowerCase(Locale.ROOT);
    }

    /** Canonical server identity: same host with/without the default port is one world. */
    private static String normalizeServerAddress(String address) {
        String normalized = address.trim().toLowerCase(Locale.ROOT);
        if (normalized.startsWith("http://")) normalized = normalized.substring("http://".length());
        else if (normalized.startsWith("https://")) normalized = normalized.substring("https://".length());
        int slash = normalized.indexOf('/');
        if (slash >= 0) normalized = normalized.substring(0, slash);
        if (normalized.endsWith(".")) normalized = normalized.substring(0, normalized.length() - 1);
        if (normalized.endsWith(":25565")) normalized = normalized.substring(0, normalized.length() - ":25565".length());
        return normalized;
    }

    /** Drops malformed/legacy override keys and caps the map so it cannot grow without bound. */
    private static void pruneWorldSkyOverrides() {
        worldSkyOverrides.entrySet().removeIf(entry -> {
            String key = entry.getKey();
            return key == null || !key.contains("|") || key.startsWith("world:unknown|") || !isKnownSkyMode(entry.getValue());
        });
        while (worldSkyOverrides.size() > 256) {
            java.util.Iterator<String> it = worldSkyOverrides.keySet().iterator();
            if (!it.hasNext()) break;
            it.next();
            it.remove();
        }
    }

    private static boolean isKnownSkyMode(String modeName) {
        if (modeName == null) return false;
        for (String knownMode : SKY_MODES) {
            if (knownMode.equals(modeName)) return true;
        }
        return false;
    }

    private static void setSkyMode(ModeSetting setting, String modeName) {
        if (!isKnownSkyMode(modeName)) modeName = DEFAULT_SKY_MODE;
        setting.currentMode = modeName;
        setting.index = setting.modes.indexOf(modeName);
    }

    private static void captureCurrentWorldSkySelection() {
        String worldKey = syncedWorldKey;
        if (worldKey == null) return;
        if (worldSkyOverride.get() && isKnownSkyMode(worldSkyMode.currentMode)) {
            worldSkyOverrides.put(worldKey, worldSkyMode.currentMode);
        } else {
            worldSkyOverrides.remove(worldKey);
        }
    }

    @Override
    public JsonObject save() {
        captureCurrentWorldSkySelection();
        pruneWorldSkyOverrides();
        JsonObject object = super.save();
        JsonObject overrides = new JsonObject();
        for (Map.Entry<String, String> entry : worldSkyOverrides.entrySet()) {
            if (isKnownSkyMode(entry.getValue())) overrides.addProperty(entry.getKey(), entry.getValue());
        }
        object.add(WORLD_SKIES_CONFIG_KEY, overrides);
        return object;
    }

    @Override
    public void load(JsonObject object) {
        super.load(object);

        if (object != null && object.has("Settings") && object.get("Settings").isJsonObject()) {
            JsonObject settings = object.getAsJsonObject("Settings");
            migrateSkyModeSetting(settings, "Общее небо", skyShaderMode);
            migrateSkyModeSetting(settings, "Небо текущего мира", worldSkyMode);
            if (!settings.has("Общее небо") && settings.has("Тип шейдера неба")) {
                String legacyMode = migrateSkyModeName(settings.get("Тип шейдера неба").getAsString());
                if (isKnownSkyMode(legacyMode)) setSkyMode(skyShaderMode, legacyMode);
            }
        }
        worldSkyOverrides.clear();
        if (object != null && object.has(WORLD_SKIES_CONFIG_KEY)
                && object.get(WORLD_SKIES_CONFIG_KEY).isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry
                    : object.getAsJsonObject(WORLD_SKIES_CONFIG_KEY).entrySet()) {
                if (!entry.getValue().isJsonPrimitive()) continue;
                String skyMode = migrateSkyModeName(entry.getValue().getAsString());
                if (isKnownSkyMode(skyMode)) worldSkyOverrides.put(entry.getKey(), skyMode);
            }
        }
        pruneWorldSkyOverrides();
        syncedWorldKey = null;
        syncedOverrideEnabled = false;
        syncedWorldSkyMode = null;
        worldSkyOverride.set(false);
        skyPreviewMode = null;
    }

    private static void migrateSkyModeSetting(JsonObject settings, String key, ModeSetting target) {
        if (!settings.has(key) || !settings.get(key).isJsonPrimitive()) return;
        String migrated = migrateSkyModeName(settings.get(key).getAsString());
        if (isKnownSkyMode(migrated)) setSkyMode(target, migrated);
    }

    private static String migrateSkyModeName(String modeName) {
        if (modeName == null) return null;
        return LEGACY_SKY_MODE_NAMES.getOrDefault(modeName, modeName);
    }

    public static boolean isEnabled() {
        return instance != null && instance.enable;
    }

    public static Ambience getInstance() {
        return instance;
    }

    public static float getSaturation() {
        if (instance == null || !instance.enable || !changeSaturation.get()) return 1.0F;
        return saturationLevel.get().floatValue();
    }

    public boolean shouldOverrideFog() {
        return this.enable && fog.is(FOG_OVERRIDE);
    }

    public boolean isFogClearMode() {
        return this.enable && fog.is(FOG_CLEAR);
    }

    public boolean isFogOverrideMode() {
        return this.enable && fog.is(FOG_OVERRIDE);
    }

    public static boolean isNormalTypeSelected() {
        return fog.is(FOG_OVERRIDE) && fogType.is(FOG_TYPE_NORMAL);
    }

    public static boolean isAtmosphericTypeSelected() {
        return fog.is(FOG_OVERRIDE) && fogType.is(FOG_TYPE_ATMOSPHERIC);
    }

    public static boolean isSkyTypeSelected() {
        return fog.is(FOG_OVERRIDE) && fogType.is(FOG_TYPE_SKY);
    }

    public static boolean isVolumetricTypeSelected() {
        return isAtmosphericTypeSelected() || isSkyTypeSelected();
    }

    public boolean shouldOverrideFogColor() {
        return shouldOverrideFog() && fogType.is(FOG_TYPE_NORMAL);
    }

    public boolean shouldOverrideFogChannel(int channel) {
        if (isFogClearMode()) return true;
        if (!isFogOverrideMode()) return false;
        if (fogType.is(FOG_TYPE_ATMOSPHERIC)) return true;
        if (fogType.is(FOG_TYPE_SKY)) return false;
        return true;
    }

    public boolean shouldClearFogChannel(int channel) {
        return isFogClearMode() || (isFogOverrideMode() && fogType.is(FOG_TYPE_ATMOSPHERIC));
    }

    public float getFogStartMultiplier() {
        return fogStart.get().floatValue();
    }

    public float getFogEndMultiplier() {
        return fogEnd.get().floatValue();
    }

    public boolean shouldApplyFog(Camera camera) {
        if (!this.enable || fog.is(FOG_DO_NOTHING) || camera == null) return false;
        CameraSubmersionType submersion = camera.getSubmersionType();
        return fogInLiquids.get()
                || submersion == CameraSubmersionType.NONE
                || submersion == CameraSubmersionType.ATMOSPHERIC;
    }

    public float getFogEndDistance(float viewDistance) {
        float safeViewDistance = Float.isFinite(viewDistance) && viewDistance > 0.0F
                ? viewDistance
                : 16.0F;
        return Math.max(1.0F, safeViewDistance * getFogEndMultiplier());
    }

    public float getFogStartDistance(float viewDistance) {
        float end = getFogEndDistance(viewDistance);
        float requested = end * getFogStartMultiplier();
        return MathHelper.clamp(requested, 0.0F, Math.max(0.0F, end - 0.1F));
    }

    public static boolean shouldOverrideWeather() {
        return isEnabled() && !weather.is(WEATHER_UNCHANGED);
    }

    public static float getRainGradient(float vanillaGradient) {
        if (!shouldOverrideWeather()) return vanillaGradient;
        return weather.is(WEATHER_CLEAR) ? 0.0F : 1.0F;
    }

    public static float getThunderGradient(float vanillaGradient) {
        if (!shouldOverrideWeather()) return vanillaGradient;
        return weather.is(WEATHER_THUNDER) ? 1.0F : 0.0F;
    }

    public boolean isBlurEnabled() {
        return this.enable && blurWorld.get();
    }

    public boolean isVolumetricFogEnabled() {
        return this.enable && isVolumetricTypeSelected();
    }

    public int getVolumetricFogTypeId() {
        return fogType.is(FOG_TYPE_SKY) ? 2 : 1;
    }

    public int getAtmosphericQualityLevel() {
        int selected = atmosphericQuality.is("Низкое") ? 1
                : atmosphericQuality.is("Среднее") ? 2 : 3;
        if (!atmosphericAdaptiveQuality.get()) return selected;

        long now = System.currentTimeMillis();
        if (adaptiveQualityUpdatedAt == 0L || now - adaptiveQualityUpdatedAt >= 2_000L) {
            int fps = mc.getCurrentFps();
            if (fps > 0 && fps < 58) {
                adaptiveLowFpsSamples++;
                adaptiveHighFpsSamples = 0;
            } else if (fps >= 110) {
                adaptiveHighFpsSamples++;
                adaptiveLowFpsSamples = 0;
            } else {
                adaptiveLowFpsSamples = Math.max(0, adaptiveLowFpsSamples - 1);
                adaptiveHighFpsSamples = Math.max(0, adaptiveHighFpsSamples - 1);
            }

            long sinceChange = adaptiveQualityChangedAt == 0L
                    ? Long.MAX_VALUE : now - adaptiveQualityChangedAt;
            if (adaptiveLowFpsSamples >= 3 && sinceChange >= 10_000L) {
                adaptiveAtmosphericQuality = Math.max(1, adaptiveAtmosphericQuality - 1);
                adaptiveLowFpsSamples = adaptiveHighFpsSamples = 0;
                adaptiveQualityChangedAt = now;
            } else if (adaptiveHighFpsSamples >= 15 && sinceChange >= 60_000L) {
                adaptiveAtmosphericQuality = Math.min(3, adaptiveAtmosphericQuality + 1);
                adaptiveLowFpsSamples = adaptiveHighFpsSamples = 0;
                adaptiveQualityChangedAt = now;
            }
            adaptiveQualityUpdatedAt = now;
        }
        return Math.min(selected, adaptiveAtmosphericQuality);
    }

    public float getBlurStrength() {
        return blurStrength.get().floatValue();
    }

    public float getBlurFogDistance() {
        return blurFogDistance.get().floatValue();
    }

    public boolean isBlurLinear() {
        return blurLinear.get();
    }

    private static realclient.renderengine.render.pipeline.FogBlurPipeline blurPipeline;

    public void renderFogBlur() {
        if (!isBlurEnabled()) return;
        if (mc.player == null || mc.world == null) return;
        if (mc.gameRenderer != null && mc.gameRenderer.isRenderingPanorama()) return;
        try {
            if (blurPipeline == null) {
                blurPipeline = new realclient.renderengine.render.pipeline.FogBlurPipeline();
            }
            blurPipeline.apply(mc, getBlurStrength(), getBlurFogDistance(), isBlurLinear(),
                    blurRgbPuke.get(),
                    blurRgbOpacity.get().floatValue() / 100.0F,
                    blurRgbSaturation.get().floatValue() / 100.0F,
                    blurRgbBrightness.get().floatValue() / 100.0F);
        } catch (Exception ignored) {
        }
    }

    public int getFogColorValue() {
        if (!fogType.is(FOG_TYPE_NORMAL)) {
            return 0xFF969696;
        }
        if (fogColorMode.is("Свой")) {
            return fogColor.getRGB();
        }
        return Renderer2D.ColorUtil.getClientColor();
    }

    public void renderVolumetricFog(Matrix4f projectionMatrix, Matrix4f viewMatrix, float tickDelta) {
        if (!isVolumetricFogEnabled() || mc.player == null || mc.world == null
                || mc.gameRenderer == null || mc.gameRenderer.isRenderingPanorama()) return;
        Camera camera = mc.gameRenderer.getCamera();
        if (camera == null || !shouldApplyFog(camera)) return;

        try {
            if (this.atmosphericFogPipeline == null) {
                this.atmosphericFogPipeline = new AtmosphericFogPipeline();
            }
            if (isAtmosphericTypeSelected()) {
                this.atmosphericFog.update(
                        camera.getCameraPos(),
                        atmosphericSpeed.get().floatValue(),
                        atmosphericHurricanes.get(),
                        atmosphericHurricaneRarity.get(),
                        atmosphericHurricaneStrength.get().floatValue()
                );
            } else {
                this.atmosphericFog.clear();
            }

            float viewDistance = mc.gameRenderer.getFarPlaneDistance();
            float farDistance = Math.min(viewDistance, atmosphericFarDistance.get().floatValue());
            AtmosphericFogEnvironment.Snapshot environment = this.atmosphericEnvironment.update(mc, camera);
            AtmosphericFogController.WeatherSnapshot weatherSnapshot = this.atmosphericFog.snapshot(
                    camera, atmosphericEventStrength.get().floatValue()
            );
            int atmosphericTint = atmosphericColorMode.is("Тема")
                    ? Renderer2D.ColorUtil.getClientColor()
                    : atmosphericColorMode.is("Лавандовый") ? 0xFFC8A5EE
                    : atmosphericColorMode.is("Серый") ? 0xFF9A9DA5
                    : 0xFFFFFFFF;
            float tintRed = (atmosphericTint >> 16 & 0xFF) / 255.0F;
            float tintGreen = (atmosphericTint >> 8 & 0xFF) / 255.0F;
            float tintBlue = (atmosphericTint & 0xFF) / 255.0F;
            float tintMode = atmosphericColorMode.is("Небо") ? 0.0F
                    : atmosphericColorMode.is("Тема") ? 1.0F
                    : atmosphericColorMode.is("Лавандовый") ? 2.0F : 3.0F;
            long visualTime = getVisualTime(mc.world.getTimeOfDay());
            float celestialAngle = (float) ((((visualTime + tickDelta) % 24000.0F) - 6000.0F)
                    / 24000.0F * Math.PI * 2.0);
            float sunDirectionX = 0.0F;
            float sunDirectionY = (float) Math.cos(celestialAngle);
            float sunDirectionZ = (float) Math.sin(celestialAngle);

            if (sunDirectionY < -0.08F) {
                sunDirectionY = -sunDirectionY;
                sunDirectionZ = -sunDirectionZ;
            }
            Vector3f celestialDirection = atmosphericLightDirection
                    .set(sunDirectionX, sunDirectionY, sunDirectionZ).normalize();
            if (skyShader.get()) {
                celestialDirection = SkyShaderRenderer.getInstance().resolveDominantLightDirection(
                        getSkyRenderMode(), skySpeed.get().floatValue(), celestialDirection,
                        atmosphericLightDirection
                );
            }
            sunDirectionX = celestialDirection.x;
            sunDirectionY = celestialDirection.y;
            sunDirectionZ = celestialDirection.z;
            AtmosphericFogPipeline.Parameters parameters = new AtmosphericFogPipeline.Parameters(
                    atmosphericDensity.get().floatValue(),
                    atmosphericNearDistance.get().floatValue(),
                    farDistance,
                    atmosphericScale.get().floatValue(),
                    atmosphericCoverage.get().floatValue(),
                    atmosphericSpeed.get().floatValue(),
                    atmosphericGroundWeight.get().floatValue(),
                    atmosphericGroundThickness.get().floatValue(),
                    atmosphericMiddleWeight.get().floatValue(),
                    atmosphericLayerHeight.get().floatValue(),
                    atmosphericMiddleThickness.get().floatValue(),
                    atmosphericUpperWeight.get().floatValue(),
                    atmosphericUpperHeight.get().floatValue(),
                    atmosphericUpperThickness.get().floatValue(),
                    atmosphericScattering.get().floatValue(),
                    atmosphericWind.get().floatValue(),
                    atmosphericEventStrength.get().floatValue(),
                    atmosphericTemporalStability.get().floatValue(),
                    getAtmosphericSkyLuminance(tickDelta, visualTime),
                    atmosphericDepthMap.get(),
                    atmosphericScatteringHeight.get().floatValue(),
                    atmosphericLightRays.get().floatValue(),
                    atmosphericSoftness.get().floatValue(),
                    atmosphericRainbow.get(),
                    tintRed, tintGreen, tintBlue, tintMode,
                    sunDirectionX, sunDirectionY, sunDirectionZ
            );
            this.atmosphericFogPipeline.apply(
                    mc,
                    camera,
                    projectionMatrix,
                    viewMatrix,
                    tickDelta,
                    getVolumetricFogTypeId(),
                    getAtmosphericQualityLevel(),
                    parameters,
                    weatherSnapshot,
                    environment
            );
        } catch (Exception exception) {
            System.err.println("[RealClient] Atmospheric fog render error: " + exception.getMessage());
        }
    }

    public void renderWetWorld(Matrix4f projectionMatrix, Matrix4f viewMatrix, float tickDelta) {
        if (!this.enable || !wetWorld.get() || mc.player == null || mc.world == null
                || mc.gameRenderer == null || mc.gameRenderer.isRenderingPanorama()) return;
        Camera camera = mc.gameRenderer.getCamera();
        if (camera == null || camera.getSubmersionType() != CameraSubmersionType.NONE) return;
        try {
            if (wetWorldPipeline == null) wetWorldPipeline = new realclient.renderengine.render.pipeline.WetWorldPipeline();
            float qualitySteps = wetWorldQuality.is("Низкое") ? 14.0F
                    : wetWorldQuality.is("Высокое") ? 40.0F : 24.0F;
            wetWorldPipeline.render(mc, projectionMatrix, viewMatrix,
                    wetWorldReflection.get().floatValue() / 100.0F,
                    wetWorldMoisture.get().floatValue() / 100.0F,
                    qualitySteps, tickDelta);
        } catch (Exception exception) {
            System.err.println("[RealClient] WetWorld render error: " + exception.getMessage());
        }
    }

    public void renderWinterSnowfall(Matrix4f projectionMatrix, Matrix4f viewMatrix) {
        if (!this.enable || !winterSnowfall.get() || mc.player == null || mc.world == null
                || mc.gameRenderer == null || mc.gameRenderer.isRenderingPanorama()) return;
        Camera camera = mc.gameRenderer.getCamera();
        if (camera == null || camera.getSubmersionType() != CameraSubmersionType.NONE) return;
        try {
            if (ambienceSnowPipeline == null) {
                ambienceSnowPipeline = new realclient.renderengine.render.pipeline.AmbienceSnowPipeline();
            }
            int color = winterSnowColor.getRGB();
            float quality = winterSnowQuality.is("Экономное") ? 1.0F
                    : winterSnowQuality.is("Высокое") ? 3.0F : 2.0F;
            float shape = winterSnowStyle.is("Кристаллы") ? 1.0F
                    : winterSnowStyle.is("Хлопья") ? 2.0F : 0.0F;
            ambienceSnowPipeline.render(mc, projectionMatrix, viewMatrix,
                    new realclient.renderengine.render.pipeline.AmbienceSnowPipeline.Parameters(
                            winterSnowDensity.get().floatValue(), winterSnowSpeed.get().floatValue(),
                            winterSnowSize.get().floatValue(), 0.70F, 0.90F, shape,
                            winterSnowWind.get().floatValue(),
                            (float) Math.toRadians(winterSnowWindDirection.get().floatValue()),
                            winterSnowGusts.get().floatValue() * 0.01F,
                            winterSnowFlutter.get().floatValue() * 0.01F,
                            winterSnowRotation.get().floatValue(), winterSnowSoftness.get().floatValue() * 0.01F,
                            winterSnowNearBlur.get().floatValue() * 0.01F,
                            winterSnowDistance.get().floatValue(),
                            (color >> 16 & 0xFF) / 255.0F, (color >> 8 & 0xFF) / 255.0F,
                            (color & 0xFF) / 255.0F, quality
                    ));
        } catch (Exception exception) {
            System.err.println("[RealClient] Ambience snowfall render error: " + exception.getMessage());
        }
    }

    public void renderWinterFrost(Matrix4f projectionMatrix, Matrix4f viewMatrix) {
        if (!this.enable || !winterFrost.get() || mc.player == null || mc.world == null
                || mc.gameRenderer == null || mc.gameRenderer.isRenderingPanorama()) return;
        Camera camera = mc.gameRenderer.getCamera();
        if (camera == null || camera.getSubmersionType() != CameraSubmersionType.NONE) return;
        try {
            if (ambienceFrostPipeline == null) {
                ambienceFrostPipeline = new realclient.renderengine.render.pipeline.AmbienceFrostPipeline();
            }
            AtmosphericFogEnvironment.Snapshot environment = atmosphericEnvironment.update(mc, camera);
            ambienceFrostPipeline.apply(mc, projectionMatrix, viewMatrix, environment,
                    winterFrostAmount.get().floatValue());
        } catch (Exception exception) {
            System.err.println("[RealClient] Ambience frost render error: " + exception.getMessage());
        }
    }

    private float getAtmosphericSkyLuminance(float tickDelta, long visualTime) {
        if (mc.world == null) return 0.55F;
        double phase = ((visualTime % 24000L) - 6000.0) / 24000.0 * Math.PI * 2.0;
        float daylight = MathHelper.clamp((float) (Math.cos(phase) * 0.5 + 0.5), 0.0F, 1.0F);
        float rain = getRainGradient(mc.world.getRainGradient(tickDelta));
        float thunder = getThunderGradient(mc.world.getThunderGradient(tickDelta));
        float luminance = (0.20F + daylight * 0.80F) * (1.0F - rain * 0.24F - thunder * 0.18F);
        if (skyShader.get()) {
            luminance *= MathHelper.clamp(skyIntensity.get().floatValue(), 0.35F, 1.65F);
        }
        return MathHelper.clamp(luminance, 0.14F, 1.0F);
    }

    @realclient.event.EventInit
    public void onWorldRender(realclient.event.render.WorldRenderEvent event) {

    }

    @Override
    public void onDisable() {
        if (this.fallingThings != null && this.fallingThings.enable) {
            this.fallingThings.setState(false);
        }
        animatedTime = Double.NaN;
        animatedTimeUpdatedAt = 0L;
        skyPreviewMode = null;
        syncedWorldKey = null;
        adaptiveAtmosphericQuality = 3;
        adaptiveQualityUpdatedAt = 0L;
        adaptiveQualityChangedAt = 0L;
        adaptiveLowFpsSamples = adaptiveHighFpsSamples = 0;
        this.atmosphericFog.clear();
        this.atmosphericEnvironment.reset();
        if (this.atmosphericFogPipeline != null) this.atmosphericFogPipeline.resetHistory();
        if (this.wetWorldPipeline != null) {
            this.wetWorldPipeline.close();
            this.wetWorldPipeline = null;
        }
        if (this.ambienceSnowPipeline != null) {
            this.ambienceSnowPipeline.close();
            this.ambienceSnowPipeline = null;
        }
        if (this.ambienceFrostPipeline != null) {
            this.ambienceFrostPipeline.close();
            this.ambienceFrostPipeline = null;
        }
        this.cubes.clear();
        super.onDisable();
    }

    @EventInit
    public void onAttack(AttackEvent event) {
        if (this.cubesEnabled.get() && mc.gameRenderer != null && mc.gameRenderer.getCamera() != null) {
            this.cubes.onAttack(mc.gameRenderer.getCamera());
        }
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        MatrixStack matrices = event.getMatrixStack();
        Camera camera = mc.gameRenderer.getCamera();

        if (this.cubesEnabled.get()) {
            this.cubes.onRender3D(matrices, camera);
        } else {
            this.cubes.clear();
        }
    }
}
