package realclient.module.impl.misc;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Verbatim Yarn port of Dimasik AutoBuyChatIdState (Telegram/Discord webhook notifier). */
public final class AutoBuyChatIdState {
    private final ArrayDeque<String> queue = new ArrayDeque<>();
    private URI uri;
    private String text;
    private boolean enabled;
    private volatile String label = "Выкл";

    public String getLabel() {
        return this.label;
    }

    public synchronized boolean isTextValid(String otherText, String nextText) {
        if (otherText.matches("[1-9][0-9]{4,15}:[A-Za-z0-9_-]{30,100}") && nextText.matches("-?[1-9][0-9]{0,15}|@[a-zA-Z][a-zA-Z0-9_]{3,31}")) {
            this.clear();
            this.text = nextText;
            this.uri = URI.create("https://api.telegram.org/bot" + otherText + "/sendMessage");
            this.label = "Готов";
            return true;
        } else {
            return false;
        }
    }

    private void applyTime(long time) {
        this.enabled = true;
        URI otherUri = this.uri;
        CompletableFuture.delayedExecutor(time, TimeUnit.MILLISECONDS).execute(() -> this.parseUri(otherUri));
    }

    public synchronized boolean isTextValid(String otherText) {
        if (otherText != null && otherText.matches("https://discord[.]com/api/(?:v10/)?webhooks/[0-9]{15,22}/[A-Za-z0-9._-]{30,200}")) {
            this.clear();
            this.uri = URI.create(otherText + "?wait=true");
            this.label = "Готов";
            return true;
        } else {
            return false;
        }
    }

    public synchronized void handleText(String otherText) {
        if (this.uri != null) {
            if (this.queue.size() >= 32) {
                this.label = "Очередь полна";
            } else {
                this.queue.add(otherText.length() > 1900 ? otherText.substring(0, 1900) : otherText);
                if (!this.enabled) {
                    this.applyTime(0L);
                }
            }
        }
    }

    private void parseUri(URI otherUri) {
        StringBuilder sb = new StringBuilder();
        String otherText;
        synchronized (this) {
            if (this.uri != otherUri) {
                return;
            }
            otherText = this.text;
            while (!this.queue.isEmpty() && sb.length() + this.queue.peek().length() < 2000) {
                sb.append(this.queue.remove()).append('\n');
            }
            this.label = "Отправка";
        }
        long time = 1000L;
        String nextText;
        try (HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5L)).build()) {
            JsonObject json = new JsonObject();
            if (otherText != null) {
                json.addProperty("chat_id", otherText);
                json.addProperty("text", sb.toString());
            } else {
                json.addProperty("content", sb.toString());
                json.add("allowed_mentions", JsonParser.parseString("{\"parse\":[]}"));
            }
            HttpRequest httpRequest = HttpRequest.newBuilder(otherUri)
                .timeout(Duration.ofSeconds(8L))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.toString()))
                .build();
            HttpResponse<String> httpResponse = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int count = httpResponse.statusCode();
            nextText = count >= 200 && count < 300 ? "Доставлено" : "HTTP " + count;
            if (otherText != null && (count == 200 || count == 429)) {
                JsonObject otherJson = JsonParser.parseString(httpResponse.body()).getAsJsonObject();
                if (!otherJson.get("ok").getAsBoolean()) {
                    nextText = "Ошибка Telegram";
                }
                if (count == 429) {
                    JsonObject nextJson = otherJson.getAsJsonObject("parameters");
                    time = nextJson != null && nextJson.has("retry_after") ? Math.clamp(nextJson.get("retry_after").getAsLong(), 1L, 300L) * 1000L : 5000L;
                }
            } else if (count == 429) {
                time = Math.clamp(httpResponse.headers().firstValueAsLong("Retry-After").orElse(5L), 1L, 300L) * 1000L;
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            nextText = "Прервано";
        } catch (IOException | RuntimeException err) {
            nextText = "Ошибка сети";
        }
        synchronized (this) {
            if (this.uri == otherUri) {
                this.label = nextText;
                this.enabled = false;
                if (!this.queue.isEmpty()) {
                    this.applyTime(time);
                }
            }
        }
    }

    public synchronized void clear() {
        this.text = null;
        this.uri = null;
        this.queue.clear();
        this.enabled = false;
        this.label = "Выкл";
    }

    public synchronized boolean isValid() {
        return this.uri != null;
    }
}
