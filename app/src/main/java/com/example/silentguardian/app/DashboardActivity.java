package com.example.silentguardian.app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.provider.MediaStore;
import android.provider.Settings;
import android.telephony.SmsManager;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.example.silentguardian.app.R;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import android.content.SharedPreferences;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class DashboardActivity extends AppCompatActivity {

    private static final int PERMISSION_REQUEST_CODE = 100;
    private static final int FAKE_CALL_REQUEST_CODE = 101;
    
    private Button sosButton, fakeCallButton, locationButton, recordButton, videoButton, liveLocationButton, profileButton, storageButton, logoutButton;
    private FusedLocationProviderClient fusedLocationClient;
    private MediaRecorder mediaRecorder;
    private boolean isRecording = false;
    private boolean isLiveLocationActive = false;
    private String currentRecordingPath;
    private LocationCallback locationCallback;
    private Handler locationUpdateHandler;
    private Runnable locationUpdateRunnable;
    
    private FirebaseAuth mAuth;
    private DatabaseReference databaseReference;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        try {
            super.onCreate(savedInstanceState);
            // Try the simpler layout first to see if buttons work
            setContentView(R.layout.activity_dashboard);
            
            // Initialize Firebase
            FirebaseDatabase database = FirebaseDatabase.getInstance();
            databaseReference = database.getReference();
            mAuth = FirebaseAuth.getInstance();

            // Initialize location client
            fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

            // Initialize views
            sosButton = findViewById(R.id.sosButton);
            fakeCallButton = findViewById(R.id.fakeCallButton);
            locationButton = findViewById(R.id.locationButton);
            recordButton = findViewById(R.id.recordButton);
            videoButton = findViewById(R.id.videoButton);
            liveLocationButton = findViewById(R.id.liveLocationButton);
            profileButton = findViewById(R.id.profileButton);
            storageButton = findViewById(R.id.storageButton);
            logoutButton = findViewById(R.id.logoutButton);

            // Debug: Check if buttons are found
            if (sosButton == null) Toast.makeText(this, "SOS Button not found!", Toast.LENGTH_SHORT).show();
            if (fakeCallButton == null) Toast.makeText(this, "Fake Call Button not found!", Toast.LENGTH_SHORT).show();
            if (locationButton == null) Toast.makeText(this, "Location Button not found!", Toast.LENGTH_SHORT).show();
            if (recordButton == null) Toast.makeText(this, "Record Button not found!", Toast.LENGTH_SHORT).show();
            if (videoButton == null) Toast.makeText(this, "Video Button not found!", Toast.LENGTH_SHORT).show();
            if (liveLocationButton == null) Toast.makeText(this, "Live Location Button not found!", Toast.LENGTH_SHORT).show();
            if (profileButton == null) Toast.makeText(this, "Profile Button not found!", Toast.LENGTH_SHORT).show();
            if (storageButton == null) Toast.makeText(this, "Storage Button not found!", Toast.LENGTH_SHORT).show();

            // Set up click listeners
            setupClickListeners();
            
            // Request permissions
            requestPermissions();
            
        } catch (Exception e) {
            e.printStackTrace();
            // Show error message
            Toast.makeText(this, "Error initializing dashboard: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void setupClickListeners() {
        sosButton.setOnClickListener(v -> {
            Toast.makeText(this, "SOS Button clicked!", Toast.LENGTH_SHORT).show();
            triggerSOS();
        });
        fakeCallButton.setOnClickListener(v -> {
            Toast.makeText(this, "Fake Call Button clicked!", Toast.LENGTH_SHORT).show();
            triggerFakeCall();
        });
        locationButton.setOnClickListener(v -> {
            Toast.makeText(this, "Location Button clicked!", Toast.LENGTH_SHORT).show();
            shareLocation();
        });
        recordButton.setOnClickListener(v -> {
            Toast.makeText(this, "Record Button clicked!", Toast.LENGTH_SHORT).show();
            toggleAudioRecording();
        });
        videoButton.setOnClickListener(v -> {
            Toast.makeText(this, "Video Button clicked!", Toast.LENGTH_SHORT).show();
            startVideoRecording();
        });
        liveLocationButton.setOnClickListener(v -> {
            Toast.makeText(this, "Live Location Button clicked!", Toast.LENGTH_SHORT).show();
            toggleLiveLocation();
        });
        profileButton.setOnClickListener(v -> {
            Toast.makeText(this, "Profile Button clicked!", Toast.LENGTH_SHORT).show();
            openProfile();
        });
        storageButton.setOnClickListener(v -> {
            Toast.makeText(this, "Storage Button clicked!", Toast.LENGTH_SHORT).show();
            showStorageInfo();
        });
        // Logout is handled by BaseActivity navigation drawer
    }

    private void requestPermissions() {
        String[] permissions = {
            Manifest.permission.SEND_SMS,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
            Manifest.permission.CALL_PHONE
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

        // Store in Firebase for backup with enhanced structure
        if (mAuth.getCurrentUser() != null) {
            String alertId = String.valueOf(System.currentTimeMillis());
            String userId = mAuth.getCurrentUser().getUid();
            
            // Create comprehensive alert record
            java.util.Map<String, Object> alertData = new java.util.HashMap<>();
            alertData.put("message", message);
            alertData.put("timestamp", System.currentTimeMillis());
            alertData.put("user_id", userId);
            alertData.put("user_name", mAuth.getCurrentUser().getDisplayName() != null ? 
                mAuth.getCurrentUser().getDisplayName() : "Unknown User");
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
            
            // Save to emergency_alerts
            databaseReference.child("emergency_alerts")
                .child(userId)
                .child(alertId)
                .setValue(alertData)
                .addOnSuccessListener(aVoid -> {
                    // Update user statistics
                    databaseReference.child("users")
                        .child(userId)
                        .child("statistics")
                        .child("sos_count")
                        .getRef()
                        .runTransaction(new com.google.firebase.database.Transaction.Handler() {
                            @Override
                            public com.google.firebase.database.Transaction.Result doTransaction(com.google.firebase.database.MutableData mutableData) {
                                Long currentCount = mutableData.getValue(Long.class);
                                if (currentCount == null) {
                                    mutableData.setValue(1L);
                                } else {
                                    mutableData.setValue(currentCount + 1);
                                }
                                return com.google.firebase.database.Transaction.success(mutableData);
                            }
                            
                            @Override
                            public void onComplete(com.google.firebase.database.DatabaseError databaseError, boolean committed, com.google.firebase.database.DataSnapshot dataSnapshot) {
                                // Transaction completed
                            }
                        });
                })
                .addOnFailureListener(e -> {
                    // Firebase storage failed, but SMS was sent
                    Toast.makeText(this, "SOS sent via SMS. Firebase backup failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
        }
    }

    private void triggerFakeCall() {
        // Show confirmation dialog first
        new android.app.AlertDialog.Builder(this)
            .setTitle("📞 Fake Call")
            .setMessage("This will simulate an incoming call to help you escape an uncomfortable situation. Continue?")
            .setPositiveButton("Yes, Start Call", (dialog, which) -> {
                startFakeCall();
            })
            .setNegativeButton("Cancel", null)
            .show();
    }
    
    private void startFakeCall() {
        // Create a fake incoming call simulation
        Intent intent = new Intent(Intent.ACTION_CALL);
        intent.setData(Uri.parse("tel:+1234567890")); // Fake emergency number
        
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
            try {
                startActivity(intent);
                
                // Show instructions
                Toast.makeText(this, "Fake call started. Act naturally and leave when safe.", Toast.LENGTH_LONG).show();
                
                // Simulate call ending after 45 seconds
                new Handler().postDelayed(() -> {
                    Toast.makeText(this, "Fake call ended. You can now safely leave.", Toast.LENGTH_SHORT).show();
                }, 45000);
                
            } catch (Exception e) {
                Toast.makeText(this, "Failed to start fake call: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        } else {
            Toast.makeText(this, "Phone permission required for fake call feature", Toast.LENGTH_SHORT).show();
        }
    }

    private void shareLocation() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            fusedLocationClient.getLastLocation()
                .addOnSuccessListener(this, new OnSuccessListener<Location>() {
                    @Override
                    public void onSuccess(Location location) {
                        if (location != null) {
                            // Create Google Maps link
                            String mapsLink = "https://maps.google.com/?q=" + location.getLatitude() + "," + location.getLongitude();
                            
                            // Create detailed location message
                            String locationMessage = "📍 My Current Location\n\n";
                            locationMessage += "Time: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date()) + "\n";
                            locationMessage += "Coordinates: " + location.getLatitude() + ", " + location.getLongitude() + "\n";
                            locationMessage += "Accuracy: " + location.getAccuracy() + " meters\n";
                            locationMessage += "Google Maps: " + mapsLink + "\n\n";
                            locationMessage += "Sent via Silent Guardian App";
                            
                            // Store location in Firebase
                            storeLocationInFirebase(location, locationMessage);
                            
                            // Show sharing options
                            showLocationSharingOptions(locationMessage, mapsLink);
                            
                        } else {
                            Toast.makeText(DashboardActivity.this, "Location not available", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
        } else {
            Toast.makeText(this, "Location permission required", Toast.LENGTH_SHORT).show();
            requestPermissions();
        }
    }

    private void storeLocationInFirebase(Location location, String locationMessage) {
        try {
            FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
            if (currentUser != null) {
                DatabaseReference locationRef = databaseReference.child("live_locations").child(currentUser.getUid());
                
                java.util.Map<String, Object> locationData = new java.util.HashMap<>();
                locationData.put("latitude", location.getLatitude());
                locationData.put("longitude", location.getLongitude());
                locationData.put("accuracy", location.getAccuracy());
                locationData.put("timestamp", System.currentTimeMillis());
                locationData.put("message", locationMessage);
                locationData.put("user_id", currentUser.getUid());
                locationData.put("user_email", currentUser.getEmail());
                
                locationRef.setValue(locationData).addOnSuccessListener(aVoid -> {
                    Toast.makeText(DashboardActivity.this, "Location stored in Firebase", Toast.LENGTH_SHORT).show();
                }).addOnFailureListener(e -> {
                    Toast.makeText(DashboardActivity.this, "Failed to store location: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
            }
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Error storing location: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void showLocationSharingOptions(String locationMessage, String mapsLink) {
        String[] options = {"Share via SMS", "Share via WhatsApp", "Copy to Clipboard", "Open in Google Maps"};
        
        new android.app.AlertDialog.Builder(this)
            .setTitle("Share Location")
            .setItems(options, (dialog, which) -> {
                switch (which) {
                    case 0: // SMS
                        shareViaSMS(locationMessage);
                        break;
                    case 1: // WhatsApp
                        shareViaWhatsApp(locationMessage);
                        break;
                    case 2: // Copy to Clipboard
                        copyToClipboard(locationMessage);
                        break;
                    case 3: // Open Google Maps
                        openGoogleMaps(mapsLink);
                        break;
                }
            })
            .show();
    }

    private void shareViaSMS(String message) {
        try {
            Intent intent = new Intent(Intent.ACTION_SENDTO);
            intent.setData(Uri.parse("smsto:"));
            intent.putExtra("sms_body", message);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Error sharing via SMS: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void shareViaWhatsApp(String message) {
        try {
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.setPackage("com.whatsapp");
            intent.putExtra(Intent.EXTRA_TEXT, message);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "WhatsApp not installed or error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void copyToClipboard(String text) {
        try {
            android.content.ClipboardManager clipboard = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            android.content.ClipData clip = android.content.ClipData.newPlainText("Location", text);
            clipboard.setPrimaryClip(clip);
            Toast.makeText(this, "Location copied to clipboard", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Error copying to clipboard: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void openGoogleMaps(String mapsLink) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(mapsLink));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Error opening Google Maps: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void toggleAudioRecording() {
        if (!isRecording) {
            startAudioRecording();
        } else {
            stopAudioRecording();
        }
    }
    
    private void startVideoRecording() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Camera permission required for video recording", Toast.LENGTH_SHORT).show();
            return;
        }
        
        Intent intent = new Intent(MediaStore.ACTION_VIDEO_CAPTURE);
        intent.putExtra(MediaStore.EXTRA_DURATION_LIMIT, 300); // 5 minutes max
        intent.putExtra(MediaStore.EXTRA_VIDEO_QUALITY, 1); // High quality
        
        if (intent.resolveActivity(getPackageManager()) != null) {
            startActivityForResult(intent, 200);
        } else {
            Toast.makeText(this, "No camera app available", Toast.LENGTH_SHORT).show();
        }
    }
    
    private void toggleLiveLocation() {
        if (!isLiveLocationActive) {
            startLiveLocationTracking();
        } else {
            stopLiveLocationTracking();
        }
    }
    
    private void startLiveLocationTracking() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Location permission required for live tracking", Toast.LENGTH_SHORT).show();
            return;
        }
        
        isLiveLocationActive = true;
        liveLocationButton.setText("📍 Stop Live Location");
        liveLocationButton.setBackgroundColor(getResources().getColor(android.R.color.holo_red_dark, getTheme()));
        
        // Create location request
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
        
        Toast.makeText(this, "Live location tracking started. Sharing location every 10 seconds.", Toast.LENGTH_LONG).show();
    }
    
    private void stopLiveLocationTracking() {
        if (locationCallback != null) {
            fusedLocationClient.removeLocationUpdates(locationCallback);
        }
        
        isLiveLocationActive = false;
        liveLocationButton.setText("📍 Start Live Location");
        liveLocationButton.setBackgroundColor(getResources().getColor(android.R.color.holo_green_dark, getTheme()));
        
        Toast.makeText(this, "Live location tracking stopped.", Toast.LENGTH_SHORT).show();
    }
    
    private void shareLiveLocation(Location location) {
        String locationMessage = "📍 LIVE LOCATION UPDATE 📍\n\n";
        locationMessage += "Time: " + new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date()) + "\n";
        locationMessage += "Location: https://maps.google.com/?q=" + location.getLatitude() + "," + location.getLongitude() + "\n";
        locationMessage += "Coordinates: " + location.getLatitude() + ", " + location.getLongitude() + "\n";
        locationMessage += "Accuracy: " + location.getAccuracy() + " meters\n";
        locationMessage += "\nSent via Silent Guardian Live Tracking";
        
        // Store in Firebase for real-time sharing with enhanced structure
        if (mAuth.getCurrentUser() != null) {
            String userId = mAuth.getCurrentUser().getUid();
            String locationId = String.valueOf(System.currentTimeMillis());
            
            // Create comprehensive location record
            java.util.Map<String, Object> locationData = new java.util.HashMap<>();
            locationData.put("message", locationMessage);
            locationData.put("timestamp", System.currentTimeMillis());
            locationData.put("user_id", userId);
            locationData.put("user_name", mAuth.getCurrentUser().getDisplayName() != null ? 
                mAuth.getCurrentUser().getDisplayName() : "Unknown User");
            locationData.put("latitude", location.getLatitude());
            locationData.put("longitude", location.getLongitude());
            locationData.put("accuracy", location.getAccuracy());
            locationData.put("provider", location.getProvider());
            locationData.put("type", "live_tracking");
            locationData.put("status", "active");
            
            // Save to live_locations
            databaseReference.child("live_locations")
                .child(userId)
                .child(locationId)
                .setValue(locationData)
                .addOnSuccessListener(aVoid -> {
                    // Update user statistics
                    databaseReference.child("users")
                        .child(userId)
                        .child("statistics")
                        .child("location_shares")
                        .getRef()
                        .runTransaction(new com.google.firebase.database.Transaction.Handler() {
                            @Override
                            public com.google.firebase.database.Transaction.Result doTransaction(com.google.firebase.database.MutableData mutableData) {
                                Long currentCount = mutableData.getValue(Long.class);
                                if (currentCount == null) {
                                    mutableData.setValue(1L);
                                } else {
                                    mutableData.setValue(currentCount + 1);
                                }
                                return com.google.firebase.database.Transaction.success(mutableData);
                            }
                            
                            @Override
                            public void onComplete(com.google.firebase.database.DatabaseError databaseError, boolean committed, com.google.firebase.database.DataSnapshot dataSnapshot) {
                                // Transaction completed
                            }
                        });
                });
        }
        
        // Get emergency contacts from user preferences
        SharedPreferences prefs = getSharedPreferences("SilentGuardianPrefs", MODE_PRIVATE);
        String contactsString = prefs.getString("emergency_contacts", "");
        String[] emergencyContacts;
        
        if (contactsString.isEmpty()) {
            emergencyContacts = new String[]{"+1234567890", "+0987654321"};
        } else {
            emergencyContacts = contactsString.split(",");
        }
        
        try {
            SmsManager smsManager = SmsManager.getDefault();
            for (String contact : emergencyContacts) {
                try {
                    smsManager.sendTextMessage(contact, null, locationMessage, null, null);
                } catch (Exception e) {
                    // Individual contact failed, continue with others
                }
            }
        } catch (Exception e) {
            // SMS failed, but Firebase backup should work
        }
    }

    private void startAudioRecording() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Audio recording permission required", Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            mediaRecorder = new MediaRecorder();
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            
            currentRecordingPath = getExternalFilesDir(null) + "/evidence_" + 
                new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date()) + ".mp4";
            
            mediaRecorder.setOutputFile(currentRecordingPath);
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            
            mediaRecorder.prepare();
            mediaRecorder.start();
            
            isRecording = true;
            recordButton.setText("🛑 Stop Recording");
            recordButton.setBackgroundColor(getResources().getColor(android.R.color.holo_red_dark, getTheme()));
            
            Toast.makeText(this, "Recording started...", Toast.LENGTH_SHORT).show();
            
        } catch (IOException e) {
            Toast.makeText(this, "Failed to start recording: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void stopAudioRecording() {
        if (mediaRecorder != null && isRecording) {
            try {
                mediaRecorder.stop();
                mediaRecorder.release();
                mediaRecorder = null;
                
                isRecording = false;
                recordButton.setText("🎥 Start Recording");
                recordButton.setBackgroundColor(getResources().getColor(android.R.color.holo_green_dark, getTheme()));
                
                Toast.makeText(this, "Audio evidence saved: " + currentRecordingPath, Toast.LENGTH_LONG).show();
                
                // Store audio info in Firebase with enhanced structure
                if (mAuth.getCurrentUser() != null) {
                    String userId = mAuth.getCurrentUser().getUid();
                    String evidenceId = String.valueOf(System.currentTimeMillis());
                    
                    // Create comprehensive evidence record
                    java.util.Map<String, Object> evidenceData = new java.util.HashMap<>();
                    evidenceData.put("file_path", currentRecordingPath);
                    evidenceData.put("file_name", new File(currentRecordingPath).getName());
                    evidenceData.put("file_size", new File(currentRecordingPath).length());
                    evidenceData.put("timestamp", System.currentTimeMillis());
                    evidenceData.put("type", "audio");
                    evidenceData.put("format", "mp4");
                    evidenceData.put("duration", 0); // Could be calculated if needed
                    evidenceData.put("user_id", userId);
                    evidenceData.put("status", "recorded");
                    
                    // Save to evidence_audio
                    databaseReference.child("evidence_audio")
                        .child(userId)
                        .child(evidenceId)
                        .setValue(evidenceData)
                        .addOnSuccessListener(aVoid -> {
                            // Update user statistics
                            databaseReference.child("users")
                                .child(userId)
                                .child("statistics")
                                .child("evidence_count")
                                .getRef()
                                .runTransaction(new com.google.firebase.database.Transaction.Handler() {
                                    @Override
                                    public com.google.firebase.database.Transaction.Result doTransaction(com.google.firebase.database.MutableData mutableData) {
                                        Long currentCount = mutableData.getValue(Long.class);
                                        if (currentCount == null) {
                                            mutableData.setValue(1L);
                                        } else {
                                            mutableData.setValue(currentCount + 1);
                                        }
                                        return com.google.firebase.database.Transaction.success(mutableData);
                                    }
                                    
                                    @Override
                                    public void onComplete(com.google.firebase.database.DatabaseError databaseError, boolean committed, com.google.firebase.database.DataSnapshot dataSnapshot) {
                                        // Transaction completed
                                    }
                                });
                        });
                }
                
            } catch (RuntimeException e) {
                Toast.makeText(this, "Failed to stop recording: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void openProfile() {
        try {
            Intent intent = new Intent(DashboardActivity.this, ProfileActivity.class);
            startActivity(intent);
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Error opening profile: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }
    
    // Remove the logout method since it's handled by BaseActivity
    // The logout button will use the BaseActivity's logout method
    
    protected void showStorageInfo() {
        // Get audio storage directory
        File audioDir = getExternalFilesDir(null);
        String audioPath = audioDir != null ? audioDir.getAbsolutePath() : "Not available";
        
        // Get list of audio files
        List<String> audioFiles = new ArrayList<>();
        if (audioDir != null && audioDir.exists()) {
            File[] files = audioDir.listFiles((dir, name) -> name.endsWith(".mp4"));
            if (files != null) {
                for (File file : files) {
                    audioFiles.add(file.getName() + " (" + formatFileSize(file.length()) + ")");
                }
            }
        }
        
        // Create detailed message
        StringBuilder message = new StringBuilder();
        message.append("📁 EVIDENCE STORAGE\n\n");
        message.append("🎤 Audio Evidence (").append(audioFiles.size()).append(" files):\n");
        message.append("Location: ").append(audioPath).append("\n\n");
        
        if (audioFiles.isEmpty()) {
            message.append("No audio recordings found.\n\n");
        } else {
            message.append("Recent recordings:\n");
            for (int i = 0; i < Math.min(audioFiles.size(), 5); i++) {
                message.append("• ").append(audioFiles.get(i)).append("\n");
            }
            if (audioFiles.size() > 5) {
                message.append("• ... and ").append(audioFiles.size() - 5).append(" more\n");
            }
            message.append("\n");
        }
        
        message.append("🎥 Video Evidence:\n");
        message.append("Location: Device Camera folder\n");
        message.append("Format: High quality MP4\n\n");
        
        message.append("💡 How to access:\n");
        message.append("• Audio: Use file manager → Android → data → com.example.silentguardian.app → files\n");
        message.append("• Video: Check camera gallery or Photos app\n");
        message.append("• Tap 'View Files' to open file manager");
        
        new android.app.AlertDialog.Builder(this)
            .setTitle("📁 Evidence Storage")
            .setMessage(message.toString())
            .setPositiveButton("View Files", (dialog, which) -> openFileManager())
            .setNeutralButton("Create Test File", (dialog, which) -> createTestFile())
            .setNegativeButton("OK", null)
            .show();
    }
    
    private String formatFileSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        int exp = (int) (Math.log(bytes) / Math.log(1024));
        String pre = "KMGTPE".charAt(exp - 1) + "";
        return String.format("%.1f %sB", bytes / Math.pow(1024, exp), pre);
    }
    
    private void openFileManager() {
        // Try to open file manager to the app's directory
        File audioDir = getExternalFilesDir(null);
        if (audioDir != null) {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(Uri.fromFile(audioDir), "resource/folder");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            
            if (intent.resolveActivity(getPackageManager()) != null) {
                startActivity(intent);
            } else {
                // Fallback: show path in toast
                Toast.makeText(this, "Audio files location: " + audioDir.getAbsolutePath(), Toast.LENGTH_LONG).show();
            }
        }
    }
    
    private void createTestFile() {
        try {
            File audioDir = getExternalFilesDir(null);
            if (audioDir != null) {
                String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
                File testFile = new File(audioDir, "test_evidence_" + timestamp + ".txt");
                
                String content = "Test Evidence File\n";
                content += "Created: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date()) + "\n";
                content += "This is a test file to demonstrate evidence storage.\n";
                content += "Audio recordings will be stored as .mp4 files in this directory.";
                
                java.io.FileWriter writer = new java.io.FileWriter(testFile);
                writer.write(content);
                writer.close();
                
                Toast.makeText(this, "Test file created: " + testFile.getName(), Toast.LENGTH_LONG).show();
                
                // Refresh storage info
                new Handler().postDelayed(() -> showStorageInfo(), 1000);
            }
        } catch (Exception e) {
            Toast.makeText(this, "Failed to create test file: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        
        if (requestCode == 200 && resultCode == RESULT_OK) {
            Uri videoUri = data.getData();
            if (videoUri != null) {
                Toast.makeText(this, "Video evidence saved: " + videoUri.toString(), Toast.LENGTH_LONG).show();
                
                // Store video info in Firebase
                if (mAuth.getCurrentUser() != null) {
                    databaseReference.child("evidence_videos")
                        .child(mAuth.getCurrentUser().getUid())
                        .child(String.valueOf(System.currentTimeMillis()))
                        .setValue(videoUri.toString());
                }
            }
        }
    }
    
    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isRecording) {
            stopAudioRecording();
        }
        if (isLiveLocationActive) {
            stopLiveLocationTracking();
        }
    }
}
