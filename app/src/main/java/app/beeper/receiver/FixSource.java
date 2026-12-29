package app.beeper.receiver;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.util.function.Consumer;

/** Used for one-shot map centering and for continuous foreground tracking. */
final class FixSource implements LocationListener, AutoCloseable {
    private final LocationManager manager;
    private final Handler timer = new Handler(Looper.getMainLooper());
    private final Consumer<Location> listener;
    private Location last;
    private boolean listening;

    FixSource(Context context, Consumer<Location> listener) {
        manager = context.getSystemService(LocationManager.class);
        this.listener = listener;
    }

    static boolean permitted(Context context) {
        return context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    static long timestamp(Location fix) {
        return fix.getElapsedRealtimeNanos() / 1_000_000;
    }

    static boolean usable(Location fix) {
        return fix != null && Signal.reliable(SystemClock.elapsedRealtime() - timestamp(fix),
                fix.getAccuracy());
    }

    static double feet(Location fix, double lat, double lon) {
        float[] meters = new float[1];
        Location.distanceBetween(fix.getLatitude(), fix.getLongitude(), lat, lon, meters);
        return meters[0] / Signal.METERS_PER_FOOT;
    }

    boolean enabled() {
        return manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
                || manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
    }

    @SuppressLint("MissingPermission") // Both callers check precise location first.
    void start() {
        listening = true;
        for (String provider : new String[]{ LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER }) {
            if (manager.getAllProviders().contains(provider)) {
                manager.requestLocationUpdates(provider, 1000, 0, this, Looper.getMainLooper());
            }
        }
    }

    @Override public void onLocationChanged(Location fix) {
        if (!listening) return;
        long age = SystemClock.elapsedRealtime() - timestamp(fix);
        if (age < 0 || age >= Signal.STALE_MS) return;
        // A network estimate should not displace a better recent satellite fix.
        if (last != null) {
            long delta = timestamp(fix) - timestamp(last);
            if (delta < 0) return;
            if (delta < 5_000 && usable(last) && !LocationManager.GPS_PROVIDER.equals(fix.getProvider())
                    && (!usable(fix) || fix.getAccuracy() > last.getAccuracy() * 1.5)) return;
        }
        last = fix;
        timer.removeCallbacksAndMessages(null);
        timer.postDelayed(this::clear, Signal.STALE_MS - age);
        listener.accept(fix);
    }

    private void clear() {
        last = null;
        if (listening) listener.accept(null);
    }

    @Override public void onProviderDisabled(String provider) {
        if (!enabled() || (last != null && provider.equals(last.getProvider()))) clear();
    }
    @Override public void onProviderEnabled(String provider) {
        if (last == null) clear();
    }
    @Override public void onStatusChanged(String provider, int status, Bundle extras) {}

    @Override public void close() {
        listening = false;
        timer.removeCallbacksAndMessages(null);
        manager.removeUpdates(this);
        last = null;
    }
}
