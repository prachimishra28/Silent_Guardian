package com.example.silentguardian.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;

import com.google.android.gms.location.Geofence;
import com.google.android.gms.location.GeofencingClient;
import com.google.android.gms.location.GeofencingRequest;
import com.google.android.gms.location.LocationServices;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class GeofencingService extends Service {

    private static final String TAG = "GeofencingService";
    private static final String CHANNEL_ID = "geofencing_channel";
    private static final int NOTIFICATION_ID = 2;
    
    private GeofencingClient geofencingClient;
    private DatabaseReference databaseReference;
    private FirebaseAuth mAuth;
    private String userId;
    private List<Geofence> geofenceList;
    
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
        
        // Initialize geofencing client
        geofencingClient = LocationServices.getGeofencingClient(this);
        
        // Create notification channel
        createNotificationChannel();
        
        // Initialize geofence list
        geofenceList = new ArrayList<>();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();
            if ("START_GEOFENCING".equals(action)) {
                startGeofencing();
            } else if ("STOP_GEOFENCING".equals(action)) {
                stopGeofencing();
            } else if ("ADD_GEOFENCE".equals(action)) {
                double latitude = intent.getDoubleExtra("latitude", 0.0);
                double longitude = intent.getDoubleExtra("longitude", 0.0);
                float radius = intent.getFloatExtra("radius", 100.0f);
                String zoneName = intent.getStringExtra("zoneName");
                String zoneType = intent.getStringExtra("zoneType"); // "safe" or "danger"
                addGeofence(latitude, longitude, radius, zoneName, zoneType);
            } else if ("REMOVE_GEOFENCE".equals(action)) {
                String zoneId = intent.getStringExtra("zoneId");
                removeGeofence(zoneId);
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
                "Geofencing Monitoring",
                NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Background geofencing monitoring for safety zones");
            
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private void startGeofencing() {
        // Check if user is a child
        SharedPreferences prefs = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);
        String userType = prefs.getString("user_type", "");
        if (!"child".equals(userType)) {
            Log.d(TAG, "Geofencing only available for child accounts");
            return;
        }
        
        // Start foreground service
        startForeground(NOTIFICATION_ID, createNotification());
        
        // Load existing geofences from Firebase
        loadGeofencesFromFirebase();
        
        Log.d(TAG, "Geofencing service started");
    }

    private void stopGeofencing() {
        if (geofencingClient != null && !geofenceList.isEmpty()) {
            List<String> geofenceIds = new ArrayList<>();
            for (Geofence geofence : geofenceList) {
                geofenceIds.add(geofence.getRequestId());
            }
            
            if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                geofencingClient.removeGeofences(geofenceIds)
                    .addOnSuccessListener(aVoid -> {
                        Log.d(TAG, "Geofences removed successfully");
                        geofenceList.clear();
                    })
                    .addOnFailureListener(e -> {
                        Log.e(TAG, "Error removing geofences: " + e.getMessage());
                    });
            }
        }
        
        stopForeground(true);
        stopSelf();
        Log.d(TAG, "Geofencing service stopped");
    }

    private void loadGeofencesFromFirebase() {
        if (userId == null) return;
        
        // For child users, load geofences from parent's geofences
        databaseReference.child("users").child(userId).child("parentUID")
            .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                @Override
                public void onDataChange(@NonNull com.google.firebase.database.DataSnapshot parentSnapshot) {
                    String parentId = parentSnapshot.getValue(String.class);
                    if (parentId == null || parentId.isEmpty()) {
                        Log.d(TAG, "Child has no parent, no geofences to load");
                        return;
                    }
                    
                    // Load geofences from parent's geofences
                    databaseReference.child("users").child(parentId).child("geofences")
                        .addValueEventListener(new com.google.firebase.database.ValueEventListener() {
                @Override
                public void onDataChange(@NonNull com.google.firebase.database.DataSnapshot dataSnapshot) {
                    List<Geofence> newGeofenceList = new ArrayList<>();
                    
                    for (com.google.firebase.database.DataSnapshot snapshot : dataSnapshot.getChildren()) {
                        try {
                            Double latitude = snapshot.child("latitude").getValue(Double.class);
                            Double longitude = snapshot.child("longitude").getValue(Double.class);
                            Double radius = snapshot.child("radius").getValue(Double.class);
                            String zoneName = snapshot.child("zoneName").getValue(String.class);
                            String zoneType = snapshot.child("zoneType").getValue(String.class);
                            String zoneId = snapshot.getKey();
                            
                            if (latitude != null && longitude != null && radius != null && zoneName != null && zoneType != null) {
                                Geofence geofence = new Geofence.Builder()
                                    .setRequestId(zoneId)
                                    .setCircularRegion(latitude, longitude, radius.floatValue())
                                    .setExpirationDuration(Geofence.NEVER_EXPIRE)
                                    .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER | Geofence.GEOFENCE_TRANSITION_EXIT)
                                    .build();
                                
                                newGeofenceList.add(geofence);
                            }
                        } catch (Exception e) {
                            Log.e(TAG, "Error parsing geofence data: " + e.getMessage());
                        }
                    }
                    
                            if (!newGeofenceList.isEmpty()) {
                                addGeofencesToGoogle(newGeofenceList);
                            }
                        }
                        
                        @Override
                        public void onCancelled(@NonNull com.google.firebase.database.DatabaseError databaseError) {
                            Log.e(TAG, "Error loading geofences: " + databaseError.getMessage());
                        }
                    });
                }
                
                @Override
                public void onCancelled(@NonNull com.google.firebase.database.DatabaseError databaseError) {
                    Log.e(TAG, "Error getting parent UID: " + databaseError.getMessage());
                }
            });
    }

    private void addGeofencesToGoogle(List<Geofence> geofences) {
        if (geofences.isEmpty()) return;
        
        GeofencingRequest.Builder builder = new GeofencingRequest.Builder();
        builder.setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER);
        builder.addGeofences(geofences);
        
        GeofencingRequest geofencingRequest = builder.build();
        
        Intent intent = new Intent(this, GeofenceBroadcastReceiver.class);
        PendingIntent geofencePendingIntent = PendingIntent.getBroadcast(
            this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        
        if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            geofencingClient.addGeofences(geofencingRequest, geofencePendingIntent)
                .addOnSuccessListener(aVoid -> {
                    Log.d(TAG, "Geofences added successfully");
                    geofenceList.addAll(geofences);
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Error adding geofences: " + e.getMessage());
                });
        }
    }

    private void addGeofence(double latitude, double longitude, float radius, String zoneName, String zoneType) {
        String zoneId = userId + "_" + System.currentTimeMillis();
        
        // Create geofence
        Geofence geofence = new Geofence.Builder()
            .setRequestId(zoneId)
            .setCircularRegion(latitude, longitude, radius)
            .setExpirationDuration(Geofence.NEVER_EXPIRE)
            .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER | Geofence.GEOFENCE_TRANSITION_EXIT)
            .build();
        
        // Add to Google Play Services
        List<Geofence> singleGeofenceList = new ArrayList<>();
        singleGeofenceList.add(geofence);
        addGeofencesToGoogle(singleGeofenceList);
        
        // Store in Firebase
        Map<String, Object> geofenceData = new HashMap<>();
        geofenceData.put("latitude", latitude);
        geofenceData.put("longitude", longitude);
        geofenceData.put("radius", radius);
        geofenceData.put("zoneName", zoneName);
        geofenceData.put("zoneType", zoneType);
        geofenceData.put("createdAt", System.currentTimeMillis());
        geofenceData.put("userId", userId);
        
        databaseReference.child("geofences").child(userId).child(zoneId).setValue(geofenceData);
        
        Log.d(TAG, "Geofence added: " + zoneName + " (" + zoneType + ")");
    }

    private void removeGeofence(String zoneId) {
        if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            List<String> geofenceIds = new ArrayList<>();
            geofenceIds.add(zoneId);
            
            geofencingClient.removeGeofences(geofenceIds)
                .addOnSuccessListener(aVoid -> {
                    // Remove from local list
                    geofenceList.removeIf(geofence -> geofence.getRequestId().equals(zoneId));
                    
                    // Remove from Firebase
                    databaseReference.child("geofences").child(userId).child(zoneId).removeValue();
                    
                    Log.d(TAG, "Geofence removed: " + zoneId);
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Error removing geofence: " + e.getMessage());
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
            .setContentText("Geofencing monitoring active")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        stopGeofencing();
    }
}
