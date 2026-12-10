package vesence.utils.commands;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.module.impl.combat.newreleon.NEWTriggerBot;

import java.util.List;
import java.util.Locale;

@Environment(EnvType.CLIENT)
public final class MaxDamageCommand implements Command {
    private static final MaxDamageCommand INSTANCE = new MaxDamageCommand();
    private static final List<String> ALIASES = List.of(".maxdamage", ".maxdmg");

    private MaxDamageCommand() {
    }

    public static MaxDamageCommand getInstance() {
        return INSTANCE;
    }

    @Override
    public String name() {
        return "MaxDamage";
    }

    @Override
    public List<String> aliases() {
        return ALIASES;
    }

    @Override
    public String usage() {
        return ".maxdamage <set <название>|clear|info>";
    }

    @Override
    public String description() {
        return "Фильтр предмета для функции «Максимальный урон» в TriggerBot";
    }

    @Override
    public void execute(CommandContext ctx, String args) {
        String input = args == null ? "" : args.trim();
        if (input.isEmpty()) {
            showHelp(ctx);
            return;
        }

        int separator = input.indexOf(' ');
        String action = (separator < 0 ? input : input.substring(0, separator)).toLowerCase(Locale.ROOT);
        String value = separator < 0 ? "" : input.substring(separator + 1).trim();
        switch (action) {
            case "set" -> setFilter(ctx, value);
            case "clear" -> clearFilter(ctx);
            case "info" -> showInfo(ctx);
            default -> showHelp(ctx);
        }
    }

    private void setFilter(CommandContext ctx, String value) {
        if (value.isBlank()) {
            ctx.sendError("Usage: .maxdamage set <name>");
            return;
        }
        NEWTriggerBot.getMaxDamageManager().setFilter(value);
        ctx.sendSuccess("MaxDamage filter set to: " + value);
    }

    private void clearFilter(CommandContext ctx) {
        NEWTriggerBot.getMaxDamageManager().clearFilter();
        ctx.sendSuccess("MaxDamage filter reset");
    }

    private void showInfo(CommandContext ctx) {
        String filter = NEWTriggerBot.getMaxDamageManager().getFilter();
        if (filter == null || filter.isEmpty()) {
            ctx.sendInfo("No filter set. Any max-damage item is searched.");
        } else {
            ctx.sendInfo("Current filter: " + filter);
        }
    }

    private void showHelp(CommandContext ctx) {
        ctx.sendInfo("MaxDamage: .maxdamage set <name> | clear | info");
        ctx.sendInfo("Example: .maxdamage set punisher");
    }
}
