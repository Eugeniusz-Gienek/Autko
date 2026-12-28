package io.github.eugeniusz_gienek.autko;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.View;

import io.github.eugeniusz_gienek.autko.car.Sockets;

/** The inside of a car, with arrows to where the socket may be. The numbers are the same as in the text below it. */
final class CabinView extends View {
    private static final float WIDE = 360, HIGH = 262;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Drawable cabin;
    private final Sockets.Answer answer;
    private final boolean mirrored;
    private ValueAnimator clock;

    CabinView(Context context, Sockets.Answer answer, boolean mirrored) {
        super(context);
        this.answer = answer;
        this.mirrored = mirrored;
        cabin = context.getDrawable(R.drawable.cabin);
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setTextAlign(Paint.Align.CENTER);
        // The text below says the same
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        clock = ValueAnimator.ofFloat(0, 1);
        clock.setDuration(1600);
        clock.setInterpolator(null);
        clock.setRepeatCount(ValueAnimator.INFINITE);
        clock.addUpdateListener(a -> invalidate());
        clock.start();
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
        setMeasuredDimension(wide, Math.min(Look.dp(getContext(), 360), Math.round(wide * HIGH / WIDE)));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float scale = Math.min(getWidth() / WIDE, getHeight() / HIGH);
        canvas.save();
        canvas.translate((getWidth() - WIDE * scale) / 2, (getHeight() - HIGH * scale) / 2);
        canvas.scale(scale, scale);
        canvas.save();
        if (mirrored) canvas.scale(-1, 1, WIDE / 2, 0);
        cabin.setBounds(0, 0, (int) WIDE, (int) HIGH);
        cabin.draw(canvas);
        canvas.restore();
        int number = answer.likely.size() + answer.others.size();
        // The important ones on top
        for (int i = answer.others.size() - 1; i >= 0; i--) arrow(canvas, answer.others.get(i), number--, false);
        for (int i = answer.likely.size() - 1; i >= 0; i--) arrow(canvas, answer.likely.get(i), number--, true);
        canvas.restore();
    }

    private void arrow(Canvas canvas, Sockets.Place place, int number, boolean likely) {
        // Where the number is, and where the arrow points
        float x, y, toX, toY;
        switch (place) {
            case DOOR: x = toX = 34; y = 184; toY = 136; break;
            case WHEEL: x = toX = 86; y = 184; toY = 136; break;
            case MIDDLE: x = toX = 146; y = 184; toY = 136; break;
            case CONSOLE: x = 258; y = 158; toX = 214; toY = 119; break;
            case SEATS: x = 264; y = 228; toX = 208; toY = 228; break;
            default: x = toX = 304; y = 184; toY = 128;
        }
        if (mirrored) {
            x = WIDE - x;
            toX = WIDE - toX;
        }
        int color = getContext().getColor(likely ? R.color.soon : R.color.quiet), on = getContext().getColor(R.color.card);
        float radius = likely ? 17 : 12;
        float length = (float) Math.hypot(toX - x, toY - y), dx = (toX - x) / length, dy = (toY - y) / length;
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        if (likely && clock != null) {
            float now = (float) clock.getAnimatedValue();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            paint.setAlpha((int) (110 * (1 - now)));
            canvas.drawCircle(toX, toY, 5 + 15 * now, paint);
        }
        // First everything a bit larger in the background's color, so that it stands out from the car
        for (int layer = 0; layer < 2; layer++) {
            float more = layer == 0 ? 4 : 0;
            paint.setColor(layer == 0 ? on : color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth((likely ? 6 : 3.5f) + more);
            canvas.drawLine(x, y, toX - dx * 5, toY - dy * 5, paint);
            float head = likely ? 11 : 8;
            path.rewind();
            path.moveTo(toX - dx * head - dy * head * 0.8f, toY - dy * head + dx * head * 0.8f);
            path.lineTo(toX, toY);
            path.lineTo(toX - dx * head + dy * head * 0.8f, toY - dy * head - dx * head * 0.8f);
            canvas.drawPath(path, paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(x, y, radius + more / 2, paint);
        }
        paint.setColor(on);
        paint.setTextSize(likely ? 21 : 14);
        canvas.drawText(String.valueOf(number), x, y + paint.getTextSize() * 0.36f, paint);
    }
}
