package realclient.module.impl.misc;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ProfileComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.StringSetting;
import realclient.utils.friends.FriendStorage;
import realclient.utils.other.ReplaceUtils;

@IModule(
    name = "NameProtect",
    description = "Скрывает ваш никнейм и приватность на стримах",
    category = Category.MISC,
    bind = -1
)
@Environment(EnvType.CLIENT)
public class NameProtect extends Module {

    private static NameProtect instance;

    public static String fakeName = "";

    private static final String BRAND = "RealClient";

    public StringSetting name = new StringSetting("Ваше новое имя", "RealClient");

    public BooleanSetting hideFriends = new BooleanSetting("Скрывать друзей", false);

    public BooleanSetting grief = new BooleanSetting("Скрывать гриф", false);

    public BooleanSetting censorChat = new BooleanSetting("Цензура", false);

    public BooleanSetting defaultSkins = new BooleanSetting("Дефолтные скины", false);

    private static final int WHITE_RGB = 0xFFFFFF;

    private static final String[] CENSORED_COMMANDS = {
        "/tpa", "/login", "/l", "/reg", "/register",
        "/warp", "/pay", ".friend add"
    };

    private static final String[] CENSORED_COMMANDS_FROM_START = {
        "/an"
    };

    public NameProtect() {
        instance = this;
        addSettings(new Setting[]{
            this.name, this.hideFriends, this.grief, this.censorChat,
            this.defaultSkins
        });
    }

    @Override
    public String getDisplayName() {
        return "Streamer Mode";
    }

    @EventInit
    private void onUpdate(EventUpdate e) {
        fakeName = this.getReplacementName();
    }

