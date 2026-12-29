package app.beeper.receiver;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Point;
import android.location.Location;
import android.view.MotionEvent;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.Projection;
import org.osmdroid.views.overlay.Overlay;
import java.util.function.Consumer;

/** Project the actual 300 ft boundary at the target's latitude, at any zoom. */
final class TargetOverlay extends Overlay {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Point point = new Point();
    private final float dp;
    private final Consumer<GeoPoint> drop;
    private final Path pin = new Path();
    private final DashPathEffect dashes;
    GeoPoint target;
    Location fix;
    boolean live;

    TargetOverlay(float density, Consumer<GeoPoint> drop) {
        this.dp = density;
        this.drop = drop;
        dashes = new DashPathEffect(new float[]{5 * dp, 3 * dp}, 0);
        pin.moveTo(0, 0);
        pin.cubicTo(-2, -6, -16, -17, -16, -26);
        pin.arcTo(-16, -42, 16, -10, 180, 180, false);
        pin.cubicTo(16, -17, 2, -6, 0, 0);
        pin.close();
    }

    @Override public boolean onSingleTapConfirmed(MotionEvent e, MapView view) {
        drop.accept((GeoPoint) view.getProjection().fromPixels((int)e.getX(), (int)e.getY()));
        return true;
    }

    @Override public void draw(Canvas c, Projection p) {
        if (target != null) {
            p.toPixels(target, point);
            float radius = p.metersToPixels((float)(Signal.RADIUS_FEET * Signal.METERS_PER_FOOT),
                    target.getLatitude(), p.getZoomLevel());
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(live ? 0x38ff5b00 : 0x25ff5b00);
            c.drawCircle(point.x, point.y, radius, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.8f * dp);
            paint.setColor(0xffd7510b);
            if (!live) paint.setPathEffect(dashes);
            c.drawCircle(point.x, point.y, radius, paint);
            paint.setPathEffect(null);
            c.save();
            c.translate(point.x, point.y);
            c.scale(dp, dp);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x50201911);
            c.drawOval(-9, -3, 9, 3, paint);
            c.translate(0, -1);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(5);
            paint.setColor(0xfffaf3df);
            c.drawPath(pin, paint);
            paint.setStrokeWidth(2.6f);
            paint.setColor(0xff2b2119);
            c.drawPath(pin, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xffff6b1e);
            c.drawPath(pin, paint);
            paint.setColor(0xff30221b);
            c.drawCircle(0, -26, 6.8f, paint);
            c.restore();
        } else {
            c.save();
            c.translate(p.getScreenCenterX(), p.getScreenCenterY());
            c.scale(dp, dp);
            paint.setStyle(Paint.Style.STROKE);
            for (int pass = 0; pass < 2; pass++) {
                paint.setColor(pass == 0 ? 0xfff9f4de : 0xff332f26);
                paint.setStrokeWidth(pass == 0 ? 4 : 2);
                c.drawCircle(0, 0, 12, paint);
                for (int i = 0; i < 4; i++) {
                    c.drawLine(0, -19, 0, -7, paint);
                    c.rotate(90);
                }
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xffff6014);
            c.drawCircle(0, 0, 3.5f, paint);
            c.restore();
        }

        if (fix != null) {
            GeoPoint here = new GeoPoint(fix.getLatitude(), fix.getLongitude());
            p.toPixels(here, point);
            float radius = p.metersToPixels(fix.getAccuracy(), here.getLatitude(), p.getZoomLevel());
            paint.setColor(0x262576ed);
            c.drawCircle(point.x, point.y, radius, paint);
            paint.setColor(0xfff9f9f4);
            c.drawCircle(point.x, point.y, 9 * dp, paint);
            paint.setColor(0xff2073da);
            c.drawCircle(point.x, point.y, 6.5f * dp, paint);
        }
    }
}
