package realclient.module.impl.combat.newreleon.event.impl;

import net.minecraft.client.MinecraftClient;
import realclient.module.impl.combat.newreleon.event.NEWEvent;
import realclient.module.impl.combat.newreleon.event.types.NEWEventPhase;

public abstract class NEWTickEvent implements NEWEvent {
    private final MinecraftClient client;
    private final NEWEventPhase phase;

    private NEWTickEvent(MinecraftClient client, NEWEventPhase phase) {
        this.client = client;
        this.phase = phase;
    }

    public MinecraftClient getClient() {
        return client;
    }

    public NEWEventPhase getPhase() {
        return phase;
    }

    public boolean isPre() {
        return phase == NEWEventPhase.PRE;
    }

    public boolean isPost() {
        return phase == NEWEventPhase.POST;
    }

    public static final class NEWPre extends NEWTickEvent {
        public NEWPre(MinecraftClient client) {
            super(client, NEWEventPhase.PRE);
        }
    }

    public static final class NEWPost extends NEWTickEvent {
        public NEWPost(MinecraftClient client) {
            super(client, NEWEventPhase.POST);
        }
    }
}
