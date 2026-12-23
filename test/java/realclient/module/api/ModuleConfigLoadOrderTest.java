package realclient.module.api;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import realclient.module.api.setting.impl.StringSetting;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ModuleConfigLoadOrderTest {
    @Test void restoresSettingsBeforeEnablingModule() {
        ValidatingModule module = new ValidatingModule();
        JsonObject settings = new JsonObject();
        settings.addProperty("Required", "ready");
        JsonObject config = new JsonObject();
        config.add("Settings", settings);
        config.addProperty("enable", true);

        module.load(config);

        assertEquals("ready", module.valueSeenAtEnable);
    }

    @IModule(name = "ConfigLoadOrderTest", category = Category.MISC, bind = -1)
    private static final class ValidatingModule extends Module {
        private final StringSetting required = new StringSetting("Required", "missing");
        private String valueSeenAtEnable;

        private ValidatingModule() {
            addSetting(required);
        }

        @Override public void setState(boolean value) {
            if (value) valueSeenAtEnable = required.get();
            enable = value;
        }
    }
}
