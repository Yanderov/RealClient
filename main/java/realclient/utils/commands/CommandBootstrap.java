package realclient.utils.commands;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.utils.config.ConfigCommand;
import realclient.utils.friends.FriendCommand;
import java.util.concurrent.atomic.AtomicBoolean;

@Environment(EnvType.CLIENT)
public final class CommandBootstrap {
   private static final AtomicBoolean INITIALIZED = new AtomicBoolean(false);

   private CommandBootstrap() {
   }

   public static void initialize() {
      if (INITIALIZED.compareAndSet(false, true)) {
         CommandManager manager = CommandManager.getInstance();
         manager.register(ConfigCommand.getInstance());
         manager.register(FriendCommand.getInstance());
         manager.register(realclient.utils.macro.MacroCommand.getInstance());
         manager.register(realclient.utils.bind.BindCommand.getInstance());
         manager.register(WaypointCommand.getInstance());
         manager.register(GpsCommand.getInstance());
         manager.register(RealNameCommand.getInstance());
         manager.register(CropFarmerCommand.getInstance());
         manager.register(InvseeCommand.getInstance());
         manager.register(BlockEspCommand.getInstance());
      }
   }
}
