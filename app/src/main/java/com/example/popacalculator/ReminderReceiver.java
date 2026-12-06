package com.example.popacalculator;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Build;
import androidx.core.app.NotificationCompat;

public class ReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String title = intent.getStringExtra("title");
        String date = intent.getStringExtra("date");
        if (title == null || title.trim().isEmpty()) title = "Учебное напоминание";
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        String channelId = "popa_study_reminders";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(channelId, "Учебные напоминания", NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("Напоминания о заданиях и занятиях");
            manager.createNotificationChannel(channel);
        }
        NotificationCompat.Builder notification = new NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("ПОПА · Напоминание")
            .setContentText(title + (date == null ? "" : " · " + date))
            .setStyle(new NotificationCompat.BigTextStyle().bigText(title + (date == null ? "" : "\n" + date)))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true);
        manager.notify(Math.abs((title + String.valueOf(date)).hashCode()), notification.build());
    }
}