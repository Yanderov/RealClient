package realclient.wui.client.modules.settings.implement;

import java.awt.Color;
import java.util.function.Supplier;
import realclient.module.api.setting.impl.HueSetting;
import realclient.wui.client.modules.settings.Setting;

/** Wonderful-GUI bridge for a HueSetting: shown with the shared color picker panel. */
public class ColorSetting extends Setting {
    private final HueSetting backing;

    public ColorSetting(HueSetting backing) {
        super(backing.name);
        this.backing = backing;
    }

    public HueSetting hue() {
        return backing;
    }

    public int getColorRgb() {
        return backing.getColor().getRGB();
    }

    public float getHue() {
        return backing.getHue();
    }

    public void setHue(float hue) {
        backing.current = Math.max(0f, Math.min(1f, hue)) * backing.maximum;
    }

    public float getSaturation() {
        return backing.saturation;
    }

    public void setSaturation(float saturation) {
        backing.saturation = Math.max(0f, Math.min(1f, saturation));
    }

    public float getBrightness() {
        return backing.brightness;
    }

    public void setBrightness(float brightness) {
        backing.brightness = Math.max(0f, Math.min(1f, brightness));
    }

    public float getAlphaValue() {
        return backing.alpha;
    }

    public void setAlphaValue(float alpha) {
        backing.alpha = Math.max(0f, Math.min(1f, alpha));
    }

    public void setColor(Color color) {
        backing.setColor(color);
    }

    public ColorSetting visible(Supplier<Boolean> state) {
        this.visible = state;
        return this;
    }

    @Override
    public HueSetting backing() {
        return backing;
    }
}
