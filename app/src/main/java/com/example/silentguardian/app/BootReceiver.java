package com.example.silentguardian.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

public class BootReceiver extends BroadcastReceiver {

    private static final String TAG = "BootReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        
        if (Intent.ACTION_BOOT_COMPLETED.equals(action) || 
            Intent.ACTION_MY_PACKAGE_REPLACED.equals(action) ||
            Intent.ACTION_PACKAGE_REPLACED.equals(action)) {
            
            Log.d(TAG, "Boot completed or app updated, checking if location tracking should start");
            
            // Check if user is a child and location tracking is enabled
            SharedPreferences prefs = context.getSharedPreferences("SilentGuardianPrefs", Context.MODE_PRIVATE);
            String userType = prefs.getString("user_type", "");
            boolean locationTrackingEnabled = prefs.getBoolean("location_tracking_enabled", false);
            
            if ("child".equals(userType)) {
                Log.d(TAG, "Starting child background services on boot");

                if (locationTrackingEnabled) {
                    Intent serviceIntent = new Intent(context, LocationTrackingService.class);
                    serviceIntent.setAction("START_TRACKING");
                    context.startForegroundService(serviceIntent);
                }

                Intent geofenceIntent = new Intent(context, GeofencingService.class);
                geofenceIntent.setAction("START_GEOFENCING");
                context.startForegroundService(geofenceIntent);

                Intent shakeIntent = new Intent(context, ShakeDetectionService.class);
                shakeIntent.setAction("START_SHAKE_DETECTION");
                context.startForegroundService(shakeIntent);
            } else {
                Log.d(TAG, "Location tracking not needed - User type: " + userType + ", Tracking enabled: " + locationTrackingEnabled);
            }
        }
    }
}
