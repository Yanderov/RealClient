package vesence.utils.staff;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.text.Text;
import vesence.utils.chat.ClientChat;
import vesence.utils.commands.Command;
import vesence.utils.commands.CommandContext;
import vesence.utils.commands.CommandException;

import java.util.List;
import java.util.Locale;
import java.util.Set;

@Environment(EnvType.CLIENT)
public final class StaffCommand implements Command {
    private static final StaffCommand INSTANCE = new StaffCommand();
    private static final List<String> COMMAND_ALIASES = List.of(".staff");

    private StaffCommand() {
    }

    public static StaffCommand getInstance() {
        return INSTANCE;
    }

    @Override
    public String name() {
        return "staff";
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
        return "Управление ручным списком персонала";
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
                throw new CommandException("Неизвестное действие. Доступно: add/remove/list/clear");
        }
    }

    private void handleAdd(CommandContext context, String nickname) throws CommandException {
        if (nickname == null || nickname.isBlank()) {
            throw new CommandException("Укажите ник игрока");
        }

        if (StaffStorage.isStaff(nickname)) {
            throw new CommandException("Игрок '" + nickname + "' уже в списке персонала");
        }

        StaffStorage.addStaff(nickname);
        context.sendSuccess(Text.empty().append(ClientChat.muted("Player ")).append(ClientChat.theme(nickname)).append(ClientChat.muted(" added to the staff list"))
                .append(ClientChat.actionGap()).append(ClientChat.suggestAction("delete", ".staff remove " + nickname,
                        ClientChat.ActionTone.DANGER, "Insert remove from list command")));
    }

    private void handleRemove(CommandContext context, String nickname) throws CommandException {
        if (nickname == null || nickname.isBlank()) {
            throw new CommandException("Укажите ник игрока");
        }

        if (!StaffStorage.isStaff(nickname)) {
            throw new CommandException("Игрока '" + nickname + "' нет в списке персонала");
        }

        StaffStorage.removeStaff(nickname);
        context.sendSuccess(Text.empty().append(ClientChat.muted("Player ")).append(ClientChat.theme(nickname)).append(ClientChat.muted(" removed from the staff list")));
    }

    private void handleList(CommandContext context) {
        Set<String> staff = StaffStorage.getStaff();

        if (staff.isEmpty()) {
            context.sendInfo("Staff list is empty");
            return;
        }

        context.sendInfo(Text.empty().append(ClientChat.muted("Staff entries: ")).append(ClientChat.theme(String.valueOf(staff.size())))
                .append(ClientChat.actionGap()).append(ClientChat.suggestAction("clear", ".staff clear", ClientChat.ActionTone.DANGER,
                        "Insert clear staff command")));
        for (String s : staff) {
            context.sendEntry(ClientChat.Icon.STAFF, Text.empty()
                    .append(ClientChat.theme(s))
                    .append(ClientChat.secondary("  •  "))
                    .append(ClientChat.state("in the list", true))
                    .append(ClientChat.actionGap())
                    .append(ClientChat.copyAction("copy", s, ClientChat.ActionTone.NEUTRAL,
                            "Copy staff nickname"))
                    .append(ClientChat.actionGap())
                    .append(ClientChat.suggestAction("delete", ".staff remove " + s, ClientChat.ActionTone.DANGER,
                            "Insert remove from list command")));
        }
    }

    private void handleClear(CommandContext context) {
        Set<String> staff = StaffStorage.getStaff();

        if (staff.isEmpty()) {
            context.sendInfo("Staff list is already empty");
            return;
        }

        int count = staff.size();
        StaffStorage.clearStaff();
        context.sendSuccess(Text.empty().append(ClientChat.muted("Entries removed: ")).append(ClientChat.theme(String.valueOf(count))));
    }
}
