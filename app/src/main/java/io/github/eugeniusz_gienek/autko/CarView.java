package io.github.eugeniusz_gienek.autko;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

import io.github.eugeniusz_gienek.autko.car.Level;

/** The little car. Its face says how things are, and so do the color and the sign beside it. */
final class CarView extends View {
    private static final float WIDE = 240, HIGH = 170;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    /** null: it doesn't know yet. */
    private Level level;
    private boolean searching, thinking, asleep;
    private ValueAnimator clock;

    CarView(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void show(Level level, boolean searching, boolean thinking, boolean asleep) {
        this.level = level;
        this.searching = searching;
        this.thinking = thinking;
        this.asleep = asleep;
        move();
        invalidate();
    }

    private void move() {
        boolean needed = (searching || thinking) && isAttachedToWindow() && ValueAnimator.areAnimatorsEnabled();
        if (needed && clock == null) {
            clock = ValueAnimator.ofFloat(0, 1);
            clock.setDuration(2000);
            clock.setInterpolator(null);
            clock.setRepeatCount(ValueAnimator.INFINITE);
            clock.addUpdateListener(a -> invalidate());
            clock.start();
        } else if (!needed && clock != null) {
            clock.cancel();
            clock = null;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        move();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (clock != null) clock.cancel();
        clock = null;
    }

    @Override
    protected void onMeasure(int width, int height) {
        int wide = MeasureSpec.getSize(width);
        int high = Math.min(Look.dp(getContext(), 190), Math.round(wide * HIGH / WIDE));
        setMeasuredDimension(wide, high);
    }

    private void fill(int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(getContext().getColor(color));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float scale = Math.min(getWidth() / WIDE, getHeight() / HIGH);
        canvas.save();
        canvas.translate((getWidth() - WIDE * scale) / 2, (getHeight() - HIGH * scale) / 2);
        canvas.scale(scale, scale);
        float now = clock == null ? 0.35f : (float) clock.getAnimatedValue();
        int body = level == null ? asleep ? R.color.car_asleep : R.color.car : Look.color(level);

        if (searching) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3.5f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < 3; i++) {
                float at = (now + i / 3f) % 1;
                paint.setColor(getContext().getColor(R.color.car));
                paint.setAlpha((int) (200 * (1 - at)));
                // As far as there's room above the roof
                float radius = 9 + 22 * at;
                rect.set(120 - radius, 34 - radius, 120 + radius, 34 + radius);
                canvas.drawArc(rect, 225, 90, false, paint);
            }
        }
        // Shadow, wheels, mirrors
        fill(R.color.car_shadow);
        canvas.drawOval(30, 142, 210, 160, paint);
        fill(R.color.car_wheel);
        canvas.drawRoundRect(46, 112, 74, 152, 9, 9, paint);
        canvas.drawRoundRect(166, 112, 194, 152, 9, 9, paint);
        fill(body);
        canvas.drawRoundRect(24, 72, 46, 86, 7, 7, paint);
        canvas.drawRoundRect(194, 72, 216, 86, 7, 7, paint);
        // Roof and windscreen
        path.rewind();
        path.moveTo(56, 88);
        path.lineTo(74, 45);
        path.quadTo(78, 35, 90, 35);
        path.lineTo(150, 35);
        path.quadTo(162, 35, 166, 45);
        path.lineTo(184, 88);
        path.close();
        canvas.drawPath(path, paint);
        fill(R.color.car_glass);
        path.rewind();
        path.moveTo(71, 78);
        path.lineTo(83, 49);
        path.quadTo(85, 44, 91, 44);
        path.lineTo(149, 44);
        path.quadTo(155, 44, 157, 49);
        path.lineTo(169, 78);
        path.close();
        canvas.drawPath(path, paint);
        // The front
        fill(body);
        canvas.drawRoundRect(36, 74, 204, 138, 24, 24, paint);
        fill(R.color.car_dark);
        canvas.drawRoundRect(52, 127, 188, 138, 5, 5, paint);

        // The lights are its eyes
        float look = thinking ? (float) Math.sin(now * 2 * Math.PI) * 5 : 0;
        for (int x : new int[] {68, 172}) {
            if (asleep && level == null) {
                line(canvas, R.color.car_light, 4.5f);
                rect.set(x - 11, 92, x + 11, 108);
                canvas.drawArc(rect, 20, 140, false, paint);
                continue;
            }
            fill(R.color.car_light);
            canvas.drawCircle(x, 101, 14, paint);
            fill(R.color.car_dark);
            canvas.drawCircle(x + look, 102, 6.5f, paint);
        }
        // Worried brows, if there's a reason
        if (level == Level.SOON || level == Level.STOP) {
            line(canvas, R.color.car_dark, 4.5f);
            canvas.drawLine(55, 86, 80, 80, paint);
            canvas.drawLine(185, 86, 160, 80, paint);
        }
        // And the grille is the mouth
        float bend = level == null ? asleep ? 0 : 7 : level == Level.FINE ? 17 : level == Level.LATER ? 6 : level == Level.SOON ? -5 : -14;
        float base = 111 - bend / 3;
        line(canvas, R.color.car_light, 5);
        path.rewind();
        path.moveTo(99, base);
        path.quadTo(120, base + bend, 141, base);
        canvas.drawPath(path, paint);

        if (level != null) sign(canvas);
        canvas.restore();
    }

    private void line(Canvas canvas, int color, float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(width);
        paint.setColor(getContext().getColor(color));
    }

    /** Not everybody sees the colors, so there's a sign with a shape of its own as well. */
    private void sign(Canvas canvas) {
        fill(R.color.card);
        canvas.drawCircle(198, 42, 27, paint);
        fill(Look.color(level));
        canvas.drawCircle(198, 42, 23, paint);
        line(canvas, R.color.card, 5.5f);
        if (level == Level.FINE) {
            path.rewind();
            path.moveTo(187.5f, 43);
            path.lineTo(195, 50.5f);
            path.lineTo(209, 35);
            canvas.drawPath(path, paint);
        } else if (level == Level.STOP) {
            canvas.drawLine(190, 34, 206, 50, paint);
            canvas.drawLine(206, 34, 190, 50, paint);
        } else if (level == Level.SOON) {
            canvas.drawLine(198, 30, 198, 44, paint);
            canvas.drawPoint(198, 53, paint);
        } else {
            canvas.drawLine(198, 40, 198, 53, paint);
            canvas.drawPoint(198, 31, paint);
        }
    }
}
