package realclient.utils.cfg;

import com.google.gson.JsonObject;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.fruzz.xtzprotect.sdk.annotations.Exclude;
import ru.fruzz.xtzprotect.sdk.annotations.Native;
import realclient.module.impl.visuals.Hud;
import realclient.module.impl.visuals.HudElement;
import realclient.RealClient;

import java.util.HashMap;
import java.util.Map;

@Environment(EnvType.CLIENT)
@Native
public class DraggableManager {
    private static DraggableManager instance;

    public static DraggableManager getInstance() {
        if (instance == null) {
            instance = new DraggableManager();
        }
        return instance;
    }

    @Exclude
    public Map<String, NormalizedPosition> snapshotNormalizedPositions() {
        Map<String, NormalizedPosition> positions = new HashMap<>();

        if (RealClient.get == null || RealClient.get.manager == null) {
            return positions;
        }

        Hud hudModule = RealClient.get.manager.get(Hud.class);

        if (hudModule != null) {
            for (HudElement element : hudModule.getHudElements()) {
                float stableX = element.targetInitialized ? element.targetX : element.x;
                float stableY = element.targetInitialized ? element.targetY : element.y;
                float normalizedX = stableX / 1920f;
                float normalizedY = stableY / 1080f;
                positions.put(element.name, new NormalizedPosition(normalizedX, normalizedY));
            }
        }

        return positions;
    }

    @Exclude
    public void loadNormalizedPositions(Map<String, NormalizedPosition> positions) {
        if (RealClient.get == null || RealClient.get.manager == null) {
            return;
        }

        Hud hudModule = RealClient.get.manager.get(Hud.class);

        if (hudModule != null) {
            for (HudElement element : hudModule.getAllHudElements()) {
                NormalizedPosition pos = positions.get(element.name);
                if (pos != null) {
                    element.x = pos.x() * 1920f;
                    element.y = pos.y() * 1080f;
                    element.targetX = element.x;
                    element.targetY = element.y;
                    element.targetInitialized = true;
                    element.clearScreenAnchors();
                }
            }
        }
    }

    @Exclude
    public Map<String, JsonObject> snapshotElementStates() {
        Map<String, JsonObject> states = new HashMap<>();

        if (RealClient.get == null || RealClient.get.manager == null) {
            return states;
        }

        Hud hudModule = RealClient.get.manager.get(Hud.class);

        if (hudModule != null) {
            for (HudElement element : hudModule.getHudElements()) {
                JsonObject obj = new JsonObject();
                float stableX = element.targetInitialized ? element.targetX : element.x;
                float stableY = element.targetInitialized ? element.targetY : element.y;
                obj.addProperty("x", stableX / 1920f);
                obj.addProperty("y", stableY / 1080f);
                obj.addProperty("layer", element.layer);
                if (!element.enabled) {
                    obj.addProperty("enabled", false);
                }

                obj.addProperty("scale", element.scaleSetting.current);

                if (!"NONE".equals(element.getHorizontalAnchorName())) {
                    obj.addProperty("anchorX", element.getHorizontalAnchorName());
                    obj.addProperty("anchorXFraction", element.getHorizontalAnchorFraction());
                    obj.addProperty("anchorXOffset", element.getHorizontalAnchorOffset());
                }
                if (!"NONE".equals(element.getVerticalAnchorName())) {
                    obj.addProperty("anchorY", element.getVerticalAnchorName());
                    obj.addProperty("anchorYFraction", element.getVerticalAnchorFraction());
                    obj.addProperty("anchorYOffset", element.getVerticalAnchorOffset());
                }

                JsonObject settingsObj = new JsonObject();
                for (realclient.module.api.setting.impl.BooleanSetting bs : element.settings) {
                    settingsObj.addProperty(bs.name, bs.get());
                }
                for (realclient.module.api.setting.impl.BooleanSetting bs : element.bottomSettings) {
                    settingsObj.addProperty(bs.name, bs.get());
                }
                for (realclient.module.api.setting.impl.ModeSetting ms : element.modeSettings) {
                    settingsObj.addProperty("mode$" + ms.name, ms.currentMode);
                }
                for (realclient.module.api.setting.impl.ModeSetting ms : element.bottomModeSettings) {
                    settingsObj.addProperty("mode$" + ms.name, ms.currentMode);
                }
                for (realclient.module.api.setting.impl.MultiBooleanSetting mbs : element.multiBooleanSettings) {
                    settingsObj.add("multi$" + mbs.name, saveMultiBoolean(mbs));
                }
                for (realclient.module.api.setting.impl.MultiBooleanSetting mbs : element.bottomMultiBooleanSettings) {
                    settingsObj.add("multi$" + mbs.name, saveMultiBoolean(mbs));
                }
                for (realclient.module.api.setting.impl.SliderSetting slider : element.sliderSettings) {
                    settingsObj.addProperty("slider$" + slider.name, slider.get());
                }
                for (realclient.module.api.setting.impl.SliderSetting slider : element.bottomSliderSettings) {
                    settingsObj.addProperty("slider$" + slider.name, slider.get());
                }
                obj.add("settings", settingsObj);
                states.put(element.name, obj);
            }
        }

        return states;
    }

