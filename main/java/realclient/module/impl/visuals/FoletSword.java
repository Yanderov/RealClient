package realclient.module.impl.visuals;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;
import realclient.RealClient;
import realclient.event.EventInit;
import realclient.event.lifecycle.ClientTickEvent;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

@Environment(EnvType.CLIENT)
@IModule(
        name = "3D Swords",
        description = "Привязывает облики Folet к оружию и инструментам. Луки, еда, зелья и обычные предметы не поддерживаются.",
        category = Category.VISUALS,
        bind = -1
)
public final class FoletSword extends Module {
    public static final String NO_SKIN = "Не менять";
    private static final String ITEM_MAPPINGS_KEY = "ItemMappings";

    private enum WeaponType {
        SWORD("Меч"),
        TRIDENT("Трезубец"),
        MACE("Булава"),
        AXE("Топор"),
        SCYTHE("Коса"),
        SPEAR("Копьё"),
        THROWABLE("Метательное");

        private final String title;

        WeaponType(String title) {
            this.title = title;
        }

        private boolean matches(ItemStack stack) {
            return switch (this) {
                case SWORD -> stack.isIn(ItemTags.SWORDS);
                case TRIDENT -> stack.isOf(Items.TRIDENT);
                case MACE -> stack.isOf(Items.MACE);
                case AXE -> stack.isIn(ItemTags.AXES);
                case SCYTHE -> stack.isIn(ItemTags.HOES);
                case SPEAR -> stack.isIn(ItemTags.SPEARS);
                case THROWABLE -> stack.isOf(Items.SNOWBALL);
            };
        }
    }

    public static final String PREVIEW_MARKER = "realclient:folet_sword_preview";

    public static final String[] WEAPONS = {
            "Abominable Blade",
            "Abominable Great Saber",
            "Abominable Scythe",
            "Acidic Cleaver",
            "Amethyst Shuriken",
            "Ancient Royal Great Sword",
            "Aquatic Sacred Blade",
            "Arcanethyst",
            "Ashura's Blade",
            "Awakened Lichblade",
            "Blood Edge",
            "Bloody Death",
            "Bramblethorn",
            "Brimstone Claymore",
            "Carian Knight's Sword",
            "Chrono Blade",
            "Corrupted Mythic Blade",
            "Creation Splitter",
            "Crescent Rose",
            "Cyber Katana",
            "Cyber Mantis Blade",
            "Cyber Sword",
            "Cybernetic Chainsaw Blade",
            "Cybernetic Katana",
            "Cybernetic Knife",
            "Dainsleif",
            "Dark Blade",
            "Dark Cleaver",
            "Death Knight's Dagger",
            "Death Knight's Sword",
            "Demigod's Unholy Blade",
            "Demigod's Unholy Halberd",
            "Demon Lord's Great Axe",
            "Demon Lord's Sword",
            "Demonic Blade",
            "Demonic Cleaver",
            "Divine Axe Rhitta",
            "Divine Justice",
            "Divine Punisher",
            "Divine Reaper",
            "Dragon Slaying blade",
            "Edge Of The Astral Plane",
            "Emberblade",
            "Enigma",
            "Epic Sword",
            "Estoc",
            "Fallen God's Spear",
            "Fallen God's Sword",
            "Floral Longsword",
            "Floral Sabre",
            "Forest Guardian's Glaive",
            "Frost Axe",
            "Frost Blade",
            "Frost Scythe",
            "Hearthflame",
            "Hero Sword",
            "Holy Moonlight Sword",
            "Hornet's Needle",
            "Icewhisper",
            "Jade Halberd",
            "Katana",
            "Legendary Sword",
            "Longsword",
            "Magi Scythe",
            "Masamune",
            "Mjolnir",
            "Molten Blade",
            "Molten Sword",
            "Muramasa",
            "Mystical Spellblade",
            "Mythic Blade",
            "Ocean's Rage",
            "Partisan",
            "Pharaoh's Treasure",
            "Pheonix Grace",
            "Plague Longsword",
            "Power Fuse Hammer",
            "Power Fuse Sword",
            "Requiem of the Ninth Abyss",
            "Ribbon Cleaver",
            "Righteous Relic",
            "Rivers Of Blood",
            "Royal Chakram",
            "Royal Rapier",
            "Sabre",
            "Scissor Blade",
            "Sculk Cleaver",
            "Sculk Scythe",
            "Sculk Sword",
            "Sentinel's Will",
            "Silverine Blade",
            "Soul Claws",
            "Soul Collector",
            "Soul Devourer",
            "Soul Edge",
            "Soul Harvester",
            "Soul Stealer",
            "Soulrender",
            "Star's Edge",
            "Steel Sword",
            "Stop Sign",
            "Storm Bringer",
            "Storm's Edge",
            "Sunbreak",
            "Tengen's Blade",
            "Terra Blade",
            "Thousand Demon Daggers",
            "Thunder Bringer",
            "Thunderbrand",
            "True Excalibur",
            "Vampiric Needle",
            "Wakizashi",
            "Watcher Claymore",
            "Watching Warglaive",
            "Waxweaver",
            "Whisperwind",
            "Wickpiercer",
            "Wraith Scythe",
            "Yoru"
    };

