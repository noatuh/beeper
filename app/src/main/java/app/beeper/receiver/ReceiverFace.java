package app.beeper.receiver;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;

/** The map-free receiver face gives away only the rhythm of the signal. */
final class ReceiverFace extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface face = Typeface.create("sans-serif-condensed", Typeface.BOLD);
    private long lastBeat = -1000;
    private final Shader shell = new LinearGradient(0, 0, 360, 250,
            new int[]{0xff42423e,0xff30312e,0xff222321}, null, Shader.TileMode.CLAMP);
    private final Shader bezel = new LinearGradient(0,-29,0,29,
            new int[]{0xffc5bfb0,0xff686861,0xff21231f,0xff706c61}, null, Shader.TileMode.CLAMP);
    private final Shader off = new RadialGradient(-5,-8,27,0xffc13a23,0xff480700, Shader.TileMode.CLAMP);
    private final Shader on = new RadialGradient(-2,-3,24,0xfffff6b2,0xffff2300, Shader.TileMode.CLAMP);
    private final Shader halo = new RadialGradient(0,0,75,0xffff4116,0x00ff2a00, Shader.TileMode.CLAMP);

    ReceiverFace(Context context) {
        super(context);
        setContentDescription("Receiver lamp and speaker");
    }

    void flash() {
        lastBeat = SystemClock.uptimeMillis();
        invalidate();
        postInvalidateDelayed(95);
    }

    private void screw(Canvas c, float x, float y, int angle) {
        c.save();
        c.translate(x, y);
        p.setColor(0xff63645e);
        c.drawCircle(0, 1, 8, p);
        p.setColor(0xff121310);
        c.drawCircle(0, 0, 8, p);
        p.setColor(0xff676761);
        c.drawCircle(0, -.5f, 6, p);
        c.rotate(angle);
        p.setColor(0xff212220);
        c.drawRoundRect(-5.5f, -1.25f, 5.5f, 1.25f, .8f, .8f, p);
        c.restore();
    }

    @Override protected void onDraw(Canvas c) {
        float scale = Math.min(getWidth()/358f, getHeight()/350f);
        c.translate((getWidth()-358*scale)/2, (getHeight()-350*scale)/2);
        c.scale(scale, scale);
        p.setColor(0xff090a09);
        c.drawRoundRect(5, 4, 353, 349, 22, 22, p);
        p.setColor(0xff63645e);
        c.drawRoundRect(7, 6, 351, 345, 20, 20, p);
        p.setShader(shell);
        c.drawRoundRect(7, 8, 351, 345, 20, 20, p);
        p.setShader(null);
        screw(c, 31, 32, 36);
        screw(c, 327, 32, -24);
        screw(c, 31, 320, -30);
        screw(c, 327, 320, 60);

        for (int i = 0; i < 10; i++) {
            int top = 140 + i*15;
            p.setColor(0xff53544e);
            c.drawRoundRect(48, top+2, 310, top+10, 5, 5, p);
            p.setColor(0xff10110e);
            c.drawRoundRect(48, top, 310, top+9, 5, 5, p);
            p.setColor(0xff060705);
            c.drawRoundRect(48, top, 310, top+5, 3, 3, p);
        }
        p.setColor(0xffc9c6b9);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(face);
        p.setTextSize(12);
        p.setLetterSpacing(.22f);
        c.drawText("SIGNAL", 179, 116, p);
        c.translate(179, 64);
        p.setColor(0xff151613);
        c.drawCircle(0, 1, 32, p);
        p.setShader(bezel);
        c.drawCircle(0, 0, 30, p);
        p.setShader(null);
        p.setColor(0xff130c0b);
        c.drawCircle(0, 0, 24, p);
        boolean lit = SystemClock.uptimeMillis() - lastBeat < 90;
        if (lit) {
            p.setShader(halo);
            c.drawCircle(0,0,75,p);
        }
        p.setShader(lit ? on : off);
        c.drawCircle(0, 0, 21, p);
        p.setShader(null);
        p.setColor(0x80ffdebb);
        c.drawOval(-11, -15, 2, -10, p);
    }
}
