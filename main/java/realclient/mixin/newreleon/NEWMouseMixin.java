package realclient.mixin.newreleon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.combat.newreleon.NEWCombatRuntime;
import realclient.module.impl.combat.newreleon.event.impl.NEWKeyEvent;

@Mixin(Mouse.class)
public abstract class NEWMouseMixin {
    @Inject(method = "onMouseButton", at = @At("HEAD"))
    private void newreleon$mouse(long window, MouseInput buttonInfo, int action, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        int button = buttonInfo.button();
        if (button != GLFW.GLFW_KEY_UNKNOWN && window == client.getWindow().getHandle() && client.currentScreen == null) {
            NEWCombatRuntime.postEvent(new NEWKeyEvent(client.currentScreen, InputUtil.Type.MOUSE, button, action));
        }
    }
}
