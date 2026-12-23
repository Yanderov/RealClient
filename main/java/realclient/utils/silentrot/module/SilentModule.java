package realclient.utils.silentrot.module;

import java.util.ArrayList;
import java.util.List;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.utils.silentrot.setting.SilentSetting;

/**
 * Основа портированных модулей Silent: {@code register(setting)} как в оригинале (настройка добавляется в модуль и
 * возвращается), плюс опрос слушателей изменения настроек.
 */
public abstract class SilentModule extends Module {
    private final List<Setting<?>> registered = new ArrayList<>();

    protected <S extends Setting<?>> S register(S setting) {
        this.registered.add(setting);
        this.addSettings(new Setting[]{setting});
        return setting;
    }

    public List<Setting<?>> registeredSettings() {
        return this.registered;
    }

    /** Вызывать из тик-обработчика наследника. */
    protected void pollSettingListeners() {
        for (Setting<?> setting : this.registered) {
            if (setting instanceof SilentSetting silentrot) {
                silentrot.pollChange();
            }
        }
    }

    public boolean isEnabled() {
        return this.enable;
    }

    protected void onStateChanged() {
    }
}
