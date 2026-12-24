package realclient.mixin.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.combat.aura.CombatRuntime;
import realclient.module.impl.combat.aura.event.impl.KeyEvent;

@Mixin(Mouse.class)
public abstract class MouseMixin {
    @Inject(method = "onMouseButton", at = @At("HEAD"))
    private void realclient$mouse(long window, MouseInput buttonInfo, int action, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        int button = buttonInfo.button();
        if (button != GLFW.GLFW_KEY_UNKNOWN && window == client.getWindow().getHandle() && client.currentScreen == null) {
            CombatRuntime.postEvent(new KeyEvent(client.currentScreen, InputUtil.Type.MOUSE, button, action));
        }
    }
}
