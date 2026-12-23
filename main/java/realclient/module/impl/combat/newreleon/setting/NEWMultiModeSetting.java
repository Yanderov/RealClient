package realclient.module.impl.combat.newreleon.setting;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;

public class NEWMultiModeSetting extends MultiBooleanSetting {
    private final List<String> modes;

    public NEWMultiModeSetting(String name, String description, String[] modes, String... selected) {
        super(name, createSettings(modes, selected));
        this.modes = List.copyOf(Arrays.asList(modes));
    }

    private static BooleanSetting[] createSettings(String[] modes, String[] selected) {
        Set<String> defaults = new LinkedHashSet<>(Arrays.asList(selected));
        List<BooleanSetting> result = new ArrayList<>(modes.length);
        for (String mode : modes) {
            result.add(new BooleanSetting(displayMode(mode), defaults.contains(mode)));
        }
        return result.toArray(BooleanSetting[]::new);
    }

    public Set<String> getValue() {
        Set<String> selected = new LinkedHashSet<>();
        for (int i = 0; i < settings.size() && i < modes.size(); i++) {
            if (settings.get(i).get()) selected.add(modes.get(i));
        }
        return selected;
    }

    public List<String> getModes() {
        return modes;
    }

    public boolean isSelected(String mode) {
        for (int i = 0; i < modes.size() && i < settings.size(); i++) {
            if (modes.get(i).equalsIgnoreCase(mode)) return settings.get(i).get();
        }
        return false;
    }

    public void setSelected(String mode, boolean selected) {
        for (int i = 0; i < modes.size() && i < settings.size(); i++) {
            if (modes.get(i).equalsIgnoreCase(mode)) settings.get(i).set(selected);
        }
    }

    public int selectedCount() {
        return getValue().size();
    }

    public NEWMultiModeSetting visibleWhen(Supplier<Boolean> visible) {
        hidden(() -> !Boolean.TRUE.equals(visible.get()));
        return this;
    }

    private static String displayMode(String mode) {
        return switch (mode) {
            case "Players" -> "Игроки";
            case "Naked Players" -> "Игроки без брони";
            case "Mobs" -> "Мобы";
            case "Animals" -> "Животные";
            case "Friends" -> "Друзья";
            case "Armor Stands" -> "Стойки для брони";
            case "Invisible" -> "Невидимые";
            case "Only Critical" -> "Только криты";
            case "Break Shield" -> "Ломать щит";
            case "Release Shield" -> "Отпускать щит";
            case "Pause While Using" -> "Пауза при использовании";
            case "Ignore Walls" -> "Игнорировать стены";
            case "Hit Chance" -> "Шанс удара";
            case "Sync TPS" -> "Синхронизация TPS";
            default -> mode;
        };
    }
}
