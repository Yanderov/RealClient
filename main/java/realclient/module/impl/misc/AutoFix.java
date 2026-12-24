package realclient.module.impl.misc;

import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;

/** Dimasik AutoFix: after PvP mode ends (anti-relog message), runs /fix all plus optional /heal or /feed (mutually exclusive). */
@IModule(name = "AutoFix", description = "Чинит предметы после окончания PVP режима", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoFix extends Module {
    private final BooleanSetting pisatHeal = new BooleanSetting("Писать /heal", false) {
        @Override
        public void set(boolean flag) {
            super.set(flag);
            if (flag && AutoFix.this.pisatFeed != null) {
                AutoFix.this.pisatFeed.set(false);
            }
        }
    };
    private final BooleanSetting pisatFeed = new BooleanSetting("Писать /feed", false) {
        @Override
        public void set(boolean flag) {
            super.set(flag);
            if (flag) {
                AutoFix.this.pisatHeal.set(false);
            }
        }
    };
    private long timestamp;

    public AutoFix() {
        this.addSettings(pisatHeal, pisatFeed);
    }

    @Override
    public void onEnable() {
        this.timestamp = 0L;
        super.onEnable();
    }

    private void sendText(String text) {
        if (mc.player != null && mc.getNetworkHandler() != null) {
            mc.player.networkHandler.sendChatMessage(text);
        }
    }

    @EventInit
    public void onPacketReceive(EventPacket event) {
        if (event.isReceive() && mc.player != null && mc.world != null) {
            if (event.getPacket() instanceof GameMessageS2CPacket chatPacket) {
                String text = chatPacket.content().getString().toLowerCase(Locale.ROOT);
                if (text.contains("антирелог") && (text.contains("pvp режим закончился") || text.contains("пвп режим закончился"))) {
                    ClientPlayNetworkHandler clientPacketListener = mc.getNetworkHandler();
                    mc.execute(() -> {
                        if (this.enable && mc.player != null && mc.getNetworkHandler() == clientPacketListener) {
                            long time = System.currentTimeMillis();
                            if (time - this.timestamp >= 1000L) {
                                this.timestamp = time;
                                sendText("/fix all");
                                if (this.pisatHeal.get()) {
                                    sendText("/heal");
                                } else if (this.pisatFeed.get()) {
                                    sendText("/feed");
                                }
                            }
                        }
                    });
                }
            }
        }
    }
}
