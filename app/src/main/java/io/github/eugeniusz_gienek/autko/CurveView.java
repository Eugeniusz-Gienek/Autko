package io.github.eugeniusz_gienek.autko;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import io.github.eugeniusz_gienek.autko.car.StartResult;

import java.util.Locale;

/** The voltage while the engine was started. A mechanic sees more in that than in any number. */
final class CurveView extends View {
    private static final int LOW = 6, HIGH = 15;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final StartResult test;

    CurveView(Context context, StartResult test) {
        super(context);
        this.test = test;
        // The numbers below it say the same
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onMeasure(int width, int height) {
        setMeasuredDimension(MeasureSpec.getSize(width), Look.dp(getContext(), 170));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        Context c = getContext();
        float dp = Look.dp(c, 1), left = 38 * dp, bottom = getHeight() - 22 * dp, top = 8 * dp, right = getWidth() - 6 * dp;
        double seconds = Math.max(1, test.curve.get(test.curve.size() - 1)[0]);
        Locale locale = Look.locale(c);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setTextSize(12 * getResources().getDisplayMetrics().scaledDensity);
        for (int volts = 8; volts <= 14; volts += 2) {
            float y = y(volts, top, bottom);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp);
            paint.setColor(c.getColor(R.color.cabin_middle));
            canvas.drawLine(left, y, right, y, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(c.getColor(R.color.quiet));
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(volts == 14 ? volts + " " + Look.unit(c, "V") : String.valueOf(volts), left - 6 * dp, y + paint.getTextSize() * 0.36f, paint);
        }
        // About five marks, on whole seconds
        int step = (int) Math.max(1, Math.ceil(seconds / 5));
        for (int second = 0; second <= seconds; second += step) {
            float x = left + (float) (second / seconds) * (right - left);
            paint.setTextAlign(second == 0 ? Paint.Align.LEFT : x > right - 12 * dp ? Paint.Align.RIGHT : Paint.Align.CENTER);
            canvas.drawText(String.format(locale, "%d", second) + (second == 0 ? " " + Look.unit(c, "s") : ""), x, getHeight() - 4 * dp, paint);
        }
        path.rewind();
        for (double[] point : test.curve) {
            float x = left + (float) (point[0] / seconds) * (right - left), y = y(point[1], top, bottom);
            if (path.isEmpty()) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.5f * dp);
        paint.setColor(c.getColor(R.color.accent));
        canvas.drawPath(path, paint);
    }

    private static float y(double volts, float top, float bottom) {
        return bottom - (float) ((Math.max(LOW, Math.min(HIGH, volts)) - LOW) / (HIGH - LOW)) * (bottom - top);
    }
}
