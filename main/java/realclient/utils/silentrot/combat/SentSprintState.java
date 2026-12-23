package realclient.utils.silentrot.combat;

import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import realclient.event.EventInit;
import realclient.event.impl.EventChangeWorld;
import realclient.event.impl.EventPacketPostSend;

/** Какой спринт увидел сервер (Silent SentSprintState). */
public final class SentSprintState {

    public static final SentSprintState INSTANCE = new SentSprintState();

    private volatile boolean sprinting;

    public static void recordSent(Packet<?> packet) {
        if (packet instanceof ClientCommandC2SPacket command) {
            if (command.getMode() == ClientCommandC2SPacket.Mode.START_SPRINTING) {
                INSTANCE.sprinting = true;
            } else if (command.getMode() == ClientCommandC2SPacket.Mode.STOP_SPRINTING) {
                INSTANCE.sprinting = false;
            }
        }
    }

    private SentSprintState() {
    }

    @EventInit
    public void onWorldJoin(EventChangeWorld event) {
        this.sprinting = false;
    }

    public static boolean isServerSprinting() {
        return INSTANCE.sprinting;
    }

    @EventInit
    public void onPacketSent(EventPacketPostSend event) {
        recordSent(event.getPacket());
    }

    public static void setServerSprinting(boolean sprinting) {
        INSTANCE.sprinting = sprinting;
    }

    public void setSprinting(boolean sprinting) {
        this.sprinting = sprinting;
    }
}
