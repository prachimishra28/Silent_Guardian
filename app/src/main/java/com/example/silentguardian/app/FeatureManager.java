package com.example.silentguardian.app;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

/**
 * Utility class to manage all the new safety features
 */
public class FeatureManager {
    
    private static final String TAG = "FeatureManager";
    
    /**
     * Start all background safety services
     */
    public static void startAllSafetyServices(Context context) {
        Log.d(TAG, "Starting all safety services");
        
        // Start Geofencing Service
        Intent geofencingIntent = new Intent(context, GeofencingService.class);
        geofencingIntent.setAction("START_GEOFENCING");
        context.startForegroundService(geofencingIntent);
        
        // Start Battery Monitoring Service
        Intent batteryIntent = new Intent(context, BatteryMonitoringService.class);
        batteryIntent.setAction("START_BATTERY_MONITORING");
        context.startForegroundService(batteryIntent);
        
        // Start Shake Detection Service
        Intent shakeIntent = new Intent(context, ShakeDetectionService.class);
        shakeIntent.setAction("START_SHAKE_DETECTION");
        context.startForegroundService(shakeIntent);
        
        Log.d(TAG, "All safety services started");
    }
    
    /**
     * Stop all background safety services
     */
    public static void stopAllSafetyServices(Context context) {
        Log.d(TAG, "Stopping all safety services");
        
        // Stop Geofencing Service
        Intent geofencingIntent = new Intent(context, GeofencingService.class);
        geofencingIntent.setAction("STOP_GEOFENCING");
        context.startService(geofencingIntent);
        
        // Stop Battery Monitoring Service
        Intent batteryIntent = new Intent(context, BatteryMonitoringService.class);
        batteryIntent.setAction("STOP_BATTERY_MONITORING");
        context.startService(batteryIntent);
        
        // Stop Shake Detection Service
        Intent shakeIntent = new Intent(context, ShakeDetectionService.class);
        shakeIntent.setAction("STOP_SHAKE_DETECTION");
        context.startService(shakeIntent);
        
        Log.d(TAG, "All safety services stopped");
    }
    
    /**
     * Add a geofence zone
     */
    public static void addGeofenceZone(Context context, double latitude, double longitude, 
                                     float radius, String zoneName, String zoneType) {
        Intent geofencingIntent = new Intent(context, GeofencingService.class);
        geofencingIntent.setAction("ADD_GEOFENCE");
        geofencingIntent.putExtra("latitude", latitude);
        geofencingIntent.putExtra("longitude", longitude);
        geofencingIntent.putExtra("radius", radius);
        geofencingIntent.putExtra("zoneName", zoneName);
        geofencingIntent.putExtra("zoneType", zoneType);
        context.startService(geofencingIntent);
        
        Log.d(TAG, "Geofence zone added: " + zoneName);
    }
    
    /**
     * Remove a geofence zone
     */
    public static void removeGeofenceZone(Context context, String zoneId) {
        Intent geofencingIntent = new Intent(context, GeofencingService.class);
        geofencingIntent.setAction("REMOVE_GEOFENCE");
        geofencingIntent.putExtra("zoneId", zoneId);
        context.startService(geofencingIntent);
        
        Log.d(TAG, "Geofence zone removed: " + zoneId);
    }
    
    /**
     * Check if user is a child (required for safety features)
     */
    public static boolean isChildUser(Context context) {
        SharedPreferences prefs = context.getSharedPreferences("SilentGuardianPrefs", Context.MODE_PRIVATE);
        String userType = prefs.getString("user_type", "");
        return "child".equals(userType);
    }
    
    /**
     * Enable/disable offline SMS alerts
     */
    public static void setOfflineSMSEnabled(Context context, boolean enabled) {
        SharedPreferences prefs = context.getSharedPreferences("SilentGuardianPrefs", Context.MODE_PRIVATE);
        prefs.edit().putBoolean("offline_sms_enabled", enabled).apply();
        Log.d(TAG, "Offline SMS alerts " + (enabled ? "enabled" : "disabled"));
    }
    
    /**
     * Check if offline SMS is enabled
     */
    public static boolean isOfflineSMSEnabled(Context context) {
        SharedPreferences prefs = context.getSharedPreferences("SilentGuardianPrefs", Context.MODE_PRIVATE);
        return prefs.getBoolean("offline_sms_enabled", true);
    }
    
    /**
     * Enable/disable SMS alerts
     */
    public static void setSMSAlertsEnabled(Context context, boolean enabled) {
        SharedPreferences prefs = context.getSharedPreferences("SilentGuardianPrefs", Context.MODE_PRIVATE);
        prefs.edit().putBoolean("sms_alerts_enabled", enabled).apply();
        Log.d(TAG, "SMS alerts " + (enabled ? "enabled" : "disabled"));
    }
    
    /**
     * Check if SMS alerts are enabled
     */
    public static boolean isSMSAlertsEnabled(Context context) {
        SharedPreferences prefs = context.getSharedPreferences("SilentGuardianPrefs", Context.MODE_PRIVATE);
        return prefs.getBoolean("sms_alerts_enabled", false);
    }
}
