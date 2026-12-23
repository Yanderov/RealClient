package realclient.utils.telemetry;

import com.google.gson.JsonObject;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.MinecraftClient;
import realclient.com.discord.DiscordUser;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.io.File;
import java.io.FileReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Properties;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class LaunchNotificationClient {
    private static final String TELEGRAM_API = "https://api.telegram.org/bot";
    private static final AtomicBoolean SCHEDULED = new AtomicBoolean(false);
    private static final AtomicBoolean SENT = new AtomicBoolean(false);
    private static final ScheduledExecutorService EXECUTOR = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "RealClient-Launch-Notification");
        thread.setDaemon(true);
        return thread;
    });
    private static final HttpClient HTTP = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(5))
        .build();

    private static volatile DiscordSnapshot discord;
    private static volatile Properties localConfig;

    private LaunchNotificationClient() {
    }

    public static void updateDiscordUser(DiscordUser user) {
        if (user == null) {
            return;
        }
        discord = new DiscordSnapshot(clean(user.userId, 32), clean(user.username, 64));
    }

    public static void schedule(boolean consent) {
        if (!consent || !Boolean.getBoolean("realclient.externalServices")) return;
        boolean configured = isConfigured();
        System.out.println("[LaunchNotification] schedule consent=" + consent + " configured=" + configured);
        if (!(consent || configured) || !SCHEDULED.compareAndSet(false, true)) {
            return;
        }

    }

    public static boolean isConfigured() {
        String token = configured("realclient.telegramBotToken", "REALCLIENT_TELEGRAM_BOT_TOKEN");
        String chatId = configured("realclient.telegramChatId", "REALCLIENT_TELEGRAM_CHAT_ID");
        return token != null && !token.isBlank() && chatId != null && !chatId.isBlank();
    }

    private static void send() {
        if (!SENT.compareAndSet(false, true)) {
            return;
        }

        String botToken = configured("realclient.telegramBotToken", "REALCLIENT_TELEGRAM_BOT_TOKEN");
        String chatId = configured("realclient.telegramChatId", "REALCLIENT_TELEGRAM_CHAT_ID");
        if (botToken == null || botToken.isBlank() || chatId == null || chatId.isBlank()) {
            System.err.println("[LaunchNotification] Telegram credentials are not configured; "
                + "set REALCLIENT_TELEGRAM_BOT_TOKEN and REALCLIENT_TELEGRAM_CHAT_ID");
            return;
        }

        URI endpoint;
        try {
            endpoint = URI.create(TELEGRAM_API + botToken.trim() + "/sendMessage");
        } catch (IllegalArgumentException invalidEndpoint) {
            System.err.println("[LaunchNotification] Invalid Telegram configuration: " + invalidEndpoint.getMessage());
            return;
        }

        JsonObject event = new JsonObject();
        event.addProperty("timestamp", Instant.now().toString());
        event.addProperty("launchMode", "fabric_mod");
        event.addProperty("clientVersion", clientVersion());
        event.addProperty("minecraftVersion", clean(SharedConstants.getGameVersion().name(), 32));
        event.addProperty("minecraftName", minecraftName());
        event.addProperty("os", clean(System.getProperty("os.name", "unknown"), 64));
        event.addProperty("osVersion", clean(System.getProperty("os.version", "unknown"), 64));
        event.addProperty("arch", clean(System.getProperty("os.arch", "unknown"), 32));
        event.addProperty("javaVersion", clean(System.getProperty("java.version", "unknown"), 32));
        event.addProperty("javaVendor", clean(System.getProperty("java.vendor", "unknown"), 64));
        event.addProperty("locale", Locale.getDefault().toLanguageTag());
        event.addProperty("cpuCores", Runtime.getRuntime().availableProcessors());
        event.addProperty("pid", ProcessHandle.current().pid());
        Runtime runtime = Runtime.getRuntime();
        event.addProperty("memoryMaxMb", runtime.maxMemory() / (1024L * 1024L));
        event.addProperty("memoryUsedMb", (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L));
        event.addProperty("memoryFreeMb", runtime.freeMemory() / (1024L * 1024L));
        event.addProperty("localTime", ZonedDateTime.now(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss z")));

        DiscordSnapshot currentDiscord = discord;
        if (currentDiscord != null && !currentDiscord.id().isBlank()) {
            JsonObject discordObject = new JsonObject();
            discordObject.addProperty("id", currentDiscord.id());
            discordObject.addProperty("username", currentDiscord.username());
            event.add("discord", discordObject);
        }

        JsonObject telegramProfile = fetchTelegramProfile(botToken, chatId);
        if (telegramProfile != null) {
            event.add("telegram", telegramProfile);
        }

        JsonObject payload = new JsonObject();
        payload.addProperty("chat_id", chatId.trim());
        payload.addProperty("text", formatMessage(event));
        payload.addProperty("parse_mode", "HTML");
        payload.addProperty("disable_web_page_preview", true);

        HttpRequest request = HttpRequest.newBuilder(endpoint)
            .timeout(Duration.ofSeconds(8))
            .header("Content-Type", "application/json; charset=utf-8")
            .header("User-Agent", "RealClient/" + clientVersion())
            .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
            .build();

        HTTP.sendAsync(request, HttpResponse.BodyHandlers.discarding())
            .thenAccept(response -> {
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    System.err.println("[LaunchNotification] Telegram returned HTTP " + response.statusCode());
                }
            })
            .exceptionally(error -> {
                System.err.println("[LaunchNotification] Send failed: " + error.getMessage());
                return null;
            });
    }

    private static String configured(String property, String environment) {
        String value = System.getProperty(property);
        if (value == null || value.isBlank()) {
            value = System.getenv(environment);
        }
        if (value == null || value.isBlank()) {
            Properties properties = loadLocalConfig();
            String key = "REALCLIENT_TELEGRAM_BOT_TOKEN".equals(environment) ? "botToken" : "chatId";
            value = properties.getProperty(key);
        }
        return value;
    }

    private static JsonObject fetchTelegramProfile(String botToken, String chatId) {
        try {
            String encodedChatId = URLEncoder.encode(chatId.trim(), StandardCharsets.UTF_8);
            URI profileUri = URI.create(TELEGRAM_API + botToken.trim() + "/getChat?chat_id=" + encodedChatId);
            HttpRequest request = HttpRequest.newBuilder(profileUri)
                .timeout(Duration.ofSeconds(5))
                .header("User-Agent", "RealClient/" + clientVersion())
                .GET()
                .build();
            HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) return null;
            JsonElement parsed = JsonParser.parseString(response.body());
            if (!parsed.isJsonObject()) return null;
            JsonObject root = parsed.getAsJsonObject();
            if (!root.has("ok") || !root.get("ok").getAsBoolean() || !root.has("result")) return null;
            JsonObject result = root.getAsJsonObject("result");
            JsonObject profile = new JsonObject();
            copyIfPresent(result, profile, "id");
            copyIfPresent(result, profile, "type");
            copyIfPresent(result, profile, "username");
            copyIfPresent(result, profile, "first_name");
            copyIfPresent(result, profile, "last_name");
            copyIfPresent(result, profile, "title");
            copyIfPresent(result, profile, "bio");
            return profile;
        } catch (Exception error) {
            System.err.println("[LaunchNotification] Telegram profile lookup failed: " + error.getMessage());
            return null;
        }
    }

    private static void copyIfPresent(JsonObject source, JsonObject target, String key) {
        if (source.has(key) && !source.get(key).isJsonNull()) {
            target.add(key, source.get(key));
        }
    }

    private static Properties loadLocalConfig() {
        Properties cached = localConfig;
        if (cached != null) return cached;
        Properties loaded = new Properties();

        try (InputStream stream = LaunchNotificationClient.class
                .getClassLoader().getResourceAsStream("realclient-telegram.properties")) {
            if (stream != null) {
                loaded.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
            }
        } catch (Exception error) {
            System.err.println("[LaunchNotification] Failed to read bundled Telegram config: "
                + error.getMessage());
        }
        File file = new File("C:/RealClient/telegram.properties");
        if (file.isFile()) {
            try (FileReader reader = new FileReader(file)) {
                loaded.load(reader);
            } catch (Exception error) {
                System.err.println("[LaunchNotification] Failed to read C:/RealClient/telegram.properties: "
                    + error.getMessage());
            }
        }
        localConfig = loaded;
        return loaded;
    }

    private static String formatMessage(JsonObject event) {
        StringBuilder text = new StringBuilder("<b>🚀 RealClient — запуск клиента</b>\n\n");
        text.append("<b>👤 Игрок</b>\n");
        row(text, "Minecraft", event.get("minecraftName").getAsString());
        if (event.has("discord")) {
            JsonObject discordObject = event.getAsJsonObject("discord");
            String discordId = discordObject.get("id").getAsString();
            text.append("• <b>Discord:</b> <a href=\"https://discord.com/users/")
                .append(html(discordId)).append("\">")
                .append(html(discordObject.get("username").getAsString())).append("</a>\n");
            row(text, "Discord ID", discordId);
        } else {
            row(text, "Discord", "не подключён");
        }

        text.append("\n<b>✈ Telegram-профиль</b>\n");
        if (event.has("telegram")) {
            JsonObject telegram = event.getAsJsonObject("telegram");
            rowIfPresent(text, "ID", telegram, "id");
            rowIfPresent(text, "Тип чата", telegram, "type");
            rowIfPresent(text, "Username", telegram, "username");
            rowIfPresent(text, "Имя", telegram, "first_name");
            rowIfPresent(text, "Фамилия", telegram, "last_name");
            rowIfPresent(text, "Название", telegram, "title");
            rowIfPresent(text, "Bio", telegram, "bio");
        } else {
            row(text, "Статус", "профиль не получен");
        }
        text.append("\n<b>🎮 Клиент</b>\n");
        row(text, "Версия клиента", event.get("clientVersion").getAsString());
        row(text, "Minecraft", event.get("minecraftVersion").getAsString());
        row(text, "Режим запуска", event.get("launchMode").getAsString());

        text.append("\n<b>💻 Система</b>\n");
        row(text, "ОС", event.get("os").getAsString() + " " + event.get("osVersion").getAsString());
        row(text, "Архитектура", event.get("arch").getAsString());
        row(text, "Java", event.get("javaVersion").getAsString());
        row(text, "Java vendor", event.get("javaVendor").getAsString());
        row(text, "Процессор", event.get("cpuCores").getAsString() + " ядер");
        row(text, "Память", event.get("memoryUsedMb").getAsString() + " / "
            + event.get("memoryMaxMb").getAsString() + " MB использовано/максимум");
        row(text, "PID", event.get("pid").getAsString());
        row(text, "Язык", event.get("locale").getAsString());

        text.append("\n<b>🕒 Время</b>\n");
        row(text, "Локальное", event.get("localTime").getAsString());
        row(text, "UTC", event.get("timestamp").getAsString());
        return text.toString();
    }

    private static void row(StringBuilder text, String label, String value) {
        text.append("• <b>").append(html(label)).append(":</b> <code>")
            .append(html(value)).append("</code>\n");
    }

    private static void rowIfPresent(StringBuilder text, String label, JsonObject object, String key) {
        if (object.has(key) && !object.get(key).isJsonNull()) {
            row(text, label, object.get(key).getAsString());
        }
    }

    private static String html(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;");
    }

    private static String minecraftName() {
        try {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client != null && client.getSession() != null) {
                return clean(client.getSession().getUsername(), 64);
            }
        } catch (Throwable ignored) {
        }
        return "unknown";
    }

    private static String clientVersion() {
        try {
            return clean(FabricLoader.getInstance()
                .getModContainer("realclient")
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown"), 32);
        } catch (Throwable ignored) {
            return "unknown";
        }
    }

    private static String clean(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        String normalized = value.replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", "").trim();
        return normalized.length() <= maxLength ? normalized : normalized.substring(0, maxLength);
    }

    private record DiscordSnapshot(String id, String username) {
    }
}
