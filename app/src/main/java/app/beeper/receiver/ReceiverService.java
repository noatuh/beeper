package app.beeper.receiver;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.widget.Toast;

/** Owns GPS and sound independently of the map, screen and Activity lifecycle. */
public final class ReceiverService extends Service {
    private static final String CHANNEL = "tracking";
    private static final String STOP = "app.beeper.receiver.STOP";
    private static final int NOTIFICATION = 300;

    interface Listener {
        void changed();
        void beat();
    }

    final class LocalBinder extends Binder {
        ReceiverService service() { return ReceiverService.this; }
    }

    private final LocalBinder binder = new LocalBinder();
    private FixSource fixes;
    private PulsePlayer sound;
    private PowerManager.WakeLock pulseLock;
    private String lastMessage;
    private Listener listener;

    private Location location;
    private double feet = Double.NaN;
    private double lat, lon;

    boolean active() { return sound != null; }
    boolean locationEnabled() { return fixes.enabled(); }
    double distance() { return feet; }
    Location location() { return location; }
    void observe(Listener observer) { listener = observer; }

    static Intent startIntent(Context context, double latitude, double longitude) {
        return new Intent(context, ReceiverService.class).putExtra("lat", latitude).putExtra("lon", longitude);
    }

    @Override public IBinder onBind(Intent intent) { return binder; }

    @Override public void onCreate() {
        super.onCreate();
        fixes = new FixSource(this, this::receive);
        pulseLock = getSystemService(PowerManager.class).newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK, "Beeper:inRange");
        pulseLock.setReferenceCounted(false);
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Active receiver",
                NotificationManager.IMPORTANCE_LOW);
        channel.setSound(null, null);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || STOP.equals(intent.getAction())) {
            stopTracking();
            return START_NOT_STICKY;
        }
        if (active()) return START_REDELIVER_INTENT;
        lat = intent.getDoubleExtra("lat", Double.NaN);
        lon = intent.getDoubleExtra("lon", Double.NaN);
        if (!FixSource.permitted(this) || !(Math.abs(lat) <= 90 && Math.abs(lon) <= 180)) {
            stopTracking();
            return START_NOT_STICKY;
        }
        try {
            lastMessage = "Waiting for GPS";
            Notification first = notification(lastMessage);
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION, first, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            } else {
                startForeground(NOTIFICATION, first);
            }
            sound = new PulsePlayer(() -> {
                if (listener != null) listener.beat();
            });
            fixes.start();
            receive(null);
            return START_REDELIVER_INTENT;
        } catch (RuntimeException failure) {
            Toast.makeText(this, "Couldn’t start the receiver. Check GPS and audio.", Toast.LENGTH_LONG).show();
            stopTracking();
            return START_NOT_STICKY;
        }
    }

    private void receive(Location fix) {
        if (!active()) return;
        location = fix;
        feet = FixSource.usable(fix) ? FixSource.feet(fix, lat, lon) : Double.NaN;
        // Only keep the CPU awake between audible pulses, with a hard timeout
        // if GPS stops while the device is sleeping.
        if (Signal.inRange(feet)) pulseLock.acquire(Signal.STALE_MS + 1000L);
        else if (pulseLock.isHeld()) pulseLock.release();
        sound.update(feet, fix == null ? 0 : FixSource.timestamp(fix) + Signal.STALE_MS);

        String status;
        if (!fixes.enabled()) status = "Location is switched off";
        else if (Double.isNaN(feet)) status = fix == null ? "Waiting for GPS" : "Waiting for a more precise fix";
        else status = Signal.inRange(feet) ? "Within 300 ft · Beeping" : "Listening · Outside 300 ft";
        if (!status.equals(lastMessage)) {
            getSystemService(NotificationManager.class).notify(NOTIFICATION, notification(status));
            lastMessage = status;
        }
        if (listener != null) listener.changed();
    }

    private Notification notification(String message) {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), flags);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, ReceiverService.class).setAction(STOP), flags);
        Notification.Builder builder = new Notification.Builder(this, CHANNEL)
                .setContentTitle("Beeper is tracking").setContentText(message)
                .setContentIntent(open).setSmallIcon(R.drawable.ic_signal).setOngoing(true)
                .setOnlyAlertOnce(true).setShowWhen(false).setColor(0xfffc722b)
                .addAction(new Notification.Action.Builder(null, "Stop", stop).build());
        if (Build.VERSION.SDK_INT >= 31) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        return builder.build();
    }

    void stopTracking() {
        release();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
        if (listener != null) listener.changed();
    }

    private void release() {
        fixes.close();
        if (pulseLock.isHeld()) pulseLock.release();
        if (sound != null) sound.close();
        sound = null;
        location = null;
        feet = Double.NaN;
    }

    @Override public void onDestroy() {
        release();
        super.onDestroy();
    }
}
