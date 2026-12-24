package realclient.module.impl.combat.aura.event.impl;

import net.minecraft.client.MinecraftClient;
import realclient.module.impl.combat.aura.event.AuraEvent;
import realclient.module.impl.combat.aura.event.types.EventPhase;

public abstract class TickEvent implements AuraEvent {
    private final MinecraftClient client;
    private final EventPhase phase;

    private TickEvent(MinecraftClient client, EventPhase phase) {
        this.client = client;
        this.phase = phase;
    }

    public MinecraftClient getClient() {
        return client;
    }

    public EventPhase getPhase() {
        return phase;
    }

    public boolean isPre() {
        return phase == EventPhase.PRE;
    }

    public boolean isPost() {
        return phase == EventPhase.POST;
    }

    public static final class NEWPre extends TickEvent {
        public NEWPre(MinecraftClient client) {
            super(client, EventPhase.PRE);
        }
    }

    public static final class NEWPost extends TickEvent {
        public NEWPost(MinecraftClient client) {
            super(client, EventPhase.POST);
        }
    }
}
