package realclient.module.impl.combat.aura;

import realclient.module.api.Category;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import net.minecraft.client.MinecraftClient;

public abstract class AuraModule extends Module {
    protected AuraModule(String name, String description, Category category) {
        super(name, category);
        this.description = description;
        CombatRuntime.ensureInitialized();
        CombatRuntime.registerModule(this);
    }

    protected final <T extends Setting<?>> T register(T setting) {
        addSetting(setting);
        return setting;
    }

    public final boolean isEnabled() {
        return enable;
    }

    public final void setEnabled(boolean enabled) {
        setState(enabled);
    }

    @Override
    public void setState(boolean enabled) {
        if (this.enable == enabled) return;
        if (Module.PROFILE_SWAP_MODE) {
            // Profile swap during a background tick: flip registrations only, so subclass
            // lifecycle resets (target release, attack timing) do not fire every bot tick.
            this.enable = enabled;
            try {
                if (enabled) {
                    realclient.event.EventManager.register(this);
                    CombatRuntime.getEventBus().register(this);
                } else {
                    CombatRuntime.getEventBus().unregister(this);
                    realclient.event.EventManager.unregister(this);
                }
            } catch (Throwable ignored) {
            }
            return;
        }
        super.setState(enabled);
    }

    @Override
    public void setEnable(boolean enabled) {
        setState(enabled);
    }

    public void onTick(MinecraftClient client) {
    }

    @Override
    public void onEnable() {
        super.onEnable();
        // super can fail and leave enable=false; do not keep a live listener then.
        if (this.enable) {
            CombatRuntime.getEventBus().register(this);
        }
    }

    @Override
    public void onDisable() {
        CombatRuntime.getEventBus().unregister(this);
        super.onDisable();
    }
}
