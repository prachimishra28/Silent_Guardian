package com.example.silentguardian.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;

public class EmergencyNotificationHelper {

    private static final String EMERGENCY_CHANNEL_ID = "emergency_notifications";
    private static final String BATTERY_CHANNEL_ID = "battery_notifications";
    private static final String SOS_CHANNEL_ID = "sos_notifications";
    
    private static final int EMERGENCY_NOTIFICATION_ID = 100;
    private static final int BATTERY_NOTIFICATION_ID = 101;
    private static final int SOS_NOTIFICATION_ID = 102;

    public static void createNotificationChannels(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager notificationManager = context.getSystemService(NotificationManager.class);
            
            // Emergency notifications channel
            NotificationChannel emergencyChannel = new NotificationChannel(
                EMERGENCY_CHANNEL_ID,
                "Emergency Alerts",
                NotificationManager.IMPORTANCE_HIGH
            );
            emergencyChannel.setDescription("Critical emergency notifications");
            emergencyChannel.enableVibration(true);
            emergencyChannel.setVibrationPattern(new long[]{0, 1000, 500, 1000});
            emergencyChannel.enableLights(true);
            emergencyChannel.setShowBadge(true);
            
            // Battery notifications channel
            NotificationChannel batteryChannel = new NotificationChannel(
                BATTERY_CHANNEL_ID,
                "Battery Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            );
            batteryChannel.setDescription("Low battery notifications");
            batteryChannel.enableVibration(true);
            batteryChannel.setVibrationPattern(new long[]{0, 500, 200, 500});
            
            // SOS notifications channel
            NotificationChannel sosChannel = new NotificationChannel(
                SOS_CHANNEL_ID,
                "SOS Alerts",
                NotificationManager.IMPORTANCE_HIGH
            );
            sosChannel.setDescription("SOS emergency notifications");
            sosChannel.enableVibration(true);
            sosChannel.setVibrationPattern(new long[]{0, 1000, 500, 1000, 500, 1000});
            sosChannel.enableLights(true);
            sosChannel.setShowBadge(true);
            
            if (notificationManager != null) {
                notificationManager.createNotificationChannel(emergencyChannel);
                notificationManager.createNotificationChannel(batteryChannel);
                notificationManager.createNotificationChannel(sosChannel);
            }
        }
    }

    public static void showEmergencyNotification(Context context, String title, String message, String type) {
        NotificationManager notificationManager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        
        String channelId = EMERGENCY_CHANNEL_ID;
        int notificationId = EMERGENCY_NOTIFICATION_ID;
        
        if ("battery".equals(type)) {
            channelId = BATTERY_CHANNEL_ID;
            notificationId = BATTERY_NOTIFICATION_ID;
        } else if ("sos".equals(type)) {
            channelId = SOS_CHANNEL_ID;
            notificationId = SOS_NOTIFICATION_ID;
        }
        
        Intent intent = new Intent(context, ChildDashboardActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
            context, 0, intent, 
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channelId)
            .setContentTitle(title)
            .setContentText(message)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setVibrate(new long[]{0, 1000, 500, 1000});
        
        if (notificationManager != null) {
            notificationManager.notify(notificationId, builder.build());
        }
    }

    public static void showParentNotification(Context context, String title, String message) {
        NotificationManager notificationManager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        
        Intent intent = new Intent(context, ParentDashboardActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
            context, 0, intent, 
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, EMERGENCY_CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(message)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setVibrate(new long[]{0, 1000, 500, 1000});
        
        if (notificationManager != null) {
            notificationManager.notify(EMERGENCY_NOTIFICATION_ID, builder.build());
        }
    }
}
