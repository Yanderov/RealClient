package realclient.utils.commands;

import java.util.List;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import realclient.RealClient;
import realclient.module.impl.misc.CropFarmer;

/** Команда выбора участка для CropFarmer (порт AutoFarmCommand из zenith). */
@Environment(EnvType.CLIENT)
public final class CropFarmerCommand implements Command {
    private static final CropFarmerCommand INSTANCE = new CropFarmerCommand();
    private static final List<String> ALIASES = List.of(".cropfarmer", ".autofarm", ".farm");

    private CropFarmerCommand() {
    }

    public static CropFarmerCommand getInstance() {
        return INSTANCE;
    }

    @Override
    public String name() {
        return "CropFarmer";
    }

    @Override
    public List<String> aliases() {
        return ALIASES;
    }

    @Override
    public String usage() {
        return ".cropfarmer pos1|pos2 <me|coords>|backcommand <command>|reset";
    }

    @Override
    public String description() {
        return "CropFarmer area corners and return command";
    }

    @Override
    public void execute(CommandContext ctx, String args) {
        CropFarmer farm = RealClient.get.manager.get(CropFarmer.class);
        if (farm == null) {
            ctx.sendError("CropFarmer module is not available");
            return;
        }
        String input = args == null ? "" : args.trim();
        if (input.isEmpty()) {
            ctx.sendInfo(usage());
            return;
        }
        String[] parts = input.split("\s+");
        String action = parts[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "pos1", "pos2" -> {
                int index = action.equals("pos1") ? 1 : 2;
                BlockPos pos = parsePos(parts, index);
                if (pos == null) {
                    ctx.sendError("Usage: .cropfarmer " + action + " me|<x> <y> <z>");
                    return;
                }
                if (index == 1) {
                    farm.run(pos);
                } else {
                    farm.handlePos(pos);
                }
                ctx.sendSuccess(index + " plot border: " + pos.toShortString());
            }
            case "backcommand" -> {
                if (parts.length < 2) {
                    ctx.sendInfo("Returning to plot: /" + farm.getText3());
                } else {
                    farm.strip(input.substring(parts[0].length()).trim());
                    ctx.sendSuccess("Returning to plot: /" + farm.getText3());
                }
            }
            case "reset" -> {
                farm.run(null);
                farm.handlePos(null);
                ctx.sendSuccess("Plot borders reset");
            }
            default -> ctx.sendInfo(usage());
        }
    }

    private static BlockPos parsePos(String[] parts, int index) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (parts.length >= 2 && parts[1].equalsIgnoreCase("me")) {
            if (mc.player == null) {
                return null;
            }
            return BlockPos.ofFloored(mc.player.getX(), mc.player.getY() + (index == 1 ? -5 : 5), mc.player.getZ());
        }
        if (parts.length >= 4) {
            try {
                return new BlockPos(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }
}
