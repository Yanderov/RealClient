package vesence.utils.phobia.module;

import java.util.ArrayList;
import java.util.List;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.utils.phobia.setting.PhobiaSetting;

/**
 * Основа портированных модулей Phobia: {@code register(setting)} как в оригинале (настройка добавляется в модуль и
 * возвращается), плюс опрос слушателей изменения настроек.
 */
public abstract class PhobiaModule extends Module {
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
            if (setting instanceof PhobiaSetting phobia) {
                phobia.pollChange();
            }
        }
    }

    public boolean isEnabled() {
        return this.enable;
    }

    protected void onStateChanged() {
    }
}
