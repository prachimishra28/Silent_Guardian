package com.example.silentguardian.app;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import androidx.core.app.NotificationCompat;

public class EvidenceNotificationHelper {

    private static final String CHANNEL_ID = "evidence_notifications";
    private static final String CHANNEL_NAME = "Evidence Notifications";
    private static final int NOTIFICATION_ID = 2001;

    public static void createNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription("Notifications for new evidence videos from children");
            channel.enableVibration(true);
            channel.setVibrationPattern(new long[]{0, 1000, 500, 1000});
            channel.enableLights(true);
            
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    public static void showEvidenceNotification(Context context, String childName, String videoUrl, String videoId) {
        createNotificationChannel(context);
        
        // Create intent to open video player
        Intent intent = new Intent(context, VideoPlayerActivity.class);
        intent.putExtra("videoUrl", videoUrl);
        intent.putExtra("videoId", videoId);
        intent.putExtra("childName", childName);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        
        PendingIntent pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("Emergency Video Received")
            .setContentText(childName + " has uploaded a safety video. Tap to view.")
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setVibrate(new long[]{0, 1000, 500, 1000})
            .setStyle(new NotificationCompat.BigTextStyle()
                .bigText(childName + " has uploaded a safety video. Tap to view."));

        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            // Use unique notification ID for each video
            int notificationId = NOTIFICATION_ID + (videoId != null ? videoId.hashCode() : 0);
            manager.notify(notificationId, builder.build());
            Log.d("EvidenceNotification", "Notification shown for video: " + videoId);
        }
    }
}

