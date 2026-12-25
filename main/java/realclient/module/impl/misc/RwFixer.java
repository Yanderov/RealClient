package realclient.module.impl.misc;

import java.awt.Desktop;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.IDN;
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
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.packet.c2s.common.ResourcePackStatusC2SPacket;
import net.minecraft.util.Downloader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ButtonSetting;
import realclient.utils.chat.ClientChat;
import realclient.utils.config.RealClientPaths;

@IModule(name = "RWFixer", description = "Automatically fixes the resource pack on ReallyWorld and PlayRW", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public class RwFixer extends Module {
    private static final File DIMASIK_RESOURCEPACKS = new File(RealClientPaths.dataDirectory(), "resourcepacks");
    private static final Logger LOGGER = LoggerFactory.getLogger("Dimasik/RWFixer");
    private static volatile RwFixer instance;
    private static final byte[] BYTES = new byte[]{80, 75, 3, 4};
    private static final Pattern TEXTURES_SS = Pattern.compile("\"textures\"\\s*:\\s*\\{([^}]*)}", 32);
    private static final Pattern S_S = Pattern.compile("\"([^\"]+)\"\\s*:\\s*\"([^\"]+)\"");
    private final BooleanSetting spufStatusa = new BooleanSetting("Status Spoof", true);
    private final BooleanSetting notifications = new BooleanSetting("Notifications", true);
    private final ButtonSetting actionSetting = new ButtonSetting("Open Folder", this::refresh);
    private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "RWFixer");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<UUID, RwFixer.UrlEntry> map = new HashMap<>();
    private volatile ClientConnection connection;

    public RwFixer() {
        super();
        this.addSettings(new Setting[]{this.spufStatusa, this.notifications, this.actionSetting});
        instance = this;
    }

    public boolean isConnectionValid(ClientConnection otherConnection, UUID uuid) {
        if (this.connection != otherConnection) {
            return false;
        }

        RwFixer.UrlEntry urlEntry = this.map.get(uuid);
        return urlEntry != null && urlEntry.spoofed();
    }

    private Path resolvePath(Path path) throws Exception {
        byte[] bytes = Files.readAllBytes(path);
        Path otherPath = DIMASIK_RESOURCEPACKS.toPath().resolve("RwFixed");
        Files.createDirectories(otherPath);
        Path nextPath = otherPath.resolve(RwFixerPackState.resolveText(this.formatText(bytes)));
        if (Files.isRegularFile(nextPath) && this.isPathValid(nextPath)) {
            return nextPath;
        }

        this.handleText("Подготавливаю RwFixed для ресурспака ReallyWorld...");
        this.createPath(nextPath, writeBytes(computeBytes(bytes)));

        return nextPath;
    }

    private void handleText(String text) {
        if (this.notifications.get()) {
            mc.execute(() -> {
                if (mc.player != null && mc.getCurrentServerEntry() != null && isTextValid(mc.getCurrentServerEntry().address)) {
                    ClientChat.info("RWFixer", text);
                }
            });
        }
    }

    private boolean isPathValid(Path path) {
        try (ZipFile zipFile = new ZipFile(path.toFile())) {
            ZipEntry zipEntry = zipFile.getEntry("pack.mcmeta");
            if (zipEntry == null) {
                return false;
            }

            try (InputStream stream = zipFile.getInputStream(zipEntry)) {
                return RwFixerPackState.isBytesValid(stream.readAllBytes());
            }
        } catch (Exception ex) {
            return false;
        }
    }

    public void handleMap(Map<UUID, Downloader.DownloadEntry> otherMap, ClientConnection otherConnection, Downloader.DownloadResult batchResult, Consumer<Downloader.DownloadResult> otherConsumer, Executor otherExecutor) {
        if (otherConnection != null && this.connection == otherConnection) {
            HashMap<UUID, Path> nextMap = new HashMap<>();

            for (Entry<UUID, Path> entry : batchResult.downloaded().entrySet()) {
                Downloader.DownloadEntry downloadRequest = otherMap.get(entry.getKey());
                RwFixer.UrlEntry urlEntry = this.map.get(entry.getKey());
                if (downloadRequest != null && urlEntry != null && urlEntry.url().equals(downloadRequest.url().toExternalForm())) {
                    nextMap.put(entry.getKey(), entry.getValue());
                }
            }

            if (nextMap.isEmpty()) {
                otherConsumer.accept(batchResult);
            } else {
                this.executor.execute(() -> {
                    HashMap<UUID, Path> prevMap = new HashMap<>(batchResult.downloaded());
                    HashSet<UUID> set = new HashSet<>(batchResult.failed());

                    for (Entry<UUID, Path> otherEntry : nextMap.entrySet()) {
                        if (this.connection != otherConnection) {
                            break;
                        }

                        try {
                            prevMap.put(otherEntry.getKey(), this.resolvePath(otherEntry.getValue()));
                        } catch (Exception ex) {
                            prevMap.remove(otherEntry.getKey());
                            set.add(otherEntry.getKey());
                            LOGGER.error("Failed to prepare ReallyWorld resource pack {}", otherEntry.getKey(), ex);
                            String text = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
                            this.handleText("Не удалось подготовить RwFixed: " + text);
                        }
                    }

                    Downloader.DownloadResult otherBatchResult = new Downloader.DownloadResult(prevMap, set);
                    otherExecutor.execute(() -> otherConsumer.accept(this.connection == otherConnection ? otherBatchResult : batchResult));
                });
            }
        } else {
            otherConsumer.accept(batchResult);
        }
    }

    static byte[] writeBytes(byte[] bytes) throws Exception {
        Path path = Files.createTempFile("rp-raw-", ".zip");
        Path otherPath = Files.createTempFile("rp-out-", ".zip");

        try {
            Files.write(path, bytes);
            Set<String> set = resolveEntries(path.toFile());
            HashSet<String> otherSet = new HashSet<>();
            ArrayList<String> list = new ArrayList<>();

            try (ZipFile zipFile = new ZipFile(path.toFile())) {
                Enumeration<? extends ZipEntry> enumeration = zipFile.entries();

                while (enumeration.hasMoreElements()) {
                    String text = resolveText(enumeration.nextElement());
                    otherSet.add(text);
                }

                for (String otherText : otherSet) {
                    if (loadText(otherText).startsWith("assets/") && otherText.contains("/models/item/") && otherText.endsWith(".json")) {
                        String nextText = otherText.replace("/models/", "/items/");
                        String prevText = otherText.replace("/models/item/", "/items/");
                        boolean flag = loadText(otherText).startsWith("assets/reallyworld/models/item/");
                        if (!otherSet.contains(nextText) || flag && !otherSet.contains(prevText)) {
                            list.add(otherText);
                        }
                    }
                }
            }

            try (
                ZipFile otherZipFile = new ZipFile(path.toFile());
                ZipOutputStream zipOutputStream = new ZipOutputStream(Files.newOutputStream(otherPath));
            ) {
                zipOutputStream.setLevel(-1);
                byte[] otherBytes = new byte[8192];

                for (Enumeration<? extends ZipEntry> otherEnumeration = otherZipFile.entries(); otherEnumeration.hasMoreElements(); zipOutputStream.closeEntry()) {
                    ZipEntry zipEntry = otherEnumeration.nextElement();
                    String curText = resolveText(zipEntry);
                    ZipEntry otherZipEntry = new ZipEntry(curText);
                    if (zipEntry.getTime() >= 0L) {
                        otherZipEntry.setTime(zipEntry.getTime());
                    }

                    zipOutputStream.putNextEntry(otherZipEntry);
                    if (!curText.endsWith("/")) {
                        byte[] nextBytes;
                        try (
                            InputStream stream = otherZipFile.getInputStream(zipEntry);
                            ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
                        ) {
                            int count;
                            while ((count = stream.read(otherBytes)) >= 0) {
                                byteArrayOutputStream.write(otherBytes, 0, count);
                            }

                            nextBytes = byteArrayOutputStream.toByteArray();
                        }

                        if (curText.equals("pack.mcmeta")) {
                            nextBytes = RwFixerPackState.parseBytes(nextBytes);
                        } else if (RwFixerPackState.isTextValid(curText)) {
                            nextBytes = RwFixerPackState.parse(nextBytes);
                        } else if (loadText(curText).startsWith("assets/") && curText.contains("/models/") && curText.endsWith(".json")) {
                            nextBytes = findBytes(curText, nextBytes, set);
                        }

                        zipOutputStream.write(nextBytes);
                    }
                }

                if (!otherSet.contains("pack.mcmeta")) {
                    zipOutputStream.putNextEntry(new ZipEntry("pack.mcmeta"));
                    zipOutputStream.write(RwFixerPackState.parseBytes());
                    zipOutputStream.closeEntry();
                }

                for (String tmpText : list) {
                    String altText = tmpText.replace("/models/", "/items/");
                    String subText = buildText(tmpText);
                    if (subText != null) {
                        byte[] prevBytes = ("{\"model\":{\"type\":\"minecraft:model\",\"model\":\"" + subText + "\"}}").getBytes(StandardCharsets.UTF_8);
                        writeZipOutputStream(zipOutputStream, otherSet, altText, prevBytes);
                        if (loadText(tmpText).startsWith("assets/reallyworld/models/item/")) {
                            writeZipOutputStream(zipOutputStream, otherSet, tmpText.replace("/models/item/", "/items/"), prevBytes);
                        }
                    }
                }

                if (!otherSet.contains("assets/minecraft/atlases/items.json")) {
                    zipOutputStream.putNextEntry(new ZipEntry("assets/minecraft/atlases/items.json"));
                    zipOutputStream.write(
                        "{\n  \"sources\": [\n    {\n      \"type\": \"minecraft:directory\",\n      \"prefix\": \"item/\",\n      \"source\": \"item\"\n    },\n    {\n      \"type\": \"minecraft:directory\",\n      \"prefix\": \"archangel_set_texture/\",\n      \"source\": \"archangel_set_texture\"\n    },\n    {\n      \"type\": \"minecraft:directory\",\n      \"prefix\": \"gui/\",\n      \"source\": \"gui\"\n    },\n    {\n      \"type\": \"minecraft:directory\",\n      \"prefix\": \"custom/\",\n      \"source\": \"custom\"\n    },\n    {\n      \"type\": \"minecraft:paletted_permutations\",\n      \"palette_key\": \"minecraft:trims/color_palettes/trim_palette\",\n      \"permutations\": {\n        \"amethyst\": \"minecraft:trims/color_palettes/amethyst\",\n        \"copper\": \"minecraft:trims/color_palettes/copper\",\n        \"copper_darker\": \"minecraft:trims/color_palettes/copper_darker\",\n        \"diamond\": \"minecraft:trims/color_palettes/diamond\",\n        \"diamond_darker\": \"minecraft:trims/color_palettes/diamond_darker\",\n        \"emerald\": \"minecraft:trims/color_palettes/emerald\",\n        \"gold\": \"minecraft:trims/color_palettes/gold\",\n        \"gold_darker\": \"minecraft:trims/color_palettes/gold_darker\",\n        \"iron\": \"minecraft:trims/color_palettes/iron\",\n        \"iron_darker\": \"minecraft:trims/color_palettes/iron_darker\",\n        \"lapis\": \"minecraft:trims/color_palettes/lapis\",\n        \"netherite\": \"minecraft:trims/color_palettes/netherite\",\n        \"netherite_darker\": \"minecraft:trims/color_palettes/netherite_darker\",\n        \"quartz\": \"minecraft:trims/color_palettes/quartz\",\n        \"redstone\": \"minecraft:trims/color_palettes/redstone\",\n        \"resin\": \"minecraft:trims/color_palettes/resin\"\n      },\n      \"textures\": [\n        \"minecraft:trims/items/helmet_trim\",\n        \"minecraft:trims/items/chestplate_trim\",\n        \"minecraft:trims/items/leggings_trim\",\n        \"minecraft:trims/items/boots_trim\"\n      ]\n    }\n  ]\n}\n"
                            .getBytes(StandardCharsets.UTF_8)
                    );
                    zipOutputStream.closeEntry();
                }
            }

            return Files.readAllBytes(otherPath);
        } finally {
            Files.deleteIfExists(path);
            Files.deleteIfExists(otherPath);
        }
    }

    public static boolean isTextValid(String text) {
        if (text != null && !text.isBlank()) {
            try {
                String otherText = text.strip();
                int count = otherText.lastIndexOf(58);
                String nextText = count < 0 ? otherText : otherText.substring(0, count);
                String prevText = count < 0 ? "" : otherText.substring(count);
                URI uri = URI.create("minecraft://" + IDN.toASCII(nextText, 2) + prevText);
                if (uri.getUserInfo() == null
                    && uri.getQuery() == null
                    && uri.getFragment() == null
                    && uri.getRawPath().isEmpty()
                    && uri.getPort() <= 65535) {
                    String curText = uri.getHost();
                    if (curText == null) {
                        return false;
                    }

                    curText = curText.toLowerCase(Locale.ROOT);
                    if (curText.endsWith(".")) {
                        curText = curText.substring(0, curText.length() - 1);
                    }

                    return curText.equals("reallyworld.me")
                        || curText.endsWith(".reallyworld.me")
                        || curText.equals("reallyworld.ru")
                        || curText.endsWith(".reallyworld.ru")
                        || curText.equals("playrw.ru")
                        || curText.endsWith(".playrw.ru")
                        || curText.equals("playrw.me")
                        || curText.endsWith(".playrw.me")
                        || curText.equals("leaderhvh.fun")
                        || curText.equals("54.38.154.196")
                        || curText.equals("reallyworld")
                        || curText.endsWith(".reallyworld");
                } else {
                    return false;
                }
            } catch (IllegalArgumentException ex) {
                return false;
            }
        } else {
            return false;
        }
    }

    private static void writeZipOutputStream(ZipOutputStream zipOutputStream, Set<String> textSet, String text, byte[] bytes) throws Exception {
        if (textSet.add(text)) {
            zipOutputStream.putNextEntry(new ZipEntry(text));
            zipOutputStream.write(bytes);
            zipOutputStream.closeEntry();
        }
    }

    private String formatText(byte[] bytes) throws Exception {
        byte[] otherBytes = MessageDigest.getInstance("SHA-1").digest(bytes);
        return HexFormat.of().formatHex(otherBytes);
    }

    private static byte[] computeBytes(byte[] bytes) {
        int count = calculate(bytes, BYTES);
        if (count <= 0) {
            return bytes;
        }

        byte[] otherBytes = new byte[bytes.length - count];
        System.arraycopy(bytes, count, otherBytes, 0, otherBytes.length);
        return otherBytes;
    }

    public void clear() {
        this.connection = null;
        this.map.clear();
    }

    private static int calculate(byte[] bytes, byte[] otherBytes) {
        label24:
        for (int i = 0; i <= bytes.length - otherBytes.length; i++) {
            for (int j = 0; j < otherBytes.length; j++) {
                if (bytes[i + j] != otherBytes[j]) {
                    continue label24;
                }
            }

            return i;
        }

        return -1;
    }

    private static Set<String> resolveEntries(File file) throws Exception {
        HashSet<String> set = new HashSet<>();

        try (ZipFile zipFile = new ZipFile(file)) {
            Enumeration<? extends ZipEntry> enumeration = zipFile.entries();

            while (enumeration.hasMoreElements()) {
                String text = loadText(resolveText(enumeration.nextElement()));
                if (text.startsWith("assets/") && text.contains("/textures/") && text.endsWith(".png")) {
                    String otherText = text.substring("assets/".length());
                    int count = otherText.indexOf(47);
                    if (count >= 0) {
                        String nextText = otherText.substring(0, count);
                        String prevText = otherText.substring(count + 1);
                        if (prevText.startsWith("textures/")) {
                            String curText = prevText.substring("textures/".length(), prevText.length() - 4);
                            set.add(nextText + ":" + curText);
                        }
                    }
                }
            }
        }

        return set;
    }

    private void createPath(Path path, byte[] bytes) throws Exception {
        Path otherPath = Files.createTempFile(path.getParent(), "rwfixed-", ".writing");

        try {
            Files.write(otherPath, bytes);

            try {
                Files.move(otherPath, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(otherPath, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(otherPath);
        }
    }

    public void sendConnection(ClientConnection otherConnection, String text, UUID uuid, String otherText) {
        if (isTextValid(text)) {
            if (this.connection != otherConnection) {
                this.clear();
                this.connection = otherConnection;
            }

            boolean flag = this.isReady();
            this.map.put(uuid, new RwFixer.UrlEntry(otherText, flag));
            this.handleText("Ресурспак получен. Загружаю и проверяю RwFixed...");
            if (flag) {
                otherConnection.send(new ResourcePackStatusC2SPacket(uuid, ResourcePackStatusC2SPacket.Status.ACCEPTED));
                otherConnection.send(new ResourcePackStatusC2SPacket(uuid, ResourcePackStatusC2SPacket.Status.DOWNLOADED));
                otherConnection.send(new ResourcePackStatusC2SPacket(uuid, ResourcePackStatusC2SPacket.Status.SUCCESSFULLY_LOADED));
            }
        }
    }

    public ClientConnection getConnection() {
        return this.connection;
    }

    @Override
    public void onDisable() {
        this.clear();
        super.onDisable();
    }

    private boolean isReady() {
        if (this.spufStatusa.get()) {
            return true;
        }

        for (realclient.module.api.Module module : realclient.RealClient.get.manager.module) {
            if (module instanceof RPSpoofer spoofer) {
                return spoofer.enable;
            }
        }
        return false;
    }

    public boolean isValid() {
        return this.enable && this.connection != null && mc.getNetworkHandler() != null && mc.getNetworkHandler().getConnection() == this.connection;
    }

    private static String resolveText(ZipEntry zipEntry) {
        String text = zipEntry.getName().replace('\\', '/');
        if (zipEntry.getSize() > 0L) {
            while (text.endsWith("/")) {
                text = text.substring(0, text.length() - 1);
            }
        }

        return text;
    }

    public static RwFixer getInstance() {
        return instance;
    }

    private static String buildText(String text) {
        text = loadText(text);
        if (text.startsWith("assets/") && text.endsWith(".json")) {
            String otherText = text.substring("assets/".length(), text.length() - 5);
            int count = otherText.indexOf(47);
            if (count < 0) {
                return null;
            }

            String nextText = otherText.substring(0, count);
            String prevText = otherText.substring(count + 1);
            return !prevText.startsWith("models/") ? null : nextText + ":" + prevText.substring("models/".length());
        } else {
            return null;
        }
    }

    private void refresh() {
        try {
            if (!DIMASIK_RESOURCEPACKS.exists()) {
                DIMASIK_RESOURCEPACKS.mkdirs();
            }

            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(DIMASIK_RESOURCEPACKS);
            } else {
                new ProcessBuilder("explorer.exe", DIMASIK_RESOURCEPACKS.getAbsolutePath()).start();
            }
        } catch (Exception ex) {
            String text = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
            ClientChat.error("RWFixer", "Не удалось открыть папку: " + text);
            ClientChat.info("RWFixer", "Путь: " + DIMASIK_RESOURCEPACKS.getAbsolutePath());
        }
    }

    private static String findText(String text, String otherText, Set<String> textSet) {
        Matcher matcher = S_S.matcher(text);
        StringBuilder sb = new StringBuilder();

        int count;
        for (count = 0; matcher.find(); count = matcher.end()) {
            sb.append(text, count, matcher.start());
            String nextText = matcher.group(1);
            String prevText = matcher.group(2);
            String curText = createText(prevText, otherText, textSet);
            sb.append('"').append(nextText).append("\":\"").append(curText).append('"');
        }

        sb.append(text.substring(count));
        return sb.toString();
    }

    private static byte[] findBytes(String text, byte[] bytes, Set<String> textSet) {
        String[] texts = loadText(text).split("/");
        if (texts.length < 3) {
            return bytes;
        }

        String otherText = texts[1];
        if ("minecraft".equals(otherText)) {
            return bytes;
        }

        String nextText = new String(bytes, StandardCharsets.UTF_8);
        Matcher matcher = TEXTURES_SS.matcher(nextText);
        StringBuilder sb = new StringBuilder();
        int count = 0;
        boolean flag = false;

        while (matcher.find()) {
            sb.append(nextText, count, matcher.start());
            String prevText = matcher.group(1);
            String curText = findText(prevText, otherText, textSet);
            if (!curText.equals(prevText)) {
                flag = true;
            }

            sb.append("\"textures\":{").append(curText).append('}');
            count = matcher.end();
        }

        if (!flag) {
            return bytes;
        }

        sb.append(nextText.substring(count));
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String loadText(String text) {
        int count = text.indexOf("assets/");
        return count > 0 && text.charAt(count - 1) == '/' ? text.substring(count) : text;
    }

    private static String createText(String text, String otherText, Set<String> textSet) {
        if (text.isEmpty() || text.charAt(0) == '#' || text.indexOf(58) >= 0) {
            return text;
        } else if (textSet.contains(otherText + ":" + text)) {
            return text;
        } else {
            return textSet.contains("minecraft:" + text) ? "minecraft:" + text : text;
        }
    }

    private record UrlEntry(String url, boolean spoofed) {
    }
}
