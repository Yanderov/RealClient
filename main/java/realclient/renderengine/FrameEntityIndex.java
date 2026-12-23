package realclient.renderengine;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Environment(EnvType.CLIENT)
public final class FrameEntityIndex {
    private static final ArrayList<Entity> ENTITIES = new ArrayList<>(256);
    private static final ArrayList<PlayerEntity> PLAYERS = new ArrayList<>(64);
    private static final List<Entity> ENTITY_VIEW = Collections.unmodifiableList(ENTITIES);
    private static final List<PlayerEntity> PLAYER_VIEW = Collections.unmodifiableList(PLAYERS);

    private static ClientWorld world;
    private static int generation;

    private FrameEntityIndex() {
    }

    public static void beginFrame(ClientWorld currentWorld) {
        world = currentWorld;
        ENTITIES.clear();
        PLAYERS.clear();
        if (currentWorld != null) {
            for (Entity entity : currentWorld.getEntities()) {
                ENTITIES.add(entity);
            }
            PLAYERS.addAll(currentWorld.getPlayers());
        }
        generation++;
    }

    public static List<Entity> entities(ClientWorld currentWorld) {
        ensureWorld(currentWorld);
        return ENTITY_VIEW;
    }

    public static List<PlayerEntity> players(ClientWorld currentWorld) {
        ensureWorld(currentWorld);
        return PLAYER_VIEW;
    }

    public static int generation() {
        return generation;
    }

    private static void ensureWorld(ClientWorld currentWorld) {
        if (world != currentWorld) {
            beginFrame(currentWorld);
        }
    }
}