    @Exclude
    public void loadElementStates(Map<String, JsonObject> states) {
        if (RealClient.get == null || RealClient.get.manager == null) {
            return;
        }

        Hud hudModule = RealClient.get.manager.get(Hud.class);

        if (hudModule != null) {
            for (HudElement element : hudModule.getAllHudElements()) {
                JsonObject obj = states.get(element.name);
                if (obj != null) {
                    if (obj.has("x")) element.x = obj.get("x").getAsFloat() * 1920f;
                    if (obj.has("y")) element.y = obj.get("y").getAsFloat() * 1080f;
                    if (obj.has("layer")) element.layer = obj.get("layer").getAsInt();
                    if (obj.has("enabled")) element.enabled = obj.get("enabled").getAsBoolean();
                    if (obj.has("scale")) {
                        double sc = obj.get("scale").getAsDouble();
                        element.scaleSetting.setValue(sc);
                        element.scaleAnim.set(sc);
                    }
                    element.restoreScreenAnchors(
                            stringValue(obj, "anchorX", "NONE"),
                            floatValue(obj, "anchorXFraction", 0.0f),
                            floatValue(obj, "anchorXOffset", 0.0f),
                            stringValue(obj, "anchorY", "NONE"),
                            floatValue(obj, "anchorYFraction", 0.0f),
                            floatValue(obj, "anchorYOffset", 0.0f));
                    if (obj.has("settings") && obj.get("settings").isJsonObject()) {
                        JsonObject settingsObj = obj.getAsJsonObject("settings");
                        for (realclient.module.api.setting.impl.BooleanSetting bs : element.settings) {
                            if (settingsObj.has(bs.name)) bs.set(settingsObj.get(bs.name).getAsBoolean());
                        }
                        for (realclient.module.api.setting.impl.BooleanSetting bs : element.bottomSettings) {
                            if (settingsObj.has(bs.name)) bs.set(settingsObj.get(bs.name).getAsBoolean());
                        }
                        for (realclient.module.api.setting.impl.ModeSetting ms : element.modeSettings) {
                            String k = "mode$" + ms.name;
                            loadMode(settingsObj, k, ms);
                        }
                        for (realclient.module.api.setting.impl.ModeSetting ms : element.bottomModeSettings) {
                            String k = "mode$" + ms.name;
                            loadMode(settingsObj, k, ms);
                        }
                        for (realclient.module.api.setting.impl.MultiBooleanSetting mbs : element.multiBooleanSettings) {
                            loadMultiBoolean(settingsObj, "multi$" + mbs.name, mbs);
                        }
                        for (realclient.module.api.setting.impl.MultiBooleanSetting mbs : element.bottomMultiBooleanSettings) {
                            loadMultiBoolean(settingsObj, "multi$" + mbs.name, mbs);
                        }
                        for (realclient.module.api.setting.impl.SliderSetting slider : element.sliderSettings) {
                            loadSlider(settingsObj, "slider$" + slider.name, slider);
                        }
                        for (realclient.module.api.setting.impl.SliderSetting slider : element.bottomSliderSettings) {
                            loadSlider(settingsObj, "slider$" + slider.name, slider);
                        }
                    }
                    element.targetX = element.x;
                    element.targetY = element.y;
                    element.targetInitialized = true;
                }
            }
            hudModule.sortLayers();
        }
    }

