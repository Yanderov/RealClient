package realclient.module.impl.misc;

import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.network.packet.s2c.play.ChatMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.Team;
import net.minecraft.world.GameMode;
import realclient.event.EventInit;
import realclient.event.impl.EventChangeWorld;
import realclient.event.impl.EventPacket;
import realclient.event.lifecycle.ClientTickEvent;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.utils.config.RealClientPaths;
import realclient.utils.silentrot.module.SilentModule;
import realclient.utils.silentrot.staff.StaffListTracker;
import realclient.utils.silentrot.staff.StaffListTracker.Entity;
import realclient.utils.silentrot.staff.StaffListTracker.Entry;
import realclient.utils.silentrot.staff.StaffListTracker.Player;
import realclient.utils.silentrot.staff.StaffVisibilityTracker.Finding;

/**
 * StaffCheckerRW — порт StaffCheckerRWModule из Silent («проверка стаффа»): ищет персонал по табу, командам
 * (team-префиксам), сущностям рядом и недавним сообщениям чата, помечает спектаторов и скрытых. Результаты видны в
 * Staff List (HUD) и выгружаются командой .staffdebug.
 */
@IModule(name = "StaffCheckerRW", description = "Проверка стаффа: таб, команды, сущности и недавние сообщения", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public class StaffCheckerRW extends SilentModule {

    private static StaffCheckerRW instance;

    private ClientPlayNetworkHandler connection;
    private final StaffListTracker tracker = new StaffListTracker();
    private ClientWorld level;
    private int scanTicks;

    public StaffCheckerRW() {
        instance = this;
    }

    public static StaffCheckerRW getInstance() {
        return instance;
    }

    /** Включённый модуль или null. */
    public static StaffCheckerRW getEnabled() {
        return instance != null && instance.enable ? instance : null;
    }

    private static long now() {
        return System.nanoTime() / 1000000L;
    }

    @Override
    public void onEnable() {
        this.clear();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        this.clear();
        super.onDisable();
    }

    public List<Finding> findings() {
        return this.entries().stream().map(entry -> new Finding(
            UUID.nameUUIDFromBytes(("OfflinePlayer:" + entry.name()).getBytes(StandardCharsets.UTF_8)),
            entry.name(),
            entry.rank(),
            entry.statusLabel(),
            entry.sources().toString())).toList();
    }

    public Path exportDiagnostics() throws IOException {
        Path path = RealClientPaths.dataDirectory().toPath().resolve("logs/staff-search.json");
        Files.createDirectories(path.getParent());
        Files.writeString(path, new GsonBuilder().setPrettyPrinting().create()
            .toJson(Map.of("implementation", "Silent-adapted", "entries", this.entries())), StandardCharsets.UTF_8);
        return path.toAbsolutePath();
    }

    @EventInit
    public void onWorldChange(EventChangeWorld event) {
        this.clear();
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (!this.enable || !event.isReceive()) {
            return;
        }
        if (event.getPacket() instanceof GameMessageS2CPacket game && !game.overlay()) {
            this.observeChat(game.content().getString(), null);
        } else if (event.getPacket() instanceof ChatMessageS2CPacket chat) {
            String text = chat.unsignedContent() != null ? chat.unsignedContent().getString() : chat.body().content();
            String sender = null;
            ClientPlayNetworkHandler handler = mc.getNetworkHandler();
            if (handler != null && chat.sender() != null) {
                PlayerListEntry entry = handler.getPlayerListEntry(chat.sender());
                sender = entry == null ? null : entry.getProfile().name();
            }
            this.observeChat(text, sender);
        }
    }

    @EventInit
    public void onTick(ClientTickEvent event) {
        this.pollSettingListeners();
        if (!this.enable) {
            return;
        }
        MinecraftClient client = event.client();
        if (this.session(client) && this.scanTicks++ % 10 == 0) {
            HashSet<String> listed = new HashSet<>();
            for (PlayerListEntry entry : this.connection.getListedPlayerListEntries()) {
                listed.add(entry.getProfile().name().toLowerCase(Locale.ROOT));
            }
            ArrayList<Player> players = new ArrayList<>();
            Scoreboard scoreboard = this.level.getScoreboard();
            for (PlayerListEntry entry : this.connection.getPlayerList()) {
                String name = entry.getProfile().name();
                Team team = entry.getScoreboardTeam();
                Team scoreboardTeam = scoreboard.getScoreHolderTeam(name);
                players.add(new Player(
                    name,
                    entry.getDisplayName() == null ? "" : entry.getDisplayName().getString(),
                    label(team),
                    label(scoreboardTeam),
                    listed.contains(name.toLowerCase(Locale.ROOT)),
                    entry.getGameMode() == GameMode.SPECTATOR));
            }
            ArrayList<StaffListTracker.Team> teams = new ArrayList<>();
            for (Team team : scoreboard.getTeams()) {
                teams.add(new StaffListTracker.Team(label(team), List.copyOf(team.getPlayerList())));
            }
            ArrayList<Entity> entities = new ArrayList<>();
            for (AbstractClientPlayerEntity player : this.level.getPlayers()) {
                if (player != client.player) {
                    entities.add(new Entity(player.getGameProfile().name(), label(player.getScoreboardTeam()),
                        player.isSpectator(), client.player.distanceTo(player)));
                }
            }
            this.tracker.update(players, teams, entities, client.player.getGameProfile().name(), reallyWorld(client), now());
        }
    }

    private static String label(Team team) {
        return team == null ? "" : team.getPrefix().getString();
    }

    private static boolean reallyWorld(MinecraftClient client) {
        ServerInfo server = client.getCurrentServerEntry();
        if (server == null) {
            return false;
        }
        String address = server.address.toLowerCase(Locale.ROOT);
        return address.contains("reallyworld") || address.contains("reallyplay");
    }

    public List<Entry> entries() {
        MinecraftClient client = MinecraftClient.getInstance();
        return this.enable && this.connection == client.getNetworkHandler() && this.level == client.world
            ? this.tracker.entries() : List.of();
    }

    private void observeChat(String text, String name) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (this.enable && this.session(client)) {
            this.tracker.observeChat(text, name, reallyWorld(client), now());
        }
    }

    private void clear() {
        this.tracker.clear();
        this.connection = null;
        this.level = null;
        this.scanTicks = 0;
    }

    private boolean session(MinecraftClient client) {
        if (client.player != null && client.world != null && client.getNetworkHandler() != null) {
            if (this.connection != client.getNetworkHandler() || this.level != client.world) {
                this.clear();
                this.connection = client.getNetworkHandler();
                this.level = client.world;
            }
            return true;
        }
        this.clear();
        return false;
    }
}
