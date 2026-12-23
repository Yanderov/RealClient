package realclient.wui.client.modules.settings;

import java.awt.Color;
import java.util.function.Supplier;
import realclient.wui.api.QClient;

/**
 * Bridge for the wonderful GUI: the same API as wonderful's settings, but every value lives in the
 * client's own setting ({@link #backing()}), so configs and modules keep working unchanged.
 */
public abstract class Setting implements QClient {
    private final String name;
    public Supplier<Boolean> visible = () -> true;
    public Color color = Color.WHITE;

    protected Setting(String name) {
        this.name = name;
    }

    public String name() {
        // Live from the backing setting: a cached copy went stale when code renamed the backing
        // setting at runtime (AutoSell's Start <-> Stop button never changed its label).
        realclient.module.api.setting.Setting<?> backing = backing();
        return backing != null && backing.name != null ? backing.name : name;
    }

    public Boolean visible() {
        realclient.module.api.setting.Setting<?> backing = backing();
        if (backing != null && backing.hidden != null && Boolean.TRUE.equals(backing.hidden.get())) return false;
        return visible.get();
    }

    public String displayName() {
        return name();
    }

    /** The client setting that stores the value. */
    public abstract realclient.module.api.setting.Setting<?> backing();
}
