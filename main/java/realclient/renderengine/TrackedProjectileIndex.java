package realclient.renderengine;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.TridentEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Environment(EnvType.CLIENT)
public final class TrackedProjectileIndex {
    private static final ArrayList<Entity> PROJECTILES = new ArrayList<>(32);
    private static final List<Entity> VIEW = Collections.unmodifiableList(PROJECTILES);

    private static ClientWorld world;

    static {
        ClientEntityEvents.ENTITY_LOAD.register((entity, eventWorld) -> {
            if (eventWorld == world && isTracked(entity) && !PROJECTILES.contains(entity)) {
                PROJECTILES.add(entity);
            }
        });
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, eventWorld) -> {
            if (eventWorld == world && isTracked(entity)) {
                PROJECTILES.remove(entity);
            }
        });
    }

    private TrackedProjectileIndex() {
    }

    public static List<Entity> projectiles(ClientWorld currentWorld) {
        if (world != currentWorld) {
            rebuild(currentWorld);
        }
        return VIEW;
    }

    private static void rebuild(ClientWorld currentWorld) {
        world = currentWorld;
        PROJECTILES.clear();
        if (currentWorld == null) return;
        for (Entity entity : currentWorld.getEntities()) {
            if (isTracked(entity)) {
                PROJECTILES.add(entity);
            }
        }
    }

    private static boolean isTracked(Entity entity) {
        return entity instanceof EnderPearlEntity
                || entity instanceof ArrowEntity
                || entity instanceof TridentEntity;
    }
}
