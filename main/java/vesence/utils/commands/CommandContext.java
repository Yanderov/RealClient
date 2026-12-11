package vesence.utils.commands;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import vesence.utils.chat.ClientChat;

@Environment(EnvType.CLIENT)
public final class CommandContext {
   private final Command command;
   private final String alias;
   private final String rawInput;
   private final String arguments;

   CommandContext(Command command, String alias, String rawInput, String arguments) {
      this.command = command;
      this.alias = alias;
      this.rawInput = rawInput;
      this.arguments = arguments;
   }

   public Command command() { return this.command; }
   public String alias() { return this.alias; }
   public String rawInput() { return this.rawInput; }
   public String arguments() { return this.arguments; }
   public MinecraftClient client() { return MinecraftClient.getInstance(); }

   public String source() {
      return switch (this.command.name().toLowerCase(java.util.Locale.ROOT)) {
         case "config" -> "Configs";
         case "friend" -> "Friends";
         case "macro" -> "Macros";
         case "bind" -> "Binds";
         case "waypoint" -> "Waypoints";
         case "event" -> "Events";
         case "fakeplayer" -> "FakePlayer";
         case "blockesp" -> "BlockESP";
         case "invsee" -> "Invsee";
         default -> "RealClient";
      };
   }

   public void sendSuccess(String message) { ClientChat.success(this.source(), message); }
   public void sendSuccess(Text message) { ClientChat.success(this.source(), message); }
   public void sendError(String message) { ClientChat.error(this.source(), message); }
   public void sendError(Text message) { ClientChat.error(this.source(), message); }
   public void sendInfo(String message) { ClientChat.info(this.source(), message); }
   public void sendInfo(Text message) { ClientChat.info(this.source(), message); }
   public void sendEntry(ClientChat.Icon icon, Text message) { ClientChat.detail(icon, message); }
}
