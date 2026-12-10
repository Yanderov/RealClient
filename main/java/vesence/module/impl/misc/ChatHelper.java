package vesence.module.impl.misc;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.module.api.setting.impl.StringSetting;

@IModule(name = "Chat Helper", description = "Вспомогательный набор функций для чата", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class ChatHelper extends Module {
    public final BooleanSetting highlightFriends = new BooleanSetting("Подсвечивать друзей", false);
    public final BooleanSetting chatHistory = new BooleanSetting("История чата", true);
    public final BooleanSetting antiSpam = new BooleanSetting("Анти Спам", true);
    public final BooleanSetting prefixEnabled = new BooleanSetting("Prefix enabled", false);
    public final StringSetting prefix = new StringSetting("Префикс сообщения", "", 32)
            .hidden(() -> !prefixEnabled.get());
    public final BooleanSetting suffixEnabled = new BooleanSetting("Suffix enabled", false);
    public final StringSetting suffix = new StringSetting("Суффикс сообщения", "", 32)
            .hidden(() -> !suffixEnabled.get());
    public final BooleanSetting wordBypass = new BooleanSetting("Word Bypass", false)
            .description("Ставит «1» в конец каждого мата, чтобы обойти фильтр чата");

    // Auto commands (moved from the AutoCommand module): three independent slots, each with
    // its own toggle, text and interval. A slot works only while its own toggle is on.
    public final BooleanSetting auto1Enabled = new BooleanSetting("Команда 1", false);
    public final StringSetting auto1Command = new StringSetting("Команда 1 текст", "", 64)
            .hidden(() -> !auto1Enabled.get());
    public final SliderSetting auto1Interval = (SliderSetting) new SliderSetting("Каждые 1 сек", 60.0, 10.0, 300.0, 5.0)
            .hidden(() -> !auto1Enabled.get());
    public final BooleanSetting auto2Enabled = new BooleanSetting("Команда 2", false);
    public final StringSetting auto2Command = new StringSetting("Команда 2 текст", "", 64)
            .hidden(() -> !auto2Enabled.get());
    public final SliderSetting auto2Interval = (SliderSetting) new SliderSetting("Каждые 2 сек", 60.0, 10.0, 300.0, 5.0)
            .hidden(() -> !auto2Enabled.get());
    public final BooleanSetting auto3Enabled = new BooleanSetting("Команда 3", false);
    public final StringSetting auto3Command = new StringSetting("Команда 3 текст", "", 64)
            .hidden(() -> !auto3Enabled.get());
    public final SliderSetting auto3Interval = (SliderSetting) new SliderSetting("Каждые 3 сек", 60.0, 10.0, 300.0, 5.0)
            .hidden(() -> !auto3Enabled.get());
    private final long[] autoLastSentAt = new long[3];

    /** Swear roots: a word containing one of them gets a trailing "1". */
    private static final String[] SWEAR_ROOTS = {
            "хуй", "хуя", "хуе", "хуёв", "пизд", "бляд", "ебал", "еблан", "ебан", "ебуч",
            "ебл", "ёба", "сука", "пидор", "пидар", "гандон", "мудак", "долбаеб", "долбо",
            "залуп", "шлюх", "ахуе", "охуе", "нахуй"
    };

    public ChatHelper() {
        prefix.description = "Добавляется в начало каждого отправляемого сообщения";
        suffix.description = "Добавляется в конец каждого отправляемого сообщения";
        auto1Interval.description = "Интервал срабатывания команды (секунды)";
        auto2Interval.description = "Интервал срабатывания команды (секунды)";
        auto3Interval.description = "Интервал срабатывания команды (секунды)";
        addSettings(chatHistory, antiSpam, highlightFriends, prefixEnabled, prefix, suffixEnabled, suffix, wordBypass,
                auto1Enabled, auto1Command, auto1Interval,
                auto2Enabled, auto2Command, auto2Interval,
                auto3Enabled, auto3Command, auto3Interval);
    }

    private BooleanSetting autoEnabledAt(int slot) {
        return switch (slot) {
            case 0 -> auto1Enabled;
            case 1 -> auto2Enabled;
            default -> auto3Enabled;
        };
    }

    private StringSetting autoCommandAt(int slot) {
        return switch (slot) {
            case 0 -> auto1Command;
            case 1 -> auto2Command;
            default -> auto3Command;
        };
    }

    private SliderSetting autoIntervalAt(int slot) {
        return switch (slot) {
            case 0 -> auto1Interval;
            case 1 -> auto2Interval;
            default -> auto3Interval;
        };
    }

    @Override
    public void onEnable() {
        super.onEnable();
        long now = System.currentTimeMillis();
        // First run of each slot is due one interval after enabling, not immediately.
        java.util.Arrays.fill(autoLastSentAt, now);
    }

    @vesence.event.EventInit
    public void onTick(vesence.event.lifecycle.ClientTickEvent event) {
        if (!enable || mc.player == null || mc.world == null || mc.currentScreen != null) return;
        long now = System.currentTimeMillis();
        for (int i = 0; i < 3; i++) {
            if (!autoEnabledAt(i).get()) continue;
            String command = normalizeAutoCommand(autoCommandAt(i).get());
            if (command.isEmpty()) continue;
            long intervalMs = Math.round(autoIntervalAt(i).get()) * 1000L;
            if (now - autoLastSentAt[i] < intervalMs) continue;
            autoLastSentAt[i] = now;
            sendAutoCommandEverywhere(command);
        }
    }

    private static String normalizeAutoCommand(String text) {
        if (text == null) return "";
        String value = text.trim();
        return value.startsWith("/") ? value.substring(1).trim() : value;
    }

    /** Sends the command from the main account and from every connected bot. */
    private void sendAutoCommandEverywhere(String command) {
        int sent = 0;
        net.minecraft.client.network.ClientPlayNetworkHandler own = mc.getNetworkHandler();
        if (own != null) {
            own.sendChatCommand(command);
            sent++;
        }
        vesence.bots.BotManager manager = vesence.bots.BotManager.peek();
        if (manager != null) {
            for (vesence.bots.BotSession bot : manager.bots()) {
                if (bot == null || !bot.isInWorld()) continue;
                net.minecraft.client.network.ClientPlayNetworkHandler handler = bot.handler();
                if (handler == null) continue;
                try {
                    handler.sendChatCommand(command);
                    sent++;
                } catch (Throwable error) {
                    System.err.println("[ChatHelper] bot " + bot.name() + " failed to send auto command: " + error);
                }
            }
        }
        vesence.utils.chat.ClientChat.info("Chat Helper", "/" + command + " -> sent from " + sent + " account(s)");
    }

    private static String bypassSwears(String message) {
        StringBuilder out = new StringBuilder(message.length() + 8);
        int i = 0;
        while (i < message.length()) {
            char c = message.charAt(i);
            if (!Character.isLetter(c)) {
                out.append(c);
                i++;
                continue;
            }
            int end = i + 1;
            while (end < message.length() && Character.isLetter(message.charAt(end))) end++;
            String word = message.substring(i, end);
            out.append(word);
            if (isSwear(word)) out.append('1');
            i = end;
        }
        return out.toString();
    }

    private static boolean isSwear(String word) {
        String lower = word.toLowerCase(java.util.Locale.ROOT);
        for (String root : SWEAR_ROOTS) {
            if (lower.contains(root)) return true;
        }
        return false;
    }

    /**
     * Decorates an outgoing typed message with the configured prefix/suffix. Commands
     * (starting with "/") and blank messages are left untouched.
     */
    public String applyAffixes(String message) {
        if (message == null || message.isBlank() || message.startsWith("/")) return message;
        String body = wordBypass.get() ? bypassSwears(message) : message;
        String head = prefixEnabled.get() ? prefix.get() : "";
        String tail = suffixEnabled.get() ? suffix.get() : "";
        if (head.isEmpty() && tail.isEmpty()) return body;
        String decorated = head + body + tail;
        return decorated.length() <= 256 ? decorated : decorated.substring(0, 256);
    }
}
