package realclient.utils.inventory;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Server-side item cooldown memory, extracted from the removed ItemHelper module.
 * The server applies its own food/item cooldowns that the client cannot see; remembering
 * the original cooldown length whenever the client adjusts it lets combat/eat logic avoid
 * using an item the server will still reject.
 */
public final class ItemCooldownTracker {
    private static final Map<Item, Long> SERVER_COOLDOWN_UNTIL_AGE = new HashMap<>();
    private static ClientPlayerEntity cooldownPlayer;

    private ItemCooldownTracker() {
    }

    /** Remembers the server cooldown and returns the ticks unchanged (no client-side reduction). */
    public static int adjustFoodCooldown(ItemStack stack, int originalTicks) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && stack != null && !stack.isEmpty()) {
            rememberServerCooldown(client, stack, originalTicks);
        }
        return originalTicks;
    }

    public static boolean isServerCooldownActive(ItemStack stack) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (stack == null || stack.isEmpty() || client == null || client.player == null) return false;
        synchronized (SERVER_COOLDOWN_UNTIL_AGE) {
            if (cooldownPlayer != client.player) {
                SERVER_COOLDOWN_UNTIL_AGE.clear();
                cooldownPlayer = client.player;
                return false;
            }
            Long until = SERVER_COOLDOWN_UNTIL_AGE.get(stack.getItem());
            if (until == null) return false;
            if (client.player.age > until) {
                SERVER_COOLDOWN_UNTIL_AGE.remove(stack.getItem());
                return false;
            }
            return true;
        }
    }

    private static void rememberServerCooldown(MinecraftClient client, ItemStack stack, int originalTicks) {
        if (client.player == null || originalTicks <= 0) return;
        synchronized (SERVER_COOLDOWN_UNTIL_AGE) {
            if (cooldownPlayer != client.player) {
                SERVER_COOLDOWN_UNTIL_AGE.clear();
                cooldownPlayer = client.player;
            }
            SERVER_COOLDOWN_UNTIL_AGE.merge(stack.getItem(), (long) client.player.age + originalTicks, Math::max);
        }
    }
}
