package vesence.mixin;

import java.net.Proxy;
import java.util.concurrent.Executor;
import net.minecraft.client.resource.server.DownloadQueuer;
import net.minecraft.client.resource.server.ServerResourcePackLoader;
import net.minecraft.client.resource.server.ServerResourcePackManager;
import net.minecraft.client.session.Session;
import net.minecraft.network.ClientConnection;
import net.minecraft.util.Downloader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vesence.module.impl.misc.RWFixer;

/** RwFix: swap downloaded ReallyWorld packs for fixed copies before they are activated. */
@Mixin(ServerResourcePackLoader.class)
public abstract class RwFixLoaderMixin {

    @Inject(method = "createDownloadQueuer", at = @At("RETURN"), cancellable = true, require = 0)
    private void vesence$wrapQueuer(Downloader downloader, Executor executor, Session session, Proxy proxy,
                                    CallbackInfoReturnable<DownloadQueuer> cir) {
        DownloadQueuer original = cir.getReturnValue();
        cir.setReturnValue((entries, consumer) -> original.enqueue(entries, result -> {
            RWFixer fixer = RWFixer.getInstance();
            if (fixer == null || !fixer.enable) {
                consumer.accept(result);
                return;
            }
            fixer.handleBatch(entries, fixer.getConnection(), result, consumer);
        }));
    }

    @Inject(method = "init", at = @At("HEAD"), require = 0)
    private void vesence$resetOnConnection(ClientConnection connection,
                                           ServerResourcePackManager.AcceptanceStatus status, CallbackInfo ci) {
        RWFixer fixer = RWFixer.getInstance();
        if (fixer != null && fixer.getConnection() != null && fixer.getConnection() != connection) {
            fixer.reset();
        }
    }

    @Inject(method = "clear", at = @At("HEAD"), require = 0)
    private void vesence$resetOnClear(CallbackInfo ci) {
        RWFixer fixer = RWFixer.getInstance();
        if (fixer != null) fixer.reset();
    }
}
