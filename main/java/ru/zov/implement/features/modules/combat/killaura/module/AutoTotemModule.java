package ru.zov.implement.features.modules.combat.killaura.module;

import ru.zov.implement.features.modules.combat.killaura.ui.ModuleTab;
import realclient.module.impl.combat.AutoTotem;

public final class AutoTotemModule extends Module {
    public static final AutoTotemModule INSTANCE = new AutoTotemModule();

    private AutoTotemModule() {
        super(ModuleTab.COMBAT, "Auto Totem Bridge");
    }

    private AutoTotem delegate() {
        return AutoTotem.INSTANCE;
    }

    @Override
    public boolean isState() {
        AutoTotem delegate = delegate();
        return delegate != null && delegate.enable;
    }

    public boolean trigger() {
        AutoTotem delegate = delegate();
        return delegate != null && delegate.isProtectingNow();
    }
}
