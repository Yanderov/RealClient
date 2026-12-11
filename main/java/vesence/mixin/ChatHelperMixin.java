package vesence.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import vesence.Vesence;
import vesence.module.impl.misc.ChatHelper;
import vesence.utils.friends.FriendStorage;
import vesence.utils.chat.ClientChat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Mixin(ChatHud.class)
public abstract class ChatHelperMixin {
    @Unique private static final String FRIEND_CLICK_MARKER = "vesence:friend:";
    @Unique private String vesence$lastMessage = "";
    @Unique private int vesence$repeatCount;

    @ModifyVariable(method = "addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V", at = @At("HEAD"), argsOnly = true)
    private Text vesence$processChatMessage(Text message) {
        ChatHelper helper = Vesence.get != null && Vesence.get.manager != null ? Vesence.get.manager.get(ChatHelper.class) : null;
        if (helper == null || !helper.enable) {
            vesence$lastMessage = "";
            vesence$repeatCount = 0;
        } else {
            String plain = message.getString();
            boolean dotCommand = plain.trim().startsWith(".");
            if (helper.antiSpam.get() && !dotCommand) {
                if (plain.equals(vesence$lastMessage)) {
                    vesence$repeatCount++;
                    ChatHudAccessor accessor = (ChatHudAccessor) this;
                    boolean removed = accessor.vesence$getMessages().removeIf(line -> line.content().getString().equals(plain) || line.content().getString().startsWith(plain + " ("));
                    if (removed) accessor.vesence$refresh();
                    message = message.copy().append(Text.literal(" (" + vesence$repeatCount + ")").formatted(net.minecraft.util.Formatting.GRAY));
                } else {
                    vesence$lastMessage = plain;
                    vesence$repeatCount = 1;
                }
            } else {
                vesence$lastMessage = "";
                vesence$repeatCount = 0;
            }

            if (!dotCommand && !ClientChat.isClientMessage(message) && helper.highlightFriends.get() && FriendStorage.getFriends().stream().anyMatch(name -> !name.isBlank() && plain.contains(name))) {

                message = Text.literal(message.getString()).formatted(net.minecraft.util.Formatting.GREEN);
            }
        }
        return vesence$markPlayerNames(message);
    }

    @Unique
    private static Text vesence$markPlayerNames(Text message) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (message == null || client == null || client.getNetworkHandler() == null) return message;

        String selfName = client.player == null ? "" : client.player.getGameProfile().name();
        List<String> names = new ArrayList<>();
        client.getNetworkHandler().getPlayerList().forEach(entry -> {
            String name = entry.getProfile().name();
            if (name != null && !name.isBlank() && !name.equalsIgnoreCase(selfName)) names.add(name);
        });
        if (names.isEmpty()) return message;
        names.sort(Comparator.comparingInt(String::length).reversed());

        MutableText marked = Text.empty();
        boolean[] changed = {false};
        message.visit((style, segment) -> {
            vesence$appendMarkedSegment(marked, style, segment, names, changed);
            return java.util.Optional.empty();
        }, Style.EMPTY);
        return changed[0] ? marked : message;
    }

    @Unique
    private static void vesence$appendMarkedSegment(MutableText output, Style style, String segment,
                                                     List<String> names, boolean[] changed) {
        if (segment == null || segment.isEmpty()) return;
        String lower = segment.toLowerCase(Locale.ROOT);
        int cursor = 0;
        while (cursor < segment.length()) {
            int bestStart = -1;
            String bestName = null;
            for (String name : names) {
                int start = lower.indexOf(name.toLowerCase(Locale.ROOT), cursor);
                while (start >= 0 && !vesence$isNicknameBoundary(segment, start, start + name.length())) {
                    start = lower.indexOf(name.toLowerCase(Locale.ROOT), start + 1);
                }
                if (start >= 0 && (bestStart < 0 || start < bestStart
                        || (start == bestStart && name.length() > bestName.length()))) {
                    bestStart = start;
                    bestName = name;
                }
            }
            if (bestStart < 0) {
                output.append(Text.literal(segment.substring(cursor)).setStyle(style));
                break;
            }
            if (bestStart > cursor) {
                output.append(Text.literal(segment.substring(cursor, bestStart)).setStyle(style));
            }
            int end = bestStart + bestName.length();
            output.append(Text.literal(segment.substring(bestStart, end))
                    .setStyle(style.withInsertion(FRIEND_CLICK_MARKER + bestName)));
            changed[0] = true;
            cursor = end;
        }
    }

    @Unique
    private static boolean vesence$isNicknameBoundary(String text, int start, int end) {
        return (start == 0 || !vesence$isNicknameChar(text.charAt(start - 1)))
                && (end == text.length() || !vesence$isNicknameChar(text.charAt(end)));
    }

    @Unique
    private static boolean vesence$isNicknameChar(char c) {
        return c == '_' || Character.isLetterOrDigit(c);
    }
}
