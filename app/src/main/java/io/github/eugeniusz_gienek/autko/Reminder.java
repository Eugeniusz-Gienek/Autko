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

    @SuppressLint("MissingPermission") // allowed() has looked
    static void show(Context context) {
        if (!allowed(context)) return;
        // Until Android 12 only the activity knows the language that was chosen in Autko
        String tag = Build.VERSION.SDK_INT >= 33 ? "" : Store.language(context);
        Context words = tag.isEmpty() ? context : ReportPage.in(context, Locale.forLanguageTag(tag).toLanguageTag());
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, words.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent open = PendingIntent.getActivity(context, 0, new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE);
        String text = words.getString(R.string.unplug_text);
        manager.notify(1, new Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_plug).setColor(context.getColor(R.color.icon_ground))
                .setContentTitle(words.getString(R.string.reminder)).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(open).setAutoCancel(true).build());
    }

    static void hide(Context context) {
        context.getSystemService(NotificationManager.class).cancel(1);
    }
}
