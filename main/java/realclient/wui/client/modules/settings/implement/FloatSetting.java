package realclient.wui.client.modules.settings.implement;

import java.util.function.Supplier;
import net.minecraft.util.math.MathHelper;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.wui.client.modules.settings.Setting;

public class FloatSetting extends Setting {
    private final SliderSetting backing;
    private boolean active;

    public FloatSetting(String name, float value, float min, float max, float increment) {
        this(new SliderSetting(name, value, min, max, increment, false));
    }

    public FloatSetting(SliderSetting backing) {
        super(backing.name);
        this.backing = backing;
    }

    public Number getValue() {
        return MathHelper.clamp(backing.get().floatValue(), getMin(), getMax());
    }

    public void setValue(float value) {
        backing.setValue(MathHelper.clamp(value, getMin(), getMax()));
    }

    public float get() {
        return getValue().floatValue();
    }

    public float getMin() {
        return (float) backing.getMin();
    }

    public float getMax() {
        return (float) backing.getMax();
    }

    public float getIncrement() {
        return (float) backing.getStep();
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
        backing.sliding = active;
    }

    public FloatSetting visible(Supplier<Boolean> state) {
        this.visible = state;
        return this;
    }

    @Override
    public SliderSetting backing() {
        return backing;
    }
}
