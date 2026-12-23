package realclient.module.impl.visuals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.google.gson.JsonObject;
import it.unimi.dsi.fastutil.Hash;
import it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntIterator;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenCustomHashMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.render.state.ItemGuiElementRenderState;
import net.minecraft.client.item.ItemModelManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.item.KeyedItemRenderState;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.passive.WaterAnimalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.Items;
import net.minecraft.item.BlockItem;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.scoreboard.ReadableScoreboardScore;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.number.StyledNumberFormat;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Language;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Matrix3x2f;
import org.joml.Vector3f;

import realclient.RealClient;
import realclient.event.EventInit;
import realclient.event.render.EventRender3D;
import realclient.event.render.EventScreenPre;
import realclient.mixin.DrawContextAccessor;
import realclient.mixin.ScissorStackAccessor;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.HueSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.delta.DeltaUseTracker;
import realclient.module.impl.misc.NameProtect;
import realclient.module.impl.visuals.custompet.CustomPetEntity;
import realclient.renderengine.MainFramebufferBridge;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.friends.FriendStorage;
import realclient.utils.other.Mathf;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.text.ColorFormat;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;
import realclient.utils.render.text.RichTextUtil;
import realclient.utils.render.text.TextRenderer;

@IModule(name = "NameTag", description = "Неймтеги и боксы сущностей", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class Nametags extends Module {

    private static final String STYLE_NORMAL = "Обычный";

    private static final int TAG_TEXT_COLOR = ColorUtil.getColor(255, 255, 255, 255);
    private static final int TAG_HEALTH_COLOR = 0xFFFF5555;
    private static final int FRIEND_HP_FULL_COLOR = 0xFF24DA76;
    private static final int FRIEND_HP_MID_COLOR = 0xFFFF8600;
    private static final int FRIEND_HP_LOW_COLOR = 0xFFEF4836;
    private static final int FRIEND_EFFECT_COLOR = 0xFF54FF54;
    private static final int[][] BOX3D_EDGES = {
            {0, 1}, {1, 2}, {2, 3}, {3, 0},
            {4, 5}, {5, 6}, {6, 7}, {7, 4},
            {0, 4}, {1, 5}, {2, 6}, {3, 7}
    };
    private static final int FRIEND_TAG_BG = ColorUtil.getColor(0, 0, 0, 155);
    private static final int DEFAULT_TAG_BG = ColorUtil.getColor(0, 0, 0, 155);
    private static final int MOB_TAG_BG = ColorUtil.getColor(0, 0, 0, 155);
    private static final int ITEM_TAG_BG = ColorUtil.getColor(0, 0, 0, 65);
    private static final int FRIEND_TAG_ACCENT = ColorUtil.getColor(0, 210, 75, 255);
    private static final int ENEMY_TAG_ACCENT = ColorUtil.getColor(255, 48, 48, 255);
    private static final int TAG_SHADOW_COLOR = ColorUtil.getColor(0, 0, 0, 35);
    private static final int CLASSIC_REMEMBERED_FRIEND_BG = ColorUtil.getColor(0, 0, 0, 155);
    private static final int CLASSIC_REMEMBERED_DEFAULT_BG = ColorUtil.getColor(0, 0, 0, 155);

    private static final float FONT_SIZE = 28f;
    private static final float ITEM_FONT_SIZE = 24f;
    private static final float ITEM_TAG_ICON_SIZE = 16f;
    private static final float ITEM_TAG_ICON_GAP = 4f;
    private static final float ITEM_LABEL_PAD_H = 5f;
    private static final float ITEM_LABEL_PAD_V = 2.25f;
    private static final float ITEM_LABEL_STACK_GAP = 2f;
    private static final float STACKED_ITEM_FONT_SIZE = 20f;
    private static final float STACKED_ITEM_ICON_SIZE = 16f;
    private static final float STACKED_ITEM_ICON_GAP = 3f;
    private static final float STACKED_ITEM_PAD_H = 5f;
    private static final float STACKED_ITEM_PAD_V = 2f;
    private static final float STACKED_ITEM_LINE_EXTRA = 2f;
    private static final float COLORED_ITEM_EXTRA_WIDTH = 25f;
    private static final float COLORED_ITEM_FONT_SIZE = 28f;
    private static final float COLORED_ITEM_ICON_SIZE = 24f;
    private static final float PAD_H = 5.5f;
    private static final float PAD_V = 2f;
    private static final float NAME_PAD_V = 1.5f;
    private static final float ROUND = 0f;
    private static final float TAG_SHADOW_OFFSET = 1f;
    private static final float HEAD_OFFSET = 0.5f;
    private static final float ITEM_ROW_GAP = 5f;

    private static final float ARMOR_ICON_SIZE = 20f;

    private static final float ARMOR_ICON_GAP = 2f;
    private static final long REMEMBERED_LIFETIME_MS = 10L * 60L * 1000L;
    private static final int REMEMBERED_MAX = 4;
    private static final float REMEMBERED_ICON_PX = 16f;
    private static final float REMEMBERED_TIMER_FONT = 13f;
    private static final float REMEMBERED_SLOT_PAD = 3f;
    private static final float REMEMBERED_SLOT_GAP = 3f;
    private static final float HAND_PAD_H = 5.5f;
    private static final float HAND_PAD_V = 2f;
    private static final float HAND_GAP = 3f;
    private static final float STACK_GROUP_RADIUS = 48f;
    private static final int STACK_MAX_LINES = 7;
    private static final float PROJECTION_CULL_MARGIN = 256f;
    private static final float RENDER_CULL_MARGIN = 192f;

    private static final float CLASSIC_FONT_SIZE = 24f;
    private static final float CLASSIC_PAD_H = 3.25f;
    private static final float CLASSIC_PAD_V = 1f;
    private static final float CLASSIC_INLINE_ICON_SIZE = 16f;
    private static final float CLASSIC_INLINE_ICON_GAP = 1.5f;
    private static final float CLASSIC_SECTION_GAP = 3f;
    private static final float CLASSIC_HP_BADGE_SIZE = 16f;
    private static final float CLASSIC_HP_FONT_SIZE = 16f;
    private static final float CLASSIC_HP_RIGHT_INSET = 1.25f;
    private static final float CLASSIC_PANEL_ROUNDING = 5.5f;
    private static final float CLASSIC_ITEM_FONT_SIZE = 20f;
    private static final float CLASSIC_ITEM_GAP = 2f;
    private static final float CLASSIC_HAND_NAME_FONT_SIZE = 19f;
    private static final float CLASSIC_HAND_NAME_PAD_V = 1.25f;
    private static final float CLASSIC_HAND_ICON_SIZE = 12f;
    private static final float CLASSIC_HAND_ICON_GAP = 3f;
    private static final float CLASSIC_HEART_WIDTH = 7f;
    private static final float CLASSIC_REF_NAME_FONT_SIZE = 22f;
    private static final float CLASSIC_REF_NAME_PAD_H = 7f;
    private static final float CLASSIC_REF_NAME_PAD_V = 3f;
    private static final float CLASSIC_REF_NAME_MIN_HEIGHT = 24f;
    private static final float CLASSIC_REF_LAYER_GAP = 3f;
    private static final float CLASSIC_REF_EQUIPMENT_SLOT = 18f;
    private static final float CLASSIC_REF_EQUIPMENT_ICON = 16f;
    private static final float CLASSIC_REF_EQUIPMENT_GAP = 1f;
    private static final float CLASSIC_REF_EQUIPMENT_PAD = 3f;
    private static final float CLASSIC_REF_ITEM_FONT_SIZE = 19f;
    private static final float CLASSIC_REF_ITEM_ICON_SIZE = 14f;
    private static final float CLASSIC_REF_ITEM_ICON_GAP = 5f;
    private static final float CLASSIC_REF_ITEM_PAD_H = 7f;
    private static final float CLASSIC_REF_ITEM_PAD_V = 3f;
    private static final float CLASSIC_REF_ITEM_MIN_HEIGHT = 24f;
    private static final int CLASSIC_REF_PANEL_TOP = ColorUtil.getColor(15, 12, 22, 218);
    private static final int CLASSIC_REF_PANEL_BOTTOM = ColorUtil.getColor(7, 6, 12, 210);
    private static final int CLASSIC_REF_EQUIPMENT_DIVIDER =
            ColorUtil.getColor(205, 200, 216, 25);
    private static final int CLASSIC_REF_DISTANCE_COLOR = ColorUtil.getColor(176, 176, 184, 255);
    private static final int CLASSIC_REF_PING_COLOR = ColorUtil.getColor(74, 232, 116, 255);
    private static final int CLASSIC_REF_HEALTH = ColorUtil.getColor(255, 66, 76, 255);
    private static final int CLASSIC_PANEL_SHADOW = ColorUtil.getColor(8, 6, 14, 112);
    private static final int CLASSIC_PANEL_BACK = ColorUtil.getColor(7, 6, 12, 128);
    private static final int CLASSIC_PANEL_FILL_TOP = ColorUtil.getColor(44, 40, 59, 184);
    private static final int CLASSIC_PANEL_FILL_BOTTOM = ColorUtil.getColor(29, 27, 41, 176);
    private static final int CLASSIC_PANEL_OUTLINE = ColorUtil.getColor(188, 176, 218, 42);
    private static final int CLASSIC_HP_INNER = ColorUtil.getColor(72, 67, 87, 232);
    private static final int CLASSIC_HP_TEXT = ColorUtil.getColor(245, 242, 250, 255);
    private static final int CLASSIC_HP_DANGER = ColorUtil.getColor(255, 52, 62, 245);
    private static final int CLASSIC_EMPTY_ARMOR = ColorUtil.getColor(158, 158, 168, 205);
    private static final int ZX_DEFAULT_BG = ColorUtil.getColor(22, 22, 25, 180);
    private static final int ZX_ITEM_BG = ColorUtil.getColor(0, 0, 0, 180);
    private static final int ZX_FRIEND_BG = ColorUtil.getColor(32, 104, 57, 150);
    private static final int ZX_TNT_BG = ColorUtil.getColor(20, 0, 0, 125);
    private static final int ZX_EQUIPMENT_SLOT_BG = ColorUtil.getColor(12, 10, 18, 118);
    private static final float ZX_EQUIPMENT_ICON_SIZE = 6f;
    private static final float ZX_EQUIPMENT_SLOT_SIZE = 8f;
    private static final float ZX_EQUIPMENT_SLOT_GAP = 1f;
    private static final float ZX_EQUIPMENT_HAND_GAP = 3f;
    private static final float ZX_EQUIPMENT_NAME_GAP = 1.5f;
    private static final float ZX_DURABILITY_LINE_WIDTH = 4f;
    private static final float ZX_DURABILITY_LINE_GAP = 0f;
    private static final float ZX_DURABILITY_LINE_HEIGHT = 0.35f;
    private static final float ZX_TAG_VERTICAL_GAP = 5f;
    private static final Identifier ZX_CONTAINER_TEXTURE = Identifier.of("minecraft", "textures/container.png");
    private static final long ZX_FADE_IN_DURATION_MS = 1000L;
    private static final long ZX_FADE_OUT_DURATION_MS = 700L;
    private static final int HP_TEXT_CACHE_MAX_TENTHS = 1000;
    private static final int PREPARED_ITEM_CACHE_MAX = 256;
    private static final String[] HP_TEXT_CACHE = new String[HP_TEXT_CACHE_MAX_TENTHS + 1];
    private static final String[] ARMOR_DURABILITY_CACHE = new String[101];

    static {
        for (int percent = 0; percent <= 100; percent++) {
            ARMOR_DURABILITY_CACHE[percent] = Integer.toString(percent);
        }
    }

    public final ModeSetting style = new ModeSetting("Стиль", STYLE_NORMAL, STYLE_NORMAL, "Классический");
    public final BooleanSetting elementTags = new BooleanSetting("Теги", true).description("Неймтег сущности");
    public final BooleanSetting elementHealth = new BooleanSetting("Здоровье", true).description("Показывает на нейм таге здоровье таргета");
    public final BooleanSetting potionEffectTags = new BooleanSetting("Эффекты зелий", true)
            .description("Показывает отслеженные Use Tracker эффекты под сущностью в стиле NameTag");
    public final BooleanSetting elementArmor = new BooleanSetting("Броня", true).description("Отображает мини иконки брони игрока возле тага");
    public final BooleanSetting friendCrystal = new BooleanSetting("Кристалл друга", false).description("При добавлении в друзья добавляет sims-кристалл над тагом");
    public final BooleanSetting elementMainhand = new BooleanSetting("Правая рука", false).description("Отображает предмет из правой руки игрока в таге");
    public final BooleanSetting elementOffhand = new BooleanSetting("Левая рука", false).description("Отображает предмет из левой руки игрока в таге");
    public final BooleanSetting armorDurability = new BooleanSetting("Индикация брони", true).description("Добавляет отображение прочности брони игрока в таге");
    public final BooleanSetting rememberBonusItems = new BooleanSetting("Запоминать талисманы/Сферы", true)
            .description("Запоминает последнюю сферу или талисман, который находился у игрока в руке");
    public final ModeSetting handTagPos = new ModeSetting("Позиция предметов", "Под тагом", "Под тагом", "Под сущностью");

    public final BooleanSetting targetPlayers = new BooleanSetting("Игроки", true);
    public final BooleanSetting targetMobs = new BooleanSetting("Мобы", true);
    public final BooleanSetting targetAnimals = new BooleanSetting("Животные", true);
    public final BooleanSetting targetItems = new BooleanSetting("Предметы", true);
    public final BooleanSetting targetSelf = new BooleanSetting("Себя", false);
    public final BooleanSetting hideNaked = new BooleanSetting("Скрыть голых", false);
    public final MultiBooleanSetting targets = new MultiBooleanSetting("Отображать",
            targetPlayers, targetMobs, targetAnimals, targetItems, targetSelf, hideNaked)
            .hidden(() -> style.is(STYLE_NORMAL));

    public final BooleanSetting stackItems = new BooleanSetting("Стакать предметы", true).description("Делай так, что если в одном месте лежит много предметов, то они стакаются");
    public final BooleanSetting showEnchants = new BooleanSetting("Зачарования на вещах", true);
    public final BooleanSetting hideOnTab = new BooleanSetting("Прятать пока открыт TAB", false);
    /** Entities further than this are skipped before any text or projection work. */
    public final SliderSetting maxDistance = new SliderSetting("Дальность", 64.0, 16.0, 256.0, 8.0, false);

    public final ModeSetting boxMode = new ModeSetting("Боксы", "Нет", "Нет", "Квадрат", "Углы", "3D");
    public final SliderSetting box2DThickness = new SliderSetting("Толщина 2D линий", 1.0, 0.3, 3.0, 0.05).hidden(() -> !(boxMode.is("Квадрат") || boxMode.is("Углы")));
    public final BooleanSetting box2DFill = new BooleanSetting("Заливка 2D бокса", false).hidden(() -> !(boxMode.is("Квадрат") || boxMode.is("Углы")));
    public final SliderSetting box2DFillStrength = new SliderSetting("Сила заливки 2D", 0.18, 0.02, 0.6, 0.01).hidden(() -> !(boxMode.is("Квадрат") || boxMode.is("Углы")) || !box2DFill.get());
    public final BooleanSetting box2DHealth = new BooleanSetting("Полоска ХП (2D)", true).hidden(() -> !(boxMode.is("Квадрат") || boxMode.is("Углы")));
    public final SliderSetting box2DHealthWidth = new SliderSetting("Ширина полоски ХП", 2.5, 1.0, 6.0, 0.1).hidden(() -> !(boxMode.is("Квадрат") || boxMode.is("Углы")) || !box2DHealth.get());
    public final SliderSetting box2DHealthOffset = new SliderSetting("Отступ полоски ХП", 4.0, 1.0, 14.0, 0.5).hidden(() -> !(boxMode.is("Квадрат") || boxMode.is("Углы")) || !box2DHealth.get());
    public final ModeSetting boxColorMode = new ModeSetting("Режим цвета", "Клиентский", "Клиентский", "Статичный")
            .hidden(() -> boxMode.is("Нет") || boxMode.is("3D"));
    public final HueSetting boxHue = new HueSetting("Цвет боксов", 0)
            .hidden(() -> boxMode.is("3D") || !boxColorMode.is("Статичный"));

    public final BooleanSetting box3DLines = new BooleanSetting("Линии", true)
            .hidden(() -> !boxMode.is("3D"));
    public final BooleanSetting box3DFill = new BooleanSetting("Заливка", true)
            .hidden(() -> !boxMode.is("3D"));
    public final BooleanSetting box3DSyncWithTheme = new BooleanSetting("Синхронизация с темой", true)
            .hidden(() -> !boxMode.is("3D"));
    public final HueSetting box3DColor = new HueSetting("Цвет 3D бокса", 0)
            .hidden(() -> !boxMode.is("3D") || box3DSyncWithTheme.get());
    public final SliderSetting box3DFillAlpha = new SliderSetting("Прозрачность заливки", 25, 10, 100, 5)
            .hidden(() -> !boxMode.is("3D") || !box3DFill.get());
    public final BooleanSetting box3DGlow = new BooleanSetting("Свечение", true)
            .description("Рисует bloom-свечение вдоль рёбер бокса")
            .hidden(() -> !boxMode.is("3D"));
    public final SliderSetting box3DGlowIntensity = new SliderSetting("Интенсивность свечения", 0.5, 0.1, 1.0, 0.05)
            .hidden(() -> !boxMode.is("3D") || !box3DGlow.get());

    public final BooleanSetting classicPing = new BooleanSetting("Пинг", false)
            .description("Показывает пинг игрока в классическом и обычном теге")
            .hidden(() -> !style.is("Классический") && !style.is(STYLE_NORMAL));
    public final ModeSetting nametagFont = new ModeSetting(
            "Шрифт", "По умолчанию", "По умолчанию", "RealClient");
    public final SliderSetting nametagScale = new SliderSetting(
            "Размер неймтега", 0.9, 0.5, 2.0, 0.05);
    public final ModeSetting shadowMode = new ModeSetting(
            "Тень", "Слабая", "Нет", "Слабая", "Нормальная", "Сильная");
    public final BooleanSetting enlargeColoredItems = new BooleanSetting(
            "Увеличивать дорогие предметы", true)
            .description("Увеличивает цветные предметные теги примерно на 25 пикселей");
    public final SliderSetting zxTagSize = new SliderSetting("Размер обычных тегов", 13.0, 10.0, 20.0, 1.0)
            .hidden(() -> !style.is(STYLE_NORMAL));
    public final BooleanSetting zxTargetPlayers = targetPlayers;
    public final BooleanSetting zxTargetItems = targetItems;
    public final BooleanSetting zxTargetTnt = new BooleanSetting("Динамит (TNT)", true);
    public final MultiBooleanSetting zxEntityType = new MultiBooleanSetting("Отображать в обычном",
            zxTargetPlayers, targetMobs, targetAnimals, zxTargetItems,
            targetSelf, hideNaked, zxTargetTnt)
            .hidden(() -> !style.is(STYLE_NORMAL));
    public final BooleanSetting zxArmor = elementArmor;
    public final BooleanSetting zxPrefix = new BooleanSetting("Префикс", true)
            .hidden(() -> !style.is(STYLE_NORMAL));
    public final BooleanSetting zxTntTime = new BooleanSetting("Время", true)
            .hidden(() -> !style.is(STYLE_NORMAL));
    public final MultiBooleanSetting zxPlayerSettings = new MultiBooleanSetting("Настройки игроков обычного стиля",
            zxArmor, zxPrefix)
            .hidden(() -> !style.is(STYLE_NORMAL) || !zxTargetPlayers.get());
    public final MultiBooleanSetting zxTntSettings = new MultiBooleanSetting("Настройки динамита", zxTntTime)
            .hidden(() -> !style.is(STYLE_NORMAL) || !zxTargetTnt.get());

    public Nametags() {
        hideOriginalSettingsInZx(
                elementTags, elementHealth, elementArmor, handTagPos,
                targets,
                nametagScale, shadowMode);
        addSettings(style, elementTags, elementHealth, potionEffectTags, elementArmor, friendCrystal,
                elementMainhand, elementOffhand, armorDurability, rememberBonusItems, handTagPos,
                classicPing, nametagFont, nametagScale, shadowMode);
        addSettings(targets, maxDistance, stackItems, enlargeColoredItems, hideOnTab, showEnchants);
        addSettings(zxTagSize, zxEntityType, zxPlayerSettings, zxTntSettings);
        addSettings(boxMode, box2DThickness, box2DFill, box2DFillStrength, box2DHealth, box2DHealthWidth, box2DHealthOffset,
                boxColorMode, boxHue,
                box3DLines, box3DFill, box3DSyncWithTheme, box3DColor, box3DFillAlpha,
                box3DGlow, box3DGlowIntensity);
    }

    private void hideOriginalSettingsInZx(Setting<?>... settings) {
        for (Setting<?> setting : settings) {
            java.util.function.Supplier<Boolean> original = setting.hidden;
            setting.hidden = () -> style.is(STYLE_NORMAL) || original.get();
        }
    }

    @Override
    public void load(JsonObject object) {
        migrateRenamedStyleSettings(object);
        super.load(object);
        if (object == null || !object.has("Settings") || !object.get("Settings").isJsonObject()) return;
        JsonObject settings = object.getAsJsonObject("Settings");

        if (!settings.has("Размер неймтега") && settings.has("Размер Nametag")) {
            nametagScale.setValue(settings.get("Размер Nametag").getAsDouble());
        }
        if (!settings.has("Размер обычных тегов") && settings.has("Tag Size")) {
            zxTagSize.setValue(settings.get("Tag Size").getAsDouble());
        }
        if (style.is(STYLE_NORMAL)) {
            migrateLegacyZxGroup(settings, "Entity Type", "Отображать в обычном",
                    Map.of("Player", zxTargetPlayers, "Item", zxTargetItems, "TNT", zxTargetTnt));
        }
        migrateLegacyFlatBox(settings);
        migrateLegacyZxGroup(settings, "Player Settings", "Настройки игроков обычного стиля",
                Map.of("Armor", zxArmor, "Prefix", zxPrefix));
        migrateLegacyZxGroup(settings, "TNT Settings", "Настройки динамита",
                Map.of("Time", zxTntTime));
        migrateLegacyZxGroup(settings, "Настройки TNT", "Настройки динамита",
                Map.of("Время", zxTntTime));
    }

    private void migrateLegacyFlatBox(JsonObject settings) {
        boolean enabled = false;
        if (settings.has("Player Settings") && settings.get("Player Settings").isJsonObject()) {
            JsonObject legacy = settings.getAsJsonObject("Player Settings");
            enabled = legacy.has("Flat Box") && legacy.get("Flat Box").getAsBoolean();
        }
        if (!enabled && settings.has("Настройки игроков ZX")
                && settings.get("Настройки игроков ZX").isJsonObject()) {
            JsonObject translated = settings.getAsJsonObject("Настройки игроков ZX");
            enabled = translated.has("Плоский бокс ZX")
                    && translated.get("Плоский бокс ZX").getAsBoolean();
        }
        if (enabled && boxMode.is("Нет")) {
            boxMode.currentMode = "Углы";
            boxMode.index = boxMode.modes.indexOf("Углы");
        }
    }

    private static void migrateLegacyZxGroup(JsonObject settings, String legacyName,
                                             String translatedName,
                                             Map<String, BooleanSetting> values) {
        if (settings.has(translatedName) || !settings.has(legacyName)
                || !settings.get(legacyName).isJsonObject()) return;
        JsonObject legacy = settings.getAsJsonObject(legacyName);
        for (Map.Entry<String, BooleanSetting> entry : values.entrySet()) {
            if (legacy.has(entry.getKey())) {
                entry.getValue().set(legacy.get(entry.getKey()).getAsBoolean());
            }
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        if (boxAllocator != null) { boxAllocator.close(); boxAllocator = null; }
        boxImmediate = null;
        friendCrystalRenderer.close();
        rememberedItems.clear();
        cachedTags.clear();
        itemTags.clear();
        frameEntities.clear();
        cachedTagPool.clear();
        cachedTagPoolCursor = 0;
        entityTextCache.clear();
        itemTextCache.clear();
        textCacheGeneration = 0;
        textCacheLanguage = Language.getInstance();
        cacheWorld = null;
        stackSpatialBuckets.clear();
        stackGroupsByRoot.clear();
        stackGroupsInOrder.clear();
        stackIndexListPool.clear();
        stackIndexListPoolCursor = 0;
        stackedItemLineStacks.clear();
        preparedItems.clear();
        preparedItemsByIdentity.clear();
        preparedItemGeneration = 0;
        preparedItemIdentityTick = Long.MIN_VALUE;
        zxFadeStates.clear();
        zxFadeGeneration = 0;
    }

    public boolean hidesVanillaLabel(Entity entity) {
        if (!this.enable) return false;
        if (entity instanceof ArmorStandEntity) return false;
        if (style.is(STYLE_NORMAL)) {
            if (entity instanceof PlayerEntity) {
                if (entity == mc.player) return targetSelf.get();
                return zxTargetPlayers.get() && (!hideNaked.get() || !isNaked((PlayerEntity) entity));
            }
            if (entity instanceof TntEntity) return zxTargetTnt.get();
            if (entity instanceof AnimalEntity || entity instanceof WaterAnimalEntity) {
                return targetAnimals.get();
            }
            return entity instanceof MobEntity && targetMobs.get();
        }
        if (!elementTags.get()) return false;
        if (hideNaked.get() && entity instanceof PlayerEntity pl && isNaked(pl)) return false;
        return matchesTarget(entity);
    }

    public boolean hidesVanillaRenderState(EntityType<?> entityType) {
        if (!this.enable || !style.is(STYLE_NORMAL)) return false;
        if (entityType == EntityType.PLAYER) return zxTargetPlayers.get() && !hideNaked.get();
        return entityType == EntityType.TNT && zxTargetTnt.get();
    }

    private enum TagType { PLAYER, MOB, ITEM, TNT }

    private static final class CachedTag {
        int entityId;
        TagType type;
        float screenX, screenY, footY;
        boolean onScreen;
        String nameText;
        String plainName;
        String strippedNameText;
        String renderText;
        String strippedRenderText;
        String hpText;
        boolean showHp;
        boolean isFriend;
        boolean coloredName;
        float health;
        float maxHealth;
        float distanceMeters;
        int pingMs;
        boolean zxBot;
        float zxAlpha = 1f;
        float zxTntSeconds;
        final List<ItemStack> zxContainerItems = new ArrayList<>(27);
        final List<ItemStack> armor = new ArrayList<>(4);
        final List<DeltaUseTracker.TrackedPotionEffect> potionEffects = new ArrayList<>();
        final ItemStack[] armorSlots = {
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY
        };
        ItemStack mainHand;
        ItemStack offHand;
        String mainHandName;
        String mainHandStrippedName;
        String offHandName;
        String offHandStrippedName;
        ItemStack itemStack;
        int itemCount;
        float boxMinX, boxMinY, boxMaxX, boxMaxY;
        boolean hasBox;
        UUID uuid;
        List<RememberedItem> remembered;

        void reset(int entityId, TagType type, float screenX, float screenY, float footY, boolean onScreen,
                   String nameText, String hpText, boolean showHp, boolean isFriend, float health, float maxHealth,
                   ItemStack mainHand, ItemStack offHand, ItemStack itemStack, int itemCount) {
            this.entityId = entityId;
            this.type = type;
            this.screenX = screenX;
            this.screenY = screenY;
            this.footY = footY;
            this.onScreen = onScreen;
            this.nameText = nameText;
            this.plainName = null;
            this.strippedNameText = null;
            this.renderText = null;
            this.strippedRenderText = null;
            this.hpText = hpText;
            this.showHp = showHp;
            this.isFriend = isFriend;
            this.coloredName = false;
            this.health = health;
            this.maxHealth = maxHealth;
            this.distanceMeters = 0f;
            this.pingMs = -1;
            this.zxBot = false;
            this.zxAlpha = 1f;
            this.zxTntSeconds = 0f;
            this.zxContainerItems.clear();
            this.armor.clear();
            this.potionEffects.clear();
            Arrays.fill(this.armorSlots, ItemStack.EMPTY);
            this.mainHand = mainHand;
            this.offHand = offHand;
            this.mainHandName = null;
            this.mainHandStrippedName = null;
            this.offHandName = null;
            this.offHandStrippedName = null;
            this.itemStack = itemStack;
            this.itemCount = itemCount;
            this.boxMinX = this.boxMinY = this.boxMaxX = this.boxMaxY = 0f;
            this.hasBox = false;
            this.uuid = null;
            this.remembered = null;
        }

        void clearReferences() {
            nameText = null;
            plainName = null;
            strippedNameText = null;
            renderText = null;
            strippedRenderText = null;
            hpText = null;
            zxContainerItems.clear();
            armor.clear();
            potionEffects.clear();
            Arrays.fill(armorSlots, ItemStack.EMPTY);
            mainHand = null;
            offHand = null;
            mainHandName = null;
            mainHandStrippedName = null;
            offHandName = null;
            offHandStrippedName = null;
            itemStack = null;
            uuid = null;
            remembered = null;
        }

        void copyFrom(CachedTag source) {
            reset(source.entityId, source.type, source.screenX, source.screenY, source.footY,
                    source.onScreen, source.nameText, source.hpText, source.showHp,
                    source.isFriend, source.health, source.maxHealth,
                    source.mainHand, source.offHand, source.itemStack, source.itemCount);
            this.plainName = source.plainName;
            this.strippedNameText = source.strippedNameText;
            this.renderText = source.renderText;
            this.strippedRenderText = source.strippedRenderText;
            this.coloredName = source.coloredName;
            this.distanceMeters = source.distanceMeters;
            this.pingMs = source.pingMs;
            this.zxBot = source.zxBot;
            this.zxAlpha = source.zxAlpha;
            this.zxTntSeconds = source.zxTntSeconds;
            this.zxContainerItems.addAll(source.zxContainerItems);
            this.armor.addAll(source.armor);
            this.potionEffects.addAll(source.potionEffects);
            System.arraycopy(source.armorSlots, 0, this.armorSlots, 0, this.armorSlots.length);
            this.mainHandName = source.mainHandName;
            this.mainHandStrippedName = source.mainHandStrippedName;
            this.offHandName = source.offHandName;
            this.offHandStrippedName = source.offHandStrippedName;
            this.boxMinX = source.boxMinX;
            this.boxMinY = source.boxMinY;
            this.boxMaxX = source.boxMaxX;
            this.boxMaxY = source.boxMaxY;
            this.hasBox = source.hasBox;
            this.uuid = source.uuid;
            this.remembered = source.remembered;
        }
    }

    private static final class ZxFadeState {
        final CachedTag snapshot = new CachedTag();
        long firstSeen;
        long removalStarted;
        float alphaAtRemoval;
        int seenGeneration;
        TagType type;
        double worldMinX;
        double worldMinY;
        double worldMinZ;
        double worldMaxX;
        double worldMaxY;
        double worldMaxZ;
    }

    private static void migrateRenamedStyleSettings(JsonObject object) {
        if (object == null || !object.has("Settings") || !object.get("Settings").isJsonObject()) return;
        JsonObject settings = object.getAsJsonObject("Settings");
        migrateSettingKey(settings, "Размер тегов ZX", "Размер обычных тегов");
        migrateSettingKey(settings, "Отображать в ZX", "Отображать в обычном");
        migrateSettingKey(settings, "Настройки игроков ZX", "Настройки игроков обычного стиля");

        if (!settings.has("Стиль")) return;
        if (settings.get("Стиль").isJsonObject()) {
            JsonObject savedMode = settings.getAsJsonObject("Стиль");
            if (savedMode.has("value")) {
                String value = savedMode.get("value").getAsString();
                if (value.equalsIgnoreCase("ZX") || value.equalsIgnoreCase("Основной")) {
                    savedMode.addProperty("value", STYLE_NORMAL);
                }
            }
        } else {
            String value = settings.get("Стиль").getAsString();
            if (value.equalsIgnoreCase("ZX") || value.equalsIgnoreCase("Основной")) {
                settings.addProperty("Стиль", STYLE_NORMAL);
            }
        }
    }

    private static void migrateSettingKey(JsonObject settings, String oldKey, String newKey) {
        if (!settings.has(newKey) && settings.has(oldKey)) {
            settings.add(newKey, settings.get(oldKey).deepCopy());
        }
    }

    private static final class StackedItemAggregate {
        ItemStack stack;
        String nameText;
        int count;
        boolean colored;
        String cachedLineName;
        int cachedLineCount = Integer.MIN_VALUE;
        String lineText;
        String strippedLineText;

        void reset(ItemStack stack, String nameText, int count, boolean colored) {
            this.stack = stack;
            this.nameText = nameText;
            this.count = count;
            this.colored = colored;
        }

        void updateLine() {
            if (lineText != null && count == cachedLineCount && nameText.equals(cachedLineName)) return;
            cachedLineName = nameText;
            cachedLineCount = count;
            lineText = nameText + ColorFormat.color(155, 155, 155, 255) + " " + count + "x";
            strippedLineText = ColorFormat.strip(lineText);
        }
    }

    private static final class ZxRenderLayer {
        CachedTag tag;
        IntArrayList stackGroup;
        float distance;
        int stableId;

        ZxRenderLayer reset(CachedTag tag) {
            this.tag = tag;
            this.stackGroup = null;
            this.distance = tag.distanceMeters;
            this.stableId = tag.entityId;
            return this;
        }

        ZxRenderLayer reset(IntArrayList stackGroup, float distance, int stableId) {
            this.tag = null;
            this.stackGroup = stackGroup;
            this.distance = distance;
            this.stableId = stableId;
            return this;
        }
    }

    private record ZxDepthRect(float x, float y, float width, float height) {
        ZxDepthRect intersection(ZxDepthRect other) {
            float left = Math.max(x, other.x);
            float top = Math.max(y, other.y);
            float right = Math.min(x + width, other.x + other.width);
            float bottom = Math.min(y + height, other.y + other.height);
            return right > left && bottom > top
                    ? new ZxDepthRect(left, top, right - left, bottom - top) : null;
        }
    }

    private record ZxDeferredRect(int layerIndex, ZxDepthRect rect) { }

    private final List<CachedTag> cachedTags = new ArrayList<>();
    private final List<CachedTag> cachedTagPool = new ArrayList<>();
    private final Map<UUID, ZxFadeState> zxFadeStates = new HashMap<>();
    private final Int2ObjectOpenHashMap<Int2FloatOpenHashMap> zxGlyphWidths = new Int2ObjectOpenHashMap<>();
    private final float[] zxProjectedBounds = new float[4];
    private int zxFadeGeneration;
    private boolean zxStyleActiveLastFrame;
    private String zxServerKind = "Vanilla";
    private final float[] box3DCorners = new float[8 * 3];
    private int cachedTagPoolCursor;
    private final List<Entity> frameEntities = new ArrayList<>();
    private final List<CachedTag> itemTags = new ArrayList<>();
    private final List<CachedTag> zxSortedTags = new ArrayList<>();
    private final List<ZxRenderLayer> zxRenderLayers = new ArrayList<>();
    private final List<ZxRenderLayer> zxRenderLayerPool = new ArrayList<>();
    private int zxRenderLayerPoolCursor;
    private final List<ZxDeferredRect> zxDeferredRects = new ArrayList<>();
    private final List<ZxDepthRect> zxDepthRegions = new ArrayList<>();
    private final List<ZxDepthRect> zxDepthScratch = new ArrayList<>();
    private final List<List<ZxDepthRect>> zxLayerOcclusionBounds = new ArrayList<>();
    private int zxActiveLayerIndex = -1;
    private boolean zxDepthFixupsPending;
    private final List<String> stackedItemLines = new ArrayList<>();
    private final List<String> stackedItemStrippedLines = new ArrayList<>();
    private final List<ItemStack> stackedItemLineStacks = new ArrayList<>();
    private final boolean[] stackedItemLineColored = new boolean[STACK_MAX_LINES];
    private final float[] stackedItemLineHeights = new float[STACK_MAX_LINES];
    private final float[] stackedItemLineWidths = new float[STACK_MAX_LINES];
    private final float[] stackedItemLineTextHeights = new float[STACK_MAX_LINES];
    private final float[] stackedItemLineFontSizes = new float[STACK_MAX_LINES];
    private final float[] stackedItemLineIconSizes = new float[STACK_MAX_LINES];
    private final List<StackedItemAggregate> stackedItemAggregates = new ArrayList<>();
    private final List<StackedItemAggregate> stackedItemAggregatePool = new ArrayList<>();
    private final Object2ObjectOpenCustomHashMap<ItemStack, StackedItemAggregate> stackedItemAggregateIndex =
            new Object2ObjectOpenCustomHashMap<>(new Hash.Strategy<>() {
                @Override
                public int hashCode(ItemStack stack) {
                    return stack == null ? 0 : ItemStack.hashCode(stack);
                }

                @Override
                public boolean equals(ItemStack first, ItemStack second) {
                    return first == second || (first != null && second != null
                            && ItemStack.areItemsAndComponentsEqual(first, second));
                }
            });
    private final Long2ObjectOpenHashMap<IntArrayList> stackSpatialBuckets = new Long2ObjectOpenHashMap<>();
    private final Int2ObjectOpenHashMap<IntArrayList> stackGroupsByRoot = new Int2ObjectOpenHashMap<>();
    private final List<IntArrayList> stackGroupsInOrder = new ArrayList<>();
    private final List<IntArrayList> stackIndexListPool = new ArrayList<>();
    private int stackIndexListPoolCursor;
    private int[] stackParents = new int[0];
    private byte[] stackRanks = new byte[0];
    private final Vector3f projectedPosition = new Vector3f();
    private final Int2ObjectOpenHashMap<EntityTextCache> entityTextCache = new Int2ObjectOpenHashMap<>();
    private final Int2ObjectOpenHashMap<ItemTextCache> itemTextCache = new Int2ObjectOpenHashMap<>();
    private int textCacheGeneration;
    private Language textCacheLanguage = Language.getInstance();
    private final Object2ObjectOpenCustomHashMap<ItemStack, PreparedItem> preparedItems =
            new Object2ObjectOpenCustomHashMap<>(new Hash.Strategy<>() {
                @Override
                public int hashCode(ItemStack stack) {
                    return stack == null ? 0 : 31 * ItemStack.hashCode(stack) + stack.getCount();
                }

                @Override
                public boolean equals(ItemStack first, ItemStack second) {
                    return first == second || (first != null && second != null
                            && first.getCount() == second.getCount()
                            && ItemStack.areItemsAndComponentsEqual(first, second));
                }
            });
    private final IdentityHashMap<ItemStack, PreparedItem> preparedItemsByIdentity = new IdentityHashMap<>();
    private int preparedItemGeneration;
    private long preparedItemIdentityTick = Long.MIN_VALUE;
    private boolean lightweightShadowsThisFrame;
    private float boxTracePhase;
    private int boxTraceThemeStart;
    private int boxTraceThemeEnd;
    private BufferAllocator boxAllocator = null;
    private VertexConsumerProvider.Immediate boxImmediate;
    private net.minecraft.client.world.ClientWorld cacheWorld;
    private final NametagFriendCrystalRenderer friendCrystalRenderer = new NametagFriendCrystalRenderer();
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private final Map<UUID, List<RememberedItem>> rememberedItems = new HashMap<>();
    private static final class RememberedItem {
        final String key;
        ItemStack stack;
        long lastSeen;

        RememberedItem(String key, ItemStack stack, long lastSeen) {
            this.key = key;
            this.stack = stack;
            this.lastSeen = lastSeen;
        }
    }

    private static final class EntityTextCache {
        Entity entity;
        Text baseNameSnapshot;
        Text displayNameSnapshot;
        Text zxDisplayNameSnapshot;
        String plainName;
        String colorName;
        String zxColorName;
        String strippedName;
        String fullText;
        String strippedFullText;
        String fullNameKey;
        String fullHpKey;
        boolean fullShowHp;
        boolean fullFriend;
        int fullHealthColor;
        int lastSeenGeneration;
        long identityTick = Long.MIN_VALUE;
        boolean identityNameProtect;
        long zxIdentityTick = Long.MIN_VALUE;
        boolean zxIdentityNameProtect;
        long healthTick = Long.MIN_VALUE;
        float healthSource = Float.NaN;
        float resolvedHealth;
        final StackTextCache mainHandText = new StackTextCache();
        final StackTextCache offHandText = new StackTextCache();

        void resetFor(Entity entity) {
            this.entity = entity;
            this.baseNameSnapshot = null;
            this.displayNameSnapshot = null;
            this.zxDisplayNameSnapshot = null;
            this.plainName = null;
            this.colorName = null;
            this.zxColorName = null;
            this.strippedName = null;
            this.fullText = null;
            this.strippedFullText = null;
            this.fullNameKey = null;
            this.fullHpKey = null;
            this.healthTick = Long.MIN_VALUE;
            this.healthSource = Float.NaN;
            this.resolvedHealth = 0f;
            this.identityTick = Long.MIN_VALUE;
            this.identityNameProtect = false;
            this.zxIdentityTick = Long.MIN_VALUE;
            this.zxIdentityNameProtect = false;
            this.mainHandText.clear();
            this.offHandText.clear();
        }
    }

    private static final class StackTextCache {
        ItemStack snapshot = ItemStack.EMPTY;
        String nameText;
        String strippedNameText;

        void update(ItemStack stack) {
            if (nameText != null && ItemStack.areItemsAndComponentsEqual(snapshot, stack)) return;
            snapshot = stack.copy();
            nameText = RichTextUtil.itemName(stack, 255);
            strippedNameText = ColorFormat.strip(nameText);
        }

        void clear() {
            snapshot = ItemStack.EMPTY;
            nameText = null;
            strippedNameText = null;
        }
    }

    private static final class ItemTextCache {
        ItemEntity entity;
        ItemStack stackSnapshot = ItemStack.EMPTY;
        String nameText;
        String strippedNameText;
        String lineText;
        String strippedLineText;
        int lineCount = Integer.MIN_VALUE;
        boolean coloredName;
        final List<ItemStack> containerItems = new ArrayList<>(27);
        int lastSeenGeneration;

        void resetFor(ItemEntity entity) {
            this.entity = entity;
            this.stackSnapshot = ItemStack.EMPTY;
            this.nameText = null;
            this.strippedNameText = null;
            this.lineText = null;
            this.strippedLineText = null;
            this.lineCount = Integer.MIN_VALUE;
            this.coloredName = false;
            this.containerItems.clear();
        }

        void updateLine(int count) {
            if (lineText != null && lineCount == count) return;
            lineCount = count;
            lineText = nameText + ColorFormat.color(155, 155, 155, 255) + " " + count + "x";
            strippedLineText = ColorFormat.strip(lineText);
        }
    }

    private static final class PreparedItem {
        KeyedItemRenderState state;
        ItemStack source;
        String debugName;
        boolean animated;
        int preparedGeneration = Integer.MIN_VALUE;
        int lastUsedGeneration;
    }

    private CachedTag obtainCachedTag() {
        if (cachedTagPoolCursor == cachedTagPool.size()) {
            cachedTagPool.add(new CachedTag());
        }
        return cachedTagPool.get(cachedTagPoolCursor++);
    }

    private ZxRenderLayer obtainZxRenderLayer() {
        if (zxRenderLayerPoolCursor == zxRenderLayerPool.size()) {
            zxRenderLayerPool.add(new ZxRenderLayer());
        }
        return zxRenderLayerPool.get(zxRenderLayerPoolCursor++);
    }

    private void clearUnusedCachedTags(int previousCount) {
        for (int i = cachedTagPoolCursor; i < previousCount; i++) {
            cachedTagPool.get(i).clearReferences();
        }
    }

    private boolean isTabOpen() {
        return hideOnTab.get() && mc.options != null && mc.options.playerListKey != null && mc.options.playerListKey.isPressed();
    }

    private boolean handsUnderEntity() {
        return handTagPos.index == 1;
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        cachedTags.clear();
        frameEntities.clear();
        int previousCachedTagCount = cachedTagPoolCursor;
        cachedTagPoolCursor = 0;
        if (cacheWorld != mc.world) {
            cacheWorld = mc.world;
            entityTextCache.clear();
            itemTextCache.clear();
            preparedItems.clear();
            preparedItemsByIdentity.clear();
            preparedItemIdentityTick = Long.MIN_VALUE;
            rememberedItems.clear();
            zxFadeStates.clear();
            zxFadeGeneration = 0;
            zxStyleActiveLastFrame = false;
            textCacheGeneration = 0;
        }
        if (!this.enable || mc.world == null || mc.player == null) {
            clearUnusedCachedTags(previousCachedTagCount);
            return;
        }
        if (++textCacheGeneration <= 0) {
            entityTextCache.clear();
            itemTextCache.clear();
            textCacheGeneration = 1;
        } else if ((textCacheGeneration & 255) == 0) {
            IntIterator ids = entityTextCache.keySet().iterator();
            while (ids.hasNext()) {
                EntityTextCache entry = entityTextCache.get(ids.nextInt());
                if (entry == null || entry.lastSeenGeneration < textCacheGeneration - 2) ids.remove();
            }
            IntIterator itemIds = itemTextCache.keySet().iterator();
            while (itemIds.hasNext()) {
                ItemTextCache entry = itemTextCache.get(itemIds.nextInt());
                if (entry == null || entry.lastSeenGeneration < textCacheGeneration - 2) itemIds.remove();
            }
        }
        Language currentLanguage = Language.getInstance();
        if (textCacheLanguage != currentLanguage) {
            entityTextCache.clear();
            itemTextCache.clear();
            textCacheLanguage = currentLanguage;
        }

        if (style.is(STYLE_NORMAL)) {
            if (!zxStyleActiveLastFrame) {
                zxFadeStates.clear();
                zxFadeGeneration = 0;
                zxStyleActiveLastFrame = true;
            }
            if (isTabOpen()) {
                clearUnusedCachedTags(previousCachedTagCount);
                return;
            }
            collectNormalWorldEffects();
            collectZxFrame(event);
            if (boxMode.is("3D") && !frameEntities.isEmpty()) {
                render3DBoxes(event, event.getTickDelta(), frameEntities);
            }
            if (friendCrystal.get() && !frameEntities.isEmpty()) {
                friendCrystalRenderer.render(event, frameEntities);
            }
            clearUnusedCachedTags(previousCachedTagCount);
            frameEntities.clear();
            return;
        }
        if (zxStyleActiveLastFrame) {
            zxFadeStates.clear();
            zxFadeGeneration = 0;
            zxStyleActiveLastFrame = false;
        }

        if (isTabOpen()) {
            clearUnusedCachedTags(previousCachedTagCount);
            return;
        }

        float tickDelta = event.getTickDelta();
        float scale = (float) Mathf.getScaleFactor();
        boolean render3DBox = boxMode.is("3D");
        boolean needsProjectedBox = boxMode.index == 1 || boxMode.index == 2;
        boolean showEntityTags = elementTags.get();
        boolean showHealth = elementHealth.get();
        boolean showArmor = elementArmor.get();
        boolean showMainHand = elementMainhand.get();
        boolean showOffHand = elementOffhand.get();
        boolean showPotionEffects = showEntityTags && potionEffectTags.get();
        boolean needsFootPosition = showPotionEffects
                || handsUnderEntity() && (showMainHand || showOffHand);
        boolean rememberBonus = rememberBonusItems.get();
        boolean hideNakedPlayers = hideNaked.get();
        boolean targetPlayersThisFrame = targetPlayers.get();
        boolean targetMobsThisFrame = targetMobs.get();
        boolean targetAnimalsThisFrame = targetAnimals.get();
        boolean targetItemsThisFrame = targetItems.get();
        boolean targetSelfThisFrame = targetSelf.get();
        boolean classicStyle = style.index == 1;
        boolean needsBoxHealth = needsProjectedBox && box2DHealth.get();
        boolean needsHealthData = (showEntityTags && showHealth) || needsBoxHealth;
        boolean needsLiving2D = showEntityTags || showArmor || showMainHand
                || showOffHand || needsProjectedBox;
        long worldTick = mc.world.getTime();
        boolean nameProtectionEnabled = NameProtect.isEnabled();

        long now = System.currentTimeMillis();
        if (rememberBonus) {
            cleanupRememberedItems(now);
        } else if (!rememberedItems.isEmpty()) {
            rememberedItems.clear();
        }

        boolean renderFriendCrystal = showEntityTags && friendCrystal.get();
        boolean collectWorldEffects = render3DBox || renderFriendCrystal;
        int framebufferWidth = mc.getWindow().getFramebufferWidth();
        int framebufferHeight = mc.getWindow().getFramebufferHeight();

        double maxDistanceSq = maxDistance.get() * maxDistance.get();
        for (Entity entity : realclient.renderengine.FrameEntityIndex.entities(mc.world)) {
            if (entity instanceof ArmorStandEntity) continue;
            if (entity != mc.player && entity.squaredDistanceTo(mc.player) > maxDistanceSq) continue;
            if (entity == mc.player && mc.options.getPerspective().isFirstPerson()) continue;
            if (entity == mc.player && !targetSelfThisFrame) continue;
            if (!matchesFrameTarget(entity, targetPlayersThisFrame, targetMobsThisFrame,
                    targetAnimalsThisFrame, targetItemsThisFrame, targetSelfThisFrame)) continue;
            if (collectWorldEffects && entity instanceof LivingEntity) frameEntities.add(entity);
            if (entity instanceof ItemEntity && !showEntityTags) continue;
            if (!(entity instanceof ItemEntity) && !needsLiving2D) continue;

            double lerpedX = MathHelper.lerp(tickDelta, entity.lastRenderX, entity.getX());
            double lerpedY = MathHelper.lerp(tickDelta, entity.lastRenderY, entity.getY());
            double lerpedZ = MathHelper.lerp(tickDelta, entity.lastRenderZ, entity.getZ());

            if (entity instanceof ItemEntity itemEntity) {
                Vector3f sp = Mathf.worldSpaceToScreenSpace(
                        lerpedX, lerpedY + 0.5 + HEAD_OFFSET, lerpedZ, projectedPosition);
                if (sp.z <= 0 || sp.z >= 1) continue;
                float itemScreenX = sp.x * scale;
                float itemScreenY = sp.y * scale;
                if (!isNearViewport(itemScreenX, itemScreenY, framebufferWidth, framebufferHeight)) continue;
                ItemStack stack = itemEntity.getStack();
                ItemTextCache itemCache = getItemTextCache(itemEntity, stack);
                itemCache.updateLine(stack.getCount());
                CachedTag tag = obtainCachedTag();
                tag.reset(itemEntity.getId(), TagType.ITEM,
                        itemScreenX, itemScreenY, itemScreenY, true,
                        itemCache.nameText, "", false, false, 0, 0,
                        ItemStack.EMPTY, ItemStack.EMPTY, stack, stack.getCount());
                tag.strippedNameText = itemCache.strippedNameText;
                tag.renderText = itemCache.lineText;
                tag.strippedRenderText = itemCache.strippedLineText;
                tag.coloredName = itemCache.coloredName;
                cachedTags.add(tag);
                continue;
            }

            LivingEntity living = (LivingEntity) entity;
            boolean isPlayer = living instanceof PlayerEntity;
            if (hideNakedPlayers && isPlayer && isNaked((PlayerEntity) living)) continue;

            float heightOffset = living.getHeight() + HEAD_OFFSET;
            if (living.isSneaking()) heightOffset -= 0.25f;
            Vector3f sp = Mathf.worldSpaceToScreenSpace(
                    lerpedX, lerpedY + heightOffset, lerpedZ, projectedPosition);
            if (sp.z <= 0 || sp.z >= 1) continue;
            float screenX = sp.x * scale;
            float screenY = sp.y * scale;
            float footY = screenY;
            if (isPlayer && needsFootPosition) {
                Vector3f spFoot = Mathf.worldSpaceToScreenSpace(
                        lerpedX, lerpedY - 0.1, lerpedZ, projectedPosition);
                footY = spFoot.y * scale;
            }

            float bMinX = 0, bMinY = 0, bMaxX = 0, bMaxY = 0;
            boolean hasBox = false;
            if (needsProjectedBox) {
                Box box = living.getBoundingBox();
                double boxOffsetX = lerpedX - living.getX();
                double boxOffsetY = lerpedY - living.getY();
                double boxOffsetZ = lerpedZ - living.getZ();
                double boxMinX = box.minX + boxOffsetX;
                double boxMinY = box.minY + boxOffsetY;
                double boxMinZ = box.minZ + boxOffsetZ;
                double boxMaxX = box.maxX + boxOffsetX;
                double boxMaxY = box.maxY + boxOffsetY;
                double boxMaxZ = box.maxZ + boxOffsetZ;
                bMinX = Float.MAX_VALUE; bMinY = Float.MAX_VALUE; bMaxX = -Float.MAX_VALUE; bMaxY = -Float.MAX_VALUE;
                for (int corner = 0; corner < 8; corner++) {
                    double cornerX = (corner & 1) == 0 ? boxMinX : boxMaxX;
                    double cornerY = (corner & 4) == 0 ? boxMinY : boxMaxY;
                    double cornerZ = (corner & 2) == 0 ? boxMinZ : boxMaxZ;
                    Vector3f csp = Mathf.worldSpaceToScreenSpace(
                            cornerX, cornerY, cornerZ, projectedPosition);
                    if (csp.z > 0 && csp.z < 1 && Float.isFinite((float) csp.x) && Float.isFinite((float) csp.y)) {
                        float cx = csp.x * scale, cy = csp.y * scale;
                        if (cx < bMinX) bMinX = cx;
                        if (cy < bMinY) bMinY = cy;
                        if (cx > bMaxX) bMaxX = cx;
                        if (cy > bMaxY) bMaxY = cy;
                    }
                }
                hasBox = bMinX != Float.MAX_VALUE;
            }

            if (!hasBox
                    && !isNearViewport(screenX, screenY, framebufferWidth, framebufferHeight)
                    && !isNearViewport(screenX, footY, framebufferWidth, framebufferHeight)) {
                continue;
            }

            boolean needsIdentity = showEntityTags || (needsProjectedBox && isPlayer);
            boolean needsEntityCache = needsIdentity || needsHealthData || showMainHand || showOffHand;
            EntityTextCache textCache = needsEntityCache ? getEntityTextCache(living) : null;
            String plainName = "";
            String colorName = "";
            if (needsIdentity) {
                boolean nameProtection = isPlayer && nameProtectionEnabled;
                if (textCache.identityTick != worldTick
                        || textCache.identityNameProtect != nameProtection
                        || textCache.plainName == null || (showEntityTags && textCache.colorName == null)) {
                    plainName = resolvePlainName(living, textCache);
                    colorName = showEntityTags
                            ? resolveColorName(living, isPlayer, plainName, textCache) : plainName;
                    textCache.identityTick = worldTick;
                    textCache.identityNameProtect = nameProtection;
                } else {
                    plainName = textCache.plainName;
                    colorName = showEntityTags ? textCache.colorName : plainName;
                }
            }

            float hp = 0.0f;
            float maxHp = 0.0f;
            if (needsHealthData) {
                float absorption = living.getAbsorptionAmount();
                float localHp = living.getHealth() + absorption;
                hp = resolveNametagHealth(living, textCache, localHp);
                maxHp = living.getMaxHealth() + absorption;
            }
            boolean isFriend = isPlayer && needsIdentity
                    && (living == mc.player || FriendStorage.isFriend(plainName));
            boolean showHp = showEntityTags && showHealth;
            String hpText = showHp ? formatHp(hp) : "";
            if (showEntityTags) {
                updateFullText(textCache, colorName, hpText, showHp, isFriend, hp, maxHp);
            }

            ItemStack mainHand = ItemStack.EMPTY, offHand = ItemStack.EMPTY;
            if (isPlayer) {
                PlayerEntity player = (PlayerEntity) living;
                if (showMainHand) {
                    mainHand = player.getMainHandStack();
                    if (!mainHand.isEmpty()) textCache.mainHandText.update(mainHand);
                }
                if (showOffHand) {
                    offHand = player.getOffHandStack();
                    if (!offHand.isEmpty()) textCache.offHandText.update(offHand);
                }
            }

            CachedTag tag = obtainCachedTag();
            tag.reset(living.getId(), isPlayer ? TagType.PLAYER : TagType.MOB,
                    screenX, screenY, footY, true,
                    colorName, hpText, showHp, isFriend, hp, maxHp,
                    mainHand, offHand, ItemStack.EMPTY, 0);
            if (classicStyle && showEntityTags) {
                tag.distanceMeters = (float) Math.sqrt(living.squaredDistanceTo(mc.player));
            }
            if (classicStyle && showEntityTags && classicPing.get()
                    && isPlayer && mc.getNetworkHandler() != null) {
                var playerEntry = mc.getNetworkHandler().getPlayerListEntry(((PlayerEntity) living).getUuid());
                tag.pingMs = playerEntry == null ? -1 : Math.max(0, playerEntry.getLatency());
            }
            if (!mainHand.isEmpty()) {
                tag.mainHandName = textCache.mainHandText.nameText;
                tag.mainHandStrippedName = textCache.mainHandText.strippedNameText;
            }
            if (!offHand.isEmpty()) {
                tag.offHandName = textCache.offHandText.nameText;
                tag.offHandStrippedName = textCache.offHandText.strippedNameText;
            }
            if (showEntityTags) {
                tag.strippedNameText = textCache.strippedName;
                tag.renderText = textCache.fullText;
                tag.strippedRenderText = textCache.strippedFullText;
            }
            if (isPlayer && showArmor) {
                PlayerEntity player = (PlayerEntity) living;
                for (int slotIndex = 0; slotIndex < ARMOR_SLOTS.length; slotIndex++) {
                    ItemStack piece = player.getEquippedStack(ARMOR_SLOTS[slotIndex]);
                    tag.armorSlots[slotIndex] = piece;
                    if (!piece.isEmpty()) tag.armor.add(piece);
                }
            }
            tag.boxMinX = bMinX; tag.boxMinY = bMinY; tag.boxMaxX = bMaxX; tag.boxMaxY = bMaxY; tag.hasBox = hasBox;
            if (isPlayer) {
                tag.uuid = ((PlayerEntity) living).getUuid();
                if (showPotionEffects) {
                    tag.potionEffects.addAll(DeltaUseTracker.getTrackedPotionEffects(living.getId()));
                }
                if (rememberBonus) {
                    updateRememberedItems((PlayerEntity) living, now);
                    tag.remembered = rememberedItems.get(tag.uuid);
                }
            }
            cachedTags.add(tag);
        }
        if (render3DBox) {
            render3DBoxes(event, tickDelta, frameEntities);
        }
        if (renderFriendCrystal) {
            friendCrystalRenderer.render(event, frameEntities);
        }
        clearUnusedCachedTags(previousCachedTagCount);
        frameEntities.clear();
    }

    private void collectNormalWorldEffects() {
        if (!boxMode.is("3D") && !friendCrystal.get()) return;

        boolean players = targetPlayers.get();
        boolean mobs = targetMobs.get();
        boolean animals = targetAnimals.get();
        boolean items = targetItems.get();
        boolean self = targetSelf.get();
        for (Entity entity : realclient.renderengine.FrameEntityIndex.entities(mc.world)) {
            if (entity instanceof ArmorStandEntity) continue;
            if (entity == mc.player && mc.options.getPerspective().isFirstPerson()) continue;
            if (!matchesFrameTarget(entity, players, mobs, animals, items, self)) continue;
            if (entity instanceof LivingEntity) frameEntities.add(entity);
        }
    }

    private void collectZxFrame(EventRender3D event) {
        float tickDelta = event.getTickDelta();
        long now = System.currentTimeMillis();
        if (rememberBonusItems.get()) {
            cleanupRememberedItems(now);
        } else if (!rememberedItems.isEmpty()) {
            rememberedItems.clear();
        }
        zxServerKind = detectZxServerKind();
        int generation = ++zxFadeGeneration;
        if (generation <= 0) {
            zxFadeStates.clear();
            zxFadeGeneration = generation = 1;
        }

        boolean protectNames = NameProtect.isEnabled();
        long worldTick = mc.world.getTime();
        float viewportWidth = mc.getWindow().getScaledWidth();
        float viewportHeight = mc.getWindow().getScaledHeight();
        double zxMaxDistanceSq = maxDistance.get() * maxDistance.get();
        for (Entity entity : realclient.renderengine.FrameEntityIndex.entities(mc.world)) {
            if (entity instanceof CustomPetEntity) continue;
            if (!entity.isAlive() || entity.isRemoved()) continue;
            if (entity != mc.player && entity.squaredDistanceTo(mc.player) > zxMaxDistanceSq) continue;
            TagType type;
            if (entity instanceof PlayerEntity) {
                if (entity == mc.player) {
                    if (!targetSelf.get() || mc.options.getPerspective().isFirstPerson()) continue;
                } else if (!zxTargetPlayers.get()) {
                    continue;
                }
                if (hideNaked.get() && isNaked((PlayerEntity) entity)) continue;
                type = TagType.PLAYER;
            } else if (entity instanceof ItemEntity) {
                if (!zxTargetItems.get()) continue;
                type = TagType.ITEM;
            } else if (entity instanceof TntEntity) {
                if (!zxTargetTnt.get()) continue;
                type = TagType.TNT;
            } else if (entity instanceof AnimalEntity || entity instanceof WaterAnimalEntity) {
                if (!targetAnimals.get()) continue;
                type = TagType.MOB;
            } else if (entity instanceof MobEntity) {
                if (!targetMobs.get()) continue;
                type = TagType.MOB;
            } else {
                continue;
            }

            UUID entityUuid = entity.getUuid();
            ZxFadeState fade = zxFadeStates.get(entityUuid);
            if (fade == null) {
                fade = new ZxFadeState();
                long trackedAgeMs = Math.min(ZX_FADE_IN_DURATION_MS,
                        Math.max(0L, (long) entity.age * 50L));
                fade.firstSeen = now - trackedAgeMs;
                zxFadeStates.put(entityUuid, fade);
            }
            fade.removalStarted = 0L;
            fade.seenGeneration = generation;
            fade.type = type;
            if (type == TagType.PLAYER && entity != mc.player) {
                Vec3d cameraPos = mc.gameRenderer.getCamera().getCameraPos();
                Box entityBox = entity.getBoundingBox();
                double centerX = (entityBox.minX + entityBox.maxX) * 0.5;
                double centerY = (entityBox.minY + entityBox.maxY) * 0.5;
                double centerZ = (entityBox.minZ + entityBox.maxZ) * 0.5;
                double dx = cameraPos.x - centerX;
                double dy = cameraPos.y - centerY;
                double dz = cameraPos.z - centerZ;
                if (dx * dx + dy * dy + dz * dz <= 1.0) continue;
            }

            double lerpedX = MathHelper.lerp(tickDelta, entity.lastRenderX, entity.getX());
            double lerpedY = MathHelper.lerp(tickDelta, entity.lastRenderY, entity.getY());
            double lerpedZ = MathHelper.lerp(tickDelta, entity.lastRenderZ, entity.getZ());
            updateZxWorldBounds(fade, entity, lerpedX, lerpedY, lerpedZ);
            if (!projectZxBounds(fade)) continue;
            float minX = zxProjectedBounds[0];
            float minY = zxProjectedBounds[1];
            float maxX = zxProjectedBounds[2];
            float maxY = zxProjectedBounds[3];
            if (maxX <= 0f || minX >= viewportWidth
                    || maxY <= 0f || minY >= viewportHeight) continue;

            CachedTag tag = obtainCachedTag();
            tag.reset(entity.getId(), type, (minX + maxX) * 0.5f, minY, maxY, true,
                    "", "", false, false, 0f, 0f,
                    ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, 0);
            tag.boxMinX = minX;
            tag.boxMinY = minY;
            tag.boxMaxX = maxX;
            tag.boxMaxY = maxY;
            tag.hasBox = true;
            tag.uuid = entityUuid;
            tag.distanceMeters = (float) Math.sqrt(entity.squaredDistanceTo(mc.player));

            if (type == TagType.PLAYER) {
                PlayerEntity player = (PlayerEntity) entity;
                EntityTextCache textCache = getEntityTextCache(player);
                boolean nameProtection = protectNames;
                String plainName;
                plainName = resolvePlainName(player, textCache);
                Text displayName = player.getDisplayName();
                if (textCache.zxColorName == null
                        || textCache.zxIdentityNameProtect != nameProtection
                        || (nameProtection && textCache.zxIdentityTick != worldTick)
                        || textCache.zxDisplayNameSnapshot == null
                        || !textCache.zxDisplayNameSnapshot.equals(displayName)) {
                    textCache.zxColorName = buildColorName(player, true, displayName, plainName);
                    textCache.zxDisplayNameSnapshot = nameProtection ? null : displayName.copy();
                    textCache.zxIdentityTick = worldTick;
                    textCache.zxIdentityNameProtect = nameProtection;
                }
                String colorName = textCache.zxColorName;
                tag.plainName = plainName;
                tag.nameText = colorName;
                tag.strippedNameText = textCache.strippedName;
                tag.health = resolveZxHealth(player);
                tag.maxHealth = player.getMaxHealth()
                        + player.getMaxAbsorption();
                tag.isFriend = FriendStorage.isFriend(plainName);
                tag.zxBot = realclient.module.impl.combat.newreleon.NEWAntiBot.isBotEntity(player);
                if (classicPing.get() && mc.getNetworkHandler() != null) {
                    var playerEntry = mc.getNetworkHandler().getPlayerListEntry(player.getUuid());
                    tag.pingMs = playerEntry == null ? -1 : Math.max(0, playerEntry.getLatency());
                }
                tag.mainHand = player.getMainHandStack();
                tag.offHand = player.getOffHandStack();
                boolean showMainHand = elementMainhand.get();
                boolean showOffHand = elementOffhand.get();
                if (showMainHand || showOffHand) {
                    if (showMainHand && !tag.mainHand.isEmpty()) {
                        textCache.mainHandText.update(tag.mainHand);
                        tag.mainHandName = textCache.mainHandText.nameText;
                        tag.mainHandStrippedName = textCache.mainHandText.strippedNameText;
                    }
                    if (showOffHand && !tag.offHand.isEmpty()) {
                        textCache.offHandText.update(tag.offHand);
                        tag.offHandName = textCache.offHandText.nameText;
                        tag.offHandStrippedName = textCache.offHandText.strippedNameText;
                    }
                }
                if (zxArmor.get()) {
                    for (int slotIndex = 0; slotIndex < ARMOR_SLOTS.length; slotIndex++) {
                        ItemStack armorStack = player.getEquippedStack(ARMOR_SLOTS[slotIndex]);
                        tag.armorSlots[slotIndex] = armorStack;
                        if (!armorStack.isEmpty()) tag.armor.add(armorStack);
                    }
                }
                if (rememberBonusItems.get()) {
                    updateRememberedItems(player, now);
                    tag.remembered = rememberedItems.get(player.getUuid());
                }
                if (potionEffectTags.get()) {
                    tag.potionEffects.addAll(DeltaUseTracker.getTrackedPotionEffects(player.getId()));
                }
            } else if (type == TagType.MOB) {
                LivingEntity living = (LivingEntity) entity;
                EntityTextCache textCache = getEntityTextCache(living);
                String plainName = resolvePlainName(living, textCache);
                Text displayName = living.getDisplayName();
                tag.plainName = plainName;
                tag.nameText = buildColorName(living, false, displayName, plainName);
                tag.strippedNameText = ColorFormat.strip(tag.nameText);
                tag.health = living.getHealth() + living.getAbsorptionAmount();
                tag.maxHealth = living.getMaxHealth() + living.getAbsorptionAmount();
            } else if (type == TagType.ITEM) {
                ItemEntity itemEntity = (ItemEntity) entity;
                ItemStack stack = itemEntity.getStack();
                ItemTextCache itemCache = getItemTextCache(itemEntity, stack);
                itemCache.updateLine(stack.getCount());
                tag.itemStack = stack;
                tag.itemCount = stack.getCount();
                tag.nameText = itemCache.nameText;
                tag.strippedNameText = itemCache.strippedNameText;
                tag.renderText = itemCache.lineText;
                tag.strippedRenderText = itemCache.strippedLineText;
                tag.coloredName = itemCache.coloredName;
                tag.zxContainerItems.addAll(itemCache.containerItems);
            } else {
                TntEntity tnt = (TntEntity) entity;
                tag.nameText = RichTextUtil.toColorFormat(tnt.getStyledDisplayName(), 0xFFFFFF, 255);
                tag.strippedNameText = ColorFormat.strip(tag.nameText);
                tag.zxTntSeconds = Math.round(((tnt.getFuse() - tickDelta) / 20f) * 10f) / 10f;
            }

            float appearProgress = MathHelper.clamp(
                    (now - fade.firstSeen) / (float) ZX_FADE_IN_DURATION_MS, 0f, 1f);
            tag.zxAlpha = 1f - (appearProgress - 1f) * (appearProgress - 1f);
            fade.snapshot.copyFrom(tag);
            cachedTags.add(tag);
        }

        Iterator<Map.Entry<UUID, ZxFadeState>> fadeIterator = zxFadeStates.entrySet().iterator();
        while (fadeIterator.hasNext()) {
            Map.Entry<UUID, ZxFadeState> entry = fadeIterator.next();
            ZxFadeState fade = entry.getValue();
            if (fade.seenGeneration == generation) continue;
            if (!isZxTypeEnabled(fade.type) || !fade.snapshot.hasBox) {
                fadeIterator.remove();
                continue;
            }
            Entity liveEntity = mc.world.getEntityById(fade.snapshot.entityId);
            if (liveEntity != null && !liveEntity.isRemoved()
                    && entry.getKey().equals(liveEntity.getUuid())) {
                fade.removalStarted = 0L;
                continue;
            }
            if (fade.removalStarted == 0L) {
                fade.removalStarted = now;
                fade.alphaAtRemoval = fade.snapshot.zxAlpha;
            }
            long elapsed = now - fade.removalStarted;
            if (elapsed >= ZX_FADE_OUT_DURATION_MS) {
                fadeIterator.remove();
                continue;
            }
            float disappearProgress = MathHelper.clamp(
                    elapsed / (float) ZX_FADE_OUT_DURATION_MS, 0f, 1f);
            float easedProgress = disappearProgress * disappearProgress * (3f - 2f * disappearProgress);
            fade.snapshot.zxAlpha = fade.alphaAtRemoval * (1f - easedProgress);
            if (!projectZxBounds(fade)) continue;
            float minX = zxProjectedBounds[0];
            float minY = zxProjectedBounds[1];
            float maxX = zxProjectedBounds[2];
            float maxY = zxProjectedBounds[3];
            if (maxX <= 0f || minX >= viewportWidth
                    || maxY <= 0f || minY >= viewportHeight) continue;
            fade.snapshot.screenX = (minX + maxX) * 0.5f;
            fade.snapshot.screenY = minY;
            fade.snapshot.footY = maxY;
            fade.snapshot.boxMinX = minX;
            fade.snapshot.boxMinY = minY;
            fade.snapshot.boxMaxX = maxX;
            fade.snapshot.boxMaxY = maxY;
            cachedTags.add(fade.snapshot);
        }
    }

    private boolean isZxTypeEnabled(TagType type) {
        return switch (type) {
            case PLAYER -> zxTargetPlayers.get();
            case ITEM -> zxTargetItems.get();
            case TNT -> zxTargetTnt.get();
            case MOB -> targetMobs.get() || targetAnimals.get();
        };
    }

    private static void updateZxWorldBounds(ZxFadeState fade, Entity entity,
                                            double lerpedX, double lerpedY, double lerpedZ) {
        Box box = entity.getBoundingBox();
        fade.worldMinX = box.minX - entity.getX() + lerpedX - 0.03;
        fade.worldMinY = box.minY - entity.getY() + lerpedY - 0.03;
        fade.worldMinZ = box.minZ - entity.getZ() + lerpedZ - 0.03;
        fade.worldMaxX = box.maxX - entity.getX() + lerpedX + 0.03;
        fade.worldMaxY = box.maxY - entity.getY() + lerpedY + 0.03;
        fade.worldMaxZ = box.maxZ - entity.getZ() + lerpedZ + 0.03;
    }

    private boolean projectZxBounds(ZxFadeState fade) {
        float screenMinX = Float.MAX_VALUE;
        float screenMinY = Float.MAX_VALUE;
        float screenMaxX = -Float.MAX_VALUE;
        float screenMaxY = -Float.MAX_VALUE;
        for (int corner = 0; corner < 8; corner++) {
            double x = (corner & 1) == 0 ? fade.worldMinX : fade.worldMaxX;
            double y = (corner & 2) == 0 ? fade.worldMinY : fade.worldMaxY;
            double z = (corner & 4) == 0 ? fade.worldMinZ : fade.worldMaxZ;
            Vector3f projected = Mathf.worldSpaceToScreenSpace(x, y, z, projectedPosition);
            if (projected.z <= 0f || projected.z >= 1f) continue;
            float sx = projected.x;
            float sy = projected.y;
            if (!Float.isFinite(sx) || !Float.isFinite(sy)) continue;
            screenMinX = Math.min(screenMinX, sx);
            screenMinY = Math.min(screenMinY, sy);
            screenMaxX = Math.max(screenMaxX, sx);
            screenMaxY = Math.max(screenMaxY, sy);
        }
        if (screenMinX == Float.MAX_VALUE) return false;
        zxProjectedBounds[0] = screenMinX;
        zxProjectedBounds[1] = screenMinY;
        zxProjectedBounds[2] = screenMaxX;
        zxProjectedBounds[3] = screenMaxY;
        return true;
    }

    @EventInit
    public void onRender2D(EventScreenPre event) {
        if (!this.enable || cachedTags.isEmpty()) return;

        advancePreparedItemCache();

        if (style.is(STYLE_NORMAL)) {
            drawZxTags(event);
            return;
        }

        Renderer2D renderer = event.renderer();
        FontObject font = selectedNametagFont();
        DrawContext drawContext = event.drawContext();
        float guiScale = (float) Mathf.getScaleFactor();
        int vw = event.viewportWidth();
        int vh = event.viewportHeight();

        boolean renderProjectedBoxes = boxMode.index == 1 || boxMode.index == 2;
        if (renderProjectedBoxes) {
            updateBoxTraceFrame();
            for (CachedTag tag : cachedTags) {
                if (tag.type == TagType.ITEM || !tag.hasBox) continue;
                if (tag.boxMaxX <= tag.boxMinX || tag.boxMaxY <= tag.boxMinY) continue;
                drawBox2D(renderer, tag);
            }
        }

        itemTags.clear();
        int visibleTagCount = 0;
        for (CachedTag tag : cachedTags) {
            tag.onScreen = isInsideRenderViewport(tag, vw, vh);
            if (!tag.onScreen) continue;
            visibleTagCount++;
            if (tag.type == TagType.ITEM) itemTags.add(tag);
        }
        lightweightShadowsThisFrame = visibleTagCount > 36;

        if (elementTags.get() && !itemTags.isEmpty()) {
            if (stackItems.get()) drawStackedItems(renderer, font, drawContext, guiScale, itemTags);
            else for (CachedTag tag : itemTags) {
                drawScaledItemTag(renderer, font, drawContext, guiScale, tag);
            }
        }

        for (CachedTag tag : cachedTags) {
            if (tag.type == TagType.ITEM || !tag.onScreen) continue;
            drawScaledLivingTag(renderer, font, drawContext, tag, guiScale, vw, vh);
        }
    }

    private void drawZxTags(EventScreenPre event) {
        Renderer2D renderer = event.renderer();
        DrawContext context = event.drawContext();
        FontObject font = selectedNametagFont();
        float guiScale = (float) Mathf.getScaleFactor();
        float fontSize = zxTagSize.get().floatValue();
        boolean stackZxItems = stackItems.get();
        lightweightShadowsThisFrame = cachedTags.size() > 36;

        if (boxMode.is("Квадрат") || boxMode.is("Углы")) {
            updateBoxTraceFrame();
            renderer.pushScale(guiScale);
            try {
                for (CachedTag tag : cachedTags) {
                    if (tag.type == TagType.ITEM || tag.type == TagType.TNT || !tag.hasBox) continue;
                    if (tag.boxMaxX <= tag.boxMinX || tag.boxMaxY <= tag.boxMinY) continue;
                    drawBox2D(renderer, tag);
                }
            } finally {
                renderer.popScale();
            }
        }

        zxSortedTags.clear();
        for (CachedTag tag : cachedTags) {
            if (tag.hasBox && MathHelper.clamp(tag.zxAlpha, 0f, 1f) > 0.001f) {
                zxSortedTags.add(tag);
            }
        }
        zxSortedTags.sort((first, second) -> {
            int distanceOrder = Float.compare(second.distanceMeters, first.distanceMeters);
            return distanceOrder != 0 ? distanceOrder : Integer.compare(first.entityId, second.entityId);
        });

        prepareZxRenderLayers(stackZxItems, guiScale);
        prepareZxLayerCompositeBounds(renderer, font, fontSize);

        renderer.pushScale(guiScale);
        try {
            DrawContextAccessor contextAccessor = (DrawContextAccessor) context;
            for (int layerIndex = 0; layerIndex < zxRenderLayers.size(); layerIndex++) {
                zxActiveLayerIndex = layerIndex;
                contextAccessor.getState().createNewRootLayer();
                ZxRenderLayer layer = zxRenderLayers.get(layerIndex);
                if (layer.stackGroup != null) {
                    drawZxStackedItemGroup(renderer, context, font, itemTags, layer.stackGroup, fontSize);
                    continue;
                }
                CachedTag tag = layer.tag;
                float alpha = MathHelper.clamp(tag.zxAlpha, 0f, 1f);
                renderer.pushAlpha(alpha);
                try {
                    switch (tag.type) {
                        case PLAYER -> drawZxPlayer(renderer, context, font, tag, fontSize);
                        case ITEM -> drawZxItem(renderer, context, font, tag, fontSize);
                        case TNT -> drawZxTnt(renderer, context, font, tag, fontSize);
                        case MOB -> drawZxMob(renderer, context, font, tag, fontSize);
                    }
                } finally {
                    renderer.popAlpha();
                }
            }
            contextAccessor.getState().createNewRootLayer();
        } finally {
            zxActiveLayerIndex = -1;
            renderer.popTransform();
            zxDepthFixupsPending = false;
        }
    }

    private void prepareZxRenderLayers(boolean stackZxItems, float guiScale) {
        itemTags.clear();
        zxRenderLayers.clear();
        zxRenderLayerPoolCursor = 0;
        for (CachedTag tag : zxSortedTags) {
            if (stackZxItems && tag.type == TagType.ITEM && tag.zxContainerItems.isEmpty()) {
                itemTags.add(tag);
            } else {
                zxRenderLayers.add(obtainZxRenderLayer().reset(tag));
            }
        }
        if (!itemTags.isEmpty()) {
            prepareZxStackGroups(itemTags, guiScale);
            for (IntArrayList group : stackGroupsInOrder) {
                float groupDistance = Float.MAX_VALUE;
                int stableId = Integer.MAX_VALUE;
                for (int i = 0; i < group.size(); i++) {
                    CachedTag member = itemTags.get(group.getInt(i));
                    groupDistance = Math.min(groupDistance, member.distanceMeters);
                    stableId = Math.min(stableId, member.entityId);
                }
                zxRenderLayers.add(obtainZxRenderLayer().reset(group, groupDistance, stableId));
            }
        }
        zxRenderLayers.sort((first, second) -> {
            int distanceOrder = Float.compare(second.distance, first.distance);
            return distanceOrder != 0 ? distanceOrder : Integer.compare(first.stableId, second.stableId);
        });
    }

    private void prepareZxLayerCompositeBounds(Renderer2D renderer, FontObject font, float fontSize) {
        int layerIndex = 0;
        for (ZxRenderLayer layer : zxRenderLayers) {
            if (layerIndex == zxLayerOcclusionBounds.size()) {
                zxLayerOcclusionBounds.add(new ArrayList<>(6));
            }
            List<ZxDepthRect> bounds = zxLayerOcclusionBounds.get(layerIndex++);
            bounds.clear();
            ZxDepthRect labelBounds = zxLayerLabelRect(renderer, font, layer, fontSize);
            if (labelBounds != null) bounds.add(labelBounds);
            CachedTag tag = layer.tag;
            if (tag != null && tag.type == TagType.PLAYER) {
                addZxPotionEffectBounds(renderer, font, tag, fontSize, bounds);
                int armorCount = zxArmor.get() ? tag.armor.size() : 0;
                boolean mainHand = elementMainhand.get()
                        && tag.mainHand != null && !tag.mainHand.isEmpty();
                boolean offHand = elementOffhand.get()
                        && tag.offHand != null && !tag.offHand.isEmpty();
                int handCount = (mainHand ? 1 : 0) + (offHand ? 1 : 0);
                if (armorCount + handCount > 0) {
                    float width = equipmentGroupWidth(armorCount)
                            + equipmentGroupWidth(handCount)
                            + (armorCount > 0 && handCount > 0 ? ZX_EQUIPMENT_HAND_GAP : 0f);
                    float x = tag.screenX - width * 0.5f;
                    float y = zxEquipmentY(tag, fontSize);
                    bounds.add(new ZxDepthRect(x, y, width,
                            ZX_EQUIPMENT_SLOT_SIZE + ZX_DURABILITY_LINE_GAP
                                    + ZX_DURABILITY_LINE_HEIGHT));
                }
                if (rememberBonusItems.get() && tag.remembered != null && !tag.remembered.isEmpty()) {
                    int count = Math.min(tag.remembered.size(), REMEMBERED_MAX);
                    ZxTextLayout main = measureZxText(renderer, font,
                            ColorFormat.strip(buildZxPlayerLine(tag)), fontSize);
                    float iconSize = 8f;
                    float padding = 1f;
                    float timerFontSize = Math.max(5f, fontSize * 0.45f);
                    float slotWidth = iconSize + padding * 2f;
                    float slotHeight = padding + iconSize + timerFontSize + padding;
                    float startX = tag.screenX + main.width * 0.5f + 2f + REMEMBERED_SLOT_GAP;
                    float topY = tag.boxMinY - ZX_TAG_VERTICAL_GAP - fontSize / 1.5f - 0.75f;
                    float width = count * slotWidth + Math.max(0, count - 1) * REMEMBERED_SLOT_GAP;
                    bounds.add(new ZxDepthRect(startX, topY, width, slotHeight));
                }
            } else if (tag != null && tag.type == TagType.ITEM && !tag.zxContainerItems.isEmpty()) {
                bounds.add(new ZxDepthRect(tag.screenX - 44f, tag.boxMaxY + 2f, 88f, 33.5f));
            }
        }
        for (int i = layerIndex; i < zxLayerOcclusionBounds.size(); i++) {
            zxLayerOcclusionBounds.get(i).clear();
        }
    }

    private void addZxPotionEffectBounds(Renderer2D renderer, FontObject font, CachedTag tag,
                                         float fontSize, List<ZxDepthRect> bounds) {
        if (tag.potionEffects.isEmpty()) return;
        float textHeight = fontSize / 1.5f;
        float paddingX = 2f;
        float paddingY = 0.75f;
        float rowHeight = textHeight + paddingY * 2f;
        float top = tag.boxMaxY + ZX_TAG_VERTICAL_GAP;
        for (DeltaUseTracker.TrackedPotionEffect effect : tag.potionEffects) {
            float width = measureZxText(renderer, font, effect.text(), fontSize).width;
            bounds.add(new ZxDepthRect(tag.screenX - width * 0.5f - paddingX,
                    top, width + paddingX * 2f, rowHeight));
            top += rowHeight + 2f;
        }
    }

    private void drawZxPreparedItemClipped(DrawContext context, ItemStack stack,
                                           float x, float y, float size) {
        if (stack == null || stack.isEmpty() || size <= 0f) return;
        ZxDepthRect source = new ZxDepthRect(x, y, size, size);
        prepareZxVisibleRegions(source);
        if (zxDepthRegions.isEmpty()) return;

        org.joml.Matrix3x2fStack matrices = context.getMatrices();
        if (zxDepthRegions.size() == 1 && zxDepthRegions.get(0) == source) {
            matrices.pushMatrix();
            try {
                matrices.translate(x, y);
                matrices.scale(size / 16f, size / 16f);
                drawPreparedItem(context, stack, 0, 0);
            } finally {
                matrices.popMatrix();
            }
            return;
        }
        for (ZxDepthRect visible : zxDepthRegions) {
            if (!enableZxScissor(context, visible)) continue;
            try {
                matrices.pushMatrix();
                try {
                    matrices.translate(x, y);
                    matrices.scale(size / 16f, size / 16f);
                    drawPreparedItem(context, stack, 0, 0);
                } finally {
                    matrices.popMatrix();
                }
            } finally {
                context.disableScissor();
            }
        }
    }

    private void prepareZxVisibleRegions(ZxDepthRect source) {
        zxDepthRegions.clear();
        zxDepthRegions.add(source);
        for (int layerIndex = zxActiveLayerIndex + 1;
             layerIndex < zxLayerOcclusionBounds.size() && !zxDepthRegions.isEmpty(); layerIndex++) {
            for (ZxDepthRect closer : zxLayerOcclusionBounds.get(layerIndex)) {
                if (zxDepthRegions.isEmpty()) break;
                zxDepthScratch.clear();
                for (ZxDepthRect region : zxDepthRegions) {
                    subtractZxDepthRect(region, closer, zxDepthScratch);
                }
                zxDepthRegions.clear();
                zxDepthRegions.addAll(zxDepthScratch);
            }
        }
    }

    private static boolean enableZxScissor(DrawContext context, ZxDepthRect visible) {
        int left = (int) Math.floor(visible.x);
        int top = (int) Math.floor(visible.y);
        int right = (int) Math.ceil(visible.x + visible.width);
        int bottom = (int) Math.ceil(visible.y + visible.height);
        if (right <= left || bottom <= top) return false;
        context.enableScissor(left, top, right, bottom);
        return true;
    }

    public static void renderPostGuiDepthFixups() {
        if (!RealClient.isModInitialized() || RealClient.get == null || RealClient.get.manager == null) return;
        Nametags tags = RealClient.get.manager.get(Nametags.class);
        if (tags != null) tags.renderZxDepthFixups();
    }

    private void renderZxDepthFixups() {
        if (!zxDepthFixupsPending) return;
        zxDepthFixupsPending = false;
        if (!enable || !style.is(STYLE_NORMAL) || zxRenderLayers.isEmpty()) return;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) return;
        int framebufferWidth = client.getWindow().getFramebufferWidth();
        int framebufferHeight = client.getWindow().getFramebufferHeight();
        if (framebufferWidth <= 0 || framebufferHeight <= 0) return;

        GlState.Snapshot snapshot = GlState.push();
        try {
            MainFramebufferBridge.bind(client);
            RealClient.ensureRendererInitialized();
            Renderer2D renderer = RealClient.getRenderer();
            if (renderer == null) return;
            FontObject font = selectedNametagFont();
            float fontSize = zxTagSize.get().floatValue();
            float guiScale = (float) Mathf.getScaleFactor();

            renderer.begin(framebufferWidth, framebufferHeight);
            try {
                renderer.pushScale(guiScale);
                try {
                    collectZxDeferredRects(renderer, font, fontSize);
                    for (int labelLayer = 0; labelLayer < zxRenderLayers.size(); labelLayer++) {
                        ZxDepthRect labelRect = zxLayerLabelRect(renderer, font,
                                zxRenderLayers.get(labelLayer), fontSize);
                        if (labelRect == null) continue;
                        for (ZxDeferredRect deferred : zxDeferredRects) {
                            if (deferred.layerIndex >= labelLayer) continue;
                            ZxDepthRect overlap = labelRect.intersection(deferred.rect);
                            if (overlap == null) continue;

                            zxDepthRegions.clear();
                            zxDepthRegions.add(overlap);
                            for (ZxDeferredRect closer : zxDeferredRects) {
                                if (closer.layerIndex <= labelLayer || zxDepthRegions.isEmpty()) continue;
                                zxDepthScratch.clear();
                                for (ZxDepthRect region : zxDepthRegions) {
                                    subtractZxDepthRect(region, closer.rect, zxDepthScratch);
                                }
                                zxDepthRegions.clear();
                                zxDepthRegions.addAll(zxDepthScratch);
                            }

                        }
                    }
                } finally {
                    renderer.popTransform();
                }
            } finally {
                renderer.end();
            }
        } catch (Throwable throwable) {
            System.err.println("[RealClient] ZX depth composition failed: " + throwable.getMessage());
        } finally {
            GlState.pop(snapshot);
        }
    }

    private void collectZxDeferredRects(Renderer2D renderer, FontObject font, float fontSize) {
        zxDeferredRects.clear();
        for (int layerIndex = 0; layerIndex < zxRenderLayers.size(); layerIndex++) {
            ZxRenderLayer layer = zxRenderLayers.get(layerIndex);
            CachedTag tag = layer.tag;
            if (tag == null) continue;
            if (tag.type == TagType.PLAYER) {
                int armorCount = zxArmor.get() ? tag.armor.size() : 0;
                boolean mainHand = elementMainhand.get()
                        && tag.mainHand != null && !tag.mainHand.isEmpty();
                boolean offHand = elementOffhand.get()
                        && tag.offHand != null && !tag.offHand.isEmpty();
                int handCount = (mainHand ? 1 : 0) + (offHand ? 1 : 0);
                if (armorCount + handCount > 0) {
                    float width = equipmentGroupWidth(armorCount) + equipmentGroupWidth(handCount)
                            + (armorCount > 0 && handCount > 0 ? ZX_EQUIPMENT_HAND_GAP : 0f);
                    float equipmentX = tag.screenX - width * 0.5f;
                    float equipmentY = zxEquipmentY(tag, fontSize);
                    for (int i = 0; i < armorCount; i++) {
                        zxDeferredRects.add(new ZxDeferredRect(layerIndex,
                                new ZxDepthRect(equipmentX + 1f, equipmentY + 1f,
                                        ZX_EQUIPMENT_ICON_SIZE, ZX_EQUIPMENT_ICON_SIZE)));
                        equipmentX += ZX_EQUIPMENT_SLOT_SIZE + ZX_EQUIPMENT_SLOT_GAP;
                    }
                    if (armorCount > 0 && handCount > 0) {
                        equipmentX += ZX_EQUIPMENT_HAND_GAP - ZX_EQUIPMENT_SLOT_GAP;
                    }
                    for (int i = 0; i < handCount; i++) {
                        zxDeferredRects.add(new ZxDeferredRect(layerIndex,
                                new ZxDepthRect(equipmentX + 1f, equipmentY + 1f,
                                        ZX_EQUIPMENT_ICON_SIZE, ZX_EQUIPMENT_ICON_SIZE)));
                        equipmentX += ZX_EQUIPMENT_SLOT_SIZE + ZX_EQUIPMENT_SLOT_GAP;
                    }
                }
                if (rememberBonusItems.get() && tag.remembered != null && !tag.remembered.isEmpty()) {
                    int count = Math.min(tag.remembered.size(), REMEMBERED_MAX);
                    float iconSize = 8f;
                    float padding = 1f;
                    float slotWidth = iconSize + padding * 2f;
                    ZxTextLayout layout = measureZxText(renderer, font,
                            ColorFormat.strip(buildZxPlayerLine(tag)), fontSize);
                    float startX = tag.screenX + layout.width * 0.5f + 2f + REMEMBERED_SLOT_GAP;
                    float topY = tag.boxMinY - ZX_TAG_VERTICAL_GAP - fontSize / 1.5f - 0.75f;
                    for (int i = 0; i < count; i++) {
                        float x = startX + i * (slotWidth + REMEMBERED_SLOT_GAP) + padding;
                        zxDeferredRects.add(new ZxDeferredRect(layerIndex,
                                new ZxDepthRect(x, topY + padding, iconSize, iconSize)));
                    }
                }
            } else if (tag.type == TagType.ITEM && !tag.zxContainerItems.isEmpty()) {
                zxDeferredRects.add(new ZxDeferredRect(layerIndex,
                        new ZxDepthRect(tag.screenX - 44f, tag.boxMaxY + 2f, 88f, 33.5f)));
            }
        }
    }

    private ZxDepthRect zxLayerLabelRect(Renderer2D renderer, FontObject font,
                                         ZxRenderLayer layer, float fontSize) {
        if (layer.stackGroup != null) {
            float centerX = 0f;
            float topY = Float.MAX_VALUE;
            float maxWidth = 0f;
            float maxFontSize = zxItemFontSize(fontSize, false);
            for (int i = 0; i < layer.stackGroup.size(); i++) {
                CachedTag item = itemTags.get(layer.stackGroup.getInt(i));
                centerX += item.screenX;
                topY = Math.min(topY, item.boxMinY);
                float currentSize = zxItemFontSize(fontSize, item.coloredName);
                maxFontSize = Math.max(maxFontSize, currentSize);
                String line = appendZxCount(item.nameText, item.itemCount);
                maxWidth = Math.max(maxWidth, measureZxText(renderer, font,
                        ColorFormat.strip(line), currentSize).width);
            }
            centerX /= layer.stackGroup.size();
            int lines = Math.min(STACK_MAX_LINES + 1, Math.max(1, layer.stackGroup.size()));
            float height = maxFontSize / 1.5f + 1.5f
                    + (lines - 1) * (maxFontSize / 1.5f + 3f);
            ZxDepthRect label = new ZxDepthRect(centerX - maxWidth * 0.5f - 12f,
                    topY - height, maxWidth + 24f, height);
            return overlapsZxPlayer(label) ? null : label;
        }
        CachedTag tag = layer.tag;
        if (tag == null || (tag.type == TagType.ITEM && !tag.zxContainerItems.isEmpty())) return null;
        String text;
        float size = fontSize;
        float startY;
        switch (tag.type) {
            case PLAYER -> { text = buildZxPlayerLine(tag); startY = tag.boxMinY - ZX_TAG_VERTICAL_GAP; }
            case MOB -> { text = buildZxMobLine(tag); startY = tag.boxMinY - ZX_TAG_VERTICAL_GAP; }
            case TNT -> { text = buildZxTntLine(tag); startY = tag.boxMinY; }
            case ITEM -> {
                text = appendZxCount(tag.nameText, tag.itemCount);
                size = zxItemFontSize(fontSize, tag.coloredName);
                startY = tag.boxMinY;
            }
            default -> { return null; }
        }
        float width = measureZxText(renderer, font, ColorFormat.strip(text), size).width + 4f;
        float height = size / 1.5f + 1.5f;
        ZxDepthRect label = new ZxDepthRect(tag.screenX - width * 0.5f,
                startY - size / 1.5f - 0.75f, width, height);
        return tag.type == TagType.ITEM && overlapsZxPlayer(label) ? null : label;
    }

    private boolean overlapsZxPlayer(ZxDepthRect rect) {
        for (CachedTag candidate : cachedTags) {
            if (candidate.type != TagType.PLAYER || !candidate.hasBox || candidate.zxAlpha <= 0.001f) continue;
            float width = candidate.boxMaxX - candidate.boxMinX;
            float height = candidate.boxMaxY - candidate.boxMinY;
            if (width <= 0f || height <= 0f) continue;
            ZxDepthRect player = new ZxDepthRect(candidate.boxMinX - 2f, candidate.boxMinY - 2f,
                    width + 4f, height + 4f);
            if (rect.intersection(player) != null) return true;
        }
        return false;
    }

    private void redrawZxLayerLabel(Renderer2D renderer, DrawContext context, FontObject font,
                                    ZxRenderLayer layer, float fontSize) {

    }

    private static void subtractZxDepthRect(ZxDepthRect source, ZxDepthRect cut,
                                            List<ZxDepthRect> output) {
        ZxDepthRect intersection = source.intersection(cut);
        if (intersection == null) {
            output.add(source);
            return;
        }
        float sourceRight = source.x + source.width;
        float sourceBottom = source.y + source.height;
        float cutRight = intersection.x + intersection.width;
        float cutBottom = intersection.y + intersection.height;
        if (intersection.y > source.y) {
            output.add(new ZxDepthRect(source.x, source.y,
                    source.width, intersection.y - source.y));
        }
        if (cutBottom < sourceBottom) {
            output.add(new ZxDepthRect(source.x, cutBottom,
                    source.width, sourceBottom - cutBottom));
        }
        if (intersection.x > source.x) {
            output.add(new ZxDepthRect(source.x, intersection.y,
                    intersection.x - source.x, intersection.height));
        }
        if (cutRight < sourceRight) {
            output.add(new ZxDepthRect(cutRight, intersection.y,
                    sourceRight - cutRight, intersection.height));
        }
    }

    public String getPlayerNameAtTag(double mouseX, double mouseY) {
        if (!this.enable || cachedTags.isEmpty()) return null;
        Renderer2D renderer = RealClient.getRenderer();
        if (renderer == null) return null;
        FontObject font = selectedNametagFont();

        for (int i = cachedTags.size() - 1; i >= 0; i--) {
            CachedTag tag = cachedTags.get(i);
            if (tag.type != TagType.PLAYER || !tag.hasBox || tag.plainName == null
                    || tag.plainName.isBlank() || tag.zxAlpha <= 0.05f) continue;

            float x;
            float y;
            float width;
            float height;
            if (style.is(STYLE_NORMAL)) {
                float fontSize = zxTagSize.get().floatValue();
                String line = buildZxPlayerLine(tag);
                ZxTextLayout layout = measureZxText(renderer, font, ColorFormat.strip(line), fontSize);
                float paddingX = 2f;
                float paddingY = 0.75f;
                height = fontSize / 1.5f + paddingY * 2f;
                width = layout.width + paddingX * 2f;
                x = tag.screenX - width * 0.5f;
                y = tag.boxMinY - ZX_TAG_VERTICAL_GAP - fontSize / 1.5f - paddingY;
            } else if (style.is("Классический")) {
                String strippedName = tag.strippedNameText != null
                        ? tag.strippedNameText : ColorFormat.strip(tag.nameText);
                String healthText = tag.showHp
                        ? " [" + (tag.health < 0f ? "?" : Integer.toString(Math.round(tag.health))) + "]"
                        : "";
                boolean showPing = classicPing.get() && tag.pingMs >= 0;
                String infoText = showPing
                        ? " " + tag.pingMs + "ms"
                        : " " + Math.max(0, Math.round(tag.distanceMeters)) + "m";
                String friendPrefix = tag.isFriend ? "[F] " : "";
                TextRenderer.TextMetrics metrics = renderer.measureText(
                        font, friendPrefix + strippedName + healthText + infoText,
                        CLASSIC_REF_NAME_FONT_SIZE, -0.12f);
                width = metrics.width + CLASSIC_REF_NAME_PAD_H * 2f;
                height = Math.max(CLASSIC_REF_NAME_MIN_HEIGHT,
                        metrics.height + CLASSIC_REF_NAME_PAD_V * 2f);
                x = tag.screenX - width * 0.5f;
                y = tag.screenY - height;
            } else {
                if (!elementTags.get()) continue;
                String full = tag.renderText != null ? tag.renderText : tag.nameText;
                String stripped = tag.strippedRenderText != null
                        ? tag.strippedRenderText : ColorFormat.strip(full);
                TextRenderer.TextMetrics metrics = renderer.measureText(font, stripped, FONT_SIZE);
                width = metrics.width + PAD_H * 2f;
                height = metrics.height + NAME_PAD_V * 2f;
                x = tag.screenX - width * 0.5f;
                y = tag.screenY - height + 10f;
            }

            if (!style.is(STYLE_NORMAL)) {
                float scale = nametagScale.get().floatValue();
                float anchorY = style.is("Классический") ? tag.screenY : tag.screenY + 10f;
                x = tag.screenX + (x - tag.screenX) * scale;
                y = anchorY + (y - anchorY) * scale;
                width *= scale;
                height *= scale;
            }

            float tolerance = 2f;
            if (mouseX >= x - tolerance && mouseX <= x + width + tolerance
                    && mouseY >= y - tolerance && mouseY <= y + height + tolerance) {
                return tag.plainName;
            }
        }
        return null;
    }

    private void drawZxPlayer(Renderer2D renderer, DrawContext context, FontObject font,
                              CachedTag tag, float fontSize) {
        int background = tag.isFriend ? ZX_FRIEND_BG : ZX_DEFAULT_BG;
        if (zxArmor.get() || elementMainhand.get() || elementOffhand.get()) {
            drawZxEquipment(renderer, context, font, tag, fontSize);
        }

        String line = buildZxPlayerLine(tag);
        drawZxText(renderer, font, line, ColorFormat.strip(line),
                tag.screenX, tag.boxMinY - ZX_TAG_VERTICAL_GAP, fontSize, background);
        drawZxPotionEffects(renderer, font, tag, fontSize, background);
        if (rememberBonusItems.get() && tag.remembered != null && !tag.remembered.isEmpty()) {
            drawZxRememberedItems(renderer, context, font, tag, line, fontSize, background);
        }
    }

    private void drawZxMob(Renderer2D renderer, DrawContext context, FontObject font,
                           CachedTag tag, float fontSize) {
        String text = buildZxMobLine(tag);
        drawZxText(renderer, font, text, ColorFormat.strip(text),
                tag.screenX, tag.boxMinY - ZX_TAG_VERTICAL_GAP, fontSize, ZX_DEFAULT_BG);
    }

    private String buildZxMobLine(CachedTag tag) {
        StringBuilder line = new StringBuilder(tag.nameText == null ? "" : tag.nameText);
        if (tag.health >= 0f && tag.health <= tag.maxHealth) {
            line.append(ColorFormat.color(TAG_TEXT_COLOR)).append(" [")
                    .append(ColorFormat.color(TAG_HEALTH_COLOR)).append(formatZxHealth(tag.health))
                    .append(ColorFormat.color(TAG_TEXT_COLOR)).append(']');
        }
        return line.toString();
    }

    private String buildZxPlayerLine(CachedTag tag) {
        StringBuilder text = new StringBuilder(96);
        if (tag.zxBot) {
            text.append(ColorFormat.color(TAG_TEXT_COLOR)).append('[')
                    .append(ColorFormat.color(170, 0, 0, 255)).append("BOT")
                    .append(ColorFormat.color(TAG_TEXT_COLOR)).append("] ");
        }
        if (tag.isFriend) text.append(friendGradientMark()).append(' ');
        if (zxPrefix.get()) {
            text.append(tag.nameText == null ? "" : tag.nameText);
        } else {
            String plain = tag.plainName == null ? "" : tag.plainName;
            if (NameProtect.isEnabled()) plain = NameProtect.getReplaced(plain);
            text.append(ColorFormat.color(TAG_TEXT_COLOR)).append(plain);
        }
        String sphere = getZxSphere(tag.offHand);
        if (!sphere.isEmpty()) text.append(sphere);
        if (tag.health >= 0f && tag.health <= tag.maxHealth) {
            text.append(ColorFormat.color(TAG_TEXT_COLOR)).append(" [")
                    .append(ColorFormat.color(TAG_HEALTH_COLOR)).append(formatZxHealth(tag.health))
                    .append(ColorFormat.color(TAG_TEXT_COLOR)).append(']');
        }
        if (classicPing.get() && tag.pingMs >= 0) {
            text.append(ColorFormat.color(CLASSIC_REF_PING_COLOR)).append(' ')
                    .append(tag.pingMs).append("ms");
        }
        return text.toString();
    }

    private static String friendGradientMark() {
        return ColorFormat.color(170, 170, 170, 255) + "["
                + ColorFormat.color(55, 255, 95, 255) + "F"
                + ColorFormat.color(170, 170, 170, 255) + "]";
    }

    private static String formatZxHealth(float health) {
        int tenths = Math.round(health * 10f);
        return tenths % 10 == 0
                ? Integer.toString(tenths / 10)
                : tenths / 10 + "." + Math.abs(tenths % 10);
    }

    private String getZxSphere(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "";
        if (!stack.isOf(Items.PLAYER_HEAD) && !stack.isOf(Items.TOTEM_OF_UNDYING)) return "";
        if (!"FunTime".equals(zxServerKind)) return "";
        NbtComponent component = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (component == null) return "";
        NbtCompound compound = component.copyNbt();
        if (compound.getInt("tslevel", 0) == 0) return "";
        String donorName = compound.getString("don-item", "")
                .replace("sphere-", "").toUpperCase(java.util.Locale.ROOT);
        return ColorFormat.color(TAG_TEXT_COLOR) + " ["
                + ColorFormat.color(255, 170, 0, 255) + donorName
                + ColorFormat.color(TAG_TEXT_COLOR) + "]";
    }

    private void drawZxText(Renderer2D renderer, FontObject font, String text, String stripped,
                            float centerX, float startY, float fontSize, int background) {
        ZxTextLayout layout = measureZxText(renderer, font, stripped, fontSize);
        float paddingX = 2f;
        float paddingY = 0.75f;
        float height = fontSize / 1.5f;
        float x = centerX - layout.width * 0.5f;
        float y = startY - height;
        renderer.rect(x - paddingX, y - paddingY,
                layout.width + paddingX * 2f, height + paddingY * 2f,
                0f, background);
        renderer.text(font, x, y + fontSize * 0.5f,
                 fontSize, text, TAG_TEXT_COLOR, "l", layout.letterSpacing);
    }

    private record ZxMeasureKey(String text, int fontHash, int sizeBits) { }

    // Раскладка текста тега считается несколько раз за кадр на тег (границы слоёв + отрисовка), а строки почти не меняются.
    private final java.util.HashMap<ZxMeasureKey, ZxTextLayout> zxMeasureCache = new java.util.HashMap<>();

    private ZxTextLayout measureZxText(Renderer2D renderer, FontObject font,
                                       String stripped, float fontSize) {
        String visible = stripped == null ? "" : stripped;
        ZxMeasureKey key = new ZxMeasureKey(visible, System.identityHashCode(font), Float.floatToIntBits(fontSize));
        ZxTextLayout cached = zxMeasureCache.get(key);
        if (cached != null) {
            return cached;
        }
        if (zxMeasureCache.size() > 2048) {
            zxMeasureCache.clear();
        }
        ZxTextLayout layout = measureZxTextUncached(renderer, font, visible, fontSize);
        zxMeasureCache.put(key, layout);
        return layout;
    }

    private ZxTextLayout measureZxTextUncached(Renderer2D renderer, FontObject font,
                                               String stripped, float fontSize) {
        String visible = stripped == null ? "" : stripped;
        TextRenderer.TextMetrics natural = renderer.measureText(font, visible, fontSize);
        int glyphCount = visible.codePointCount(0, visible.length());
        if (glyphCount <= 1) return new ZxTextLayout(natural.width, 0f);

        float donorWidth = 0f;
        int sizeKey = 31 * font.hashCode() + Math.round(fontSize * 100f);
        Int2FloatOpenHashMap glyphWidths = zxGlyphWidths.computeIfAbsent(sizeKey, ignored -> {
            Int2FloatOpenHashMap created = new Int2FloatOpenHashMap();
            created.defaultReturnValue(Float.NaN);
            return created;
        });
        for (int offset = 0; offset < visible.length();) {
            int codePoint = visible.codePointAt(offset);
            float glyphWidth = glyphWidths.get(codePoint);
            if (Float.isNaN(glyphWidth)) {
                String glyph = new String(Character.toChars(codePoint));
                glyphWidth = renderer.measureText(font, glyph, fontSize).width;
                glyphWidths.put(codePoint, glyphWidth);
            }
            donorWidth += (float) Math.ceil(glyphWidth * 2f) * 0.5f;
            offset += Character.charCount(codePoint);
        }
        float letterSpacing = Math.max(0f,
                (donorWidth - natural.width) / (glyphCount - 1f));
        TextRenderer.TextMetrics donor = renderer.measureText(font, visible, fontSize, letterSpacing);
        return new ZxTextLayout(donor.width, letterSpacing);
    }

    private record ZxTextLayout(float width, float letterSpacing) { }

    private void drawZxEquipment(Renderer2D renderer, DrawContext context, FontObject font,
                                 CachedTag tag, float fontSize) {
        int armorCount = zxArmor.get() ? tag.armor.size() : 0;
        boolean mainHand = elementMainhand.get() && tag.mainHand != null && !tag.mainHand.isEmpty();
        boolean offHand = elementOffhand.get() && tag.offHand != null && !tag.offHand.isEmpty();
        int handCount = (mainHand ? 1 : 0) + (offHand ? 1 : 0);
        int slotCount = armorCount + handCount;
        if (slotCount == 0) return;

        float armorWidth = equipmentGroupWidth(armorCount);
        float handsWidth = equipmentGroupWidth(handCount);
        float groupGap = armorCount > 0 && handCount > 0 ? ZX_EQUIPMENT_HAND_GAP : 0f;
        float totalWidth = armorWidth + groupGap + handsWidth;
        float x = tag.screenX - totalWidth * 0.5f;
        float y = zxEquipmentY(tag, fontSize);

        for (int i = 0; i < armorCount; i++) {
            drawZxEquipmentSlot(renderer, context, tag.armor.get(i), x, y);
            x += ZX_EQUIPMENT_SLOT_SIZE + ZX_EQUIPMENT_SLOT_GAP;
        }
        if (armorCount > 0 && handCount > 0) x += ZX_EQUIPMENT_HAND_GAP - ZX_EQUIPMENT_SLOT_GAP;
        if (mainHand) {
            drawZxEquipmentSlot(renderer, context, tag.mainHand, x, y);
            x += ZX_EQUIPMENT_SLOT_SIZE + ZX_EQUIPMENT_SLOT_GAP;
        }
        if (offHand) drawZxEquipmentSlot(renderer, context, tag.offHand, x, y);
    }

    private void drawZxPotionEffects(Renderer2D renderer, FontObject font, CachedTag tag,
                                     float fontSize, int background) {
        if (tag.potionEffects.isEmpty()) return;
        float textHeight = fontSize / 1.5f;
        float paddingY = 0.75f;
        float rowHeight = textHeight + paddingY * 2f;
        float top = tag.boxMaxY + ZX_TAG_VERTICAL_GAP;
        for (DeltaUseTracker.TrackedPotionEffect effect : tag.potionEffects) {
            String colored = ColorFormat.color(effect.color()) + effect.text();
            drawZxText(renderer, font, colored, effect.text(), tag.screenX,
                    top + textHeight + paddingY, fontSize, background);
            top += rowHeight + 2f;
        }
    }

    private static float zxEquipmentY(CachedTag tag, float fontSize) {
        float nameTop = tag.boxMinY - ZX_TAG_VERTICAL_GAP - fontSize / 1.5f - 0.75f;
        return nameTop - ZX_EQUIPMENT_NAME_GAP - ZX_EQUIPMENT_SLOT_SIZE
                - ZX_DURABILITY_LINE_GAP - ZX_DURABILITY_LINE_HEIGHT;
    }

    private static float equipmentGroupWidth(int count) {
        return count <= 0 ? 0f
                : count * ZX_EQUIPMENT_SLOT_SIZE + (count - 1) * ZX_EQUIPMENT_SLOT_GAP;
    }

    private void drawZxEquipmentSlot(Renderer2D renderer, DrawContext context,
                                     ItemStack stack, float x, float y) {
        renderer.rect(x, y, ZX_EQUIPMENT_SLOT_SIZE, ZX_EQUIPMENT_SLOT_SIZE,
                0f, ZX_EQUIPMENT_SLOT_BG);
        float iconInset = (ZX_EQUIPMENT_SLOT_SIZE - ZX_EQUIPMENT_ICON_SIZE) * 0.5f;
        drawZxPreparedItemClipped(context, stack,
                x + iconInset, y + iconInset, ZX_EQUIPMENT_ICON_SIZE);
        drawEnchantLabel(context, stack, x + ZX_EQUIPMENT_SLOT_SIZE * 0.5f, y);
        if (armorDurability.get() && stack.isDamageable()) {
            drawZxDurabilityLine(renderer, stack,
                    x + (ZX_EQUIPMENT_SLOT_SIZE - ZX_DURABILITY_LINE_WIDTH) * 0.5f,
                    y + ZX_EQUIPMENT_SLOT_SIZE + ZX_DURABILITY_LINE_GAP);
        }
    }

    private static final java.util.Map<String, String> ENCHANT_SHORT = java.util.Map.ofEntries(
            java.util.Map.entry("protection", "P"), java.util.Map.entry("fire_protection", "FP"),
            java.util.Map.entry("blast_protection", "BP"), java.util.Map.entry("projectile_protection", "PP"),
            java.util.Map.entry("feather_falling", "FF"), java.util.Map.entry("thorns", "T"),
            java.util.Map.entry("respiration", "R"), java.util.Map.entry("aqua_affinity", "AA"),
            java.util.Map.entry("depth_strider", "DS"), java.util.Map.entry("frost_walker", "FW"),
            java.util.Map.entry("soul_speed", "SS"), java.util.Map.entry("swift_sneak", "SW"),
            java.util.Map.entry("unbreaking", "U"), java.util.Map.entry("mending", "M"),
            java.util.Map.entry("sharpness", "S"), java.util.Map.entry("smite", "Sm"),
            java.util.Map.entry("fire_aspect", "FA"), java.util.Map.entry("knockback", "KB"),
            java.util.Map.entry("looting", "L"), java.util.Map.entry("sweeping_edge", "SE"),
            java.util.Map.entry("efficiency", "E"), java.util.Map.entry("fortune", "F"),
            java.util.Map.entry("silk_touch", "ST"), java.util.Map.entry("power", "Pw"),
            java.util.Map.entry("punch", "Pu"), java.util.Map.entry("flame", "Fl"),
            java.util.Map.entry("infinity", "I"), java.util.Map.entry("multishot", "MS"),
            java.util.Map.entry("piercing", "Pi"), java.util.Map.entry("quick_charge", "QC"),
            java.util.Map.entry("density", "D"), java.util.Map.entry("breach", "Br"),
            java.util.Map.entry("wind_burst", "WB"), java.util.Map.entry("loyalty", "Lo"),
            java.util.Map.entry("riptide", "Ri"), java.util.Map.entry("channeling", "Ch"),
            java.util.Map.entry("impaling", "Im"), java.util.Map.entry("binding_curse", "CB"),
            java.util.Map.entry("vanishing_curse", "CV"));

    /** Short enchantment list ("P4", "U3") stacked upwards from {@code bottomY}; coordinates in GUI units. */
    private void drawEnchantLabel(DrawContext context, ItemStack stack, float centerX, float bottomY) {
        if (!showEnchants.get() || stack == null || stack.isEmpty() || !stack.hasEnchantments()) return;
        var enchantments = stack.getEnchantments();
        float scale = 0.5f;
        float y = bottomY - 5f;
        int shown = 0;
        for (var enchantment : enchantments.getEnchantments()) {
            if (shown++ >= 6) break;
            String path = enchantment.getKey().map(key -> key.getValue().getPath()).orElse("?");
            String label = ENCHANT_SHORT.getOrDefault(path, path.substring(0, Math.min(2, path.length())))
                    + enchantments.getLevel(enchantment);
            org.joml.Matrix3x2fStack matrices = context.getMatrices();
            matrices.pushMatrix();
            matrices.translate(centerX, y);
            matrices.scale(scale, scale);
            context.drawText(mc.textRenderer, label, -mc.textRenderer.getWidth(label) / 2, 0, 0xFFFFFFFF, true);
            matrices.popMatrix();
            y -= 5f;
        }
    }

    private static void drawZxDurabilityLine(Renderer2D renderer, ItemStack stack,
                                             float x, float y) {
        int percent = armorDurabilityPercent(stack);
        float ratio = percent / 100f;
        int color = percent <= 30
                ? ColorUtil.getColor(255, 28, 38, 255)
                : percent <= 65
                        ? ColorUtil.getColor(255, 224, 32, 255)
                        : ColorUtil.getColor(36, 255, 72, 255);
        renderer.rect(x, y, ZX_DURABILITY_LINE_WIDTH, ZX_DURABILITY_LINE_HEIGHT,
                0f, ColorUtil.getColor(0, 0, 0, 190));
        if (ratio > 0f) {
            renderer.rect(x, y, ZX_DURABILITY_LINE_WIDTH * ratio, ZX_DURABILITY_LINE_HEIGHT,
                    0f, color);
        }
    }

    private static String appendZxCount(String name, int count) {
        if (count <= 1) return name;
        return name + ColorFormat.color(TAG_TEXT_COLOR) + " ["
                + ColorFormat.color(TAG_HEALTH_COLOR) + count
                + ColorFormat.color(170, 170, 170, 255) + "x"
                + ColorFormat.color(TAG_TEXT_COLOR) + "]";
    }

    private void drawZxRememberedItems(Renderer2D renderer, DrawContext context, FontObject font,
                                       CachedTag tag, String playerLine, float fontSize,
                                       int background) {
        int count = Math.min(tag.remembered.size(), REMEMBERED_MAX);
        if (count == 0) return;

        ZxTextLayout mainLayout = measureZxText(
                renderer, font, ColorFormat.strip(playerLine), fontSize);
        float iconSize = 8f;
        float padding = 1f;
        float timerFontSize = Math.max(5f, fontSize * 0.45f);
        float slotWidth = iconSize + padding * 2f;
        float slotHeight = padding + iconSize + timerFontSize + padding;
        float startX = tag.screenX + mainLayout.width * 0.5f + 2f + REMEMBERED_SLOT_GAP;
        float topY = tag.boxMinY - ZX_TAG_VERTICAL_GAP - fontSize / 1.5f - 0.75f;
        long now = System.currentTimeMillis();

        for (int i = 0; i < count; i++) {
            float x = startX + i * (slotWidth + REMEMBERED_SLOT_GAP);
            renderer.rect(x, topY, slotWidth, slotHeight, 2f, background);
            String timer = formatRememberedTime(now - tag.remembered.get(i).lastSeen);
            renderer.textCenter(font, x + slotWidth * 0.5f,
                    topY + padding + iconSize + timerFontSize - 1f,
                    timerFontSize, timer, TAG_TEXT_COLOR);
        }

        for (int i = 0; i < count; i++) {
            float x = startX + i * (slotWidth + REMEMBERED_SLOT_GAP) + padding;
            drawZxPreparedItemClipped(context, tag.remembered.get(i).stack,
                    x, topY + padding, iconSize);
        }
    }

    private void drawZxItem(Renderer2D renderer, DrawContext context, FontObject font,
                            CachedTag tag, float fontSize) {
        if (!tag.zxContainerItems.isEmpty()) {
            drawZxShulker(context, tag);
            return;
        }
        String line = appendZxCount(tag.nameText, tag.itemCount);
        float itemFontSize = zxItemFontSize(fontSize, tag.coloredName);
        ZxTextLayout layout = measureZxText(renderer, font, ColorFormat.strip(line), itemFontSize);
        float labelHeight = itemFontSize / 1.5f + 1.5f;
        if (overlapsZxPlayer(new ZxDepthRect(tag.screenX - layout.width * 0.5f - 2f,
                tag.boxMinY - labelHeight, layout.width + 4f, labelHeight))) return;
        drawZxText(renderer, font, line, ColorFormat.strip(line),
                tag.screenX, tag.boxMinY, itemFontSize, ZX_ITEM_BG);
    }

    private float zxItemFontSize(float mainFontSize, boolean colored) {
        float factor = colored && enlargeColoredItems.get() ? 0.86f : 0.76f;
        return Math.max(6f, Math.min(mainFontSize - 0.5f, mainFontSize * factor));
    }

    private void prepareZxStackGroups(List<CachedTag> items, float guiScale) {
        int itemCount = items.size();
        ensureStackUnionCapacity(itemCount);
        stackSpatialBuckets.clear();
        stackGroupsByRoot.clear();
        stackGroupsInOrder.clear();
        stackIndexListPoolCursor = 0;

        float radius = STACK_GROUP_RADIUS / Math.max(1f, guiScale);
        float radiusSquared = radius * radius;
        for (int i = 0; i < itemCount; i++) {
            stackParents[i] = i;
            stackRanks[i] = 0;
            CachedTag item = items.get(i);
            int cellX = MathHelper.floor(item.screenX / radius);
            int cellY = MathHelper.floor(item.screenY / radius);
            for (int offsetY = -1; offsetY <= 1; offsetY++) {
                for (int offsetX = -1; offsetX <= 1; offsetX++) {
                    IntArrayList candidates = stackSpatialBuckets.get(
                            stackCellKey(cellX + offsetX, cellY + offsetY));
                    if (candidates == null) continue;
                    for (int candidateIndex = 0; candidateIndex < candidates.size(); candidateIndex++) {
                        int otherIndex = candidates.getInt(candidateIndex);
                        CachedTag other = items.get(otherIndex);
                        float dx = item.screenX - other.screenX;
                        float dy = item.screenY - other.screenY;
                        if (dx * dx + dy * dy <= radiusSquared) unionStackItems(i, otherIndex);
                    }
                }
            }
            long ownCellKey = stackCellKey(cellX, cellY);
            IntArrayList ownCell = stackSpatialBuckets.get(ownCellKey);
            if (ownCell == null) {
                ownCell = obtainStackIndexList();
                stackSpatialBuckets.put(ownCellKey, ownCell);
            }
            ownCell.add(i);
        }

        for (int i = 0; i < itemCount; i++) {
            int root = findStackRoot(i);
            IntArrayList group = stackGroupsByRoot.get(root);
            if (group == null) {
                group = obtainStackIndexList();
                stackGroupsByRoot.put(root, group);
                stackGroupsInOrder.add(group);
            }
            group.add(i);
        }
    }

    private void drawZxStackedItemGroup(Renderer2D renderer, DrawContext context, FontObject font,
                                        List<CachedTag> items, IntArrayList group,
                                        float fontSize) {
        stackedItemAggregates.clear();
        stackedItemAggregateIndex.clear();
        float centerX = 0f;
        float topY = Float.MAX_VALUE;
        float alpha = 0f;
        for (int groupIndex = 0; groupIndex < group.size(); groupIndex++) {
            CachedTag item = items.get(group.getInt(groupIndex));
            centerX += item.screenX;
            topY = Math.min(topY, item.boxMinY);
            alpha = Math.max(alpha, MathHelper.clamp(item.zxAlpha, 0f, 1f));
            StackedItemAggregate aggregate = stackedItemAggregateIndex.get(item.itemStack);
            if (aggregate == null) {
                int aggregateIndex = stackedItemAggregates.size();
                if (aggregateIndex == stackedItemAggregatePool.size()) {
                    stackedItemAggregatePool.add(new StackedItemAggregate());
                }
                aggregate = stackedItemAggregatePool.get(aggregateIndex);
                aggregate.reset(item.itemStack, item.nameText, item.itemCount, item.coloredName);
                stackedItemAggregates.add(aggregate);
                stackedItemAggregateIndex.put(item.itemStack, aggregate);
            } else {
                aggregate.count += item.itemCount;
                aggregate.colored |= item.coloredName;
            }
        }
        centerX /= group.size();
        stackedItemAggregates.sort((first, second) -> {
            int colorOrder = Boolean.compare(second.colored, first.colored);
            return colorOrder != 0 ? colorOrder : Integer.compare(second.count, first.count);
        });

        float maxWidth = 0f;
        float maxFontSize = zxItemFontSize(fontSize, false);
        int visibleLines = Math.min(STACK_MAX_LINES, stackedItemAggregates.size());
        for (int i = 0; i < visibleLines; i++) {
            StackedItemAggregate aggregate = stackedItemAggregates.get(i);
            float lineFontSize = zxItemFontSize(fontSize, aggregate.colored);
            maxFontSize = Math.max(maxFontSize, lineFontSize);
            String line = appendZxCount(aggregate.nameText, aggregate.count);
            maxWidth = Math.max(maxWidth, measureZxText(renderer, font,
                    ColorFormat.strip(line), lineFontSize).width + 4f);
        }
        int renderedLines = visibleLines + (stackedItemAggregates.size() > visibleLines ? 1 : 0);
        float labelHeight = maxFontSize / 1.5f + 1.5f
                + Math.max(0, renderedLines - 1) * (maxFontSize / 1.5f + 3f);
        if (overlapsZxPlayer(new ZxDepthRect(centerX - maxWidth * 0.5f,
                topY - labelHeight, maxWidth, labelHeight))) return;

        renderer.pushAlpha(alpha);
        try {
            float lineBottom = topY;
            for (int i = 0; i < visibleLines; i++) {
                StackedItemAggregate aggregate = stackedItemAggregates.get(i);
                String line = appendZxCount(aggregate.nameText, aggregate.count);
                float lineFontSize = zxItemFontSize(fontSize, aggregate.colored);
                drawZxText(renderer, font, line, ColorFormat.strip(line),
                        centerX, lineBottom, lineFontSize, ZX_ITEM_BG);
                lineBottom -= lineFontSize / 1.5f + 3f;
            }
            if (stackedItemAggregates.size() > visibleLines) {
                String overflow = ColorFormat.color(175, 180, 188, 255)
                        + "Ещё предметов: " + (stackedItemAggregates.size() - visibleLines);
                drawZxText(renderer, font, overflow, ColorFormat.strip(overflow),
                        centerX, lineBottom, zxItemFontSize(fontSize, false), ZX_ITEM_BG);
            }
        } finally {
            renderer.popAlpha();
        }
    }

    private void drawZxShulker(DrawContext context, CachedTag tag) {
        final int width = 176;
        final int height = 67;
        float panelX = tag.screenX - width / 4f;
        float panelY = tag.boxMaxY + 2f;
        int tint = -1;
        if (tag.itemStack != null && tag.itemStack.getItem() instanceof BlockItem blockItem) {
            tint = 0xFF000000 | blockItem.getBlock().getDefaultMapColor().color;
        }
        org.joml.Matrix3x2fStack matrices = context.getMatrices();
        ZxDepthRect panelRect = new ZxDepthRect(panelX, panelY, width * 0.5f, height * 0.5f);
        prepareZxVisibleRegions(panelRect);
        if (zxDepthRegions.size() == 1 && zxDepthRegions.get(0) == panelRect) {
            matrices.pushMatrix();
            try {
                matrices.translate(panelX, panelY);
                matrices.scale(0.5f, 0.5f);
                context.drawTexture(RenderPipelines.GUI_TEXTURED, ZX_CONTAINER_TEXTURE,
                        0, 0, 0f, 0f, width, height, width, height, tint);
            } finally {
                matrices.popMatrix();
            }
        } else {
        for (ZxDepthRect visible : zxDepthRegions) {
            if (!enableZxScissor(context, visible)) continue;
            try {
                matrices.pushMatrix();
                try {
                    matrices.translate(panelX, panelY);
                    matrices.scale(0.5f, 0.5f);
                    context.drawTexture(RenderPipelines.GUI_TEXTURED, ZX_CONTAINER_TEXTURE,
                            0, 0, 0f, 0f, width, height, width, height, tint);
                } finally {
                    matrices.popMatrix();
                }
            } finally {
                context.disableScissor();
            }
        }
        }
        int x = 7;
        int y = 6;
        for (ItemStack stack : tag.zxContainerItems) {
            if (stack != null && !stack.isEmpty()) {
                float itemX = panelX + (x + 1) * 0.5f;
                float itemY = panelY + (y + 1) * 0.5f;
                drawZxPreparedItemClipped(context, stack, itemX, itemY, 8f);
                drawZxStackOverlayClipped(context, stack, itemX, itemY, 8f);
            }
            x += 18;
            if (x >= 165) {
                y += 18;
                x = 7;
            }
        }
    }

    private void drawZxStackOverlayClipped(DrawContext context, ItemStack stack,
                                           float x, float y, float size) {
        if (stack == null || stack.isEmpty() || size <= 0f) return;
        ZxDepthRect source = new ZxDepthRect(x, y, size, size);
        prepareZxVisibleRegions(source);
        org.joml.Matrix3x2fStack matrices = context.getMatrices();
        if (zxDepthRegions.size() == 1 && zxDepthRegions.get(0) == source) {
            matrices.pushMatrix();
            try {
                matrices.translate(x, y);
                matrices.scale(size / 16f, size / 16f);
                context.drawStackOverlay(mc.textRenderer, stack, 0, 0);
            } finally {
                matrices.popMatrix();
            }
            return;
        }
        for (ZxDepthRect visible : zxDepthRegions) {
            if (!enableZxScissor(context, visible)) continue;
            try {
                matrices.pushMatrix();
                try {
                    matrices.translate(x, y);
                    matrices.scale(size / 16f, size / 16f);
                    context.drawStackOverlay(mc.textRenderer, stack, 0, 0);
                } finally {
                    matrices.popMatrix();
                }
            } finally {
                context.disableScissor();
            }
        }
    }

    private void drawZxTnt(Renderer2D renderer, DrawContext context, FontObject font, CachedTag tag,
                           float fontSize) {
        String text = buildZxTntLine(tag);
        drawZxText(renderer, font, text, ColorFormat.strip(text),
                tag.screenX, tag.boxMinY, fontSize, ZX_TNT_BG);
    }

    private String buildZxTntLine(CachedTag tag) {
        StringBuilder line = new StringBuilder(tag.nameText == null ? "" : tag.nameText);
        if (zxTntTime.get()) {
            line.append(ColorFormat.color(TAG_TEXT_COLOR)).append(" [")
                    .append(ColorFormat.color(TAG_HEALTH_COLOR)).append(tag.zxTntSeconds)
                    .append(ColorFormat.color(TAG_TEXT_COLOR)).append(']');
        }
        return line.toString();
    }

    private void drawTagRect(Renderer2D renderer, float x, float y, float w, float h, CachedTag tag) {
        drawMainPanel(renderer, x, y, w, h, tagBackground(tag), tagAccent(tag));
    }

    private static int tagBackground(CachedTag tag) {
        if (tag.isFriend) return FRIEND_TAG_BG;
        return switch (tag.type) {
            case MOB -> MOB_TAG_BG;
            case ITEM -> ITEM_TAG_BG;
            case TNT -> ZX_TNT_BG;
            case PLAYER -> DEFAULT_TAG_BG;
        };
    }

    private static int tagAccent(CachedTag tag) {
        return tag.isFriend ? FRIEND_TAG_ACCENT : ENEMY_TAG_ACCENT;
    }

    private void drawMainPanel(Renderer2D renderer, float x, float y, float w, float h,
                               int color, int accentColor) {
        drawConfiguredShadow(renderer, x, y, w, h, ROUND);
        renderer.rect(x, y, w, h, ROUND, color);
        if (accentColor != 0) {
            drawSideBrackets(renderer, x, y, w, h, accentColor);
        }
    }

    private void drawConfiguredShadow(Renderer2D renderer, float x, float y,
                                      float w, float h, float rounding) {
        if (shadowMode.is("Нет")) return;

        float offset;
        float blur;
        int alpha;
        if (shadowMode.is("Сильная")) {
            offset = 0.9f;
            blur = 7.5f;
            alpha = 64;
        } else if (shadowMode.is("Нормальная")) {
            offset = 0.7f;
            blur = 5.0f;
            alpha = 23;
        } else {
            offset = 0.45f;
            blur = 2.25f;
            alpha = 14;
        }

        float safeRounding = Math.min(Math.max(0f, rounding), Math.min(w, h) * 0.5f);
        float spread = shadowMode.is("Сильная") ? 0.2f : 0f;
        renderer.shadow(x, y + offset, w, h, safeRounding, blur, spread,
                ColorUtil.getColor(0, 0, 0, alpha));
    }

    private static void drawSideBrackets(Renderer2D renderer, float x, float y, float w, float h, int color) {
        float thickness = 1f;
        float right = x + w - thickness;

        renderer.rect(x, y, thickness, h, 0f, color);
        renderer.rect(right, y, thickness, h, 0f, color);
    }

    private void drawLivingTag(Renderer2D renderer, FontObject font, DrawContext drawContext, CachedTag tag, float guiScale, int vw, int vh) {
        if (style.is("Классический")) {
            drawClassicPillLivingTag(renderer, font, drawContext, tag, guiScale, vw, vh);
            return;
        }

        if (!elementTags.get()) {
            drawHandItems(renderer, font, tag, tag.screenY + 4, guiScale, vw, vh);
            return;
        }

        String full = tag.renderText != null ? tag.renderText : tag.nameText;
        String stripped = tag.strippedRenderText != null ? tag.strippedRenderText : ColorFormat.strip(full);
        TextRenderer.TextMetrics m = renderer.measureText(font, stripped, FONT_SIZE);
        float textW = m.width;
        float textH = m.height;

        float tagW = textW + PAD_H * 2f;
        float tagH = textH + NAME_PAD_V * 2f;
        float tagX = tag.screenX - tagW / 2f;
        float tagY = tag.screenY - tagH + 10f;

        drawTagRect(renderer, tagX, tagY, tagW, tagH, tag);

        float textStartX = tagX + PAD_H;
        float textY = tagY + NAME_PAD_V + textH - 2f;

        renderer.text(font, textStartX, textY, FONT_SIZE, full, TAG_TEXT_COLOR, "l");

        if (elementArmor.get() && !tag.armor.isEmpty()) {
            drawArmorRow(renderer, drawContext, tag, tagY, guiScale, vw, vh);
        }

        float handStart = handsUnderEntity() ? tag.footY + 12 : tagY + tagH;
        drawHandItems(renderer, font, tag, handStart, guiScale, vw, vh);

        if (rememberBonusItems.get() && tag.remembered != null && !tag.remembered.isEmpty()) {
            drawRememberedItems(renderer, drawContext, font, tag, tagX + tagW + REMEMBERED_SLOT_GAP, tagY, guiScale, false);
        }
    }

    private void drawClassicPillLivingTag(Renderer2D renderer, FontObject font, DrawContext drawContext,
                                          CachedTag tag, float guiScale, int vw, int vh) {
        if (!elementTags.get()) {
            float equipmentY = tag.screenY + CLASSIC_ITEM_GAP;
            equipmentY = drawClassicHandItems(renderer, font, tag, equipmentY);
            if (elementArmor.get() && !tag.armor.isEmpty()) {
                drawClassicArmorRow(renderer, drawContext, tag, equipmentY, guiScale, vw, vh);
            }
            return;
        }

        FontObject classicFont = font;
        String strippedName = tag.strippedNameText != null
                ? tag.strippedNameText : ColorFormat.strip(tag.nameText);
        String healthText = tag.showHp
                ? " [" + (tag.health < 0f ? "?" : Integer.toString(Math.round(tag.health))) + "]"
                : "";
        boolean showPing = classicPing.get() && tag.type == TagType.PLAYER && tag.pingMs >= 0;
        String infoText = showPing
                ? " " + tag.pingMs + "ms"
                : " " + Math.max(0, Math.round(tag.distanceMeters)) + "m";
        int infoColor = showPing ? CLASSIC_REF_PING_COLOR : CLASSIC_REF_DISTANCE_COLOR;
        String friendPrefix = tag.isFriend ? "[F] " : "";
        String plainLine = friendPrefix + strippedName + healthText + infoText;
        String coloredName = tag.nameText != null
                ? tag.nameText : ColorFormat.color(TAG_TEXT_COLOR) + strippedName;
        String coloredLine = (tag.isFriend ? friendGradientMark() + " " : "") + coloredName
                + (tag.showHp ? ColorFormat.color(CLASSIC_REF_HEALTH) + healthText : "")
                + ColorFormat.color(infoColor) + infoText;

        TextRenderer.TextMetrics lineMetrics = renderer.measureText(
                classicFont, plainLine, CLASSIC_REF_NAME_FONT_SIZE, -0.12f);
        float tagW = lineMetrics.width + CLASSIC_REF_NAME_PAD_H * 2f;
        float tagH = Math.max(CLASSIC_REF_NAME_MIN_HEIGHT,
                lineMetrics.height + CLASSIC_REF_NAME_PAD_V * 2f);
        float tagX = tag.screenX - tagW * 0.5f;
        float tagY = tag.screenY - tagH;

        drawClassicReferencePill(renderer, tagX, tagY, tagW, tagH);
        renderer.text(classicFont, tagX + CLASSIC_REF_NAME_PAD_H,
                tagY + (tagH - lineMetrics.height) * 0.5f + lineMetrics.height - 2f,
                CLASSIC_REF_NAME_FONT_SIZE, coloredLine, TAG_TEXT_COLOR, -0.12f);

        drawClassicReferenceEquipment(renderer, drawContext, tag, tagY, guiScale);

        float belowEntityY = drawClassicReferencePotionEffects(
                renderer, classicFont, tag, tag.footY + CLASSIC_REF_LAYER_GAP);
        float itemY = handsUnderEntity()
                ? belowEntityY
                : tagY + tagH + CLASSIC_REF_LAYER_GAP;
        if (elementMainhand.get() && tag.mainHand != null && !tag.mainHand.isEmpty()) {
            itemY = drawClassicReferenceItemPill(renderer, classicFont, drawContext,
                    tag.screenX, itemY, tag.mainHand, tag.mainHandName,
                    tag.mainHandStrippedName, guiScale);
        }
        if (elementOffhand.get() && tag.offHand != null && !tag.offHand.isEmpty()) {
            drawClassicReferenceItemPill(renderer, classicFont, drawContext,
                    tag.screenX, itemY, tag.offHand, tag.offHandName,
                    tag.offHandStrippedName, guiScale);
        }
    }

    private float drawClassicReferencePotionEffects(Renderer2D renderer, FontObject font,
                                                     CachedTag tag, float startY) {
        if (tag.potionEffects.isEmpty()) return startY;
        float y = startY;
        for (DeltaUseTracker.TrackedPotionEffect effect : tag.potionEffects) {
            TextRenderer.TextMetrics metrics = renderer.measureText(
                    font, effect.text(), CLASSIC_REF_NAME_FONT_SIZE, -0.12f);
            float width = metrics.width + CLASSIC_REF_NAME_PAD_H * 2f;
            float height = Math.max(CLASSIC_REF_NAME_MIN_HEIGHT,
                    metrics.height + CLASSIC_REF_NAME_PAD_V * 2f);
            float x = tag.screenX - width * 0.5f;
            drawClassicReferencePill(renderer, x, y, width, height);
            renderer.text(font, x + CLASSIC_REF_NAME_PAD_H,
                    y + (height - metrics.height) * 0.5f + metrics.height - 2f,
                    CLASSIC_REF_NAME_FONT_SIZE, effect.text(), effect.color(), -0.12f);
            y += height + CLASSIC_REF_LAYER_GAP;
        }
        return y;
    }

    private FontObject selectedNametagFont() {
        if (nametagFont.is("RealClient")) return FontRegistry.UNBOUNDED;
        return style.is("Классический") ? FontRegistry.SF_SEMI : FontRegistry.SF_MEDIUM;
    }

    private static boolean isInsideRenderViewport(CachedTag tag, int width, int height) {
        if (!Float.isFinite(tag.screenX)
                || tag.screenX < -RENDER_CULL_MARGIN
                || tag.screenX > width + RENDER_CULL_MARGIN) {
            return false;
        }
        boolean headVisible = Float.isFinite(tag.screenY)
                && tag.screenY >= -RENDER_CULL_MARGIN
                && tag.screenY <= height + RENDER_CULL_MARGIN;
        boolean footVisible = Float.isFinite(tag.footY)
                && tag.footY >= -RENDER_CULL_MARGIN
                && tag.footY <= height + RENDER_CULL_MARGIN;
        return headVisible || footVisible;
    }

    private void drawScaledLivingTag(Renderer2D renderer, FontObject font,
                                     DrawContext context, CachedTag tag, float guiScale,
                                     int viewportWidth, int viewportHeight) {
        float scale = nametagScale.get().floatValue();
        if (Math.abs(scale - 1f) < 0.001f) {
            drawLivingTag(renderer, font, context, tag, guiScale, viewportWidth, viewportHeight);
            return;
        }
        float anchorY = style.is("Классический") ? tag.screenY : tag.screenY + 10f;
        float originalFootY = tag.footY;
        if ((handsUnderEntity() || !tag.potionEffects.isEmpty()) && Float.isFinite(originalFootY)) {
            tag.footY = anchorY + (originalFootY - anchorY) / scale;
        }
        pushTagScale(renderer, context, scale, tag.screenX, anchorY, guiScale);
        try {
            drawLivingTag(renderer, font, context, tag, guiScale, viewportWidth, viewportHeight);
        } finally {
            tag.footY = originalFootY;
            popTagScale(renderer, context);
        }
    }

    private void drawScaledItemTag(Renderer2D renderer, FontObject font,
                                   DrawContext context, float guiScale, CachedTag tag) {
        float scale = nametagScale.get().floatValue();
        if (Math.abs(scale - 1f) < 0.001f) {
            drawItemTag(renderer, font, context, guiScale, tag);
            return;
        }
        pushTagScale(renderer, context, scale, tag.screenX, tag.screenY, guiScale);
        try {
            drawItemTag(renderer, font, context, guiScale, tag);
        } finally {
            popTagScale(renderer, context);
        }
    }

    private static void pushTagScale(Renderer2D renderer, DrawContext context,
                                     float scale, float originX, float originY,
                                     float guiScale) {
        renderer.pushScale(scale, originX, originY);
        org.joml.Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        float logicalOriginX = originX / guiScale;
        float logicalOriginY = originY / guiScale;
        matrices.translate(logicalOriginX, logicalOriginY);
        matrices.scale(scale, scale);
        matrices.translate(-logicalOriginX, -logicalOriginY);
    }

    private static void popTagScale(Renderer2D renderer, DrawContext context) {
        context.getMatrices().popMatrix();
        renderer.popScale();
    }

    private void drawClassicReferencePill(Renderer2D renderer, float x, float y,
                                          float w, float h) {
        drawClassicReferenceSurface(renderer, x, y, w, h, Math.min(w, h) * 0.5f);
    }

    private void drawClassicReferenceSurface(Renderer2D renderer, float x, float y,
                                             float w, float h, float rounding) {
        drawConfiguredShadow(renderer, x, y, w, h, rounding);
        renderer.gradient(x, y, w, h, rounding,
                CLASSIC_REF_PANEL_TOP, CLASSIC_REF_PANEL_TOP,
                CLASSIC_REF_PANEL_BOTTOM, CLASSIC_REF_PANEL_BOTTOM);
    }

    private void drawClassicReferenceEquipment(Renderer2D renderer, DrawContext context,
                                                CachedTag tag, float mainTagY, float guiScale) {
        if (tag.type != TagType.PLAYER) return;
        int armorCount = 0;
        if (elementArmor.get()) {
            for (ItemStack armorStack : tag.armorSlots) {
                if (armorStack != null && !armorStack.isEmpty()) armorCount++;
            }
        }
        if (armorCount == 0) return;

        float rowH = CLASSIC_REF_EQUIPMENT_SLOT + CLASSIC_REF_EQUIPMENT_PAD * 2f;
        float armorW = armorCount > 0
                ? CLASSIC_REF_EQUIPMENT_PAD * 2f
                    + armorCount * CLASSIC_REF_EQUIPMENT_SLOT
                    + (armorCount - 1) * CLASSIC_REF_EQUIPMENT_GAP
                : 0f;
        float groupW = armorW;
        float groupX = tag.screenX - groupW * 0.5f;
        float rowY = mainTagY - CLASSIC_REF_LAYER_GAP - rowH;
        float slotY = rowY + CLASSIC_REF_EQUIPMENT_PAD;

        if (armorCount > 0) {
            float armorX = groupX;
            drawClassicReferencePill(renderer, armorX, rowY, armorW, rowH);
            float slotX = armorX + CLASSIC_REF_EQUIPMENT_PAD;
            float dividerY = rowY + 5f;
            float dividerH = rowH - 10f;
            for (int i = 1; i < armorCount; i++) {
                float dividerX = slotX
                        + i * CLASSIC_REF_EQUIPMENT_SLOT
                        + (i - 0.5f) * CLASSIC_REF_EQUIPMENT_GAP
                        - 0.5f;
                renderer.rect(dividerX, dividerY, 1f, dividerH, 0.5f,
                        CLASSIC_REF_EQUIPMENT_DIVIDER);
            }
            for (ItemStack armorStack : tag.armorSlots) {
                if (armorStack == null || armorStack.isEmpty()) continue;
                float iconOffset = (CLASSIC_REF_EQUIPMENT_SLOT - CLASSIC_REF_EQUIPMENT_ICON) * 0.5f;
                drawClassicReferenceItemIcon(context, armorStack,
                        slotX + iconOffset, slotY + iconOffset,
                        CLASSIC_REF_EQUIPMENT_ICON, guiScale);
                if (armorDurability.get()) {
                    drawClassicReferenceDurability(context, armorStack, slotX, slotY, guiScale);
                }
                slotX += CLASSIC_REF_EQUIPMENT_SLOT + CLASSIC_REF_EQUIPMENT_GAP;
            }
        }
    }

    private float drawClassicReferenceItemPill(Renderer2D renderer, FontObject font,
                                               DrawContext context, float centerX, float y,
                                               ItemStack stack, String name, String strippedName,
                                               float guiScale) {
        String plainName = strippedName != null
                ? strippedName : ColorFormat.strip(name != null ? name : stack.getName().getString());
        String coloredName = name != null ? name : RichTextUtil.itemName(stack, 255);
        TextRenderer.TextMetrics metrics = renderer.measureText(
                font, plainName, CLASSIC_REF_ITEM_FONT_SIZE, -0.08f);
        float contentW = CLASSIC_REF_ITEM_ICON_SIZE + CLASSIC_REF_ITEM_ICON_GAP + metrics.width;
        float w = CLASSIC_REF_ITEM_PAD_H * 2f + contentW;
        float h = Math.max(CLASSIC_REF_ITEM_MIN_HEIGHT,
                Math.max(CLASSIC_REF_ITEM_ICON_SIZE, metrics.height)
                        + CLASSIC_REF_ITEM_PAD_V * 2f);
        float x = centerX - w * 0.5f;
        float contentX = x + (w - contentW) * 0.5f;

        drawClassicReferencePill(renderer, x, y, w, h);
        float iconY = y + (h - CLASSIC_REF_ITEM_ICON_SIZE) * 0.5f;
        drawClassicReferenceItemIcon(context, stack, contentX,
                iconY, CLASSIC_REF_ITEM_ICON_SIZE, guiScale);
        renderer.text(font, contentX + CLASSIC_REF_ITEM_ICON_SIZE + CLASSIC_REF_ITEM_ICON_GAP,
                y + (h - metrics.height) * 0.5f + metrics.height - 2f,
                CLASSIC_REF_ITEM_FONT_SIZE, coloredName, TAG_TEXT_COLOR, -0.08f);
        return y + h + CLASSIC_REF_LAYER_GAP;
    }

    private void drawClassicReferenceItemIcon(DrawContext context, ItemStack stack,
                                              float x, float y, float size, float guiScale) {
        if (stack == null || stack.isEmpty()) return;
        org.joml.Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x / guiScale, y / guiScale);
        float scale = size / (16f * guiScale);
        matrices.scale(scale, scale);
        drawPreparedItem(context, stack, 0, 0);
        matrices.popMatrix();
        drawEnchantLabel(context, stack, (x + size * 0.5f) / guiScale, y / guiScale);
    }

    private static void drawClassicReferenceDurability(DrawContext context, ItemStack stack,
                                                       float slotX, float slotY, float guiScale) {
        if (stack == null || stack.isEmpty() || !stack.isItemBarVisible()) return;
        float canvasOffset = (CLASSIC_REF_EQUIPMENT_SLOT - 16f) * 0.5f;
        org.joml.Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate((slotX + canvasOffset) / guiScale,
                (slotY + canvasOffset) / guiScale);
        matrices.scale(1f / guiScale, 1f / guiScale);
        drawDurabilityBar(context, stack);
        matrices.popMatrix();
    }

    private static void drawClassicPanel(Renderer2D renderer, float x, float y, float w, float h) {
        float rounding = Math.min(CLASSIC_PANEL_ROUNDING, h * 0.5f);
        renderer.shadow(x, y + 0.6f, w, h, rounding, 2.2f, 0.25f,
                ColorUtil.getColor(8, 5, 14, 126));
        renderer.rect(x - 0.75f, y - 0.65f, w + 1.5f, h + 1.5f,
                rounding + 0.65f, CLASSIC_PANEL_BACK);
        renderer.gradient(x, y, w, h, rounding,
                CLASSIC_PANEL_FILL_TOP, CLASSIC_PANEL_FILL_TOP,
                CLASSIC_PANEL_FILL_BOTTOM, CLASSIC_PANEL_FILL_BOTTOM);
        renderer.rectOutline(x + 0.2f, y + 0.2f, w - 0.4f, h - 0.4f,
                rounding - 0.2f, CLASSIC_PANEL_OUTLINE, 0.7f);
    }

    private void drawClassicFixedArmorRow(Renderer2D renderer, DrawContext context, CachedTag tag,
                                          float y, float guiScale) {
        float rowW = ARMOR_SLOTS.length * CLASSIC_INLINE_ICON_SIZE
                + (ARMOR_SLOTS.length - 1) * CLASSIC_INLINE_ICON_GAP;
        float x = tag.screenX - rowW * 0.5f;
        for (ItemStack stack : tag.armorSlots) {
            drawClassicArmorSlot(renderer, context, stack, x, y, guiScale);
            x += CLASSIC_INLINE_ICON_SIZE + CLASSIC_INLINE_ICON_GAP;
        }
    }

    private void drawClassicArmorSlot(Renderer2D renderer, DrawContext context, ItemStack stack,
                                      float x, float y, float guiScale) {
        if (stack == null || stack.isEmpty()) {
            drawClassicArmorOverlay(context, "X", x,
                    y + (CLASSIC_INLINE_ICON_SIZE - 8f) * 0.5f,
                    8f, CLASSIC_EMPTY_ARMOR, guiScale);
            return;
        }

        org.joml.Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x / guiScale, y / guiScale);
        float scale = CLASSIC_INLINE_ICON_SIZE / (16f * guiScale);
        matrices.scale(scale, scale);
        drawPreparedItem(context, stack, 0, 0);
        matrices.popMatrix();

        if (armorDurability.get()) {
            int percent = armorDurabilityPercent(stack);
            int color = interpolateColor(ColorUtil.getColor(255, 65, 72, 255),
                    ColorUtil.getColor(118, 255, 120, 255), percent / 100f);
            drawClassicArmorOverlay(context, ARMOR_DURABILITY_CACHE[percent],
                    x, y + CLASSIC_INLINE_ICON_SIZE - 7f, 7f, color, guiScale);
        }
    }

    private void drawClassicArmorOverlay(DrawContext context, String text, float slotX, float textY,
                                         float screenTextHeight, int color, float guiScale) {
        net.minecraft.client.font.TextRenderer vanillaFont = mc.textRenderer;
        float textScale = screenTextHeight / (9f * guiScale);
        float screenTextWidth = vanillaFont.getWidth(text) * screenTextHeight / 9f;
        org.joml.Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate((slotX + (CLASSIC_INLINE_ICON_SIZE - screenTextWidth) * 0.5f) / guiScale,
                textY / guiScale);
        matrices.scale(textScale, textScale);
        context.drawText(vanillaFont, text, 0, 0, color, true);
        matrices.popMatrix();
    }

    private static int armorDurabilityPercent(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.isDamageable() || stack.getMaxDamage() <= 0) return 100;
        int remaining = stack.getMaxDamage() - stack.getDamage();
        return MathHelper.clamp(Math.round(remaining * 100f / stack.getMaxDamage()), 0, 100);
    }

    private static void drawClassicHealthBadge(Renderer2D renderer, FontObject font,
                                               CachedTag tag, float centerX, float centerY) {
        float radius = CLASSIC_HP_BADGE_SIZE * 0.5f;
        float healthRatio = tag.maxHealth <= 0f ? 1f
                : MathHelper.clamp(tag.health / tag.maxHealth, 0f, 1f);
        int themeColor = ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), 245);
        int ringColor = interpolateColor(CLASSIC_HP_DANGER, themeColor, healthRatio);
        renderer.circle(centerX + 0.65f, centerY + 0.65f, radius + 0.4f, 0f, 1f, CLASSIC_PANEL_SHADOW);
        renderer.circle(centerX, centerY, radius, 0f, 1f, ringColor);
        renderer.circle(centerX, centerY, radius - 1.7f, 0f, 1f, CLASSIC_HP_INNER);

        String hpText = tag.health < 0f ? "?" : Integer.toString(Math.round(tag.health));
        TextRenderer.TextMetrics hpMetrics = renderer.measureText(font, hpText, CLASSIC_HP_FONT_SIZE);
        renderer.text(font, centerX - hpMetrics.width * 0.5f,
                centerY + hpMetrics.height * 0.5f - 1.35f,
                CLASSIC_HP_FONT_SIZE, hpText, CLASSIC_HP_TEXT, "l");
    }

    private void drawClassicLivingTag(Renderer2D renderer, FontObject font, DrawContext drawContext, CachedTag tag, float guiScale, int vw, int vh) {
        float tagX = tag.screenX;
        float tagY = tag.screenY;
        float tagW = 0f;
        float tagH = 0f;

        if (elementTags.get()) {
            String strippedName = tag.strippedNameText != null ? tag.strippedNameText : ColorFormat.strip(tag.nameText);
            TextRenderer.TextMetrics metrics = renderer.measureText(font, strippedName, CLASSIC_FONT_SIZE);
            String hpText = tag.showHp ? Integer.toString(Math.round(tag.health)) : "";
            float hpW = tag.showHp
                    ? 4f + CLASSIC_HEART_WIDTH + 3f + renderer.measureText(font, hpText, CLASSIC_FONT_SIZE).width
                    : 0f;
            tagW = metrics.width + hpW + CLASSIC_PAD_H * 2f;
            tagH = metrics.height + CLASSIC_PAD_V * 2f;
            tagX = tag.screenX - tagW / 2f;
            tagY = tag.screenY - tagH;

            drawMainPanel(renderer, tagX, tagY, tagW, tagH, tagBackground(tag), tagAccent(tag));

            renderer.pushClipRect(tagX, tagY, tagW, tagH);
            renderer.text(font, tagX + CLASSIC_PAD_H, tagY + CLASSIC_PAD_V + metrics.height - 2f,
                    CLASSIC_FONT_SIZE, tag.nameText, TAG_TEXT_COLOR, "l");
            if (tag.showHp) {
                float hpX = tagX + CLASSIC_PAD_H + metrics.width + 4f;
                drawClassicHeart(renderer, hpX + CLASSIC_HEART_WIDTH * 0.5f, tagY + tagH * 0.5f);
                renderer.text(font, hpX + CLASSIC_HEART_WIDTH + 3f, tagY + CLASSIC_PAD_V + metrics.height - 2f,
                        CLASSIC_FONT_SIZE, hpText, TAG_TEXT_COLOR, "l");
            }
            renderer.popClipRect();
        }

        float equipmentY;
        if (handsUnderEntity()) {
            equipmentY = tag.footY + CLASSIC_ITEM_GAP;
        } else {
            equipmentY = elementTags.get() ? tagY + tagH + CLASSIC_ITEM_GAP : tag.screenY + CLASSIC_ITEM_GAP;
        }
        equipmentY = drawClassicHandItems(renderer, font, tag, equipmentY);
        if (elementArmor.get() && !tag.armor.isEmpty()) {
            drawClassicArmorRow(renderer, drawContext, tag, equipmentY, guiScale, vw, vh);
        }

        if (elementTags.get() && rememberBonusItems.get() && tag.remembered != null && !tag.remembered.isEmpty()) {
            drawRememberedItems(renderer, drawContext, font, tag, tagX + tagW + REMEMBERED_SLOT_GAP, tagY, guiScale, true);
        }
    }

    private void drawClassicHeart(Renderer2D renderer, float centerX, float centerY) {

        int color = TAG_HEALTH_COLOR;
        renderer.circle(centerX - 1.8f, centerY - 1.4f, 2.15f, 0f, 1f, color);
        renderer.circle(centerX + 1.8f, centerY - 1.4f, 2.15f, 0f, 1f, color);
        renderer.rect(centerX - 3.7f, centerY - 1.4f, 7.4f, 3.0f, 0f, color);
        renderer.rect(centerX - 1.75f, centerY + 1.2f, 3.5f, 2.0f, 0f, color);
    }

    private float drawClassicHandItemsAbove(Renderer2D renderer, FontObject font, DrawContext context,
                                            CachedTag tag, float bottomY, float guiScale) {
        if (tag.type == TagType.ITEM) return bottomY;
        float cursorY = bottomY;
        if (elementMainhand.get() && tag.mainHand != null && !tag.mainHand.isEmpty()) {
            cursorY = drawClassicHandNameAbove(renderer, font, context, tag.mainHand,
                    tag.mainHandName, tag.mainHandStrippedName, tag, cursorY, guiScale);
        }
        if (elementOffhand.get() && tag.offHand != null && !tag.offHand.isEmpty()) {
            cursorY = drawClassicHandNameAbove(renderer, font, context, tag.offHand,
                    tag.offHandName, tag.offHandStrippedName, tag, cursorY, guiScale);
        }
        return cursorY;
    }

    private float drawClassicHandNameAbove(Renderer2D renderer, FontObject font, DrawContext context,
                                           ItemStack stack, String name, String strippedName, CachedTag tag,
                                           float bottomY, float guiScale) {
        if (name == null || strippedName == null) return bottomY;
        TextRenderer.TextMetrics metrics = renderer.measureText(font, strippedName, CLASSIC_HAND_NAME_FONT_SIZE);
        float w = CLASSIC_PAD_H * 2f + CLASSIC_HAND_ICON_SIZE + CLASSIC_HAND_ICON_GAP + metrics.width;
        float h = Math.max(CLASSIC_HAND_ICON_SIZE, metrics.height) + CLASSIC_HAND_NAME_PAD_V * 2f;
        float y = bottomY - h;
        float x = tag.screenX - w * 0.5f;
        drawClassicPanel(renderer, x, y, w, h);

        org.joml.Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate((x + CLASSIC_PAD_H) / guiScale,
                (y + (h - CLASSIC_HAND_ICON_SIZE) * 0.5f) / guiScale);
        float iconScale = CLASSIC_HAND_ICON_SIZE / (16f * guiScale);
        matrices.scale(iconScale, iconScale);
        drawPreparedItem(context, stack, 0, 0);
        matrices.popMatrix();

        renderer.pushClipRect(x, y, w, h);
        renderer.text(font, x + CLASSIC_PAD_H + CLASSIC_HAND_ICON_SIZE + CLASSIC_HAND_ICON_GAP,
                y + (h - metrics.height) * 0.5f + metrics.height - 2f,
                CLASSIC_HAND_NAME_FONT_SIZE, name, TAG_TEXT_COLOR, "l");
        renderer.popClipRect();
        return y - CLASSIC_ITEM_GAP;
    }

    private float drawClassicHandItems(Renderer2D renderer, FontObject font, CachedTag tag, float y) {
        if (tag.type == TagType.ITEM) return y;
        if (elementMainhand.get() && tag.mainHand != null && !tag.mainHand.isEmpty()) {
            y = drawClassicHandName(renderer, font, tag,
                    tag.mainHandName, tag.mainHandStrippedName, y);
        }
        if (elementOffhand.get() && tag.offHand != null && !tag.offHand.isEmpty()) {
            y = drawClassicHandName(renderer, font, tag,
                    tag.offHandName, tag.offHandStrippedName, y);
        }
        return y;
    }

    private float drawClassicHandName(Renderer2D renderer, FontObject font, CachedTag tag,
                                      String name, String strippedName, float y) {
        if (name == null || strippedName == null) return y;
        TextRenderer.TextMetrics metrics = renderer.measureText(font, strippedName, CLASSIC_HAND_NAME_FONT_SIZE);
        float w = metrics.width + CLASSIC_PAD_H * 2f;
        float h = metrics.height + CLASSIC_HAND_NAME_PAD_V * 2f;
        float x = tag.screenX - w / 2f;
        drawClassicPanel(renderer, x, y, w, h);
        renderer.pushClipRect(x, y, w, h);
        renderer.text(font, x + CLASSIC_PAD_H,
                y + (h - metrics.height) * 0.5f + metrics.height - 2f,
                CLASSIC_HAND_NAME_FONT_SIZE, name, TAG_TEXT_COLOR, "l");
        renderer.popClipRect();
        return y + h + CLASSIC_ITEM_GAP;
    }

    private void drawClassicArmorRow(Renderer2D renderer, DrawContext drawContext, CachedTag tag, float y, float guiScale, int vw, int vh) {
        if (tag.screenX < -50 || tag.screenX > vw + 50 || y < -50 || y > vh + 50) return;
        int count = tag.armor.size();
        float iconPx = 16f;
        float gap = 2f;
        float rowW = count * iconPx + (count - 1) * gap;

        float scale = iconPx / (16f * guiScale);
        float rowLeft = tag.screenX - rowW / 2f;
        org.joml.Matrix3x2fStack matrices = drawContext.getMatrices();
        for (int i = 0; i < count; i++) {
            matrices.pushMatrix();
            matrices.translate((rowLeft + i * (iconPx + gap)) / guiScale, y / guiScale);
            matrices.scale(scale, scale);
            drawPreparedItem(drawContext, tag.armor.get(i), 0, 0);
            if (armorDurability.get()) drawDurabilityBar(drawContext, tag.armor.get(i));
            matrices.popMatrix();
            drawEnchantLabel(drawContext, tag.armor.get(i), (rowLeft + i * (iconPx + gap) + iconPx * 0.5f) / guiScale, y / guiScale);
        }
    }

    private void drawArmorRow(Renderer2D renderer, DrawContext drawContext, CachedTag tag, float tagY, float guiScale, int vw, int vh) {
        if (tag.screenX < -50 || tag.screenX > vw + 50 || tagY < -50 || tagY > vh + 50) return;

        int count = tag.armor.size();
        if (count == 0) return;

        float iconPx = ARMOR_ICON_SIZE;
        float spacing = iconPx + ARMOR_ICON_GAP;
        float rowW = count * iconPx + (count - 1) * ARMOR_ICON_GAP;
        float rowLeft = Math.round(tag.screenX - rowW / 2f);
        float slotTop = Math.round(tagY - ITEM_ROW_GAP - iconPx);
        float s = iconPx / (16f * guiScale);
        org.joml.Matrix3x2fStack matrices = drawContext.getMatrices();
        for (int i = 0; i < count; i++) {
            float slotLeft = rowLeft + i * spacing;
            matrices.pushMatrix();
            matrices.translate(slotLeft / guiScale, slotTop / guiScale);
            matrices.scale(s, s);
            drawPreparedItem(drawContext, tag.armor.get(i), 0, 0);
            if (armorDurability.get()) drawDurabilityBar(drawContext, tag.armor.get(i));
            matrices.popMatrix();
            drawEnchantLabel(drawContext, tag.armor.get(i), (slotLeft + iconPx * 0.5f) / guiScale, slotTop / guiScale);
        }
    }

    private void drawRememberedItems(Renderer2D renderer, DrawContext drawContext, FontObject font,
                                     CachedTag tag, float startX, float topY, float guiScale,
                                     boolean classicBackground) {
        List<RememberedItem> items = tag.remembered;
        if (items == null || items.isEmpty()) return;
        long now = System.currentTimeMillis();

        float iconPx = REMEMBERED_ICON_PX;
        float pad = REMEMBERED_SLOT_PAD;
        float timerFont = REMEMBERED_TIMER_FONT;
        float slotW = classicBackground ? iconPx + pad * 2f : iconPx + 2f;
        int count = Math.min(items.size(), REMEMBERED_MAX);

        for (int i = 0; i < count; i++) {
            RememberedItem it = items.get(i);
            float sx = startX + i * (slotW + REMEMBERED_SLOT_GAP);
            if (classicBackground) {
                float slotH = pad + iconPx + 2f + timerFont + pad;
                drawMainPanel(renderer, sx, topY, slotW, slotH,
                        tag.isFriend ? CLASSIC_REMEMBERED_FRIEND_BG : CLASSIC_REMEMBERED_DEFAULT_BG,
                        tagAccent(tag));
            }
            String timer = formatRememberedTime(now - it.lastSeen);
            float timerY = classicBackground
                    ? topY + pad + iconPx + 2f + timerFont - 3f
                    : topY + iconPx + timerFont - 2f;
            renderer.textCenter(font, sx + slotW / 2f, timerY, timerFont, timer, TAG_TEXT_COLOR);
        }

        org.joml.Matrix3x2fStack matrices = drawContext.getMatrices();
        float s = iconPx / (16f * guiScale);
        for (int i = 0; i < count; i++) {
            RememberedItem it = items.get(i);
            float sx = startX + i * (slotW + REMEMBERED_SLOT_GAP);
            float iconOffset = classicBackground ? pad : 1f;
            float iconX = classicBackground ? sx + iconOffset : Math.round(sx + iconOffset);
            float iconY = classicBackground ? topY + iconOffset : Math.round(topY + iconOffset);
            matrices.pushMatrix();
            matrices.translate(iconX / guiScale, iconY / guiScale);
            matrices.scale(s, s);
            drawPreparedItem(drawContext, it.stack, 0, 0);
            matrices.popMatrix();
        }
    }

    private boolean isRememberableBonusItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.isOf(Items.TOTEM_OF_UNDYING)) {
            return stack.hasGlint() || stack.hasEnchantments();
        }
        if (stack.isOf(Items.PLAYER_HEAD)) {
            return stack.hasGlint() || stack.hasEnchantments()
                    || stack.get(DataComponentTypes.CUSTOM_NAME) != null
                    || stack.get(DataComponentTypes.LORE) != null;
        }
        return false;
    }

    private String getRememberedItemKey(ItemStack stack) {
        Identifier id = Registries.ITEM.getId(stack.getItem());
        return id + "|" + String.valueOf(stack.getComponentChanges());
    }

    private void updateRememberedItems(PlayerEntity player, long now) {
        rememberHeldItem(player, player.getMainHandStack(), now);
        rememberHeldItem(player, player.getOffHandStack(), now);
    }

    private void rememberHeldItem(PlayerEntity player, ItemStack stack, long now) {
        if (!isRememberableBonusItem(stack)) return;
        UUID uuid = player.getUuid();
        String key = getRememberedItemKey(stack);
        List<RememberedItem> items = rememberedItems.computeIfAbsent(uuid, k -> new ArrayList<>(REMEMBERED_MAX + 1));
        for (int index = 0; index < items.size(); index++) {
            RememberedItem it = items.get(index);
            if (it.key.equals(key)) {
                if (it.stack.getCount() != stack.getCount()) it.stack = stack.copy();
                it.lastSeen = now;
                if (index != 0) {
                    items.remove(index);
                    items.add(0, it);
                }
                return;
            }
        }
        items.add(0, new RememberedItem(key, stack.copy(), now));
        while (items.size() > REMEMBERED_MAX) items.remove(items.size() - 1);
    }

    private void cleanupRememberedItems(long now) {
        Iterator<Map.Entry<UUID, List<RememberedItem>>> it = rememberedItems.entrySet().iterator();
        while (it.hasNext()) {
            List<RememberedItem> items = it.next().getValue();
            for (int i = items.size() - 1; i >= 0; i--) {
                if (now - items.get(i).lastSeen >= REMEMBERED_LIFETIME_MS) items.remove(i);
            }
            if (items.isEmpty()) it.remove();
        }
    }

    private String formatRememberedTime(long elapsedMs) {
        long totalSeconds = Math.max(0L, Math.min(REMEMBERED_LIFETIME_MS / 1000L, elapsedMs / 1000L));
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;
        return minutes + ":" + (seconds < 10L ? "0" : "") + seconds;
    }

    private boolean matchesTarget(Entity entity) {
        if (entity instanceof CustomPetEntity) return false;
        if (entity instanceof PlayerEntity) {
            return entity == mc.player ? targetSelf.get() : targetPlayers.get();
        }
        if (entity instanceof ItemEntity) return targetItems.get();
        if (entity instanceof AnimalEntity || entity instanceof WaterAnimalEntity) return targetAnimals.get();
        if (entity instanceof MobEntity) return targetMobs.get();
        return false;
    }

    private boolean matchesFrameTarget(Entity entity, boolean players, boolean mobs,
                                       boolean animals, boolean items, boolean self) {
        if (entity instanceof CustomPetEntity) return false;
        if (entity instanceof PlayerEntity) return entity == mc.player ? self : players;
        if (entity instanceof ItemEntity) return items;
        if (entity instanceof AnimalEntity || entity instanceof WaterAnimalEntity) return animals;
        return entity instanceof MobEntity && mobs;
    }

    private static boolean isNaked(PlayerEntity player) {
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            if (!player.getEquippedStack(slot).isEmpty()) return false;
        }
        return true;
    }

    private EntityTextCache getEntityTextCache(LivingEntity living) {
        int id = living.getId();
        EntityTextCache cache = entityTextCache.get(id);
        if (cache == null) {
            cache = new EntityTextCache();
            cache.resetFor(living);
            entityTextCache.put(id, cache);
        } else if (cache.entity != living) {

            cache.resetFor(living);
        }
        cache.lastSeenGeneration = textCacheGeneration;
        return cache;
    }

    private ItemTextCache getItemTextCache(ItemEntity itemEntity, ItemStack stack) {
        int id = itemEntity.getId();
        ItemTextCache cache = itemTextCache.get(id);
        if (cache == null) {
            cache = new ItemTextCache();
            cache.resetFor(itemEntity);
            itemTextCache.put(id, cache);
        } else if (cache.entity != itemEntity) {
            cache.resetFor(itemEntity);
        }

        cache.lastSeenGeneration = textCacheGeneration;
        if (cache.nameText == null || !ItemStack.areItemsAndComponentsEqual(cache.stackSnapshot, stack)) {
            cache.stackSnapshot = stack.copy();
            cache.nameText = RichTextUtil.itemName(stack, 255);
            cache.strippedNameText = ColorFormat.strip(cache.nameText);
            cache.coloredName = hasColoredText(cache.nameText);
            cache.lineText = null;
            cache.strippedLineText = null;
            cache.lineCount = Integer.MIN_VALUE;
            cache.containerItems.clear();
            ContainerComponent container = stack.getOrDefault(
                    DataComponentTypes.CONTAINER, ContainerComponent.DEFAULT);
            container.stream().forEach(cache.containerItems::add);
        }
        return cache;
    }

    private float resolveNametagHealth(LivingEntity living, EntityTextCache cache, float localHealth) {
        // ScoreboardHealth module removed: nametags show the entity's own health.
        return localHealth;
    }

    private float resolveZxHealth(PlayerEntity player) {
        float health = player.getHealth()
                + player.getAbsorptionAmount();
        if (player != mc.player) {
            if ("FunTime".equals(zxServerKind) || "ReallyWorld".equals(zxServerKind)) {
                try {
                    ScoreboardObjective objective = mc.world.getScoreboard()
                            .getObjectiveForSlot(ScoreboardDisplaySlot.BELOW_NAME);
                    if (objective != null) {
                        ReadableScoreboardScore score = mc.world.getScoreboard().getScore(player, objective);
                        if (score != null) {
                            Text formatted = ReadableScoreboardScore.getFormattedScore(
                                    score, objective.getNumberFormatOr(StyledNumberFormat.EMPTY));
                            health = Float.parseFloat(ColorFormat.strip(formatted.getString()));
                        }
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return MathHelper.clamp(health, 0f, player.getMaxHealth()
                + player.getMaxAbsorption());
    }

    private String detectZxServerKind() {
        String address = mc.getCurrentServerEntry() == null
                || mc.getCurrentServerEntry().address == null
                ? "" : mc.getCurrentServerEntry().address.toLowerCase(java.util.Locale.ROOT);
        String brand = mc.getNetworkHandler() == null || mc.getNetworkHandler().getBrand() == null
                ? "" : net.minecraft.util.StringHelper.stripTextFormat(
                        mc.getNetworkHandler().getBrand()).toLowerCase(java.util.Locale.ROOT);
        if (brand.contains("botfilter")) return "FunTime";
        if (address.contains("funtime") || address.contains("skytime")
                || address.contains("space-times") || address.contains("funsky")) return "CopyTime";
        if (address.contains("reallyworld")) return "ReallyWorld";
        return "Vanilla";
    }

    private static String resolvePlainName(LivingEntity living, EntityTextCache cache) {
        Text current = living.getName();
        if (cache.baseNameSnapshot == null || !cache.baseNameSnapshot.equals(current)) {
            cache.baseNameSnapshot = current.copy();
            cache.plainName = current.getString();
        }
        return cache.plainName;
    }

    private String resolveColorName(LivingEntity living, boolean isPlayer, String plainName,
                                    EntityTextCache cache) {
        Text display = resolvePlayerDisplayName(living, isPlayer, plainName);

        boolean dynamicProtection = isPlayer && NameProtect.isEnabled();
        if (!dynamicProtection && cache.displayNameSnapshot != null
                && cache.displayNameSnapshot.equals(display) && cache.colorName != null) {
            return cache.colorName;
        }

        String resolved = buildColorName(living, isPlayer, display, plainName);
        if (!dynamicProtection) cache.displayNameSnapshot = display.copy();
        else cache.displayNameSnapshot = null;
        if (!resolved.equals(cache.colorName)) {
            cache.colorName = resolved;
            cache.strippedName = ColorFormat.strip(resolved);
            cache.fullText = null;
        }
        return cache.colorName;
    }

    private Text resolvePlayerDisplayName(LivingEntity living, boolean isPlayer, String plainName) {
        Text best = living.getDisplayName();
        if (!isPlayer || !(living instanceof PlayerEntity player) || mc.getNetworkHandler() == null) {
            return best;
        }

        if (player.getScoreboardTeam() != null) {
            Text teamName = player.getScoreboardTeam().decorateName(player.getName());
            if (isRicherPlayerName(teamName, best, plainName)) best = teamName;
        }

        var entry = mc.getNetworkHandler().getPlayerListEntry(player.getUuid());
        if (entry != null && entry.getDisplayName() != null
                && isRicherPlayerName(entry.getDisplayName(), best, plainName)) {
            best = entry.getDisplayName();
        }
        return best;
    }

    private static boolean isRicherPlayerName(Text candidate, Text current, String plainName) {
        if (candidate == null) return false;
        String candidateText = normalizeVisibleSpacing(candidate.getString());
        if (candidateText.isEmpty()) return false;

        String scoreboardName = plainName == null ? "" : normalizeVisibleSpacing(plainName);
        if (!scoreboardName.isEmpty() && !candidateText.contains(scoreboardName)) return false;

        String currentText = current == null
                ? "" : normalizeVisibleSpacing(current.getString());
        return candidateText.length() > currentText.length();
    }

    private static String buildColorName(LivingEntity living, boolean isPlayer, Text display, String plainName) {
        String raw = RichTextUtil.toColorFormat(display, 0xFFFFFF, 255);
        if (isPlayer && NameProtect.isEnabled()) {
            String profile = living instanceof PlayerEntity p && p.getGameProfile() != null ? p.getGameProfile().name() : null;
            String scoreboard = living.getNameForScoreboard();
            String fake = NameProtect.getReplaced(plainName);
            if (profile != null && !profile.isEmpty()) raw = raw.replace(profile, NameProtect.getReplaced(profile));
            if (scoreboard != null && !scoreboard.isEmpty()) raw = raw.replace(scoreboard, NameProtect.getReplaced(scoreboard));
            if (plainName != null && !plainName.isEmpty()) raw = raw.replace(plainName, fake);
        }
        raw = normalizeVisibleSpacing(raw);
        if (ColorFormat.strip(raw).isEmpty()) {
            String fallback = isPlayer ? NameProtect.getReplaced(plainName) : plainName;
            return ColorFormat.color(TAG_TEXT_COLOR) + normalizeVisibleSpacing(fallback);
        }
        return raw;
    }

    private static String normalizeVisibleSpacing(String text) {
        if (text == null || text.isEmpty()) return "";
        StringBuilder normalized = new StringBuilder(text.length());
        boolean hasVisibleText = false;
        boolean pendingSpace = false;

        for (int i = 0; i < text.length();) {
            if (text.startsWith("${", i)) {
                int tokenEnd = text.indexOf('}', i + 2);
                if (tokenEnd >= 0) {
                    normalized.append(text, i, tokenEnd + 1);
                    i = tokenEnd + 1;
                    continue;
                }
            }

            char c = text.charAt(i++);
            if (Character.isWhitespace(c) || c == '\u00A0') {
                if (hasVisibleText) pendingSpace = true;
                continue;
            }
            if (pendingSpace) {
                normalized.append(' ');
                pendingSpace = false;
            }
            normalized.append(c);
            hasVisibleText = true;
        }
        return normalized.toString();
    }

    private static boolean hasColoredText(String text) {
        if (text == null || text.isEmpty()) return false;
        java.util.regex.Matcher matcher = ColorFormat.PATTERN.matcher(text);
        while (matcher.find()) {
            if (matcher.group(2) == null || matcher.group(3) == null || matcher.group(4) == null) continue;
            int red = Integer.parseInt(matcher.group(2));
            int green = Integer.parseInt(matcher.group(3));
            int blue = Integer.parseInt(matcher.group(4));
            if (red != green || green != blue) return true;
        }
        return false;
    }

    private static boolean isNearViewport(float x, float y, int width, int height) {
        return Float.isFinite(x) && Float.isFinite(y)
                && x >= -PROJECTION_CULL_MARGIN && x <= width + PROJECTION_CULL_MARGIN
                && y >= -PROJECTION_CULL_MARGIN && y <= height + PROJECTION_CULL_MARGIN;
    }

    private static void updateFullText(EntityTextCache cache, String colorName, String hpText,
                                       boolean showHp, boolean friend, float health, float maxHealth) {
        int healthColor = showHp
                ? (friend ? friendHealthColor(health, maxHealth) : TAG_HEALTH_COLOR) : 0;
        if (cache.fullText != null && colorName.equals(cache.fullNameKey)
                && hpText.equals(cache.fullHpKey) && showHp == cache.fullShowHp
                && friend == cache.fullFriend && healthColor == cache.fullHealthColor) {
            return;
        }
        String hpPart = showHp ? " " + ColorFormat.color(healthColor) + hpText : "";
        String friendPart = friend ? friendGradientMark() + " " : "";
        cache.fullText = friendPart + colorName + hpPart;
        cache.strippedFullText = (friend ? "[F] " : "") + cache.strippedName
                + (showHp ? " " + hpText : "");
        cache.fullNameKey = colorName;
        cache.fullHpKey = hpText;
        cache.fullShowHp = showHp;
        cache.fullFriend = friend;
        cache.fullHealthColor = healthColor;
    }

    private void advancePreparedItemCache() {
        if (++preparedItemGeneration <= 0) {
            preparedItems.clear();
            preparedItemsByIdentity.clear();
            preparedItemGeneration = 1;
            return;
        }
        long worldTick = mc.world == null ? Long.MIN_VALUE : mc.world.getTime();
        if (preparedItemIdentityTick != worldTick) {
            preparedItemsByIdentity.clear();
            preparedItemIdentityTick = worldTick;
        }
        if ((preparedItemGeneration & 127) != 0) return;
        Iterator<PreparedItem> iterator = preparedItems.values().iterator();
        while (iterator.hasNext()) {
            PreparedItem prepared = iterator.next();
            if (prepared == null || preparedItemGeneration - prepared.lastUsedGeneration > 256) {
                iterator.remove();
            }
        }
    }

    private void drawPreparedItem(DrawContext context, ItemStack stack, int x, int y) {
        if (stack == null || stack.isEmpty()) return;
        PreparedItem prepared = preparedItemsByIdentity.get(stack);
        if (prepared == null) prepared = preparedItems.get(stack);
        if (prepared == null) {
            if (preparedItems.size() >= PREPARED_ITEM_CACHE_MAX) {
                Iterator<PreparedItem> iterator = preparedItems.values().iterator();
                while (iterator.hasNext()) {
                    PreparedItem candidate = iterator.next();
                    if (preparedItemGeneration - candidate.lastUsedGeneration > 32) iterator.remove();
                }
                if (preparedItems.size() >= PREPARED_ITEM_CACHE_MAX) {
                    preparedItems.clear();
                    preparedItemsByIdentity.clear();
                }
            }
            prepared = new PreparedItem();
            prepared.source = stack.copy();
            prepared.debugName = stack.getItem().getName().toString();
            preparedItems.put(prepared.source, prepared);
        }
        preparedItemsByIdentity.put(stack, prepared);
        prepared.lastUsedGeneration = preparedItemGeneration;

        if (prepared.state == null
                || (prepared.animated && prepared.preparedGeneration != preparedItemGeneration)) {
            KeyedItemRenderState nextState = new KeyedItemRenderState();
            ItemModelManager itemModels = mc.getItemModelManager();
            itemModels.clearAndUpdate(nextState, stack, ItemDisplayContext.GUI,
                    mc.world, mc.player, 0);
            prepared.state = nextState;
            prepared.animated = nextState.isAnimated();
            prepared.preparedGeneration = preparedItemGeneration;
        }

        DrawContextAccessor accessor = (DrawContextAccessor) context;
        accessor.getState().addItem(new ItemGuiElementRenderState(
                prepared.debugName, new Matrix3x2f(context.getMatrices()),
                prepared.state, x, y,
                ((ScissorStackAccessor) accessor.getScissorStack()).realclient$peekLast()));
    }

    private void drawItemTagIcon(DrawContext context, ItemStack stack, float x, float y, float guiScale) {
        drawItemTagIcon(context, stack, x, y, guiScale, ITEM_TAG_ICON_SIZE);
    }

    private void drawItemTagIcon(DrawContext context, ItemStack stack, float x, float y,
                                 float guiScale, float iconSize) {
        if (stack == null || stack.isEmpty()) return;
        org.joml.Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x / guiScale, y / guiScale);
        float iconScale = iconSize / (16f * guiScale);
        matrices.scale(iconScale, iconScale);
        drawPreparedItem(context, stack, 0, 0);
        matrices.popMatrix();
    }

    private void drawItemTag(Renderer2D renderer, FontObject font, DrawContext drawContext,
                             float guiScale, CachedTag tag) {
        String name = tag.renderText;
        String stripped = tag.strippedRenderText;
        boolean enlarged = enlargeColoredItems.get() && tag.coloredName;
        float fontSize = enlarged ? COLORED_ITEM_FONT_SIZE : ITEM_FONT_SIZE;
        float iconSize = enlarged ? COLORED_ITEM_ICON_SIZE : ITEM_TAG_ICON_SIZE;
        float extraWidth = enlarged ? COLORED_ITEM_EXTRA_WIDTH : 0f;
        TextRenderer.TextMetrics m = renderer.measureText(font, stripped, fontSize);
        float contentXPadding = ITEM_LABEL_PAD_H + extraWidth * 0.5f;
        float tagW = m.width + ITEM_TAG_ICON_GAP + iconSize
                + contentXPadding * 2f;
        float tagH = Math.max(m.height, iconSize) + ITEM_LABEL_PAD_V * 2f;
        float tagX = tag.screenX - tagW / 2f;
        float tagY = tag.screenY - tagH;
        renderer.text(font, tagX + contentXPadding + iconSize + ITEM_TAG_ICON_GAP,
                tagY + (tagH - m.height) * 0.5f + m.height - 2f,
                fontSize, name, TAG_TEXT_COLOR, "l");
        drawItemTagIcon(drawContext, tag.itemStack,
                tagX + contentXPadding,
                tagY + (tagH - iconSize) * 0.5f, guiScale, iconSize);
    }

    private void drawStackedItems(Renderer2D renderer, FontObject font, DrawContext drawContext,
                                  float guiScale, List<CachedTag> items) {
        int itemCount = items.size();
        ensureStackUnionCapacity(itemCount);
        stackSpatialBuckets.clear();
        stackGroupsByRoot.clear();
        stackGroupsInOrder.clear();
        stackIndexListPoolCursor = 0;

        float radiusSquared = STACK_GROUP_RADIUS * STACK_GROUP_RADIUS;
        for (int i = 0; i < itemCount; i++) {
            stackParents[i] = i;
            stackRanks[i] = 0;
            CachedTag item = items.get(i);
            int cellX = MathHelper.floor(item.screenX / STACK_GROUP_RADIUS);
            int cellY = MathHelper.floor(item.screenY / STACK_GROUP_RADIUS);

            for (int offsetY = -1; offsetY <= 1; offsetY++) {
                for (int offsetX = -1; offsetX <= 1; offsetX++) {
                    IntArrayList candidates = stackSpatialBuckets.get(stackCellKey(cellX + offsetX, cellY + offsetY));
                    if (candidates == null) continue;
                    for (int candidateIndex = 0; candidateIndex < candidates.size(); candidateIndex++) {
                        int otherIndex = candidates.getInt(candidateIndex);
                        CachedTag other = items.get(otherIndex);
                        float dx = item.screenX - other.screenX;
                        float dy = item.screenY - other.screenY;
                        if (dx * dx + dy * dy <= radiusSquared) unionStackItems(i, otherIndex);
                    }
                }
            }

            long ownCellKey = stackCellKey(cellX, cellY);
            IntArrayList ownCell = stackSpatialBuckets.get(ownCellKey);
            if (ownCell == null) {
                ownCell = obtainStackIndexList();
                stackSpatialBuckets.put(ownCellKey, ownCell);
            }
            ownCell.add(i);
        }

        for (int i = 0; i < itemCount; i++) {
            int root = findStackRoot(i);
            IntArrayList group = stackGroupsByRoot.get(root);
            if (group == null) {
                group = obtainStackIndexList();
                stackGroupsByRoot.put(root, group);
                stackGroupsInOrder.add(group);
            }
            group.add(i);
        }

        for (IntArrayList group : stackGroupsInOrder) {
            drawStackedItemGroup(renderer, font, drawContext, guiScale, items, group);
        }
    }

    private void drawStackedItemGroup(Renderer2D renderer, FontObject font, DrawContext drawContext,
                                      float guiScale, List<CachedTag> items, IntArrayList group) {
        stackedItemAggregates.clear();
        stackedItemAggregateIndex.clear();
        float centerX = 0f;
        float topY = Float.MAX_VALUE;
        for (int groupIndex = 0; groupIndex < group.size(); groupIndex++) {
            CachedTag item = items.get(group.getInt(groupIndex));
            centerX += item.screenX;
            if (item.screenY < topY) topY = item.screenY;

            StackedItemAggregate aggregate = stackedItemAggregateIndex.get(item.itemStack);
            if (aggregate == null) {
                int aggregateIndex = stackedItemAggregates.size();
                if (aggregateIndex == stackedItemAggregatePool.size()) {
                    stackedItemAggregatePool.add(new StackedItemAggregate());
                }
                aggregate = stackedItemAggregatePool.get(aggregateIndex);
                aggregate.reset(item.itemStack, item.nameText, item.itemCount, item.coloredName);
                stackedItemAggregates.add(aggregate);
                stackedItemAggregateIndex.put(item.itemStack, aggregate);
            } else {
                aggregate.count += item.itemCount;
                aggregate.colored |= item.coloredName;
            }
        }
        centerX /= group.size();
        stackedItemAggregates.sort((first, second) -> {
            int colorOrder = Boolean.compare(second.colored, first.colored);
            return colorOrder != 0 ? colorOrder : Integer.compare(second.count, first.count);
        });

        stackedItemLines.clear();
        stackedItemStrippedLines.clear();
        stackedItemLineStacks.clear();
        int namedLines = stackedItemAggregates.size() > STACK_MAX_LINES
                ? STACK_MAX_LINES - 1 : stackedItemAggregates.size();
        for (int i = 0; i < namedLines; i++) {
            StackedItemAggregate aggregate = stackedItemAggregates.get(i);
            aggregate.updateLine();
            int lineIndex = stackedItemLines.size();
            stackedItemLines.add(aggregate.lineText);
            stackedItemStrippedLines.add(aggregate.strippedLineText);
            stackedItemLineStacks.add(aggregate.stack);
            stackedItemLineColored[lineIndex] = aggregate.colored;
        }
        if (namedLines < stackedItemAggregates.size()) {
            String overflow = ColorFormat.color(175, 180, 188, 255)
                        + "Ещё предметов: " + (stackedItemAggregates.size() - namedLines);
            int lineIndex = stackedItemLines.size();
            stackedItemLines.add(overflow);
            stackedItemStrippedLines.add(ColorFormat.strip(overflow));
            stackedItemLineStacks.add(ItemStack.EMPTY);
            stackedItemLineColored[lineIndex] = false;
        }

        float rowsH = 0f;
        for (int i = 0; i < stackedItemLines.size(); i++) {
            boolean enlarged = enlargeColoredItems.get() && stackedItemLineColored[i];
            float fontSize = enlarged ? COLORED_ITEM_FONT_SIZE : STACKED_ITEM_FONT_SIZE;
            float iconSize = enlarged ? COLORED_ITEM_ICON_SIZE : STACKED_ITEM_ICON_SIZE;
            boolean hasIcon = !stackedItemLineStacks.get(i).isEmpty();
            if (!hasIcon) iconSize = 0f;
            float iconGap = hasIcon ? STACKED_ITEM_ICON_GAP : 0f;
            TextRenderer.TextMetrics metrics = renderer.measureText(
                    font, stackedItemStrippedLines.get(i), fontSize);
            float lineH = Math.max(metrics.height + STACKED_ITEM_LINE_EXTRA, iconSize)
                    + ITEM_LABEL_PAD_V * 2f;
            float extraWidth = enlarged ? COLORED_ITEM_EXTRA_WIDTH : 0f;
            float lineW = metrics.width + iconSize + iconGap
                    + ITEM_LABEL_PAD_H * 2f + extraWidth;
            stackedItemLineHeights[i] = lineH;
            stackedItemLineWidths[i] = lineW;
            stackedItemLineTextHeights[i] = metrics.height;
            stackedItemLineFontSizes[i] = fontSize;
            stackedItemLineIconSizes[i] = iconSize;
            if (i > 0) rowsH += ITEM_LABEL_STACK_GAP;
            rowsH += lineH;
        }

        float panelY = topY - rowsH;

        float scale = nametagScale.get().floatValue();
        boolean scaled = Math.abs(scale - 1f) >= 0.001f;
        if (scaled) pushTagScale(renderer, drawContext, scale, centerX, topY, guiScale);
        try {
            float rowTop = panelY;
            for (int i = 0; i < stackedItemLines.size(); i++) {
                float fontSize = stackedItemLineFontSizes[i];
                float iconSize = stackedItemLineIconSizes[i];
                float lineH = stackedItemLineHeights[i];
                float lineW = stackedItemLineWidths[i];
                boolean enlarged = enlargeColoredItems.get() && stackedItemLineColored[i];
                float lineX = centerX - lineW * 0.5f;
                float contentX = lineX + ITEM_LABEL_PAD_H
                        + (enlarged ? COLORED_ITEM_EXTRA_WIDTH * 0.5f : 0f);
                float iconGap = iconSize > 0f ? STACKED_ITEM_ICON_GAP : 0f;
                float textHeight = stackedItemLineTextHeights[i];
                float ly = rowTop + (lineH - textHeight) * 0.5f + textHeight - 2f;
                renderer.text(font, contentX + iconSize + iconGap,
                        ly, fontSize,
                        stackedItemLines.get(i), TAG_TEXT_COLOR, "l");
                ItemStack stack = stackedItemLineStacks.get(i);
                if (!stack.isEmpty()) {
                    float iconY = rowTop + (lineH - iconSize) * 0.5f;
                    drawItemTagIcon(drawContext, stack, contentX, iconY, guiScale, iconSize);
                }
                rowTop += lineH + ITEM_LABEL_STACK_GAP;
            }
        } finally {
            if (scaled) popTagScale(renderer, drawContext);
        }
    }

    private IntArrayList obtainStackIndexList() {
        if (stackIndexListPoolCursor == stackIndexListPool.size()) {
            stackIndexListPool.add(new IntArrayList());
        }
        IntArrayList list = stackIndexListPool.get(stackIndexListPoolCursor++);
        list.clear();
        return list;
    }

    private void ensureStackUnionCapacity(int size) {
        if (stackParents.length >= size) return;
        int capacity = Math.max(size, Math.max(16, stackParents.length * 2));
        stackParents = new int[capacity];
        stackRanks = new byte[capacity];
    }

    private int findStackRoot(int index) {
        int root = index;
        while (stackParents[root] != root) root = stackParents[root];
        while (stackParents[index] != index) {
            int parent = stackParents[index];
            stackParents[index] = root;
            index = parent;
        }
        return root;
    }

    private void unionStackItems(int first, int second) {
        int firstRoot = findStackRoot(first);
        int secondRoot = findStackRoot(second);
        if (firstRoot == secondRoot) return;
        if (stackRanks[firstRoot] < stackRanks[secondRoot]) {
            stackParents[firstRoot] = secondRoot;
        } else if (stackRanks[firstRoot] > stackRanks[secondRoot]) {
            stackParents[secondRoot] = firstRoot;
        } else {
            stackParents[secondRoot] = firstRoot;
            stackRanks[firstRoot]++;
        }
    }

    private static long stackCellKey(int x, int y) {
        return ((long) x << 32) ^ (y & 0xFFFFFFFFL);
    }

    private void drawHandItems(Renderer2D renderer, FontObject font, CachedTag tag, float startY, float guiScale, int vw, int vh) {
        if (tag.type == TagType.ITEM) return;
        boolean hasMain = elementMainhand.get() && tag.mainHand != null && !tag.mainHand.isEmpty();
        boolean hasOff = elementOffhand.get() && tag.offHand != null && !tag.offHand.isEmpty();
        if (!hasMain && !hasOff) return;
        float y = startY + 2;
        if (hasMain) y = drawOneHand(renderer, font, tag, tag.mainHandName, tag.mainHandStrippedName, y);
        if (hasOff) drawOneHand(renderer, font, tag, tag.offHandName, tag.offHandStrippedName, y);
    }

    private float drawOneHand(Renderer2D renderer, FontObject font, CachedTag tag,
                              String name, String strippedName, float y) {
        TextRenderer.TextMetrics m = renderer.measureText(font, strippedName, FONT_SIZE);
        float w = m.width + HAND_PAD_H * 2f;
        float h = m.height + HAND_PAD_V * 2f;
        float x = tag.screenX - w / 2f;
        drawTagRect(renderer, x, y, w, h, tag);
        renderer.pushClipRect(x, y, w, h);
        renderer.text(font, tag.screenX - m.width / 2f, y + HAND_PAD_V + m.height - 2.5f, FONT_SIZE, name, TAG_TEXT_COLOR, "l");
        renderer.popClipRect();
        return y + h + HAND_GAP;
    }

    private static void drawDurabilityBar(DrawContext ctx, ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.isItemBarVisible()) return;
        int barStep = stack.getItemBarStep();
        int barColor = stack.getItemBarColor();
        int bx = 2, by = 13;
        ctx.fill(bx, by, bx + 13, by + 2, 0xFF000000);
        ctx.fill(bx, by, bx + barStep, by + 1, 0xFF000000 | barColor);
    }

    private static String formatHp(float hp) {
        int scaled = Math.round(hp * 10f);
        if (scaled >= 0 && scaled <= HP_TEXT_CACHE_MAX_TENTHS) {
            String cached = HP_TEXT_CACHE[scaled];
            if (cached != null) return cached;
            cached = buildHpText(scaled);
            HP_TEXT_CACHE[scaled] = cached;
            return cached;
        }
        return buildHpText(scaled);
    }

    private static String buildHpText(int scaled) {
        boolean neg = scaled < 0;
        int abs = neg ? -scaled : scaled;
        StringBuilder sb = new StringBuilder(8);
        if (neg) sb.append('-');
        sb.append(abs / 10).append('.').append(abs % 10).append(" HP");
        return sb.toString();
    }

    private static int friendHealthColor(float hp, float maxHp) {
        if (maxHp <= 0f) maxHp = 20f;
        float ratio = MathHelper.clamp(hp / maxHp, 0f, 1f);
        if (ratio >= 0.5f) return interpolateColor(FRIEND_HP_MID_COLOR, FRIEND_HP_FULL_COLOR, (ratio - 0.5f) / 0.5f);
        return interpolateColor(FRIEND_HP_LOW_COLOR, FRIEND_HP_MID_COLOR, ratio / 0.5f);
    }

    private static int interpolateColor(int a, int b, float t) {
        t = MathHelper.clamp(t, 0f, 1f);
        int aa = (a >>> 24) & 0xFF, ar = (a >>> 16) & 0xFF, ag = (a >>> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >>> 16) & 0xFF, bg = (b >>> 8) & 0xFF, bb = b & 0xFF;
        return ((int) (aa + (ba - aa) * t) << 24) | ((int) (ar + (br - ar) * t) << 16)
                | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }

    private int baseBoxColor(boolean isFriend) {
        if (isFriend) return FRIEND_EFFECT_COLOR;
        if (boxColorMode.is("Статичный")) return boxHue.getRGBA(255);
        return Renderer2D.ColorUtil.getClientColor();
    }

    private void updateBoxTraceFrame() {
        long now = System.currentTimeMillis();
        boxTracePhase = (now % 3200L) / 3200f;
        boxTraceThemeStart = Renderer2D.ColorUtil.getClientColor();
        boxTraceThemeEnd = Renderer2D.ColorUtil.getClientColor2();
    }

    private int boxTraceColor(CachedTag tag, float perimeterPosition, int alpha) {
        int primary;
        int secondary;
        if (tag.isFriend) {
            primary = FRIEND_EFFECT_COLOR;
            secondary = interpolateColor(FRIEND_EFFECT_COLOR, 0xFFFFFFFF, 0.48f);
        } else if (boxColorMode.is("Статичный")) {
            primary = boxHue.getRGBA(255);
            secondary = interpolateColor(primary, 0xFFFFFFFF, 0.42f);
        } else {
            primary = boxTraceThemeStart;
            secondary = boxTraceThemeEnd;
        }

        float position = perimeterPosition - (float) Math.floor(perimeterPosition);
        float wavePosition = position + boxTracePhase;
        wavePosition -= (float) Math.floor(wavePosition);
        float blend = 0.5f - 0.5f * (float) Math.cos(wavePosition * Math.PI * 2.0);
        int color = interpolateColor(primary, secondary, blend);

        float distance = Math.abs(position - boxTracePhase);
        distance = Math.min(distance, 1f - distance);
        float highlight = MathHelper.clamp(1f - distance / 0.115f, 0f, 1f);
        highlight *= highlight;
        color = interpolateColor(color, 0xFFFFFFFF, highlight * 0.68f);
        return ColorUtil.replAlpha(color, MathHelper.clamp(alpha, 0, 255));
    }

    private void drawGradientSegment(Renderer2D r, float x1, float y1, float x2, float y2,
                                     float thickness, int startColor, int endColor) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length <= 0.01f || thickness <= 0f) return;

        if (Math.abs(dy) <= 0.01f) {
            if (dx >= 0f) r.horizontalGradient(x1, y1 - thickness * 0.5f, length, thickness, startColor, endColor);
            else r.horizontalGradient(x2, y2 - thickness * 0.5f, length, thickness, endColor, startColor);
            return;
        }
        if (Math.abs(dx) <= 0.01f) {
            if (dy >= 0f) r.verticalGradient(x1 - thickness * 0.5f, y1, thickness, length, startColor, endColor);
            else r.verticalGradient(x2 - thickness * 0.5f, y2, thickness, length, endColor, startColor);
            return;
        }

        float centerX = (x1 + x2) * 0.5f;
        float centerY = (y1 + y2) * 0.5f;
        float angle = (float) Math.toDegrees(Math.atan2(dy, dx));
        r.pushRotationAround(angle, centerX, centerY);
        r.horizontalGradient(centerX - length * 0.5f, centerY - thickness * 0.5f,
                length, thickness, startColor, endColor);
        r.popRotation();
    }

    private void drawTraceSegment(Renderer2D r, CachedTag tag, float x1, float y1, float x2, float y2,
                                  float thickness, float startPosition, float endPosition, int alpha,
                                  boolean split) {
        if (!split) {
            drawGradientSegment(r, x1, y1, x2, y2, thickness,
                    boxTraceColor(tag, startPosition, alpha), boxTraceColor(tag, endPosition, alpha));
            return;
        }
        float centerX = (x1 + x2) * 0.5f;
        float centerY = (y1 + y2) * 0.5f;
        float centerPosition = (startPosition + endPosition) * 0.5f;
        drawGradientSegment(r, x1, y1, centerX, centerY, thickness,
                boxTraceColor(tag, startPosition, alpha), boxTraceColor(tag, centerPosition, alpha));
        drawGradientSegment(r, centerX, centerY, x2, y2, thickness,
                boxTraceColor(tag, centerPosition, alpha), boxTraceColor(tag, endPosition, alpha));
    }

    private void drawBox2D(Renderer2D r, CachedTag tag) {
        float x = tag.boxMinX, y = tag.boxMinY, endX = tag.boxMaxX, endY = tag.boxMaxY;
        float w = endX - x, h = endY - y;
        if (w <= 1f || h <= 1f) return;

        float thickness = box2DThickness.get().floatValue() * 0.65f;

        if (boxMode.is("Квадрат")) {
            if (box2DFill.get()) {
                int fa = Math.round(255 * box2DFillStrength.get().floatValue());
                int fillTop = boxTraceColor(tag, 0.08f, fa);
                int fillBottom = boxTraceColor(tag, 0.58f, Math.max(0, fa / 2));
                r.verticalGradient(x + 1f, y + 1f, Math.max(0f, w - 2f), Math.max(0f, h - 2f),
                        fillTop, fillBottom);
            }
            drawAuroraSquare(r, tag, x, y, endX, endY, thickness);
        } else {
            drawAuroraCorners(r, tag, x, y, endX, endY, thickness);
        }

        if (box2DHealth.get()) {
            drawBox2DHealth(r, tag, x, y, h);
        }
    }

    private void drawAuroraSquare(Renderer2D r, CachedTag tag, float x, float y, float endX, float endY,
                                  float thickness) {
        float w = endX - x;
        float h = endY - y;
        float perimeter = Math.max(0.1f, (w + h) * 2f);
        float p0 = 0f;
        float p1 = w / perimeter;
        float p2 = p1 + h / perimeter;
        float p3 = p2 + w / perimeter;
        boolean detailedGradient = cachedTags.size() <= 36;

        drawTraceSegment(r, tag, x, y, endX, y, thickness, p0, p1, 255, detailedGradient);
        drawTraceSegment(r, tag, endX, y, endX, endY, thickness, p1, p2, 255, detailedGradient);
        drawTraceSegment(r, tag, endX, endY, x, endY, thickness, p2, p3, 255, detailedGradient);
        drawTraceSegment(r, tag, x, endY, x, y, thickness, p3, 1f, 255, detailedGradient);
    }

    private void drawAuroraCorners(Renderer2D r, CachedTag tag, float x, float y, float endX, float endY,
                                   float thickness) {
        float w = endX - x;
        float h = endY - y;
        float segX = MathHelper.clamp(w * 0.24f, 5f, 22f);
        float segY = MathHelper.clamp(h * 0.24f, 5f, 22f);
        drawCornerTrace(r, tag, x, y, endX, endY, segX, segY, thickness);
    }

    private void drawCornerTrace(Renderer2D r, CachedTag tag, float x, float y, float endX, float endY,
                                 float segX, float segY, float thickness) {
        drawTraceSegment(r, tag, x, y, x + segX, y, thickness, 0f, 0.12f, 255, false);
        drawTraceSegment(r, tag, x, y, x, y + segY, thickness, 0f, 0.88f, 255, false);
        drawTraceSegment(r, tag, endX - segX, y, endX, y, thickness, 0.13f, 0.25f, 255, false);
        drawTraceSegment(r, tag, endX, y, endX, y + segY, thickness, 0.25f, 0.37f, 255, false);
        drawTraceSegment(r, tag, endX, endY - segY, endX, endY, thickness, 0.38f, 0.50f, 255, false);
        drawTraceSegment(r, tag, endX, endY, endX - segX, endY, thickness, 0.50f, 0.62f, 255, false);
        drawTraceSegment(r, tag, x + segX, endY, x, endY, thickness, 0.63f, 0.75f, 255, false);
        drawTraceSegment(r, tag, x, endY, x, endY - segY, thickness, 0.75f, 0.87f, 255, false);
    }

    private void drawBox2DHealth(Renderer2D r, CachedTag tag, float boxX, float boxY, float boxH) {
        float hp = tag.health, maxHp = tag.maxHealth <= 0 ? 20f : tag.maxHealth;
        float ratio = MathHelper.clamp(hp / maxHp, 0f, 1f);
        float barWidth = Math.max(0.55f, box2DHealthWidth.get().floatValue() * 0.6f);
        float gap = box2DHealthOffset.get().floatValue();
        float barX = boxX - gap - barWidth;
        float fillHeight = boxH * ratio;
        float fillY = boxY + (boxH - fillHeight);

        int top = ColorUtil.getColor(150, 255, 90, 255);
        int bottom = ColorUtil.getColor(20, 110, 25, 255);
        if (ratio < 0.35f) {
            top = interpolateColor(top, 0xFFFF6464, 1f - ratio / 0.35f);
            bottom = interpolateColor(bottom, 0xFFB42020, 1f - ratio / 0.35f);
        }

        r.rect(barX - 0.4f, boxY - 0.4f, barWidth + 0.8f, boxH + 0.8f, 0f, ColorUtil.getColor(0, 0, 0, 200));
        r.verticalGradient(barX, fillY, barWidth, fillHeight, top, bottom);
    }

    private static final RenderPipeline ESP_LINES_PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(new RenderPipeline.Snippet[]{RenderPipelines.POSITION_COLOR_SNIPPET})
            .withLocation(Identifier.of("realclient", "nametags_box3d_lines"))
            .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.QUADS)
            .withCull(false).withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false).withBlend(BlendFunction.TRANSLUCENT).build());
    private static final RenderPipeline ESP_QUADS_PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(new RenderPipeline.Snippet[]{RenderPipelines.POSITION_COLOR_SNIPPET})
            .withLocation(Identifier.of("realclient", "nametags_box3d_fill"))
            .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.QUADS)
            .withCull(false).withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false).withBlend(BlendFunction.TRANSLUCENT).build());
    private static final RenderPipeline ESP_GLOW_PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(new RenderPipeline.Snippet[]{RenderPipelines.POSITION_COLOR_SNIPPET})
            .withLocation(Identifier.of("realclient", "nametags_box3d_glow"))
            .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.QUADS)
            .withCull(false).withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false).withBlend(BlendFunction.LIGHTNING).build());
    private static final RenderLayer ESP_LINES_LAYER = RenderLayer.of("nametags_box3d_lines",
        RenderSetup.builder(ESP_LINES_PIPELINE).expectedBufferSize(4096).translucent().build());
    private static final RenderLayer ESP_QUADS_LAYER = RenderLayer.of("nametags_box3d_fill",
        RenderSetup.builder(ESP_QUADS_PIPELINE).expectedBufferSize(8192).translucent().build());
    private static final RenderLayer ESP_GLOW_LAYER = RenderLayer.of("nametags_box3d_glow",
        RenderSetup.builder(ESP_GLOW_PIPELINE).expectedBufferSize(131072).translucent().build());

    private void render3DBoxes(EventRender3D event, float tickDelta, List<Entity> entities) {
        boolean renderFill = box3DFill.get();
        boolean renderLines = box3DLines.get();
        boolean renderGlow = box3DGlow.get();
        if (!renderFill && !renderLines && !renderGlow) return;

        MatrixStack matrices = event.getMatrixStack();
        Vec3d camPos = event.getCameraPos();
        if (boxAllocator == null) {
            boxAllocator = new BufferAllocator(1048576);
            boxImmediate = VertexConsumerProvider.immediate(boxAllocator);
        }
        VertexConsumerProvider.Immediate immediate = boxImmediate;
        final Matrix4f frameMatrix = matrices.peek().getPositionMatrix();
        int color = box3DSyncWithTheme.get()
                ? Renderer2D.ColorUtil.getClientColor()
                : box3DColor.getRGBA(255);
        float fillAlpha = box3DFillAlpha.get().floatValue() / 255.0f;
        boolean hideNakedThisFrame = hideNaked.get();
        float glowIntensity = box3DGlowIntensity.get().floatValue();
        int glowInnerAlpha = MathHelper.clamp(Math.round(32.0f * glowIntensity), 0, 255);
        int glowMiddleAlpha = MathHelper.clamp(Math.round(18.0f * glowIntensity), 0, 255);
        int glowOuterAlpha = MathHelper.clamp(Math.round(8.0f * glowIntensity), 0, 255);
        int viewportHeight = Math.max(1, mc.getWindow().getFramebufferHeight());
        double fovRadians = Math.toRadians(mc.options.getFov().getValue().doubleValue());
        float glowWorldUnitsPerPixelAtUnit =
                (float) (2.0 * Math.tan(fovRadians * 0.5) / viewportHeight);
        for (Entity entity : entities) {
            if (!(entity instanceof LivingEntity living)) continue;
            if (hideNakedThisFrame && living instanceof PlayerEntity player && isNaked(player)) continue;

            double lerpedX = MathHelper.lerp(tickDelta, living.lastRenderX, living.getX());
            double lerpedY = MathHelper.lerp(tickDelta, living.lastRenderY, living.getY());
            double lerpedZ = MathHelper.lerp(tickDelta, living.lastRenderZ, living.getZ());
            Box box = living.getBoundingBox();
            double offsetX = lerpedX - living.getX();
            double offsetY = lerpedY - living.getY();
            double offsetZ = lerpedZ - living.getZ();
            double worldMinX = box.minX + offsetX;
            double worldMinY = box.minY + offsetY;
            double worldMinZ = box.minZ + offsetZ;
            double worldMaxX = box.maxX + offsetX;
            double worldMaxY = box.maxY + offsetY;
            double worldMaxZ = box.maxZ + offsetZ;
            if (camPos.x >= worldMinX - 0.05 && camPos.x < worldMaxX + 0.05
                    && camPos.y >= worldMinY - 0.05 && camPos.y < worldMaxY + 0.05
                    && camPos.z >= worldMinZ - 0.05 && camPos.z < worldMaxZ + 0.05) continue;

            float minX = (float) (worldMinX - camPos.x);
            float minY = (float) (worldMinY - camPos.y + 0.01);
            float minZ = (float) (worldMinZ - camPos.z);
            float maxX = (float) (worldMaxX - camPos.x);
            float maxY = (float) (worldMaxY - camPos.y);
            float maxZ = (float) (worldMaxZ - camPos.z);

            if (renderFill) {
                VertexConsumer fillBuffer = immediate.getBuffer(ESP_QUADS_LAYER);
                fillBoxVerticalGradient(fillBuffer, frameMatrix,
                        minX, minY, minZ, maxX, maxY, maxZ, color, fillAlpha);
            }
            if (renderLines || renderGlow) {
                fillBoxCorners(this.box3DCorners, minX, minY, minZ, maxX, maxY, maxZ);
            }
            if (renderLines) {
                emitBox3DSmoothOutline(immediate.getBuffer(ESP_LINES_LAYER), frameMatrix,
                        this.box3DCorners, minY, maxY, color,
                        glowWorldUnitsPerPixelAtUnit);
            }
            if (renderGlow) {
                emitBox3DGlow(immediate.getBuffer(ESP_GLOW_LAYER), frameMatrix,
                        this.box3DCorners, minY, maxY, color,
                        glowInnerAlpha, glowMiddleAlpha, glowOuterAlpha,
                        glowWorldUnitsPerPixelAtUnit);
            }
        }
        immediate.draw();
    }

    private void emitBox3DGlow(VertexConsumer buffer, Matrix4f matrix,
                               float[] corners, float minY, float maxY, int themeColor,
                               int innerAlpha, int middleAlpha, int outerAlpha,
                               float worldUnitsPerPixelAtUnit) {
        for (int[] edge : BOX3D_EDGES) {
            int startIndex = edge[0] * 3;
            int endIndex = edge[1] * 3;
            double startX = corners[startIndex];
            double startY = corners[startIndex + 1];
            double startZ = corners[startIndex + 2];
            double endX = corners[endIndex];
            double endY = corners[endIndex + 1];
            double endZ = corners[endIndex + 2];
            double directionX = endX - startX;
            double directionY = endY - startY;
            double directionZ = endZ - startZ;
            if (directionX * directionX + directionY * directionY + directionZ * directionZ < 1.0E-8) {
                continue;
            }

            double midpointX = (startX + endX) * 0.5;
            double midpointY = (startY + endY) * 0.5;
            double midpointZ = (startZ + endZ) * 0.5;
            double sideX = directionY * -midpointZ - directionZ * -midpointY;
            double sideY = directionZ * -midpointX - directionX * -midpointZ;
            double sideZ = directionX * -midpointY - directionY * -midpointX;
            double sideLengthSquared = sideX * sideX + sideY * sideY + sideZ * sideZ;
            if (sideLengthSquared < 1.0E-8) {
                sideX = -directionZ;
                sideY = 0.0;
                sideZ = directionX;
                sideLengthSquared = sideX * sideX + sideZ * sideZ;
            }
            if (sideLengthSquared < 1.0E-8) {
                sideX = 0.0;
                sideY = directionZ;
                sideZ = -directionY;
                sideLengthSquared = sideY * sideY + sideZ * sideZ;
            }
            double inverseSideLength = 1.0 / Math.sqrt(sideLengthSquared);
            sideX *= inverseSideLength;
            sideY *= inverseSideLength;
            sideZ *= inverseSideLength;

            float viewDepth = box3DViewDepth(matrix, midpointX, midpointY, midpointZ);
            float worldUnitsPerPixel = viewDepth * worldUnitsPerPixelAtUnit;
            int startColor = box3DGlowColor(startY, minY, maxY, themeColor);
            int endColor = box3DGlowColor(endY, minY, maxY, themeColor);
            emitSoftGlowRibbon(buffer, matrix, startX, startY, startZ, endX, endY, endZ,
                    sideX, sideY, sideZ,
                    worldUnitsPerPixel * 18.0f, startColor, endColor,
                    box3DGlowAlpha(startY, minY, maxY, outerAlpha),
                    box3DGlowAlpha(endY, minY, maxY, outerAlpha));
            emitSoftGlowRibbon(buffer, matrix, startX, startY, startZ, endX, endY, endZ,
                    sideX, sideY, sideZ,
                    worldUnitsPerPixel * 9.5f, startColor, endColor,
                    box3DGlowAlpha(startY, minY, maxY, middleAlpha),
                    box3DGlowAlpha(endY, minY, maxY, middleAlpha));
            emitSoftGlowRibbon(buffer, matrix, startX, startY, startZ, endX, endY, endZ,
                    sideX, sideY, sideZ,
                    worldUnitsPerPixel * 4.5f, startColor, endColor,
                    box3DGlowAlpha(startY, minY, maxY, innerAlpha),
                    box3DGlowAlpha(endY, minY, maxY, innerAlpha));
        }
    }

    private static void emitSoftGlowRibbon(VertexConsumer buffer, Matrix4f matrix,
                                           double startX, double startY, double startZ,
                                           double endX, double endY, double endZ,
                                           double sideX, double sideY, double sideZ,
                                           float width, int startColor, int endColor,
                                           int startAlpha, int endAlpha) {
        double halfWidth = width * 0.5;
        double shoulderWidth = halfWidth * 0.42;
        int startShoulderAlpha = Math.round(startAlpha * 0.58f);
        int endShoulderAlpha = Math.round(endAlpha * 0.58f);

        emitGlowBand(buffer, matrix, startX, startY, startZ, endX, endY, endZ,
                sideX, sideY, sideZ, -halfWidth, -shoulderWidth,
                startColor, endColor, 0, 0, startShoulderAlpha, endShoulderAlpha);
        emitGlowBand(buffer, matrix, startX, startY, startZ, endX, endY, endZ,
                sideX, sideY, sideZ, -shoulderWidth, 0.0,
                startColor, endColor, startShoulderAlpha, endShoulderAlpha, startAlpha, endAlpha);
        emitGlowBand(buffer, matrix, startX, startY, startZ, endX, endY, endZ,
                sideX, sideY, sideZ, 0.0, shoulderWidth,
                startColor, endColor, startAlpha, endAlpha, startShoulderAlpha, endShoulderAlpha);
        emitGlowBand(buffer, matrix, startX, startY, startZ, endX, endY, endZ,
                sideX, sideY, sideZ, shoulderWidth, halfWidth,
                startColor, endColor, startShoulderAlpha, endShoulderAlpha, 0, 0);
    }

    private static void emitGlowBand(VertexConsumer buffer, Matrix4f matrix,
                                     double startX, double startY, double startZ,
                                     double endX, double endY, double endZ,
                                     double sideX, double sideY, double sideZ,
                                     double firstOffset, double secondOffset,
                                     int startColor, int endColor,
                                     int startFirstAlpha, int endFirstAlpha,
                                     int startSecondAlpha, int endSecondAlpha) {
        emitGradientVertex(buffer, matrix,
                startX + sideX * firstOffset, startY + sideY * firstOffset, startZ + sideZ * firstOffset,
                startColor, startFirstAlpha);
        emitGradientVertex(buffer, matrix,
                endX + sideX * firstOffset, endY + sideY * firstOffset, endZ + sideZ * firstOffset,
                endColor, endFirstAlpha);
        emitGradientVertex(buffer, matrix,
                endX + sideX * secondOffset, endY + sideY * secondOffset, endZ + sideZ * secondOffset,
                endColor, endSecondAlpha);
        emitGradientVertex(buffer, matrix,
                startX + sideX * secondOffset, startY + sideY * secondOffset, startZ + sideZ * secondOffset,
                startColor, startSecondAlpha);
    }

    private static void emitBox3DSmoothOutline(VertexConsumer buffer, Matrix4f matrix,
                                               float[] corners, float minY, float maxY,
                                               int themeColor, float worldUnitsPerPixelAtUnit) {
        for (int[] edge : BOX3D_EDGES) {
            int startIndex = edge[0] * 3;
            int endIndex = edge[1] * 3;
            double startX = corners[startIndex];
            double startY = corners[startIndex + 1];
            double startZ = corners[startIndex + 2];
            double endX = corners[endIndex];
            double endY = corners[endIndex + 1];
            double endZ = corners[endIndex + 2];
            double directionX = endX - startX;
            double directionY = endY - startY;
            double directionZ = endZ - startZ;
            double midpointX = (startX + endX) * 0.5;
            double midpointY = (startY + endY) * 0.5;
            double midpointZ = (startZ + endZ) * 0.5;
            double sideX = directionY * -midpointZ - directionZ * -midpointY;
            double sideY = directionZ * -midpointX - directionX * -midpointZ;
            double sideZ = directionX * -midpointY - directionY * -midpointX;
            double sideLengthSquared = sideX * sideX + sideY * sideY + sideZ * sideZ;
            if (sideLengthSquared < 1.0E-8) {
                sideX = -directionZ;
                sideY = 0.0;
                sideZ = directionX;
                sideLengthSquared = sideX * sideX + sideZ * sideZ;
            }
            if (sideLengthSquared < 1.0E-8) continue;
            double inverseSideLength = 1.0 / Math.sqrt(sideLengthSquared);
            sideX *= inverseSideLength;
            sideY *= inverseSideLength;
            sideZ *= inverseSideLength;

            float pixel = box3DViewDepth(matrix, midpointX, midpointY, midpointZ)
                    * worldUnitsPerPixelAtUnit;
            double innerHalfWidth = pixel * 0.12;
            double outerHalfWidth = pixel * 0.48;
            int startColor = box3DVerticalColor(startY, minY, maxY, themeColor);
            int endColor = box3DVerticalColor(endY, minY, maxY, themeColor);

            emitRibbonBand(buffer, matrix, startX, startY, startZ, endX, endY, endZ,
                    sideX, sideY, sideZ, -outerHalfWidth, -innerHalfWidth,
                    startColor, endColor, 0, 255);
            emitRibbonBand(buffer, matrix, startX, startY, startZ, endX, endY, endZ,
                    sideX, sideY, sideZ, -innerHalfWidth, innerHalfWidth,
                    startColor, endColor, 255, 255);
            emitRibbonBand(buffer, matrix, startX, startY, startZ, endX, endY, endZ,
                    sideX, sideY, sideZ, innerHalfWidth, outerHalfWidth,
                    startColor, endColor, 255, 0);
        }
    }

    private static void emitRibbonBand(VertexConsumer buffer, Matrix4f matrix,
                                       double startX, double startY, double startZ,
                                       double endX, double endY, double endZ,
                                       double sideX, double sideY, double sideZ,
                                       double firstOffset, double secondOffset,
                                       int startColor, int endColor,
                                       int firstAlpha, int secondAlpha) {
        emitGradientVertex(buffer, matrix,
                startX + sideX * firstOffset, startY + sideY * firstOffset, startZ + sideZ * firstOffset,
                startColor, firstAlpha);
        emitGradientVertex(buffer, matrix,
                endX + sideX * firstOffset, endY + sideY * firstOffset, endZ + sideZ * firstOffset,
                endColor, firstAlpha);
        emitGradientVertex(buffer, matrix,
                endX + sideX * secondOffset, endY + sideY * secondOffset, endZ + sideZ * secondOffset,
                endColor, secondAlpha);
        emitGradientVertex(buffer, matrix,
                startX + sideX * secondOffset, startY + sideY * secondOffset, startZ + sideZ * secondOffset,
                startColor, secondAlpha);
    }

    private static void emitGradientVertex(VertexConsumer buffer, Matrix4f matrix,
                                           double x, double y, double z,
                                           int color, int alpha) {
        buffer.vertex(matrix, (float) x, (float) y, (float) z)
                .color(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, alpha);
    }

    private static int box3DVerticalColor(double y, float minY, float maxY, int themeColor) {
        float height = Math.max(1.0E-4f, maxY - minY);
        float progress = MathHelper.clamp(((float) y - minY) / height, 0f, 1f);
        float highlight = 1f - progress;
        highlight = highlight * highlight * (3f - 2f * highlight);
        return interpolateColor(themeColor, 0xFFFFFFFF, highlight * 0.38f);
    }

    private static int box3DGlowColor(double y, float minY, float maxY, int themeColor) {
        float height = Math.max(1.0E-4f, maxY - minY);
        float progress = MathHelper.clamp(((float) y - minY) / height, 0f, 1f);
        float highlight = 1f - MathHelper.clamp(progress / 0.42f, 0f, 1f);
        highlight = highlight * highlight * (3f - 2f * highlight);
        return interpolateColor(themeColor, 0xFFFFFFFF, highlight * 0.14f);
    }

    private static int box3DGlowAlpha(double y, float minY, float maxY, int baseAlpha) {
        float height = Math.max(1.0E-4f, maxY - minY);
        float progress = MathHelper.clamp(((float) y - minY) / height, 0f, 1f);
        progress = progress * progress * (3f - 2f * progress);
        float strength = MathHelper.lerp(progress, 1.28f, 0.66f);
        return MathHelper.clamp(Math.round(baseAlpha * strength), 0, 255);
    }

    private static int box3DFillAlpha(float progress, float baseAlpha) {
        progress = MathHelper.clamp(progress, 0f, 1f);
        progress = progress * progress * (3f - 2f * progress);
        float strength = MathHelper.lerp(progress, 1.15f, 0.22f);
        return MathHelper.clamp(Math.round(baseAlpha * 255f * strength), 0, 255);
    }

    private static float box3DViewDepth(Matrix4f matrix, double x, double y, double z) {
        float viewZ = matrix.m02() * (float) x
                + matrix.m12() * (float) y
                + matrix.m22() * (float) z
                + matrix.m32();
        return Math.max(0.25f, Math.abs(viewZ));
    }

    private static void fillBoxCorners(float[] corners,
                                       float minX, float minY, float minZ,
                                       float maxX, float maxY, float maxZ) {
        corners[0] = minX; corners[1] = minY; corners[2] = minZ;
        corners[3] = maxX; corners[4] = minY; corners[5] = minZ;
        corners[6] = maxX; corners[7] = minY; corners[8] = maxZ;
        corners[9] = minX; corners[10] = minY; corners[11] = maxZ;
        corners[12] = minX; corners[13] = maxY; corners[14] = minZ;
        corners[15] = maxX; corners[16] = maxY; corners[17] = minZ;
        corners[18] = maxX; corners[19] = maxY; corners[20] = maxZ;
        corners[21] = minX; corners[22] = maxY; corners[23] = maxZ;
    }

    private static void fillBoxVerticalGradient(VertexConsumer q, Matrix4f m,
                                                float minX, float minY, float minZ,
                                                float maxX, float maxY, float maxZ,
                                                int themeColor, float alpha) {
        int bottomAlpha = box3DFillAlpha(0f, alpha);
        int topAlpha = box3DFillAlpha(1f, alpha);
        int bottomColor = box3DVerticalColor(minY, minY, maxY, themeColor);
        int topColor = box3DVerticalColor(maxY, minY, maxY, themeColor);

        emitGradientVertex(q, m, minX, minY, minZ, bottomColor, bottomAlpha);
        emitGradientVertex(q, m, maxX, minY, minZ, bottomColor, bottomAlpha);
        emitGradientVertex(q, m, maxX, minY, maxZ, bottomColor, bottomAlpha);
        emitGradientVertex(q, m, minX, minY, maxZ, bottomColor, bottomAlpha);
        emitGradientVertex(q, m, minX, maxY, minZ, topColor, topAlpha);
        emitGradientVertex(q, m, minX, maxY, maxZ, topColor, topAlpha);
        emitGradientVertex(q, m, maxX, maxY, maxZ, topColor, topAlpha);
        emitGradientVertex(q, m, maxX, maxY, minZ, topColor, topAlpha);

        final int slices = 8;
        for (int slice = 0; slice < slices; slice++) {
            float fromProgress = slice / (float) slices;
            float toProgress = (slice + 1) / (float) slices;
            float fromY = MathHelper.lerp(fromProgress, minY, maxY);
            float toY = MathHelper.lerp(toProgress, minY, maxY);
            int fromColor = box3DVerticalColor(fromY, minY, maxY, themeColor);
            int toColor = box3DVerticalColor(toY, minY, maxY, themeColor);
            int fromAlpha = box3DFillAlpha(fromProgress, alpha);
            int toAlpha = box3DFillAlpha(toProgress, alpha);

            emitGradientFace(q, m, minX, fromY, maxZ, maxX, toY, maxZ,
                    fromColor, toColor, fromAlpha, toAlpha);
            emitGradientFace(q, m, maxX, fromY, minZ, minX, toY, minZ,
                    fromColor, toColor, fromAlpha, toAlpha);
            emitGradientFace(q, m, minX, fromY, minZ, minX, toY, maxZ,
                    fromColor, toColor, fromAlpha, toAlpha);
            emitGradientFace(q, m, maxX, fromY, maxZ, maxX, toY, minZ,
                    fromColor, toColor, fromAlpha, toAlpha);
        }
    }

    private static void emitGradientFace(VertexConsumer q, Matrix4f m,
                                         float bottomLeftX, float bottomY, float bottomLeftZ,
                                         float topRightX, float topY, float topRightZ,
                                         int bottomColor, int topColor,
                                         int bottomAlpha, int topAlpha) {
        emitGradientVertex(q, m, bottomLeftX, bottomY, bottomLeftZ, bottomColor, bottomAlpha);
        emitGradientVertex(q, m, topRightX, bottomY, topRightZ, bottomColor, bottomAlpha);
        emitGradientVertex(q, m, topRightX, topY, topRightZ, topColor, topAlpha);
        emitGradientVertex(q, m, bottomLeftX, topY, bottomLeftZ, topColor, topAlpha);
    }

}