    public static String getReplaced(String input) {
        NameProtect np = instance;
        if (np == null || !np.enable || input == null) {
            return input;
        }
        String replacement = np.getReplacementName();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.getSession() != null) {
            input = np.replaceIgnoreCase(input, mc.getSession().getUsername(), replacement);
        }
        if (np.hideFriends.get()) {
            for (String friend : FriendStorage.getFriends()) {
                input = np.replaceIgnoreCase(input, friend, replacement);
            }
        }
        return input;
    }

    public static boolean isEnabled() {
        return instance != null && instance.enable;
    }

    public static NameProtect getInstance() {
        return instance;
    }

    // patch() вызывается на каждую строку каждого кадра: результат кэшируется, пока не изменились настройки/имя/друзья.
    private final java.util.concurrent.ConcurrentHashMap<String, String> patchCache = new java.util.concurrent.ConcurrentHashMap<>();
    private volatile int patchSignature = Integer.MIN_VALUE;

    private int computePatchSignature(String replacement, String username) {
        int sig = 17;
        sig = sig * 31 + replacement.hashCode();
        sig = sig * 31 + (username == null ? 0 : username.hashCode());
        sig = sig * 31 + (this.hideFriends.get() ? 1 : 0);
        sig = sig * 31 + (this.grief.get() ? 1 : 0);
        if (this.hideFriends.get()) {
            sig = sig * 31 + FriendStorage.getFriends().hashCode();
        }
        return sig;
    }

    public String patch(String text) {
        if (!this.shouldPatch()) {
            return text;
        }
        String replacement = this.getReplacementName();
        String username = mc.getSession().getUsername();
        int sig = this.computePatchSignature(replacement, username);
        if (sig != this.patchSignature) {
            this.patchCache.clear();
            this.patchSignature = sig;
        }
        String cached = text == null ? null : this.patchCache.get(text);
        if (cached != null) {
            return cached;
        }
        String out = this.replaceIgnoreCase(text, username, replacement);
        if (this.hideFriends.get()) {
            for (String friend : FriendStorage.getFriends()) {
                out = this.replaceIgnoreCase(out, friend, replacement);
            }
        }
        out = this.patchGrief(out);
        if (text != null && out != null) {
            if (this.patchCache.size() > 4096) {
                this.patchCache.clear();
            }
            this.patchCache.put(text, out);
        }
        return out;
    }

    public String patchIncomingText(String text) {
        return this.patch(text);
    }

    public Text patchText(Text text) {
        if (text == null) {
            return null;
        } else if (!this.shouldPatch()) {
            return text;
        } else {
            String replacement = this.getReplacementName();
            Text output = ReplaceUtils.replace(text, mc.getSession().getUsername(), replacement);
            if (this.hideFriends.get()) {
                for (String friend : FriendStorage.getFriends()) {
                    output = ReplaceUtils.replace(output, friend, replacement);
                }
            }
            return output;
        }
    }

    public String getReplacementName() {
        String value = this.name.get();
        if (value != null && value.equalsIgnoreCase("realclient")) {
            return BRAND; // старое сохранённое имя по умолчанию
        }
        return value != null && !value.isBlank() ? value : BRAND;
    }

    public boolean shouldHideGrief() {
        return this.grief.get();
    }

    public boolean isCensorChatEnabled() {
        return this.enable && this.censorChat.get();
    }

    public int getCensorStartIndex(String text) {
        if (!this.isCensorChatEnabled() || text == null || text.isEmpty()) return -1;
        String lower = text.toLowerCase(Locale.ROOT);

        for (String cmd : CENSORED_COMMANDS_FROM_START) {
            if (lower.startsWith(cmd) || cmd.startsWith(lower)) {
                return 0;
            }
        }

        for (String cmd : CENSORED_COMMANDS) {
            if (lower.startsWith(cmd)) {
                int len = cmd.length();
                if (lower.length() == len) return len;
                if (lower.charAt(len) == ' ') return len;
            }
        }
        return -1;
    }

    private String replaceIgnoreCase(String text, String target, String replacement) {
        if (text == null || target == null || target.isEmpty()) {
            return text;
        }
        Pattern pattern = getOrCachePattern(target);
        return pattern.matcher(text).replaceAll(Matcher.quoteReplacement(replacement));
    }

    private static final int PATTERN_CACHE_LIMIT = 64;
    private static final Map<String, Pattern> PATTERN_CACHE = new LinkedHashMap<String, Pattern>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Pattern> eldest) {
            return this.size() > PATTERN_CACHE_LIMIT;
        }
    };

    private static Pattern getOrCachePattern(String target) {
        synchronized (PATTERN_CACHE) {
            Pattern cached = PATTERN_CACHE.get(target);
            if (cached != null) {
                return cached;
            }
            Pattern compiled = Pattern.compile(Pattern.quote(target), Pattern.CASE_INSENSITIVE);
            PATTERN_CACHE.put(target, compiled);
            return compiled;
        }
    }

    private static final Pattern GRIEF_ANARCHY = Pattern.compile("Анархия-\\d+");
    private static final Pattern GRIEF_GRIEF = Pattern.compile("ГРИФ #\\d+");
    private static final Pattern GRIEF_FUNTIME = Pattern.compile("(?i)funtime\\.su");
    private static final Pattern GRIEF_SPOOKY = Pattern.compile("(?i)spookytime\\.net");

    private String patchGrief(String text) {
        if (text == null) return null;
        String out = text;
        if (this.grief.get()) {
            out = GRIEF_ANARCHY.matcher(out).replaceAll(BRAND);
            out = GRIEF_GRIEF.matcher(out).replaceAll(BRAND);
            out = GRIEF_FUNTIME.matcher(out).replaceAll(BRAND);
            out = GRIEF_SPOOKY.matcher(out).replaceAll(BRAND);
        }
        return out;
    }

    public String patchServerAndGrief(String text) {
        return this.patchGrief(text);
    }

    public ItemStack buildHeadReplacement(net.minecraft.entity.player.PlayerEntity holder) {
        if (holder == null) return null;
        UUID uuid = holder.getUuid();
        if (uuid == null) return null;
        HeadStack cached = HEAD_STACK_CACHE.get(uuid);
        if (cached != null && cached.stack != null) {
            return cached.stack;
        }
        try {
            ItemStack head = new ItemStack(Items.PLAYER_HEAD);
            head.set(DataComponentTypes.PROFILE, ProfileComponent.ofStatic(holder.getGameProfile()));
            HeadStack hs = new HeadStack();
            hs.stack = head;
            HEAD_STACK_CACHE.put(uuid, hs);
            return head;
        } catch (Throwable t) {
            return null;
        }
    }

    private static final Map<UUID, HeadStack> HEAD_STACK_CACHE = new ConcurrentHashMap<>();
    private static final class HeadStack { ItemStack stack; }

    public boolean shouldForceDefaultSkins() {
        // (kept: default-skin replacement is not one of the removed options)
        return this.enable && this.defaultSkins.get();
    }

    private boolean shouldPatch() {
        return this.enable && mc != null && mc.player != null && mc.world != null;
    }
}
