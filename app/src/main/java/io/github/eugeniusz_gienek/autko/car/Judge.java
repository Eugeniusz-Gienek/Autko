package io.github.eugeniusz_gienek.autko.car;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Makes a few plain findings out of many technical ones. */
public final class Judge {
    /** The list of codes, see Codes. */
    public interface Codes {
        /** What a code is about, null if it isn't in the list. */
        Trouble trouble(String code);

        /** Its official name in English, empty if it isn't in the list. */
        String title(String code);
    }

    private static final Pattern CYLINDER = Pattern.compile("Cylinder (\\d+)");
    /** Engines are made for up to about 110 °C. */
    private static final double TOO_HOT = 116;

    private Judge() {
    }

    /** The worst first. The battery isn't among them, it always has a place of its own. */
    public static List<Finding> findings(Check check, Codes list) {
        List<Finding> all = new ArrayList<>();
        if (check.value(Value.COOLANT) >= TOO_HOT) all.add(new Finding(Trouble.OVERHEATING, Level.STOP));
        for (Code code : check.codes) {
            // That one only waits for the car to see that the repair worked. If it's still there, it's stored, too
            if (code.kind == Code.Kind.PERMANENT) continue;
            Trouble trouble = list.trouble(code.name);
            if (trouble == null) trouble = Code.fromMaker(code.name) ? Trouble.MAKER : Trouble.OTHER;
            boolean once = code.kind == Code.Kind.PENDING;
            Matcher number = CYLINDER.matcher(list.title(code.name));
            int cylinder = trouble == Trouble.MISFIRE && number.find() ? Integer.parseInt(number.group(1)) : 0;
            Finding same = null;
            for (Finding finding : all) if (finding.trouble == trouble) same = finding;
            if (same == null) {
                same = new Finding(trouble, trouble.level);
                same.once = once;
                same.cylinder = cylinder;
                all.add(same);
            } else {
                // Two different cylinders: then it's about the engine
                if (cylinder != 0 && same.cylinder != cylinder) same.cylinder = same.cylinder == 0 && same.codes.size() == 1 ? cylinder : 0;
                same.once &= once;
            }
            same.codes.add(code);
        }
        for (Finding finding : all) if (finding.once && finding.level == Level.SOON) finding.level = Level.LATER;
        // The light is on, and nobody says why
        if (check.lamp && all.isEmpty()) all.add(new Finding(Trouble.LAMP_ONLY, Level.SOON));
        all.sort((a, b) -> b.level.compareTo(a.level));
        return all;
    }

    /** The answer to "How's my car?". */
    public static Level level(Check check, List<Finding> findings) {
        Level worst = check.battery().level;
        for (Finding finding : findings) if (finding.level.compareTo(worst) > 0) worst = finding.level;
        return worst;
    }

    /** The memory was emptied not long ago, so having no codes doesn't say much yet. */
    public static boolean forgetful(Check check) {
        int open = 0;
        for (boolean through : check.monitors.values()) if (!through) open++;
        double km = check.value(Value.KM_SINCE_CLEARED);
        return open >= 2 && (Double.isNaN(km) ? open >= 4 : km < 100);
    }
}
