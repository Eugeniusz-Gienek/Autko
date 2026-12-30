package io.github.eugeniusz_gienek.autko;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.text.format.DateFormat;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** One value over time: a point for each drive, or a line for one drive. Only one per graph, two scales in one picture help nobody. */
@SuppressLint("ViewConstructor") // It never comes from a layout file
final class GraphView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final double[] xs, ys;
    /** Points in time. Otherwise it's seconds from the beginning. */
    private final boolean dates;
    private final String unit;
    private final int digits;
    private double usualFrom = Double.NaN, usualTo = Double.NaN;
    private int marked, mark;
    private double least, most, step;
    private int touched = -1;
    private float down;

    /** @param span how much of the scale there is at least, so that nothing looks like a mountain that isn't one */
    GraphView(Context context, double[] xs, double[] ys, boolean dates, String unit, int digits, double span) {
        super(context);
        this.xs = xs;
        this.ys = ys;
        this.dates = dates;
        this.unit = unit;
        this.digits = digits;
        least = Double.POSITIVE_INFINITY;
        most = Double.NEGATIVE_INFINITY;
        for (double y : ys) {
            if (Double.isNaN(y)) continue;
            least = Math.min(least, y);
            most = Math.max(most, y);
        }
        double more = Math.max(0, span - (most - least)) / 2;
        step = nice((most - least + 2 * more) / 3);
        least = Math.floor((least - more) / step + 0.001) * step;
        most = Math.ceil((most + more) / step - 0.001) * step;
    }

    /** What's usual, as a band behind the line. */
    GraphView usual(double from, double to) {
        usualFrom = from;
        usualTo = to;
        return this;
    }

    /** The newest ones are what the words are about. */
    GraphView mark(int newest, int color) {
        marked = newest;
        mark = color;
        return this;
    }

    private static double nice(double wanted) {
        double ten = Math.pow(10, Math.floor(Math.log10(wanted)));
        for (double each : new double[] {1, 2, 5}) if (each * ten >= wanted * 0.999) return each * ten;
        return 10 * ten;
    }

    @Override
    protected void onMeasure(int width, int height) {
        setMeasuredDimension(MeasureSpec.getSize(width), Look.dp(getContext(), 150) + (int) (2.4f * letters()));
    }

    private float letters() {
        return 12 * getResources().getConfiguration().fontScale * getResources().getDisplayMetrics().density;
    }

    private float left() {
        paint.setTextSize(letters());
        return Math.max(paint.measureText(number(least, tick())), paint.measureText(number(most, tick()))) + 8 * getResources().getDisplayMetrics().density;
    }

    /** How many digits the scale needs. */
    private int tick() {
        return step >= 1 ? 0 : step >= 0.1 ? 1 : 2;
    }

    private String number(double value, int digits) {
        String text = String.format(Look.locale(getContext()), "%." + digits + "f", value);
        return text.matches("-0([.,]0+)?") ? text.substring(1) : text;
    }

    private float x(int i, float left, float right) {
        double first = xs[0], last = xs[xs.length - 1];
        return last == first ? (left + right) / 2 : left + (float) ((xs[i] - first) / (last - first)) * (right - left);
    }

    private float y(double value, float top, float bottom) {
        return bottom - (float) ((Math.max(least, Math.min(most, value)) - least) / (most - least)) * (bottom - top);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (xs.length == 0) return;
        Context c = getContext();
        float dp = getResources().getDisplayMetrics().density, letters = letters(), left = left(), right = getWidth() - 8 * dp, top = 1.6f * letters, bottom = getHeight() - 1.7f * letters;
        paint.setTextSize(letters);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStyle(Paint.Style.FILL);
        if (!Double.isNaN(usualFrom) && usualTo > least && usualFrom < most) {
            paint.setColor(c.getColor(R.color.fine_soft));
            canvas.drawRect(left, y(usualTo, top, bottom), right, y(usualFrom, top, bottom), paint);
        }
        paint.setStrokeWidth(dp);
        for (double value = least; value <= most + step / 2; value += step) {
            float at = y(value, top, bottom);
            paint.setColor(c.getColor(R.color.grid));
            canvas.drawLine(left, at, right, at, paint);
            paint.setColor(c.getColor(R.color.quiet));
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(number(value, tick()), left - 6 * dp, at + letters * 0.35f, paint);
        }
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(unit, 0, letters * 0.9f, paint);
        below(canvas, left, right);
        path.rewind();
        boolean pen = false;
        for (int i = 0; i < xs.length; i++) {
            if (Double.isNaN(ys[i])) {
                // Slow values are only there once a minute. That's no gap yet
                continue;
            }
            float x = x(i, left, right), y = y(ys[i], top, bottom);
            if (pen) path.lineTo(x, y);
            else path.moveTo(x, y);
            pen = true;
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2 * dp);
        paint.setColor(c.getColor(R.color.accent));
        canvas.drawPath(path, paint);
        paint.setStyle(Paint.Style.FILL);
        if (dates || xs.length == 1) {
            // With a ring, so that points that are close stay two
            for (int i = 0; i < xs.length; i++) {
                if (Double.isNaN(ys[i])) continue;
                float x = x(i, left, right), y = y(ys[i], top, bottom);
                paint.setColor(c.getColor(R.color.card));
                canvas.drawCircle(x, y, 5.5f * dp, paint);
                paint.setColor(c.getColor(i >= xs.length - marked ? mark : R.color.accent));
                canvas.drawCircle(x, y, 4 * dp, paint);
            }
        }
        if (touched >= 0) touched(canvas, left, right, top, bottom);
    }

    private void below(Canvas canvas, float left, float right) {
        float at = getHeight() - 0.3f * letters();
        if (dates) {
            paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(date(xs[0], false), left, at, paint);
            if (xs.length < 2 || date(xs[0], false).equals(date(xs[xs.length - 1], false))) return;
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(date(xs[xs.length - 1], false), right, at, paint);
            return;
        }
        double seconds = xs[xs.length - 1];
        boolean minutes = seconds >= 180;
        double whole = minutes ? seconds / 60 : seconds;
        int step = (int) Math.max(1, nice(whole / 4));
        for (int i = 0; i <= whole; i += step) {
            float x = left + (float) (i / Math.max(whole, 0.001)) * (right - left);
            paint.setTextAlign(i == 0 ? Paint.Align.LEFT : x > right - letters() ? Paint.Align.RIGHT : Paint.Align.CENTER);
            canvas.drawText(String.format(Look.locale(getContext()), "%d", i) + (i == 0 ? " " + Look.unit(getContext(), minutes ? "min" : "s") : ""), x, at, paint);
        }
    }

    private String date(double time, boolean clock) {
        Locale locale = Look.locale(getContext());
        String pattern = DateFormat.getBestDateTimePattern(locale, clock ? DateFormat.is24HourFormat(getContext()) ? "dMMMHHmm" : "dMMMhmma" : "dMMM");
        return new SimpleDateFormat(pattern, locale).format(new Date((long) time));
    }

    /** What a finger is on: the number, and when that was. */
    private void touched(Canvas canvas, float left, float right, float top, float bottom) {
        float dp = getResources().getDisplayMetrics().density, x = x(touched, left, right), y = y(ys[touched], top, bottom);
        paint.setColor(getContext().getColor(R.color.quiet));
        paint.setStrokeWidth(dp);
        canvas.drawLine(x, top, x, bottom, paint);
        paint.setColor(getContext().getColor(R.color.card));
        canvas.drawCircle(x, y, 7 * dp, paint);
        paint.setColor(getContext().getColor(R.color.accent));
        canvas.drawCircle(x, y, 5 * dp, paint);
        String when = dates ? date(xs[touched], true)
                : String.format(Look.locale(getContext()), "%d:%02d", (int) xs[touched] / 60, (int) xs[touched] % 60) + " " + Look.unit(getContext(), "min");
        paint.setColor(getContext().getColor(R.color.ink));
        paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(number(ys[touched], digits) + (unit.isEmpty() ? "" : " " + unit) + "  ·  " + when, right, letters() * 0.9f, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (xs.length == 0) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: down = event.getX(); break;
            case MotionEvent.ACTION_MOVE:
                // Sideways it's about the graph, up and down it's about the page
                if (Math.abs(event.getX() - down) > ViewConfiguration.get(getContext()).getScaledTouchSlop()) getParent().requestDisallowInterceptTouchEvent(true);
                break;
            case MotionEvent.ACTION_UP: performClick(); return true;
            default: return true;
        }
        float left = left(), right = getWidth() - 8 * getResources().getDisplayMetrics().density;
        int nearest = -1;
        for (int i = 0; i < xs.length; i++) {
            if (!Double.isNaN(ys[i]) && (nearest < 0 || Math.abs(x(i, left, right) - event.getX()) < Math.abs(x(nearest, left, right) - event.getX()))) nearest = i;
        }
        touched = nearest;
        invalidate();
        return true;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
