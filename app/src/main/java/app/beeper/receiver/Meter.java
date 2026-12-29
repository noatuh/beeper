package app.beeper.receiver;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;

import java.util.Locale;

/** Recessed smoked glass, seven-segment distance and a calibrated proximity meter. */
final class Meter extends View {
    private static final int[] DIGITS = {63,6,91,79,102,109,125,7,127,111};
    private static final int AMBER = 0xffffa446;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface label = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final Path segment = new Path();
    private final float dp = getResources().getDisplayMetrics().density;
    private String digits = "---", unit = "FT";
    private int bars;
    private long lastPulse = -1000;
    private Shader glass;

    Meter(Context context) {
        super(context);
        segment.moveTo(0, 0);
        segment.lineTo(2.2f, -2.2f);
        segment.lineTo(17.8f, -2.2f);
        segment.lineTo(20, 0);
        segment.lineTo(17.8f, 2.2f);
        segment.lineTo(2.2f, 2.2f);
        segment.close();
    }

    void setFeet(double distance) {
        boolean miles = distance >= 1000;
        String value = "---";
        if (Double.isFinite(distance)) {
            if (!miles) value = String.format(Locale.US, "%3d", Math.round(distance));
            else if (distance < 5280 * 10) value = String.format(Locale.US, "%.2f", distance / 5280);
            else if (distance < 5280 * 100) value = String.format(Locale.US, "%.1f", distance / 5280);
            else value = Long.toString(Math.round(distance / 5280));
        }
        digits = value;
        unit = miles ? "MI" : "FT";
        bars = Signal.inRange(distance) ? 1 + (int)Math.round(13 * (1 - distance / Signal.RADIUS_FEET)) : 0;
        setContentDescription("Distance " + (digits.equals("---") ? "unknown" : value.trim()
                + (miles ? " miles" : " feet")) + ", signal " + bars + " of 14");
        invalidate();
    }

    void flash() {
        lastPulse = SystemClock.uptimeMillis();
        invalidate();
        postInvalidateDelayed(95);
    }

    private void text(Canvas c, String s, float x, float y, float size, int ink) {
        paint.setColor(ink);
        paint.setTypeface(label);
        paint.setTextSize(size);
        paint.setLetterSpacing(.12f);
        c.drawText(s, x, y, paint);
    }

    private void digit(Canvas c, char ch, float x, float y, float scale) {
        int bits = ch == '-' ? 64 : ch == ' ' ? 0 : DIGITS[ch - '0'];
        c.save();
        c.translate(x, y);
        c.scale(scale, scale);
        c.skew(-.06f, 0);
        for (int i = 0; i < 7; i++) {
            paint.setColor((bits & (1 << i)) == 0 ? 0xff2b241c : AMBER);
            c.save();
            switch (i) {
                case 0 -> c.translate(1, 0);
                case 1 -> { c.translate(22, 1); c.rotate(90); }
                case 2 -> { c.translate(22, 23); c.rotate(90); }
                case 3 -> c.translate(1, 44);
                case 4 -> { c.translate(0, 23); c.rotate(90); }
                case 5 -> { c.translate(0, 1); c.rotate(90); }
                case 6 -> c.translate(1, 22);
            }
            c.drawPath(segment, paint);
            c.restore();
        }
        c.restore();
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        glass = new LinearGradient(0, 0, 0, h / dp,
                new int[]{0xff050605, 0xff181711, 0xff11120e}, new float[]{0,.28f,1}, Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth()/dp, h = getHeight()/dp;
        c.scale(dp, dp);
        paint.setColor(0xff555550);
        c.drawRoundRect(0, 1, w, h, 10, 10, paint);
        paint.setColor(0xff080907);
        c.drawRoundRect(0, 0, w, h-1, 10, 10, paint);
        paint.setShader(glass);
        c.drawRoundRect(3, 3, w-3, h-4, 8, 8, paint);
        paint.setShader(null);
        float split = w * .5f;
        paint.setColor(0xff38362b);
        c.drawRect(split, 16, split+1, h-17, paint);
        int muted = 0xffc0aa83;
        text(c, "DISTANCE", 17, 23, 10, muted);
        text(c, "SIGNAL", split+17, 23, 10, muted);
        int count = digits.replace(".", "").length();
        float scale = Math.min((h-46)/48, (split-56)/(count * 33));
        float x = 22;
        for (char v : digits.toCharArray()) {
            if (v == '.') {
                paint.setColor(AMBER);
                c.drawCircle(x-7*scale, h-19, 2.6f*scale, paint);
            } else {
                digit(c, v, x, h-19-44*scale, scale);
                x += 33*scale;
            }
        }
        text(c, unit, x+1, h-18, 14, AMBER);
        float start = split+18, end = w-16;
        float step = (end - start)/14;
        boolean lit = SystemClock.uptimeMillis() - lastPulse < 90;
        for (int i = 0; i < 14; i++) {
            float left = start+i*step;
            float top = h-29 - i*(h-62)/13;
            paint.setColor(i < bars ? (lit ? 0xffffd284 : 0xffff8b32) : 0xff40382a);
            c.drawRoundRect(left, top, left+step*.72f, h-19, 1, 1, paint);
            paint.setColor(0xff695d42);
            c.drawRect(left, h-15, left+step*.72f, h-13, paint);
        }
        paint.setColor(lit ? 0xffff7929 : 0xff4e3222);
        c.drawCircle(end-6, 19, 4.2f, paint);
    }
}
