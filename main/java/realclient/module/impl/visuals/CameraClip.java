package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.RealClient;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;

@IModule(name = "CameraClip", description = "Camera sees through blocks and walls", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class CameraClip extends Module {

    private static CameraClip instance;

    public CameraClip() {
        instance = this;
    }

    public static boolean isActive() {
        return instance != null && instance.enable;
    }
}