    private static final Map<String, WeaponType> SPECIAL_TYPES = Map.ofEntries(
            Map.entry("Abominable Scythe", WeaponType.SCYTHE),
            Map.entry("Amethyst Shuriken", WeaponType.THROWABLE),
            Map.entry("Crescent Rose", WeaponType.SCYTHE),
            Map.entry("Demigod's Unholy Halberd", WeaponType.SPEAR),
            Map.entry("Demon Lord's Great Axe", WeaponType.AXE),
            Map.entry("Divine Axe Rhitta", WeaponType.AXE),
            Map.entry("Divine Punisher", WeaponType.TRIDENT),
            Map.entry("Divine Reaper", WeaponType.SCYTHE),
            Map.entry("Fallen God's Spear", WeaponType.SPEAR),
            Map.entry("Forest Guardian's Glaive", WeaponType.SPEAR),
            Map.entry("Frost Axe", WeaponType.AXE),
            Map.entry("Frost Scythe", WeaponType.SCYTHE),
            Map.entry("Icewhisper", WeaponType.AXE),
            Map.entry("Jade Halberd", WeaponType.SPEAR),
            Map.entry("Magi Scythe", WeaponType.SCYTHE),
            Map.entry("Mjolnir", WeaponType.MACE),
            Map.entry("Ocean's Rage", WeaponType.TRIDENT),
            Map.entry("Partisan", WeaponType.SPEAR),
            Map.entry("Power Fuse Hammer", WeaponType.MACE),
            Map.entry("Requiem of the Ninth Abyss", WeaponType.SCYTHE),
            Map.entry("Royal Chakram", WeaponType.THROWABLE),
            Map.entry("Sculk Scythe", WeaponType.SCYTHE),
            Map.entry("Soul Collector", WeaponType.SCYTHE),
            Map.entry("Soulrender", WeaponType.SCYTHE),
            Map.entry("Stop Sign", WeaponType.MACE),
            Map.entry("Thunderbrand", WeaponType.SPEAR),
            Map.entry("Watching Warglaive", WeaponType.AXE),
            Map.entry("Wraith Scythe", WeaponType.SCYTHE)
    );

    private static final String[] TYPE_NAMES = Arrays.stream(WeaponType.values())
            .map(type -> type.title)
            .toArray(String[]::new);
    private static final String[] SWORD_SKINS = skinsFor(WeaponType.SWORD);
    private static final String[] TRIDENT_SKINS = skinsFor(WeaponType.TRIDENT);
    private static final String[] MACE_SKINS = skinsFor(WeaponType.MACE);
    private static final String[] AXE_SKINS = skinsFor(WeaponType.AXE);
    private static final String[] SCYTHE_SKINS = skinsFor(WeaponType.SCYTHE);
    private static final String[] SPEAR_SKINS = skinsFor(WeaponType.SPEAR);
    private static final String[] THROWABLE_SKINS = skinsFor(WeaponType.THROWABLE);

