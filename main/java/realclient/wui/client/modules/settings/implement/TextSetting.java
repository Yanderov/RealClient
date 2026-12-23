package realclient.wui.client.modules.settings.implement;

import java.util.function.Supplier;
import realclient.module.api.setting.impl.StringSetting;
import realclient.wui.client.modules.settings.Setting;

public class TextSetting extends Setting {
    private final StringSetting backing;

    public TextSetting(String name, String text) {
        this(name, text, 32);
    }

    public TextSetting(String name, String text, int maxLength) {
        this(new StringSetting(name, text == null ? "" : text, Math.max(1, maxLength)));
    }

    public TextSetting(StringSetting backing) {
        super(backing.name);
        this.backing = backing;
    }

    public String getText() {
        return backing.get();
    }

    public int getMaxLength() {
        return backing.maxLength;
    }

    public void setText(String text) {
        if (text == null) {
            backing.set("");
            return;
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < text.length() && builder.length() < getMaxLength(); i++) {
            char chr = text.charAt(i);
            if (!Character.isISOControl(chr)) builder.append(chr);
        }
        backing.set(builder.toString());
    }

    public String get() {
        return getText();
    }

    public TextSetting visible(Supplier<Boolean> state) {
        this.visible = state;
        return this;
    }

    @Override
    public StringSetting backing() {
        return backing;
    }
}
