package realclient.module.impl.misc;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.ComponentType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Verbatim Yarn port of Dimasik AutoBuyPreviewService (RW catalog snapshots). */
public final class AutoBuyPreviewService {
    private static final Logger LOGGER = LoggerFactory.getLogger("Dimasik/AutoBuyPreview");
    private static final Map<TargetSnapshot, ItemStack> MAP = new HashMap<>();
    private static DynamicRegistryManager provider;

    public static String createText(Item item) {
        String text = item.getTranslationKey();
        return findText(text, Text.translatable(text).getString());
    }

    public static List<TargetSnapshot> computeTargetSnapshotList() {
        return parseTargetSnapshotList("/assets/realclient/rw/reallyworld_catalog.json");
    }

    public static List<TargetSnapshot> parseItems() {
        return parseTargetSnapshotList("/assets/realclient/rw/reallyworld_builtin_catalog.json");
    }

    private static boolean isJsonValid(JsonElement json) {
        return json != null && json.isJsonObject() && !json.getAsJsonObject().isEmpty();
    }

    public static JsonObject computeJson(JsonObject json) {
        JsonObject otherJson = new JsonObject();
        otherJson.add("id", json.get("id"));
        JsonObject nextJson = json.has("components") ? json.getAsJsonObject("components") : new JsonObject();
        for (String text : List.of(
            "minecraft:custom_name",
            "minecraft:enchantments",
            "minecraft:stored_enchantments",
            "minecraft:potion_contents",
            "minecraft:attribute_modifiers",
            "minecraft:custom_model_data"
        )) {
            if (nextJson.has(text)) {
                otherJson.add(text, nextJson.get(text).deepCopy());
            }
        }
        if (nextJson.has("minecraft:custom_data")) {
            JsonObject prevJson = nextJson.getAsJsonObject("minecraft:custom_data").deepCopy();
            prevJson.remove("display");
            prevJson.remove("Damage");
            prevJson.remove("RepairCost");
            prevJson.keySet().removeIf(otherText -> otherText.startsWith("VV|"));
            if (prevJson.has("PublicBukkitValues")) {
                JsonObject curJson = prevJson.getAsJsonObject("PublicBukkitValues");
                curJson.remove("reallyworld:owner");
                curJson.remove("reallyworld:uuid");
                if (curJson.isEmpty()) {
                    prevJson.remove("PublicBukkitValues");
                }
            }
            if (!prevJson.isEmpty()) {
                otherJson.add("minecraft:custom_data", prevJson);
            }
        }
        return otherJson;
    }

    private static String buildText(String text) {
        return text.replaceAll("§.", "").trim().toLowerCase(Locale.ROOT).replace('ё', 'е').replaceAll("\\s+", " ");
    }

    private static <T> void parseStack(ItemStack stack, ComponentType<T> dataComponentType, DynamicOps<JsonElement> dynamicOps, JsonElement json) {
        try {
            dataComponentType.getCodec()
                .parse(dynamicOps, json)
                .resultOrPartial(text -> LOGGER.debug("Cannot decode preview component {}: {}", dataComponentType, text))
                .ifPresent(value -> stack.set(dataComponentType, value));
        } catch (RuntimeException ex) {
            LOGGER.debug("Cannot decode preview component {}", dataComponentType, ex);
        }
    }

    private AutoBuyPreviewService() {
    }

    private static ItemStack clearStack(TargetSnapshot targetSnapshot, DynamicRegistryManager otherProvider) {
        if (provider != otherProvider) {
            MAP.clear();
            provider = otherProvider;
        }
        return MAP.computeIfAbsent(targetSnapshot, otherTargetSnapshot -> parseStack(otherTargetSnapshot.previewSample(), otherProvider)).copy();
    }

    public static String findText(String text, String otherText) {
        return State.JSON.has(text) ? State.JSON.get(text).getAsString() : otherText;
    }

    private static String resolveText(JsonElement json) {
        if (json == null || json.isJsonNull()) {
            return "";
        }
        if (json.isJsonPrimitive()) {
            return json.getAsString();
        }
        if (!json.isJsonArray()) {
            JsonObject otherJson = json.getAsJsonObject();
            return (otherJson.has("text") ? otherJson.get("text").getAsString() : "") + (otherJson.has("extra") ? resolveText(otherJson.get("extra")) : "");
        }
        StringBuilder sb = new StringBuilder();
        for (JsonElement nextJson : json.getAsJsonArray()) {
            sb.append(resolveText(nextJson));
        }
        return sb.toString();
    }

