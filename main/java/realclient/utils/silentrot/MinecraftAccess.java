package realclient.utils.silentrot;

import net.minecraft.client.MinecraftClient;

/** Доступ к клиенту для портированных классов Silent (аналог mell.stroy.api.MinecraftAccess). */
public interface MinecraftAccess {
    MinecraftClient mc = MinecraftClient.getInstance();
}
