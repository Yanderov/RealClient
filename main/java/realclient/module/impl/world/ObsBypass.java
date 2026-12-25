package realclient.module.impl.world;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.Platform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;

/**
 * ObsBypass port. Deviation: RealClient has no transparent-window /
 * ShaderPipeline pipeline (BottomPaddingPipeline, StaticBinding,
 * ShaderPipeline.updateShaderPipelineContract), so only the source platform
 * check, the GLFW attrib probe (139265 == 196609 picks the shared-texture
 * path) and lifecycle cleanup are preserved; the window itself is not created.
 */
@IModule(name = "ObsBypass", description = "Render visuals into a transparent window over the game", category = Category.PVE, bind = -1)
@Environment(EnvType.CLIENT)
public final class ObsBypass extends Module {
    private static final Logger LOGGER = LoggerFactory.getLogger(ObsBypass.class);
    private boolean initialized;
    private boolean sharedTextures;

    public ObsBypass() {
    }

    public boolean isSharedTextures() {
        return this.sharedTextures;
    }

    private void handle() {
        if (Platform.get() != Platform.WINDOWS) {
            LOGGER.warn("ObsBypass transparent window requires Windows");
            this.performDisable();
            return;
        }
        if (mc.getWindow() == null) return;
        long handle = mc.getWindow().getHandle();
        boolean flag = GLFW.glfwGetWindowAttrib(handle, 139265) == 196609;
        this.sharedTextures = flag;
        this.initialized = true;
        LOGGER.info("ObsBypass presentation: {}", flag ? "shared OpenGL textures (no CPU readback)" : "CPU fallback");
    }

    private void performDisable() {
        if (this.enable) this.toggle();
    }

    private void cleanup() {
        this.initialized = false;
        this.sharedTextures = false;
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (!this.initialized) {
            try {
                handle();
            } catch (Throwable ex) {
                LOGGER.error("ObsBypass window initialization failed", ex);
                performDisable();
            }
        }
    }

    @Override
    public void onEnable() {
        super.onEnable();
        handle();
    }

    @Override
    public void onDisable() {
        cleanup();
        super.onDisable();
    }
}
