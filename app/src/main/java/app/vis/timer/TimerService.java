package app.vis.timer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.widget.Toast;

public final class TimerService extends Service implements SensorEventListener {
    static final String START = "app.vis.timer.START";
    private static final String STOP = "app.vis.timer.STOP";
    private static final String CHANNEL = "workout";
    private static final int RUNNING = 1, RESULT = 2;
    private static final int FLAGS = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tick;
    private final Runnable retire = this::retire;
    private SensorManager sensors;
    private Sensor accelerometer;
    private PowerManager.WakeLock wakeLock;
    private NotificationManager notifications;
    private boolean speaking;
    private boolean countingDown;
    private boolean detecting;
    private History history;
    private Voice voice;
    private Session session;
    Runnable onChange;

    public final class Connection extends Binder {
        TimerService service() { return TimerService.this; }
    }

    @Override public IBinder onBind(Intent intent) {
        return new Connection();
    }

    @Override public void onCreate() {
        sensors = getSystemService(SensorManager.class);
        accelerometer = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        wakeLock = getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "JustFiveMore:Workout");
        wakeLock.setReferenceCounted(false);
        notifications = getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel(
                CHANNEL, "Секундомер", NotificationManager.IMPORTANCE_LOW));
        history = new History(this);
        voice = new Voice(this);
    }

    Session current() { return session; }
    boolean hasSensor() { return accelerometer != null; }
    boolean detecting() { return detecting; }

    private void changed() {
        if (onChange != null) onChange.run();
    }

    private Notification.Builder notification(String title, String info) {
        Intent open = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.watch)
                .setColor(0xffcefa60)
                .setContentTitle(title)
                .setContentText(info)
                .setOnlyAlertOnce(true)
                .setContentIntent(PendingIntent.getActivity(this, 0, open, FLAGS));
    }

    private Notification runningNotification() {
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, TimerService.class).setAction(STOP), FLAGS);
        return notification(countingDown ? "До старта" : "Время подхода",
                detecting ? "Автостоп включён" : "Ручная остановка")
                .setOngoing(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(countingDown)
                .setWhen(session.wallStartMs)
                .addAction(new Notification.Action.Builder(null,
                        countingDown ? "Отмена" : "Стоп", stop).build())
                .build();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && START.equals(intent.getAction())) {
            if (session == null && history.pending() == null) begin();
        } else if (intent != null && STOP.equals(intent.getAction()) && session != null) {
            finishAt(SystemClock.elapsedRealtime());
            return START_NOT_STICKY;
        }
        if (session == null) stopSelfResult(startId);
        return START_NOT_STICKY;
    }

    private void begin() {
        handler.removeCallbacks(retire);
        SharedPreferences prefs = getSharedPreferences("settings", MODE_PRIVATE);
        int delay = prefs.getInt("delay", 5);
        int mode = prefs.getInt("motion", 2);
        speaking = prefs.getBoolean("voice", true);
        MotionStop.Sensitivity level = MotionStop.Sensitivity.values()[Math.max(0, mode - 1)];
        int turn = prefs.getInt("voiceTurn", 0);
        if (speaking) prefs.edit().putInt("voiceTurn", (turn + 1) % 12).apply();
        long best = history.best();
        session = new Session(SystemClock.elapsedRealtime(), System.currentTimeMillis(), delay, level, best, turn);
        countingDown = delay > 0;
        detecting = mode > 0 && hasSensor() && sensors.registerListener(
                this, accelerometer, SensorManager.SENSOR_DELAY_GAME);
        startForeground(RUNNING, runningNotification());
        wakeLock.acquire(60 * 60 * 1000L);
        if (mode > 0 && !detecting) {
            Toast.makeText(this, "Датчик недоступен. Для остановки удерживайте круг.",
                    Toast.LENGTH_LONG).show();
        }
        tick();
        changed();
    }

    private void tick() {
        if (session == null) return;
        long now = SystemClock.elapsedRealtime();
        if (countingDown && now >= session.startMs) {
            countingDown = false;
            if (notifications.areNotificationsEnabled()) {
                notifications.notify(RUNNING, runningNotification());
            }
            changed();
        }
        java.util.List<String> cue = session.cue(now);
        if (cue != null && speaking) voice.say(cue);
        // Anchor each boundary to the original monotonic deadline, even after a late callback.
        long next = session.startMs + (session.seconds(now) + 1L) * 1000;
        handler.postDelayed(tick, Math.max(1, next - SystemClock.elapsedRealtime()));
    }

    @Override public void onSensorChanged(SensorEvent event) {
        if (session == null || !detecting) return;
        long ms = event.timestamp / 1_000_000;
        float[] v = event.values;
        double g = Math.sqrt(v[0]*v[0] + v[1]*v[1] + v[2]*v[2]) / SensorManager.GRAVITY_EARTH;
        if (session.motion.sample(ms - session.startMs, g)) finishAt(ms);
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    void finishAt(long now) {
        if (session == null) return;
        long duration = now - session.startMs;
        handler.removeCallbacks(tick);
        sensors.unregisterListener(this);
        detecting = false;
        voice.stop();
        if (duration > 0) {
            history.draft(session.wallStartMs, duration);
            if (speaking) voice.say(session.result(duration));
            if (notifications.areNotificationsEnabled()) {
                notifications.notify(RESULT, notification("Результат  " + Times.precise(duration),
                        "Сохранить результат?").setAutoCancel(true).build());
            }
        }
        session = null;
        stopForeground(STOP_FOREGROUND_REMOVE);
        if (duration > 0 && speaking) handler.postDelayed(retire, 12000);
        else retire();
        changed();
    }

    void answered() {
        notifications.cancel(RESULT);
        voice.stop();
        retire();
    }

    private void retire() {
        handler.removeCallbacks(retire);
        if (wakeLock.isHeld()) wakeLock.release();
        stopSelf();
    }

    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        sensors.unregisterListener(this);
        if (wakeLock.isHeld()) wakeLock.release();
        voice.close();
        history.close();
        super.onDestroy();
    }
}
