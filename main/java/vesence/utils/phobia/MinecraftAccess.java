package vesence.utils.phobia;

import net.minecraft.client.MinecraftClient;

/** Доступ к клиенту для портированных классов Phobia (аналог mell.stroy.api.MinecraftAccess). */
public interface MinecraftAccess {
    MinecraftClient mc = MinecraftClient.getInstance();
}
