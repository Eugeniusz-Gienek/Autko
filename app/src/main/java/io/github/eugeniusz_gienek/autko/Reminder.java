package io.github.eugeniusz_gienek.autko;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.Locale;

/** "The adapter is still in the car": one quiet notification when somebody leaves Autko and forgets it. */
final class Reminder {
    private static final String CHANNEL = "adapter";

    private Reminder() {
    }

    static boolean allowed(Context context) {
        return Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    /** Until Android 12 only the activity knows the language that was chosen in Autko. */
    static Context words(Context context) {
        String tag = Build.VERSION.SDK_INT >= 33 ? "" : Store.language(context);
        return tag.isEmpty() ? context : ReportPage.in(context, Locale.forLanguageTag(tag).toLanguageTag());
    }

    static PendingIntent open(Context context) {
        return PendingIntent.getActivity(context, 0, new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE);
    }

    @SuppressLint("MissingPermission") // allowed() has looked
    static void show(Context context) {
        if (!allowed(context) || Session.get(context).store().noReminder()) return;
        Context words = words(context);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, words.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT));
        String text = words.getString(R.string.unplug_text);
        manager.notify(1, new Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_plug).setColor(context.getColor(R.color.icon_ground))
                .setContentTitle(words.getString(R.string.reminder)).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(open(context)).setAutoCancel(true)
                .addAction(new Notification.Action.Builder(null, words.getString(R.string.remind_never), StayService.never(context)).build()).build());
    }

    static void hide(Context context) {
        context.getSystemService(NotificationManager.class).cancel(1);
    }
}
