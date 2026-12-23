package realclient.utils.silentrot.combat;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import realclient.utils.silentrot.util.MillisecondTimer;
import net.minecraft.entity.LivingEntity;

public final class TargetTimers {

    private static final ReferenceQueue<LivingEntity> STALE_ENTITIES = new ReferenceQueue<>();

    private static final Map<EntityKey, MillisecondTimer> TIMERS = new HashMap<>();

    public static synchronized void reset(LivingEntity entity) {
        removeStaleEntities();
        TIMERS.computeIfAbsent(new EntityKey(entity, STALE_ENTITIES), entityKey -> new MillisecondTimer()).reset();
    }

    private static void removeStaleEntities() {
        EntityKey entityKey;
        while ((entityKey = (EntityKey) STALE_ENTITIES.poll()) != null) {
            TIMERS.remove(entityKey);
        }
    }

    public static synchronized boolean hasRecentSwing(LivingEntity entity, long var1) {
        removeStaleEntities();
        MillisecondTimer millisecondTimer = TIMERS.get(new EntityKey(entity, null));
        return millisecondTimer != null && !millisecondTimer.finished(var1);
    }

    private TargetTimers() {
    }

    static final class EntityKey extends WeakReference<LivingEntity> {

        private final int hash;

        @Override
        public boolean equals(Object var1) {
            return this == var1 ? true : var1 instanceof EntityKey entityKey && this.get() != null && this.get() == entityKey.get();
        }

        @Override
        public int hashCode() {
            return this.hash;
        }

        private EntityKey(LivingEntity entity, ReferenceQueue<LivingEntity> referenceQueue) {
            super(entity, referenceQueue);
            this.hash = System.identityHashCode(entity);
        }
    }
}
