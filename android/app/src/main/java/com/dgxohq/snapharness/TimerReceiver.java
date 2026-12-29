package com.dgxohq.snapharness;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.RingtoneManager;
import android.net.Uri;

/**
 * Timer SnapHarness habis: bunyikan notifikasi alarm. Tidak membuka
 * aplikasi apa pun; notifikasi adalah permukaan sistemnya sendiri.
 */
public final class TimerReceiver extends BroadcastReceiver {
    private static final String CHANNEL = "snapharness_timer";

    @Override
    public void onReceive(Context context, Intent intent) {
        String id = intent.getStringExtra("id");
        String message = intent.getStringExtra("message");
        if (id != null) {
            new TimerAdapter(context).markDone(id);
        }
        NotificationManager manager = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }
        Uri sound = RingtoneManager.getDefaultUri(
                RingtoneManager.TYPE_ALARM);
        if (sound == null) {
            sound = RingtoneManager.getDefaultUri(
                    RingtoneManager.TYPE_NOTIFICATION);
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL, "Timer SnapHarness",
                NotificationManager.IMPORTANCE_HIGH);
        channel.setSound(sound, null);
        manager.createNotificationChannel(channel);
        Notification notification = new Notification.Builder(
                context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Timer selesai")
                .setContentText(message == null || message.isEmpty()
                        ? "Timer SnapHarness habis" : message)
                .setCategory(Notification.CATEGORY_ALARM)
                .setAutoCancel(true)
                .build();
        manager.notify(id == null ? 49321 : id.hashCode(), notification);
    }
}
