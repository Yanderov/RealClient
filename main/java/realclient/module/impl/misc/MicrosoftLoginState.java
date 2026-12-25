package realclient.module.impl.misc;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.session.Session;

/**
 * Verbatim Yarn port of Dimasik CustomTitleImagesMicrosoftStateAuthMethodState:
 * device-code Microsoft login (oauth20_connect -> poll token -> Xbox Live auth ->
 * XSTS -> Minecraft login_with_xbox -> profile), plus cookie/refresh-token import
 * via MicrosoftLoginEntry. Callbacks run on the client thread.
 */
public final class MicrosoftLoginState {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15L)).followRedirects(HttpClient.Redirect.NORMAL).build();
    private volatile boolean enabled;
    private volatile boolean active;
    private volatile boolean running;
    private volatile String text = "";
    private Thread thread;

    private static JsonObject parseJson(String otherText) {
        if (otherText != null && !otherText.isBlank() && otherText.charAt(0) == '{') {
            try {
                JsonElement json = JsonParser.parseString(otherText);
                return json.isJsonObject() ? json.getAsJsonObject() : new JsonObject();
            } catch (RuntimeException ex) {
                return new JsonObject();
            }
        } else {
            return new JsonObject();
        }
    }

    private JsonObject parseJsonObject(String otherText, boolean flag) {
        try {
            JsonObject json = new JsonObject();
            json.addProperty("AuthMethod", "RPS");
            json.addProperty("SiteName", "user.auth.xboxlive.com");
            json.addProperty("RpsTicket", flag ? "d=" + otherText : otherText);
            JsonObject otherJson = new JsonObject();
            otherJson.add("Properties", json);
            otherJson.addProperty("RelyingParty", "http://auth.xboxlive.com");
            otherJson.addProperty("TokenType", "JWT");
            StatusEntry statusEntry = sendStatusEntry("POST", "https://user.auth.xboxlive.com/user/authenticate", otherJson.toString(), "");
            return statusEntry.status != 200 ? null : parseJson(statusEntry.body);
        } catch (Exception ex) {
            return null;
        }
    }

    private static String buildText(JsonObject json, String otherText) {
        if (json != null && json.has(otherText) && !json.get(otherText).isJsonNull()) {
            JsonElement otherJson = json.get(otherText);
            return otherJson.isJsonPrimitive() ? otherJson.getAsString() : "";
        } else {
            return "";
        }
    }

    private static UUID computeUuid(String otherText) {
        String nextText = otherText.replace("-", "");
        String prevText = nextText.replaceFirst("(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5");
        return UUID.fromString(prevText);
    }

    private void handleRunnable(Runnable task) {
        applyTask(() -> {
            if (!this.running) {
                this.running = true;
                this.enabled = false;
                this.text = "";
                task.run();
            }
        });
    }

    private static String createText(JsonObject json, String otherText) {
        if (json.has("DisplayClaims") && json.get("DisplayClaims").isJsonObject()) {
            JsonObject otherJson = json.getAsJsonObject("DisplayClaims");
            if (otherJson.has("xui") && otherJson.get("xui").isJsonArray() && !otherJson.getAsJsonArray("xui").isEmpty()) {
                JsonElement nextJson = otherJson.getAsJsonArray("xui").get(0);
                return !nextJson.isJsonObject() ? "" : buildText(nextJson.getAsJsonObject(), otherText);
            } else {
                return "";
            }
        } else {
            return "";
        }
    }

    private static String parse(String otherText) {
        try {
            String[] texts = otherText.split("\\.");
            if (texts.length < 2) {
                return "";
            } else {
                byte[] bytes = Base64.getUrlDecoder().decode(resolveText(texts[1]));
                JsonObject json = parseJson(new String(bytes, StandardCharsets.UTF_8));
                JsonElement otherJson = json.get("xid");
                if (otherJson != null && !otherJson.isJsonNull() && otherJson.isJsonPrimitive()) {
                    return otherJson.getAsJsonPrimitive().isNumber() ? otherJson.getAsJsonPrimitive().getAsNumber().toString() : otherJson.getAsString();
                } else {
                    return "";
                }
            }
        } catch (RuntimeException ex) {
            return "";
        }
    }

    public String findText() {
        return this.text == null ? "" : this.text;
    }

    private static String loadText(String... texts) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < texts.length; i += 2) {
            if (i > 0) {
                sb.append('&');
            }
            sb.append(URLEncoder.encode(texts[i], StandardCharsets.UTF_8));
            sb.append('=');
            sb.append(URLEncoder.encode(texts[i + 1], StandardCharsets.UTF_8));
        }
        return sb.toString();
    }

    private static int calculateJsonObject(JsonObject json, String otherText, int count) {
        if (json != null && json.has(otherText) && json.get(otherText).isJsonPrimitive()) {
            try {
                return Math.max(1, json.get(otherText).getAsInt());
            } catch (RuntimeException ex) {
                return count;
            }
        } else {
            return count;
        }
    }

    private void processConsumer(Consumer<Session> consumer, Consumer<String> otherConsumer, BiConsumer<String, String> biConsumer) {
        try {
            JsonObject json = computeJson(
                "https://login.live.com/oauth20_connect.srf",
                loadText("client_id", "00000000402b5328", "scope", "service::user.auth.xboxlive.com::MBI_SSL", "response_type", "device_code")
            );
            String otherText = buildText(json, "user_code");
            String nextText = buildText(json, "device_code");
            String prevText = buildText(json, "verification_uri");
            if (prevText.isBlank()) {
                prevText = buildText(json, "verification_url");
            }
            if (otherText.isBlank() || nextText.isBlank()) {
                throw new IllegalStateException("generic");
            }
            this.text = otherText;
            String curText = prevText.isBlank() ? "https://www.microsoft.com/link" : prevText;
            applyTask(() -> biConsumer.accept(otherText, curText));
            String tmpText = this.findText(nextText, calculateJsonObject(json, "expires_in", 900), calculateJsonObject(json, "interval", 5));
            this.parseText(tmpText, consumer);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            this.handleConsumer(otherConsumer, "cancel");
        } catch (Exception err) {
            this.handleConsumer(otherConsumer, this.active ? "cancel" : (err instanceof IllegalStateException ? err.getMessage() : "generic"));
        }
    }

    private String findText(String otherText, int count, int index) throws Exception {
        long time = System.nanoTime() + Math.max(30, count) * 1000000000L;
        int size = Math.max(2, index);
        while (System.nanoTime() < time) {
            if (this.active) {
                throw new InterruptedException();
            }
            Thread.sleep(size * 1000L);
            if (this.active) {
                throw new InterruptedException();
            }
            StatusEntry statusEntry = sendStatusEntry(
                "POST",
                "https://login.live.com/oauth20_token.srf",
                loadText("client_id", "00000000402b5328", "grant_type", "urn:ietf:params:oauth:grant-type:device_code", "device_code", otherText),
                ""
            );
            JsonObject json = parseJson(statusEntry.body);
            String nextText = buildText(json, "access_token");
            if (!nextText.isBlank()) {
                return nextText;
            }
            String prevText = buildText(json, "error");
            if (!prevText.equals("authorization_pending")) {
                if (!prevText.equals("slow_down")) {
                    if (!prevText.equals("authorization_declined") && !prevText.equals("access_denied")) {
                        if (!prevText.equals("expired_token") && !prevText.equals("bad_verification_code")) {
                            throw new IllegalStateException("generic");
                        }
                        throw new IllegalStateException("cancel");
                    }
                    throw new IllegalStateException("cancel");
                }
                size += 5;
            }
        }
        throw new IllegalStateException("cancel");
    }

    private static String resolveText(String otherText) {
        int count = otherText.length() % 4;
        return count == 0 ? otherText : otherText + "====".substring(count);
    }

    public boolean readEnabled() {
        return this.enabled;
    }

    private static void applyTask(Runnable task) {
        MinecraftClient.getInstance().execute(task);
    }

    private void handleConsumer(Consumer<String> consumer, String otherText) {
        String nextText = this.active ? "cancel" : (otherText == null ? "generic" : otherText);
        this.handleRunnable(() -> consumer.accept(nextText));
    }

    public void update() {
        if (this.enabled && !this.running) {
            this.active = true;
            this.text = "";
            Thread otherThread = this.thread;
            if (otherThread != null) {
                otherThread.interrupt();
            }
        }
    }

    private static JsonObject computeJson(String otherText, String nextText) throws Exception {
        StatusEntry statusEntry = sendStatusEntry("POST", otherText, nextText, "");
        if (statusEntry.status >= 200 && statusEntry.status < 300) {
            return parseJson(statusEntry.body);
        } else {
            throw new IllegalStateException("generic");
        }
    }

    private void parseText(String otherText, Consumer<Session> consumer) throws Exception {
        JsonObject json = this.parseJsonObject(otherText, false);
        if (json == null) {
            json = this.parseJsonObject(otherText, true);
        }
        if (json != null && json.has("Token")) {
            String nextText = json.get("Token").getAsString();
            String prevText = createText(json, "uhs");
            JsonObject otherJson = this.computeJson(nextText);
            if (!otherJson.has("Token")) {
                throw new IllegalStateException("generic");
            }
            String curText = otherJson.get("Token").getAsString();
            String tmpText = createText(otherJson, "uhs");
            if (tmpText.isBlank()) {
                tmpText = prevText;
            }
            JsonObject nextJson = computeJson("https://api.minecraftservices.com/authentication/login_with_xbox", resolveJsonObject(tmpText, curText), "");
            String altText = buildText(nextJson, "access_token");
            if (altText.isBlank()) {
                throw new IllegalStateException("generic");
            }
            StatusEntry statusEntry = sendStatusEntry("GET", "https://api.minecraftservices.com/minecraft/profile", "", "Bearer " + altText);
            if (statusEntry.status == 404) {
                throw new IllegalStateException("nogame");
            }
            JsonObject prevJson = parseJson(statusEntry.body);
            String subText = buildText(prevJson, "name");
            String srcText = buildText(prevJson, "id");
            if (!subText.isBlank() && !srcText.isBlank()) {
                String dstText = parse(curText);
                Session user = new Session(subText, computeUuid(srcText), altText, dstText.isBlank() ? Optional.empty() : Optional.of(dstText), Optional.empty());
                if (this.active) {
                    throw new InterruptedException();
                }
                this.handleRunnable(() -> {
                    if (!this.active) {
                        consumer.accept(user);
                    }
                });
            } else {
                throw new IllegalStateException("nogame");
            }
        } else {
            throw new IllegalStateException("generic");
        }
    }

    private static JsonObject resolveJsonObject(String otherText, String nextText) {
        JsonObject json = new JsonObject();
        json.addProperty("identityToken", "XBL3.0 x=" + otherText + ";" + nextText);
        return json;
    }

    private static JsonObject computeJson(String otherText, JsonObject json, String nextText) throws Exception {
        StatusEntry statusEntry = sendStatusEntry("POST", otherText, json.toString(), nextText);
        if (statusEntry.status >= 200 && statusEntry.status < 300) {
            return parseJson(statusEntry.body);
        } else {
            throw new IllegalStateException("generic");
        }
    }

    private JsonObject computeJson(String otherText) throws Exception {
        JsonArray jsonArray = new JsonArray();
        jsonArray.add(otherText);
        JsonObject json = new JsonObject();
        json.addProperty("SandboxId", "RETAIL");
        json.add("UserTokens", jsonArray);
        JsonObject otherJson = new JsonObject();
        otherJson.add("Properties", json);
        otherJson.addProperty("RelyingParty", "rp://api.minecraftservices.com/");
        otherJson.addProperty("TokenType", "JWT");
        StatusEntry statusEntry = sendStatusEntry("POST", "https://xsts.auth.xboxlive.com/xsts/authorize", otherJson.toString(), "");
        if (statusEntry.status == 401) {
            JsonObject nextJson = parseJson(statusEntry.body);
            long time = nextJson.has("XErr") ? nextJson.get("XErr").getAsLong() : 0L;
            if (time == 2148916233L) {
                throw new IllegalStateException("child");
            } else if (time == 2148916238L) {
                throw new IllegalStateException("noxbox");
            } else {
                throw new IllegalStateException("generic");
            }
        } else if (statusEntry.status != 200) {
            throw new IllegalStateException("generic");
        } else {
            return parseJson(statusEntry.body);
        }
    }

    private static StatusEntry sendStatusEntry(String otherText, String nextText, String prevText, String curText) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(nextText)).timeout(Duration.ofSeconds(20L)).header("Accept", "application/json");
        if (!curText.isBlank()) {
            builder.header("Authorization", curText);
        }
        if ("GET".equals(otherText)) {
            builder.GET();
        } else if (prevText.startsWith("{")) {
            builder.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(prevText));
        } else {
            builder.header("Content-Type", "application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(prevText));
        }
        HttpResponse<String> httpResponse = HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        return new StatusEntry(httpResponse.statusCode(), httpResponse.body() == null ? "" : httpResponse.body());
    }

    public void handleConsumer(Consumer<Session> consumer, Consumer<String> otherConsumer, BiConsumer<String, String> biConsumer) {
        if (!this.enabled) {
            this.enabled = true;
            this.active = false;
            this.running = false;
            this.text = "";
            this.thread = new Thread(() -> this.processConsumer(consumer, otherConsumer, biConsumer), "dimasik-microsoft-login");
            this.thread.setDaemon(true);
            this.thread.start();
        }
    }

    public void parseText(String otherText, Consumer<Session> consumer, Consumer<String> otherConsumer) {
        if (!this.enabled) {
            this.enabled = true;
            this.active = false;
            this.running = false;
            this.text = "";
            this.thread = new Thread(() -> {
                try {
                    this.parseText(MicrosoftLoginEntry.parseText(otherText), consumer);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    this.handleConsumer(otherConsumer, "cancel");
                } catch (Exception err) {
                    this.handleConsumer(otherConsumer, this.active ? "cancel" : "generic");
                }
            }, "dimasik-credential-login");
            this.thread.setDaemon(true);
            this.thread.start();
        }
    }

    private record StatusEntry(int status, String body) {
    }
}
