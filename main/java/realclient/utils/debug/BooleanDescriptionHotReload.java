package realclient.utils.debug;

import net.fabricmc.loader.api.FabricLoader;
import realclient.module.api.Module;
import realclient.module.api.ModuleManager;
import realclient.module.api.setting.impl.BooleanSetting;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class BooleanDescriptionHotReload {
    private static final String SOURCE_TREE = "src/main/java";
    private static volatile boolean started;

    private BooleanDescriptionHotReload() {
    }

    public static synchronized void start(ModuleManager manager) {
        if (started || manager == null
                || !FabricLoader.getInstance().isDevelopmentEnvironment()) return;

        Path sourceRoot = findSourceRoot();
        if (sourceRoot == null) return;

        Map<Path, List<Target>> targetsByFile = indexTargets(sourceRoot, manager);
        if (targetsByFile.isEmpty()) return;

        try {
            WatchService watchService = FileSystems.getDefault().newWatchService();
            Map<WatchKey, Path> directories = registerDirectories(watchService, targetsByFile);
            if (directories.isEmpty()) {
                watchService.close();
                return;
            }

            started = true;
            applyAll(targetsByFile, false);

            Thread watcher = new Thread(
                    () -> watchLoop(watchService, directories, targetsByFile),
                    "realclient-boolean-description-hot-reload");
            watcher.setDaemon(true);
            watcher.start();
            System.out.println("[RealClient] Boolean description hot reload enabled: " + sourceRoot);
        } catch (IOException exception) {
            System.err.println("[RealClient] Boolean description hot reload unavailable: "
                    + exception.getMessage());
        }
    }

    private static Path findSourceRoot() {
        Path current = Path.of("").toAbsolutePath().normalize();
        for (int level = 0; level < 8 && current != null; level++) {
            Path candidate = current.resolve(SOURCE_TREE);
            if (Files.isDirectory(candidate)) return candidate.normalize();
            current = current.getParent();
        }
        return null;
    }

    private static Map<Path, List<Target>> indexTargets(
            Path sourceRoot, ModuleManager manager) {
        Map<Path, List<Target>> result = new LinkedHashMap<>();
        for (Module module : manager.getModules()) {
            Class<?> type = module.getClass();
            while (type != null && Module.class.isAssignableFrom(type)) {
                Path sourceFile = sourceRoot.resolve(
                        type.getName().replace('.', '/') + ".java").normalize();
                if (Files.isRegularFile(sourceFile)) {
                    Target target = new Target(module, type);
                    List<Target> targets =
                            result.computeIfAbsent(sourceFile, ignored -> new ArrayList<>());
                    if (!targets.contains(target)) targets.add(target);
                }
                if (type == Module.class) break;
                type = type.getSuperclass();
            }
        }
        return result;
    }

    private static Map<WatchKey, Path> registerDirectories(
            WatchService watchService, Map<Path, List<Target>> targetsByFile)
            throws IOException {
        Map<WatchKey, Path> result = new HashMap<>();
        for (Path sourceFile : targetsByFile.keySet()) {
            Path directory = sourceFile.getParent();
            if (result.containsValue(directory)) continue;
            WatchKey key = directory.register(watchService,
                    StandardWatchEventKinds.ENTRY_CREATE,
                    StandardWatchEventKinds.ENTRY_MODIFY,
                    StandardWatchEventKinds.ENTRY_DELETE);
            result.put(key, directory);
        }
        return result;
    }

    private static void watchLoop(
            WatchService watchService,
            Map<WatchKey, Path> directories,
            Map<Path, List<Target>> targetsByFile) {
        while (true) {
            try {
                WatchKey firstKey = watchService.take();

                Thread.sleep(75L);

                boolean overflow = processKey(firstKey, directories, targetsByFile);
                WatchKey extraKey;
                while ((extraKey = watchService.poll()) != null) {
                    overflow |= processKey(extraKey, directories, targetsByFile);
                }
                if (overflow) applyAll(targetsByFile, true);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            } catch (Throwable failure) {
                System.err.println("[RealClient] Boolean description hot reload failed: "
                        + failure.getMessage());
            }
        }
    }

    private static boolean processKey(
            WatchKey key,
            Map<WatchKey, Path> directories,
            Map<Path, List<Target>> targetsByFile) {
        Path directory = directories.get(key);
        boolean overflow = false;
        if (directory != null) {
            for (WatchEvent<?> event : key.pollEvents()) {
                if (event.kind() == StandardWatchEventKinds.OVERFLOW) {
                    overflow = true;
                    continue;
                }
                if (!(event.context() instanceof Path relative)) continue;

                Path changedFile = directory.resolve(relative).normalize();
                List<Target> targets = targetsByFile.get(changedFile);
                if (targets != null && Files.isRegularFile(changedFile)) {
                    applyFile(changedFile, targets, true);
                }
            }
        }
        key.reset();
        return overflow;
    }

    private static void applyAll(
            Map<Path, List<Target>> targetsByFile, boolean announceChanges) {
        for (Map.Entry<Path, List<Target>> entry : targetsByFile.entrySet()) {
            applyFile(entry.getKey(), entry.getValue(), announceChanges);
        }
    }

    private static void applyFile(
            Path sourceFile, List<Target> targets, boolean announceChanges) {
        final String source;
        try {
            source = Files.readString(sourceFile, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            return;
        }

        int changed = 0;
        for (Target target : targets) {
            for (Field field : target.declaringClass().getDeclaredFields()) {
                if (!BooleanSetting.class.isAssignableFrom(field.getType())) continue;

                DescriptionValue parsed = findDescription(source, field.getName());
                if (!parsed.declarationFound() || !parsed.supported()) continue;

                try {
                    if (!field.trySetAccessible()) continue;
                    Object owner = Modifier.isStatic(field.getModifiers())
                            ? null : target.module();
                    BooleanSetting setting = (BooleanSetting) field.get(owner);
                    if (setting == null) continue;

                    String next = parsed.value();
                    String previous = setting.description == null ? "" : setting.description;
                    if (!previous.equals(next)) {
                        setting.description(next);
                        changed++;
                    }
                } catch (IllegalAccessException ignored) {
                }
            }
        }

        if (announceChanges && changed > 0) {
            System.out.println("[RealClient] Hot-reloaded " + changed
                    + " BooleanSetting description(s) from "
                    + sourceFile.getFileName());
        }
    }

    private static DescriptionValue findDescription(String source, String fieldName) {
        Pattern declarationPattern = Pattern.compile(
                "\\bBooleanSetting\\s+" + Pattern.quote(fieldName) + "\\s*=");
        Matcher declaration = declarationPattern.matcher(source);
        if (!declaration.find()) return DescriptionValue.notFound();

        int end = declarationEnd(source, declaration.end());
        if (end < 0) return DescriptionValue.unsupportedDeclaration();
        String initializer = source.substring(declaration.end(), end);

        int method = initializer.indexOf(".description");
        if (method < 0) return DescriptionValue.value("");

        int cursor = method + ".description".length();
        while (cursor < initializer.length()
                && Character.isWhitespace(initializer.charAt(cursor))) cursor++;
        if (cursor >= initializer.length() || initializer.charAt(cursor) != '(') {
            return DescriptionValue.unsupportedDeclaration();
        }
        cursor++;
        while (cursor < initializer.length()
                && Character.isWhitespace(initializer.charAt(cursor))) cursor++;
        if (cursor >= initializer.length() || initializer.charAt(cursor) != '"') {
            return DescriptionValue.unsupportedDeclaration();
        }

        ParsedString literal = parseJavaString(initializer, cursor);
        return literal == null
                ? DescriptionValue.unsupportedDeclaration()
                : DescriptionValue.value(literal.value());
    }

    private static int declarationEnd(String source, int start) {
        boolean string = false;
        boolean character = false;
        boolean lineComment = false;
        boolean blockComment = false;
        boolean escaped = false;
        int roundDepth = 0;
        int curlyDepth = 0;
        int squareDepth = 0;

        for (int i = start; i < source.length(); i++) {
            char current = source.charAt(i);
            char next = i + 1 < source.length() ? source.charAt(i + 1) : '\0';

            if (lineComment) {
                if (current == '\n' || current == '\r') lineComment = false;
                continue;
            }
            if (blockComment) {
                if (current == '*' && next == '/') {
                    blockComment = false;
                    i++;
                }
                continue;
            }
            if (string || character) {
                if (escaped) {
                    escaped = false;
                } else if (current == '\\') {
                    escaped = true;
                } else if (string && current == '"') {
                    string = false;
                } else if (character && current == '\'') {
                    character = false;
                }
                continue;
            }

            if (current == '/' && next == '/') {
                lineComment = true;
                i++;
            } else if (current == '/' && next == '*') {
                blockComment = true;
                i++;
            } else if (current == '"') {
                string = true;
            } else if (current == '\'') {
                character = true;
            } else if (current == '(') {
                roundDepth++;
            } else if (current == ')') {
                roundDepth = Math.max(0, roundDepth - 1);
            } else if (current == '{') {
                curlyDepth++;
            } else if (current == '}') {
                curlyDepth = Math.max(0, curlyDepth - 1);
            } else if (current == '[') {
                squareDepth++;
            } else if (current == ']') {
                squareDepth = Math.max(0, squareDepth - 1);
            } else if (current == ';'
                    && roundDepth == 0 && curlyDepth == 0 && squareDepth == 0) {
                return i;
            }
        }
        return -1;
    }

    private static ParsedString parseJavaString(String text, int quoteIndex) {
        StringBuilder value = new StringBuilder();
        for (int i = quoteIndex + 1; i < text.length(); i++) {
            char current = text.charAt(i);
            if (current == '"') return new ParsedString(value.toString());
            if (current != '\\') {
                value.append(current);
                continue;
            }
            if (++i >= text.length()) return null;
            char escaped = text.charAt(i);
            switch (escaped) {
                case 'b' -> value.append('\b');
                case 't' -> value.append('\t');
                case 'n' -> value.append('\n');
                case 'f' -> value.append('\f');
                case 'r' -> value.append('\r');
                case '"' -> value.append('"');
                case '\'' -> value.append('\'');
                case '\\' -> value.append('\\');
                case 'u' -> {
                    while (i + 1 < text.length() && text.charAt(i + 1) == 'u') i++;
                    if (i + 4 >= text.length()) return null;
                    try {
                        value.append((char) Integer.parseInt(
                                text.substring(i + 1, i + 5), 16));
                    } catch (NumberFormatException exception) {
                        return null;
                    }
                    i += 4;
                }
                default -> {
                    if (escaped < '0' || escaped > '7') return null;
                    int octal = escaped - '0';
                    int digits = 1;
                    while (digits < 3 && i + 1 < text.length()) {
                        char digit = text.charAt(i + 1);
                        if (digit < '0' || digit > '7') break;
                        octal = octal * 8 + digit - '0';
                        i++;
                        digits++;
                    }
                    value.append((char) octal);
                }
            }
        }
        return null;
    }

    private record Target(Module module, Class<?> declaringClass) {
    }

    private record ParsedString(String value) {
    }

    private record DescriptionValue(
            boolean declarationFound, boolean supported, String value) {
        private static DescriptionValue notFound() {
            return new DescriptionValue(false, false, "");
        }

        private static DescriptionValue unsupportedDeclaration() {
            return new DescriptionValue(true, false, "");
        }

        private static DescriptionValue value(String value) {
            return new DescriptionValue(true, true, value);
        }
    }
}
