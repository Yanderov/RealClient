package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import org.joml.Vector2f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.visuals.CustomChat;

/** Custom Chat: the chat's background fills are swallowed and recorded so one rounded panel is drawn instead. */
@Environment(EnvType.CLIENT)
@Mixin(targets = "net.minecraft.client.gui.hud.ChatHud$Hud")
public abstract class ChatHudBackendMixin {
    @Shadow
    @Final
    private DrawContext context;

    @Inject(method = "fill", at = @At("HEAD"), cancellable = true)
    private void realclient$customChatFill(int x1, int y1, int x2, int y2, int color, CallbackInfo ci) {
        if (!CustomChat.isActive()) return;
        Vector2f a = this.context.getMatrices().transformPosition(x1, y1, new Vector2f());
        Vector2f b = this.context.getMatrices().transformPosition(x2, y2, new Vector2f());
        CustomChat.recordFill(a.x, a.y, b.x, b.y, color);
        ci.cancel();
    }
}
