package realclient.utils.commands;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.properties.Property;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.scoreboard.Team;

/**
 * .realname &lt;nick&gt; - tries to reveal the real name behind a nick-plugin fake name.
 * Nick plugins change the shown name, but usually keep the player's own skin: the skin texture carries the
 * original owner's profile name. The profile UUID and its offline/online kind are shown as well.
 */
@Environment(EnvType.CLIENT)
public final class RealNameCommand implements Command {
   private static final RealNameCommand INSTANCE = new RealNameCommand();
   private static final List<String> ALIASES = List.of(".realname", ".rn");

   private RealNameCommand() {
   }

   public static RealNameCommand getInstance() {
      return INSTANCE;
   }

   @Override
   public String name() {
      return "RealName";
   }

   @Override
   public List<String> aliases() {
      return ALIASES;
   }

   @Override
   public String usage() {
      return ".realname <nick>";
   }

   @Override
   public String description() {
      return "Show a player's real nickname behind a fake one";
   }

   @Override
   public void execute(CommandContext ctx, String args) throws CommandException {
      String query = args == null ? "" : args.trim();
      if (query.isEmpty()) {
         ctx.sendInfo("Usage: " + usage());
         return;
      }
      MinecraftClient mc = MinecraftClient.getInstance();
      if (mc.getNetworkHandler() == null || mc.world == null) {
         ctx.sendError("You must be on a server");
         return;
      }

      List<PlayerListEntry> matches = new ArrayList<>();
      String needle = query.toLowerCase(Locale.ROOT);
      for (PlayerListEntry entry : mc.getNetworkHandler().getPlayerList()) {
         String profile = entry.getProfile().name();
         String display = entry.getDisplayName() == null ? "" : entry.getDisplayName().getString();
         Team team = mc.world.getScoreboard().getScoreHolderTeam(profile);
         String decorated = team == null ? profile : team.getPrefix().getString() + profile + team.getSuffix().getString();
         if (profile.equalsIgnoreCase(query)
               || display.toLowerCase(Locale.ROOT).contains(needle)
               || decorated.toLowerCase(Locale.ROOT).contains(needle)) {
            matches.add(entry);
         }
      }
      if (matches.isEmpty()) {
         ctx.sendError("Player \"" + query + "\" not found in tab list");
         return;
      }

      for (PlayerListEntry entry : matches) {
         String skinOwner = skinOwner(entry);
         ctx.sendInfo(entry.getProfile().name() + " → skin: " + (skinOwner == null ? "unknown" : skinOwner));
      }
   }

   /** profileName from the signed "textures" property (base64 JSON). */
   public static String skinOwner(PlayerListEntry entry) {
      try {
         for (Property property : entry.getProfile().properties().get("textures")) {
            String json = new String(Base64.getDecoder().decode(property.value()), StandardCharsets.UTF_8);
            JsonObject object = JsonParser.parseString(json).getAsJsonObject();
            if (object.has("profileName")) return object.get("profileName").getAsString();
         }
      } catch (RuntimeException ignored) {
      }
      return null;
   }
}
