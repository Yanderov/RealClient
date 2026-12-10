package vesence.wui.api.storages.implement.helpertstorages.enumvar;

import java.util.ArrayList;
import java.util.List;
import vesence.Vesence;
import vesence.wui.client.modules.Module;
import vesence.wui.client.modules.impl.combat.Aura;
import vesence.wui.client.modules.impl.combat.tsaura.TSAura;
import vesence.wui.client.modules.impl.misc.NameProtect;
import vesence.wui.client.modules.impl.render.Interface;

/** Module lookup used by the wonderful GUI/HUD, answered from the client's module manager. */
public final class ModuleClass {
    public static final ModuleClass INSTANCE = new ModuleClass();
    public static Interface interfaceModule;

    public final Aura aura = new Aura();
    public final TSAura tsaura = new TSAura();
    public final NameProtect nameProtect = new NameProtect();

    private final List<Module> cache = new ArrayList<>();
    private int cachedSize = -1;

    private ModuleClass() {
    }

    public List<Module> getObject() {
        if (Vesence.get == null || Vesence.get.manager == null) return cache;
        List<vesence.module.api.Module> modules = Vesence.get.manager.getModules();
        if (modules.size() != cachedSize) {
            cache.clear();
            for (vesence.module.api.Module module : modules) {
                if (module.hiddenFromGui || module instanceof vesence.module.impl.visuals.HudToggleModule) continue;
                cache.add(Module.of(module));
            }
            cachedSize = modules.size();
        }
        return cache;
    }
}
