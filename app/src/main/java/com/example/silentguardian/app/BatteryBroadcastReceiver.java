package com.example.silentguardian.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.util.Log;

public class BatteryBroadcastReceiver extends BroadcastReceiver {

    private static final String TAG = "BatteryBroadcastReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        
        if (Intent.ACTION_BATTERY_CHANGED.equals(action)) {
            // Battery level changed - handled by BatteryMonitoringService
            return;
        }
        
        if (Intent.ACTION_BATTERY_LOW.equals(action)) {
            Log.d(TAG, "Battery low broadcast received");
            handleBatteryLow(context);
        }
        
        if (Intent.ACTION_BATTERY_OKAY.equals(action)) {
            Log.d(TAG, "Battery okay broadcast received");
            handleBatteryOkay(context);
        }
    }

    private void handleBatteryLow(Context context) {
        // Check if user is a child
        SharedPreferences prefs = context.getSharedPreferences("SilentGuardianPrefs", Context.MODE_PRIVATE);
        String userType = prefs.getString("user_type", "");
        if (!"child".equals(userType)) {
            return;
        }
        
        // Start battery monitoring service if not already running
        Intent serviceIntent = new Intent(context, BatteryMonitoringService.class);
        serviceIntent.setAction("START_BATTERY_MONITORING");
        context.startForegroundService(serviceIntent);
        
        Log.d(TAG, "Battery low - started monitoring service");
    }

    private void handleBatteryOkay(Context context) {
        // Battery is back to normal levels
        Log.d(TAG, "Battery okay - battery levels restored");
        
        // Optionally stop battery monitoring service
        // Intent serviceIntent = new Intent(context, BatteryMonitoringService.class);
        // serviceIntent.setAction("STOP_BATTERY_MONITORING");
        // context.startService(serviceIntent);
    }
}
