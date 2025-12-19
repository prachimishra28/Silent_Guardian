package com.example.silentguardian.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.telephony.SmsManager;
import android.util.Log;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class NetworkStateReceiver extends BroadcastReceiver {

    private static final String TAG = "NetworkStateReceiver";
    private static final String PREF_IS_OFFLINE = "is_offline";
    private static final String PREF_OFFLINE_ALERTS = "offline_alerts";
    
    private DatabaseReference databaseReference;
    private FirebaseAuth mAuth;
    private String userId;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (ConnectivityManager.CONNECTIVITY_ACTION.equals(intent.getAction())) {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo activeNetwork = cm.getActiveNetworkInfo();
            boolean isConnected = activeNetwork != null && activeNetwork.isConnectedOrConnecting();
            
            SharedPreferences prefs = context.getSharedPreferences("SilentGuardianPrefs", Context.MODE_PRIVATE);
            boolean wasOffline = prefs.getBoolean(PREF_IS_OFFLINE, false);
            
            if (!isConnected && !wasOffline) {
                // Just went offline
                Log.d(TAG, "Device went offline");
                prefs.edit().putBoolean(PREF_IS_OFFLINE, true).apply();
                handleOfflineMode(context);
            } else if (isConnected && wasOffline) {
                // Just came back online
                Log.d(TAG, "Device came back online");
                prefs.edit().putBoolean(PREF_IS_OFFLINE, false).apply();
                handleOnlineMode(context);
            }
        }
    }

    private void handleOfflineMode(Context context) {
        // Store offline timestamp
        SharedPreferences prefs = context.getSharedPreferences("SilentGuardianPrefs", Context.MODE_PRIVATE);
        prefs.edit().putLong("offline_since", System.currentTimeMillis()).apply();
        
        Log.d(TAG, "Handling offline mode - SMS fallback enabled");
    }

    private void handleOnlineMode(Context context) {
        // Process any pending offline alerts
        processPendingOfflineAlerts(context);
        
        Log.d(TAG, "Handling online mode - normal operation resumed");
    }

    public static void sendOfflineEmergencySMS(Context context, String emergencyType) {
        Log.d(TAG, "Sending offline emergency SMS for type: " + emergencyType);
        
        // Initialize Firebase
        FirebaseAuth mAuth = FirebaseAuth.getInstance();
        FirebaseDatabase database = FirebaseDatabase.getInstance();
        DatabaseReference databaseReference = database.getReference();
        
        String userId = null;
        if (mAuth.getCurrentUser() != null) {
            userId = mAuth.getCurrentUser().getUid();
        }
        
        if (userId == null) {
            Log.e(TAG, "User ID is null, cannot send offline SMS");
            return;
        }
        
        // Get parent phone number
        String parentPhoneNumber = getParentPhoneNumber(context, userId, databaseReference);
        
        if (parentPhoneNumber == null || parentPhoneNumber.isEmpty()) {
            Log.e(TAG, "Parent phone number not available for offline SMS");
            return;
        }
        
        // Create emergency message based on type
        String message = createEmergencyMessage(emergencyType);
        
        // Send SMS
        try {
            SmsManager smsManager = SmsManager.getDefault();
            smsManager.sendTextMessage(parentPhoneNumber, null, message, null, null);
            Log.d(TAG, "Offline emergency SMS sent to: " + parentPhoneNumber);
            
            // Store offline alert for later processing
            storeOfflineAlert(context, emergencyType, message);
            
        } catch (Exception e) {
            Log.e(TAG, "Failed to send offline emergency SMS: " + e.getMessage());
        }
    }

    private static String getParentPhoneNumber(Context context, String userId, DatabaseReference databaseReference) {
        // First try to get from SharedPreferences
        SharedPreferences prefs = context.getSharedPreferences("SilentGuardianPrefs", Context.MODE_PRIVATE);
        String parentPhone = prefs.getString("parent_phone_number", "");
        
        if (!parentPhone.isEmpty()) {
            return parentPhone;
        }
        
        // If not found, try to get from Firebase (this might not work if offline)
        try {
            databaseReference.child("parent_child_links")
                .orderByChild("childId")
                .equalTo(userId)
                .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                    @Override
                    public void onDataChange(com.google.firebase.database.DataSnapshot dataSnapshot) {
                        if (dataSnapshot.exists()) {
                            for (com.google.firebase.database.DataSnapshot snapshot : dataSnapshot.getChildren()) {
                                String parentId = snapshot.child("parentId").getValue(String.class);
                                if (parentId != null) {
                                    // Get parent's phone number
                                    databaseReference.child("users")
                                        .child(parentId)
                                        .child("phoneNumber")
                                        .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                                            @Override
                                            public void onDataChange(com.google.firebase.database.DataSnapshot phoneSnapshot) {
                                                String phone = phoneSnapshot.getValue(String.class);
                                                if (phone != null && !phone.isEmpty()) {
                                                    // Save to SharedPreferences for future use
                                                    prefs.edit().putString("parent_phone_number", phone).apply();
                                                }
                                            }
                                            
                                            @Override
                                            public void onCancelled(com.google.firebase.database.DatabaseError databaseError) {
                                                Log.e(TAG, "Error getting parent phone: " + databaseError.getMessage());
                                            }
                                        });
                                }
                            }
                        }
                    }
                    
                    @Override
                    public void onCancelled(com.google.firebase.database.DatabaseError databaseError) {
                        Log.e(TAG, "Error finding parent: " + databaseError.getMessage());
                    }
                });
        } catch (Exception e) {
            Log.e(TAG, "Error accessing Firebase for parent phone: " + e.getMessage());
        }
        
        return null; // Will be set asynchronously
    }

    private static String createEmergencyMessage(String emergencyType) {
        String message = "🚨 OFFLINE EMERGENCY ALERT 🚨\n\n";
        message += "Child device is offline but emergency was triggered!\n";
        message += "Time: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date()) + "\n";
        message += "Emergency Type: " + emergencyType.toUpperCase() + "\n";
        message += "Status: Device is currently offline\n\n";
        
        switch (emergencyType.toLowerCase()) {
            case "sos":
                message += "SOS button was pressed while offline.\n";
                break;
            case "shake":
                message += "Device was shaken 3 times while offline.\n";
                break;
            case "panic":
                message += "Panic alarm was activated while offline.\n";
                break;
            case "battery":
                message += "Low battery alert while offline.\n";
                break;
            default:
                message += "Emergency alert triggered while offline.\n";
                break;
        }
        
        message += "\nPlease check on your child immediately!\n";
        message += "Location may not be available due to offline status.\n\n";
        message += "Sent via Silent Guardian Safety App (Offline Mode)";
        
        return message;
    }

    private static void storeOfflineAlert(Context context, String emergencyType, String message) {
        SharedPreferences prefs = context.getSharedPreferences("SilentGuardianPrefs", Context.MODE_PRIVATE);
        String alertId = String.valueOf(System.currentTimeMillis());
        
        Map<String, Object> alertData = new HashMap<>();
        alertData.put("alertId", alertId);
        alertData.put("emergencyType", emergencyType);
        alertData.put("message", message);
        alertData.put("timestamp", System.currentTimeMillis());
        alertData.put("status", "offline_sent");
        alertData.put("processed", false);
        
        // Store in SharedPreferences (simple storage for offline alerts)
        String offlineAlertsJson = prefs.getString(PREF_OFFLINE_ALERTS, "{}");
        // In a real implementation, you might want to use JSON to store multiple alerts
        // For now, we'll just store the latest alert
        prefs.edit().putString("latest_offline_alert", alertId).apply();
        
        Log.d(TAG, "Offline alert stored: " + alertId);
    }

    private void processPendingOfflineAlerts(Context context) {
        SharedPreferences prefs = context.getSharedPreferences("SilentGuardianPrefs", Context.MODE_PRIVATE);
        String latestAlertId = prefs.getString("latest_offline_alert", "");
        
        if (!latestAlertId.isEmpty()) {
            // Process the offline alert now that we're online
            Log.d(TAG, "Processing pending offline alert: " + latestAlertId);
            
            // Clear the offline alert flag
            prefs.edit().remove("latest_offline_alert").apply();
            
            // In a real implementation, you would upload this to Firebase
            // and send additional notifications to the parent
        }
    }

    public static boolean isDeviceOffline(Context context) {
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo activeNetwork = cm.getActiveNetworkInfo();
        return !(activeNetwork != null && activeNetwork.isConnectedOrConnecting());
    }

    public static void setParentPhoneNumber(Context context, String phoneNumber) {
        SharedPreferences prefs = context.getSharedPreferences("SilentGuardianPrefs", Context.MODE_PRIVATE);
        prefs.edit().putString("parent_phone_number", phoneNumber).apply();
        Log.d(TAG, "Parent phone number saved: " + phoneNumber);
    }
}