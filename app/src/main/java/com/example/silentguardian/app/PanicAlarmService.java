package com.example.silentguardian.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.location.Location;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.IBinder;
import android.os.Vibrator;
import android.telephony.SmsManager;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class PanicAlarmService extends Service {

    private static final String TAG = "PanicAlarmService";
    private static final String CHANNEL_ID = "panic_alarm_channel";
    private static final int NOTIFICATION_ID = 4;
    
    private FusedLocationProviderClient fusedLocationClient;
    private DatabaseReference databaseReference;
    private FirebaseAuth mAuth;
    private String userId;
    private Vibrator vibrator;
    private MediaPlayer alarmPlayer;
    private String parentPhoneNumber;
    private boolean isAlarmActive = false;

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
        
        // Initialize location client
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        
        // Initialize vibrator
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        
        // Create notification channel
        createNotificationChannel();
        
        // Load parent phone number
        loadParentPhoneNumber();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();
            if ("START_PANIC_ALARM".equals(action)) {
                startPanicAlarm();
            } else if ("STOP_PANIC_ALARM".equals(action)) {
                stopPanicAlarm();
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
                "Panic Alarm",
                NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription("Emergency panic alarm service");
            channel.enableVibration(true);
            channel.setVibrationPattern(new long[]{0, 1000, 500, 1000});
            
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private void startPanicAlarm() {
        if (isAlarmActive) {
            Log.d(TAG, "Panic alarm already active");
            return;
        }
        
        isAlarmActive = true;
        
        // Start foreground service
        startForeground(NOTIFICATION_ID, createNotification());
        
        // Play alarm sound
        playAlarmSound();
        
        // Vibrate device
        vibrateDevice();
        
        // Get current location and send SOS
        if (android.content.pm.PackageManager.PERMISSION_GRANTED == 
            getApplicationContext().checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)) {
            
            fusedLocationClient.getLastLocation()
                .addOnSuccessListener(new OnSuccessListener<Location>() {
                    @Override
                    public void onSuccess(Location location) {
                        sendPanicSOS(location);
                    }
                });
        } else {
            sendPanicSOS(null);
        }
        
        Log.d(TAG, "Panic alarm started");
    }

    private void stopPanicAlarm() {
        try {
            if (isAlarmActive) {
                stopAlarmSound();
                stopVibration();
                isAlarmActive = false;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error stopping alarm resources: " + e.getMessage());
        }
        
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                stopForeground(android.app.Service.STOP_FOREGROUND_REMOVE);
            } else {
                stopForeground(true);
            }
            stopSelf();
            Log.d(TAG, "Panic alarm stopped");
        } catch (Exception e) {
            Log.e(TAG, "Error stopping service: " + e.getMessage());
            stopSelf();
        }
    }

    private void playAlarmSound() {
        try {
            // Use system alarm sound
            alarmPlayer = MediaPlayer.create(this, android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI);
            
            if (alarmPlayer == null) {
                // Fallback to notification sound
                alarmPlayer = MediaPlayer.create(this, android.provider.Settings.System.DEFAULT_NOTIFICATION_URI);
            }
            
            if (alarmPlayer != null) {
                alarmPlayer.setVolume(1.0f, 1.0f);
                alarmPlayer.setLooping(true);
                alarmPlayer.start();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error playing alarm sound: " + e.getMessage());
        }
    }

    private void stopAlarmSound() {
        if (alarmPlayer != null) {
            try {
                if (alarmPlayer.isPlaying()) {
                    alarmPlayer.stop();
                }
                alarmPlayer.release();
                alarmPlayer = null;
            } catch (Exception e) {
                Log.e(TAG, "Error stopping alarm sound: " + e.getMessage());
            }
        }
    }

    private void vibrateDevice() {
        if (vibrator != null && vibrator.hasVibrator()) {
            long[] pattern = {0, 1000, 500, 1000, 500, 1000};
            vibrator.vibrate(pattern, 0); // Repeat indefinitely
        }
    }

    private void stopVibration() {
        if (vibrator != null) {
            vibrator.cancel();
        }
    }

    private void sendPanicSOS(Location location) {
        String message = "🚨 PANIC ALARM TRIGGERED 🚨\n\n";
        message += "Child activated panic alarm!\n";
        message += "Time: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date()) + "\n";
        
        if (location != null) {
            message += "Location: https://maps.google.com/?q=" + location.getLatitude() + "," + location.getLongitude() + "\n";
            message += "Coordinates: " + location.getLatitude() + ", " + location.getLongitude() + "\n";
            message += "Accuracy: " + location.getAccuracy() + " meters\n";
        } else {
            message += "Location: Unable to get current location\n";
        }
        
        message += "\nThis is a PANIC ALARM - immediate attention required!";
        message += "\n\nSent via Silent Guardian Safety App";
        
        // Send SMS to parent
        sendSMSToParent(message);
        
        // Store in Firebase
        storePanicSOSInFirebase(location, message);
        
        // Notify parent via Firebase
        notifyParentOfPanicAlarm(location, message);
    }

    private void sendSMSToParent(String message) {
        if (parentPhoneNumber == null || parentPhoneNumber.isEmpty()) {
            Log.e(TAG, "Parent phone number not available");
            return;
        }
        
        try {
            SmsManager smsManager = SmsManager.getDefault();
            smsManager.sendTextMessage(parentPhoneNumber, null, message, null, null);
            Log.d(TAG, "Panic alarm SMS sent to parent: " + parentPhoneNumber);
        } catch (Exception e) {
            Log.e(TAG, "Failed to send panic alarm SMS: " + e.getMessage());
        }
    }

    private void storePanicSOSInFirebase(Location location, String message) {
        if (userId == null) return;
        
        String alertId = String.valueOf(System.currentTimeMillis());
        
        Map<String, Object> alertData = new HashMap<>();
        alertData.put("alertId", alertId);
        alertData.put("userId", userId);
        alertData.put("message", message);
        alertData.put("timestamp", System.currentTimeMillis());
        alertData.put("alertType", "panic_alarm");
        alertData.put("triggerMethod", "panic_button");
        alertData.put("status", "active");
        alertData.put("priority", "critical");
        
        if (location != null) {
            Map<String, Object> locationData = new HashMap<>();
            locationData.put("latitude", location.getLatitude());
            locationData.put("longitude", location.getLongitude());
            locationData.put("accuracy", location.getAccuracy());
            locationData.put("provider", location.getProvider());
            alertData.put("location", locationData);
        }
        
        // Store in emergency alerts
        databaseReference.child("emergency_alerts")
            .child(userId)
            .child(alertId)
            .setValue(alertData);
        
        Log.d(TAG, "Panic alarm stored in Firebase");
    }

    private void notifyParentOfPanicAlarm(Location location, String message) {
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
                                sendFirebaseNotification(parentId, message, location);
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

    private void sendFirebaseNotification(String parentId, String message, Location location) {
        String notificationMessage = "🚨 URGENT: Child activated PANIC ALARM!";
        
        Map<String, Object> notificationData = new HashMap<>();
        notificationData.put("to", parentId);
        notificationData.put("title", "Silent Guardian - PANIC ALARM");
        notificationData.put("body", notificationMessage);
        notificationData.put("alertType", "panic_alarm");
        notificationData.put("timestamp", System.currentTimeMillis());
        notificationData.put("priority", "critical");
        notificationData.put("message", message);
        
        if (location != null) {
            Map<String, Object> locationData = new HashMap<>();
            locationData.put("latitude", location.getLatitude());
            locationData.put("longitude", location.getLongitude());
            locationData.put("accuracy", location.getAccuracy());
            notificationData.put("location", locationData);
        }
        
        // Store notification in Firebase
        databaseReference.child("notifications")
            .child(parentId)
            .child(String.valueOf(System.currentTimeMillis()))
            .setValue(notificationData);
        
        Log.d(TAG, "Panic alarm notification sent to parent: " + parentId);
    }

    private void loadParentPhoneNumber() {
        // Load parent phone number from SharedPreferences or Firebase
        SharedPreferences prefs = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);
        parentPhoneNumber = prefs.getString("parent_phone_number", "");
        
        if (parentPhoneNumber.isEmpty() && userId != null) {
            // Try to get from Firebase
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
                                                    parentPhoneNumber = phone;
                                                    // Save to SharedPreferences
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
        }
    }

    private Notification createNotification() {
        Intent notificationIntent = new Intent(this, ChildDashboardActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
            this, 0, notificationIntent, 
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        
        return new NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("🚨 PANIC ALARM ACTIVE")
            .setContentText("Emergency alarm is sounding - Tap to stop")
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVibrate(new long[]{0, 1000, 500, 1000})
            .build();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        stopPanicAlarm();
    }
}
