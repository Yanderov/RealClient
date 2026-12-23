package realclient.mixin;

import net.minecraft.client.Keyboard;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.input.KeyInput;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.RealClient;
import realclient.module.impl.player.LockSlot;
import realclient.module.impl.misc.ClickGui;
import realclient.module.impl.visuals.CustomModels;
import realclient.ui.MainScreen;

@Mixin(Keyboard.class)
public class KeyboardMixin {
    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    private void onKey(long window, int action, KeyInput input, CallbackInfo ci) {
          int key = input.key();
        realclient.module.api.setting.impl.BindSettings.noteKey(key, action);
        if (action != GLFW.GLFW_PRESS) {
            return;
        }
        if (key == -1 || key == GLFW.GLFW_KEY_UNKNOWN) {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        Screen currentScreen = mc.currentScreen;

        int clickGuiBind = GLFW.GLFW_KEY_RIGHT_SHIFT;
        if (RealClient.get != null && RealClient.get.manager != null) {
            ClickGui clickGui = RealClient.get.manager.get(ClickGui.class);

            if (clickGui != null && clickGui.bind >= 0) clickGuiBind = clickGui.bind;
        }

        if (clickGuiBind != -1 && key == clickGuiBind) {
            if (currentScreen instanceof realclient.wui.client.ui.MenuPanel menuPanel) {
                menuPanel.close();
                ci.cancel();
                return;
            }
            if (currentScreen == null || currentScreen instanceof MainScreen || currentScreen instanceof TitleScreen) {
                mc.setScreen(new realclient.wui.client.ui.MenuPanel());
                if (mc.mouse != null) mc.mouse.unlockCursor();
                ci.cancel();
            }
            return;
        }

        if (currentScreen != null) {
            return;
        }

        if (mc.player != null
                && mc.options.dropKey.matchesKey(input)
                && LockSlot.shouldCancelSelectedDrop()) {
            ci.cancel();
            return;
        }

        if (mc.player != null && RealClient.get != null && RealClient.get.manager != null) {
            for (var module : RealClient.get.manager.getModules()) {
                if (!module.supportsBinds() || module.bind == -1) continue;
                if (module.bind == key) {
                    module.toggle();
                }
            }
        }

        if (mc.player != null) {
            if (key == GLFW.GLFW_KEY_Y) {
                CustomModels.playMeow();
            }
            if (key == GLFW.GLFW_KEY_K) {
                CustomModels.playBlowKiss();
            }
            realclient.utils.macro.MacroManager.getInstance().onKeyPress(key);
        }
    }

}
