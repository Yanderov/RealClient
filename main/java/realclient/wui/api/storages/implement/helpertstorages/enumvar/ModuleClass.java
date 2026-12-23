package realclient.wui.api.storages.implement.helpertstorages.enumvar;

import java.util.ArrayList;
import java.util.List;
import realclient.RealClient;
import realclient.wui.client.modules.Module;
import realclient.wui.client.modules.impl.combat.Aura;
import realclient.wui.client.modules.impl.combat.tsaura.TSAura;
import realclient.wui.client.modules.impl.misc.NameProtect;
import realclient.wui.client.modules.impl.render.Interface;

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
        if (RealClient.get == null || RealClient.get.manager == null) return cache;
        List<realclient.module.api.Module> modules = RealClient.get.manager.getModules();
        if (modules.size() != cachedSize) {
            cache.clear();
            for (realclient.module.api.Module module : modules) {
                if (module.hiddenFromGui || module instanceof realclient.module.impl.visuals.HudToggleModule) continue;
                cache.add(Module.of(module));
            }
            cachedSize = modules.size();
        }
        return cache;
    }
}