    public final BooleanSetting selfOnly = new BooleanSetting("Только для себя", true);
    public final BindSettings selectItemBind = new BindSettings("Выбрать предмет", -1);
    public final BindSettings resetItemBind = new BindSettings("Сбросить предмет", -1);
    public final BindSettings resetAllBind = new BindSettings("Сбросить все привязки", -1);
    public final ModeSetting weaponType = new ModeSetting("Тип оружия", WeaponType.SWORD.title, TYPE_NAMES);
    public final ModeSetting swordSkin = skinSetting(WeaponType.SWORD, SWORD_SKINS, NO_SKIN);
    public final ModeSetting tridentSkin = skinSetting(WeaponType.TRIDENT, TRIDENT_SKINS, NO_SKIN);
    public final ModeSetting maceSkin = skinSetting(WeaponType.MACE, MACE_SKINS, NO_SKIN);
    public final ModeSetting axeSkin = skinSetting(WeaponType.AXE, AXE_SKINS, NO_SKIN);
    public final ModeSetting scytheSkin = skinSetting(WeaponType.SCYTHE, SCYTHE_SKINS, NO_SKIN);
    public final ModeSetting spearSkin = skinSetting(WeaponType.SPEAR, SPEAR_SKINS, NO_SKIN);
    public final ModeSetting throwableSkin = skinSetting(WeaponType.THROWABLE, THROWABLE_SKINS, NO_SKIN);

    private final Map<String, String> itemMappings = new ConcurrentHashMap<>();
    private final Map<ModeSetting, String> pendingSkinSnapshot = new IdentityHashMap<>();
    private String pendingItemId;
    private String pendingItemName;
    private boolean selectWasDown;
    private boolean resetItemWasDown;
    private boolean resetAllWasDown;

    public FoletSword() {
        weaponType.description = "Выберите категорию для общей замены.";
        swordSkin.description = "Облик для всех мечей без индивидуальной привязки.";
        tridentSkin.description = "Облик для всех трезубцев без индивидуальной привязки.";
        maceSkin.description = "Облик для всех булав без индивидуальной привязки.";
        axeSkin.description = "Облик для всех топоров без индивидуальной привязки.";
        scytheSkin.description = "Облик для всех мотыг без индивидуальной привязки.";
        spearSkin.description = "Облик для всех копий без индивидуальной привязки.";
        throwableSkin.description = "Облик для всех поддерживаемых метательных предметов.";
        selectItemBind.description = "Создать отдельную привязку для предмета в руке.";
        resetItemBind.description = "Вернуть предмет в руке к общему облику категории.";
        resetAllBind.description = "Удалить все индивидуальные привязки.";
        // the skins are chosen in the cosmetics menu
        for (ModeSetting setting : new ModeSetting[]{weaponType, swordSkin, tridentSkin, maceSkin, axeSkin,
                scytheSkin, spearSkin, throwableSkin}) {
            setting.hidden(() -> true);
        }
        addSettings(
                selfOnly,
                selectItemBind,
                resetItemBind,
                resetAllBind,
                weaponType,
                swordSkin,
                tridentSkin,
                maceSkin,
                axeSkin,
                scytheSkin,
                spearSkin,
                throwableSkin
        );
    }

    public boolean isSelfOnly() {
        return selfOnly.get();
    }

    @Override
    public void onDisable() {
        clearPendingSelection();
        selectWasDown = false;
        resetItemWasDown = false;
        resetAllWasDown = false;
        super.onDisable();
    }

    public String getSelectedSkin(ItemStack stack) {
        if (isSupportedTool(stack)) {
            String exactSkin = itemMappings.get(itemId(stack));
            if (isKnownSkin(exactSkin)) return exactSkin;
        }

        WeaponType itemType = Arrays.stream(WeaponType.values())
                .filter(type -> type.matches(stack))
                .findFirst()
                .orElse(null);
        if (itemType == null) return null;

        String selected = switch (itemType) {
            case SWORD -> swordSkin.get();
            case TRIDENT -> tridentSkin.get();
            case MACE -> maceSkin.get();
            case AXE -> axeSkin.get();
            case SCYTHE -> scytheSkin.get();
            case SPEAR -> spearSkin.get();
            case THROWABLE -> throwableSkin.get();
        };
        return NO_SKIN.equals(selected) || !isKnownSkin(selected) || typeOf(selected) != itemType
                ? null
                : selected;
    }

