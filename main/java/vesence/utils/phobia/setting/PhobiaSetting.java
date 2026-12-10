package vesence.utils.phobia.setting;

import java.util.function.Supplier;

/** Общий API настроек Phobia поверх настроек клиента: именно его используют портированные классы. */
public interface PhobiaSetting {
    String getName();

    String getConfigKey();

    PhobiaSetting configKey(String key);

    PhobiaSetting visibleWhen(Supplier<Boolean> visible);

    PhobiaSetting setChangeListener(Runnable listener);

    /** Вызывается модулем каждый тик: срабатывает слушатель, если значение изменилось. */
    void pollChange();
}