    public static ItemStack parseStack(JsonObject json, DynamicRegistryManager otherProvider) {
        Item item = Registries.ITEM.get(Identifier.of(json.get("id").getAsString()));
        ItemStack stack = new ItemStack(item != null && item != Items.AIR ? item : Items.BARRIER);
        if (!json.has("components")) {
            return stack;
        }
        com.mojang.serialization.DynamicOps<JsonElement> registryOps = otherProvider.getOps(JsonOps.INSTANCE);
        JsonObject otherJson = json.getAsJsonObject("components");
        for (Entry<String, JsonElement> entry : otherJson.entrySet()) {
            ComponentType<?> dataComponentType = Registries.DATA_COMPONENT_TYPE.get(Identifier.of(entry.getKey()));
            if (dataComponentType != null && dataComponentType.getCodec() != null) {
                parseStack(stack, dataComponentType, registryOps, entry.getValue());
            }
        }
        if (!otherJson.has("minecraft:enchantment_glint_override")
            && (isJsonValid(otherJson.get("minecraft:enchantments")) || isJsonValid(otherJson.get("minecraft:stored_enchantments")))) {
            stack.set(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        }
        return stack;
    }

    private static List<TargetSnapshot> parseTargetSnapshotList(String text) {
        try (InputStream stream = AutoBuyPreviewService.class.getResourceAsStream(text)) {
            if (stream == null) {
                throw new IllegalStateException("Missing ReallyWorld catalog");
            }
            ArrayList<TargetSnapshot> targetSnapshotList = new ArrayList<>();
            for (JsonElement json : JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonArray()) {
                JsonObject otherJson = json.getAsJsonObject();
                JsonObject nextJson = otherJson.getAsJsonObject("stack");
                JsonObject prevJson = computeJson(nextJson);
                boolean flag = otherJson.has("preview") && otherJson.get("preview").getAsBoolean();
                ArrayList<String> list = new ArrayList<>();
                if (otherJson.has("description")) {
                    for (JsonElement curJson : otherJson.getAsJsonArray("description")) {
                        list.add(buildText(curJson.getAsString()));
                    }
                }
                if (flag) {
                    prevJson = new JsonObject();
                    prevJson.add("id", nextJson.get("id"));
                    prevJson.addProperty("name", buildText(otherJson.get("name").getAsString()));
                }
                JsonObject tmpJson = prevJson;
                if (targetSnapshotList.stream().noneMatch(targetSnapshot -> targetSnapshot.identity().equals(tmpJson))) {
                    String otherText = otherJson.get("name").getAsString();
                    String nextText = otherText;
                    long time = targetSnapshotList.stream().filter(otherTargetSnapshot -> otherTargetSnapshot.name().startsWith(otherText)).count();
                    if (time > 0L) {
                        nextText = nextText + " #" + (time + 1L);
                    }
                    JsonObject altJson = otherJson.has("icon_components") ? otherJson.getAsJsonObject("icon_components") : new JsonObject();
                    targetSnapshotList.add(new TargetSnapshot(nextText, nextJson, prevJson, flag, List.copyOf(list), altJson));
                }
            }
            return List.copyOf(targetSnapshotList);
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot read ReallyWorld catalog", ex);
        }
    }

    public static JsonObject createJson(ItemStack stack) {
        ClientWorld level = MinecraftClient.getInstance().world;
        return level != null && !stack.isEmpty()
            ? ItemStack.CODEC
                .encodeStart(level.getRegistryManager().getOps(JsonOps.INSTANCE), stack)
                .result()
                .filter(JsonElement::isJsonObject)
                .map(json -> computeJson(json.getAsJsonObject()))
                .orElse(null)
            : null;
    }

    public record TargetSnapshot(String name, JsonObject sample, JsonObject identity, boolean preview, List<String> description, JsonObject iconComponents) {
        public JsonObject previewSample() {
            if (this.iconComponents.isEmpty()) {
                return this.sample;
            }
            JsonObject json = this.sample.deepCopy();
            if (!json.has("components")) {
                json.add("components", new JsonObject());
            }
            JsonObject otherJson = json.getAsJsonObject("components");
            for (Entry<String, JsonElement> entry : this.iconComponents.entrySet()) {
                otherJson.add(entry.getKey(), entry.getValue().deepCopy());
            }
            return json;
        }

        public boolean matches(JsonObject json) {
            if (!this.preview) {
                return this.identity.equals(AutoBuyPreviewService.computeJson(json));
            }
            if (!this.sample.get("id").equals(json.get("id"))) {
                return false;
            }
            JsonObject otherJson = json.has("components") ? json.getAsJsonObject("components") : new JsonObject();
            JsonObject nextJson = this.sample.has("components") ? this.sample.getAsJsonObject("components") : new JsonObject();
            String text = AutoBuyPreviewService.buildText(AutoBuyPreviewService.resolveText(nextJson.get("minecraft:custom_name")));
            String otherText = AutoBuyPreviewService.buildText(AutoBuyPreviewService.resolveText(otherJson.get("minecraft:custom_name")));
            if (!text.equals(otherText)) {
                return false;
            }
            if (this.description.isEmpty()) {
                return true;
            }
            String nextText = AutoBuyPreviewService.buildText(AutoBuyPreviewService.resolveText(otherJson.get("minecraft:lore")));
            return this.description.stream().allMatch(nextText::contains);
        }

        public ItemStack stack() {
            ClientWorld level = MinecraftClient.getInstance().world;
            return level == null ? ItemStack.EMPTY : AutoBuyPreviewService.clearStack(this, level.getRegistryManager());
        }

        public boolean matches(ItemStack stack) {
            ClientWorld level = MinecraftClient.getInstance().world;
            return level != null && !stack.isEmpty()
                ? ItemStack.CODEC
                    .encodeStart(level.getRegistryManager().getOps(JsonOps.INSTANCE), stack)
                    .result()
                    .filter(JsonElement::isJsonObject)
                    .map(json -> this.matches(json.getAsJsonObject()))
                    .orElse(false)
                : false;
        }
    }

    private static final class State {
        private static final JsonObject JSON = parseJson();

        private static JsonObject parseJson() {
            try (InputStream stream = AutoBuyPreviewService.class.getResourceAsStream("/assets/realclient/lang/vanilla_ru.json")) {
                if (stream == null) {
                    throw new IllegalStateException("Missing Russian vanilla names");
                } else {
                    return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
                }
            } catch (IOException ex) {
                throw new IllegalStateException("Cannot load Russian vanilla names", ex);
            }
        }
    }
}
