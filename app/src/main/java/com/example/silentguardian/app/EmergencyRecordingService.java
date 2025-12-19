package com.example.silentguardian.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class EmergencyRecordingService extends Service {

    private static final String TAG = "EmergencyRecordingService";
    private static final String CHANNEL_ID = "emergency_recording_channel";
    private static final int NOTIFICATION_ID = 5;
    
    private DatabaseReference databaseReference;
    private FirebaseAuth mAuth;
    private String userId;
    private FusedLocationProviderClient fusedLocationClient;
    
    private MediaRecorder audioRecorder;
    private boolean isRecording = false;
    private String recordingPath;
    private String triggerType = "unknown";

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
        
        // Create notification channel
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();
            if ("START_EMERGENCY_RECORDING".equals(action)) {
                triggerType = intent.getStringExtra("trigger_type");
                if (triggerType == null) triggerType = "unknown";
                
                double latitude = intent.getDoubleExtra("latitude", 0.0);
                double longitude = intent.getDoubleExtra("longitude", 0.0);
                
                startEmergencyRecording(latitude, longitude);
            } else if ("STOP_EMERGENCY_RECORDING".equals(action)) {
                stopEmergencyRecording();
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
                "Emergency Recording",
                NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription("Emergency audio and video recording");
            
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private void startEmergencyRecording(double latitude, double longitude) {
        // Check if user is a child
        SharedPreferences prefs = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);
        String userType = prefs.getString("user_type", "");
        if (!"child".equals(userType)) {
            Log.d(TAG, "Emergency recording only available for child accounts");
            return;
        }
        
        if (isRecording) {
            Log.d(TAG, "Emergency recording already in progress");
            return;
        }
        
        // Start foreground service
        startForeground(NOTIFICATION_ID, createNotification());
        
        // Start audio recording
        startAudioRecording();
        
        // Store emergency event
        storeEmergencyRecordingEvent(latitude, longitude);
        
        Log.d(TAG, "Emergency recording started - Trigger: " + triggerType);
    }

    private void startAudioRecording() {
        if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Log.e(TAG, "Audio recording permission not granted");
            return;
        }

        try {
            audioRecorder = new MediaRecorder();
            audioRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            audioRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            
            // Create recording file
            File recordingsDir = new File(getExternalFilesDir(null), "emergency_recordings");
            if (!recordingsDir.exists()) {
                recordingsDir.mkdirs();
            }
            
            String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
            recordingPath = new File(recordingsDir, "emergency_" + triggerType + "_" + timestamp + ".mp4").getAbsolutePath();
            
            audioRecorder.setOutputFile(recordingPath);
            audioRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            
            audioRecorder.prepare();
            audioRecorder.start();
            
            isRecording = true;
            
            Log.d(TAG, "Audio recording started: " + recordingPath);
            
        } catch (IOException e) {
            Log.e(TAG, "Failed to start audio recording: " + e.getMessage());
        }
    }

    private void stopEmergencyRecording() {
        if (isRecording && audioRecorder != null) {
            try {
                audioRecorder.stop();
                audioRecorder.release();
                audioRecorder = null;
                
                isRecording = false;
                
                // Upload recording to Firebase Storage (if needed)
                uploadRecordingToFirebase();
                
                Log.d(TAG, "Emergency recording stopped: " + recordingPath);
                
            } catch (RuntimeException e) {
                Log.e(TAG, "Failed to stop audio recording: " + e.getMessage());
            }
        }
        
        stopForeground(true);
        stopSelf();
    }

    private void storeEmergencyRecordingEvent(double latitude, double longitude) {
        if (userId == null) return;
        
        String eventId = String.valueOf(System.currentTimeMillis());
        
        Map<String, Object> eventData = new HashMap<>();
        eventData.put("eventId", eventId);
        eventData.put("userId", userId);
        eventData.put("eventType", "emergency_recording");
        eventData.put("triggerType", triggerType);
        eventData.put("recordingPath", recordingPath);
        eventData.put("timestamp", System.currentTimeMillis());
        eventData.put("date", new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date()));
        eventData.put("time", new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date()));
        eventData.put("status", "recording");
        
        if (latitude != 0.0 && longitude != 0.0) {
            Map<String, Object> locationData = new HashMap<>();
            locationData.put("latitude", latitude);
            locationData.put("longitude", longitude);
            eventData.put("location", locationData);
        }
        
        databaseReference.child("emergency_recordings")
            .child(userId)
            .child(eventId)
            .setValue(eventData);
    }

    private void uploadRecordingToFirebase() {
        // This would typically upload to Firebase Storage
        // For now, we'll just store the file path in the database
        if (userId == null || recordingPath == null) return;
        
        String eventId = String.valueOf(System.currentTimeMillis());
        
        Map<String, Object> recordingData = new HashMap<>();
        recordingData.put("recordingId", eventId);
        recordingData.put("userId", userId);
        recordingData.put("filePath", recordingPath);
        recordingData.put("triggerType", triggerType);
        recordingData.put("timestamp", System.currentTimeMillis());
        recordingData.put("status", "completed");
        recordingData.put("duration", "unknown"); // Could calculate actual duration
        
        databaseReference.child("emergency_recordings")
            .child(userId)
            .child(eventId)
            .child("recording_info")
            .setValue(recordingData);
        
        Log.d(TAG, "Recording info stored in Firebase");
    }

    private Notification createNotification() {
        Intent notificationIntent = new Intent(this, ChildDashboardActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
            this, 0, notificationIntent, 
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        
        return new NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Silent Guardian - Emergency Recording")
            .setContentText("Recording audio evidence...")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setAutoCancel(false)
            .build();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (isRecording) {
            stopEmergencyRecording();
        }
    }
}
