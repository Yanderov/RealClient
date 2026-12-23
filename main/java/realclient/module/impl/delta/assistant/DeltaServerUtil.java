package realclient.module.impl.delta.assistant;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.Text;
import realclient.mixin.PlayerListHudAccessor;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Server detection and auction price parsing copied from Delta's ServerUtil. */
@Environment(EnvType.CLIENT)
public final class DeltaServerUtil {
    private DeltaServerUtil() {}

    public enum Server { FUNTIME, SPOOKYTIME, HOLYWORLD, UNKNOWN }

    public static Server detectedServer() {
        String identity = (header() + "\n" + address()).toLowerCase(Locale.ROOT);
        if (identity.contains("funtime")) return Server.FUNTIME;
        if (identity.contains("spookytime")) return Server.SPOOKYTIME;
        if (identity.contains("holyworld")) return Server.HOLYWORLD;
        return Server.UNKNOWN;
    }

    public static boolean isFunTime() { return detectedServer() == Server.FUNTIME; }
    public static boolean isSpookyTime() { return detectedServer() == Server.SPOOKYTIME; }
    public static boolean isHolyWorld() { return detectedServer() == Server.HOLYWORLD; }

    public static int unitPrice(ItemStack stack, Server server) {
        if (server == Server.HOLYWORLD || server == Server.UNKNOWN) return -1;
        return unitPrice(stack, server == Server.FUNTIME ? "$ Ценa: " : "$ Цена: ");
    }

    public static int unitPrice(ItemStack stack, String marker) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (stack == null || stack.isEmpty() || stack.isOf(Items.GRAY_DYE)) return -1;
        if (stack.getItem().getName().getString().contains("Товар не актуален")) return -1;
        List<Text> lines = stack.getTooltip(Item.TooltipContext.DEFAULT, mc.player, TooltipType.BASIC);
        for (int i = 1; i < lines.size(); i++) {
            String line = lines.get(i).getString();
            int at = line.indexOf(marker);
            if (at < 0) continue;
            String digits = line.substring(at + marker.length()).replace(",", "")
                    .replace("$", "").replaceAll("\\s+", "").trim();
            if (digits.isEmpty()) return -1;
            try { return Integer.parseInt(digits) / Math.max(stack.getCount(), 1); }
            catch (NumberFormatException ignored) { return -1; }
        }
        return -1;
    }

    public static String header() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.player.networkHandler == null) return "";
        Text header = ((PlayerListHudAccessor) mc.inGameHud.getPlayerListHud()).realclient$getHeader();
        return header == null ? "" : header.getString();
    }

    public static String address() {
        MinecraftClient mc = MinecraftClient.getInstance();
        ServerInfo info = mc.getCurrentServerEntry();
        return info == null || info.address == null ? "" : info.address;
    }

    public static int anarchyNumber() {
        Matcher matcher = Pattern.compile("Анархия-(\\d+)").matcher(header());
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : -1;
    }
}
