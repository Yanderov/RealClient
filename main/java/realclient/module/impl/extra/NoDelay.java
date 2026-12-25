package realclient.module.impl.extra;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.BlockItem;
import realclient.RealClient;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.mixin.ClientPlayerInteractionManagerAccessor;
import realclient.mixin.LivingEntityAccessor;
import realclient.mixin.MinecraftClientAccessor;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;

/** Full logic port of donor 3.0.14 No Delay. */
@IModule(name = "NoDelay", description = "Removes delay from selected actions", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public final class NoDelay extends Module {
    private final MultiBooleanSetting disabledDelays = new MultiBooleanSetting("Disable Delay On",
            new BooleanSetting("Block Placement", true),
            new BooleanSetting("Jumps", true),
            new BooleanSetting("Block Breaking", false),
            new BooleanSetting("Fast Place", false));

    public NoDelay() {
        addSettings(disabledDelays);
    }

    @EventInit
    private void onTick(EventUpdate event) {
        if (mc.player == null) return;
        if (disabledDelays.get("Block Placement")
                && mc.player.getMainHandStack().getItem() instanceof BlockItem
                && !isCritScaffoldEnabled()) {
            ((MinecraftClientAccessor) (Object) mc).setItemUseCooldown(0);
        }
        if (disabledDelays.get("Jumps")) {
            ((LivingEntityAccessor) (Object) mc.player).setJumpingCooldown(0);
        }
        if (disabledDelays.get("Block Breaking") && mc.interactionManager != null) {
            ((ClientPlayerInteractionManagerAccessor) (Object) mc.interactionManager).setBlockBreakingCooldown(0);
        }
        if (disabledDelays.get("Fast Place")) {
            // Fast Place: no right-click delay at all, for any held item.
            ((MinecraftClientAccessor) (Object) mc).setItemUseCooldown(0);
        }
    }

    private static boolean isCritScaffoldEnabled() {
        if (!RealClient.isModInitialized() || RealClient.get.manager == null) return false;
        Module scaffold = RealClient.get.manager.getByName("Scaffold");
        return scaffold != null && scaffold.enable;
    }
}
