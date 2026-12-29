package app.beeper.receiver;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.location.Location;
import android.media.AudioManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.widget.Toast;

import org.osmdroid.api.IGeoPoint;
import org.osmdroid.util.GeoPoint;

import java.util.Locale;

public final class MainActivity extends Activity implements ReceiverService.Listener {
    private static final int LOCATE = 10, TRACK = 11, NOTIFY = 12;
    private final Handler timer = new Handler(Looper.getMainLooper());
    private SharedPreferences settings;
    private Console ui;
    private ReceiverService service;
    private FixSource finder;
    private PulsePlayer test;
    private long testStart;
    private boolean hidden, locating, starting, bound;
    private Toast toast;
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ((ReceiverService.LocalBinder)binder).service();
            service.observe(MainActivity.this);
            changed();
        }

        @Override public void onServiceDisconnected(ComponentName name) {
            service = null;
            changed();
        }
    };

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        settings = getSharedPreferences("receiver", MODE_PRIVATE);
        ui = new Console(this);
        finder = new FixSource(this, this::found);
        if (settings.contains("lat")) {
            ui.overlay.target = new GeoPoint(Double.longBitsToDouble(settings.getLong("lat", 0)),
                    Double.longBitsToDouble(settings.getLong("lon", 0)));
        }
        GeoPoint initial = ui.overlay.target;
        double zoom = initial == null ? 14 : pinZoom(initial);
        if (initial == null) initial = new GeoPoint(30.2644, -97.7476);
        if (saved != null) {
            initial = new GeoPoint(saved.getDouble("centerLat"), saved.getDouble("centerLon"));
            zoom = saved.getDouble("zoom");
            hidden = saved.getBoolean("hidden");
        }
        ui.map.getController().setZoom(zoom);
        ui.map.getController().setCenter(initial);
        setContentView(ui);
        render();
    }

    @Override protected void onStart() {
        super.onStart();
        bound = bindService(new Intent(this, ReceiverService.class), connection, BIND_AUTO_CREATE);
    }

    @Override protected void onResume() {
        super.onResume();
        ui.map.onResume();
        render();
    }

    @Override protected void onPause() {
        ui.map.onPause();
        super.onPause();
    }

    @Override protected void onStop() {
        stopTest();
        cancelLocate();
        timer.removeCallbacksAndMessages(null);
        if (service != null) service.observe(null);
        if (bound) unbindService(connection);
        bound = false;
        service = null;
        super.onStop();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        IGeoPoint center = ui.map.getMapCenter();
        out.putDouble("centerLat", center.getLatitude());
        out.putDouble("centerLon", center.getLongitude());
        out.putDouble("zoom", ui.map.getZoomLevelDouble());
        out.putBoolean("hidden", hidden && active());
    }

    private boolean active() { return service != null && service.active(); }

    @Override public void changed() {
        starting = false;
        if (!active()) hidden = false;
        ui.overlay.fix = active() ? service.location() : null;
        if (active() && locating && FixSource.usable(service.location())) found(service.location());
        render();
    }

    @Override public void beat() { ui.beat(); }

    void message(String text) {
        if (toast != null) toast.cancel();
        toast = Toast.makeText(this, text, Toast.LENGTH_SHORT);
        toast.show();
    }

    private void render() {
        boolean demo = test != null;
        double feet = Double.NaN;
        GeoPoint pin = ui.overlay.target;
        String state, hint;
        if (demo) {
            feet = Signal.demoFeet(SystemClock.elapsedRealtime() - testStart);
            state = "SOUND TEST";
            hint = "Simulating an approach from 300 ft";
        } else if (active()) {
            feet = service.distance();
            Location fix = service.location();
            if (!service.locationEnabled()) {
                state = "GPS OFF";
                hint = "Turn on Location in Android settings";
            } else if (fix == null || !Double.isFinite(feet)) {
                state = "FINDING GPS";
                hint = fix == null ? "Waiting for GPS. Try moving outdoors." : "Waiting for a more precise GPS fix";
            } else {
                state = hidden ? "TRACKING" : Signal.inRange(feet) ? "IN RANGE" : "OUT OF RANGE";
                hint = hidden ? "Follow the beeps" : "GPS  ±" + Math.round(fix.getAccuracy()/Signal.METERS_PER_FOOT)
                        + " ft     •     " + (Signal.inRange(feet) ? "Signal detected" : "Silent beyond 300 ft");
            }
        } else if (pin == null) {
            state = "STANDBY";
            hint = "Tap the map or drop a pin at the crosshair";
        } else {
            state = "PIN SET";
            hint = String.format(Locale.US, "%.5f° %s    %.5f° %s", Math.abs(pin.getLatitude()),
                    pin.getLatitude() < 0 ? "S" : "N", Math.abs(pin.getLongitude()), pin.getLongitude() < 0 ? "W" : "E");
        }
        if (locating) hint = "Finding your location…";
        if ((demo || active()) && getSystemService(AudioManager.class).getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
            hint = "Media volume is muted";
        }
        ui.update(active(), demo, hidden && (active() || demo), locating, state, hint, feet);
    }

    void place(GeoPoint point) {
        if (active() || starting || service == null) {
            message("Stop tracking before moving the pin");
            return;
        }
        if (test != null) return;
        cancelLocate();
        ui.overlay.target = point;
        settings.edit().putLong("lat", Double.doubleToLongBits(point.getLatitude()))
                .putLong("lon", Double.doubleToLongBits(point.getLongitude())).apply();
        ui.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        render();
    }

    void clear() {
        if (active() || starting || service == null) return;
        ui.overlay.target = null;
        settings.edit().remove("lat").remove("lon").apply();
        render();
    }

    void focusPin() {
        if (ui.overlay.target != null) {
            cancelLocate();
            center(ui.overlay.target, pinZoom(ui.overlay.target));
            render();
        }
    }

    private double pinZoom(GeoPoint pin) {
        // Web Mercator stretches the same physical circle towards the poles.
        double scale = Math.cos(Math.toRadians(pin.getLatitude()));
        double zoom = 17 + Math.log(scale / .86) / Math.log(2);
        return Math.round(zoom * 2) / 2.0;
    }

    private void center(GeoPoint point, double zoom) {
        ui.map.getController().stopAnimation(false);
        // Center last to avoid rounding the destination at the old zoom level.
        ui.map.getController().setZoom(zoom);
        ui.map.getController().setCenter(point);
    }

    void search() {
        if (service == null || active() || starting || test != null) return;
        cancelLocate();
        render();
        PlaceSearch.show(this, point -> {
            place(point);
            focusPin();
        });
    }

    void primary() {
        if (test != null) {
            stopTest();
        } else if (service == null || starting) {
            message("Connecting to the receiver…");
        } else if (active()) {
            cancelLocate();
            service.stopTracking();
        } else if (ui.overlay.target == null) {
            IGeoPoint p = ui.map.getMapCenter();
            place(new GeoPoint(p.getLatitude(), p.getLongitude()));
        } else {
            cancelLocate();
            requestGps(TRACK);
        }
    }

    void secondary() {
        if (active() || test != null) {
            hidden = !hidden;
            render();
            return;
        }
        if (starting || service == null) return;
        cancelLocate();
        try {
            test = new PulsePlayer(this::beat);
            testStart = SystemClock.elapsedRealtime();
            runTest();
        } catch (RuntimeException failure) {
            stopTest();
            message("Couldn’t play the test tone");
        }
    }

    private final Runnable demoFrame = this::runTest;
    private void runTest() {
        long now = SystemClock.elapsedRealtime();
        if (now - testStart >= Signal.TEST_MS) {
            stopTest();
            return;
        }
        render();
        test.update(Signal.demoFeet(now - testStart), testStart + Signal.TEST_MS);
        timer.postDelayed(demoFrame, 85);
    }

    private void stopTest() {
        if (test == null) return;
        timer.removeCallbacks(demoFrame);
        test.close();
        test = null;
        hidden = false;
        render();
    }

    void locate() {
        if (test != null) {
            message("Stop the test to use GPS");
        } else if (locating) {
            cancelLocate();
            render();
        } else requestGps(LOCATE);
    }

    private void requestGps(int action) {
        if (!FixSource.permitted(this)) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION}, action);
        } else if (!finder.enabled()) {
            new AlertDialog.Builder(this).setTitle("Location is off")
                    .setMessage("Turn on Location to find the phone with GPS.")
                    .setPositiveButton("Settings", (dialog, which) ->
                            startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)))
                    .setNegativeButton("Cancel", null).show();
        } else if (action == LOCATE) {
            locating = true;
            if (active() && FixSource.usable(service.location())) {
                found(service.location());
                return;
            }
            render();
            timer.postDelayed(timeout, 25_000);
            if (!active()) finder.start();
        } else if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED && !settings.getBoolean("askedNotify", false)) {
            settings.edit().putBoolean("askedNotify", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFY);
        } else startTracking();
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request == NOTIFY) {
            startTracking();
        } else if (FixSource.permitted(this)) {
            requestGps(request);
        } else {
            new AlertDialog.Builder(this).setTitle("Precise location needed")
                    .setMessage("Approximate location can miss a 300-foot circle. Allow precise location while using Beeper to track a pin.")
                    .setPositiveButton("App settings", (dialog, which) ->
                            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.parse("package:" + getPackageName()))))
                    .setNegativeButton("Cancel", null).show();
        }
    }

    private void startTracking() {
        GeoPoint pin = ui.overlay.target;
        if (pin == null || !FixSource.permitted(this)) return;
        starting = true;
        try {
            focusPin();
            startForegroundService(ReceiverService.startIntent(this, pin.getLatitude(), pin.getLongitude()));
            if (getSystemService(AudioManager.class).getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
                message("Turn up media volume to hear the beeps");
            }
        } catch (RuntimeException failure) {
            starting = false;
            message("Couldn’t start tracking. Check location access.");
        }
    }

    private final Runnable timeout = () -> {
        cancelLocate();
        render();
        message("No GPS fix yet. Try again outdoors.");
    };

    private void found(Location fix) {
        if (fix == null || !locating) return;
        boolean precise = FixSource.usable(fix);
        ui.overlay.fix = fix;
        if (precise || (fix.hasAccuracy() && fix.getAccuracy() <= 150)) {
            cancelLocate();
            center(new GeoPoint(fix.getLatitude(), fix.getLongitude()), precise ? 17 : 15);
            if (!active()) timer.postDelayed(() -> {
                if (!active() && ui.overlay.fix == fix) {
                    ui.overlay.fix = null;
                    ui.map.invalidate();
                }
            }, Signal.STALE_MS);
            if (!precise) message("Showing your approximate position");
        }
        render();
    }

    private void cancelLocate() {
        if (!locating) return;
        locating = false;
        finder.close();
        timer.removeCallbacks(timeout);
    }
}
