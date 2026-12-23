package realclient.module.impl.visuals.elements.simple;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import realclient.module.api.Category;
import realclient.utils.macro.MacroManager;

/** Macro list (key -> command), same look as Keybinds. */
@Environment(EnvType.CLIENT)
public class SimpleMacroListElement extends PillListElement {
    /** Key names are resolved once per key code instead of every frame. */
    private static final Map<Integer, String> KEY_NAMES = new HashMap<>();

    public SimpleMacroListElement() {
        super("Macros", 10f, 380f);
    }

    @Override
    protected String title() {
        return "Macros";
    }

    @Override
    protected String headerIcon() {
        return Category.MISC.getIcon();
    }

    @Override
    protected List<Row> rows() {
        List<Row> rows = newRows();
        for (Map.Entry<Integer, String> entry : MacroManager.getInstance().getMacros().entrySet()) {
            String key = KEY_NAMES.computeIfAbsent(entry.getKey(),
                    code -> InputUtil.fromKeyCode(new KeyInput(code, 0, 0)).getLocalizedText().getString());
            String command = entry.getValue();
            // full command is shown; the pill grows instead of cutting it
            rows.add(new Row(entry.getKey() + ":" + entry.getValue(), Category.MISC.getIcon(), command,
                    key.toUpperCase(Locale.ROOT), 0));
            if (rows.size() >= 10) break;
        }
        return rows;
    }
}
