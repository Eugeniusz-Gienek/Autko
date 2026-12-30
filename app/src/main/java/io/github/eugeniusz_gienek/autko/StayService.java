package io.github.eugeniusz_gienek.autko;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;

import io.github.eugeniusz_gienek.autko.car.Level;

/**
 * Tells Android that Autko is at work as long as it's connected. Without that it gets ended or put to sleep as soon as somebody opens
 * the map. All the work is in Session, this is only the notification that Android wants for it.
 */
public final class StayService extends Service {
    private static final String CHANNEL = "stay", WARNING = "warning", STOP = "stop", NEVER = "never";
    private static final int NOTIFICATION = 2, WARN = 3;
    /** The phone may only sleep if this hasn't been renewed for so long. Then something went wrong. */
    private static final int AWAKE = 20 * 60000;

    private static StayService only;
    private PowerManager.WakeLock awake;
    private long renewed;
    private String shown = "";

    static boolean there() {
        return only != null;
    }

    static void start(Context context) {
        try {
            context.startForegroundService(new Intent(context, StayService.class));
        } catch (IllegalStateException | SecurityException e) {
            // Autko isn't on the screen any more, and then Android doesn't allow it. So it's like before: it lets go after a moment
            Session.get(context).log.note("not allowed to stay: " + e.getClass().getSimpleName());
        }
    }

    /** Some leave their adapter in the car on purpose, and don't need to hear about it after every drive. */
    static PendingIntent never(Context context) {
        return PendingIntent.getService(context, 1, new Intent(context, StayService.class).setAction(NEVER), PendingIntent.FLAG_IMMUTABLE);
    }

    static void stop(Context context) {
        // If it's just about to start, it notices by itself that nobody needs it. Android gets angry if it's stopped before that
        if (only != null) context.stopService(new Intent(context, StayService.class));
    }

    /** How the car is doing right now. Often, but the notification only changes if there's something else to see. */
    static void news(Context context, Session session) {
        StayService service = only;
        if (service != null) service.update(session);
    }

    private synchronized void update(Session session) {
        long now = SystemClock.elapsedRealtime();
        if (now - renewed < 5000) return;
        renewed = now;
        PowerManager.WakeLock lock = awake;
        if (lock != null) lock.acquire(AWAKE);
        String title = title(session), text = text(session);
        if ((title + text).equals(shown)) return;
        shown = title + text;
        getSystemService(NotificationManager.class).notify(NOTIFICATION, notification(title, text));
    }

    private String title(Session session) {
        Level level = session.level();
        return Reminder.words(this).getString(level == Level.FINE ? R.string.stay : Words.headline(level, session.check));
    }

    private String text(Session session) {
        Context words = Reminder.words(this);
        String volts = Double.isNaN(session.volts) ? "" : " · " + (session.trusted ? "" : "≈ ") + Look.volts(words, session.volts);
        if (!session.driving) return words.getString(R.string.now_off) + volts;
        // In steps, so that it doesn't change all the time
        String warm = Double.isNaN(session.coolant) ? "" : " · " + Math.round(session.coolant / 5) * 5 + " °C";
        return words.getString(R.string.now_runs) + volts + warm;
    }

    private Notification notification(String title, String text) {
        Context words = Reminder.words(this);
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, words.getString(R.string.stay_channel), NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 0, new Intent(this, StayService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_car).setColor(getColor(R.color.icon_ground))
                .setContentTitle(title).setContentText(text).setContentIntent(Reminder.open(this)).setOngoing(true).setOnlyAlertOnce(true)
                .setShowWhen(false).setCategory(Notification.CATEGORY_SERVICE)
                .addAction(new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stop), words.getString(R.string.stay_stop), stop).build());
        if (Build.VERSION.SDK_INT >= 31) builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return builder.build();
    }

    /** Something bad has begun, and that can't wait until somebody looks at Autko. */
    @SuppressLint("MissingPermission") // allowed() has looked
    static void warn(Context context, Level level, String what, String means) {
        if (!Reminder.allowed(context)) return;
        Context words = Reminder.words(context);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(WARNING, words.getString(R.string.warning_channel), NotificationManager.IMPORTANCE_HIGH));
        boolean stop = level == Level.STOP;
        String title = stop ? words.getString(R.string.level_stop) : what, text = stop ? what + ". " + words.getString(R.string.level_stop_text) : means;
        manager.notify(WARN, new Notification.Builder(context, WARNING).setSmallIcon(Look.sign(level)).setColor(context.getColor(Look.color(level)))
                .setContentTitle(title).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_ALARM).setContentIntent(Reminder.open(context)).setAutoCancel(true).build());
    }

    static void unwarn(Context context) {
        context.getSystemService(NotificationManager.class).cancel(WARN);
    }

    @SuppressLint("WakelockTimeout") // It has one, see AWAKE
    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        Session session = Session.get(this);
        if (intent != null && STOP.equals(intent.getAction())) {
            session.letGo();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (intent != null && NEVER.equals(intent.getAction())) {
            session.store().noReminder(true);
            Reminder.hide(this);
            if (only == null) stopSelf();
            return START_NOT_STICKY;
        }
        String title = title(session), text = text(session);
        shown = title + text;
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION, notification(title, text), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
            else startForeground(NOTIFICATION, notification(title, text));
        } catch (IllegalStateException | SecurityException e) {
            session.log.note("not allowed to stay: " + e.getClass().getSimpleName());
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!session.connected()) {
            // It was that quick
            stopSelf();
            return START_NOT_STICKY;
        }
        only = this;
        if (awake == null) {
            awake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "autko:car");
            awake.setReferenceCounted(false);
        }
        awake.acquire(AWAKE);
        // Android has ended it before, or nobody would be there to go on
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        only = null;
        PowerManager.WakeLock lock = awake;
        awake = null;
        if (lock != null && lock.isHeld()) lock.release();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
