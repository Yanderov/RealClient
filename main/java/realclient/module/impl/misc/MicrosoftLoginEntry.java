package realclient.module.impl.misc;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Verbatim Yarn port of Dimasik CustomTitleImagesMicrosoftStateAuthMethodEntry (cookie/refresh-token -> MS access token). */
final class MicrosoftLoginEntry {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15L)).followRedirects(HttpClient.Redirect.NEVER).build();

    private static String createText(String text, String otherText) {
        if (text != null) {
            for (String nextText : text.split("&")) {
                String[] texts = nextText.split("=", 2);
                if (texts.length == 2 && URLDecoder.decode(texts[0], StandardCharsets.UTF_8).equals(otherText)) {
                    return URLDecoder.decode(texts[1], StandardCharsets.UTF_8);
                }
            }
        }
        throw new IllegalStateException();
    }

    private static String buildText(String text) throws Exception {
        if (text.isBlank()) {
            throw new IllegalArgumentException();
        } else {
            return sendText("grant_type=refresh_token&refresh_token=" + findText(text) + "&redirect_uri=" + findText("https://login.live.com/oauth20_desktop.srf"));
        }
    }

    private static String resolveText(JsonElement json) {
        if (json.isJsonObject()) {
            JsonObject otherJson = json.getAsJsonObject();
            if (otherJson.has("refresh_token") && otherJson.get("refresh_token").isJsonPrimitive()) {
                return otherJson.get("refresh_token").getAsString();
            }
            for (java.util.Map.Entry<String, JsonElement> entry : otherJson.entrySet()) {
                String text = resolveText(entry.getValue());
                if (!text.isBlank()) {
                    return text;
                }
            }
        } else if (json.isJsonArray()) {
            for (JsonElement nextJson : json.getAsJsonArray()) {
                String otherText = resolveText(nextJson);
                if (!otherText.isBlank()) {
                    return otherText;
                }
            }
        }
        return "";
    }

    static String parseText(String text) throws Exception {
        if (text.length() > 2000000) {
            throw new IllegalArgumentException();
        }
        String otherText = text.trim();
        ArrayList<Entry> list = new ArrayList<>();
        if (!otherText.startsWith("{") && !otherText.startsWith("[")) {
            if (!otherText.contains("\t")) {
                return buildText(otherText);
            }
            for (String nextText : otherText.split("\\R")) {
                if (nextText.startsWith("#HttpOnly_")) {
                    nextText = nextText.substring(10);
                } else if (nextText.startsWith("#")) {
                    continue;
                }
                String[] texts = nextText.split("\t", -1);
                if (texts.length >= 7) {
                    list.add(new Entry(texts[0], texts[2], texts[5], texts[6], Long.parseLong(texts[4])));
                }
            }
        } else {
            JsonElement json = JsonParser.parseString(otherText);
            String prevText = resolveText(json);
            if (!prevText.isBlank()) {
                return buildText(prevText);
            }
            applyJson(json, list);
        }
        if (list.isEmpty()) {
            throw new IllegalArgumentException();
        }
        URI uri = URI.create(
            "https://login.live.com/oauth20_authorize.srf?client_id=00000000402b5328&response_type=code&scope="
                + findText("service::user.auth.xboxlive.com::MBI_SSL")
                + "&redirect_uri="
                + findText("https://login.live.com/oauth20_desktop.srf")
                + "&prompt=none"
        );
        for (int i = 0; i < 12; i++) {
            if (!isUriValid(uri)) {
                throw new IllegalStateException();
            }
            StringBuilder sb = new StringBuilder();
            for (Entry entry : list) {
                String curText = entry.domain().toLowerCase(Locale.ROOT).replaceFirst("^\\.", "");
                String tmpText = uri.getHost().toLowerCase(Locale.ROOT);
                if ((
                        curText.equals("live.com")
                            || curText.endsWith(".live.com")
                            || curText.equals("microsoft.com")
                            || curText.endsWith(".microsoft.com")
                            || curText.equals("login.microsoftonline.com")
                    )
                    && (tmpText.equals(curText) || tmpText.endsWith("." + curText))
                    && uri.getPath().startsWith(entry.path())
                    && (entry.expiry() <= 0L || entry.expiry() > System.currentTimeMillis() / 1000L)
                    && !entry.name().contains(";")
                    && !entry.value().contains(";")
                    && !entry.name().contains("\r")
                    && !entry.value().contains("\r")
                    && !entry.name().contains("\n")
                    && !entry.value().contains("\n")) {
                    if (!sb.isEmpty()) {
                        sb.append("; ");
                    }
                    sb.append(entry.name()).append('=').append(entry.value());
                }
            }
            HttpRequest.Builder builder = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(20L)).GET();
            if (!sb.isEmpty()) {
                builder.header("Cookie", sb.toString());
            }
            HttpResponse<String> httpResponse = HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (httpResponse.statusCode() < 300 || httpResponse.statusCode() >= 400) {
                throw new IllegalStateException();
            }
            URI otherUri = uri.resolve(httpResponse.headers().firstValue("Location").orElseThrow());
            if ((otherUri.getScheme() + "://" + otherUri.getAuthority() + otherUri.getPath()).equals("https://login.live.com/oauth20_desktop.srf")) {
                String altText = createText(otherUri.getRawQuery(), "code");
                return sendText("grant_type=authorization_code&code=" + findText(altText) + "&redirect_uri=" + findText("https://login.live.com/oauth20_desktop.srf"));
            }
            uri = otherUri;
        }
        throw new IllegalStateException();
    }

    private static String findText(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }

    private static boolean isUriValid(URI uri) {
        if ("https".equalsIgnoreCase(uri.getScheme())
            && uri.getHost() != null
            && uri.getUserInfo() == null
            && (uri.getPort() == -1 || uri.getPort() == 443)) {
            String text = uri.getHost().toLowerCase(Locale.ROOT);
            return text.equals("live.com")
                || text.endsWith(".live.com")
                || text.equals("microsoft.com")
                || text.endsWith(".microsoft.com")
                || text.equals("login.microsoftonline.com");
        } else {
            return false;
        }
    }

    private static void applyJson(JsonElement json, List<Entry> entryList) {
        if (json.isJsonArray()) {
            for (JsonElement otherJson : json.getAsJsonArray()) {
                applyJson(otherJson, entryList);
            }
        } else if (json.isJsonObject()) {
            JsonObject nextJson = json.getAsJsonObject();
            if (nextJson.has("domain") && nextJson.has("name") && nextJson.has("value")) {
                entryList.add(
                    new Entry(
                        nextJson.get("domain").getAsString(),
                        nextJson.has("path") ? nextJson.get("path").getAsString() : "/",
                        nextJson.get("name").getAsString(),
                        nextJson.get("value").getAsString(),
                        nextJson.has("expirationDate") ? nextJson.get("expirationDate").getAsLong() : 0L
                    )
                );
            } else {
                for (java.util.Map.Entry<String, JsonElement> entry : nextJson.entrySet()) {
                    applyJson(entry.getValue(), entryList);
                }
            }
        }
    }

    private static String sendText(String text) throws Exception {
        HttpRequest httpRequest = HttpRequest.newBuilder(URI.create("https://login.live.com/oauth20_token.srf"))
            .timeout(Duration.ofSeconds(20L))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString("client_id=00000000402b5328&scope=" + findText("service::user.auth.xboxlive.com::MBI_SSL") + "&" + text))
            .build();
        HttpResponse<String> httpResponse = HTTP.send(httpRequest, HttpResponse.BodyHandlers.ofString());
        if (httpResponse.statusCode() != 200) {
            throw new IllegalStateException();
        } else {
            return JsonParser.parseString(httpResponse.body()).getAsJsonObject().get("access_token").getAsString();
        }
    }

    private record Entry(String domain, String path, String name, String value, long expiry) {
    }
}
