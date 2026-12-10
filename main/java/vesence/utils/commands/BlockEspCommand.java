package vesence.utils.commands;

import java.util.List;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Block;
import net.minecraft.registry.Registries;
import vesence.module.impl.visuals.BlockESP;

/** .blockesp add|remove &lt;блок&gt; | list | clear — свои блоки для BlockESP (id вида minecraft:ancient_debris). */
@Environment(EnvType.CLIENT)
public final class BlockEspCommand implements Command {
   private static final BlockEspCommand INSTANCE = new BlockEspCommand();
   private static final List<String> ALIASES = List.of(".blockesp", ".besp");

   private BlockEspCommand() {
   }

   public static BlockEspCommand getInstance() {
      return INSTANCE;
   }

   @Override
   public String name() {
      return "BlockESP";
   }

   @Override
   public List<String> aliases() {
      return ALIASES;
   }

   @Override
   public String usage() {
      return ".blockesp add <id> | remove <id> | list | clear — id вида minecraft:chest (namespace можно опустить: просто chest)";
   }

   @Override
   public String description() {
      return "Добавить свой блок в подсветку BlockESP (например minecraft:ancient_debris)";
   }

   @Override
   public void execute(CommandContext ctx, String args) throws CommandException {
      String[] parts = args == null ? new String[0] : args.trim().split("\s+");
      String action = parts.length == 0 || parts[0].isEmpty() ? "" : parts[0].toLowerCase(Locale.ROOT);
      switch (action) {
         case "add", "remove", "del" -> {
            if (parts.length < 2) {
               ctx.sendError("Usage: " + usage());
               return;
            }
            Block block = BlockESP.parseBlock(parts[1]);
            if (block == null) {
               ctx.sendError("Block not found: " + parts[1] + " (example: minecraft:ancient_debris)");
               return;
            }
            String id = Registries.BLOCK.getId(block).toString();
            if (action.equals("add")) {
               ctx.sendSuccess(BlockESP.addCustomBlock(block) ? "Block added to BlockESP: " + id : "Block already in BlockESP: " + id);
            } else {
               ctx.sendSuccess(BlockESP.removeCustomBlock(block) ? "Block removed from BlockESP: " + id : "This block is not in the list: " + id);
            }
         }
         case "list" -> {
            List<String> ids = BlockESP.customBlockIds();
            ctx.sendInfo(ids.isEmpty() ? "Custom BlockESP blocks: empty" : "Custom BlockESP blocks: " + String.join(", ", ids));
         }
         case "clear" -> {
            BlockESP.clearCustomBlocks();
            ctx.sendSuccess("Custom BlockESP block list cleared");
         }
         default -> {
             ctx.sendInfo("Usage: " + usage());
             ctx.sendInfo("Examples: minecraft:chest, minecraft:barrel, minecraft:ender_chest, minecraft:spawner, minecraft:shulker_box");
             ctx.sendInfo("For ores, deepslate variants are separate ids, e.g. minecraft:deepslate_diamond_ore");
          }
      }
   }
}
