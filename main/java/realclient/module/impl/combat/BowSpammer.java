package realclient.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.BowItem;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import realclient.event.EventInit;
import realclient.event.lifecycle.ClientTickEvent;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.SliderSetting;

/** Fast bow shooting (ported from Silent BowSpammer). */
@IModule(name = "BowSpammer", description = "Быстрая стрельба из лука", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public class BowSpammer extends Module {
   private final SliderSetting delay = new SliderSetting("Задержка", 2.5, 2.2, 5.0, 0.1, false);

   public BowSpammer() {
      addSettings(new Setting[]{delay});
   }

   @EventInit
   public void onTick(ClientTickEvent event) {
      if (mc.player == null || mc.world == null || mc.getNetworkHandler() == null) return;
      if (!(mc.player.getMainHandStack().getItem() instanceof BowItem)) return;
      if (!mc.player.isUsingItem() || mc.player.getItemUseTime() < delay.get()) return;
      mc.getNetworkHandler().sendPacket(new PlayerActionC2SPacket(
            PlayerActionC2SPacket.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, Direction.DOWN));
      mc.getNetworkHandler().sendPacket(new PlayerInteractItemC2SPacket(
            Hand.MAIN_HAND, 0, mc.player.getYaw(), mc.player.getPitch()));
      mc.player.stopUsingItem();
   }
}
