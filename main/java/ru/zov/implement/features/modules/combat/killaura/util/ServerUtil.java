package ru.zov.implement.features.modules.combat.killaura.util;

public final class ServerUtil {
    public static float TPS = 20.0F;
    private static long lastTimeUpdateNanos;

    public static void sync() {

    }

    public static void packet(net.minecraft.network.packet.Packet<?> packet) {
        if (!(packet instanceof net.minecraft.network.packet.s2c.play.WorldTimeUpdateS2CPacket)) return;
        long now = System.nanoTime();
        if (lastTimeUpdateNanos != 0L) {
            float raw = 20.0F * (1.0E9F / (float) (now - lastTimeUpdateNanos));
            TPS = net.minecraft.util.math.MathHelper.clamp(raw, 0.0F, 20.0F);
        }
        lastTimeUpdateNanos = now;
    }

    private static final java.util.regex.Pattern ANARCHY_PATTERN =
            java.util.regex.Pattern.compile("(?iu)(?:анархия|anarchy)\\s*[-–—:№#]?\\s*(\\d{1,4})");

    public static int getAnarchy() {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc.world == null) return -1;
        net.minecraft.scoreboard.ScoreboardObjective objective = mc.world.getScoreboard()
                .getObjectiveForSlot(net.minecraft.scoreboard.ScoreboardDisplaySlot.SIDEBAR);
        if (objective == null) return -1;
        java.util.regex.Matcher matcher = ANARCHY_PATTERN.matcher(
                objective.getDisplayName().getString().toLowerCase(java.util.Locale.ROOT));
        if (!matcher.find()) return -1;
        try {
            return Math.max(-1, Integer.parseInt(matcher.group(1)));
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    public static int getProtocolVersion() {
        try {
            Class<?> api = Class.forName("com.viaversion.viafabricplus.ViaFabricPlus");
            Object implementation = api.getMethod("getImpl").invoke(null);
            Object targetVersion = implementation.getClass().getMethod("getTargetVersion").invoke(implementation);
            return (Integer) targetVersion.getClass().getMethod("getVersion").invoke(targetVersion);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return net.minecraft.SharedConstants.getGameVersion().protocolVersion();
        }
    }

    public static String server() {
        net.minecraft.client.MinecraftClient client =
                net.minecraft.client.MinecraftClient.getInstance();
        net.minecraft.client.network.ServerInfo info = client.getCurrentServerEntry();
        if (info == null || info.address == null) return "Vanilla";
        String address = info.address.toLowerCase(java.util.Locale.ROOT);
        String brand = "";
        if (client.getNetworkHandler() != null && client.getNetworkHandler().getBrand() != null) {
            brand = net.minecraft.util.StringHelper.stripTextFormat(
                    client.getNetworkHandler().getBrand()).toLowerCase(java.util.Locale.ROOT);
        }
        if (brand.contains("botfilter")) return "FunTime";
        if (brand.contains("spookycore") || address.contains("spooky")) return "SpookyTime";
        if (address.contains("funtime") || address.contains("skytime")
                || address.contains("space-times") || address.contains("funsky")) return "CopyTime";
        if (brand.contains("holyworld") || brand.contains("vk.com/idwok") || brand.contains("leaf")
                || address.contains("holyworld") || address.contains("holy-world")) return "HolyWorld";
        if (address.contains("reallyworld")) return "ReallyWorld";
        if (address.contains("dexland")) return "DexLand";
        if (address.contains("mineblaze")) return "MineBlaze";
        return "Vanilla";
    }

    private ServerUtil() {
    }
}
