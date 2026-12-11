package vesence.utils.commands;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import vesence.module.impl.visuals.FakePlayer;

/**
 * .fakeplayer command ported from Dimasik's FakePlayerSpawnCommand:
 * add/remove/equip/give/copy/list/clear fake players managed by the FakePlayer module.
 * With no arguments it lists the fakes.
 */
@Environment(EnvType.CLIENT)
public final class FakePlayerCommand implements Command {
    private static final FakePlayerCommand INSTANCE = new FakePlayerCommand();
    private static final List<String> ALIASES = List.of(".fakeplayer", ".fake");

    private static final Map<String, EquipmentSlot> SLOTS = Map.of(
            "head", EquipmentSlot.HEAD,
            "chest", EquipmentSlot.CHEST,
            "legs", EquipmentSlot.LEGS,
            "feet", EquipmentSlot.FEET,
            "mainhand", EquipmentSlot.MAINHAND,
            "offhand", EquipmentSlot.OFFHAND);

    private FakePlayerCommand() {
    }

    public static FakePlayerCommand getInstance() {
        return INSTANCE;
    }

    @Override
    public String name() {
        return "fakeplayer";
    }

    @Override
    public List<String> aliases() {
        return ALIASES;
    }

    @Override
    public String usage() {
        return ".fakeplayer add|remove|equip|give|copy|list|clear";
    }

    @Override
    public String description() {
        return "Spawn and manage fake players";
    }

    @Override
    public List<String> tutorial() {
        return List.of(
                description(),
                "add [name] - spawn a fake player",
                "remove <name> - remove a fake player",
                "equip <name> <slot> <item> [count]",
                "give <name> <item> [count]",
                "copy <name> - copy your inventory onto the fake",
                "list - list fakes | clear - remove all");
    }

    @Override
    public void execute(CommandContext ctx, String args) throws CommandException {
        FakePlayer module = FakePlayer.getInstance();
        if (module == null) {
            ctx.sendError("FakePlayer module is not available");
            return;
        }
        String[] parts = (args == null ? "" : args.trim()).split("\\s+");
        if (parts.length == 1 && parts[0].isEmpty()) {
            listFakes(ctx, module);
            return;
        }
        switch (parts[0].toLowerCase(Locale.ROOT)) {
            case "add", "spawn", "create" -> addFake(ctx, module, parts.length > 1 ? parts[1] : null);
            case "remove", "delete" -> {
                if (parts.length < 2) {
                    ctx.sendError("Usage: .fakeplayer remove <name>");
                } else if (module.remove(parts[1])) {
                    ctx.sendSuccess("Fake player '" + parts[1] + "' removed.");
                } else {
                    ctx.sendError("Fake player '" + parts[1] + "' not found.");
                }
            }
            case "equip" -> equip(ctx, module, parts);
            case "give" -> give(ctx, module, parts);
            case "copy" -> {
                if (parts.length < 2) {
                    ctx.sendError("Usage: .fakeplayer copy <name>");
                } else if (module.removeByName(parts[1])) {
                    ctx.sendSuccess("Inventory copied onto '" + parts[1] + "'.");
                } else {
                    ctx.sendError("Fake player '" + parts[1] + "' not found.");
                }
            }
            case "list", "ls" -> listFakes(ctx, module);
            case "clear" -> {
                int removed = module.removeAll();
                ctx.sendSuccess("Removed fake players: " + removed);
            }
            default -> ctx.sendInfo("Usage: " + usage());
        }
    }

    private void addFake(CommandContext ctx, FakePlayer module, String name) {
        var fake = module.spawn(name);
        if (fake == null) {
            ctx.sendError("Could not add FakePlayer: name taken or world not loaded.");
        } else {
            ctx.sendSuccess("Fake player '" + fake.getGameProfile().name() + "' created.");
        }
    }

    private void listFakes(CommandContext ctx, FakePlayer module) {
        List<String> names = module.getNames();
        if (names.isEmpty()) {
            ctx.sendInfo("Fake player list is empty.");
        } else {
            ctx.sendInfo("Fake players: " + String.join(", ", names));
        }
    }

    private void equip(CommandContext ctx, FakePlayer module, String[] parts) {
        if (parts.length < 4) {
            ctx.sendError("Usage: .fakeplayer equip <name> <slot> <item> [count]");
            return;
        }
        EquipmentSlot slot = SLOTS.get(parts[2].toLowerCase(Locale.ROOT));
        if (slot == null) {
            ctx.sendError("Unknown slot '" + parts[2] + "'. Slots: head, chest, legs, feet, mainhand, offhand");
            return;
        }
        ItemStack stack = createItemStack(ctx, parts[3], parseCount(ctx, parts, 4));
        if (stack == null) return;
        if (!module.equipItem(parts[1], slot, stack)) {
            ctx.sendError("Fake player '" + parts[1] + "' not found.");
            return;
        }
        ctx.sendSuccess(parts[1] + " " + parts[2] + ": " + Registries.ITEM.getId(stack.getItem()) + " x" + stack.getCount());
    }

    private void give(CommandContext ctx, FakePlayer module, String[] parts) {
        if (parts.length < 3) {
            ctx.sendError("Usage: .fakeplayer give <name> <item> [count]");
            return;
        }
        ItemStack stack = createItemStack(ctx, parts[2], parseCount(ctx, parts, 3));
        if (stack == null) return;
        if (!module.addItem(parts[1], stack)) {
            ctx.sendError("Could not give item: fake not found or inventory full.");
            return;
        }
        ctx.sendSuccess(parts[1] + ": " + Registries.ITEM.getId(stack.getItem()) + " x" + stack.getCount());
    }

    private int parseCount(CommandContext ctx, String[] parts, int index) {
        if (parts.length <= index) return 1;
        try {
            return Integer.parseInt(parts[index]);
        } catch (NumberFormatException error) {
            ctx.sendError("Count must be a number.");
            return 1;
        }
    }

    private ItemStack createItemStack(CommandContext ctx, String itemId, int count) {
        Identifier id = parseIdentifier(itemId);
        if (id == null || !Registries.ITEM.containsId(id)) {
            ctx.sendError("Unknown item '" + itemId + "'.");
            return null;
        }
        Item item = Registries.ITEM.get(id);
        ItemStack stack = new ItemStack(item);
        stack.setCount(Math.clamp(count, 1, stack.getMaxCount()));
        return stack;
    }

    private Identifier parseIdentifier(String text) {
        if (text == null || text.isBlank()) return null;
        String normalized = text.trim().toLowerCase(Locale.ROOT);
        if (!normalized.contains(":")) {
            normalized = "minecraft:" + normalized;
        }
        return Identifier.tryParse(normalized);
    }
}
