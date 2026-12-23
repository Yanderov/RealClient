package realclient.utils.silentrot.staff;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public final class SocialPlayerSnapshot {

    private static Method disconnected;

    private static boolean initialized;

    private static Method name;

    private static Method group;

    private static Method states;

    private static Method uuid;

    private static Method manager;

    public static List<Player> players() {
        if (!initialized) {
            initialized = true;
            try {
                Class type = Class.forName("de.maxhenkel.voicechat.voice.client.ClientManager");
                Class type2 = Class.forName("de.maxhenkel.voicechat.voice.common.PlayerState");
                manager = type.getMethod("getPlayerStateManager");
                states = manager.getReturnType().getMethod("getPlayerStates", boolean.class);
                uuid = type2.getMethod("getUuid");
                name = type2.getMethod("getName");
                disconnected = type2.getMethod("isDisconnected");
                try {
                    group = type2.getMethod("getGroup");
                } catch (NoSuchMethodException failure) {
                    group = null;
                }
            } catch (LinkageError | RuntimeException | ReflectiveOperationException failure2) {
                manager = null;
            }
        }
        if (manager == null) {
            return List.of();
        } else {
            try {
                Object var12 = manager.invoke(null);
                if (var12 != null && states.invoke(var12, false) instanceof Collection list) {
                    ArrayList<Player> players = new ArrayList();
                    for (Object var4 : list) {
                        if (Boolean.FALSE.equals(disconnected.invoke(var4))) {
                            Object var5 = uuid.invoke(var4);
                            Object var6 = name.invoke(var4);
                            if (var5 instanceof UUID uUID && var6 instanceof String name2 && name2.matches("[A-Za-z0-9_]{3,16}")) {
                                players.add(new Player(uUID, name2, groupId(var4)));
                            }
                        }
                    }
                    return List.copyOf(players);
                } else {
                    return List.of();
                }
            } catch (LinkageError | RuntimeException | ReflectiveOperationException failure3) {
                return List.of();
            }
        }
    }

    private SocialPlayerSnapshot() {
    }

    // $VF: Removed empty exception range
    private static UUID groupId(Object var0) {
        if (group == null) {
            return null;
        } else {
            try {
                return group.invoke(var0) instanceof UUID uUID ? uUID : null;
            } catch (LinkageError | RuntimeException | ReflectiveOperationException failure) {
                return null;
            }
        }
    }

    public record Player(UUID id, String name, UUID group) {

        public Player(UUID uUID, String name) {
            this(uUID, name, null);
        }
    }
}
