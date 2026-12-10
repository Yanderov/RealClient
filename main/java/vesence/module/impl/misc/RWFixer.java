package vesence.module.impl.misc;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.packet.c2s.common.ResourcePackStatusC2SPacket;
import net.minecraft.util.Downloader;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.ButtonSetting;
import vesence.module.impl.misc.rwfix.ItemModelFixer;
import vesence.utils.chat.ClientChat;
import vesence.utils.config.VesencePaths;

/**
 * Fixes the ReallyWorld (and PlayRW) server resource pack on the fly: downloads are
 * intercepted in the DownloadQueuer, the pack zip is rewritten (item-model fixes,
 * texture path fixes, generated items/ models and the atlases file) and swapped in
 * before activation. Ported from Dimasik's RWFixer, adapted to this client's loader.
 */
@IModule(name = "RwFix", description = "Fixes the ReallyWorld resource pack", category = Category.MISC, bind = -1)
public final class RWFixer extends Module {
    private static final byte[] ZIP_MAGIC = {80, 75, 3, 4};
    private static final Pattern TEXTURES_OBJECT = Pattern.compile("\"textures\"\\s*:\\s*\\{([^}]*)}");
    private static final Pattern TEXTURE_ENTRY = Pattern.compile("\"([^\"]+)\"\\s*:\\s*\"([^\"]+)\"");
    private static final String ITEMS_ATLAS = """
            {
              "sources": [
                {
                  "type": "minecraft:directory",
                  "prefix": "item/",
                  "source": "item"
                },
                {
                  "type": "minecraft:directory",
                  "prefix": "archangel_set_texture/",
                  "source": "archangel_set_texture"
                },
                {
                  "type": "minecraft:directory",
                  "prefix": "gui/",
                  "source": "gui"
                },
                {
                  "type": "minecraft:directory",
                  "prefix": "custom/",
                  "source": "custom"
                },
                {
                  "type": "minecraft:paletted_permutations",
                  "palette_key": "minecraft:trims/color_palettes/trim_palette",
                  "permutations": {
                    "amethyst": "minecraft:trims/color_palettes/amethyst",
                    "copper": "minecraft:trims/color_palettes/copper",
                    "copper_darker": "minecraft:trims/color_palettes/copper_darker",
                    "diamond": "minecraft:trims/color_palettes/diamond",
                    "diamond_darker": "minecraft:trims/color_palettes/diamond_darker",
                    "emerald": "minecraft:trims/color_palettes/emerald",
                    "gold": "minecraft:trims/color_palettes/gold",
                    "gold_darker": "minecraft:trims/color_palettes/gold_darker",
                    "iron": "minecraft:trims/color_palettes/iron",
                    "iron_darker": "minecraft:trims/color_palettes/iron_darker",
                    "lapis": "minecraft:trims/color_palettes/lapis",
                    "netherite": "minecraft:trims/color_palettes/netherite",
                    "netherite_darker": "minecraft:trims/color_palettes/netherite_darker",
                    "quartz": "minecraft:trims/color_palettes/quartz",
                    "redstone": "minecraft:trims/color_palettes/redstone",
                    "resin": "minecraft:trims/color_palettes/resin"
                  },
                  "textures": [
                    "minecraft:trims/items/helmet_trim",
                    "minecraft:trims/items/chestplate_trim",
                    "minecraft:trims/items/leggings_trim",
                    "minecraft:trims/items/boots_trim"
                  ]
                }
              ]
            }
            """;

    private static RWFixer instance;

