package io.github.eugeniusz_gienek.autko;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.eugeniusz_gienek.autko.car.Level;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** The few building blocks that all pages are made of. Large, calm, and the same everywhere. */
final class Look {
    private Look() {
    }

    static int dp(Context c, float dp) {
        return Math.round(dp * c.getResources().getDisplayMetrics().density);
    }

    static int color(Level level) {
        switch (level) {
            case FINE: return R.color.fine;
            case LATER: return R.color.later;
            case SOON: return R.color.soon;
            default: return R.color.stop;
        }
    }

    static int soft(Level level) {
        switch (level) {
            case FINE: return R.color.fine_soft;
            case LATER: return R.color.later_soft;
            case SOON: return R.color.soon_soft;
            default: return R.color.stop_soft;
        }
    }

    static int sign(Level level) {
        switch (level) {
            case FINE: return R.drawable.ic_fine;
            case LATER: return R.drawable.ic_later;
            case SOON: return R.drawable.ic_soon;
            default: return R.drawable.ic_stop;
        }
    }

    static Locale locale(Context c) {
        return c.getResources().getConfiguration().getLocales().get(0);
    }

    static String volts(Context c, double volts) {
        return String.format(locale(c), "%.1f ", volts) + unit(c, "V");
    }

    /** km/h is км/год in Ukrainian, and so on. */
    static String unit(Context c, String unit) {
        switch (unit) {
            case "V": return c.getString(R.string.u_volt);
            case "km/h": return c.getString(R.string.u_kmh);
            case "/min": return c.getString(R.string.u_rpm);
            case "kPa": return c.getString(R.string.u_kpa);
            case "g/s": return c.getString(R.string.u_gs);
            case "l/h": return c.getString(R.string.u_lh);
            case "s": return c.getString(R.string.u_s);
            case "min": return c.getString(R.string.u_min);
            case "km": return c.getString(R.string.u_km);
            case "Nm": return c.getString(R.string.u_nm);
            default: return unit;
        }
    }

    static String when(Context c, long time) {
        // In the language of c, which isn't always the app's: a report can have its own
        Locale locale = locale(c);
        String pattern = DateFormat.getBestDateTimePattern(locale, DateFormat.is24HourFormat(c) ? "EEEdMMMHHmm" : "EEEdMMMhmma");
        return new SimpleDateFormat(pattern, locale).format(new Date(time));
    }

    static TextView text(Context c, CharSequence text, float size, int color) {
        TextView view = new TextView(c);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(c.getColor(color));
        view.setLineSpacing(0, 1.12f);
        return view;
    }

    static TextView body(Context c, CharSequence text) {
        return text(c, text, 18, R.color.ink);
    }

    static TextView quiet(Context c, CharSequence text) {
        return text(c, text, 16, R.color.quiet);
    }

    static TextView bold(Context c, CharSequence text, float size) {
        TextView view = text(c, text, size, R.color.ink);
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return view;
    }

    /** Above a group of things. For TalkBack it's a heading. */
    static TextView heading(Context c, int text) {
        TextView view = bold(c, c.getString(text), 20);
        if (android.os.Build.VERSION.SDK_INT >= 28) view.setAccessibilityHeading(true);
        return view;
    }

    static LinearLayout column(Context c) {
        LinearLayout column = new LinearLayout(c);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    static LinearLayout row(Context c) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    static GradientDrawable shape(Context c, int color, float radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(c.getColor(color));
        shape.setCornerRadius(dp(c, radius));
        return shape;
    }

    static LinearLayout card(Context c) {
        LinearLayout card = column(c);
        card.setBackground(shape(c, R.color.card, 20));
        int pad = dp(c, 18);
        card.setPadding(pad, pad, pad, pad);
        return card;
    }

    /** Makes anything a thing to tap. */
    static void tap(View view, Runnable what) {
        Context c = view.getContext();
        view.setForeground(new RippleDrawable(ColorStateList.valueOf(c.getColor(R.color.ripple)), null, shape(c, R.color.card, 20)));
        view.setOnClickListener(v -> what.run());
        view.setFocusable(true);
    }

    static Button button(Context c, int text, boolean important, Runnable what) {
        Button button = new Button(c);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(19);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setTextColor(c.getColor(important ? R.color.on_accent : R.color.accent));
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(c.getColor(R.color.ripple)),
                shape(c, important ? R.color.accent : R.color.accent_soft, 18), null));
        button.setStateListAnimator(null);
        button.setMinHeight(dp(c, 62));
        button.setPadding(dp(c, 18), dp(c, 12), dp(c, 18), dp(c, 12));
        button.setOnClickListener(v -> what.run());
        return button;
    }

    static ImageView icon(Context c, int drawable, int color, int size) {
        ImageView icon = new ImageView(c);
        icon.setImageResource(drawable);
        icon.setImageTintList(ColorStateList.valueOf(c.getColor(color)));
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(c, size), dp(c, size)));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return icon;
    }

    /** Adds something below the rest, with some space above it. */
    static <T extends View> T add(ViewGroup parent, T view, int above) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(parent.getContext(), above);
        parent.addView(view, params);
        return view;
    }

    /** Something with a sign in front, that leads somewhere. */
    static LinearLayout entry(Context c, int icon, int tint, CharSequence title, CharSequence below, Runnable what) {
        LinearLayout card = row(c);
        card.setBackground(shape(c, R.color.card, 20));
        int pad = dp(c, 18);
        card.setPadding(pad, pad, dp(c, 12), pad);
        card.setMinimumHeight(dp(c, 72));
        if (icon != 0) card.addView(icon(c, icon, tint, 30));
        LinearLayout words = column(c);
        words.addView(bold(c, title, 18));
        if (below != null && below.length() > 0) add(words, quiet(c, below), 3);
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        wide.setMarginStart(icon != 0 ? dp(c, 16) : 0);
        card.addView(words, wide);
        if (what != null) {
            card.addView(icon(c, R.drawable.ic_next, R.color.quiet, 24));
            tap(card, what);
        }
        return card;
    }

    /** A name on the left and a value on the right. On small screens or with large letters below each other. */
    static LinearLayout pair(Context c, CharSequence name, CharSequence value) {
        LinearLayout pair = row(c);
        pair.setPadding(0, dp(c, 7), 0, dp(c, 7));
        TextView left = text(c, name, 16, R.color.quiet), right = text(c, value, 17, R.color.ink);
        right.setGravity(Gravity.END);
        right.setTextIsSelectable(false);
        boolean below = c.getResources().getConfiguration().fontScale > 1.4f;
        if (below) {
            pair.setOrientation(LinearLayout.VERTICAL);
            pair.setGravity(Gravity.START);
            right.setGravity(Gravity.START);
            pair.addView(left);
            pair.addView(right);
        } else {
            pair.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            params.setMarginStart(dp(c, 12));
            pair.addView(right, params);
        }
        return pair;
    }
}
