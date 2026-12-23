package realclient.module.impl.misc;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.SliderSetting;

@IModule(name = "ItemScroller", description = "Быстрое перекладывание предметов", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class ItemScroller extends Module {

    public static ItemScroller INSTANCE;

    public final SliderSetting delay = new SliderSetting("Задержка", 50.0, 0.0, 200.0, 1.0);

    private long lastQuickMoveAt;

    public ItemScroller() {
        INSTANCE = this;
        this.addSettings(new Setting[]{this.delay});
    }

    public boolean canQuickMove() {
        long now = System.currentTimeMillis();
        if (now - this.lastQuickMoveAt < this.delay.get().longValue()) {
            return false;
        }
        this.lastQuickMoveAt = now;
        return true;
    }

    public void resetTimer() {
        this.lastQuickMoveAt = 0L;
    }

    @Override
    public void onDisable() {
        this.resetTimer();
        super.onDisable();
    }
}
