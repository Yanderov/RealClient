package vesence.utils.party;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.text.Text;
import vesence.utils.chat.ClientChat;
import vesence.utils.commands.Command;
import vesence.utils.commands.CommandContext;
import vesence.utils.commands.CommandException;
import vesence.utils.notifications.NotificationPreset;
import vesence.utils.notifications.Notifications;

import java.util.List;
import java.util.Locale;

@Environment(EnvType.CLIENT)
public final class PartyCommand implements Command {
   private static final PartyCommand INSTANCE = new PartyCommand();
   private static final List<String> ALIASES = List.of(".party", ".pt");

   private PartyCommand() {}
   public static PartyCommand getInstance() { return INSTANCE; }
   @Override public String name() { return "party"; }
   @Override public List<String> aliases() { return ALIASES; }
   @Override public String usage() { return ".party <create|join <code>|leave|list|saved|code|server <url>|secret <value>|reconnect>"; }
   @Override public String description() { return "Manage party, codes and member pointers"; }

   @Override
   public void execute(CommandContext ctx, String args) throws CommandException {
      PartyManager party = PartyManager.getInstance();
      if (args == null || args.isBlank()) {
         ctx.sendInfo("Usage: " + usage());
         printStatus(ctx, party);
         return;
      }
      String[] parts = args.trim().split("\\s+", 2);
      String sub = parts[0].toLowerCase(Locale.ROOT);
      String rest = parts.length > 1 ? parts[1].trim() : "";
      switch (sub) {
         case "create", "new" -> party.createParty();
         case "join", "j" -> {
            if (rest.isEmpty()) ctx.sendError("Specify a code: .party join <code>");
            else party.joinParty(rest.split("\\s+")[0]);
         }
         case "leave", "quit" -> party.leaveParty();
         case "list", "ls" -> printList(ctx, party);
         case "code" -> {
            if (party.isInParty()) {
               party.printCodeLine("Party code: ", party.getCode(), "  (click to copy)");
               Notifications.show(NotificationPreset.PARTY_CODE, party.getCode() + " · members: " + party.getMemberCount());
            } else ctx.sendInfo("You are not in a party. Create one: .party create");
         }
         case "saved", "history", "list2" -> {
            if (rest.equalsIgnoreCase("clear")) {
               party.getConfig().clearCodes();
               ctx.sendSuccess("Saved codes list cleared");
            } else printSaved(ctx, party);
         }
         case "server" -> {
            if (rest.isEmpty()) ctx.sendInfo(Text.empty().append(ClientChat.muted("Current server: ")).append(ClientChat.theme(party.getConfig().getUrl())));
            else {
               party.getConfig().setUrl(rest.split("\\s+")[0]);
               ctx.sendSuccess(Text.empty().append(ClientChat.muted("Server address saved: ")).append(ClientChat.theme(party.getConfig().getUrl())));
               party.reconnect();
            }
         }
         case "secret" -> {
            if (rest.isEmpty()) ctx.sendError("Specify a secret: .party secret <value>");
            else {
               party.getConfig().setSecret(rest.split("\\s+")[0]);
               ctx.sendSuccess("Secret saved. Reconnecting…");
               party.reconnect();
            }
         }
         case "reconnect", "rc" -> {
            party.reconnect();
            ctx.sendInfo("Reconnecting to server…");
         }
         case "status" -> printStatus(ctx, party);
         default -> ctx.sendInfo("Usage: " + usage());
      }
   }

   private void printStatus(CommandContext ctx, PartyManager party) {
      ctx.sendInfo("Connection state");
      ctx.sendEntry(ClientChat.Icon.PARTY, Text.empty()
              .append(ClientChat.muted("server ")).append(ClientChat.theme(party.getConfig().getUrl()))
              .append(ClientChat.secondary("  •  ")).append(ClientChat.state(party.isConnected() ? "connected" : "no connection", party.isConnected()))
              .append(ClientChat.actionGap())
              .append(ClientChat.copyAction("copy", party.getConfig().getUrl(), ClientChat.ActionTone.NEUTRAL,
                      "Copy server address")));
      if (party.isInParty()) {
         ctx.sendEntry(ClientChat.Icon.PARTY, Text.empty()
                 .append(ClientChat.muted("code ")).append(ClientChat.theme(party.getCode()))
                 .append(ClientChat.secondary("  •  ")).append(ClientChat.muted("members ")).append(ClientChat.theme(String.valueOf(party.getMemberCount())))
                 .append(ClientChat.actionGap())
                 .append(ClientChat.copyAction("copy", party.getCode(), ClientChat.ActionTone.NEUTRAL,
                         "Copy party code")));
      } else ctx.sendInfo("You are not in a party");
   }

   private void printSaved(CommandContext ctx, PartyManager party) {
      List<String> codes = party.getConfig().getCodes();
      if (codes.isEmpty()) {
         ctx.sendInfo("No saved codes. They appear after .party create or .party join");
         return;
      }
      ctx.sendInfo(Text.empty().append(ClientChat.muted("Saved codes: ")).append(ClientChat.theme(String.valueOf(codes.size())))
              .append(ClientChat.actionGap()).append(ClientChat.suggestAction("clear", ".party saved clear", ClientChat.ActionTone.DANGER,
                      "Insert clear saved codes command")));
      for (String code : codes) party.printSavedCodeLine("", code);
   }

   private void printList(CommandContext ctx, PartyManager party) {
      if (!party.isInParty()) {
         ctx.sendInfo("You are not in a party. Create one: .party create");
         return;
      }
      ctx.sendInfo(Text.empty().append(ClientChat.muted("Party ")).append(ClientChat.theme(party.getCode()))
              .append(ClientChat.secondary("  •  ")).append(ClientChat.muted("members ")).append(ClientChat.theme(String.valueOf(party.getMemberCount()))));
      String leader = party.getLeader();
      if (leader != null) ctx.sendEntry(ClientChat.Icon.PARTY, Text.empty().append(ClientChat.theme(leader))
              .append(ClientChat.secondary("  •  ")).append(ClientChat.state("leader", true))
              .append(ClientChat.actionGap()).append(ClientChat.copyAction("copy", leader, ClientChat.ActionTone.NEUTRAL,
                      "Copy leader nickname")));
      List<PartyMember> others = party.getOtherMembers();
      if (others.isEmpty()) {
         ctx.sendInfo("Only you are in the party so far. Invite friends with the code " + party.getCode());
         return;
      }
      for (PartyMember member : others) {
         String position = member.hasPosition ? (int) member.x + ", " + (int) member.y + ", " + (int) member.z : "position unknown";
         ctx.sendEntry(ClientChat.Icon.PARTY, Text.empty()
                 .append(ClientChat.theme(member.name))
                 .append(ClientChat.secondary("  •  ")).append(ClientChat.muted(position))
                 .append(ClientChat.secondary("  •  ")).append(ClientChat.state(member.leader ? "leader" : "online", true))
                 .append(ClientChat.actionGap()).append(ClientChat.copyAction("copy", member.name, ClientChat.ActionTone.NEUTRAL,
                         "Copy member nickname")));
      }
   }
}
