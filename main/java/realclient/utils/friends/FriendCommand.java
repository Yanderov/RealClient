package realclient.utils.friends;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.text.Text;
import realclient.utils.chat.ClientChat;
import realclient.utils.commands.Command;
import realclient.utils.commands.CommandContext;
import realclient.utils.commands.CommandException;
import realclient.utils.notifications.NotificationPreset;
import realclient.utils.notifications.Notifications;

import java.util.List;
import java.util.Locale;
import java.util.Set;

@Environment(EnvType.CLIENT)
public final class FriendCommand implements Command {
    private static final FriendCommand INSTANCE = new FriendCommand();
    private static final List<String> COMMAND_ALIASES = List.of(".friend", ".f", ".friends");

    private FriendCommand() {
    }

    public static FriendCommand getInstance() {
        return INSTANCE;
    }

    @Override
    public String name() {
        return "friend";
    }

    @Override
    public List<String> aliases() {
        return COMMAND_ALIASES;
    }

    @Override
    public String usage() {
        return COMMAND_ALIASES.get(0) + " <add/remove/list/clear> [nick]";
    }

    @Override
    public String description() {
        return "Manage your friend list";
    }

    @Override
    public void execute(CommandContext context, String arguments) throws CommandException {
        if (arguments == null || arguments.isBlank()) {
            context.sendInfo("Usage: " + usage());
            return;
        }

        String[] parts = arguments.split("\\s+", 2);
        String subCommand = parts[0].toLowerCase(Locale.ROOT);
        String nickname = parts.length > 1 ? parts[1].trim() : "";

        switch (subCommand) {
            case "add":
                handleAdd(context, nickname);
                break;
            case "remove":
            case "rem":
            case "delete":
            case "del":
                handleRemove(context, nickname);
                break;
            case "list":
                handleList(context);
                break;
            case "clear":
                handleClear(context);
                break;
            default:
                throw new CommandException("Unknown action. Available: add/remove/list/clear");
        }
    }

    private void handleAdd(CommandContext context, String nickname) throws CommandException {
        if (nickname == null || nickname.isBlank()) {
            throw new CommandException("Specify a player name");
        }

        if (FriendStorage.isFriend(nickname)) {
            throw new CommandException("Игрок '" + nickname + "' уже в списке друзей");
        }

        FriendStorage.addFriend(nickname);
        context.sendSuccess(Text.empty().append(ClientChat.muted("Player ")).append(ClientChat.theme(nickname)).append(ClientChat.muted(" added to friends"))
                .append(ClientChat.actionGap()).append(ClientChat.suggestAction("delete", ".friend remove " + nickname,
                        ClientChat.ActionTone.DANGER, "Insert remove friend command")));
        Notifications.show(NotificationPreset.FRIEND_ADDED, nickname);
    }

    private void handleRemove(CommandContext context, String nickname) throws CommandException {
        if (nickname == null || nickname.isBlank()) {
            throw new CommandException("Specify a player name");
        }

        if (!FriendStorage.isFriend(nickname)) {
            throw new CommandException("Игрока '" + nickname + "' нет в списке друзей");
        }

        FriendStorage.removeFriend(nickname);
        context.sendSuccess(Text.empty().append(ClientChat.muted("Player ")).append(ClientChat.theme(nickname)).append(ClientChat.muted(" removed from friends")));
        Notifications.show(NotificationPreset.FRIEND_REMOVED, nickname);
    }

    private void handleList(CommandContext context) {
        Set<String> friends = FriendStorage.getFriends();

        if (friends.isEmpty()) {
            context.sendInfo("Friends list is empty");
            return;
        }

        context.sendInfo(Text.empty().append(ClientChat.muted("Friends in list: ")).append(ClientChat.theme(String.valueOf(friends.size())))
                .append(ClientChat.actionGap()).append(ClientChat.suggestAction("clear", ".friend clear", ClientChat.ActionTone.DANGER,
                        "Insert clear friends command")));
        for (String friend : friends) {
            context.sendEntry(ClientChat.Icon.FRIENDS, Text.empty()
                    .append(ClientChat.theme(friend))
                    .append(ClientChat.secondary("  •  "))
                    .append(ClientChat.state("friend", true))
                    .append(ClientChat.actionGap())
                    .append(ClientChat.copyAction("copy", friend, ClientChat.ActionTone.NEUTRAL,
                            "Copy player nickname"))
                    .append(ClientChat.actionGap())
                    .append(ClientChat.suggestAction("delete", ".friend remove " + friend, ClientChat.ActionTone.DANGER,
                            "Insert remove friend command")));
        }
    }

    private void handleClear(CommandContext context) {
        Set<String> friends = FriendStorage.getFriends();

        if (friends.isEmpty()) {
            context.sendInfo("Friends list is already empty");
            return;
        }

        int count = friends.size();
        FriendStorage.clearFriends();
        context.sendSuccess(Text.empty().append(ClientChat.muted("Friends removed: ")).append(ClientChat.theme(String.valueOf(count))));
        Notifications.show(NotificationPreset.FRIENDS_CLEARED, "Removed: " + count);
    }
}
