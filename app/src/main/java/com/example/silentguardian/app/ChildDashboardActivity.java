package com.example.silentguardian.app;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.provider.Settings;
import android.telephony.SmsManager;
import android.widget.Button;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Transaction;
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.database.MutableData;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ChildDashboardActivity extends AppCompatActivity {

    private static final int PERMISSION_REQUEST_CODE = 100;
    private static final int VIDEO_RECORD_REQUEST_CODE = 200;
    
    private Button sosButton, panicAlarmButton, connectParentButton, recordVideoButton;
    private Button shareLocationButton, profileButton, logoutButton;
    private Switch locationSwitch;
    private TextView statusText, parentStatusText;
    private TextView inviteCodeText;
    
    private FusedLocationProviderClient fusedLocationClient;
    private boolean isLocationSharing = false;
    private LocationCallback locationCallback;
    
    private FirebaseAuth mAuth;
    private DatabaseReference databaseReference;
    private String userId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_child_dashboard);

        // Initialize Firebase
        mAuth = FirebaseAuth.getInstance();
        databaseReference = FirebaseDatabase.getInstance().getReference();
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser != null) {
            userId = currentUser.getUid();
        }

        // Initialize location client
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        // Initialize views
        initializeViews();
        
        // Set up click listeners
        setupClickListeners();
        
        // Request permissions
        requestPermissions();
        
        // Check parent connection status
        checkParentConnection();
        // Load and display invite code
        loadAndDisplayInviteCode();
        
        // Update status
        updateStatus();
        
        // Start all background services
        startAllBackgroundServices();

        // Request to ignore battery optimizations for background reliability
        requestIgnoreBatteryOptimizations();
    }

    private void initializeViews() {
        sosButton = findViewById(R.id.sosButton);
        panicAlarmButton = findViewById(R.id.panicAlarmButton);
        connectParentButton = findViewById(R.id.connectParentButton);
        recordVideoButton = findViewById(R.id.recordVideoButton);
        shareLocationButton = findViewById(R.id.shareLocationButton);
        profileButton = findViewById(R.id.profileButton);
        logoutButton = findViewById(R.id.logoutButton);
        locationSwitch = findViewById(R.id.locationSwitch);
        statusText = findViewById(R.id.statusText);
        parentStatusText = findViewById(R.id.parentStatusText);
        inviteCodeText = findViewById(R.id.inviteCodeText);
    }

    private void loadAndDisplayInviteCode() {
        if (userId == null) {
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            databaseReference.child("users").child(userId).child("inviteCode")
                .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull com.google.firebase.database.DataSnapshot snapshot) {
                        String code = snapshot.getValue(String.class);
                        if (code == null || code.isEmpty()) {
                            // generate and save a new code
                            String newCode = generateInviteCodeFromUid(userId);
                            databaseReference.child("users").child(userId).child("inviteCode").setValue(newCode)
                                .addOnSuccessListener(aVoid -> {
                                    databaseReference.child("invite_codes").child(newCode).setValue(userId);
                                    if (inviteCodeText != null) inviteCodeText.setText("Your Code: " + newCode);
                                })
                                .addOnFailureListener(e -> Toast.makeText(ChildDashboardActivity.this, "Failed to generate invite code", Toast.LENGTH_SHORT).show());
                        } else {
                            databaseReference.child("invite_codes").child(code).setValue(userId);
                            if (inviteCodeText != null) inviteCodeText.setText("Your Code: " + code);
                        }
                    }
                    @Override
                    public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) {
                        Toast.makeText(ChildDashboardActivity.this, "Firebase Database Error", Toast.LENGTH_SHORT).show();
                    }
                });
        } catch (Exception e) {
            Toast.makeText(this, "Failed to load invite code", Toast.LENGTH_SHORT).show();
        }
    }

    private String generateInviteCodeFromUid(String uid) {
        // Simple: Use first 6 characters of UID, uppercase
        if (uid == null || uid.isEmpty()) {
            return "XXXXXX";
        }
        String clean = uid.replaceAll("[^A-Za-z0-9]", "").toUpperCase();
        if (clean.length() >= 6) {
            return clean.substring(0, 6);
        }
        // Pad with X if UID is too short
        return (clean + "XXXXXX").substring(0, 6);
    }

    private void setupClickListeners() {
        sosButton.setOnClickListener(v -> triggerSOS());
        panicAlarmButton.setOnClickListener(v -> triggerPanicAlarm());
        connectParentButton.setOnClickListener(v -> showParentConnectionDialog());
        recordVideoButton.setOnClickListener(v -> startVideoRecording());
        shareLocationButton.setOnClickListener(v -> shareLocationNow());
        profileButton.setOnClickListener(v -> openProfile());
        logoutButton.setOnClickListener(v -> logout());
        
        locationSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                startLocationSharing();
            } else {
                stopLocationSharing();
            }
        });
    }

    private void requestPermissions() {
        String[] permissions = {
            Manifest.permission.SEND_SMS,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_BACKGROUND_LOCATION,
            Manifest.permission.CAMERA,
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
            Manifest.permission.FOREGROUND_SERVICE,
            Manifest.permission.FOREGROUND_SERVICE_LOCATION,
            Manifest.permission.FOREGROUND_SERVICE_DATA_SYNC,
            Manifest.permission.VIBRATE,
            Manifest.permission.POST_NOTIFICATIONS
        };

        boolean allPermissionsGranted = true;
        for (String permission : permissions) {
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                allPermissionsGranted = false;
                break;
            }
        }

        if (!allPermissionsGranted) {
            ActivityCompat.requestPermissions(this, permissions, PERMISSION_REQUEST_CODE);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE) {
            boolean allGranted = true;
            for (int result : grantResults) {
                if (result != PackageManager.PERMISSION_GRANTED) {
                    allGranted = false;
                    break;
                }
            }
            if (!allGranted) {
                Toast.makeText(this, "Some permissions are required for safety features", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void triggerSOS() {
        // Get current location
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            fusedLocationClient.getLastLocation()
                .addOnSuccessListener(this, new OnSuccessListener<Location>() {
                    @Override
                    public void onSuccess(Location location) {
                        sendSOSAlert(location);
                    }
                });
        } else {
            sendSOSAlert(null);
        }
        
        // Check if offline and send SMS
        if (NetworkStateReceiver.isDeviceOffline(this)) {
            NetworkStateReceiver.sendOfflineEmergencySMS(this, "sos");
        }
    }

    private void triggerPanicAlarm() {
        new AlertDialog.Builder(this)
            .setTitle("🚨 PANIC ALARM")
            .setMessage("This will activate a loud alarm and send your location to your parent. Continue?")
            .setPositiveButton("ACTIVATE ALARM", (dialog, which) -> {
                startPanicAlarm();
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void startPanicAlarm() {
        // Start panic alarm service
        Intent panicIntent = new Intent(this, PanicAlarmService.class);
        panicIntent.setAction("START_PANIC_ALARM");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(panicIntent);
        } else {
            startService(panicIntent);
        }
        
        // Show stop alarm button
        panicAlarmButton.setText("🛑 STOP ALARM");
        panicAlarmButton.setBackgroundColor(getResources().getColor(android.R.color.holo_red_dark, getTheme()));
        panicAlarmButton.setOnClickListener(v -> stopPanicAlarm());
        
        Toast.makeText(this, "🚨 PANIC ALARM ACTIVATED! 🚨", Toast.LENGTH_LONG).show();
    }

    private void stopPanicAlarm() {
        // Stop panic alarm service
        Intent panicIntent = new Intent(this, PanicAlarmService.class);
        panicIntent.setAction("STOP_PANIC_ALARM");
        startService(panicIntent);
        
        // Reset button
        panicAlarmButton.setText("🚨 PANIC ALARM");
        panicAlarmButton.setBackgroundColor(getResources().getColor(android.R.color.holo_orange_dark, getTheme()));
        panicAlarmButton.setOnClickListener(v -> triggerPanicAlarm());
        
        Toast.makeText(this, "Panic alarm stopped", Toast.LENGTH_SHORT).show();
    }

    private void sendSOSAlert(Location location) {
        String message = "🚨 EMERGENCY ALERT 🚨\n\n";
        message += "I need immediate help!\n";
        message += "Time: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date()) + "\n";
        
        if (location != null) {
            message += "Location: https://maps.google.com/?q=" + location.getLatitude() + "," + location.getLongitude() + "\n";
            message += "Coordinates: " + location.getLatitude() + ", " + location.getLongitude() + "\n";
        } else {
            message += "Location: Unable to get current location\n";
        }
        
        message += "\nPlease contact emergency services if I don't respond.";
        message += "\n\nSent via Silent Guardian Safety App";

        // Get emergency contacts from user preferences
        SharedPreferences prefs = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);
        String contactsString = prefs.getString("emergency_contacts", "");
        String[] emergencyContacts;
        
        if (contactsString.isEmpty()) {
            // Default contacts if none set
            emergencyContacts = new String[]{"+1234567890", "+0987654321"};
        } else {
            emergencyContacts = contactsString.split(",");
        }
        
        int successCount = 0;
        try {
            SmsManager smsManager = SmsManager.getDefault();
            for (String contact : emergencyContacts) {
                try {
                    smsManager.sendTextMessage(contact, null, message, null, null);
                    successCount++;
                } catch (Exception e) {
                    // Individual contact failed, continue with others
                }
            }
            
            if (successCount > 0) {
                Toast.makeText(this, "SOS Alert sent to " + successCount + " emergency contacts!", Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, "Failed to send SMS. Check phone permissions.", Toast.LENGTH_LONG).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Failed to send SOS alert: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }

        // Store in Firebase for backup
        if (mAuth.getCurrentUser() != null) {
            String alertId = String.valueOf(System.currentTimeMillis());
            
            java.util.Map<String, Object> alertData = new java.util.HashMap<>();
            alertData.put("message", message);
            alertData.put("timestamp", System.currentTimeMillis());
            alertData.put("user_id", userId);
            alertData.put("location_included", location != null);
            alertData.put("contacts_notified", emergencyContacts.length);
            alertData.put("status", "sent");
            alertData.put("sms_success_count", successCount);
            
            if (location != null) {
                java.util.Map<String, Object> locationData = new java.util.HashMap<>();
                locationData.put("latitude", location.getLatitude());
                locationData.put("longitude", location.getLongitude());
                locationData.put("accuracy", location.getAccuracy());
                locationData.put("provider", location.getProvider());
                alertData.put("location", locationData);
            }
            
            databaseReference.child("emergency_alerts")
                .child(userId)
                .child(alertId)
                .setValue(alertData);

            // Also mirror to alerts/{parentUID}/{childUID}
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
                                    java.util.Map<String, Object> concise = new java.util.HashMap<>();
                                    concise.put("message", "SOS triggered!");
                                    if (location != null) {
                                        concise.put("lat", location.getLatitude());
                                        concise.put("lng", location.getLongitude());
                                    }
                                    concise.put("timestamp", System.currentTimeMillis());
                                    databaseReference.child("alerts").child(parentId).child(userId).setValue(concise);
                                }
                            }
                        }
                    }
                    @Override
                    public void onCancelled(com.google.firebase.database.DatabaseError databaseError) { }
                });
        }
    }

    private void showParentConnectionDialog() {
        android.view.View dialogView = getLayoutInflater().inflate(R.layout.dialog_parent_connection, null);
        android.widget.EditText emailOrCodeInput = dialogView.findViewById(R.id.parentEmailOrCode);
        android.widget.Button generateCodeButton = dialogView.findViewById(R.id.generateInviteCodeButton);
        
        ParentChildLinkingFirestore linking = new ParentChildLinkingFirestore(this);
        
        new android.app.AlertDialog.Builder(this)
            .setView(dialogView)
            .setPositiveButton("Connect", (dialog, which) -> {
                String emailOrCode = emailOrCodeInput.getText().toString().trim();
                if (!emailOrCode.isEmpty()) {
                    linking.connectChildToParent(emailOrCode, new ParentChildLinkingFirestore.LinkingCallback() {
                        @Override
                        public void onSuccess(String message) {
                            runOnUiThread(() -> {
                                Toast.makeText(ChildDashboardActivity.this, message, Toast.LENGTH_LONG).show();
                                checkParentConnection();
                            });
                        }
                        
                        @Override
                        public void onError(String error) {
                            runOnUiThread(() -> {
                                Toast.makeText(ChildDashboardActivity.this, error, Toast.LENGTH_LONG).show();
                            });
                        }
                    });
                } else {
                    Toast.makeText(this, "Please enter parent's email or invite code", Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
        
        generateCodeButton.setOnClickListener(v -> {
            linking.generateParentInviteCode(new ParentChildLinkingFirestore.LinkingCallback() {
                @Override
                public void onSuccess(String message) {
                    runOnUiThread(() -> {
                        Toast.makeText(ChildDashboardActivity.this, message, Toast.LENGTH_LONG).show();
                    });
                }
                
                @Override
                public void onError(String error) {
                    runOnUiThread(() -> {
                        Toast.makeText(ChildDashboardActivity.this, error, Toast.LENGTH_LONG).show();
                    });
                }
            });
        });
    }

    private void startVideoRecording() {
        if (userId == null) {
            Toast.makeText(this, "User not authenticated", Toast.LENGTH_SHORT).show();
            return;
        }
        
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Camera permission required for video recording", Toast.LENGTH_SHORT).show();
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, PERMISSION_REQUEST_CODE);
            return;
        }
        
        Intent intent = new Intent(MediaStore.ACTION_VIDEO_CAPTURE);
        intent.putExtra(MediaStore.EXTRA_DURATION_LIMIT, 300); // 5 minutes max
        intent.putExtra(MediaStore.EXTRA_VIDEO_QUALITY, 1); // High quality
        
        if (intent.resolveActivity(getPackageManager()) != null) {
            startActivityForResult(intent, VIDEO_RECORD_REQUEST_CODE);
        } else {
            Toast.makeText(this, "No camera app available", Toast.LENGTH_SHORT).show();
        }
    }

    private void shareLocationNow() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            fusedLocationClient.getLastLocation()
                .addOnSuccessListener(this, new OnSuccessListener<Location>() {
                    @Override
                    public void onSuccess(Location location) {
                        if (location != null) {
                            recordLocation(location, false);
                            String mapsLink = "https://maps.google.com/?q=" + location.getLatitude() + "," + location.getLongitude();

                            String locationMessage = "📍 My Current Location\n\n";
                            locationMessage += "Time: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date()) + "\n";
                            locationMessage += "Coordinates: " + location.getLatitude() + ", " + location.getLongitude() + "\n";
                            locationMessage += "Accuracy: " + location.getAccuracy() + " meters\n";
                            locationMessage += "Google Maps: " + mapsLink + "\n\n";
                            locationMessage += "Sent via Silent Guardian App";

                            showShareOptions(locationMessage, mapsLink);

                        } else {
                            Toast.makeText(ChildDashboardActivity.this, "Location not available", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
        } else {
            Toast.makeText(this, "Location permission required", Toast.LENGTH_SHORT).show();
        }
    }

    private void showShareOptions(String locationMessage, String mapsLink) {
        String[] options = {"SMS", "WhatsApp", "Copy Link", "Share via Other Apps"};
        
        new AlertDialog.Builder(this)
            .setTitle("Share Location")
            .setItems(options, (dialog, which) -> {
                switch (which) {
                    case 0: // SMS
                        shareViaSMS(locationMessage);
                        break;
                    case 1: // WhatsApp
                        shareViaWhatsApp(mapsLink);
                        break;
                    case 2: // Copy Link
                        copyToClipboard(mapsLink);
                        break;
                    case 3: // Other Apps
                        shareViaOtherApps(locationMessage);
                        break;
                }
            })
            .show();
    }

    private void shareViaSMS(String message) {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) {
            Intent smsIntent = new Intent(Intent.ACTION_SENDTO);
            smsIntent.setData(Uri.parse("smsto:"));
            smsIntent.putExtra("sms_body", message);
            startActivity(smsIntent);
        } else {
            Toast.makeText(this, "SMS permission required", Toast.LENGTH_SHORT).show();
        }
    }

    private void shareViaWhatsApp(String mapsLink) {
        try {
            Intent whatsappIntent = new Intent(Intent.ACTION_SEND);
            whatsappIntent.setType("text/plain");
            whatsappIntent.setPackage("com.whatsapp");
            whatsappIntent.putExtra(Intent.EXTRA_TEXT, "📍 My Location: " + mapsLink);
            startActivity(whatsappIntent);
        } catch (Exception e) {
            // WhatsApp not installed, fallback to general sharing
            shareViaOtherApps("📍 My Location: " + mapsLink);
        }
    }

    private void copyToClipboard(String text) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = ClipData.newPlainText("Location Link", text);
        clipboard.setPrimaryClip(clip);
        Toast.makeText(this, "Location link copied to clipboard", Toast.LENGTH_SHORT).show();
    }

    private void shareViaOtherApps(String message) {
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_TEXT, message);
        startActivity(Intent.createChooser(shareIntent, "Share Location"));
    }

    private void startLocationSharing() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Location permission required for live tracking", Toast.LENGTH_SHORT).show();
            locationSwitch.setChecked(false);
            return;
        }
        
        isLocationSharing = true;
        statusText.setText("📍 Location: On");
        statusText.setBackgroundColor(getResources().getColor(android.R.color.holo_green_dark, getTheme()));
        
        // Store location tracking preference
        SharedPreferences prefs = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);
        prefs.edit().putBoolean("location_tracking_enabled", true).apply();
        
        // Start background location service
        Intent serviceIntent = new Intent(this, LocationTrackingService.class);
        serviceIntent.setAction("START_TRACKING");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent);
        } else {
            startService(serviceIntent);
        }
        
        // Also start immediate location updates for real-time sharing
        LocationRequest locationRequest = LocationRequest.create();
        locationRequest.setInterval(10000); // Update every 10 seconds
        locationRequest.setFastestInterval(5000); // Fastest update every 5 seconds
        locationRequest.setPriority(LocationRequest.PRIORITY_HIGH_ACCURACY);
        
        // Create location callback
        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(LocationResult locationResult) {
                if (locationResult != null) {
                    Location location = locationResult.getLastLocation();
                    if (location != null) {
                        shareLiveLocation(location);
                    }
                }
            }
        };
        
        // Start location updates
        fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, null);
        
        Toast.makeText(this, "Location sharing started. Your parent can now see your location.", Toast.LENGTH_LONG).show();
    }
    
    private void stopLocationSharing() {
        if (locationCallback != null) {
            fusedLocationClient.removeLocationUpdates(locationCallback);
        }
        
        // Stop background location service
        Intent serviceIntent = new Intent(this, LocationTrackingService.class);
        serviceIntent.setAction("STOP_TRACKING");
        startService(serviceIntent);
        
        // Store location tracking preference
        SharedPreferences prefs = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);
        prefs.edit().putBoolean("location_tracking_enabled", false).apply();
        
        isLocationSharing = false;
        statusText.setText("📍 Location: Off");
        statusText.setBackgroundColor(getResources().getColor(android.R.color.holo_red_dark, getTheme()));
        
        Toast.makeText(this, "Location sharing stopped.", Toast.LENGTH_SHORT).show();
    }
    
    private void shareLiveLocation(Location location) {
        recordLocation(location, true);
    }

    private void recordLocation(Location location, boolean fromLiveTracking) {
        if (userId == null) return;

        long timestamp = System.currentTimeMillis();
        String dateKey = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date(timestamp));

        try {
            String displayName = null;
            FirebaseUser current = mAuth.getCurrentUser();
            if (current != null) {
                displayName = current.getDisplayName();
                if ((displayName == null || displayName.isEmpty()) && current.getEmail() != null) {
                    displayName = current.getEmail().split("@")[0];
                }
            }
            if (displayName == null || displayName.isEmpty()) {
                displayName = "Child";
            }

            java.util.Map<String, Object> latestData = new java.util.HashMap<>();
            latestData.put("latitude", location.getLatitude());
            latestData.put("longitude", location.getLongitude());
            latestData.put("accuracy", location.getAccuracy());
            latestData.put("timestamp", timestamp);
            latestData.put("provider", location.getProvider());
            latestData.put("fromLive", fromLiveTracking);
            latestData.put("user_name", displayName);

            databaseReference.child("live_locations").child(userId).child("latest").setValue(latestData);
            databaseReference.child("live_locations").child(userId).child(String.valueOf(timestamp)).setValue(latestData);

            java.util.Map<String, Object> concise = new java.util.HashMap<>();
            concise.put("lat", location.getLatitude());
            concise.put("lng", location.getLongitude());
            concise.put("accuracy", location.getAccuracy());
            concise.put("timestamp", timestamp);
            databaseReference.child("users").child(userId).child("location").setValue(concise);
            databaseReference.child("users").child(userId).child("last_seen").setValue(timestamp);

            java.util.Map<String, Object> history = new java.util.HashMap<>();
            history.put("latitude", location.getLatitude());
            history.put("longitude", location.getLongitude());
            history.put("accuracy", location.getAccuracy());
            history.put("timestamp", timestamp);
            databaseReference.child("location_history").child(userId).child(String.valueOf(timestamp)).setValue(history);

            updateDailyStatistics(location, timestamp, dateKey);
        } catch (Exception e) {
            Log.e("ChildDashboard", "Failed to record location: " + e.getMessage());
        }
    }

    private void updateDailyStatistics(Location location, long timestamp, String dateKey) {
        if (userId == null) return;
        try {
            SharedPreferences prefs = getSharedPreferences("SilentGuardianLocationPrefs", MODE_PRIVATE);
            String lastDate = prefs.getString("last_location_date", null);
            float lastLat = prefs.getFloat("last_location_lat", Float.NaN);
            float lastLng = prefs.getFloat("last_location_lng", Float.NaN);

            float distanceDelta = 0f;
            if (lastDate != null && lastDate.equals(dateKey) && !Float.isNaN(lastLat) && !Float.isNaN(lastLng)) {
                float[] results = new float[1];
                Location.distanceBetween(lastLat, lastLng, location.getLatitude(), location.getLongitude(), results);
                distanceDelta = results[0];
            }

            prefs.edit()
                .putString("last_location_date", dateKey)
                .putFloat("last_location_lat", (float) location.getLatitude())
                .putFloat("last_location_lng", (float) location.getLongitude())
                .apply();

            DatabaseReference statsRef = databaseReference.child("daily_statistics").child(userId).child(dateKey);
            statsRef.child("lastUpdate").setValue(timestamp);

            final float delta = distanceDelta;
            statsRef.child("distance").runTransaction(new Transaction.Handler() {
                @NonNull
                @Override
                public Transaction.Result doTransaction(@NonNull MutableData currentData) {
                    Double current = currentData.getValue(Double.class);
                    if (current == null) current = 0.0;
                    currentData.setValue(current + delta);
                    return Transaction.success(currentData);
                }

                @Override
                public void onComplete(@NonNull DatabaseError error, boolean committed, DataSnapshot currentData) {
                    if (error != null) {
                        Log.e("ChildDashboard", "Failed to update daily statistics: " + error.getMessage());
                    }
                }
            });
        } catch (Exception e) {
            Log.e("ChildDashboard", "Daily statistics update failed: " + e.getMessage());
        }
    }

    private ValueEventListener parentConnectionListener;

    private void checkParentConnection() {
        if (userId == null) {
            android.util.Log.e("ChildDashboard", "User ID is null, cannot check parent connection");
            parentStatusText.setText("❌ Not connected to parent");
            connectParentButton.setText("Connect to Parent");
            return;
        }
        android.util.Log.d("ChildDashboard", "Checking parent connection for user: " + userId);
        if (parentConnectionListener != null) {
            databaseReference.child("users").child(userId).child("parentUID").removeEventListener(parentConnectionListener);
        }
        parentConnectionListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                android.util.Log.d("ChildDashboard", "Parent connection data changed, exists: " + snapshot.exists());
                String parentUid = snapshot.getValue(String.class);
                android.util.Log.d("ChildDashboard", "Parent UID value: " + parentUid);
                if (parentUid != null && !parentUid.isEmpty()) {
                    parentStatusText.setText("✅ Connected to parent");
                    connectParentButton.setText("Manage Connection");
                    android.util.Log.d("ChildDashboard", "Parent connection confirmed: " + parentUid);
                } else {
                    parentStatusText.setText("❌ Not connected to parent");
                    connectParentButton.setText("Connect to Parent");
                    android.util.Log.d("ChildDashboard", "No parent UID found");
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                android.util.Log.e("ChildDashboard", "Error checking parent connection: " + error.getMessage());
                parentStatusText.setText("❌ Not connected to parent");
                connectParentButton.setText("Connect to Parent");
            }
        };
        databaseReference.child("users").child(userId).child("parentUID").addValueEventListener(parentConnectionListener);
    }

    private void updateStatus() {
        if (isLocationSharing) {
            statusText.setText("📍 Location: On");
            statusText.setBackgroundColor(getResources().getColor(android.R.color.holo_green_dark, getTheme()));
        } else {
            statusText.setText("📍 Location: Off");
            statusText.setBackgroundColor(getResources().getColor(android.R.color.holo_red_dark, getTheme()));
        }
    }

    private void openProfile() {
        Intent intent = new Intent(this, ProfileActivity.class);
        startActivity(intent);
    }

    // settings moved into profile

    private void logout() {
        new android.app.AlertDialog.Builder(this)
            .setTitle("Logout")
            .setMessage("Are you sure you want to logout?")
            .setPositiveButton("Yes", (dialog, which) -> {
                mAuth.signOut();
                // Clear Remember Me flag
                SharedPreferences prefs = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);
                prefs.edit().putBoolean("isLoggedIn", false).apply();
                Intent intent = new Intent(this, LoginActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                finish();
            })
            .setNegativeButton("No", null)
            .show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        
        if (requestCode == VIDEO_RECORD_REQUEST_CODE && resultCode == RESULT_OK) {
            Uri videoUri = data.getData();
            if (videoUri != null && userId != null) {
                // Start upload service
                Intent uploadIntent = new Intent(this, VideoUploadService.class);
                uploadIntent.putExtra("videoUri", videoUri.toString());
                uploadIntent.putExtra("userId", userId);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(uploadIntent);
                } else {
                    startService(uploadIntent);
                }
                Toast.makeText(this, "Video recorded. Uploading to Firebase...", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Failed to record video", Toast.LENGTH_SHORT).show();
            }
        }
    }
    
    
    private void startAllBackgroundServices() {
        // Start geofencing service
        Intent geofencingIntent = new Intent(this, GeofencingService.class);
        geofencingIntent.setAction("START_GEOFENCING");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(geofencingIntent);
        } else {
            startService(geofencingIntent);
        }
        
        // Start battery monitoring service
        Intent batteryIntent = new Intent(this, BatteryMonitoringService.class);
        batteryIntent.setAction("START_BATTERY_MONITORING");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(batteryIntent);
        } else {
            startService(batteryIntent);
        }
        
        // Start shake detection service
        Intent shakeIntent = new Intent(this, ShakeDetectionService.class);
        shakeIntent.setAction("START_SHAKE_DETECTION");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(shakeIntent);
        } else {
            startService(shakeIntent);
        }
        
        // Register network state receiver
        IntentFilter networkFilter = new IntentFilter();
        networkFilter.addAction(android.net.ConnectivityManager.CONNECTIVITY_ACTION);
        registerReceiver(new NetworkStateReceiver(), networkFilter);
        
        Log.d("ChildDashboard", "All background services started");
    }

    private void requestIgnoreBatteryOptimizations() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                android.os.PowerManager pm = (android.os.PowerManager) getSystemService(Context.POWER_SERVICE);
                String packageName = getPackageName();
                if (pm != null && !pm.isIgnoringBatteryOptimizations(packageName)) {
                    Intent intent = new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                    intent.setData(Uri.parse("package:" + packageName));
                    startActivity(intent);
                }
            }
        } catch (Exception ignored) { }
    }
    
    private void stopAllBackgroundServices() {
        // Stop geofencing service
        Intent geofencingIntent = new Intent(this, GeofencingService.class);
        geofencingIntent.setAction("STOP_GEOFENCING");
        startService(geofencingIntent);
        
        // Stop battery monitoring service
        Intent batteryIntent = new Intent(this, BatteryMonitoringService.class);
        batteryIntent.setAction("STOP_BATTERY_MONITORING");
        startService(batteryIntent);
        
        // Stop shake detection service
        Intent shakeIntent = new Intent(this, ShakeDetectionService.class);
        shakeIntent.setAction("STOP_SHAKE_DETECTION");
        startService(shakeIntent);
        
        Log.d("ChildDashboard", "All background services stopped");
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isLocationSharing) {
            stopLocationSharing();
        }
        if (parentConnectionListener != null && userId != null) {
            databaseReference.child("users").child(userId).child("parentUID").removeEventListener(parentConnectionListener);
        }
        stopAllBackgroundServices();
    }
}
