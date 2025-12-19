package com.example.silentguardian.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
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

public class ShakeDetectionService extends Service implements SensorEventListener {

    private static final String TAG = "ShakeDetectionService";
    private static final String CHANNEL_ID = "shake_detection_channel";
    private static final int NOTIFICATION_ID = 2;
    
    // Shake detection constants
    private static final float SHAKE_THRESHOLD = 15.0f;
    private static final int SHAKE_SLOP_TIME_MS = 500;
    private static final int SHAKE_COUNT_RESET_TIME_MS = 3000;
    private static final int REQUIRED_SHAKE_COUNT = 3;
    
    private SensorManager sensorManager;
    private Sensor accelerometer;
    private FusedLocationProviderClient fusedLocationClient;
    private DatabaseReference databaseReference;
    private FirebaseAuth mAuth;
    private String userId;
    private Vibrator vibrator;
    
    // Shake detection variables
    private long lastShakeTime = 0;
    private int shakeCount = 0;
    private long lastShakeResetTime = 0;
    private boolean isMonitoring = false;
    private boolean sosTriggered = false;
    
    // Location and emergency data
    private Location lastKnownLocation;
    private String parentPhoneNumber;
    private android.media.MediaPlayer alarmPlayer;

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
        
        // Initialize sensor manager
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }
        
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
            if ("START_SHAKE_DETECTION".equals(action)) {
                startShakeDetection();
            } else if ("STOP_SHAKE_DETECTION".equals(action)) {
                stopShakeDetection();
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
                "Shake Detection",
                NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Background shake detection for emergency SOS");
            
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private void startShakeDetection() {
        // Check if user is a child
        SharedPreferences prefs = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);
        String userType = prefs.getString("user_type", "");
        if (!"child".equals(userType)) {
            Log.d(TAG, "Shake detection only available for child accounts");
            return;
        }
        
        if (isMonitoring) {
            Log.d(TAG, "Shake detection already active");
            return;
        }
        
        if (accelerometer == null) {
            Log.e(TAG, "Accelerometer not available");
            return;
        }
        
        // Start foreground service
        startForeground(NOTIFICATION_ID, createNotification());
        
        // Register sensor listener
        sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI);
        
        isMonitoring = true;
        sosTriggered = false;
        
        Log.d(TAG, "Shake detection started");
    }

    private void stopShakeDetection() {
        if (isMonitoring) {
            sensorManager.unregisterListener(this);
            isMonitoring = false;
        }
        
        stopForeground(true);
        stopSelf();
        Log.d(TAG, "Shake detection stopped");
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            float x = event.values[0];
            float y = event.values[1];
            float z = event.values[2];
            
            float acceleration = (float) Math.sqrt(x * x + y * y + z * z);
            
            long currentTime = System.currentTimeMillis();
            
            if (acceleration > SHAKE_THRESHOLD) {
                if (currentTime - lastShakeTime > SHAKE_SLOP_TIME_MS) {
                    shakeCount++;
                    lastShakeTime = currentTime;
                    
                    Log.d(TAG, "Shake detected: " + shakeCount + "/" + REQUIRED_SHAKE_COUNT);
            
            // Reset shake count if too much time has passed
                    if (currentTime - lastShakeResetTime > SHAKE_COUNT_RESET_TIME_MS) {
                        shakeCount = 1;
                lastShakeResetTime = currentTime;
            }
            
                    // Check if we've reached the required shake count
                    if (shakeCount >= REQUIRED_SHAKE_COUNT && !sosTriggered) {
                        triggerSOS();
                    }
                }
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // Not used
    }

    private void triggerSOS() {
        if (sosTriggered) {
            return; // Prevent multiple triggers
        }
        
        sosTriggered = true;
        shakeCount = 0;
        
        Log.w(TAG, "SOS triggered by shake detection!");
        
        // Vibrate device
        if (vibrator != null && vibrator.hasVibrator()) {
            long[] pattern = {0, 500, 200, 500, 200, 500};
            vibrator.vibrate(pattern, -1);
        }
        
        // Get current location
        if (android.content.pm.PackageManager.PERMISSION_GRANTED == 
            getApplicationContext().checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)) {
            
            fusedLocationClient.getLastLocation()
                .addOnSuccessListener(new OnSuccessListener<Location>() {
                    @Override
                    public void onSuccess(Location location) {
                        lastKnownLocation = location;
                        sendSOSAlert(location);
                    }
                });
        } else {
            sendSOSAlert(null);
        }
        
        // Reset SOS trigger after 30 seconds to allow for new SOS
        new android.os.Handler().postDelayed(new Runnable() {
            @Override
            public void run() {
                sosTriggered = false;
            }
        }, 30000);
    }

    private void sendSOSAlert(Location location) {
        String message = "🚨 EMERGENCY SOS ALERT 🚨\n\n";
        message += "Child triggered SOS by shaking device!\n";
        message += "Time: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date()) + "\n";
        
        if (location != null) {
            message += "Location: https://maps.google.com/?q=" + location.getLatitude() + "," + location.getLongitude() + "\n";
            message += "Coordinates: " + location.getLatitude() + ", " + location.getLongitude() + "\n";
            message += "Accuracy: " + location.getAccuracy() + " meters\n";
        } else {
            message += "Location: Unable to get current location\n";
        }
        
        message += "\nPlease contact emergency services immediately!";
        message += "\n\nSent via Silent Guardian Safety App";
        
        // Send SMS to parent
        sendSMSToParent(message);
        
        // Store in Firebase
        storeSOSInFirebase(location, message);
        
        // Play alarm sound
        playAlarmSound();
    }

    private void sendSMSToParent(String message) {
        // Build recipient list: prefer parent phone; fallback to emergency contacts
        java.util.List<String> recipients = new java.util.ArrayList<>();
        if (parentPhoneNumber != null && !parentPhoneNumber.isEmpty()) {
            recipients.add(parentPhoneNumber);
        }
        // Fallback to emergency contacts from SharedPreferences
        try {
            SharedPreferences prefs = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);
            String contactsString = prefs.getString("emergency_contacts", "");
            if (recipients.isEmpty() && contactsString != null && !contactsString.isEmpty()) {
                for (String c : contactsString.split(",")) {
                    if (c != null && !c.trim().isEmpty()) recipients.add(c.trim());
                }
            }
        } catch (Exception ignored) { }

        if (recipients.isEmpty()) {
            Log.e(TAG, "No SMS recipients available");
            return;
        }

        // Permission check
        if (android.content.pm.PackageManager.PERMISSION_GRANTED !=
            getApplicationContext().checkSelfPermission(android.Manifest.permission.SEND_SMS)) {
            Log.e(TAG, "SEND_SMS permission not granted");
            return;
        }

        try {
            SmsManager smsManager = SmsManager.getDefault();
            java.util.ArrayList<String> parts = smsManager.divideMessage(message);
            for (String to : recipients) {
                smsManager.sendMultipartTextMessage(to, null, parts, null, null);
                Log.d(TAG, "SOS SMS sent to: " + to);
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to send SOS SMS: " + e.getMessage());
        }
    }

    private void storeSOSInFirebase(Location location, String message) {
        if (userId == null) return;
        
        String alertId = String.valueOf(System.currentTimeMillis());
        
        Map<String, Object> alertData = new HashMap<>();
        alertData.put("alertId", alertId);
        alertData.put("userId", userId);
        alertData.put("message", message);
        alertData.put("timestamp", System.currentTimeMillis());
        alertData.put("alertType", "shake_sos");
        alertData.put("triggerMethod", "shake_detection");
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
        
        // Also notify parent
        notifyParentOfSOS(alertData);
    }

    private void notifyParentOfSOS(Map<String, Object> alertData) {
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
                                sendFirebaseNotification(parentId, alertData);
                                // Mirror to alerts/{parentId}/{childId}
                                Map<String, Object> concise = new HashMap<>();
                                concise.put("message", "SOS triggered!");
                                Object locObj = alertData.get("location");
                                if (locObj instanceof Map) {
                                    Map l = (Map) locObj;
                                    concise.put("lat", l.get("latitude"));
                                    concise.put("lng", l.get("longitude"));
                                }
                                concise.put("timestamp", System.currentTimeMillis());
                                databaseReference.child("alerts").child(parentId).child(userId).setValue(concise);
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

    private void sendFirebaseNotification(String parentId, Map<String, Object> alertData) {
        String message = "🚨 URGENT: Child triggered SOS by shaking device!";
        
        Map<String, Object> notificationData = new HashMap<>();
        notificationData.put("to", parentId);
        notificationData.put("title", "Silent Guardian - SOS Alert");
        notificationData.put("body", message);
        notificationData.put("alertType", "shake_sos");
        notificationData.put("timestamp", System.currentTimeMillis());
        notificationData.put("priority", "critical");
        notificationData.put("data", alertData);
        
        // Store notification in Firebase
        databaseReference.child("notifications")
            .child(parentId)
            .child(String.valueOf(System.currentTimeMillis()))
            .setValue(notificationData);
        
        Log.d(TAG, "SOS notification sent to parent: " + parentId);
    }

    private void playAlarmSound() {
        // Play a loud alarm sound
        try {
            // Release any existing player before creating a new one
            if (alarmPlayer != null) {
                alarmPlayer.release();
                alarmPlayer = null;
            }
            
            // Use system alarm sound
            alarmPlayer = android.media.MediaPlayer.create(this, android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI);
            if (alarmPlayer == null) {
                // Fallback to notification sound
                alarmPlayer = android.media.MediaPlayer.create(this, android.provider.Settings.System.DEFAULT_NOTIFICATION_URI);
            }
            
            if (alarmPlayer != null) {
                alarmPlayer.setVolume(1.0f, 1.0f);
                alarmPlayer.start();
                
                // Stop after 10 seconds
                new android.os.Handler().postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (alarmPlayer != null && alarmPlayer.isPlaying()) {
                            alarmPlayer.stop();
                        }
                        if (alarmPlayer != null) {
                            alarmPlayer.release();
                            alarmPlayer = null; // Set to null after releasing
                        }
                    }
                }, 10000);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error playing alarm sound: " + e.getMessage());
        }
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
            .setContentTitle("Silent Guardian")
            .setContentText("Shake detection active - Shake 3 times for SOS")
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        stopShakeDetection();
        
        // Clean up alarm player
        if (alarmPlayer != null) {
            try {
                if (alarmPlayer.isPlaying()) {
                    alarmPlayer.stop();
                }
                alarmPlayer.release();
                alarmPlayer = null;
            } catch (Exception e) {
                Log.e(TAG, "Error releasing alarm player: " + e.getMessage());
            }
        }
    }
}