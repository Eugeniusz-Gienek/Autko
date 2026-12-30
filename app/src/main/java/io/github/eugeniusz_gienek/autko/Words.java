package io.github.eugeniusz_gienek.autko;

import android.content.Context;

import io.github.eugeniusz_gienek.autko.car.Battery;
import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.Code;
import io.github.eugeniusz_gienek.autko.car.Finding;
import io.github.eugeniusz_gienek.autko.car.Level;
import io.github.eugeniusz_gienek.autko.car.StartResult;
import io.github.eugeniusz_gienek.autko.car.StartTest;
import io.github.eugeniusz_gienek.autko.car.Trend;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Turns what the car side found out into words. */
final class Words extends TroubleWords {
    private Words() {
    }

    static String title(Context c, Finding finding) {
        String title = c.getString(title(finding.trouble));
        return finding.cylinder > 0 ? c.getString(R.string.with_cylinder, title, finding.cylinder) : title;
    }

    static int urgency(Level level) {
        switch (level) {
            case FINE: return R.string.level_fine;
            case LATER: return R.string.urgency_later;
            case SOON: return R.string.urgency_soon;
            default: return R.string.urgency_stop;
        }
    }

    /** Without an alternator there's an hour of driving left at best, so "soon" would be too late. */
    static boolean today(Level level, Check check) {
        return level == Level.SOON && check != null && check.battery() == Battery.NOT_CHARGING;
    }

    static int headline(Level level, Check check) {
        return today(level, check) ? R.string.level_today : headline(level);
    }

    static int headline(Level level) {
        switch (level) {
            case FINE: return R.string.level_fine;
            case LATER: return R.string.level_later;
            case SOON: return R.string.level_soon;
            default: return R.string.level_stop;
        }
    }

    static int kind(Code.Kind kind) {
        switch (kind) {
            case STORED: return R.string.kind_stored;
            case PENDING: return R.string.kind_pending;
            default: return R.string.kind_permanent;
        }
    }

    static int title(Battery battery) {
        switch (battery) {
            case UNSURE: return R.string.battery_unsure;
            case FULL: return R.string.battery_full;
            case PARTLY: return R.string.battery_partly;
            case LOW: return R.string.battery_low;
            case EMPTY: return R.string.battery_empty;
            case CHARGING: return R.string.battery_charging;
            case CHARGING_LITTLE: return R.string.battery_little;
            case NOT_CHARGING: return R.string.battery_not;
            case TOO_MUCH: return R.string.battery_much;
            default: return R.string.battery_unknown;
        }
    }

    static int text(Battery battery) {
        switch (battery) {
            case UNSURE: return R.string.battery_unsure_text;
            case FULL: return R.string.battery_full_text;
            case PARTLY: return R.string.battery_partly_text;
            case LOW: return R.string.battery_low_text;
            case EMPTY: return R.string.battery_empty_text;
            case CHARGING: return R.string.battery_charging_text;
            case CHARGING_LITTLE: return R.string.battery_little_text;
            case NOT_CHARGING: return R.string.battery_not_text;
            case TOO_MUCH: return R.string.battery_much_text;
            default: return R.string.battery_unknown_text;
        }
    }

    /** What a starting test means. */
    static final class Start {
        Level level;
        int title;
        final List<Integer> texts = new ArrayList<>();
    }

    static Start start(StartResult test) {
        Start is = new Start();
        is.level = test.level();
        if (!test.started && test.tries == 0) {
            // The starter didn't even try
            is.title = R.string.start_nothing;
            is.texts.add(test.rest + test.doubt < 11 ? R.string.start_nothing_empty : R.string.start_nothing_text);
            return is;
        }
        if (test.grade == StartTest.Grade.OLD) {
            is.title = R.string.start_old;
            is.texts.add(R.string.start_old_text);
            if (!test.started || test.tries > 1) is.texts.add(R.string.start_unsure_tries);
            return is;
        }
        if (test.weak()) {
            is.title = test.grade == StartTest.Grade.WEAK ? R.string.start_weak : R.string.start_very_weak;
            is.texts.add(test.rest + test.doubt < 12.2 ? R.string.start_weak_empty : R.string.start_weak_full);
            is.texts.add(R.string.start_weak_do);
        } else if (test.grade == StartTest.Grade.UNSURE) {
            is.title = test.probablyFine() ? R.string.battery_probably : R.string.start_unsure;
            is.texts.add(test.probablyFine() ? R.string.start_probably_text : R.string.start_unsure_text);
            if (!test.started || test.tries > 1) is.texts.add(R.string.start_unsure_tries);
        } else if (test.grade == StartTest.Grade.TOO_QUICK && (!test.started || test.tries > 1)) {
            // Nobody knows how good the battery is, but something breaks off
            is.title = R.string.start_short;
            is.texts.add(R.string.start_short_text);
        } else if (!test.started || test.tries > 1 || test.slow()) {
            // The question that Autko was made for
            is.title = R.string.start_not_battery;
            is.texts.add(R.string.start_not_battery_text);
            is.texts.add(R.string.start_not_battery_do);
        } else {
            is.title = test.grade == StartTest.Grade.FAIR ? R.string.start_fair : R.string.start_strong;
            is.texts.add(test.grade == StartTest.Grade.FAIR ? R.string.start_fair_text
                    : test.grade == StartTest.Grade.TOO_QUICK ? R.string.start_quick_text : R.string.start_strong_text);
        }
        if (test.fresh()) is.texts.add(R.string.start_fresh_text);
        if (test.started && test.after + test.doubt < 12.9) is.texts.add(R.string.start_no_charge);
        return is;
    }

