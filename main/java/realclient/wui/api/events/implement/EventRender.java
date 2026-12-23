package realclient.wui.api.events.implement;

import realclient.wui.api.utils.render.WContext;

public class EventRender {
    public static class Default {
        private final WContext context;
        private final float partialTicks;

        public Default(WContext context, float partialTicks) {
            this.context = context;
            this.partialTicks = partialTicks;
        }

        public WContext getContext() {
            return context;
        }

        public float getPartialTicks() {
            return partialTicks;
        }
    }
}
