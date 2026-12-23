package realclient.module.impl.misc;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.utils.friends.FriendStorage;
import realclient.utils.notifications.NotificationPreset;
import realclient.utils.notifications.Notifications;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@IModule(name = "AutoAccept", description = "Автоматически принимает телепорт", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public class AutoAccept extends Module {

    private static final Pattern[] REQUEST_PATTERNS = {
            Pattern.compile("(?iu)([a-z0-9_]{3,16})\\s+(?:просит|хочет).*телепорт"),
            Pattern.compile("(?iu)([a-z0-9_]{3,16})\\s+has requested teleport"),
            Pattern.compile("(?iu)(?:от игрока|игрок)\\s+([a-z0-9_]{3,16})")
    };

    private final BooleanSetting onlyFriend = new BooleanSetting("Только друзья", false);

    public AutoAccept() {
        instance = this;
        this.addSettings(new Setting[]{onlyFriend});
    }

    @EventInit
    public void onPacket(EventPacket e) {
        if (mc.player == null || mc.world == null) return;
        if (e.isSend()) return;

        if (e.getPacket() instanceof GameMessageS2CPacket p) {
            String original = p.content().getString().replaceAll("§.", "");
            String raw = original.toLowerCase(Locale.ROOT);
            if (raw.contains("телепортироваться") || raw.contains("has requested teleport") || raw.contains("просит к вам телепортироваться")) {
                String nickname = extractNickname(original);
                if (onlyFriend.get()) {
                    boolean isFriend = false;
                    for (String friend : FriendStorage.getFriends()) {
                        if (raw.contains(friend.toLowerCase(Locale.ROOT))) {
                            isFriend = true;
                            nickname = friend;
                            break;
                        }
                    }
                    if (!isFriend) {
                        // a friend under a visual /nick: the request shows the fake name, the skin is still theirs
                        String real = nickedFriend(raw);
                        if (real == null) return;
                        nickname = real;
                    }
                }
                mc.player.networkHandler.sendChatCommand("tpaccept");
                Notifications.show(NotificationPreset.AUTO_ACCEPT,
                        nickname == null ? "Teleport request" : nickname);
            }
        }
    }

    /** A friend whose shown (fake) name is in the message, recognised by the real name stored in the skin. */
    private static String nickedFriend(String lowerMessage) {
        var network = net.minecraft.client.MinecraftClient.getInstance().getNetworkHandler();
        if (network == null) return null;
        for (var entry : network.getPlayerList()) {
            String shown = entry.getProfile().name().toLowerCase(Locale.ROOT);
            String display = entry.getDisplayName() == null ? ""
                    : entry.getDisplayName().getString().replaceAll("§.", "").trim().toLowerCase(Locale.ROOT);
            boolean named = containsName(lowerMessage, shown)
                    || !display.isEmpty() && lowerMessage.contains(display);
            if (!named) continue;
            String real = realclient.utils.commands.RealNameCommand.skinOwner(entry);
            if (real != null && FriendStorage.isFriend(real)) return real;
        }
        return null;
    }

    private static boolean containsName(String message, String name) {
        return name.length() >= 3
                && Pattern.compile("(?<![a-z0-9_])" + Pattern.quote(name) + "(?![a-z0-9_])").matcher(message).find();
    }

    private static String extractNickname(String message) {
        for (Pattern pattern : REQUEST_PATTERNS) {
            Matcher matcher = pattern.matcher(message);
            if (matcher.find()) {
                return matcher.group(1);
            }
        }
        return null;
    }

    private static AutoAccept instance;

    public static AutoAccept getInstance() {
        return instance;
    }
}
