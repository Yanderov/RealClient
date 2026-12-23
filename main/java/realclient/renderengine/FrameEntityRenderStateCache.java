package realclient.renderengine;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntIterator;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;

@Environment(EnvType.CLIENT)
public final class FrameEntityRenderStateCache {
    private static final Int2ObjectOpenHashMap<Entry> STATES = new Int2ObjectOpenHashMap<>();
    private static ClientWorld world;
    private static int generation;

    private FrameEntityRenderStateCache() {
    }

    public static void releaseIfWorldChanged(ClientWorld currentWorld) {
        if (world != currentWorld) {
            STATES.clear();
            world = currentWorld;
            generation = 0;
        }
    }

    public static void beginFrame(ClientWorld currentWorld) {
        releaseIfWorldChanged(currentWorld);
        generation++;
        if (generation == 0) {
            STATES.clear();
            generation = 1;
        } else if ((generation & 255) == 0) {
            IntIterator ids = STATES.keySet().iterator();
            while (ids.hasNext()) {
                Entry entry = STATES.get(ids.nextInt());
                if (entry == null || entry.generation < generation - 1) ids.remove();
            }
        }
    }

    public static void remember(Entity entity, float tickDelta, EntityRenderState state) {
        if (entity == null || state == null) return;
        int id = entity.getId();
        Entry entry = STATES.get(id);
        if (entry == null) {
            entry = new Entry();
            STATES.put(id, entry);
        }
        entry.entity = entity;
        entry.tickDeltaBits = Float.floatToIntBits(tickDelta);
        entry.state = state;
        entry.generation = generation;
    }

    public static <S extends EntityRenderState> S get(Entity entity, float tickDelta, Class<S> stateType) {
        if (entity == null || stateType == null) return null;
        Entry entry = STATES.get(entity.getId());
        if (entry == null || entry.generation != generation || entry.entity != entity
                || entry.tickDeltaBits != Float.floatToIntBits(tickDelta)
                || !stateType.isInstance(entry.state)) {
            return null;
        }
        return stateType.cast(entry.state);
    }

    private static final class Entry {
        Entity entity;
        EntityRenderState state;
        int tickDeltaBits;
        int generation;
    }
}