    // ---- What changes over time

    static int name(Trend.Kind kind) {
        switch (kind) {
            case REST: return R.string.over_rest;
            case STARTING: return R.string.over_starting;
            case CHARGING: return R.string.over_charging;
            case TRIM: return R.string.over_trim;
            default: return R.string.over_heat;
        }
    }

    static String unit(Context c, Trend.Kind kind) {
        return kind == Trend.Kind.TRIM ? "%" : kind == Trend.Kind.HEAT ? "°C" : Look.unit(c, "V");
    }

    /** Only for the ones that are worth a word. */
    static int title(Trend.Says says) {
        switch (says) {
            case LESS_CHARGED: return R.string.tr_less_charged;
            case FADING: return R.string.tr_fading;
            case CHARGES_LESS: return R.string.tr_charges_less;
            case CHARGES_TOO_MUCH: return R.string.tr_charges_much;
            case TOO_RICH: return R.string.tr_rich;
            case TOO_LEAN: return R.string.tr_lean;
            case STAYS_COLD: return R.string.tr_cold;
            case GETS_HOTTER: return R.string.tr_hotter;
            default: return R.string.over_steady;
        }
    }

    static String text(Context c, Trend trend) {
        switch (trend.says) {
            case EARLY:
                return c.getString(trend.kind == Trend.Kind.REST || trend.kind == Trend.Kind.STARTING ? R.string.over_early_start : R.string.over_early, trend.points.size(), trend.needs());
            case NOTHING: return c.getString(R.string.over_nothing);
            case STEADY: return c.getString(trend.kind == Trend.Kind.TRIM ? R.string.over_steady_trim : R.string.over_steady);
            case LESS_CHARGED: return c.getString(R.string.tr_less_charged_text);
            case FADING: return c.getString(R.string.tr_fading_text);
            case CHARGES_LESS: return c.getString(R.string.tr_charges_less_text);
            case CHARGES_TOO_MUCH: return c.getString(R.string.tr_charges_much_text);
            case TOO_RICH: return c.getString(R.string.tr_rich_text);
            case TOO_LEAN: return c.getString(R.string.tr_lean_text);
            case STAYS_COLD: return c.getString(R.string.tr_cold_text);
            default: return c.getString(R.string.tr_hotter_text);
        }
    }

    /** "Lately 13.1 V, before that 14.2 V". Empty if it's too early. */
    static String numbers(Context c, Trend trend) {
        if (Double.isNaN(trend.recent)) return "";
        String recent = number(c, trend.kind, trend.recent);
        return Double.isNaN(trend.usual) ? c.getString(R.string.over_number, recent) : c.getString(R.string.over_numbers, recent, number(c, trend.kind, trend.usual));
    }

    static String number(Context c, Trend.Kind kind, double value) {
        return String.format(Look.locale(c), kind == Trend.Kind.HEAT ? "%.0f " : kind == Trend.Kind.TRIM ? "%+.1f " : "%.1f ", value) + unit(c, kind);
    }

    static String lowest(Context c, StartResult test) {
        if (Double.isNaN(test.lowest)) return c.getString(test.grade == StartTest.Grade.OLD || test.tries == 0 ? R.string.number_unmeasured : R.string.number_unseen);
        return (test.about ? "≈ " : "") + Look.volts(c, test.lowest);
    }

    static List<String[]> numbers(Context c, StartResult test) {
        List<String[]> rows = new ArrayList<>();
        Locale locale = Look.locale(c);
        String about = test.about ? "≈ " : "";
        rows.add(new String[] {c.getString(R.string.number_rest), about + Look.volts(c, test.rest)});
        rows.add(new String[] {c.getString(R.string.number_lowest), lowest(c, test)});
        if (!Double.isNaN(test.deepest)) rows.add(new String[] {c.getString(R.string.number_deepest), about + Look.volts(c, test.deepest)});
        rows.add(new String[] {c.getString(R.string.number_tries), String.format(locale, "%d", test.tries)});
        if (test.longest > 0) rows.add(new String[] {c.getString(R.string.number_longest), String.format(locale, "%.1f ", test.longest) + Look.unit(c, "s")});
        rows.add(new String[] {c.getString(R.string.number_after), Double.isNaN(test.after) ? c.getString(R.string.number_not_running) : about + Look.volts(c, test.after)});
        return rows;
    }
}
