package realclient.module.impl.misc;

public enum WaylandStage {
    NONE("Без ошибки", ""),
    WAYLAND("Wayland", "Wayland login screen is not supported"),
    NO_DISPLAYS("Нет дисплеев", "No displays"),
    REJECTED("Подключение запрещено", "Connection not allowed"),
    IP_BLOCKED("IP заблокирован", "Your ip is blocked by the peer"),
    OFFLINE("Не в сети", "Offline"),
    PASSWORD("Неверный пароль", "Wrong Password"),
    NO_PASSWORD("Нет доступа по паролю", "No Password Access"),
    TWO_FACTOR("Неверный код 2FA", "Wrong 2FA Code"),
    TOO_MANY_ATTEMPTS("Слишком много попыток", "Too many wrong attempts"),
    TRY_LATER("Повторите через минуту", "Please try 1 minute later"),
    DESKTOP_NOT_READY("Рабочий стол не готов", "Desktop session not ready"),
    DESKTOP_NOT_INITIALIZED("Рабочий стол не инициализирован", "Desktop env is not inited"),
    PRIVACY("Режим приватности", "Someone turns on privacy mode, exit"),
    WINDOW_CLOSED("Главное окно закрыто", "The main window is not open"),
    CUSTOM("Своя ошибка", ""),
    FREEZE("Freeze", "freeze");

    private final String text;
    private final String label;

    WaylandStage(String text, String label) {
        this.text = text;
        this.label = label;
    }

    public String readText() { return this.text; }
    public String getLabel() { return this.label; }

    public static WaylandStage computeWaylandStage(String text) {
        for (WaylandStage stage : values()) {
            if (stage.text.equals(text)) return stage;
        }
        return NONE;
    }
}