    private static JsonObject saveMultiBoolean(
            realclient.module.api.setting.impl.MultiBooleanSetting setting) {
        JsonObject object = new JsonObject();
        for (realclient.module.api.setting.impl.BooleanSetting option : setting.settings) {
            object.addProperty(option.name, option.get());
        }
        return object;
    }

    private static void loadMultiBoolean(
            JsonObject settingsObject,
            String key,
            realclient.module.api.setting.impl.MultiBooleanSetting setting) {
        if (!settingsObject.has(key) || !settingsObject.get(key).isJsonObject()) return;
        JsonObject object = settingsObject.getAsJsonObject(key);
        for (realclient.module.api.setting.impl.BooleanSetting option : setting.settings) {
            if (object.has(option.name)) {
                option.set(object.get(option.name).getAsBoolean());
            }
        }
    }

    private static void loadSlider(JsonObject settingsObject, String key,
                                   realclient.module.api.setting.impl.SliderSetting setting) {
        if (!settingsObject.has(key)) return;
        try {
            double value = settingsObject.get(key).getAsDouble();
            if (Double.isFinite(value)) setting.setValue(Math.max(setting.minimum, Math.min(setting.maximum, value)));
        } catch (RuntimeException ignored) {
        }
    }
    @Exclude
    private static void loadMode(
            JsonObject settingsObject,
            String key,
            realclient.module.api.setting.impl.ModeSetting setting) {
        if (!settingsObject.has(key)) return;
        String value = settingsObject.get(key).getAsString();
        int index = setting.modes.indexOf(value);
        if (index >= 0) {
            setting.currentMode = value;
            setting.index = index;
        }
    }

    @Exclude
    private static String stringValue(JsonObject object, String key, String fallback) {
        try {
            return object.has(key) ? object.get(key).getAsString() : fallback;
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }
    @Exclude
    private static float floatValue(JsonObject object, String key, float fallback) {
        try {
            float value = object.has(key) ? object.get(key).getAsFloat() : fallback;
            return Float.isFinite(value) ? value : fallback;
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    public record NormalizedPosition(float x, float y) {}

    @Exclude
    public void resetHudElements() {
        if (RealClient.get == null || RealClient.get.manager == null) {
            return;
        }
        Hud hudModule = RealClient.get.manager.get(Hud.class);
        if (hudModule == null) {
            return;
        }
        for (HudElement element : hudModule.getAllHudElements()) {
            element.enabled = true;
            element.clearScreenAnchors();
            element.x = element.defaultX;
            element.y = element.defaultY;
            element.targetX = element.defaultX;
            element.targetY = element.defaultY;
            element.scaleSetting.setValue(element.scaleSetting.getDefault());
            element.scaleAnim.set(element.scaleSetting.getDefault());
            element.targetInitialized = false;
            for (realclient.module.api.setting.impl.BooleanSetting bs : element.settings) {
                bs.set(bs.getDefault());
            }
            for (realclient.module.api.setting.impl.BooleanSetting bs : element.bottomSettings) {
                bs.set(bs.getDefault());
            }
            for (realclient.module.api.setting.impl.ModeSetting ms : element.modeSettings) {
                ms.currentMode = ms.getDefault();
            }
            for (realclient.module.api.setting.impl.ModeSetting ms : element.bottomModeSettings) {
                ms.currentMode = ms.getDefault();
            }
        }
        hudModule.resetLayerOrder();
    }
}
