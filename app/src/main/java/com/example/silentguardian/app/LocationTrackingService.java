package com.example.silentguardian.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Build;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class LocationTrackingService extends Service {

    private static final String TAG = "LocationTrackingService";
    private static final String CHANNEL_ID = "location_tracking_channel";
    private static final int NOTIFICATION_ID = 1;
    
    private FusedLocationProviderClient fusedLocationClient;
    private LocationCallback locationCallback;
    private DatabaseReference databaseReference;
    private FirebaseAuth mAuth;
    private String userId;
    
    private boolean isTracking = false;
    private long lastLocationUpdate = 0;
    private static final long MIN_UPDATE_INTERVAL = 10000; // 10 seconds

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
            if ("START_TRACKING".equals(action)) {
                startLocationTracking();
            } else if ("STOP_TRACKING".equals(action)) {
                stopLocationTracking();
            }
        }
        
        return START_STICKY; // Restart service if killed
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "Location Tracking",
                NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Background location tracking for child safety");
            
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private void startLocationTracking() {
        if (isTracking) {
            return;
        }
        
        // Check if user is a child
        SharedPreferences prefs = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);
        String userType = prefs.getString("user_type", "");
        if (!"child".equals(userType)) {
            Log.d(TAG, "Location tracking only available for child accounts");
            return;
        }
        
        // Start foreground service
        startForeground(NOTIFICATION_ID, createNotification());
        
        // Create location request
        LocationRequest locationRequest = LocationRequest.create();
        locationRequest.setInterval(15000); // Update every 15 seconds
        locationRequest.setFastestInterval(10000); // Fastest update every 10 seconds
        locationRequest.setPriority(LocationRequest.PRIORITY_HIGH_ACCURACY);
        locationRequest.setSmallestDisplacement(10); // Update if moved 10 meters
        
        // Create location callback
        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult locationResult) {
                if (locationResult != null) {
                    Location location = locationResult.getLastLocation();
                    if (location != null) {
                        updateLocationInFirebase(location);
                    }
                }
            }
        };
        
        // Start location updates
        if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, Looper.getMainLooper());
            isTracking = true;
            Log.d(TAG, "Location tracking started");
        } else {
            Log.e(TAG, "Location permission not granted");
        }
    }

    private void stopLocationTracking() {
        if (locationCallback != null) {
            fusedLocationClient.removeLocationUpdates(locationCallback);
        }
        
        isTracking = false;
        stopForeground(true);
        stopSelf();
        Log.d(TAG, "Location tracking stopped");
    }

    private void updateLocationInFirebase(Location location) {
        long currentTime = System.currentTimeMillis();
        
        // Throttle updates to prevent excessive Firebase writes
        if (currentTime - lastLocationUpdate < MIN_UPDATE_INTERVAL) {
            return;
        }
        
        lastLocationUpdate = currentTime;
        
        if (userId == null) {
            Log.e(TAG, "User ID is null, cannot update location");
            return;
        }
        
        try {
            // Create location data
            java.util.Map<String, Object> locationData = new java.util.HashMap<>();
            locationData.put("latitude", location.getLatitude());
            locationData.put("longitude", location.getLongitude());
            locationData.put("accuracy", location.getAccuracy());
            locationData.put("timestamp", currentTime);
            locationData.put("provider", location.getProvider());
            locationData.put("speed", location.getSpeed());
            locationData.put("bearing", location.getBearing());
            locationData.put("altitude", location.getAltitude());
            
            // Update latest location
            databaseReference.child("live_locations")
                .child(userId)
                .child("latest")
                .setValue(locationData);

            // Also mirror to users/{uid}/location for simpler reads
            java.util.Map<String, Object> concise = new java.util.HashMap<>();
            concise.put("lat", location.getLatitude());
            concise.put("lng", location.getLongitude());
            concise.put("timestamp", currentTime);
            databaseReference.child("users")
                .child(userId)
                .child("location")
                .setValue(concise);
            
            // Store location history
            String locationId = String.valueOf(currentTime);
            databaseReference.child("location_history")
                .child(userId)
                .child(locationId)
                .setValue(locationData);
            
            // Update user's last seen
            databaseReference.child("users")
                .child(userId)
                .child("last_seen")
                .setValue(currentTime);
            
            // Update daily statistics
            updateDailyStatistics(location);
            
            Log.d(TAG, "Location updated in Firebase: " + location.getLatitude() + ", " + location.getLongitude());
            
        } catch (Exception e) {
            Log.e(TAG, "Error updating location in Firebase", e);
        }
    }

    private void updateDailyStatistics(Location location) {
        if (userId == null) return;
        
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
        
        // Get previous location to calculate distance
        databaseReference.child("location_history")
            .child(userId)
            .orderByKey()
            .limitToLast(1)
            .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                @Override
                public void onDataChange(@NonNull com.google.firebase.database.DataSnapshot dataSnapshot) {
                    if (dataSnapshot.exists()) {
                        for (com.google.firebase.database.DataSnapshot snapshot : dataSnapshot.getChildren()) {
                            Double prevLat = snapshot.child("latitude").getValue(Double.class);
                            Double prevLng = snapshot.child("longitude").getValue(Double.class);
                            
                            if (prevLat != null && prevLng != null) {
                                float[] results = new float[1];
                                Location.distanceBetween(
                                    prevLat, prevLng,
                                    location.getLatitude(), location.getLongitude(),
                                    results
                                );
                                
                                float distance = results[0]; // Distance in meters
                                
                                // Update daily distance
                                databaseReference.child("daily_statistics")
                                    .child(userId)
                                    .child(today)
                                    .child("distance")
                                    .getRef()
                                    .runTransaction(new com.google.firebase.database.Transaction.Handler() {
                                        @Override
                                        public com.google.firebase.database.Transaction.Result doTransaction(com.google.firebase.database.MutableData mutableData) {
                                            Double currentDistance = mutableData.getValue(Double.class);
                                            if (currentDistance == null) {
                                                mutableData.setValue(distance);
                                            } else {
                                                mutableData.setValue(currentDistance + distance);
                                            }
                                            return com.google.firebase.database.Transaction.success(mutableData);
                                        }
                                        
                                        @Override
                                        public void onComplete(com.google.firebase.database.DatabaseError databaseError, boolean committed, com.google.firebase.database.DataSnapshot dataSnapshot) {
                                            // Transaction completed
                                        }
                                    });
                            }
                        }
                    }
                }
                
                @Override
                public void onCancelled(@NonNull com.google.firebase.database.DatabaseError databaseError) {
                    Log.e(TAG, "Error getting previous location", databaseError.toException());
                }
            });
    }

    private Notification createNotification() {
        Intent notificationIntent = new Intent(this, ChildDashboardActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
            this, 0, notificationIntent, 
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        
        return new NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Silent Guardian")
            .setContentText("Location tracking active")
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
        stopLocationTracking();
    }
}
