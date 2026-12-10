package vesence.mixin;

import java.net.URI;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientCommonNetworkHandler;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.packet.s2c.common.ResourcePackSendS2CPacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.module.impl.misc.RWFixer;

/** RwFix: remember ReallyWorld pack URLs so the fixed file can be swapped in after download. */
@Mixin(ClientCommonNetworkHandler.class)
public abstract class RwFixNetworkMixin {
    @Shadow
    @Final
    protected ClientConnection connection;

    @Inject(method = "onResourcePackSend", at = @At("HEAD"), require = 0)
    private void vesence$rwfixUrl(ResourcePackSendS2CPacket packet, CallbackInfo ci) {
        RWFixer fixer = RWFixer.getInstance();
        if (fixer == null || !fixer.enable) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getCurrentServerEntry() == null) return;
        String ip = mc.getCurrentServerEntry().address;
        if (!RWFixer.isValidUrl(ip)) return;
        try {
            URI uri = URI.create(packet.url());
            String scheme = uri.getScheme();
            if (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme) || uri.getHost() == null) {
                return;
            }
            fixer.handleUrl(this.connection, ip, packet.id(), packet.url());
        } catch (IllegalArgumentException ignored) {
        }
    }
}
