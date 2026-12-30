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

/**
 * Tells Android that Autko is at work as long as it's connected. Without that it gets ended or put to sleep as soon as somebody opens
 * the map. All the work is in Session, this is only the notification that Android wants for it.
 */
public final class StayService extends Service {
    private static final String CHANNEL = "stay", WARNING = "warning", STOP = "stop", NEVER = "never";
    private static final int NOTIFICATION = 2, HOT = 3;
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
        String text = text(session);
        if (text.equals(shown)) return;
        shown = text;
        getSystemService(NotificationManager.class).notify(NOTIFICATION, notification(text));
    }

    private String text(Session session) {
        Context words = Reminder.words(this);
        String volts = Double.isNaN(session.volts) ? "" : " · " + (session.trusted ? "" : "≈ ") + Look.volts(words, session.volts);
        if (!session.driving) return words.getString(R.string.now_off) + volts;
        // In steps, so that it doesn't change all the time
        String warm = Double.isNaN(session.coolant) ? "" : " · " + Math.round(session.coolant / 5) * 5 + " °C";
        return words.getString(R.string.now_runs) + volts + warm;
    }

    private Notification notification(String text) {
        Context words = Reminder.words(this);
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, words.getString(R.string.stay_channel), NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 0, new Intent(this, StayService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_car).setColor(getColor(R.color.icon_ground))
                .setContentTitle(words.getString(R.string.stay)).setContentText(text).setContentIntent(Reminder.open(this)).setOngoing(true).setOnlyAlertOnce(true)
                .setShowWhen(false).setCategory(Notification.CATEGORY_SERVICE)
                .addAction(new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stop), words.getString(R.string.stay_stop), stop).build());
        if (Build.VERSION.SDK_INT >= 31) builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return builder.build();
    }

    /** The only thing that can't wait until somebody looks at Autko. */
    @SuppressLint("MissingPermission") // allowed() has looked
    static void tooHot(Context context) {
        if (!Reminder.allowed(context)) return;
        Context words = Reminder.words(context);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(WARNING, words.getString(R.string.warning_channel), NotificationManager.IMPORTANCE_HIGH));
        String text = words.getString(R.string.t_overheating) + ". " + words.getString(R.string.level_stop_text);
        manager.notify(HOT, new Notification.Builder(context, WARNING).setSmallIcon(R.drawable.ic_stop).setColor(context.getColor(R.color.stop))
                .setContentTitle(words.getString(R.string.level_stop)).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_ALARM).setContentIntent(Reminder.open(context)).setAutoCancel(true).build());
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
        shown = text(session);
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION, notification(shown), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
            else startForeground(NOTIFICATION, notification(shown));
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
