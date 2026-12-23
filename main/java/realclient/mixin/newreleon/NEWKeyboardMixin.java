package realclient.mixin.newreleon;

import net.minecraft.client.Keyboard;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.combat.newreleon.NEWCombatRuntime;
import realclient.module.impl.combat.newreleon.event.impl.NEWKeyEvent;

@Mixin(Keyboard.class)
public abstract class NEWKeyboardMixin {
    @Inject(method = "onKey", at = @At("HEAD"))
    private void newreleon$key(long window, int action, KeyInput input, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (input.key() != GLFW.GLFW_KEY_UNKNOWN
                && window == client.getWindow().getHandle()
                && client.currentScreen == null) {
            NEWCombatRuntime.postEvent(new NEWKeyEvent(client.currentScreen, InputUtil.Type.KEYSYM, input.key(), action));
        }
    }
}
