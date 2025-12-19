package com.example.silentguardian.app;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;

import androidx.core.app.NotificationCompat;

public class NotificationUtils {
    
    private static final String CHANNEL_ID_VIDEO_ALERTS = "video_alerts_channel";
    private static final String CHANNEL_ID_EVIDENCE = "evidence_channel";
    
    public static void createNotificationChannels(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager notificationManager = context.getSystemService(NotificationManager.class);
            if (notificationManager == null) return;
            
            // Video Alerts Channel
            NotificationChannel videoChannel = new NotificationChannel(
                CHANNEL_ID_VIDEO_ALERTS,
                "Video Evidence Alerts",
                NotificationManager.IMPORTANCE_HIGH
            );
            videoChannel.setDescription("Notifications for new video evidence from children");
            videoChannel.enableVibration(true);
            videoChannel.enableLights(true);
            notificationManager.createNotificationChannel(videoChannel);
            
            // Evidence Channel
            NotificationChannel evidenceChannel = new NotificationChannel(
                CHANNEL_ID_EVIDENCE,
                "Evidence Notifications",
                NotificationManager.IMPORTANCE_DEFAULT
            );
            evidenceChannel.setDescription("General evidence and alert notifications");
            notificationManager.createNotificationChannel(evidenceChannel);
        }
    }
    
    public static String getVideoAlertsChannelId() {
        return CHANNEL_ID_VIDEO_ALERTS;
    }
    
    public static String getEvidenceChannelId() {
        return CHANNEL_ID_EVIDENCE;
    }
}

