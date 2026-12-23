package realclient.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.bots.BotAutoMiners;
import realclient.bots.BotContext;
import realclient.bots.BotManager;

@Mixin(value = MinecraftClient.class, priority = 900)
public class BotClientMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void realclient$tickBots(CallbackInfo ci) {
        BotManager.get().tick();
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void realclient$botFrame(boolean tick, CallbackInfo ci) {
        BotAutoMiners.frame();
    }

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/PacketApplyBatcher;apply()V", shift = At.Shift.AFTER))
    private void realclient$botPackets(boolean tick, CallbackInfo ci) {
        BotManager.get().drainForeground();
    }

    @Inject(method = "joinWorld", at = @At("HEAD"), cancellable = true)
    private void realclient$botJoinWorld(ClientWorld world, CallbackInfo ci) {
        if (BotContext.background()) {
            ((MinecraftClient) (Object) this).world = world;
            ci.cancel();
        }
    }

    @Inject(method = "setCameraEntity", at = @At("HEAD"), cancellable = true)
    private void realclient$botCamera(Entity entity, CallbackInfo ci) {
        if (BotContext.background()) ci.cancel();
    }

    /** Joining a world draws a frame with the loading screen: never from inside a background session. */
    @Inject(method = "setScreenAndRender", at = @At("HEAD"), cancellable = true)
    private void realclient$botScreenAndRender(Screen screen, CallbackInfo ci) {
        if (BotContext.background()) {
            ((MinecraftClient) (Object) this).currentScreen = screen;
            ci.cancel();
        }
    }

    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void realclient$botSetScreen(Screen screen, CallbackInfo ci) {
        if (BotContext.background()) {
            ((MinecraftClient) (Object) this).currentScreen = screen;
            ci.cancel();
        }
    }

    /**
     * A background bot changing worlds must not put its LevelLoadingScreen over the account
     * on screen — that loading overlay then hangs on the foreground view (black screen).
     */
    @Inject(method = "setOverlay", at = @At("HEAD"), cancellable = true)
    private void realclient$botSetOverlay(net.minecraft.client.gui.screen.Overlay overlay, CallbackInfo ci) {
        if (BotContext.background()) {
            ci.cancel();
        }
    }

    /** Same for the private world swap: background sessions only move their own field. */
    @Inject(method = "setWorld(Lnet/minecraft/client/world/ClientWorld;Z)V", at = @At("HEAD"), cancellable = true)
    private void realclient$botSetWorld(ClientWorld world, boolean stopSounds, CallbackInfo ci) {
        if (BotContext.background()) {
            ((MinecraftClient) (Object) this).world = world;
            ci.cancel();
        }
    }
}
