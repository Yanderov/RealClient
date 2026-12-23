package realclient.zenith;

import com.google.gson.JsonObject;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.MinecraftClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class CombatLogger {
    public static final File COMBAT_LOGS = new File(new File(net.minecraft.client.MinecraftClient.getInstance().runDirectory, "realclient"), "combat-logs");
    private static final Logger LOGGER = LoggerFactory.getLogger("Zenith/CombatLog");
    private static final long VALUE_10000 = 10000L;
    private static final DateTimeFormatter dateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
    private static final DateTimeFormatter hhMmSsSss = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
    private static final String LOG = ".log";
    private static final String JSONL = ".jsonl";
    private static final int VALUE_30 = 30;
    private static final long VALUE_209715200 = 209715200L;
    private static final int VALUE_1000 = 1000;
    private static final Object OBJECT = new Object();
    private final Queue<Object> concurrentLinkedQueue = new ConcurrentLinkedQueue<>();
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "Zenith-CombatLog");
        thread.setDaemon(true);
        thread.setPriority(1);
        return thread;
    });
    private BufferedWriter bufferedWriter2;
    private BufferedWriter bufferedWriter;
    private boolean flag2;
    private boolean flag;
    private final List<String> strings = new ArrayList<>();
    private final Object object = new Object();
    private volatile boolean active;
    private volatile int value6;
    private long lastTime;
    private long value3;
    private String text;
    public volatile int value9;
    public volatile int value12;
    public volatile int value2;
    public volatile int value10;
    public volatile int value;
    public volatile int value8;
    public volatile int value7;
    public volatile int value5;
    public volatile float value11;
    public volatile float value4;

    public CombatLogger() {
        this.executor.scheduleWithFixedDelay(this::stamp, 500L, 500L, TimeUnit.MILLISECONDS);
    }

    public boolean active() {
        return this.active;
    }

    public void setValue6(int value13) {
        this.value6 = value13;
    }

    public void handleFlag(boolean flag3, String text3) {
        synchronized (this.object) {
            long currentTimeMillis = System.currentTimeMillis();
            if (flag3) {
                this.value3 = currentTimeMillis;
                if (!this.active) {
                    this.handleText3(text3);
                }
            } else if (this.active && currentTimeMillis - this.value3 > 10000L) {
                this.run("целей нет 10 с");
            }
        }
    }

    public void handleValue(float value13) {
        synchronized (this.object) {
            this.value11 += value13;
        }
    }

    public void log(String text3, String format, Object... id) {
        if (this.active) {
            String text4 = id.length == 0 ? format : String.format(Locale.ROOT, format, id);
            this.concurrentLinkedQueue
                .add(LocalDateTime.now().format(hhMmSsSss) + " t" + this.value6 + " " + text3 + " " + text4);
            if (MinecraftClient.getInstance().isOnThread()) {
                this.strings.add(text3 + " " + text4);
            }
        }
    }

    public void handleText2(String text3) {
        if (this.active) {
            this.concurrentLinkedQueue.add(new CombatLogger.LogRecord(text3));
        }
    }

    public void handleJson(JsonObject json) {
        if (this.active) {
            this.concurrentLinkedQueue.add(new CombatLogger.LogRecord(json));
        }
    }

    public List<String> clear() {
        java.util.ArrayList<java.lang.String> list2 = new ArrayList<>(this.strings);
        this.strings.clear();
        return list2;
    }

    public void handleText4(String string) {
        if (this.active && !string.equals(this.text)) {
            this.text = string;
            this.log("STATE", "%s", string);
        }
    }

    public void run(String text3) {
        synchronized (this.object) {
            if (this.active) {
                long elapsed = (System.currentTimeMillis() - this.lastTime) / 1000L;
                this.log("END", "%s, бой %d с", text3, elapsed);
                this.log(
                    "TOTAL",
                    "кристаллов поставлено %d, сломано %d; блоков защиты %d; выкопано %d; ударов мечом %d",
                    this.value9,
                    this.value12,
                    this.value2,
                    this.value10,
                    this.value
                );
                this.log(
                    "TOTAL",
                    "урон по нам %.1f, по целям (по hp) %.1f; попы: наши %d, их %d; вражеских кристаллов рядом %d",
                    this.value11,
                    this.value4,
                    this.value8,
                    this.value7,
                    this.value5
                );
                this.concurrentLinkedQueue.add(OBJECT);
                this.active = false;
            }
        }
    }

    public void shutdown() {
        this.run("аура выключена");
        this.executor.execute(this::stamp);
    }

    private void handleText3(String text3) {
        this.value9 = this.value12 = this.value2 = this.value10 = this.value = this.value8 = this.value7 = this.value5 = 0;
        this.value11 = this.value4 = 0.0F;
        this.text = null;
        this.lastTime = System.currentTimeMillis();
        this.concurrentLinkedQueue.add(new CombatLogger.LogSession(LocalDateTime.now().format(dateTimeFormatter)));
        this.active = true;
        this.log("BEGIN", "%s", text3);
    }

    private void stamp() {
        try {
            while (true) {
                Object str;
                if ((str = this.concurrentLinkedQueue.poll()) != null) {
                    if (str instanceof CombatLogger.LogSession var2) {
                        this.close();
                        String text3 = this.toPath(var2.stamp());
                        if (text3 != null) {
                            this.newDirectoryStream(text3);
                        }
                    } else if (str == OBJECT) {
                        this.close();
                    } else if (str instanceof CombatLogger.LogRecord var3) {
                        if (this.bufferedWriter != null) {
                            String string;
                            try {
                                string = var3.payload().toString();
                            } catch (RuntimeException e) {
                                this.handleText("трейс тика не сериализовался", e);
                                continue;
                            }

                            this.bufferedWriter.write(string);
                            this.bufferedWriter.write(10);
                        }
                    } else if (this.bufferedWriter2 != null) {
                        this.bufferedWriter2.write((String)str);
                        this.bufferedWriter2.newLine();
                    }
                } else {
                    if (this.bufferedWriter2 != null) {
                        this.bufferedWriter2.flush();
                    }

                    if (this.bufferedWriter != null) {
                        this.bufferedWriter.flush();
                    }
                    break;
                }
            }
        } catch (RuntimeException | IOException e2) {
            this.handleText("запись журнала боя прервана", e2);
            this.close();
        }
    }

    private String toPath(String stamp) throws IOException {
        Path path = COMBAT_LOGS.toPath();
        Files.createDirectories(path);
        int value13 = 1;

        String text3;
        BufferedWriter bufferedWriter3;
        while (true) {
            if (value13 > 1000) {
                this.handleText("нет свободного имени для журнала боя " + stamp, null);
                return null;
            }

            text3 = value13 == 1 ? stamp : stamp + "-" + value13;
            Path path2 = path.resolve(text3 + ".log");
            Path path3 = path.resolve(text3 + ".jsonl");
            label40:
            if (!Files.exists(path2) && !Files.exists(path3)) {
                try {
                    bufferedWriter3 = Files.newBufferedWriter(path2, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                } catch (FileAlreadyExistsException e) {
                    break label40;
                }

                try {
                    this.bufferedWriter = Files.newBufferedWriter(path3, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                    break;
                } catch (IOException e2) {
                    bufferedWriter3.close();
                    if (!(e2 instanceof FileAlreadyExistsException)) {
                        throw e2;
                    }
                }

                Files.deleteIfExists(path2);
            }

            value13++;
        }

        this.bufferedWriter2 = bufferedWriter3;
        return text3;
    }

    private void newDirectoryStream(String text3) {
        try {
            HashMap<String,LogFile> map = new HashMap();

            try (java.nio.file.DirectoryStream<java.nio.file.Path> directoryStream = Files.newDirectoryStream(COMBAT_LOGS.toPath(), "*.{log,jsonl}")) {
                for (Path path : directoryStream) {
                    String string = path.getFileName().toString();
                    String text4 = string.endsWith(".jsonl")
                        ? string.substring(0, string.length() - ".jsonl".length())
                        : string.substring(0, string.length() - ".log".length());
                    if (!text4.equals(text3)) {
                        BasicFileAttributes attributes = Files.readAttributes(path, BasicFileAttributes.class);
                        if (attributes.isRegularFile()) {
                            map.computeIfAbsent(text4, CombatLogger.LogFile::new).toMillis(path, attributes);
                        }
                    }
                }
            }

            java.util.ArrayList<realclient.zenith.CombatLogger.LogFile> logFiles = new ArrayList(map.values());
            logFiles.sort(Comparator.comparingLong(CombatLogger.LogFile::modified).thenComparing(CombatLogger.LogFile::name));
            int value13 = logFiles.size() + 1;
            long value14 = 0L;

            for (CombatLogger.LogFile logFile : logFiles) {
                value14 += logFile.bytes;
            }

            for (CombatLogger.LogFile logFile2 : logFiles) {
                if (value13 <= 30 && value14 <= 209715200L) {
                    break;
                }

                boolean flag3 = true;

                for (int i = 0; i < logFile2.paths.size(); i++) {
                    try {
                        Files.deleteIfExists(logFile2.paths.get(i));
                        value14 -= logFile2.list.get(i);
                    } catch (RuntimeException | IOException e) {
                        flag3 = false;
                        this.handleE(e);
                    }
                }

                if (flag3) {
                    value13--;
                }
            }
        } catch (RuntimeException | IOException e2) {
            this.handleE(e2);
        }
    }

    private void handleE(Exception e) {
        if (!this.flag) {
            this.flag = true;
            LOGGER.warn("Не удалось удалить старые журналы боя в {} (дальше молчим)", COMBAT_LOGS, e);
        }
    }

    private void handleText(String text3, Exception e) {
        if (!this.flag2) {
            this.flag2 = true;
            LOGGER.warn("{} (дальше молчим)", text3, e);
        }
    }

    private void close() {
        try {
            if (this.bufferedWriter2 != null) {
                this.bufferedWriter2.close();
            }
        } catch (IOException e) {
        }

        try {
            if (this.bufferedWriter != null) {
                this.bufferedWriter.close();
            }
        } catch (IOException e2) {
        }

        this.bufferedWriter2 = null;
        this.bufferedWriter = null;
    }

    private static final class LogFile {
        private final String text2;
        private final List<Path> paths = new ArrayList<>(2);
        private final List<Long> list = new ArrayList<>(2);
        private long bytes;
        private long max = Long.MIN_VALUE;

        private LogFile(String text3) {
            this.text2 = text3;
        }

        private void toMillis(Path path, BasicFileAttributes attributes) {
            this.paths.add(path);
            this.list.add(attributes.size());
            this.bytes = this.bytes + attributes.size();
            this.max = Math.max(this.max, attributes.lastModifiedTime().toMillis());
        }

        private String name() {
            return this.text2;
        }

        private long modified() {
            return this.max;
        }
    }

    private record LogRecord(Object payload) {
    }

    private record LogSession(String stamp) {
    }
}
