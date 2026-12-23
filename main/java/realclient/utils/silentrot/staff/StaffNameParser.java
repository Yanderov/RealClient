package realclient.utils.silentrot.staff;

import java.text.Normalizer;
import java.text.Normalizer.Form;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class StaffNameParser {

    private static final Pattern FORMATTING = Pattern.compile("§[0-9A-FK-ORX]", 2);

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");

    private static final Pattern BRACKET = Pattern.compile("\\[\\s*([^\\[\\]]{2,24}?)\\s*\\]");

    private static final Set<String> STAFF = Set.of(
        "ADMIN", 
        "DEVELOPER", 
        "OWNER", 
        "ML.ADMIN", 
        "GL.ADMIN", 
        "ST.ADMIN", 
        "MODER+", 
        "STAFF", 
        "MODER", 
        "SUPPORT", 
        "ML.MODER", 
        "CURATOR", 
        "GL.MODER", 
        "ST.MODER", 
        "HELPER");

    private static final Map<Integer, String> GLYPHS = Map.ofEntries(
        Map.entry(42290, "BULL"), 
        Map.entry(42291, "ML.ADMIN"), 
        Map.entry(42294, "TIGER"), 
        Map.entry(42295, "ADMIN"), 
        Map.entry(42240, "PLAYER"), 
        Map.entry(42241, "MEDIA"), 
        Map.entry(42304, "HYDRA"), 
        Map.entry(42305, "GOD"), 
        Map.entry(42244, "HERO"), 
        Map.entry(42245, "YT"), 
        Map.entry(42308, "DRACULA"), 
        Map.entry(42309, "VAMPIRE"), 
        Map.entry(42248, "TITAN"), 
        Map.entry(42249, "HELPER"), 
        Map.entry(42312, "COBRA"), 
        Map.entry(42313, "PEGAS"), 
        Map.entry(42256, "PEGAS"), 
        Map.entry(42258, "AVENGER"), 
        Map.entry(42259, "ML.MODER"), 
        Map.entry(42322, "RABBIT"), 
        Map.entry(42262, "OVERLORD"), 
        Map.entry(42263, "MODER"), 
        Map.entry(42326, "BUNNY"), 
        Map.entry(42327, "SPONSOR"), 
        Map.entry(42272, "MAGISTER"), 
        Map.entry(42273, "MODER+"), 
        Map.entry(42336, "D.HELPER"), 
        Map.entry(42276, "IMPERATOR"), 
        Map.entry(42277, "ST.MODER"), 
        Map.entry(42280, "DRAGON"), 
        Map.entry(42281, "GL.MODER"));

    private static final Map<String, String> ALIASES = Map.ofEntries(
        Map.entry("IMPERATOR", "IMPERATOR"), 
        Map.entry("ГЛ. МОДЕР", "GL.MODER"), 
        Map.entry("СОТРУДНИК", "STAFF"), 
        Map.entry("OVERLORD", "OVERLORD"), 
        Map.entry("ОСНОВАТЕЛЬ", "OWNER"), 
        Map.entry("D.HELPER", "D.HELPER"), 
        Map.entry("МЛ.МОДЕР", "ML.MODER"), 
        Map.entry("CURATOR", "CURATOR"), 
        Map.entry("ПЕРСОНАЛ", "STAFF"), 
        Map.entry("DRAGON", "DRAGON"), 
        Map.entry("АДМИН", "ADMIN"), 
        Map.entry("COBRA", "COBRA"), 
        Map.entry("ADMIN", "ADMIN"), 
        Map.entry("СТАЖЕР", "HELPER"), 
        Map.entry("HYDRA", "HYDRA"), 
        Map.entry("СТ.АДМИН", "ST.ADMIN"), 
        Map.entry("МОДЕРАТОР", "MODER"), 
        Map.entry("GL.ADMIN", "GL.ADMIN"), 
        Map.entry("TITAN", "TITAN"), 
        Map.entry("ГЛ. АДМИН", "GL.ADMIN"), 
        Map.entry("СТАЖЁР", "HELPER"), 
        Map.entry("МОДЕР", "MODER"), 
        Map.entry("ВЛАДЕЛЕЦ", "OWNER"), 
        Map.entry("DEVELOPER", "DEVELOPER"), 
        Map.entry("МЛ. МОДЕРАТОР", "ML.MODER"), 
        Map.entry("СТ.МОДЕР", "ST.MODER"), 
        Map.entry("MOD", "MODER"), 
        Map.entry("МЛ. АДМИН", "ML.ADMIN"), 
        Map.entry("СТ. АДМИН", "ST.ADMIN"), 
        Map.entry("МЛ.МОДЕРАТОР", "ML.MODER"), 
        Map.entry("VAMPIRE", "VAMPIRE"), 
        Map.entry("SPONSOR", "SPONSOR"), 
        Map.entry("ПОМОЩНИК", "HELPER"), 
        Map.entry("МЛ. МОДЕР", "ML.MODER"), 
        Map.entry("СТАФФ", "STAFF"), 
        Map.entry("СТ.МОДЕРАТОР", "ST.MODER"), 
        Map.entry("ST.ADMIN", "ST.ADMIN"), 
        Map.entry("ГЛ. МОДЕРАТОР", "GL.MODER"), 
        Map.entry("СТ. МОДЕР", "ST.MODER"), 
        Map.entry("ML.ADMIN", "ML.ADMIN"), 
        Map.entry("ADMINISTRATOR", "ADMIN"), 
        Map.entry("DRACULA", "DRACULA"), 
        Map.entry("MODER", "MODER"), 
        Map.entry("РАЗРАБОТЧИК", "DEVELOPER"), 
        Map.entry("STAFF", "STAFF"), 
        Map.entry("GL.MODER", "GL.MODER"), 
        Map.entry("ГЛ.МОДЕРАТОР", "GL.MODER"), 
        Map.entry("СТ. МОДЕРАТОР", "ST.MODER"), 
        Map.entry("SUPPORT", "SUPPORT"), 
        Map.entry("ХЕЛПЕР", "HELPER"), 
        Map.entry("AVENGER", "AVENGER"), 
        Map.entry("САППОРТ", "SUPPORT"), 
        Map.entry("DEV", "DEVELOPER"), 
        Map.entry("MEDIA", "MEDIA"), 
        Map.entry("PEGAS", "PEGAS"), 
        Map.entry("BUNNY", "BUNNY"), 
        Map.entry("КУРАТОР", "CURATOR"), 
        Map.entry("HELPER", "HELPER"), 
        Map.entry("BULL", "BULL"), 
        Map.entry("MAGISTER", "MAGISTER"), 
        Map.entry("GOD", "GOD"), 
        Map.entry("ГЛ.АДМИН", "GL.ADMIN"), 
        Map.entry("PLAYER", "PLAYER"), 
        Map.entry("ST.MODER", "ST.MODER"), 
        Map.entry("KOSHKA", "KOSHKA"), 
        Map.entry("RABBIT", "RABBIT"), 
        Map.entry("MODER+", "MODER+"), 
        Map.entry("ПОДДЕРЖКА", "SUPPORT"), 
        Map.entry("OWNER", "OWNER"), 
        Map.entry("ML.MODER", "ML.MODER"), 
        Map.entry("MODERATOR", "MODER"), 
        Map.entry("ГЛ.МОДЕР", "GL.MODER"), 
        Map.entry("HERO", "HERO"), 
        Map.entry("АДМИНИСТРАТОР", "ADMIN"), 
        Map.entry("МОДЕР+", "MODER+"), 
        Map.entry("TIGER", "TIGER"), 
        Map.entry("МЛ.АДМИН", "ML.ADMIN"), 
        Map.entry("МОД", "MODER"), 
        Map.entry("YT", "YT"));

    private static final Pattern LEADING = Pattern.compile("^[\\s★|:»›•-]*(\\QМЛ. МОДЕРАТОР\\E|\\QГЛ. МОДЕРАТОР\\E|\\QADMINISTRATOR\\E|\\QСТ. МОДЕРАТОР\\E|\\QАДМИНИСТРАТОР\\E|\\QМЛ.МОДЕРАТОР\\E|\\QСТ.МОДЕРАТОР\\E|\\QГЛ.МОДЕРАТОР\\E|\\QРАЗРАБОТЧИК\\E|\\QОСНОВАТЕЛЬ\\E|\\QМОДЕРАТОР\\E|\\QГЛ. АДМИН\\E|\\QDEVELOPER\\E|\\QМЛ. АДМИН\\E|\\QСТ. АДМИН\\E|\\QМЛ. МОДЕР\\E|\\QСТ. МОДЕР\\E|\\QПОДДЕРЖКА\\E|\\QMODERATOR\\E|\\QIMPERATOR\\E|\\QГЛ. МОДЕР\\E|\\QСОТРУДНИК\\E|\\QGL.ADMIN\\E|\\QВЛАДЕЛЕЦ\\E|\\QСТ.МОДЕР\\E|\\QПОМОЩНИК\\E|\\QST.ADMIN\\E|\\QML.ADMIN\\E|\\QGL.MODER\\E|\\QMAGISTER\\E|\\QГЛ.АДМИН\\E|\\QST.MODER\\E|\\QML.MODER\\E|\\QГЛ.МОДЕР\\E|\\QМЛ.АДМИН\\E|\\QOVERLORD\\E|\\QD.HELPER\\E|\\QМЛ.МОДЕР\\E|\\QПЕРСОНАЛ\\E|\\QСТ.АДМИН\\E|\\QVAMPIRE\\E|\\QSPONSOR\\E|\\QDRACULA\\E|\\QSUPPORT\\E|\\QAVENGER\\E|\\QСАППОРТ\\E|\\QКУРАТОР\\E|\\QCURATOR\\E|\\QСТАЖЁР\\E|\\QХЕЛПЕР\\E|\\QHELPER\\E|\\QPLAYER\\E|\\QKOSHKA\\E|\\QRABBIT\\E|\\QMODER+\\E|\\QМОДЕР+\\E|\\QDRAGON\\E|\\QСТАЖЕР\\E|\\QTITAN\\E|\\QМОДЕР\\E|\\QСТАФФ\\E|\\QMODER\\E|\\QSTAFF\\E|\\QMEDIA\\E|\\QPEGAS\\E|\\QBUNNY\\E|\\QOWNER\\E|\\QTIGER\\E|\\QАДМИН\\E|\\QCOBRA\\E|\\QADMIN\\E|\\QHYDRA\\E|\\QBULL\\E|\\QHERO\\E|\\QMOD\\E|\\QDEV\\E|\\QGOD\\E|\\QМОД\\E|\\QYT\\E)(?=$|[\\s:|»›•-])");

    public static String plain(String var0) {
        return var0 == null ? "" : FORMATTING.matcher(var0).replaceAll("");
    }

    private StaffNameParser() {
    }

    public static boolean validName(String var0) {
        return var0 != null && NAME.matcher(var0).matches();
    }

    public static String prefer(String var0, String var1) {
        return var0 != null && (isStaff(var0) || !isStaff(var1)) ? var0 : var1;
    }

    public static boolean isStaff(String var0) {
        String var1 = var0 == null ? null : ALIASES.get(normalize(var0));
        return var1 != null && STAFF.contains(var1);
    }

    public static String rank(String... values) {
        String var1 = null;
        for (String var5 : values) {
            var1 = prefer(var1, extract(var5));
        }
        return var1;
    }

    private static String extract(String var0) {
        if (var0 != null && !var0.isEmpty()) {
            String var1 = null;
            for (int var5 : var0.codePoints().toArray()) {
                if (var5 >= 57856 && var5 <= 58111) {
                    var5 = var5 - 57856 + 42240;
                }
                String var6 = GLYPHS.get(var5);
                if (var6 != null && !var6.equals("PLAYER")) {
                    var1 = prefer(var1, var6);
                    if (isStaff(var1)) {
                        return var1;
                    }
                }
            }
            String var7 = normalize(var0);
            Matcher matcher = BRACKET.matcher(var7);
            while (matcher.find()) {
                String var9 = ALIASES.get(matcher.group(1).trim());
                if (var9 != null && !var9.equals("PLAYER")) {
                    var1 = prefer(var1, var9);
                    if (isStaff(var1)) {
                        return var1;
                    }
                }
            }
            Matcher matcher2 = LEADING.matcher(var7);
            if (matcher2.find()) {
                String var11 = ALIASES.get(matcher2.group(1));
                if (var11 != null && !var11.equals("PLAYER")) {
                    var1 = prefer(var1, var11);
                }
            }
            return var1;
        } else {
            return null;
        }
    }

    private static String normalize(String var0) {
        return Normalizer.normalize(plain(var0), Form.NFKC).toUpperCase(Locale.ROOT);
    }
}
