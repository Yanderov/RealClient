package realclient.utils.silentrot.setting;

import java.util.function.Supplier;

/** Общий API настроек Silent поверх настроек клиента: именно его используют портированные классы. */
public interface SilentSetting {
    String getName();

    String getConfigKey();

    SilentSetting configKey(String key);

    SilentSetting visibleWhen(Supplier<Boolean> visible);

    SilentSetting setChangeListener(Runnable listener);

    /** Вызывается модулем каждый тик: срабатывает слушатель, если значение изменилось. */
    void pollChange();
}
