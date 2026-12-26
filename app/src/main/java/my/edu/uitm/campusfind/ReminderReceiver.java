package my.edu.uitm.campusfind;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;

public final class ReminderReceiver extends BroadcastReceiver {
    static final String CHANNEL = "campusfind-reminders";
    private static final int REGULAR = 20, QUICK = 21;
    private static final android.os.Handler MAIN = new android.os.Handler(android.os.Looper.getMainLooper());
    private static Runnable quickTest;

    static NotificationManager channel(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "Report reminders", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Local reminders to check the campus board");
            channel.enableVibration(true);
            channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
            channel.setSound(Settings.System.DEFAULT_NOTIFICATION_URI, new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build());
            manager.createNotificationChannel(channel);
        }
        return manager;
    }

    static boolean enabled(Context context) {
        NotificationManager manager = channel(context);
        return manager.areNotificationsEnabled() && (Build.VERSION.SDK_INT < 26 || manager.getNotificationChannel(CHANNEL).getImportance() != NotificationManager.IMPORTANCE_NONE);
    }

    private static PendingIntent alarm(Context context, int id, int flags) {
        return PendingIntent.getBroadcast(context, id, new Intent(context, ReminderReceiver.class).putExtra("id", id), flags | PendingIntent.FLAG_IMMUTABLE);
    }

    static void schedule(Context context, boolean quick) {
        if (quick) {
            Context app = context.getApplicationContext();
            if (quickTest != null) MAIN.removeCallbacks(quickTest);
            quickTest = () -> {
                quickTest = null;
                if (app.getSharedPreferences("session", Context.MODE_PRIVATE).contains("uid")) show(app, QUICK);
            };
            MAIN.postDelayed(quickTest, 5000L);
            return;
        }
        context.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + 86_400_000L, alarm(context, REGULAR, PendingIntent.FLAG_UPDATE_CURRENT));
    }

    static void cancel(Context context) {
        if (quickTest != null) MAIN.removeCallbacks(quickTest);
        quickTest = null;
        PendingIntent pending = alarm(context, REGULAR, PendingIntent.FLAG_NO_CREATE);
        if (pending != null) {
            context.getSystemService(AlarmManager.class).cancel(pending);
            pending.cancel();
        }
        channel(context).cancelAll();
    }

    @Override public void onReceive(Context context, Intent intent) {
        if (!context.getSharedPreferences("session", Context.MODE_PRIVATE).contains("uid")) return;
        show(context, intent.getIntExtra("id", REGULAR));
    }

    private static void show(Context context, int id) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        NotificationManager manager = channel(context);
        PendingIntent open = PendingIntent.getActivity(context, 0, new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(context, CHANNEL) : new Notification.Builder(context);
        if (Build.VERSION.SDK_INT < 26) builder.setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
        manager.notify(id, builder.setSmallIcon(R.drawable.ic_notice).setContentTitle("CampusFind reminder")
                .setContentText("Check the campus board and update any open reports.")
                .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).setContentIntent(open).build());
    }
}
