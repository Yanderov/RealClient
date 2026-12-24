package realclient.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.SliderSetting;

/** Dimasik PearlBoost: adds the configured Y boost on server teleports (pearl landings). */
@IModule(name = "PearlBoost", description = "Увеличивает буст эндер-жемчуга по Y", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public class PearlBoost extends Module {
    private final SliderSetting znachenieBusta = new SliderSetting("Значение буста", 1.2, 0.0, 3.0, 0.1);

    public PearlBoost() {
        this.addSettings(znachenieBusta);
    }

    @EventInit
    public void onPacketReceive(EventPacket event) {
        if (event.isReceive() && event.getPacket() instanceof PlayerPositionLookS2CPacket
                && mc.player != null && mc.world != null) {
            float boost = znachenieBusta.get().floatValue();
            mc.execute(() -> {
                if (mc.player != null) {
                    mc.player.setPosition(mc.player.getX(), mc.player.getY() + boost, mc.player.getZ());
                }
            });
        }
    }
}