    private final BooleanSetting spoofStatus = new BooleanSetting("Spoof status", true);
    private final BooleanSetting notifications = new BooleanSetting("Notifications", true);
    private final ButtonSetting openFolder = new ButtonSetting("Open folder", this::openFolder);
    private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "RwFix");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<UUID, RewrittenUrl> map = new java.util.concurrent.ConcurrentHashMap<>();
    private volatile ClientConnection connection;

    public RWFixer() {
        instance = this;
        addSettings(new Setting[]{spoofStatus, notifications, openFolder});
    }

    public static RWFixer getInstance() {
        return instance;
    }

    @Override
    public void onDisable() {
        reset();
        super.onDisable();
    }

    public ClientConnection getConnection() {
        return connection;
    }

    public void reset() {
        this.connection = null;
        this.map.clear();
    }

    public boolean isSpoofed(ClientConnection conn, UUID id) {
        if (this.connection != conn) return false;
        RewrittenUrl rewritten = this.map.get(id);
        return rewritten != null && rewritten.spoofed();
    }

    /** Called from the network handler when a server pack is pushed. */
    public void handleUrl(ClientConnection conn, String serverIp, UUID id, String url) {
        if (!isValidUrl(serverIp)) return;
        if (this.connection != conn) {
            reset();
            this.connection = conn;
        }
        boolean spoofed = spoofStatus.get();
        this.map.put(id, new RewrittenUrl(url, spoofed));
        if (spoofed) {
            conn.send(new ResourcePackStatusC2SPacket(id, ResourcePackStatusC2SPacket.Status.ACCEPTED));
            conn.send(new ResourcePackStatusC2SPacket(id, ResourcePackStatusC2SPacket.Status.SUCCESSFULLY_LOADED));
        }
    }

    /** Called when a download batch finishes: swaps in fixed files before activation. */
    public void handleBatch(Map<UUID, Downloader.DownloadEntry> entries, ClientConnection conn,
                            Downloader.DownloadResult result, Consumer<Downloader.DownloadResult> callback) {
        if (conn == null || this.connection != conn) {
            callback.accept(result);
            return;
        }
        Map<UUID, Path> toFix = new HashMap<>();
        for (UUID id : result.downloaded().keySet()) {
            Downloader.DownloadEntry entry = entries.get(id);
            RewrittenUrl rewritten = this.map.get(id);
            if (entry != null && rewritten != null && rewritten.url().equals(entry.url().toExternalForm())) {
                toFix.put(id, result.downloaded().get(id));
            }
        }
        if (toFix.isEmpty()) {
            callback.accept(result);
            return;
        }
        this.executor.execute(() -> {
            Map<UUID, Path> downloaded = new HashMap<>(result.downloaded());
            Set<UUID> failed = new HashSet<>(result.failed());
            for (Map.Entry<UUID, Path> fix : toFix.entrySet()) {
                if (this.connection != conn) break;
                try {
                    downloaded.put(fix.getKey(), fixFile(fix.getValue()));
                } catch (Exception error) {
                    downloaded.remove(fix.getKey());
                    failed.add(fix.getKey());
                    System.err.println("[RwFix] Failed to prepare ReallyWorld resource pack " + fix.getKey() + ": " + error);
                    notify(error.getMessage() != null ? error.getMessage() : error.getClass().getSimpleName());
                }
            }
            Downloader.DownloadResult fixed = new Downloader.DownloadResult(downloaded, failed);
            MinecraftClient.getInstance().execute(() -> callback.accept(this.connection == conn ? fixed : result));
        });
    }

    private Path fixFile(Path source) throws Exception {
        byte[] bytes = Files.readAllBytes(source);
        Path dir = fixedDir();
        Files.createDirectories(dir);
        Path target = dir.resolve(ItemModelFixer.identity(sha1Hex(bytes)));
        if (Files.isRegularFile(target) && isPatchedPack(target)) {
            return target;
        }
        notify("Preparing RwFixed for the ReallyWorld resource pack...");
        writeAtomically(target, rewriteZip(stripHeader(bytes)));
        return target;
    }

    private static Path fixedDir() {
        return new File(VesencePaths.dataDirectory(), "rwfixed").toPath();
    }

    private boolean isPatchedPack(Path file) {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            ZipEntry entry = zip.getEntry("pack.mcmeta");
            if (entry == null) return false;
            try (InputStream in = zip.getInputStream(entry)) {
                return ItemModelFixer.needsFix(in.readAllBytes());
            }
        } catch (Exception ignored) {
            return false;
        }
    }

    private byte[] rewriteZip(byte[] bytes) throws Exception {
        Path raw = Files.createTempFile("rp-raw-", ".zip");
        Path out = Files.createTempFile("rp-out-", ".zip");
        try {
            Files.write(raw, bytes);
            Set<String> textureSet = collectEntries(raw.toFile());
            Set<String> entryNames = new HashSet<>();
            List<String> modelWithoutItem = new ArrayList<>();
            try (ZipFile zip = new ZipFile(raw.toFile())) {
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    entryNames.add(normalizeEntryName(entries.nextElement()));
                }
                for (String name : entryNames) {
                    if (stripAssetsPrefix(name).startsWith("assets/")
                            && name.contains("/models/item/") && name.endsWith(".json")) {
                        String itemsName = name.replace("/models/", "/items/");
                        if (!entryNames.contains(itemsName)) modelWithoutItem.add(name);
                    }
                }
            }
            try (ZipFile zip = new ZipFile(raw.toFile());
                 ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(out))) {
                byte[] buffer = new byte[8192];
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    String name = normalizeEntryName(entry);
                    ZipEntry copy = new ZipEntry(name);
                    if (entry.getTime() >= 0L) copy.setTime(entry.getTime());
                    zos.putNextEntry(copy);
                    if (!name.endsWith("/")) {
                        byte[] data;
                        try (InputStream in = zip.getInputStream(entry);
                             ByteArrayOutputStream collected = new ByteArrayOutputStream()) {
                            int read;
                            while ((read = in.read(buffer)) >= 0) collected.write(buffer, 0, read);
                            data = collected.toByteArray();
                        }
                        if (name.equals("pack.mcmeta")) {
                            data = ItemModelFixer.fixModel(data);
                        } else if (ItemModelFixer.isItemModel(name)) {
                            data = ItemModelFixer.fixModel2(data);
                        } else if (stripAssetsPrefix(name).startsWith("assets/")
                                && name.contains("/models/") && name.endsWith(".json")) {
                            data = fixPack(name, data, textureSet);
                        }
                        zos.write(data);
                    }
                    zos.closeEntry();
                }
                if (!entryNames.contains("pack.mcmeta")) {
                    zos.putNextEntry(new ZipEntry("pack.mcmeta"));
                    zos.write(ItemModelFixer.buildPack());
                    zos.closeEntry();
                }
                for (String modelName : modelWithoutItem) {
                    String itemsName = modelName.replace("/models/", "/items/");
                    String remapped = remapPath(modelName);
                    if (remapped != null) {
                        zos.putNextEntry(new ZipEntry(itemsName));
                        zos.write(remapped.getBytes(StandardCharsets.UTF_8));
                        zos.closeEntry();
                    }
                }
                if (!entryNames.contains("assets/minecraft/atlases/items.json")) {
                    zos.putNextEntry(new ZipEntry("assets/minecraft/atlases/items.json"));
                    zos.write(ITEMS_ATLAS.getBytes(StandardCharsets.UTF_8));
                    zos.closeEntry();
                }
            }
            return Files.readAllBytes(out);
        } finally {
            Files.deleteIfExists(raw);
            Files.deleteIfExists(out);
        }
    }

    private byte[] fixPack(String entryName, byte[] bytes, Set<String> textureSet) {
        String[] parts = stripAssetsPrefix(entryName).split("/");
        if (parts.length < 3) return bytes;
        String namespace = parts[1];
        if ("minecraft".equals(namespace)) return bytes;
        String text = new String(bytes, StandardCharsets.UTF_8);
        Matcher textures = TEXTURES_OBJECT.matcher(text);
        StringBuilder out = new StringBuilder();
        int last = 0;
        boolean changed = false;
        while (textures.find()) {
            String body = textures.group(1);
            String rewritten = rewritePaths(body, namespace, textureSet);
            if (!rewritten.equals(body)) changed = true;
            out.append(text, last, textures.start());
            out.append("\"textures\":{").append(rewritten).append('}');
            last = textures.end();
        }
        if (!changed) return bytes;
        out.append(text.substring(last));
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    private String rewritePaths(String body, String namespace, Set<String> textureSet) {
        Matcher entries = TEXTURE_ENTRY.matcher(body);
        StringBuilder out = new StringBuilder();
        int last = 0;
        while (entries.find()) {
            out.append(body, last, entries.start());
            out.append('"').append(entries.group(1)).append("\":\"")
                    .append(fixId(entries.group(2), namespace, textureSet)).append('"');
            last = entries.end();
        }
        out.append(body.substring(last));
        return out.toString();
    }

    private String fixId(String id, String namespace, Set<String> textureSet) {
        if (id.isEmpty() || id.charAt(0) == '#' || id.indexOf(':') >= 0) return id;
        if (textureSet.contains(namespace + id) || textureSet.contains(id)) return id;
        return namespace + ":" + id;
    }

    private Set<String> collectEntries(File file) throws Exception {
        Set<String> textures = new HashSet<>();
        try (ZipFile zip = new ZipFile(file)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                String name = stripAssetsPrefix(normalizeEntryName(entries.nextElement()));
                if (name.startsWith("assets/") && name.contains("/textures/") && name.endsWith(".png")) {
                    String rest = name.substring("assets/".length());
                    int slash = rest.indexOf('/');
                    if (slash >= 0) {
                        String namespace = rest.substring(0, slash);
                        String path = rest.substring(slash + 1);
                        if (path.startsWith("textures/")) {
                            textures.add(namespace + path.substring("textures/".length(), path.length() - 4));
                        }
                    }
                }
            }
        }
        return textures;
    }

    private String remapPath(String entryName) {
        String stripped = stripAssetsPrefix(entryName);
        if (!stripped.startsWith("assets/") || !stripped.endsWith(".json")) return null;
        String rest = stripped.substring("assets/".length(), stripped.length() - 5);
        int slash = rest.indexOf('/');
        if (slash < 0) return null;
        String namespace = rest.substring(0, slash);
        String path = rest.substring(slash + 1);
        return path.startsWith("models/") ? namespace + path.substring("models/".length()) : null;
    }

    private byte[] stripHeader(byte[] bytes) {
        int index = indexOf(bytes, ZIP_MAGIC);
        if (index <= 0) return bytes;
        byte[] stripped = new byte[bytes.length - index];
        System.arraycopy(bytes, index, stripped, 0, stripped.length);
        return stripped;
    }

    private int indexOf(byte[] haystack, byte[] needle) {
        outer:
        for (int i = 0; i <= haystack.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) continue outer;
            }
            return i;
        }
        return -1;
    }

    private String sha1Hex(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(bytes));
    }

    private void writeAtomically(Path target, byte[] bytes) throws Exception {
        Path temp = Files.createTempFile(target.getParent(), "rwfixed-", ".writing");
        try {
            Files.write(temp, bytes);
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private void notify(String message) {
        if (!notifications.get()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.execute(() -> {
            if (mc.player != null && mc.getCurrentServerEntry() != null
                    && isValidUrl(mc.getCurrentServerEntry().address)) {
                ClientChat.info("RwFix", message);
            }
        });
    }

    private void openFolder() {
        try {
            Path dir = fixedDir();
            Files.createDirectories(dir);
            new ProcessBuilder("explorer.exe", dir.toFile().getAbsolutePath()).start();
        } catch (Exception error) {
            ClientChat.info("RwFix", (error.getMessage() != null ? error.getMessage() : String.valueOf(error)) + " " + fixedDir());
        }
    }

    public static boolean isValidUrl(String serverAddress) {
        if (serverAddress == null || serverAddress.isBlank()) return false;
        String candidate = serverAddress.strip();
        // Strip an optional port ("mc.example.me:25565") before host checks.
        int colon = candidate.lastIndexOf(':');
        if (colon > 0 && candidate.substring(colon + 1).chars().allMatch(Character::isDigit)) {
            candidate = candidate.substring(0, colon);
        }
        try {
            URI uri = URI.create(candidate);
            if (uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                    || uri.getRawPath() != null && !uri.getRawPath().isEmpty() && uri.getHost() == null) {
                // bare host names parse as opaque URIs; fall through to host checks below
            }
            String host = uri.getHost();
            if (host == null) host = candidate;
            host = host.toLowerCase(Locale.ROOT);
            if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
            return host.equals("reallyworld.me") || host.endsWith(".reallyworld.me")
                    || host.equals("reallyworld.ru") || host.endsWith(".reallyworld.ru")
                    || host.equals("playrw.ru") || host.endsWith(".playrw.ru")
                    || host.equals("playrw.me") || host.endsWith(".playrw.me");
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private static String stripAssetsPrefix(String name) {
        int index = name.indexOf("assets/");
        return index > 0 && name.charAt(index - 1) == '/' ? name.substring(index) : name;
    }

    private static String normalizeEntryName(ZipEntry entry) {
        String name = entry.getName().replace('\\', '/');
        while (entry.getSize() > 0 && name.endsWith("/")) {
            name = name.substring(0, name.length() - 1);
        }
        return name;
    }

    private record RewrittenUrl(String url, boolean spoofed) {
    }
}