    @EventInit
    public void onClientTick(ClientTickEvent event) {
        boolean selectDown = selectItemBind.isPressed();
        boolean resetItemDown = resetItemBind.isPressed();
        boolean resetAllDown = resetAllBind.isPressed();
        boolean selectPressed = selectDown && !selectWasDown;
        boolean resetItemPressed = resetItemDown && !resetItemWasDown;
        boolean resetAllPressed = resetAllDown && !resetAllWasDown;
        selectWasDown = selectDown;
        resetItemWasDown = resetItemDown;
        resetAllWasDown = resetAllDown;

        if (mc.player == null || mc.world == null) return;

        detectPendingSkinChoice();
        if (mc.currentScreen != null) return;

        if (resetAllPressed) {
            resetAllMappings();
        } else if (resetItemPressed) {
            resetHeldItem();
        } else if (selectPressed) {
            selectOrConfirmHeldItem();
        }

    }

    private void selectOrConfirmHeldItem() {
        ItemStack held = mc.player.getMainHandStack();
        if (!isSupportedTool(held)) {
            chatError("Возьмите поддерживаемый инструмент в руку.");
            return;
        }

        String heldId = itemId(held);
        if (heldId.equals(pendingItemId)) {
            commitPendingSkin(selectedUiSkin());
            return;
        }

        pendingItemId = heldId;
        pendingItemName = held.getName().getString();
        pendingSkinSnapshot.clear();
        for (ModeSetting setting : skinSettings()) {
            pendingSkinSnapshot.put(setting, setting.get());
        }

        WeaponType matchingType = matchingType(held);
        if (matchingType != null && matchingType != WeaponType.THROWABLE) {
            setMode(weaponType, matchingType.title);
        }

        chatInfo("Individual: §b" + pendingItemName + "§f. Pick a skin.");
    }

    private void detectPendingSkinChoice() {
        if (pendingItemId == null) return;
        for (ModeSetting setting : skinSettings()) {
            String before = pendingSkinSnapshot.get(setting);
            if (!Objects.equals(before, setting.get())) {
                commitPendingSkin(setting.get());
                return;
            }
        }
    }

    private void commitPendingSkin(String skin) {
        if (pendingItemId == null) return;
        if (NO_SKIN.equals(skin)) {
            boolean removed = itemMappings.remove(pendingItemId) != null;
            if (removed) {
                chatSuccess("Binding for §b" + pendingItemName + "§f removed.");
            } else {
                chatInfo("Binding for §b" + pendingItemName + "§f not found.");
            }
        } else if (isKnownSkin(skin)) {
            itemMappings.put(pendingItemId, skin);
            chatSuccess("§e" + skin + "§f saved for §b" + pendingItemName + "§f.");
        } else {
            chatError("Выберите облик Folet.");
            return;
        }

        restoreGlobalSkinSettings();
        clearPendingSelection();
        autoSave();
    }

    private void restoreGlobalSkinSettings() {
        for (Map.Entry<ModeSetting, String> entry : pendingSkinSnapshot.entrySet()) {
            setMode(entry.getKey(), entry.getValue());
        }
    }

    private void resetHeldItem() {
        ItemStack held = mc.player.getMainHandStack();
        if (!isSupportedTool(held)) {
            chatError("Возьмите инструмент в руку.");
            return;
        }
        String heldId = itemId(held);
        String heldName = held.getName().getString();
        boolean removed = itemMappings.remove(heldId) != null;
        if (heldId.equals(pendingItemId)) clearPendingSelection();
        if (removed) {
            chatSuccess("§b" + heldName + "§f reset.");
        } else {
            chatInfo("§b" + heldName + "§f has no binding.");
        }
        if (removed) autoSave();
    }

    private void resetAllMappings() {
        int count = itemMappings.size();
        itemMappings.clear();
        clearPendingSelection();
        if (count == 0) {
            chatInfo("Привязок нет.");
        } else {
            chatSuccess("All bindings reset: §e" + count + "§f.");
        }
        if (count > 0) autoSave();
    }

    private void clearPendingSelection() {
        pendingItemId = null;
        pendingItemName = null;
        pendingSkinSnapshot.clear();
    }

    private String selectedUiSkin() {
        for (WeaponType type : WeaponType.values()) {
            if (weaponType.is(type.title)) return settingFor(type).get();
        }
        return null;
    }

    private List<ModeSetting> skinSettings() {
        return List.of(swordSkin, tridentSkin, maceSkin, axeSkin, scytheSkin, spearSkin, throwableSkin);
    }

    private ModeSetting settingFor(WeaponType type) {
        return switch (type) {
            case SWORD -> swordSkin;
            case TRIDENT -> tridentSkin;
            case MACE -> maceSkin;
            case AXE -> axeSkin;
            case SCYTHE -> scytheSkin;
            case SPEAR -> spearSkin;
            case THROWABLE -> throwableSkin;
        };
    }

