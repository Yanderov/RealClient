package realclient.module.impl.misc;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the lines a server answers to "/rg i" (WorldGuard, English or Russian). Player chat is ignored. */
public final class RegionAnswer {
    private static final String POINT = "\\(\\s*(-?\\d+)(?:\\.0)?\\s*,\\s*(-?\\d+)(?:\\.0)?\\s*,\\s*(-?\\d+)(?:\\.0)?\\s*\\)";
    private static final Pattern BOUNDS = Pattern.compile(POINT + "\\s*(?:->|→|-|—|до|to)?\\s*" + POINT);
    /** Decorations servers put in front of a line. */
    private static final String LEAD = "^[\\s\\p{So}\\p{Sm}\\p{Po}\\p{Pd}\\[\\]|]*";
    private static final Pattern NAME = Pattern.compile("(?iu)" + LEAD + "(?:region|регион)\\s*:\\s*([\\p{L}\\p{N}_.\\-]+)");
    private static final Pattern OWNERS = Pattern.compile("(?iu)" + LEAD + "(?:owners|владел\\p{L}*)\\s*:\\s*(.*)");
    private static final Pattern MEMBERS = Pattern.compile("(?iu)" + LEAD + "(?:members|участник\\p{L}*|члены|жител\\p{L}*)\\s*:\\s*(.*)");
    private static final Pattern OTHER = Pattern.compile("(?iu)" + LEAD
            + "(?:flags|флаг\\p{L}*|priority|приоритет|parent|родител\\p{L}*|bounds|границ\\p{L}*|region info|информация о регионе)\\b.*",
            Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern SEVERAL = Pattern.compile(
            "(?iu)(?:several regions|current regions|несколько регион\\p{L}*|текущие регион\\p{L}*)[^:]*:\\s*(.+)");
    private static final String[] NO_REGION = {
            "no region", "нет регион", "не находитесь в регион", "not in a region", "регион не найден",
            "вы не в регион", "не стоите в регион", "no regions here"
    };

    public String name = "";
    public String owners = "";
    public String members = "";
    /** min x, y, z, max x, y, z (block coordinates, inclusive) or null. */
    public int[] bounds;
    public boolean none;
    public final List<String> several = new ArrayList<>();

    /** Adds one line of a system message; false when it is not part of a region answer. */
    public boolean accept(String line) {
        String text = line.replaceAll("§.", "").trim();
        if (text.isEmpty() || isPlayerChat(text)) return false;
        String lower = text.toLowerCase(java.util.Locale.ROOT);
        for (String phrase : NO_REGION) {
            if (lower.contains(phrase)) {
                this.none = true;
                return true;
            }
        }
        Matcher list = SEVERAL.matcher(text);
        if (list.find()) {
            for (String part : list.group(1).split("[,\\s]+")) {
                String clean = part.replaceAll("[^\\p{L}\\p{N}_.\\-]", "");
                if (!clean.isEmpty() && !clean.equals("__global__")) this.several.add(clean);
            }
            return true;
        }
        boolean known = false;
        Matcher name = NAME.matcher(text);
        if (name.find()) {
            this.name = name.group(1);
            known = true;
        }
        Matcher owner = OWNERS.matcher(text);
        if (owner.find()) {
            this.owners = owner.group(1).trim();
            known = true;
        }
        Matcher member = MEMBERS.matcher(text);
        if (member.find()) {
            this.members = member.group(1).trim();
            known = true;
        }
        Matcher box = BOUNDS.matcher(text);
        if (box.find()) {
            int[] value = new int[6];
            for (int axis = 0; axis < 3; axis++) {
                int first = Integer.parseInt(box.group(axis + 1));
                int second = Integer.parseInt(box.group(axis + 4));
                value[axis] = Math.min(first, second);
                value[axis + 3] = Math.max(first, second);
            }
            this.bounds = value;
            known = true;
        }
        return known || OTHER.matcher(text).matches();
    }

    /** The region really is the one around this block (a little slack in height). */
    public boolean contains(int x, int y, int z) {
        return this.bounds != null && x >= this.bounds[0] && x <= this.bounds[3] && z >= this.bounds[2] && z <= this.bounds[5]
                && y >= this.bounds[1] - 2 && y <= this.bounds[4] + 2;
    }

    public boolean isOwner(String player) {
        return mentions(this.owners, player) || mentions(this.members, player);
    }

    private static boolean mentions(String list, String player) {
        for (String part : list.split("[,\\s]+")) {
            if (part.replaceAll("[^A-Za-z0-9_]", "").equalsIgnoreCase(player)) return true;
        }
        return false;
    }

    private static boolean isPlayerChat(String text) {
        return text.contains("»") || text.contains("▣") || text.startsWith("<") || text.contains(" ⇨ ") || text.contains("➥");
    }
}
