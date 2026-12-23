package realclient.utils.inventory;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

public final class ShulkerContentsCache {
    private static final long TTL_MS = 30L * 60L * 1000L;
    private static final long PENDING_DROP_TTL_MS = 10_000L;
    private static final Map<BlockPos, Entry> BY_POS = new ConcurrentHashMap<>();
    private static final Map<Integer, Entry> BY_ENTITY = new ConcurrentHashMap<>();
    private static final ArrayDeque<PendingDrop> PENDING_DROPS = new ArrayDeque<>();
    private static volatile BlockPos lastOpenedPos;
    private static volatile ClientWorld cachedWorld;

    private ShulkerContentsCache() {
    }

    public static void put(BlockPos pos, DefaultedList<ItemStack> items) {
        ensureWorld();
        if (pos == null || !ShulkerContents.hasItems(items)) {
            return;
        }
        BY_POS.put(pos.toImmutable(), new Entry(ShulkerContents.copy(items), System.currentTimeMillis()));
        cleanup();
    }

    public static void rememberDrop(ItemStack stack, Vec3d origin) {
        ensureWorld();
        DefaultedList<ItemStack> items = ShulkerContents.fromStack(stack);
        if (!ShulkerContents.hasItems(items)) {
            return;
        }
        synchronized (PENDING_DROPS) {
            PENDING_DROPS.addFirst(new PendingDrop(stack.copy(), ShulkerContents.copy(items), origin,
                    System.currentTimeMillis()));
            cleanupPending();
        }
    }

    public static void putEntity(int entityId, DefaultedList<ItemStack> items) {
        ensureWorld();
        if (entityId < 0 || !ShulkerContents.hasItems(items)) {
            return;
        }
        BY_ENTITY.put(entityId, new Entry(ShulkerContents.copy(items), System.currentTimeMillis()));
        cleanup();
    }

    public static DefaultedList<ItemStack> forDroppedEntity(ItemEntity entity) {
        ensureWorld();
        if (entity == null) {
            return null;
        }
        Entry entityEntry = BY_ENTITY.get(entity.getId());
        if (valid(entityEntry)) {
            return ShulkerContents.copy(entityEntry.items);
        }

        DefaultedList<ItemStack> around = getAround(entity.getBlockPos(), 2);
        if (around != null) {
            rememberEntity(entity, around);
            return around;
        }

        synchronized (PENDING_DROPS) {
            cleanupPending();
            Iterator<PendingDrop> iterator = PENDING_DROPS.iterator();
            while (iterator.hasNext()) {
                PendingDrop pending = iterator.next();
                if (entity.getItemAge() <= 40
                        && sameVisibleIdentity(pending.stack, entity.getStack())
                        && (pending.origin == null || pending.origin.squaredDistanceTo(entity.getEntityPos()) <= 1024.0)) {
                    iterator.remove();
                    rememberEntity(entity, pending.items);
                    return ShulkerContents.copy(pending.items);
                }
            }
        }

        return null;
    }

    public static void setLastOpenedPos(BlockPos pos) {
        ensureWorld();
        lastOpenedPos = pos == null ? null : pos.toImmutable();
    }

    public static BlockPos getLastOpenedPos() {
        ensureWorld();
        return lastOpenedPos;
    }

    public static DefaultedList<ItemStack> get(BlockPos pos) {
        if (pos == null) {
            return null;
        }
        Entry entry = BY_POS.get(pos);
        if (!valid(entry)) {
            BY_POS.remove(pos);
            return null;
        }
        return ShulkerContents.copy(entry.items);
    }

    private static DefaultedList<ItemStack> getAround(BlockPos center, int radius) {
        DefaultedList<ItemStack> direct = get(center);
        if (direct != null) {
            return direct;
        }
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) {
                        continue;
                    }
                    DefaultedList<ItemStack> items = get(center.add(dx, dy, dz));
                    if (items != null) {
                        return items;
                    }
                }
            }
        }
        return null;
    }

    private static void rememberEntity(ItemEntity entity, DefaultedList<ItemStack> items) {
        BY_ENTITY.put(entity.getId(), new Entry(ShulkerContents.copy(items), System.currentTimeMillis()));
    }

    private static boolean sameVisibleIdentity(ItemStack expected, ItemStack actual) {
        return expected != null && actual != null
                && expected.getItem() == actual.getItem()
                && expected.getName().getString().equals(actual.getName().getString());
    }

    private static boolean valid(Entry entry) {
        return entry != null && System.currentTimeMillis() - entry.timestamp <= TTL_MS;
    }

    private static void cleanup() {
        long now = System.currentTimeMillis();
        BY_POS.entrySet().removeIf(entry -> now - entry.getValue().timestamp > TTL_MS);
        BY_ENTITY.entrySet().removeIf(entry -> now - entry.getValue().timestamp > TTL_MS);
        synchronized (PENDING_DROPS) {
            cleanupPending();
        }
    }

    private static void cleanupPending() {
        long now = System.currentTimeMillis();
        PENDING_DROPS.removeIf(drop -> now - drop.timestamp > PENDING_DROP_TTL_MS);
    }

    private static void ensureWorld() {
        ClientWorld world = MinecraftClient.getInstance().world;
        if (world == cachedWorld) {
            return;
        }
        cachedWorld = world;
        BY_POS.clear();
        BY_ENTITY.clear();
        synchronized (PENDING_DROPS) {
            PENDING_DROPS.clear();
        }
        lastOpenedPos = null;
    }

    private record Entry(DefaultedList<ItemStack> items, long timestamp) {
    }

    private record PendingDrop(ItemStack stack, DefaultedList<ItemStack> items, Vec3d origin, long timestamp) {
    }
}