    private static WeaponType matchingType(ItemStack stack) {
        return Arrays.stream(WeaponType.values())
                .filter(type -> type.matches(stack))
                .findFirst()
                .orElse(null);
    }

    public static boolean isSupportedTool(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return stack.isIn(ItemTags.SWORDS)
                || stack.isIn(ItemTags.AXES)
                || stack.isIn(ItemTags.PICKAXES)
                || stack.isIn(ItemTags.SHOVELS)
                || stack.isIn(ItemTags.HOES)
                || stack.isIn(ItemTags.SPEARS)
                || stack.isOf(Items.TRIDENT)
                || stack.isOf(Items.MACE)
                || stack.isOf(Items.SHEARS);
    }

    private static String itemId(ItemStack stack) {
        return Registries.ITEM.getId(stack.getItem()).toString();
    }

    private static void setMode(ModeSetting setting, String mode) {
        int index = setting.modes.indexOf(mode);
        if (index < 0) return;
        setting.index = index;
        setting.currentMode = mode;
    }

    private void chatSuccess(String message) {
        realclient.utils.chat.ClientChat.success("Folet", message);
    }

    private void chatError(String message) {
        realclient.utils.chat.ClientChat.error("Folet", message);
    }

    private void chatInfo(String message) {
        realclient.utils.chat.ClientChat.info("Folet", message);
    }

    private void autoSave() {
        if (RealClient.get != null && RealClient.get.configManager != null) {
            RealClient.get.configManager.autoSave();
        }
    }

    @Override
    public JsonObject save() {
        JsonObject object = super.save();
        JsonObject mappings = new JsonObject();
        itemMappings.forEach(mappings::addProperty);
        object.add(ITEM_MAPPINGS_KEY, mappings);
        return object;
    }

    @Override
    public void load(JsonObject object) {
        super.load(object);
        itemMappings.clear();
        if (object == null || !object.has(ITEM_MAPPINGS_KEY)
                || !object.get(ITEM_MAPPINGS_KEY).isJsonObject()) return;

        for (Map.Entry<String, JsonElement> entry
                : object.getAsJsonObject(ITEM_MAPPINGS_KEY).entrySet()) {
            if (!entry.getValue().isJsonPrimitive()) continue;
            String skin = entry.getValue().getAsString();
            if (isKnownSkin(skin)) itemMappings.put(entry.getKey(), skin);
        }
    }

    public boolean isSkinSetting(ModeSetting setting) {
        return setting == swordSkin
                || setting == tridentSkin
                || setting == maceSkin
                || setting == axeSkin
                || setting == scytheSkin
                || setting == spearSkin
                || setting == throwableSkin;
    }

    public static String getTypeForSkin(String skin) {
        return typeOf(skin).title;
    }

    public static boolean isKnownSkin(String skin) {
        return skin != null && Arrays.asList(WEAPONS).contains(skin);
    }

    private ModeSetting skinSetting(WeaponType type, String[] skins, String defaultSkin) {
        String[] options = new String[skins.length + 1];
        options[0] = NO_SKIN;
        System.arraycopy(skins, 0, options, 1, skins.length);
        return new ModeSetting("Облик", defaultSkin, options)
                .hidden(() -> !weaponType.is(type.title));
    }

    private static String[] skinsFor(WeaponType type) {
        return Arrays.stream(WEAPONS)
                .filter(skin -> typeOf(skin) == type)
                .toArray(String[]::new);
    }

    private static WeaponType typeOf(String skin) {
        return SPECIAL_TYPES.getOrDefault(skin, WeaponType.SWORD);
    }

    public static ItemStack createPreviewStack(String weaponName) {
        ItemStack stack = new ItemStack(Items.DIAMOND_SWORD);
        stack.set(DataComponentTypes.CUSTOM_MODEL_DATA, new CustomModelDataComponent(
                List.of(),
                List.of(),
                List.of(weaponName, PREVIEW_MARKER),
                List.of()
        ));
        return stack;
    }

    public static boolean isPreviewStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        CustomModelDataComponent data = stack.get(DataComponentTypes.CUSTOM_MODEL_DATA);
        return data != null && PREVIEW_MARKER.equals(data.getString(1));
    }
}
