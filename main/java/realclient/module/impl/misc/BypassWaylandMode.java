package realclient.module.impl.misc;

public enum BypassWaylandMode {
    NONE("Без ошибки", 0, ""),
    WAYLAND("Wayland", 18, "display_server_not_supported"),
    REJECTED("Подключение отклонено", 6, "desk_rt_rejected"),
    AUTH_FAILED("Ошибка авторизации", 3, "desk_rt_auth_failed"),
    ACL_DENIED("Доступ запрещён", 14, "desk_rt_acl_denied"),
    NO_CAPTURE_PERMISSIONS("Нет разрешения на захват экрана", 21, "desk_rt_no_capture_permissions"),
    INVALID_VERSION("Несовместимая версия", 5, "desk_rt_invalid_ver"),
    LOGON_DISABLED("Удалённый вход отключён", 7, "desk_rt_logon_disabled"),
    TWO_FACTOR_FAILED("Ошибка двухфакторной авторизации", 23, "desk_rt_two_factor_auth_failed"),
    TWO_FACTOR_UNSUPPORTED("Двухфакторная авторизация не поддерживается", 24, "desk_rt_two_factor_auth_not_supported"),
    RESTARTING("Удалённый клиент перезапускается", 13, "desk_rt_restarting"),
    USER_CLOSE("Сеанс завершён пользователем", 4, "desk_rt_user_close"),
    PROTOCOL_ERROR("Ошибка протокола", 25, "desk_rt_protocol_error"),
    INTERNAL_ERROR("Внутренняя ошибка", 26, "desk_rt_internal_error"),
    FREEZE("Freeze", -1, "freeze"),
    CRASH_ANYDESK("Краш аника", -2, "crash_anydesk");

    private final String text;
    private final int count;
    private final String label;

    BypassWaylandMode(String text, int count, String label) {
        this.text = text;
        this.count = count;
        this.label = label;
    }

    public String readText() { return this.text; }
    public int readCount() { return this.count; }
    public String getLabel() { return this.label; }

    public static BypassWaylandMode computeBypassWaylandMode(String text) {
        for (BypassWaylandMode mode : values()) {
            if (mode.text.equals(text)) return mode;
        }
        return NONE;
    }

    public static BypassWaylandMode resolveBypassWaylandMode(String label) {
        for (BypassWaylandMode mode : values()) {
            if (mode.label.equals(label)) return mode;
        }
        return NONE;
    }
}
