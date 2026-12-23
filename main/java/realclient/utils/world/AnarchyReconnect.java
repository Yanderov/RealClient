package realclient.utils.world;

import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;
import net.minecraft.screen.slot.SlotActionType;
import org.apache.commons.lang3.StringUtils;
import realclient.event.EventInit;
import realclient.event.EventManager;
import realclient.event.impl.EventPacket;
import realclient.event.lifecycle.ClientTickEvent;
import realclient.module.impl.delta.assistant.DeltaServerUtil;
import realclient.utils.chat.ClientChat;
import realclient.utils.other.StopWatch;

/**
 * Порт AnarchyReconnect из zenith: переход на другую «анархию» HolyWorld через /hub и меню /lite.
 * Используется AutoMine и ботами.
 */
@Environment(EnvType.CLIENT)
public final class AnarchyReconnect {
    public static final AnarchyReconnect INSTANCE = new AnarchyReconnect();

    private final MinecraftClient mc = MinecraftClient.getInstance();
    private final StopWatch stopWatch = new StopWatch();
    private long startedAt;
    private boolean lobby;
    private int anarchy;
    private Screen liteScreen;
    private long liteScreenSince;

    private AnarchyReconnect() {
        EventManager.register(this);
    }

    public boolean isActive() {
        return anarchy != 0;
    }

    public boolean isHolyWorldHere() {
        return mc.player != null && mc.world != null && DeltaServerUtil.isHolyWorld();
    }

    public int currentAnarchyHere() {
        if (mc.world == null) {
            return -1;
        }
        int sb = scoreboardAnarchy();
        return sb != -1 ? sb : DeltaServerUtil.anarchyNumber();
    }

    public static int scoreboardAnarchy() {
        return scoreboardAnarchy(MinecraftClient.getInstance().world);
    }

    /** Номер анархии HolyWorld из боковой панели скорборда (строка вида «#12 -◆-»). */
    public static int scoreboardAnarchy(net.minecraft.world.World world) {
        if (world == null) {
            return -1;
        }
        Scoreboard scoreboard = world.getScoreboard();
        ScoreboardObjective objective = scoreboard.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
        if (objective == null) {
            return -1;
        }
        for (ScoreboardEntry entry : scoreboard.getScoreboardEntries(objective)) {
            String line = Team.decorateName(scoreboard.getScoreHolderTeam(entry.owner()), entry.name()).getString();
            if (!line.isEmpty()) {
                String between = StringUtils.substringBetween(line, "#", " -◆-");
                if (between != null && !between.isEmpty()) {
                    try {
                        return Integer.parseInt(between);
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        return -1;
    }

    /** Совпадает ли бренд сервера с HolyWorld (бренд приходит в minecraft:brand). */
    public static boolean isHolyWorldBrand(String brand) {
        if (brand == null) {
            return false;
        }
        String text = brand.toLowerCase(Locale.ROOT);
        return text.contains("holyworld") || text.contains("holywоrld") || text.contains("leaf") || text.contains("vk.com/idwok");
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (anarchy != 0 && event.isReceive() && event.getPacket() instanceof GameMessageS2CPacket packet) {
            String text = packet.content().getString().toLowerCase(Locale.ROOT);
            if (!text.contains("хаб") && text.contains("не удалось")) {
                mc.execute(() -> {
                    if (anarchy != 0) {
                        ClientChat.warning("Anarchy", "Cannot join anarchy " + anarchy);
                        anarchy = 0;
                        lobby = false;
                    }
                });
            }
        }
    }

    @EventInit
    public void onTick(ClientTickEvent event) {
        if (anarchy == 0 || mc.player == null || mc.player.networkHandler == null || mc.world == null) {
            return;
        }
        if (!isHolyWorldHere()) {
            anarchy = 0;
            lobby = false;
            return;
        }
        if (System.currentTimeMillis() - startedAt > 60_000L) {
            ClientChat.warning("Anarchy", "Failed to join " + anarchy + " anarchy");
            anarchy = 0;
            lobby = false;
            return;
        }

        int here = currentAnarchyHere();
        if (lobby) {
            if (here == -1) {
                lobby = false;
                stopWatch.reset();
            } else if (stopWatch.every(1500L)) {
                mc.player.networkHandler.sendChatCommand("hub");
            }
        } else if (here == anarchy) {
            anarchy = 0;
        } else if (mc.currentScreen instanceof GenericContainerScreen screen
                && screen.getTitle().getString().toLowerCase(Locale.ROOT).contains("лайт анархии")) {
            if (liteScreen != screen) {
                liteScreen = screen;
                liteScreenSince = System.currentTimeMillis();
            }
            if (System.currentTimeMillis() - liteScreenSince > 4000L) {
                mc.player.closeHandledScreen();
            } else if (stopWatch.finished(500L)) {
                int slotId = 0;
                int base = 1;
                if (anarchy >= 10 && anarchy <= 19) {
                    slotId = 1;
                    base = 10;
                } else if (anarchy >= 20 && anarchy <= 29) {
                    slotId = 2;
                    base = 20;
                } else if (anarchy >= 30 && anarchy <= 36) {
                    slotId = 3;
                    base = 30;
                }
                stopWatch.reset();
                int syncId = screen.getScreenHandler().syncId;
                if (screen.getScreenHandler().getInventory().size() < 10) {
                    mc.interactionManager.clickSlot(syncId, slotId, 0, SlotActionType.PICKUP, mc.player);
                } else {
                    mc.interactionManager.clickSlot(syncId, 18 + anarchy - base, 0, SlotActionType.PICKUP, mc.player);
                    mc.player.closeHandledScreen();
                }
            }
        } else if (stopWatch.every(3000L)) {
            mc.player.networkHandler.sendChatCommand("lite");
        }
    }

    public void cancel() {
        anarchy = 0;
        lobby = false;
    }

    public void reconnect(int argument) {
        if (argument >= 1 && argument <= 36) {
            anarchy = argument;
            lobby = true;
            stopWatch.reset();
            startedAt = System.currentTimeMillis();
        } else {
            ClientChat.warning("Anarchy", "Invalid light");
        }
    }
}
