package realclient.utils.silentrot.staff;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

public final class DefaultStaffNames {

    private static final Set<String> NAMES = load();

    public static boolean contains(String var0) {
        return var0 != null && NAMES.contains(var0.toLowerCase(Locale.ROOT));
    }

    private DefaultStaffNames() {
    }

    private static Set<String> load() {
        InputStream resourceAsStream = DefaultStaffNames.class.getResourceAsStream("/assets/realclient/staff-list.txt");
        if (resourceAsStream == null) {
            throw new IllegalStateException("Missing Silent staff defaults");
        } else {
            try {
                Set<String> set;
                try (BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(resourceAsStream, StandardCharsets.UTF_8))) {
                    set = bufferedReader.lines()
                        .map(String::trim)
                        .filter(StaffNameParser::validName)
                        .map(var0x -> var0x.toLowerCase(Locale.ROOT))
                        .collect(Collectors.toUnmodifiableSet());
                }
                return set;
            } catch (IOException failure) {
                throw new IllegalStateException("Cannot read Silent staff defaults", failure);
            }
        }
    }
}
