package vesence.wui;

import java.util.Set;
import vesence.wui.api.storages.implement.DragStorage;
import vesence.wui.api.storages.implement.ThemeStorage;
import vesence.wui.api.utils.draggable.Draggable;
import vesence.wui.client.modules.Module;

/** Minimal wonderful environment for the ported GUI/HUD, backed by the client's own systems. */
public final class Wonderful {
    public static final Wonderful INSTANCE = new Wonderful();

    public final ThemeStorage themeStorage = new ThemeStorage();
    public final TpsCalc tpsCalc = new TpsCalc();
    public final StaffStore staffStorage = new StaffStore();
    public final Object localizationStorage = null;

    private Wonderful() {
    }

    public static Draggable draggable(Module module, String name, float x, float y) {
        Draggable draggable = new Draggable(module, name, x, y);
        DragStorage.draggables.put(name, draggable);
        DragStorage.applySaved(draggable);
        return draggable;
    }

    public static final class TpsCalc {
        public float getTPS() {
            try {
                return vesence.wonderful.runtime.WonderfulRuntime.getInstance().getTpsCalculator().getTps();
            } catch (Throwable ignored) {
                return 20.0f;
            }
        }
    }

    public static final class StaffStore {
        public boolean isStaff(String name) {
            return vesence.utils.staff.StaffStorage.isStaff(name);
        }

        public Set<String> getStaffs() {
            return vesence.utils.staff.StaffStorage.getStaff();
        }
    }
}
