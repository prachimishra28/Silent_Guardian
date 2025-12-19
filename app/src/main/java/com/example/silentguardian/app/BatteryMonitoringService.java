package com.example.silentguardian.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class BatteryMonitoringService extends Service {

    private static final String TAG = "BatteryMonitoringService";
    private static final String CHANNEL_ID = "battery_monitoring_channel";
    private static final int NOTIFICATION_ID = 3;
    private static final int LOW_BATTERY_THRESHOLD = 15; // 15%
    
    private DatabaseReference databaseReference;
    private FirebaseAuth mAuth;
    private String userId;
    private boolean isMonitoring = false;
    private boolean lowBatteryAlertSent = false; 
    
    private BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())) {
                int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                int batteryPct = (int) ((level * 100) / (float) scale);
                
                Log.d(TAG, "Battery level: " + batteryPct + "%");
                
                // Check if battery is low
                if (batteryPct <= LOW_BATTERY_THRESHOLD && !lowBatteryAlertSent) {
                    handleLowBattery(batteryPct);
                    lowBatteryAlertSent = true;
                } else if (batteryPct > LOW_BATTERY_THRESHOLD + 5) { // Reset alert when battery goes above 20%
                    lowBatteryAlertSent = false;
                }
                
                // Store battery level in Firebase
                storeBatteryLevel(batteryPct);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        
        // Initialize Firebase
        mAuth = FirebaseAuth.getInstance();
        databaseReference = FirebaseDatabase.getInstance().getReference();
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser != null) {
            userId = currentUser.getUid();
        }
        
        // Create notification channel
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();
            if ("START_BATTERY_MONITORING".equals(action)) {
                startBatteryMonitoring();
            } else if ("STOP_BATTERY_MONITORING".equals(action)) {
                stopBatteryMonitoring();
            }
        }
        
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "Battery Monitoring",
                NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Background battery monitoring for child safety");
            
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private void startBatteryMonitoring() {
        // Check if user is a child
        SharedPreferences prefs = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);
        String userType = prefs.getString("user_type", "");
        if (!"child".equals(userType)) {
            Log.d(TAG, "Battery monitoring only available for child accounts");
            return;
        }
        
        if (isMonitoring) {
            Log.d(TAG, "Battery monitoring already active");
            return;
        }
        
        // Start foreground service
        startForeground(NOTIFICATION_ID, createNotification());
        
        // Register battery receiver
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_BATTERY_CHANGED);
        filter.addAction(Intent.ACTION_BATTERY_LOW);
        filter.addAction(Intent.ACTION_BATTERY_OKAY);
        registerReceiver(batteryReceiver, filter);
        
        isMonitoring = true;
        lowBatteryAlertSent = false;
        
        Log.d(TAG, "Battery monitoring started");
    }

    private void stopBatteryMonitoring() {
        try {
            if (isMonitoring) {
                try {
                    unregisterReceiver(batteryReceiver);
                } catch (IllegalArgumentException e) {
                    Log.e(TAG, "Error unregistering battery receiver: " + e.getMessage());
                }
                
                isMonitoring = false;
                lowBatteryAlertSent = false;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error stopping battery monitoring resources: " + e.getMessage());
        }
        
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                stopForeground(android.app.Service.STOP_FOREGROUND_REMOVE);
            } else {
                stopForeground(true);
            }
            stopSelf();
            Log.d(TAG, "Battery monitoring stopped");
        } catch (Exception e) {
            Log.e(TAG, "Error stopping service: " + e.getMessage());
            stopSelf();
        }
    }

    private void handleLowBattery(int batteryLevel) {
        Log.w(TAG, "Low battery detected: " + batteryLevel + "%");
        
        // Store low battery alert
        storeLowBatteryAlert(batteryLevel);
        
        // Send notification to parent
        sendLowBatteryNotificationToParent(batteryLevel);
        
        // Send SMS to emergency contacts if enabled
        sendLowBatterySMS(batteryLevel);
    }

    private void storeLowBatteryAlert(int batteryLevel) {
        if (userId == null) return;
        
        String alertId = String.valueOf(System.currentTimeMillis());
        
        Map<String, Object> alertData = new HashMap<>();
        alertData.put("alertId", alertId);
        alertData.put("userId", userId);
        alertData.put("batteryLevel", batteryLevel);
        alertData.put("message", "Low battery alert: " + batteryLevel + "%");
        alertData.put("alertType", "low_battery");
        alertData.put("timestamp", System.currentTimeMillis());
        alertData.put("date", new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date()));
        alertData.put("time", new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date()));
        alertData.put("status", "active");
        alertData.put("priority", "high");
        
        databaseReference.child("battery_alerts")
            .child(userId)
            .child(alertId)
            .setValue(alertData);
    }

    private void sendLowBatteryNotificationToParent(int batteryLevel) {
        // Find parent of this child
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
                                // Send notification to parent
                                sendFirebaseNotification(parentId, batteryLevel);
                            }
                        }
                    }
                }
                
                @Override
                public void onCancelled(com.google.firebase.database.DatabaseError databaseError) {
                    Log.e(TAG, "Error finding parent: " + databaseError.getMessage());
                }
            });
    }

    private void sendFirebaseNotification(String parentId, int batteryLevel) {
        String message = "⚠️ Child's device battery is low: " + batteryLevel + "%";
        
        Map<String, Object> notificationData = new HashMap<>();
        notificationData.put("to", parentId);
        notificationData.put("title", "Silent Guardian - Low Battery Alert");
        notificationData.put("body", message);
        notificationData.put("alertType", "low_battery");
        notificationData.put("batteryLevel", batteryLevel);
        notificationData.put("timestamp", System.currentTimeMillis());
        notificationData.put("priority", "high");
        
        // Store notification in Firebase
        databaseReference.child("notifications")
            .child(parentId)
            .child(String.valueOf(System.currentTimeMillis()))
            .setValue(notificationData);
        
        Log.d(TAG, "Low battery notification sent to parent: " + parentId);
    }

    private void sendLowBatterySMS(int batteryLevel) {
        // Check if SMS alerts are enabled
        SharedPreferences prefs = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);
        boolean smsAlertsEnabled = prefs.getBoolean("sms_alerts_enabled", false);
        
        if (!smsAlertsEnabled) {
            Log.d(TAG, "SMS alerts disabled");
            return;
        }
        
        // Get emergency contacts
        String contact1 = prefs.getString("emergency_contact_1", "");
        String contact2 = prefs.getString("emergency_contact_2", "");
        
        if (contact1.isEmpty() && contact2.isEmpty()) {
            Log.d(TAG, "No emergency contacts configured for SMS");
            return;
        }
        
        String message = "⚠️ SILENT GUARDIAN ALERT ⚠️\n\n";
        message += "Child's device battery is critically low: " + batteryLevel + "%\n";
        message += "Time: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date()) + "\n";
        message += "Please check on your child immediately.\n\n";
        message += "Sent via Silent Guardian Safety App";
        
        // Send SMS to emergency contacts
        try {
            android.telephony.SmsManager smsManager = android.telephony.SmsManager.getDefault();
            
            if (!contact1.isEmpty()) {
                smsManager.sendTextMessage(contact1, null, message, null, null);
                Log.d(TAG, "Low battery SMS sent to: " + contact1);
            }
            
            if (!contact2.isEmpty()) {
                smsManager.sendTextMessage(contact2, null, message, null, null);
                Log.d(TAG, "Low battery SMS sent to: " + contact2);
            }
            
        } catch (Exception e) {
            Log.e(TAG, "Error sending low battery SMS: " + e.getMessage());
        }
        
        // Also send to parent if connected
        sendLowBatterySMSToParent(batteryLevel);
    }

    private void sendLowBatterySMSToParent(int batteryLevel) {
        // Find parent of this child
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
                                            String parentPhone = phoneSnapshot.getValue(String.class);
                                            if (parentPhone != null && !parentPhone.isEmpty()) {
                                                String message = "🔋 LOW BATTERY ALERT 🔋\n\n";
                                                message += "Child's device battery is low: " + batteryLevel + "%\n";
                                                message += "Time: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date()) + "\n";
                                                message += "Please remind your child to charge their device.\n\n";
                                                message += "Sent via Silent Guardian Safety App";
                                                
                                                try {
                                                    android.telephony.SmsManager smsManager = android.telephony.SmsManager.getDefault();
                                                    smsManager.sendTextMessage(parentPhone, null, message, null, null);
                                                    Log.d(TAG, "Low battery SMS sent to parent: " + parentPhone);
                                                } catch (Exception e) {
                                                    Log.e(TAG, "Error sending low battery SMS to parent: " + e.getMessage());
                                                }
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
    }

    private void storeBatteryLevel(int batteryLevel) {
        if (userId == null) return;
        
        Map<String, Object> batteryData = new HashMap<>();
        batteryData.put("batteryLevel", batteryLevel);
        batteryData.put("timestamp", System.currentTimeMillis());
        batteryData.put("date", new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date()));
        batteryData.put("time", new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date()));
        
        // Store current battery level
        databaseReference.child("battery_status")
            .child(userId)
            .child("current")
            .setValue(batteryData);
        
        // Store battery history (keep last 24 hours)
        databaseReference.child("battery_history")
            .child(userId)
            .child(String.valueOf(System.currentTimeMillis()))
            .setValue(batteryData);
    }

    private Notification createNotification() {
        Intent notificationIntent = new Intent(this, ChildDashboardActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
            this, 0, notificationIntent, 
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        
        return new NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Silent Guardian")
            .setContentText("Battery monitoring active")
            .setSmallIcon(android.R.drawable.ic_lock_idle_low_battery)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        stopBatteryMonitoring();
    }
}
